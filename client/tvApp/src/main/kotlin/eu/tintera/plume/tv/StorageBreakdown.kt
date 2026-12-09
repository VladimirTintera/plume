package eu.tintera.plume.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Button
import androidx.tv.material3.ListItem
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.core.telegram.CategoryUsage
import eu.tintera.plume.core.telegram.ChatStorage
import eu.tintera.plume.core.telegram.DEFAULT_CLEAR_CATEGORIES
import eu.tintera.plume.core.telegram.OTHER_CHATS
import eu.tintera.plume.core.telegram.StorageCategory
import eu.tintera.plume.core.telegram.StorageUsage
import eu.tintera.plume.core.ui.fileSizeText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.common_cancel
import eu.tintera.plume.resources.database_24dp
import eu.tintera.plume.resources.folder_24dp
import eu.tintera.plume.resources.storage_chats
import eu.tintera.plume.resources.storage_clear_body
import eu.tintera.plume.resources.storage_clear_chat_title
import eu.tintera.plume.resources.storage_clear_confirm
import eu.tintera.plume.resources.storage_clear_title
import eu.tintera.plume.resources.storage_database
import eu.tintera.plume.resources.storage_other_chats
import eu.tintera.plume.resources.tv_storage_clear_category_title
import eu.tintera.plume.resources.tv_storage_database_summary
import eu.tintera.plume.ui.components.CategoryIcon
import eu.tintera.plume.ui.components.ChatAvatar
import eu.tintera.plume.ui.components.isSavedMessages
import eu.tintera.plume.ui.components.avatarShape
import eu.tintera.plume.ui.components.chatTitle
import eu.tintera.plume.ui.components.icon
import eu.tintera.plume.ui.components.label
import org.jetbrains.compose.resources.stringResource
import eu.tintera.plume.core.telegram.clearableBytes

/** Co se po potvrzení smaže; [bytes] je velikost, kterou ukáže tlačítko. */
@Immutable
sealed interface ClearTarget {
    val bytes: Long
    val categories: Set<StorageCategory>
    val chatId: Long? get() = null

    /** Všechna média (tlačítko v souhrnu): výběr jako na telefonu, bez samolepek a avatarů. */
    data class All(override val bytes: Long) : ClearTarget {
        override val categories get() = DEFAULT_CLEAR_CATEGORIES
    }

    /** Jeden druh všude — i samolepky a „Ostatní", kdo o ně výslovně stojí. */
    data class Category(val category: StorageCategory, override val bytes: Long) : ClearTarget {
        override val categories get() = setOf(category)
    }

    /** Média jednoho chatu. */
    data class Chat(override val chatId: Long, val title: String, override val bytes: Long, override val categories: Set<StorageCategory>) :
        ClearTarget
}

/**
 * Rozpis jako na telefonu: druhy souborů s podílem na celku, databáze zpráv a chaty od
 * největšího. **Každý řádek bere fokus**, i když nic nesmaže (databáze, „Ostatní chaty"):
 * na televizi se seznamem roluje jen fokusem, nezaostřitelný řádek by šipkami nešel odkrýt.
 */
@Composable
fun StorageBreakdown(
    usage: StorageUsage,
    databaseBytes: Long?,
    enabled: Boolean,
    onClear: (ClearTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(bottom = SAFE_VERTICAL),
    ) {
        items(usage.categories, key = { "category-${it.category}" }) { part ->
            CategoryRow(part, usage.filesBytes, onClick = { if (enabled) onClear(ClearTarget.Category(part.category, part.bytes)) })
        }
        databaseBytes?.let { bytes -> item(key = "database") { DatabaseRow(bytes) } }
        if (usage.chats.isNotEmpty()) {
            item(key = "chats-title") {
                Text(
                    stringResource(Res.string.storage_chats),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                )
            }
        }
        items(usage.chats, key = { "chat-${it.chatId}" }) { chat ->
            ChatStorageRow(chat, onClear = { target -> if (enabled) onClear(target) })
        }
    }
}

