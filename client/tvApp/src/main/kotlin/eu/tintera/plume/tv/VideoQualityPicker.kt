package eu.tintera.plume.tv

import eu.tintera.plume.core.ui.fileSizeText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

import eu.tintera.plume.core.telegram.VideoQuality
import eu.tintera.plume.video.PlayedQuality
import eu.tintera.plume.video.VideoQualityChoice
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.check_24dp
import eu.tintera.plume.resources.media_quality_auto
import eu.tintera.plume.resources.media_quality_auto_hint
import eu.tintera.plume.resources.media_quality_lines
import eu.tintera.plume.resources.media_quality_original
import eu.tintera.plume.resources.media_quality_with_size
import eu.tintera.plume.resources.tv_video_quality_title
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** „720p" — kratší strana videa ([VideoQuality.lines]). */
@Composable
fun qualityLabel(quality: VideoQuality): String = stringResource(Res.string.media_quality_lines, quality.lines)

/**
 * Výběr kvality přes přehrávač: Automaticky (s tím, co by automatika vybrala) a kvality od
 * nejlepší s velikostí souboru. Fokus začíná na zvolené položce. Dialog, ne nabídka u tlačítka:
 * přehrávač tlačítka jako cíle fokusu nemá, klávesy bere celý.
 */
@Composable
fun VideoQualityDialog(quality: PlayedQuality, onChoose: (VideoQualityChoice) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = WideDialog) {
        DialogPanel {
            Text(stringResource(Res.string.tv_video_quality_title), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            val chosen = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { chosen.requestFocus() } }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val autoChosen = quality.choice == VideoQualityChoice.Auto
                QualityRow(
                    headline = stringResource(Res.string.media_quality_auto),
                    supporting = stringResource(Res.string.media_quality_auto_hint, qualityLabel(quality.autoPick)),
                    checked = autoChosen,
                    onClick = { onChoose(VideoQualityChoice.Auto) },
                    modifier = if (autoChosen) Modifier.focusRequester(chosen) else Modifier,
                )
                for (option in quality.options) {
                    val checked = !autoChosen && option == quality.playing
                    // Velikost jako všude v aplikaci (`fileSizeText`: desetinná čárka podle jazyka aplikace).
                    val size = option.sizeBytes.takeIf { it > 0 }?.let { fileSizeText(it) }
                    val supporting = when {
                        option.isOriginal && size != null ->
                            stringResource(Res.string.media_quality_with_size, stringResource(Res.string.media_quality_original), size)
                        option.isOriginal -> stringResource(Res.string.media_quality_original)
                        else -> size
                    }
                    QualityRow(
                        headline = qualityLabel(option),
                        supporting = supporting,
                        checked = checked,
                        onClick = { onChoose(if (option.isOriginal) VideoQualityChoice.Original else VideoQualityChoice.Lines(option.lines)) },
                        modifier = if (checked) Modifier.focusRequester(chosen) else Modifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun QualityRow(headline: String, supporting: String?, checked: Boolean, onClick: () -> Unit, modifier: Modifier) {
    ListItem(
        selected = checked,
        onClick = onClick,
        modifier = modifier,
        headlineContent = { Text(headline) },
        supportingContent = supporting?.let { { Text(it) } },
        trailingContent = if (checked) {
            { Icon(painterResource(Res.drawable.check_24dp), contentDescription = null, modifier = Modifier.size(24.dp)) }
        } else {
            null
        },
    )
}
