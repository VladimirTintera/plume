package eu.tintera.plume.core.telegram

data class ChatProfile(
    val chatId: Long,
    val title: String,
    val kind: ProfileKind,
    /** Velká fotka do hlavičky; [photoThumbnailFileId] je malá, ta se ukáže hned. */
    val photoFileId: Int?,
    val photoThumbnailFileId: Int?,
    /** Aktivní uživatelská jména bez `@`, první je hlavní. */
    val usernames: List<String>,
    /** Bio uživatele nebo popis skupiny / kanálu; prázdné = není. */
    val about: String,
    /** Formátování a odkazy v [about] — klikatelné stejně jako ve zprávách. */
    val aboutEntities: List<MessageEntity>,
    /** Telefon, jen když ho uživatel ukazuje (jinak prázdný řetězec od TDLib → `null`). */
    val phone: String?,
    /**
     * Sběratelská jména z Fragmentu: zapnutá jména kromě toho, které si účet nastavil sám
     * (`editableUsername`). TDLib je jinak neoznačuje — vlastní jméno je jen jedno, každé další
     * zapnuté se dá jen koupit.
     */
    val collectibleUsernames: Set<String> = emptySet(),
    /** Datum narození uživatele, jen když ho vidět smím; u skupiny a kanálu `null`. */
    val birthdate: Birthdate? = null,
    /** Záložka, na které se má profil otevřít (zvolil ji člověk nebo správci kanálu); `null` = žádná. */
    val mainTab: ProfileMainTab? = null,
    /** Kanál, který uživatel ukazuje v profilu; jinak `null`. */
    val personalChannel: PersonalChannel? = null,
    /** Počet členů / odběratelů; u soukromého chatu `null`. */
    val memberCount: Int?,
    /** Server vydá seznam členů (skupina, ne kanál; supergroup se skrytými členy ne). */
    val canListMembers: Boolean,
    /**
     * Skupina má zapnuté „skrýt členy" a uživatel v ní není správce — server mu pak vydá jen
     * správce, i při hledání. Velké veřejné skupiny to mívají zapnuté skoro vždycky.
     */
    val membersHidden: Boolean = false,
    /** Uživatel za soukromým chatem; `null` u skupiny a kanálu. */
    val userId: Long? = null,
    /** Profil tajného chatu (jinak soukromého, skupiny nebo kanálu). */
    val isSecretChat: Boolean = false,
    /** Tajný chat ještě běží (čeká na protějšek, nebo je dohodnutý) — jde ukončit. */
    val secretChatOpen: Boolean = false,
    /** Otisk klíče tajného chatu k porovnání s protějškem; `null`, dokud není dohodnutý. */
    val secretChatKey: SecretChatKey? = null,
    /** Uživatel nebo bot je zablokovaný. */
    val isBlocked: Boolean = false,
    /** Uživatel je v adresáři účtu (`User.isContact`); u bota a skupiny `false`. */
    val isContact: Boolean = false,
    /** Hlavní pozvánka do skupiny / kanálu — server ji vydá jen správci s právem zvát. */
    val inviteLink: String? = null,
    /** Uživatel ve skupině / kanálu je (smí odejít); u soukromého chatu `false`. */
    val isMember: Boolean = false,
    /** Co smí uživatel na chatu upravovat; prázdné = položka „Upravit" se nenabízí. */
    val editRights: ChatEditRights = ChatEditRights(),
    /** Ověřený, podvod, falešný (viz [Verification]); `null` u běžného účtu a základní skupiny. */
    val verification: Verification? = null,
    /** Kdo účet ověřil jako ověřovací bot a proč; `null` bez ověření od bota. */
    val botVerification: BotVerificationNote? = null,
    /** Vlastní emoji statusu za jménem (viz [statusEmojiId]), nebo `null`. */
    val emojiStatus: Long? = null,
    /** Po kolika sekundách se nové zprávy chatu samy mažou; 0 = nemažou. */
    val autoDeleteTime: Int = 0,
    /**
     * Smí uživatel automatické mazání měnit? V soukromém chatu ano (i s botem), ve skupině
     * a kanálu jen s právem měnit údaje chatu — tak ho vyžaduje `setChatMessageAutoDeleteTime`.
     */
    val canSetAutoDelete: Boolean = false,
    /** Smí uživatel do skupiny nebo kanálu přidávat lidi ([canInviteMembers]). */
    val canAddMembers: Boolean = false,
    /** Bot má hlavní mini aplikaci (`UserTypeBot.hasMainWebApp`): profil nabídne „Otevřít aplikaci". */
    val hasMainWebApp: Boolean = false,
    /** Vlastní bot (`UserTypeBot.canBeEdited`): profil nabídne úpravu bota ([BotManagement]). */
    val editsBot: Boolean = false,
    /** Diskusní skupina kanálu, u skupiny kanál, ke kterému patří; `null` = žádný. */
    val linkedChat: LinkedChat? = null,
    /** Komunita, do které skupina nebo kanál patří (`SupergroupFullInfo.communityId`); `null` = žádná. */
    val communityId: Long? = null,
    /**
     * Uživatel chat vlastní a chat v žádné komunitě není: profil nabídne „Založit komunitu".
     * Jestli ho server opravdu vezme, rozhoduje až `getSuitableCommunityChats` ve ViewModelu.
     */
    val canCreateCommunity: Boolean = false,
    /**
     * Chat přímých zpráv kanálu (`SupergroupFullInfo.directMessagesChatId`); `null` = kanál je
     * nemá zapnuté. Profil podle něj nabídne „Napsat", správci „Přímé zprávy".
     */
    val directMessagesChatId: Long? = null,
    /** Přímé zprávy kanálu spravuje uživatel (`isAdministeredDirectMessagesGroup`). */
    val directMessagesAdmin: Boolean = false,
    /**
     * První skladba hudby v profilu uživatele (`UserFullInfo.firstProfileAudio`), nebo `null`.
     * Celý seznam se dočítá zvlášť ([ProfileRepository.profileAudios]); podle souboru téhle
     * skladby se pozná, že se seznam změnil.
     */
    val firstProfileAudio: MessageMedia.Audio? = null,
    /** Adresa a otevírací doba firmy (Telegram Business); `null` = nejde o firmu. */
    val business: BusinessDetails? = null,
    /** Dárky vystavené v profilu (`giftCount`); 0 = záložka se nekreslí. */
    val giftCount: Int = 0,
    /** Kontakt, jak ho má uživatel uložený — jméno, poznámka a vlastní fotka; `null` = není kontakt. */
    val contact: ContactDetails? = null,
) {
    /** Odkaz ke sdílení: veřejné jméno, jinak pozvánka; `null` = není co sdílet. */
    val link: String?
        get() = usernames.firstOrNull()?.let { "https://t.me/$it" } ?: inviteLink

    /** Soukromý chat (i s botem) jde smazat, ze skupiny a kanálu se odchází. */
    val isPrivate: Boolean get() = kind == ProfileKind.User || kind == ProfileKind.Bot
}

