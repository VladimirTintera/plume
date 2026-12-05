package eu.tintera.plume.core.settings

import eu.tintera.plume.core.bookmarks.MessageBookmark
import eu.tintera.plume.core.drafts.CommentDraftThread
import eu.tintera.plume.core.snooze.ChatSnooze
import eu.tintera.plume.core.video.VideoPosition
import eu.tintera.plume.core.chatcolor.StoredChatColor
import eu.tintera.plume.core.chatlabels.StoredChatLabel
import eu.tintera.plume.core.chatlabels.StoredLabelAssignment
import eu.tintera.plume.core.shortcuts.TextShortcut
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Uložené seznamy: záložky zpráv, koncepty komentářů, přepisy, popisy fotek, verdikty triáže, odložené chaty, pozice videí, barvy a štítky chatů, textové zkratky. */
interface SavedListSettings {
    val messageBookmarks: StateFlow<List<MessageBookmark>>

    /** Uloží záložky. Neblokuje. */
    fun setMessageBookmarks(bookmarks: List<MessageBookmark>)

    /**
     * Vlákna komentářů, ve kterých se psal koncept, všech účtů; spravuje je
     * [eu.tintera.plume.core.drafts.CommentDrafts] (TDLib koncepty vláken nehlásí).
     */
    val commentDraftThreads: StateFlow<List<CommentDraftThread>>

    /** Uloží vlákna s konceptem. Neblokuje. */
    fun setCommentDraftThreads(threads: List<CommentDraftThread>)

    /**
     * Hotové přepisy hlasovek a koleček z modelu v telefonu, všech účtů; filtruje a spravuje je
     * [eu.tintera.plume.features.conversation.LocalTranscripts].
     */
    val storedTranscripts: StateFlow<List<StoredTranscript>>

    /** Uloží přepisy. Neblokuje. */
    fun setStoredTranscripts(transcripts: List<StoredTranscript>)

    /**
     * Hotové popisy fotek z modelu v telefonu, všech účtů; filtruje a spravuje je
     * [eu.tintera.plume.features.media.PhotoDescriptions].
     */
    val storedPhotoDescriptions: StateFlow<List<StoredPhotoDescription>>

    /** Uloží popisy fotek. Neblokuje. */
    fun setStoredPhotoDescriptions(descriptions: List<StoredPhotoDescription>)

    /**
     * Posudky triáže chatů („čeká na odpověď") všech účtů, aby se po restartu nepřečtené chaty
     * neposuzovaly znovu; spravuje je `ChatTriage`.
     */
    val storedTriageVerdicts: StateFlow<List<StoredTriageVerdict>>

    /** Uloží posudky triáže. Neblokuje. */
    fun setStoredTriageVerdicts(verdicts: List<StoredTriageVerdict>)

    /** Odložené chaty všech účtů; filtruje a spravuje je [eu.tintera.plume.core.snooze.ChatSnoozes]. */
    val chatSnoozes: StateFlow<List<ChatSnooze>>

    /** Uloží odložené chaty. Neblokuje. */
    fun setChatSnoozes(snoozes: List<ChatSnooze>)

    /** Kde se přestalo sledovat delší videa; spravuje je [eu.tintera.plume.core.video.VideoPositions]. */
    val videoPositions: StateFlow<List<VideoPosition>>

    /**
     * Upraví pozice videí. Neblokuje. Úprava běží nad ULOŽENÝM stavem (uvnitř `edit`), ne nad
     * [videoPositions] — zápisy přicházejí rychle za sebou (odlistování, zavření prohlížeče)
     * a ze zastaralé kopie by se navzájem přepsaly.
     */
    fun updateVideoPositions(transform: (List<VideoPosition>) -> List<VideoPosition>)

    /** Barvy konverzací všech účtů; filtruje a spravuje je [eu.tintera.plume.core.chatcolor.ChatColors]. */
    val chatColors: StateFlow<List<StoredChatColor>>

    /** Uloží barvy konverzací. Neblokuje. */
    fun setChatColors(colors: List<StoredChatColor>)

    /** Štítky chatů všech účtů; filtruje a spravuje je [eu.tintera.plume.core.chatlabels.ChatLabels]. */
    val chatLabels: StateFlow<List<StoredChatLabel>>

    /** Uloží štítky. Neblokuje. */
    fun setChatLabels(labels: List<StoredChatLabel>)

    /** Které chaty mají který štítek (všechny účty). */
    val labelAssignments: StateFlow<List<StoredLabelAssignment>>

    /** Uloží přiřazení štítků. Neblokuje. */
    fun setLabelAssignments(assignments: List<StoredLabelAssignment>)

    /** Vlastní textové zkratky („/adresa" → text), společné pro všechny účty. */
    val textShortcuts: StateFlow<List<TextShortcut>>

    /** Uloží textové zkratky. Neblokuje. */
    fun setTextShortcuts(shortcuts: List<TextShortcut>)
}

