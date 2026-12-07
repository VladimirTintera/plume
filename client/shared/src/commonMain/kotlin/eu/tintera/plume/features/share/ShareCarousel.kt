package eu.tintera.plume.features.share

import eu.tintera.plume.resources.attachment_edit
import eu.tintera.plume.resources.edit_24dp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.BoxScope
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.features.media.MediaPageGestures
import eu.tintera.plume.features.media.MediaPagePlacement
import eu.tintera.plume.features.media.MediaSpoiler
import eu.tintera.plume.features.media.VideoFileSource
import eu.tintera.plume.features.media.VideoPage
import eu.tintera.plume.features.media.ZoomableMediaPage
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.tintera.plume.core.telegram.AttachmentMode
import eu.tintera.plume.core.telegram.OutgoingAttachment
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.core.ui.localImage
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.ui.MediaPageLayout
import eu.tintera.plume.ui.components.avatarShape
import eu.tintera.plume.features.conversation.AttachmentModeSheet
import eu.tintera.plume.features.conversation.getAttachmentModeIcon
import eu.tintera.plume.features.conversation.items.SpoilerOverlay
import eu.tintera.plume.features.conversation.items.rememberSpoilerBlurStyle
import eu.tintera.plume.features.conversation.items.spoilerBlur
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.attachment_mode_title
import eu.tintera.plume.resources.attachment_remove_photo
import eu.tintera.plume.resources.attachment_remove_video
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.common_close
import eu.tintera.plume.resources.share_to_collapse_gallery
import eu.tintera.plume.resources.keyboard_arrow_down_24dp
import eu.tintera.plume.resources.saved_messages
import eu.tintera.plume.resources.share_to_recipient
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Komu to jde: ✕, tvář a jméno chatu, u víc snímků i pozice v dávce. */
@Composable
internal fun Recipient(
    title: String,
    avatarFileId: Int?,
    chatId: Long,
    isSavedMessages: Boolean,
    kind: ChatKind,
    position: String?,
    onClose: () -> Unit,
    /** Rozbalená galerie: místo ✕ šipka dolů, která ji sbalí (jako v Google Zprávách). */
    onCollapseGallery: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().statusBarsPadding().height(HEADER_HEIGHT).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (onCollapseGallery != null) {
            IconButton(onClick = onCollapseGallery, shapes = IconButtonDefaults.shapes()) {
                Icon(
                    painterResource(Res.drawable.keyboard_arrow_down_24dp),
                    contentDescription = stringResource(Res.string.share_to_collapse_gallery),
                )
            }
        } else {
            IconButton(onClick = onClose, shapes = IconButtonDefaults.shapes()) {
                Icon(painterResource(Res.drawable.close_24dp), contentDescription = stringResource(Res.string.common_close))
            }
        }
        if (title.isNotEmpty()) {
            Avatar(
                chatId = chatId,
                title = title,
                avatarFileId = avatarFileId,
                size = AVATAR_SIZE,
                isSavedMessages = isSavedMessages,
                shape = kind.avatarShape(),
                // Avatar leží na rozostřené fotce, ne na ploše motivu; barvu popředí si podle ní
                // dopočítává záložka Uložených zpráv.
                backdrop = Color.Black,
            )
            Text(
                // Uložené zprávy nesou v TDLib jméno vlastního účtu — „Komu: Jan Novák" u nich mátlo.
                text = stringResource(
                    Res.string.share_to_recipient,
                    if (isSavedMessages) stringResource(Res.string.saved_messages) else title,
                ),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
        } else {
            Box(Modifier.weight(1f))
        }
        position?.let {
            Text(it, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 12.dp))
        }
    }
}

/**
 * Jeden sdílený snímek: karta v carouselu a na ní ✕ a volba způsobu odeslání.
 *
 * **Stránky jsou TYTÉŽ jako v prohlížeči médií** ([ZoomableMediaPage], [VideoPage]), jen nakrmené
 * souborem na disku místo zprávy. Ťuknutí proto i tady přepne na celou obrazovku, kde jde fotku
 * přiblížit a video přehrát — dřív byla karta jen obrázek a uživatel si nemohl prohlédnout, co
 * posílá. **Karta má rozměry SNÍMKU, ne stránky** — to zařídí `MediaPageLayout` z poměru stran.
 *
 * Spoiler je ve sdílení volba odesílatele, ne zakrytý cizí obsah: v galerii je snímek zakrytý
 * (tak ho uvidí příjemce), na celé obrazovce odkrytý — prohlížet si vlastní fotku přes rozmazání
 * nemá smysl.
 */
