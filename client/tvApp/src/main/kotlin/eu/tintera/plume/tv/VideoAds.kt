package eu.tintera.plume.tv

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.core.telegram.VideoAd
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.common_close
import eu.tintera.plume.resources.sponsored_bar_ad
import eu.tintera.plume.resources.sponsored_info
import eu.tintera.plume.resources.tv_video_ad_scan
import eu.tintera.plume.ui.components.QrCard
import eu.tintera.plume.ui.model.sponsorInfoText
import eu.tintera.plume.video.ShownVideoAd
import eu.tintera.plume.video.VideoAction
import eu.tintera.plume.video.VideoSession
import eu.tintera.plume.video.VideoState
import org.jetbrains.compose.resources.stringResource

/** Dialog k reklamě nad videem, otevřený z řady akcí. */
sealed interface TvAdDialog {
    /** Odkaz inzerenta jako QR kód: televize odkazy otevírat neumí, telefon je přečte. */
    data class Link(val ad: VideoAd, val url: String) : TvAdDialog

    /** Kdo reklamu platí ([sponsorInfoText]). */
    data class Info(val text: String) : TvAdDialog
}

/**
 * Akce s reklamou v řadě akcí přehrávače (šipka dolů): otevřít, zavřít (až po minimu) a informace
 * o sponzorovi (jen když jsou). Stejné volby jako nabídka reklamy na telefonu, kromě nahlášení:
 * průvodce nahlášením televize zatím nemá.
 */
data class TvAdActions(val onOpen: () -> Unit, val onClose: (() -> Unit)?, val onInfo: (() -> Unit)?)

/**
 * Reklamy nad videem ([VideoFeature.Ads][eu.tintera.plume.video.VideoFeature.Ads]): kdy se
 * ukáže která, co se hlásí serveru a kdy čas stojí, je společné s telefonem
 * (`VideoAdRotation` v `:client:video`, drží ho [TvVideoPlayback.ads] pro celé sledování).
 * Tady se jen hlásí, co hraje, a kreslí dialogy.
 *
 * - **Čas běží jen při přehrávání přes celou obrazovku**: ve zmenšeném okně, při pauze a během
 *   odpočtu dalšího videa reklama stojí.
 * - **Drží se, dokud je otevřená řada akcí nebo dialog k ní** — jinak by po `maxDisplayDuration`
 *   zmizela i s tlačítkem, na které uživatel právě míří.
 */
@Composable
fun TvVideoAds(playback: TvVideoPlayback, session: VideoSession, state: VideoState, ui: PlayerUiState, upNextShown: Boolean) {
    val ads = playback.ads ?: return
    val messageId = playback.current?.messageId
    val playing = state.playing && !playback.minimized && !upNextShown
    LaunchedEffect(ads, messageId, playing) { ads.setPlaying(messageId?.takeIf { playing }) }
    val held = ui.actionsOpen || ui.adDialog != null
    LaunchedEffect(ads, held) { ads.setHeld(held) }
    val close = {
        ui.adDialog = null
        ui.actionsOpen = false
        session.dispatch(VideoAction.ShowControls)
        runCatching { playback.focus.requestFocus() }
        Unit
    }
    when (val dialog = ui.adDialog) {
        is TvAdDialog.Link -> VideoAdLinkDialog(dialog.ad, dialog.url, onDismiss = close)
        is TvAdDialog.Info -> SponsorInfoDialog(dialog.text, onDismiss = close)
        null -> Unit
    }
}

/** Akce s reklamou do řady akcí; `null` = žádná reklama se neukazuje. */
@Composable
fun rememberAdActions(playback: TvVideoPlayback, ui: PlayerUiState): TvAdActions? {
    val ads = playback.ads ?: return null
    val shown by ads.shown.collectAsState()
    val current = shown ?: return null
    val info = sponsorInfoText(current.ad.sponsorInfo, current.ad.additionalInfo)
    return remember(current, info) {
        TvAdActions(
            onOpen = { ads.open()?.let { url -> ui.adDialog = TvAdDialog.Link(current.ad, url) } },
            onClose = if (current.canClose) {
                {
                    ads.close()
                    ui.actionsOpen = false
                    runCatching { playback.focus.requestFocus() }
                }
            } else {
                null
            },
            onInfo = if (info.isBlank()) null else { { ui.adDialog = TvAdDialog.Info(info) } },
        )
    }
}

