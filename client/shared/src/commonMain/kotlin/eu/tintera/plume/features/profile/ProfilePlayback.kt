package eu.tintera.plume.features.profile

import co.touchlab.kermit.Logger
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.audio.MusicQueue
import eu.tintera.plume.core.audio.QueueTrack
import eu.tintera.plume.core.audio.VoiceKey
import eu.tintera.plume.core.audio.VoicePlayer
import eu.tintera.plume.core.files.FileOpener
import eu.tintera.plume.core.telegram.ChatProfile
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.ProfileRepository
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.document_download_failed
import eu.tintera.plume.resources.document_open_failed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Přehrávání a soubory v profilu: hudba a hlasovky ze záložek (týž přehrávač jako v konverzaci),
 * stažení a otevření souboru a hudba v profilu člověka.
 *
 * Část [ChatProfileViewModel] — ten na ni deleguje.
 */
internal class ProfilePlayback(
    private val slot: AccountSlot,
    private val chatId: Long,
    private val state: MutableStateFlow<ChatProfileState>,
    private val scope: CoroutineScope,
    private val profiles: ProfileRepository,
    private val files: FileRepository,
    private val fileOpener: FileOpener,
    private val voicePlayer: VoicePlayer,
    private val musicQueue: MusicQueue,
    private val logger: Logger,
) {
    /** Běžící stahování podle `fileId`; druhé ťuknutí ho zruší. */
    private val documentJobs = mutableMapOf<Int, Job>()

    /**
     * Skladba ze záložky Hudba: pustí ji, nebo pozastaví. Hraje TENTÝŽ `VoicePlayer` jako
     * v konverzaci pod profilem, takže tam je vidět průběh a po dohrání naváže další skladba.
     * U ucha nepřepíná do sluchátka, jako hudba v bublině.
     */
    fun toggleMusic(messageId: Long) {
        val audio = state.value.sharedMessage(messageId)?.media as? MessageMedia.Audio ?: return
        musicQueue.toggle(slot, chatId, messageId, audio, rememberPosition = state.value.profile?.isSecretChat != true)
    }

    /**
     * Hlasovka ze záložky: hraje tímtéž přehrávačem a klíčem jako v konverzaci, takže po návratu
     * do chatu běží dál ve své bublině. Stahuje se až tímhle ťuknutím.
     */
    fun toggleVoice(messageId: Long) {
        val voice = state.value.sharedMessage(messageId)?.media as? MessageMedia.VoiceNote ?: return
        // Pozice v dlouhé hlasovce se pamatuje jako v konverzaci, v tajném chatu ne.
        val secret = state.value.profile?.isSecretChat == true
        voicePlayer.toggle(VoiceKey(slot, chatId, messageId), resumeKey = voice.fileKey.takeUnless { secret }) {
            when (val file = files.file(voice.fileId).first { it is FileState.Ready || it is FileState.Failed }) {
                is FileState.Ready -> file.path
                is FileState.Failed -> error(file.message)
                else -> error("Nedosažitelné")
            }
        }
    }

    /**
     * Soubor se stáhne a předá systému — táž cesta jako v konverzaci, včetně průběhu v řádku
     * a druhého ťuknutí jako zrušení.
     */
    fun openDocument(messageId: Long) {
        val document = state.value.sharedMessage(messageId)?.media as? MessageMedia.Document ?: return

        documentJobs.remove(document.fileId)?.let { running ->
            running.cancel()
            // Zrušit i stahování v TDLib — jinak by soubor tekl dál a potichu se dostáhl.
            scope.launch { files.cancelDownload(document.fileId) }
            state.update { it.copy(documentDownloads = it.documentDownloads - document.fileId) }
            return
        }

        state.update { it.copy(documentDownloads = it.documentDownloads + (document.fileId to 0f)) }
        documentJobs[document.fileId] = scope.launch {
            try {
                // Ťuknutí je výslovný pokyn: stahování se spustí znovu, i kdyby předchozí viselo.
                files.retryDownload(document.fileId)
                val states = files.file(document.fileId).onEach { fileState ->
                    if (fileState is FileState.Downloading) {
                        state.update { it.copy(documentDownloads = it.documentDownloads + (document.fileId to fileState.progress)) }
                    }
                }
                // Na rozběh se čeká jen chvíli, na dokončení pak jak dlouho je potřeba.
                val started = withTimeoutOrNull(DOWNLOAD_START_TIMEOUT) { states.first { it !is FileState.Pending } }
                val file = started?.let { first ->
                    if (first is FileState.Ready || first is FileState.Failed) {
                        first
                    } else {
                        states.first { it is FileState.Ready || it is FileState.Failed }
                    }
                }
                when (file) {
                    is FileState.Ready -> if (!fileOpener.open(file.path, document.mimeType)) {
                        state.update { it.copy(error = UiText(Res.string.document_open_failed)) }
                    }
                    else -> state.update { it.copy(error = UiText(Res.string.document_download_failed)) }
                }
            } finally {
                // I při zrušení musí průběh ze stavu zmizet.
                documentJobs.remove(document.fileId)
                state.update { it.copy(documentDownloads = it.documentDownloads - document.fileId) }
            }
        }
    }

    /** Soubor první skladby, ke kterému je načtený [ChatProfileState.profileAudios]. */
    private var profileAudiosFor: Int? = null

    /**
     * Hudba v profilu: celý seznam se dočte, až když profil nějakou má, a znovu, když se změní
     * první skladba (přidaná, odebraná, přeřazená — `UserFullInfo` přijde updatem). Do té doby
     * se ukazuje aspoň ta první, kterou profil nese sám.
     */
    fun syncProfileAudios(profile: ChatProfile) {
        val first = profile.firstProfileAudio
        val userId = profile.userId
        if (first == null || userId == null) {
            profileAudiosFor = null
            state.update { it.copy(profileAudios = null) }
            return
        }
        if (profileAudiosFor == first.fileId) return
        profileAudiosFor = first.fileId
        state.update { it.copy(profileAudios = it.profileAudios ?: listOf(first)) }
        scope.launch {
            profiles.profileAudios(userId)
                .onSuccess { audios -> if (audios.isNotEmpty()) state.update { it.copy(profileAudios = audios) } }
                .onFailure { failure -> logger.w(failure) { "Hudbu v profilu se nepodařilo načíst." } }
        }
    }

    /**
     * Skladba z hudby v profilu: pustí ji, nebo pozastaví. Hraje fronta hudby se seznamem
     * z profilu, takže po dohrání naváže další skladba profilu a notifikace má „další"
     * i „předchozí". Id skladby ve frontě je záporné id souboru ([profileAudioKey]) — skladba
     * v profilu není zpráva a s id zpráv chatu se potkat nesmí.
     */
    fun toggleProfileAudio(index: Int) {
        val audios = state.value.profileAudios ?: return
        musicQueue.togglePlaylist(slot, chatId, audios.map { QueueTrack(profileAudioKey(it.fileId), it) }, index)
    }
}

/** Na rozběh stahování se čeká jen chvíli; bez toho by mrtvé spojení nechalo kolečko točit se napořád. */
private const val DOWNLOAD_START_TIMEOUT = 10_000L
