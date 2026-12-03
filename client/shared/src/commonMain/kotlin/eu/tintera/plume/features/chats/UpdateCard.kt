package eu.tintera.plume.features.chats

import eu.tintera.plume.core.ui.NoticeTone
import eu.tintera.plume.core.ui.NoticeCard
import eu.tintera.plume.core.ui.GroupActionText
import eu.tintera.plume.core.ui.GroupAction
import eu.tintera.plume.core.ui.ActionButtonGroup
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.ui.accentOn
import eu.tintera.plume.core.update.AppUpdateState
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.system_update_24dp
import eu.tintera.plume.resources.update_action_later
import eu.tintera.plume.resources.update_action_restart
import eu.tintera.plume.resources.update_action_update
import eu.tintera.plume.resources.update_available_text
import eu.tintera.plume.resources.update_available_title
import eu.tintera.plume.resources.update_downloaded_text
import eu.tintera.plume.resources.update_downloaded_title
import eu.tintera.plume.resources.update_downloading_title
import org.jetbrains.compose.resources.stringResource

/**
 * Karta s aktualizací nahoře v seznamu chatů.
 *
 * Informuje, nic neblokuje: není to dialog ani snackbar, stojí v seznamu jako další blok se
 * stejným zaoblením jako skupiny chatů. `primaryContainer` ji od světlých řádků odliší, aniž by
 * křičela — sytou barvu nese jen tlačítko.
 *
 * **Syté prvky na kartě nesmí brát `primary` natvrdo** ([accentOn]). V paletě se zvýšeným
 * kontrastem je `primaryContainer` v tmavém režimu SVĚTLÝ, stejně jako `primary` — „Teď ne"
 * pak bylo bílé na světle modré a kolečko ikony i tlačítko s kartou splývaly. Když `primary`
 * na kartě vidět není, přebírá jeho roli `onPrimaryContainer` (a obsah na něm barvu karty).
 *
 * Jedna karta pro všechny tři stavy, s `animateContentSize`: nabídka → stahování → hotovo je
 * tatáž věc v čase, a výměna celé karty by v seznamu vypadala jako nová položka.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UpdateCard(
    state: AppUpdateState,
    onUpdate: () -> Unit,
    onDismiss: (versionCode: Int) -> Unit,
    onRestart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NoticeCard(
        tone = NoticeTone.Primary,
        icon = Res.drawable.system_update_24dp,
        title = stringResource(
            when (state) {
                is AppUpdateState.Downloading -> Res.string.update_downloading_title
                is AppUpdateState.Downloaded -> Res.string.update_downloaded_title
                else -> Res.string.update_available_title
            },
        ),
        text = when (state) {
            is AppUpdateState.Available -> Res.string.update_available_text
            is AppUpdateState.Downloaded -> Res.string.update_downloaded_text
            else -> null
        }?.let { stringResource(it) },
        modifier = modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
    ) { notice ->
        val accent = notice.accent
        val buttonColors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = notice.onAccent)
        when (state) {
            is AppUpdateState.Available -> {
                val later = stringResource(Res.string.update_action_later)
                val update = stringResource(Res.string.update_action_update)
                val laterColors = ButtonDefaults.textButtonColors(contentColor = accent)
                val dismiss = { onDismiss(state.versionCode) }
                ActionButtonGroup(
                    listOf(
                        GroupAction(later, dismiss, compressionLimit = ButtonDefaults.TextButtonContentPadding) { modifier, source ->
                            TextButton(onClick = dismiss, modifier = modifier, colors = laterColors, interactionSource = source, shapes = ButtonDefaults.shapes()) {
                                GroupActionText(later)
                            }
                        },
                        GroupAction(update, onUpdate) { modifier, source ->
                            Button(onClick = onUpdate, modifier = modifier, colors = buttonColors, interactionSource = source, shapes = ButtonDefaults.shapes()) {
                                GroupActionText(update)
                            }
                        },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Průběh místo tlačítek: stahování nejde z karty zrušit (to umí jen obchod)
            // a nabízet „Teď ne" u něčeho, co už běží, by lhalo.
            is AppUpdateState.Downloading -> {
                val progress = state.progress
                // Obchod hlásí průběh po skocích, proužek za ním dojíždí plynule.
                val animatedProgress by animateFloatAsState(
                    targetValue = progress ?: 0f,
                    animationSpec = WavyProgressIndicatorDefaults.ProgressAnimationSpec,
                )
                val modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                if (progress == null) {
                    LinearWavyProgressIndicator(modifier, color = accent)
                } else {
                    LinearWavyProgressIndicator(progress = { animatedProgress }, modifier = modifier, color = accent)
                }
            }

            is AppUpdateState.Downloaded -> Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(onClick = onRestart, colors = buttonColors, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.update_action_restart)) }
            }

            AppUpdateState.None -> Unit
        }
    }
}

