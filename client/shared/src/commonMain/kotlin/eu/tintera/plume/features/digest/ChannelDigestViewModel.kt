package eu.tintera.plume.features.digest

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import eu.tintera.ai.core.ModelVariant
import eu.tintera.ai.core.OnDeviceAi
import eu.tintera.ai.core.OnDeviceAiStatus
import eu.tintera.plume.core.ai.AiTask
import eu.tintera.plume.core.ai.channelDigestPrompt
import eu.tintera.plume.core.ai.digestLine
import eu.tintera.plume.core.ai.transcriptCharsFor
import eu.tintera.plume.core.ai.variantFor
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.ChatListState
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.NotificationScope
import eu.tintera.plume.core.telegram.NotificationSettingsRepository
import eu.tintera.plume.core.telegram.isEffectivelyMuted
import eu.tintera.plume.core.telegram.platformLanguageCode
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.resolveNow
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.chats_action_failed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Co ukáže řádek kanálu místo shrnutí, nebo shrnutí samo. */
sealed interface DigestSummary {
    /** Mimo dávku: shrne se až na „Shrnout další" — řádek zatím ukáže začátek posledního příspěvku. */
    data object NotRequested : DigestSummary

    /** Čeká ve frontě na model. */
    data object Waiting : DigestSummary

    /** Model píše; [text] přibývá. */
    data class Running(val text: String) : DigestSummary

    data class Done(val text: String) : DigestSummary

    /** Shrnout nešlo (chyba, vypršel čas) — řádek ukáže začátek posledního příspěvku. */
    data object Failed : DigestSummary

    /** Bez modelu, nebo v příspěvcích není text (samé fotky) — začátek posledního příspěvku. */
    data object None : DigestSummary
}

/** Kanál v přehledu. */
@Immutable
data class DigestChannel(
    val chatId: Long,
    val title: String,
    val avatarFileId: Int?,
    val unread: Int,
    val lastTimestamp: Int,
    /** Náhled poslední zprávy ze seznamu chatů — když shrnutí není. */
    val lastPreview: UiText?,
    val summary: DigestSummary,
    /** Ztlumený sám za sebe, nebo podle ztlumeného rozsahu kanálů (`isEffectivelyMuted`). */
    val isMuted: Boolean = false,
)

/** Jak je na tom model v zařízení. */
enum class DigestAi {
    /** Shrnuje se. */
    Ready,

    /** AI v zařízení je vypnutá v Nastavení. */
    Off,

    /** Model telefon umí, ale není stažený. */
    Missing,

    /** Telefon žádný model neumí — přehled je jen seznam, bez nabídky. */
    Unsupported,
}

@Immutable
data class ChannelDigestState(
    /** Všechny kanály s nepřečtenými příspěvky, nejnovější napřed; `null` = čte se seznam chatů. */
    val channels: List<DigestChannel>? = null,
    /** Čip „Ztlumené": ukázat jen ztlumené kanály. */
    val mutedOnly: Boolean = false,
    val ai: DigestAi = DigestAi.Ready,
    /** Jednorázová hláška (nepovedlo se označit jako přečtené). */
    val error: UiText? = null,
) {
    /** Kanály podle čipu. */
    val visible: List<DigestChannel>? get() = if (mutedOnly) channels?.filter { it.isMuted } else channels

    /** Zbývají kanály bez shrnutí, které model může shrnout — tlačítko „Shrnout další". */
    val canSummarizeMore: Boolean
        get() = ai == DigestAi.Ready && visible.orEmpty().any { it.summary == DigestSummary.NotRequested }
}

/**
 * Shrnutí, která už v tomto běhu aplikace vznikla, podle (kanál, poslední zpráva). Přehled se
 * otevírá opakovaně a Gemma na jeden kanál potřebuje i desítky sekund; nová zpráva v kanálu
 * klíč změní a shrnutí se spočítá znovu. Jen v paměti — ráno má být přehled čerstvý.
 */
class ChannelDigestCache {
    private val summaries = mutableMapOf<Pair<Long, Long>, String>()

    fun get(chatId: Long, lastMessageId: Long?): String? = lastMessageId?.let { summaries[chatId to it] }

    fun put(chatId: Long, lastMessageId: Long?, text: String) {
        if (lastMessageId != null) summaries[chatId to lastMessageId] = text
    }
}

