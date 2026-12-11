package eu.tintera.plume.features.media

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.ActionButtonGroup
import eu.tintera.plume.core.ui.GroupAction
import eu.tintera.plume.core.ui.MorphShape
import eu.tintera.plume.core.ui.ShapeMorphs
import eu.tintera.plume.core.ui.animateMorph
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.media_next_video
import eu.tintera.plume.resources.media_pause
import eu.tintera.plume.resources.media_play
import eu.tintera.plume.resources.media_previous_video
import eu.tintera.plume.resources.media_replay
import eu.tintera.plume.resources.pause_24dp
import eu.tintera.plume.resources.play_arrow_24dp
import eu.tintera.plume.resources.replay_24dp
import eu.tintera.plume.resources.skip_next_24dp
import eu.tintera.plume.resources.skip_previous_24dp
import eu.tintera.plume.ui.model.adjacentVideoIndex
import eu.tintera.plume.ui.model.restartsInsteadOfPrevious
import eu.tintera.plume.ui.model.showsUncovered
import eu.tintera.plume.video.UpNextCountdown
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Předchozí a Další video u tlačítka Přehrát/Pozastavit. Drží je prohlížeč, ne stránka: ví,
 * která videa v chatu jsou kolem ([videoSkip]), a skok je posun pageru.
 */
@Immutable
internal class VideoSkip(
    /** Předchozí video; `null` = před tímhle žádné není, Předchozí pak jen vrátí na začátek. */
    val onPrevious: (() -> Unit)?,
    /** Další video; `null` = za tímhle žádné není, tlačítko zešedne. */
    val onNext: (() -> Unit)?,
    /**
     * Další video, které se po dohrání pustí samo (po odpočtu, [rememberVideoUpNext]); `null` = není
     * kam. Jen video bez zakrytí: spoiler a citlivé by se tak ukázalo bez odkrytí.
     */
    val onAutoNext: (() -> Unit)? = null,
) {
    /**
     * Předchozí: v prvních třech vteřinách přehrávání skočí na předchozí video, potom vrátí
     * hrající na začátek ([onRestart], pravidlo [restartsInsteadOfPrevious]) — jako televize
     * a hudba. Totéž pro tlačítko i klávesu, ať se nerozejdou.
     */
    fun previous(positionMs: Long, onRestart: () -> Unit) {
        if (restartsInsteadOfPrevious(positionMs, hasPrevious = onPrevious != null)) onRestart() else onPrevious?.invoke()
    }

    /** Další ([next]) nebo [previous] — povel z klávesnice ([VideoCommand.Skip]). */
    fun go(next: Boolean, positionMs: Long, onRestart: () -> Unit) {
        if (next) onNext?.invoke() else previous(positionMs, onRestart)
    }
}

/**
 * Skok na sousední video stránky [messageId] v [items] (fotky mezi videi se přeskočí, pravidlo
 * [adjacentVideoIndex] z ui-model). `null`, když v načtených stránkách jiné video není — tlačítka
 * by jen překážela. Cíl se hledá až při ťuknutí v aktuálním seznamu: prohlížeč mezitím mohl
 * dotáhnout starší stránky a indexy by se posunuly. Samočinné puštění po dohrání vede jen na
 * video, které nic nezakrývá (spoiler a citlivé až po odkrytí, [revealed] jsou odkryté zprávy).
 */
internal fun videoSkip(
    items: List<ViewerItem>,
    messageId: Long,
    latest: () -> List<ViewerItem>,
    revealed: Set<Long>,
    jump: (Int) -> Unit,
): VideoSkip? {
    val isVideo = { item: ViewerItem -> item.media is MessageMedia.Video }
    val playsAlone = { item: ViewerItem -> isVideo(item) && (item.media.showsUncovered || item.messageId in revealed) }
    val page = items.indexOfFirst { it.messageId == messageId }
    if (page < 0) return null
    val hasPrevious = adjacentVideoIndex(items, page, -1, isVideo) != null
    val hasNext = adjacentVideoIndex(items, page, 1, isVideo) != null
    if (!hasPrevious && !hasNext) return null
    val hasAutoNext = adjacentVideoIndex(items, page, 1, playsAlone) != null
    fun go(step: Int, target: (ViewerItem) -> Boolean) {
        val list = latest()
        val from = list.indexOfFirst { it.messageId == messageId }
        if (from >= 0) adjacentVideoIndex(list, from, step, target)?.let(jump)
    }
    return VideoSkip(
        onPrevious = { go(-1, isVideo) }.takeIf { hasPrevious },
        onNext = { go(1, isVideo) }.takeIf { hasNext },
        onAutoNext = { go(1, playsAlone) }.takeIf { hasAutoNext },
    )
}

