package eu.tintera.plume.core.telegram

import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.Location
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageAnimatedEmoji
import dev.g000sha256.tdl.dto.MessageAnimation
import dev.g000sha256.tdl.dto.MessageAudio
import dev.g000sha256.tdl.dto.MessageDice
import dev.g000sha256.tdl.dto.MessageDocument
import dev.g000sha256.tdl.dto.MessageLocation
import dev.g000sha256.tdl.dto.MessagePhoto
import dev.g000sha256.tdl.dto.MessagePoll
import dev.g000sha256.tdl.dto.MessageSticker
import dev.g000sha256.tdl.dto.MessageText
import dev.g000sha256.tdl.dto.MessageTopic
import dev.g000sha256.tdl.dto.MessageVenue
import dev.g000sha256.tdl.dto.MessageVideo
import dev.g000sha256.tdl.dto.MessageVideoNote
import dev.g000sha256.tdl.dto.MessageVoiceNote
import dev.g000sha256.tdl.dto.SearchMessagesFilter
import dev.g000sha256.tdl.dto.SearchMessagesFilterAnimation
import dev.g000sha256.tdl.dto.SearchMessagesFilterAudio
import dev.g000sha256.tdl.dto.SearchMessagesFilterDocument
import dev.g000sha256.tdl.dto.SearchMessagesFilterPhotoAndVideo
import dev.g000sha256.tdl.dto.SearchMessagesFilterUrl
import dev.g000sha256.tdl.dto.SearchMessagesFilterVideoNote
import dev.g000sha256.tdl.dto.SearchMessagesFilterVoiceNote
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.datetime.TimeZone


/**
 * Dotazy na média a obsah chatu pro [TdlConversationRepository] ([ChatMediaQueries]): fotky
 * a videa v prohlížeči, sdílená média a jejich počty, galerie přes všechny chaty, kalendář
 * zpráv, počty po dnech, statistika chatu a místa na mapě. Respektuje téma, na které je
 * konverzace zúžená.
 */
