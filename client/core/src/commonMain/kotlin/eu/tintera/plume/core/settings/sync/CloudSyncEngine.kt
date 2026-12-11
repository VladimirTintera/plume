package eu.tintera.plume.core.settings.sync

import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.AuthStage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Jedna skupina synchronizace ([group]), jak ji drží platforma: místní položky a jak sloučené
 * zapsat zpátky. Platforma dodá jen tohle — kdy a jak se synchronizuje, je [CloudSyncEngine].
 */
interface SyncedGroup {
    val group: CloudSyncGroup

    /** Co vyhraje, když se položka změnila na obou stranách ([merge3]). */
    fun resolve(mine: String, theirs: String): String

    /** Místní položky účtu [accountId]; ozve se s každou místní změnou. */
    fun local(accountId: Long): Flow<SyncEntries>

    /** Zapíše sloučené položky [merged] (liší se od místních [local], podle kterých se slučovalo). */
    suspend fun apply(merged: SyncEntries, local: SyncEntries, accountId: Long)
}

/**
 * Synchronizace přes úložiště bota ([CloudStore], `@PlumeSyncBot`) — jeden mechanismus pro
 * telefon, desktop, iOS (`CloudSync`: volby, rozkoukaná videa, záložky, barvy a štítky chatů…)
 * i televizi (jen rozkoukaná videa). Dřív měla televize vlastní kopii (`TvPositionSync`).
 *
 * - **Kdy**: po každém `Ready`, po návratu do popředí ([foreground]; aplikace bývá v pozadí celé
 *   dny a druhé zařízení mezitím pokračovalo), po místní změně s prodlevou [debounceMs], na
 *   žádost ([syncNow]) a každých [periodMs] — **server změny neohlašuje**: úložiště bota je jen
 *   čtení a zápis, TDLib k němu žádný update nemá, takže druhé zařízení se o změně dozví, až
 *   se samo zeptá.
 * - **Prodleva po změně má strop [maxWaitMs].** Pozice se za přehrávání zapisuje každých 10 s,
 *   tedy častěji, než je prodleva, a holý debounce proto za sledování neodeslal nic: video
 *   puštěné na televizi se na telefonu objevilo až po zastavení, a když telefon mezitím četl,
 *   tak až za [periodMs]. Se stropem odejde pozice i za souvislého hraní nejvýš po [maxWaitMs].
 * - **Jak**: trojcestně ([merge3]) proti základu z poslední synchronizace ([loadBase]). Každá
 *   skupina má v úložišti vlastní klíče, takže klient, který skupinu nezná, ji nepřepíše.
 *   Skupinu v novějším formátu ([CloudRemoteGroup.Unsupported]) se nesahá.
 * - **Chyba úložiště** (bez sítě, bot nenalezen) jen zapíše do logu; zkusí se při další příležitosti.
 */
class CloudSyncEngine(
    private val groups: List<SyncedGroup>,
    private val store: CloudStore,
    private val loadBase: suspend () -> String?,
    private val saveBase: suspend (String) -> Unit,
    /** Id uživatele účtu (`ChatRepository.savedMessagesChatId`); `null`, dokud není znám. */
    private val accountId: StateFlow<Long?>,
    private val authStage: StateFlow<AuthStage>,
    /** `AppForeground.isForeground`; `null` = bez synchronizace po návratu do popředí. */
    private val foreground: Flow<Boolean>?,
    private val scope: CoroutineScope,
    private val debounceMs: Long = CHANGE_DEBOUNCE_MS,
    private val maxWaitMs: Long = CHANGE_MAX_WAIT_MS,
    private val periodMs: Long = PULL_PERIOD_MS,
    logTag: String = "CloudSync",
) {
    private val logger = Logger.withTag(logTag)

    /** Synchronizace se nesmí prolnout (místní změna, pravidelné čtení, nové `Ready`). */
    private val mutex = Mutex()

    /** Místní stav po poslední synchronizaci; jeho opětovný výskyt (náš vlastní zápis) nic nespouští. */
    private var synced: Map<CloudSyncGroup, SyncEntries>? = null

    fun start() {
        scope.launch {
            authStage.collectLatest { stage -> if (stage == AuthStage.Ready) watch() }
        }
    }

    private suspend fun watch() = coroutineScope {
        val account = accountId.filterNotNull().first()
        sync(account)
        launch {
            while (true) {
                delay(periodMs)
                sync(account)
            }
        }
        foreground?.let { flow -> launch { flow.drop(1).filter { it }.collect { sync(account) } } }
        val changes = Channel<Unit>(Channel.CONFLATED)
        launch {
            combine(groups.map { it.local(account) }) { entries -> groups.map { it.group }.zip(entries).toMap() }
                .distinctUntilChanged()
                .filter { it != synced }
                .collect { changes.send(Unit) }
        }
        while (true) {
            changes.receive()
            // Čeká, až změny na [debounceMs] utichnou, ale nejdéle [maxWaitMs] od první z nich.
            withTimeoutOrNull(maxWaitMs) {
                while (withTimeoutOrNull(debounceMs) { changes.receive() } != null) Unit
            }
            sync(account)
        }
    }

    /**
     * Synchronizuje hned, mimo pravidelné čtení — tam, kde na čerstvosti záleží (otevřený seznam
     * Rozkoukaná videa). `false`, když účet ještě není přihlášený nebo úložiště nešlo přečíst.
     */
    suspend fun syncNow(): Boolean {
        if (authStage.value != AuthStage.Ready) return false
        val account = accountId.value ?: return false
        return sync(account)
    }

    /** Jedna synchronizace; vrací `false`, když úložiště nešlo přečíst. */
    suspend fun sync(accountId: Long): Boolean = mutex.withLock {
        runCatching { syncOnce(accountId) }
            .onFailure { logger.w(it) { "Synchronizace přes úložiště bota selhala." } }
            .getOrDefault(false)
    }

    private suspend fun syncOnce(accountId: Long): Boolean {
        val remote = store.readGroups(groups.map { it.group }).getOrElse { return false }
        val base = decodeBase(loadBase())?.takeIf { it.accountId == accountId } ?: CloudSyncBase(accountId)
        val merged = mutableMapOf<CloudSyncGroup, SyncEntries>()
        groups.filterNot { remote[it.group] is CloudRemoteGroup.Unsupported }.forEach { synced ->
            val group = synced.group
            val present = remote[group] as? CloudRemoteGroup.Present
            val theirs = present?.entries.orEmpty()
            val local = synced.local(accountId).first()
            val entries = merge3(base.groups[group].orEmpty(), local, theirs, synced::resolve)
            // Sem: skupina, která se slučováním změnila.
            if (entries != local) synced.apply(entries, local, accountId)
            // Tam: skupina, která se v úložišti liší.
            if (entries != theirs || (present == null && entries.isNotEmpty())) {
                store.writeGroup(group, entries, previousParts = present?.parts ?: 0)
            }
            merged[group] = entries
        }
        saveBase(encodeBase(CloudSyncBase(accountId, base.groups + merged)))
        synced = merged
        logger.i { "Synchronizováno: " + merged.entries.joinToString { (group, entries) -> "${group.name} ${entries.size}" } }
        return true
    }

    companion object {
        const val CHANGE_DEBOUNCE_MS = 15_000L

        /** Nejdelší čekání na odeslání změn, které nepřestávají (pozice za přehrávání). */
        const val CHANGE_MAX_WAIT_MS = 30_000L
        const val PULL_PERIOD_MS = 15 * 60_000L
    }
}
