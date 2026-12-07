package eu.tintera.plume.core.telegram

import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.PublicChatTypeHasUsername
import dev.g000sha256.tdl.dto.Supergroup
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull

/**
 * Veřejné chaty pro [TdlChatRepository]: limit veřejných odkazů, vlastní veřejné chaty a uvolnění
 * odkazu, neaktivní skupiny a skupiny vhodné pro diskusi kanálu. Chaty skládá [summariesFor].
 */
internal class TdlPublicChats(
    private val holder: TelegramClientHolder,
    private val logger: Logger,
    /** Chaty podle id, bez zamčených (`TdlChatRepository.summariesFor`). */
    private val summariesFor: suspend (LongArray) -> List<ChatSummary>,
) {
    private val client: TdlClient get() = holder.client

    /** Server vrací jen id; jména a fotky dočte [summariesFor] z lokální databáze. */
    suspend fun inactiveGroups(): Result<List<ChatSummary>> =
        client.getInactiveSupergroupChats().toResult()
            .onFailure { logger.w(it) { "Neaktivní skupiny se nepodařilo načíst." } }
            .map { summariesFor(it.chatIds) }

    /** Limit se pozná podle chyby; jiná chyba (spojení) je selhání, ne odpověď. */
    suspend fun canCreatePublicChat(): Result<Boolean> {
        val failure = client.checkCreatedPublicChatsLimit(type = PublicChatTypeHasUsername()).toResult().exceptionOrNull()
            ?: return Result.success(true)
        if (failure.isPublicChatsLimit()) return Result.success(false)
        logger.w(failure) { "Limit veřejných chatů se nepodařilo zjistit." }
        return Result.failure(failure)
    }

    /** Server vrací jen id; jména a fotky dočte [summariesFor], odkaz supergroupa. */
    suspend fun createdPublicChats(): Result<List<PublicChat>> =
        client.getCreatedPublicChats(type = PublicChatTypeHasUsername()).toResult()
            .onFailure { logger.w(it) { "Vlastní veřejné chaty se nepodařilo načíst." } }
            .map { found ->
                summariesFor(found.chatIds).mapNotNull { summary ->
                    val supergroup = supergroupOf(summary.id) ?: return@mapNotNull null
                    val usernames = supergroup.usernames
                    val username = usernames?.editableUsername?.takeIf { it.isNotEmpty() }
                        ?: usernames?.activeUsernames?.firstOrNull()
                        ?: return@mapNotNull null
                    PublicChat(summary, username)
                }
            }

    /**
     * Upravitelné jméno se maže `setSupergroupUsername("")` — vypnout ho
     * `toggleSupergroupUsernameIsActive` nejde. Další aktivní jména (sběratelská z Fragmentu)
     * se vypnou; jinak by chat zůstal veřejný a místo pod limitem by se neuvolnilo.
     */
    suspend fun releasePublicLink(chatId: Long): Result<Unit> = runCatching {
        val supergroup = supergroupOf(chatId) ?: error("Chat $chatId není supergroupa.")
        val usernames = supergroup.usernames ?: return@runCatching
        val editable = usernames.editableUsername
        if (editable.isNotEmpty()) {
            client.setSupergroupUsername(supergroupId = supergroup.id, username = "").toResult().getOrThrow()
        }
        usernames.activeUsernames.filter { it != editable }.forEach { username ->
            client.toggleSupergroupUsernameIsActive(supergroupId = supergroup.id, username = username, isActive = false)
                .toResult().getOrThrow()
        }
    }.onFailure { logger.w(it) { "Odkaz chatu $chatId se nepodařilo odebrat." } }

    suspend fun suitableDiscussionChats(): List<ChatSummary> =
        client.getSuitableDiscussionChats().toResult()
            .map { summariesFor(it.chatIds) }
            .getOrElse { failure ->
                logger.w(failure) { "Skupiny pro diskusi kanálu se nepodařilo načíst." }
                emptyList()
            }

    private suspend fun supergroupOf(chatId: Long): Supergroup? {
        val type = client.getChat(chatId = chatId).toResult().getOrNull()?.type as? ChatTypeSupergroup ?: return null
        return client.getSupergroup(supergroupId = type.supergroupId).toResult().getOrNull()
    }
}
