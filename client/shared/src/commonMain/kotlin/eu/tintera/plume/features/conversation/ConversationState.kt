package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.PendingBotMessage
import eu.tintera.plume.core.telegram.TELEGRAM_SERVICE_NOTIFICATIONS_ID
import eu.tintera.plume.core.telegram.MessageSenderChoice
import eu.tintera.plume.core.telegram.MediaReplacement
import eu.tintera.plume.core.telegram.SenderModeration
import eu.tintera.plume.core.telegram.PendingChecklistMark
import eu.tintera.plume.core.telegram.SpeechTranscript
import eu.tintera.plume.core.currency.RateTable
import eu.tintera.plume.core.bookmarks.MessageBookmarks
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.telegram.RecentFile
import eu.tintera.plume.core.telegram.ReplyQuote
import eu.tintera.plume.core.telegram.FormatSpan
import eu.tintera.plume.core.telegram.BotCommandItem
import eu.tintera.plume.core.telegram.BotChatRequest
import eu.tintera.plume.core.telegram.BotMenuApp
import eu.tintera.plume.core.telegram.BotUsersRequest
import eu.tintera.plume.core.telegram.UnreadMarks
import eu.tintera.plume.core.telegram.ChatReplyMarkup
import eu.tintera.plume.core.telegram.PollComposerMode
import eu.tintera.plume.core.telegram.SwitchInlineTarget
import eu.tintera.plume.core.telegram.LoginUrlPrompt
import eu.tintera.plume.core.telegram.SenderInfo
import eu.tintera.plume.core.telegram.GiveawayStatus
import eu.tintera.plume.core.telegram.FolderInvitePreview
import eu.tintera.plume.core.telegram.InvitePreview
import eu.tintera.plume.core.telegram.AppScreen
import eu.tintera.plume.core.telegram.InternalLink
import eu.tintera.plume.core.telegram.LoginLinkKind
import eu.tintera.plume.core.telegram.MessageBody
import eu.tintera.plume.core.telegram.MentionCandidate
import androidx.lifecycle.ViewModel
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.telegram.ChatActivity
import eu.tintera.plume.core.telegram.ChatInfo
import eu.tintera.plume.core.telegram.ContentAccess
import eu.tintera.plume.core.navigation.BotStartRequests
import eu.tintera.plume.core.telegram.BotIntro
import eu.tintera.plume.core.telegram.BusinessIntro
import eu.tintera.plume.core.telegram.OnDeviceFix
import eu.tintera.plume.core.telegram.SpeechTrial
import eu.tintera.plume.core.telegram.WriteAccess
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.ui.model.MessageKind
import eu.tintera.plume.ui.model.messageKind
import eu.tintera.plume.core.telegram.LinkPreview
import eu.tintera.plume.core.telegram.LinkPreviewOptions
import eu.tintera.plume.core.telegram.SpamActions
import eu.tintera.plume.core.telegram.MessageActions
import eu.tintera.plume.core.telegram.MessageInfo
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.MessageReaction
import eu.tintera.plume.core.telegram.OutgoingAttachment
import eu.tintera.plume.core.telegram.GroupMembers
import eu.tintera.plume.core.telegram.Presence
import eu.tintera.plume.core.telegram.ReactionModeration
import eu.tintera.plume.core.telegram.ReactionDetail
import eu.tintera.plume.core.telegram.SendState
import eu.tintera.plume.core.telegram.SponsoredMessage
import eu.tintera.plume.core.ui.PendingAttachments
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.features.conversation.items.MessageAction
import eu.tintera.plume.features.conversation.items.MessageMenuAction
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import eu.tintera.plume.core.telegram.InlineQueryState

/**
 * Text na cestě ze vstupního pole do bubliny.
 *
 * Existuje jen po dobu animace. [itemKey] je `null`, dokud TDLib nevrátí rozepsanou zprávu —
 * do té doby se text kreslí u vstupního pole, pak ho převezme bublina.
 *
 * Míří na **klíč položky**, ne na id zprávy. Potvrzení ze serveru často dorazí dřív, než let
 * doběhne, a zprávě změní id; klíč zůstává (viz [ConversationState.itemKeys]).
 *
 * [id] rozlišuje jednotlivé lety: bez něj by dvě rychle po sobě odeslané zprávy sdílely jeden
 * klíč a animace by se popraly.
 *
 * [launched]: startovní bublina u pole se už rozvrhla a let může začít. Do té doby je cíl
 * v seznamu skrytý a start zůstává vidět, i když [itemKey] už známe. TDLib totiž vrátí
 * rozepsanou zprávu během pár milisekund a navázání cíle se často vešlo do TÉHOŽ snímku jako
 * samo odeslání — start se pak nevykreslil ani jednou, sdílený prvek neměl odkud letět
 * a bublina se ukázala rovnou dole přes předchozí zprávu, na snímek zmizela a teprve pak
 * dosedla (viz „Let odeslané zprávy" v `docs/poznatky/konverzace-psani.md`).
 *
 * [targetBare]: cíl se kreslí bez bubliny (velká emoji, animované emoji). Plocha startu pak
 * nesmí doletět do cíle — mizí současně s tím, jak se cíl objevuje (`SendFlight.kt`).
 */
data class MessageFlight(
    val id: Long,
    val text: String,
    val itemKey: Long?,
    val launched: Boolean = false,
    val targetBare: Boolean = false,
) {
    /** Kreslí se ještě start u pole? Do startu ano, i když cíl už známe. */
    val sourceVisible: Boolean get() = itemKey == null || !launched

    /** Smí se ukázat cíl v seznamu? Až když let opravdu odstartoval. */
    val targetVisible: Boolean get() = itemKey != null && launched

    /** Klíč sdíleného prvku. Musí být na obou stranách stejný, jinak se prvky nespárují. */
    val sharedKey: String get() = "message-flight-$id"
}

/**
 * Naváže čekající let na právě příchozí zprávu, pokud je to ta odesílaná.
 *
 * Pozná se podle textu a stavu `Sending` — id zatím neznáme, `send` ho ještě nevrátil. Zpráva
 * odeslaná z jiného zařízení v tomhle stavu nepřijde, takže se nespáruje omylem.
 */
internal fun MessageFlight?.landingOn(message: ChatMessage, threadRootId: Long?): MessageFlight? = when {
    this == null || itemKey != null -> this
    message.isOutgoing && message.sendState == SendState.Sending && message.text == text ->
        landsOn(message, threadRootId)
    else -> this
}

/**
 * Naváže let na zprávu [message] a zapamatuje si, jestli bude mít bublinu. Rozhoduje [messageKind],
 * totéž, podle čeho se zpráva v seznamu kreslí: pár emoji nebo animované emoji jdou bez bubliny,
 * s citací naopak bublinu dostanou.
 */
internal fun MessageFlight.landsOn(message: ChatMessage, threadRootId: Long?): MessageFlight = copy(
    itemKey = message.id,
    targetBare = messageKind(message, threadRootId = threadRootId) != MessageKind.Bubble,
)

