package eu.tintera.plume.features.chats

import eu.tintera.plume.core.ui.OverflowMenuButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.koin.compose.koinInject
import eu.tintera.plume.core.accounts.rememberShownAccount
import eu.tintera.plume.core.accounts.Accounts
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.accounts.AccountScope
import eu.tintera.plume.core.accounts.AccountBadge
import eu.tintera.plume.core.accounts.rememberBadgeAccounts
import eu.tintera.plume.core.accounts.AccountBadges
import eu.tintera.plume.resources.flag_24dp
import eu.tintera.plume.resources.sponsored_report
import eu.tintera.plume.resources.sponsored_menu
import eu.tintera.plume.core.telegram.SponsoredSearchChat
import org.jetbrains.compose.resources.DrawableResource
import eu.tintera.plume.resources.chats_search_remove_recent
import eu.tintera.plume.core.ui.MenuAction
import androidx.compose.material3.IconButtonDefaults
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.sender_you
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.Shape
import eu.tintera.plume.ui.components.avatarShape
import eu.tintera.plume.core.ui.highlightRanges
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.FoundMessage
import eu.tintera.plume.core.ui.appendWithCustomEmoji
import eu.tintera.plume.core.ui.customEmojiInlineContent
import eu.tintera.plume.core.ui.asRelativeTime
import eu.tintera.plume.core.ui.tabularNumbers
import androidx.compose.ui.draw.clip
import eu.tintera.plume.ui.components.chatTitle
import eu.tintera.plume.ui.components.isSavedMessages
import eu.tintera.plume.resources.chats_search_archived
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.core.ui.SecretChatLock
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.core.ui.label
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Výsledek nalezený lokálně, ne serverem — záložka nebo fotka podle popisu: název chatu, kdy
 * zpráva přišla (je-li známo) a úryvek se zvýrazněným dotazem. Ikona místo avataru říká,
 * odkud výsledek je; mezi zprávami od serveru by jinak splynul.
 */
