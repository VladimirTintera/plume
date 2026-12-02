package eu.tintera.plume.features.conversation

import androidx.compose.runtime.Composable
import eu.tintera.plume.app.root.presentation.theme.ChatColorTheme
import eu.tintera.plume.core.ui.ChatContainer

/**
 * Kontejner obrazovky chatu (konverzace, seznam témat) v barvě chatu (`ChatColorTheme`).
 * [onBack] zavře obrazovku z brány zamčeného chatu (šipka, a když se chat právě zamkl).
 */
@Composable
internal fun ColoredChatContainer(chatId: Long, fromList: Boolean, onBack: () -> Unit, content: @Composable () -> Unit) {
    ChatContainer(chatId, fromList) { ChatColorTheme(chatId, onBack, content) }
}