/** Členové napovídaní ke zmínce, a ke kterému dotazu patří. */
data class MentionSuggestions(val query: String, val candidates: List<MentionCandidate>)

/** Dříve použité hashtagy (bez `#`) napovídané k rozepsanému `#…`, a ke kterému dotazu patří. */
data class HashtagSuggestions(val query: String, val hashtags: List<String>)

/**
 * Text, který má obrazovka vložit do vstupního pole.
 *
 * [onlyIfEmpty] u konceptu z TDLib: než dorazí, mohl uživatel začít psát a přepsat mu to by bylo
 * horší než o koncept přijít. Úprava zprávy a návrat z ní pole naopak přepisují vždycky.
 */
data class InputFill(
    val text: String,
    val onlyIfEmpty: Boolean,
    /** Ruční formátování [text] (koncept, upravovaná zpráva). */
    val formats: List<FormatSpan> = emptyList(),
)

/** Kam na obrazovce má zpráva po skoku dosednout. */
enum class ScrollAnchor {
    /** K horní hraně — čte se od ní dolů. Skok na první nepřečtenou. */
    Top,

    /** Na střed — kolem je vidět, na co zpráva navazuje. Skok na citaci. */
    Center,

    /** Úplně dolů (index 0). Návrat z okna v historii k nejnovějším zprávám. */
    Bottom,
}

/** Požadavek na odrolování ke zprávě. Obrazovka ho po provedení vynuluje. */
data class ScrollTarget(
    val messageId: Long,
    val anchor: ScrollAnchor,
    /** Dojet k ní, ne skočit — jen když zpráva v seznamu už byla (viz `jumpToMessage`). */
    val animate: Boolean = false,
    /**
     * Je starší než to, co bylo v seznamu? Vyplněné jen u zprávy, která načtená nebyla — u načtené
     * to obrazovka pozná sama z pozice v seznamu.
     */
    val older: Boolean? = null,
)

/** Otevřený výběr člena: dotaz a nalezení členové. */
data class MemberPicker(val query: String = "", val members: List<SenderInfo> = emptyList(), val loading: Boolean = true)

/** Video k otevření v prohlížeči od [seconds] (čas v médiu). */
data class MediaAt(val messageId: Long, val seconds: Int)

/** Otevřený náhled pozvánky; [joining] = přidávání běží a tlačítko je neaktivní. */
data class InviteSheetState(val link: String, val preview: InvitePreview, val joining: Boolean = false) : ConversationSheet

/**
 * Náhled sdílené složky. Vybrané jsou zpočátku všechny chaty, ke kterým se dá připojit — tak to
 * dělají oficiální klienti; kdo nechce do některého, odškrtne ho.
 */
data class FolderInviteSheetState(
    val link: String,
    val preview: FolderInvitePreview,
    val selected: Set<Long> = preview.missingChats.mapTo(LinkedHashSet()) { it.id },
    val adding: Boolean = false,
) : ConversationSheet {
    /**
     * Novou složku jde přidat i bez připojení k chatům, když v některých už uživatel je (složka
     * nebude prázdná). Do složky, kterou už má, se přidává jen to, co vybral.
     */
    val canAdd: Boolean
        get() = selected.isNotEmpty() || (preview.folderId == 0 && preview.alreadyJoined > 0)
}

/** Skok na zprávu, která se teprve načítá; obrazovka mezitím odjíždí směrem k ní. */
data class PendingJump(val messageId: Long, val older: Boolean)

/**
 * Otevřené informace o zprávě.
 *
 * [info] je `null`, dokud se načítají — sheet se otevře hned s indikátorem, místo aby vyskočil
 * prázdný a obsah do něj naskákal. Kus dat je v [message], protože ho konverzace už má: text,
 * odesílatel i stav doručení se kvůli sheetu nemusí ptát serveru znovu.
 */
data class MessageInfoSheet(
    val message: ChatMessage,
    val info: MessageInfo? = null,
) : ConversationSheet

/** Připomínka zprávy [messageId]; [suggestedAt] = termín ze zprávy (sekundy od epochy), `null` = žádný. */
/** Co rozhoduje o přepisu záznamu — viz [ConversationViewModel.transcribeContext]. */
data class TranscribeContext(
    val isPremium: Boolean = false,
    val trial: SpeechTrial? = null,
    /** Umí přepis model v telefonu (zapnutá AI a připravený model se zvukem). */
    val onDevice: Boolean = false,
    /** Co by přepis v telefonu umožnilo, když [onDevice] není. */
    val onDeviceFix: OnDeviceFix? = null,
    /** Přepisy z telefonu (a opravené modelem Telegramu) v tomhle chatu podle id zprávy. */
    val local: Map<Long, SpeechTranscript> = emptyMap(),
    /**
     * Jde hotový přepis opravit modelem Telegramu (`fixRecognizedTextWithAi`)? Ne v tajném chatu
     * (TDLib to zakazuje) a ne bez úložiště, kam by oprava šla.
     */
    val canFix: Boolean = false,
    /** Zprávy, jejichž přepis se právě opravuje. */
    val fixing: Set<Long> = emptySet(),
)

/**
 * Otevřený sheet akcí u zprávy [messageId]; [findings] jsou spočítané v okamžiku ťuknutí.
 * [rates] jen když je mezi nimi cizí měna — kurz se stahuje až s otevřením sheetu.
 */
data class ContextSheet(
    val messageId: Long,
    val findings: List<ContextFinding>,
    val homeCurrency: String? = null,
    val rates: RatesState? = null,
)

/** Kurzovní lístek pro převod měny v sheetu akcí. */
sealed interface RatesState {
    data object Loading : RatesState

    data class Loaded(val table: RateTable) : RatesState

    data object Failed : RatesState
}

/**
 * Nabízí zpráva akce ze svého textu? Ne systémová oznámení, mizející zprávy (ty nesmí ven, stejně
 * jako chráněný obsah), zprávy omezené serverem a zprávy služby Telegramu.
 */
internal fun ChatMessage.offersContext(): Boolean =
    !isService && !isRestricted && selfDestructType == null && text.isNotBlank() && senderId != TELEGRAM_SERVICE_NOTIFICATIONS_ID

data class RemindRequest(
    val messageId: Long,
    val suggestedAt: Long?,
    /** Termín hledá model v zařízení (pravidla nic nenašla); sheet ukáže „Hledám termín…". */
    val suggesting: Boolean = false,
    /** [suggestedAt] je odhad modelu, ne pravidel — sheet to řekne ikonou. */
    val fromModel: Boolean = false,
) : ConversationSheet

/**
 * Otevřený překlad zprávy do jazyka [languageCode]. [body] je `null`, dokud překlad nedorazí;
 * [failed] = server ho nevydal.
 */