@Composable
private fun CategoryRow(part: CategoryUsage, total: Long, onClick: () -> Unit) {
    ListItem(
        selected = false,
        onClick = onClick,
        leadingContent = { CategoryIcon(part.category.icon) },
        headlineContent = { Text(stringResource(part.category.label)) },
        supportingContent = { ShareBar(if (total > 0) part.bytes.toFloat() / total else 0f) },
        trailingContent = { SizeText(part.bytes) },
    )
}

/** Databáze se mazáním mezipaměti nezmenší (jen odhlášením, které televize nemá); řádek to říká. */
@Composable
private fun DatabaseRow(bytes: Long) {
    ListItem(
        selected = false,
        onClick = {},
        leadingContent = { CategoryIcon(Res.drawable.database_24dp) },
        headlineContent = { Text(stringResource(Res.string.storage_database)) },
        supportingContent = { Text(stringResource(Res.string.tv_storage_database_summary)) },
        trailingContent = { SizeText(bytes) },
    )
}

@Composable
private fun ChatStorageRow(chat: ChatStorage, onClear: (ClearTarget) -> Unit) {
    val others = chat.chatId == OTHER_CHATS
    val title = if (others) stringResource(Res.string.storage_other_chats) else chatTitle(chat.chatId, chat.title)
    // „Ostatní" smazat nejde: optimizeStorage s chatem 0 maže soubory MIMO chaty (nastaveni.md).
    val bytes = chat.categories.clearableBytes()
    ListItem(
        selected = false,
        onClick = {
            if (!others && bytes > 0) onClear(ClearTarget.Chat(chat.chatId, title, bytes, chat.categories.map { it.category }.toSet() intersect DEFAULT_CLEAR_CATEGORIES))
        },
        leadingContent = {
            if (others) {
                CategoryIcon(Res.drawable.folder_24dp)
            } else {
                ChatAvatar(
                    chatId = chat.chatId,
                    title = title,
                    photoFileId = chat.avatarFileId,
                    size = 40.dp,
                    shape = chat.kind.avatarShape(),
                    savedMessages = isSavedMessages(chat.chatId),
                )
            }
        },
        headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        // Co v chatu zabírá nejvíc — rozhoduje, jestli ho má smysl čistit.
        supportingContent = {
            Text(
                chat.categories.take(2).map { stringResource(it.category.label) }.joinToString(", "),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = { SizeText(chat.bytes) },
    )
}

@Composable
private fun SizeText(bytes: Long) {
    Text(fileSizeText(bytes), style = MaterialTheme.typography.labelLarge.tabular())
}

/**
 * Podíl na celku jako pruh (telefon má M3 `LinearProgressIndicator`, tv-material pruh nemá).
 * Barvu bere z obsahu řádku, takže sedí i na světlé ploše zaostřeného řádku.
 */
@Composable
private fun ShareBar(fraction: Float) {
    val color = LocalContentColor.current
    Box(
        Modifier.fillMaxWidth().padding(top = 6.dp).height(4.dp).clip(CircleShape).background(color.copy(alpha = TRACK_ALPHA)),
    ) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(4.dp).clip(CircleShape).background(color))
    }
}

private const val TRACK_ALPHA = 0.25f

/** Potvrzení mazání: co zmizí, že se to stáhne znovu, a velikost v tlačítku. */
@Composable
fun ClearStorageDialog(target: ClearTarget, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = WideDialog) {
        DialogPanel {
            val title = when (target) {
                is ClearTarget.All -> stringResource(Res.string.storage_clear_title)
                is ClearTarget.Category -> stringResource(Res.string.tv_storage_clear_category_title, stringResource(target.category.label))
                is ClearTarget.Chat -> stringResource(Res.string.storage_clear_chat_title, target.title)
            }
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            Text(stringResource(Res.string.storage_clear_body), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(20.dp))
            val cancel = remember { FocusRequester() }
            // Fokus napřed na Zrušit: OK, které dialog otevřelo, nemá rovnou mazat.
            LaunchedEffect(Unit) { runCatching { cancel.requestFocus() } }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onDismiss, modifier = Modifier.focusRequester(cancel)) { Text(stringResource(Res.string.common_cancel)) }
                Button(onClick = onConfirm) { Text(stringResource(Res.string.storage_clear_confirm, fileSizeText(target.bytes))) }
            }
        }
    }
}
