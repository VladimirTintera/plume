package eu.tintera.plume.core.settings

import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Velikosti zobrazení: písmo zpráv, mezery a řádky náhledu v seznamu chatů, samolepky, měřítko rozhraní. */
interface DisplaySettings {
    /**
     * Velikost písma textu zpráv v sp (Nastavení → Vzhled), v rozsahu [MESSAGE_TEXT_SIZES].
     * Výchozí [DEFAULT_MESSAGE_TEXT_SIZE] — tatáž velikost jako `bodyLarge`.
     */
    val messageTextSize: StateFlow<Int>

    /** Uloží velikost písma zpráv; výchozí se neukládá. Neblokuje. */
    fun setMessageTextSize(size: Int)

    /** Mezery mezi řádky seznamu chatů (Nastavení → Vzhled); bez nich je skupina souvislý panel. Výchozí ano. */
    val chatRowGaps: StateFlow<Boolean>

    /** Uloží volbu mezer; výchozí se neukládá. Neblokuje. */
    fun setChatRowGaps(gaps: Boolean)

    /**
     * Kolik řádků má náhled zprávy v seznamu chatů (Nastavení → Vzhled), v rozsahu
     * [CHAT_PREVIEW_LINES]. Výchozí [DEFAULT_CHAT_PREVIEW_LINES].
     */
    val chatPreviewLines: StateFlow<Int>

    /** Uloží počet řádků náhledu; výchozí se neukládá. Neblokuje. */
    fun setChatPreviewLines(lines: Int)

    /**
     * Delší hrana samolepky ve zprávě v dp (Nastavení → Vzhled), v rozsahu [STICKER_SIZES].
     * Výchozí [DEFAULT_STICKER_SIZE].
     */
    val stickerSize: StateFlow<Int>

    /** Uloží velikost samolepek; výchozí se neukládá. Neblokuje. */
    fun setStickerSize(size: Int)

    /**
     * Měřítko celého rozhraní v procentech (Nastavení → Vzhled, jen desktop), v rozsahu
     * [UI_SCALES]. Výchozí [DEFAULT_UI_SCALE]. Patří monitoru, ne účtu — proto se nesynchronizuje.
     */
    val uiScale: StateFlow<Int>

    /** Uloží měřítko rozhraní; výchozí se neukládá. Neblokuje. */
    fun setUiScale(percent: Int)
}

/** [DisplaySettings] nad společným [PreferencesStore]; [DataStoreAppSettings] na ni deleguje. */
internal class DataStoreDisplaySettings(store: PreferencesStore) : StoredSettings(store), DisplaySettings {
    override val messageTextSize: StateFlow<Int> = value(DEFAULT_MESSAGE_TEXT_SIZE) { preferences ->
        // Hodnota mimo rozsah (z novější verze s jiným rozsahem) se přitáhne k nejbližší nabízené.
        preferences[MESSAGE_TEXT_SIZE]?.coerceIn(MESSAGE_TEXT_SIZES) ?: DEFAULT_MESSAGE_TEXT_SIZE
    }

    override fun setMessageTextSize(size: Int) {
        val clamped = size.coerceIn(MESSAGE_TEXT_SIZES)
        scope.launch {
            edit { preferences ->
                // Výchozí se neukládá, jako u motivu: výchozí velikost tak jde změnit bez migrace.
                if (clamped == DEFAULT_MESSAGE_TEXT_SIZE) {
                    preferences.remove(MESSAGE_TEXT_SIZE)
                } else {
                    preferences[MESSAGE_TEXT_SIZE] = clamped
                }
            }
        }
    }

    override val chatRowGaps: StateFlow<Boolean> = value(true) { preferences ->
        preferences[CHAT_ROW_GAPS] ?: true
    }

    override fun setChatRowGaps(gaps: Boolean) {
        scope.launch {
            edit { preferences ->
                if (gaps) preferences.remove(CHAT_ROW_GAPS) else preferences[CHAT_ROW_GAPS] = false
            }
        }
    }

    override val chatPreviewLines: StateFlow<Int> = value(DEFAULT_CHAT_PREVIEW_LINES) { preferences ->
        preferences[CHAT_PREVIEW_LINES_KEY]?.coerceIn(CHAT_PREVIEW_LINES) ?: DEFAULT_CHAT_PREVIEW_LINES
    }

    override fun setChatPreviewLines(lines: Int) {
        val clamped = lines.coerceIn(CHAT_PREVIEW_LINES)
        scope.launch {
            edit { preferences ->
                if (clamped == DEFAULT_CHAT_PREVIEW_LINES) {
                    preferences.remove(CHAT_PREVIEW_LINES_KEY)
                } else {
                    preferences[CHAT_PREVIEW_LINES_KEY] = clamped
                }
            }
        }
    }

    override val stickerSize: StateFlow<Int> = value(DEFAULT_STICKER_SIZE) { preferences ->
        preferences[STICKER_SIZE]?.coerceIn(STICKER_SIZES) ?: DEFAULT_STICKER_SIZE
    }

    override fun setStickerSize(size: Int) {
        val clamped = size.coerceIn(STICKER_SIZES)
        scope.launch {
            edit { preferences ->
                if (clamped == DEFAULT_STICKER_SIZE) {
                    preferences.remove(STICKER_SIZE)
                } else {
                    preferences[STICKER_SIZE] = clamped
                }
            }
        }
    }

    override val uiScale: StateFlow<Int> = value(DEFAULT_UI_SCALE) { preferences ->
        preferences[UI_SCALE]?.coerceIn(UI_SCALES) ?: DEFAULT_UI_SCALE
    }

    override fun setUiScale(percent: Int) {
        val clamped = percent.coerceIn(UI_SCALES)
        scope.launch {
            edit { preferences ->
                if (clamped == DEFAULT_UI_SCALE) {
                    preferences.remove(UI_SCALE)
                } else {
                    preferences[UI_SCALE] = clamped
                }
            }
        }
    }
}
