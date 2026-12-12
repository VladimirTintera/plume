package eu.tintera.plume.video

import co.touchlab.kermit.Logger
import eu.tintera.plume.core.audio.VoiceSpeed
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.VideoQuality
import eu.tintera.plume.core.video.StreamingSource
import eu.tintera.plume.core.video.VideoSource
import eu.tintera.plume.core.video.streamOriginalVideo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlin.time.TimeSource

private val logger = Logger.withTag("Video")

/** Rychlost podrženého 2× ([VideoAction.Boost]). */
private const val BOOST_RATE = 2f

/**
 * Co session potřebuje od platformy a aplikace. Jedna sada pro celé sledování; session se z ní
 * skládá pro každé video znovu.
 */
class VideoSessionDeps(
    val files: FileRepository,
    /** Pamatované pozice (Rozkoukaná videa); `null` = nepamatují se. */
    val positions: VideoPositionStore?,
    /** Id účtu (Uložené zprávy) pro Rozkoukaná videa; čte se až při zápisu pozice. */
    val accountId: () -> Long?,
    /**
     * Strop automatické kvality pro právě používanou síť (`AutoDownloadLimits.maxVideoLines`);
     * `null`, dokud se síť neozvala — do té doby se nehraje nic, ať se nezačne stahovat
     * kvalita, kterou automatika vzápětí vymění.
     */
    val maxVideoLines: Flow<Int?>,
    /** Ruční volba kvality; platí pro celé sledování (další videa z fronty), ne pro jedno video. */
    val qualityChoice: StateFlow<VideoQualityChoice>,
    /** Jak zařízení kvalitu dekóduje ([videoQualities]); na Androidu `mediaCodecVideoDecoder`. */
    val decoder: (VideoQuality) -> VideoDecoder,
    /** Scope přehrávače: v něm běží odběry a časovače session (zavření je zruší). */
    val scope: CoroutineScope,
    /** Kde dojede zrušení opuštěného stahování, i když je scope přehrávače už zrušený. */
    val cleanupScope: CoroutineScope,
    /** Před stahováním kvality: zkontrolovat volné místo (videa po sobě stáhnou i gigabajty). */
    val checkStorage: () -> Unit = {},
    /** Kde se pamatuje rychlost (pro všechna videa, i po zavření přehrávače). */
    val speed: VideoSpeedStore = MemoryVideoSpeedStore(),
    /** Odkud dočíst zprávu s videem kvůli kapitolám z popisku; `null` = bez kapitol. */
    val conversations: ConversationRepository? = null,
    /** Přečte textový soubor (mapa storyboardu, HLS seznam) mimo hlavní vlákno; `null` = bez storyboardu a HLS. */
    val readText: (suspend (path: String) -> String)? = null,
    /**
     * Smí se hrát rozestavěný soubor a jiná kvalita než původní. Mizející médium ne: odpočet
     * běží nad původním souborem a video nesmí hrát dřív, než se celé stáhne.
     */
    val streaming: Boolean = true,
    val timings: VideoTimings = VideoTimings.Default,
    val timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
)

/**
 * Jedno přehrávané video: VŠECHNA pravidla přehrávání pro všechny platformy (návrh
 * docs/navrh-video-prehravac.md, „Session"). UI čte [state] a [progress] a mění jen přes
 * [dispatch]; engine ([VideoEngine]) jen hraje a hlásí.
 *
 * - **Kvalita a soubor**: vybere kvalitu ([playedQuality]: síť, ruční volba, stažený původní
 *   soubor), odebírá její soubor a předá ho načítání ([VideoLoadController]); opuštěná kvalita
 *   i zavřené video se přestanou stahovat (odběr `files.file` stahování spustil a sám ho
 *   nezruší — televize mívají kolem 8 GB).
 * - **Stav přehrávače**: pozice a Rozkoukaná videa ([VideoProgressRecorder]), dohrání a chyba
 *   na PŘECHODU fáze (jednou, ne s každým tiknutím), stream, který se nerozběhl, přejde na
 *   čekání na celý soubor.
 * - **Přetáčení** s potvrzením i živě ([ScrubEvent]), skoky, „Pokračuje od…", a k cíli
 *   přetáčení kapitola a dlaždice storyboardu.
 * - **Rychlost** (pamatovaná pro všechna videa, [VideoSpeedStore]) a podržené 2×.
 * - **Ovládání**: kdy je vidět a kdy zmizí ([ControlsVisibility]).
 * - **Kapitoly** z popisku zprávy a **storyboard** (mapa dlaždic), oboje dočtené na pozadí.
 *
 * Engine bývá jeden pro víc videí po sobě (fronta televize): kdo video mění, starou session
 * zavře ([close]) a engine vyprázdní dřív, než založí novou — nová tak nevidí dohrání starého.
 *
 * [onEnded] je háček platformy na dohrání (odpočet dalšího videa, dokud fronta není v session);
 * během přetáčení se nevolá, to by OK místo skoku na cíl pustilo další video.
 *
 * [localPath] je hotový soubor na disku (video ve sdílení, náhled přílohy před odesláním): hraje
 * se rovnou, bez kvalit a stahování; [video] pak nese jen rozměry a délku ([localVideo]).
 */
