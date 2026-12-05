package eu.tintera.plume.features.media

import eu.tintera.plume.core.ui.ReactionGlyph
import eu.tintera.plume.resources.text_select_24dp
import eu.tintera.plume.resources.media_text_hide
import eu.tintera.plume.resources.auto_awesome_24dp
import eu.tintera.plume.resources.media_describe
import eu.tintera.plume.resources.media_describe_hide
import eu.tintera.plume.resources.media_text
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import eu.tintera.plume.core.ui.strayTapGuard
import eu.tintera.plume.core.ui.MenuAction
import eu.tintera.plume.core.ui.ExpressiveMenu
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.files.autosavesToGallery
import eu.tintera.plume.core.files.fileShareSupported
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.SelfDestructType
import eu.tintera.plume.core.ui.asDayLabel
import eu.tintera.plume.core.ui.asTimeOfDay
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.features.conversation.ReactionPickerSheet
import eu.tintera.plume.resources.menu_reply
import eu.tintera.plume.resources.reply_24dp
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.sticker_24dp
import eu.tintera.plume.resources.media_attached_stickers
import eu.tintera.plume.resources.media_make_sticker
import eu.tintera.plume.resources.flag_24dp
import eu.tintera.plume.resources.media_profile_photo_report
import eu.tintera.plume.resources.add_reaction_24dp
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.common_close
import eu.tintera.plume.resources.delete_24dp
import eu.tintera.plume.resources.description_24dp
import eu.tintera.plume.resources.download_24dp
import eu.tintera.plume.resources.forward_24dp
import eu.tintera.plume.resources.media_position
import eu.tintera.plume.resources.media_self_destruct_seconds
import eu.tintera.plume.resources.media_view_once
import eu.tintera.plume.resources.menu_delete
import eu.tintera.plume.resources.media_more
import eu.tintera.plume.resources.sponsored_open
import eu.tintera.plume.resources.sponsored_recommended
import eu.tintera.plume.resources.sponsored_sponsored
import eu.tintera.plume.resources.media_save
import eu.tintera.plume.resources.media_save_as
import eu.tintera.plume.resources.media_save_downloads
import eu.tintera.plume.resources.media_show_in_chat
import eu.tintera.plume.resources.media_all_media
import eu.tintera.plume.resources.perm_media_24dp
import eu.tintera.plume.resources.chat_24dp
import eu.tintera.plume.resources.media_copy_photo
import eu.tintera.plume.resources.media_copy_video
import eu.tintera.plume.resources.content_copy_24dp
import eu.tintera.plume.resources.media_profile_photo_delete
import eu.tintera.plume.resources.media_profile_photo_set_main
import eu.tintera.plume.resources.person_24dp
import eu.tintera.plume.resources.media_share
import eu.tintera.plume.resources.more_vert_24dp
import eu.tintera.plume.resources.schedule_24dp
import eu.tintera.plume.resources.share_24dp
import eu.tintera.plume.resources.menu_forward
import eu.tintera.plume.resources.menu_more_reactions
import eu.tintera.plume.resources.sender_you
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import eu.tintera.plume.core.adaptive.FullWindowControls
import eu.tintera.plume.core.adaptive.WindowControlsEndSpace
import eu.tintera.plume.core.adaptive.WindowControlsSpace
import eu.tintera.plume.core.adaptive.windowTitleBarPadding

@Composable
internal fun SelfDestructTopBar(
    remainingSeconds: Int?,
    selfDestructType: SelfDestructType?,
    onClose: () -> Unit,
) {
    FullWindowControls {
        Row(
            Modifier
                .fillMaxWidth()
                .windowTitleBarPadding()
                .height(TOP_BAR_HEIGHT)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WindowControlsSpace { CloseButton(onClose) }

            Spacer(Modifier.weight(1f))

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.65f),
                modifier = Modifier.padding(end = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.schedule_24dp),
                        contentDescription = null,
                        tint = ON_SCRIM,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    val timerText = when {
                        remainingSeconds != null -> stringResource(Res.string.media_self_destruct_seconds, remainingSeconds)
                        selfDestructType is SelfDestructType.Timer -> stringResource(Res.string.media_self_destruct_seconds, selfDestructType.seconds)
                        else -> stringResource(Res.string.media_view_once)
                    }
                    Text(
                        text = timerText,
                        style = MaterialTheme.typography.labelLarge,
                        color = ON_SCRIM,
                    )
                }
            }
            WindowControlsEndSpace()
        }
    }
}

