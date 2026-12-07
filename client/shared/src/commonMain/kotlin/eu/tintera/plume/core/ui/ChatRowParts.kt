package eu.tintera.plume.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.telegram.Verification
import eu.tintera.plume.ui.components.avatarShape
import eu.tintera.plume.ui.components.chatTitle
import eu.tintera.plume.ui.components.isSavedMessages

/**
 * Avatar chatu v řádku (seznam chatů, výběr cíle, výsledky hledání): fotka, iniciály na barvě
 * z id, tvar podle druhu chatu (člověk kruh, skupina sušenka, kanál čtverec) a záložka Uložených
 * zpráv. Dřív si ho každý seznam skládal sám a výsledky hledání tvar ani barvu tajného chatu
 * nebraly všude stejně. [backdrop] je plocha pod avatarem (záložka Uložených zpráv se podle ní
 * barví, viz `Avatar`).
 */
@Composable
fun ChatRowAvatar(
    chat: ChatSummary,
    size: Dp,
    modifier: Modifier = Modifier,
    backdrop: Color = MaterialTheme.colorScheme.surface,
) {
    Avatar(
        chatId = chat.avatarColorId,
        title = chat.title,
        avatarFileId = chat.avatarFileId,
        size = size,
        isSavedMessages = isSavedMessages(chat.id),
        shape = chat.kind.avatarShape(),
        backdrop = backdrop,
        modifier = modifier,
    )
}

/**
 * Jméno chatu v řádku: zámek tajného chatu, obálka přímých zpráv kanálu, název (Uložené zprávy
 * pod svým jménem), štítek ověření či podvodu a emoji status. Totéž v seznamu chatů, ve výběru
 * cíle i ve výsledcích hledání — dřív si to každý skládal sám a hledání ani výběr štítek
 * podvodu neukazovaly, takže falešný kanál vypadal jako pravý právě tam, kde se vybírá.
 *
 * Řádek vyplní, kolik dostane ([modifier] s váhou); název má váhu BEZ vyplnění, takže se dlouhý
 * zkrátí a štítek za ním zůstane vidět. Akcent (zámek, ověření, emoji status) je ověřený proti
 * [background] (`accentOn`), na tónovaném vybraném řádku ustoupí popředí. [trailing] jde hned
 * za štítky (štítky chatu v seznamu).
 */
@Composable
fun ChatNameRow(
    chatId: Long,
    title: String,
    modifier: Modifier = Modifier,
    secret: Boolean = false,
    directMessages: Boolean = false,
    verification: Verification? = null,
    emojiStatus: Long? = null,
    background: Color = MaterialTheme.colorScheme.surface,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    fontWeight: FontWeight? = null,
    titleModifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier,
    ) {
        val accent = accentOn(background = background, accent = MaterialTheme.colorScheme.primary, fallback = LocalContentColor.current)
        if (secret) SecretChatLock(tint = accent)
        if (directMessages) DirectMessagesMark(tint = accent)
        Text(
            text = chatTitle(chatId, title),
            style = style,
            fontWeight = fontWeight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).then(titleModifier),
        )
        verification?.let { VerificationBadge(verification = it, accent = accent) }
        emojiStatus?.let { EmojiStatusBadge(it, accent = accent) }
        trailing()
    }
}

/** [ChatNameRow] podle chatu ze seznamu. */
@Composable
fun ChatNameRow(
    chat: ChatSummary,
    modifier: Modifier = Modifier,
    background: Color = MaterialTheme.colorScheme.surface,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    fontWeight: FontWeight? = null,
    titleModifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    ChatNameRow(
        chatId = chat.id,
        title = chat.title,
        modifier = modifier,
        secret = chat.isSecret,
        directMessages = chat.isDirectMessages,
        verification = chat.verification,
        emojiStatus = chat.emojiStatus,
        background = background,
        style = style,
        fontWeight = fontWeight,
        titleModifier = titleModifier,
        trailing = trailing,
    )
}

/**
 * Čas u řádku chatu nebo výsledku (`asRelativeTime`: dnes hodina, letos den, jinak datum).
 * Časy stojí pod sebou u pravého okraje, proto tabulkové číslice — drží je v zákrytu.
 */
@Composable
fun ChatTime(
    timestamp: Int,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Text(
        text = timestamp.asRelativeTime(),
        style = MaterialTheme.typography.labelMedium.tabularNumbers(),
        color = color,
        maxLines = 1,
        modifier = modifier,
    )
}
