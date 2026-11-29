package eu.tintera.plume.features.conversation

import androidx.compose.runtime.Immutable
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.language.LanguageDetector
import eu.tintera.plume.core.settings.AccountSettings
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType
import eu.tintera.plume.core.translation.OnDeviceTranslator
import eu.tintera.plume.core.translation.deviceTranslationCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Přeložený text zprávy; odkazy, které překlad nechal beze změny, zůstanou klikací. */
@Immutable
data class TranslatedText(val text: String, val entities: List<MessageEntity>)

/** Proč chat překládat nejde. */
enum class ChatTranslationProblem { TargetUnsupported, DownloadFailed }

/** Stav překladu celého chatu — pruh nad konverzací a výměna textu v bublinách. */
@Immutable
data class ChatTranslation(
    /** Jazyk překladu (kód serverového překladu, jako v sheetu „Přeložit"). */
    val target: String,
    /** Zpráva → překlad. Zprávy, které jsou už v cílovém jazyce nebo jazyk nepoznal, tu nejsou. */
    val translations: Map<Long, TranslatedText> = emptyMap(),
    /** Uživatel si ťukl na „Zobrazit originál": překlady zůstávají, jen se nekreslí. */
    val showOriginal: Boolean = false,
    /**
     * Jazyky (kódy ML Kit), jejichž balíček v telefonu chybí — zdroj i cíl, podle toho, který
     * opravdu není; pruh je vyjmenuje a nabídne stažení.
     */
    val missing: Set<String> = emptySet(),
    val downloading: Boolean = false,
    val problem: ChatTranslationProblem? = null,
)

/**
 * **Překlad celého chatu v telefonu** (⋮ → Přeložit chat): text zpráv v načteném okně se v bublinách
 * vymění za překlad z ML Kit (`OnDeviceTranslator`) a nad konverzací stojí pruh, že jde o strojový
 * překlad. Nic neodchází na server a nechce to Premium (překlad chatu od Telegramu ho chce).
 *
 * - **Překládá se jen to, co je v okně** (`state.messages`), a s každou dotaženou stránkou, novou nebo
 *   upravenou zprávou zbytek. Celá historie ne — u velkých chatů by to trvalo a nikdo ji nečte.
 * - **Jazyk každé zprávy rozpozná zařízení** (`LanguageDetector`); zpráva v cílovém jazyce zůstane.
 *   Krátkou nebo nejistou příchozí zprávu („ok", „Zítra?") rozpoznání nepozná — vezme se jazyk,
 *   který v chatu převládá. Odchozí ne: vlastní „Jo" by se „přeložilo" z cizího jazyka do češtiny.
 * - **Balíčky se nestahují samy** (desítky MB): pruh je nabídne pro jazyky, které chybí.
 * - **Kopírování, úprava a odpověď berou originál** — výměna je jen v blocích seznamu
 *   ([withTranslations]), `state.messages` zůstávají, jak přišly.
 * - **Zapnutí se pamatuje pro chat** (`AccountSettings.translatedChats`) a po otevření se obnoví.
 *
 * Část [ConversationViewModel] — ten na ni deleguje.
 */