/**
 * Ztmavení pod systémovými lištami na celé obrazovce.
 *
 * Lišty zůstávají (čas, notifikace), jen přes přiblížený nebo vysoký snímek by světlé ikony
 * na světlém záběru nebyly vidět. Přechod do průhledna, ne pruh — plná plocha by ukrojila
 * kus fotky.
 */
@Composable
internal fun androidx.compose.foundation.layout.BoxScope.SystemBarShades(immersion: () -> Float, fade: Modifier) {
    val density = LocalDensity.current
    val top = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    val bottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val shade = Color.Black.copy(alpha = BAR_SHADE_ALPHA)
    Box(
        Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .height(top + BAR_SHADE_EXTRA)
            .then(fade)
            .graphicsLayer { alpha = immersion() }
            .background(Brush.verticalGradient(listOf(shade, Color.Transparent))),
    )
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(bottom + BAR_SHADE_EXTRA)
            .then(fade)
            .graphicsLayer { alpha = immersion() }
            .background(Brush.verticalGradient(listOf(Color.Transparent, shade))),
    )
}

/**
 * Kdo a kdy snímek poslal, a akce nad ním.
 *
 * Akce se ukážou, až server řekne, že se smějí (`messageActions` se načítá pro stránku, na které
 * uživatel stojí) — koš, po kterém přijde chyba, je horší než žádný.
 */
@Composable
internal fun TopBar(
    item: ViewerItem,
    state: MediaViewerState,
    pagerState: PagerState,
    onClose: () -> Unit,
    itemActions: ViewerItemActions,
    profilePhotoActions: ProfilePhotoActions,
    /** Text z fotky ([PhotoTextActions.onRecognize]); `null` = platforma ho neumí. */
    onRecognizeText: ((messageId: Long) -> Unit)?,
    /** Popis fotky ([PhotoDescriptionActions.onDescribe]); `null` = nejde. */
    onDescribePhoto: ((messageId: Long) -> Unit)?,
) {
    val messageId = item.messageId
    val onSave = { itemActions.onSave(messageId) }
    val onShare = { itemActions.onShare(messageId) }
    val actions = state.actions[item.messageId]

    // Na desktopu v řádku s tlačítky okna, ne pod prázdným pruhem titulku ([FullWindowControls]).
    FullWindowControls {
        Row(
            Modifier
                .fillMaxWidth()
                .windowTitleBarPadding()
                .height(TOP_BAR_HEIGHT)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WindowControlsSpace { CloseButton(onClose) }

            ViewerTitle(item = item, state = state, pagerState = pagerState, modifier = Modifier.weight(1f).padding(start = 4.dp))

            /*
             * Venku jsou jen dvě nejčastější akce, zbytek je v nabídce ⋮. Se Sdílením by byly ikony
             * čtyři a na užším telefonu by se nevešel titulek. Smazat do nabídky patří tak jako tak:
             * nevratná akce nemá stát hned vedle častých. Přeposlat je sdílení do Telegramu, takže
             * vedle Sdílet by byly dvě podobné ikony.
             *
             * Co se právě dělá, ukazuje průběh na místě svého tlačítka, aby lišta neposkočila —
             * stahování originálu může trvat; ťuknutí akci zruší ([TaskProgressOr]). U „Uložit
             * jako…" z nabídky je průběh na místě ⋮.
             *
             * Desktop systémový dialog sdílení nemá ([fileShareSupported]); místo Sdílet je venku
             * Kopírovat, které tam médium dostane do jiné aplikace nebo do složky. Na telefonu je
             * kopírování fotky v nabídce — schránka tam vedle sdílení tolik neznamená. Galerii
             * desktop taky nemá a ukládá do Stažených; tlačítko to musí říct.
             */
            val busy = state.busy[item.messageId]
            val cancel = { itemActions.onCancelTask(messageId) }
            fun busyWith(vararg tasks: MediaTask) = busy?.takeIf { it.task in tasks }
            val canSave = actions?.canSave == true
            val copyInBar = !fileShareSupported
            val copy = { itemActions.onCopy(messageId) }.takeIf { canSave && itemActions.canCopy(item) }
            if (canSave) {
                if (fileShareSupported) {
                    TaskProgressOr(busyWith(MediaTask.Share), cancel) {
                        ChromeIcon(Res.drawable.share_24dp, stringResource(Res.string.media_share), onShare)
                    }
                } else if (copy != null) {
                    TaskProgressOr(busyWith(MediaTask.Copy), cancel) {
                        ChromeIcon(Res.drawable.content_copy_24dp, copyLabel(item), copy)
                    }
                }
                TaskProgressOr(busyWith(MediaTask.Gallery), cancel) {
                    ChromeIcon(Res.drawable.download_24dp, saveLabel(), onSave)
                }
            }

            val menuGroups = viewerMenuGroups(
                item = item,
                state = state,
                itemActions = itemActions,
                profilePhotoActions = profilePhotoActions,
                onRecognizeText = onRecognizeText,
                onDescribePhoto = onDescribePhoto,
                withBarActions = false,
            )
            if (menuGroups.any { it.isNotEmpty() }) {
                var menuOpen by remember { mutableStateOf(false) }
                val menuBusy = busyWith(MediaTask.SaveAs, MediaTask.Text, MediaTask.Describe, MediaTask.Sticker)
                    ?: busyWith(MediaTask.Copy).takeIf { !copyInBar }
                TaskProgressOr(menuBusy, cancel) {
                    Box {
                        ChromeIcon(Res.drawable.more_vert_24dp, stringResource(Res.string.media_more)) { menuOpen = true }
                        ExpressiveMenu(expanded = menuOpen, onDismiss = { menuOpen = false }, groups = menuGroups)
                    }
                }
            }
            WindowControlsEndSpace()
        }
    }
}

