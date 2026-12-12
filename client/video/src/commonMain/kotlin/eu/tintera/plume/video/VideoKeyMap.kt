package eu.tintera.plume.video

/**
 * Logická klávesa přehrávače. Platforma převede své kódy kláves (ovladač televize, klávesnice
 * telefonu a desktopu) na [VideoKey] a co z ní plyne, rozhodne JEDNA tabulka [videoKeyCommands]
 * (návrh `docs/navrh-video-prehravac.md`, kroky 4 a 7).
 */
sealed interface VideoKey {
    /** OK / Enter: potvrdí, co je zrovna otevřené (cíl přetáčení, odpočet, „Od začátku"), jinak přepne přehrávání. */
    data object Ok : VideoKey

    /**
     * OK podržené (ovladač televize: první opakování stisku). Hrající video zrychlí na 2×
     * ([VideoAction.Boost]) do [OkRelease]; jinak nic a puštění platí jako [Ok].
     */
    data object OkHold : VideoKey

    /** Puštění podrženého OK: zrychlení skončí. */
    data object OkRelease : VideoKey

    /** Mezerník: přepne přehrávání jako OK, ale nic nepotvrzuje. */
    data object Space : VideoKey

    data object Back : VideoKey

    data object Up : VideoKey

    data object Down : VideoKey

    /** Šipka do strany; [repeatCount] podržené klávesy zrychlí přetáčení ([ScrubEvent.Step]). */
    data class Left(val repeatCount: Int = 0) : VideoKey

    data class Right(val repeatCount: Int = 0) : VideoKey

    /** Číslice 0–9: cíl přetáčení na desetinu délky. */
    data class Digit(val digit: Int) : VideoKey

    /** J a L jako na YouTube: o krok zpět a vpřed. */
    data object J : VideoKey

    data object L : VideoKey

    /** `>` a `<`: rychlost o stupeň. */
    data object Faster : VideoKey

    data object Slower : VideoKey

    // Tlačítka médií (ovladač, klávesnice, sluchátka): fungují i se zmenšeným přehrávačem.
    data object PlayPause : VideoKey

    data object Play : VideoKey

    data object Pause : VideoKey

    data object Rewind : VideoKey

    data object FastForward : VideoKey

    data object Next : VideoKey

    data object Previous : VideoKey

    /** Klávesa, kterou přehrávač nezná: jen ukáže ovládání a zruší odpočet, nespotřebuje se. */
    data object Other : VideoKey

    /** Tlačítko médií, které zmenšený přehrávač obsluhuje dál (ostatní klávesy patří aplikaci). */
    val isMedia: Boolean
        get() = this == PlayPause || this == Play || this == Pause || this == Rewind ||
            this == FastForward || this == Next || this == Previous
}

/** Co klávesa udělá: povel session, frontě, nebo rozhraní přehrávače. */
sealed interface PlayerCommand {
    /** Povel hrajícímu videu. */
    data class Session(val action: VideoAction) : PlayerCommand

    /** Další video z fronty (i cíl odpočtu). */
    data object Next : PlayerCommand

    /** Předchozí video, nebo hrající od začátku ([VideoQueue.previous]). */
    data object Previous : PlayerCommand

    /** Pustit cíl odpočtu hned. */
    data object PlayUpNext : PlayerCommand

    data object CancelUpNext : PlayerCommand

    /** Výběr kvality. */
    data object OpenQuality : PlayerCommand

    /** Řada akcí pod lištou (Předchozí, Rychlost, Zmenšit…). */
    data object OpenActions : PlayerCommand

    data object CloseActions : PlayerCommand
}

/** Výsledek klávesy: povely v pořadí a jestli klávesu přehrávač spotřeboval. */
data class VideoKeyResult(val commands: List<PlayerCommand>, val consumed: Boolean)

