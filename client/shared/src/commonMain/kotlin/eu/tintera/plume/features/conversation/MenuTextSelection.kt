package eu.tintera.plume.features.conversation

import eu.tintera.plume.features.conversation.items.EmojiBursts
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import eu.tintera.plume.features.conversation.items.ConversationItemScope
import eu.tintera.plume.features.conversation.items.ItemMotion
import eu.tintera.plume.features.conversation.items.ItemPlayback
import eu.tintera.plume.features.conversation.items.ItemWidgets
import eu.tintera.plume.features.widget.WidgetHost
import eu.tintera.plume.features.conversation.items.MessageAction
import eu.tintera.plume.features.conversation.items.SoundingVideoNote

/** Obalí obsah `SelectionContainer`em, jen když se v něm má dát označovat. */
@Composable
internal fun MaybeSelectable(
    enabled: Boolean,
    state: SelectionState,
    colors: TextSelectionColors,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    if (enabled) {
        CompositionLocalProvider(LocalTextSelectionColors provides colors) {
            SelectionContainer(state = state, modifier = modifier, content = content)
        }
    } else {
        content()
    }
}

/** Scope kopie zprávy v nabídce: čte všechno jako seznam, ale akce nikam neposílá. */
internal class InertItemScope(scope: ConversationItemScope) : ConversationItemScope by scope {
    override fun onAction(messageId: Long, action: MessageAction) = Unit

    // Widget v kopii neběží (druhé spuštění kódu bota); místo něj karta.
    override val widgets: ItemWidgets = object : ItemWidgets by scope.widgets {
        override fun host(): WidgetHost? = null
    }

    // Kolečko se zvukem kreslí jen jedna plocha (bublina, nebo dock); kopie hraje potichu.
    override val playback: ItemPlayback = object : ItemPlayback by scope.playback {
        override fun videoNoteSounding(messageId: Long): Boolean = false

        override fun soundingVideoNote(messageId: Long): SoundingVideoNote? = null

        // Akce kopie nikam nevedou; tlačítko, které nic neudělá, by mátlo.
        override fun canFixTranscript(): Boolean = false
    }

    override val motion: ItemMotion = object : ItemMotion by scope.motion {
        // Hod v kopii neproběhne znovu, ukáže výsledek — házelo se v seznamu.
        override fun claimDiceThrow(key: Long, timestamp: Int): Boolean = false

        // Ťuknutí na emoji v kopii efekt neposílá (akce kopie nikam nevedou) a efekt vybuchne v seznamu.
        override fun emojiBursts(): EmojiBursts? = null
    }
}

/**
 * Úryvek k citaci z označeného textu kopie, nebo `null`, když citovat nejde.
 *
 * `SelectionContainer` vrací výběr po jednotlivých textech kopie — vedle textu zprávy je v ní
 * i jméno odesílatele, značka přeposlání nebo hlavička citace. **Citovat jde jen text zprávy**
 * (TDLib chce podřetězec citované zprávy), takže se bere nejdelší označený kus, který v textu
 * zprávy opravdu je. Okrajové mezery se ořežou (úryvek zůstane podřetězcem) a délka se stáhne
 * na [MAX_QUOTE_LENGTH] — i začátek výběru je platný úryvek.
 */
internal fun quoteSelection(selected: List<AnnotatedString>, messageText: String): String? =
    selected.asSequence()
        .map { it.text.trim() }
        .filter { it.isNotEmpty() && messageText.contains(it) }
        .maxByOrNull { it.length }
        ?.take(MAX_QUOTE_LENGTH)
        ?.trimEnd()
        ?.takeIf { it.isNotEmpty() }

/**
 * Nejdelší citace, kterou server bere (`message_reply_quote_length_max`, dnes 1024). Pevně,
 * ne dotazem: delší výběr se zkrátí na začátek, a kdyby server strop snížil, odpověď skončí
 * chybou od serveru, ne ztrátou zprávy.
 */
internal const val MAX_QUOTE_LENGTH = 1024
