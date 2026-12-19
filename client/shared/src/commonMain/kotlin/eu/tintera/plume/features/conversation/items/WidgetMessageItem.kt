package eu.tintera.plume.features.conversation.items

import eu.tintera.plume.ui.components.SectionedCard
import eu.tintera.plume.ui.model.messageCardParts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ChatWidget
import eu.tintera.plume.core.ui.accentOn
import eu.tintera.plume.core.ui.longPress
import eu.tintera.plume.core.ui.messageTextStyle
import eu.tintera.plume.core.webview.widgetWebViewAvailable
import eu.tintera.plume.features.widget.WidgetColors
import eu.tintera.plume.features.widget.WidgetFrame
import eu.tintera.plume.features.widget.WidgetPlaceholder
import eu.tintera.plume.features.widget.widgetTheme
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.content_widget
import org.jetbrains.compose.resources.stringResource

/**
 * HTML widget od bota (Bot API 10.4): karta v barvě bubliny, nahoře hlavička (citace,
 * přeposlání, jméno), popisek nad widgetem nebo pod ním podle `captionAbove`, a widget přes
 * celou šířku karty — vlastní odsazení si dává sám (`--tg-text-padding`).
 *
 * - **Šířka**: 0 = celá šířka zprávy, jinak šířka od bota, nejméně 200 bodů (Bot API) a nejvýš
 *   strop zprávy. Výška viz [WidgetFrame].
 * - **Kde widget neběží** (desktop bez WebView, kopie v nabídce), je místo něj karta stejné
 *   výšky ([WidgetPlaceholder]); smysl nese popisek, jak Bot API po botech chce.
 * - **Podržení widgetu otevře nabídku nad zprávou** — hlásí ho WebView, protože dotyky na
 *   widgetu Compose nevidí.
 */
@Immutable
internal data class WidgetMessageItem(
    override val frame: MessageFrameData,
    val widget: ChatWidget,
    val quoted: ChatMessage?,
    /** Koho citace uvede v soukromém chatu, kde TDLib jméno odesílatele nevyplňuje. */
    val partnerName: String?,
) : MessageItem {

    @Composable
    override fun MessageBodyScope.Body() {
        val hasHeader = messageCardParts(message, quoted = quoted != null).hasHeader
        val hasCaption = message.text.isNotBlank()
        Column(horizontalAlignment = if (message.isOutgoing) Alignment.End else Alignment.Start) {
            // Bez hlavičky stojí jméno nad kartou, odsazené i do strany (viz MediaMessageItem).
            if (!hasHeader) SenderName(Modifier.padding(horizontal = MESSAGE_PADDING_H).padding(bottom = 2.dp))
            CardContent(
                hasHeader,
                hasCaption,
                Modifier.then(if (widget.width > 0) Modifier.width(maxOf(widget.width, MIN_WIDGET_WIDTH).dp) else Modifier.fillMaxWidth()),
            )
        }
    }

    /** Díly karty ([SectionedCard]): citace, hlavička, popisek nad widgetem nebo pod ním a widget. */
    @Composable
    private fun MessageBodyScope.CardContent(hasHeader: Boolean, hasCaption: Boolean, modifier: Modifier) {
        val inset = insetColor
        SectionedCard(shape = shape, color = bubbleColor, modifier = modifier) {
            if (hasHeader) {
                quoted?.let { quote -> section(inset) { QuotePart(quote, partnerName) } }
                section { CardHeader(withName = true) }
            }
            if (hasCaption && widget.captionAbove) section { Caption(last = false) }
            section {
                // Karta místo widgetu (nabídka, desktop) kreslí ikonu a text barvou popředí bubliny.
                OnBubble {
                    Column {
                        WidgetArea()
                        // Čipy reakcí leží přes spodní hranu zprávy; tlačítko dole ve widgetu by překryly.
                        if (!hasCaption || widget.captionAbove) {
                            Spacer(Modifier.height((contentBottom - MESSAGE_PADDING_V).coerceAtLeast(0.dp)))
                        }
                    }
                }
            }
            if (hasCaption && !widget.captionAbove) section { Caption(last = true) }
        }
    }

    @Composable
    private fun MessageBodyScope.Caption(last: Boolean) {
        OnBubble {
            Column(
                Modifier.fillMaxWidth().padding(
                    start = MESSAGE_PADDING_H,
                    end = MESSAGE_PADDING_H,
                    top = MESSAGE_PADDING_V,
                    bottom = if (last) contentBottom else MESSAGE_PADDING_V,
                ),
            ) {
                MessageText(linkColor = accent)
                if (message.isEdited && last) EditedLabel(color = onBubbleColor, modifier = Modifier.align(Alignment.End))
            }
        }
    }

    @Composable
    private fun MessageBodyScope.WidgetArea() {
        val host = items.widgets.host()
        val label = stringResource(Res.string.content_widget)
        val area = Modifier.fillMaxWidth().semantics { contentDescription = label }
        val chatId = items.widgets.chatId
        if (host == null || !widgetWebViewAvailable) {
            WidgetPlaceholder(widget, chatId, message.id, explain = host != null, modifier = area)
            return
        }
        val colors = MaterialTheme.colorScheme
        val dark = colors.surface.luminance() < DARK_LUMINANCE
        val fontSize = messageTextStyle().fontSize.value
        val error = accentOn(background = bubbleColor, accent = colors.error, fallback = onBubbleColor)
        val theme = remember(bubbleColor, onBubbleColor, accent, error, dark, fontSize) {
            widgetTheme(WidgetColors(bubbleColor, onBubbleColor, accent, error), dark, fontSize)
        }
        val haptics = LocalHapticFeedback.current
        WidgetFrame(
            widget = widget,
            chatId = chatId,
            messageId = message.id,
            isForward = message.forwardOrigin != null,
            host = host,
            theme = theme,
            onLongPress = {
                haptics.longPress()
                requestMenu()
            },
            modifier = area,
        )
    }
}

/** Bot API: widget je široký nejméně 200 bodů. */
private const val MIN_WIDGET_WIDTH = 200

private const val DARK_LUMINANCE = 0.5f
