package eu.tintera.plume.core.telegram

import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.toResult
import dev.g000sha256.tdl.dto.ArchiveChatListSettings
import dev.g000sha256.tdl.dto.ChatListArchive
import dev.g000sha256.tdl.dto.ChatListMain
import dev.g000sha256.tdl.dto.ChatTypePrivate
import dev.g000sha256.tdl.dto.MessageSourceChatHistory
import dev.g000sha256.tdl.dto.MessageSourceChatList
import dev.g000sha256.tdl.dto.OptionValueBoolean
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.map

/** Akce nad chatem v seznamu (přečtení, připnutí, archiv) nad TDLib; [TdlChatRepository] na ni deleguje [ChatListActions]. */
internal class TdlChatListActions(private val holder: TelegramClientHolder) : ChatListActions {
    private val client: TdlClient get() = holder.client
    private val logger = Logger.withTag("Chats")

    override suspend fun readAll(folder: ChatFolder): Result<Unit> {
        val list = folder.toChatList() ?: return Result.failure(UnsupportedOperationException("Složka $folder není seznam TDLib."))
        return client.readChatList(chatList = list).toResult().map { }
    }

    /**
     * Totéž co „označit jako přečtené" v oficiálních klientech: nejnovější zpráva se nahlásí jako
     * zhlédnutá (`forceRead`, zdroj seznam chatů) — server tím přečte i všechno před ní —
     * a zmínky, reakce a ruční příznak se vynulují zvlášť, protože na přečtení zpráv nevisí.
     * Volá se jen to, co je potřeba; `getChat` je lokální.
     */
    override suspend fun readChat(chatId: Long): Result<Unit> = runCatching {
        val chat = client.getChat(chatId = chatId).toResult().getOrThrow()
        chat.lastMessage?.let { last ->
            if (chat.unreadCount > 0) {
                client.viewMessages(
                    chatId = chatId,
                    messageIds = longArrayOf(last.id),
                    source = MessageSourceChatList(),
                    forceRead = true,
                ).toResult().getOrThrow()
            }
        }
        if (chat.unreadMentionCount > 0) client.readAllChatMentions(chatId = chatId).toResult().getOrThrow()
        if (chat.unreadReactionCount > 0) client.readAllChatReactions(chatId = chatId).toResult().getOrThrow()
        if (chat.isMarkedAsUnread) {
            client.toggleChatIsMarkedAsUnread(chatId = chatId, isMarkedAsUnread = false).toResult().getOrThrow()
        }
    }

    override suspend fun readUpTo(chatId: Long, messageId: Long): Result<Unit> = runCatching {
        val chat = client.getChat(chatId = chatId).toResult().getOrThrow()
        if (chat.unreadCount == 0 || messageId <= chat.lastReadInboxMessageId) return@runCatching
        val last = chat.lastMessage
        // Až po poslední zprávu: ta je v databázi vždycky. Starší se napřed dočte (`getMessage`
        // jde i na server), jinak by ji TDLib v `viewMessages` nemusel znát.
        val target = if (last != null && messageId >= last.id) {
            last.id
        } else {
            client.getMessage(chatId = chatId, messageId = messageId).toResult().getOrThrow()
            messageId
        }
        client.viewMessages(
            chatId = chatId,
            messageIds = longArrayOf(target),
            source = MessageSourceChatHistory(),
            // Přečte i všechno před ní, jako hlášení z konverzace (`markRead`).
            forceRead = true,
        ).toResult().getOrThrow()
    }

    override suspend fun setMarkedAsUnread(chatId: Long, unread: Boolean): Result<Unit> =
        client.toggleChatIsMarkedAsUnread(chatId = chatId, isMarkedAsUnread = unread)
            .toResult()
            .map { }

    override suspend fun setPinned(chatId: Long, folder: ChatFolder, pinned: Boolean): Result<Unit> {
        val list = folder.toChatList() ?: return Result.failure(UnsupportedOperationException("Složka $folder není seznam TDLib."))
        return client.toggleChatIsPinned(chatList = list, chatId = chatId, isPinned = pinned).toResult().map { }
    }

