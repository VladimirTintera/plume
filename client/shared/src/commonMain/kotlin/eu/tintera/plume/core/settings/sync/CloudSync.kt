package eu.tintera.plume.core.settings.sync

import eu.tintera.plume.core.settings.AccountSettings
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.telegram.AuthStage
import eu.tintera.plume.core.video.VideoPositions
import eu.tintera.plume.video.VideoPositionList
import eu.tintera.plume.video.VideoPositionsSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Synchronizace nastavení, rozkoukaných videí, záložek, barev a štítků chatů, textových zkratek
 * a chatů se skrytým „Před rokem" mezi zařízeními přes úložiště bota ([CloudStore],
 * `@PlumeSyncBot`). Bez vlastního serveru: data leží u Telegramu na účtu.
 *
 * Kdy a jak se synchronizuje, je [CloudSyncEngine] z `core` (tentýž jako na televizi); tady jsou
 * jen skupiny, které má telefon, desktop a iOS:
 * - **Volby** (vzhled, přehrávání) jdou přes všechny účty; při změně na obou stranách vyhraje úložiště.
 * - **Rozkoukaná videa, záložky, barvy a štítky chatů** jen ty, které k účtu patří — do úložiště
 *   cizího účtu nepatří, co si uživatel prohlížel jinde. Pozice a záložky: novější zápis.
 */
class CloudSync(
    private val settings: AppSettings,
    private val account: AccountSettings,
    store: CloudStore,
    /** Id uživatele účtu (`ChatRepository.savedMessagesChatId`); `null`, dokud není znám. */
    accountId: StateFlow<Long?>,
    /** `TelegramSession.authStage`. */
    authStage: StateFlow<AuthStage>,
    scope: CoroutineScope,
    /** Seznam pozic videa (`VideoPositions` nad [settings]). */
    positions: VideoPositionList = VideoPositions(settings),
    /** `AppForeground.isForeground`; synchronizuje se i po návratu do popředí. */
    foreground: Flow<Boolean>? = null,
    debounceMs: Long = CloudSyncEngine.CHANGE_DEBOUNCE_MS,
    periodMs: Long = CloudSyncEngine.PULL_PERIOD_MS,
) : OnDemandSync {
    private val engine = CloudSyncEngine(
        groups = SYNCED_PREFERENCE_GROUPS.map { (group, names) -> PreferencesGroup(group, names) } + listOf(
            VideoPositionsSync(positions),
            group(CloudSyncGroup.Bookmarks, ::resolveBookmark, { id -> settings.messageBookmarks.map { bookmarkEntries(it, id) } }) { merged, id ->
                settings.setMessageBookmarks(bookmarksWith(merged, settings.messageBookmarks.value, id))
            },
            group(CloudSyncGroup.ChatColors, ::resolvePreference, { id -> settings.chatColors.map { chatColorEntries(it, id) } }) { merged, id ->
                settings.setChatColors(chatColorsWith(merged, settings.chatColors.value, id))
            },
            group(
                CloudSyncGroup.ChatLabels,
                ::resolvePreference,
                { id -> combine(settings.chatLabels, settings.labelAssignments) { labels, assigned -> chatLabelEntries(labels, assigned, id) } },
            ) { merged, id ->
                settings.setChatLabels(chatLabelsWith(merged, settings.chatLabels.value, id))
                settings.setLabelAssignments(labelAssignmentsWith(merged, settings.labelAssignments.value, id))
            },
            group(CloudSyncGroup.TextShortcuts, ::resolvePreference, { settings.textShortcuts.map(::textShortcutEntries) }) { merged, _ ->
                settings.setTextShortcuts(textShortcutsWith(merged))
            },
            group(
                CloudSyncGroup.OnThisDayHidden,
                ::resolvePreference,
                { account.onThisDayHiddenChats.filterNotNull().map(::onThisDayHiddenEntries) },
            ) { merged, _ -> account.setOnThisDayHiddenChats(onThisDayHiddenWith(merged)) },
        ),
        store = store,
        loadBase = { account.cloudSyncBase() },
        saveBase = { account.setCloudSyncBase(it) },
        accountId = accountId,
        authStage = authStage,
        foreground = foreground,
        scope = scope,
        debounceMs = debounceMs,
        periodMs = periodMs,
    )

    fun start() = engine.start()

    /** Synchronizuje hned (otevřený seznam Rozkoukaná videa), viz [CloudSyncEngine.syncNow]. */
    override suspend fun syncNow(): Boolean = engine.syncNow()

    /** Jedna synchronizace; vrací `false`, když úložiště nešlo přečíst. Pro testy veřejná. */
    suspend fun sync(accountId: Long): Boolean = engine.sync(accountId)

    /** Volby jedné skupiny ([names]); při změně na obou stranách vyhraje úložiště. */
    private inner class PreferencesGroup(override val group: CloudSyncGroup, private val names: Set<String>) : SyncedGroup {
        override fun resolve(mine: String, theirs: String) = resolvePreference(mine, theirs)

        override fun local(accountId: Long) = settings.syncedPreferences.filterNotNull().map { preferenceEntries(it, names) }

        override suspend fun apply(merged: SyncEntries, local: SyncEntries, accountId: Long) {
            val changes = preferenceChanges(merged, settings.syncedPreferences.filterNotNull().first(), names)
            if (changes.isNotEmpty()) settings.applySyncedPreferences(changes)
        }
    }

    private companion object {
        fun group(
            group: CloudSyncGroup,
            resolve: (String, String) -> String,
            local: (Long) -> Flow<SyncEntries>,
            apply: suspend (SyncEntries, Long) -> Unit,
        ): SyncedGroup = object : SyncedGroup {
            override val group = group
            override fun resolve(mine: String, theirs: String) = resolve(mine, theirs)
            override fun local(accountId: Long) = local(accountId)
            override suspend fun apply(merged: SyncEntries, local: SyncEntries, accountId: Long) = apply(merged, accountId)
        }
    }
}
