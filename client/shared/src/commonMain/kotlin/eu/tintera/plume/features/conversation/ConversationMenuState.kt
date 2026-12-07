package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.SenderModeration
import eu.tintera.plume.core.bookmarks.MessageBookmarks
import androidx.lifecycle.ViewModel
import eu.tintera.plume.core.telegram.MessageActions
import eu.tintera.plume.features.conversation.items.MessageMenuAction

/**
 * Otevřená nabídka nad zprávou.
 *
 * Jsou v ní dvě různé věci: **rychlé reakce** (pár emoji na jedno ťuknutí) a **akce** nad zprávou.
 * Proto se kreslí jako dva samostatné kusy, ne jako jeden seznam — reagovat a odpovědět nejsou
 * varianty téhož.
 *
 * Nese jen data, **žádné souřadnice**. Kde přesně bublina na obrazovce leží, ví layout, ne
 * ViewModel; ten by se tím navázal na rozvržení, které se mění s velikostí okna.
 */
data class MessageMenu(
    val messageId: Long,
    /**
     * Kdy zpráva přišla. Čas se jinak dá přečíst jen tahem doleva a to je gesto, ke kterému se
     * čtečka obrazovky nedostane — v nabídce proto stojí jako první řádek.
     */
    val timestamp: Int,
    /** Podle strany bubliny se nabídka zarovná, aby vyrůstala od zprávy, ne od kraje obrazovky. */
    val isOutgoing: Boolean,
    /** Nabídnutá emoji. Prázdné je běžný stav (Uložené zprávy), ne chyba. */
    val emoji: List<String>,
    /** Seznam nedávno použitých reakcí existuje a řadí se podle něj — výběr nabídne „Vymazat nedávné". */
    val hasRecentReactions: Boolean = false,
    /** Emoji, která uživatel u téhle zprávy už dal — v rychlém řádku se zvýrazní. */
    val chosenEmoji: Set<String>,
    /** Co server dovolí; načítá se až při otevření nabídky. */
    val actions: MessageActions,
    /**
     * Kandidáti do nabídky od bloku — ten ví, co zpráva JE (holý text, samolepka, připnutá…).
     * Nabídka z nich ukáže ty, které server dovolí ([MessageMenuAction.presentation]).
     */
    val items: List<MessageMenuAction>,
    /**
     * Je samolepka zprávy v oblíbených? `null`, když zpráva samolepka není — pak se položka
     * nenabízí vůbec.
     */
    val favoriteSticker: Boolean?,
    /**
     * Je GIF zprávy mezi uloženými GIFy? `null`, když zpráva GIF není (nebo uložit nejde: tajný
     * chat) — pak se položka nenabízí.
     */
    val savedGif: Boolean? = null,
    /** Je zpráva v záložkách (`MessageBookmarks`)? `null` = záložky nejsou k dispozici, položka se nenabízí. */
    val bookmarked: Boolean? = null,
    /**
     * Je zpráva ve vláknu odpovědí — sama na něco odpovídá, nebo na ni odpovídá některá načtená
     * zpráva? Jen pak se nabízí „Zobrazit vlákno" (jinak by sheet ukázal jedinou zprávu).
     * Odpovědi mimo načtené okno tím uniknou; nabídka kvůli nim historii neprochází.
     */
    val inReplyThread: Boolean = false,
    /**
     * Je skladba zprávy v hudbě vlastního profilu? `null`, když zpráva skladba není (nebo to
     * zjistit nejde) — pak se položka nenabízí.
     */
    val profileAudio: Boolean? = null,
    /**
     * Zpráva pod prstem, když se liší od [messageId]: fotka uprostřed alba. Blok alba patří zprávě
     * s popiskem (nebo nejstarší), takže bez tohohle odpověď citovala tu, ne fotku, na kterou
     * uživatel podržel. Ostatní položky (reakce, přeposlání, smazání) jdou dál na celý blok.
     */
    val pressedMessageId: Long? = null,
    /** Odpověď ankety pod prstem (její id), když jde smazat — viz `MessageMenuAction.DeletePollOption`. */
    val pressedPollOptionId: String? = null,
    /** Cizí zpráva v chatu Odpovědi — odesílatele jde zablokovat ([MessageMenuAction.BlockFromReplies]). */
    val blockFromReplies: Boolean = false,
    /**
     * Úryvek vybraný myší přímo v bublině (desktop, `bubbleTextSelectable`). Nabídka s ním jedná
     * jako s výběrem ve své kopii: „Kopírovat" vezme úryvek, „Odpovědět" je „Citovat".
     */
    val bubbleSelection: String? = null,
    /**
     * Text zprávy je už v jazyce překladu (rozpoznáno v zařízení, [alreadyInLanguage]) —
     * „Přeložit" se nenabízí. Nerozpoznaný jazyk je `false`: položka navíc nevadí, chybějící ano.
     */
    val inTranslationLanguage: Boolean = false,
    /** Umí telefon vysvětlit zprávu modelem (zapnutá AI, model zařízení podporuje)? */
    val explainAvailable: Boolean = false,
    /** Shrnout hlasovku: přepis je hotový a AI v zařízení je k dispozici jako u [explainAvailable]. */
    val voiceSummaryAvailable: Boolean = false,
    /** Co se v textu zprávy našlo pro akce (termín, účet, zásilka); prázdné = položka není. */
    val contextFindings: List<ContextFinding> = emptyList(),
    /** Zpráva (u alba všechny jeho neodeslané) neodešla a jde poslat znovu — „Poslat znovu". */
    val resendable: Boolean = false,
) {
    /** Do rychlého řádku se vejde jen pár; zbytek je za „+". */
    val quickEmoji: List<String> get() = emoji.take(MAX_QUICK_REACTIONS)

    /** „+" má smysl jen tehdy, když za ním něco navíc je. */
    val hasMoreEmoji: Boolean get() = emoji.size > MAX_QUICK_REACTIONS
}

