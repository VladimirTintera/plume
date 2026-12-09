package eu.tintera.plume.tv

import eu.tintera.plume.video.VideoChapter
import eu.tintera.plume.video.videoChapters
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.core.telegram.ChatInfo
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.ui.asDayLabel
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.tv_video_sender_day
import eu.tintera.plume.ui.components.ChatAvatar
import eu.tintera.plume.ui.components.LocalSavedMessagesChatId
import eu.tintera.plume.ui.components.avatarShape
import eu.tintera.plume.ui.components.chatTitle
import eu.tintera.plume.ui.model.kind
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import androidx.compose.runtime.getValue

/**
 * Odkud video je, pro hlavičku přehrávače: chat a zpráva s videem. Odesílatel je jen ve skupině
 * (v soukromém chatu a kanálu je jasný z názvu chatu), [timestamp] je čas odeslání zprávy.
 */
class VideoOrigin(
    val chatId: Long,
    val info: ChatInfo,
    val senderName: String?,
    val timestamp: Int,
    /** Kapitoly z časů v popisku zprávy ([videoChapters]); prázdné = video kapitoly nemá. */
    val chapters: List<VideoChapter> = emptyList(),
)

/**
 * Dočte k videu chat a zprávu ([VideoRequest] nese jen id). `null`, dokud se neví, nebo když
 * se chat nepodařilo načíst; zpráva sama je nepovinná (bez ní hlavička jen bez data).
 */
@Composable
fun rememberVideoOrigin(chatId: Long, messageId: Long, durationMs: Long): VideoOrigin? {
    val conversations = koinInject<ConversationRepository>()
    val origin by produceState<VideoOrigin?>(null, chatId, messageId) {
        value = null
        val info = conversations.chatInfo(chatId).getOrNull() ?: return@produceState
        val message = conversations.message(chatId, messageId).getOrNull()
        val sender = message?.senderName?.takeIf { info.kind == ChatKind.Group && it.isNotBlank() }
        val chapters = message?.let { videoChapters(it.text, it.entities, durationMs) }.orEmpty()
        value = VideoOrigin(chatId, info, sender, message?.timestamp ?: 0, chapters)
    }
    return origin
}

/**
 * Hlavička přehrávače vlevo nahoře: avatar a název chatu, pod ním odesílatel (ve skupině)
 * a den zprávy („Dnes", „12. listopadu"). Ukazuje se spolu s ovládáním dole.
 */
@Composable
fun PlayerHeader(origin: VideoOrigin, modifier: Modifier = Modifier) {
    val savedMessages = origin.chatId == LocalSavedMessagesChatId.current
    val title = chatTitle(origin.chatId, origin.info.title)
    val day = origin.timestamp.takeIf { it > 0 }?.asDayLabel()
    val subtitle = when {
        origin.senderName != null && day != null -> stringResource(Res.string.tv_video_sender_day, origin.senderName, day)
        else -> origin.senderName ?: day
    }
    Row(modifier.widthIn(max = HEADER_MAX_WIDTH), verticalAlignment = Alignment.CenterVertically) {
        ChatAvatar(
            chatId = origin.chatId,
            title = title,
            photoFileId = origin.info.avatarFileId,
            size = 48.dp,
            savedMessages = savedMessages,
            shape = origin.info.kind.avatarShape(),
        )
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleLarge.overVideo(), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelLarge.overVideo(),
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Stín pod textem přes video: přechod sám na rušném obraze (text, světlé plochy ve videu)
 * nestačil a podtitulek splýval s tím, co bylo ve videu za ním.
 */
private fun TextStyle.overVideo() = copy(shadow = Shadow(color = Color.Black.copy(alpha = 0.8f), offset = Offset(0f, 2f), blurRadius = 8f))

/** Hlavička nesmí vjet pod pilulku „Pokračuje od…" uprostřed nahoře. */
private val HEADER_MAX_WIDTH = 520.dp

/** Výška hlavičky (avatar 48 dp) — o tolik níž stojí pilulka „Pokračuje od…". */
val PLAYER_HEADER_HEIGHT = 48.dp
