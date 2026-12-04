package eu.tintera.plume.features.channellimit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.telegram.PublicChat
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.core.ui.ConfirmDialog
import eu.tintera.plume.core.ui.GroupedColumn
import eu.tintera.plume.ui.components.avatarShape
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.create_chat_link_prefix
import eu.tintera.plume.resources.link_off_24dp
import eu.tintera.plume.resources.public_limit_chats
import eu.tintera.plume.resources.public_limit_empty
import eu.tintera.plume.resources.public_limit_premium
import eu.tintera.plume.resources.public_limit_release
import eu.tintera.plume.resources.public_limit_release_text
import eu.tintera.plume.resources.public_limit_release_title
import eu.tintera.plume.resources.public_limit_text
import eu.tintera.plume.resources.public_limit_title
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Limit vlastních veřejných skupin a kanálů při založení nebo úpravě chatu: proč veřejný odkaz
 * nejde a vlastní veřejné chaty, kterým jde odkaz odebrat. [onReleased] = jeden se uvolnil
 * a veřejný chat už jde; [onDismiss] = zavřeno bez odebrání.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PublicLinkLimitSheet(
    onDismiss: () -> Unit,
    onReleased: () -> Unit,
    viewModel: PublicLinkLimitViewModel = koinViewModel(),
) {
    LaunchedEffect(Unit) { viewModel.load() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val premium by viewModel.isPremium.collectAsStateWithLifecycle()
    LaunchedEffect(state.released) { if (state.released) onReleased() }

    LimitSheet(
        texts = LimitSheetTexts(
            title = stringResource(Res.string.public_limit_title),
            text = stringResource(Res.string.public_limit_text),
            premium = stringResource(Res.string.public_limit_premium),
            chatsTitle = stringResource(Res.string.public_limit_chats),
            empty = stringResource(Res.string.public_limit_empty),
        ),
        isPremium = premium,
        chats = state.chats,
        error = state.error,
        onDismiss = onDismiss,
        rows = { chats ->
            GroupedColumn(Modifier.fillMaxWidth()) {
                chats.forEach { chat ->
                    PublicChatRow(
                        chat = chat,
                        releasing = state.releasing == chat.chat.id,
                        enabled = state.releasing == null,
                        onRelease = { viewModel.askRelease(chat) },
                    )
                }
            }
        },
    )

    state.confirming?.let { chat ->
        ConfirmDialog(
            title = stringResource(Res.string.public_limit_release_title),
            text = stringResource(Res.string.public_limit_release_text, chat.chat.title, chat.username),
            confirmLabel = stringResource(Res.string.public_limit_release),
            onConfirm = viewModel::confirmRelease,
            onDismiss = viewModel::cancelRelease,
            icon = Res.drawable.link_off_24dp,
            destructive = true,
        )
    }
}

/**
 * Celý řádek je „Odebrat odkaz" (potvrzuje se dialogem), vpravo jen ikona v chybové barvě.
 * Textové tlačítko vedle avataru vzalo názvu i odkazu tolik místa, že se na telefonu zalomily
 * a usekly („Plume test", „t.me/") — a právě podle odkazu se vybírá, co uvolnit.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PublicChatRow(
    chat: PublicChat,
    releasing: Boolean,
    enabled: Boolean,
    onRelease: () -> Unit,
) {
    ListItem(
        supportingContent = {
            Text(
                stringResource(Res.string.create_chat_link_prefix) + chat.username,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = {
            Avatar(
                chatId = chat.chat.avatarColorId,
                title = chat.chat.title,
                avatarFileId = chat.chat.avatarFileId,
                size = 40.dp,
                shape = chat.chat.kind.avatarShape(),
            )
        },
        trailingContent = {
            if (releasing) {
                LoadingIndicator(Modifier.size(24.dp))
            } else {
                // Odebrat odkaz je nevratné (vzít si ho může kdokoli), proto chybová barva.
                Icon(
                    painterResource(Res.drawable.link_off_24dp),
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                )
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(
            enabled = enabled,
            onClickLabel = stringResource(Res.string.public_limit_release),
            role = Role.Button,
            onClick = onRelease,
        ),
    ) { Text(chat.chat.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}
