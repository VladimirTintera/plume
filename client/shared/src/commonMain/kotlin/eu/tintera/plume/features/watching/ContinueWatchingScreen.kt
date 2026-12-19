package eu.tintera.plume.features.watching

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.accounts.AccountTopAppBar
import eu.tintera.plume.core.adaptive.ContentWidth
import eu.tintera.plume.core.ui.BackButton
import eu.tintera.plume.core.ui.ExpressiveMenu
import eu.tintera.plume.core.ui.IntroEmptyState
import eu.tintera.plume.core.ui.MenuAction
import eu.tintera.plume.core.ui.OverflowMenuButton
import eu.tintera.plume.core.ui.RemoteImage
import eu.tintera.plume.core.ui.contextClickable
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.features.conversation.items.SpoilerOverlay
import eu.tintera.plume.features.conversation.items.rememberSpoilerBlurStyle
import eu.tintera.plume.features.conversation.items.spoilerBlur
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.chat_24dp
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.continue_watching_empty
import eu.tintera.plume.resources.continue_watching_empty_title
import eu.tintera.plume.resources.continue_watching_remove
import eu.tintera.plume.resources.continue_watching_removed
import eu.tintera.plume.resources.continue_watching_title
import eu.tintera.plume.resources.continue_watching_undo
import eu.tintera.plume.resources.media_show_in_chat
import eu.tintera.plume.resources.play_arrow_24dp
import eu.tintera.plume.resources.resume_24dp
import eu.tintera.plume.resources.saved_messages
import eu.tintera.plume.ui.components.WatchedBar
import eu.tintera.plume.ui.model.hasSpoilerCover
import eu.tintera.plume.video.WATCHING_TITLE_MAX_LINES
import eu.tintera.plume.video.WatchingItem
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Rozkoukaná videa (menu účtu): videa ze zpráv, která uživatel nedokoukal, nejnověji sledovaná
 * první, jako mřížka karet přes celou plochu ([WatchingGridBody]). Ťuknutí otevře video v prohlížeči — ten sám pokračuje z pamatované pozice („Pokračuje
 * od 12:34 · Od začátku"). Odebrání jen zapomene pozici (zmizí i proužek v bublině), zpráva
 * ani soubor se nemažou; s „Vrátit".
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ContinueWatchingScreen(
    viewModel: ContinueWatchingViewModel,
    onBack: () -> Unit,
    onOpenVideo: (chatId: Long, messageId: Long) -> Unit,
    onShowInChat: (chatId: Long, messageId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    // Snackbar s „Vrátit" běží mimo efekt: spotřebování události mění stav a efekt by ho zrušil.
    val snackbarScope = rememberCoroutineScope()
    val removal = state.removal
    LaunchedEffect(removal) {
        if (removal == null) return@LaunchedEffect
        viewModel.consumeRemoval()
        snackbarScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = getString(Res.string.continue_watching_removed),
                actionLabel = getString(Res.string.continue_watching_undo),
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undo(removal)
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AccountTopAppBar(
                title = { Text(stringResource(Res.string.continue_watching_title)) },
                navigationIcon = {
                    BackButton(onBack)
                },
                fullWindow = true,
            )
        },
    ) { padding ->
        WatchingGridBody(padding, state.items) { items ->
            items(items, key = { it.key }) { item ->
                WatchingCard(
                    item = item,
                    onOpen = { onOpenVideo(item.chatId, item.messageId) },
                    onShowInChat = { onShowInChat(item.chatId, item.messageId) },
                    onRemove = { viewModel.remove(item) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

/**
 * Obsah pod lištou: do načtení ([items] `null`) čekání, prázdný seznam jako [IntroEmptyState],
 * jinak mřížka karet. Sloupců je tolik, kolik se jich vejde ([CARD_MIN_WIDTH]): na telefonu
 * jeden s velkým náhledem, na rozloženém Foldu dva až tři, na desktopu víc — jako mřížka karet
 * na televizi. Obrazovka je přes celou plochu, ne seznamový panel: vedle by nebylo co ukázat
 * (video se pouští v prohlížeči přes celou plochu), zbyla by tam cizí konverzace nebo „vyber chat".
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WatchingGridBody(
    padding: PaddingValues,
    items: List<WatchingItem>?,
    content: LazyGridScope.(List<WatchingItem>) -> Unit,
) {
    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
        val width = Modifier.widthIn(max = ContentWidth.Reading)
        when {
            items == null -> Box(width.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
            items.isEmpty() -> IntroEmptyState(
                icon = Res.drawable.resume_24dp,
                title = stringResource(Res.string.continue_watching_empty_title),
                text = stringResource(Res.string.continue_watching_empty),
                modifier = width.padding(top = 48.dp),
            )
            else -> LazyVerticalGrid(
                state = rememberTopStickyGridState(items.first().key),
                columns = GridCells.Adaptive(CARD_MIN_WIDTH),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxSize(),
            ) { content(items) }
        }
    }
}

/**
 * Stav mřížky, která na začátku seznamu ZŮSTANE na začátku, i když nahoru přibude karta.
 *
 * Mřížka je klíčovaná a drží pozici podle klíče první viditelné karty. Nejnověji sledované video
 * jde nahoru, takže se vložilo NAD horní okraj: po návratu z prohlížeče s dalším videem
 * (automaticky puštěným po dohrání) seznam vypadal, jako by v něm nové video nebylo, a ukázalo
 * se až po restartu, kdy mřížka začala nahoře. Pravidlo seznamu je správné, jde jen o pozici.
 *
 * Když se změní první karta ([firstKey]) a mřížka byla úplně nahoře, požádá se o začátek.
 * `requestScrollToItem` platí pro nejbližší přeměření, tedy pro tentýž layout, ve kterém se nová
 * karta objeví — proto se volá v kompozici, ne v efektu (o snímek později by mřížka poskočila).
 * Odscrollovaná mřížka se nehne: kdo čte níž, nemá mu seznam ujet. Totéž platí pro „Vrátit"
 * po odebrání horní karty.
 *
 * Proč ne neviditelná kotva jako první položka: s `spacedBy` by za ní zbyla mezera a musela by
 * mít `span` přes celý řádek; tohle je API, které Compose na vkládání nad viditelnou část má.
 */
@Composable
private fun rememberTopStickyGridState(firstKey: String): LazyGridState {
    val state = rememberLazyGridState()
    val atTop by remember(state) {
        derivedStateOf { state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0 }
    }
    val shown = remember { TopKey(firstKey) }
    if (firstKey != shown.key) {
        if (atTop) state.requestScrollToItem(0)
        shown.key = firstKey
    }
    return state
}

/** Klíč první karty z minulé kompozice; obyčejné pole, změna nemá spouštět rekompozici. */
private class TopKey(var key: String)

/**
 * Karta rozkoukaného videa: náhled 16 : 9 s proužkem zhlédnutého, pod ním chat, o čem video je
 * a „Vy · 0:42 / 1:02:08" ([WatchingItem.title], [WatchingItem.details] — totéž co karta na
 * televizi). Ťuknutí pustí video, ⋮ i podržení nabídnou Zobrazit v chatu a Odebrat.
 */
@Composable
private fun WatchingCard(
    item: WatchingItem,
    onOpen: () -> Unit,
    onShowInChat: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    val showInChat = stringResource(Res.string.media_show_in_chat)
    val remove = stringResource(Res.string.continue_watching_remove)
    // Táž nabídka pod ⋮ (zavírá se sama) i podržením karty (zavírá ji [close]).
    val actions = { close: () -> Unit ->
        listOf(
            listOf(
                MenuAction(showInChat, Res.drawable.chat_24dp) { close(); onShowInChat() },
                MenuAction(remove, Res.drawable.close_24dp) { close(); onRemove() },
            ),
        )
    }
    Box(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(ShapeDefaults.Large)
                .contextClickable(onClick = onOpen, onLongClick = { menu = true }),
        ) {
            WatchingThumbnail(item, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(ShapeDefaults.Large))
            Row(Modifier.padding(start = 4.dp, top = 10.dp, bottom = 4.dp)) {
                WatchingCardText(item, Modifier.weight(1f).padding(top = 2.dp))
                OverflowMenuButton(groups = actions {})
            }
        }
        ExpressiveMenu(expanded = menu, onDismiss = { menu = false }, groups = actions { menu = false })
    }
}

@Composable
private fun WatchingCardText(item: WatchingItem, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            if (item.isSavedMessages) stringResource(Res.string.saved_messages) else item.chatTitle,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // O čem video je (popisek, bez něj jméno souboru): bez toho zbyde jen kanál a náhled.
        if (item.title.isNotEmpty()) {
            Text(
                item.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = WATCHING_TITLE_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            item.details.map { it.resolve() }.joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Náhled videa s tlačítkem přehrát a proužkem zhlédnutého dole ([WatchedBar], totéž co bublina
 * v konverzaci a karta na televizi). Video se spoilerem nebo citlivé zůstane zakryté (rozostření
 * a štítek jako v bublině); ťuknutí ho pustí — výběr rozkoukaného videa je vědomá volba.
 */
@Composable
private fun WatchingThumbnail(item: WatchingItem, modifier: Modifier = Modifier) {
    val video = item.video
    val hidden = video.hasSpoilerCover
    val spoilerStyle = rememberSpoilerBlurStyle()
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        val thumbnail = video.thumbnailFileId
        if (thumbnail != null) {
            RemoteImage(
                fileId = thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                placeholder = video.minithumbnail,
                modifier = Modifier.fillMaxSize().spoilerBlur(hidden, revealed = false, spoilerStyle),
            )
        }
        if (hidden) {
            SpoilerOverlay(visible = true, sensitive = video.isSensitive)
        } else {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(PLAY_BADGE_SIZE)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(Res.drawable.play_arrow_24dp), contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
            }
        }
        WatchedBar(item.position.fraction, Modifier.align(Alignment.BottomCenter))
    }
}

/** Nejužší karta: na telefonu (do ~600 dp) vyjde jeden sloupec, na rozloženém Foldu dva. */
private val CARD_MIN_WIDTH = 280.dp
private val PLAY_BADGE_SIZE = 48.dp
