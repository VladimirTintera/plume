package eu.tintera.plume.features.conversation

import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.localizedLanguageName
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.chat_translation_missing
import eu.tintera.plume.resources.chat_translation_missing_title
import eu.tintera.plume.resources.chat_translation_original_subtitle
import eu.tintera.plume.resources.chat_translation_original_title
import eu.tintera.plume.resources.chat_translation_stop
import eu.tintera.plume.resources.chat_translation_subtitle
import eu.tintera.plume.resources.chat_translation_title
import eu.tintera.plume.resources.chat_translation_unsupported
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.translate_24dp
import eu.tintera.plume.resources.translation_device_download_failed
import eu.tintera.plume.resources.translation_device_downloading
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Pruh překladu chatu ([ConversationChatTranslation]): říká, že text v bublinách je strojový
 * překlad z telefonu, a ťuknutím přepíná na originál a zpět. Když chybí jazykový balíček, nabídne
 * jeho stažení; křížek překlad vypne.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ChatTranslationBar(
    translation: ChatTranslation,
    onToggleOriginal: () -> Unit,
    onDownload: () -> Unit,
    onStop: () -> Unit,
    glass: Modifier,
    modifier: Modifier = Modifier,
) {
    val language = languageName(translation.target)
    val (title, subtitle, onClick) = when {
        translation.problem == ChatTranslationProblem.TargetUnsupported ->
            Triple(stringResource(Res.string.chat_translation_unsupported, language), null, null)
        translation.downloading ->
            Triple(stringResource(Res.string.translation_device_downloading), translation.missing.joinToString(LIST_SEPARATOR) { languageName(it) }, null)
        translation.missing.isNotEmpty() -> Triple(
            stringResource(Res.string.chat_translation_missing_title),
            stringResource(Res.string.chat_translation_missing, translation.missing.joinToString(LIST_SEPARATOR) { languageName(it) }),
            onDownload,
        )
        translation.problem == ChatTranslationProblem.DownloadFailed ->
            Triple(stringResource(Res.string.translation_device_download_failed), stringResource(Res.string.chat_translation_subtitle, language), onToggleOriginal)
        translation.showOriginal ->
            Triple(stringResource(Res.string.chat_translation_original_title), stringResource(Res.string.chat_translation_original_subtitle), onToggleOriginal)
        else ->
            Triple(stringResource(Res.string.chat_translation_title), stringResource(Res.string.chat_translation_subtitle, language), onToggleOriginal)
    }
    BarPill(
        title = title,
        subtitle = subtitle,
        onClick = onClick,
        glass = glass,
        modifier = modifier,
        leading = {
            if (translation.downloading) LoadingIndicator(Modifier.size(40.dp)) else BarBadge(Res.drawable.translate_24dp)
        },
        trailing = {
            IconButton(onClick = onStop, shapes = IconButtonDefaults.shapes()) {
                Icon(painterResource(Res.drawable.close_24dp), contentDescription = stringResource(Res.string.chat_translation_stop))
            }
        },
    )
}

/** Název jazyka v jazyce aplikace; kód, když ho systém nezná. */
private fun languageName(code: String): String = localizedLanguageName(code) ?: code

private const val LIST_SEPARATOR = ", "
