package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.time.Duration

/**
 * Profil chatu: kdo nebo co to je, o čem je a kdo v něm je.
 *
 * Hranice kolem TDLib jako ostatní repository — obrazovka vidí jen [ChatProfile] a [ProfileMember].
 * Data se čtou při otevření profilu a znovu po každé změně ([profileUpdates], [memberUpdates]);
 * zvlášť živé je ztlumení ([ChatRepository.muted]) a dostupnost ([ConversationRepository.presenceUpdates]).
 */
interface ProfileRepository {
    suspend fun profile(chatId: Long): Result<ChatProfile>

    /**
     * Profilové fotky chatu od nejnovější (té, kterou chat má teď) po nejstarší.
     *
     * U člověka a bota `getUserProfilePhotos`; osobní fotka, kterou si uživatel kontaktu nastavil
     * sám, ani veřejná fotka mezi nimi podle TDLib nejsou. U skupiny a kanálu vlastní historii
     * fotek TDLib nevede — skládá se z aktuální fotky a ze servisních zpráv o změně fotky
     * (`SearchMessagesFilterChatPhoto`), takže fotka, jejíž zprávu někdo smazal, chybí.
     */
    suspend fun profilePhotos(chatId: Long): Result<List<ProfilePhoto>>

    /** Je [chatId] chat s vlastním účtem (Uložené zprávy)? Jen tam jde profilovky spravovat. */
    suspend fun isOwnAccount(chatId: Long): Boolean

    /**
     * Hudba v profilu uživatele [userId] (`getUserProfileAudios`), v pořadí, které si nastavil,
     * nejvýš [PROFILE_AUDIO_LIMIT] skladeb. Prázdné = žádná, nebo ji uživatel soukromím skrývá.
     */
    suspend fun profileAudios(userId: Long): Result<List<MessageMedia.Audio>>

    /** Přidá skladbu na ZAČÁTEK hudby ve vlastním profilu (`addProfileAudio`). */
    suspend fun addProfileAudio(audio: MessageMedia.Audio): Result<Unit>

    /**
     * Nahraje skladbu [file] ze zařízení (název, interpret, délka a obal ze značek) a přidá ji
     * na ZAČÁTEK hudby ve vlastním profilu (`addProfileAudio` s místním souborem).
     */
    suspend fun addProfileAudioFile(file: OutgoingAttachment.Audio): Result<Unit>

    /** Odebere skladbu [fileId] z hudby ve vlastním profilu (`removeProfileAudio`). */
    suspend fun removeProfileAudio(fileId: Int): Result<Unit>

    /**
     * Přesune skladbu [fileId] ve vlastním profilu hned za [afterFileId]; `0` = na začátek
     * (`setProfileAudioPosition`). Celé nové pořadí rozloží na tahy [profileAudioMoves].
     */
    suspend fun moveProfileAudio(fileId: Int, afterFileId: Int): Result<Unit>

    /** Je skladba [fileId] v hudbě vlastního profilu? (`isProfileAudio`; 404 = není). */
    suspend fun isProfileAudio(fileId: Int): Boolean

    /**
     * Starší vlastní profilovka [photoId] bude zase hlavní (`setProfilePhoto` s
     * `InputChatPhotoPrevious`). Jen pro vlastní účet — u skupiny TDLib starší fotku znovu
     * použít neumí.
     */
    suspend fun setMainProfilePhoto(photoId: Long): Result<Unit>

    /** Smaže vlastní profilovku [photoId] z historie (`deleteProfilePhoto`). */
    suspend fun deleteProfilePhoto(photoId: Long): Result<Unit>

    /**
     * Nastaví automatické mazání NOVÝCH zpráv chatu po [seconds] (`setChatMessageAutoDeleteTime`),
     * 0 = vypnout. Platí pro všechny v chatu; do chatu přibude servisní zpráva.
     */
    suspend fun setAutoDeleteTime(chatId: Long, seconds: Int): Result<Unit>