internal class TdlChatMedia(
    private val holder: TelegramClientHolder,
    private val converter: TdlMessageConverter,
    private val caches: TdlMessageCaches,
    /** Téma skupiny, na které je konverzace zúžená, viz [TdlConversationRepository]. */
    private val forumTopicId: Int?,
    /** Téma Uložených zpráv, na které je konverzace zúžená. */
    private val savedTopicId: Long?,
    /** Vlákno přímých zpráv kanálu, na které je konverzace zúžená. */
    private val directTopicId: Long?,
    /** Téma pro čtení (i téma Uložených zpráv), `null` = celý chat. */
    private val readTopic: MessageTopic?,
    /** Historie konverzace i se zúžením na téma (`TdlConversationRepository.history`). */
    private val historyOf: suspend (chatId: Long, fromMessageId: Long, limit: Int) -> Result<List<ChatMessage>>,
) {
    private val client: TdlClient get() = holder.client

    private val logger = Logger.withTag("Conversation")

    private suspend fun Message.toChatMessage(isGroup: Boolean): ChatMessage = converter.chatMessage(this, isGroup)

    private suspend fun isGroup(chatId: Long): Boolean = converter.isGroup(chatId)

    private suspend fun myId(): Long? = caches.myId()

    private suspend fun history(chatId: Long, fromMessageId: Long, limit: Int): Result<List<ChatMessage>> =
        historyOf(chatId, fromMessageId, limit)

    /**
     * Fotky a videa přes vyhledávání s filtrem, ne procházením historie — fotek bývá v chatu zlomek
     * zpráv a `getChatHistory` by kvůli pár snímkům tahal stovky textů.
     *
     * Jedno volání vrátí obě strany: záporný `offset` přidá novější zprávy, `limit` zbytek
     * starších. Zpráva [messageId] je ve výsledku sama, takže `limit` je o jednu větší.
     */
    suspend fun visualMedia(chatId: Long, messageId: Long, older: Int, newer: Int): Result<List<ChatMessage>> {
        val isGroup = isGroup(chatId)
        return client.searchChatMessages(
            chatId = chatId,
            topicId = null,
            query = "",
            senderId = null,
            fromMessageId = messageId,
            offset = -newer,
            limit = older + newer + 1,
            filter = SearchMessagesFilterPhotoAndVideo(),
        )
            .toResult()
            .map { found ->
                found.messages
                    .filterNotNull()
                    .map { it.toChatMessage(isGroup) }
                    .filter { message ->
                        val photo = message.media as? MessageMedia.Photo
                        val video = message.media as? MessageMedia.Video
                        (photo != null || video != null) &&
                            message.selfDestructType == null &&
                            photo?.isSecret != true &&
                            video?.isSecret != true
                    }
                    .sortedBy { it.id }
            }
    }

    /** TDLib počítá od nejnovější; prohlížeč řadí od nejstarší, takže se to obrací. */
    suspend fun visualMediaPosition(chatId: Long, messageId: Long): Result<PhotoPosition?> {
        val filter = SearchMessagesFilterPhotoAndVideo()
        val fromNewest = client.getChatMessagePosition(chatId = chatId, filter = filter, messageId = messageId)
            .toResult()
            .getOrElse { return Result.failure(it) }
            .count
        val total = client.getChatMessageCount(chatId = chatId, filter = filter, returnLocal = false)
            .toResult()
            .getOrElse { return Result.failure(it) }
            .count
        val number = total - fromNewest + 1
        return Result.success(PhotoPosition(number, total).takeIf { fromNewest > 0 && number in 1..total })
    }

    /**
     * Sdílený obsah profilu: hledání s filtrem, ne procházení historie — fotek, souborů
     * a odkazů bývá zlomek zpráv a `getChatHistory` by kvůli nim tahal stovky textů.
     *
     * Mizející a tajná média se vyřazují stejně jako v prohlížeči: obsah, který má zmizet po
     * zhlédnutí, do trvalého přehledu nepatří.
     */
    suspend fun sharedMedia(
        chatId: Long,
        kind: SharedMediaKind,
        fromMessageId: Long,
        query: String,
        offset: Int,
    ): Result<SharedMediaPage> {
        val isGroup = isGroup(chatId)
        return client.searchChatMessages(
            chatId = chatId,
            topicId = null,
            query = query,
            senderId = null,
            fromMessageId = fromMessageId,
            offset = offset,
            // Limit musí být větší než -offset, jinak by TDLib nevrátil nic staršího.
            limit = maxOf(SHARED_MEDIA_PAGE, 1 - offset),
            filter = kind.toFilter(),
        )
            .toResult()
            .map { found ->
                val messages = found.messages
                    .filterNotNull()
                    .map { it.toChatMessage(isGroup) }
                    // Článek s fotkami a videi patří do Médií taky — TDLib ho hledáním vrací
                    // a mřížka ho rozbalí na dlaždice (`sharedMediaTiles`).
                    .filter { kind != SharedMediaKind.Media || it.isLastingVisualMedia || it.hasArticleVisualMedia }
                    // Mizející kolečko a hlasovka po přehrání zmizí, do trvalého přehledu nepatří.
                    .filter { (kind != SharedMediaKind.VideoNotes && kind != SharedMediaKind.Voice) || it.selfDestructType == null }
                // Konec se pozná JEN podle toho, že server nevrátil nic. Počet po filtrování
                // na to nestačí: stránka samých mizejících fotek vyjde prázdná uprostřed chatu.
                SharedMediaPage(
                    messages = messages,
                    reachedEnd = found.messages.isEmpty(),
                    nextFromMessageId = found.messages.lastOrNull()?.id ?: 0,
                )
            }
    }

    suspend fun sharedMediaPositions(chatId: Long, kind: SharedMediaKind): Result<SharedMediaPositions> =
        client.getChatSparseMessagePositions(
            chatId = chatId,
            filter = kind.toFilter(),
            // Od nejnovější zprávy; pozice jsou počítané od ní.
            fromMessageId = 0,
            limit = SPARSE_POSITIONS_LIMIT,
            savedMessagesTopicId = 0,
        )
            .toResult()
            .map { found ->
                SharedMediaPositions(
                    totalCount = found.totalCount,
                    positions = found.positions
                        .map { MediaPosition(position = it.position, messageId = it.messageId, timestamp = it.date) }
                        .sortedBy { it.position },
                )
            }

    suspend fun galleryMedia(offset: String): Result<GalleryPage> =
        client.searchMessages(
            chatList = null,
            query = "",
            offset = offset,
            limit = GALLERY_PAGE,
            filter = SearchMessagesFilterPhotoAndVideo(),
            chatTypeFilter = null,
            minDate = 0,
            maxDate = 0,
        )
            .toResult()
            .map { found ->
                GalleryPage(
                    // Jméno odesílatele galerie nepotřebuje, proto bez dotazu, jestli je chat skupina.
                    items = found.messages.filterNotNull()
                        .map { GalleryItem(it.chatId, it.toChatMessage(isGroup = false)) }
                        .filter { it.message.isLastingVisualMedia },
                    // TDLib vrací prázdný offset na konci.
                    nextOffset = found.nextOffset.takeIf { it.isNotEmpty() },
                )
            }
            .onFailure { logger.w(it) { "Galerii se nepodařilo načíst." } }

    /**
     * Počty se ptají naráz, ne jeden po druhém — jsou to tři nezávislé dotazy na server a profil
     * podle nich teprve vykreslí řádky. Druh, na který server neodpoví, má nulu: řádek se
     * neukáže, ale ostatní se tím nezahodí.
     */
    suspend fun sharedMediaCounts(chatId: Long): Result<SharedMediaCounts> = runCatching {
        coroutineScope {
            val counts = SharedMediaKind.entries
                .map { kind -> async { kind to countOf(chatId, kind) } }
                .awaitAll()
                .toMap()
            SharedMediaCounts(
                media = counts.getValue(SharedMediaKind.Media),
                files = counts.getValue(SharedMediaKind.Files),
                links = counts.getValue(SharedMediaKind.Links),
                music = counts.getValue(SharedMediaKind.Music),
                gifs = counts.getValue(SharedMediaKind.Gifs),
                videoNotes = counts.getValue(SharedMediaKind.VideoNotes),
                voice = counts.getValue(SharedMediaKind.Voice),
            )
        }
    }

    suspend fun mediaCalendar(chatId: Long, fromMessageId: Long, kind: SharedMediaKind): Result<MediaCalendarPage> {
        val isGroup = isGroup(chatId)
        return client.getChatMessageCalendar(
            chatId = chatId,
            // Téma Uložených zpráv a vlákno přímých zpráv TDLib umí; téma skupiny ne („forum
            // topics aren't supported"), tam se kalendář nenabízí.
            topicId = readTopic.takeIf { forumTopicId == null },
            filter = kind.toFilter(),
            fromMessageId = fromMessageId,
        )
            .toResult()
            .map { calendar ->
                val days = calendar.days.toList()
                MediaCalendarPage(
                    days = days.map { MediaCalendarDay(count = it.totalCount, message = it.message.toChatMessage(isGroup)) },
                    // Dny jdou od nejnovějšího a každý nese svou PRVNÍ zprávu, takže nejstarší
                    // zpráva stránky je u posledního dne — od ní se pokračuje k starším.
                    nextFromMessageId = days.lastOrNull()?.message?.id ?: 0,
                    reachedEnd = days.isEmpty(),
                )
            }
    }

    /**
     * Historie po stránkách ([HISTORY_PAGE]) ke starším; počítá se jen id a čas, převod tisíců
     * zpráv na [ChatMessage] by byl práce zbytečně. Téma Uložených zpráv a vlákno přímých zpráv
     * mají vlastní historii bez volby „jen lokálně" — tam jde vždycky o server.
     */
    suspend fun messageCountsByDay(
        chatId: Long,
        fromMessageId: Long,
        onlyLocal: Boolean,
        maxMessages: Int,
        zone: TimeZone,
        includeFrom: Boolean,
    ): Result<HistoryCounts> = runCatching {
        var from = fromMessageId
        // Zpráva, od které se navazuje, je spočtená z předchozího úseku.
        val seen = HashSet<Long>().apply { if (fromMessageId != 0L && !includeFrom) add(fromMessageId) }
        val timestamps = mutableListOf<Int>()
        var oldest: Pair<Long, Int>? = null
        var newest: Int? = null
        // Jestli stránka od [fromMessageId] obsahuje i ji samotnou, TDLib neslibuje; přečte se zvlášť.
        if (includeFrom && fromMessageId != 0L) {
            val first = client.getMessage(chatId = chatId, messageId = fromMessageId).toResult().getOrThrow()
            seen += first.id
            timestamps += first.date
            oldest = first.id to first.date
            newest = first.date
        }
        var idle = 0
        var reachedEnd = false
        while (timestamps.size < maxMessages) {
            val page: List<Pair<Long, Int>> = if (savedTopicId != null || directTopicId != null) {
                history(chatId = chatId, fromMessageId = from, limit = HISTORY_PAGE).getOrThrow().map { it.id to it.timestamp }
            } else {
                client.getChatHistory(chatId = chatId, fromMessageId = from, offset = 0, limit = HISTORY_PAGE, onlyLocal = onlyLocal)
                    .toResult().getOrThrow().messages.filterNotNull().map { it.id to it.date }
            }
            // Stránka začíná zprávou [from] (nebo za ní) a TDLib smí vrátit méně, než se chtělo
            // — co už bylo, se nepočítá znovu. Lokální databáze řekne „nic" hned a napořád; ze
            // serveru se prázdná stránka zkusí ještě jednou, než se vezme jako začátek chatu.
            val fresh = page.filter { seen.add(it.first) }
            if (fresh.isEmpty()) {
                if (onlyLocal || ++idle >= EMPTY_PAGE_ATTEMPTS) {
                    reachedEnd = true
                    break
                }
                continue
            }
            idle = 0
            timestamps += fresh.map { it.second }
            if (newest == null) newest = fresh.maxBy { it.first }.second
            val last = fresh.minBy { it.first }
            oldest = last
            from = last.first
        }
        HistoryCounts(
            days = countMessagesByDay(timestamps, zone),
            oldestMessageId = oldest?.first,
            oldestTimestamp = oldest?.second,
            newestTimestamp = newest,
            reachedEnd = reachedEnd,
        )
    }.onFailure { logger.w(it) { "Zprávy po dnech se nepodařilo spočítat." } }

    /**
     * Týž průchod jako [messageCountsByDay], jen s otiskem zprávy místo času. Jen celý chat —
     * téma Uložených zpráv a vlákno přímých zpráv statistiku nemají.
     */
    suspend fun messageStats(
        chatId: Long,
        fromMessageId: Long,
        onlyLocal: Boolean,
        maxMessages: Int,
    ): Result<MessageStatsPage> = runCatching {
        check(savedTopicId == null && directTopicId == null) { "Statistika jen pro celý chat" }
        val saved = chatId == myId()
        val walk = walkHistory(chatId, fromMessageId, onlyLocal, maxMessages) { it.toMessageStat(saved) }
        MessageStatsPage(messages = walk.items, oldestMessageId = walk.oldestMessageId, reachedEnd = walk.reachedEnd)
    }.onFailure { logger.w(it) { "Zprávy pro statistiku se nepodařilo projít." } }

    /**
     * Polohy a místa v chatu: týž průchod historií jako statistika, jen se převedou zprávy
     * s polohou ([MessageLocation], [MessageVenue], i živá). TDLib na polohy filtr hledání nemá.
     */
    suspend fun chatLocations(
        chatId: Long,
        fromMessageId: Long,
        onlyLocal: Boolean,
        maxMessages: Int,
    ): Result<ChatLocationsPage> = runCatching {
        check(savedTopicId == null && directTopicId == null) { "Polohy jen pro celý chat" }
        val group = isGroup(chatId)
        val walk = walkHistory(chatId, fromMessageId, onlyLocal, maxMessages) { message ->
            if (message.content is MessageLocation || message.content is MessageVenue) message.toChatMessage(group) else null
        }
        ChatLocationsPage(messages = walk.items, oldestMessageId = walk.oldestMessageId, reachedEnd = walk.reachedEnd)
    }.onFailure { logger.w(it) { "Polohy v chatu se nepodařilo projít." } }

    /** Co z průchodu historií vzešlo: převedené zprávy, kde se skončilo a jestli je to konec. */
    private class HistoryWalk<T>(val items: List<T>, val oldestMessageId: Long?, val reachedEnd: Boolean)

    /**
     * Historie od [fromMessageId] (bez ní) ke starším po stránkách, nejvýš [maxMessages] zpráv;
     * [map] vybere a převede, co se má vrátit. Jako u počtů po dnech: co už bylo, se nepočítá
     * znovu; prázdná stránka ze serveru se zkusí ještě jednou, než se vezme jako začátek chatu.
     */
    private suspend fun <T : Any> walkHistory(
        chatId: Long,
        fromMessageId: Long,
        onlyLocal: Boolean,
        maxMessages: Int,
        map: suspend (Message) -> T?,
    ): HistoryWalk<T> {
        var from = fromMessageId
        val seen = HashSet<Long>().apply { if (fromMessageId != 0L) add(fromMessageId) }
        val items = mutableListOf<T>()
        var oldest: Long? = null
        var walked = 0
        var idle = 0
        var reachedEnd = false
        while (walked < maxMessages) {
            val page = client.getChatHistory(chatId = chatId, fromMessageId = from, offset = 0, limit = HISTORY_PAGE, onlyLocal = onlyLocal)
                .toResult().getOrThrow().messages.filterNotNull()
            val fresh = page.filter { seen.add(it.id) }
            if (fresh.isEmpty()) {
                if (onlyLocal || ++idle >= EMPTY_PAGE_ATTEMPTS) {
                    reachedEnd = true
                    break
                }
                continue
            }
            idle = 0
            walked += fresh.size
            fresh.forEach { message -> map(message)?.let(items::add) }
            val last = fresh.minBy { it.id }
            oldest = last.id
            from = last.id
        }
        return HistoryWalk(items, oldest, reachedEnd)
    }

    private suspend fun countOf(chatId: Long, kind: SharedMediaKind): Int =
        client.getChatMessageCount(chatId = chatId, filter = kind.toFilter(), returnLocal = false)
            .toResult()
            .map { it.count }
            .getOrDefault(0)
}