/**
 * Akce nad médiem v nabídce — ⋮ v horní liště i nabídka u kurzoru (pravé tlačítko myši). Jedna
 * funkce pro obě, jinak by se seznamy rozešly na první nové akci.
 *
 * [withBarActions] dá napřed i to, co je venku v liště (Sdílet nebo Kopírovat, Uložit): nabídka
 * u kurzoru je na desktopu první místo, kde se akce hledají, a na celé obrazovce lišta vidět
 * není. V ⋮ by byly dvakrát.
 *
 * Akce, které obcházejí zákaz ukládání (text z fotky, popis, samolepka, kopie), se nabízejí jen
 * u média, které jde uložit: u chatu s chráněným obsahem by vynesly ven totéž co snímek obrazovky.
 * Vlastní profilovky jde nastavit jako hlavní (ta nejnovější hlavní je) a smazat; cizí ne,
 * TDLib to neumí — cizí jde jen nahlásit, kde to dovolí.
 */
@Composable
internal fun viewerMenuGroups(
    item: ViewerItem,
    state: MediaViewerState,
    itemActions: ViewerItemActions,
    profilePhotoActions: ProfilePhotoActions,
    onRecognizeText: ((messageId: Long) -> Unit)?,
    onDescribePhoto: ((messageId: Long) -> Unit)?,
    withBarActions: Boolean,
): List<List<MenuAction>> {
    val messageId = item.messageId
    val actions = state.actions[messageId]
    val canSave = actions?.canSave == true
    val isPhoto = item.media is MessageMedia.Photo
    val copy = { itemActions.onCopy(messageId) }.takeIf { canSave && itemActions.canCopy(item) }
    val copyAction = copy?.let { MenuAction(copyLabel(item), Res.drawable.content_copy_24dp, onClick = it) }
    val canForward = actions?.canForward == true
    val canDelete = actions != null && (actions.canDeleteForSelf || actions.canDeleteForAll)
    val own = state.ownProfilePhotos
    val canSetMain = own && messageId != state.items.lastOrNull()?.messageId
    val reportable = messageId in state.reportablePhotos

    val bar = listOfNotNull(
        MenuAction(stringResource(Res.string.media_share), Res.drawable.share_24dp) { itemActions.onShare(messageId) }.takeIf { fileShareSupported },
        copyAction,
        MenuAction(saveLabel(), Res.drawable.download_24dp) { itemActions.onSave(messageId) },
    ).takeIf { withBarActions && canSave }.orEmpty()
    // Na telefonu je Kopírovat v nabídce, venku je Sdílet; na desktopu naopak.
    val copyInMenu = copyAction?.takeIf { !withBarActions && fileShareSupported }

    return listOf(
        bar,
        listOfNotNull(
            onRecognizeText?.takeIf { isPhoto && canSave }?.let { recognize ->
                val shown = state.recognizedText?.messageId == messageId
                MenuAction(
                    stringResource(if (shown) Res.string.media_text_hide else Res.string.media_text),
                    Res.drawable.text_select_24dp,
                    onClick = { recognize(messageId) },
                )
            },
            onDescribePhoto?.takeIf { isPhoto && canSave }?.let { describe ->
                val shown = state.photoDescription?.messageId == messageId
                MenuAction(
                    stringResource(if (shown) Res.string.media_describe_hide else Res.string.media_describe),
                    Res.drawable.auto_awesome_24dp,
                    onClick = { describe(messageId) },
                )
            },
            MenuAction(stringResource(Res.string.media_attached_stickers), Res.drawable.sticker_24dp) {
                itemActions.onAttachedStickers(messageId)
            }.takeIf { itemActions.hasAttachedStickers(item) },
            itemActions.onMakeSticker?.takeIf { isPhoto && canSave }?.let { make ->
                MenuAction(stringResource(Res.string.media_make_sticker), Res.drawable.sticker_24dp) { make(messageId) }
            },
            itemActions.onShowInChat?.let { show ->
                MenuAction(stringResource(Res.string.media_show_in_chat), Res.drawable.chat_24dp) { show(messageId) }
            },
            itemActions.onShowAllMedia?.let { show ->
                MenuAction(stringResource(Res.string.media_all_media), Res.drawable.perm_media_24dp, onClick = show)
            },
            MenuAction(stringResource(Res.string.menu_forward), Res.drawable.forward_24dp) { itemActions.onForward(messageId) }.takeIf { canForward },
            copyInMenu,
            itemActions.onSaveAs?.takeIf { canSave }?.let { saveAs ->
                MenuAction(stringResource(Res.string.media_save_as), Res.drawable.description_24dp) { saveAs(messageId) }
            },
            MenuAction(stringResource(Res.string.media_profile_photo_set_main), Res.drawable.person_24dp) {
                profilePhotoActions.onSetMain(messageId)
            }.takeIf { canSetMain },
        ),
        listOfNotNull(
            MenuAction(stringResource(Res.string.media_profile_photo_report), Res.drawable.flag_24dp) {
                profilePhotoActions.onReport(messageId)
            }.takeIf { reportable },
        ),
        // Smazání zvlášť: nevratné, nemá stát mezi častými akcemi.
        listOfNotNull(
            MenuAction(stringResource(Res.string.menu_delete), Res.drawable.delete_24dp, destructive = true) {
                itemActions.onDelete(messageId)
            }.takeIf { canDelete },
            MenuAction(stringResource(Res.string.media_profile_photo_delete), Res.drawable.delete_24dp, destructive = true) {
                profilePhotoActions.onDelete(messageId)
            }.takeIf { own },
        ),
    )
}

