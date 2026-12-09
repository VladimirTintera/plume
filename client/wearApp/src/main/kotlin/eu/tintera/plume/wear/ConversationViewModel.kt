package eu.tintera.plume.wear

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ContentAccess
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.LiveConversation
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.SpeechTranscript
import eu.tintera.plume.core.telegram.TranscribeOffer
import eu.tintera.plume.core.telegram.platformLanguageCode
import eu.tintera.plume.core.telegram.transcribeOffer
import eu.tintera.plume.core.speech.SpeechToText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import eu.tintera.plume.ui.model.readOnlyReason
import org.jetbrains.compose.resources.StringResource
import eu.tintera.plume.ui.model.speechTranscript

private val logger = Logger.withTag("WearConversation")

/** Jak dlouho se čeká na přepis ze serveru, než přijde na řadu telefon. */
private val SERVER_TIMEOUT = 60.seconds

/** Kolik zpráv se načte při otevření a při každém dočtení — na hodinkách se dlouhá historie nečte. */
private const val PAGE = 30

/**
 * Stav konverzace: zprávy, dočítání starší historie a citované zprávy, s odběry od TDLib.
 *
 * **Ve ViewModelu, ne v kompozici obrazovky.** Výběr reakce a nahrávání hlasovky jsou
 * samostatné cesty navigace; obrazovka konverzace při nich opustí kompozici. Se
 * stavem v `remember` se po návratu sestavila znovu, načetla zprávy a sjela na nejnovější —
 * reakce na starší zprávu tak uživatele vždycky vrátila dolů (nahlášeno z Pixel Watch).
 * ViewModel patří položce navigace a žije, dokud je konverzace v zásobníku.
 *
 * Otevřený chat se TDLib ohlásí (`openChat`) při vzniku a zavře (`closeChat`) až při zániku —
 * i během výběru reakce je chat pořád otevřený. Přečtené se hlásí jen to, co je na displeji
 * ([markViewed], pravidlo z `core` jako na telefonu) — dřív celá načtená stránka.
 */
