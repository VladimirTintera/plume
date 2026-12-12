package eu.tintera.plume.core.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.media_caption
import eu.tintera.plume.resources.media_caption_show_full
import org.jetbrains.compose.resources.stringResource

/**
 * Popisek média oříznutý na [maxLines]; když se nevešel, ťuknutí otevře celý text v sheetu
 * ([CaptionSheet]) — pod kartou prohlížeče i v liště videa na celé obrazovce. Televize má
 * k tomu tlačítko Popisek v řadě akcí a dialog. [enabled] `false` = popisek zrovna není vidět
 * (prohlížeč přešel na celou obrazovku), ťuknutí pak patří obrazu pod ním.
 */
@Composable
fun ExpandableCaption(
    text: String,
    style: TextStyle,
    color: Color,
    maxLines: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var overflows by remember(text) { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    Text(
        text = text,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { overflows = it.hasVisualOverflow },
        modifier = modifier.clickable(
            enabled = enabled && overflows,
            onClickLabel = stringResource(Res.string.media_caption_show_full),
        ) { open = true },
    )
    if (open) CaptionSheet(text, onDismiss = { open = false })
}

/** Celý popisek média v sheetu: nadpis Popisek, text roluje a jde z něj vybrat a zkopírovat. */
@Composable
fun CaptionSheet(text: String, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberRestoringScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        ) {
            SheetTitle(stringResource(Res.string.media_caption))
            SelectionContainer {
                Text(text, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
