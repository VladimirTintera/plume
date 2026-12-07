package eu.tintera.plume.features.share

import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.conversation_send
import eu.tintera.plume.resources.send_24dp
import eu.tintera.plume.resources.perm_media_24dp
import eu.tintera.plume.resources.share_to_add_media
import eu.tintera.plume.resources.share_to_caption
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Popisek a odeslání.
 *
 * Karta s polem a kulaté tlačítko vedle ní — tentýž tvar jako vstupní pole konverzace, aby
 * odeslání odsud vypadalo jako odeslání odtamtud. Pole je `BasicTextField` s dekorací ze stejného
 * důvodu: `TextField` má odsazení 16 dp napevno a v nižší kartě by text seděl mimo střed.
 */
@Composable
internal fun CaptionBar(
    caption: TextFieldState,
    enabled: Boolean,
    sending: Boolean,
    onSend: () -> Unit,
    /** Systémový výběr fotek; jen kde není galerie pod polem, jinak `null`. */
    onAddMedia: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(FIELD_CORNER),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                if (onAddMedia != null) {
                    // 4 dp = (56 − 48) / 2: ikona sedí na středu jednořádkového pole a u víc řádků
                    // zůstane u posledního, jako sponka ve vstupním poli konverzace.
                    IconButton(
                        onClick = onAddMedia,
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(
                            painterResource(Res.drawable.perm_media_24dp),
                            contentDescription = stringResource(Res.string.share_to_add_media),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4)
                BasicTextField(
                    state = caption,
                    textStyle = LocalTextStyle.current.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    lineLimits = lineLimits,
                    interactionSource = interaction,
                    keyboardOptions = KeyboardOptions(
                        // Popisek jsou věty, ne jedno slovo — klávesnice má nabídnout velké písmeno sama.
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Default,
                    ),
                    modifier = Modifier.weight(1f),
                    decorator = TextFieldDefaults.decorator(
                            state = caption,
                            enabled = true,
                            lineLimits = lineLimits,
                            outputTransformation = null,
                            interactionSource = interaction,
                            placeholder = { Text(stringResource(Res.string.share_to_caption)) },
                            colors = TextFieldDefaults.colors(
                                // Kontejner i podtržení nese karta kolem; pole samo nekreslí nic.
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                disabledContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                            container = {},
                        ),
                )
            }
        }

        FilledIconButton(
            onClick = onSend,
            enabled = enabled,
            // 56 dp je minimální výška jednořádkového pole, takže tlačítko sedí na jeho střed
            // a u víceřádkového popisku zůstane u posledního řádku — jako v konverzaci.
            modifier = Modifier.size(SEND_BUTTON),
            shape = CircleShape,
        ) {
            if (sending) {
                LoadingIndicator(
                    color = LocalContentColor.current,
                    modifier = Modifier.size(36.dp),
                )
            } else {
                Icon(
                    painterResource(Res.drawable.send_24dp),
                    contentDescription = stringResource(Res.string.conversation_send),
                )
            }
        }
    }
}

private val FIELD_CORNER = 28.dp
private val SEND_BUTTON = 56.dp
