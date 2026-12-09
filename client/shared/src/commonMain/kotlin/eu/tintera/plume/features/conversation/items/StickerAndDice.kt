package eu.tintera.plume.features.conversation.items

import eu.tintera.plume.features.conversation.aspectRatio
import androidx.compose.material3.ShapeDefaults
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.telegram.tonAmount
import eu.tintera.plume.resources.dice_stake_lost
import eu.tintera.plume.resources.dice_stake_rolling
import eu.tintera.plume.resources.dice_stake_won
import eu.tintera.plume.resources.ton_amount
import androidx.compose.foundation.background
import eu.tintera.plume.core.ui.LocalStickerSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.AnimatedSticker
import eu.tintera.plume.core.ui.RemoteImage
import eu.tintera.plume.core.ui.label
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.media_sticker
import org.jetbrains.compose.resources.stringResource
import eu.tintera.plume.core.ui.VideoSticker
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import eu.tintera.plume.core.ui.rememberFileState
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.ui.components.DiceLayers

/**
 * Samolepka.
 *
 * Kreslí se **bez pozadí i bez zaoblení** — samolepka má vlastní tvar s průhledností a rámeček
 * kolem ní by z ní udělal obrázek. Když se nedá vykreslit ani ona, ani její náhled, zbývá emoji,
 * které k ní Telegram vede; velké, ať je poznat, že to je celý obsah zprávy, a ne popisek.
 *
 * Animovaná `.tgs` hraje přes [AnimatedSticker], videosamolepka `.webm` přes [VideoSticker];
 * do té doby (i když se načíst nepodaří, a `.webm` na iOS vždycky) ukazují statický náhled.
 */
@Composable
internal fun StickerImage(
    sticker: MessageMedia.Sticker,
    modifier: Modifier = Modifier,
    messageId: Long = 0L,
    onRequestMenu: (() -> Unit)? = null,
) {
    val description = sticker.emoji.ifBlank { stringResource(Res.string.media_sticker) }
    val staticFileId = sticker.fileId ?: sticker.thumbnailFileId

    if (staticFileId == null && sticker.animationFileId == null && sticker.videoFileId == null) {
        Text(text = description, style = MaterialTheme.typography.displayMedium)
        return
    }

    // Poměr stran z metadat zprávy, ne z načteného souboru — jinak by seznam poskočil,
    // až se obrázek dotáhne. Nulové rozměry samolepka mít nemá, ale dělit se jimi nedá,
    // takže z ní v tom případě je čtverec.
    val ratio = aspectRatio(sticker.width, sticker.height)

    val longerSide = LocalStickerSize.current.dp
    val width = if (ratio >= 1f) longerSide else longerSide * ratio
    val height = if (ratio >= 1f) longerSide / ratio else longerSide
    val size = modifier.size(width = width, height = height)

    val still: @Composable () -> Unit = {
        if (staticFileId != null) {
            RemoteImage(
                fileId = staticFileId,
                contentDescription = description,
                contentScale = ContentScale.Fit,
                // Samolepka je průhledná; podložka pod ní by z ní udělala obrázek v rámečku.
                background = Color.Transparent,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // Animace bez náhledu: než se načte, drží místo aspoň emoji.
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(text = description, style = MaterialTheme.typography.displayMedium)
            }
        }
    }

    val animation = sticker.animationFileId
    val video = sticker.videoFileId
    // Citlivá samolepka: rozostřená se štítkem, první ťuknutí ji odkryje, další otevře sadu.
    SensitiveBox(
        messageId = messageId,
        hidden = sticker.isSensitive,
        onLongClick = onRequestMenu,
        coveredShape = RoundedCornerShape(STICKER_COVER_CORNER),
    ) { blur ->
        if (animation != null) {
            AnimatedSticker(
                fileId = animation,
                contentDescription = description,
                modifier = size.then(blur),
                placeholder = still,
            )
        } else if (video != null) {
            VideoSticker(
                fileId = video,
                contentDescription = description,
                modifier = size.then(blur),
                placeholder = still,
            )
        } else {
            Box(size.then(blur)) { still() }
        }
    }
}

/**
 * Hod kostkou, šipkami, míčem nebo automatem: vrstvy a jejich přehrání jsou sdílené
 * ([DiceLayers] z `:client:ui-components`, bere ho i televize), telefon přidává konfety po
 * výhře vlastního hodu.
 */
@Composable
internal fun DiceImage(dice: MessageMedia.Dice, throwNow: Boolean, celebrate: Boolean, seed: Long) {
    var celebrating by remember { mutableStateOf(false) }
    Box(Modifier.size(DICE_SIZE).semantics { contentDescription = dice.label }) {
        DiceLayers(
            dice = dice,
            throwNow = throwNow,
            layerPath = { fileId -> (rememberFileState(fileId) as? FileState.Ready)?.path },
            modifier = Modifier.fillMaxSize(),
            celebrate = celebrate,
            onWin = { celebrating = true },
            placeholder = { Text(text = dice.emoji, style = MaterialTheme.typography.displayLarge) },
        )
        // Konfety přesahují zprávu; kreslí je vrstva nad konverzací, ze středu kostky.
        if (celebrating) {
            PlayEffect {
                DiceConfetti(seed = seed, onFinished = { celebrating = false })
            }
        }
    }
}

/**
 * Vklad a výhra kostky se sázkou pod hodem: „Vsazeno 1,5 TON", po dopadu s výhrou, nebo „bez
 * výhry". Hod se kreslí bez bubliny jako samolepka, takže sázka dostane vlastní tónovanou
 * pilulku — holý text by na tapetě konverzace nebyl čitelný. Hodnota hodu je nakreslená
 * v animaci, sem nepatří.
 */
@Composable
internal fun DiceStakeLabel(stake: MessageMedia.DiceStake) {
    val amount = tonAmount(stake.stake)
    val text = when (val prize = stake.prize) {
        null -> UiText(Res.string.dice_stake_rolling, UiText(Res.string.ton_amount, amount))
        0L -> UiText(Res.string.dice_stake_lost, UiText(Res.string.ton_amount, amount))
        else -> UiText(Res.string.dice_stake_won, UiText(Res.string.ton_amount, amount), UiText(Res.string.ton_amount, tonAmount(prize)))
    }
    Surface(shape = ShapeDefaults.Large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Text(
            text = text.resolve(),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/** Hod je samolepka od Telegramu a kreslí se stejně velký jako ona. */
private val DICE_SIZE = 160.dp

/** Zaoblení rozostřené citlivé samolepky — viz `SensitiveBox.coveredShape`. */
private val STICKER_COVER_CORNER = 24.dp
