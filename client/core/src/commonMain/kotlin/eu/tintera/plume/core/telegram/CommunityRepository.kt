package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Komunity: jméno a fotka nad několika supergroupami a kanály (TDLib 1.8.70). Komunita sama
 * chatem není — je to seznam chatů s vlastními správci a nastavením notifikací.
 *
 * Objekt komunity chodí JEN updatem (`updateCommunity`), funkce „dej komunitu podle id" není;
 * repository proto vzniká eagerně a seznam drží sám. Viz `docs/poznatky/komunity.md`.
 */
interface CommunityRepository {

    /** Komunity, ve kterých účet je (zakladatel, správce, člen), seřazené podle jména. */
    val joined: StateFlow<List<CommunityInfo>>

    /** Komunita podle id, jak ji TDLib naposled ohlásil; `null`, dokud ji nezná. */
    fun community(communityId: Long): Flow<CommunityInfo?>

    /** Plné údaje: chaty komunity, počty a ztlumení. */
    suspend fun details(communityId: Long): Result<CommunityDetails>

    /** Ozve se, když se změní komunita nebo její plné údaje — pak se [details] načtou znovu. */
    fun detailsChanges(communityId: Long): Flow<Unit>

    /** Založí komunitu s jedním chatem (vlastní supergroupa nebo kanál); vrací id komunity. */
    suspend fun create(name: String, chatId: Long): Result<Long>

    suspend fun rename(communityId: Long, name: String): Result<Unit>

    /** Chaty, které jde do komunity přidat: vlastní supergroupy a kanály (vybírá server). */
    suspend fun suitableChats(): Result<List<CommunityChatItem>>

    suspend fun addChat(communityId: Long, chatId: Long): Result<Unit>

    suspend fun removeChat(communityId: Long, chatId: Long): Result<Unit>

    /** Žádosti členů o přidání jejich chatu, nejstarší první. */
    suspend fun addChatRequests(communityId: Long): Result<List<CommunityChatRequest>>

    suspend fun processAddChatRequest(communityId: Long, chatId: Long, approve: Boolean): Result<Unit>

    suspend fun setMuted(communityId: Long, muted: Boolean): Result<Unit>

    /** Smaže komunitu; chaty zůstanou, jen přestanou patřit do komunity. Smí jen zakladatel. */
    suspend fun delete(communityId: Long): Result<Unit>

    /**
     * Komunity, jejichž chaty se v seznamu chatů sbalí do jedné položky
     * ([CommunityInfo.areChatsCollapsed]), i s chaty, které do nich patří. Komunita se tu objeví,
     * až jsou její chaty známé (plné údaje) — do té doby se chaty ukazují jednotlivě.
     */
    val collapsed: StateFlow<Map<Long, CollapsedCommunity>>

    /**
     * Sbalí chaty komunity v seznamu chatů do jedné položky, nebo je rozbalí
     * (`toggleCommunityAreChatsCollapsed`). Volba patří účtu a server ji rozešle ostatním
     * zařízením; rozbalená komunita zmizí ze všech složek (dokumentace TDLib).
     */
    suspend fun setChatsCollapsed(communityId: Long, collapsed: Boolean): Result<Unit>
}

/** Komunita sbalená v seznamu chatů ([CommunityRepository.collapsed]) a její chaty. */
data class CollapsedCommunity(
    val id: Long,
    val name: String,
    val photoFileId: Int?,
    val chatIds: Set<Long>,
)

enum class CommunityRole { Creator, Administrator, Member, Left, Banned }

data class CommunityInfo(
    val id: Long,
    val name: String,
    val photoFileId: Int?,
    val role: CommunityRole,
    /** Smí přejmenovat komunitu (zakladatel, správce s právem měnit údaje). */
    val canChangeInfo: Boolean,
    /** Smí přidávat a odebírat chaty a vyřizovat žádosti (zakladatel, správce s tím právem). */
    val canEditChats: Boolean,
    /** Chaty komunity jsou v seznamu chatů sbalené do jedné položky ([CommunityRepository.collapsed]). */
    val areChatsCollapsed: Boolean = false,
) {
    val isMember: Boolean
        get() = role == CommunityRole.Creator || role == CommunityRole.Administrator || role == CommunityRole.Member

    /** Smazat komunitu smí jen zakladatel. */
    val canDelete: Boolean get() = role == CommunityRole.Creator
}

data class CommunityDetails(
    val chats: List<CommunityChatItem>,
    val administratorCount: Int,
    /** Čekající žádosti o přidání chatu; vidí je jen ten, kdo je smí vyřídit. */
    val addChatRequestCount: Int,
    val muted: Boolean,
)

data class CommunityChatItem(
    val chatId: Long,
    val title: String,
    val photoFileId: Int?,
    val kind: ChatKind,
    /** Chat je v komunitě skrytý: vidí ho jen správci. */
    val isHidden: Boolean = false,
)

data class CommunityChatRequest(
    val chat: CommunityChatItem,
    val senderName: String,
    /** Unixový čas žádosti. */
    val date: Int,
)
