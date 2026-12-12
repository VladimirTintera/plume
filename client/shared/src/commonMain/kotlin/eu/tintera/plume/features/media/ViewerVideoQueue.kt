package eu.tintera.plume.features.media

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.ui.model.adjacentVideoIndex
import eu.tintera.plume.ui.model.showsUncovered
import eu.tintera.plume.ui.model.videoTitle
import eu.tintera.plume.video.UpNextCountdown
import eu.tintera.plume.video.VideoQueue

/**
 * Fronta videí prohlížeče — `VideoQueue` z `:client:video`, tatáž jako na televizi (Další,
 * Předchozí do 3 s, historie, odpočet dalšího videa). Položkou je id zprávy; prohlížeč jí dodá
 * své stránky jako zdroj:
 *
 * - **další / předchozí** je nejbližší stránka s videem tím směrem (fotky mezi nimi se
 *   přeskočí, [adjacentVideoIndex]). Cíl se hledá při každém dotazu v AKTUÁLNÍM seznamu
 *   ([items]): prohlížeč mezitím mohl dotáhnout starší stránky a indexy by se posunuly;
 * - **pustit** položku je posun pageru ([jump]); nová stránka na celé obrazovce se pustí sama;
 * - **odpočet** vede jen na video, které nic nezakrývá (spoiler a citlivé až po odkrytí,
 *   [revealed] jsou odkryté zprávy). Ručně (Další) se jde i na zakryté — stránka ho zakryje;
 * - **přelistování tahem** je pro frontu spuštění zvenčí (`follow`): historie se zahodí.
 */
@Composable
internal fun rememberViewerVideoQueue(
    pagerState: PagerState,
    items: List<ViewerItem>,
    revealed: Set<Long>,
    jump: (Int) -> Unit,
): VideoQueue<Long> {
    val scope = rememberCoroutineScope()
    val latestItems by rememberUpdatedState(items)
    val latestRevealed by rememberUpdatedState(revealed)
    val latestJump by rememberUpdatedState(jump)
    val queue = remember(pagerState) {
        fun adjacent(messageId: Long, step: Int): Long? {
            val list = latestItems
            val from = list.indexOfFirst { it.messageId == messageId }
            if (from < 0) return null
            return adjacentVideoIndex(list, from, step) { it.media is MessageMedia.Video }?.let { list[it].messageId }
        }
        VideoQueue<Long>(
            scope = scope,
            nextOf = { adjacent(it, 1) },
            show = { messageId ->
                val index = latestItems.indexOfFirst { it.messageId == messageId }
                if (index >= 0) latestJump(index)
            },
            previousOf = { adjacent(it, -1) },
            playsAlone = { messageId ->
                val item = latestItems.firstOrNull { it.messageId == messageId }
                item != null && (item.media.showsUncovered || messageId in latestRevealed)
            },
        )
    }
    LaunchedEffect(queue) {
        snapshotFlow { latestItems.getOrNull(pagerState.settledPage) }.collect { item ->
            if (item?.media is MessageMedia.Video) queue.follow(item.messageId)
        }
    }
    DisposableEffect(queue) { onDispose { queue.close() } }
    return queue
}

/**
 * Fronta prohlížeče z pohledu stránky [messageId]: tlačítka Předchozí a Další, klávesy a odpočet
 * po dohrání. `null`, když v načtených stránkách jiné video není — tlačítka by jen překážela.
 */
internal fun VideoQueue<Long>.skipFor(items: List<ViewerItem>, messageId: Long): VideoSkip? {
    val page = items.indexOfFirst { it.messageId == messageId }
    if (page < 0) return null
    val isVideo = { item: ViewerItem -> item.media is MessageMedia.Video }
    val hasPrevious = adjacentVideoIndex(items, page, -1, isVideo) != null
    val hasNext = adjacentVideoIndex(items, page, 1, isVideo) != null
    return VideoSkip(this, hasNext, items).takeIf { hasPrevious || hasNext }
}

/**
 * Předchozí a Další video u tlačítka Přehrát/Pozastavit. Drží je prohlížeč, ne stránka
 * ([rememberViewerVideoQueue]): ví, která videa v chatu jsou kolem, a skok je posun pageru.
 */
@Stable
internal data class VideoSkip(
    private val queue: VideoQueue<Long>,
    val hasNext: Boolean,
    private val items: List<ViewerItem>,
) {
    /** Odpočet do dalšího videa po dohrání; jeden pro celé sledování. */
    val upNext: UpNextCountdown<Long> get() = queue.upNext

    /**
     * Název videa ze zprávy [messageId] pro odpočet („Další video za 5 s" a pod tím co):
     * `videoTitle` jako na televizi; `null` = video bez popisku i smysluplného jména souboru.
     */
    fun titleOf(messageId: Long): String? =
        items.firstOrNull { it.messageId == messageId }?.let { videoTitle(it.caption, it.fileName) }

    /** Další video (cíl běžícího odpočtu, jinak sousední). */
    fun next() {
        queue.next()
    }

    /**
     * Předchozí: v prvních třech vteřinách přehrávání předchozí video (z historie, jinak to před
     * ním v chatu), potom hrající od začátku ([onRestart]) — jako televize a hudba. Totéž pro
     * tlačítko i klávesu, ať se nerozejdou.
     */
    fun previous(positionMs: Long, onRestart: () -> Unit) = queue.previous(positionMs, onRestart)

    /** Hrající dohrálo: odpočet do dalšího videa, které nic nezakrývá. */
    fun onEnded() = queue.onEnded()

    /** Odpočet běží: pustí další hned. */
    fun playUpNext() {
        queue.playUpNext()
    }
}

/**
 * Po dohrání ([allowed]: video dohrálo na vybrané stránce na celé obrazovce, ne v okénku a ne
 * se zamčeným ovládáním, kde by odpočet nebyl vidět) pustí odpočet fronty, jinak ho zruší;
 * vrátí ho stránce ke kreslení. Klíčem je jen „je fronta a smí se": nová instance [skip]
 * z rekompozice odpočet nerestartuje.
 */
@Composable
internal fun rememberUpNextOnEnd(skip: VideoSkip?, allowed: Boolean): UpNextCountdown<Long>? {
    val current by rememberUpdatedState(skip)
    LaunchedEffect(skip != null, allowed) {
        val queue = current ?: return@LaunchedEffect
        if (allowed) queue.onEnded() else queue.upNext.cancel()
    }
    return skip?.upNext
}
