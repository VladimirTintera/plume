package eu.tintera.plume.core.settings.sync

import eu.tintera.plume.core.telegram.AuthStage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** Kdy `CloudSyncEngine` synchronizuje: po změně s prodlevou a stropem, na žádost. Virtuální čas. */
class CloudSyncEngineTest {

    /** Úložiště, které jen počítá čtení (každá synchronizace začíná čtením). */
    private class CountingStore : CloudStore {
        var reads = 0
        val values = mutableMapOf<String, String>()

        override suspend fun get(keys: List<String>): Result<Map<String, String>> {
            reads++
            return Result.success(keys.mapNotNull { key -> values[key]?.let { key to it } }.toMap())
        }

        override suspend fun set(key: String, value: String): Result<Unit> {
            values[key] = value
            return Result.success(Unit)
        }

        override suspend fun delete(keys: List<String>): Result<Unit> {
            keys.forEach(values::remove)
            return Result.success(Unit)
        }
    }

    /** Skupina pozic s jedinou položkou, kterou test mění jako přehrávač. */
    private class Group : SyncedGroup {
        val entries = MutableStateFlow<SyncEntries>(emptyMap())
        override val group = CloudSyncGroup.Positions
        override fun resolve(mine: String, theirs: String) = mine
        override fun local(accountId: Long): Flow<SyncEntries> = entries
        override suspend fun apply(merged: SyncEntries, local: SyncEntries, accountId: Long) {
            entries.value = merged
        }
    }

    private class Setup(scope: TestScope, auth: AuthStage = AuthStage.Ready) {
        val store = CountingStore()
        val group = Group()
        private var base: String? = null
        val engine = CloudSyncEngine(
            groups = listOf(group),
            store = store,
            loadBase = { base },
            saveBase = { base = it },
            accountId = MutableStateFlow(ACCOUNT),
            authStage = MutableStateFlow(auth),
            foreground = null,
            scope = scope.backgroundScope,
            periodMs = PERIOD_MS,
        )
    }

    /**
     * Pozice se za přehrávání mění každých 10 s, tedy častěji než prodleva 15 s. Holý debounce
     * by za celé sledování neodeslal nic; se stropem odejde nejpozději po 30 s.
     */
    @Test
    fun changesThatDoNotStopAreSentAfterTheMaxWait() = runTest {
        val setup = Setup(this)
        setup.engine.start()
        runCurrent()
        assertEquals(1, setup.store.reads) // Po `Ready`.
        repeat(9) { tick ->
            setup.group.entries.value = mapOf("video" to "${tick * 10}")
            advanceTimeBy(10_000)
        }
        // 90 s souvislých změn: strop 30 s znamená tři odeslání, ne žádné.
        assertTrue(setup.store.reads - 1 >= 2, "Za 90 s sledování ${setup.store.reads - 1} synchronizací")
        assertTrue(setup.store.values.isNotEmpty())
    }

    @Test
    fun aSingleChangeWaitsForTheDebounce() = runTest {
        val setup = Setup(this)
        setup.engine.start()
        runCurrent()
        setup.group.entries.value = mapOf("video" to "1")
        advanceTimeBy(CloudSyncEngine.CHANGE_DEBOUNCE_MS - 1_000)
        runCurrent()
        assertEquals(1, setup.store.reads)
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(2, setup.store.reads)
    }

    @Test
    fun syncNowReadsRightAwayOnlyWhenReady() = runTest {
        val ready = Setup(this)
        assertTrue(ready.engine.syncNow())
        assertEquals(1, ready.store.reads)

        val connecting = Setup(this, auth = AuthStage.Connecting)
        assertEquals(false, connecting.engine.syncNow())
        assertEquals(0, connecting.store.reads)
    }

    private companion object {
        const val ACCOUNT = 42L

        /** Pravidelné čtení daleko za koncem testů, ať do počtů nemluví. */
        const val PERIOD_MS = 24 * 60 * 60_000L
    }
}
