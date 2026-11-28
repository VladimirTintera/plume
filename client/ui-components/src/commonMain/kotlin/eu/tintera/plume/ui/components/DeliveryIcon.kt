package eu.tintera.plume.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.check_24dp
import eu.tintera.plume.resources.done_all_24dp
import eu.tintera.plume.resources.error_24dp
import eu.tintera.plume.resources.schedule_24dp
import eu.tintera.plume.ui.model.Delivery
import eu.tintera.plume.ui.model.label
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Ikona stavu doručení — hodiny, fajfka, dvojitá fajfka, vykřičník — na telefonu i hodinkách.
 * Stavy rozlišuje TVAR, ne barva: akcent na tónované bublině kontrast nezaručuje (CLAUDE.md).
 * Jen selhání, které uživatel musí zaregistrovat, má vlastní [failedTint].
 *
 * [described] `false`: bez popisu pro čtečku obrazovky, když stav říká už řádek nebo bublina
 * (telefon, `MessageA11y`) a odznak by ho zopakoval.
 */
@Composable
fun DeliveryIcon(
    delivery: Delivery,
    tint: Color,
    modifier: Modifier = Modifier,
    failedTint: Color = tint,
    size: Dp = DELIVERY_ICON_SIZE,
    described: Boolean = true,
) {
    val icon = when (delivery) {
        Delivery.Sending -> Res.drawable.schedule_24dp
        Delivery.Sent -> Res.drawable.check_24dp
        Delivery.Read -> Res.drawable.done_all_24dp
        Delivery.Failed -> Res.drawable.error_24dp
    }
    val description = stringResource(delivery.label)
    Image(
        painter = painterResource(icon),
        contentDescription = null,
        colorFilter = ColorFilter.tint(if (delivery == Delivery.Failed) failedTint else tint),
        modifier = modifier
            .size(size)
            .then(if (described) Modifier.semantics { contentDescription = description } else Modifier),
    )
}

/** Velikost ikony u času nebo pod bublinou — o kus menší než písmo času. */
val DELIVERY_ICON_SIZE: Dp = 14.dp