/**
 * **Přehled kanálů**: kanály s nepřečtenými příspěvky, u každého shrnutí od modelu v zařízení
 * (`channelDigestPrompt`). Telegram nic takového nemá; kanály se jinak čtou po jednom, nebo vůbec.
 *
 * - **Všechny kanály, čip „Ztlumené" jen ty ztišené** ([AppSettings.digestMutedOnly], pamatuje se).
 *   Ztlumený je i kanál, který jede podle ztlumeného rozsahu kanálů ([channelsScopeMuted]).
 * - **Shrnuje se po dávkách [BATCH] kanálů** — Gemma na jedno shrnutí potřebuje desítky sekund.
 *   První dávka viditelných kanálů hned, další na [summarizeMore]; kanály mimo dávku ukazují
 *   náhled poslední zprávy. Fronta bere napřed kanály, které jsou podle čipu vidět.
 * - **Počítá se při otevření, kanál po kanálu** a výsledek se streamuje do řádku. AICore pustí
 *   inferenci jen aplikaci v popředí, takže přes noc to nejde; a víc modelů naráz nejede tak jako tak.
 * - **Úloha na ťuknutí** (`variantFor(AiTask.Summary)`), ne automatická: přehled otevřel uživatel,
 *   takže se počítá i v úsporném režimu (jako shrnutí chatu). Nic se kvůli němu nestahuje.
 * - **Přečteno** ([markRead], [markAllRead]) kanál přečte celý a z přehledu ho vyřadí.
 * - **Bez modelu** přehled zůstane seznamem s počty a náhledem poslední zprávy ([DigestAi]).
 * - **Jen hlavní seznam**: archivované kanály by chtěly vlastní načtení archivu; zamčené chaty
 *   v seznamu chatů nejsou (filtruje je core).
 */
