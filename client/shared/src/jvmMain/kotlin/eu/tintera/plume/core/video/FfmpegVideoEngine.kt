package eu.tintera.plume.core.video

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntSize
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.audio.AudioEngine
import eu.tintera.plume.video.EngineCapabilities
import eu.tintera.plume.video.EnginePhase
import eu.tintera.plume.video.EngineSource
import eu.tintera.plume.video.EngineState
import eu.tintera.plume.video.LoadOptions
import eu.tintera.plume.video.VideoEngine
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jetbrains.skia.Image

/**
 * [VideoEngine] na desktopu (krok 6 návrhu `docs/navrh-video-prehravac.md`): obraz dekóduje
 * FFmpeg ([FfmpegVideoDecoder]) v korutině přehrávače a snímky jako obrázky Skii kreslí
 * [VideoSurface]. Zvuk hraje [AudioEngine] — tentýž přehrávač jako u hlasovek, nad druhým
 * otevřením téhož souboru.
 *
 * Časování:
 * - **Se zvukem jdou hodiny ze zvuku** ([AudioEngine.positionMs], tedy z odehraných vzorků):
 *   snímek se ukáže, až zvuk dojde k jeho PTS. Ucho pozná posun o pár desítek ms, oko zahozený
 *   snímek ne — proto se obraz řídí zvukem, ne naopak. Nestíhá-li obraz, snímky se zahazují.
 * - **Bez zvuku** (obsah bez zvuku, video bez zvukové stopy, zvuk dohrál dřív) se snímek
 *   ukáže v čase podle svého PTS od „kotvy“ (snímek a okamžik, kdy se pustil). Pauza, skok
 *   a změna rychlosti kotvu zahodí a další snímek ji založí znovu; smyčka pokračuje na téže
 *   časové ose (`loopBase`), aby první snímek nepřeskočil délku posledního.
 *
 * Fáze (smlouva [VideoEngine]): **[EnginePhase.Playing] je až běžící obraz.** Dřív desktop
 * hlásil „hraje“ hned po `play()` (`playWhenReady && !ended && !failed`), takže zmizel indikátor
 * načítání dřív, než bylo co vidět, a stream, který se nerozběhl, se vzal za chybu přehrávání
 * místo přechodu na celý soubor. Teď je to [EnginePhase.Buffering], dokud se po načtení, skoku
 * nebo `play()` neukáže snímek, a taky když dekodér čeká na data déle než [STALL_MS].
 *
 * Stav se zapisuje po povelu, po události smyčky (první snímek, konec, chyba) a tiknutím po
 * [TICK_MS], dokud video chce hrát — pozici nese každý snímek, ale stav po snímku by byl 25×
 * za vteřinu.
 */
class FfmpegVideoEngine : VideoEngine {

    private val logger = Logger.withTag("FfmpegVideoEngine")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val mutableState = MutableStateFlow(EngineState())
    override val state: StateFlow<EngineState> = mutableState.asStateFlow()

    override val capabilities = EngineCapabilities(
        // Rozestavěný soubor čte FFmpeg přes vlastní `AVIOContext` ([StreamingIo]).
        streaming = true,
        // Fragmentované MP4 (přepočítané kvality) FFmpeg přečte i rozestavěné, HLS nepotřebuje.
        fragmentedStreaming = true,
        fragmentedNeedsHls = false,
        liveScrub = false,
    )

    // Jen hlavní vlákno.
    private var job: Job? = null
    private var ticker: Job? = null
    private var generation = 0

    @Volatile private var source: Source? = null
    @Volatile private var released = false

    /** Snímek na ploše. Mění a zavírá se jen na hlavním vlákně, kde se i kreslí. */
    internal var image: Image? by mutableStateOf(null)
        private set

    /**
     * O kolik stupňů po směru hodinových ručiček se [image] při kreslení otočí
     * ([FfmpegVideoDecoder.rotation]); mění se spolu se snímkem na hlavním vlákně.
     */
    internal var imageRotation: Int by mutableStateOf(0)
        private set

    /** Velikost [VideoSurface] v pixelech; podle ní dekodér snímky zmenšuje. */
    @Volatile
    internal var surfaceSize: IntSize = IntSize.Zero

