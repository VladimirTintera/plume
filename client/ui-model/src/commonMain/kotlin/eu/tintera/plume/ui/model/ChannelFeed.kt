package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia

/**
 * Příspěvek kanálu ve feedu: jedna zpráva, nebo album (stejné `mediaAlbumId`). Popisek nese
 * hlavní zpráva alba ([albumPrimary]), počty jen ta, ke které server přivázal diskusi — hledají
 * se napříč albem. Kanál jako feed karet má dnes televize; model je tady, ať ho další klient
 * nepíše znovu.
 */
class ChannelPost(val messages: List<ChatMessage>) {
    val id: Long get() = messages.first().id
    val timestamp: Int get() = messages.first().timestamp
    val text: String get() = albumPrimary(messages).text

    /** Formátování [text] (entity hlavní zprávy alba, [albumPrimary]). */
    val entities get() = albumPrimary(messages).entities
    val media: List<MessageMedia> get() = mediaMessages.mapNotNull { it.media }

    /** Zprávy příspěvku s fotkou nebo videem (k médiu je potřeba id kvůli odkrytí spoileru). */
    val mediaMessages: List<ChatMessage> get() = messages.filter { it.media is MessageMedia.Photo || it.media is MessageMedia.Video }
    val statsMessage: ChatMessage get() = messages.firstOrNull { it.postStats?.comments != null } ?: messages.last()

    /** Obrázek náhledu odkazu (ne profilovka cíle odkazu na Telegram) pro kartu příspěvku bez média. */
    val previewPhoto: MessageMedia.Photo? get() = messages.firstNotNullOfOrNull { it.linkPreview }?.takeUnless { it.roundPhoto }?.photo

    /** Popis obsahu pro příspěvek bez textu (anketa, soubor…), jak ho kreslí konverzace. */
    val description get() = messages.firstNotNullOfOrNull { it.description }
}

/** Zprávy (od nejstarší) složené do příspěvků od NEJNOVĚJŠÍHO; servisní zprávy feed vynechá. */
fun channelPosts(messages: List<ChatMessage>): List<ChannelPost> =
    // Alba jako v konverzaci ([groupAlbums]), od nejnovějšího příspěvku.
    groupAlbums(messages.filterNot { it.isService }).asReversed().map(::ChannelPost)

/** Pořad z kanálu: kterým směrem jede ([order]) a videa, která po startovním hrají. */
class ChannelShowQueue<T>(val order: QueueOrder, val videos: List<T>)

/**
 * Kanál jako pořad z příspěvku [postId] feedu [posts] (od nejnovějšího). „Další" může znamenat
 * dvě věci: o kartu níž (starší), nebo dál v čase (novější). Rozhoduje, odkud se pouští:
 * z nejnovějšího videa kanálu jde pořad do historie ([QueueOrder.Older], jako „přehrát vše"
 * u kanálu na YouTube), z kteréhokoli staršího k přítomnosti ([QueueOrder.Newer]) — kdo sjel
 * k staršímu videu, dohání nebo sleduje díly v pořadí, a díl 1 má pokračovat dílem 2, ne
 * dílem 0. Novější video je, když nad příspěvkem nějaké načtené je, nebo když feed ještě
 * nedočetl konec kanálu ([hasNewer], okno uprostřed historie po skoku). [video] z položky
 * fronty udělá to, co přehrávač platformy pouští.
 */
fun <T> channelShow(
    posts: List<ChannelPost>,
    postId: Long,
    hasNewer: Boolean,
    video: (ChatMessage, MessageMedia.Video) -> T,
): ChannelShowQueue<T> {
    val index = posts.indexOfFirst { it.id == postId }
    val newer = showVideos(posts, index, QueueOrder.Newer, video)
    return if (hasNewer || newer.isNotEmpty()) {
        ChannelShowQueue(QueueOrder.Newer, newer)
    } else {
        ChannelShowQueue(QueueOrder.Older, showVideos(posts, index, QueueOrder.Older, video))
    }
}

/**
 * Videa za příspěvkem [index] feedu [posts] (od nejnovějšího) ve směru [order], v pořadí, jak
 * je přehrávač pustí: starší dolů po feedu, novější nahoru (od nejbližšího).
 */
fun <T> showVideos(
    posts: List<ChannelPost>,
    index: Int,
    order: QueueOrder,
    video: (ChatMessage, MessageMedia.Video) -> T,
): List<T> {
    if (index < 0) return emptyList()
    val after = when (order) {
        QueueOrder.Older -> posts.drop(index + 1)
        QueueOrder.Newer -> posts.take(index).asReversed()
    }
    // Zprávy alba jsou od nejstarší, takže i album hraje popořadě.
    return videoQueue(after.flatMap { it.messages }, video)
}
