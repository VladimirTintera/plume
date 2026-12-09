package eu.tintera.plume.features.chats

import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.accounts.isSharedHistoryChat
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.ui.model.ChatSearchState

/**
 * Hledání přes víc účtů (režim Všechny účty): výsledky hledání každého účtu ([sources], v pořadí
 * účtů) v jednom stavu, každý chat se slotem svého účtu ([ChatSummary.slot]). Návrhy pod
 * prázdným dotazem (lidé, historie, hashtagy, doporučené kanály) a reklamy jsou z hledání účtu
 * obrazovky ([screen]); patří jednomu účtu a míchat je nemá smysl.
 *
 * - **Vlastní chaty** účet po účtu; chat, který má víc účtů, je jednou jako ve společném seznamu
 *   (`mergeKey`: společná skupina nebo kanál, soukromý chat; ne obyčejná skupina ani chat
 *   s vlastním účtem). Stojí na místě prvního výskytu, otevře se účtem z [preferred] (kterým se do
 *   něj psalo naposledy), jinak tím prvním, a účty nese [ChatSearchState.resultAccounts].
 * - **Veřejné chaty** jen jednou: kanál najdou oba účty a otevřít ho jde kterýmkoli, bere se
 *   účet, který je v pořadí první.
 * - **Zprávy** podle data, nejnovější nahoře, napříč účty. Zpráva ve společné skupině nebo kanálu
 *   ([isSharedHistoryChat]) je jednou — najdou ji oba účty pod týmž id.
 * - **Uložené zprávy** ([savedMessages], id podle účtu) mezi vlastními chaty nejsou: TDLib je
 *   najde pod jménem účtu, takže by hledání „Jan" vrátilo Uložené zprávy každého Janova účtu.
 *   Řádek Uložených zpráv přidává hledání samo, jako u jednoho účtu. Vyřazuje je merge, ne
 *   obrazovka — ta zná jen id účtu obrazovky a pod ním je v ostatních účtech chat s ním.
 */
fun mergedSearchState(
    screen: ChatSearchState,
    sources: List<Pair<AccountSlot, ChatSearchState>>,
    savedMessages: Map<AccountSlot, Long> = emptyMap(),
    preferred: Map<Long, AccountSlot> = emptyMap(),
): ChatSearchState {
    val first = sources.firstOrNull()?.second ?: return screen
    val global = LinkedHashMap<Long, ChatSummary>()
    sources.forEach { (slot, state) -> state.global.forEach { chat -> global.getOrPut(chat.id) { chat.copy(slot = slot) } } }

    // Vlastní chaty: výskyty téhož chatu v různých účtech pod jedním klíčem, v pořadí účtů.
    val ownIds = savedMessages.values.toSet()
    val ownIdsKnown = sources.all { savedMessages[it.first] != null }
    val instances = LinkedHashMap<String, MutableList<ChatSummary>>()
    sources.forEach { (slot, state) ->
        state.results.filter { it.id != savedMessages[slot] }.forEach { chat ->
            val key = mergeKey(chat, savedMessages[slot], ownIds, ownIdsKnown) ?: "${slot.id}:${chat.id}"
            instances.getOrPut(key) { mutableListOf() } += chat.copy(slot = slot)
        }
    }
    val results = mutableListOf<ChatSummary>()
    val resultAccounts = mutableMapOf<Pair<AccountSlot, Long>, List<AccountSlot>>()
    instances.values.forEach { found ->
        val opener = found.firstOrNull { it.slot == preferred[it.id] } ?: found.first()
        results += opener
        val slot = opener.slot
        if (found.size > 1 && slot != null) {
            resultAccounts[slot to opener.id] = listOf(slot) + found.filter { it !== opener }.mapNotNull { it.slot }
        }
    }

    return screen.copy(
        query = first.query,
        filter = first.filter,
        results = results,
        resultAccounts = resultAccounts,
        searching = sources.any { it.second.searching },
        global = global.values.toList(),
        messages = sources
            .flatMap { (slot, state) -> state.messages.map { found -> found.copy(chat = found.chat.copy(slot = slot)) } }
            .sortedByDescending { it.date }
            // Táž zpráva ve společné skupině z obou účtů: stačí jednou (první účet v pořadí).
            .distinctBy { found ->
                if (isSharedHistoryChat(found.chat.id)) "${found.chat.id}:${found.messageId}" else "${found.chat.slot?.id}:${found.chat.id}:${found.messageId}"
            },
        // Další stránka je, má-li ji kterýkoli účet; dotažení jde všem a kdo nemá, nic neudělá.
        messagesNextOffset = sources.firstNotNullOfOrNull { it.second.messagesNextOffset },
        messagesLoading = sources.any { it.second.messagesLoading },
    )
}
