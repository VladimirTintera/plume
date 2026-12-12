package eu.tintera.plume.video

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VideoKeyMapTest {

    private val show = PlayerCommand.Session(VideoAction.ShowControls)
    private val playing = VideoState(phase = EnginePhase.Playing)

    private fun commands(key: VideoKey, context: VideoKeyContext = VideoKeyContext(playing)) =
        videoKeyCommands(key, context).also { assertEquals(show, it.commands.first(), "každý stisk ukáže ovládání") }.commands.drop(1)

    private fun session(action: VideoAction) = listOf(PlayerCommand.Session(action))

    @Test
    fun firstOkOnHiddenControlsOnlyShowsThem() {
        val hidden = VideoKeyContext(playing.copy(controlsVisible = false))
        assertEquals(emptyList(), commands(VideoKey.Ok, hidden))
        assertTrue(videoKeyCommands(VideoKey.Ok, hidden).consumed)
        assertEquals(session(VideoAction.TogglePlay), commands(VideoKey.Ok))
        // Pozastavené video přepne hned i se schovaným ovládáním; tlačítko médií vždycky.
        val paused = VideoKeyContext(VideoState(phase = EnginePhase.Paused, controlsVisible = false))
        assertEquals(session(VideoAction.TogglePlay), commands(VideoKey.Ok, paused))
        assertEquals(session(VideoAction.TogglePlay), commands(VideoKey.PlayPause, hidden))
        assertEquals(emptyList(), commands(VideoKey.Space, hidden))
    }

    @Test
    fun okConfirmsWhateverIsOpenInOrder() {
        val scrub = VideoScrub(targetMs = 10_000, fromMs = 0)
        val everything = VideoKeyContext(playing.copy(scrub = scrub, resumedFromMs = 5_000), upNextRunning = true)
        assertEquals(session(VideoAction.Scrub(ScrubEvent.Commit)), commands(VideoKey.Ok, everything))

        val upNextAndHint = everything.copy(state = everything.state.copy(scrub = null))
        assertEquals(listOf(PlayerCommand.PlayUpNext), commands(VideoKey.Ok, upNextAndHint))

        val hint = upNextAndHint.copy(upNextRunning = false)
        assertEquals(session(VideoAction.FromBeginning), commands(VideoKey.Ok, hint))
    }

    @Test
    fun anyOtherKeyCancelsTheCountdownAndDoesItsUsualThing() {
        val countdown = VideoKeyContext(playing, upNextRunning = true)
        assertEquals(listOf(PlayerCommand.CancelUpNext, PlayerCommand.Session(VideoAction.SeekBy(-1))), commands(VideoKey.Rewind, countdown))
        val back = videoKeyCommands(VideoKey.Back, countdown)
        assertEquals(listOf(show, PlayerCommand.CancelUpNext), back.commands)
        assertFalse(back.consumed)
    }

    @Test
    fun queueKeys() {
        assertEquals(
            listOf(PlayerCommand.Session(VideoAction.Scrub(ScrubEvent.Cancel)), PlayerCommand.Previous),
            commands(VideoKey.Previous),
        )
        assertEquals(listOf(PlayerCommand.Next), commands(VideoKey.Next, VideoKeyContext(playing, hasNext = true)))
        assertFalse(videoKeyCommands(VideoKey.Next, VideoKeyContext(playing)).consumed)
    }

    @Test
    fun arrowsAndDigitsMoveTheScrubTarget() {
        assertEquals(session(VideoAction.Scrub(ScrubEvent.Step(forward = true, repeatCount = 9))), commands(VideoKey.Right(repeatCount = 9)))
        assertEquals(session(VideoAction.Scrub(ScrubEvent.Step(forward = false))), commands(VideoKey.Left()))
        assertEquals(session(VideoAction.Scrub(ScrubEvent.ToTenth(7))), commands(VideoKey.Digit(7)))
    }

    @Test
    fun keyboardKeys() {
        assertEquals(session(VideoAction.SeekBy(-1)), commands(VideoKey.J))
        assertEquals(session(VideoAction.SeekBy(1)), commands(VideoKey.L))
        assertEquals(session(VideoAction.StepSpeed(faster = true)), commands(VideoKey.Faster))
        assertEquals(session(VideoAction.StepSpeed(faster = false)), commands(VideoKey.Slower))
        assertFalse(videoKeyCommands(VideoKey.Other, VideoKeyContext(playing)).consumed)
    }

    @Test
    fun upOpensQualityOnlyWithControlsShownAndDownTheActions() {
        val choosable = VideoKeyContext(playing, canChooseQuality = true)
        assertEquals(listOf(PlayerCommand.OpenQuality), commands(VideoKey.Up, choosable))
        assertEquals(emptyList(), commands(VideoKey.Up, choosable.copy(state = playing.copy(controlsVisible = false))))
        assertEquals(emptyList(), commands(VideoKey.Up))
        assertEquals(listOf(PlayerCommand.OpenActions), commands(VideoKey.Down))
        assertEquals(emptyList(), commands(VideoKey.Down, VideoKeyContext(playing.copy(failure = VideoFailure()))))
    }

    @Test
    fun openActionRowOwnsSidewaysArrowsAndOk() {
        val row = VideoKeyContext(playing, actionsOpen = true)
        assertEquals(listOf(PlayerCommand.CloseActions), commands(VideoKey.Back, row))
        assertEquals(listOf(PlayerCommand.CloseActions), commands(VideoKey.Up, row))
        assertTrue(videoKeyCommands(VideoKey.Down, row).consumed)
        for (key in listOf(VideoKey.Left(), VideoKey.Right(), VideoKey.Ok)) {
            assertFalse(videoKeyCommands(key, row).consumed, "$key")
        }
        assertEquals(session(VideoAction.TogglePlay), commands(VideoKey.PlayPause, row))
    }

    @Test
    fun minimizedPlayerTakesOnlyOkAndMediaKeys() {
        val mini = VideoKeyContext(playing, minimized = true)
        assertEquals(session(VideoAction.Host(HostCommand.Restore)), commands(VideoKey.Ok, mini))
        assertEquals(session(VideoAction.TogglePlay), commands(VideoKey.PlayPause, mini))
        assertEquals(session(VideoAction.SeekBy(1)), commands(VideoKey.FastForward, mini))
        for (key in listOf(VideoKey.Left(), VideoKey.Up, VideoKey.Down, VideoKey.Back, VideoKey.Space, VideoKey.Digit(3))) {
            assertFalse(videoKeyCommands(key, mini).consumed, "$key")
        }
    }

    /** Klávesnice telefonu a desktopu: šipka skočí o 5 s a číslice na desetinu délky hned. */
    @Test
    fun keyboardArrowsAndDigitsJumpRightAway() {
        val keyboard = VideoKeyContext(playing, seekKeys = SeekKeys.Jump)
        assertEquals(session(VideoAction.SeekBy(-1, fine = true)), commands(VideoKey.Left(), keyboard))
        assertEquals(session(VideoAction.SeekBy(1, fine = true)), commands(VideoKey.Right(repeatCount = 9), keyboard))
        assertEquals(session(VideoAction.SeekToFraction(0.5f)), commands(VideoKey.Digit(5), keyboard))
        assertEquals(session(VideoAction.SeekBy(-1)), commands(VideoKey.J, keyboard))
    }

    @Test
    fun heldOkBoostsPlayingVideoUntilReleased() {
        val hold = videoKeyCommands(VideoKey.OkHold, VideoKeyContext(playing))
        assertEquals(session(VideoAction.Boost(held = true)), hold.commands, "zrychlení ovládání neukazuje")
        assertTrue(hold.consumed)
        val boosting = VideoKeyContext(playing.copy(boosting = true))
        assertEquals(session(VideoAction.Boost(held = false)), videoKeyCommands(VideoKey.OkRelease, boosting).commands)
        assertEquals(emptyList(), videoKeyCommands(VideoKey.OkHold, boosting).commands, "opakované podržení nezrychlí znovu")
        assertEquals(emptyList(), videoKeyCommands(VideoKey.OkRelease, VideoKeyContext(playing)).commands)
    }

    @Test
    fun heldOkLeavesWhatWaitsForOkAlone() {
        val notBoosting = listOf(
            VideoKeyContext(VideoState(phase = EnginePhase.Paused)),
            VideoKeyContext(playing.copy(scrub = VideoScrub(targetMs = 10_000, fromMs = 0))),
            VideoKeyContext(playing.copy(resumedFromMs = 5_000)),
            VideoKeyContext(playing, upNextRunning = true),
        )
        notBoosting.forEach { context ->
            val result = videoKeyCommands(VideoKey.OkHold, context)
            assertEquals(emptyList(), result.commands, "$context")
            assertTrue(result.consumed)
        }
        // Zmenšený přehrávač a řada akcí OK nechávají svým tlačítkům.
        assertFalse(videoKeyCommands(VideoKey.OkHold, VideoKeyContext(playing, minimized = true)).consumed)
        assertFalse(videoKeyCommands(VideoKey.OkHold, VideoKeyContext(playing, actionsOpen = true)).consumed)
    }
}