    /** Probudí dekódovací smyčku: pauza, přehrání, skok, rychlost. */
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val pendingSeek = AtomicLong(NO_SEEK)

    /** Zrušení čtení rozestavěného souboru pro právě načtený zdroj ([FfmpegInput.Streaming]). */
    @Volatile private var cancelInput = AtomicBoolean(false)

    @Volatile private var playWhenReady = false
    @Volatile private var speed = 1f
    @Volatile private var position = 0L
    @Volatile private var duration = 0L
    @Volatile private var ended = false
    @Volatile private var failure: Throwable? = null
    @Volatile private var muted = false
    @Volatile private var displayAspect: Float? = null

    /** Po načtení nebo skoku už je na ploše snímek z nového místa. */
    @Volatile private var ready = false

    /** Po `play()` se ještě neukázal další snímek — obraz se teprve rozbíhá. */
    @Volatile private var awaitingMotion = false

    /** Od kdy dekodér čeká na další snímek za hraní (`0` = nečeká); dlouho = čeká na data. */
    @Volatile private var decodingSince = 0L

    /**
     * Zvuk videa; `null` u obsahu bez zvuku ([LoadOptions.silent]) a u videa bez zvukové stopy.
     * Zakládá, pouští a zavírá ho smyčka [decode]; odsud se jen ztlumí a zastaví.
     */
    @Volatile private var audio: AudioEngine? = null

    /** Zvuk dohrál dřív než obraz (nebo skončil chybou); dál se časuje bez něj. */
    @Volatile private var audioEnded = false

    /** Hraje i zvuk (pro testy): načtené se zvukem, stopa v souboru a výstup v systému. */
    internal val playsSound: Boolean get() = audio != null

    override fun position(): Long = position

    override fun load(source: EngineSource, options: LoadOptions) = start(
        when (source) {
            is EngineSource.File -> Source(source.path, null, options)
            is EngineSource.Stream -> Source(null, source.source, options)
        },
    )

    override fun unload() {
        stopDecoding()
        source = null
        publish()
    }

    override fun play() {
        // „Zkusí připravit znovu“ z místa chyby: soubor mohl mezitím dorazit celý.
        val retry = source?.takeIf { failure != null }
        if (retry != null) {
            val at = position
            start(retry)
            if (at > 0) pendingSeek.set(at)
        }
        if (ended) {
            pendingSeek.set(0)
            ended = false
        }
        if (!playWhenReady) awaitingMotion = true
        playWhenReady = true
        wake.trySend(Unit)
        publish()
        ensureTicking()
    }

    override fun pause() {
        playWhenReady = false
        awaitingMotion = false
        // Zvuk stojí hned, ne až se smyčka probudí: dozvuk po stisku pauzy je slyšet.
        audio?.pause()
        wake.trySend(Unit)
        publish()
    }

    /** Režim přetáčení tu není ([EngineCapabilities.liveScrub]). */
    override fun setScrubbing(enabled: Boolean) = Unit

    override fun seekTo(positionMs: Long) {
        pendingSeek.set(positionMs.coerceAtLeast(0))
        ended = false
        wake.trySend(Unit)
        publish()
    }

    override fun setSpeed(rate: Float) {
        speed = rate
        wake.trySend(Unit)
    }

    override fun setMuted(muted: Boolean) {
        this.muted = muted
        audio?.muted = muted
    }

    /** Zastaví dekodér a vrátí snímek; potom se už nevolá nic. */
    override fun release() {
        released = true
        cancelInput.set(true)
        scope.cancel()
        replaceImage(null)
        mutableState.value = EngineState()
    }

    private fun start(next: Source) {
        stopDecoding()
        source = next
        val token = generation
        val input = next.input(cancelInput)
        publish()
        // Rozestavěný soubor blokuje vlákno čekáním na data — to patří do IO, ne do Default.
        job = scope.launch(if (next.streaming != null) Dispatchers.IO else Dispatchers.Default) { decode(next, input, token) }
    }

