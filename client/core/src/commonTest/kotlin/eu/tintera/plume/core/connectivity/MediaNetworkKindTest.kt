package eu.tintera.plume.core.connectivity

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

/** Síť pro média (`mediaNetworkKind`): výpadek drží poslední známou síť. */
class MediaNetworkKindTest {

    private fun statuses(vararg kinds: NetworkKind) = flowOf(*kinds.mapIndexed { i, kind -> NetworkStatus(kind, i.toLong()) }.toTypedArray())

    @Test
    fun výpadekDržíPosledníSíť() = runTest {
        val kinds = statuses(NetworkKind.WiFi, NetworkKind.None, NetworkKind.None, NetworkKind.Mobile, NetworkKind.None).mediaNetworkKind().toList()
        assertEquals(listOf(NetworkKind.WiFi, NetworkKind.WiFi, NetworkKind.WiFi, NetworkKind.Mobile, NetworkKind.Mobile), kinds)
    }

    @Test
    fun prvníHlášeníProjdeJakéJe() = runTest {
        // Start bez sítě: výpadek (pro limity mobilní data), pak skutečná síť.
        assertEquals(listOf(NetworkKind.None, NetworkKind.WiFi), statuses(NetworkKind.None, NetworkKind.WiFi).mediaNetworkKind().toList())
    }
}