data class TranslationSheet(
    val message: ChatMessage,
    val languageCode: String,
    val body: MessageBody? = null,
    /** Proč se to nepovedlo; `null`, dokud se čeká nebo když se to povedlo. */
    val error: UiText? = null,
    /** Shrnutí od serveru místo překladu — tentýž sheet, jiné volání a jiné texty. */
    val summary: Boolean = false,
    /**
     * Jestli smí výsledek do schránky. Překlad se u chráněného obsahu nenabízí vůbec, shrnutí
     * ano (dostupnost řídí server) — jen bez kopírování, chráněný obsah ven nesmí ani převyprávěný.
     */
    val canCopy: Boolean = true,
    /** Překlad v telefonu, ne na serveru; `null` = telefon to neumí (přepínač se nekreslí). */
    val onDevice: Boolean? = null,
    /** Pro překlad v telefonu chybí jazykové balíčky; čeká se, až stažení uživatel potvrdí. */
    val needsDownload: Boolean = false,
    /** Stahují se jazykové balíčky (trvá to déle než překlad, sheet to říká). */
    val downloading: Boolean = false,
) : ConversationSheet

/**
 * Otevřený detail reakcí: kdo a čím reagoval.
 *
 * Načítá se až při otevření — čip u zprávy nese jen emoji a počet, takže jména a profilovky
 * nikdo jiný nepotřebuje. [loading] drží sheet otevřený s indikátorem, místo aby vyskočil
 * prázdný a obsah do něj naskákal.
 */
data class ReactionDetails(
    val messageId: Long,
    val loading: Boolean = true,
    val items: List<ReactionDetail> = emptyList(),
    /** Reakce zprávy s počty, jak byly při otevření — podle nich jsou tlačítka filtru. */
    val counts: List<MessageReaction> = emptyList(),
    /** Vybraný filtr (klíč reakce); `null` = všechny. */
    val filter: String? = null,
    /** Co smí správce s cizími reakcemi; zjišťuje se jednou při otevření. */
    val moderation: ReactionModeration = ReactionModeration(),
) : ConversationSheet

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

/**
 * Činnost v chatu pro konverzaci. [sender] je `null` v soukromém chatu (tvář nese [ChatInfo])
 * a tam, kde se odesílatele nepodařilo zjistit.
 */
data class Typing(val activity: ChatActivity, val sender: SenderInfo?)

/**
 * Rozepsaná odpověď bota na obrazovce (viz `ConversationPendingReplies`). [stopped] = uživatel ji
 * zastavil a text zůstal, protože o to bot požádal (`keepOnStop`).
 */
data class PendingReply(val message: PendingBotMessage, val stopped: Boolean = false) {
    /** Svítí tlačítko Zastavit? */
    val canStop: Boolean get() = message.canStop && !stopped
}

/** Zprávy, jejichž zhlédnutí něco přečte — nepřečtená reakce nebo hlas v anketě. */
internal fun ConversationState.unreadMarkedIds(): Set<Long> =
    messages.filter { it.hasUnreadReactions || it.hasUnreadPollVotes }.mapTo(HashSet()) { it.id }

/**
 * Které zprávy z viditelných položek ([visibleKeys] jsou KLÍČE, ne id) se hlásí jako zhlédnuté.
 *
 * Cizí zprávy vždycky; album celé, protože je v seznamu jednou položkou s klíčem nejstarší
 * zprávy a ostatní fotky by jinak zůstaly v počtu nepřečtených napořád. Vlastní zprávu tehdy,
 * když nese nepřečtené reakce nebo hlasy v anketě — přečte je právě zhlédnutí —, **když leží
 * nad hranicí nepřečtených** ([ConversationState.unreadBoundaryId]), **nebo když nese počty
 * příspěvku** ([ChatMessage.postStats]).
 *
 * Hranice je kvůli tématům: server v tématu počítá jako nepřečtené i VLASTNÍ zprávy nad
 * hranicí (servisní „přibyli členové" po přidání, zpráva poslaná z jiného zařízení). Cizí zpráva
 * nad hranicí žádná nebyla, takže se nehlásilo nic, hranice stála a odznak „2" u tématu zůstal
 * napořád, i když v něm uživatel četl a psal. Nahlášená vlastní zpráva hranici posune přes ni.
 *
 * Počty příspěvku (zhlédnutí, přeposlání, komentáře) TDLib obnovuje jen u zpráv, které mu
 * hlásíme jako zhlédnuté (`getMessagesViews` za `viewMessages`). Ve VLASTNÍM kanálu jsou
 * příspěvky odchozí, takže se nehlásily a počet zůstal, jak ho TDLib znal naposledy: po smazání
 * komentáře svítilo „2 komentáře" u příspěvku s jedním, zatímco oficiální klient ukazoval 1.
 */
internal fun ConversationState.messagesToView(visibleKeys: Set<Long>): List<Long> {
    val albums = messages
        .filter { keyOf(it) in visibleKeys }
        .map { it.mediaAlbumId }
        .filter { it != 0L }
        .toSet()
    return messages
        .filter {
            (
                !it.isOutgoing || it.hasUnreadReactions || it.hasUnreadPollVotes || it.postStats != null ||
                    it.id > (unreadBoundaryId ?: Long.MAX_VALUE)
                ) &&
                (keyOf(it) in visibleKeys || it.mediaAlbumId in albums)
        }
        .map { it.id }
}

/** Otevřený dialog upozornění na blízkost: u které zprávy a jaký poloměr je nastavený teď. */
data class ProximityAlertPrompt(val messageId: Long, val currentRadius: Int)

/** Odpověď na zprávu [messageId] z chatu [chatTitle] — pruh nad polem ho jmenuje místo tohoto chatu. */
data class ReplyElsewhere(val messageId: Long, val chatTitle: String?)

