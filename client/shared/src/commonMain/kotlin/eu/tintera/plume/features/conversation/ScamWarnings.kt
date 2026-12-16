package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.ai.proactiveVariant
import eu.tintera.ai.core.NoDeviceLoad
import eu.tintera.ai.core.DeviceLoad
import eu.tintera.plume.core.ai.AiTask
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.ai.scamVerdictOf
import eu.tintera.ai.core.generateAnswer
import eu.tintera.plume.core.ai.ScamAnswer
import eu.tintera.plume.core.ai.ScamButton
import eu.tintera.plume.core.ai.ScamContext
import eu.tintera.ai.core.OnDeviceAi
import eu.tintera.ai.core.OnDeviceAiStatus
import eu.tintera.plume.core.ai.ScamKind
import eu.tintera.plume.core.ai.parseScamVerdict
import eu.tintera.plume.core.ai.scamPrompt
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.telegram.ChatInfo
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.Verification
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import eu.tintera.plume.core.telegram.ChatBar
import kotlin.time.Clock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Posuzuje se v tomhle chatu vůbec? Ne ve vlastních Uložených zprávách, v kanálech (píše tam
 * jen správce, kterého si uživatel sám vybral) a v ověřených chatech.
 */
fun scamCheckApplies(info: ChatInfo): Boolean =
    !info.isSavedMessages && !info.isChannel && info.verification !is Verification.Verified

/**
 * Varování u příchozích zpráv, které vypadají jako podvod — posouzení modelem v zařízení.
 *
 * - **Obsah zprávy nikam neodchází**: posuzuje model v telefonu, nic se neposílá na server.
 * - **Jen se zapnutou volbou, zapnutou AI a modelem, který je PŘIPRAVENÝ.** Kvůli varování se
 *   nic nestahuje. Výjimka je odesílatel, který se vydává za Telegram ([impersonatesTelegram]):
 *   ten se pozná pravidlem, takže na model nečeká — souhlas (obě volby) ale platí i pro něj.
 * - **Model se ptá po jedné zprávě**, frontou v [appScope]: na emulátoru trvá posouzení vteřiny
 *   a souběžné dotazy by se jen předbíhaly. Fronta přežije zavření konverzace, takže rozjeté
 *   posouzení doběhne a výsledek se při dalším otevření rovnou ukáže.
 * - **Výsledek se drží v paměti procesu**, podle (chat, zpráva). Po restartu se kandidáti
 *   posoudí znovu — je jich málo díky předfiltru ([isScamCandidate]).
 * - **Ve sporném případě se mlčí** ([parseScamVerdict]); chyba modelu = žádné varování.
 */
