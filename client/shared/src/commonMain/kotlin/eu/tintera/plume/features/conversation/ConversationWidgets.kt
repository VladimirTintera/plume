package eu.tintera.plume.features.conversation

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.Flow
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.telegram.ChatInfo
import eu.tintera.plume.core.telegram.WidgetErrorCode
import eu.tintera.plume.core.telegram.WidgetPublicState
import eu.tintera.plume.core.telegram.WidgetQueryResult
import eu.tintera.plume.core.telegram.WidgetRepository
import eu.tintera.plume.core.telegram.WidgetViewer
import eu.tintera.plume.features.widget.WidgetChatType
import eu.tintera.plume.features.widget.WidgetHost
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.message_widget_text_copied
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Widgety ve zprávách tohoto chatu ([WidgetHost]): dotazy na bota, sdílený stav, odkazy
 * a schránka. Co smí widget kdy zavolat, rozhodl už most (`WidgetBridge`); tady se jen dělá.
 *
 * - **Webový odkaz se vždycky potvrzuje** (`ConversationDialog.ConfirmLink`, celá adresa) —
 *   Bot API to předepisuje a widget běží bez ťuknutí na zprávu. Nejde přes
 *   [ConversationLinks.openLink], protože ten se nejdřív ptá serveru na přihlášení a web,
 *   který ho nechce, by otevřel bez potvrzení.
 * - **Odkaz na Telegram** jde naopak cestou odkazů ve zprávách (chat, pozvánka, bot…) — ty mají
 *   vlastní náhledy a potvrzení tam, kde něco dělají.
 * - **Kdo se dívá** ([viewer]) se čte jednou na konverzaci (`getMe` je lokální).
 */
internal class ConversationWidgets(
    private val chatId: Long,
    private val state: MutableStateFlow<ConversationState>,
    private val scope: CoroutineScope,
    private val repository: WidgetRepository?,
    override val accountId: StateFlow<Long?>,
    private val openTelegramLinkInApp: (String) -> Unit,
    private val copyToClipboard: suspend (String) -> Unit,
    private val clipboardConfirmsCopy: Boolean,
) : WidgetHost {

    private var cachedViewer: WidgetViewer? = null

    override val chatType: StateFlow<WidgetChatType?> = state
        .map { it.info?.widgetChatType() }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, state.value.info?.widgetChatType())

    private fun ChatInfo.widgetChatType(): WidgetChatType = when {
        isChannel -> WidgetChatType.Channel
        // Základní skupinu od supergroupy `ChatInfo` nerozliší; základních skupin skoro není
        // (první úprava je převede) a widgety ve skupinách server zatím nepustí vůbec.
        isGroup -> WidgetChatType.Supergroup
        else -> WidgetChatType.Private
    }

    override suspend fun viewer(): WidgetViewer? =
        cachedViewer ?: repository?.viewer()?.also { cachedViewer = it }

    override suspend fun query(messageId: Long, data: String): WidgetQueryResult =
        repository?.query(chatId, messageId, data, withWallet = false)
            ?: WidgetQueryResult.Error(WidgetErrorCode.FAILED)

    /** Dotazování sdílených widgetů podle id; tok žije, dokud ho sbírá aspoň jedna zpráva. */
    private val publicDataPolls = mutableMapOf<Long, Flow<WidgetPublicState>>()

    override fun watchPublicData(widgetId: Long, messageId: Long): Flow<WidgetPublicState> =
        publicDataPolls.getOrPut(widgetId) {
            flow {
                while (true) {
                    val state = repository?.publicData(chatId, messageId)
                    if (state != null) emit(state)
                    delay((state?.pollPeriodSeconds ?: DEFAULT_POLL_SECONDS).coerceAtLeast(MIN_POLL_SECONDS) * 1000L)
                }
            }
                // Poslední stav dostane i zpráva, která se připojí mezi dotazy.
                .shareIn(scope, SharingStarted.WhileSubscribed(), replay = 1)
        }

    override fun openLink(url: String) {
        state.update { it.copy(dialog = ConversationDialog.ConfirmLink(url)) }
    }

    override fun openTelegramLink(url: String) = openTelegramLinkInApp(url)

    override fun copyText(text: String) {
        scope.launch {
            copyToClipboard(text)
            // Bot API: aplikace ukáže hlášku s textem. Android 13+ ho ukáže sám (viz confirmsCopy).
            if (!clipboardConfirmsCopy) state.update { it.copy(notice = UiText(Res.string.message_widget_text_copied, text)) }
        }
    }
}

/** Perioda dotazování sdíleného stavu, když ji server nedá (Bot API: výchozí 30 s). */
private const val DEFAULT_POLL_SECONDS = 30

/** Server pod 5 s nepůjde (`cache_time` 5–3600). */
private const val MIN_POLL_SECONDS = 5
