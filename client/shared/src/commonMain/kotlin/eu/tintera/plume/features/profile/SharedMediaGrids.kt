package eu.tintera.plume.features.profile

import eu.tintera.plume.ui.model.hasSpoilerCover
import eu.tintera.plume.core.ui.MediaTileBadge
import eu.tintera.plume.core.ui.LoadMoreAtEnd
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import kotlinx.coroutines.flow.first
import eu.tintera.plume.core.telegram.MediaPosition
import eu.tintera.plume.core.telegram.SharedMediaPositions
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import eu.tintera.plume.resources.gif_box_24dp
import eu.tintera.plume.resources.videocam_24dp
import eu.tintera.plume.resources.profile_shared_video_note
import eu.tintera.plume.resources.profile_shared_gif
import eu.tintera.plume.core.ui.groupRow
import androidx.compose.foundation.shape.CircleShape
import eu.tintera.plume.ui.model.formatDuration
import org.koin.compose.koinInject
import eu.tintera.plume.features.conversation.items.spoilerBlur
import eu.tintera.plume.features.conversation.items.rememberSpoilerBlurStyle
import eu.tintera.plume.core.telegram.RevealedSpoilers
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import eu.tintera.plume.resources.media_spoiler
import eu.tintera.plume.resources.media_sensitive
import eu.tintera.plume.resources.visibility_off_24dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.NO_ARTICLE_MEDIA
import eu.tintera.plume.core.ui.LocalArticleMediaFlight
import eu.tintera.plume.core.ui.GROUP_CORNER
import eu.tintera.plume.core.ui.INNER_CORNER
import eu.tintera.plume.core.ui.RemoteImage
import eu.tintera.plume.core.ui.photoKey
import eu.tintera.plume.core.ui.LocalSharedElementClip
import eu.tintera.plume.core.ui.LocalSharedMediaFlight
import eu.tintera.plume.core.ui.rememberSharedElementClip
import eu.tintera.plume.core.ui.sharedElementClipArea
import eu.tintera.plume.core.ui.sharedNavElement
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.image_24dp
import eu.tintera.plume.resources.play_arrow_24dp
import eu.tintera.plume.resources.profile_shared_media_video
import eu.tintera.plume.resources.profile_shared_photo
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Obsah záložek profilu.
 *
 * Každá záložka je **vlastní scrollovatelný seznam** s pevnou výškou stránky pageru — profil
 * kolem nich není `LazyColumn`, ale `verticalScroll` sloupec (viz `ChatProfileScreen`), takže
 * vnitřní seznam nikdy nedostane nekonečnou výšku.
 *
 * Další stránka se dotahuje, až se doroluje na konec ([onLoadMore]) — ne dopředu: sdíleného
 * obsahu bývají v dlouhém chatu tisíce položek.
 */

/** Dlaždic mřížky médií na šířku. Tři jsou kompromis mezi přehledem a velikostí náhledu. */
private const val MEDIA_COLUMNS = 3

/** Kolik dlaždic od začátku okna po skoku spustí dotažení novějších. */
private const val LOAD_NEWER_THRESHOLD = 6