/**
 * Karta reklamy vpravo nahoře, pod úrovní hlavičky: štítek Reklama, fotka inzerenta (když se
 * má ukázat), název a celý text — zhlédnutí se hlásí, jakmile se karta ukáže, a specifikace ho
 * chce až s celým textem na obrazovce. Ovládá se z řady akcí (šipka dolů), ne fokusem na kartě:
 * přehrávač má jediný cíl fokusu a karta by mu ho brala.
 */
@Composable
fun BoxScope.TvVideoAdCard(playback: TvVideoPlayback) {
    val ads = playback.ads ?: return
    val shown by ads.shown.collectAsState()
    // Poslední reklama i během mizení (stav už žádnou nemá).
    val last = remember(ads) { arrayOfNulls<ShownVideoAd>(1) }
    shown?.let { last[0] = it }
    AnimatedVisibility(
        visible = shown != null,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(300)),
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(end = SAFE_HORIZONTAL, top = SAFE_VERTICAL + PLAYER_HEADER_HEIGHT + 16.dp),
    ) {
        last[0]?.let { VideoAdCardContent(it.ad) }
    }
}

@Composable
private fun VideoAdCardContent(ad: VideoAd) {
    Row(
        Modifier
            .width(AD_CARD_WIDTH)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.75f))
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ad.photo?.let { photo ->
            val px = with(LocalDensity.current) { AD_PHOTO_SIZE.roundToPx() }
            rememberImage(photo.thumbnailFileId ?: photo.fileId, px)?.let { image ->
                Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(AD_PHOTO_SIZE).clip(RoundedCornerShape(8.dp)))
            }
        }
        Column {
            Text(stringResource(Res.string.sponsored_bar_ad), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
            if (ad.title.isNotBlank()) Text(ad.title, style = MaterialTheme.typography.titleSmall, color = Color.White)
            if (ad.text.isNotBlank()) Text(ad.text, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.9f))
        }
    }
}

/** Odkaz inzerenta: QR kód k naskenování telefonem, vedle název reklamy a adresa. */
@Composable
private fun VideoAdLinkDialog(ad: VideoAd, url: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = WideDialog) {
        DialogPanel {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                QrCard(
                    content = url,
                    contentDescription = null,
                    shape = RoundedCornerShape(12.dp),
                    quietZone = 12.dp,
                    modifier = Modifier.size(AD_QR_SIZE),
                )
                Column(Modifier.weight(1f)) {
                    if (ad.title.isNotBlank()) Text(ad.title, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(Res.string.tv_video_ad_scan), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(20.dp))
            CloseButton(onDismiss)
        }
    }
}

/** Informace o sponzorovi, jako dialog z nabídky reklamy na telefonu. */
@Composable
private fun SponsorInfoDialog(text: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = WideDialog) {
        DialogPanel {
            Text(stringResource(Res.string.sponsored_info), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(20.dp))
            CloseButton(onDismiss)
        }
    }
}

@Composable
private fun CloseButton(onClick: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Button(onClick = onClick, modifier = Modifier.focusRequester(focus)) { Text(stringResource(Res.string.common_close)) }
}

/** Šířka karty reklamy: vedle hlavičky vlevo, ať ji nepřekryje. */
private val AD_CARD_WIDTH = 360.dp

private val AD_PHOTO_SIZE = 48.dp

/** QR kód odkazu: menší než při přihlášení (320 dp), vedle něj je text, a z gauče se přečte. */
private val AD_QR_SIZE = 200.dp
