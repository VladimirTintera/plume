package eu.tintera.plume.video

import eu.tintera.plume.core.audio.VoiceSpeed
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.VideoQuality
import eu.tintera.plume.core.ui.UiText

/**
 * Co UI o hrajícím videu čte ([VideoSession.state]). Mění se jen po povelu nebo události
 * (rozběhnutí, výměna kvality, chyba), ne s každým tiknutím pozice — ta je v [VideoProgress].
 * Konzument si bere jen svůj kus (`state.map { it.scrub }.distinctUntilChanged()`).
 */
data class VideoState(
    /** Co dělá přehrávač (hraje, čeká, dohrál); „čeká na data" není „hraje". */
    val phase: EnginePhase = EnginePhase.Idle,
    /** Co je v přehrávači načtené (čekání, výměna kvality, čekání na celý soubor). */
    val load: VideoLoadState = VideoLoadState(),
    /** Kvality a ta, která hraje; `null`, dokud se neví (síť, stažený původní soubor). */
    val quality: PlayedQuality? = null,
    /** Video už opravdu hrálo (do té doby se točí čekání a pozice se nezapisuje). */
    val hasPlayed: Boolean = false,
    /** „Pokračuje od…": odkud video navázalo, dokud je nápověda vidět; `null` = není. */
    val resumedFromMs: Long? = null,
    /** Probíhající přetáčení; `null` = nepřetáčí se. */
    val scrub: VideoScrub? = null,
    /** Nastavená rychlost (pamatuje se pro všechna videa, [VideoSpeedStore]). */
    val speed: VoiceSpeed = VoiceSpeed.Normal,
    /** Drží se dvojnásobná rychlost ([VideoAction.Boost]); [speed] zůstává nastavená. */
    val boosting: Boolean = false,
    /** Je vidět ovládání (pravidla v [ControlsVisibility]: drží se při pauze a přetáčení). */
    val controlsVisible: Boolean = true,
    /** Kapitoly z časů v popisku zprávy ([videoChapters]); prázdné = video kapitoly nemá. */
    val chapters: List<VideoChapter> = emptyList(),
    /** Mapa storyboardu pro náhled přetáčení; `null` = video ho nemá, nebo se ještě čte. */
    val storyboard: StoryboardTiles? = null,
    /** Video nejde přehrát; `null` = v pořádku. */
    val failure: VideoFailure? = null,
    /** Co hlavní přehrávač hraje (náhled přetáčení čte týž soubor); `null` = ještě nic. */
    val source: EngineSource? = null,
) {
    val playing: Boolean get() = phase == EnginePhase.Playing

    /**
     * Točí se čekání: nic není načtené, mění se kvalita, nebo přehrávač čeká na data a video
     * ještě nehrálo. Čekání na celý soubor po neúspěšném streamu ukazuje UI zvlášť (průběh).
     */
    val waiting: Boolean
        get() = !load.loaded || load.swapping || (!hasPlayed && (phase == EnginePhase.Buffering || phase == EnginePhase.Idle))
}

/**
 * Přetáčení: [targetMs] kam se míří, [fromMs] odkud (pozice videa při prvním kroku — rozdíl je
 * posun, který náhled ukazuje, „−5:00"; od pozice V TU CHVÍLI by se měnil, jak video hraje dál).
 * [live] = tah prstem ([ScrubEvent.MoveTo]), jinak krokování s potvrzením.
 *
 * [chapter] a [frame] dopočítá session pro cíl (kapitola do náhledu, dlaždice storyboardu),
 * ať si je každá platforma nehledá sama.
 */
data class VideoScrub(
    val targetMs: Long,
    val fromMs: Long,
    val live: Boolean = false,
    val chapter: VideoChapter? = null,
    val frame: StoryboardFrame? = null,
) {
    /** Posun od místa, odkud se přetáčí („+0:30"). */
    val deltaMs: Long get() = targetMs - fromMs
}

/** Proč video nejde přehrát, když to víme (dochází místo); [message] `null` = obecná hláška. */
data class VideoFailure(val message: UiText? = null)

/**
 * Pozice, délka a soubor hrané kvality ([VideoSession.progress]): mění se ~4× za vteřinu
 * a se stahováním, proto zvlášť od [VideoState]. Sbírá ho jen to, co je ukazuje (posuvník,
 * čas, stažený úsek).
 */
data class VideoProgress(
    val positionMs: Long = 0,
    /** 0 = neznámá. */
    val durationMs: Long = 0,
    val file: FileState = FileState.Pending,
    /** Kapitola, ve které video právě je; `null` = video kapitoly nemá (nebo je před první). */
    val chapter: VideoChapter? = null,
    /**
     * Za jak dlouho skutečného času video dohraje při nastavené rychlosti („Konec 21:34");
     * `null` u videí pod minutu ([ENDS_AT_MIN_DURATION_MS]) — tam by údaj jen zabíral místo.
     */
    val remainingMs: Long? = null,
) {
    /** Přehraná část, 0..1. */
    val fraction: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    /** Kolik procent souboru je stažené (čekání na celý soubor). */
    val downloadedPercent: Int
        get() = ((file as? FileState.Downloading)?.progress ?: 0f).times(100).toInt().coerceIn(0, 100)
}

/**
 * Kvality jednoho videa a ta, která hraje: [options] od nejlepší (první je původní soubor),
 * [autoPick] co by vybrala automatika, [playing] co hraje podle volby [choice].
 */
data class PlayedQuality(
    val options: List<VideoQuality>,
    val autoPick: VideoQuality,
    val playing: VideoQuality,
    val choice: VideoQualityChoice,
) {
    /** Je z čeho vybírat (víc než jedna kvalita). */
    val choosable: Boolean get() = options.size > 1
}

/**
 * Kterou kvalitu hrát: automatika podle stropu sítě [maxLines] ([pickVideoQuality]), ruční
 * volba [choice] podle týchž pravidel.
 */
fun playedQuality(
    options: List<VideoQuality>,
    choice: VideoQualityChoice,
    maxLines: Int,
    originalDownloaded: Boolean,
): PlayedQuality {
    val auto = pickVideoQuality(options, VideoQualityChoice.Auto, maxLines, originalDownloaded)
    val playing = if (choice == VideoQualityChoice.Auto) auto else pickVideoQuality(options, choice, maxLines, originalDownloaded)
    return PlayedQuality(options, auto, playing, choice)
}

/** Od jaké délky má smysl ukazovat, kdy video dohraje ([VideoProgress.remainingMs]). */
const val ENDS_AT_MIN_DURATION_MS = 60_000L

/** Zbývající skutečný čas do konce při rychlosti [rate]; `null` u krátkých videí. */
internal fun remainingMs(positionMs: Long, durationMs: Long, rate: Float): Long? {
    if (durationMs < ENDS_AT_MIN_DURATION_MS) return null
    return ((durationMs - positionMs).coerceAtLeast(0) / rate).toLong()
}
