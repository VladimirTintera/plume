package eu.tintera.plume.tv

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.ui.components.REDUCED_STICKER_FRAME_RATE
import eu.tintera.plume.ui.components.TgsSticker
import kotlinx.coroutines.flow.first
import org.koin.compose.koinInject
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import eu.tintera.plume.ui.components.DiceLayers
import eu.tintera.plume.ui.model.DiceThrows
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

/*
 * Animované samolepky a emoji na televizi (viz „Animované samolepky" v docs/poznatky/android-tv.md).
 *
 * `.tgs` kreslí sdílený `TgsSticker` z `:client:ui-components`, tentýž přehrávač jako na telefonu
 * (kreslení mimo hlavní vlákno, další snímek až po vykreslení předchozího). Hraje JEN zaostřená
 * zpráva ([playing]); ostatní stojí na snímku, na kterém skončily (napoprvé na prvním) a nestojí
 * nic. Kanál plný samolepek by na slabém procesoru televize drhnul a na velké obrazovce, kam se
 * kouká z gauče, by deset smyček naráz jen rozptylovalo. Snímková frekvence je 30, ne 60
 * ([TV_STICKER_FRAME_RATE]): z gauče rozdíl vidět není a levné boxy mají procesor telefonu
 * z doby před pěti lety.
 */

/** Snímková frekvence animací na televizi. */
private const val TV_STICKER_FRAME_RATE = REDUCED_STICKER_FRAME_RATE

/**
 * Samolepka: `.tgs` jako animace, WebP rovnou obrázkem, videosamolepka (WebM) zatím náhledem.
 * Dokud se animace nenačte, kreslí se náhled (odpovídá prvnímu snímku) a do jeho stažení emoji.
 */
@Composable
internal fun TvSticker(sticker: MessageMedia.Sticker, size: Dp, playing: Boolean, modifier: Modifier = Modifier) {
    val still: @Composable () -> Unit = { StickerStill(sticker.fileId ?: sticker.thumbnailFileId, sticker.emoji, size) }
    val animation = sticker.animationFileId
    if (animation != null) {
        TgsSticker(
            path = rememberFilePath(animation),
            contentDescription = sticker.emoji,
            isPlaying = playing,
            maxFrameRate = TV_STICKER_FRAME_RATE,
            modifier = modifier.size(size),
            placeholder = still,
        )
    } else {
        Box(modifier.size(size)) { still() }
    }
}

/**
 * Animované emoji (zpráva z jediného emoji, ke kterému Telegram poslal animaci `.tgs`). Než se
 * animace načte, drží místo tentýž znak velkým písmem, jako na telefonu.
 */
@Composable
internal fun TvAnimatedEmoji(emoji: MessageMedia.AnimatedEmoji, size: Dp, playing: Boolean, modifier: Modifier = Modifier) {
    TgsSticker(
        path = rememberFilePath(emoji.animationFileId),
        contentDescription = emoji.emoji,
        isPlaying = playing,
        maxFrameRate = TV_STICKER_FRAME_RATE,
        modifier = modifier.size(size),
        placeholder = { StickerStill(null, emoji.emoji, size) },
    )
}

/**
 * Hod kostkou, šipkami, míčem nebo automatem jako animace — sdílené [DiceLayers], tytéž vrstvy
 * a přehrání jako na telefonu. Čerstvý hod ([throwNow]) se přehraje jednou, hod z historie
 * ukáže rovnou výsledek; hraje i mimo fokus (je krátký a jednorázový, výsledek se má ukázat).
 * Konfety po výhře televize nemá.
 */
@Composable
internal fun TvDice(dice: MessageMedia.Dice, size: Dp, throwNow: Boolean, modifier: Modifier = Modifier) {
    DiceLayers(
        dice = dice,
        throwNow = throwNow,
        layerPath = { fileId -> rememberFilePath(fileId) },
        modifier = modifier.size(size).semantics { contentDescription = dice.label },
        maxFrameRate = TV_STICKER_FRAME_RATE,
        placeholder = {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(dice.emoji, style = MaterialTheme.typography.displayMedium)
            }
        },
    )
}

/**
 * Hody kostkou otevřené konverzace ([DiceThrows] z `ui-model`, jako telefon); `null` mimo ni
 * (komentáře kanálu) = hod se ukáže rovnou výsledkem.
 */
internal val LocalDiceThrows = staticCompositionLocalOf<DiceThrows?> { null }

/** Hody kostkou konverzace [chatId] od chvíle, kdy se otevřela. */
@Composable
internal fun rememberDiceThrows(chatId: Long): DiceThrows =
    remember(chatId) { DiceThrows(openedAt = System.currentTimeMillis() / 1000) }

/** Statická podoba samolepky: obrázek [fileId] zmenšený na [size], bez něj (nebo do stažení) [emoji]. */
@Composable
private fun StickerStill(fileId: Int?, emoji: String, size: Dp) {
    val px = with(LocalDensity.current) { size.roundToPx() }
    val image = rememberImage(fileId, px)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (image != null) {
            Image(image, contentDescription = emoji, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        } else {
            Text(emoji, style = MaterialTheme.typography.displayMedium)
        }
    }
}

/**
 * Cesta ke staženému souboru [fileId] (stažení spustí sama), `null`, dokud není. `key` kolem
 * `produceState`: s klíči v `produceState` by po změně souboru zůstala cesta toho předchozího
 * (viz „past `produceState` bez vynulování" v poznatcích).
 */
@Composable
private fun rememberFilePath(fileId: Int): String? {
    val files = koinInject<FileRepository>()
    return key(files, fileId) {
        produceState<String?>(initialValue = null) {
            value = (files.file(fileId).first { it is FileState.Ready } as FileState.Ready).path
        }.value
    }
}