/** Zpráv na stránku sdíleného obsahu. Mřížka jich na obrazovku vezme pár desítek. */
/** Kolik řídkých pozic chtít; víc server nevydá (`getChatSparseMessagePositions`: 50–2000). */
private const val SPARSE_POSITIONS_LIMIT = 2000

private const val SHARED_MEDIA_PAGE = 50

/** Filtr `searchChatMessages` pro druh sdíleného obsahu. */
private fun SharedMediaKind.toFilter(): SearchMessagesFilter = when (this) {
    SharedMediaKind.Media -> SearchMessagesFilterPhotoAndVideo()
    SharedMediaKind.Files -> SearchMessagesFilterDocument()
    SharedMediaKind.Music -> SearchMessagesFilterAudio()
    SharedMediaKind.Links -> SearchMessagesFilterUrl()
    SharedMediaKind.Gifs -> SearchMessagesFilterAnimation()
    SharedMediaKind.VideoNotes -> SearchMessagesFilterVideoNote()
    SharedMediaKind.Voice -> SearchMessagesFilterVoiceNote()
}

/**
 * Fotka nebo video, které v chatu zůstávají.
 *
 * Mizející a tajná se vyřazují: přehled sdílených médií je trvalý seznam a obsah, který má po
 * zhlédnutí zmizet, do něj nepatří — stejně jako se nedostane do listování v prohlížeči.
 */