    /**
     * Jedna stránka členů skupiny s rolí. Jen skupiny, kde je server vydá
     * ([ChatProfile.canListMembers]).
     *
     * Bez dotazu jsou na první stránce **vlastník a správci napřed**, pak nedávní členové; další
     * stránky jsou už jen nedávní — a správce z nich volající musí vyřadit sám (`distinctBy`),
     * protože server je v nedávných vrací taky. S [query] hledá server podle jména a uživatelského
     * jména, v pořadí, které si určí sám.
     *
     * Stránkuje se jen supergroup (`getSupergroupMembers` s posunem). Základní skupina má nejvýš
     * pár set členů a vydá je naráz, takže [MemberPage.nextOffset] je u ní vždycky `null`.
     *
     * [filter] omezení a vyhození vydá jen supergroup (a kanál) a jen správci, který smí omezovat
     * — základní skupina vyhozené nevede, vyhození je v ní jen odebrání. Správci napřed tam nejsou.
     */
    /**
     * Skupiny, ve kterých je uživatel [userId] i účet (`getGroupsInCommon`), nejvýš
     * [RELATED_CHATS_LIMIT] — víc se do záložky profilu stejně nikdo dívat nebude.
     */
    suspend fun commonGroups(userId: Long): Result<List<RelatedChat>>

    /**
     * Navrhne uživateli [userId] datum narození (`suggestUserBirthdate`). Přijde mu jako zpráva
     * s „Nastavit"; server to dovolí jen s někým, s kým má účet společné zprávy.
     */
    suspend fun suggestBirthdate(userId: Long, birthdate: Birthdate): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Upraví kontakt: jméno a poznámku, kterou vidí jen uživatel (`addContact`, kontakt podle
     * id se tím přepíše). [note] `null` = poznámku nechat, jak je (i s formátováním).
     */
    suspend fun editContact(userId: Long, firstName: String, lastName: String, note: String?): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Vlastní fotka kontaktu, kterou vidí jen uživatel (`setUserPersonalProfilePhoto`); `null`
     * ji odebere a vrátí se fotka, kterou si kontakt nastavil sám.
     */
    suspend fun setPersonalPhoto(userId: Long, photo: ProfilePhotoFile?): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /** Jdou fotky chatu nahlásit moderátorům (`Chat.canBeReported`)? */
    suspend fun canReportPhotos(chatId: Long): Boolean = false

    /** Nahlásí profilovou fotku chatu moderátorům Telegramu (`reportChatPhoto`); [text] nepovinný. */
    suspend fun reportPhoto(chatId: Long, fileId: Int, reason: PhotoReportReason, text: String): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /** Navrhne uživateli [userId] profilovou fotku (`suggestUserProfilePhoto`), oříznutou jako vlastní. */
    suspend fun suggestPhoto(userId: Long, photo: ProfilePhotoFile): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Kanály podobné kanálu [chatId] (`getChatSimilarChats`). Bez Premium jich server vydá
     * jen pár, a to stačí.
     */
    suspend fun similarChannels(chatId: Long): Result<List<RelatedChat>>

    /** Boti podobní botovi [botUserId] (`getBotSimilarBots`); i tady jich bez Premium server vydá pár. */
    suspend fun similarBots(botUserId: Long): Result<List<RelatedChat>> = Result.success(emptyList())

    /**
     * Uživatel otevřel [openedId] ze záložky Podobné u [sourceId] — kanál (`openChatSimilarChat`),
     * nebo bot ([bots], `openBotSimilarBot`, id jsou id uživatelů). Dokumentace TDLib to po klientovi
     * chce: server podle toho ladí doporučení. Selhání nic nezastaví, jen se zapíše.
     */
    suspend fun similarOpened(sourceId: Long, openedId: Long, bots: Boolean) = Unit

    /**
     * Dárky v profilu člověka nebo kanálu (`getReceivedGifts`), stránka po stránce od [offset]
     * (prázdný = první). Cizím TDLib vydá jen dárky vystavené v profilu.
     */
    suspend fun receivedGifts(chatId: Long, offset: String, collectionId: Int = 0): Result<ProfileGiftsPage> =
        Result.failure(UnsupportedOperationException())

    /**
     * Sbírky dárků, do kterých si majitel dárky v profilu roztřídil (`getGiftCollections`).
     * Prázdný seznam = žádné. Dárky jedné sbírky čte [receivedGifts] s jejím `collectionId`.
     */
    suspend fun giftCollections(chatId: Long): Result<List<GiftCollection>> = Result.success(emptyList())

    suspend fun members(
        chatId: Long,
        query: String = "",
        offset: Int = 0,
        limit: Int = MEMBERS_PAGE_SIZE,
        filter: MemberFilter = MemberFilter.Recent,
    ): Result<MemberPage>

    /**
     * Co jde na chatu upravit a jak to teď vypadá. Čte se až při otevření úpravy — profil
     * z toho potřebuje jen [ChatProfile.editRights], aby věděl, jestli položku nabídnout.
     */
    suspend fun editableChat(chatId: Long): Result<EditableChat>