data class ConversationState(
    val info: ChatInfo? = null,
    /**
     * Smí uživatel tady posílat vlastní emoji (Premium, nebo Uložené zprávy)? Podle toho jde
     * upravit zprávu, která ho obsahuje (`composerEdit`) — jinde by ho server tiše zahodil.
     */
    val customEmojiAllowed: Boolean = false,
    /** Vlákno komentářů (kořenová zpráva); `null` u běžné konverzace. */
    val threadRootId: Long? = null,
    /** Téma skupiny s tématy; `null` u běžné konverzace. */
    val forumTopicId: Int? = null,
    /** Téma Uložených zpráv; `null` u běžné konverzace. */
    val savedTopicId: Long? = null,
    /** Vlákno přímých zpráv kanálu; `null` u běžné konverzace. */
    val directTopicId: Long? = null,
    /**
     * Otevřený potvrzovací nebo rozhodovací dialog (smazat, připnout, odkaz z tlačítka bota…);
     * `null` = žádný. Nejvýš jeden — viz [ConversationDialog].
     */
    val dialog: ConversationDialog? = null,
    /**
     * Nepřečtené zmínky a reakce v chatu — tlačítka „@" a „❤" nad tlačítkem dolů. Ve vlákně
     * komentářů zůstávají nulové: počty patří celé diskusní skupině.
     */
    val unreadMarks: UnreadMarks = UnreadMarks(),
    /**
     * Otevřený sheet nad konverzací (překlad, informace o zprávě, kdo reagoval, pozvánka…);
     * `null` = žádný. Nejvýš jeden — viz [ConversationSheet].
     */
    val sheet: ConversationSheet? = null,
    /** Pruh „Před rokem" ([ConversationOnThisDay]); `null` = není co ukázat, nebo je zavřený. */
    val onThisDay: OnThisDay? = null,
    /** Pruh „Před rokem" se právě skryl z nabídky — snackbar s „Vrátit"; `null` = nic. */
    val onThisDayHidden: OnThisDayHidden? = null,
    /** Překlad celého chatu v telefonu ([ConversationChatTranslation]); `null` = vypnutý. */
    val chatTranslation: ChatTranslation? = null,
    /** Dostupnost protějšku pro podtitul hlavičky. `null` u skupin a kanálů. */
    val presence: Presence? = null,
    /** Počet členů (odběratelů) a kolik je online, pro podtitul hlavičky skupiny a kanálu. */
    val members: GroupMembers? = null,
    /**
     * Co protějšek (ve skupině kdokoli) právě dělá. Kreslí se v seznamu zpráv tam, kam jeho zpráva
     * naskočí (`TypingItem`), ne v hlavičce.
     */
    val typing: Typing? = null,
    /**
     * Rozepsaná odpověď bota (`updatePendingMessage`); ve vlákně je nejvýš jedna. Kreslí se tam,
     * kam dopsaná zpráva naskočí, místo „píše…".
     */
    val pendingReply: PendingReply? = null,
    /**
     * Zpráva, která rozepsanou odpověď nahradila. Nenaskakuje jako nová (`claimArrival`): na jejím
     * místě už text stál, a pružný příchod by vypadal, že přišlo něco dalšího.
     */
    val pendingReplacedBy: Long? = null,
    /** Otevřená nabídka nad zprávou (rychlé reakce + akce). */
    val messageMenu: MessageMenu? = null,
    /** Otevřená nabídka nad systémovým oznámením (jen smazání). */
    val noticeMenu: NoticeMenu? = null,
    /** Reaguje dvojité ťuknutí na zprávu rychlou reakcí? Z nastavení aplikace. */
    val doubleTapReaction: Boolean = true,
    /**
     * Nepřečtené zprávy, které diskrétní čtení (`AppSettings.discreetReading`) drží
     * nenahlášené; 0, když je volba vypnutá. Podle toho se ukáže „Označit jako přečtené".
     */
    val discreetUnread: Int = 0,
    /** Zpráva, na kterou se právě chystá odpověď. Zobrazuje se nad vstupním polem. */
    val replyingTo: ChatMessage? = null,
    /**
     * Citovaný úryvek [replyingTo], když se neodpovídá na celou zprávu (označený text
     * v nabídce nad zprávou → „Citovat"). Bez [replyingTo] nemá smysl a maže se s ním.
     */
    val replyQuote: ReplyQuote? = null,
    /**
     * Počítadlo žádostí, ať si vstupní pole vezme fokus (a na telefonu vysune klávesnici). Roste
     * jen s akcí uživatele („Odpovědět", tah, „Citovat", „Upravit"); odpověď obnovená z konceptu,
     * vynucená botem ani návrat do úpravy po chybě ho nemění — klávesnice by vyjela sama od sebe.
     */
    val inputFocusRequest: Int = 0,
    /**
     * Citované zprávy, které nejsou v [messages] — doplněné jednotlivě.
     * Náhled odpovědi se hledá nejdřív v [messages], teprve pak tady.
     */
    val quotes: Map<Long, ChatMessage> = emptyMap(),
    /**
     * Citované zprávy, které se dohledat nepodařilo — smazané. Kreslí se za ně „Smazaná zpráva"
     * (`deletedQuote`) a znovu se na ně neptá: dřív se dotaz opakoval s každou novou zprávou.
     * TDLib na spojení čeká, takže selhání dotazu znamená, že zpráva není, ne výpadek sítě.
     */
    val deletedQuotes: Set<Long> = emptySet(),
    /**
     * Protějšek přečetl odchozí zprávy až po tohle id včetně; `null`, dokud to nevíme.
     *
     * Neznámý není totéž co nula: s nulou by po otevření chatu dostala každá odchozí zpráva
     * fajfku „odesláno" a po příchodu ukazatele by se u všech kromě poslední animovaně sbalily —
     * seznam o kus zkrátil a horní zprávy poskočily. Dokud je `null`, odznak „odesláno"
     * a „přečteno" se nekreslí vůbec (viz `delivery`).
     */
    val lastReadOutboxMessageId: Long? = null,
    /**
     * Poslední zpráva, kterou uživatel při otevření chatu měl přečtenou. Nad ní se kreslí předěl
     * „Nepřečtené zprávy". `null`, když chat nepřečtené neměl.
     */
    val unreadBoundaryId: Long? = null,
    /**
     * Zvedne se, když se po skoku na první nepřečtenou zahodilo podržené hlášení přečtení
     * (`releaseReads`). Seznam ho čte spolu s viditelnými položkami a viditelné zprávy ohlásí
     * znovu — i když se skokem nezměnily (krátká konverzace, všechno na obrazovce), jinak by
     * neodešlo nic a nepřečtené by zůstalo viset (téma otevřené z notifikace).
     */
    val readRecheck: Int = 0,
    /** Zpráva, na kterou má obrazovka odrolovat. Vynuluje se po provedení. */
    val scrollTarget: ScrollTarget? = null,
    /**
     * Text k vložení do vstupního pole — koncept z TDLib, text upravované zprávy nebo návrat
     * z úpravy. Obrazovka ho po použití vynuluje ([ConversationViewModel.consumeInputFill]).
     */
    val inputFill: InputFill? = null,
    /** Připnuté zprávy pro pruh pod hlavičkou, od nejnovější. */
    val pinned: List<ChatMessage> = emptyList(),
    /** Smí uživatel připnuté zprávy odepínat. */
    val canUnpin: Boolean = false,
    /**
     * Zpráva, u které si uživatel ťuknutím vyžádal odznak přečtení; `null`, když žádná.
     *
     * Jedno id, ne množina: ťuknutí na jinou zprávu odznak přepne tam. Odchod z chatu ho zahodí
     * i s celým stavem — je to zobrazení na chvíli, ne nastavení.
     */
    val readReceiptFor: Long? = null,
    /** Průběh stahování souborů, které uživatel právě otevírá (podle `fileId`). */
    val documentDownloads: Map<Int, Float> = emptyMap(),
    /** Režim výběru víc zpráv; `null` = vypnutý (běžná konverzace). */
    val selection: MessageSelection? = null,
    /** Přílohy vybrané k odeslání, čekající nad vstupním polem na popisek a odeslání. */
    val attachments: List<OutgoingAttachment> = emptyList(),
    /**
     * Soubory sdílené do tohohle chatu z jiné aplikace, které se ještě připravují
     * ([eu.tintera.plume.core.share.ShareRequests.pending]); nad polem za ně stojí zástupné dlaždice.
     */
    val sharedPending: PendingAttachments = PendingAttachments.None,
    /**
     * Přílohy odejdou každá zvlášť, ne v albu („Poslat jednotlivě", [attachmentBatches]). Platí
     * pro to, co právě čeká nad polem; odesláním se vrací na album.
     */
    val attachmentsSeparately: Boolean = false,
    /** Návrh popisku první fotky modelem v zařízení ([ConversationCaption]). */
    val captionSuggestion: CaptionSuggestion = CaptionSuggestion.Hidden,
    /**
     * Upravené fotky nad polem podle SOUČASNÉ cesty: z čeho vznikly a jakými tahy. Další úprava
     * začíná z originálu s těmito tahy (viz [ConversationViewModel.applyPhotoMarkup]).
     */
    val photoEdits: Map<String, PhotoEdit> = emptyMap(),
    /** Úprava fotky se právě vykresluje do souboru. */
    val markupBusy: Boolean = false,
    /** Krátké potvrzení akce, která v konverzaci nic viditelného nezmění (snackbar). */
    val notice: UiText? = null,
    /** Právě odepnutá zpráva — obrazovka k ní ukáže snackbar s „Vrátit". */
    val unpinned: ChatMessage? = null,
    /** Uživatel, kterého karta kontaktu právě přidala — obrazovka ukáže snackbar s „Vrátit". */
    val addedContact: Long? = null,
    /** Dlouhá nahrávka pokračuje z pamatované pozice — snackbar „Pokračuje od…" s „Od začátku". */
    val resumedAudio: ResumedAudio? = null,
    /** Zavolat zpátky (ťuknutí na zprávu o hovoru); vyřídí ho tlačítko hovoru v hlavičce. */
    val callRequest: CallRequest? = null,
    /** Zpráva, jejíž text se právě upravuje ve vstupním poli; `null` při běžném psaní. */
    val editing: ChatMessage? = null,
    /** Čím jde při úpravě vyměnit přílohu; `null` = výměna se nenabízí (viz [replaceableMedia]). */
    val editReplace: ReplaceMedia? = null,
    /** Nová příloha, která při uložení úpravy nahradí tu původní; `null` = příloha zůstává. */
    val editReplacement: MediaReplacement? = null,
    /** Náhled odkazu v rozepsaném textu, jak ho vrátil server; `null`, když text odkaz nemá. */
    val linkPreview: LinkPreview? = null,
    /** Odkazy v rozepsaném textu, jak stojí za sebou; víc než jeden = jde vybrat, ke kterému náhled. */
    val linkPreviewLinks: List<String> = emptyList(),
    /** Co uživatel s náhledem udělal (vybral odkaz, vypnul, velikost, poloha). Patří ke konceptu. */
    val linkPreviewOptions: LinkPreviewOptions = LinkPreviewOptions(),
    /** Zpráva krátce zvýrazněná po skoku na citaci; `null` většinu času. */
    val highlightedMessageId: Long? = null,
    /** Skok na nenačtenou zprávu, která se právě načítá (viz [PendingJump]). */
    val pendingJump: PendingJump? = null,
    /**
     * Odkud se skákalo na citaci: zprávy, ke kterým tlačítko dolů vrátí dřív, než pojede na konec
     * (poslední = nejčerstvější skok). Viz `JumpReturns.kt`.
     */
    val returnPoints: List<Long> = emptyList(),
    /**
     * Pomalý režim: kdy (epoch ms) půjde poslat další zpráva; `null` = posílat jde hned. Čas po
     * uplynutí v poli klidně zůstane — vstupní pole odpočítává samo a hotový odpočet nekreslí.
     */
    val slowModeUntil: Long? = null,
    /** Hledání v chatu; `null` = zavřené (hlavička ukazuje chat, dole je vstupní pole). */
    val search: InChatSearch? = null,
    /** Výběr člena pro hledání podle odesílatele; `null` = zavřený. */
    val memberPicker: MemberPicker? = null,
    /** Vlastní klávesnice bota nebo vynucená odpověď v chatu; `null` = žádná. */
    val replyMarkup: ChatReplyMarkup? = null,
    /** Příkazy botů v chatu — napovídání po „/" a seznam z tlačítka u pole; prázdné = žádní boti. */
    val botCommands: List<BotCommandItem> = emptyList(),
    /** Seznam příkazů otevřený tlačítkem u pole (bez ohledu na to, co je v poli). */
    val commandsOpen: Boolean = false,
    /** Mini aplikace z tlačítka nabídky bota; když je, stojí u pole místo tlačítka příkazů. */
    val botMenuApp: BotMenuApp? = null,
    /** Po kolika sekundách se nové zprávy chatu samy mažou; 0 = nemažou (odznak v hlavičce). */
    val autoDeleteTime: Int = 0,
    /** Rozepsaný dotaz na inline bota (`@gif kočka`) a jeho výsledky; `null` = žádný. */
    val inline: InlineQueryState? = null,
    /** Napovídání zmínky (`@ja`): členové k dotazu u kurzoru; `null` = nic se nenapovídá. */
    val mentionSuggestions: MentionSuggestions? = null,
    val hashtagSuggestions: HashtagSuggestions? = null,
    /**
     * Kým se do skupiny píše a kým by šlo (vlastní účet, spravovaný kanál, skupina jako anonymní
     * správce); `null` = výběr se u pole neukazuje. Viz [ConversationSendAs].
     */
    val messageSender: MessageSenderChoice? = null,
    /** Tlačítko bota, na jehož odpověď se čeká; `null` = žádné. */
    val pressingBotButton: BotButtonRef? = null,
    /** Video kolečko, které hraje se zvukem; `null` = všechna hrají potichu (nebo vůbec). */
    val soundingVideoNote: Long? = null,
    /** Odkud kolečko se zvukem hraje (čas v médiu, viz [MessageAction.PlayMediaAt]); jinak nula. */
    val soundingVideoNoteFromMs: Long = 0L,
    /** Popis bota; `null` = chat není s botem (a Start se nenabízí). */
    val botIntro: BotIntro? = null,
    /** Úvodní stránka firemního účtu do prázdného chatu ([BusinessIntroPage]); `null` = žádná. */
    val businessIntro: BusinessIntro? = null,
    /** Parametr ze startovacího odkazu, který čeká na Start ([BotStartRequests]). */
    val botStartParameter: String? = null,
    /**
     * Odpověď míří na zprávu z JINÉHO chatu („Odpovědět v jiném chatu"); `null` = odpověď tady.
     * Platí, jen dokud [replyingTo] je právě tahle zpráva.
     */
    val replyElsewhere: ReplyElsewhere? = null,
    /** Start odešel a čeká se na odpověď — tlačítko je neaktivní. */
    val startingBot: Boolean = false,
    /** Má chat naplánované zprávy? Pak je u pole hodiny, které otevřou jejich seznam. */
    val hasScheduledMessages: Boolean = false,
    /**
     * Odškrtnutí úkolů, která odešla a server je ještě nepotvrdil, podle id zprávy. Bublina je
     * kreslí hned; po odpovědi serveru (i po chybě) zmizí a platí stav ze zprávy.
     */
    val pendingChecklistMarks: Map<Long, List<PendingChecklistMark>> = emptyMap(),
    /** Useknuté články, které se právě dočítají („Číst dál"). */
    val loadingArticles: Set<Long> = emptySet(),
    /**
     * Živé polohy, které se v chatu právě sdílí (vlastní napřed) — pro dock nad konverzací.
     * Nezávisí na načtené historii: zpráva s polohou může být dávno odscrollovaná nebo mimo okno.
     */
    val liveLocations: List<ChatMessage> = emptyList(),
    /** Jednorázová událost: otevřít sheet sady samolepek z odkazu `t.me/addstickers/…`. */
    val openStickerSet: Long? = null,
    /** Jednorázová událost: otevřít náhled stylu psaní z odkazu (`InternalLink.WritingStyle`). */
    val openWritingStyle: String? = null,
    /** Běží přidání ke skupině / kanálu ([ConversationViewModel.join]). */
    val joining: Boolean = false,
    /** Běží odblokování protějšku z lišty místo pole ([ConversationViewModel.unblock]). */
    val unblocking: Boolean = false,
    /** Ztlumení chatu; `null`, dokud se nepřečte. V nabídce ⋮ a v kanálu bez práva publikovat. */
    val muted: Boolean? = null,
    /** Co jde s chatem udělat proti spamu (nahlásit, zablokovat); `null`, dokud to nedorazí. */
    val spam: SpamActions? = null,
    /** Reklamy k zobrazení. Podle Telegram ToS se nesmí filtrovat ani skrývat. */
    val sponsored: List<SponsoredMessage> = emptyList(),
    /** Text právě letící ze vstupního pole do bubliny; `null` když se nic neodesílá. */
    val flight: MessageFlight? = null,
    /** Od nejnovější po nejstarší. */
    val messages: List<ChatMessage> = emptyList(),
    /**
     * Klíč položky v seznamu pro zprávy, kterým TDLib po odeslání změnil id: nové id → dočasné.
     *
     * Bez toho by potvrzení doručení znamenalo pro `LazyColumn` odebrání jedné položky a přidání
     * jiné — bublina by problikla. Ostatní zprávy tu nejsou a klíčem je jim rovnou id.
     */
    val itemKeys: Map<Long, Long> = emptyMap(),
    val loading: Boolean = false,
    val reachedStart: Boolean = false,
    /**
     * Načtené okno sahá až k NEJNOVĚJŠÍ zprávě chatu. Po skoku na starou zprávu (hledání,
     * citace) je v [messages] jen okno kolem ní a nejnovější zprávy chybí — dokud se k nim
     * nedostránkuje, nové zprávy se do seznamu nepřidávají, jinak by v něm vznikla díra.
     */
    val reachedEnd: Boolean = true,
    /**
     * Pořadové číslo načteného okna. Zvedá se, kdykoli se [messages] VYMĚNÍ celé (skok do
     * historie, návrat k přítomnosti), ne při stránkování. Obrazovka podle něj zakládá nový stav
     * seznamu — viz `listState` v `ConversationScreen`.
     */
    val window: Int = 0,
    val error: UiText? = null,
) {
    /** Konverzace zúžená na část chatu (vlákno komentářů, téma): hlavička patří jí, ne chatu. */
    val narrowed: Boolean get() =
        threadRootId != null || forumTopicId != null || savedTopicId != null || directTopicId != null

    /**
     * Jestli se u připravené přílohy smí nabídnout mizení — pro [attachmentCount] příloh.
     * Pravidlo je [selfDestructAllowed]; dokud hlavička chatu nedorazí, nesmí se nic.
     */
    /**
     * Do chatu se smí psát: vstupní pole, odpověď swipem. Dokud hlavička nedorazí, bere se, že ano.
     * Zablokovanému protějšku ne — místo pole je „Odblokovat" ([showsUnblock]).
     */
    val canWrite: Boolean
        get() = !peerBlocked && (info == null || (!info.canJoin && info.writeAccess == WriteAccess.Allowed))

    /**
     * Protějšek soukromého (i tajného) chatu je zablokovaný. Stav nese [spam] — čte se při
     * otevření a drží živě `blockChanges()`; dokud nedorazí, zablokovaný není.
     */
    val peerBlocked: Boolean
        get() = spam?.isBlocked == true

    /**
     * Místo pole „Odblokovat" — jen kde by jinak pole bylo. Tajný chat, který psát nedovolí sám
     * (čeká na přijetí, je zavřený), si nechá svou větu: odblokování by na tom nic nezměnilo.
     */
    val showsUnblock: Boolean
        get() = peerBlocked && (info?.writeAccess ?: WriteAccess.Allowed) == WriteAccess.Allowed

    /**
     * Které druhy obsahu chat přijme. Dokud hlavička nedorazí, neomezuje se nic — ikona, která
     * by problikla a zmizela, je horší než ikona, po které přijde chyba jednou za čas.
     */
    val content: ContentAccess
        get() = info?.content ?: ContentAccess.All

    fun canSelfDestruct(attachmentCount: Int = attachments.size): Boolean =
        info != null && selfDestructAllowed(!info.isGroup, info.isSavedMessages, attachmentCount)

    /**
     * Klíč BLOKU, do kterého zpráva patří — u alba klíč celého alba, ne ťuknuté fotky.
     * `null`, když zpráva v načteném okně není.
     */
    /**
     * Bloky (klíč → zpráva, na kterou se ptát po právech) mezi zprávami [fromId] a [toId] včetně,
     * v pořadí seznamu. Album je jeden blok, i když tah přejede jen část jeho fotek.
     */
    fun blocksBetween(fromId: Long, toId: Long): Map<Long, Long> {
        val from = messages.indexOfFirst { it.id == fromId }
        val to = messages.indexOfFirst { it.id == toId }
        if (from < 0 || to < 0) return emptyMap()
        val blocks = LinkedHashMap<Long, Long>()
        for (index in minOf(from, to)..maxOf(from, to)) {
            val id = messages[index].id
            val key = blockKeyOf(id) ?: continue
            blocks.getOrPut(key) { id }
        }
        return blocks
    }

    /** V bloku zprávy [messageId] je co zkopírovat — popisek alba nemusí být na ní samé. */
    fun blockHasText(messageId: Long): Boolean =
        albumMemberIds(messageId).mapNotNull { id -> messages.firstOrNull { it.id == id } }.any { it.copyableText().isNotBlank() }

    fun blockKeyOf(messageId: Long): Long? {
        val message = messages.firstOrNull { it.id == messageId } ?: return null
        val album = message.mediaAlbumId
        // Blok nese klíč své NEJSTARŠÍ zprávy, stejně jako položka v seznamu (viz `conversationItems`).
        val oldest = if (album == 0L) message else messages.filter { it.mediaAlbumId == album }.minBy { it.id }
        return keyOf(oldest)
    }

    /**
     * Id vybraných zpráv od nejstarší, i s ostatními zprávami vybraných alb.
     *
     * Vzestupně podle id: id zpráv jsou v chatu rostoucí, takže je to chronologické pořadí —
     * a v něm se má kopírovat i přeposílat.
     */
    fun selectedMessageIds(): List<Long> {
        val keys = selection?.keys.orEmpty()
        if (keys.isEmpty()) return emptyList()
        return messages.filter { keyOf(it) in keys }
            .flatMap { albumMemberIds(it.id) }
            .distinct()
            .sorted()
    }

    /** Id všech načtených zpráv alba, do kterého zpráva patří; u samostatné zprávy jen ona. */
    fun albumMemberIds(messageId: Long): List<Long> {
        val album = messages.firstOrNull { it.id == messageId }?.mediaAlbumId ?: return listOf(messageId)
        if (album == 0L) return listOf(messageId)
        return messages.filter { it.mediaAlbumId == album }.map { it.id }
    }

    /** Stabilní klíč položky zprávy; přežije změnu id po odeslání. */
    fun keyOf(message: ChatMessage): Long = itemKeys[message.id] ?: message.id

    /**
     * Zpráva, která dorazila updatem nebo se vrátila z odeslání.
     *
     * **Rozepsanou zprávu, kterou už nahradilo potvrzení odeslání, ZAHODÍ.** Potvrzení totiž
     * nemusí dorazit až po ní: `newMessages` a `sentMessageUpdates` jsou dva samostatné odběry
     * a jejich pořadí není ničím zaručené. Když se prohodí, vrátila by se do seznamu dočasná
     * verze zprávy, která už v něm je pod novým id — a protože si podle [itemKeys] obě drží
     * TENTÝŽ klíč, `LazyColumn` na to spadl („Key … was already used").
     *
     * Ověřuje se to proti HODNOTÁM [itemKeys], tedy dočasným id potvrzených zpráv. Klíče jsou
     * nová id a těch se dotaz netýká.
     */
    fun withMessage(message: ChatMessage): ConversationState = when {
        message.id in itemKeys.values -> this
        reachedEnd -> copy(messages = merge(messages, listOf(message)))
        /*
         * Okno je v minulosti (viz [reachedEnd]). Cizí nová zpráva by za oknem udělala díru,
         * takže se jen zahodí — dorazí se stránkováním k novějším. Vlastní ODESÍLANÁ zpráva ale
         * znamená, že uživatel chce být dole: seznam začne znovu od ní, starší se dotáhnou
         * obvyklým stránkováním a obrazovka odroluje dolů.
         */
        message.isOutgoing && message.sendState == SendState.Sending -> copy(
            messages = listOf(message),
            reachedStart = false,
            reachedEnd = true,
            window = window + 1,
            scrollTarget = ScrollTarget(message.id, ScrollAnchor.Bottom),
        )
        else -> this
    }

    /**
     * Okno kolem zprávy (skok do historie). Nahradí, co bylo načtené — mezi starým a novým
     * oknem by jinak zůstala díra. O obou koncích se neví nic, zjistí se stránkováním.
     */
    fun withWindow(page: List<ChatMessage>): ConversationState =
        copy(messages = merge(emptyList(), page), reachedStart = false, reachedEnd = false, window = window + 1)

    /**
     * Stránka novějších zpráv nad [newestId]. Jen když okno mezitím nikdo nevyměnil (skok jinam,
     * odeslání zprávy) — jinak by se do nového seznamu vmíchala stránka ze starého. Stránka bez
     * novějších zpráv znamená, že okno došlo k přítomnosti.
     */
    fun withNewerPage(newestId: Long, page: List<ChatMessage>): ConversationState {
        if (reachedEnd || messages.firstOrNull()?.id != newestId) return this
        val newer = page.filter { it.id > newestId }
        return copy(messages = merge(messages, newer), reachedEnd = newer.isEmpty())
    }

    /** Stránka starších zpráv pod [oldestId]; stejná pojistka jako [withNewerPage]. */
    fun withOlderPage(oldestId: Long, page: List<ChatMessage>): ConversationState {
        if ((messages.lastOrNull()?.id ?: 0L) != oldestId) return this
        return copy(messages = merge(messages, page), reachedStart = page.isEmpty())
    }

    /**
     * Potvrzení (nebo selhání) odeslání. TDLib zprávě ZMĚNÍ id, takže ji nestačí aktualizovat —
     * původní se musí ze seznamu odebrat, jinak by tam byla dvakrát.
     *
     * Klíč položky ale zůstává PŮVODNÍ. Změna klíče znamená pro `LazyColumn` jinou položku: stará
     * by odprchla, nová naskočila a z potvrzení doručení by byl problik celé bubliny — navíc
     * uprostřed letu ze vstupního pole, jehož cíl by zmizel.
     */
    fun withSentMessage(oldId: Long, message: ChatMessage): ConversationState = copy(
        messages = merge(messages.filterNot { it.id == oldId }, listOf(message)),
        itemKeys = itemKeys - oldId + (message.id to (itemKeys[oldId] ?: oldId)),
    )
}

