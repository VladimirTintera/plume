package eu.tintera.plume.features.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.adaptive.WindowControlsEndSpace
import eu.tintera.plume.core.adaptive.WindowControlsSpace
import eu.tintera.plume.core.telegram.MessageSchedule
import eu.tintera.plume.core.telegram.SendOptions
import eu.tintera.plume.core.ui.ExpressiveMenu
import eu.tintera.plume.core.ui.GROUP_ITEM_SPACING
import eu.tintera.plume.core.ui.MenuAction
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.confirm
import eu.tintera.plume.core.ui.reject
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.common_close
import eu.tintera.plume.resources.conversation_schedule_past
import eu.tintera.plume.resources.conversation_schedule_time
import eu.tintera.plume.resources.conversation_send_schedule
import eu.tintera.plume.resources.conversation_send_silent
import eu.tintera.plume.resources.notifications_off_24dp
import eu.tintera.plume.resources.schedule_send_24dp
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/**
 * Lešení formuláře zprávy přes celou obrazovku (anketa, seznam úkolů): lišta se zavřením
 * a Odeslat, chyba a hlavička odpovědi nad obsahem, a naplánování odeslání. Obsah formuláře
 * dává obrazovka jako [content] (položky `LazyColumn`). Dřív byl obojí formulář kopií celé téhle
 * kostry včetně výběru dne a času.
 *
 * Odeslat je split button: šipka vedle nabídne odeslání bez zvuku (ne v Uložených zprávách,
 * [allowSilent]) a naplánování — napřed den, pak čas, tytéž dialogy jako u zprávy. Čas v minulosti
 * nebo moc daleko se neodešle a ohlásí se přes [onError]. Uložená úprava se neplánuje ani
 * neposílá bez zvuku ([menuAvailable] `false`). Během [busy] stojí na místě Odeslat čekání.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ComposerScaffold(
    title: String,
    sendLabel: String,
    canSend: Boolean,
    busy: Boolean,
    error: UiText?,
    onSend: (SendOptions) -> Unit,
    onError: (UiText) -> Unit,
    onClose: () -> Unit,
    replyHeader: (@Composable () -> Unit)?,
    menuAvailable: Boolean = true,
    allowSilent: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    var pickingSchedule by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    WindowControlsSpace {
                        IconButton(onClick = onClose, shapes = IconButtonDefaults.shapes()) {
                            Icon(painterResource(Res.drawable.close_24dp), contentDescription = stringResource(Res.string.common_close))
                        }
                    }
                },
                actions = {
                    ComposerSendButton(
                        sendLabel = sendLabel,
                        canSend = canSend,
                        busy = busy,
                        menuAvailable = menuAvailable,
                        allowSilent = allowSilent,
                        onSend = onSend,
                        onSchedule = { pickingSchedule = true },
                    )
                    WindowControlsEndSpace()
                },
                colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(GROUP_ITEM_SPACING),
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding(),
        ) {
            error?.let { error ->
                item(key = "error") {
                    Text(
                        text = error.resolve(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    )
                }
            }
            replyHeader?.let { header -> item(key = "reply") { header() } }
            content()
        }
    }

    ScheduleSendDialogs(open = pickingSchedule, onClose = { pickingSchedule = false }, onSend = onSend, onError = onError)
}

/**
 * Odeslat jako split button; během [busy] na jeho místě čekání. Šipka vedle nabídne odeslání bez
 * zvuku ([allowSilent]) a naplánování ([onSchedule]).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ComposerSendButton(
    sendLabel: String,
    canSend: Boolean,
    busy: Boolean,
    menuAvailable: Boolean,
    allowSilent: Boolean,
    onSend: (SendOptions) -> Unit,
    onSchedule: () -> Unit,
) {
    if (busy) {
        LoadingIndicator(Modifier.padding(end = 16.dp).size(32.dp))
        return
    }
    val haptics = LocalHapticFeedback.current
    var sendMenuOpen by remember { mutableStateOf(false) }
    Box {
        SendSplitButton(
            label = sendLabel,
            enabled = canSend,
            menuAvailable = menuAvailable,
            menuOpen = sendMenuOpen,
            onMenuOpenChange = { sendMenuOpen = it },
            onSend = {
                haptics.confirm()
                onSend(SendOptions())
            },
            modifier = Modifier.padding(end = 12.dp),
        )
        ExpressiveMenu(
            expanded = sendMenuOpen,
            onDismiss = { sendMenuOpen = false },
            groups = listOf(
                listOfNotNull(
                    MenuAction(stringResource(Res.string.conversation_send_silent), Res.drawable.notifications_off_24dp) {
                        sendMenuOpen = false
                        haptics.confirm()
                        onSend(SendOptions(silent = true))
                    }.takeIf { allowSilent },
                    MenuAction(stringResource(Res.string.conversation_send_schedule), Res.drawable.schedule_send_24dp) {
                        sendMenuOpen = false
                        onSchedule()
                    },
                ),
            ),
        )
    }
}

/**
 * Naplánování odeslání: napřed den, pak čas — tytéž dialogy jako u zprávy. Čas v minulosti nebo
 * moc daleko se neodešle a ohlásí přes [onError].
 */
@Composable
private fun ScheduleSendDialogs(open: Boolean, onClose: () -> Unit, onSend: (SendOptions) -> Unit, onError: (UiText) -> Unit) {
    val haptics = LocalHapticFeedback.current
    var pickedDay by remember { mutableStateOf<Long?>(null) }
    if (open) {
        FutureDayDialog(
            now = Clock.System.now().epochSeconds,
            maxAheadSeconds = MAX_SCHEDULE_AHEAD_SECONDS,
            onPick = { day ->
                onClose()
                pickedDay = day
            },
            onDismiss = onClose,
        )
    }
    pickedDay?.let { day ->
        TimeOfDayDialog(
            title = stringResource(Res.string.conversation_schedule_time),
            initial = Clock.System.now().epochSeconds + 60 * 60,
            onPick = { hour, minute ->
                pickedDay = null
                val at = closeDateOf(day, hour, minute, TimeZone.currentSystemDefault())
                if (!scheduleValid(at, Clock.System.now().epochSeconds)) {
                    haptics.reject()
                    onError(UiText(Res.string.conversation_schedule_past))
                    return@TimeOfDayDialog
                }
                haptics.confirm()
                onSend(SendOptions(schedule = MessageSchedule.At(at)))
            },
            onDismiss = { pickedDay = null },
        )
    }
}