class VideoSession(
    private val engine: VideoEngine,
    val video: MessageMedia.Video,
    private val chatId: Long,
    private val messageId: Long,
    private val deps: VideoSessionDeps,
    private val host: VideoHost = VideoHost {},
    /** Čas z odkazu ve zprávě (výslovná žádost má přednost před pamatovanou pozicí). */
    linkStartMs: Long = 0,
    private val onEnded: () -> Unit = {},
    private val localPath: String? = null,
) {
    private val timings = deps.timings
    private val job = SupervisorJob(deps.scope.coroutineContext[Job])
    private val scope = deps.scope + job
    private val clock = deps.timeSource.markNow()

    /** Pamatovaná pozice (i z jiného zařízení); `null` = video se nesledovalo. */
    private val rememberedMs: Long? = video.positionKey?.let { key -> deps.positions?.of(key)?.positionMs }

    private val recorder = VideoProgressRecorder(
        store = deps.positions,
        key = video.positionKey,
        source = { deps.accountId()?.let { VideoSource(it, chatId, messageId) } },
        initialDurationMs = video.durationSeconds * 1000L,
    )
    private val loader = VideoLoadController(
        sink = RecordingSink(EngineVideoSink(engine)),
        startMs = videoStartMs(linkStartMs = linkStartMs, rememberedMs = rememberedMs, senderStartSeconds = video.startSeconds),
    )
    private val qualityOptions =
        if (deps.streaming) videoQualities(video.original, video.alternatives, deps.decoder) else listOf(video.original)
    private val capabilities = engine.capabilities

    private var quality: PlayedQuality? = null
    private var source: EngineSource? = null

    /** Ztlumení z [VideoAction.SetMuted]; `null` = nikdo o něm nerozhodl a engine se nechá být. */
    private var muted: Boolean? = null
    private var resumeHint = resumedFromMs(linkStartMs, rememberedMs) != null
    private var scrub: VideoScrub? = null
    private var scrubIdle: Job? = null

    /** Přehrávač jde při živém tahu za prstem (režim přetáčení); se storyboardem ne. */
    private var scrubFollows = false
    private var boosting = false
    private var speed: VoiceSpeed = deps.speed.speed.value
    private val controls = ControlsVisibility(scope, timings.controlsHideMs, onChange = ::publish)
    private val chapters = MutableStateFlow<List<VideoChapter>>(emptyList())
    private var storyboard: StoryboardTiles? = null
    private val speedFlow = MutableStateFlow(speed)
    private var failure: VideoFailure? = null
    private var closed = false

    /** Soubor hrané kvality a co znovu načíst po streamu, který se nerozběhl. */
    private var chosenFileId: Int? = null
    private var reload: (suspend () -> Unit)? = null
    private val file = MutableStateFlow<FileState>(FileState.Pending)

    private val mutableState = MutableStateFlow(VideoState())

    /** Co UI čte; mění se po povelu nebo události, ne s tiknutím pozice. */
    val state: StateFlow<VideoState> = mutableState.asStateFlow()

    /** Pozice, délka a soubor: ~4× za vteřinu a se stahováním. */
    val progress: StateFlow<VideoProgress> = combine(recorder.progress, file, chapters, speedFlow) { played, current, list, rate ->
        VideoProgress(
            positionMs = played.positionMs,
            durationMs = played.durationMs,
            file = current,
            chapter = list.chapterAt(played.positionMs),
            remainingMs = remainingMs(played.positionMs, played.durationMs, rate.rate),
        )
    }.stateIn(scope, SharingStarted.Eagerly, VideoProgress(durationMs = recorder.progress.value.durationMs))

    init {
        engine.setSpeed(speed.rate)
        publish()
        scope.launch { followEngine() }
        if (localPath != null) playLocal(localPath) else scope.launch { followQuality() }
        scope.launch { followSpeed() }
        scope.launch { loadChapters() }
        scope.launch { loadStoryboardMap() }
        if (resumeHint) scope.launch { hideResumeHint() }
    }

    /** Povel od UI. */
    fun dispatch(action: VideoAction) {
        if (closed) return
        when (action) {
            VideoAction.TogglePlay -> togglePlay()
            VideoAction.Play -> engine.play()
            VideoAction.Pause -> engine.pause()
            is VideoAction.SeekBy -> {
                val from = scrub?.targetMs ?: currentMs()
                endScrub()
                seek(from + action.steps * if (action.fine) timings.fineSeekStepMs else timings.seekStepMs)
            }
            is VideoAction.SeekTo -> {
                endScrub()
                seek(action.positionMs)
            }
            is VideoAction.SeekToFraction -> {
                val duration = recorder.progress.value.durationMs
                if (duration > 0) {
                    endScrub()
                    seek((duration * action.fraction.coerceIn(0f, 1f)).toLong())
                }
            }
            is VideoAction.Scrub -> scrub(action.event)
            VideoAction.FromBeginning -> {
                endScrub()
                seek(0)
                resumeHint = false
            }
            is VideoAction.Boost -> boost(action.held)
            is VideoAction.SetSpeed -> changeSpeed(action.speed)
            VideoAction.CycleSpeed -> changeSpeed(speed.next())
            is VideoAction.StepSpeed -> changeSpeed(speed.step(action.faster))
            VideoAction.ShowControls -> controls.touch()
            VideoAction.HideControls -> controls.hide()
            is VideoAction.HoldControls -> controls.hold(action.held)
            is VideoAction.SetMuted -> {
                muted = action.muted
                engine.setMuted(action.muted)
            }
            is VideoAction.Host -> {
                when (action.command) {
                    HostCommand.EnterPip, HostCommand.Minimize -> {
                        endScrub()
                        resumeHint = false
                    }
                    HostCommand.Restore, HostCommand.Fullscreen -> Unit
                }
                host.perform(action.command)
            }
        }
        publish()
    }

    /** Zapíše pozici (odchod aplikace do pozadí). */
    fun save() {
        recorder.save()
    }

    /**
     * Konec session (další video, zavření přehrávače): pozice se zapíše, odběry a časovače
     * skončí a soubor, který se ještě stahuje, se přestane stahovat. Engine zůstává volajícímu.
     */
    fun close() {
        if (closed) return
        closed = true
        recorder.save()
        if (scrub?.live == true && scrubFollows) engine.setScrubbing(false)
        // Engine bývá sdílený s dalším videem: to nemá začít na 2×.
        if (boosting) engine.setSpeed(speed.rate)
        job.cancel()
        chosenFileId?.let(::abandon)
    }

    private fun togglePlay() {
        val phase = engine.state.value.phase
        if (phase == EnginePhase.Ended) seek(0)
        if (phase == EnginePhase.Playing) engine.pause() else engine.play()
    }

    private fun boost(held: Boolean) {
        if (held == boosting) return
        boosting = held
        engine.setSpeed(if (held) BOOST_RATE else speed.rate)
    }

    /** Rychlost platí hned (úložiště může zapisovat na pozadí) a pamatuje se pro další videa. */
    private fun changeSpeed(value: VoiceSpeed) {
        applySpeed(value)
        deps.speed.set(value)
    }

    private fun applySpeed(value: VoiceSpeed) {
        speed = value
        speedFlow.value = value
        // Podržené 2× zůstává; nastavená rychlost se projeví po puštění.
        if (!boosting) engine.setSpeed(value.rate)
    }

    /** Rychlost změněná jinde (jiné zařízení přes synchronizaci nastavení, druhý přehrávač). */
    private suspend fun followSpeed() {
        deps.speed.speed.collect { value ->
            if (value != speed) {
                applySpeed(value)
                publish()
            }
        }
    }

    private suspend fun loadChapters() {
        val conversations = deps.conversations ?: return
        val message = conversations.message(chatId, messageId).getOrNull() ?: return
        chapters.value = videoChapters(message.text, message.entities, video.durationSeconds * 1000L)
        publish()
    }

    private suspend fun loadStoryboardMap() {
        val map = video.storyboard ?: return
        val readText = deps.readText ?: return
        storyboard = loadStoryboard(deps.files, map, readText) ?: return
        publish()
    }

    private fun scrub(event: ScrubEvent) {
        val current = scrub
        val from = current?.fromMs ?: currentMs()
        when (event) {
            is ScrubEvent.Step -> {
                val step = if (event.repeatCount >= timings.fastScrubAfterRepeats) timings.fastScrubStepMs else timings.seekStepMs
                val target = (current?.targetMs ?: from) + if (event.forward) step else -step
                scrub = VideoScrub(clamp(target), from)
                restartScrubIdle()
            }
            is ScrubEvent.ToTenth -> {
                val duration = recorder.progress.value.durationMs
                if (duration <= 0) return
                scrub = VideoScrub(duration * event.tenth.coerceIn(0, 9) / 10, from)
                restartScrubIdle()
            }
            is ScrubEvent.MoveTo -> {
                if (current?.live != true) {
                    // Se storyboardem ukazuje místo pod prstem dlaždice a přehrávač stojí, kde je.
                    scrubFollows = capabilities.liveScrub && storyboard == null
                    if (scrubFollows) engine.setScrubbing(true)
                }
                scrubIdle?.cancel()
                val target = clamp(event.positionMs)
                scrub = VideoScrub(target, from, live = true)
                // Jen ve staženém úseku: mimo něj by si stream přesunul stahování na místo, přes
                // které prst jen přejíždí, a obraz by stejně čekal na data. Zůstane poslední snímek.
                if (scrubFollows && downloadedAt(target)) engine.seekTo(target)
            }
            ScrubEvent.Commit -> {
                val target = current?.targetMs ?: return
                endScrub()
                seek(target)
            }
            ScrubEvent.Cancel -> {
                if (current == null) return
                endScrub()
                // Živý tah už video posunul: zrušení ho vrátí, odkud tah začal.
                if (current.live && scrubFollows) engine.seekTo(current.fromMs)
            }
        }
    }

    private fun restartScrubIdle() {
        scrubIdle?.cancel()
        scrubIdle = scope.launch {
            delay(timings.scrubIdleCancelMs)
            endScrub()
            publish()
        }
    }

    private fun endScrub() {
        val ended = scrub ?: return
        scrub = null
        scrubIdle?.cancel()
        if (ended.live && scrubFollows) engine.setScrubbing(false)
    }

    private fun seek(positionMs: Long) {
        val target = clamp(positionMs)
        engine.seekTo(target)
        recorder.onSeek(target)
    }

    private fun downloadedAt(positionMs: Long): Boolean {
        val duration = recorder.progress.value.durationMs
        return duration > 0 && bufferedSpan(file.value)?.contains(positionMs.toFloat() / duration) == true
    }

    private fun currentMs(): Long = engine.position().coerceAtLeast(0)

    private fun clamp(positionMs: Long): Long {
        val duration = recorder.progress.value.durationMs
        return positionMs.coerceIn(0, if (duration > 0) duration else Long.MAX_VALUE)
    }

    /**
     * Co se s videem v přehrávači děje: pozice a její zápisy, výměna kvality dohraná, dohrání
     * a chyba. Dohrání a chyba se vyřídí jednou na přechodu fáze; druhá chyba (celý soubor po
     * streamu) má jinou výjimku, takže se pozná, i kdyby se „čeká na data" mezi nimi ztratilo.
     */
    private suspend fun followEngine() {
        var previous: EnginePhase? = null
        var previousError: Throwable? = null
        engine.state.collect { engineState ->
            recorder.onTick(engineState.positionMs, engineState.durationMs, engineState.playing, clock.elapsedNow().inWholeMilliseconds)
            val phase = engineState.phase
            // Ne jen na přechodu: stav se slučuje a mezikrok „čeká na data" po rychlém načtení
            // nemusí dojít.
            if (phase == EnginePhase.Playing || phase == EnginePhase.Paused) loader.onSwapSettled()
            // Po chybě přehrávače zkusí Přehrát zdroj znovu ([VideoEngine.play]); rozběhnuté video chybu nemá.
            if (phase == EnginePhase.Playing && file.value !is FileState.Failed) failure = null
            val sameEvent = phase == previous && (phase != EnginePhase.Failed || engineState.error === previousError)
            previous = phase
            previousError = engineState.error
            if (!sameEvent) {
                when (phase) {
                    EnginePhase.Ended -> {
                        // Dohrané se zapomene (příště od začátku).
                        recorder.onEnded()
                        if (scrub == null) onEnded()
                    }
                    EnginePhase.Failed -> onFailed(engineState.error)
                    EnginePhase.Idle, EnginePhase.Buffering, EnginePhase.Playing, EnginePhase.Paused -> Unit
                }
            }
            publish()
        }
    }

    /**
     * Stream, který se nerozběhl, přejde na čekání na celý soubor (rozhodne
     * [VideoLoadController.onPlaybackFailed]) a znovu se načte z toho, co o souboru víme teď
     * (mohl být už hotový, další změna by nepřišla). Jinak je to chyba.
     */
    private fun onFailed(error: Throwable?) {
        if (loader.onPlaybackFailed(hasPlayed = recorder.hasPlayed.value)) {
            logger.w(error) { "Video ${video.fileId} (soubor $chosenFileId): stream se nerozběhl, čeká se na celý soubor." }
            reload?.let { scope.launch { it() } }
            return
        }
        logger.w(error) { "Video ${video.fileId} (soubor $chosenFileId) nejde přehrát." }
        failure = VideoFailure()
    }

    /** Kvalita podle sítě a volby; s jinou kvalitou se odebírá jiný soubor. */
    private suspend fun followQuality() {
        flow {
            val originalDownloaded = deps.files.observe(video.fileId).first() is FileState.Ready
            // Přepočítané kvality jsou fragmentované MP4; kde je engine streamovat neumí (desktop), čekalo by se na celé.
            val convertedStreams = capabilities.streaming && capabilities.fragmentedStreaming
            emitAll(
                combine(deps.maxVideoLines, deps.qualityChoice) { lines, choice ->
                    lines?.let { playedQuality(qualityOptions, choice, it, originalDownloaded, convertedStreams) }
                },
            )
        }
            .distinctUntilChanged()
            .onEach {
                quality = it
                publish()
            }
            .map { it?.playing }
            .distinctUntilChanged()
            .collectLatest { chosen -> if (chosen != null) play(chosen) }
    }

    /** Odebírá soubor kvality [chosen] a předává ho načítání (i během hraní: stream z něj čte stažený úsek). */
    private suspend fun play(chosen: VideoQuality) {
        val fileId = chosen.fileId
        chosenFileId?.takeIf { it != fileId }?.let(::abandon)
        chosenFileId = fileId
        deps.checkStorage()
        file.value = FileState.Pending
        logger.i {
            "Video ${video.fileId}: hraje ${chosen.lines}p ${chosen.codec ?: "původní"} (soubor $fileId, " +
                "kvalit ${quality?.options?.size}, volba ${quality?.choice})"
        }
        /*
         * Původní soubor se streamuje s `supportsStreaming` od serveru, nebo je-li to MP4 / MOV
         * ([streamOriginalVideo]). Přepočítanou kvalitu (fragmentované MP4) vyrábí server pro
         * streamování, takže vždycky, kde to engine umí — iOS jen přes HLS seznam.
         */
        val streamable = deps.streaming && capabilities.streaming &&
            if (chosen.isOriginal) streamOriginalVideo(video.supportsStreaming, video.mimeType) else capabilities.fragmentedStreaming
        val playlist = chosen.hlsFileId?.takeIf { !chosen.isOriginal && capabilities.fragmentedNeedsHls }
            ?.let { id -> suspend { readPlaylist(id) } }
        reload = { load(fileId, file.value, streamable, playlist) }
        deps.files.file(fileId).collect { current ->
            file.value = current
            load(fileId, current, streamable, playlist)
        }
    }

    /** HLS seznam přepočítané kvality (stahuje se souběžně s videem); `null`, když nejde stáhnout ani přečíst. */
    private suspend fun readPlaylist(fileId: Int): String? {
        val read = deps.readText ?: return null
        val ready = deps.files.file(fileId).first { it is FileState.Ready || it is FileState.Failed } as? FileState.Ready
            ?: return null
        return runCatching { read(ready.path) }
            .onFailure { logger.w(it) { "Seznam HLS $fileId nejde přečíst." } }
            .getOrNull()
    }

    /** Soubor na disku ([localPath]): bez kvalit a stahování, hned do přehrávače. */
    private fun playLocal(path: String) {
        file.value = FileState.Ready(path)
        scope.launch { loader.update(VideoSourceInput(key = path, file = FileState.Ready(path), streamable = false)) }
    }

    private suspend fun load(fileId: Int, current: FileState, streamable: Boolean, playlist: (suspend () -> String?)?) {
        if (current is FileState.Failed) {
            // I uprostřed přehrávání: stahování zastavené kvůli místu by jinak dohrálo jen to,
            // co je na disku, a zaseklo se bez vysvětlení.
            failure = VideoFailure(current.message)
            engine.pause()
            publish()
            return
        }
        loader.update(
            VideoSourceInput(
                key = fileId,
                file = current,
                streamable = streamable,
                requestFrom = { offset -> scope.launch { deps.files.downloadFrom(fileId, offset) } },
                hlsPlaylist = playlist,
            ),
        )
        publish()
    }

    /** Zastaví stahování souboru, který už nikdo nehraje. */
    private fun abandon(fileId: Int) {
        deps.cleanupScope.launch {
            if (deps.files.observe(fileId).first() is FileState.Downloading) deps.files.cancelDownload(fileId)
        }
    }

    /** „Pokračuje od…" běží od rozběhnutí, ne od otevření. */
    private suspend fun hideResumeHint() {
        recorder.hasPlayed.first { it }
        delay(timings.resumeHintMs)
        resumeHint = false
        publish()
    }

    private fun publish() {
        if (closed) return
        val hasPlayed = recorder.hasPlayed.value
        val phase = engine.state.value.phase
        val chapterList = chapters.value
        val currentScrub = scrub
        mutableState.value = VideoState(
            phase = phase,
            load = loader.state.value,
            quality = quality,
            hasPlayed = hasPlayed,
            resumedFromMs = rememberedMs?.takeIf { resumeHint && hasPlayed },
            scrub = currentScrub?.copy(
                chapter = chapterList.chapterAt(currentScrub.targetMs),
                frame = storyboard?.frames?.frameAt(currentScrub.targetMs),
            ),
            speed = speed,
            boosting = boosting,
            controlsVisible = controls.visible(pinnedByPlayback = phase != EnginePhase.Playing || currentScrub != null),
            chapters = chapterList,
            storyboard = storyboard,
            failure = failure,
            source = source,
            aspectRatio = engine.state.value.aspectRatio?.takeIf { it.isFinite() && it > 0f },
        )
    }

    /** Přehrávač, jak ho vidí načítání: poznamená si, co se načetlo (náhled přetáčení čte totéž). */
    private inner class RecordingSink(private val sink: VideoSink) : VideoSink by sink {
        override fun loadFile(path: String) {
            source = EngineSource.File(path)
            sink.loadFile(path)
            muted?.let(engine::setMuted)
        }

        override fun loadStream(source: StreamingSource) {
            this@VideoSession.source = EngineSource.Stream(source)
            sink.loadStream(source)
            muted?.let(engine::setMuted)
        }
    }
}

/**
 * Popis videa ze souboru na disku pro [VideoSession] s `localPath` (sdílení, náhled přílohy):
 * jen rozměry a délka. Id souboru nemá ([NO_FILE_ID]) a session se na soubor v TDLib neptá.
 */
fun localVideo(width: Int, height: Int, durationSeconds: Int): MessageMedia.Video =
    MessageMedia.Video(fileId = NO_FILE_ID, thumbnailFileId = null, width = width, height = height, durationSeconds = durationSeconds)

/** Id souboru videa, které v TDLib není ([localVideo]). */
const val NO_FILE_ID = 0