/** Tlačítko bota určené pozicí v klávesnici zprávy. */
data class BotButtonRef(val messageId: Long, val row: Int, val column: Int)

/**
 * Nápověda do prázdného pole, kterou si přeje bot; `null` = výchozí. U vynucené odpovědi jen
 * tehdy, když se opravdu odpovídá na tu zprávu — jinak by nápověda mluvila o něčem jiném.
 */
val ConversationState.inputPlaceholder: String?
    get() = when (val markup = replyMarkup) {
        is ChatReplyMarkup.Keyboard -> markup.placeholder.ifEmpty { null }
        is ChatReplyMarkup.ForceReply -> markup.placeholder.takeIf { it.isNotEmpty() && replyingTo?.id == markup.messageId }
        null -> null
    }

/**
 * Spotřebovala odpověď odeslaná jinde ([sent], formulář ankety) tu rozepsanou tady? Jen když
 * se odpovídá pořád na tutéž zprávu — mezitím mohl uživatel začít odpovídat jinam.
 *
 * Odpověď se nezahazuje hned při otevření formuláře — kdo ho zavře, má ji mít dál.
 */
/**
 * Karty sdíleného kontaktu [userId] nabízejí (ne)přidání do kontaktů podle [addable] — po přidání
 * a po jeho vrácení. Týká se všech karet téhož člověka v konverzaci, ne jen té ťuknuté.
 */
