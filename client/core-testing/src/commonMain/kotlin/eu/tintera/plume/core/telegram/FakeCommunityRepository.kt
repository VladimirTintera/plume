package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map

/** Komunity v paměti: co se volalo, si pamatuje v `calls`, výsledky jdou nastavit předem. */
class FakeCommunityRepository(
    communities: List<CommunityInfo> = emptyList(),
    var details: Result<CommunityDetails> = Result.success(CommunityDetails(emptyList(), 0, 0, muted = false)),
    var suitable: Result<List<CommunityChatItem>> = Result.success(emptyList()),
    var requests: Result<List<CommunityChatRequest>> = Result.success(emptyList()),
    var actionResult: Result<Unit> = Result.success(Unit),
    var createResult: Result<Long> = Result.success(1L),
) : CommunityRepository {

    val known = MutableStateFlow(communities.associateBy { it.id })
    val changes = MutableSharedFlow<Long>(extraBufferCapacity = 8)
    val calls = mutableListOf<String>()

    override val joined: StateFlow<List<CommunityInfo>>
        get() = MutableStateFlow(known.value.values.filter { it.isMember })

    override fun community(communityId: Long): Flow<CommunityInfo?> = known.map { it[communityId] }

    override suspend fun details(communityId: Long): Result<CommunityDetails> {
        calls += "details $communityId"
        return details
    }

    // Jako skutečná: první signál hned po přihlášení.
    override fun detailsChanges(communityId: Long): Flow<Unit> = changes.map { }.onStart { emit(Unit) }

    override suspend fun create(name: String, chatId: Long): Result<Long> {
        calls += "create $name $chatId"
        return createResult
    }

    override suspend fun rename(communityId: Long, name: String): Result<Unit> = record("rename $communityId $name")

    override suspend fun suitableChats(): Result<List<CommunityChatItem>> {
        calls += "suitable"
        return suitable
    }

    var addResult: Result<CommunityAddChat> = Result.success(CommunityAddChat.Added)

    override suspend fun addChat(communityId: Long, chatId: Long, hidden: Boolean): Result<CommunityAddChat> {
        calls += "add $communityId $chatId $hidden"
        return addResult
    }

    override suspend fun setPhoto(communityId: Long, photo: ProfilePhotoFile): Result<Unit> = record("photo $communityId")

    override suspend fun deletePhoto(communityId: Long): Result<Unit> = record("delete photo $communityId")

    override suspend fun setMembersCanEditChats(communityId: Long, allowed: Boolean): Result<Unit> =
        record("members edit $communityId $allowed")

    var memberChatsResult: Result<CommunityMemberChats> = Result.success(CommunityMemberChats(emptyList(), emptyList()))

    override suspend fun memberChats(communityId: Long, userId: Long): Result<CommunityMemberChats> {
        calls += "member chats $communityId $userId"
        return memberChatsResult
    }

    override suspend fun setMemberBanned(communityId: Long, userId: Long, banned: Boolean): Result<Unit> =
        record("ban $communityId $userId $banned")

    override suspend fun removeChat(communityId: Long, chatId: Long): Result<Unit> = record("remove $communityId $chatId")

    override suspend fun addChatRequests(communityId: Long): Result<List<CommunityChatRequest>> {
        calls += "requests $communityId"
        return requests
    }

    override suspend fun processAddChatRequest(communityId: Long, chatId: Long, approve: Boolean): Result<Unit> =
        record("process $communityId $chatId $approve")

    override suspend fun setMuted(communityId: Long, muted: Boolean): Result<Unit> = record("mute $communityId $muted")

    override val collapsed = MutableStateFlow<Map<Long, CollapsedCommunity>>(emptyMap())

    override suspend fun setChatsCollapsed(communityId: Long, collapsed: Boolean): Result<Unit> =
        record("collapse $communityId $collapsed")

    override suspend fun delete(communityId: Long): Result<Unit> = record("delete $communityId")

    private fun record(call: String): Result<Unit> {
        calls += call
        return actionResult
    }
}