/** [SavedListSettings] nad společným [PreferencesStore]; [DataStoreAppSettings] na ni deleguje. */
internal class DataStoreSavedListSettings(store: PreferencesStore) : StoredSettings(store), SavedListSettings {
    override val messageBookmarks: StateFlow<List<MessageBookmark>> = value(emptyList()) { preferences ->
        // Poškozený nebo cizí zápis nesmí shodit aplikaci; záložky se pak prostě nenačtou.
        preferences[MESSAGE_BOOKMARKS]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<MessageBookmark>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setMessageBookmarks(bookmarks: List<MessageBookmark>) {
        scope.launch {
            edit { preferences ->
                if (bookmarks.isEmpty()) preferences.remove(MESSAGE_BOOKMARKS) else preferences[MESSAGE_BOOKMARKS] = storedListJson.encodeToString(bookmarks)
            }
        }
    }

    override val commentDraftThreads: StateFlow<List<CommentDraftThread>> = value(emptyList()) { preferences ->
        preferences[COMMENT_DRAFT_THREADS]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<CommentDraftThread>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setCommentDraftThreads(threads: List<CommentDraftThread>) {
        scope.launch {
            edit { preferences ->
                if (threads.isEmpty()) {
                    preferences.remove(COMMENT_DRAFT_THREADS)
                } else {
                    preferences[COMMENT_DRAFT_THREADS] = storedListJson.encodeToString(threads)
                }
            }
        }
    }

    override val storedTranscripts: StateFlow<List<StoredTranscript>> = value(emptyList()) { preferences ->
        preferences[STORED_TRANSCRIPTS]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<StoredTranscript>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setStoredTranscripts(transcripts: List<StoredTranscript>) {
        scope.launch {
            edit { preferences ->
                if (transcripts.isEmpty()) {
                    preferences.remove(STORED_TRANSCRIPTS)
                } else {
                    preferences[STORED_TRANSCRIPTS] = storedListJson.encodeToString(transcripts)
                }
            }
        }
    }

    override val storedPhotoDescriptions: StateFlow<List<StoredPhotoDescription>> = value(emptyList()) { preferences ->
        preferences[STORED_PHOTO_DESCRIPTIONS]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<StoredPhotoDescription>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setStoredPhotoDescriptions(descriptions: List<StoredPhotoDescription>) {
        scope.launch {
            edit { preferences ->
                if (descriptions.isEmpty()) {
                    preferences.remove(STORED_PHOTO_DESCRIPTIONS)
                } else {
                    preferences[STORED_PHOTO_DESCRIPTIONS] = storedListJson.encodeToString(descriptions)
                }
            }
        }
    }

    override val storedTriageVerdicts: StateFlow<List<StoredTriageVerdict>> = value(emptyList()) { preferences ->
        preferences[STORED_TRIAGE_VERDICTS]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<StoredTriageVerdict>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setStoredTriageVerdicts(verdicts: List<StoredTriageVerdict>) {
        scope.launch {
            edit { preferences ->
                if (verdicts.isEmpty()) {
                    preferences.remove(STORED_TRIAGE_VERDICTS)
                } else {
                    preferences[STORED_TRIAGE_VERDICTS] = storedListJson.encodeToString(verdicts)
                }
            }
        }
    }

    override val chatSnoozes: StateFlow<List<ChatSnooze>> = value(emptyList()) { preferences ->
        preferences[CHAT_SNOOZES]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<ChatSnooze>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setChatSnoozes(snoozes: List<ChatSnooze>) {
        scope.launch {
            edit { preferences ->
                if (snoozes.isEmpty()) preferences.remove(CHAT_SNOOZES) else preferences[CHAT_SNOOZES] = storedListJson.encodeToString(snoozes)
            }
        }
    }

    override val videoPositions: StateFlow<List<VideoPosition>> = value(emptyList()) { preferences ->
        preferences.videoPositions()
    }

    private fun Preferences.videoPositions(): List<VideoPosition> = this[VIDEO_POSITIONS]?.let { stored ->
        runCatching { storedListJson.decodeFromString<List<VideoPosition>>(stored) }.getOrNull()
    }.orEmpty()

    override fun updateVideoPositions(transform: (List<VideoPosition>) -> List<VideoPosition>) {
        scope.launch {
            edit { preferences ->
                val updated = transform(preferences.videoPositions())
                if (updated.isEmpty()) preferences.remove(VIDEO_POSITIONS) else preferences[VIDEO_POSITIONS] = storedListJson.encodeToString(updated)
            }
        }
    }

    override val chatColors: StateFlow<List<StoredChatColor>> = value(emptyList()) { preferences ->
        preferences[CHAT_COLORS]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<StoredChatColor>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setChatColors(colors: List<StoredChatColor>) {
        scope.launch {
            edit { preferences ->
                if (colors.isEmpty()) preferences.remove(CHAT_COLORS) else preferences[CHAT_COLORS] = storedListJson.encodeToString(colors)
            }
        }
    }

    override val chatLabels: StateFlow<List<StoredChatLabel>> = value(emptyList()) { preferences ->
        preferences[CHAT_LABELS]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<StoredChatLabel>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setChatLabels(labels: List<StoredChatLabel>) {
        scope.launch {
            edit { preferences ->
                if (labels.isEmpty()) preferences.remove(CHAT_LABELS) else preferences[CHAT_LABELS] = storedListJson.encodeToString(labels)
            }
        }
    }

    override val labelAssignments: StateFlow<List<StoredLabelAssignment>> = value(emptyList()) { preferences ->
        preferences[LABEL_ASSIGNMENTS]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<StoredLabelAssignment>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setLabelAssignments(assignments: List<StoredLabelAssignment>) {
        scope.launch {
            edit { preferences ->
                if (assignments.isEmpty()) {
                    preferences.remove(LABEL_ASSIGNMENTS)
                } else {
                    preferences[LABEL_ASSIGNMENTS] = storedListJson.encodeToString(assignments)
                }
            }
        }
    }

    override val textShortcuts: StateFlow<List<TextShortcut>> = value(emptyList()) { preferences ->
        preferences[TEXT_SHORTCUTS]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<TextShortcut>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setTextShortcuts(shortcuts: List<TextShortcut>) {
        scope.launch {
            edit { preferences ->
                if (shortcuts.isEmpty()) preferences.remove(TEXT_SHORTCUTS) else preferences[TEXT_SHORTCUTS] = storedListJson.encodeToString(shortcuts)
            }
        }
    }
}
