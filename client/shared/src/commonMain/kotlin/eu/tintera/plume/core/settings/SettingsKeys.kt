package eu.tintera.plume.core.settings

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * Volby synchronizované přes účet ([syncedPreferences]). Názvy skupin vede
 * `CloudSyncGroups` v balíčku `sync`; test hlídá, že každý název odsud jde zapsat.
 * Vědomě ne: motiv a barva aplikace (desktop vždy tmavý, telefon podle tapety — volba
 * zařízení), barvy z tapety, kotvy panelů a vše vázané na zařízení.
 */
internal val SYNCED_KEYS: List<SyncedKey> by lazy {
    listOf(
        SyncedKey.Flag(CHAT_ROW_GAPS),
        SyncedKey.Number(MESSAGE_TEXT_SIZE),
        SyncedKey.Number(CHAT_PREVIEW_LINES_KEY),
        SyncedKey.Number(STICKER_SIZE),
        SyncedKey.Text(VOICE_SPEED),
        SyncedKey.Text(VIDEO_SPEED),
        SyncedKey.Flag(SKIP_SILENCE),
        SyncedKey.Flag(DOUBLE_TAP_REACTION),
        SyncedKey.Flag(REPLACE_EMOTICONS),
        SyncedKey.Flag(ON_THIS_DAY),
        SyncedKey.Flag(OPEN_LINKS_IN_APP),
        SyncedKey.Flag(STRIP_TRACKING_PARAMETERS),
        SyncedKey.Text(CHAT_SWIPE_RIGHT),
        SyncedKey.Text(CHAT_SWIPE_LEFT),
        SyncedKey.Text(SEEN_GESTURE_HINTS),
    )
}

