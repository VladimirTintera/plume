package eu.tintera.plume.core.ui

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.chats_search_section_chats
import eu.tintera.plume.resources.new_chat_contacts
import eu.tintera.plume.resources.new_chat_empty
import eu.tintera.plume.resources.person_24dp
import eu.tintera.plume.resources.search_off_24dp
import org.jetbrains.compose.resources.stringResource

/**
 * Koho nabídnout ve výběru lidí ([ChatPicker]: přidání členů, blokování): kontakty, které
 * projdou [offered] a sedí na [query] (lokálně, bez ohledu na diakritiku), a při hledání
 * i ostatní nalezené chaty, které [offered] projdou a mezi kontakty nejsou.
 */
internal fun peopleCandidates(
    query: String,
    contacts: List<ChatSummary>,
    searchResults: List<ChatSummary>,
    offered: (ChatSummary) -> Boolean,
): Pair<List<ChatSummary>, List<ChatSummary>> {
    val needle = foldDiacritics(query.trim())
    val shownContacts = contacts
        .filter(offered)
        .filter { needle.isEmpty() || foldDiacritics(it.title).contains(needle, ignoreCase = true) }
    if (needle.isEmpty()) return shownContacts to emptyList()
    val contactIds = contacts.mapTo(HashSet()) { it.id }
    val others = searchResults.filter { offered(it) && it.id !in contactIds }.distinctBy { it.id }
    return shownContacts to others
}

/** Oddíl „Kontakty" ve výběru lidí (nová konverzace, přidání členů, blokování). */
@Composable
internal fun contactsSection(contacts: List<ChatSummary>): PickerSection =
    PickerSection(key = "contacts", chats = contacts, title = stringResource(Res.string.new_chat_contacts))

/** Oddíl „Chaty" s nalezenými chaty, které nejsou mezi kontakty. */
@Composable
internal fun foundChatsSection(chats: List<ChatSummary>, key: String = "others"): PickerSection =
    PickerSection(key = key, chats = chats, title = stringResource(Res.string.chats_search_section_chats))

/**
 * Prázdný výběr lidí: bez dotazu „nemáš kontakty" ([text] je rada, jak někoho najít), s dotazem
 * jen „nic nenalezeno" — dvě různé situace a rada dává smysl jen u té první.
 */
@Composable
internal fun peoplePickerEmpty(query: String, text: String? = null): PickerEmpty {
    val blank = query.isBlank()
    return PickerEmpty(
        icon = if (blank) Res.drawable.person_24dp else Res.drawable.search_off_24dp,
        title = if (blank) stringResource(Res.string.new_chat_empty) else null,
        text = text.takeIf { blank },
    )
}