    override suspend fun setPinnedOrder(folder: ChatFolder, chatIds: List<Long>): Result<Unit> {
        val list = folder.toChatList() ?: return Result.failure(UnsupportedOperationException("Složka $folder není seznam TDLib."))
        return client.setPinnedChats(chatList = list, chatIds = chatIds.toLongArray()).toResult().map { }
    }

    /**
     * `addChatToList` chat do cílové složky PŘESUNE: hlavní seznam a archiv se vylučují, takže
     * TDLib z té druhé pošle odebrání samo (`UpdateChatPosition` s nulovým `order`).
     */
    override suspend fun setArchived(chatId: Long, archived: Boolean): Result<Unit> =
        client.addChatToList(
            chatId = chatId,
            chatList = if (archived) ChatListArchive() else ChatListMain(),
        )
            .toResult()
            .map { }

    /**
     * Nastavení archivu a k němu volba serveru, jestli se smí zapínat automatická archivace.
     * Nenastavená volba přijde jako `OptionValueEmpty`, tedy „nesmí".
     */
    override suspend fun archiveSettings(): Result<ArchiveSettings> {
        val settings = client.getArchiveChatListSettings().toResult()
            .onFailure { logger.w(it) { "Nastavení archivu se nepodařilo přečíst." } }
            .getOrElse { return Result.failure(it) }
        val canArchiveUnknown = client.getOption(name = ARCHIVE_UNKNOWN_OPTION).toResult().getOrNull()
        return Result.success(
            ArchiveSettings(
                archiveUnknownSenders = settings.archiveAndMuteNewChatsFromUnknownUsers,
                keepUnmutedArchived = settings.keepUnmutedChatsArchived,
                keepFromFoldersArchived = settings.keepChatsFromFoldersArchived,
                canArchiveUnknownSenders = (canArchiveUnknown as? OptionValueBoolean)?.value == true,
            ),
        )
    }

    /** Zapisuje se celým objektem — všechny tři volby jsou v [ArchiveSettings]. */
    override suspend fun setArchiveSettings(settings: ArchiveSettings): Result<Unit> =
        client.setArchiveChatListSettings(
            settings = ArchiveChatListSettings(
                archiveAndMuteNewChatsFromUnknownUsers = settings.archiveUnknownSenders,
                keepUnmutedChatsArchived = settings.keepUnmutedArchived,
                keepChatsFromFoldersArchived = settings.keepFromFoldersArchived,
            ),
        )
            .toResult()
            .map { }
            .onFailure { logger.w(it) { "Nastavení archivu se nepodařilo uložit." } }

    /**
     * U chatu s botem se volba NEUKLÁDÁ: TDLib ji přijme jen ve skupině („The method is available
     * only in forum channels", `toggle_dialog_view_as_messages`). Přepnutí tak platí jen pro
     * otevřenou obrazovku a příště se bot otevře zase konverzací (viz [botForumLayout]).
     */
    override suspend fun setViewAsTopics(chatId: Long, viewAsTopics: Boolean): Result<Unit> {
        if (client.getChat(chatId = chatId).toResult().getOrNull()?.type is ChatTypePrivate) return Result.success(Unit)
        return client.toggleChatViewAsTopics(chatId = chatId, viewAsTopics = viewAsTopics)
            .toResult()
            .map { }
    }

    /**
     * Obojí souběžně, jak to TDLib u `canUnarchive` předepisuje („simultaneously"). Selhání
     * kteréhokoli je selhání celku; co prošlo, se nevrací — přesunutý chat se ztlumením by
     * uživatel viděl a napravil, kdežto „vrácení" bez přesunu by vypadalo, že nic neudělalo.
     */
    override suspend fun unarchiveFromSpamBar(chatId: Long): Result<Unit> = coroutineScope {
        val move = async { setArchived(chatId, archived = false) }
        val unmute = async {
            client.setChatNotificationSettings(chatId = chatId, notificationSettings = defaultChatNotificationSettings())
                .toResult()
                .map { }
        }
        listOf(move, unmute).awaitAll().firstOrNull { it.isFailure } ?: Result.success(Unit)
    }
}

/** Server rozhoduje, jestli účet smí zapnout automatickou archivaci chatů od neznámých. */
private const val ARCHIVE_UNKNOWN_OPTION = "can_archive_and_mute_new_chats_from_unknown_users"
