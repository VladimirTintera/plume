package eu.tintera.plume.features.media

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.ui.ChoiceListItem
import eu.tintera.plume.core.ui.SheetTitle
import eu.tintera.plume.core.ui.rememberExpandedSheetState
import eu.tintera.plume.core.ui.rememberRestoringScrollState
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.chevron_right_24dp
import eu.tintera.plume.resources.media_chapters
import eu.tintera.plume.ui.model.formatDuration
import eu.tintera.plume.video.VideoAction
import eu.tintera.plume.video.VideoChapter
import eu.tintera.plume.video.VideoState
import eu.tintera.plume.video.label
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Kapitola pod názvem videa na celé obrazovce ([VideoFeature.Chapters][eu.tintera.plume.video.VideoFeature.Chapters]):
 * název té, ve které video je ([current]), a během tahu po posuvníku té pod prstem
 * ([VideoState.scrub]) — totéž, co televize ukazuje v řádku nad průběhem a v náhledu přetáčení.
 * Ťuknutí otevře seznam kapitol ([ChaptersSheet]); před první kapitolou tlačítko říká „Kapitoly".
 * Video bez kapitol tlačítko nemá.
 */
@Composable
internal fun VideoChapterButton(state: VideoState, current: VideoChapter?, dispatch: (VideoAction) -> Unit) {
    if (state.chapters.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    val shown = state.scrub?.chapter ?: current
    TextButton(
        onClick = {
            open = true
            dispatch(VideoAction.HoldControls(true))
        },
        shapes = ButtonDefaults.shapes(),
        colors = ButtonDefaults.textButtonColors(contentColor = Color.White.copy(alpha = 0.85f)),
        contentPadding = PaddingValues(start = 4.dp, end = 0.dp),
        modifier = Modifier.widthIn(max = CHAPTER_BUTTON_MAX_WIDTH),
    ) {
        Text(
            shown?.label ?: stringResource(Res.string.media_chapters),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(painterResource(Res.drawable.chevron_right_24dp), contentDescription = null, modifier = Modifier.size(18.dp))
    }
    if (open) {
        ChaptersSheet(
            chapters = state.chapters,
            current = current,
            onChoose = { chapter ->
                dispatch(VideoAction.SeekTo(chapter.startMs))
                dispatch(VideoAction.ShowControls)
            },
            onDismiss = {
                open = false
                dispatch(VideoAction.HoldControls(false))
            },
        )
    }
}

/**
 * Seznam kapitol: název (bez něj čas) a čas začátku, právě hraná vybraná — výběr skočí na její
 * začátek a sheet zavře. Na televizi totéž dělá dialog Kapitoly.
 */
@Composable
private fun ChaptersSheet(chapters: List<VideoChapter>, current: VideoChapter?, onChoose: (VideoChapter) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberRestoringScrollState())
                .padding(bottom = 24.dp),
        ) {
            SheetTitle(stringResource(Res.string.media_chapters), Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp))
            chapters.forEachIndexed { index, chapter ->
                ChoiceListItem(
                    label = chapter.label,
                    selected = chapter == current,
                    index = index,
                    count = chapters.size,
                    supporting = formatDuration((chapter.startMs / 1000).toInt()),
                    onClick = {
                        onChoose(chapter)
                        onDismiss()
                    },
                )
            }
        }
    }
}

/** Dlouhý název kapitoly se zkrátí, ať nezabere řádek s koncem videa. */
private val CHAPTER_BUTTON_MAX_WIDTH = 280.dp
