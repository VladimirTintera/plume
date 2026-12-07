package eu.tintera.plume.features.conversation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.IntSize
import dev.chrisbanes.haze.HazeState
import eu.tintera.plume.core.audio.VoicePlayback
import eu.tintera.plume.core.ui.EmbeddedMediaSelection
import eu.tintera.plume.core.ui.SharedElementClip
import eu.tintera.plume.core.ui.rememberLastNonNull

/**
 * [ConversationBottomBar], jehož režimy se PROLÍNAJÍ: pole, šipky hledání („N z M") a lišta
 * výběru. Lišta si režim vybírá sama (předčasnými návraty podle stavu) a výměna byla v jednom
 * snímku — pole zmizelo, zatímco klávesnice teprve jela, a po zavření hledání naskočilo.
 *
 * Prolínají se dvě kopie lišty, každá se stavem SVÉHO režimu: odcházející dostane stav bez
 * nového režimu (a s posledním hledáním / výběrem, když režim končí), jinak by se v obou
 * kreslilo totéž. Mimo přechod jde stav beze změny. Pole se při odchodu z chatu do hledání
 * dokreslí v kompozici, kterou mělo; zpátky vzniká znovu, jako dřív (rozepsaný text drží
 * [ComposerDraft]).
 */
@Composable
internal fun AnimatedConversationBottomBar(
    state: ConversationState,
    viewModel: ConversationViewModel,
    navigation: ConversationNavigation,
    composer: ComposerDraft,
    sheets: ConversationSheets,
    recording: ConversationRecording,
    videoNotePlayback: VideoNotePreviewPlayback,
    voicePlayback: State<VoicePlayback?>,
    replies: ReplySuggestionsViewModel,
    gestureHints: GestureHints,
    mediaSelection: EmbeddedMediaSelection,
    chatHidden: Boolean,
    listHaze: HazeState,
    listClip: SharedElementClip,
    onContentBottom: (Float) -> Unit,
    onSuggestionsFloating: (Boolean) -> Unit,
) {
    val mode = BarMode.of(state)
    val selection = rememberLastNonNull(state.selection)
    val search = rememberLastNonNull(state.search)
    val enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec())
    val exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())
    val resize = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
    AnimatedContent(
        targetState = mode,
        transitionSpec = { (enter togetherWith exit).using(SizeTransform(clip = false) { _, _ -> resize }) },
        contentAlignment = Alignment.BottomCenter,
        label = "bottom-bar-mode",
    ) { shown ->
        val shownState = if (shown == mode) {
            state
        } else {
            state.copy(
                selection = selection.takeIf { shown == BarMode.Selection },
                search = search.takeIf { shown == BarMode.Search },
            )
        }
        ConversationBottomBar(
            state = shownState,
            viewModel = viewModel,
            navigation = navigation,
            composer = composer,
            sheets = sheets,
            recording = recording,
            videoNotePlayback = videoNotePlayback,
            voicePlayback = voicePlayback,
            replies = replies,
            gestureHints = gestureHints,
            mediaSelection = mediaSelection,
            chatHidden = chatHidden,
            listHaze = listHaze,
            listClip = listClip,
            onContentBottom = onContentBottom,
            onSuggestionsFloating = onSuggestionsFloating,
        )
    }
}

/** Režim spodní lišty, v pořadí, v jakém ho volí [ConversationBottomBar]. */
private enum class BarMode {
    Chat, Selection, Search;

    companion object {
        fun of(state: ConversationState) = when {
            state.selection != null -> Selection
            state.search != null -> Search
            else -> Chat
        }
    }
}
