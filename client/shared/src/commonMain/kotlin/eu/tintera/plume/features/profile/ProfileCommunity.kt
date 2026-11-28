package eu.tintera.plume.features.profile

import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.ChatProfile
import eu.tintera.plume.core.telegram.CommunityInfo
import eu.tintera.plume.core.telegram.CommunityRepository
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.core.ui.GroupedColumn
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.features.communities.CommunityNameDialog
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.add_24dp
import eu.tintera.plume.resources.community_create
import eu.tintera.plume.resources.community_create_button
import eu.tintera.plume.resources.community_create_text
import eu.tintera.plume.resources.community_error_create
import eu.tintera.plume.resources.group_24dp
import eu.tintera.plume.resources.profile_community
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Komunita v profilu skupiny nebo kanálu: řádek „Komunita" s jejím názvem (ťuknutí otevře
 * detail), u vlastního chatu mimo komunitu „Založit komunitu". Vlastní ViewModel, ať profil
 * nenese další závislost (jako ukládání do galerie). Viz `docs/poznatky/komunity.md`.
 */
@Composable
internal fun ProfileCommunity(profile: ChatProfile, onOpenCommunity: (communityId: Long) -> Unit) {
    val viewModel = koinViewModel<ProfileCommunityViewModel>(
        key = "profile-community-${profile.chatId}",
        parameters = { parametersOf(profile.chatId) },
    )
    LaunchedEffect(profile.communityId, profile.canCreateCommunity) {
        viewModel.bind(profile.communityId, profile.canCreateCommunity)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val community by viewModel.community.collectAsStateWithLifecycle()
    val currentOnOpen by rememberUpdatedState(onOpenCommunity)
    LaunchedEffect(state.open) {
        val target = state.open ?: return@LaunchedEffect
        viewModel.consumeOpen()
        currentOnOpen(target)
    }
    var creating by remember { mutableStateOf(false) }

    val shown = community
    when {
        shown != null -> GroupedColumn {
            ListItem(
                overlineContent = { Text(stringResource(Res.string.profile_community)) },
                leadingContent = { Avatar(chatId = shown.id, title = shown.name, avatarFileId = shown.photoFileId, size = AVATAR_SIZE) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable { onOpenCommunity(shown.id) },
            ) { Text(shown.name, style = MaterialTheme.typography.bodyLarge) }
        }

        state.canCreate -> GroupedColumn {
            ListItem(
                supportingContent = state.error?.let { error ->
                    { Text(error.resolve(), color = MaterialTheme.colorScheme.error) }
                },
                leadingContent = { Icon(painterResource(Res.drawable.add_24dp), contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable(enabled = !state.busy) { creating = true },
            ) { Text(stringResource(Res.string.community_create)) }
        }
    }

    if (creating) {
        CommunityNameDialog(
            title = stringResource(Res.string.community_create),
            text = stringResource(Res.string.community_create_text),
            confirmLabel = stringResource(Res.string.community_create_button),
            initial = profile.title,
            icon = Res.drawable.group_24dp,
            onConfirm = { name ->
                creating = false
                viewModel.create(name)
            },
            onDismiss = { creating = false },
        )
    }
}

private val AVATAR_SIZE = 40.dp

internal data class ProfileCommunityState(
    /** Chat jde do komunity přidat (server ho vrátil mezi vhodnými) a v žádné není. */
    val canCreate: Boolean = false,
    val busy: Boolean = false,
    val error: UiText? = null,
    /** Založená komunita, kterou má obrazovka otevřít; jednorázové. */
    val open: Long? = null,
)

class ProfileCommunityViewModel(
    private val chatId: Long,
    private val repository: CommunityRepository,
) : ViewModel() {

    private val logger = Logger.withTag("Communities")
    private val communityId = MutableStateFlow<Long?>(null)
    private var suitabilityChecked = false

    private val _state = MutableStateFlow(ProfileCommunityState())
    internal val state: StateFlow<ProfileCommunityState> = _state.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val community: StateFlow<CommunityInfo?> = communityId
        .flatMapLatest { id -> if (id == null) flowOf(null) else repository.community(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * Profil se načetl. „Založit komunitu" se nabídne jen chatu, který server vrátí mezi vhodnými
     * (`getSuitableCommunityChats`) — vlastnictví samo nestačí a odmítnutí až po vyplnění názvu
     * by bylo horší než chybějící řádek. Ptá se jednou za život ViewModelu.
     */
    fun bind(communityId: Long?, ownedOutsideCommunity: Boolean) {
        this.communityId.value = communityId
        if (communityId != null) {
            _state.update { it.copy(canCreate = false) }
            return
        }
        if (!ownedOutsideCommunity || suitabilityChecked) return
        suitabilityChecked = true
        viewModelScope.launch {
            repository.suitableChats()
                .onSuccess { chats -> _state.update { it.copy(canCreate = chats.any { chat -> chat.chatId == chatId }) } }
                .onFailure { logger.w(it) { "Vhodné chaty pro komunitu se nepodařilo načíst." } }
        }
    }

    fun create(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            repository.create(name, chatId)
                .onSuccess { id ->
                    communityId.value = id
                    _state.update { it.copy(canCreate = false, open = id) }
                }
                .onFailure { failure ->
                    logger.w(failure) { "Komunitu se nepodařilo založit." }
                    _state.update { it.copy(error = failure.userMessage(Res.string.community_error_create)) }
                }
            _state.update { it.copy(busy = false) }
        }
    }

    fun consumeOpen() = _state.update { it.copy(open = null) }
}
