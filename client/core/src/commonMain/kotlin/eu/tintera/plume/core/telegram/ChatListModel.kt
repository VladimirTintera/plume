package eu.tintera.plume.core.telegram

/**
 * Seznamy složek složené z [ChatStores] — krok „combine" seznamu chatů.
 *
 * **Skládá se jen to, co se od minula změnilo.** Dřív se po KAŽDÉM updatu (i „píše…" v jednom
 * chatu) kopírovala každá položka do každé složky a všechno se znovu řadilo. Teď [refresh]
 * složí znovu jen chaty, které si úložiště poznamenala ([ChatStores.takeDirty]), a složka se
 * přeřadí, jen když se v ní některý řádek opravdu změnil. Nezměněné řádky zůstávají TOUTÉŽ
 * instancí, takže porovnání seznamů (`StateFlow`, `LazyColumn`) se u nich zastaví na `===`.
 *
 * Nic tu nečeká na TDLib: náhledy, jména odesílatelů a obrázky jsou v úložištích hotové
 * (dočítají se při zápisu). Volat pod zámkem repository.
 */
internal class ChatListModel(private val stores: ChatStores) {

    /** Složené chaty bez pozice ve složce. */
    private val rows = HashMap<Long, ChatSummary>()

    /** Řádky každé složky, o kterou si někdo řekl; vznikají až při prvním [list]. */
    private val folders = HashMap<ChatFolder, FolderRows>()

    /** Zamčené chaty: ze složek se vynechají, mají vlastní seznam ([ChatFolder.Locked]). */
    private var hidden: Set<Long> = emptySet()

    /** Změnil se od posledního [takeChats] některý chat? */
    private var chatsChanged = false

    /** Promítne změny z úložišť do řádků a seznamů složek. */
    fun refresh(hidden: Set<Long>) {
        val dirty = stores.takeDirty()
        dirty.forEach { id -> if (rows.replace(id, stores.compose(id))) chatsChanged = true }
        if (hidden != this.hidden) {
            this.hidden = hidden
            // Zámek se mění zřídka; seznamy se prostě složí znovu.
            folders.clear()
        }
        folders.forEach { (folder, cached) -> cached.update(dirty) { id -> folderRow(id, folder) } }
    }

    /** Seřazený seznam složky po posledním [refresh]. */
    fun list(folder: ChatFolder): List<ChatSummary> {
        if (folder == ChatFolder.Locked) return lockedList(hidden, rows::get, stores.positions::get)
        return folders.getOrPut(folder) {
            FolderRows().also { cached -> cached.update(rows.keys) { id -> folderRow(id, folder) } }
        }.list
    }

    /** Složený chat (bez pozice) po posledním [refresh]. */
    fun row(chatId: Long): ChatSummary? = rows[chatId]

    /** Všechny chaty, když se od minula některý změnil; jinak `null` — není co vydávat. */
    fun takeChats(): Map<Long, ChatSummary>? {
        if (!chatsChanged) return null
        chatsChanged = false
        return rows.toMap()
    }

    fun clear() {
        rows.clear()
        folders.clear()
        chatsChanged = true
    }

    private fun folderRow(chatId: Long, folder: ChatFolder): ChatSummary? {
        if (chatId in hidden) return null
        return rows[chatId]?.inFolder(folder, stores.positions[chatId])
    }

    /** Řádky jedné složky a jejich seřazený seznam. */
    private class FolderRows {
        private val rows = HashMap<Long, ChatSummary>()
        var list: List<ChatSummary> = emptyList()
            private set

        fun update(ids: Collection<Long>, rowOf: (Long) -> ChatSummary?) {
            var changed = false
            val added = mutableListOf<ChatSummary>()
            ids.forEach { id ->
                val known = id in rows
                if (rows.replace(id, rowOf(id))) {
                    changed = true
                    if (!known) rows[id]?.let(added::add)
                }
            }
            // Řadí se z dosavadního pořadí, ne z `rows` (mapa pořadí nedrží): skoro seřazený
            // seznam projde stabilní řazení (TimSort) lineárně.
            if (changed) list = sortedRows(list.mapNotNull { rows[it.id] } + added)
        }
    }
}

/**
 * Zapíše [row] (`null` = odebrat); `true`, když se tím něco změnilo. Stejný řádek nechá původní
 * instanci, ať porovnání seznamu zůstane levné.
 */
private fun HashMap<Long, ChatSummary>.replace(id: Long, row: ChatSummary?): Boolean = when {
    row == null -> remove(id) != null
    row == get(id) -> false
    else -> {
        put(id, row)
        true
    }
}

/**
 * Chat jako řádek složky [folder], nebo `null`, když v ní není. [ChatSummary.order]
 * a [ChatSummary.isPinned] platí pro tu složku; sponzor patří pozici, ne chatu.
 */
internal fun ChatSummary.inFolder(folder: ChatFolder, positions: Map<ChatFolder, FolderPosition>?): ChatSummary? {
    val position = positions?.get(folder) ?: return null
    return copy(
        order = position.order,
        isPinned = position.isPinned,
        folder = folder,
        isArchived = ChatFolder.Archive in positions,
        sponsor = position.sponsor,
    )
}

/** Řádky složky v pořadí od TDLib: `order` sestupně (připnuté mají nejvyšší). */
internal fun sortedRows(rows: Collection<ChatSummary>): List<ChatSummary> = rows.sortedByDescending { it.order }

/**
 * Zamčené chaty pro [ChatFolder.Locked]: z hlavního seznamu podle jeho pořadí, pak z archivu.
 * Chat mimo obě složky (opuštěný, smazaný) se neukazuje.
 */
internal fun lockedList(
    hidden: Set<Long>,
    rowOf: (Long) -> ChatSummary?,
    positionsOf: (Long) -> Map<ChatFolder, FolderPosition>?,
): List<ChatSummary> = hidden.mapNotNull { id ->
    val chat = rowOf(id) ?: return@mapNotNull null
    val chatPositions = positionsOf(id).orEmpty()
    val position = chatPositions[ChatFolder.Main] ?: chatPositions[ChatFolder.Archive] ?: return@mapNotNull null
    chat.copy(
        order = position.order,
        isPinned = false,
        folder = ChatFolder.Locked,
        isArchived = ChatFolder.Archive in chatPositions,
        sponsor = null,
    )
}.sortedWith(compareBy<ChatSummary> { it.isArchived }.thenByDescending { it.order })
