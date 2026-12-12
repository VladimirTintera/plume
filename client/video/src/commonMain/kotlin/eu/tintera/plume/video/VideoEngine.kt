package eu.tintera.plume.video

import eu.tintera.plume.core.video.StreamingSource
import kotlinx.coroutines.flow.StateFlow

/**
 * Přehrávač videa platformy (ExoPlayer, AVPlayer, FFmpeg): **jen hraje a hlásí, co se děje**,
 * nerozhoduje nic. Co se stane po dohrání, po chybě nebo po skoku, je ve společné logice nad ním
 * ([VideoSession]; viz docs/navrh-video-prehravac.md, „Engine").
 *
 * Co povely znamenají, je **smlouva pro všechny enginy**, ne vlastnost jednoho přehrávače
 * (hlídá ji `VideoEngineContract`): [play] po dohrání hraje od začátku a po chybě zdroj otevře
 * znovu a pokračuje z místa chyby; [setSpeed] platí i v pauze; [EnginePhase.Playing] je jen
 * běžící obraz. Dřív to každá platforma dělala jinak (iOS a desktop po chybě od začátku,
 * „hraje" na desktopu už před prvním snímkem).
 *
 * Volá se z hlavního vlákna. Stav ([state]) píše engine SÁM — na událostech přehrávače a dokud
 * hraje, i tiknutím, protože pozici přehrávače neohlašují; ostatní vrstvy ho jen čtou. Dřív měl
 * každý povrch vlastní smyčku čtení stavu s jiným rytmem.
 */
interface VideoEngine {
    /** Co přehrávač právě dělá; mění se jen událostí nebo tiknutím, ne čtením. */
    val state: StateFlow<EngineState>

    val capabilities: EngineCapabilities

    /**
     * Přesná pozice TEĎ (ms). [EngineState.positionMs] je z posledního tiknutí; tohle je pro
     * chvíle, kdy na pár stovkách milisekund záleží (výměna kvality, Předchozí do 3 s).
     */
    fun position(): Long

    /** Načte a připraví zdroj; hned po něm se smí skočit. Předchozí zdroj zahodí. */
    fun load(source: EngineSource, options: LoadOptions = LoadOptions())

    /** Zahodí zdroj (stav [EnginePhase.Idle]); přehrávač zůstává pro další [load]. */
    fun unload()

    /**
     * Hrát, jakmile to půjde (i před [load]: zdroj se po načtení rozběhne sám). Dohrané video
     * hraje od začátku, po chybě se zdroj otevře znovu a pokračuje z místa chyby (soubor mohl
     * mezitím dorazit celý). Systém ho smí odmítnout (Android: fokus zvuku za hovoru) — pak
     * engine stojí dál.
     */
    fun play()

    fun pause()

    fun seekTo(positionMs: Long)

    /** Rychlost; platí HNED, i v pauze — kontrakt enginu, ne vlastnost jedné platformy. */
    fun setSpeed(rate: Float)

    /** Ztlumení; zvuk videa zůstává „hrající" (fokus zvuku se nevrací). */
    fun setMuted(muted: Boolean)

    /** Režim přetáčení (dekóduje jen potřebné snímky); jen s [EngineCapabilities.liveScrub]. */
    fun setScrubbing(enabled: Boolean)

    /** Uvolní přehrávač; potom se už nevolá nic. */
    fun release()
}

/** Jak zdroj hrát. */
data class LoadOptions(
    /** Dohrané pustit znovu (GIF, tichá smyčka kolečka); [EnginePhase.Ended] pak nepřijde. */
    val loop: Boolean = false,
    /**
     * Obsah bez zvuku (GIF): ztlumený a **na zvuk systému nesahá** — nežádá o fokus ani
     * zvukovou relaci a nezastaví se po vytažení sluchátek. Nemá co ztišit hudbu uživatele.
     * [VideoEngine.setMuted] je jiná věc: ztlumí hrající video, které fokus drží dál.
     */
    val silent: Boolean = false,
)

/** Co přehrávač hraje. */
sealed interface EngineSource {
    /** Hotový soubor na disku. */
    data class File(val path: String) : EngineSource

    /** Rozestavěný soubor TDLib: zdroj čeká na data a přesouvá stahování ([StreamingSource]). */
    data class Stream(val source: StreamingSource) : EngineSource
}

/**
 * Fáze přehrávače — na každé platformě znamená totéž. Dřív vracel každý přehrávač vlastní
 * `isPlaying` (Android: obraz běží, desktop: chce hrát, iOS: rychlost není nula) a společná
 * logika si je vykládala po svém.
 */
enum class EnginePhase {
    /** Bez zdroje, nebo ještě nepřipravený. */
    Idle,

    /** Čeká na data (start, skok, stream za staženým úsekem). Obraz NEběží. */
    Buffering,

    /** Obraz běží. */
    Playing,

    /** Připravený, ale stojí (pauza, nebo ho zastavila ztráta fokusu zvuku). */
    Paused,

    /** Dohrál. */
    Ended,

    /** Chyba; další [VideoEngine.load] začne znovu. */
    Failed,
}

/** Snímek stavu přehrávače. */
data class EngineState(
    val positionMs: Long = 0,
    /** Délka; 0 = neznámá. */
    val durationMs: Long = 0,
    val phase: EnginePhase = EnginePhase.Idle,
    /** Chce hrát (po `play()`), i když zrovna čeká na data. */
    val playWhenReady: Boolean = false,
    /** Poměr stran obrazu; `null`, dokud ho přehrávač nezná. */
    val aspectRatio: Float? = null,
    /** Chyba při [EnginePhase.Failed] (do logu, uživateli se nevypisuje). */
    val error: Throwable? = null,
) {
    val playing: Boolean get() = phase == EnginePhase.Playing
}

/** Co engine platformy umí; společná logika podle toho nabízí funkce. */
data class EngineCapabilities(
    /** Umí hrát rozestavěný soubor (stream nad souborem TDLib). */
    val streaming: Boolean,
    /** Umí streamovat i fragmentované MP4 (přepočítané kvality od serveru). */
    val fragmentedStreaming: Boolean,
    /** Fragmentované MP4 streamuje jen přes HLS seznam (iOS). */
    val fragmentedNeedsHls: Boolean,
    /** Umí režim přetáčení s náhledem v hlavním přehrávači ([VideoEngine.setScrubbing]). */
    val liveScrub: Boolean,
)

/**
 * Engine jako [VideoSink] pro [VideoLoadController]: dokud telefon načítá do svého
 * `VideoPlayer`, žije logika načítání nad tímto rozhraním. „Hraje" je [EnginePhase.Playing] —
 * při výměně kvality se tak pokračuje jen u videa, kterému běžel obraz.
 */
class EngineVideoSink(private val engine: VideoEngine) : VideoSink {
    override val positionMs: Long get() = engine.position()
    override val isPlaying: Boolean get() = engine.state.value.playing

    override fun loadFile(path: String) = engine.load(EngineSource.File(path))

    override fun loadStream(source: StreamingSource) = engine.load(EngineSource.Stream(source))

    override fun seekTo(positionMs: Long) = engine.seekTo(positionMs)

    override fun play() = engine.play()
}