private val ChatMessage.hasArticleVisualMedia: Boolean
    get() = article?.media.orEmpty().any { it.media is MessageMedia.Photo || it.media is MessageMedia.Video }

private val ChatMessage.isLastingVisualMedia: Boolean
    get() {
        val photo = media as? MessageMedia.Photo
        val video = media as? MessageMedia.Video
        return (photo != null || video != null) &&
            selfDestructType == null &&
            photo?.isSecret != true &&
            video?.isSecret != true
    }

/** Stránka historie při počítání zpráv po dnech (víc TDLib v jednom dotazu nevydá). */
private const val HISTORY_PAGE = 100

/** Stránka galerie přes všechny chaty (TDLib bere nejvýš 100). */
private const val GALLERY_PAGE = 60

/** Kolikrát prázdná stránka ze serveru, než se vezme jako začátek chatu. */
private const val EMPTY_PAGE_ATTEMPTS = 2

/**
 * Otisk zprávy pro statistiku chatu; servisní oznámení `null`. [savedMessages]: v Uložených
 * zprávách je všechno vlastní, i přeposlané (jako v [ChatMessage.isOutgoing]).
 */
private fun Message.toMessageStat(savedMessages: Boolean): MessageStat? {
    val content = content
    if (content.serviceText(isChannelPost) != null) return null
    val (kind, text) = when (content) {
        is MessageText -> MessageStatKind.Text to content.text.text
        is MessagePhoto -> MessageStatKind.Photo to content.caption.text
        is MessageVideo -> MessageStatKind.Video to content.caption.text
        is MessageAnimation -> MessageStatKind.Gif to content.caption.text
        is MessageDocument -> MessageStatKind.File to content.caption.text
        is MessageAudio -> MessageStatKind.Music to content.caption.text
        is MessageVoiceNote -> MessageStatKind.Voice to content.caption.text
        is MessageVideoNote -> MessageStatKind.VideoNote to ""
        is MessageSticker, is MessageAnimatedEmoji, is MessageDice -> MessageStatKind.Sticker to ""
        is MessagePoll -> MessageStatKind.Poll to ""
        is MessageLocation, is MessageVenue -> MessageStatKind.Location to ""
        else -> MessageStatKind.Other to ""
    }
    return MessageStat(
        id = id,
        timestamp = date,
        senderId = senderId.plainId(),
        isOutgoing = isOutgoing || savedMessages,
        kind = kind,
        characters = text.length,
        reactions = interactionInfo?.reactions?.reactions?.filterNotNull().orEmpty().mapNotNull { reaction ->
            reaction.type.toReactionKey()?.let { ReactionCount(it, reaction.totalCount) }
        },
    )
}