class ConversationViewModel(
    private val chatId: Long,
    private val conversations: ConversationRepository,
    private val appScope: CoroutineScope,
    private val chats: ChatRepository,
    private val files: FileRepository,
    private val phone: PhoneTranscription,
    private val speech: SpeechToText,
) : ViewModel() {

    private val live = LiveConversation(chatId, conversations, pageSize = PAGE, logTag = "WearConversation", chats = chats)

    val messages: List<ChatMessage>? get() = live.messages
    val failed: Boolean get() = live.failed

    /** Běží dočítání starší historie. */
    val loadingOlder: Boolean get() = live.loadingOlder

    /** Citované zprávy, které v načtené historii nejsou (dočtené z TDLib); `null` = zpráva neexistuje. */
    val quoted: Map<Long, ChatMessage?> get() = live.quoted

    /**
     * Smí se do chatu psát (`canWriteTo` z `core`, jako telefon a televize). Dřív hodinky
     * nabízely Odpovědět, hlasovku i samolepku i v kanálu, kam psát nejde.
     */
    val canWrite: Boolean get() = live.canWrite

    /** Které druhy obsahu chat přijme (hlasovky, samolepky), `contentAccessOf` z `core`. */
    val content: ContentAccess get() = live.content

    /** Proč psát nejde (`readOnlyReason` z ui-model); `null`, když jde, nebo je to kanál. */
    val readOnlyNote: StringResource? get() = if (live.canWrite) null else readOnlyReason(live.info?.writeAccess)

    /** Do které vlastní zprávy protějšek přečetl; `null`, dokud ho neznáme (viz [LiveConversation]). */
    val lastReadOutboxId: Long? get() = live.lastReadOutboxId

    /**
     * Přepisy hlasovek vyžádané na hodinkách (z telefonu nebo z hodinek), podle id zprávy. Přepis
     * ze serveru nese sama zpráva (`VoiceNote.transcript`); tady je, co server nedal. Jen v paměti
     * konverzace — telefon si svůj přepis uloží sám (`LocalTranscripts`).
     */
    var transcripts by mutableStateOf<Map<Long, SpeechTranscript>>(emptyMap())
        private set

    /** Proč nevyšel nepovedený přepis v [transcripts]; hodinky ho ukážou místo obecné hlášky. */
    var transcribeFailures by mutableStateOf<Map<Long, TranscribeFailure>>(emptyMap())
        private set

    /**
     * Nejnovější zpráva, na kterou už seznam sjel. Po návratu z vedlejší obrazovky se nesjíždí
     * znovu (pozici drží uložený stav seznamu), dolů jen s opravdu novou zprávou.
     */
    var scrolledToId: Long? = null

    init {
        viewModelScope.launch {
            live.subscribe(this)
            live.loadLatest()
        }
    }

    /**
     * Přepíše hlasovku: napřed server (Premium nebo zkušební přepisy — umí to nejlíp), pak telefon
     * (Gemma nebo systémový rozpoznávač, [PhoneTranscription]), nakonec systémový rozpoznávač
     * hodinek ([speech]). Každý krok, který nejde nebo selže, předá dalšímu; až když nevyjde
     * žádný, je přepis nepovedený.
     */
    fun transcribe(messageId: Long) {
        val voice = messages?.firstOrNull { it.id == messageId }?.media as? MessageMedia.VoiceNote ?: return
        if (transcripts[messageId] is SpeechTranscript.Pending) return
        setTranscript(messageId, SpeechTranscript.Pending(""))
        viewModelScope.launch {
            fromServer(messageId, voice.durationSeconds)?.let { return@launch setTranscript(messageId, SpeechTranscript.Done(it)) }
            val phone = fromPhone(messageId)
            if (phone is PhoneResult.Done) return@launch setTranscript(messageId, SpeechTranscript.Done(phone.text))
            val watchTries = watchTranscribes()
            if (watchTries) onWatch(messageId, voice.fileId)?.let { return@launch setTranscript(messageId, SpeechTranscript.Done(it)) }
            // Co poradit: důvod z telefonu, když se dá něco udělat (zapnout Gemmu, přihlásit
            // týž účet). Telefon mimo dosah s rozběhnutým přepisem na hodinkách ale znamená, že
            // se nepovedl ten na hodinkách, a „telefon není v dosahu" by mátlo.
            val reason = (phone as PhoneResult.Failed).reason
            val shown = if (watchTries && reason !is TranscribeFailure.PhoneCantTranscribe && reason != TranscribeFailure.WrongAccount) {
                TranscribeFailure.Other
            } else {
                reason
            }
            transcribeFailures = transcribeFailures + (messageId to shown)
            setTranscript(messageId, SpeechTranscript.Failed(SpeechTranscript.Failed.Reason.Other))
        }
    }

    private fun setTranscript(messageId: Long, transcript: SpeechTranscript) {
        transcripts = transcripts + (messageId to transcript)
    }

    /**
     * Přepis ze serveru, jestli ho server dá ([transcribeOffer]). Výsledek nevrací volání, přijde
     * úpravou zprávy — čeká se na hotový nebo nepovedený přepis v obsahu zprávy.
     */
    private suspend fun fromServer(messageId: Long, durationSeconds: Int): String? {
        if (transcribeOffer(chats.isPremium.value, chats.speechTrial.value, durationSeconds) != TranscribeOffer.Available) return null
        conversations.recognizeSpeech(chatId, messageId).onFailure {
            logger.i { "Server přepis zprávy $messageId nepřijal, zkusí se telefon." }
            return null
        }
        val result = withTimeoutOrNull(SERVER_TIMEOUT) {
            snapshotFlow { messages?.firstOrNull { it.id == messageId }?.speechTranscript() }
                .first { it is SpeechTranscript.Done || it is SpeechTranscript.Failed }
        }
        return (result as? SpeechTranscript.Done)?.text
    }

    /** Přepis v telefonu; účet hodinek jde s žádostí, telefon na jiném účtu nepřepisuje. */
    private suspend fun fromPhone(messageId: Long): PhoneResult {
        val account = chats.savedMessagesChatId.value ?: return PhoneResult.Failed(TranscribeFailure.Other)
        return phone.transcribe(account, chatId, messageId)
    }

    /** Umí systémový rozpoznávač hodinek jazyk aplikace (Wear OS 4+, nainstalovaný jazyk)? */
    private suspend fun watchTranscribes(): Boolean = runCatching { speech.canTranscribe(platformLanguageCode) }.getOrDefault(false)

    /** Systémový rozpoznávač hodinek, průběh rovnou ukazuje. */
    private suspend fun onWatch(messageId: Long, fileId: Int): String? = runCatching {
        val file = files.file(fileId).first { it is FileState.Ready || it is FileState.Failed }
        val path = (file as? FileState.Ready)?.path ?: return null
        var text = ""
        speech.transcribe(path, platformLanguageCode).collect { chunk ->
            text = chunk
            setTranscript(messageId, SpeechTranscript.Pending(chunk))
        }
        text.trim().takeIf { it.isNotEmpty() }
    }.onFailure { logger.w(it) { "Přepis zprávy $messageId na hodinkách se nepovedl." } }.getOrNull()

    /**
     * Ohlásí zhlédnuté zprávy z viditelných položek (`ReportViewed` na obrazovce). Klíč položky
     * je na hodinkách id zprávy (u alba nejstarší), ne `itemKeys` jako na televizi.
     */
    fun markViewed(visibleKeys: Set<Long>) {
        viewModelScope.launch { live.markViewed(visibleKeys) { it.id } }
    }

    /** Zpráva odeslaná z hodinek (dočasné id), viz [LiveConversation.add]. */
    fun add(message: ChatMessage) = live.add(message)

    /** Dočte starší zprávy od nejstarší načtené; prázdná stránka = začátek chatu. */
    fun loadOlder() {
        viewModelScope.launch { live.loadOlder() }
    }

    // Zavření v aplikačním scope: viewModelScope je v tu chvíli už zrušený.
    override fun onCleared() {
        appScope.launch { conversations.closeChat(chatId) }
    }
}
