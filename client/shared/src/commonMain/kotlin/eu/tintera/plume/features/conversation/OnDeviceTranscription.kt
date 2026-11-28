package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.ai.transcriptionPrompt
import eu.tintera.plume.core.ai.variantFor
import eu.tintera.plume.core.ai.AiTask
import eu.tintera.plume.core.ai.AiModels
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.ai.AiProvider
import eu.tintera.ai.core.OnDeviceAi
import eu.tintera.ai.core.OnDeviceAiStatus
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.speech.SpeechDownload
import eu.tintera.plume.core.speech.SpeechLanguage
import eu.tintera.plume.core.speech.SpeechToText
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.OnDeviceFix
import eu.tintera.plume.core.telegram.SpeechTranscript
import eu.tintera.plume.core.telegram.platformLanguageCode
import kotlin.concurrent.Volatile
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull

private val logger = Logger.withTag("OnDeviceTranscription")

/** Běžná odpověď serveru přijde do vteřiny; déle se na jazyky nečeká. */
private val LANGUAGES_TIMEOUT = 3.seconds

/**
 * Přepis hlasovky nebo kolečka v telefonu, když ho server nedá (bez Premium a zkušebních
 * přepisů): Gemma se zvukovým vstupem (`OnDeviceAi.transcribe`), a když není, systém
 * ([SpeechToText]). Výsledek jde do [LocalTranscripts] — zprávu na serveru měnit nejde.
 *
 * Sdílí ho konverzace (`ConversationPlayback`) a přepis na žádost hodinek
 * (`WatchTranscriptionService` v `androidApp`): hodinky Gemmu nemají, telefon jim přepíše
 * a přepis zůstane i v telefonu.
 */
