package eu.tintera.plume.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch

/** Pořad puštěný z jednoho příspěvku kanálu: kterým směrem jede a videa, která po něm hrají. */
@Immutable
class ChannelShow(val order: QueueOrder, val videos: List<VideoRequest>)

/**
 * Kanál jako pořad z příspěvku [postId]. Feed jde od nejnovějšího, takže „další" může znamenat
 * dvě věci: o kartu níž (starší), nebo dál v čase (novější). Rozhoduje, odkud se pouští:
 * z nejnovějšího videa kanálu jde pořad do historie ([QueueOrder.Older], jako „přehrát vše"
 * u kanálu na YouTube), z kteréhokoli staršího k přítomnosti ([QueueOrder.Newer]) — kdo sjel
 * k staršímu videu, dohání nebo sleduje díly v pořadí, a díl 1 má pokračovat dílem 2, ne
 * dílem 0. Novější video je, když nad příspěvkem nějaké načtené je, nebo když feed ještě
 * nedočetl konec kanálu ([hasNewer], okno uprostřed historie po skoku).
 */
fun channelShow(chatId: Long, posts: List<ChannelPost>, postId: Long, hasNewer: Boolean): ChannelShow {
    val index = posts.indexOfFirst { it.id == postId }
    val newer = showVideos(chatId, posts, index, QueueOrder.Newer)
    return if (hasNewer || newer.isNotEmpty()) {
        ChannelShow(QueueOrder.Newer, newer)
    } else {
        ChannelShow(QueueOrder.Older, showVideos(chatId, posts, index, QueueOrder.Older))
    }
}

/**
 * Videa za příspěvkem [index] feedu [posts] (od nejnovějšího) ve směru [order], v pořadí, jak
 * je přehrávač pustí: starší dolů po feedu, novější nahoru (od nejbližšího).
 */
fun showVideos(chatId: Long, posts: List<ChannelPost>, index: Int, order: QueueOrder): List<VideoRequest> {
    if (index < 0) return emptyList()
    val after = when (order) {
        QueueOrder.Older -> posts.drop(index + 1)
        QueueOrder.Newer -> posts.take(index).asReversed()
    }
    // Zprávy alba jsou od nejstarší, takže i album hraje popořadě.
    return videoQueue(chatId, after.flatMap { it.messages })
}

/**
 * Feed během pořadu: [onPlaying] dostane příspěvek právě hrajícího videa (fokus a otevřený detail
 * na něj přejdou, ať po zavření přehrávače stojí na tom, co se dívalo naposled) a feed se dočítá
 * tím směrem, kudy pořad jede. Blíží-li se video kraji načteného feedu, dočte se stránka —
 * a znovu, dokud před ním nejsou aspoň dvě videa (kanál, kde je video jen občas), nejvýš pár
 * stránek na video (kanál bez dalšího videa se nesmí dočíst celý).
 *
 * Dočítá se ve scope obrazovky, ne efektu: efekt se s dalším videem ruší a zrušené čtení
 * uprostřed by v `ConversationState` nechalo viset příznak, že se čte.
 */
@Composable
fun FollowChannelShow(
    chatId: Long,
    state: ConversationState,
    posts: List<ChannelPost>,
    playing: VideoRequest?,
    onPlaying: (ChannelPost) -> Unit,
) {
    val scope = rememberCoroutineScope()
    // Kolik stránek se už pro které video dočetlo (zpráva → počet).
    var pagesForVideo by remember { mutableStateOf(0L to 0) }
    val playingId = playing?.messageId
    // Video puštěné odjinud než z feedu (Rozkoukaná, hledání) směr nemá: jako dřív dolů po feedu.
    val order = playing?.order ?: QueueOrder.Older
    LaunchedEffect(playingId, order, posts) {
        val id = playingId ?: return@LaunchedEffect
        val index = posts.indexOfFirst { post -> post.messages.any { it.id == id } }
        if (index < 0) return@LaunchedEffect
        onPlaying(posts[index])
        // Nahoře je feed u konce, jakmile se dočetl nejnovější příspěvek; dole to pozná `loadOlder` sám.
        if (order == QueueOrder.Newer && !state.hasNewer) return@LaunchedEffect
        val nearEdge = when (order) {
            QueueOrder.Older -> index >= posts.size - LOAD_AHEAD_POSTS
            QueueOrder.Newer -> index < LOAD_AHEAD_POSTS
        }
        val ahead = showVideos(chatId, posts, index, order).size
        val pages = if (pagesForVideo.first == id) pagesForVideo.second else 0
        if ((nearEdge || ahead < MIN_VIDEOS_AHEAD) && pages < MAX_PAGES_PER_VIDEO) {
            pagesForVideo = id to pages + 1
            scope.launch { if (order == QueueOrder.Newer) state.loadNewer() else state.loadOlder() }
        }
    }
}

/** Kolik příspěvků před krajem načteného feedu se během pořadu dočítá (jako při procházení feedu). */
private const val LOAD_AHEAD_POSTS = 6

/** Kolik videí má pořad mít načtených před sebou, než se přestane dočítat. */
private const val MIN_VIDEOS_AHEAD = 2

/** Nejvýš tolik stránek feedu se dočte kvůli jednomu hrajícímu videu. */
private const val MAX_PAGES_PER_VIDEO = 4
