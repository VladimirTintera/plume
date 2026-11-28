package eu.tintera.plume.core.ui

import androidx.compose.foundation.background
import eu.tintera.plume.ui.components.isSavedMessages
import eu.tintera.plume.ui.components.LocalSavedMessagesChatId
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.tintera.plume.ui.components.AvatarFill
import eu.tintera.plume.ui.components.ChatAvatar

/**
 * Avatar chatu na telefonu, desktopu a iOS — sdílený [ChatAvatar] z `:client:ui-components`
 * (fotka, iniciály na barvě z id chatu, záložka Uložených zpráv, tvar podle druhu chatu; táž
 * komponenta je na televizi a hodinkách) a k tomu jediná věc, kterou zná jen telefon: barva
 * záložky podle plochy pod avatarem ([backdrop]).
 */
@Composable
fun Avatar(
    chatId: Long,
    title: String,
    avatarFileId: Int?,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    /**
     * Uložené zprávy: záložka místo fotky a jména vlastního účtu, jako ve všech klientech.
     * Výslovně od volajícího — viz [LocalSavedMessagesChatId].
     */
    isSavedMessages: Boolean = false,
    /**
     * Tvar podle druhu chatu (`avatarShape` z `:client:ui-components`). Výchozí kruh je člověk —
     * i odesílatel ve skupině, reakce a zhlédnutí, kde jde vždycky o člověka.
     */
    shape: Shape = CircleShape,
    /**
     * Plocha, na které avatar leží. Potřebuje ji jen záložka Uložených zpráv: ta je v `primary`
     * a na tónované kartě (`primaryContainer` ve výběrech) s ní v paletě se zvýšeným kontrastem
     * splývá — viz [accentOn].
     */
    backdrop: Color = MaterialTheme.colorScheme.surface,
) {
    ChatAvatar(
        chatId = chatId,
        title = title,
        photoFileId = avatarFileId,
        size = size,
        modifier = modifier,
        shape = shape,
        savedMessages = isSavedMessages,
        savedMessagesFill = if (isSavedMessages) savedMessagesFill(backdrop) else null,
    )
}

/**
 * Záložka Uložených zpráv v `primary`, kde je na ploše čitelná, jinak v barvě popředí plochy.
 *
 * `contentColorFor` zná jen role ze schématu; u vlastní barvy (tmavé pozadí prohlížeče nebo
 * potvrzení sdílení) vrátí `Unspecified` — a záložka se pak nakreslila černá na černé. Kde roli
 * nezná, rozhodne barva popředí, kterou plocha sama nastavila.
 */
@Composable
private fun savedMessagesFill(backdrop: Color): AvatarFill {
    val colors = MaterialTheme.colorScheme
    val onBackdrop = colors.contentColorFor(backdrop).takeOrElse { LocalContentColor.current }
    val fill = accentOn(backdrop, colors.primary, onBackdrop)
    return AvatarFill(container = fill, content = if (fill == colors.primary) colors.onPrimary else backdrop)
}

/**
 * Tečka „je online" v pravém dolním rohu avataru — v seznamu chatů i v hlavičce konverzace.
 * Obroučka má barvu plochy, na které avatar leží ([rim]): bez ní tečka na tmavé fotce splyne
 * a je z ní jen skvrna. Na avataru, ne vedle jména: dostupnost se přečte spolu s tím, kdo to je.
 *
 * S [chatId] tečka letí spolu s avatarem mezi seznamem a hlavičkou konverzace
 * ([chatOnlineDotKey]); nad avatarem v překryvu, jinak by ji přikryl.
 */
@Composable
fun OnlineDot(rim: Color, modifier: Modifier = Modifier, size: Dp = 14.dp, chatId: Long? = null) {
    Box(
        modifier
            .then(chatId?.let { Modifier.sharedNavElement(chatOnlineDotKey(it), zIndexInOverlay = 1f) } ?: Modifier)
            .size(size)
            .background(rim, CircleShape)
            .padding(2.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape),
    )
}
