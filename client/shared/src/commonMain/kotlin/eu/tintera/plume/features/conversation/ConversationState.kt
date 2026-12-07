package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.PendingBotMessage
import eu.tintera.plume.core.telegram.MessageSenderChoice
import eu.tintera.plume.core.telegram.MediaReplacement
import eu.tintera.plume.core.telegram.PendingChecklistMark
import eu.tintera.plume.core.telegram.ReplyQuote
import eu.tintera.plume.core.telegram.BotCommandItem
import eu.tintera.plume.core.telegram.BotMenuApp
import eu.tintera.plume.core.telegram.UnreadMarks
import eu.tintera.plume.core.telegram.ChatReplyMarkup
import eu.tintera.plume.core.telegram.SenderInfo
import eu.tintera.plume.core.telegram.InternalLink
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.telegram.ChatActivity
import eu.tintera.plume.core.telegram.ChatAppearance
import eu.tintera.plume.core.telegram.ChatInfo
import eu.tintera.plume.core.telegram.ContentAccess
import eu.tintera.plume.core.navigation.BotStartRequests
import eu.tintera.plume.core.telegram.BotIntro
import eu.tintera.plume.core.telegram.BusinessIntro
import eu.tintera.plume.core.telegram.WriteAccess
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.LinkPreview
import eu.tintera.plume.core.telegram.LinkPreviewOptions
import eu.tintera.plume.core.telegram.SpamActions
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.OutgoingAttachment
import eu.tintera.plume.core.telegram.GroupMembers
import eu.tintera.plume.core.telegram.Presence
import eu.tintera.plume.core.telegram.SendState
import eu.tintera.plume.core.telegram.SponsoredMessage
import eu.tintera.plume.core.ui.PendingAttachments
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.features.conversation.items.MessageAction
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.map
import eu.tintera.plume.core.telegram.InlineQueryState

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

/** Video k otevření v prohlížeči od [seconds] (čas v médiu). */
data class MediaAt(val messageId: Long, val seconds: Int)

/** Skok na zprávu, která se teprve načítá; obrazovka mezitím odjíždí směrem k ní. */
data class PendingJump(val messageId: Long, val older: Boolean)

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

data class ConversationState(
    val info: ChatInfo? = null,
    /** Název a fotka ze seznamu chatů pro hlavičku, než dorazí [info] (viz [headerLook]). */
    val headerPreview: ChatAppearance? = null,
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
    /** Smazané zprávy; pozdě zpracovaný update ani stránka historie je nevrátí ([mergedWith]). */
    val deletedIds: Set<Long> = emptySet(),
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
     * Jméno protějšku pro citace (v soukromém chatu zprávy jméno odesílatele nenesou). Než dorazí
     * [info], z paměti seznamu chatů ([headerPreview]): historie z lokální databáze `chatInfo`
     * předběhne a citace by se po otevření chatu na pár snímků jmenovaly „Odpověď".
     */
    val partnerTitle: String? get() = info?.title ?: headerPreview?.takeUnless { narrowed }?.title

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
        reachedEnd -> copy(messages = mergedNew(message))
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
        copy(messages = mergedWith(page, base = emptyList()), reachedStart = false, reachedEnd = false, window = window + 1)

    /**
     * Stránka novějších zpráv nad [newestId]. Jen když okno mezitím nikdo nevyměnil (skok jinam,
     * odeslání zprávy) — jinak by se do nového seznamu vmíchala stránka ze starého. Stránka bez
     * novějších zpráv znamená, že okno došlo k přítomnosti.
     */
    fun withNewerPage(newestId: Long, page: List<ChatMessage>): ConversationState {
        if (reachedEnd || messages.firstOrNull()?.id != newestId) return this
        val newer = page.filter { it.id > newestId }
        return copy(messages = mergedWith(newer), reachedEnd = newer.isEmpty())
    }

    /** Stránka starších zpráv pod [oldestId]; stejná pojistka jako [withNewerPage]. */
    fun withOlderPage(oldestId: Long, page: List<ChatMessage>): ConversationState {
        if ((messages.lastOrNull()?.id ?: 0L) != oldestId) return this
        return copy(messages = mergedWith(page), reachedStart = page.isEmpty())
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
        messages = mergedWith(listOf(message), base = messages.filterNot { it.id == oldId }),
        itemKeys = itemKeys - oldId + (message.id to (itemKeys[oldId] ?: oldId)),
    )
}

/** Tlačítko bota určené pozicí v klávesnici zprávy. */
data class BotButtonRef(val messageId: Long, val row: Int, val column: Int)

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
