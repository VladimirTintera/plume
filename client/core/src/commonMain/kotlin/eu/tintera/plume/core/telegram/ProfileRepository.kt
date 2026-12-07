package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Profil chatu: kdo nebo co to je, o čem je a kdo v něm je.
 *
 * Hranice kolem TDLib jako ostatní repository — obrazovka vidí jen [ChatProfile] a [ProfileMember].
 * Data se čtou při otevření profilu a znovu po každé změně ([profileUpdates], [memberUpdates]);
 * zvlášť živé je ztlumení ([ChatRepository.muted]) a dostupnost ([ConversationRepository.presenceUpdates]).
 *
 * **Ucelené skupiny metod jsou vlastní rozhraní** ([ProfileAudioActions], [GroupSettingsActions],
 * [MemberManagementActions], [ProfilePhotoManagement]) a [TdlProfileRepository] je deleguje přes
 * `by` na samostatné třídy, stejně jako u [ConversationRepository].
 */
interface ProfileRepository :
    ProfileAudioActions,
    GroupSettingsActions,
    MemberManagementActions,
    ProfilePhotoManagement {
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
     * **První signál přijde, jakmile odběr stojí** — na něj se profil čte poprvé, ať se změna
     * mezi prvním čtením a odběrem neztratí.
     */
    fun profileUpdates(chatId: Long): Flow<Unit>

}
