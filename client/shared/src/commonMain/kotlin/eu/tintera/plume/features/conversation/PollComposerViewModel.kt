package eu.tintera.plume.features.conversation

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.Country
import eu.tintera.plume.core.telegram.TelegramSession
import eu.tintera.plume.core.telegram.POLL_ANSWER_MAX
import eu.tintera.plume.core.telegram.POLL_EXPLANATION_MEDIA
import eu.tintera.plume.core.telegram.PollDraft
import eu.tintera.plume.core.telegram.PollLimits
import eu.tintera.plume.core.telegram.PollComposerMode
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.telegram.SendOptions
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.poll_compose_send_failed
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ReplyQuote
import eu.tintera.plume.core.telegram.OutgoingAttachment
import eu.tintera.plume.core.telegram.POLL_QUESTION_MEDIA
import eu.tintera.plume.core.telegram.PlaceRepository
import eu.tintera.plume.core.telegram.PollDraftMedia
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock

/** Stav odesílání formuláře; text polí je Compose stav přímo ve ViewModelu. */
data class PollComposerStatus(
    /** V kanálu je anketa vždycky anonymní — přepínač se pak nekreslí. */
    val isChannel: Boolean = false,
    /** V Uložených zprávách nemá „bez zvuku" komu ušetřit zvuk. */
    val isSavedMessages: Boolean = false,
    /**
     * Meze od serveru. Strop doby platí i pro vlastní čas uzavření (`0` = konec se nastavit nedá),
     * strop zemí `0` = omezení zemí se nenabízí.
     */
    val limits: PollLimits = PollLimits(maxAnswers = DEFAULT_MAX_ANSWERS, maxOpenPeriodSeconds = 0),
    /** Nabízené doby trvání; prázdné = volba doby se nekreslí. */
    val durations: List<Int> = emptyList(),
    /** Země pro výběr; načtou se až při prvním otevření výběru. */
    val countries: List<Country> = emptyList(),
    /** Citovaná zpráva, když se anketou odpovídá; `null`, dokud se nenačte, nebo bez odpovědi. */
    val replyTo: ChatMessage? = null,
    /** Název chatu — citace ho ukáže v soukromém chatu, kde TDLib jméno odesílatele nevyplňuje. */
    val chatTitle: String? = null,
    val sending: Boolean = false,
    val sent: Boolean = false,
    val error: UiText? = null,
)

/**
 * Formulář nové ankety.
 *
 * **Text polí je Compose stav, ne `StateFlow`** — hodnota vrácená o dispatch později by
 * poskakovala kurzorem (viz „Úprava profilu" v `docs/poznatky/nastaveni.md`). Ve ViewModelu, ne v obrazovce,
 * aby rozepsaná anketa přežila otočení.
 */