internal fun ConversationState.withContactAddable(userId: Long, addable: Boolean): ConversationState =
    copy(
        messages = messages.map { message ->
            val contact = message.media as? MessageMedia.Contact
            if (contact?.userId == userId) message.copy(media = contact.copy(canAddToContacts = addable)) else message
        },
    )

internal fun ConversationState.replyConsumedBy(sent: ReplyRequest): Boolean =
    replyingTo?.id == sent.messageId


/** Výběr kontaktu ke sdílení; filtruje se lokálně podle jména, kontaktů bývají desítky. */
/**
 * Nedávno odeslané soubory k novému odeslání. [selected] drží pořadí ťuknutí — tak odejde album.
 */
data class RecentFilesSheet(
    /** `null` = načítá se. */
    val files: List<RecentFile>? = null,
    val query: String = "",
    val selected: List<Int> = emptyList(),
    val error: UiText? = null,
) : ConversationSheet {
    /** Album unese nejvýš deset souborů; další se vybrat nedá. */
    val canSelectMore: Boolean get() = selected.size < MAX_RECENT_FILES
}

/** Kolik souborů jde poslat najednou — album (`sendMessageAlbum`) víc neunese. */
const val MAX_RECENT_FILES = 10

data class ContactPicker(
    val loading: Boolean = false,
    val contacts: List<ChatSummary> = emptyList(),
    val query: String = "",
    /** Vlastní účet — řádek „Můj kontakt" nad kontakty; `null`, dokud se nenačte. */
    val me: MessageMedia.Contact? = null,
) : ConversationSheet {
    /** Vlastní kontakt se nabízí jen bez dotazu: hledá se v kontaktech, ne v sobě. */
    val showsMe: Boolean get() = me != null && query.isBlank()

    val shown: List<ChatSummary>
        get() = query.trim().let { q -> if (q.isEmpty()) contacts else contacts.filter { it.title.contains(q, ignoreCase = true) } }
}

