package eu.tintera.plume.core.settings

import eu.tintera.plume.core.accounts.AccountSlot
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Volby účtu v tomtéž souboru, klíč s příponou slotu ([AccountSlot.secretName]). Primární účet
 * má klíče beze změny, takže to, co si uložil před víc účty, platí dál.
 */
internal class DataStoreAccountSettings(slot: AccountSlot, store: PreferencesStore) : StoredSettings(store), AccountSettings {
    private val autoDownloadSyncKey = stringPreferencesKey(slot.secretName("auto_download_sync"))
    private val contactSyncKey = booleanPreferencesKey(slot.secretName("contact_sync_enabled"))
    private val webAppBotsKey = stringPreferencesKey(slot.secretName("confirmed_web_app_bots"))
    private val lockedChatsKey = stringPreferencesKey(slot.secretName("locked_chats"))
    private val translatedChatsKey = stringPreferencesKey(slot.secretName("translated_chats"))
    private val onThisDayHiddenKey = stringPreferencesKey(slot.secretName("on_this_day_hidden_chats"))
    private val keyboardsKey = stringPreferencesKey(slot.secretName("used_one_time_keyboards"))
    private val storageCleanupKey = longPreferencesKey(slot.secretName("last_storage_cleanup"))
    private val cloudSyncBaseKey = stringPreferencesKey(slot.secretName("cloud_sync_base"))
    private val searchQueriesKey = stringPreferencesKey(slot.secretName("search_queries"))

    override suspend fun cloudSyncBase(): String? = current()[cloudSyncBaseKey]

    override suspend fun setCloudSyncBase(value: String) {
        edit { preferences -> preferences[cloudSyncBaseKey] = value }
    }

    override suspend fun autoDownloadSync(): SettingsSync? {
        val stored = current()[autoDownloadSyncKey] ?: return null
        // Neznámý název z novější verze: stáhnout ze serveru je bezpečné, nic se neztratí.
        return SettingsSync.entries.firstOrNull { it.name == stored } ?: SettingsSync.Pull
    }

    override suspend fun setAutoDownloadSync(state: SettingsSync) {
        edit { preferences -> preferences[autoDownloadSyncKey] = state.name }
    }

    override val contactSyncEnabled: StateFlow<Boolean> = value(false) { preferences ->
        preferences[contactSyncKey] ?: false
    }

    override fun setContactSyncEnabled(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[contactSyncKey] = enabled }
        }
    }

    override val confirmedWebAppBots: StateFlow<Set<Long>> = value(emptySet()) { it.ids(webAppBotsKey) }

    override fun confirmWebAppBot(botUserId: Long) {
        scope.launch {
            edit { preferences -> preferences.markId(webAppBotsKey, botUserId, present = true) }
        }
    }

    override val lockedChats: StateFlow<Set<Long>?> = loadedValue { it.ids(lockedChatsKey) }

    override fun setChatLocked(chatId: Long, locked: Boolean) {
        scope.launch {
            edit { preferences -> preferences.markId(lockedChatsKey, chatId, locked) }
        }
    }

    override val translatedChats: StateFlow<Set<Long>?> = loadedValue { it.ids(translatedChatsKey) }

    override fun setChatTranslated(chatId: Long, translated: Boolean) {
        scope.launch {
            edit { preferences -> preferences.markId(translatedChatsKey, chatId, translated) }
        }
    }

    override val onThisDayHiddenChats: StateFlow<Set<Long>?> = loadedValue { it.ids(onThisDayHiddenKey) }

    override fun setOnThisDayHidden(chatId: Long, hidden: Boolean) {
        scope.launch {
            edit { preferences -> preferences.markId(onThisDayHiddenKey, chatId, hidden) }
        }
    }

    override fun clearOnThisDayHidden() {
        scope.launch {
            edit { preferences -> preferences.remove(onThisDayHiddenKey) }
        }
    }

    override fun setOnThisDayHiddenChats(chats: Set<Long>) {
        scope.launch {
            edit { preferences -> preferences.writeIds(onThisDayHiddenKey, chats) }
        }
    }

    override val usedOneTimeKeyboards: StateFlow<Map<Long, Long>> = value(emptyMap()) { preferences ->
        preferences[keyboardsKey]?.decodeKeyboards().orEmpty()
    }

    override fun markOneTimeKeyboardUsed(chatId: Long, messageId: Long) {
        scope.launch {
            edit { preferences ->
                // Nejnovější na konec; nejstarší chaty vypadnou, aby záznam nerostl donekonečna.
                val current = preferences[keyboardsKey]?.decodeKeyboards().orEmpty() - chatId
                preferences[keyboardsKey] = (current + (chatId to messageId)).entries
                    .toList()
                    .takeLast(MAX_USED_KEYBOARDS)
                    .joinToString(KEYBOARD_ENTRY_SEPARATOR) { "${it.key}$TONE_PAIR_SEPARATOR${it.value}" }
            }
        }
    }

    // JSON, ne oddělovač: výraz smí obsahovat cokoli, i mezeru a čárku.
    override suspend fun searchQueries(): List<String> {
        val stored = current()[searchQueriesKey] ?: return emptyList()
        return runCatching { storedListJson.decodeFromString<List<String>>(stored) }.getOrDefault(emptyList())
    }

    override suspend fun setSearchQueries(queries: List<String>) {
        edit { preferences ->
            if (queries.isEmpty()) preferences.remove(searchQueriesKey) else preferences[searchQueriesKey] = storedListJson.encodeToString(queries)
        }
    }

    override val lastStorageCleanup: StateFlow<Long?> = value(null) { preferences ->
        preferences[storageCleanupKey]
    }

    override fun setLastStorageCleanup(epochSeconds: Long) {
        scope.launch {
            edit { preferences -> preferences[storageCleanupKey] = epochSeconds }
        }
    }

    /** `chat:zpráva` oddělené mezerou, v pořadí od nejstaršího. */
    private fun String.decodeKeyboards(): Map<Long, Long> =
        split(KEYBOARD_ENTRY_SEPARATOR).mapNotNull { entry ->
            val parts = entry.split(TONE_PAIR_SEPARATOR, limit = 2)
            val chat = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val message = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
            chat to message
        }.toMap(LinkedHashMap())
}
