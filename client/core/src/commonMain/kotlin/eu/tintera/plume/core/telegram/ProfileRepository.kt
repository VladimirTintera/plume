package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.Flow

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
    ProfilePhotoManagement,
    RelatedChatsActions,
    ProfileGiftsActions,
    WelcomeMessageActions,
    ChatEditingQueries,
    ProfilePhotoHistory,
    ChatAdminActions,
    BotManagement {
    suspend fun profile(chatId: Long): Result<ChatProfile>

    /**
     * Nastaví automatické mazání NOVÝCH zpráv chatu po [seconds] (`setChatMessageAutoDeleteTime`),
     * 0 = vypnout. Platí pro všechny v chatu; do chatu přibude servisní zpráva.
     */
    suspend fun setAutoDeleteTime(chatId: Long, seconds: Int): Result<Unit>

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

    suspend fun members(
        chatId: Long,
        query: String = "",
        offset: Int = 0,
        limit: Int = MEMBERS_PAGE_SIZE,
        filter: MemberFilter = MemberFilter.Recent,
    ): Result<MemberPage>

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