internal class ConversationChatTranslation(
    private val chatId: Long,
    private val state: MutableStateFlow<ConversationState>,
    private val scope: CoroutineScope,
    private val account: AccountSettings,
    private val translator: OnDeviceTranslator?,
    private val detector: LanguageDetector,
    /** Jazyk překladu: tentýž jako u překladu jedné zprávy. */
    private val target: () -> String,
    private val logger: Logger,
) {
    /** Jde to tady vůbec (Android s ML Kit)? Jinak se položka v nabídce nekreslí. */
    val available: Boolean get() = translator != null

    private var job: Job? = null

    /** Zprávy, které už jsou hotové (přeložené, nebo není co překládat): id → text, ze kterého se vycházelo. */
    private val done = HashMap<Long, String>()
    private var doneFor: String? = null

    /** Jazyky zpráv, kterým chybí balíček (svůj nebo cílového jazyka) — co stáhne [downloadMissing]. */
    private var pendingSources: Set<String> = emptySet()

    /** Obnoví překlad, který si uživatel v chatu zapnul minule. */
    fun restore() {
        if (translator == null) return
        scope.launch {
            val chats = account.translatedChats.first { it != null }.orEmpty()
            if (chatId in chats) activate()
        }
    }

    fun start() {
        if (translator == null) return
        account.setChatTranslated(chatId, true)
        activate()
    }

    fun stop() {
        account.setChatTranslated(chatId, false)
        job?.cancel()
        job = null
        done.clear()
        state.update { it.copy(chatTranslation = null) }
    }

    fun toggleOriginal() {
        state.update { current -> current.copy(chatTranslation = current.chatTranslation?.let { it.copy(showOriginal = !it.showOriginal) }) }
    }

    /** Stáhne chybějící balíčky a přeloží, co kvůli nim zůstalo v originále. */
    fun downloadMissing() {
        val translator = translator ?: return
        val current = state.value.chatTranslation?.takeIf { it.missing.isNotEmpty() && !it.downloading } ?: return
        val target = deviceTranslationCode(current.target) ?: return
        val sources = pendingSources
        update { it.copy(downloading = true, problem = null) }
        scope.launch {
            val failed = sources.any { source -> translator.download(source, target).onFailure { logger.w(it) { "Balíček $source → $target se nestáhl." } }.isFailure }
            update { it.copy(downloading = false, missing = emptySet(), problem = if (failed) ChatTranslationProblem.DownloadFailed else null) }
            if (!failed) translate(state.value.messages)
        }
    }

    private fun activate() {
        if (job != null) return
        state.update { it.copy(chatTranslation = ChatTranslation(target())) }
        job = scope.launch {
            // Nejnovější okno má přednost: dotažená stránka přeruší překlad té předchozí, hotové zůstane.
            state.map { it.messages }.distinctUntilChanged().collectLatest { translate(it) }
        }
    }

    private fun update(change: (ChatTranslation) -> ChatTranslation) =
        state.update { current -> current.copy(chatTranslation = current.chatTranslation?.let(change)) }

    private suspend fun translate(messages: List<ChatMessage>) {
        val translator = translator ?: return
        val language = target()
        if (doneFor != language) {
            // Jazyk překladu se mezitím změnil (sheet „Přeložit" → jiný jazyk): všechno znovu.
            done.clear()
            doneFor = language
            update { ChatTranslation(language, showOriginal = it.showOriginal) }
        }
        val target = deviceTranslationCode(language)?.takeIf(translator::supports) ?: run {
            update { it.copy(problem = ChatTranslationProblem.TargetUnsupported) }
            return
        }
        val models = HashMap<String, Boolean>()
        val missingSources = HashSet<String>()
        val detected = HashMap<Long, String?>()
        for (message in messages) {
            if (!message.translatable() || done[message.id] == message.text) continue
            detected[message.id] = detector.detect(message.text)?.let(::deviceTranslationCode)
        }
        // Převládající jazyk chatu (jen z cizích zpráv) pro krátké příchozí zprávy, které rozpoznání nepozná.
        val dominant = detected.values.filterNotNull().filter { it != target }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        for (message in messages) {
            if (!message.translatable() || done[message.id] == message.text) continue
            val source = detected[message.id] ?: dominant?.takeIf { !message.isOutgoing && message.id in detected }
            if (source == null || source == target || !translator.supports(source)) {
                done[message.id] = message.text
                continue
            }
            if (!models.getOrPut(source) { translator.hasModels(source, target) }) {
                missingSources += source
                continue
            }
            translator.translate(message.text, source, target)
                .onSuccess { text ->
                    done[message.id] = message.text
                    val translated = TranslatedText(text, carryLinks(message.text, message.entities, text))
                    update { it.copy(translations = it.translations + (message.id to translated)) }
                }
                .onFailure { logger.w(it) { "Zprávu ${message.id} se nepodařilo přeložit v telefonu." } }
        }
        pendingSources = missingSources
        val missing = if (missingSources.isEmpty()) {
            emptySet()
        } else {
            // Vestavěnou angličtinu `downloadedPacks` nevede; chybět nemůže.
            val installed = translator.downloadedPacks().mapTo(HashSet()) { it.language } + ENGLISH
            (missingSources + target).filterTo(LinkedHashSet()) { it !in installed }
        }
        update { it.copy(missing = missing) }
    }

    private fun ChatMessage.translatable(): Boolean = !isService && text.isNotBlank()

    private companion object {
        const val ENGLISH = "en"
    }
}

/**
 * Odkazy, zmínky, hashtagy a příkazy, které překlad nechal doslova (adresa, @jméno), zůstanou
 * klikací na novém místě; formátování (tučné, kurzíva) se ztratí — překlad ho neví kam dát.
 */
internal fun carryLinks(original: String, entities: List<MessageEntity>, translated: String): List<MessageEntity> {
    val used = HashSet<Int>()
    return entities.mapNotNull { entity ->
        val keep = entity.type is MessageEntityType.Link || entity.type is MessageEntityType.Mention ||
            entity.type is MessageEntityType.Hashtag || entity.type is MessageEntityType.BotCommand
        if (!keep || entity.offset < 0 || entity.offset + entity.length > original.length) return@mapNotNull null
        val piece = original.substring(entity.offset, entity.offset + entity.length)
        var at = translated.indexOf(piece)
        while (at >= 0 && at in used) at = translated.indexOf(piece, at + 1)
        if (at < 0) return@mapNotNull null
        used += at
        entity.copy(offset = at)
    }.sortedBy { it.offset }
}

/**
 * Zprávy s překladem místo textu, jak je kreslí seznam. Vrací tentýž seznam, když se nic nemění
 * (vypnutý překlad, originál, nic přeloženého).
 */
internal fun List<ChatMessage>.withTranslations(translation: ChatTranslation?): List<ChatMessage> {
    if (translation == null || translation.showOriginal || translation.translations.isEmpty()) return this
    if (none { it.id in translation.translations }) return this
    return map { message ->
        val translated = translation.translations[message.id] ?: return@map message
        message.copy(text = translated.text, entities = translated.entities, emojiOnlyCount = 0)
    }
}
