package eu.tintera.plume.tv

import eu.tintera.plume.ui.model.MediaCover
import androidx.compose.foundation.Image
import eu.tintera.plume.ui.components.chatTitle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.video.VideoPosition
import eu.tintera.plume.video.ContinueWatching
import eu.tintera.plume.video.WatchingItem
import eu.tintera.plume.video.WATCHING_TITLE_MAX_LINES
import eu.tintera.plume.video.progressText
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.continue_watching_remove
import eu.tintera.plume.resources.play_arrow_24dp
import eu.tintera.plume.resources.media_show_in_chat
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import eu.tintera.plume.video.positionKey
import eu.tintera.plume.ui.components.WatchedBar as SharedWatchedBar
import eu.tintera.plume.ui.components.WatchedBarHeightTv

/**
 * Rozkoukaná videa účtu, nejnověji sledovaná první: pozice ze zprávy tohoto účtu (i z telefonu,
 * synchronizace `CloudSyncEngine`). Které to jsou, rozhoduje společné [ContinueWatching] z `:client:video`
 * (účet, zamčené chaty) — totéž, co na telefonu.
 */
@Composable
fun rememberWatchingPositions(): List<VideoPosition> {
    val watching = koinInject<ContinueWatching>()
    val positions by watching.positions.collectAsState(emptyList())
    return positions
}

/** Video k přehrání z karty rozkoukaného videa. */
private val WatchingItem.request: VideoRequest get() = VideoRequest(chatId, messageId, video, caption)

/**
 * Záložka Rozkoukaná videa: mřížka karet po třech (Google: karty pro vizuální katalog, šířka
 * pro tři vedle sebe 268 dp). OK pustí video z pamatované pozice, podržení OK nabídne zobrazit
 * video v chatu (skok na jeho zprávu) nebo ho ze seznamu odebrat. Seznam i dohledání zpráv jsou
 * společné s telefonem ([ContinueWatching.items]); smazaná zpráva (nebo bez videa) se tiše
 * nevykreslí.
 *
 * [playerOpen]: po zavření přehrávače si mřížka vezme fokus zpátky na kartu, ze které hrálo.
 */
@Composable
fun ContinueWatchingPane(
    playerOpen: Boolean,
    takeFocus: Boolean,
    onPlay: (VideoRequest) -> Unit,
    onShowInChat: (chatId: Long, messageId: Long) -> Unit,
) {
    val watching = koinInject<ContinueWatching>()
    val items by remember(watching) { watching.items() }.collectAsState(emptyList())
    var lastPlayed by remember { mutableStateOf<String?>(null) }
    var menuFor by remember { mutableStateOf<WatchingItem?>(null) }
    val focus = remember { FocusRequester() }
    val focusedKey = lastPlayed?.takeIf { key -> items.any { it.position.key == key } } ?: items.firstOrNull()?.position?.key
    LaunchedEffect(focusedKey, playerOpen, takeFocus, menuFor) {
        if (focusedKey != null && !playerOpen && takeFocus && menuFor == null) runCatching { focus.requestFocus() }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(start = SAFE_HORIZONTAL, end = SAFE_HORIZONTAL, top = 16.dp, bottom = SAFE_VERTICAL + audioDockInset()),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(items, key = { it.position.key }) { item ->
            WatchingCard(
                item = item,
                title = chatTitle(item.chatId, item.chatTitle),
                onClick = {
                    lastPlayed = item.position.key
                    onPlay(item.request)
                },
                onLongClick = { menuFor = item },
                modifier = if (item.position.key == focusedKey) Modifier.focusRequester(focus) else Modifier,
            )
        }
    }
    menuFor?.let { item ->
        Dialog(onDismissRequest = { menuFor = null }, properties = WideDialog) {
            DialogPanel {
                Text(
                    chatTitle(item.chatId, item.chatTitle),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(20.dp))
                val open = remember { FocusRequester() }
                LaunchedEffect(Unit) { runCatching { open.requestFocus() } }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = {
                            menuFor = null
                            onShowInChat(item.chatId, item.messageId)
                        },
                        modifier = Modifier.focusRequester(open),
                    ) { Text(stringResource(Res.string.media_show_in_chat)) }
                    Button(onClick = {
                        menuFor = null
                        watching.remove(item.key)
                    }) { Text(stringResource(Res.string.continue_watching_remove)) }
                }
            }
        }
    }
}

@Composable
private fun WatchingCard(item: WatchingItem, title: String, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier) {
    // Popisek pod kartou zarovnaný vlevo (`StandardCardContainer` ho staví na střed).
    Column(Modifier.fillMaxWidth()) {
        Card(onClick = onClick, onLongClick = onLongClick, modifier = modifier.fillMaxWidth()) {
            // Rozkoukané video se spoilerem zůstane zakryté (odkrytí platí do konce běhu aplikace);
            // OK ho pustí — výběr rozkoukaného videa je vědomá volba.
            val cover = mediaCover(item.messageId, item.video)
            VideoThumbnail(item.video, cover, Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                WatchedBar(item.position, Modifier.align(Alignment.BottomCenter))
            }
        }
        // Kanál, o čem video je (popisek, bez něj jméno souboru) a kdo a kde se skončilo — totéž
        // co řádek na telefonu ([WatchingItem.title], [WatchingItem.details]); holý náhled
        // s kanálem kontext ztrácel.
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp),
        )
        if (item.title.isNotEmpty()) {
            Text(
                item.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = WATCHING_TITLE_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            item.details.map { it.resolve() }.joinToString(" · "),
            style = MaterialTheme.typography.labelMedium.tabular(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Náhled videa (první snímek) s tlačítkem přehrát; [overlay] kreslí proužek a odznaky. */
@Composable
private fun VideoThumbnail(video: MessageMedia.Video, cover: MediaCover?, modifier: Modifier, overlay: @Composable BoxScope.() -> Unit) {
    val targetPx = with(LocalDensity.current) { CARD_WIDTH.roundToPx() }
    val image = rememberImage(video.thumbnailFileId.takeIf { cover == null }, targetPx)
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (cover != null) {
            MediaCoverBox(cover, video.minithumbnail, isVideo = true, modifier = Modifier.fillMaxSize(), hint = false)
        } else {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                Icon(painterResource(Res.drawable.play_arrow_24dp), contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
            }
        }
        overlay()
    }
}

/**
 * Pamatovaná pozice videa [video] (i z telefonu), nebo `null`. Klíč je soubor na serveru, takže
 * sedí i na přeposlané video v jiném chatu.
 */
@Composable
fun rememberWatched(video: MessageMedia.Video): VideoPosition? {
    val key = video.positionKey ?: return null
    val all by koinInject<TvVideoPositions>().all.collectAsState()
    return all.firstOrNull { it.key == key }
}

/** Proužek zhlédnutého přes spodek náhledu: sdílený [SharedWatchedBar] v síle pro televizi. */
@Composable
fun WatchedBar(position: VideoPosition, modifier: Modifier = Modifier) {
    SharedWatchedBar(position.fraction, modifier, height = WatchedBarHeightTv)
}

/** „0:42 / 1:02:08" — kde se skončilo a celá délka ([progressText], totéž co rozkoukaná videa). */
@Composable
fun VideoPosition.progressLabel(): String = progressText().resolve()

/** Šířka karty pro tři vedle sebe (mřížka 12 sloupců, docs/poznatky/android-tv.md). */
private val CARD_WIDTH = 268.dp