@Composable
internal fun LocalResultRow(
    title: String,
    sender: String?,
    timestamp: Int?,
    text: String,
    icon: DrawableResource,
    query: String,
    highlight: SpanStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val senderColor = MaterialTheme.colorScheme.onSurface
    val annotated = remember(text, query, highlight, sender, senderColor) {
        val snippet = snippetAround(text.replace('\n', ' '), query)
        buildAnnotatedString {
            sender?.let {
                withStyle(SpanStyle(color = senderColor)) { append(it) }
                append(": ")
            }
            val start = length
            append(snippet)
            highlightRanges(snippet, query).forEach { addStyle(highlight, start + it.first, start + it.last + 1) }
        }
    }
    ListItem(
        supportingContent = { Text(annotated, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        leadingContent = {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            timestamp?.let {
                Text(
                    it.asRelativeTime(),
                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

/**
 * Nalezená zpráva: chat, kdy přišla a text se zvýrazněným dotazem. Dva řádky textu — nalezené
 * slovo bývá uprostřed a jeden řádek by ho často usekl.
 */
@Composable
internal fun MessageResultRow(
    found: FoundMessage,
    query: String,
    highlight: SpanStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Kdo zprávu napsal, jako v seznamu zpráv oficiálních klientů: ve skupině jméno, u vlastní
    // zprávy „Vy". Kanál ani soukromý chat jméno nepotřebují — odesílatele říká název chatu.
    val sender = found.senderName
        ?: stringResource(Res.string.sender_you).takeIf { found.isOutgoing && found.chat.kind != ChatKind.Channel }
    val senderColor = MaterialTheme.colorScheme.onSurface
    val foundText = found.text.resolve()
    val (text, customEmoji) = remember(foundText, found.entities, query, highlight, sender, senderColor) {
        // Zalomení by ve dvouřádkové ukázce plýtvalo místem; mezera je stejně dlouhá, takže
        // offsety vlastních emoji sedí dál.
        val snippet = snippetOf(foundText.replace('\n', ' '), query, found.entities)
        var emoji = emptySet<Long>()
        val annotated = buildAnnotatedString {
            sender?.let {
                withStyle(SpanStyle(color = senderColor)) { append(it) }
                append(": ")
            }
            val start = length
            emoji = appendWithCustomEmoji(snippet.text, snippet.entities)
            highlightRanges(snippet.text, query).forEach { addStyle(highlight, start + it.first, start + it.last + 1) }
        }
        annotated to emoji
    }
    ResultAccountScope(found.chat.slot) {
    ListItem(
        supportingContent = {
            Text(
                text,
                inlineContent = customEmojiInlineContent(customEmoji),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = {
            ResultAvatar(found.chat.slot) {
                Avatar(
                    chatId = found.chat.avatarColorId,
                    title = found.chat.title,
                    avatarFileId = found.chat.avatarFileId,
                    size = 40.dp,
                    isSavedMessages = isSavedMessages(found.chat.id),
                    shape = found.chat.kind.avatarShape(),
                )
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (found.chat.isSecret) SecretChatLock(modifier = Modifier.padding(end = 6.dp))
            Text(
                chatTitle(found.chat.id, found.chat.title),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                found.date.asRelativeTime(),
                style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
    }
}

@Composable
internal fun ChatResultRow(
    chatId: Long,
    title: String,
    avatarFileId: Int?,
    archived: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    avatarShape: Shape = CircleShape,
    avatarColorId: Long = chatId,
    /** Tajný chat — zámek před jménem, jinak by splynul s obyčejným chatem téhož člověka. */
    secret: Boolean = false,
    /** Řádek historie hledání: křížek ho z historie odebere. `null` = křížek není. */
    onRemove: (() -> Unit)? = null,
    /** Účet chatu při hledání přes víc účtů; `null` = účet obrazovky. */
    slot: AccountSlot? = null,
    /** Spojený výsledek (`ChatSearchState.resultAccounts`): všechny jeho účty, [slot] první. */
    accounts: List<AccountSlot>? = null,
) {
    ResultAccountScope(slot) {
    ListItem(
        // Archiv se v hlavním seznamu nevidí, takže nalezený archivovaný chat by jinak
        // vypadal, jako by se odněkud vynořil.
        supportingContent = if (archived) {
            { Text(stringResource(Res.string.chats_search_archived)) }
        } else {
            null
        },
        leadingContent = {
            ResultAvatar(slot, accounts) {
                Avatar(chatId = avatarColorId, title = title, avatarFileId = avatarFileId, size = 40.dp, isSavedMessages = isSavedMessages(chatId), shape = avatarShape)
            }
        },
        trailingContent = onRemove?.let { remove ->
            {
                IconButton(onClick = remove, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(Res.drawable.close_24dp), contentDescription = stringResource(Res.string.chats_search_remove_recent))
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (secret) SecretChatLock()
            // Až v kontejneru účtu výsledku: Uložené zprávy jiného účtu se poznají jen tady.
            Text(chatTitle(chatId, title), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    }
}

/**
 * Výsledek hledání účtu [slot] (hledání přes víc účtů) se skládá v kontejneru toho účtu: fotka
 * jde z jeho souborů a „Uložené zprávy" se poznají podle jeho id. `null` = účet obrazovky;
 * účet, který mezitím zmizel, výsledek neukáže.
 */
@Composable
private fun ResultAccountScope(slot: AccountSlot?, content: @Composable () -> Unit) {
    if (slot == null) return content()
    koinInject<Accounts>().find(slot)?.let { AccountScope(it, content) }
}

/**
 * Avatar výsledku s odznakem účtu, když je výsledek z hledání přes víc účtů; u spojeného výsledku
 * ([accounts]) odznaky všech jeho účtů přes sebe, jako ve společném seznamu.
 */
@Composable
private fun ResultAvatar(slot: AccountSlot?, accounts: List<AccountSlot>? = null, avatar: @Composable () -> Unit) {
    Box {
        avatar()
        when {
            slot == null -> Unit
            accounts != null && accounts.size > 1 -> AccountBadges(
                rememberBadgeAccounts(accounts),
                rim = MaterialTheme.colorScheme.surface,
                modifier = Modifier.align(Alignment.BottomStart),
                size = 14.dp,
            )
            else -> rememberShownAccount()?.let { account ->
                AccountBadge(account, rim = MaterialTheme.colorScheme.surface, modifier = Modifier.align(Alignment.BottomStart), size = 14.dp)
            }
        }
    }
}

/** Klíč výsledku s chatem: při hledání přes víc účtů i s účtem. */
internal fun resultKey(chat: ChatSummary): String = chat.slot?.let { "${it.id}-${chat.id}" } ?: chat.id.toString()

/** Co jde se sponzorovaným chatem ve výsledcích hledání (viz `ChatsViewModel`). */
class SponsoredActions(
    val onSeen: (uniqueId: Long) -> Unit,
    val onOpen: (uniqueId: Long) -> Unit,
    val onReport: (SponsoredSearchChat) -> Unit,
)

/*
 * Klíč řádku sponzorovaného chatu — podle něj se v seznamu pozná, který je vidět. Řetězec, ne
 * vlastní třída: klíč položky lazy seznamu si Android ukládá do `Bundle` a datová třída tam
 * aplikaci shodila hned při prvním výsledku s reklamou.
 */
private const val SPONSORED_KEY_PREFIX = "sponsored-"

internal fun sponsoredRowKey(uniqueId: Long): String = SPONSORED_KEY_PREFIX + uniqueId

internal fun sponsoredUniqueId(key: Any): Long? =
    (key as? String)?.takeIf { it.startsWith(SPONSORED_KEY_PREFIX) }?.removePrefix(SPONSORED_KEY_PREFIX)?.toLongOrNull()

/**
 * Sponzorovaný chat ve výsledcích hledání. Informace o sponzorovi a doplňující text od Telegramu
 * jsou pod jménem — TDLib je chce „ukázat spolu s chatem". ⋮ nabízí nahlášení; skrýt reklamu
 * klient nesmí (mezi důvody od serveru bývá skrytí reklam, které server podmíní Premium).
 */
@Composable
internal fun SponsoredResultRow(
    ad: SponsoredSearchChat,
    onClick: () -> Unit,
    onReport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val info = listOf(ad.sponsorInfo, ad.additionalInfo).filter { it.isNotBlank() }.joinToString("\n")
    ListItem(
        supportingContent = if (info.isNotEmpty()) {
            // Celé, neořezané: „Ad funded by" a „This ad may be based on" je povinná průhlednost
            // reklamy (EU), ne ozdoba — useknuté za třetím řádkem ztratilo právě důvod reklamy.
            { Text(info) }
        } else {
            null
        },
        leadingContent = {
            Avatar(
                chatId = ad.chat.avatarColorId,
                title = ad.chat.title,
                avatarFileId = ad.chat.avatarFileId,
                size = 40.dp,
                shape = ad.chat.kind.avatarShape(),
            )
        },
        trailingContent = { SponsoredResultMenu(onReport) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier.clickable(onClick = onClick),
    ) { Text(ad.chat.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
private fun SponsoredResultMenu(onReport: () -> Unit) {
    val label = stringResource(Res.string.sponsored_menu)
    OverflowMenuButton(
        groups = listOf(
            listOf(
                MenuAction(label = stringResource(Res.string.sponsored_report), icon = Res.drawable.flag_24dp) {
                    onReport()
                },
            ),
        ),
        contentDescription = label,
        withTooltip = true,
    )
}
