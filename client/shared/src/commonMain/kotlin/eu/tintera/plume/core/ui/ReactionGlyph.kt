package eu.tintera.plume.core.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import eu.tintera.plume.core.telegram.customEmojiIdOf

/**
 * Reakce jako znak: obyčejné emoji jako text, vlastní (klíč s id) jako obrázek velikosti [size].
 * Písmo emoji je mimo typografickou škálu schválně: u emoji je nosná celá kresba, ne výška
 * písmen, takže by v roli působilo menší; 0,85 × [size] ho srovná s obrázkem vlastního emoji.
 * [description] jen tam, kde reakce sama ovládá (zrušit reakci u příběhu); jinde ji nese řádek.
 */
@Composable
fun ReactionGlyph(reaction: String, size: Dp, modifier: Modifier = Modifier, description: String? = null) {
    val semantics = if (description != null) modifier.semantics { contentDescription = description } else modifier
    val customId = customEmojiIdOf(reaction)
    if (customId != null) {
        CustomEmojiIcon(customEmojiId = customId, size = size, modifier = semantics)
    } else {
        Text(reaction, fontSize = (size.value * EMOJI_TEXT_SCALE).sp, modifier = semantics)
    }
}

private const val EMOJI_TEXT_SCALE = 0.85f