class ScamWarnings(
    private val ai: OnDeviceAi,
    private val settings: AppSettings,
    appScope: CoroutineScope,
    /** Úsporný režim a teplota: Gemma pod nimi sama od sebe nic nepočítá ([proactiveVariant]). */
    private val load: DeviceLoad = NoDeviceLoad,
) {
    private val logger = Logger.withTag("ScamWarnings")

    private val _verdicts = MutableStateFlow<Map<Pair<Long, Long>, ScamKind>>(emptyMap())

    /** Zprávy, u kterých se varuje, podle (chat, zpráva). Skryté uživatelem tu nejsou. */
    val verdicts: StateFlow<Map<Pair<Long, Long>, ScamKind>> = _verdicts.asStateFlow()

    /**
     * Zařazené nebo posouzené zprávy (i ty v pořádku), aby se model neptal dvakrát. `StateFlow`
     * kvůli atomické změně: [check] volá ViewModel na hlavním vlákně, [judge] běží ve frontě.
     */
    private val seen = MutableStateFlow<Set<Pair<Long, Long>>>(emptySet())
    private val queue = Channel<Request>(Channel.UNLIMITED)

    private class Request(
        val chatId: Long,
        val messageId: Long,
        val text: String,
        val buttons: List<ScamButton>,
        val context: suspend () -> ScamContext,
    )

    init {
        appScope.launch {
            for (request in queue) judge(request)
        }
    }

    /**
     * Zařadí zprávu k posouzení, pokud je to kandidát a ještě se neposuzovala. Levné.
     *
     * Za Telegram se vydávajícího odesílatele ([impersonatesTelegram]) pozná pravidlo hned, bez
     * modelu — i když model ještě není stažený. Ostatní kandidáty posoudí model ve frontě;
     * [context] (kdo píše, jak starý má účet) se zjistí až tam, ne u každé zprávy.
     */
    fun check(
        chatId: Long,
        message: ChatMessage,
        senderName: String? = null,
        context: suspend () -> ScamContext = { ScamContext(senderName = senderName) },
    ) {
        if (!enabled()) return
        val impersonation = impersonatesTelegram(senderName, message)
        if (!impersonation && !isScamCandidate(message)) return
        val key = chatId to message.id
        var added = false
        seen.update { current ->
            added = key !in current
            current + key
        }
        if (!added) return
        if (impersonation) {
            _verdicts.update { it + (key to ScamKind.Impersonation) }
            return
        }
        queue.trySend(Request(chatId, message.id, message.text, scamButtons(message), context))
    }

    /** Uživatel varování skryl; znovu se neukáže, dokud proces běží. */
    fun dismiss(chatId: Long, messageId: Long) {
        _verdicts.update { it - (chatId to messageId) }
    }

    private fun enabled(): Boolean = settings.scamWarningsEnabled.value && settings.onDeviceAiEnabled.value

    private suspend fun judge(request: Request) {
        val key = request.chatId to request.messageId
        val variant = ai.proactiveVariant(AiTask.Scam, settings, load)
        val ready = variant != null && enabled() && runCatching { ai.status(variant) == OnDeviceAiStatus.Ready }.getOrDefault(false)
        if (variant == null || !ready) {
            // Model zatím není (nebo je telefon pod zátěží a model je Gemma): zpráva se posoudí,
            // až se konverzace otevře znovu.
            seen.update { it - key }
            return
        }
        val kind = try {
            val context = request.context().copy(buttons = request.buttons)
            withTimeoutOrNull(TIMEOUT_MS) {
                ai.generateAnswer(
                    variant,
                    ScamAnswer::class,
                    prompt = { structured -> scamPrompt(request.text, structured, context) },
                    fromStructured = ::scamVerdictOf,
                    fromText = ::parseScamVerdict,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.i(e) { "Zprávu se nepodařilo posoudit" }
            null
        }
        if (kind != null) _verdicts.update { it + (key to kind) }
    }

    private companion object {
        const val TIMEOUT_MS = 60_000L
    }
}

/** Kolik nejnovějších zpráv konverzace se posuzuje ([watchConversation]). */
private const val SCAM_RECENT_MESSAGES = 20

/**
 * Posílá k posouzení nejnovější příchozí zprávy konverzace [chatId], jak se načítají
 * a přicházejí. Starší historie ne — model by se pustil do všeho, co uživatel proscrolluje,
 * a varování u zprávy z loňska nikomu nepomůže.
 *
 * Jméno odesílatele je v soukromém chatu název chatu (zpráva ho nenese). Pruh proti spamu
 * ([chatBar]) se čte až ve frontě, když na zprávu dojde model, a jen mimo skupiny: údaje
 * o účtu v něm patří protějšku soukromého chatu, ne každému členovi skupiny.
 */
internal fun ScamWarnings.watchConversation(
    chatId: Long,
    scope: CoroutineScope,
    state: Flow<ConversationState>,
    chatBar: suspend () -> ChatBar?,
) {
    scope.launch {
        state.map { it.info to it.messages.take(SCAM_RECENT_MESSAGES) }
            .distinctUntilChanged()
            .collect { (info, recent) ->
                if (info == null || !scamCheckApplies(info)) return@collect
                recent.forEach { message ->
                    val name = message.senderName ?: info.title.takeIf { !info.isGroup }
                    check(chatId, message, name) {
                        val bar = if (info.isGroup) null else chatBar()
                        scamContextOf(name, bar, Clock.System.now().epochSeconds)
                    }
                }
            }
    }
}