    suspend fun setTitle(chatId: Long, title: String): Result<Unit>

    suspend fun setDescription(chatId: Long, description: String): Result<Unit>

    /**
     * Připojí ke kanálu [channelId] diskusní skupinu [groupId] — pod příspěvky pak jdou komentáře.
     * `null` diskusi odpojí. Smí správce kanálu s právem měnit údaje (`EditableChat.canSetDiscussion`).
     */
    suspend fun setDiscussionGroup(channelId: Long, groupId: Long?): Result<Unit>

    /**
     * Sada samolepek skupiny [chatId] (`setSupergroupStickerSet`); `null` sadu zruší. Členové ji
     * mají ve výběru samolepek té skupiny, i když ji nainstalovanou nemají. Smí správce, kterému
     * to server dovolí (`EditableChat.canSetStickerSet`).
     */
    suspend fun setStickerSet(chatId: Long, setId: Long?): Result<Unit>

    /**
     * Veřejné jméno supergroupy nebo kanálu (`t.me/…`); prázdné = chat bude soukromý. Smí jen
     * vlastník ([EditableChat.canChangeUsername]).
     */
    suspend fun setUsername(chatId: Long, username: String): Result<Unit>

    /** Dá se [username] použít pro chat [chatId]? Až nad jménem, které projde [usernameFormatError]. */
    suspend fun checkUsername(chatId: Long, username: String): Result<UsernameCheck>

    /**
     * Převede základní skupinu na supergroupu (`upgradeBasicGroupChatToSupergroupChat`) a vrátí
     * id NOVÉHO chatu. Veřejný odkaz ani témata základní skupina nemá; převod je nevratný a stará
     * skupina zůstane jako neaktivní chat s dosavadními zprávami. Smí jen vlastník.
     */
    suspend fun upgradeToSupergroup(chatId: Long): Result<Long>

    /** Nová fotka chatu z lokálního souboru (fotka, nebo krátké čtvercové video). */
    suspend fun setPhoto(chatId: Long, photo: ProfilePhotoFile): Result<Unit>

    suspend fun deletePhoto(chatId: Long): Result<Unit>

    /**
     * Výchozí práva členů. Zapisuje se **celým objektem**, takže co aplikace nenabízí
     * (hudba, video kolečka, ankety, témata…), se přenese z aktuálního stavu — nastavit to
     * mohl jiný klient a přepsat mu to tiše by bylo horší než to nenabízet.
     */
    suspend fun setPermissions(chatId: Long, permissions: GroupPermissions): Result<Unit>

    /**
     * Smaže skupinu nebo kanál pro všechny (`deleteChat`): zmizí zprávy i členové a uvolní se
     * veřejné jméno. Nevratné; jen když [EditableChat.canDeleteForAll].
     */
    suspend fun deleteChatForAll(chatId: Long): Result<Unit>

    /**
     * Převede supergroupu na gigaskupinu (`toggleSupergroupIsBroadcastGroup`): bez stropu členů,
     * psát smějí jen správci. **Nevratné.** Jen vlastník, viz [offersBroadcastGroup].
     */
    suspend fun convertToBroadcastGroup(supergroupId: Long): Result<Unit> = Result.failure(UnsupportedOperationException())

    /**
     * Uvítací zprávy chatu pro nové členy, od první po poslední (`loadChatWelcomeMessages`
     * a `updateChatWelcomeMessages`). Tok se ozve po načtení a po každé změně, i z jiného
     * zařízení. Jen pro vlastníka a správce s právem ([ChatEditRights.canManageWelcomeMessages]).
     */
    fun welcomeMessages(chatId: Long): Flow<List<WelcomeMessage>> = emptyFlow()

    /** Přidá uvítací zprávu s textem [text] (`addChatWelcomeMessage`). */
    suspend fun addWelcomeMessage(chatId: Long, text: String): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Smaže uvítací zprávu [id] (`deleteChatWelcomeMessage`). */
    suspend fun deleteWelcomeMessage(chatId: Long, id: Int): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Stav boostů supergroupy nebo kanálu (`getChatBoostStatus`); správci vidí víc čísel. */
    suspend fun boostStatus(chatId: Long): Result<BoostStatus> = Result.failure(UnsupportedOperationException())

    /**
     * Jednotlivé boosty chatu (`getChatBoosts`), od posledního, po stránkách; [offset] je
     * [ChatBoostsPage.nextOffset] předchozí stránky. Jen pro správce.
     */
    suspend fun boosts(chatId: Long, offset: String = ""): Result<ChatBoostsPage> = Result.failure(UnsupportedOperationException())

