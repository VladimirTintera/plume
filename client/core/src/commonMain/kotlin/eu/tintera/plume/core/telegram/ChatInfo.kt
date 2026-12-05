package eu.tintera.plume.core.telegram

import eu.tintera.plume.core.ui.UiText

/** Připnuté zprávy chatu. */
data class PinnedMessages(
    /** Od nejnovější po nejstarší. Prázdné, když nic připnuté není. */
    val messages: List<ChatMessage>,
    /** Smí uživatel zprávy odepínat? Ve skupině to je právo, v soukromém chatu vždycky. */
    val canUnpin: Boolean,
)

/**
 * Stránka výsledků hledání v chatu. Stačí id — zprávu samotnou načte skok na ni.
 * [total] je odhad serveru (`null`, když ho neví), [nextFromMessageId] `null` = další nejsou.
 */
data class ChatSearchPage(
    val messageIds: List<Long>,
    val total: Int?,
    val nextFromMessageId: Long?,
    /** Co o výsledcích ukáže seznam (úryvek, čas, odesílatel), v pořadí [messageIds]. */
    val hits: List<ChatSearchHit> = emptyList(),
)

/**
 * Výsledek hledání v konverzaci pro seznam výsledků: jak by zprávu ukázal náhled v seznamu chatů
 * ([text], „Fotka" u médií bez popisku), kdy přišla a kdo ji ve skupině napsal.
 */
data class ChatSearchHit(
    val messageId: Long,
    val text: UiText,
    /** Unixový čas. */
    val date: Int,
    val isOutgoing: Boolean,
    /** Kdo zprávu ve SKUPINĚ napsal; u vlastní a v soukromém chatu `null`. */
    val senderName: String? = null,
)

/** Co je v exportu chatu z jiné aplikace (`MessageFileType`): soukromý chat s [name], nebo skupina. */
sealed interface ChatExportKind {
    data class Private(val name: String) : ChatExportKind
    data class Group(val title: String) : ChatExportKind
}