enum class ProfileKind { User, Bot, SavedMessages, Group, Channel }

data class ProfileMember(
    val sender: SenderInfo,
    val role: MemberRole,
    /**
     * Štítek člena ve skupině (`ChatMember.tag`), třeba „Moderátor". Dřív ho směl mít jen správce
     * jako „custom title"; novější TDLib ho nese u každého člena. Prázdný od serveru → `null`.
     */
    val tag: String? = null,
    val isBot: Boolean = false,
    /**
     * Do kdy platí omezení nebo vyhození (unix). Jen v seznamech [MemberFilter.Restricted]
     * a [MemberFilter.Banned]; `null` = navždy, u běžných členů se nenastavuje.
     */
    val until: Int? = null,
)

enum class MemberRole { Owner, Admin, Member }

/** Chat v záložce Společné skupiny nebo Podobné (kanály u kanálu, boti u bota). */
data class RelatedChat(
    val chatId: Long,
    val title: String,
    val photoFileId: Int?,
    /** Počet členů / odběratelů; `null`, když ho server nevydal. */
    val memberCount: Int?,
    val isChannel: Boolean,
    /** Bot v záložce Podobné u bota; [memberCount] je pak počet uživatelů za měsíc. */
    val isBot: Boolean = false,
)

/** Kolik společných skupin a podobných kanálů se čte — víc jich v záložce nikdo procházet nebude. */
const val RELATED_CHATS_LIMIT = 100

/** Které členy číst: běžný seznam, nebo ty, kterým správce něco zakázal. */
enum class MemberFilter {
    /** Nedávní členové, na první stránce s vlastníkem a správci napřed. */
    Recent,

    /** Omezení — mají vlastní práva místo výchozích. Jen supergroup. */
    Restricted,

    /** Vyhození — dokud vyhození platí, sami se nevrátí. Supergroup i kanál. */
    Banned,
}

/**
 * Stránka členů. [nextOffset] je posun pro další stránku; `null` = konec.
 *
 * **Posun se počítá ze SUROVÉ odpovědi serveru**, ne z [members]: smazané účty a kdo odešel se
 * z výsledku vyřazují, a posun odvozený z vyfiltrovaného seznamu by stejné členy četl znovu.
 */
data class MemberPage(
    val members: List<ProfileMember>,
    val nextOffset: Int?,
)

/** Členů na stránku; víc se jich do první obrazovky stejně nevejde. */
const val MEMBERS_PAGE_SIZE = 50

/** Víc naráz server nevydá (`getSupergroupMembers` i `searchChatMembers`). */
const val MAX_MEMBERS_REQUEST = 200

/**
 * Ověření od bota v profilu: [description] je důvod, který bot k ověření napsal (může chybět),
 * [botName] jméno ověřovacího bota pro větu „Ověřil …", když důvod není.
 */
data class BotVerificationNote(val description: String?, val botName: String)

/**
 * Jedna profilová fotka. [media] je fotka, nebo video u animované profilovky (s fotkou jako
 * náhledem); [addedDate] je, kdy si ji chat nastavil.
 */
data class ProfilePhoto(
    val id: Long,
    val addedDate: Int,
    val media: MessageMedia,
    /** Plná velikost fotky — nahlásit jde jen ji (`reportChatPhoto`), ne náhled ani video. */
    val reportFileId: Int? = null,
)

/**
 * Proč se profilová fotka hlásí (`ReportReason`). Pevný výčet z TDLib — na rozdíl od nahlášení
 * chatu se server na důvod neptá. [Other] chce popis.
 */
enum class PhotoReportReason { Spam, Violence, Pornography, ChildAbuse, Copyright, Fake, IllegalDrugs, PersonalDetails, Other }

/**
 * Kontakt v adresáři účtu, jak ho vidí jen uživatel: jméno, pod kterým ho má uložené, poznámka
 * (`UserFullInfo.note`) a jestli mu nastavil vlastní fotku (`personalPhoto`). Ostatní nic z toho
 * nevidí — ani kontakt sám.
 */
data class ContactDetails(
    val firstName: String,
    val lastName: String,
    val note: String = "",
    val noteEntities: List<MessageEntity> = emptyList(),
    /** Nejvyšší délka poznámky (`user_note_text_length_max`); 0 = server poznámky neumí. */
    val noteMaxLength: Int = 0,
    val hasPersonalPhoto: Boolean = false,
)
