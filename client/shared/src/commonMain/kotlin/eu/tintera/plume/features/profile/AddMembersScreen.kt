package eu.tintera.plume.features.profile

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.telegram.ChatSummary
import org.jetbrains.compose.resources.StringResource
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
    PeopleSelectionPicker(
        title = stringResource(if (state.isChannel) Res.string.add_subscribers_title else Res.string.add_members_title),
        state = state,
        actions = PeopleSelectionActions(viewModel::onQueryChange, viewModel::toggle, { viewModel.add(onDone) }, viewModel::consumeError),
        confirmLabel = Res.string.add_members_confirm_count,
        onBack = onBack,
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

/**
 * Co výběr víc lidí ([PeopleSelectionPicker]) ukazuje. Stav přidání členů i pozvání k botovi ho
 * nese sám, obrazovky tak skládají jeden výběr.
 */
@Stable
interface PeopleSelectionState {
    val query: String
    val loading: Boolean
    val contacts: List<ChatSummary>
    val others: List<ChatSummary>
    val selected: Set<Long>
    /** Výběr se právě odesílá: nic nejde zaškrtnout. */
    val busy: Boolean
    val error: UiText?
}

/** Co výběr víc lidí volá: hledání, zaškrtnutí, potvrzení a ohlášená chyba. */
@Immutable
data class PeopleSelectionActions(
    val onQueryChange: (String) -> Unit,
    val onToggle: (Long) -> Unit,
    val onConfirm: () -> Unit,
    val onErrorShown: () -> Unit,
)

/**
 * Výběr víc lidí s tlačítkem s počtem — přidání členů ([AddMembersScreen]) i pozvání k botovi.
 * Tentýž [ChatPicker] jako kontakty a přeposílání: kontakty, při hledání ostatní lidé, přítomnost.
 */
@Composable
internal fun PeopleSelectionPicker(
    title: String,
    state: PeopleSelectionState,
    actions: PeopleSelectionActions,
    /** Popisek tlačítka s počtem (`%1$d`). */
    confirmLabel: StringResource,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ChatPicker(
        title = title,
        search = PickerSearch(
            query = state.query,
            onQueryChange = actions.onQueryChange,
            placeholder = stringResource(Res.string.add_members_search),
        ),
        loading = state.loading && state.contacts.isEmpty(),
        sections = listOf(contactsSection(state.contacts), foundChatsSection(state.others)),
        enabled = !state.busy,
        onPick = actions.onToggle,
        selection = PickerSelection(
            selected = state.selected,
            onConfirm = actions.onConfirm,
            confirmLabel = confirmLabel,
            confirmIcon = Res.drawable.person_add_24dp,
        ),
        showPresence = true,
        onBack = onBack,
        empty = peoplePickerEmpty(state.query),
        error = state.error?.let { PickerError(it, actions.onErrorShown) },
        modifier = modifier,
    )
}