/**
 * Mini aplikace, kterou chce konverzace otevřít. [launch] = přes `openWebApp` (tlačítko pod
 * zprávou, nabídka bota), jinak jen adresa (`getWebAppUrl`: vlastní klávesnice, tlačítko nad
 * výsledky inline bota). [keyboardButtonText] jen u vlastní klávesnice — s ním smí mini aplikace
 * poslat data. [main] = hlavní mini aplikace bota (`getMainWebApp`), [shortName] = pojmenovaná
 * z odkazu `t.me/bot/app`; [url] je u obou prázdná.
 */
data class WebAppRequest(
    val botUserId: Long,
    val url: String,
    val launch: Boolean,
    val keyboardButtonText: String? = null,
    val main: Boolean = false,
    val startParameter: String = "",
    /** Pojmenovaná mini aplikace z odkazu `t.me/bot/app` (`getWebAppLinkUrl`). */
    val shortName: String = "",
    /** Strážní bot schvalující vstup do chatu (`getGuardBotWebAppUrl`); jinak 0. */
    val guardQueryId: Long = 0,
)

/** Výběr pro tlačítko bota „vyber lidi" ([users]) / „vyber chat" ([chat]) ve zprávě [messageId]. */
data class BotShareRequest(val messageId: Long, val users: BotUsersRequest? = null, val chat: BotChatRequest? = null)