/**
 * Zpráva čekající na potvrzení smazání.
 *
 * Drží se **zvlášť od [MessageMenu]**: mezi zavřením nabídky a potvrzením nesmí zůstat viset
 * obojí. Stejný důvod jako u `target`/`pendingDelete` v akcích nad chatem.
 */
/** Nabídka nad systémovým oznámením; otevírá se jen s právem ho smazat. */
data class NoticeMenu(
    val messageId: Long,
    val canDeleteForSelf: Boolean,
    val canDeleteForAll: Boolean,
)

data class PendingDelete(
    val messageId: Long,
    /** Co se opravdu smaže: zpráva sama, u alba všechny jeho načtené zprávy. */
    val messageIds: List<Long> = listOf(messageId),
    val canDeleteForSelf: Boolean,
    val canDeleteForAll: Boolean,
    /**
     * Kolik zpráv to je z pohledu uživatele — u alba jedna, z výběru tolik, kolik jich vybral.
     * Není to `messageIds.size`: album je v bublině jedna věc, i když je to pět zpráv.
     */
    val count: Int = 1,
    /**
     * Správce maže cizí zprávy jednoho člena: co s ním smí udělat navíc (nahlásit spam, smazat
     * všechno od něj, vyhodit). Dočítá se až po otevření dialogu; `null` = nic navíc.
     */
    val moderation: SenderModeration? = null,
)

/** Na co míří „Odpovědět" z nabídky: na fotku pod prstem, jinak na zprávu bloku. */
internal val MessageMenu.replyTarget: Long get() = pressedMessageId ?: messageId

/**
 * Režim výběru víc zpráv; `null` = vypnutý.
 *
 * Vybírají se **bloky seznamu** ([keys], u alba klíč celého alba), ne jednotlivé zprávy —
 * v konverzaci je album jedna věc a mazat nebo přeposílat půlku alba nedává smysl. Na id zpráv
 * se klíče rozbalí až při akci (`albumMemberIds`), stejně jako u nabídky nad jednou zprávou.
 *
 * Práva od serveru se načítají pro každý vybraný blok zvlášť ([rights]) — z nich se teprve
 * poskládá, co smí výběr JAKO CELEK. Dokud nedorazí všechna, akce se nenabízejí: tlačítko,
 * které se po ťuknutí zeptá serveru a pak zhasne, je horší než tlačítko, které chvíli není.
 */
data class MessageSelection(
    val keys: Set<Long> = emptySet(),
    /** Práva vybraného bloku; klíč tu chybí, dokud odpověď nedorazí. */
    val rights: Map<Long, MessageActions> = emptyMap(),
    /** Vybrané bloky, ze kterých je co zkopírovat. Text zná konverzace, ne server. */
    val withText: Set<Long> = emptySet(),
) {
    val count: Int get() = keys.size

    /** Práva ještě nedorazila u všech vybraných. */
    val loading: Boolean get() = keys.any { it !in rights }

    private val ready: Boolean get() = keys.isNotEmpty() && !loading

    /**
     * Akce platí pro CELÝ výběr, takže se práva skládají přes `all`, ne `any`. Přeposlat půlku
     * vybraného a o druhé mlčet by znamenalo, že uživatel neví, co odešlo.
     */
    val canForward: Boolean get() = ready && rights.values.all { it.canForward }

    val canCopy: Boolean get() = ready && withText.isNotEmpty() && rights.values.all { it.canCopy }

    val canDelete: Boolean get() = ready && rights.values.all { it.canDeleteForSelf || it.canDeleteForAll }

    /** Nahlásit jde jen výběr, u kterého server nahlášení dovolí VŠEM zprávám (`canReportChat`). */
    val canReport: Boolean get() = ready && rights.values.all { it.canReport }

    /** Smazat i ostatním jde, jen když to jde u všech vybraných. */
    val canDeleteForAll: Boolean get() = ready && rights.values.all { it.canDeleteForAll }

    val canDeleteForSelf: Boolean get() = ready && rights.values.all { it.canDeleteForSelf }
}

/** Zpráva čekající na potvrzení připnutí. Zvlášť od [MessageMenu] ze stejného důvodu jako [PendingDelete]. */
data class PendingPin(
    val messageId: Long,
    val scope: PinScope,
)

/** Komu se připnutí týká — podle toho dialog nabízí jinou volbu. */
enum class PinScope {
    /** Volba: připnout i protějšku. */
    Private,

    /** Volba: upozornit členy. */
    Group,

    /** Volba: upozornit odběratele. */
    Channel,
}