    /** Ukončí dekódování a vrátí stav načteného zdroje na začátek. */
    private fun stopDecoding() {
        job?.cancel()
        // Čtení, které čeká na data předchozího souboru, skončí hned (korutinu ruší jen mezi kroky).
        cancelInput.set(true)
        cancelInput = AtomicBoolean(false)
        generation++
        pendingSeek.set(NO_SEEK)
        position = 0
        duration = 0
        displayAspect = null
        ended = false
        failure = null
        ready = false
        decodingSince = 0
        replaceImage(null)
    }

    private suspend fun decode(source: Source, input: () -> FfmpegInput, token: Int) {
        val decoder = try {
            // GIF a tichá smyčka kolečka jedním vláknem (hraje jich víc naráz), video podle jader.
            FfmpegVideoDecoder.open(input(), threads = if (source.options.loop && source.options.silent) 1 else 0)
        } catch (failure: Throwable) {
            if (failure is CancellationException) throw failure
            // Mimo jiné UnsatisfiedLinkError na systému, pro který nativní FFmpeg v balíčku není.
            logger.w(failure) { "Video nejde otevřít" }
            fail(failure)
            return
        }
        val sound = if (source.options.silent) null else openAudio(input())
        try {
            duration = decoder.durationMs
            displayAspect = decoder.displayAspectRatio
            // Jako ExoPlayer: připravené video ukáže první snímek, i když ještě nehraje.
            val first = decoder.decodeNext()
            if (first == null) {
                fail(IllegalStateException("no video frame"))
                return
            }
            show(decoder, first, token)
            Playback(source, decoder, sound, token).run()
        } finally {
            decoder.close()
            if (sound != null) {
                if (audio === sound) audio = null
                sound.release()
            }
        }
    }

    /**
     * Smyčka jednoho načteného zdroje: skoky, pauza, časování snímků podle zvuku nebo kotvy.
     * Proměnné smyčky drží objekt, ne lokální proměnné jedné dlouhé funkce.
     */
    private inner class Playback(
        val source: Source,
        val decoder: FfmpegVideoDecoder,
        val sound: AudioEngine?,
        val token: Int,
    ) {
        var pending: Long? = null
        var loopBase = 0L
        var anchored = false
        var anchorNanos = 0L
        var anchorMs = 0L
        var soundRunning = false
        var soundSpeed = 1f
        var shownNanos = System.nanoTime()

        suspend fun run() {
            while (true) {
                if (seekIfAsked() || waitWhileStopped()) continue
                runSound()
                val frame = pending ?: nextFrame() ?: continue
                pending = frame
                if (!due(frame) || !show(decoder, frame, token, whilePlaying = true)) continue
                shownNanos = System.nanoTime()
                pending = null
            }
        }

        /** Vyřídí čekající skok; `true`, když nějaký byl. */
        suspend fun seekIfAsked(): Boolean {
            val seek = pendingSeek.getAndSet(NO_SEEK)
            if (seek == NO_SEEK) return false
            // Čtení mohlo mezitím skončit (rozestavěný soubor) a ohlásit konec; skok ho ruší.
            ended = false
            ready = false
            publish()
            decoder.seek(seek)
            if (sound != null) {
                sound.seekTo(seek)
                audioEnded = false
                soundRunning = false
            }
            var frame = decoder.decodeNext()
            while (frame != null && frame < seek) {
                yield()
                frame = decoder.decodeNext()
            }
            if (frame != null) show(decoder, frame, token) else if (!source.options.loop) end()
            pending = null
            loopBase = 0
            anchored = false
            return true
        }

        /** Pauza nebo dohráno: zastaví zvuk a počká na probuzení; `true`, když se čekalo. */
        suspend fun waitWhileStopped(): Boolean {
            if (playWhenReady && !ended) return false
            if (soundRunning) {
                sound?.pause()
                soundRunning = false
            }
            anchored = false
            wake.receive()
            return true
        }

        fun runSound() {
            if (sound == null) return
            if (speed != soundSpeed) {
                sound.setSpeed(speed)
                soundSpeed = speed
            }
            if (!soundRunning) {
                sound.start()
                soundRunning = true
            }
        }

        /** Další snímek; na konci souboru smyčka od začátku, nebo dohráno (`null`). */
        fun nextFrame(): Long? {
            decodingSince = System.nanoTime()
            val frame = try {
                decoder.decodeNext()
            } finally {
                decodingSince = 0
            }
            if (frame != null) return frame
            if (source.options.loop) {
                loopBase += max(duration, position + 1)
                decoder.seek(0)
                if (sound != null) {
                    sound.seekTo(0)
                    audioEnded = false
                    soundRunning = false
                }
            } else {
                end()
            }
            return null
        }

        /**
         * Počká, až má snímek přijít na řadu; `false`, když se má vše vyhodnotit znovu (probuzení
         * pauzou, skokem nebo rychlostí — snímek počká v [pending]), nebo se snímek zahodil.
         */
        suspend fun due(frame: Long): Boolean {
            val now = System.nanoTime()
            // Pozice zvuku je čas v nahrávce, rychlost už v ní je; čekat se ale musí ve
            // skutečném čase, proto dělení rychlostí.
            val clock = sound?.takeIf { !audioEnded }?.positionMs
            val dueMs = if (clock != null) {
                // Až zvuk skončí, kotva se založí od snímku, na kterém skončil.
                anchored = false
                ((frame - clock) / speed).toLong()
            } else {
                val timeline = loopBase + frame
                if (!anchored) {
                    anchored = true
                    anchorNanos = now
                    anchorMs = timeline
                }
                ((timeline - anchorMs) / speed).toLong() - (now - anchorNanos) / NANOS_PER_MS
            }
            if (dueMs > 0) {
                if (withTimeoutOrNull(dueMs) { wake.receive() } != null) {
                    anchored = false
                    return false
                }
            } else if (dueMs < -RESYNC_MS) {
                if (clock != null) {
                    // Obraz nestíhá zvuk: snímek se zahodí bez převodu (ten je dražší než
                    // dekódování), dokud obraz zvuk nedožene. Aspoň jeden za MAX_DROP_MS se
                    // ale ukáže, jinak by pomalý dekodér obraz zastavil úplně.
                    if (now - shownNanos < MAX_DROP_MS * NANOS_PER_MS) {
                        pending = null
                        return false
                    }
                } else {
                    // Dekodér nestíhá (nebo stál proces): dohánět by znamenalo přehrát zbytek
                    // zrychleně, takže se čas srovná od tohohle snímku.
                    anchored = false
                }
            }
            return true
        }
    }

