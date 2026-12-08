package eu.tintera.plume.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals

class NearEdgesTest {

    @Test
    fun middleOfALongListIsNearNeither() {
        assertEquals(NearEdges(start = false, end = false), nearEdges(20..30, itemCount = 100, ahead = 5))
    }

    @Test
    fun edgesCountAheadItemsFromEachEnd() {
        assertEquals(NearEdges(start = true, end = false), nearEdges(4..10, itemCount = 100, ahead = 5))
        assertEquals(NearEdges(start = false, end = false), nearEdges(5..10, itemCount = 100, ahead = 5))
        assertEquals(NearEdges(start = false, end = true), nearEdges(80..95, itemCount = 100, ahead = 5))
        assertEquals(NearEdges(start = false, end = false), nearEdges(80..94, itemCount = 100, ahead = 5))
    }

    /** Krátký seznam (první stránka, prázdný feed) je u obou okrajů naráz. */
    @Test
    fun shortListIsNearBoth() {
        assertEquals(NearEdges(start = true, end = true), nearEdges(0..3, itemCount = 4, ahead = 5))
    }

    @Test
    fun nothingLaidOutIsNearNeither() {
        assertEquals(NearEdges(start = false, end = false), nearEdges(null, itemCount = 10, ahead = 5))
        assertEquals(NearEdges(start = false, end = false), nearEdges(0..3, itemCount = 0, ahead = 5))
    }
}