/** Přihlášení na web z tlačítka bota, které čeká na potvrzení. */
data class LoginRequest(val messageId: Long, val buttonId: Long, val prompt: LoginUrlPrompt.Confirm)

/** Tlačítko bota s inline dotazem do chatu, který se teprve vybere ([SwitchInlineTarget.Chosen]). */
data class SwitchInlinePick(val bot: String, val query: String, val target: SwitchInlineTarget.Chosen)

/** Sheet se stavem účasti v soutěži ze zprávy [messageId]; [status] je `null`, dokud nedorazí. */
data class GiveawaySheet(
    val messageId: Long,
    val status: GiveawayStatus? = null,
    val failed: Boolean = false,
    val codeCopied: Boolean = false,
) : ConversationSheet

/** Příběh, který se má otevřít v prohlížeči: kdo ho zveřejnil a jeho id. */
data class StoryTarget(val posterChatId: Long, val storyId: Int)

/** Cesta, pod kterou přílohu zná vestavěná galerie (viz [galleryPath] nad záznamy úprav). */
fun ConversationState.galleryPath(path: String): String = photoEdits.galleryPath(path)

/** Požadavek na hovor ze zprávy o hovoru; každý je nová instance, i dva stejné po sobě. */
class CallRequest(val video: Boolean)

/**
 * Sloučí novou dávku do stávajícího seznamu.
 *
 * Deduplikuje podle id (překryv stránek i editace přijdou jako tatáž zpráva) a udrží řazení
 * od nejnovější. Novější verze téže zprávy přebíjí starší.
 */
internal fun merge(current: List<ChatMessage>, incoming: List<ChatMessage>): List<ChatMessage> {
    if (incoming.isEmpty()) return current

    val byId = LinkedHashMap<Long, ChatMessage>(current.size + incoming.size)
    current.forEach { byId[it.id] = it }
    incoming.forEach { byId[it.id] = it }

    return byId.values.sortedByDescending { it.id }
}

/**
 * Kolik emoji se vejde do rychlého řádku.
 *
 * Šest jako v Google Messages — na jeden řádek se vejdou i na úzkém telefonu vedle tlačítka „+".
 */
private const val MAX_QUICK_REACTIONS = 6

/** Médium článku podle pořadí; jen z načtené zprávy — co je vidět, je načtené. */
internal fun ConversationState.articleMedia(messageId: Long, index: Int): MessageMedia? =
    messages.firstOrNull { it.id == messageId }?.article?.media?.firstOrNull { it.index == index }?.media

/** Ze kterého výběru se bere nová příloha při úpravě: fotky a videa, soubory, nebo GIFy. */
enum class ReplaceMedia { Visual, File, Gif }

/**
 * Čím jde přílohu zprávy vyměnit. Fotka a video jen fotkou nebo videem (v albu server dovolí
 * právě tuhle záměnu), soubor a skladba souborem, GIF GIFem z výběru; ostatní (hlasovka,
 * kolečko, samolepka) se při úpravě nevyměňují. Rozhoduje i server ([canEditMedia] z `MessageProperties`): mizející zprávu
 * vyměnit nedovolí.
 */
internal fun replaceableMedia(message: ChatMessage, canEditMedia: Boolean): ReplaceMedia? {
    if (!canEditMedia) return null
    return when (message.media) {
        is MessageMedia.Photo, is MessageMedia.Video -> ReplaceMedia.Visual
        is MessageMedia.Document, is MessageMedia.Audio -> ReplaceMedia.File
        is MessageMedia.Animation -> ReplaceMedia.Gif
        else -> null
    }
}

/** Sedí nová příloha k tomu, co se vyměňuje? Fotku nelze vyměnit za soubor ani naopak. */
internal fun ReplaceMedia.accepts(attachment: OutgoingAttachment): Boolean = when (this) {
    ReplaceMedia.Visual -> attachment is OutgoingAttachment.Photo || attachment is OutgoingAttachment.Video
    ReplaceMedia.File -> attachment is OutgoingAttachment.Document || attachment is OutgoingAttachment.Audio
    // GIF se bere z výběru GIFů ([MediaReplacement.Gif]), ne jako soubor z telefonu.
    ReplaceMedia.Gif -> false
}

/** Odpověď [optionId] ankety ve zprávě [messageId] čeká na potvrzení smazání; [text] ji v dialogu pojmenuje. */
data class PendingPollOptionDelete(val messageId: Long, val optionId: String, val text: String)

/** Odkaz [link] ze zprávy, na jehož web se dá přihlásit ([prompt] říká kam a co web dostane). */
data class ExternalLogin(val link: String, val prompt: LoginUrlPrompt.Confirm)

