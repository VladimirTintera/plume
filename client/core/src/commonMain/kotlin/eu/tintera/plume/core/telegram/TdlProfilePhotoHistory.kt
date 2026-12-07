package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.filter
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.ChatPhoto
import dev.g000sha256.tdl.dto.MessageChatChangePhoto
import dev.g000sha256.tdl.dto.SearchMessagesFilterChatPhoto
import dev.g000sha256.tdl.dto.ChatTypeBasicGroup
import dev.g000sha256.tdl.dto.ChatTypePrivate
import dev.g000sha256.tdl.dto.ChatTypeSecret
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.toResult

/** Historie profilových fotek nad TDLib; [TdlProfileRepository] na ni deleguje [ProfilePhotoHistory]. */
internal class TdlProfilePhotoHistory(private val holder: TelegramClientHolder) : ProfilePhotoHistory {
    private val client: TdlClient get() = holder.client

    override suspend fun profilePhotos(chatId: Long): Result<List<ProfilePhoto>> = runCatching {
        // Kladné id bez chatu je uživatel, se kterým chat TDLib (zatím) nezná — třeba vlastní
        // účet, kdyby se Uložené zprávy nezaložily. Soukromý chat má id uživatele.
        val chat = client.getChat(chatId = chatId).toResult().getOrElse { failure ->
            if (chatId > 0) null else throw failure
        }
        // Fotky uživatele drží pořadí od serveru: první je aktuální. Podle data řadit nejde —
        // starší fotka nastavená znovu jako hlavní si nechává původní `addedDate`.
        val photos = when (val type = chat?.type) {
            null -> userPhotos(chatId)
            is ChatTypePrivate -> userPhotos(type.userId)
            is ChatTypeSecret -> userPhotos(type.userId)
            is ChatTypeBasicGroup -> groupPhotos(
                chatId = chatId,
                current = client.getBasicGroupFullInfo(basicGroupId = type.basicGroupId).toResult().getOrNull()?.photo,
            )
            is ChatTypeSupergroup -> groupPhotos(
                chatId = chatId,
                current = client.getSupergroupFullInfo(supergroupId = type.supergroupId).toResult().getOrNull()?.photo,
            )
        }
        // Aktuální fotka skupiny je zároveň v poslední zprávě o změně — jednou stačí.
        photos.distinctBy { it.id }.mapNotNull { it.toProfilePhoto() }
    }

    override suspend fun isOwnAccount(chatId: Long): Boolean =
        client.getMe().toResult().getOrNull()?.id == chatId

    /** Fotky uživatele po stránkách, dokud je server má (strop [MAX_PROFILE_PHOTOS]). */
    private suspend fun userPhotos(userId: Long): List<ChatPhoto> {
        val found = mutableListOf<ChatPhoto>()
        do {
            val page = client.getUserProfilePhotos(userId = userId, offset = found.size, limit = PROFILE_PHOTOS_PAGE)
                .toResult().getOrThrow()
            val photos = page.photos.filterNotNull()
            found += photos
        } while (photos.isNotEmpty() && found.size < page.totalCount && found.size < MAX_PROFILE_PHOTOS)
        return found
    }

    /**
     * Fotky skupiny nebo kanálu: aktuální ([current], z plných údajů) a ty ze zpráv o změně
     * fotky. Když hledání selže, zůstane aspoň aktuální — prohlížeč pak ukáže jen ji.
     */
    private suspend fun groupPhotos(chatId: Long, current: ChatPhoto?): List<ChatPhoto> {
        val found = listOfNotNull(current).toMutableList()
        var from = 0L
        do {
            val page = client.searchChatMessages(
                chatId = chatId,
                topicId = null,
                query = "",
                senderId = null,
                fromMessageId = from,
                offset = 0,
                limit = PROFILE_PHOTOS_PAGE,
                filter = SearchMessagesFilterChatPhoto(),
            ).toResult().getOrNull() ?: break
            val messages = page.messages.filterNotNull()
            found += messages.mapNotNull { (it.content as? MessageChatChangePhoto)?.photo }
            // Nula = dál už nic není. Prázdná stránka nebo stejné pokračování taky — jinak by se
            // smyčka dotazů točila donekonečna.
            val next = page.nextFromMessageId
            if (messages.isEmpty() || next == from) break
            from = next
        } while (from != 0L && found.size < MAX_PROFILE_PHOTOS)
        return found.sortedByDescending { it.addedDate }
    }

    /**
     * Profilovka jako médium prohlížeče. Animovaná je video s fotkou jako náhledem — rozměry
     * má čtvercové (`length`) a délku TDLib neposílá, přehrávač ji zjistí sám.
     */
    private fun ChatPhoto.toProfilePhoto(): ProfilePhoto? {
        val still = photoMedia(sizes = sizes.filterNotNull(), minithumbnail = minithumbnail) ?: return null
        val media = animation?.let { video ->
            MessageMedia.Video(
                fileId = video.file.id,
                thumbnailFileId = still.fileId,
                width = video.length,
                height = video.length,
                durationSeconds = 0,
                minithumbnail = still.minithumbnail,
            )
        } ?: still
        // Plná velikost: největší ze `sizes` — jen tu `reportChatPhoto` vezme.
        val full = sizes.filterNotNull().maxByOrNull { it.width * it.height }?.photo?.id
        return ProfilePhoto(id = id, addedDate = addedDate, media = media, reportFileId = full)
    }
}

/** Kolik profilových fotek se čte najednou (`getUserProfilePhotos` bere nejvýš 100). */
private const val PROFILE_PHOTOS_PAGE = 100

/** Strop historie profilovek; víc nikdo neprolistuje a každá stránka je dotaz na server. */
private const val MAX_PROFILE_PHOTOS = 300