    /**
     * Poslední akce ve skupině nebo kanálu (`getChatEventLog`), od nejnovější, stránkované
     * po [CHAT_LOG_PAGE]. Jen pro správce; Telegram je drží 48 hodin. [filter] zužuje hledáním,
     * druhem akce a autory.
     */
    suspend fun eventLog(chatId: Long, fromEventId: Long = 0, filter: ChatLogFilter = ChatLogFilter()): Result<ChatLogPage>

    /**
     * Nahlásí, že agresivní antispam smazal zprávu [messageId] omylem
     * (`reportSupergroupAntiSpamFalsePositive`). Jen u zpráv z [eventLog] s
     * [ChatLogEvent.antiSpamMessageId]; zprávu to nevrátí, Telegram tím ladí antispam skupiny.
     */
    suspend fun reportAntiSpamFalsePositive(chatId: Long, messageId: Long): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Ukázky mini aplikace bota (`getBotMediaPreviews`): fotky a videa, které autor bota nahrál
     * jako náhled aplikace. Prázdné = žádné (nebo bot mini aplikaci nemá).
     */
    suspend fun botMediaPreviews(botUserId: Long): Result<List<MessageMedia>> = Result.success(emptyList())

    /** Kdy a za kolik se sběratelské jméno nebo číslo koupilo na Fragmentu (`getCollectibleItemInfo`). */
    suspend fun collectibleInfo(item: CollectibleItem): Result<CollectibleInfo> =
        Result.failure(UnsupportedOperationException())

    /**
     * Vlastník a správci skupiny nebo kanálu — kdo může v záznamu akcí figurovat jako autor
     * (filtr podle autora). Jen lidé; smazané účty vynechané.
     */
    suspend fun administrators(chatId: Long): Result<List<SenderInfo>>

    /** Pomalý režim; jen hodnoty z [SLOW_MODE_DELAYS], 0 = vypnout. */
    suspend fun setSlowMode(chatId: Long, seconds: Int): Result<Unit>

    /**
     * Jeden přepínač nastavení. Podpisy a profily autorů jsou v TDLib jedno volání — druhou
     * hodnotu repository dočte, a vypnuté podpisy vypnou i profily.
     */
    suspend fun setGroupToggle(chatId: Long, toggle: GroupToggle, value: Boolean): Result<Unit>

    /**
     * Povolené reakce. Vlastní emoji reakce, které aplikace nenabízí, a strop počtu reakcí na
     * zprávu se přenesou z aktuálního stavu.
     */
    suspend fun setReactions(chatId: Long, reactions: ChatReactions): Result<Unit>

    /** Boosty, se kterými člen obejde pomalý režim a omezení; hodnoty z [UNRESTRICT_BOOST_COUNTS]. */
    suspend fun setUnrestrictBoostCount(chatId: Long, count: Int): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Reklamy v kanálu zapnout / vypnout (vypnout jen od úrovně z [SponsoredMessagesSetting]). */
    suspend fun setSponsoredMessages(chatId: Long, enabled: Boolean): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Hlavní záložka profilu kanálu. */
    suspend fun setMainProfileTab(chatId: Long, tab: ProfileMainTab): Result<Unit> = Result.failure(UnsupportedOperationException())

    /**
     * Jeden člen se vším, co jeho správa potřebuje — role, práva, omezení a hlavně
     * [MemberDetail.actions], tedy co s ním smí právě tenhle uživatel.
     *
     * Čte se až při otevření nabídky nad členem: `getChatMember` je dotaz na server a ptát se
     * na každého ze seznamu dopředu by znamenalo dvě stě dotazů za otevření profilu.
     */
    suspend fun member(chatId: Long, userId: Long): Result<MemberDetail>

    /**
     * Ozve se, kdykoli se v chatu změní postavení některého člena, nebo plné údaje skupiny
     * (počet členů).
     *
     * Seznam se na to ČTE ZNOVU, neodvozuje se z updatu — stejně jako připnuté zprávy: jeden
     * update nese jednoho člena, a co změna doopravdy udělala (a jestli server vůbec poslechl),
     * ví jen server. TDLib `UpdateChatMember` navíc posílá jen správcům, tedy právě těm, kdo
     * členy mění.
     */
    fun memberUpdates(chatId: Long): Flow<Unit>

