package eu.tintera.plume.tv

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import eu.tintera.plume.core.telegram.ArticleMedia
import eu.tintera.plume.ui.model.articleSegments
import eu.tintera.plume.ui.model.ArticleSegment
import eu.tintera.plume.ui.model.hostOf
import eu.tintera.plume.ui.model.siteLabel
import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.core.telegram.InstantViewPage
import eu.tintera.plume.core.telegram.InstantViewRepository
import eu.tintera.plume.core.telegram.LinkPreview
import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.cloud_off_24dp
import eu.tintera.plume.resources.instant_view_failed
import eu.tintera.plume.resources.instant_view_mark
import eu.tintera.plume.resources.tv_instant_view_partial
import eu.tintera.plume.resources.tv_instant_view_read
import eu.tintera.plume.resources.tv_loading
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * Náhled odkazu pod textem zprávy: web, nadpis a popis v tónovaném bloku. U stránky s Instant
 * View i výzva „OK: číst v aplikaci" — OK na zprávě otevře čtečku ([InstantViewScreen]).
 * Obrázek náhledu se nekreslí: bublina by s ním na televizi byla vyšší než obrazovka a pro
 * rozhodnutí, jestli článek otevřít, stačí nadpis.
 */
@Composable
fun LinkPreviewCard(preview: LinkPreview, content: Color, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(content.copy(alpha = 0.08f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        // Název webu, a když ho server nepošle, doména (`siteLabel` z :client:ui-model).
        val site = preview.siteLabel()
        if (site != null) Text(site, style = MaterialTheme.typography.labelLarge, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        preview.title?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.titleSmall, color = content, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        preview.description?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = content.copy(alpha = 0.8f), maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (preview.instantView) {
            Spacer(Modifier.height(6.dp))
            Text(stringResource(Res.string.tv_instant_view_read), style = MaterialTheme.typography.labelMedium, color = accent)
        }
    }
}

/**
 * Čtečka článku (Instant View) přes celou obrazovku: nadpis, text s formátováním a fotky
 * v místě, kde v článku stojí. Šipky nahoru a dolů rolují, Zpět zavře. Sloupec má šířku na
 * čtení, ne celou televizi.
 *
 * Média se jen ukazují (fotka, náhled videa) — ovladačem by se mezi nimi v textu nedalo vybírat.
 * Článek, který server poslal jen zčásti, končí větou, že zbytek je na webu.
 */
@Composable
fun InstantViewScreen(url: String, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val repository = koinInject<InstantViewRepository>()
    // `null` = načítá se; Result s `null` = stránka Instant View nemá.
    val page by produceState<Result<InstantViewPage?>?>(null, url) { value = repository.page(url) }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        val loaded = page
        when {
            loaded == null -> LoadingScreen(stringResource(Res.string.tv_loading))
            loaded.getOrNull() == null -> MessageScreen(stringResource(Res.string.instant_view_failed), Res.drawable.cloud_off_24dp, error = true)
            else -> Article(loaded.getOrThrow()!!)
        }
    }
}

@Composable
private fun Article(page: InstantViewPage) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val stepPx = with(LocalDensity.current) { ARTICLE_SCROLL_STEP.toPx() }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = ARTICLE_WIDTH)
                .fillMaxSize()
                .focusRequester(focus)
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.nativeKeyEvent.keyCode) {
                        AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                            scope.launch { scroll.animateScrollBy(stepPx) }
                            true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_UP -> {
                            scope.launch { scroll.animateScrollBy(-stepPx) }
                            true
                        }
                        else -> false
                    }
                }
                .focusable()
                .verticalScroll(scroll)
                .padding(horizontal = SAFE_HORIZONTAL, vertical = SAFE_VERTICAL + 16.dp),
        ) {
            Text(
                listOfNotNull(hostOf(page.url), stringResource(Res.string.instant_view_mark)).joinToString(" · "),
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary,
            )
            page.title?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.headlineMedium)
            }
            Spacer(Modifier.height(20.dp))
            // Stránka psaná zprava doleva (arabsky, hebrejsky) se tak i sází, jako na telefonu.
            CompositionLocalProvider(LocalLayoutDirection provides if (page.isRtl) LayoutDirection.Rtl else LocalLayoutDirection.current) {
                Column { ArticleBody(page) }
            }
            if (page.isPartial) {
                Spacer(Modifier.height(20.dp))
                Text(stringResource(Res.string.tv_instant_view_partial), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
    }
}

/**
 * Text článku po úsecích (`articleSegments` z :client:ui-model, totéž rozdělení jako bublina
 * článku a čtečka na telefonu): text s formátováním, a kde v článku stojí médium, obrázek.
 * Média jedné koláže jsou jeden úsek a stojí vedle sebe po [COLLAGE_COLUMNS]. Dřív měla
 * televize vlastní kopii rozdělení: koláž kreslila jako fotky pod sebou a kotvu mimo text
 * neověřovala.
 */
@Composable
private fun ArticleBody(page: InstantViewPage) {
    val body = page.body
    val content = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val segments = remember(page) { articleSegments(body.text, body.entities, body.article?.media.orEmpty()) }
    for (segment in segments) {
        when (segment) {
            is ArticleSegment.Text -> ArticleText(segment.text, segment.entities, content, accent)
            is ArticleSegment.Media -> ArticleMediaBlock(segment.media)
        }
    }
}

@Composable
private fun ArticleText(text: String, entities: List<MessageEntity>, content: Color, accent: Color) {
    val rich = rememberRichText(text, entities, content, accent, spoilersRevealed = true)
    Text(rich, style = MaterialTheme.typography.bodyLarge, inlineContent = rememberCustomEmojiContent(rich))
    Spacer(Modifier.height(16.dp))
}

/** Samostatné médium přes šířku sloupce, koláž v řadách vedle sebe (nižší, ať se řada vejde). */
@Composable
private fun ArticleMediaBlock(items: List<ArticleMedia>) {
    if (items.size == 1) {
        ArticleMediaItem(items.single(), ARTICLE_MEDIA_HEIGHT, Modifier.fillMaxWidth())
    } else {
        items.chunked(COLLAGE_COLUMNS).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { ArticleMediaItem(it, COLLAGE_MEDIA_HEIGHT, Modifier.weight(1f)) }
                // Neúplná poslední řada: buňky stejně široké jako v plných řadách.
                repeat(COLLAGE_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ArticleMediaItem(item: ArticleMedia, height: Dp, modifier: Modifier) {
    val fileId = when (val media = item.media) {
        is MessageMedia.Photo -> media.fileId
        is MessageMedia.Video -> media.thumbnailFileId
        else -> null
    } ?: return
    val px = with(LocalDensity.current) { height.roundToPx() }
    Column(modifier) {
        rememberImage(fileId, px)?.let {
            Image(
                it,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().heightIn(max = height).clip(RoundedCornerShape(12.dp)),
            )
        }
        if (item.caption.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(item.caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Šířka sloupce na čtení (jako `ContentWidth.Reading` na telefonu). */
private val ARTICLE_WIDTH = 900.dp
private val ARTICLE_MEDIA_HEIGHT = 420.dp
private val COLLAGE_MEDIA_HEIGHT = 260.dp

/** Kolik médií koláže stojí v řadě vedle sebe. */
private const val COLLAGE_COLUMNS = 3
private val ARTICLE_SCROLL_STEP = 240.dp
