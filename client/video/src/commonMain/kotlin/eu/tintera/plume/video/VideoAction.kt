package eu.tintera.plume.video

import eu.tintera.plume.core.audio.VoiceSpeed

/**
 * Povel přehrávači od UI ([VideoSession.dispatch]) — jediné, čím UI přehrávání mění. Co povel
 * udělá (odkud se skáče, co se zruší, co se zapíše), rozhoduje session pro všechny platformy;
 * platforma jen převede svůj vstup (klávesu ovladače, gesto, myš) na povel.
 *
 * Kvalitu volí platforma mimo session (platí pro celé sledování, [VideoSessionDeps.qualityChoice])
 * a frontu má [VideoQueue].
 */
sealed interface VideoAction {
    /** Přehrát / pozastavit; dohrané video pustí znovu od začátku. */
    data object TogglePlay : VideoAction

    /** Tlačítko Přehrát (médium, systém): jen pustí, nepřepíná. */
    data object Play : VideoAction

    data object Pause : VideoAction

    /**
     * Skok o [steps] kroků ([VideoTimings.seekStepMs], s [fine] [VideoTimings.fineSeekStepMs])
     * hned, záporný dozadu. Probíhá-li přetáčení, skáče se od jeho cíle a přetáčení končí.
     */
    data class SeekBy(val steps: Int, val fine: Boolean = false) : VideoAction

    /** Skok na místo (kapitola); nepotvrzené přetáčení se zahodí. */
    data class SeekTo(val positionMs: Long) : VideoAction

    /** Skok na část délky 0..1 (ťuknutí do posuvníku); dokud se délka neví, nic. */
    data class SeekToFraction(val fraction: Float) : VideoAction

    data class Scrub(val event: ScrubEvent) : VideoAction

    /** „Od začátku" u nápovědy „Pokračuje od…". */
    data object FromBeginning : VideoAction

    /** Podržení = dvojnásobná rychlost, puštění vrátí nastavenou ([VideoState.speed]). */
    data class Boost(val held: Boolean) : VideoAction

    /** Nastaví rychlost; pamatuje se pro další videa ([VideoSpeedStore]). */
    data class SetSpeed(val speed: VoiceSpeed) : VideoAction

    /** Další stupeň rychlosti dokola (tlačítko, čip): za nejrychlejší zase normální. */
    data object CycleSpeed : VideoAction

    /** O stupeň rychleji / pomaleji, na kraji zůstane (klávesy `<` a `>`). */
    data class StepSpeed(val faster: Boolean) : VideoAction

    /** Sáhlo se na ovladač nebo obrazovku: ovládání se ukáže a chvíli zůstane ([ControlsVisibility]). */
    data object ShowControls : VideoAction

    /** Schovat ovládání hned (ťuknutí na ukázané); co ho drží (pauza, přetáčení), drží dál. */
    data object HideControls : VideoAction

    /**
     * Ztlumí / zesílí video ([VideoEngine.setMuted]); session to zopakuje po každém načtení
     * (výměna kvality, přechod na celý soubor), protože načtení ztlumení přenastaví.
     */
    data class SetMuted(val muted: Boolean) : VideoAction

    /** Otevřené něco, co ovládání potřebuje (řada akcí, nabídka, dialog): zůstává vidět. */
    data class HoldControls(val held: Boolean) : VideoAction

    /** Služba platformy ([VideoHost]); session před ní uklidí, co by přes ni nedávalo smysl. */
    data class Host(val command: HostCommand) : VideoAction
}

/**
 * Co přehrávač chce po platformě ([VideoHost]). Zmenšení i obraz v obraze zruší nepotvrzené
 * přetáčení a nápovědu „Pokračuje od…": v malém okně nejsou vidět a OK by po návratu skočilo
 * nebo pustilo video od začátku bez vysvětlení.
 */
sealed interface HostCommand {
    /** Obraz v obraze (telefon). */
    data object EnterPip : HostCommand

    /** Zmenšení do rohu nad aplikací (televize). */
    data object Minimize : HostCommand

    /** Zpátky přes celou obrazovku. */
    data object Restore : HostCommand

    /** Celá obrazovka okna (desktop). */
    data object Fullscreen : HostCommand
}

/**
 * Služby platformy, které přehrávač ovládá (PiP, zmenšení do rohu, celá obrazovka okna).
 * Pravidla kolem nich má session ([HostCommand]); platforma jen provede. Systémové ovládání
 * (`MediaSession` na Androidu, `VideoMediaSession`) hlásí, co přehrávač sám neobslouží,
 * jako [SystemControl].
 */
fun interface VideoHost {
    fun perform(command: HostCommand)
}

/**
 * Tlačítko systémového ovládání (karta „Právě hraje", tlačítka médií bez fokusu v aplikaci,
 * sluchátka), které ExoPlayer s jedním videem neobslouží: vede do fronty ([VideoQueue]).
 * Přehrát, pozastavit a posun obslouží přehrávač sám; session to pozná z jeho stavu.
 */
enum class SystemControl { Next, Previous }

/**
 * Přetáčení má dva režimy, oba v session:
 *
 * - **Potvrzení** (ovladač televize): [Step] a [ToTenth] jen posouvají cíl, skočí se až na
 *   [Commit], [Cancel] i nečinnost ([VideoTimings.scrubIdleCancelMs]) cíl zahodí a video hraje
 *   dál, kde bylo.
 * - **Živě** (tah prstem nebo myší): [MoveTo] sleduje prst, engine s `liveScrub` ukazuje snímek
 *   hned; [Commit] na puštění, [Cancel] vrátí video tam, odkud tah začal. Nečinnost tu cíl
 *   neruší — prst může stát.
 */
sealed interface ScrubEvent {
    /** Šipka: krok vpřed / vzad; podržená ([repeatCount]) po chvíli delší krok. */
    data class Step(val forward: Boolean, val repeatCount: Int = 0) : ScrubEvent

    /** Číslice 0–9: cíl na 0–90 % délky (jako YouTube). */
    data class ToTenth(val tenth: Int) : ScrubEvent

    /** Tah: cíl tam, kde je prst. */
    data class MoveTo(val positionMs: Long) : ScrubEvent

    data object Commit : ScrubEvent

    data object Cancel : ScrubEvent
}
