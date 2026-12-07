package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.UpdateCommunity
import dev.g000sha256.tdl.dto.UpdateCommunityFullInfo
import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.ChatNotificationSettings
import dev.g000sha256.tdl.dto.Community
import dev.g000sha256.tdl.dto.CommunityPermissions
import dev.g000sha256.tdl.dto.MessageSenderUser
import dev.g000sha256.tdl.dto.CommunityMemberStatusAdministrator
import dev.g000sha256.tdl.dto.CommunityMemberStatusBanned
import dev.g000sha256.tdl.dto.CommunityMemberStatusCreator
import dev.g000sha256.tdl.dto.CommunityMemberStatusLeft
import dev.g000sha256.tdl.dto.CommunityMemberStatusMember
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Komunity nad TDLib. Objekt komunity přichází jen updatem, takže se drží mapa všech, které
 * TDLib ohlásil (i komunity cizích skupin, kde účet není — ty mají roli [CommunityRole.Left]),
 * a [joined] je její výřez. Po přihlášení `getJoinedCommunities` TDLib přiměje komunity
 * ohlásit; vrácená id se nepoužijí, objekty dorazí updatem ještě před odpovědí.
 *
 * Musí vznikat eagerně (`createdAtStart`), jinak by odběr minul updaty ze startu.
 */
