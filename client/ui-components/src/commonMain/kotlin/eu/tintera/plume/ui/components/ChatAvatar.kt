package eu.tintera.plume.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.bookmark_filled_24dp
import eu.tintera.plume.ui.model.AvatarTone
import eu.tintera.plume.ui.model.avatarInitials
import eu.tintera.plume.ui.model.avatarTone
import eu.tintera.plume.ui.tokens.LocalPlumeColors
import eu.tintera.plume.ui.tokens.PlumeColors
import eu.tintera.plume.ui.tokens.plumeDisplayFamily
import org.jetbrains.compose.resources.painterResource

/** Barva plochy avataru a toho, co na ní leží (iniciály, záložka). */
@Immutable
data class AvatarFill(val container: Color, val content: Color)

/**
 * Avatar chatu — stejný na telefonu, desktopu, iOS, televizi i hodinkách.
 *
 * - **Fotka**, jakmile je stažená ([LocalFileImageLoader]); do té doby, a u chatu bez fotky,
 *   **iniciály** ([avatarInitials]) na barvě odvozené z id chatu ([avatarTone]) — stabilní
 *   mezi spuštěními i zařízeními, chaty se poznávají „podle barvy". Fotka se do iniciál prolne.
 * - **Uložené zprávy** ([savedMessages]) mají záložku místo fotky a jména vlastního účtu, jako
 *   ve všech klientech, na `primary` ([savedMessagesFill] ji smí přebarvit, kde by s plochou
 *   pod avatarem splynula — telefon na tónované kartě).
 * - **Tvar** podle druhu chatu ([avatarShape]); výchozí kruh je člověk — i odesílatel ve
 *   skupině, reakce a zhlédnutí, kde jde vždycky o člověka.
 *
 * Iniciály jsou značka, ne text ke čtení: nese je výrazné písmo nadpisů (Bricolage) a velikost
 * se škáluje s avatarem, takže táž komponenta sedí v seznamu, v hlavičce i na hodinkách.
 * Avatar je dekorace — jméno čte čtečka obrazovky z řádku vedle.
 */
@Composable
fun ChatAvatar(
    chatId: Long,
    title: String,
    photoFileId: Int?,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    savedMessages: Boolean = false,
    savedMessagesFill: AvatarFill? = null,
) {
    val colors = LocalPlumeColors.current
    if (savedMessages) {
        val fill = savedMessagesFill ?: AvatarFill(colors.primary, colors.onPrimary)
        Box(modifier.size(size).clip(shape).background(fill.container), contentAlignment = Alignment.Center) {
            Image(
                painterResource(Res.drawable.bookmark_filled_24dp),
                contentDescription = null,
                colorFilter = ColorFilter.tint(fill.content),
                modifier = Modifier.size(size * SAVED_ICON_FRACTION),
            )
        }
        return
    }

    val fill = colors.fillFor(avatarTone(chatId))
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val photo = photoFileId?.let { LocalFileImageLoader.current.rememberPainter(it, sizePx) }
    // Fotka z paměti dorazí o snímek či dva po složení avataru (Coil ji dá až po zapamatování
    // painteru); bez prolnutí, jinak se po návratu na obrazovku fotky prolínaly z iniciál znovu.
    val justComposed = rememberJustComposed()
    Box(modifier.size(size).clip(shape).background(fill.container), contentAlignment = Alignment.Center) {
        Crossfade(
            targetState = photo,
            animationSpec = if (justComposed.value) snap() else tween(),
            label = "avatar-photo",
        ) { painter ->
            if (painter != null) {
                Image(painter, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    BasicText(
                        text = avatarInitials(title),
                        style = TextStyle(
                            color = fill.content,
                            fontFamily = plumeDisplayFamily(),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (size.value * INITIALS_FRACTION).sp,
                            letterSpacing = 0.sp,
                            textAlign = TextAlign.Center,
                            // Výška řádku ze škály by byla vyšší než malý avatar; přirozená výška
                            // písma se škáluje s velikostí.
                            lineHeight = TextUnit.Unspecified,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Plocha a popředí avataru bez fotky pro [tone]; dvojice zůstávají spárované. */
fun PlumeColors.fillFor(tone: AvatarTone): AvatarFill = when (tone) {
    AvatarTone.Primary -> AvatarFill(primaryContainer, onPrimaryContainer)
    AvatarTone.Secondary -> AvatarFill(secondaryContainer, onSecondaryContainer)
    AvatarTone.Tertiary -> AvatarFill(tertiaryContainer, onTertiaryContainer)
    AvatarTone.Error -> AvatarFill(errorContainer, onErrorContainer)
}

/** Iniciály ke straně avataru (jako dřív telefon). */
private const val INITIALS_FRACTION = 0.38f

/** Záložka Uložených zpráv ke straně avataru. */
private const val SAVED_ICON_FRACTION = 0.5f

/**
 * `true` v prvních [JUST_COMPOSED_FRAMES] snímcích po vstupu do kompozice. Co dorazí v nich,
 * je z paměti, ne ze sítě nebo disku — tam se nic neprolíná.
 */
@Composable
private fun rememberJustComposed(): State<Boolean> {
    val fresh = remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        repeat(JUST_COMPOSED_FRAMES) { withFrameNanos { } }
        fresh.value = false
    }
    return fresh
}

private const val JUST_COMPOSED_FRAMES = 3
