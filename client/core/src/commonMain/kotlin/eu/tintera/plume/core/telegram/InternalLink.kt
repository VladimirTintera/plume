package eu.tintera.plume.core.telegram

/**
 * Odkaz na Telegram, který aplikace otevře sama, místo aby ho poslala do prohlížeče
 * ([ChatRepository.resolveLink]). Co odkaz znamená, rozhoduje TDLib (`getInternalLinkType`) —
 * zná všechny podoby (`t.me/…`, `telegram.me/…`, `tg://…`), my jen vybíráme, co umíme ukázat.
 */
sealed interface InternalLink {
    /**
     * Chat: veřejný (`t.me/jméno`), člověk podle čísla (`t.me/+420…`) nebo z kontaktního odkazu
     * (`t.me/contact/…`), Uložené zprávy, případně chat z pozvánky, kde už uživatel je.
     *
     * - [draftText] je text, který odkaz předvyplní do pole (`?text=…`). Jen se VLOŽÍ, neodešle —
     *   napsal ho autor odkazu, ne uživatel.
     * - [openProfile] = odkaz chce profil, ne konverzaci (`?profile`).
     * - [offerContact] = kontaktní odkaz na člověka, který v kontaktech ještě NENÍ: otevře se
     *   profil (s [openProfile]) a „Přidat do kontaktů" je v něm hlavní akce — kvůli tomu si
     *   lidé kontaktní odkaz / QR kód vyměňují.
     */
    data class Chat(
        val chatId: Long,
        val draftText: String? = null,
        val openProfile: Boolean = false,
        val offerContact: Boolean = false,
    ) : InternalLink

    /**
     * Text ke sdílení (`t.me/share/url?url=…&text=…`): otevře výběr chatu jako sdílení ze
     * systému, text pak čeká nad polem vybraného chatu. Nic se neposílá samo.
     */
    data class ShareText(val text: String) : InternalLink

    /**
     * Proxy (`t.me/proxy?…`, `t.me/socks?…`). Nic se nepřidá samo: odkaz může poslat kdokoli
     * a proxy vidí, kam se aplikace připojuje — přidává se až po potvrzení.
     */
    data class Proxy(val config: ProxyConfig) : InternalLink

    /**
     * Odkaz na zprávu. [messageId] je `null`, když chat otevřít jde, ale zprávu samotnou server
     * nevydal (smazaná, soukromý chat bez přístupu ke starší historii) — otevře se aspoň chat.
     */
    data class Message(
        val chatId: Long,
        val messageId: Long?,
        /** Téma skupiny s tématy, ve kterém zpráva je; `null` mimo témata. */
        val topicId: Int? = null,
    ) : InternalLink

    /** Pozvánka do chatu, ve kterém uživatel není. Nejdřív náhled, přidává se až na potvrzení. */
    data class Invite(val link: String, val preview: InvitePreview) : InternalLink

    /** Sada samolepek (`t.me/addstickers/…`). */
    data class StickerSet(val setId: Long) : InternalLink

    /**
     * Spuštění bota s parametrem (`t.me/bot?start=…`). [autostart] = pustit hned, bez tlačítka
     * Start (`InternalLinkTypeBotStart.autostart`); jinak chat nabídne Start a parametr pošle
     * až ono.
     */
    data class BotStart(val chatId: Long, val parameter: String, val autostart: Boolean) : InternalLink

    /**
     * Přidání bota do skupiny (`t.me/bot?startgroup=…`). Skupinu vybírá uživatel; [asAdmin] =
     * bot chce být rovnou správcem (odkaz nese práva, `administratorRights`). Odkaz ([url]) se
     * nese celý: práva i parametr si při přidání přečte znovu hranice TDLib ([ChatRepository.addBotToGroup]).
     */
    data class BotStartInGroup(val url: String, val botChatId: Long, val asAdmin: Boolean) : BotPicker

    /** Odkaz na bota, který otevře vlastní výběr (skupiny, lidí); obrazovky ho vedou jednou cestou. */
    sealed interface BotPicker : InternalLink

    /**
     * Pozvánka k botovi (`InternalLinkTypeBotInvite`): vlastník bota vybere až
     * [BOT_INVITE_LIMIT] lidí, kterým se otevře chat s ním ([ChatRepository.inviteUsersToBot]).
     * Kdo bota nevlastní, dostane místo toho [NotBotOwnerException].
     */
    data class BotInvite(val botUserId: Long) : BotPicker

