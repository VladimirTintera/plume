package eu.tintera.plume.features.media

import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.features.report.ReportFlow
import eu.tintera.plume.video.ShownVideoAd
import eu.tintera.plume.video.VideoAdRotation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/**
 * Reklamy nad videem v prohlížeči, část [MediaViewerViewModel]. Kdy se která ukáže a co se hlásí
 * serveru, je společné s televizí ([VideoAdRotation] v `:client:video`); tady přibývá jen
 * průvodce nahlášením ([reportFlow]), který televize zatím nemá. Po dobu průvodce čas reklamy stojí.
 */
internal class ViewerVideoAds(
    private val chatId: Long,
    enabled: Boolean,
    scope: CoroutineScope,
    appScope: CoroutineScope,
    repository: ConversationRepository,
    logger: Logger,
) {
    /**
     * Průvodce nahlášením reklamy — tentýž jako u reklamy v kanálu, jen jiné volání. Id reklamy
     * jede jako jediná „zpráva" požadavku.
     */
    val reportFlow = ReportFlow(scope) { _, request ->
        repository.reportVideoAd(request.messageIds.single(), request.optionId)
    }

    private val rotation = VideoAdRotation(
        chatId = chatId,
        enabled = enabled,
        scope = scope,
        appScope = appScope,
        repository = repository,
        logger = logger,
        held = { reportFlow.wizard.value != null },
    )

    /** Reklama nad videem právě teď; `null` = žádná. */
    val shown: StateFlow<ShownVideoAd?> get() = rotation.shown

    fun setPlaying(messageId: Long?) = rotation.setPlaying(messageId)

    fun setHeld(value: Boolean) = rotation.setHeld(value)

    fun close() = rotation.close()

    fun open(): String? = rotation.open()

    /** ⋮ → Nahlásit reklamu. Nahlášená reklama zmizí hned, i před minimem. */
    fun report() {
        val ad = shown.value?.ad ?: return
        reportFlow.start(chatId, messageIds = listOf(ad.uniqueId)) { rotation.drop(ad.uniqueId) }
    }
}