internal val EXPRESSION_MODE = stringPreferencesKey("expression_mode")
internal val RECORD_MODE = stringPreferencesKey("record_mode")
internal val RECENT_EMOJIS = stringPreferencesKey("recent_emojis")
internal val LAST_STICKER_TAB = stringPreferencesKey("last_sticker_tab")
internal val EMOJI_SKIN_TONES = stringPreferencesKey("emoji_skin_tones")
internal val THEME_MODE = stringPreferencesKey("theme_mode")
internal val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
internal val THEME_COLOR = stringPreferencesKey("theme_color")
internal val LIST_PANE_ANCHOR = stringPreferencesKey("list_pane_anchor")
internal val PROFILE_PANE_ANCHOR = stringPreferencesKey("profile_pane_anchor")
internal val CHAT_ROW_GAPS = booleanPreferencesKey("chat_row_gaps")
internal val SAVED_MESSAGES_AS_CHATS = booleanPreferencesKey("saved_messages_as_chats")
internal val CHAT_ACCOUNTS = stringPreferencesKey("chat_accounts")
internal val CHAT_LIST_ALL_ACCOUNTS = booleanPreferencesKey("chat_list_all_accounts")
internal val TRANSLATE_ON_DEVICE = booleanPreferencesKey("translate_on_device")
internal val CHAT_SWIPE_RIGHT = stringPreferencesKey("chat_swipe_right")
internal val CHAT_SWIPE_LEFT = stringPreferencesKey("chat_swipe_left")
internal val AUTO_DOWNLOAD_WIFI = stringPreferencesKey("auto_download_wifi")
internal val AUTO_DOWNLOAD_MOBILE = stringPreferencesKey("auto_download_mobile")
internal val AUTO_DOWNLOAD_ROAMING = stringPreferencesKey("auto_download_roaming")
internal val QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
internal val MESSAGE_BOOKMARKS = stringPreferencesKey("message_bookmarks")
internal val COMMENT_DRAFT_THREADS = stringPreferencesKey("comment_draft_threads")
internal val CHAT_SNOOZES = stringPreferencesKey("chat_snoozes")
internal val VIDEO_POSITIONS = stringPreferencesKey("video_positions")
internal val CHAT_COLORS = stringPreferencesKey("chat_colors")
internal val CHAT_LABELS = stringPreferencesKey("chat_labels")
internal val LABEL_ASSIGNMENTS = stringPreferencesKey("chat_label_assignments")
internal val TEXT_SHORTCUTS = stringPreferencesKey("text_shortcuts")
internal val STORED_TRANSCRIPTS = stringPreferencesKey("stored_transcripts")
internal val STORED_PHOTO_DESCRIPTIONS = stringPreferencesKey("stored_photo_descriptions")
internal val STORED_TRIAGE_VERDICTS = stringPreferencesKey("stored_triage_verdicts")
internal val QUIET_HOURS_START = intPreferencesKey("quiet_hours_start")
internal val QUIET_HOURS_END = intPreferencesKey("quiet_hours_end")
internal val ON_DEVICE_AI_ENABLED = booleanPreferencesKey("on_device_ai_enabled")
internal val REPLY_SUGGESTIONS_ENABLED = booleanPreferencesKey("reply_suggestions_enabled")
internal val SCAM_WARNINGS_ENABLED = booleanPreferencesKey("scam_warnings_enabled")
internal val BACKGROUND_PHOTO_DESCRIPTIONS = booleanPreferencesKey("background_photo_descriptions")
internal val CHAT_TRIAGE_ENABLED = booleanPreferencesKey("chat_triage_enabled")
internal val MESSAGE_CONTEXT_ENABLED = booleanPreferencesKey("message_context_enabled")
internal val DIGEST_MUTED_ONLY = booleanPreferencesKey("digest_muted_only")
internal val ON_DEVICE_AI_PREVIEW = booleanPreferencesKey("on_device_ai_preview")
internal val ON_DEVICE_AI_FAST = booleanPreferencesKey("on_device_ai_fast")
/** Jediný poskytovatel z doby před [ON_DEVICE_AI_MODELS]; čte se jen jako výchozí. */
internal val ON_DEVICE_AI_PROVIDER = stringPreferencesKey("on_device_ai_provider")
internal val ON_DEVICE_AI_MODELS = stringPreferencesKey("on_device_ai_models")
internal val ON_DEVICE_AI_TASKS = stringPreferencesKey("on_device_ai_tasks")
internal val ON_DEVICE_AI_GEMMA = stringPreferencesKey("on_device_ai_gemma")
internal val ON_DEVICE_AI_QWEN = stringPreferencesKey("on_device_ai_qwen")
internal val ON_DEVICE_AI_EUROLLM = stringPreferencesKey("on_device_ai_eurollm")
internal val ON_DEVICE_AI_AYA = stringPreferencesKey("on_device_ai_aya")
internal val MODEL_DOWNLOAD_WIFI_ONLY = booleanPreferencesKey("model_download_wifi_only")
internal val VOICE_SPEED = stringPreferencesKey("voice_speed")
internal val VIDEO_SPEED = stringPreferencesKey("video_speed")
internal val SKIP_SILENCE = booleanPreferencesKey("skip_silence")
internal val REPLACE_EMOTICONS = booleanPreferencesKey("replace_emoticons")
internal val DISMISSED_UPDATE_VERSION_CODE = intPreferencesKey("dismissed_update_version_code")
internal val TRANSLATION_LANGUAGE = stringPreferencesKey("translation_language")
internal val SEEN_GESTURE_HINTS = stringPreferencesKey("seen_gesture_hints")
internal val STRIP_TRACKING_PARAMETERS = booleanPreferencesKey("strip_tracking_parameters")
internal val DISCREET_READING = booleanPreferencesKey("discreet_reading")
internal val KEEP_MEDIA = stringPreferencesKey("keep_media")
internal val CACHE_LIMIT = stringPreferencesKey("cache_limit")
internal val MESSAGE_TEXT_SIZE = intPreferencesKey("message_text_size")
internal val CHAT_PREVIEW_LINES_KEY = intPreferencesKey("chat_preview_lines")
internal val STICKER_SIZE = intPreferencesKey("sticker_size")
internal val UI_SCALE = intPreferencesKey("ui_scale")
internal val OPEN_LINKS_IN_APP = booleanPreferencesKey("open_links_in_app")
internal val DOUBLE_TAP_REACTION = booleanPreferencesKey("double_tap_reaction")
internal val ON_THIS_DAY = booleanPreferencesKey("on_this_day")
internal val ON_THIS_DAY_DISMISSED = stringPreferencesKey("on_this_day_dismissed")
internal const val KEYBOARD_ENTRY_SEPARATOR = " "
internal const val MAX_USED_KEYBOARDS = 200
internal const val EMOJI_SEPARATOR = " "
internal const val TONE_ENTRY_SEPARATOR = ";"
internal const val TONE_PAIR_SEPARATOR = ":"
