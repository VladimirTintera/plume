package eu.tintera.plume.core.settings

import eu.tintera.plume.core.audio.VoiceSpeed
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Přehrávání: rychlost hlasovek a videí, přeskakování ticha. */
interface PlaybackSettings {
    /**
     * Rychlost přehrávání hlasovek. Platí pro celou aplikaci, ne pro jednu hlasovku: kdo poslouchá
     * na 1,5×, chce tak poslouchat i tu další. Výchozí [VoiceSpeed.Normal].
     */
    val voiceSpeed: StateFlow<VoiceSpeed>

    /** Uloží rychlost přehrávání hlasovek. Neblokuje, jako [recordRecentEmoji]. */
    fun setVoiceSpeed(speed: VoiceSpeed)

    /**
     * Rychlost přehrávání videa v prohlížeči. Zvlášť od [voiceSpeed]: kdo poslouchá hlasovky
     * na 2×, nemusí tak chtít dívat i na video. Stupně jsou tytéž. Výchozí [VoiceSpeed.Normal].
     */
    val videoSpeed: StateFlow<VoiceSpeed>

    /** Uloží rychlost přehrávání videa. Neblokuje. */
    fun setVideoSpeed(speed: VoiceSpeed)

    /**
     * Přeskakovat ticho v hlasovkách a audiu (Media3 `skipSilenceEnabled`): pauzy se zkrátí, hlas
     * se nezrychlí ani nezkreslí. Volba uživatele, ne automatika — výchozí `false`. Jen tam, kde
     * to platforma umí (`skipSilenceSupported`).
     */
    val skipSilence: StateFlow<Boolean>

    /** Zapne nebo vypne přeskakování ticha. Neblokuje. */
    fun setSkipSilence(enabled: Boolean)
}

/** [PlaybackSettings] nad společným [PreferencesStore]; [DataStoreAppSettings] na ni deleguje. */
internal class DataStorePlaybackSettings(store: PreferencesStore) : StoredSettings(store), PlaybackSettings {
    override val voiceSpeed: StateFlow<VoiceSpeed> = value(VoiceSpeed.Normal) { preferences ->
        VoiceSpeed.entries.firstOrNull { it.name == preferences[VOICE_SPEED] } ?: VoiceSpeed.Normal
    }

    override fun setVoiceSpeed(speed: VoiceSpeed) {
        scope.launch {
            edit { preferences -> preferences[VOICE_SPEED] = speed.name }
        }
    }

    override val videoSpeed: StateFlow<VoiceSpeed> = value(VoiceSpeed.Normal) { preferences ->
        VoiceSpeed.entries.firstOrNull { it.name == preferences[VIDEO_SPEED] } ?: VoiceSpeed.Normal
    }

    override fun setVideoSpeed(speed: VoiceSpeed) {
        scope.launch {
            edit { preferences -> preferences[VIDEO_SPEED] = speed.name }
        }
    }

    override val skipSilence: StateFlow<Boolean> = value(false) { preferences ->
        preferences[SKIP_SILENCE] ?: false
    }

    override fun setSkipSilence(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[SKIP_SILENCE] = enabled }
        }
    }
}
