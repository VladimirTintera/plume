package eu.tintera.plume.features.conversation

import co.touchlab.kermit.Logger
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.telegram.MessageViewMetrics
import eu.tintera.plume.core.telegram.SendState
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.SponsoredMessage
import eu.tintera.plume.core.telegram.isTrustedSponsorUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import eu.tintera.plume.features.report.ReportFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Reklamy v konverzaci: načtení při otevření, hlášení zhlédnutí, kliknutí a metrik zobrazení,
 * otevření odkazu reklamy a nahlášení reklamy.
 *
 * Část [ConversationViewModel] — ten na ni deleguje.
 */
internal class ConversationSponsored(
    private val chatId: Long,
    private val state: MutableStateFlow<ConversationState>,
    private val scope: CoroutineScope,
    private val appScope: CoroutineScope,
    private val repository: ConversationRepository,
    private val settings: AppSettings,
    private val sponsoredLinks: SponsoredLinkRequests,
    private val reportFlow: ReportFlow,
    /** Otevře odkaz cestou odkazů z textu ([ConversationLinks.openLink]); webový mimo Telegram po potvrzení. */
    private val openLink: (url: String, confirmExternal: Boolean) -> Unit,
    private val logger: Logger,
) {
    /** Už nahlášená zhlédnutí reklam — každé se hlásí jen jednou. */
    private val reportedSponsoredViews = mutableSetOf<Long>()

    /**
     * Nahlásí zhlédnutí reklamy. Volá obrazovka, teprve až je vidět celá.
     *
     * Hlásí se **jen jednou za relaci** — opakované hlášení téhož zhlédnutí při každém scrollu
     * by nafouklo statistiku inzerenta.
     */
    fun reportSeen(messageId: Long) {
        if (!reportedSponsoredViews.add(messageId)) return
        scope.launch { repository.reportSponsoredView(chatId, messageId) }
    }

    /**
     * Nahlásí, jak dlouho a jak celé byly zprávy vidět (`sendMessageViewMetrics`). Volá
     * obrazovka, když zpráva zmizí, obrazovka zanikne nebo zobrazení přesáhne 5 minut
     * (`MessageViewMetricsTracker`); [metrics] nesou KLÍČE položek, ne id.
     *
     * Běží v [appScope]: poslední dávka odchází při zavírání obrazovky, kdy se `scope`
     * ruší. Diskrétní čtení nehlásí nic — jako u přečtení se tím nemá prozradit, co uživatel viděl.
     */
    fun reportViewMetrics(metrics: List<MessageViewMetrics>) {
        if (metrics.isEmpty() || settings.discreetReading.value) return
        val current = state.value
        val reports = metrics.mapNotNull { viewed ->
            // Rozesílaná zpráva má dočasné id, které server nezná.
            val message = current.messages.firstOrNull { current.keyOf(it) == viewed.messageId } ?: return@mapNotNull null
            if (message.sendState == SendState.Sending || message.sendState == SendState.Failed) return@mapNotNull null
            viewed.copy(messageId = message.id)
        }
        if (reports.isEmpty()) return
        appScope.launch {
            reports.forEach { viewed ->
                repository.reportViewMetrics(chatId, viewed).onFailure { failure ->
                    logger.w(failure) { "Metriky zobrazení zprávy ${viewed.messageId} se nepodařilo nahlásit." }
                }
            }
        }
    }

    /**
     * Zpracuje kliknutí na reklamu.
     *
     * Hlášení odchází **před** otevřením odkazu — jakmile se otevře prohlížeč, aplikace jde do
     * pozadí a doručení by už nebylo jisté.
     *
     * Odkaz jde cestou odkazů z textu ([ConversationLinks.openLink]): odkaz do Telegramu se
     * otevře v aplikaci, webová adresa mimo domény Telegramu ([isTrustedSponsorUrl]) až po
     * potvrzení v dialogu — obojí specifikace reklam předepisuje.
     */
    fun onClick(sponsored: SponsoredMessage, isMediaClick: Boolean = false) {
        scope.launch {
            repository.reportSponsoredClick(chatId, sponsored.messageId, isMediaClick = isMediaClick)
            openSponsoredLink(sponsored.url)
        }
    }

    /**
     * Ťuknutí na video reklamy: hlásí se jako kliknutí na médium, ale odkaz se neotevře —
     * video jde na celou obrazovku (navigace je věc obrazovky) a odkaz otevře až tlačítko
     * reklamy tam ([SponsoredLinkRequests]).
     */
    fun onVideoOpened(sponsored: SponsoredMessage) {
        scope.launch {
            repository.reportSponsoredClick(chatId, sponsored.messageId, isMediaClick = true)
        }
    }

    private fun openSponsoredLink(url: String) {
        openLink(url, !isTrustedSponsorUrl(url))
    }

    /**
     * Nahlášení reklamy. Po nahlášení (i po skrytí reklam nebo když už reklama neexistuje)
     * zmizí z konverzace, jako v oficiálním klientovi — ukazovat dál něco, co uživatel právě
     * nahlásil, by působilo, že se nic nestalo. Další reklamy se načtou při příštím otevření.
     */
    fun report(sponsored: SponsoredMessage) {
        reportFlow.start(chatId, messageIds = listOf(sponsored.messageId)) {
            state.update { current -> current.copy(sponsored = current.sponsored.filterNot { it.messageId == sponsored.messageId }) }
        }
    }

    /** Tlačítko reklamy v prohlížeči: kliknutí nahlásil prohlížeč, odkaz se otevírá tady. */
    fun observeLinkRequests() {
        scope.launch {
            sponsoredLinks.request.collect { request ->
                if (request?.chatId == chatId) {
                    sponsoredLinks.consume(chatId)
                    openSponsoredLink(request.url)
                }
            }
        }
    }

    /**
     * Načte reklamy chatu. Mimo kanály a chaty s botem vrací TDLib prázdný seznam, takže se
     * nemusí ptát na typ chatu; výsledek drží v keši (specifikace chce 5 minut), proto se může
     * ptát při každém otevření.
     */
    fun load() {
        scope.launch {
            repository.sponsoredMessages(chatId).onSuccess { sponsored ->
                state.update { it.copy(sponsored = sponsored) }
            }
        }
    }
}
