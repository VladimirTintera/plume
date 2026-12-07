package eu.tintera.plume.features.conversation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import eu.tintera.plume.features.conversation.items.QuotedMessage
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.conversation_cancel_reply
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Citace nad vstupním polem: horní pruh karty, barevně oddělený — stejně jako na kartě zprávy,
 * ne subkartička v kartě.
 *
 * **Vyjíždí a zasouvá se se svým místem**, jako náhled odkazu pod ním. Dřív naskočil (a po ✕
 * zmizel) v jednom snímku a seznam nad polem v dalším snímku poskočil o jeho výšku (nahrávka
 * emulátoru).
 *
 * **Při odeslání odpovědi s letem pruh podrží místo, prázdné** ([MessageFlight.quote]): citaci
 * v tu chvíli kreslí start letu u pole (`SendFlightPlate`) a kreslí se ještě na místě, uvnitř
 * karty pole, která ořezává — bez podrženého místa by se citace startu na snímek uřízla a v dalším
 * (už v překryvu letu) naskočila nad kartou. Zasune se, až start odletí. Pruh je přitom pořád
 * tatáž citace, takže místo má přesně jeho výšku.
 */
@Composable
internal fun ColumnScope.ComposerReplyBar(reply: ReplyControls?, flight: MessageFlight?) {
    val holdingForFlight = reply == null && flight?.quote != null && flight.sourceVisible
    // Při zasouvání je odpověď už `null`; dobíhá se s poslední.
    var shown by remember { mutableStateOf(reply) }
    // Prázdný zůstává pruh i při zasouvání po odletu startu — jinak by se citace na konci
    // podrženého místa znovu ukázala a teprve pak zmizela.
    var heldForFlight by remember { mutableStateOf(false) }
    if (reply != null) {
        shown = reply
        heldForFlight = false
    } else if (holdingForFlight) {
        heldForFlight = true
    }
    AnimatedVisibility(
        visible = reply != null || holdingForFlight,
        enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) + expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
        exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) + shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
    ) {
        val target = shown ?: return@AnimatedVisibility
        ComposerHeader(Modifier.graphicsLayer { alpha = if (heldForFlight) 0f else 1f }) {
            QuotedMessage(
                message = target.message,
                partnerName = target.partnerName,
                accent = composerHeaderAccent(),
                contained = false,
                quoteText = target.quote,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = target.onCancel, shapes = IconButtonDefaults.shapes()) {
                Icon(
                    painterResource(Res.drawable.close_24dp),
                    contentDescription = stringResource(Res.string.conversation_cancel_reply),
                )
            }
        }
    }
}