@Composable
internal fun SharedPhoto(
    attachment: OutgoingAttachment,
    canSelfDestruct: Boolean,
    /** Snímek z dávky odebraný — karta se zmenší a zprůhlední, pak [onLeft]. */
    leaving: Boolean,
    onLeft: () -> Unit,
    onRemove: () -> Unit,
    onSetMode: (AttachmentMode) -> Unit,
    /** Úprava fotky; `null` = nenabízet (video, právě se ukládá předchozí úprava). */
    onEdit: (() -> Unit)?,
    isCurrent: Boolean,
    immersive: Boolean,
    immersion: () -> Float,
    dismissDrag: Animatable<Float, *>,
    onToggleImmersive: () -> Unit,
    onEngage: () -> Unit,
    onLeaveImmersive: () -> Unit,
    reservedTop: Dp,
    reservedBottom: Dp,
    cardBias: () -> Float,
) {
    val spoilerStyle = rememberSpoilerBlurStyle()
    var modeSheet by remember { mutableStateOf(false) }
    val isVideo = attachment is OutgoingAttachment.Video
    val hidden = attachment.hasSpoiler && !immersive

    if (modeSheet) {
        AttachmentModeSheet(
            currentMode = attachment.mode,
            isVideo = isVideo,
            selfDestructAllowed = canSelfDestruct,
            onSelectMode = onSetMode,
            onDismiss = { modeSheet = false },
        )
    }

    /*
     * Odebraný snímek nezmizí skokem: karta se stáhne a zprůhlední, a teprve pak ji carousel
     * odebere. Effects spec, ne spatial — pružina by průhlednost přestřelila do bliknutí.
     * Znovu zaškrtnutý snímek se během odchodu vrátí toutéž animací zpátky.
     */
    val left by rememberUpdatedState(onLeft)
    val presence by animateFloatAsState(
        targetValue = if (leaving) 0f else 1f,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        finishedListener = { if (it == 0f) left() },
    )
    val pageModifier = Modifier.fillMaxSize().graphicsLayer {
        alpha = presence
        val scale = LEAVING_SCALE + (1f - LEAVING_SCALE) * presence
        scaleX = scale
        scaleY = scale
    }
    val placement = MediaPagePlacement(
        isCurrent = isCurrent,
        immersive = immersive,
        immersion = immersion,
        reservedTop = reservedTop,
        reservedBottom = reservedBottom,
        cardBias = cardBias,
    )
    val gestures = MediaPageGestures(
        // Na celé obrazovce vede svislý tah zpátky do galerie; v galerii nemá kam.
        onDismiss = onLeaveImmersive.takeIf { immersive },
        onTap = onToggleImmersive,
        onEngage = onEngage,
    )

    // ✕ a volba režimu patří galerii; na celé obrazovce by překážely snímku.
    val badges: @Composable BoxScope.() -> Unit = {
        AnimatedVisibility(
            visible = !immersive,
            enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
            exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                FilledTonalIconButton(
                    onClick = onRemove,
                    modifier = Modifier.align(Alignment.TopEnd).padding(BADGE_INSET).size(BADGE_BUTTON),
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(
                        painterResource(Res.drawable.close_24dp),
                        contentDescription = stringResource(if (isVideo) Res.string.attachment_remove_video else Res.string.attachment_remove_photo),
                        modifier = Modifier.size(20.dp),
                    )
                }

                // Úprava fotky vlevo nahoře, naproti ✕: obě jsou o snímku samotném.
                onEdit?.let { edit ->
                    FilledTonalIconButton(
                        onClick = edit,
                        modifier = Modifier.align(Alignment.TopStart).padding(BADGE_INSET).size(BADGE_BUTTON),
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(
                            painterResource(Res.drawable.edit_24dp),
                            contentDescription = stringResource(Res.string.attachment_edit),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // Spoiler, mizení i „jako soubor" nabízí tentýž sheet jako nad vstupním polem —
                // jedno místo, kde se o způsobu odeslání rozhoduje.
                val custom = attachment.mode !is AttachmentMode.Standard
                FilledTonalIconButton(
                    onClick = { modeSheet = true },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(BADGE_INSET).size(BADGE_BUTTON),
                    colors = if (custom) {
                        IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        IconButtonDefaults.filledTonalIconButtonColors()
                    },
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(
                        painterResource(getAttachmentModeIcon(attachment.mode, isVideo)),
                        contentDescription = stringResource(Res.string.attachment_mode_title),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }

    when (attachment) {
        is OutgoingAttachment.Video -> VideoPage(
            aspectRatio = attachment.previewRatio ?: 1f,
            durationSeconds = attachment.durationSeconds,
            // Popisek se tu teprve píše, a to do pole pod kartou.
            caption = "",
            placement = placement,
            dismissDrag = dismissDrag,
            gestures = gestures,
            // Soubor je celý na disku, nic se nestahuje.
            source = VideoFileSource(state = { FileState.Ready(attachment.path) }, streamable = false, requestFrom = {}),
            // Zakrytý spoiler odkryje (a na celou obrazovku přepne) první ťuknutí.
            spoiler = MediaSpoiler(revealed = immersive, onReveal = onEngage).takeIf { attachment.hasSpoiler },
            modifier = pageModifier,
            overlay = badges,
            thumbnail = {
                AsyncImage(
                    model = localImage(attachment.previewPath),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().spoilerBlur(
                        hasSpoiler = attachment.hasSpoiler,
                        revealed = !hidden,
                        style = spoilerStyle,
                    ),
                )
            },
        )

        else -> ZoomableMediaPage(
            aspectRatio = attachment.previewRatio ?: 1f,
            caption = "",
            placement = placement,
            dismissDrag = dismissDrag,
            gestures = gestures,
            modifier = pageModifier,
            overlay = badges,
        ) {
            AsyncImage(
                model = localImage(attachment.previewPath),
                contentDescription = null,
                // Karta už poměr stran drží, takže `Crop` jen dorovná zaokrouhlení a nic
                // neukrojí — sdílený snímek má být vidět CELÝ, je to to jediné, co odejde.
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().spoilerBlur(
                    hasSpoiler = attachment.hasSpoiler,
                    revealed = !hidden,
                    style = spoilerStyle,
                ),
            )
            if (attachment.hasSpoiler) SpoilerOverlay(visible = hidden)
        }
    }
}

/** Poměr stran připraveného snímku; `null`, když ho platforma nezjistila. */
private val OutgoingAttachment.previewRatio: Float?
    get() {
        val (width, height) = when (this) {
            is OutgoingAttachment.Photo -> width to height
            is OutgoingAttachment.Video -> width to height
            is OutgoingAttachment.Document, is OutgoingAttachment.Audio -> return null
        }
        return if (width > 0 && height > 0) width.toFloat() / height else null
    }

/** Co se dá vykreslit: u videa jeho náhled, jinak soubor sám. */
internal val OutgoingAttachment.previewPath: String
    get() = when (this) {
        is OutgoingAttachment.Video -> thumbnail?.path ?: path
        else -> path
    }

/**
 * Stránky carouselu: přílohy dávky a k nim snímky, které z ní právě odcházejí.
 *
 * Pager odebrání stránky animovat neumí — chybějící stránka prostě zmizí a soused naskočí na
 * její místo. Odebraný snímek proto v carouselu chvíli zůstane (na svém dřívějším místě),
 * dohraje odchod a teprve pak ho obrazovka odebere ([remove]). Znovu zaškrtnutý snímek
 * z odcházejících vypadne a vrátí se.
 */
internal class ShownAttachments {
    private val leaving = LinkedHashMap<String, Pair<Int, OutgoingAttachment>>()
    private var previous: List<OutgoingAttachment>? = null
    private var version by mutableIntStateOf(0)
    /** Stav, ne pole: po dohraném odchodu ([remove]) se musí obrazovka i pager překreslit. */
    var pages: List<OutgoingAttachment> by mutableStateOf(emptyList())
        private set

    /** Volá se při každé změně dávky, v kompozici — odchod se musí zjistit dřív, než se vykreslí. */
    fun update(current: List<OutgoingAttachment>) {
        val now = current.mapTo(HashSet()) { it.path }
        previous?.forEachIndexed { index, attachment ->
            if (attachment.path !in now && attachment.path !in leaving) leaving[attachment.path] = index to attachment
        }
        now.forEach { leaving.remove(it) }
        previous = current
        rebuild(current)
    }

    fun isLeaving(path: String): Boolean {
        version // čtení kvůli rekompozici
        return path in leaving
    }

    fun remove(path: String) {
        if (leaving.remove(path) != null) {
            rebuild(previous.orEmpty())
            version++
        }
    }

    private fun rebuild(current: List<OutgoingAttachment>) {
        pages = current.toMutableList().apply {
            leaving.values.sortedBy { it.first }.forEach { (index, attachment) -> add(index.coerceAtMost(size), attachment) }
        }
    }
}

@Composable
internal fun rememberShownAttachments(current: List<OutgoingAttachment>): ShownAttachments {
    val shown = remember { ShownAttachments() }
    remember(current) { shown.update(current) }
    return shown
}

private val HEADER_HEIGHT = 64.dp
private val AVATAR_SIZE = 32.dp
private val BADGE_BUTTON = 40.dp
private val BADGE_INSET = 8.dp

/** Jak malá je karta odebraného snímku na konci odchodu. */
private const val LEAVING_SCALE = 0.85f
