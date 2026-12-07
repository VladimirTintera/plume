package eu.tintera.plume.core.telegram

import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.GroupCall
import dev.g000sha256.tdl.dto.GroupCallMessage
import dev.g000sha256.tdl.toResult
import dev.g000sha256.tdl.dto.GroupCallJoinParameters
import dev.g000sha256.tdl.dto.GroupCallParticipant
import dev.g000sha256.tdl.dto.UpdateGroupCallMessageSendFailed
import dev.g000sha256.tdl.dto.UpdateGroupCallMessagesDeleted
import dev.g000sha256.tdl.dto.UpdateNewGroupCallMessage
import dev.g000sha256.tdl.dto.UpdateNewGroupCallPaidReaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull

/** [LiveStoryRepository] nad TDLib. */
class TdlLiveStoryRepository(private val holder: TelegramClientHolder) : LiveStoryRepository {

    private val logger = Logger.withTag("LiveStory")

    private val client get() = holder.client

    override suspend fun join(groupCallId: Int, payload: String, audioSourceId: Int): Result<String> =
        client.joinLiveStory(
            groupCallId = groupCallId,
            joinParameters = GroupCallJoinParameters(
                audioSourceId = audioSourceId,
                payload = payload,
                isMuted = true,
                isMyVideoEnabled = false,
            ),
        ).toResult()
            .onFailure { logger.w(it) { "joinLiveStory $groupCallId" } }
            .map { it.text }

    override suspend fun leave(groupCallId: Int) {
        client.leaveGroupCall(groupCallId = groupCallId).toResult()
            .onFailure { logger.w(it) { "leaveGroupCall $groupCallId" } }
    }

    override suspend fun call(groupCallId: Int): Result<LiveCall> =
        client.getGroupCall(groupCallId = groupCallId).toResult()
            .onFailure { logger.w(it) { "getGroupCall $groupCallId" } }
            .map { it.toLiveCall() }

    override val callUpdates: Flow<LiveCall> =
        holder.updates { groupCallUpdates }.map { it.groupCall.toLiveCall() }

    override suspend fun streamer(groupCallId: Int): Result<LiveStreamer?> =
        client.getLiveStoryStreamer(groupCallId = groupCallId).toResult()
            .onFailure { logger.w(it) { "getLiveStoryStreamer $groupCallId" } }
            .map { it.toStreamer() }

    override val participantUpdates: Flow<LiveParticipantUpdate> =
        holder.updates { groupCallParticipantUpdates }.mapNotNull { update ->
            // Sami jsme taky účastník (ztlumený divák bez obrazu); vysílající je ten, kdo obraz posílá.
            if (update.participant.isCurrentUser) return@mapNotNull null
            LiveParticipantUpdate(update.groupCallId, update.participant.toStreamer())
        }

    override suspend fun streamTimestamp(groupCallId: Int): Result<Long> =
        client.groupCallStreamTimestamp(groupCallId)
            .onFailure { logger.w(it) { "getGroupCallStreams $groupCallId" } }

    override suspend fun segment(groupCallId: Int, timeMs: Long, channelId: Int, quality: LiveVideoQuality?): Result<ByteArray> =
        client.groupCallSegment(groupCallId, timeMs, channelId, quality)

    /**
     * Jeden proud v pořadí od TDLib. Dokud to byl `merge` čtyř odběrů, pořadí mezi nimi neplatilo
     * a nová zpráva si navíc dočítá odesílatele (`senders.of`): smazání nebo selhání odeslání ji
     * předběhlo a ona se pak do chatu vysílání vrátila (viz „Akce nad chatem" v
     * `docs/poznatky/seznam-chatu.md`).
     */
    override val messageEvents: Flow<LiveMessageEvent> = holder.updates { allUpdates }.mapNotNull { update ->
        when (update) {
            is UpdateNewGroupCallMessage ->
                update.message.toLiveMessage()?.let { LiveMessageEvent.New(update.groupCallId, it) }
            is UpdateGroupCallMessagesDeleted -> LiveMessageEvent.Deleted(update.groupCallId, update.messageIds.toSet())
            is UpdateGroupCallMessageSendFailed -> {
                logger.w { "sendGroupCallMessage ${update.groupCallId}/${update.messageId}: ${update.error.message}" }
                LiveMessageEvent.SendFailed(update.groupCallId, update.messageId)
            }
            is UpdateNewGroupCallPaidReaction ->
                LiveMessageEvent.PaidReaction(update.groupCallId, senders.of(update.senderId)?.name, update.starCount)
            else -> null
        }
    }

    override suspend fun sendMessage(groupCallId: Int, text: String): Result<Unit> =
        client.sendGroupCallMessage(
            groupCallId = groupCallId,
            // Do živého příběhu se zalomení řádků poslat nedá.
            text = FormattedText(text = text.replace('\n', ' '), entities = emptyArray()),
            paidMessageStarCount = 0,
        ).toResult()
            .onFailure { logger.w(it) { "sendGroupCallMessage $groupCallId" } }
            .map { }

    override suspend fun deleteMessage(groupCallId: Int, messageId: Int, reportSpam: Boolean): Result<Unit> =
        client.deleteGroupCallMessages(
            groupCallId = groupCallId,
            messageIds = intArrayOf(messageId),
            reportSpam = reportSpam,
        ).toResult()
            .onFailure { logger.w(it) { "deleteGroupCallMessages $groupCallId/$messageId" } }
            .map { }

    private suspend fun GroupCallMessage.toLiveMessage(): LiveMessage? {
        val sender = senders.of(senderId) ?: return null
        return LiveMessage(
            id = messageId,
            senderId = senderId.plainId(),
            senderName = sender.name,
            avatarFileId = sender.avatarFileId,
            text = text.text,
            starCount = paidMessageStarCount,
            isFromOwner = isFromOwner,
            canBeDeleted = canBeDeleted,
        )
    }

    private val senders = GroupCallSenders(holder)
}

private fun GroupCall.toLiveCall() = LiveCall(
    groupCallId = id,
    isActive = isActive,
    participantCount = participantCount,
    isRtmp = isRtmpStream,
    canSendMessages = canSendMessages && areMessagesAllowed,
    messageStarCount = paidMessageStarCount,
    canDeleteMessages = canDeleteMessages,
)

private fun GroupCallParticipant.toStreamer() = LiveStreamer(
    participantId = participantId.plainId(),
    camera = videoInfo?.toLiveVideo(),
    screen = screenSharingVideoInfo?.toLiveVideo(),
)