@Composable
private fun copyLabel(item: ViewerItem): String =
    stringResource(if (item.media is MessageMedia.Video) Res.string.media_copy_video else Res.string.media_copy_photo)

/** Desktop galerii nemá a ukládá do Stažených; popisek to musí říct. */
@Composable
private fun saveLabel(): String =
    stringResource(if (autosavesToGallery) Res.string.media_save else Res.string.media_save_downloads)

/**
 * Rychlé reakce pod snímkem a „+" pro celý výběr.
 *
 * Použitá reakce je podsvícená a ťuknutí ji sundá; počet se ukáže od dvou, jako u čipů
 * v konverzaci („1" je šum — že tam někdo je, říká už podsvícení).
 */
@Composable
internal fun ReactionBar(
    item: ViewerItem,
    emoji: List<String>,
    onReact: (String) -> Unit,
    /** Odpovědět — na začátku lišty, jako v Google Zprávách; `null` = nekreslí se. */
    onReply: (() -> Unit)?,
) {
    var pickerOpen by remember { mutableStateOf(false) }
    val quick = emoji.take(QUICK_REACTIONS)
    val chosen = item.reactions.filter { it.isChosen }.map { it.emoji }.toSet()

    Row(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(BOTTOM_BAR_HEIGHT)
            // Pruh je dole, kudy vede palec při listování a zavírání — nedbalý tah ani ťuknutí
            // hned po otevření fotky reakci dát nesmí.
            .strayTapGuard(item.messageId)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onReply != null) {
            ChromeIcon(Res.drawable.reply_24dp, stringResource(Res.string.menu_reply), onClick = onReply)
        }
        quick.forEach { reaction ->
            val count = item.reactions.firstOrNull { it.emoji == reaction }?.count ?: 0
            Box {
                Surface(
                    onClick = { onReact(reaction) },
                    shape = CircleShape,
                    color = if (reaction in chosen) ON_SCRIM.copy(alpha = CHOSEN_ALPHA) else Color.Transparent,
                    modifier = Modifier.size(REACTION_SIZE),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        ReactionGlyph(reaction, size = 28.dp)
                    }
                }
                if (count > 1) {
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                            .padding(horizontal = 5.dp),
                    )
                }
            }
        }
        if (emoji.size > quick.size) {
            ChromeIcon(Res.drawable.add_reaction_24dp, stringResource(Res.string.menu_more_reactions)) { pickerOpen = true }
        }
    }

    if (pickerOpen) {
        ReactionPickerSheet(
            emoji = emoji,
            chosen = chosen,
            gridHeight = PICKER_GRID_HEIGHT,
            onPick = { reaction ->
                pickerOpen = false
                onReact(reaction)
            },
            onDismiss = { pickerOpen = false },
        )
    }
}

