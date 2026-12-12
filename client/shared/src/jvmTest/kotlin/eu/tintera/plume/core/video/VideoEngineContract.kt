package eu.tintera.plume.core.video

import eu.tintera.plume.video.EnginePhase
import eu.tintera.plume.video.EngineSource
import eu.tintera.plume.video.EngineState
import eu.tintera.plume.video.LoadOptions
import eu.tintera.plume.video.VideoEngine
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/**
 * Smlouva [VideoEngine] (krok 6 návrhu `docs/navrh-video-prehravac.md`): tytéž scénáře proti
 * každému enginu, ve skutečném čase nad skutečným souborem — co znamená „hraje", pauza, skok,
 * rychlost v pauze, konec, smyčka a opakování po chybě. Rozdíl mezi platformami tak shodí
 * test, ne uživatele.
 *
 * **Zatím v jvmTest `shared`**, protože jediný engine, který jde spustit na JVM, je desktopový
 * ([FfmpegVideoEngineContractTest]). ExoPlayer a AVPlayer potřebují zařízení nebo simulátor;
 * až pro ně budou testy na zařízení, přesune se smlouva tam, kde ji uvidí všechny.
 *
 * Video: `silent.mp4`, 2 s, 25 snímků za vteřinu, bez zvukové stopy (hodiny bez zvukového
 * výstupu, ať test nezávisí na stroji).
 */
abstract class VideoEngineContract {

    protected abstract fun createEngine(): VideoEngine

    private val engines = mutableListOf<VideoEngine>()
    private val files = mutableListOf<File>()

    @AfterTest
    fun cleanUp() {
        engines.forEach { it.release() }
        files.forEach { it.delete() }
    }

    @Test
    fun playingMeansRunningPicture() = withEngine { engine, video ->
        engine.load(EngineSource.File(video))
        assertNotEquals(EnginePhase.Playing, engine.state.value.phase, "hraje hned po načtení")
        awaitPhase(engine, EnginePhase.Paused)
        engine.play()
        assertNotEquals(EnginePhase.Playing, engine.state.value.phase, "hraje dřív, než se obraz rozběhl")
        awaitPhase(engine, EnginePhase.Playing)
        val from = engine.position()
        delay(500)
        assertTrue(engine.position() > from, "pozice stojí, přestože hraje: ${engine.position()}")
        assertTrue(engine.state.value.durationMs in 1_500L..2_500L, "délka ${engine.state.value.durationMs}")
    }

    @Test
    fun pauseStopsPosition() = withEngine { engine, video ->
        engine.load(EngineSource.File(video))
        engine.play()
        awaitPhase(engine, EnginePhase.Playing)
        engine.pause()
        awaitPhase(engine, EnginePhase.Paused)
        val at = engine.position()
        delay(400)
        assertEquals(at, engine.position(), "pozice se v pauze posunula")
        assertEquals(false, engine.state.value.playWhenReady)
    }

    @Test
    fun seekInPauseStaysPausedAtTarget() = withEngine { engine, video ->
        engine.load(EngineSource.File(video))
        awaitPhase(engine, EnginePhase.Paused)
        engine.seekTo(1_000)
        await(engine, "skok") { it.phase == EnginePhase.Paused && it.positionMs >= 960 }
        assertTrue(engine.position() in 960L..1_100L, "pozice po skoku ${engine.position()}")
    }

    @Test
    fun speedSetInPauseAppliesOnPlay() = withEngine { engine, video ->
        engine.load(EngineSource.File(video))
        awaitPhase(engine, EnginePhase.Paused)
        engine.setSpeed(2f)
        engine.play()
        awaitPhase(engine, EnginePhase.Playing)
        val from = engine.position()
        delay(400)
        val advanced = engine.position() - from
        assertTrue(advanced in 600L..1_100L, "za 400 ms při 2× se posunulo o $advanced ms")
    }

    @Test
    fun endsAndPlaysAgainFromStart() = withEngine { engine, video ->
        engine.load(EngineSource.File(video))
        engine.seekTo(1_600)
        engine.play()
        awaitPhase(engine, EnginePhase.Ended)
        engine.play()
        await(engine, "znovu od začátku") { it.phase == EnginePhase.Playing && it.positionMs < 1_000 }
    }

    @Test
    fun loopNeverEnds() = withEngine { engine, video ->
        engine.load(EngineSource.File(video), LoadOptions(loop = true, silent = true))
        engine.seekTo(1_700)
        engine.play()
        await(engine, "hraje od skoku") { it.phase == EnginePhase.Playing && it.positionMs >= 1_700 }
        await(engine, "druhé kolo smyčky") { it.positionMs < 1_000 }
        assertNotEquals(EnginePhase.Ended, engine.state.value.phase)
    }

    @Test
    fun failureThenPlayReopensSource() = withEngine { engine, video ->
        val missing = File(File(video).parentFile, "missing-${System.nanoTime()}.mp4").also(files::add)
        engine.load(EngineSource.File(missing.path))
        awaitPhase(engine, EnginePhase.Failed)
        // Soubor mezitím dorazil celý: play() zdroj otevře znovu.
        File(video).copyTo(missing)
        engine.play()
        awaitPhase(engine, EnginePhase.Playing)
    }

    @Test
    fun unloadIsIdle() = withEngine { engine, video ->
        engine.load(EngineSource.File(video))
        awaitPhase(engine, EnginePhase.Paused)
        engine.unload()
        awaitPhase(engine, EnginePhase.Idle)
    }

    private fun withEngine(block: suspend (VideoEngine, String) -> Unit) = runBlocking {
        val file = File.createTempFile("contract", ".mp4").also(files::add)
        file.writeBytes(checkNotNull(javaClass.getResourceAsStream("/video/silent.mp4")).readBytes())
        val engine = createEngine().also(engines::add)
        block(engine, file.path)
    }

    private suspend fun awaitPhase(engine: VideoEngine, phase: EnginePhase, timeoutMs: Long = TIMEOUT_MS) =
        await(engine, "fáze $phase", timeoutMs) { it.phase == phase }

    private suspend fun await(engine: VideoEngine, what: String, timeoutMs: Long = TIMEOUT_MS, condition: (EngineState) -> Boolean) {
        try {
            withTimeout(timeoutMs) { engine.state.first(condition) }
        } catch (timeout: kotlinx.coroutines.TimeoutCancellationException) {
            throw AssertionError("Nedočkal jsem se: $what (stav ${engine.state.value})", timeout)
        }
    }
}

/**
 * Strop čekání: první test ve třídě nahrává nativní FFmpeg (na Windows ~3 s), na CI to může
 * trvat déle. Scénáře samy trvají zlomky vteřiny.
 */
private const val TIMEOUT_MS = 10_000L

/** Desktopový engine (FFmpeg) proti smlouvě. */
class FfmpegVideoEngineContractTest : VideoEngineContract() {
    override fun createEngine(): VideoEngine = FfmpegVideoEngine()
}
