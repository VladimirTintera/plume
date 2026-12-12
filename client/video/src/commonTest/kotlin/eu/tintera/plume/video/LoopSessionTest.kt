package eu.tintera.plume.video

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LoopSessionTest {

    @Test
    fun fileLoopsSilentlyAndPlays() {
        val engine = FakeVideoEngine()
        LoopSession(engine).show("/gif.mp4")

        assertEquals(listOf<EngineSource>(EngineSource.File("/gif.mp4")), engine.loaded)
        assertEquals(LoadOptions(loop = true, silent = true), engine.lastOptions)
        assertTrue(engine.state.value.playWhenReady)
    }

    @Test
    fun sameFileIsNotLoadedAgain() {
        val engine = FakeVideoEngine()
        val loop = LoopSession(engine)
        loop.show("/gif.mp4")
        loop.show("/gif.mp4")

        assertEquals(1, engine.loaded.size)
    }

    @Test
    fun inactiveLoopLoadsButWaitsAndResumesWhenActive() {
        val engine = FakeVideoEngine()
        val loop = LoopSession(engine)
        loop.setActive(false)
        loop.show("/gif.mp4")
        assertEquals(1, engine.loaded.size)
        assertFalse(engine.state.value.playWhenReady)

        loop.setActive(true)
        assertTrue(engine.state.value.playWhenReady)
        loop.setActive(false)
        assertFalse(engine.state.value.playWhenReady)
    }

    @Test
    fun missingFileEmptiesThePlayer() {
        val engine = FakeVideoEngine()
        val loop = LoopSession(engine)
        loop.show("/gif.mp4")
        loop.show(null)

        assertEquals(EnginePhase.Idle, engine.state.value.phase)
        loop.show("/gif.mp4")
        assertEquals(2, engine.loaded.size)
    }
}
