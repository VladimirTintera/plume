package eu.tintera.plume.features.media

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.files.revealInFolder
import eu.tintera.plume.core.ui.WithTooltip
import eu.tintera.plume.core.ui.fileSizeString
import eu.tintera.plume.core.ui.resolveNow
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.common_cancel
import eu.tintera.plume.resources.media_download_first_photo
import eu.tintera.plume.resources.media_download_first_video
import eu.tintera.plume.resources.media_download_first_video_unknown
import eu.tintera.plume.resources.media_show_in_folder
import eu.tintera.plume.resources.media_task_downloading
import eu.tintera.plume.resources.media_task_waiting
import eu.tintera.plume.resources.menu_copy
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Průběh akce na místě jejího tlačítka, dokud akce čeká na stažení originálu ([BusyMedia]);
 * jinak tlačítko samo ([content]).
 *
 * Vlnitý kruh jako u stahování videa v prohlížeči: točí se neurčitě, dokud TDLib nezná
 * velikost, pak nese průběh — tvar `LoadingIndicator` by po načtení přeskočil na kruh. Uvnitř
 * je ✕ a ťuknutí akci zruší ([onCancel]); popisek říká, kolik je staženo.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TaskProgressOr(busy: BusyMedia?, onCancel: () -> Unit, content: @Composable () -> Unit) {
    if (busy == null) {
        content()
        return
    }
    val progress = busy.progress
    val label = if (progress != null) {
        stringResource(Res.string.media_task_downloading, (progress * 100).roundToInt())
    } else {
        stringResource(Res.string.media_task_waiting)
    }
    WithTooltip(label) {
        IconButton(onClick = onCancel, shapes = IconButtonDefaults.shapes()) {
            Box(contentAlignment = Alignment.Center) {
                if (progress == null) {
                    CircularWavyProgressIndicator(color = ON_SCRIM, modifier = Modifier.size(RING_SIZE))
                } else {
                    CircularWavyProgressIndicator(progress = { progress }, color = ON_SCRIM, modifier = Modifier.size(RING_SIZE))
                }
                Icon(painterResource(Res.drawable.close_24dp), contentDescription = label, tint = ON_SCRIM, modifier = Modifier.size(CANCEL_ICON_SIZE))
            }
        }
    }
}

/**
 * Snackbary prohlížeče: jednorázové hlášky ([MediaViewerState.notice]) s akcí
 * ([MediaViewerState.noticeAction]) a vysvětlení dlouhého stahování ([MediaViewerState.downloadHint]).
 *
 * Hláška se ve stavu nuluje hned, snackbar proto běží v [scope], mimo efekt — efekt klíčovaný
 * tou hláškou by se vynulováním restartoval a snackbar zrušil (viz „Připnuté zprávy").
 * Vysvětlení naopak ve stavu drží, dokud se stahuje, a jeho snackbar běží v efektu: s koncem
 * akce efekt skončí a snackbar zmizí sám, i když akce skončila bez hlášky (sdílení).
 */
@Composable
internal fun ViewerSnackbars(
    state: MediaViewerState,
    host: SnackbarHostState,
    scope: CoroutineScope,
    onNoticeShown: () -> Unit,
    onCancelTask: (messageId: Long) -> Unit,
    onCopy: (messageId: Long) -> Unit,
) {
    LaunchedEffect(state.notice) {
        val notice = state.notice ?: return@LaunchedEffect
        val action = state.noticeAction
        onNoticeShown()
        scope.launch {
            // S akcí by snackbar bez výslovné délky visel napořád (výchozí `Indefinite`). Jen
            // „Kopírovat" visí schválně, dokud ho uživatel nezavře: video se stahovalo třeba
            // minuty a uživatel u toho být nemusel — po deseti vteřinách by mu hláška utekla
            // a zkopírované by nebylo nic.
            val result = host.showSnackbar(
                message = notice.resolveNow(),
                actionLabel = when (action) {
                    is NoticeAction.RevealInFolder -> getString(Res.string.media_show_in_folder)
                    is NoticeAction.CopyReady -> getString(Res.string.menu_copy)
                    null -> null
                },
                withDismissAction = action is NoticeAction.CopyReady,
                duration = when (action) {
                    is NoticeAction.CopyReady -> SnackbarDuration.Indefinite
                    is NoticeAction.RevealInFolder -> SnackbarDuration.Long
                    null -> SnackbarDuration.Short
                },
            )
            if (result != SnackbarResult.ActionPerformed) return@launch
            when (action) {
                is NoticeAction.RevealInFolder -> revealInFolder(action.path)
                is NoticeAction.CopyReady -> onCopy(action.messageId)
                null -> Unit
            }
        }
    }
    LaunchedEffect(state.downloadHint) {
        val hint = state.downloadHint ?: return@LaunchedEffect
        val message = when {
            !hint.isVideo -> getString(Res.string.media_download_first_photo)
            hint.totalSize > 0 -> getString(Res.string.media_download_first_video, fileSizeString(hint.totalSize))
            else -> getString(Res.string.media_download_first_video_unknown)
        }
        val result = host.showSnackbar(
            message = message,
            actionLabel = getString(Res.string.common_cancel),
            withDismissAction = true,
            duration = SnackbarDuration.Indefinite,
        )
        if (result == SnackbarResult.ActionPerformed) onCancelTask(hint.messageId)
    }
}

private val RING_SIZE = 40.dp
private val CANCEL_ICON_SIZE = 20.dp