class PollComposerViewModel(
    val chatId: Long,
    /** Vynucený druh od tlačítka bota; přepínač kvízu se pak nekreslí. */
    val mode: PollComposerMode,
    /**
     * Odpověď rozepsaná v konverzaci, když se formulář otevřel; anketa pak odejde jako odpověď.
     * Po odeslání ji formulář ohlásí konverzaci jako spotřebovanou ([replyRequests]).
     */
    replyToMessageId: Long?,
    private val replyQuote: ReplyQuote?,
    private val repository: ConversationRepository,
    /** Jen kvůli seznamu zemí (`getCountries`) — tentýž, ze kterého bere přihlášení. */
    private val session: TelegramSession,
    private val placeRepository: PlaceRepository,
    private val replyRequests: ConversationReplyRequests,
) : ViewModel() {

    /** Odpověď, se kterou anketa odejde; `null` = bez odpovědi (nebo ji uživatel zahodil). */
    var replyToMessageId by mutableStateOf(replyToMessageId)
        private set

    var question by mutableStateOf("")
    val answers = mutableStateListOf("", "")
    var anonymous by mutableStateOf(true)
    var multipleAnswers by mutableStateOf(false)
    var shuffle by mutableStateOf(false)
    var quiz by mutableStateOf(mode == PollComposerMode.QuizOnly)

    /** Ostatní smějí přidávat odpovědi — jen u běžné neanonymní ankety mimo kanál. */
    var allowAddingOptions by mutableStateOf(false)

    /** Správné odpovědi kvízu jako indexy POLÍ v [answers]. */
    var correct by mutableStateOf(emptySet<Int>())
    var explanation by mutableStateOf("")

    var description by mutableStateOf("")

    /** Za kolik sekund se anketa uzavře; `0` = bez omezení (nebo vlastní čas). */
    var openPeriod by mutableStateOf(0)
        private set

    /** Vlastní čas uzavření (unixový); `0` = podle [openPeriod]. */
    var closeDate by mutableStateOf(0L)
        private set
    var hideResults by mutableStateOf(false)

    /**
     * Teď, jak ho vidí formulář. Obnovuje ho obrazovka, dokud je nastavený vlastní čas — čas,
     * který mezitím prošel, musí Odeslat zašednout, ne skončit chybou od serveru.
     */
    var now by mutableStateOf(currentEpochSeconds())

    var membersOnly by mutableStateOf(false)
    var countryCodes by mutableStateOf(emptyList<String>())
        private set

    /** Příloha otázky. */
    var questionMedia by mutableStateOf<PollDraftMedia?>(null)
        private set

    /** Přílohy odpovědí podle indexu POLE v [answers]. */
    var answerMedia by mutableStateOf(emptyMap<Int, PollDraftMedia>())
        private set

    /** Příloha vysvětlení kvízu; s přepnutím na anketu se neposílá, ale zůstane pro návrat. */
    var explanationMedia by mutableStateOf<PollDraftMedia?>(null)
        private set

    /** Hledání místa k otázce nebo odpovědi (sheet „Místo"). */
    val places = PlaceSearcher(viewModelScope, placeRepository, chatId)

    /**
     * Ke kterému poli se vybírá příloha: [POLL_QUESTION_MEDIA], [POLL_EXPLANATION_MEDIA], nebo
     * index odpovědi. Výběr je
     * systémová obrazovka a výsledek přijde až po návratu, proto si pole pamatuje ViewModel.
     */
    private var mediaTarget = POLL_QUESTION_MEDIA

    private val _status = MutableStateFlow(PollComposerStatus())
    val status: StateFlow<PollComposerStatus> = _status.asStateFlow()

    init {
        viewModelScope.launch {
            val info = repository.chatInfo(chatId).getOrNull()
            val limits = repository.pollLimits()
            _status.update {
                it.copy(
                    isChannel = info?.isChannel == true,
                    isSavedMessages = info?.isSavedMessages == true,
                    chatTitle = info?.title,
                    limits = limits,
                    durations = pollDurations(limits.maxOpenPeriodSeconds),
                )
            }
        }
        replyToMessageId?.let { id ->
            viewModelScope.launch {
                // Citovaná zpráva jen pro náhled nad otázkou; když ji načíst nejde, anketa
                // odejde jako odpověď i tak — server zprávu zná.
                repository.message(chatId, id).onSuccess { message -> _status.update { it.copy(replyTo = message) } }
            }
        }
    }

    val draft: PollDraft?
        get() = pollDraftOf(
            form = PollForm(
                question = question,
                answers = answers,
                anonymous = anonymous || _status.value.isChannel,
                multipleAnswers = multipleAnswers,
                shuffle = shuffle,
                quiz = quiz,
                correct = correct,
                explanation = explanation,
                openPeriodSeconds = openPeriod,
                hideResultsUntilClose = hideResults,
                description = description,
                closeDate = closeDate,
                media = questionMedia,
                answerMedia = answerMedia,
                explanationMedia = explanationMedia,
                allowAddingOptions = allowAddingOptions && !_status.value.isChannel,
                // Omezení hlasujících jsou jen pro kanál; jinde se neposílají, ani kdyby zůstala
                // nastavená.
                membersOnly = membersOnly && _status.value.isChannel,
                countryCodes = countryCodes.takeIf { _status.value.isChannel }.orEmpty(),
            ),
            limits = _status.value.limits,
            now = now,
        )

    /** Konec ankety podle doby; vlastní čas se tím zahodí. */
    fun chooseOpenPeriod(seconds: Int) {
        openPeriod = seconds
        closeDate = 0
        if (seconds == 0) hideResults = false
    }

    /** Konec ankety v konkrétní čas; doba se tím zahodí. */
    fun chooseCloseDate(epochSeconds: Long) {
        closeDate = epochSeconds
        openPeriod = 0
        now = currentEpochSeconds()
    }

    /** Vlastní čas uzavření, který formulář neodešle — prošel, nebo je za stropem serveru. */
    val closeDateInvalid: Boolean
        get() = closeDate > 0 && !closeDateValid(closeDate, now, _status.value.limits.maxOpenPeriodSeconds)

    /** Příští vybraná příloha patří poli [target] (otázka, nebo index odpovědi). */
    fun pickMediaFor(target: Int) {
        mediaTarget = target
    }

    /** Příloha z výběru; bere se první fotka nebo video, výběr jich vydá víc naráz. */
    fun attachMedia(picked: List<OutgoingAttachment>) {
        val media = picked.firstOrNull { it is OutgoingAttachment.Photo || it is OutgoingAttachment.Video } ?: return
        setMedia(PollDraftMedia.File(media))
    }

    /** Příloha z kteréhokoli výběru (GIF, samolepka, odkaz, místo) pro pole z [pickMediaFor]. */
    fun setMedia(media: PollDraftMedia) {
        val target = mediaTarget
        when {
            target == POLL_QUESTION_MEDIA -> if (media.allowedForQuestion) questionMedia = media
            target == POLL_EXPLANATION_MEDIA -> if (media.allowedForQuestion) explanationMedia = media
            // Pole mohlo mezitím zmizet nebo se vyprázdnit — příloha bez textu by neodešla.
            answers.getOrNull(target)?.isNotBlank() == true -> answerMedia = answerMedia + (target to media)
        }
    }

    fun removeQuestionMedia() {
        questionMedia = null
    }

    fun removeExplanationMedia() {
        explanationMedia = null
    }

    fun removeAnswerMedia(index: Int) {
        answerMedia = answerMedia - index
    }

    /** Soubor se nepodařilo připravit (výběr ho nezkopíroval, video nešlo přečíst), čas už minul. */
    fun reportError(message: UiText) {
        _status.update { it.copy(error = message) }
    }

    /** Přidá nebo odebere zemi; nad strop serveru nic nepřidá. */
    fun toggleCountry(code: String) {
        countryCodes = when {
            code in countryCodes -> countryCodes - code
            countryCodes.size >= _status.value.limits.maxCountries -> countryCodes
            else -> countryCodes + code
        }
    }

    /** Seznam zemí pro výběr — jednou, až ho uživatel poprvé otevře. */
    fun loadCountries() {
        if (_status.value.countries.isNotEmpty()) return
        viewModelScope.launch {
            session.countries()
                .onSuccess { list -> _status.update { it.copy(countries = list) } }
                .onFailure { logger.w(it) { "Seznam zemí pro anketu se nepodařilo načíst." } }
        }
    }

    fun setAnswer(index: Int, text: String) {
        if (index !in answers.indices) return
        answers[index] = text.take(POLL_ANSWER_MAX + ANSWER_OVERFLOW_ALLOWANCE)
        // Vymazaná odpověď nemůže být správná — v kvízu by jinak zůstala označená prázdná.
        // Ani nést přílohu: pole bez textu se neposílá a příloha by se ztratila potichu.
        if (text.isBlank()) {
            correct = correct - index
            answerMedia = answerMedia - index
        }
        normalize()
    }

    fun removeAnswer(index: Int) {
        if (index !in answers.indices) return
        answers.removeAt(index)
        correct = correctAfterRemoval(correct, index)
        answerMedia = answerMedia.afterRemoval(index)
        normalize()
    }

    /** Označí správnou odpověď. Bez víc odpovědí je správná jen jedna, jako u rádia. */
    fun toggleCorrect(index: Int) {
        if (answers.getOrNull(index).isNullOrBlank()) return
        correct = when {
            index in correct -> correct - index
            multipleAnswers -> correct + index
            else -> setOf(index)
        }
    }

    fun changeMultipleAnswers(on: Boolean) {
        multipleAnswers = on
        // Z víc správných odpovědí se při vypnutí nechá ta první — rádio jich víc neukáže.
        if (!on && correct.size > 1) correct = setOf(correct.min())
    }

    /** Citovaný úryvek, když odpověď necituje celou zprávu. */
    val replyQuoteText: String? get() = replyQuote?.text

    /** Anketa odejde bez odpovědi; rozepsaná odpověď v konverzaci zůstane, jak byla. */
    fun dropReply() {
        replyToMessageId = null
        _status.update { it.copy(replyTo = null) }
    }

    /** [options] z nabídky nad Odeslat (bez zvuku, naplánovat); ťuknutí posílá výchozí. */
    fun send(options: SendOptions = SendOptions()) {
        val draft = draft ?: return
        if (_status.value.sending) return
        _status.update { it.copy(sending = true, error = null) }
        viewModelScope.launch {
            val replyTo = replyToMessageId
            repository.sendPoll(chatId, draft, replyToMessageId = replyTo, quote = replyQuote.takeIf { replyTo != null }, options = options)
                .onSuccess {
                    // I naplánovaná: ta do historie nepřijde, takže konverzace by jinak nepoznala,
                    // že odpověď odešla, a nechala by ji nad polem viset.
                    replyTo?.let { replyRequests.replySent(chatId, it) }
                    _status.update { it.copy(sending = false, sent = true) }
                }
                .onFailure { failure ->
                    logger.w(failure) { "Anketu se nepodařilo odeslat." }
                    _status.update { it.copy(sending = false, error = failure.userMessage(Res.string.poll_compose_send_failed)) }
                }
        }
    }

    private fun normalize() {
        val normalized = normalizedAnswers(answers, _status.value.limits.maxAnswers)
        if (normalized != answers.toList()) {
            answers.clear()
            answers.addAll(normalized)
        }
    }

    private companion object {
        val logger = Logger.withTag("PollComposer")
    }
}

/**
 * Co konverzace předá formuláři: vynucený druh ankety (tlačítko bota) a rozepsanou odpověď.
 * Odpověď se PŘEDÁVÁ, neodebírá: když uživatel formulář zavře, zůstane v konverzaci, jak byla.
 */
data class PollComposerRequest(
    val mode: PollComposerMode,
    val replyToMessageId: Long?,
    val quote: ReplyQuote?,
)

/** Kdyby server strop nevydal. */
private const val DEFAULT_MAX_ANSWERS = 10

private fun currentEpochSeconds(): Long = Clock.System.now().epochSeconds