/** Co tabulka potřebuje vědět o přehrávači v okamžiku stisku (PŘED povely z něj). */
data class VideoKeyContext(
    /** Stav hrajícího videa před stiskem; z něj i to, jestli bylo vidět ovládání. */
    val state: VideoState,
    /** Běží odpočet dalšího videa. */
    val upNextRunning: Boolean = false,
    /** Fronta má kam pokračovat ([VideoQueue.upcoming]). */
    val hasNext: Boolean = false,
    /** Přehrávač je zmenšený do rohu: bere jen OK a tlačítka médií. */
    val minimized: Boolean = false,
    /** Je otevřená řada akcí: šipky do strany a OK patří jejím tlačítkům. */
    val actionsOpen: Boolean = false,
    /** Kvalitu jde vybrat ručně (šipka nahoru otevře výběr). */
    val canChooseQuality: Boolean = false,
    /** Co dělají šipky do strany a číslice ([SeekKeys]). */
    val seekKeys: SeekKeys = SeekKeys.Scrub,
)

/**
 * Šipky do strany a číslice: ovladač televize přetáčí s potvrzením, klávesnice telefonu
 * a desktopu skáče hned (jako YouTube).
 */
enum class SeekKeys {
    /** Cíl přetáčení, skočí se až na OK ([ScrubEvent.Step], [ScrubEvent.ToTenth]). */
    Scrub,

    /**
     * Šipka skočí o [VideoTimings.fineSeekStepMs], číslice na desetinu délky — hned. Kde šipky
     * listují (prohlížeč, dokud se dá listovat i tahem), je platforma jako [VideoKey] nepošle.
     */
    Jump,
}

/**
 * Tabulka kláves přehrávače (dřív `handlePlayerKey` na televizi). Pořadí pravidel je pořadí
 * priorit:
 *
 * 1. Každý stisk ukáže ovládání ([VideoAction.ShowControls]); první OK při schovaném ovládání
 *    ho JEN ukáže (pozastavené video přepne hned), jako u systémových přehrávačů.
 * 2. Zmenšený přehrávač: OK ho vrátí přes celou obrazovku, tlačítka médií fungují, ostatní
 *    klávesy patří aplikaci pod ním.
 * 3. Otevřená řada akcí: Zpět a nahoru ji zavřou, dolů nic, šipky do strany a OK patří jejím
 *    tlačítkům (nespotřebují se).
 * 4. Předchozí a Další jdou do fronty (Předchozí zruší přetáčení).
 * 5. OK potvrdí cíl přetáčení — před odpočtem i „Od začátku", ty během přetáčení nejsou vidět.
 * 6. Během odpočtu OK pustí další video; cokoli jiného odpočet zruší a udělá, co dělá vždycky.
 * 7. Během „Pokračuje od…" OK pustí video od začátku.
 * 8. Podržené OK zrychlí hrající video na 2× ([VideoKey.OkHold]), puštění vrátí rychlost; ovládání
 *    se kvůli tomu neukazuje. Ověřuje se tu, ne v platformě, kdy podržení zrychlit smí.
 * 9. Zbytek: přehrávání, skoky ±10 s (přetáčení, J a L), cíl přetáčení šipkami a číslicemi
 *    (na klávesnici telefonu a desktopu skok hned, [SeekKeys]), rychlost, nahoru výběr kvality,
 *    dolů řada akcí.
 */