    /**
     * Hlavní mini aplikace bota (`t.me/bot?startapp=…`). Soukromý chat s botem má id bota, takže
     * [botUserId] je zároveň chat. Bot, který hlavní mini aplikaci nemá, se z odkazu otevře jako
     * chat ([Chat]) — tak to dělají i oficiální klienti.
     */
    data class MainWebApp(val botUserId: Long, val startParameter: String) : InternalLink

    /**
     * Pojmenovaná mini aplikace bota (`t.me/bot/app?startapp=…`). Zda ji bot opravdu má, se pozná
     * až z `searchWebApp` na obrazovce mini aplikace — jako odkaz se rozpozná jen tvarem.
     */
    data class WebApp(val botUserId: Long, val shortName: String, val startParameter: String) : InternalLink

    /**
     * Pozvánka do sdílené složky (`t.me/addlist/…`). Jako u pozvánky do chatu nejdřív náhled,
     * přidává se až na potvrzení — do chatů složky se uživatel přidá.
     */
    data class FolderInvite(val link: String, val preview: FolderInvitePreview) : InternalLink

    /**
     * Obrazovka aplikace (`tg://settings/devices`, `tg://new/group`, `tg://contacts`…). Jen se
     * otevře, nic se nemění — oficiální klienti s takovými odkazy posílají uživatele do Nastavení
     * nebo do nové konverzace.
     */
    data class Screen(val screen: AppScreen) : InternalLink

    /**
     * Odkaz, který se z ťuknutí NEOTEVÍRÁ, jen se vysvětlí: přihlašovací kód (`t.me/login/…`)
     * a přihlášení jiného zařízení (`tg://login?token=…`). Obojí je typický podvod („klikni,
     * ať si ověříš účet") a ťuknutí, které by ho v prohlížeči poslalo do oficiálního klienta,
     * by mu pomohlo. TDLib u druhého výslovně chce upozornění, že se kód jen skenuje.
     */
    data class LoginWarning(val kind: LoginLinkKind) : InternalLink

    /**
     * Odkaz `tg://…`, kterému TDLib nerozumí, ale server k němu má vysvětlení (`getDeepLinkInfo`):
     * typicky „tuhle funkci tvoje verze aplikace neumí, aktualizuj". [needsUpdate] říká, že
     * pomůže novější verze. Text je od serveru, i s odkazy.
     */
    data class DeepLinkInfo(val body: MessageBody, val needsUpdate: Boolean) : InternalLink

    /**
     * Příběh (`t.me/jméno/s/N`). Otevře se v prohlížeči médií jako sdílený příběh; obsah se
     * zjišťuje až tam, kde se rozhoduje, co ukázat (příběh už nemusí být).
     */
    data class Story(val posterChatId: Long, val storyId: Int) : InternalLink

    /**
     * Styl psaní pro úpravy textu od Telegramu (`t.me/…`, `internalLinkTypeTextCompositionStyle`):
     * otevře náhled stylu s příkladem a „Přidat". Podle [name] se styl dohledá až v náhledu
     * (`AiTextRepository.style`) — odkaz ho jen pojmenuje.
     */
    data class WritingStyle(val name: String) : InternalLink

    /**
     * Převod TON nebo připojení peněženky (TON Connect) — vestavěná peněženka oficiálních
     * aplikací (`internalLinkTypeTonWalletTransfer`, `internalLinkTypeTonConnect`). Plume ji
     * nemá (zásady Play pro kryptoměny), odkaz jen vysvětlí proč nic neudělá. Dřív šel do
     * systému, a bez peněženky v telefonu skončil tichem.
     */
    data object TonWallet : InternalLink
}

/** Obrazovka aplikace, na kterou vede odkaz [InternalLink.Screen]. */
enum class AppScreen {
    /** Nastavení na kořeni — i pro sekce, které Plume nemá (jazyk, Premium…). */
    Settings,
    EditProfile,
    /** Dvoufázové ověření (Soukromí). Jen z doporučené akce, odkaz `tg://` na něj Plume nemá. */
    TwoStepVerification,
    /** Přihlašovací e-mail (Soukromí). Jen z doporučené akce. */
    LoginEmail,
    /** Přístupové klíče (Soukromí), i z `tg://settings/privacy/passkey`. */
    Passkeys,
    /** Změna telefonního čísla (úprava profilu). Jen z doporučené akce. */
    ChangePhone,
    /** Sekce Soukromí (`tg://settings/privacy`). */
    Privacy,
    Notifications,
    Appearance,
    Devices,
    /** Úložiště (`tg://settings/data_and_storage`). */
    Storage,
    ChatFolders,
    /** Nová zpráva: kontakty a hledání lidí. */
    NewChat,
    NewGroup,
    NewChannel,
    /** Hledání v seznamu chatů. */
    Search,
}