/**
 * Tlačítko reklamy pod médiem na celé obrazovce. Specifikace ho tu chce: odkaz reklamy se
 * u videa otevírá až odsud, ťuknutí na video v konverzaci jen přehrává.
 */
@Composable
internal fun SponsoredButtonBar(item: ViewerItem, sponsored: ViewerSponsored, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(BOTTOM_BAR_HEIGHT)
            .strayTapGuard(item.messageId)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Button(onClick = onClick, shapes = ButtonDefaults.shapes()) {
            // Popisek dodává Telegram — vlastní text by byl zásah do reklamy.
            Text(sponsored.buttonText.ifBlank { stringResource(Res.string.sponsored_open) }, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ChromeIcon(icon: org.jetbrains.compose.resources.DrawableResource, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, shapes = IconButtonDefaults.shapes()) {
        Icon(painterResource(icon), contentDescription = description, tint = ON_SCRIM)
    }
}

/**
 * Kdo a kdy snímek poslal (a kolikátý je): v liště galerie i v liště videa na celé obrazovce.
 */
@Composable
internal fun ViewerTitle(
    item: ViewerItem,
    state: MediaViewerState,
    pagerState: PagerState,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            text = when {
                item.isOutgoing -> stringResource(Res.string.sender_you)
                else -> item.senderName ?: state.chatTitle.orEmpty()
            },
            style = MaterialTheme.typography.titleMedium,
            color = ON_SCRIM,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        // Počítadlo se odvozuje od pozice otevřené fotky posunem indexu: výřez je souvislý.
        val position = state.initialPosition
        val initial = state.items.indexOfFirst { it.messageId == state.initialMessageId }
        val number = position?.let { it.number + (pagerState.currentPage - initial) }
        val counter = if (position != null && initial >= 0 && number != null && number in 1..position.total) {
            stringResource(Res.string.media_position, number, position.total)
        } else {
            null
        }
        // Reklama čas nemá; místo něj štítek, ať se nesplete s příspěvkem kanálu.
        val sponsored = state.sponsored
        val subtitle = if (sponsored != null) {
            stringResource(if (sponsored.isRecommended) Res.string.sponsored_recommended else Res.string.sponsored_sponsored)
        } else {
            "${item.timestamp.asDayLabel()} ${item.timestamp.asTimeOfDay()}"
        }
        Text(
            text = listOfNotNull(subtitle, counter).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
            color = ON_SCRIM.copy(alpha = SECONDARY_ALPHA),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun CloseButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier.padding(4.dp), shapes = IconButtonDefaults.shapes()) {
        Icon(
            painterResource(Res.drawable.close_24dp),
            contentDescription = stringResource(Res.string.common_close),
            tint = ON_SCRIM,
        )
    }
}

/** Ztmavení pod systémovými lištami na celé obrazovce; přechod sahá kus pod lištu. */
private const val BAR_SHADE_ALPHA = 0.45f

private val REACTION_SIZE = 44.dp
private const val QUICK_REACTIONS = 6
private val PICKER_GRID_HEIGHT = 320.dp

/** Podsvícení použité reakce na tmavém pozadí. */
private const val CHOSEN_ALPHA = 0.22f

/** Datum pod jménem je druhotné. */
private const val SECONDARY_ALPHA = 0.75f

private val BAR_SHADE_EXTRA = 24.dp
