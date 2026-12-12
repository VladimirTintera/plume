package eu.tintera.plume.video

import eu.tintera.plume.core.audio.VoiceSpeed
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Kde se pamatuje rychlost videa: platí pro celou aplikaci, ne pro jedno video (kdo se dívá
 * na 1,5×, chce tak i na další). Session ji čte a mění ([VideoAction.SetSpeed]); platforma dává
 * úložiště — telefon nastavení aplikace (`PlaybackSettings.videoSpeed`, synchronizuje se mezi
 * zařízeními), televize vlastní, protože nastavení ze `shared` nevidí.
 */
interface VideoSpeedStore {
    val speed: StateFlow<VoiceSpeed>

    /** Uloží rychlost; nemusí se projevit v [speed] hned (zápis do úložiště běží na pozadí). */
    fun set(speed: VoiceSpeed)
}

/** Rychlost jen v paměti (testy, platforma bez úložiště): po restartu aplikace zase normální. */
class MemoryVideoSpeedStore(initial: VoiceSpeed = VoiceSpeed.Normal) : VideoSpeedStore {
    private val value = MutableStateFlow(initial)
    override val speed: StateFlow<VoiceSpeed> = value.asStateFlow()

    override fun set(speed: VoiceSpeed) {
        value.value = speed
    }
}

/** Další rychlost směrem [faster]; na kraji zůstane (klávesy `<` a `>`). */
fun VoiceSpeed.step(faster: Boolean): VoiceSpeed =
    VoiceSpeed.entries[(ordinal + if (faster) 1 else -1).coerceIn(0, VoiceSpeed.entries.lastIndex)]
