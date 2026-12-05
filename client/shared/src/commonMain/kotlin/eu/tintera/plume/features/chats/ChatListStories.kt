package eu.tintera.plume.features.chats

import eu.tintera.plume.core.stories.storyListOrder
import kotlinx.coroutines.flow.map
import eu.tintera.plume.core.telegram.ChatFolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import eu.tintera.plume.core.telegram.ActiveStories
import eu.tintera.plume.core.telegram.StoryListKind
import eu.tintera.plume.core.telegram.StoryPostCheck
import eu.tintera.plume.core.telegram.StoryPostResult
import eu.tintera.plume.core.telegram.StoryRepository
import eu.tintera.plume.resources.story_photo_only
import eu.tintera.plume.resources.story_posted
import kotlinx.coroutines.launch
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import kotlinx.coroutines.CoroutineScope

/**
 * Příběhy v seznamu chatů: kroužky u avatarů, hromádka autorů v pilulce hledání a v liště archivu,
 * zveřejnění vlastního příběhu a hlášky k němu.
 *
 * Část [ChatsViewModel] — ten na ni deleguje.
 */
internal class ChatListStories(
    private val folder: ChatFolder,
    private val stories: StoryRepository?,
    private val scope: CoroutineScope,
) {
    /** Aktivní příběhy po autorech — kroužek kolem avataru v řádku chatu. */
    val storyRings: StateFlow<Map<Long, ActiveStories>> = stories?.active ?: MutableStateFlow(emptyMap())

    /**
     * Autoři jednoho seznamu příběhů v pořadí od TDLib — hromádka v pilulce hledání (hlavní
     * seznam) a v liště archivu (skrytí autoři). Patří sem i kontakty, se kterými chat nemáme,
     * a ty jinde vidět nejsou.
     */
    val storyStack: StateFlow<List<ActiveStories>> = run {
        val list = when (folder) {
            ChatFolder.Main -> StoryListKind.Main
            ChatFolder.Archive -> StoryListKind.Archive
            else -> null
        }
        if (stories == null || list == null) {
            MutableStateFlow(emptyList())
        } else {
            stories.active
                .map { all -> storyListOrder(all.values, list) }
                // Hned s hodnotou: hromádka by jinak naskočila snímek po složení lišty.
                .stateIn(scope, SharingStarted.Eagerly, storyListOrder(stories.active.value.values, list))
        }
    }

    private val _storyNotice = MutableStateFlow<UiText?>(null)

    /** Hláška k vlastnímu příběhu pro snackbar (limit, zveřejněno, chyba); UI ji sundá [storyNoticeShown]. */
    val storyNotice: StateFlow<UiText?> = _storyNotice.asStateFlow()

    /** Jde se zveřejnit příběh? Jen pro hlavní seznam — jinde nabídka „+" není. */
    val canComposeStory: Boolean get() = stories != null && folder == ChatFolder.Main

    /**
     * Nový příběh: napřed se zeptá, jestli limit pustí (free účet jeden za den), a teprve pak
     * otevře výběr fotky ([openPicker]). Jinak by si uživatel příběh připravil zbytečně.
     */
    fun startStory(openPicker: () -> Unit) {
        val repository = stories ?: return
        scope.launch {
            when (val check = repository.canPost()) {
                StoryPostCheck.Allowed -> openPicker()
                is StoryPostCheck.Denied -> _storyNotice.value = check.reason
            }
        }
    }

    /** Z výběru přišlo něco, z čeho příběh nejde (video tam, kde ho platforma nepřevede — desktop). */
    fun storyNeedsPhoto() {
        _storyNotice.value = UiText(Res.string.story_photo_only)
    }

    fun storyError(error: UiText) {
        _storyNotice.value = error
    }

    fun storyNoticeShown() {
        _storyNotice.value = null
    }

    /** Jak dopadlo nahrávání vlastního příběhu: obrazovka příběhu je už zavřená. */
    fun observePostResults() {
        stories?.let { storyRepository ->
            scope.launch {
                storyRepository.postResults.collect { result ->
                    _storyNotice.value = when (result) {
                        StoryPostResult.Posted -> UiText(Res.string.story_posted)
                        is StoryPostResult.Failed -> result.reason
                    }
                }
            }
        }
    }
}