/** Hlavička konverzace. */
data class ChatInfo(
    val id: Long,
    val title: String,
    /**
     * Id poslední zprávy, kterou si protějšek přečetl.
     *
     * Stav „přečteno" **není ve zprávě samotné** — je to posuvný ukazatel na chatu. Všechny
     * odchozí zprávy s menším nebo rovným id jsou přečtené. Mění se updatem, ne přeposláním zpráv.
     */
    val lastReadOutboxMessageId: Long,
    /**
     * Id poslední zprávy, kterou si přečetl uživatel.
     *
     * Protipól [lastReadOutboxMessageId]: ten mluví o protějšku, tenhle o nás. Všechno s vyšším
     * id je nepřečtené — právě nad tím se v konverzaci kreslí předěl.
     */
    val lastReadInboxMessageId: Long,
    /**
     * Kolik zpráv je nepřečtených.
     *
     * Bez něj se to z [lastReadInboxMessageId] nedá spolehlivě odvodit: v chatu, kde jsme poslední
     * zprávu napsali my, je ukazatel starší než ta zpráva, a přesto není co číst.
     */
    val unreadCount: Int,
    /** `fileId` malé varianty avataru, nebo `null` když chat obrázek nemá. */
    val avatarFileId: Int?,
    /**
     * U skupin a kanálů se nad zprávami zobrazuje jméno odesílatele; v soukromém chatu by to byl
     * šum, protože odesílatelé jsou právě dva.
     */
    val isGroup: Boolean,
    /** Kanál. Počítá se i do [isGroup]; tady jde o rozlišení „členové" vs. „odběratelé". */
    val isChannel: Boolean,
    /**
     * Uložené zprávy (chat sám se sebou). Připnutí tu nemá koho upozorňovat ani s kým se dělit,
     * takže se na nic neptá.
     */
    val isSavedMessages: Boolean,
    /**
     * Chat Odpovědi (`replies_bot_chat_id`): sem chodí odpovědi na komentáře ze všech kanálů.
     * Odesílatele odtud jde zablokovat ([ConversationRepository.blockFromReplies]).
     */
    val isReplies: Boolean = false,
    /** Rozepsaný text z minula (i z jiného zařízení), nebo `null`. */
    val draftText: String?,
    /** Ruční formátování [draftText] (tučné, citace…), jak ho koncept nese. */
    val draftFormats: List<FormatSpan> = emptyList(),
    /**
     * Uživatel ve skupině nebo kanálu není a přidat se může — chat otevřel z globálního hledání.
     * Místo vstupního pole je pak tlačítko „Přidat se": psát do cizí skupiny nejde a v kanálu
     * nejde nikdy.
     */
    val canJoin: Boolean = false,
    /**
     * Základní skupina převedená na supergroupu: id NOVÉHO chatu. Do staré se nepíše a nikoho
     * se do ní nezve — místo pole a pruhů vede konverzace do nové skupiny.
     */
    val upgradedToChatId: Long? = null,
    /**
     * Smí se do chatu psát ([writeAccess]). Kde ne, konverzace místo vstupního pole ukáže, co se
     * dělat dá — pole, ze kterého zpráva skončí chybou, je horší než žádné.
     */
    val writeAccess: WriteAccess = WriteAccess.Allowed,
    /**
     * Které druhy obsahu chat přijme. Skupina může povolit text a zakázat fotky; sponka, výběr
     * samolepek a mikrofon se podle toho schovají, aby odeslání neskončilo chybou.
     */
    val content: ContentAccess = ContentAccess.All,
    /** Zpráva, na kterou koncept odpovídá, nebo `null`. */
    val draftReplyToMessageId: Long?,
    /** Volba náhledu odkazu uložená s konceptem, nebo `null` (rozhoduje server). */
    val draftLinkPreview: LinkPreviewOptions? = null,
    /** Citovaný úryvek odpovědi v konceptu, nebo `null` (odpověď na celou zprávu). */
    val draftReplyQuote: ReplyQuote? = null,
    /** Odpověď konceptu míří na zprávu z jiného chatu (`InputMessageReplyToExternalMessage`). */
    val draftReplyFromChatId: Long? = null,
    /** Ověřený, podvod, falešný (viz [Verification]) — štítek u jména v hlavičce. */
    val verification: Verification? = null,
    /** Tajný chat — zámek u jména, zákaz snímků obrazovky. */
    val isSecret: Boolean = false,
    /** Zprávy do chatu odcházejí bez zvuku, pokud se při odeslání nezvolí jinak. */
    val defaultSilent: Boolean = false,
    /** Jestli a jak jde vymazat historii chatu; `null` = nejde (kanál, veřejná skupina…). */
    val clearHistory: ClearHistoryRights? = null,
    /** Barva avataru bez fotky, viz [ChatSummary.avatarColorId]. */
    val avatarColorId: Long = id,
    /** Vlastní emoji statusu za jménem v hlavičce (viz [statusEmojiId]), nebo `null`. */
    val emojiStatus: Long? = null,
    /**
     * Proč server celý chat tady nedovolí ukázat (omezení podle země nebo platformy), nebo `null`.
     * Konverzace pak místo zpráv a pole ukáže jen tenhle důvod.
     */
    val restriction: String? = null,
    /**
     * Chat je označený jako citlivý a uživatel si citlivý obsah nepovolil: konverzace napřed
     * varuje a obsah ukáže až na „přesto zobrazit".
     */
    val sensitive: Boolean = false,
    /**
     * Chat chrání obsah (`has_protected_content`): nesmí se z něj kopírovat, přeposílat ani
     * ukládat. Akce u zprávy (kalendář, QR platba) by ho vynesly taky, proto se nenabízejí.
     */
    val protectsContent: Boolean = false,
    /**
     * Téma, do kterého je konverzace zúžená (skupina s tématy), nebo `null`. Hlavička pak ukazuje
     * téma, ne skupinu; nepřečtené, koncept a právo psát jsou tématu, ne celé skupiny.
     */
    val topic: TopicHeader? = null,
    /** Téma Uložených zpráv, do kterého je konverzace zúžená; hlavička pak ukazuje zdrojový chat. */
    val savedTopic: SavedTopicHeader? = null,
    /**
     * Komu jde z chatu zavolat: protějšek soukromého i tajného chatu, když je to člověk (ne bot,
     * ne vlastní účet) a hovory od nás přijímá (`canBeCalled` — soukromí hovorů). Jinak `null`.
     */
    val callUserId: Long? = null,
    /**
     * Soukromý nebo tajný chat s ČLOVĚKEM — ne s botem ani se sebou. Na rozdíl od [callUserId]
     * nezávisí na soukromí hovorů (prázdný chat s ním nabízí samolepku na pozdrav).
     */
    val isWithPerson: Boolean = false,
    /** Protějšek přijímá i videohovory (`supportsVideoCalls`). */
    val callSupportsVideo: Boolean = false,
    /** Skupina nebo bot s tématy — chat otevřený jako zprávy jde přepnout na seznam témat. */
    val isForum: Boolean = false,
    /** Vlákno přímých zpráv kanálu, do kterého je konverzace zúžená; hlavička ukazuje odesílatele. */
    val directTopic: DirectTopicHeader? = null,
    /**
     * Kanál má zapnuté přímé zprávy a tohle je chat, do kterého se mu píše
     * (`SupergroupFullInfo.directMessagesChatId`); `null` jinde. Kanál, kde se jen čte, pak
     * místo pole nabídne „Napsat kanálu".
     */
    val directMessagesChatId: Long? = null,
    /**
     * Přímé zprávy kanálu, které uživatel spravuje (`isAdministeredDirectMessagesGroup`): celý
     * chat jsou vlákna po odběratelích, a psát se dá jen do jednoho z nich.
     */
    val isDirectMessagesAdmin: Boolean = false,
    /** Chat přímých zpráv kanálu (i u odběratele): hlavička ho odliší od kanálu samotného. */
    val isDirectMessages: Boolean = false,
)

data class ChatAccess(
    val canJoin: Boolean,
    val writeAccess: WriteAccess,
    /** Co se smí poslat, když se smí psát. Viz [ContentAccess]. */
    val content: ContentAccess = ContentAccess.All,
)

/** Druhá strana převodu skupiny: [chatId] je stará základní skupina, nebo ([toNewGroup]) ta nová. */
data class GroupUpgradeLink(val chatId: Long, val toNewGroup: Boolean)

/**
 * Co jde s historií chatu udělat (`Chat.canBeDeletedOnlyForSelf` / `canBeDeletedForAllUsers`).
 * [forAll]: smazat celou historii i ostatním. [byDate]: jen zprávy z vybraných dnů
 * (`deleteChatMessagesByDate`) — TDLib to umí jen v soukromém chatu a základní skupině.
 * [forAllByDate]: po dnech i ostatním — jen v soukromém chatu.
 */
data class ClearHistoryRights(val forAll: Boolean, val byDate: Boolean, val forAllByDate: Boolean = false)