class ChannelDigestViewModel(
    private val chats: ChatRepository,
    private val conversations: ConversationRepository,
    private val notifications: NotificationSettingsRepository,
    private val ai: OnDeviceAi,
    private val settings: AppSettings,
    private val cache: ChannelDigestCache,
) : ViewModel() {

    private val logger = Logger.withTag("ChannelDigest")

    private val _state = MutableStateFlow(ChannelDigestState(mutedOnly = settings.digestMutedOnly.value))
    val state: StateFlow<ChannelDigestState> = _state.asStateFlow()

    /** Kanály z přehledu podle id — co model ke shrnutí potřebuje (počet nepřečtených, poslední zpráva). */
    private val sources = mutableMapOf<Long, ChatSummary>()

    init {
        viewModelScope.launch { run() }
    }

    private suspend fun run() {
        val list = (chats.chats().first { it !is ChatListState.Loading } as? ChatListState.Ready)?.chats.orEmpty()
        val scopeMuted = channelsScopeMuted()
        val picked = digestChannels(list)
        picked.forEach { sources[it.id] = it }
        val variant = readyVariant()
        _state.update { current ->
            current.copy(
                channels = picked.map { chat ->
                    val cached = cache.get(chat.id, chat.lastMessageId)
                    DigestChannel(
                        chatId = chat.id,
                        title = chat.title,
                        avatarFileId = chat.avatarFileId,
                        unread = chat.unreadCount,
                        lastTimestamp = chat.lastMessageTimestamp ?: 0,
                        lastPreview = chat.lastMessagePreview,
                        summary = when {
                            cached != null -> DigestSummary.Done(cached)
                            variant != null -> DigestSummary.NotRequested
                            else -> DigestSummary.None
                        },
                        isMuted = chat.isEffectivelyMuted(scopeMuted),
                    )
                },
                ai = aiState(variant),
            )
        }
        if (variant == null) return
        requestFirstBatch()
        work(variant)
    }

    /** Čip „Ztlumené": přepne filtr, zapamatuje ho a dá do fronty první dávku nově viditelných. */
    fun setMutedOnly(mutedOnly: Boolean) {
        settings.setDigestMutedOnly(mutedOnly)
        _state.update { it.copy(mutedOnly = mutedOnly) }
        if (_state.value.ai == DigestAi.Ready) requestFirstBatch()
    }

    /** „Shrnout další": dalších [BATCH] viditelných kanálů bez shrnutí do fronty. */
    fun summarizeMore() {
        request(_state.value.visible.orEmpty().filter { it.summary == DigestSummary.NotRequested }.take(BATCH))
    }

    /** Přečte kanál celý a vyřadí ho z přehledu. */
    fun markRead(chatId: Long) {
        viewModelScope.launch { read(chatId) }
    }

    /** Přečte všechny kanály, které jsou podle čipu vidět. */
    fun markAllRead() {
        val ids = _state.value.visible.orEmpty().map { it.chatId }
        viewModelScope.launch { ids.forEach { read(it) } }
    }

    fun consumeError() = _state.update { it.copy(error = null) }

    private suspend fun read(chatId: Long) {
        chats.readChat(chatId)
            .onSuccess { _state.update { current -> current.copy(channels = current.channels?.filterNot { it.chatId == chatId }) } }
            .onFailure { failure ->
                logger.w(failure) { "Kanál $chatId se nepodařilo označit jako přečtený." }
                _state.update { it.copy(error = failure.userMessage(Res.string.chats_action_failed)) }
            }
    }

    private fun requestFirstBatch() = request(_state.value.visible.orEmpty().take(BATCH))

    private fun request(channels: List<DigestChannel>) {
        val ids = channels.filter { it.summary == DigestSummary.NotRequested }.mapTo(HashSet()) { it.chatId }
        if (ids.isEmpty()) return
        _state.update { current ->
            current.copy(channels = current.channels?.map { if (it.chatId in ids) it.copy(summary = DigestSummary.Waiting) else it })
        }
    }

    /** Fronta: po jednom kanálu, napřed ty, které jsou podle čipu vidět. Skončí s ViewModelem. */
    private suspend fun work(variant: ModelVariant) {
        while (true) {
            val next = _state.map { it.nextWaiting() }.filterNotNull().first()
            val chat = sources[next] ?: return
            summarize(chat, variant)
        }
    }

    private fun ChannelDigestState.nextWaiting(): Long? =
        (visible.orEmpty().firstOrNull { it.summary == DigestSummary.Waiting }
            ?: channels.orEmpty().firstOrNull { it.summary == DigestSummary.Waiting })?.chatId

    /**
     * Jsou ztlumené kanály jako celek (Nastavení → Notifikace → Kanály)? Když nastavení rozsahu
     * přečíst nejde, bere se jako zapnuté — za ztlumené pak platí jen kanály ztlumené samy za sebe.
     */
    private suspend fun channelsScopeMuted(): Boolean = try {
        notifications.scopeSettings(NotificationScope.Channels).first()?.enabled == false
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.w(e) { "Nastavení upozornění kanálů se nepodařilo přečíst." }
        false
    }

    /** Model připravený ke shrnutí, nebo `null` (stav pro obrazovku řekne [aiState]). */
    private var aiStatus: DigestAi = DigestAi.Ready

    private suspend fun readyVariant(): ModelVariant? {
        if (!settings.onDeviceAiEnabled.value) {
            aiStatus = DigestAi.Off
            return null
        }
        return try {
            val variant = ai.variantFor(AiTask.Summary, settings)
            when (ai.status(variant)) {
                OnDeviceAiStatus.Ready -> variant
                OnDeviceAiStatus.Unsupported -> null.also { aiStatus = DigestAi.Unsupported }
                else -> null.also { aiStatus = DigestAi.Missing }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.w(e) { "Stav modelu se nepodařilo zjistit." }
            aiStatus = DigestAi.Unsupported
            null
        }
    }

    private fun aiState(variant: ModelVariant?): DigestAi = if (variant != null) DigestAi.Ready else aiStatus

    /**
     * Do modelu jdou nepřečtené příspěvky (nejvýš [MAX_POSTS], od nejstaršího). Bez omezení
     * stářím: kanál, který uživatel tři dny neotevřel, má na čtení nejvíc.
     */
    private suspend fun summarize(chat: ChatSummary, variant: ModelVariant) {
        setSummary(chat.id, DigestSummary.Running(""))
        val posts = conversations.history(chat.id, 0, limit = chat.unreadCount.coerceIn(1, MAX_POSTS)).getOrNull().orEmpty()
            .filter { !it.isService }
            .sortedBy { it.id }
            .map { post -> post.text.ifBlank { post.description?.resolveNow().orEmpty() } }
            .filter { it.isNotBlank() }
        if (posts.isEmpty()) {
            setSummary(chat.id, DigestSummary.None)
            return
        }
        val result = try {
            val maxChars = transcriptCharsFor(ai.info(variant)?.tokenLimit)
            val prompt = channelDigestPrompt(chat.title, posts, platformLanguageCode, maxChars)
            var last = ""
            withTimeoutOrNull(TIMEOUT_MS) {
                ai.generate(variant, prompt).collect { generated ->
                    last = digestLine(generated.text)
                    setSummary(chat.id, DigestSummary.Running(last))
                }
                last
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.w(e) { "Kanál ${chat.id} se nepodařilo shrnout." }
            null
        }
        if (result.isNullOrBlank()) {
            setSummary(chat.id, DigestSummary.Failed)
        } else {
            cache.put(chat.id, chat.lastMessageId, result)
            setSummary(chat.id, DigestSummary.Done(result))
        }
    }

    private fun setSummary(chatId: Long, summary: DigestSummary) {
        _state.update { current ->
            current.copy(channels = current.channels?.map { if (it.chatId == chatId) it.copy(summary = summary) else it })
        }
    }
}

/**
 * Kanály do přehledu: s nepřečtenými příspěvky, nejnovější napřed. Stáří se neomezuje —
 * kanál, který uživatel dny neotevřel, má na čtení nejvíc; kolik se shrne naráz, hlídá dávka.
 */
internal fun digestChannels(chats: List<ChatSummary>): List<ChatSummary> =
    chats.filter { it.kind == ChatKind.Channel && it.unreadCount > 0 }
        .sortedByDescending { it.lastMessageTimestamp ?: 0 }

/** Kolik kanálů se shrne naráz (při otevření a na každé „Shrnout další"). */
internal const val BATCH = 8
internal const val MAX_POSTS = 20

/** Jedno shrnutí nejvýš minutu a půl — pak se řádek vzdá a ukáže náhled. */
private const val TIMEOUT_MS = 90_000L