@Composable
internal fun SharedMediaGrid(
    messages: List<ChatMessage>,
    loading: Boolean,
    contentPadding: PaddingValues,
    /** Otevřít dlaždici; [articleMedia] je pořadí média v článku, jinak `NO_ARTICLE_MEDIA`. */
    onOpen: (messageId: Long, articleMedia: Int) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
    /** Řídké pozice pro rychlé rolování; `null` = úchyt není (málo médií). */
    positions: SharedMediaPositions? = null,
    /** Skok úchytem na zprávu z řídkých pozic. */
    onJump: (MediaPosition) -> Unit = {},
    /** Zpráva, na kterou má mřížka po skoku dorolovat ([SharedMediaTab.scrollTo]). */
    scrollTo: Long? = null,
    onScrolledTo: () -> Unit = {},
    /** Novější zprávy nad oknem po skoku; mřížka je chce, když se doroluje k jeho začátku. */
    onLoadNewer: () -> Unit = {},
    /** Jde dotáhnout novější ([SharedMediaTab.canLoadNewer])? */
    canLoadNewer: Boolean = false,
) {
    val gridState = rememberLazyGridState()
    val tiles = sharedMediaTiles(messages)
    val currentTiles by rememberUpdatedState(tiles)
    // Po skoku dorolovat na zprávu, na kterou se skočilo — okno ji má uprostřed, ne nahoře.
    LaunchedEffect(scrollTo) {
        val target = scrollTo ?: return@LaunchedEffect
        val index = currentTiles.indexOfFirst { it.message.id == target }
        if (index >= 0) gridState.scrollToItem(index)
        onScrolledTo()
    }
    /*
     * V okně po skoku dotáhnout novější, když se k jeho začátku doroluje. Nahoře přidané dlaždice
     * pozici nerozhodí: mřížka drží první viditelnou podle klíče.
     *
     * Efekt se zakládá znovu s KAŽDOU novou stránkou a s koncem načítání ([canLoadNewer]) a hned
     * se zeptá, jestli je mřížka pořád u začátku. Dokud hlídal jen ZMĚNU „u začátku", zůstala po
     * rychlém rolování mřížka nahoře i po dotažení, změna nepřišla a další stránka se nenačetla —
     * zbytek tahu pak rozbalil hlavičku profilu nad oknem, které k nejnovější nesahalo.
     */
    val loadNewer by rememberUpdatedState(onLoadNewer)
    val currentCanLoadNewer by rememberUpdatedState(canLoadNewer)
    LaunchedEffect(gridState, canLoadNewer, tiles.firstOrNull()?.key) {
        if (!canLoadNewer) return@LaunchedEffect
        snapshotFlow { gridState.firstVisibleItemIndex < LOAD_NEWER_THRESHOLD }.first { it }
        loadNewer()
    }
    /*
     * Mřížka je zároveň hranicí, do které se ořezává fotka letící z prohlížeče zpátky (viz
     * [SharedElementClip]) — bez toho by se dlaždice u horního okraje na konci letu nakreslila
     * přes záložky a hlavičku profilu. A `LocalSharedMediaFlight` odlišuje klíč dlaždice od
     * klíče bubliny v konverzaci, aby se ty dvě nespárovaly navzájem (viz `photoKey`).
     */
    val clip = rememberSharedElementClip()
    CompositionLocalProvider(
        LocalSharedMediaFlight provides true,
        LocalSharedElementClip provides clip,
    ) {
        /*
         * Dokud okno po skoku k nejnovější nesahá, nechá si mřížka zbytek tahu i hodu nahoru —
         * jinak by u začátku okna (než novější dorazí) rozbalil hlavičku profilu a další tahy by
         * šly po ní, ne po mřížce. Ověřeno na emulátoru: bez toho se dotahování zastavilo
         * uprostřed historie s rozbalenou hlavičkou.
         */
        val holdUntilNewest = remember {
            object : NestedScrollConnection {
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                    if (available.y > 0f && currentCanLoadNewer) Offset(0f, available.y) else Offset.Zero

                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
                    if (available.y > 0f && currentCanLoadNewer) Velocity(0f, available.y) else Velocity.Zero
            }
        }
        Box(modifier.fillMaxSize().nestedScroll(holdUntilNewest)) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(MEDIA_COLUMNS),
            state = gridState,
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxSize().sharedElementClipArea(clip),
        ) {
            itemsIndexed(tiles, key = { _, tile -> tile.key }) { index, tile ->
                LoadMoreAtEnd(index, tiles.size, onLoadMore)
                // Článek nese víc médií pod jedním id zprávy; klíč letu je odliší (viz `photoKey`).
                CompositionLocalProvider(LocalArticleMediaFlight provides tile.articleIndex) {
                    MediaTile(
                        message = tile.message,
                        media = tile.media,
                        shape = mediaTileShape(index, tiles.size),
                        onOpen = { onOpen(tile.message.id, tile.articleIndex) },
                    )
                }
            }
            if (loading) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    TabLoading()
                }
            }
        }
        if (positions != null) {
            MediaFastScroller(
                positions = positions,
                gridState = gridState,
                firstVisibleMessageId = { currentTiles.getOrNull(gridState.firstVisibleItemIndex)?.message?.id },
                contentPadding = contentPadding,
                onJump = onJump,
            )
        }
        }
    }
}