/**
 * Ovládání uprostřed videa na celé obrazovce: Přehrát/Pozastavit a kolem něj Předchozí a Další
 * video ([skip]) jako M3 Expressive skupina tlačítek — stisknuté se roztáhne a sousedé uhnou,
 * Předchozí a Další se při stisku z kruhu zaoblí do čtverce (`IconButtonDefaults.shapes`).
 * Přehrát nese stav tvarem jako u hlasovky: pozastaveno / dohráno sušenka, hraje kruh.
 *
 * Po dohrání běží odpočet do dalšího videa ([upNext], drží ho stránka): tady prstenec kolem
 * Další, pilulku „Další video za 5 s · Zrušit" kreslí stránka. Další pustí video hned.
 *
 * Předchozí v prvních třech vteřinách přehrávání skočí na předchozí video, potom vrátí hrající
 * na začátek ([VideoSkip.previous]).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun VideoCenterControls(
    playing: Boolean,
    ended: Boolean,
    onTogglePlay: () -> Unit,
    skip: VideoSkip?,
    upNext: UpNextCountdown<*>?,
    positionMs: () -> Long,
    onRestart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = IconButtonDefaults.filledIconButtonColors(
        containerColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f),
        contentColor = Color.White,
        disabledContainerColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.3f),
        disabledContentColor = Color.White.copy(alpha = 0.38f),
    )
    val playLabel = stringResource(
        when {
            ended -> Res.string.media_replay
            playing -> Res.string.media_pause
            else -> Res.string.media_play
        },
    )
    if (skip == null) {
        VideoPlayButton(playing, ended, playLabel, onTogglePlay, colors, modifier)
        return
    }
    val previous = { skip.previous(positionMs(), onRestart) }
    VideoButtonGroup(playing, ended, playLabel, onTogglePlay, previous, skip, upNext, colors, modifier)
}

@Composable
private fun VideoButtonGroup(
    playing: Boolean,
    ended: Boolean,
    playLabel: String,
    onTogglePlay: () -> Unit,
    previous: () -> Unit,
    skip: VideoSkip,
    upNext: UpNextCountdown<*>?,
    colors: IconButtonColors,
    modifier: Modifier,
) {
    val previousLabel = stringResource(Res.string.media_previous_video)
    val nextLabel = stringResource(Res.string.media_next_video)
    // Odpočet se čte až při kreslení prstence: jeho tiknutí skupinu tlačítek nepřeskládá.
    val ring = upNext?.state?.collectAsState()
    ActionButtonGroup(
        actions = listOf(
            GroupAction(label = previousLabel, onClick = previous) { buttonModifier, source ->
                VideoSkipButton(Res.drawable.skip_previous_24dp, previousLabel, previous, true, colors, source, buttonModifier)
            },
            GroupAction(label = playLabel, onClick = onTogglePlay) { buttonModifier, source ->
                VideoPlayButton(playing, ended, playLabel, onTogglePlay, colors, buttonModifier, source)
            },
            GroupAction(label = nextLabel, onClick = { skip.onNext?.invoke() }, enabled = skip.onNext != null) { buttonModifier, source ->
                VideoSkipButton(Res.drawable.skip_next_24dp, nextLabel, { skip.onNext?.invoke() }, skip.onNext != null, colors, source, buttonModifier.upNextRing(ring))
            },
        ),
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VideoPlayButton(
    playing: Boolean,
    ended: Boolean,
    label: String,
    onClick: () -> Unit,
    colors: IconButtonColors,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource? = null,
) {
    // Jako u hlasovky: pozastaveno / dohráno = sušenka, hraje = kruh.
    val rest = animateMorph(!playing, "video-button-shape")
    FilledIconButton(
        onClick = onClick,
        colors = colors,
        shape = MorphShape(ShapeMorphs.Rest, rest, rotation = ShapeMorphs.REST_ROTATION),
        interactionSource = interactionSource,
        modifier = modifier.size(IconButtonDefaults.largeContainerSize()),
    ) {
        Icon(
            painterResource(
                when {
                    ended -> Res.drawable.replay_24dp
                    playing -> Res.drawable.pause_24dp
                    else -> Res.drawable.play_arrow_24dp
                },
            ),
            contentDescription = label,
            modifier = Modifier.size(IconButtonDefaults.largeIconSize),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VideoSkipButton(
    icon: DrawableResource,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean,
    colors: IconButtonColors,
    interactionSource: MutableInteractionSource,
    modifier: Modifier,
) {
    FilledIconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        modifier = modifier.size(IconButtonDefaults.mediumContainerSize()),
        enabled = enabled,
        colors = colors,
        interactionSource = interactionSource,
    ) {
        Icon(painterResource(icon), contentDescription = label, modifier = Modifier.size(IconButtonDefaults.mediumIconSize))
    }
}
