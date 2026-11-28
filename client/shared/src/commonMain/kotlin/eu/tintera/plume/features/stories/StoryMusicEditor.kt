package eu.tintera.plume.features.stories

import eu.tintera.plume.resources.story_music_sheet_title
import eu.tintera.plume.resources.story_music_save
import eu.tintera.plume.core.ui.rememberExpandedSheetState
import eu.tintera.plume.core.ui.SheetTitle
import eu.tintera.plume.core.ui.MediumButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.OutgoingAttachment
import eu.tintera.plume.core.telegram.STORY_MUSIC_MAX_SECONDS
import eu.tintera.plume.core.telegram.StoryMusicDraft
import eu.tintera.plume.core.ui.StoryVideo
import eu.tintera.plume.core.ui.TitledGroup
import eu.tintera.plume.core.video.rememberVideoPlayer
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.music_note_24dp
import eu.tintera.plume.resources.pause_24dp
import eu.tintera.plume.resources.play_arrow_24dp
import eu.tintera.plume.resources.story_music_add
import eu.tintera.plume.resources.story_music_add_help
import eu.tintera.plume.resources.story_music_preview
import eu.tintera.plume.resources.story_music_remove
import eu.tintera.plume.resources.story_music_segment
import eu.tintera.plume.resources.story_music_title
import eu.tintera.plume.ui.model.formatDuration
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.ceil

/**
 * Skladba vybraná k příběhu a odkud z ní hrát ([startMs]). Hudba k příběhu smí mít nejvýš
 * [STORY_MUSIC_MAX_SECONDS], z delší skladby se vezme úsek té délky.
 */
data class StoryMusicChoice(val audio: OutgoingAttachment.Audio, val startMs: Long = 0) {
    val durationMs: Long get() = audio.durationSeconds * 1000L

    /** Délka úseku: celá skladba, nebo minuta. Neznámá délka (0) se bere jako krátká skladba. */
    val segmentMs: Long get() = if (durationMs <= 0) 0 else minOf(durationMs, STORY_MUSIC_MAX_SECONDS * 1000L)

    /** Kam nejdál může úsek začít; 0 = skladba se vejde celá a nic se nevybírá. */
    val maxStartMs: Long get() = (durationMs - STORY_MUSIC_MAX_SECONDS * 1000L).coerceAtLeast(0)

    /** Skladba je delší než minuta — posílá se vyříznutý úsek, ne soubor. */
    val needsClip: Boolean get() = maxStartMs > 0

    fun withStart(startMs: Long): StoryMusicChoice = copy(startMs = startMs.coerceIn(0, maxStartMs))
}

/** Skladba je delší než minuta a platforma úsek vyříznout neumí (desktop). */
class StoryMusicTooLong : IllegalStateException("Skladba je na příběh moc dlouhá.")

/**
 * Hudba připravená pro TDLib: krátká skladba jde celá, z delší se vyřízne úsek od [StoryMusicChoice.startMs]
 * ([StoryVideo.clipAudio]). Kde to platforma neumí, vyhodí [StoryMusicTooLong].
 */
internal suspend fun StoryMusicChoice.prepare(storyVideo: StoryVideo): StoryMusicDraft {
    val path = when {
        !needsClip -> audio.path
        storyVideo.clipsAudio -> storyVideo.clipAudio(audio.path, startMs, segmentMs)
        else -> throw StoryMusicTooLong()
    }
    return StoryMusicDraft(
        path = path,
        // Bez názvu v souboru jméno souboru (bez přípony), jak ho ukazuje i editor: s prázdným
        // názvem server hudbu vede bezejmenně a štítek v příběhu říkal jen „Hudba" (ověřeno).
        title = audio.title?.takeIf { it.isNotBlank() }
            ?: audio.path.substringAfterLast('/').substringBeforeLast('.').takeIf { it.isNotBlank() },
        performer = audio.performer?.takeIf { it.isNotBlank() },
        durationSeconds = ceil(segmentMs / 1000.0).toInt(),
    )
}

/**
 * Blok „Hudba" v novém příběhu i při změně hudby zveřejněného: bez skladby řádek „Přidat
 * hudbu", se skladbou její název, náhled úseku, odebrání a u skladby delší než minuta posuvník,
 * odkud úsek začne.
 *
 * - **Náhled hraje VYBRANÝ úsek** (od [StoryMusicChoice.startMs], nejvýš minutu) — tak, jak ho
 *   uslyší diváci. Posun úseku náhled zastaví, ať nehraje něco jiného, než je vybrané.
 * - Skladbu vybírá systémový výběr zvukových souborů ([onPick]); co skladba není, odmítne volající.
 */
