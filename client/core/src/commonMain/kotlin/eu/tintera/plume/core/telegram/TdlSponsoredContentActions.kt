package eu.tintera.plume.core.telegram

import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.MessageSourceChatHistory
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.flow.map

/** Hlášení reklam v chatu a ve videu nad TDLib; [TdlConversationRepository] na ni deleguje [SponsoredContentActions]. */
internal class TdlSponsoredContentActions(private val holder: TelegramClientHolder) : SponsoredContentActions {
    private val client: TdlClient get() = holder.client
    private val logger = Logger.withTag("Conversation")

    override suspend fun reportSponsoredView(chatId: Long, messageId: Long): Result<Unit> =
        // TDLib nemá pro sponzorované zprávy zvláštní funkci — jejich id se předává do
        // `viewMessages` stejně jako u běžných.
        client.viewMessages(
            chatId = chatId,
            messageIds = longArrayOf(messageId),
            source = MessageSourceChatHistory(),
            forceRead = false,
        )
            .toResult()
            .map { }

    override suspend fun reportSponsoredClick(
        chatId: Long,
        messageId: Long,
        isMediaClick: Boolean,
        fromFullscreen: Boolean,
    ): Result<Unit> =
        client.clickChatSponsoredMessage(
            chatId = chatId,
            messageId = messageId,
            isMediaClick = isMediaClick,
            fromFullscreen = fromFullscreen,
        )
            .toResult()
            .map { }

    override suspend fun reportSponsored(chatId: Long, messageId: Long, optionId: ReportOptionId?): Result<ReportStep> =
        client.reportChatSponsoredMessage(chatId = chatId, messageId = messageId, optionId = optionId.tdlBytes)
            .toResult()
            .toReportStep { logger.w(it) { "Nahlášení sponzorované zprávy $messageId selhalo." } }

    override suspend fun videoAds(chatId: Long, messageId: Long): Result<VideoAds?> = runCatching {
        val properties = client.getMessageProperties(chatId = chatId, messageId = messageId).toResult().getOrThrow()
        if (!properties.canGetVideoAdvertisements) return@runCatching null
        val result = client.getVideoMessageAdvertisements(chatId = chatId, messageId = messageId).toResult().getOrThrow()
        val ads = result.advertisements.map { ad ->
            VideoAd(
                uniqueId = ad.uniqueId,
                title = ad.title,
                text = ad.text,
                minDisplaySeconds = ad.minDisplayDuration,
                maxDisplaySeconds = ad.maxDisplayDuration,
                canBeReported = ad.canBeReported,
                url = ad.sponsor.url,
                photo = ad.sponsor.photo?.toMedia(),
                sponsorInfo = ad.sponsor.info,
                additionalInfo = ad.additionalInfo,
            )
        }
        ads.takeIf { it.isNotEmpty() }?.let {
            VideoAds(ads = it, startDelaySeconds = result.startDelay, betweenDelaySeconds = result.betweenDelay)
        }
    }

    override suspend fun reportVideoAdView(uniqueId: Long): Result<Unit> =
        client.viewVideoMessageAdvertisement(advertisementUniqueId = uniqueId).toResult().map { }

    override suspend fun reportVideoAdClick(uniqueId: Long): Result<Unit> =
        client.clickVideoMessageAdvertisement(advertisementUniqueId = uniqueId).toResult().map { }

    override suspend fun reportVideoAd(uniqueId: Long, optionId: ReportOptionId?): Result<ReportStep> =
        client.reportVideoMessageAdvertisement(advertisementUniqueId = uniqueId, optionId = optionId.tdlBytes)
            .toResult()
            .toReportStep { logger.w(it) { "Nahlášení reklamy ve videu $uniqueId selhalo." } }

    override suspend fun reportViewMetrics(chatId: Long, metrics: MessageViewMetrics): Result<Unit> =
        client.sendMessageViewMetrics(
            chatId = chatId,
            messageId = metrics.messageId,
            timeInViewMs = metrics.timeInViewMs,
            activeTimeInViewMs = metrics.activeTimeInViewMs,
            heightToViewportRatioPerMille = metrics.heightToViewportRatioPerMille,
            seenRangeRatioPerMille = metrics.seenRangeRatioPerMille,
        )
            .toResult()
            .map { }
}
