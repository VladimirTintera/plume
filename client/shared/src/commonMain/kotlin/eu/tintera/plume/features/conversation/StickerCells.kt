package eu.tintera.plume.features.conversation

import eu.tintera.plume.ui.components.REDUCED_STICKER_FRAME_RATE
import androidx.compose.foundation.ExperimentalFoundationApi
import eu.tintera.plume.core.ui.contextClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.draw.drawBehind
import eu.tintera.plume.core.ui.animateMorph
import eu.tintera.plume.core.ui.ShapeMorphs
import eu.tintera.plume.core.ui.MorphShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.StickerItem
import eu.tintera.plume.core.ui.CustomEmojiImage
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.stickers_preview
import eu.tintera.plume.resources.conversation_send_when_online
import eu.tintera.plume.resources.conversation_send_schedule
import eu.tintera.plume.resources.conversation_send_silent
import eu.tintera.plume.resources.online_prediction_24dp
import eu.tintera.plume.resources.notifications_off_24dp
import eu.tintera.plume.resources.schedule_send_24dp
import eu.tintera.plume.core.ui.MenuAction
import eu.tintera.plume.core.ui.ExpressiveMenu
import org.jetbrains.compose.resources.stringResource

/**
 * Co buňky mřížky (a náhled podržené samolepky) potřebují od sheetu. Balík místo pěti parametrů,
 * které by se jinak táhly přes stránku záložky i výsledky hledání.
 */
internal data class StickerCells(
    /** Samolepka otevřená v náhledu; její buňka je podbarvená. */
    val activeStickerId: Long?,
    val favoriteFileIds: Set<Int>,
    val onPick: (StickerItem) -> Unit,
    /** Podržení: otevře náhled ([StickerPreviewHost]). */
    val onPreview: (StickerItem) -> Unit,
    val onToggleFavorite: (StickerItem) -> Unit,
    /**
     * Soubory nedávných samolepek: podržená samolepka mezi nimi nabídne „Odebrat z nedávných".
     * Prázdné tam, kde se nedávné neukazují (detail sady), a tlačítko tam pak není.
     */
    val recentFileIds: Set<Int> = emptySet(),
    val onRemoveRecent: (StickerItem) -> Unit = {},
    /** Volby odeslání v náhledu podržené samolepky; `null` = tlačítko není (sada, anketa). */
    val sendMenu: SendMenuOffer? = null,
    val onPickWith: (StickerItem, SendMenuChoice) -> Unit = { _, _ -> },
    /**
     * Hrají všechny samolepky mřížky, ne jen podržená. Jen tam, kde je mřížka na obrazovce
     * jediná (jedna sada, oblíbené, výsledky hledání) — vidět je jich nejvýš pár desítek
     * a `LazyVerticalGrid` skládá jen viditelné buňky.
     */
    val playing: Boolean = false,
    /** Přejíždění prstem mezi náhledy ([StickerPreviewSwipe]); `null` = jen podržení. */
    val previewSwipe: StickerPreviewSwipe? = null,
)