fun videoKeyCommands(key: VideoKey, context: VideoKeyContext): VideoKeyResult {
    holdCommands(key, context)?.let { return it }
    val commands = mutableListOf<PlayerCommand>(PlayerCommand.Session(VideoAction.ShowControls))
    fun done(vararg more: PlayerCommand) = VideoKeyResult(commands + more, consumed = true)
    val notMine = VideoKeyResult(commands, consumed = false)
    val state = context.state

    if (context.minimized) {
        if (key == VideoKey.Ok) return done(PlayerCommand.Session(VideoAction.Host(HostCommand.Restore)))
        if (!key.isMedia) return notMine
    }
    if (context.actionsOpen) {
        when (key) {
            VideoKey.Back, VideoKey.Up -> return done(PlayerCommand.CloseActions)
            VideoKey.Down -> return done()
            is VideoKey.Left, is VideoKey.Right, VideoKey.Ok -> return notMine
            else -> Unit
        }
    }
    if (key == VideoKey.Previous) return done(PlayerCommand.Session(VideoAction.Scrub(ScrubEvent.Cancel)), PlayerCommand.Previous)
    if (key == VideoKey.Next && context.hasNext) return done(PlayerCommand.Next)
    if (key == VideoKey.Ok && state.scrub != null) return done(PlayerCommand.Session(VideoAction.Scrub(ScrubEvent.Commit)))
    if (context.upNextRunning) {
        if (key == VideoKey.Ok) return done(PlayerCommand.PlayUpNext)
        commands += PlayerCommand.CancelUpNext
    }
    if (key == VideoKey.Ok && state.resumedFromMs != null) return done(PlayerCommand.Session(VideoAction.FromBeginning))

    val controlsShown = state.controlsVisible
    val action: VideoAction? = when (key) {
        // První OK při schovaném ovládání ho jen ukáže (pozastavené video přepne hned).
        VideoKey.Ok, VideoKey.Space -> VideoAction.TogglePlay.takeIf { controlsShown || !state.playing }
        VideoKey.PlayPause -> VideoAction.TogglePlay
        VideoKey.Play -> VideoAction.Play
        VideoKey.Pause -> VideoAction.Pause
        VideoKey.Rewind, VideoKey.J -> VideoAction.SeekBy(-1)
        VideoKey.FastForward, VideoKey.L -> VideoAction.SeekBy(1)
        is VideoKey.Left, is VideoKey.Right -> {
            val forward = key is VideoKey.Right
            val repeatCount = (key as? VideoKey.Left)?.repeatCount ?: (key as VideoKey.Right).repeatCount
            when (context.seekKeys) {
                SeekKeys.Scrub -> VideoAction.Scrub(ScrubEvent.Step(forward = forward, repeatCount = repeatCount))
                SeekKeys.Jump -> VideoAction.SeekBy(if (forward) 1 else -1, fine = true)
            }
        }
        is VideoKey.Digit ->
            if (context.seekKeys == SeekKeys.Scrub) {
                VideoAction.Scrub(ScrubEvent.ToTenth(key.digit))
            } else {
                VideoAction.SeekToFraction(key.digit.coerceIn(0, 9) / 10f)
            }
        VideoKey.Faster -> VideoAction.StepSpeed(faster = true)
        VideoKey.Slower -> VideoAction.StepSpeed(faster = false)
        // Nahoru při vidět ovládání otevře výběr kvality, jinak nahoru a dolů jen ukážou
        // ovládání; jinam fokus nemá kam jít.
        VideoKey.Up -> return if (controlsShown && context.canChooseQuality) done(PlayerCommand.OpenQuality) else done()
        VideoKey.Down -> return if (state.failure == null) done(PlayerCommand.OpenActions) else done()
        // Zpět řeší obrazovka (zrušit přetáčení, zavřít přehrávač); Další bez fronty nic
        // (Předchozí se vyřídilo výš).
        VideoKey.Back, VideoKey.Next, VideoKey.Previous, VideoKey.Other -> return notMine
        VideoKey.OkHold, VideoKey.OkRelease -> return done()
    }
    return if (action == null) done() else done(PlayerCommand.Session(action))
}

/**
 * Podržené a puštěné OK ([VideoKey.OkHold], [VideoKey.OkRelease]); `null` = jiná klávesa.
 * Zrychlí jen hrající video, na které se nic nečeká: přetáčení, odpočet, „Od začátku" a chyba
 * chtějí OK jako potvrzení. Zmenšený přehrávač a řada akcí OK nechávají svým tlačítkům.
 */
private fun holdCommands(key: VideoKey, context: VideoKeyContext): VideoKeyResult? {
    if (key != VideoKey.OkHold && key != VideoKey.OkRelease) return null
    if (context.minimized || context.actionsOpen) return VideoKeyResult(emptyList(), consumed = false)
    val state = context.state
    val boost = when (key) {
        VideoKey.OkHold -> state.playing && !state.boosting && state.scrub == null && state.failure == null &&
            state.resumedFromMs == null && !context.upNextRunning
        else -> state.boosting
    }
    val commands = if (boost) listOf(PlayerCommand.Session(VideoAction.Boost(held = key == VideoKey.OkHold))) else emptyList()
    return VideoKeyResult(commands, consumed = true)
}