class OnDeviceTranscription(
    private val settings: AppSettings,
    private val files: FileRepository,
    private val local: LocalTranscripts,
    private val onDeviceAi: OnDeviceAi?,
    private val speechToText: SpeechToText?,
    /**
     * Jazyky řeči v hlasovkách chatu od serveru (`ConversationRepository.speechLanguages`);
     * `null` = neznámé (hodinky), pak se předpokládá jazyk aplikace.
     */
    private val speechLanguages: (suspend (chatId: Long) -> Result<List<String>>)? = null,
    /** Jak dlouho nanejvýš čekat na jazyky od serveru; potom se přepisuje jazykem aplikace. */
    private val languagesTimeout: Duration = LANGUAGES_TIMEOUT,
) {
    /**
     * Jazyky chatů od serveru, jednou na chat — mění se zřídka a ptát se u každé hlasovky je
     * zbytečné. Neměnná mapa místo zámku: přepisy běží souběžně (`appScope`) a souběh znamená
     * nanejvýš jeden dotaz navíc, ne poškozenou kolekci.
     */
    @Volatile
    private var chatLanguages = emptyMap<Long, List<String>>()

    /**
     * Server jazyky nedal (chyba nebo vypršel čas) — do konce procesu se už neptá. Účtu bez
     * Premium vrací `getSpeechRecognitionLanguages` u každého chatu „Too Many Requests: retry
     * after 32", a to až po ~32 s; ptát se znovu by jen zdrželo každý další přepis.
     */
    @Volatile
    private var languagesUnavailable = false

    private suspend fun languagesOf(chatId: Long): List<String> {
        chatLanguages[chatId]?.let { return it }
        val query = speechLanguages ?: return emptyList()
        if (languagesUnavailable) return emptyList()
        val languages = withTimeoutOrNull(languagesTimeout) { query(chatId) }?.getOrNull()
        if (languages == null) {
            languagesUnavailable = true
            return emptyList()
        }
        chatLanguages = chatLanguages + (chatId to languages)
        return languages
    }

    /**
     * Umí telefon přepisovat? Gemma (zapnutá AI, model se zvukem) nebo systém. Když ne, řekne
     * i co by pomohlo ([OnDeviceFix]) — uživatel s Gemini Nano jinak neměl jak poznat, že
     * přepis umí jen Gemma, nebo systém se staženým jazykem.
     */
    suspend fun check(
        enabled: Boolean = settings.onDeviceAiEnabled.value,
        models: AiModels = settings.onDeviceAiModels.value,
    ): OnDeviceCheck {
        if (gemmaTranscribes(enabled, models)) return OnDeviceCheck(available = true)
        return when (speechLanguage()) {
            SpeechLanguage.Installed -> OnDeviceCheck(available = true)
            // Jazyk pro rozpoznávač má desítky MB, Gemma gigabajty — radí se napřed on.
            SpeechLanguage.Downloadable -> OnDeviceCheck(available = false, fix = OnDeviceFix.DownloadSpeechLanguage)
            SpeechLanguage.Downloading -> OnDeviceCheck(available = false, fix = OnDeviceFix.SpeechLanguageDownloading)
            SpeechLanguage.Unsupported, null -> OnDeviceCheck(available = false, fix = gemmaFix(enabled, models))
        }
    }

    /**
     * Požádá systém o stažení jazyka aplikace pro rozpoznávač ([OnDeviceFix.DownloadSpeechLanguage]).
     * Stahuje systém a může se zeptat uživatele; vrátí, jak to dopadlo.
     */
    suspend fun downloadSpeechLanguage(): SpeechDownload {
        val speech = speechToText ?: return SpeechDownload.Failed
        return runCatching { speech.downloadLanguage(platformLanguageCode) }
            .onFailure { logger.w(it) { "Stažení jazyka pro rozpoznávač se nepovedlo." } }
            .getOrDefault(SpeechDownload.Failed)
    }

    /**
     * Přepíše záznam [fileId] zprávy [messageId] a vrátí výsledek; průběh zapisuje do
     * [LocalTranscripts]. Hotový přepis z dřívějška vrátí hned, rozpracovaný (třeba z konverzace)
     * dočká — znovu se nepřepisuje. Trvá vteřiny až desítky vteřin, volající ho pouští mimo
     * obrazovku (`appScope`), ať ho odchod z chatu nezruší.
     */
    suspend fun transcribe(chatId: Long, messageId: Long, fileId: Int): SpeechTranscript {
        when (val existing = local.get(chatId, messageId)) {
            is SpeechTranscript.Done -> return existing
            is SpeechTranscript.Pending -> return local.state.map { it[chatId to messageId] }.first { it !is SpeechTranscript.Pending }
                ?: SpeechTranscript.Failed(SpeechTranscript.Failed.Reason.Other)
            else -> Unit
        }
        local.set(chatId, messageId, SpeechTranscript.Pending(""))
        val result = try {
            coroutineScope {
                // Jazyky se zjišťují souběžně se stažením souboru, ať dotaz na server přepis nezdrží.
                val languagesQuery = async { languagesOf(chatId) }
                val file = files.file(fileId).first { it is FileState.Ready || it is FileState.Failed }
                val path = (file as? FileState.Ready)?.path ?: throw IllegalStateException("Soubor $fileId se nestáhl")
                var text = ""
                // Gemma má přednost (přepisuje i interpunkci a smysl), systém je záloha pro telefony
                // bez ní — rozhoduje se až teď, stav se mohl od nabídky změnit.
                val models = settings.onDeviceAiModels.value
                val ai = onDeviceAi
                val speech = speechToText
                // Jazyk řeči podle chatu (server ví, jak se v něm mluví), jinak jazyk aplikace: česká
                // aplikace s anglickým kamarádem by jinak přepisovala angličtinu jako češtinu.
                val languages = languagesQuery.await()
                val chunks: Flow<String> = when {
                    ai != null && gemmaTranscribes(settings.onDeviceAiEnabled.value, models) ->
                        ai.transcribe(
                            ai.variantFor(AiTask.Transcription, models),
                            path,
                            transcriptionPrompt(gemmaLanguageHint(languages, platformLanguageCode)),
                        ).map { it.text }
                    speech != null && systemTranscribes() -> speech.transcribe(path, systemLanguage(speech, languages))
                    else -> throw IllegalStateException("Přepis v telefonu už není k dispozici")
                }
                chunks.collect { chunk ->
                    text = chunk
                    local.set(chatId, messageId, SpeechTranscript.Pending(text))
                }
                if (text.isBlank()) SpeechTranscript.Failed(SpeechTranscript.Failed.Reason.Other) else SpeechTranscript.Done(text.trim())
            }
        } catch (e: CancellationException) {
            local.set(chatId, messageId, SpeechTranscript.Failed(SpeechTranscript.Failed.Reason.Other))
            throw e
        } catch (e: Exception) {
            logger.w(e) { "Přepis zprávy $messageId v telefonu se nepovedl." }
            SpeechTranscript.Failed(SpeechTranscript.Failed.Reason.Other)
        }
        local.set(chatId, messageId, result)
        return result
    }

    /** Přepíše Gemma (zapnutá AI, model se zvukovým vstupem zapnutý a připravený)? */
    private suspend fun gemmaTranscribes(enabled: Boolean, models: AiModels): Boolean {
        val ai = onDeviceAi ?: return false
        return enabled && runCatching { ai.canTranscribe(ai.variantFor(AiTask.Transcription, models)) }.getOrDefault(false)
    }

    /**
     * Co zapnout, aby přepisovala Gemma; `null`, když ji zařízení neunese (iOS, desktop, slabý
     * telefon) — pak nepomůže nic v telefonu.
     */
    private suspend fun gemmaFix(enabled: Boolean, models: AiModels): OnDeviceFix? {
        val ai = onDeviceAi ?: return null
        val supported = runCatching { ai.status(models.variant(AiProvider.Gemma)) != OnDeviceAiStatus.Unsupported }
            .getOrDefault(false)
        return when {
            !supported -> null
            !enabled -> OnDeviceFix.EnableAi
            // Gemma jde zapnout VEDLE Nano: přepis dostane sama, text zůstane na Nano.
            AiProvider.Gemma !in models.enabled -> OnDeviceFix.SwitchToGemma
            else -> OnDeviceFix.DownloadGemma
        }
    }

    /**
     * Jak je na tom systém telefonu ([SpeechToText]) s jazykem aplikace; `null` bez rozpoznávače.
     * Nezávisle na volbě AI v zařízení: není to jazykový model, zvuk telefon neopouští — stejná
     * povaha jako rozpoznání textu z fotky, které taky žádnou volbu nemá.
     */
    private suspend fun speechLanguage(): SpeechLanguage? {
        val speech = speechToText ?: return null
        return runCatching { speech.language(platformLanguageCode) }.getOrDefault(SpeechLanguage.Unsupported)
    }

    private suspend fun systemTranscribes(): Boolean = speechLanguage() == SpeechLanguage.Installed

    /**
     * Jazyk pro systémový rozpoznávač: první jazyk chatu, který má telefon stažený, jinak jazyk
     * aplikace (ten stažený je — jinak by přepis nebyl k dispozici, viz [check]).
     */
    private suspend fun systemLanguage(speech: SpeechToText, chatLanguages: List<String>): String =
        speechLanguageCandidates(chatLanguages, platformLanguageCode).firstOrNull { code ->
            code == platformLanguageCode || runCatching { speech.language(code) }.getOrNull() == SpeechLanguage.Installed
        } ?: platformLanguageCode
}

/**
 * Napověda jazyka pro Gemmu: nejpravděpodobnější jazyk chatu (celý tag, „en-US"), jinak jazyk
 * aplikace. Prompt jen napovídá, model píše jazykem, který slyší.
 */
internal fun gemmaLanguageHint(chatLanguages: List<String>, appLanguage: String): String =
    chatLanguages.firstOrNull { it.isNotBlank() } ?: appLanguage

/**
 * Kandidáti pro systémový rozpoznávač v pořadí, v jakém se zkoušejí: jazyky chatu jako
 * primární subtag („cs-CZ" → „cs"; rozpoznávač porovnává začátkem tagu), bez opakování,
 * a nakonec jazyk aplikace.
 */
internal fun speechLanguageCandidates(chatLanguages: List<String>, appLanguage: String): List<String> =
    (chatLanguages.map { it.substringBefore('-').substringBefore('_').lowercase() }.filter { it.isNotBlank() } + appLanguage)
        .distinct()

/** Výsledek [OnDeviceTranscription.check]: přepíše telefon, a když ne, co by pomohlo. */
data class OnDeviceCheck(val available: Boolean, val fix: OnDeviceFix? = null)
