package eu.tintera.plume.features.conversation

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.telegram.ChatAppearance
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.ui.components.LocalSavedMessagesChatId

/** Avatar a název chatu v hlavičce konverzace ([headerLook]). */
internal data class HeaderLook(
    val chatId: Long,
    val title: String,
    val avatarFileId: Int?,
    val avatarColorId: Long,
    val kind: ChatKind,
    val isSavedMessages: Boolean,
)

/**
 * Co hlavička ukazuje o chatu: z [ConversationState.info], a než dorazí, z paměti seznamu chatů
 * ([ConversationState.headerPreview]). `null` u tématu (ikona tématu místo fotky skupiny)
 * a u zúžené konverzace, dokud se `info` nenačte.
 *
 * Náhled ze seznamu je tu kvůli letu avataru a názvu: cíl musí být v hlavičce od prvního snímku
 * přechodu, jinak avatar vyletí z levého horního rohu (proč, viz [ChatAppearance]). Zúžená
 * konverzace (vlákno, téma) se ze seznamu chatů neotevírá a náhled nepotřebuje.
 */
@Composable
internal fun headerLook(state: ConversationState, chatId: Long): HeaderLook? {
    val info = state.info
    if (info != null) {
        if (info.topic != null || info.savedTopic != null || info.directTopic != null) return null
        val kind = when {
            info.isChannel -> ChatKind.Channel
            info.isGroup -> ChatKind.Group
            else -> ChatKind.Private
        }
        return HeaderLook(info.id, info.title, info.avatarFileId, info.avatarColorId, kind, info.isSavedMessages)
    }
    if (state.narrowed) return null
    val preview = state.headerPreview ?: return null
    return HeaderLook(
        chatId = chatId,
        title = preview.title,
        avatarFileId = preview.avatarFileId,
        avatarColorId = preview.avatarColorId,
        kind = preview.kind,
        isSavedMessages = chatId == LocalSavedMessagesChatId.current,
    )
}