/** Druh přihlašovacího odkazu, který se z ťuknutí neotevírá ([InternalLink.LoginWarning]). */
enum class LoginLinkKind {
    /** Kód pro přihlášení (`InternalLinkTypeAuthenticationCode`). */
    Code,
    /** QR kód pro přihlášení jiného zařízení (`InternalLinkTypeQrCodeAuthentication`). */
    QrCode,
}

/** Odkaz na proxy druhu, který TDLib nezná (`InternalLinkTypeProxy.proxy == null`). */
class UnsupportedProxyException : Exception("Unsupported proxy")

/**
 * Odkaz vede na člověka podle čísla nebo kontaktního odkazu, ale takový účet na Telegramu není
 * (nebo číslo skrývá a v kontaktech není). Vlastní věta, ne obecné „odkaz nejde otevřít".
 */
class LinkUserNotFoundException : IllegalStateException("Uživatel z odkazu na Telegramu není.")

/**
 * Kontaktní odkaz (`t.me/contact/…`), který server nezná. Token platí jen chvíli (viz
 * [ContactLink]), takže skoro vždycky jde o prošlý kód — věta o skrytém čísle by tu mátla.
 */
class ContactLinkExpiredException : IllegalStateException("Kontaktní odkaz už neplatí.")

/**
 * Pozvánka k botovi, kterého uživatel nevlastní (nebo to vůbec není bot). Zvát smí jen vlastník
 * (`UserTypeBot.canBeEdited`); dokumentace TDLib chce v tom případě hlášku, ne otevřený chat.
 */
class NotBotOwnerException : IllegalStateException("Pozvánka k botovi, kterého uživatel nevlastní.")

/** Kolik lidí jde k botovi pozvat naráz (`inviteUsersToBot`, dokumentace TDLib). */
const val BOT_INVITE_LIMIT = 10

/**
 * Co řekne pozvánka do sdílené složky (`checkChatFolderInviteLink`).
 *
 * - [folderId] je `0`, dokud složku uživatel nemá; s nenulovým id pozvánka jen doplňuje chaty
 *   do složky, kterou už má.
 * - [missingChats] jsou chaty, ve kterých uživatel ještě není — přidáním složky se do nich
 *   přidá. Ty, ve kterých už je, jdou do složky samy a počítá je [alreadyJoined].
 */
data class FolderInvitePreview(
    val title: String,
    val titleEntities: List<MessageEntity>,
    val iconName: String?,
    val folderId: Int,
    val missingChats: List<ChatSummary>,
    val alreadyJoined: Int,
)

/** Co o chatu řekne pozvánka, než se do něj uživatel přidá (`checkChatInviteLink`). */
data class InvitePreview(
    val title: String,
    val description: String,
    val memberCount: Int,
    val isChannel: Boolean,
    val avatarFileId: Int?,
    /** Přidat se nejde hned — správce musí žádost schválit. */
    val createsJoinRequest: Boolean,
)

/** Výsledek přidání se do chatu, přes pozvánku i tlačítkem „Přidat se". */
sealed interface JoinResult {
    data class Joined(val chatId: Long) : JoinResult

    /** Pozvánka vyžaduje schválení; žádost odešla a čeká na správce. */
    data object Requested : JoinResult

    /** Strážní bot chatu vstup rovnou odmítl. */
    data object Declined : JoinResult

    /**
     * Chat hlídá strážní bot: vstup schvaluje jeho mini aplikace (`getGuardBotWebAppUrl`
     * s [queryId]). Jak to dopadlo, řekne [ChatRepository.awaitGuardDecision].
     */
    data class GuardBot(val botUserId: Long, val queryId: Long) : JoinResult
}

/** Jak strážní bot rozhodl o vstupu (`updateChatJoinResult`). */
sealed interface GuardDecision {
    data class Approved(val chatId: Long) : GuardDecision

    data object Declined : GuardDecision

    /** Bot rozhodnutí odložil: žádost čeká na správce, jako u pozvánky se schválením. */
    data object Queued : GuardDecision
}
