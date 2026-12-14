package eu.tintera.plume.core.telegram

/**
 * Cesty k chatu zvenčí: pozvánka, uživatelské jméno, odkaz s přihlášením, podpora Telegramu,
 * soukromý a tajný chat, přidání bota do skupiny.
 */
interface ChatLinkActions {
    /**
     * Co udělat s webovým odkazem po ťuknutí (`getExternalLinkInfo`): otevřít, nebo se zeptat,
     * jestli se na webu přihlásit účtem Telegramu ([LoginUrlPrompt.Confirm]).
     */
    suspend fun externalLinkInfo(url: String): Result<LoginUrlPrompt> = Result.failure(UnsupportedOperationException())

    /**
     * Adresa, která uživatele na webu [url] rovnou přihlásí (`getExternalLink`); prázdná =
     * přihlášení proběhlo a stačí to oznámit.
     */
    suspend fun externalLoginUrl(url: String, allowWriteAccess: Boolean): Result<String> =
        Result.failure(UnsupportedOperationException())

    /** Přidá se do chatu přes pozvánku ([InternalLink.Invite]). */
    suspend fun joinByInvite(link: String): Result<JoinResult>

    /**
     * Přidá sdílenou složku z pozvánky ([InternalLink.FolderInvite]) a přidá se do [chatIds] —
     * podmnožiny [FolderInvitePreview.missingChats], kterou si uživatel vybral.
     */
    suspend fun addFolderByInvite(link: String, chatIds: List<Long>): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /** Chat veřejného uživatele, skupiny nebo kanálu podle uživatelského jména (bez `@`). */
    suspend fun chatByUsername(username: String): Result<Long>

    /**
     * Chat s podporou Telegramu (`getSupportUser`) — dobrovolníci, kteří odpovídají na otázky
     * k Telegramu. Založí se lokálně jako [privateChat], nic se neposílá.
     */
    suspend fun supportChat(): Result<Long> = Result.failure(UnsupportedOperationException())

    /**
     * Soukromý chat s uživatelem. TDLib ho zná, až když ho vytvoří `createPrivateChat` (lokálně,
     * nic se neposílá) — u zmínky uživatele, se kterým se ještě nepsalo, v databázi není.
     */
    suspend fun privateChat(userId: Long): Result<Long>

    /**
     * Nový tajný chat s uživatelem; vrací jeho id. Každé volání založí NOVÝ — tajný chat patří
     * k jednomu zařízení na každé straně a starý se neobnovuje.
     */
    suspend fun createSecretChat(userId: Long): Result<Long> = Result.failure(UnsupportedOperationException())

    /** Ukončí tajný chat; historie zůstane, psát do něj už nepůjde (ani protějšku). */
    suspend fun closeSecretChat(chatId: Long): Result<Unit> = Result.failure(UnsupportedOperationException())

    /**
     * Přidá bota ze startovacího odkazu do skupiny [groupChatId] — jako správce s právy z odkazu,
     * když je odkaz chce — a spustí ho tam s parametrem (`sendBotStartMessage`).
     */
    suspend fun addBotToGroup(url: String, groupChatId: Long): Result<Unit>

    /**
     * Pozve [userIds] (nejvýš [BOT_INVITE_LIMIT]) do soukromého chatu s botem [botUserId], kterého
     * uživatel vlastní. Pozvaným se chat otevře se zprávou o pozvání a pruhem, přes který můžou
     * pozvánku nahlásit jako spam.
     */
    suspend fun inviteUsersToBot(botUserId: Long, userIds: List<Long>): Result<Unit> =
        Result.failure(UnsupportedOperationException())
}