class TdlCommunityRepository(
    private val holder: TelegramClientHolder,
    session: TelegramSession,
    scope: CoroutineScope,
) : CommunityRepository {

    private val logger = Logger.withTag("Communities")
    private val client: TdlClient get() = holder.client

    private val known = MutableStateFlow<Map<Long, CommunityInfo>>(emptyMap())

    /** Poslední nastavení notifikací z plných údajů: zapisuje se celým objektem. */
    private val notificationSettings = MutableStateFlow<Map<Long, ChatNotificationSettings>>(emptyMap())

    override val joined: StateFlow<List<CommunityInfo>> = known
        .map { all -> all.values.filter { it.isMember }.sortedBy { it.name.lowercase() } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Chaty komunit z plných údajů (odpověď i `updateCommunityFullInfo`), pro [collapsed]. */
    private val fullChats = MutableStateFlow<Map<Long, Set<Long>>>(emptyMap())

    override val collapsed: StateFlow<Map<Long, CollapsedCommunity>> = combine(known, fullChats) { all, chats ->
        all.values
            .filter { it.isMember && it.areChatsCollapsed }
            .mapNotNull { info ->
                chats[info.id]?.takeIf { it.isNotEmpty() }?.let { CollapsedCommunity(info.id, info.name, info.photoFileId, it) }
            }
            .associateBy { it.id }
    }.stateIn(scope, SharingStarted.Eagerly, emptyMap())

    init {
        scope.launch {
            holder.updates { communityUpdates }.collect { update ->
                val info = update.community.toInfo()
                known.update { it + (info.id to info) }
            }
        }
        scope.launch {
            holder.updates { communityFullInfoUpdates }.collect { update ->
                notificationSettings.update {
                    it + (update.communityId to update.communityFullInfo.notificationSettings)
                }
                fullChats.update { it + (update.communityId to update.communityFullInfo.chats.map { chat -> chat.chatId }.toSet()) }
            }
        }
        /*
         * Sbalená komunita potřebuje znát své chaty, a ty nesou jen plné údaje. Čtou se jednou
         * pro každou nově sbalenou komunitu; další změny pošle `updateCommunityFullInfo`.
         */
        scope.launch {
            known.map { all -> all.values.filter { it.isMember && it.areChatsCollapsed }.map { it.id to it.photoFileId } }
                .distinctUntilChanged()
                .collect { communities ->
                    communities.filter { (id, _) -> id !in fullChats.value }.forEach { (id, photo) ->
                        // Na iOS plné údaje komunity bez fotky shodí aplikaci (wrapper, viz CLAUDE.md,
                        // „Odpovědi TDLib, které wrapper nerozebere") — taková komunita zůstane rozbalená.
                        if (!tdlibJsonRepairWired && photo == null) return@forEach
                        client.getCommunityFullInfo(communityId = id).toResult()
                            .onSuccess { full -> fullChats.update { it + (id to full.chats.map { chat -> chat.chatId }.toSet()) } }
                            .onFailure { logger.w(it) { "Chaty sbalené komunity $id se nepodařilo načíst." } }
                    }
                }
        }
        scope.launch {
            holder.replaced.collect {
                known.value = emptyMap()
                notificationSettings.value = emptyMap()
                fullChats.value = emptyMap()
            }
        }
        scope.launch {
            session.authStage.collect { stage ->
                when (stage) {
                    AuthStage.Ready -> client.getJoinedCommunities().toResult()
                        .onFailure { logger.w(it) { "Seznam komunit se nepodařilo načíst." } }

                    AuthStage.LoggingOut -> known.value = emptyMap()
                    else -> Unit
                }
            }
        }
    }

    override fun community(communityId: Long): Flow<CommunityInfo?> =
        known.map { it[communityId] }.distinctUntilChanged()

    override suspend fun details(communityId: Long): Result<CommunityDetails> =
        client.getCommunityFullInfo(communityId = communityId).toResult().map { full ->
            notificationSettings.update { it + (communityId to full.notificationSettings) }
            fullChats.update { it + (communityId to full.chats.map { chat -> chat.chatId }.toSet()) }
            CommunityDetails(
                chats = full.chats.mapNotNull { chat(it.chatId, isHidden = it.isHidden) },
                administratorCount = full.administratorCount,
                addChatRequestCount = full.addChatRequestCount,
                muted = full.notificationSettings.isMuted(),
            )
        }

    override fun detailsChanges(communityId: Long): Flow<Unit> = holder.changes {
        (it is UpdateCommunity && it.community.id == communityId) ||
            (it is UpdateCommunityFullInfo && it.communityId == communityId)
    }

    override suspend fun create(name: String, chatId: Long): Result<Long> =
        client.createCommunity(name = name, chatId = chatId, isChatHidden = false).toResult().map { it.id }

    override suspend fun rename(communityId: Long, name: String): Result<Unit> =
        client.setCommunityName(communityId = communityId, name = name).toResult().map { }

    override suspend fun suitableChats(): Result<List<CommunityChatItem>> =
        client.getSuitableCommunityChats().toResult().map { chats ->
            chats.chatIds.toList().mapNotNull { chat(it) }
        }

    override suspend fun addChat(communityId: Long, chatId: Long, hidden: Boolean): Result<CommunityAddChat> =
        client.addCommunityChat(communityId = communityId, chatId = chatId, isHidden = hidden).toResult()
            .map { CommunityAddChat.Added }
            .recoverCatching { failure ->
                // Kdo seznam chatů měnit nesmí, poslal žádost — TDLib to hlásí chybou.
                if (failure.message?.contains(REQUEST_CREATED) == true) CommunityAddChat.Requested else throw failure
            }

    override suspend fun setPhoto(communityId: Long, photo: ProfilePhotoFile): Result<Unit> =
        client.setCommunityPhoto(communityId = communityId, photo = photo.toInputChatPhoto()).toResult().map { }

    override suspend fun deletePhoto(communityId: Long): Result<Unit> =
        client.setCommunityPhoto(communityId = communityId, photo = null).toResult().map { }

    override suspend fun setMembersCanEditChats(communityId: Long, allowed: Boolean): Result<Unit> =
        client.setCommunityPermissions(communityId = communityId, permissions = CommunityPermissions(canEditChatList = allowed))
            .toResult()
            .map { }

    override suspend fun memberChats(communityId: Long, userId: Long): Result<CommunityMemberChats> =
        client.getCommunityMemberChats(communityId = communityId, memberId = MessageSenderUser(userId = userId)).toResult()
            .map { chats ->
                CommunityMemberChats(
                    owned = chats.ownedChatIds.toList().mapNotNull { chat(it) },
                    joined = chats.joinedChatIds.toList().mapNotNull { chat(it) },
                )
            }

    override suspend fun setMemberBanned(communityId: Long, userId: Long, banned: Boolean): Result<Unit> =
        client.toggleCommunityMemberIsBanned(communityId = communityId, memberId = MessageSenderUser(userId = userId), isBanned = banned)
            .toResult()
            .map { }

    override suspend fun removeChat(communityId: Long, chatId: Long): Result<Unit> =
        client.removeCommunityChat(communityId = communityId, chatId = chatId).toResult().map { }

    override suspend fun addChatRequests(communityId: Long): Result<List<CommunityChatRequest>> =
        client.getCommunityAddChatRequests(communityId = communityId, offset = "", limit = REQUEST_LIMIT)
            .toResult()
            .map { result ->
                result.requests.mapNotNull { request ->
                    val chat = chat(request.chatId, isHidden = request.isHidden) ?: return@mapNotNull null
                    val sender = client.getUser(userId = request.senderUserId).toResult().getOrNull()
                    CommunityChatRequest(chat = chat, senderName = sender?.fullName().orEmpty(), date = request.date)
                }.sortedBy { it.date }
            }

    override suspend fun processAddChatRequest(communityId: Long, chatId: Long, approve: Boolean): Result<Unit> =
        client.processCommunityAddChatRequest(communityId = communityId, chatId = chatId, approve = approve)
            .toResult()
            .map { }

    override suspend fun setMuted(communityId: Long, muted: Boolean): Result<Unit> {
        val current = notificationSettings.value[communityId]
            ?: details(communityId).getOrElse { return Result.failure(it) }
                .let { notificationSettings.value[communityId] }
            ?: return Result.failure(IllegalStateException("Community $communityId has no notification settings"))
        return client.setCommunityNotificationSettings(
            communityId = communityId,
            notificationSettings = current.withMuteFor(if (muted) MUTE_FOREVER else 0),
        ).toResult().map { }
    }

    override suspend fun setChatsCollapsed(communityId: Long, collapsed: Boolean): Result<Unit> =
        client.toggleCommunityAreChatsCollapsed(communityId = communityId, areChatsCollapsed = collapsed).toResult().map { }

    override suspend fun delete(communityId: Long): Result<Unit> =
        client.deleteCommunity(communityId = communityId).toResult().map {
            known.update { it - communityId }
        }

    /** Chat, který TDLib nezná (soukromý kanál, kde účet není), se vynechá. */
    private suspend fun chat(chatId: Long, isHidden: Boolean = false): CommunityChatItem? =
        client.getChat(chatId = chatId).toResult()
            .onFailure { logger.w(it) { "Chat komunity $chatId TDLib nezná." } }
            .getOrNull()
            ?.let {
                CommunityChatItem(
                    chatId = it.id,
                    title = it.title,
                    photoFileId = it.photo?.small?.id,
                    kind = it.type.chatKind(),
                    isHidden = isHidden,
                )
            }

    private fun Community.toInfo(): CommunityInfo {
        val status = status
        val role = when (status) {
            is CommunityMemberStatusCreator -> CommunityRole.Creator
            is CommunityMemberStatusAdministrator -> CommunityRole.Administrator
            is CommunityMemberStatusMember -> CommunityRole.Member
            is CommunityMemberStatusLeft -> CommunityRole.Left
            is CommunityMemberStatusBanned -> CommunityRole.Banned
        }
        val rights = (status as? CommunityMemberStatusAdministrator)?.rights
        val creator = role == CommunityRole.Creator
        return CommunityInfo(
            id = id,
            name = name,
            photoFileId = photo?.small?.id,
            role = role,
            canChangeInfo = creator || rights?.canChangeInfo == true,
            canEditChats = creator || rights?.canEditChatList == true,
            areChatsCollapsed = areChatsCollapsed,
            canBanMembers = creator || rights?.canBanMembers == true,
            membersCanEditChats = permissions.canEditChatList,
        )
    }

    private companion object {
        const val REQUEST_LIMIT = 100
        const val REQUEST_CREATED = "COMMUNITY_REQUEST_CREATED"
        const val MUTE_FOREVER = Int.MAX_VALUE
    }
}

private fun ChatNotificationSettings.isMuted(): Boolean = !useDefaultMuteFor && muteFor > 0
