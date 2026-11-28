package eu.tintera.plume.features.conversation.items

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.ai.ScamKind
import eu.tintera.plume.core.audio.VoicePlayback
import eu.tintera.plume.core.audio.VoiceSpeed
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.PendingChecklistMark
import eu.tintera.plume.core.telegram.SpeechTranscript
import eu.tintera.plume.core.telegram.SponsoredMessage
import eu.tintera.plume.core.telegram.TranscribeOffer
import eu.tintera.plume.features.conversation.ContextFinding
import eu.tintera.plume.features.widget.WidgetHost

/**
 * [ConversationItemScope] pro snímkové testy: konverzace v klidu. Nic nehraje, nic nepřilétá,
 * žádné odkrývání časů, nabídka zavřená, akce se zahodí. Bloky se tak kreslí jako zpráva
 * z historie po otevření chatu — deterministicky, bez obrazovky a ViewModelu.
 */
internal class StillItemScope(chatId: Long) : ConversationItemScope {
    override val playback = object : ItemPlayback {
        override fun voicePlayback(messageId: Long, part: Int): VoicePlayback? = null
        override fun voiceSpeed() = VoiceSpeed.Normal
        override fun videoNoteSounding(messageId: Long) = false
        override fun soundingVideoNote(messageId: Long): SoundingVideoNote? = null
        override fun transcribeOffer(durationSeconds: Int): TranscribeOffer = TranscribeOffer.Hidden
        override fun localTranscript(messageId: Long): SpeechTranscript? = null
        override fun canFixTranscript() = false
        override fun fixingTranscript(messageId: Long) = false
    }

    override val insights = object : ItemInsights {
        @Composable
        override fun scamWarning(messageId: Long): ScamKind? = null
        override fun dismissScamWarning(messageId: Long) = Unit

        @Composable
        override fun messageContext(message: ChatMessage): List<ContextFinding> = emptyList()
        override fun openMessageContext(messageId: Long, findings: List<ContextFinding>) = Unit
    }

    override val menuHost = object : ItemMenuHost {
        override fun onMenuAnchor(anchor: MenuAnchor) = Unit
        override fun isInMenu(key: Long) = false
    }

    override val motion = object : ItemMotion {
        override val timeReveal: () -> Float = { 0f }
        override fun claimArrival(key: Long, timestamp: Int) = false
        override fun claimDiceThrow(key: Long, timestamp: Int) = false
        override fun claimEffect(key: Long, message: ChatMessage, unreadBoundary: Long?) = false
        override fun unreadBoundary(): Long? = null
        override fun emojiBursts(): EmojiBursts? = null
        override fun gatherShift(key: Any) = 0f
        override fun gatherAlpha(key: Any) = 1f
        override fun isProfileFlight(messageId: Long) = false
    }

    override val chat = object : ItemChat {
        override fun documentProgress(fileId: Int): Float? = null
        override fun articleLoading(messageId: Long) = false
        override fun searchHighlight(): String? = null
        override fun datePicker(): ((timestamp: Int) -> Unit)? = null
        override fun canSendCommands() = false
        override fun canReply() = false
        override fun doubleTapReaction() = false
        override fun quickReactionEmoji(): String? = null
        override fun selectableText() = false
        override fun pressingBotButton(messageId: Long): Pair<Int, Int>? = null
        override fun pendingChecklistMarks(messageId: Long): List<PendingChecklistMark> = emptyList()
    }

    override val widgets = object : ItemWidgets {
        override val chatId = chatId
        override fun host(): WidgetHost? = null
    }

    override fun onAction(messageId: Long, action: MessageAction) = Unit
    override fun openSponsored(sponsored: SponsoredMessage) = Unit
    override fun reportSponsored(sponsored: SponsoredMessage) = Unit
    override fun openSponsoredMedia(sponsored: SponsoredMessage) = Unit
    override fun stopPendingReply() = Unit
}
