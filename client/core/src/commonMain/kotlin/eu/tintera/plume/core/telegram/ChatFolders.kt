package eu.tintera.plume.core.telegram

import eu.tintera.plume.core.ui.UiText

sealed interface ChatListState {

    data object Loading : ChatListState

    data class Ready(
        val chats: List<ChatSummary>,
        /** `false`, když TDLib ohlásil, že další chaty už nejsou. */
        val canLoadMore: Boolean,
    ) : ChatListState

    data class Failed(val message: UiText) : ChatListState
}

/**
 * Seznam chatů: hlavní, archiv, nebo složka Telegramu ([Custom], `ChatListFolder`).
 *
 * Hlavní seznam a archiv se vylučují — archivace chat přesune, nezkopíruje. Složka Telegramu je
 * jen výběr: tentýž chat v ní je VEDLE hlavního seznamu (nebo archivu), s vlastní pozicí
 * a vlastním připnutím.
 */
sealed interface ChatFolder {
    data object Main : ChatFolder

    data object Archive : ChatFolder

    /** Složka Telegramu s [id] z [ChatFolderTab.id]. */
    data class Custom(val id: Int) : ChatFolder

    /**
     * Chaty zamčené v tomhle zařízení (`LockedChats`). Ze všech ostatních seznamů zmizely
     * a jsou jen tady, seřazené podle hlavního seznamu (archivované za ním).
     */
    data object Locked : ChatFolder
}

/**
 * Složka Telegramu, jak ji kreslí řádek nad seznamem chatů (`ChatFolderInfo`).
 *
 * Název může nést vlastní emoji ([titleEntities]); co do složky patří, se tu neřeší — to ví
 * TDLib a do seznamu složky to posílá pozicemi.
 */
data class ChatFolderTab(
    val id: Int,
    val title: String,
    val titleEntities: List<MessageEntity> = emptyList(),
    /** Jméno ikony od TDLib (zvolené, jinak výchozí podle obsahu složky). */
    val iconName: String? = null,
    /** Složka má (nebo měla) odkaz ke sdílení — pak nenese druhy chatů ani vynechané. */
    val isShareable: Boolean = false,
    /**
     * Uživatel má na složku vlastní odkazy, tedy ji sdílí sám. Sdílená složka BEZ nich je přidaná
     * z cizího odkazu — a jen u takové mají smysl nové chaty od autora.
     */
    val hasMyInviteLinks: Boolean = false,
)

/**
 * Složky účtu v pořadí, které si uživatel nastavil (`UpdateChatFolders`).
 *
 * [mainPosition] je místo „Všech chatů" mezi nimi — s Premium jde hlavní seznam zařadit jinam
 * než na začátek, a řádek složek to má respektovat stejně jako oficiální klienti.
 */
data class ChatFolders(
    val folders: List<ChatFolderTab> = emptyList(),
    val mainPosition: Int = 0,
)

/**
 * Nepřečtené chaty v archivu (nebo ve složce, viz [ChatRepository.folderUnread]). [unmutedChats]
 * je podmnožina [chats] — archiv je místo, kam se ztlumené chaty ukládají, takže „je tam něco
 * nepřečteného" a „je tam něco, co si žádá pozornost" jsou dvě různé věci.
 */
data class ArchiveUnread(val chats: Int = 0, val unmutedChats: Int = 0)

/**
 * Nastavení archivu (`ArchiveChatListSettings`).
 *
 * Zapisuje se vždycky celý objekt, takže všechny tři volby jdou na server spolu.
 */
data class ArchiveSettings(
    /** Nové chaty od lidí mimo kontakty jdou rovnou do archivu a ztlumené. */
    val archiveUnknownSenders: Boolean,
    /** Neztlumený chat zůstane v archivu i po nové zprávě, místo aby se vrátil mezi chaty. */
    val keepUnmutedArchived: Boolean,
    /**
     * Neztlumený chat, který je ve složce vybraný nebo připnutý, zůstane v archivu i po nové
     * zprávě. TDLib ho ignoruje, když platí [keepUnmutedArchived] — ten drží v archivu všechny.
     */
    val keepFromFoldersArchived: Boolean = false,
    /**
     * Smí se [archiveUnknownSenders] vůbec zapnout? Server to povoluje jen některým účtům
     * (`can_archive_and_mute_new_chats_from_unknown_users`) a zapnutí jinde odmítne.
     */
    val canArchiveUnknownSenders: Boolean,
)