@Composable
internal fun StoryMusicEditor(
    choice: StoryMusicChoice?,
    enabled: Boolean,
    onPick: () -> Unit,
    onRemove: () -> Unit,
    onStartChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    TitledGroup(Res.string.story_music_title, modifier = modifier) {
        if (choice == null) {
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(painterResource(Res.drawable.music_note_24dp), contentDescription = null) },
                supportingContent = { Text(stringResource(Res.string.story_music_add_help)) },
                modifier = Modifier.clickable(enabled = enabled, onClick = onPick),
            ) { Text(stringResource(Res.string.story_music_add)) }
        } else {
            ChosenMusic(choice, enabled, onRemove, onStartChange)
        }
    }
}

@Composable
private fun ChosenMusic(
    choice: StoryMusicChoice,
    enabled: Boolean,
    onRemove: () -> Unit,
    onStartChange: (Long) -> Unit,
) {
    var previewing by remember(choice.audio.path) { mutableStateOf(false) }
    val title = choice.audio.title?.takeIf { it.isNotBlank() } ?: choice.audio.path.substringAfterLast('/')
    Column {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(painterResource(Res.drawable.music_note_24dp), contentDescription = null) },
            supportingContent = {
                val parts = listOfNotNull(
                    choice.audio.performer?.takeIf { it.isNotBlank() },
                    formatDuration((choice.segmentMs / 1000).toInt()).takeIf { choice.segmentMs > 0 },
                )
                if (parts.isNotEmpty()) Text(parts.joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            trailingContent = {
                Row {
                    IconButton(onClick = { previewing = !previewing }, enabled = enabled, shapes = IconButtonDefaults.shapes()) {
                        Icon(
                            painterResource(if (previewing) Res.drawable.pause_24dp else Res.drawable.play_arrow_24dp),
                            contentDescription = stringResource(Res.string.story_music_preview),
                        )
                    }
                    IconButton(onClick = onRemove, enabled = enabled, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(Res.drawable.close_24dp), contentDescription = stringResource(Res.string.story_music_remove))
                    }
                }
            },
        ) { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        if (choice.needsClip) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                Text(
                    stringResource(
                        Res.string.story_music_segment,
                        formatDuration((choice.startMs / 1000).toInt()),
                        formatDuration(((choice.startMs + choice.segmentMs) / 1000).toInt()),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Varianta se stavem, jako `SizeSlider`: `Slider(value)` je od material3 1.13
                // zastaralá a na emulátoru tah nebrala vůbec (onValueChange se nezavolal).
                val range = 0f..choice.maxStartMs.toFloat()
                val sliderState = remember(range) { SliderState(choice.startMs.toFloat(), 0, range) }
                sliderState.value = choice.startMs.toFloat()
                Slider(
                    state = sliderState,
                    onValueChange = { value ->
                        previewing = false
                        onStartChange(value.toLong())
                    },
                    enabled = enabled,
                )
            }
        }
    }
    if (previewing) MusicPreview(choice, onFinished = { previewing = false })
}

/** Přehraje vybraný úsek od začátku do konce (nejvýš minutu) a ozve se po něm. */
@Composable
private fun MusicPreview(choice: StoryMusicChoice, onFinished: () -> Unit) {
    val player = rememberVideoPlayer()
    LaunchedEffect(player, choice.audio.path, choice.startMs) {
        player.load(choice.audio.path)
        if (choice.startMs > 0) player.seekTo(choice.startMs)
        player.play()
        val end = choice.startMs + (choice.segmentMs.takeIf { it > 0 } ?: Long.MAX_VALUE)
        while (true) {
            withFrameMillis { }
            if (player.isFailed || player.isEnded || player.positionMs >= end) break
        }
        player.pause()
        onFinished()
    }
}

/**
 * Změna hudby zveřejněného příběhu (⋮ → Přidat / Změnit hudbu…): tentýž blok jako v novém
 * příběhu a Uložit. Uložení vyřízne úsek a pošle ho (`editStoryMusic`); příběh pod sheetem stojí.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StoryMusicSheet(
    edit: StoryMusicEdit,
    onPick: () -> Unit,
    onRemoveChoice: () -> Unit,
    onStartChange: (Long) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SheetTitle(stringResource(Res.string.story_music_sheet_title), modifier = Modifier.padding(horizontal = 8.dp))
            StoryMusicEditor(
                choice = edit.choice,
                enabled = !edit.saving,
                onPick = onPick,
                onRemove = onRemoveChoice,
                onStartChange = onStartChange,
            )
            MediumButton(onClick = onSave, enabled = edit.choice != null && !edit.saving, modifier = Modifier.fillMaxWidth()) {
                if (edit.saving) {
                    LoadingIndicator(Modifier.size(24.dp), color = LocalContentColor.current)
                } else {
                    Text(stringResource(Res.string.story_music_save))
                }
            }
        }
    }
}