    /**
     * Zvuk do reproduktoru, nebo `null`, když v souboru zvuková stopa není (GIF poslaný jako
     * video, němé video) nebo systém nemá zvukový výstup — obraz pak hraje sám.
     */
    private suspend fun openAudio(input: FfmpegInput): AudioEngine? {
        val engine = AudioEngine()
        try {
            engine.load(input)
        } catch (failure: Throwable) {
            // `load` mohl otevřít linku a pustit vlákno těsně před zrušením korutiny; uvolnění
            // je vrátí v obou případech.
            engine.release()
            if (failure is CancellationException) throw failure
            logger.i { "Video hraje bez zvuku: ${failure.message}" }
            return null
        }
        engine.muted = muted
        engine.onCompleted = { audioEnded = true }
        audioEnded = false
        audio = engine
        return engine
    }

    /**
     * Převede poslední dekódovaný snímek a vymění ho na ploše (na hlavním vlákně).
     *
     * Snímek z běžícího přehrávání ([whilePlaying]) se zahodí (`false`, počká v `pending` na
     * další `play()`), když mezitím přišla pauza: převod trvá na pomalém stroji i desítky ms
     * a pauza by jinak ohlásila `Paused` na jedné pozici a obraz s pozicí poskočil o snímek
     * za ní. Rozhoduje se pod zámkem [publish] — pauza buď vyjde až s novou pozicí, nebo
     * snímek uvidí `playWhenReady == false`.
     */
    private suspend fun show(decoder: FfmpegVideoDecoder, frameMs: Long, token: Int, whilePlaying: Boolean = false): Boolean {
        val next = decoder.toImage(surfaceSize)
        val current = synchronized(mutableState) {
            (!whilePlaying || playWhenReady).also { if (it) position = frameMs }
        }
        if (!current) {
            next.close()
            return false
        }
        var taken = false
        try {
            withContext(Dispatchers.Main) {
                // Snímek z předchozího souboru nebo po uvolnění už nikam nepatří.
                if (token == generation && !released) {
                    imageRotation = decoder.rotation
                    replaceImage(next)
                    taken = true
                }
            }
        } finally {
            if (!taken) next.close()
        }
        // Snímek, za kterým čeká skok (první snímek načteného videa), není ten, na který se čeká:
        // „hraje" by bliklo na staré pozici, než skok přijde na řadu.
        if (taken && pendingSeek.get() == NO_SEEK) {
            val changesPhase = !ready || (awaitingMotion && playWhenReady)
            ready = true
            if (playWhenReady) awaitingMotion = false
            if (changesPhase) publish()
        }
        return true
    }