    /**
     * Ozve se, když se změnilo něco, z čeho se skládá [profile]: název a fotka chatu, jméno,
     * uživatelské jméno, telefon a bio člověka, blokování, veřejný odkaz a počet členů skupiny,
     * stav tajného chatu. Profil se na to čte znovu, celý — stejná úvaha jako u [memberUpdates]:
     * co se změnilo, ví celý objekt od TDLib, ne jednotlivý update. Čtení je lokální.
     */
    fun profileUpdates(chatId: Long): Flow<Unit>

    /**
     * Práva správce. **Prázdná práva ([AdminRights.any] `false`) člena ze správcovství sesadí** —
     * tak to bere TDLib, takže „Sesadit" není vlastní volání.
     *
     * Zapisuje se celým objektem: co aplikace nenabízí (videohovory, stories, témata), se přenese
     * z jeho současných práv, stejně jako u [setPermissions].
     */
    suspend fun setAdminRights(chatId: Long, userId: Long, rights: AdminRights): Result<Unit>

    /**
     * Omezit, co člen smí posílat; [duration] `null` = navždy. Jen v supergroupě — jinde TDLib
     * odpoví „Can't restrict users in basic group chats".
     *
     * [keepUntil]: běžící omezení si nechává svůj konec (unixový čas), [duration] se pak nebere.
     * Přepočítat ho jako „teď + zbytek" by konec posunulo o čas strávený na obrazovce.
     */
    suspend fun restrictMember(
        chatId: Long,
        userId: Long,
        permissions: GroupPermissions,
        duration: Duration?,
        keepUntil: Int? = null,
    ): Result<Unit>

    /** Zrušit omezení: člen se vrátí k výchozím právům skupiny. */
    suspend fun unrestrictMember(chatId: Long, userId: Long): Result<Unit>

    /**
     * Vyhodit ze skupiny; [duration] `null` = navždy. Zprávy po něm zůstanou — mazání historie
     * je jiná věc a v nabídce by se vedle vyhození dalo snadno ťuknout omylem.
     */
    suspend fun banMember(chatId: Long, userId: Long, duration: Duration?): Result<Unit>

    /**
     * Zrušit vyhození. Člověk se tím do skupiny NEVRÁTÍ, jen se do ní smí znovu přidat sám
     * (odkazem) nebo ho někdo přidá — tak to dělají i oficiální klienti.
     */
    suspend fun unbanMember(chatId: Long, userId: Long): Result<Unit>

    /** Vlastní štítek člena; prázdný řetězec ho odebere. */
    suspend fun setMemberTag(chatId: Long, userId: Long, tag: String): Result<Unit>

    /**
     * Jestli účet vůbec smí předávat vlastnictví. Ptát se je potřeba PŘED zadáním hesla:
     * bez dvoufázového ověření (nebo s čerstvě nastaveným heslem) to Telegram nedovolí
     * a uživatel by jinak psal heslo zbytečně.
     */
    suspend fun canTransferOwnership(): Result<OwnershipTransferCheck>

    /**
     * Předat vlastnictví skupiny nebo kanálu. **Nevratné** a vyžaduje heslo dvoufázového
     * ověření — to jde rovnou do TDLib a nikde se nedrží.
     */
    suspend fun transferOwnership(chatId: Long, userId: Long, password: String): Result<Unit>

    /**
     * Přidá [userIds] do skupiny nebo kanálu. Vrací ty, které server nepřidal kvůli JEJICH
     * nastavení soukromí (nedovolují, aby je někdo přidával) — přidaní ostatních tím neselže.
     *
     * Supergroup a kanál berou všechny naráz (`addChatMembers`); základní skupina jen po jednom
     * (`addChatMember`) a novému členovi rovnou přepošle posledních [BASIC_GROUP_HISTORY]
     * zpráv, jako oficiální klienti — jinak by vstoupil do skupiny, ve které nic nevidí.
     */
    suspend fun addMembers(chatId: Long, userIds: List<Long>): Result<List<Long>>

    /**
     * Kteří z [userIds] jsou boti. Do KANÁLU bota přidat jako odběratele nejde (server odpoví
     * `USER_BOT`) — jen rovnou jako správce ([setAdminRights]), takže je výběr musí oddělit.
     */
    suspend fun botsAmong(userIds: List<Long>): List<Long>

    /**
     * Pošle [link] (pozvánku) každému z [userIds] do soukromého chatu. Pro ty, které server
     * přidat nedovolil ([addMembers]): přes pozvánku se přidají sami.
     */
    suspend fun sendInviteLink(userIds: List<Long>, link: String): Result<Unit>
}
