package eu.tintera.plume.core.telegram

import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.toResult
import dev.g000sha256.tdl.dto.TopChatCategoryUsers
import kotlinx.coroutines.flow.map

/** Historie hledání a sponzorované chaty ve výsledcích nad TDLib; [TdlChatRepository] na ni deleguje [SearchHistoryActions]. */
internal class TdlSearchHistoryActions(private val holder: TelegramClientHolder) : SearchHistoryActions {
    private val client: TdlClient get() = holder.client
    private val logger = Logger.withTag("Chats")

    /**
     * Jen hashtagy (prefix „#"), cashtagy („$") Plume nehledá. TDLib je vrací BEZ mřížky
     * („telegram"), aplikace s nimi ale pracuje jako s dotazem „#telegram" — jinak by ťuknutí
     * hledalo obyčejné slovo, ne tag. Zapisuje je jen hledání veřejných příspěvků podle tagu.
     */
    override suspend fun searchedTags(): Result<List<String>> =
        client.getSearchedForTags(tagPrefix = "#", limit = SEARCHED_TAGS_LIMIT).toResult()
            .map { found -> found.hashtags.map { if (it.startsWith("#")) it else "#$it" } }

    override suspend fun removeSearchedTag(tag: String): Result<Unit> =
        client.removeSearchedForTag(tag = tag).toResult().map { }

    override suspend fun clearSearchedTags(): Result<Unit> =
        client.clearSearchedForTags(clearCashtags = false).toResult().map { }

    override suspend fun addRecentlyFound(chatId: Long): Result<Unit> =
        client.addRecentlyFoundChat(chatId = chatId).toResult().map { }

    override suspend fun clearRecentlyFound(): Result<Unit> =
        client.clearRecentlyFoundChats().toResult().map { }

    override suspend fun removeRecentlyFound(chatId: Long): Result<Unit> =
        client.removeRecentlyFoundChat(chatId = chatId).toResult().map { }

    override suspend fun removeTopChat(chatId: Long): Result<Unit> =
        client.removeTopChat(category = TopChatCategoryUsers(), chatId = chatId).toResult().map { }

    override suspend fun reportSponsoredChatView(uniqueId: Long): Result<Unit> =
        client.viewSponsoredChat(sponsoredChatUniqueId = uniqueId).toResult().map { }

    override suspend fun reportSponsoredChatOpen(uniqueId: Long): Result<Unit> =
        client.openSponsoredChat(sponsoredChatUniqueId = uniqueId).toResult().map { }

    override suspend fun reportSponsoredChat(uniqueId: Long, optionId: ReportOptionId?): Result<ReportStep> =
        client.reportSponsoredChat(sponsoredChatUniqueId = uniqueId, optionId = optionId.tdlBytes)
            .toResult()
            .toReportStep { logger.w(it) { "Nahlášení sponzorovaného chatu $uniqueId selhalo." } }
}

/** Kolik naposledy hledaných hashtagů se nabídne pod prázdným hledáním. */
private const val SEARCHED_TAGS_LIMIT = 10
