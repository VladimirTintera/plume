package eu.tintera.plume.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.conversation_forwarded
import eu.tintera.plume.resources.conversation_forwarded_from
import eu.tintera.plume.resources.conversation_via_bot
import eu.tintera.plume.ui.model.MessageOrigin
import org.jetbrains.compose.resources.stringResource

/**
 * Text značky původu: „Přeposláno od **Jana**", „přes **@gif**" — telefon, televize i hodinky.
 *
 * Jméno nese řez, ne barvu: barva zdroje by se musela kontrolovat proti každé ploše zvlášť.
 * Vkládá se až sem (zástupný znak v šabloně), aby šlo zvýraznit a pořadí slov zůstalo na překladu.
 * Ikonu a barvu dává platforma.
 */
@Composable
fun originText(origin: MessageOrigin): AnnotatedString = when (origin) {
    is MessageOrigin.Forwarded -> {
        val name = origin.origin.name
        val template = stringResource(Res.string.conversation_forwarded_from, NAME_SLOT)
        val fallback = stringResource(Res.string.conversation_forwarded)
        remember(name, template, fallback) { if (name == null) AnnotatedString(fallback) else withBoldName(template, name) }
    }
    is MessageOrigin.ViaBot -> {
        val template = stringResource(Res.string.conversation_via_bot, NAME_SLOT)
        remember(origin.username, template) { withBoldName(template, "@${origin.username}") }
    }
}

private fun withBoldName(template: String, name: String): AnnotatedString {
    val start = template.indexOf(NAME_SLOT)
    if (start < 0) return AnnotatedString(template)
    return buildAnnotatedString {
        append(template.substring(0, start))
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(name) }
        append(template.substring(start + NAME_SLOT.length))
    }
}

/** Zástupný řetězec za jméno v šabloně „Přeposláno od %1$s"; ve jménech se nevyskytne. */
private const val NAME_SLOT = "\u0001"