/**
 * Jedna samolepka v mřížce: ťuknutí pošle, podržení otevře velký náhled ([StickerPreviewDialog]).
 *
 * **Hvězdička oblíbených a volby odeslání** (bez zvuku, naplánovat, až bude online) jsou v náhledu,
 * ne v buňce: hvězdička u každé buňky by zaplevelila mřížku a ťuknutí vedle ní by samolepku
 * omylem poslalo. U textu jsou volby na podržení odesílacího tlačítka, jenže podržení samolepky
 * patří náhledu — druhé gesto nad ní by se s ním pralo.
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun StickerCell(sticker: StickerItem, cells: StickerCells, modifier: Modifier = Modifier) {
    val active = sticker.id == cells.activeStickerId
    val highlight = animateMorph(active, "sticker-highlight")
    val highlightColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Box(
        modifier
            .size(STICKER_CELL)
            /*
             * Podbarvení nese potvrzení podržení i u statické samolepky, která se rozhýbat nemá
             * jak. Rozvine se z malého kruhu do dvanáctistranné „sušenky" (`ShapeMorphs.Highlight`)
             * a zase se do něj stáhne — hravé „tuhle si prohlížíš", u samolepek hravost sedí.
             * Kreslí se až při kreslení, takže průběh nic nerekomponuje.
             */
            .drawBehind {
                val progress = highlight.coerceIn(0f, 1f)
                if (progress <= 0f) return@drawBehind
                val grow = HIGHLIGHT_START_SCALE + (1f - HIGHLIGHT_START_SCALE) * progress
                scale(grow) {
                    drawOutline(
                        MorphShape(ShapeMorphs.Highlight, progress, rotation = HIGHLIGHT_ROTATION)
                            .createOutline(size, layoutDirection, this),
                        highlightColor.copy(alpha = progress),
                    )
                }
            }
    ) {
        /*
         * Klikání (a s ním vlnka stisku) je ve vlastní vrstvě ořezané do téže sušenky, do jaké se
         * rozvine podbarvení. Dřív byl ořez zaoblený čtverec na celé buňce a pod sušenkou pak
         * vykukovala čtvercová vlnka. Samolepka sama ořezaná není — přišla by o rohy.
         */
        Box(
            Modifier
                .matchParentSize()
                .clip(STICKER_TOUCH_SHAPE)
                .stickerPreviewSwipe(
                    swipe = cells.previewSwipe,
                    sticker = sticker,
                    previewOpen = { cells.activeStickerId != null },
                    onPreview = cells.onPreview,
                )
                .contextClickable(
                    onClick = { cells.onPick(sticker) },
                    // Podržení samolepku neposílá — jen otevře náhled. Po puštění
                    // `combinedClickable` klik nevyvolá, takže nic neodejde omylem.
                    onLongClickLabel = stringResource(Res.string.stickers_preview),
                    onLongClick = { cells.onPreview(sticker) },
                ),
        )

        // Vlastní emoji (sada emoji otevřená z Nastavení) přes `CustomEmojiImage` — jednobarevné
        // obarví barvou textu; jako samolepka by bylo bílé na světlém pozadí.
        val customEmoji = sticker.customEmojiId
        if (customEmoji != null) {
            CustomEmojiImage(id = customEmoji, fallback = sticker.preview.emoji, modifier = Modifier.fillMaxSize().padding(14.dp))
        } else {
            StickerPreview(
                sticker.preview,
                playing = active || cells.playing,
                // Mřížka hraje desítky samolepek naráz.
                maxFrameRate = REDUCED_STICKER_FRAME_RATE,
                modifier = Modifier.fillMaxSize().padding(6.dp),
            )
        }
    }
}

/** Nabízí aspoň jednu volbu odeslání (bez efektu, ten u samolepky a GIFu není). */
internal fun SendMenuOffer.hasSendOptions(): Boolean = silent || schedule || whenOnline

/** Nabídka voleb odeslání pod tlačítkem, které ji otevřelo. Volba nabídku zavře. */
@Composable
internal fun SendOptionsMenu(
    offer: SendMenuOffer,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onChoice: (SendMenuChoice) -> Unit,
) {
    ExpressiveMenu(
        expanded = expanded,
        onDismiss = onDismiss,
        groups = listOf(
            listOfNotNull(
                MenuAction(stringResource(Res.string.conversation_send_silent), Res.drawable.notifications_off_24dp) {
                    onDismiss()
                    onChoice(SendMenuChoice.Silent)
                }.takeIf { offer.silent },
                MenuAction(stringResource(Res.string.conversation_send_schedule), Res.drawable.schedule_send_24dp) {
                    onDismiss()
                    onChoice(SendMenuChoice.Schedule)
                }.takeIf { offer.schedule },
                MenuAction(stringResource(Res.string.conversation_send_when_online), Res.drawable.online_prediction_24dp) {
                    onDismiss()
                    onChoice(SendMenuChoice.WhenOnline)
                }.takeIf { offer.whenOnline },
            ),
        ),
    )
}

/** Tvar vlnky stisku: sušenka, do které se podbarvení rozvine (plný průběh i s pootočením). */
private val STICKER_TOUCH_SHAPE = MorphShape(ShapeMorphs.Highlight, 1f, rotation = HIGHLIGHT_ROTATION)

/** Z jak malého kruhu se podbarvení podržené samolepky rozvine. */
private const val HIGHLIGHT_START_SCALE = 0.5f

/** Pootočení podbarvení při plném tvaru. */
private const val HIGHLIGHT_ROTATION = 45f

/**
 * Příchod, odchod a přeskupení samolepky v mřížce.
 *
 * Odebraná samolepka (typicky z oblíbených) plynule zmizí a ostatní se na její místo dosunou —
 * bez toho mřížka při každé změně seznamu skočila. Průhlednost jde přes effects spec (bez
 * přeběhu, ten by u alfy blikl), posun přes spatial (s jemným pružením jako zbytek aplikace).
 */
@Composable
internal fun LazyGridItemScope.animateStickerItem(): Modifier = Modifier.animateItem(
    fadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
    placementSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
    fadeOutSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
)
