package eu.tintera.plume.features.conversation

import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import eu.tintera.plume.resources.translation_device_download_text
import eu.tintera.plume.resources.translation_device_download
import eu.tintera.plume.resources.translation_device_downloading
import eu.tintera.plume.resources.translation_failed
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import eu.tintera.plume.core.telegram.within
import eu.tintera.plume.core.telegram.FormatSpan
import eu.tintera.plume.core.telegram.ComposedText
import eu.tintera.plume.core.telegram.DraftChange
import eu.tintera.plume.core.telegram.DraftDiff
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.rewrite_failed
import eu.tintera.plume.resources.rewrite_pick
import eu.tintera.plume.resources.rewrite_unchanged
import eu.tintera.plume.resources.summary_model_missing
import org.jetbrains.compose.resources.stringResource

/**
 * Co sheet přepisu ukazuje pod volbami podle stavu: výzvu k výběru, výsledek (u opravy
 * s vyznačenými změnami), stažení balíčků pro překlad v telefonu, nebo proč se to nepovedlo.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun RewriteStateContent(state: RewriteState, source: String, onDownload: () -> Unit) {
    when (val s = state) {
        RewriteState.Idle -> Text(
            stringResource(Res.string.rewrite_pick),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        is RewriteState.Working -> RewriteResult(s.text, working = true)
        is RewriteState.Done -> {
            RewriteResult(s.text, working = false, diff = s.diff, formats = s.formats)
            if (s.text == source.trim()) {
                Text(
                    stringResource(Res.string.rewrite_unchanged),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        RewriteState.ModelMissing -> Text(
            stringResource(Res.string.summary_model_missing),
            style = MaterialTheme.typography.bodyLarge,
        )
        is RewriteState.NeedsDownload -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(Res.string.translation_device_download_text),
                style = MaterialTheme.typography.bodyLarge,
            )
            FilledTonalButton(onClick = { onDownload() }, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(Res.string.translation_device_download))
            }
        }
        is RewriteState.Downloading -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LoadingIndicator(Modifier.size(32.dp))
            Text(stringResource(Res.string.translation_device_downloading), style = MaterialTheme.typography.bodyLarge)
        }
        is RewriteState.Failed -> {
            Text(
                stringResource(
                    if (s.choice is RewriteChoice.LocalTranslate || s.choice is RewriteChoice.ServerTranslate) {
                        Res.string.translation_failed
                    } else {
                        Res.string.rewrite_failed
                    },
                ),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                s.reason.resolve(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Změny z opravy na serveru přímo v textu: vložené a nahrazené na podkladu `primaryContainer`,
 * smazané přeškrtnuté chybovou barvou. Rozsahy jsou v UTF-16 jako u entit; mimo text se oříznou.
 */
@Composable
private fun diffText(diff: DraftDiff): AnnotatedString {
    val added = SpanStyle(
        background = MaterialTheme.colorScheme.primaryContainer,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
    )
    val removed = SpanStyle(
        color = MaterialTheme.colorScheme.error,
        textDecoration = TextDecoration.LineThrough,
    )
    return buildAnnotatedString {
        append(diff.text)
        diff.changes.forEach { change ->
            val start = change.offset.coerceIn(0, diff.text.length)
            val end = (change.offset + change.length).coerceIn(start, diff.text.length)
            addStyle(if (change.kind == DraftChange.Kind.Delete) removed else added, start, end)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RewriteResult(text: String, working: Boolean, diff: DraftDiff? = null, formats: List<FormatSpan> = emptyList()) {
    Surface(
        shape = ShapeDefaults.Large,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            if (text.isNotEmpty()) {
                // Barva výslovně: zděděná vyšla v sheetu šedá jako původní text nad kartou
                // (ověřeno na emulátoru) a výsledek, o kterém se rozhoduje, nesmí vypadat potlačeně.
                SelectionContainer {
                    if (diff != null && diff.changes.isNotEmpty()) {
                        Text(diffText(diff), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    } else {
                        Text(
                            formattedDraft(ComposedText(text, formats)),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            if (working) LoadingIndicator(Modifier.size(32.dp))
        }
    }
}

/**
 * Koncept i s formátováním, jak ho kreslí pole ([draftSpanStyle]) — ať je před „Použít" vidět,
 * že tučné a odkazy přepis přežily.
 */
@Composable
internal fun formattedDraft(draft: ComposedText): AnnotatedString {
    val content = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    return remember(draft, content, accent) {
        buildAnnotatedString {
            append(draft.text)
            draft.formats.within(draft.text.length).forEach { span ->
                span.format.draftSpanStyle(content, accent)?.let { addStyle(it, span.start, span.end) }
            }
        }
    }
}
