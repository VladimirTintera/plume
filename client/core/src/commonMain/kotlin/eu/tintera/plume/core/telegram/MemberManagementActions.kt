package eu.tintera.plume.core.telegram

import kotlin.time.Duration

/**
 * Správa členů: práva správců, omezení, vyhození a jejich zrušení, štítek člena, předání
 * vlastnictví, přidání členů a pozvánka těm, které přidat nejde.
 */
interface MemberManagementActions {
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
