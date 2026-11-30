package eu.tintera.plume.core.telegram

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Slévání stavů přihlášení z updatu a z odpovědi `getAuthorizationState`. Testuje se proto, že
 * se chyba na zařízení pozná jen jako aplikace navždy na „Připojuji se“ (ztracený úvodní stav),
 * nebo jako chyba startu (`setTdlibParameters` podruhé).
 */
class InitialStateGateTest {

    private val handled = mutableListOf<String>()
    private val gate = InitialStateGate<String>(isInitial = { it == WAIT_PARAMETERS }, handle = { handled += it })

    @Test
    fun lostInitialUpdateIsTakenFromResponse() = runTest {
        assertTrue(gate.response(WAIT_PARAMETERS))
        gate.update(READY)

        assertEquals(listOf(WAIT_PARAMETERS, READY), handled)
    }

    @Test
    fun responseIsIgnoredAfterUpdate() = runTest {
        gate.update(WAIT_PARAMETERS)
        gate.update(READY)

        assertFalse(gate.response(WAIT_PARAMETERS))
        assertEquals(listOf(WAIT_PARAMETERS, READY), handled)
    }

    @Test
    fun initialStateArrivingBothWaysIsHandledOnce() = runTest {
        gate.response(WAIT_PARAMETERS)
        gate.update(WAIT_PARAMETERS)
        gate.update(READY)

        assertEquals(listOf(WAIT_PARAMETERS, READY), handled)
    }

    /** Jen PRVNÍ update se může krýt s odpovědí; další úvodní stav už je skutečně nový. */
    @Test
    fun onlyFirstUpdateCanDuplicateResponse() = runTest {
        gate.response(WAIT_PARAMETERS)
        gate.update(READY)
        gate.update(WAIT_PARAMETERS)

        assertEquals(listOf(WAIT_PARAMETERS, READY, WAIT_PARAMETERS), handled)
    }

    /** Update, který přijde během zpracování odpovědi, počká a jde po ní, ne souběžně. */
    @Test
    fun updateWaitsForResponseHandling() = runTest {
        val release = CompletableDeferred<Unit>()
        val order = mutableListOf<String>()
        val slow = InitialStateGate<String>(isInitial = { it == WAIT_PARAMETERS }) { state ->
            order += "start $state"
            if (state == WAIT_PARAMETERS) release.await()
            order += "end $state"
        }

        launch { slow.response(WAIT_PARAMETERS) }
        runCurrent()
        launch { slow.update(READY) }
        runCurrent()
        release.complete(Unit)
        runCurrent()

        assertEquals(listOf("start $WAIT_PARAMETERS", "end $WAIT_PARAMETERS", "start $READY", "end $READY"), order)
    }

    private companion object {
        const val WAIT_PARAMETERS = "WaitTdlibParameters"
        const val READY = "Ready"
    }
}
