package eu.tintera.plume.core.telegram


/**
 * Údaje pro obrazovku úpravy skupiny a kanálu: co jde změnit, současné nastavení, počty
 * omezených a vyhozených a úrovně boostů pro reklamy.
 */
interface ChatEditingQueries {
    /**
     * Co jde na chatu upravit a jak to teď vypadá. Čte se až při otevření úpravy — profil
     * z toho potřebuje jen [ChatProfile.editRights], aby věděl, jestli položku nabídnout.
     */
    suspend fun editableChat(chatId: Long): Result<EditableChat>
}