    private fun end() {
        ended = true
        publish()
    }

    private fun fail(error: Throwable) {
        failure = error
        publish()
    }

    /**
     * Starý snímek se zavírá hned: kreslí se na hlavním vlákně, takže teď ho nikdo nekreslí,
     * a co už je zaznamenané ke kreslení, drží si v Skie vlastní referenci. Spoléhat na GC by
     * znamenalo desítky MB nativní paměti za vteřinu, o kterých halda neví.
     */
    private fun replaceImage(next: Image?) {
        val old = image
        image = next
        old?.close()
    }

    /** Tiká, dokud video chce hrát: pozice a čekání na data (fáze se z ní počítá v čase). */
    private fun ensureTicking() {
        if (ticker?.isActive == true || released) return
        ticker = scope.launch {
            while (isActive) {
                publish()
                if (!playWhenReady || ended || failure != null) break
                delay(TICK_MS)
            }
        }
    }

    /**
     * Zapíše stav z polí, která mění smyčka i povely. Pod zámkem: zápis z vlákna smyčky
     * a z hlavního vlákna by jinak mohl skončit starším stavem, a v pauze ho žádné tiknutí
     * neopraví.
     */
    private fun publish() = synchronized(mutableState) {
        if (released) return@synchronized
        mutableState.value = EngineState(
            positionMs = position,
            durationMs = duration,
            phase = phase(),
            playWhenReady = playWhenReady,
            aspectRatio = displayAspect,
            error = failure,
        )
    }

    private fun phase(): EnginePhase = when {
        failure != null -> EnginePhase.Failed
        source == null -> EnginePhase.Idle
        ended -> EnginePhase.Ended
        !ready -> EnginePhase.Buffering
        !playWhenReady -> EnginePhase.Paused
        awaitingMotion || stalled() -> EnginePhase.Buffering
        else -> EnginePhase.Playing
    }

    private fun stalled(): Boolean {
        val since = decodingSince
        return since != 0L && System.nanoTime() - since > STALL_MS * NANOS_PER_MS
    }

    /** Hotový soubor ([path]), nebo rozestavěný ([streaming]). */
    private class Source(val path: String?, val streaming: StreamingSource?, val options: LoadOptions) {
        /** Vstup pro každý dekodér zvlášť (obraz, zvuk); u streamování se společným zrušením. */
        fun input(cancelled: AtomicBoolean): () -> FfmpegInput = {
            if (streaming != null) FfmpegInput.Streaming(streaming, cancelled) else FfmpegInput.File(checkNotNull(path))
        }
    }

    private companion object {
        const val NO_SEEK = -1L
        const val NANOS_PER_MS = 1_000_000L

        /** O kolik smí snímek zaostat, než se časování srovná od něj (nebo se se zvukem zahodí). */
        const val RESYNC_MS = 250L

        /** Se zvukem: nejdelší doba bez nového snímku, když obraz nestíhá a snímky se zahazují. */
        const val MAX_DROP_MS = 250L

        /** Rytmus zápisu stavu za hraní (posuvník, čas, zápis do Rozkoukaných videí). */
        const val TICK_MS = 250L

        /** Dekodér čeká na snímek déle → čeká na data (stream za staženým úsekem). */
        const val STALL_MS = 400L
    }
}
