package eu.tintera.plume.features.profile

import eu.tintera.plume.resources.shield_person_24dp
import eu.tintera.plume.core.ui.contactsSection
import eu.tintera.plume.core.ui.foundChatsSection
import eu.tintera.plume.core.ui.peoplePickerEmpty
import eu.tintera.plume.core.ui.ConfirmDialog
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.ui.ChatPicker
import eu.tintera.plume.core.ui.PickerSearch
import eu.tintera.plume.core.ui.PickerSelection
import eu.tintera.plume.core.ui.PickerError
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.add_members_confirm_count
import eu.tintera.plume.resources.add_members_bot_admin_confirm
import eu.tintera.plume.resources.add_members_bot_admin_text
import eu.tintera.plume.resources.add_members_bot_admin_title
import eu.tintera.plume.resources.add_members_refused_invite
import eu.tintera.plume.resources.add_members_refused_text
import eu.tintera.plume.resources.add_members_refused_text_no_link
import eu.tintera.plume.resources.add_members_refused_title
import eu.tintera.plume.resources.add_members_search
import eu.tintera.plume.resources.add_members_title
import eu.tintera.plume.resources.add_subscribers_title
import eu.tintera.plume.resources.common_close
import eu.tintera.plume.resources.person_add_24dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Výběr lidí, které přidat do skupiny nebo kanálu: tentýž [ChatPicker] jako kontakty
 * a přeposílání, víc lidí naráz a přidává se tlačítkem s počtem.
 */
@Composable
fun AddMembersScreen(
    viewModel: AddMembersViewModel,
    onBack: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ChatPicker(
        title = stringResource(if (state.isChannel) Res.string.add_subscribers_title else Res.string.add_members_title),
        search = PickerSearch(
            query = state.query,
            onQueryChange = viewModel::onQueryChange,
            placeholder = stringResource(Res.string.add_members_search),
        ),
        loading = state.loading && state.contacts.isEmpty(),
        sections = listOf(contactsSection(state.contacts), foundChatsSection(state.others)),
        enabled = !state.adding,
        onPick = viewModel::toggle,
        selection = PickerSelection(
            selected = state.selected,
            onConfirm = { viewModel.add(onDone) },
            confirmLabel = Res.string.add_members_confirm_count,
            confirmIcon = Res.drawable.person_add_24dp,
        ),
        showPresence = true,
        onBack = onBack,
        empty = peoplePickerEmpty(state.query),
        error = state.error?.let { PickerError(it, viewModel::consumeError) },
        modifier = modifier,
    )

    // Boti do kanálu jen jako správci — zeptat se dřív, než se ukáže, koho přidat nešlo.
    if (state.pendingBots.isNotEmpty()) {
        val names = state.pendingBots.joinToString(", ") { it.title }
        ConfirmDialog(
            title = stringResource(Res.string.add_members_bot_admin_title),
            text = stringResource(Res.string.add_members_bot_admin_text, names),
            confirmLabel = stringResource(Res.string.add_members_bot_admin_confirm),
            onConfirm = { viewModel.addBotsAsAdmins(onDone) },
            onDismiss = { if (!state.adding) viewModel.skipBots(onDone) },
            icon = Res.drawable.shield_person_24dp,
            confirmEnabled = !state.adding,
            dismissEnabled = !state.adding,
        )
    } else if (state.refused.isNotEmpty()) {
        val names = state.refused.joinToString(", ") { it.title }
        val link = state.inviteLink
        AlertDialog(
            // Přidaní ostatních už proběhlo, takže zavření dialogu = hotovo.
            onDismissRequest = onDone,
            title = { Text(pluralStringResource(Res.plurals.add_members_refused_title, state.refused.size, state.refused.size)) },
            text = {
                Text(
                    if (link != null) {
                        stringResource(Res.string.add_members_refused_text, names)
                    } else {
                        stringResource(Res.string.add_members_refused_text_no_link, names)
                    },
                )
            },
            confirmButton = {
                if (link != null) {
                    TextButton(onClick = { viewModel.sendInvites(onDone) }, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(Res.string.add_members_refused_invite))
                    }
                } else {
                    TextButton(onClick = onDone, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.common_close)) }
                }
            },
            dismissButton = if (link != null) {
                { TextButton(onClick = onDone, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.common_close)) } }
            } else {
                null
            },
        )
    }
}
