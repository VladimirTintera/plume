package eu.tintera.plume.tv

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.check_24dp
import eu.tintera.plume.resources.tv_player_chapters
import eu.tintera.plume.resources.tv_player_caption
import eu.tintera.plume.ui.model.formatDuration
import eu.tintera.plume.video.VideoChapter
import eu.tintera.plume.video.chapterAt
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Výběr kapitoly: seznam s časy, právě hrající zaškrtnutá a zaostřená. */
@Composable
fun ChaptersDialog(chapters: List<VideoChapter>, current: VideoChapter?, onChoose: (VideoChapter) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = WideDialog) {
        DialogPanel {
            Text(stringResource(Res.string.tv_player_chapters), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            val focused = remember { FocusRequester() }
            val currentIndex = chapters.indexOf(current).coerceAtLeast(0)
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = currentIndex)
            LaunchedEffect(Unit) { runCatching { focused.requestFocus() } }
            LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f, fill = false)) {
                itemsIndexed(chapters, key = { _, chapter -> chapter.startMs }) { index, chapter ->
                    val checked = chapter == current
                    ListItem(
                        selected = checked,
                        onClick = { onChoose(chapter) },
                        modifier = if (index == currentIndex) Modifier.focusRequester(focused) else Modifier,
                        headlineContent = { Text(chapter.title.ifBlank { (chapter.startMs / 1000).toInt().let(::formatDuration) }) },
                        supportingContent = { Text(formatDuration((chapter.startMs / 1000).toInt())) },
                        trailingContent = if (checked) {
                            { Icon(painterResource(Res.drawable.check_24dp), contentDescription = null, modifier = Modifier.size(24.dp)) }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
}

/**
 * Celý popisek videa (v liště je oříznutý na dva řádky). Odstavce jsou cíle fokusu, takže
 * šipky dlouhým textem rolují — holý text by na televizi rolovat nešel.
 */
@Composable
fun CaptionDialog(caption: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = WideDialog) {
        DialogPanel {
            Text(stringResource(Res.string.tv_player_caption), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            val paragraphs = remember(caption) { caption.split('\n').filter { it.isNotBlank() } }
            val first = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f, fill = false)) {
                itemsIndexed(paragraphs) { index, paragraph ->
                    var focusedParagraph by remember { mutableStateOf(false) }
                    Text(
                        paragraph,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = (if (index == 0) Modifier.focusRequester(first) else Modifier)
                            .onFocusChanged { focusedParagraph = it.isFocused }
                            .focusable()
                            // Zaostřený odstavec plně, ostatní tlumeně: je vidět, kde v textu se stojí.
                            .alpha(if (focusedParagraph) 1f else 0.7f)
                            .padding(vertical = 2.dp),
                    )
                }
            }
        }
    }
}