/** Dlaždice mřížky Médií: zpráva, médium a u článku jeho pořadí. */
internal data class SharedMediaTile(val message: ChatMessage, val media: MessageMedia, val articleIndex: Int) {
    /** Klíč položky mřížky; u článku je pod jedním id zpráv víc dlaždic. */
    val key: String get() = "${message.id}-$articleIndex"
}

/**
 * Zprávy záložky Média jako dlaždice. Zpráva s fotkou nebo videem je jedna dlaždice; článek
 * (`MessageRichMessage`) tolik dlaždic, kolik nese fotek a videí — TDLib: „all of which must
 * be shown in the corresponding profile tab". GIF a ostatní média článku do Médií nepatří,
 * stejně jako samostatný GIF.
 */
internal fun sharedMediaTiles(messages: List<ChatMessage>): List<SharedMediaTile> = messages.flatMap { message ->
    val article = message.article?.media.orEmpty()
        .filter { it.media is MessageMedia.Photo || it.media is MessageMedia.Video }
    when {
        article.isNotEmpty() -> article.map { SharedMediaTile(message, it.media, it.index) }
        else -> listOfNotNull(message.media?.let { SharedMediaTile(message, it, NO_ARTICLE_MEDIA) })
    }
}

/**
 * Dlaždice mřížky: čtverec s náhledem, u videa symbol přehrání.
 *
 * **Skryté médium (spoiler, citlivý obsah) je rozostřené i tady**, dokud ho uživatel neodkryl
 * — dřív tu byl ostrý každý spoiler. Odkrývá se jako v konverzaci: první ťuknutí odkryje,
 * druhé otevře. Prohlížeč totiž médium, na které se ťuklo, odkrývá sám (z konverzace je to už
 * druhé ťuknutí), takže otevření rovnou by ho ukázalo bez varování. Štítek se do dlaždice
 * nevejde, skrytí nese přeškrtnuté oko.
 */
@Composable
private fun MediaTile(message: ChatMessage, media: MessageMedia, shape: Shape, onOpen: () -> Unit) {
    val photo = media as? MessageMedia.Photo
    val video = media as? MessageMedia.Video
    val fileId = photo?.fileId ?: video?.thumbnailFileId
    val thumbnailFileId = photo?.thumbnailFileId ?: video?.thumbnailFileId
    val hasSpoiler = photo.hasSpoilerCover || video.hasSpoilerCover
    val revealedSpoilers = koinInject<RevealedSpoilers>()
    val revealedIds by revealedSpoilers.revealed.collectAsState()
    val hidden = hasSpoiler && message.id !in revealedIds
    val spoilerStyle = rememberSpoilerBlurStyle()

    Box(
        Modifier
            .aspectRatio(1f)
            .clip(shape)
            // Prohlížeč z dlaždice vyroste a při zavření se do ní vrátí. Klíč je JINÝ než
            // u bubliny v konverzaci (`LocalSharedMediaFlight`): při otevření profilu a návratu
            // z něj jsou obě strany složené naráz a se společným klíčem se spárovaly mezi sebou.
            .sharedNavElement(photoKey(message.id), shape = shape, besidePanes = true)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClick = { if (hidden) revealedSpoilers.reveal(message.id) else onOpen() }),
    ) {
        if (fileId != null) {
            RemoteImage(
                fileId = fileId,
                thumbnailFileId = thumbnailFileId,
                placeholder = photo?.minithumbnail ?: video?.minithumbnail,
                contentDescription = stringResource(
                    if (video != null) Res.string.profile_shared_media_video else Res.string.profile_shared_photo,
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .spoilerBlur(hidden, revealed = false, spoilerStyle),
            )
        } else {
            // Video bez náhledu (server ho nedal) — prázdná plocha by vypadala jako chyba.
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(painterResource(Res.drawable.image_24dp), contentDescription = null)
            }
        }
        if (hidden) {
            Icon(
                painterResource(Res.drawable.visibility_off_24dp),
                contentDescription = stringResource(
                    if (photo?.isSensitive == true || video?.isSensitive == true) {
                        Res.string.media_sensitive
                    } else {
                        Res.string.media_spoiler
                    },
                ),
                tint = Color.White,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        if (video != null) {
            MediaTileBadge(Modifier.align(Alignment.BottomStart).padding(6.dp), icon = Res.drawable.play_arrow_24dp)
        }
    }
}

/**
 * GIFy a video kolečka: mřížka náhledů jako Média, u koleček kulatých s délkou. Prohlížeč
 * ani jedno neumí, takže ťuknutí zavře profil a skočí na zprávu v konverzaci ([onOpen]) —
 * tam se GIF i kolečko přehrají jako vždycky.
 */
@Composable
internal fun SharedClipsGrid(
    messages: List<ChatMessage>,
    loading: Boolean,
    contentPadding: PaddingValues,
    onOpen: (messageId: Long) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(MEDIA_COLUMNS),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        val clips = messages.filter { it.media is MessageMedia.Animation || it.media is MessageMedia.VideoNote }
        itemsIndexed(clips, key = { _, message -> message.id }) { index, message ->
            LoadMoreAtEnd(index, clips.size, onLoadMore)
            ClipTile(message, shape = mediaTileShape(index, clips.size), onOpen = { onOpen(message.id) })
        }
        if (loading) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                TabLoading()
            }
        }
    }
}

/**
 * Dlaždice GIFu nebo kolečka: statický náhled (pohyb by u desítek dlaždic naráz stál víc, než
 * dá), u GIFu štítek „GIF", u kolečka kruh a délka. **Skrytý GIF (spoiler) zůstává rozostřený**
 * jako v Médiích; tady se ale neodkrývá — otevře se v konverzaci, a ta ho odkryje sama.
 */
@Composable
private fun ClipTile(message: ChatMessage, shape: Shape, onOpen: () -> Unit) {
    val gif = message.media as? MessageMedia.Animation
    val note = message.media as? MessageMedia.VideoNote
    val thumbnail = gif?.thumbnailFileId ?: note?.thumbnailFileId
    val spoilerStyle = rememberSpoilerBlurStyle()
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.groupRow)
            .clickable(onClick = onOpen),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                // Kolečko je v konverzaci kruh; ve čtverci by vypadalo jako obyčejné video.
                .then(if (note != null) Modifier.padding(6.dp).clip(CircleShape) else Modifier)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            if (thumbnail != null) {
                RemoteImage(
                    fileId = thumbnail,
                    thumbnailFileId = thumbnail,
                    placeholder = gif?.minithumbnail ?: note?.minithumbnail,
                    contentDescription = stringResource(
                        if (note != null) Res.string.profile_shared_video_note else Res.string.profile_shared_gif,
                    ),
                    modifier = Modifier.fillMaxSize().spoilerBlur(gif.hasSpoilerCover, revealed = false, spoilerStyle),
                )
            } else {
                Icon(painterResource(if (note != null) Res.drawable.videocam_24dp else Res.drawable.gif_box_24dp), contentDescription = null)
            }
        }
        MediaTileBadge(
            Modifier.align(Alignment.BottomStart).padding(6.dp),
            text = if (note != null) formatDuration(note.durationSeconds) else stringResource(Res.string.profile_shared_gif),
        )
    }
}

/**
 * Tvar dlaždice mřížky: velké zaoblení jen v rozích celého bloku.
 *
 * Neúplný poslední řádek dělá v bloku schod; roh nad ním (poslední dlaždice předposledního
 * řádku) je taky vnější, takže se zaoblí.
 */
internal fun mediaTileShape(index: Int, count: Int, columns: Int = MEDIA_COLUMNS): Shape {
    val row = index / columns
    val column = index % columns
    val lastRow = (count - 1) / columns
    val incomplete = count % columns != 0
    fun corner(outer: Boolean) = if (outer) GROUP_CORNER else INNER_CORNER
    return RoundedCornerShape(
        topStart = corner(index == 0),
        topEnd = corner(index == minOf(columns, count) - 1),
        bottomStart = corner(row == lastRow && column == 0),
        bottomEnd = corner(
            index == count - 1 || (incomplete && row == lastRow - 1 && column == columns - 1),
        ),
    )
}
