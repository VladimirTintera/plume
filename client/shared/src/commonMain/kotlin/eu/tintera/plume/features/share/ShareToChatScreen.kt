package eu.tintera.plume.features.share

import eu.tintera.plume.features.conversation.PhotoMarkupOverlay
import eu.tintera.plume.features.conversation.galleryPath
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import eu.tintera.plume.features.media.SystemBarShades
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import eu.tintera.plume.core.telegram.OutgoingAttachment
import eu.tintera.plume.core.ui.localImage
import eu.tintera.plume.core.ui.DarkSystemBars
import eu.tintera.plume.core.ui.EmbeddedMediaPicker
import eu.tintera.plume.core.ui.embeddedMediaPickerAvailable
import eu.tintera.plume.core.ui.rememberAttachmentPicker
import eu.tintera.plume.core.ui.rememberEmbeddedMediaSelection
import eu.tintera.plume.core.ui.MEDIA_PAGE_VERTICAL_GAP
import eu.tintera.plume.core.ui.MediaCarousel
import eu.tintera.plume.core.ui.MediaPageLayout
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.media_position
import org.jetbrains.compose.resources.stringResource

/**
 * Potvrzení sdílení do chatu vybraného v systémové nabídce (Direct Share).
 *
 * Hlavička říká KOMU to jde, uprostřed je snímek velký (a jde z něj sundat spoiler či mizení),
 * dole popisek a odeslání. Bez téhle obrazovky se sdílený snímek objevil jako miniatura nad
 * vstupním polem konverzace — cíl byl tedy jasný, ale to, co uživatel posílá, bylo 120 dp velké.
 *
 * **Snímky kreslí TENTÝŽ [MediaCarousel] jako prohlížeč médií** — sousedé u okrajů, jezdící
 * rozostřené pozadí, karta vepsaná mezi lišty — a nad ním leží vlastní hlavička, pole na popisek
 * a galerie. Dřív tu byl vlastní pager, karta i pozadí: sdílelo se jen rozostření, a jakmile se
 * doladil prohlížeč, vypadalo sdílení jako jiná aplikace. Bílé ovládání ([DarkSystemBars]) je
 * tatáž výjimka z rolí motivu jako v prohlížeči.
 */
@Composable
fun ShareToChatScreen(
    viewModel: ShareToChatViewModel,
    /** ✕ i gesto zpět: sdílení se zahodí a uživatel se vrátí do aplikace, ze které sdílel. */
    onClose: () -> Unit,
    /** Odesláno — otevře se konverzace, takže je vidět, že zpráva dorazila. */
    onSent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    val close by rememberUpdatedState(onClose)
    val sent by rememberUpdatedState(onSent)
    LaunchedEffect(state.gone) { if (state.gone) close() }
    LaunchedEffect(state.sent) { if (state.sent) sent() }

    /*
     * Odchod BEZ odeslání sdílení zahodí — ať už ✕, systémovým gestem zpět (to jde přes
     * `NavDisplay`, ne přes obrazovku), nebo přepnutím sekce. Stejné pravidlo jako u výběru chatu:
     * bez toho by obsah zůstal viset a po obnově aktivity by obrazovka naskočila znovu.
     * Zahazuje se jen sdílení, které obrazovka ukazuje (`ShareToChatViewModel.abandon`).
     */
    DisposableEffect(Unit) { onDispose { viewModel.abandon() } }

    /*
     * Nové sdílení do téhož chatu obrazovku přenastaví (shell ji nechává, je to tatáž routa).
     * Carousel, galerie i odcházející snímky patřily předchozímu sdílení, takže se skládají
     * znovu — jinak by staré snímky z carouselu „odcházely" animací a galerie by držela
     * zaškrtnutí, které už neplatí.
     */
    key(state.contentId) {
        ShareToChatContent(viewModel, onClose, modifier)
    }
}

@Composable
private fun ShareToChatContent(
    viewModel: ShareToChatViewModel,
    onClose: () -> Unit,
    modifier: Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val attachments = state.attachments
    // Upravovaná fotka podle cesty (`PhotoMarkupOverlay`); `null` = editor zavřený.
    var markupPath by rememberSaveable { mutableStateOf<String?>(null) }

    // Pozadí je tmavé v obou motivech, takže ikony lišt musí být světlé — jako v prohlížeči.
    DarkSystemBars()

    val snackbar = remember { SnackbarHostState() }
    val notice = state.notice?.resolve()
    LaunchedEffect(notice) {
        if (notice != null) {
            snackbar.showSnackbar(notice)
            viewModel.consumeNotice()
        }
    }

    /*
     * Počet stránek i klíč stránky čtou TÝŽ stav — pager leží v `BoxWithConstraints` a klíče se
     * obnovují až v subkompozici; se seznamem zachyceným v lambdě by po přidání fotky z galerie
     * přepočítal klíče s novým počtem nad starým seznamem (tatáž past jako v prohlížeči médií).
     */
    val shown = rememberShownAttachments(attachments.orEmpty())
    val latestAttachments by rememberUpdatedState(shown.pages)
    val pagerState = rememberPagerState { latestAttachments.size }
    val scope = rememberCoroutineScope()

    /*
     * Odebraný snímek dohrál odchod. Když je to zrovna zobrazená stránka, carousel napřed
     * dojede na souseda (další, u posledního předchozí) a teprve pak neviditelná stránka zmizí —
     * soused tak přijede tahem, místo aby na jejím místě naskočil. Pager drží pozici podle
     * klíče, takže odebrání stránky, ze které se už odjelo, s ním nepohne.
     */
    val onLeft: (String) -> Unit = { path ->
        scope.launch {
            val pages = latestAttachments
            val index = pages.indexOfFirst { it.path == path }
            if (index >= 0 && index == pagerState.currentPage && pages.size > 1) {
                pagerState.animateScrollToPage(if (index < pages.lastIndex) index + 1 else index - 1)
            }
            shown.remove(path)
        }
    }

    /*
     * Dobraná fotka se hned ukáže: pager přejede na konec dávky, kam se přidává. Bez toho by
     * výběr v galerii nebyl nahoře nijak vidět, jen by přibylo „N z M".
     */
    var shownCount by remember { mutableStateOf(-1) }
    LaunchedEffect(attachments?.size) {
        val count = attachments?.size ?: return@LaunchedEffect
        if (shownCount in 0 until count) pagerState.animateScrollToPage(count - 1)
        shownCount = count
    }

    /*
     * Galerie pod popiskem: vestavěný výběr fotek, přes který jde k dávce dobrat další snímky.
     *
     * Je tu pořád, ve dvou polohách (dole a nahoře pod hlavičkou) — zavřít nejde. Jedinou
     * výjimkou je klávesnice při psaní popisku: zabírá totéž místo, a obě naráz by snímek
     * smrskly na proužek. Jakmile klávesnice zmizí, galerie je zpátky dole sama. Kde vestavěný
     * výběr není (starší Android), obrazovka zůstává bez galerie.
     */
    /*
     * Celá obrazovka, jako v prohlížeči médií: ťuknutí na snímek schová hlavičku, pole i galerii,
     * pozadí zčerná a snímek jde od kraje ke kraji — fotku jde přiblížit, video přehrát. Zpátky
     * vede ťuknutí, tah dolů nebo gesto zpět. Dřív šlo sdílený snímek vidět jen jako kartu mezi
     * lištami a zkontrolovat, co vlastně odchází, nešlo.
     */
    var immersive by rememberSaveable { mutableStateOf(false) }
    val immersionState = animateFloatAsState(
        targetValue = if (immersive) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "share-immersion",
    )
    // Pružina přestřelí; záporné odsazení nebo zaoblení by layout odmítl.
    val immersion = { immersionState.value.coerceIn(0f, 1f) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val enterImmersive = {
        // Klávesnice by na celé obrazovce zůstala viset přes snímek.
        keyboard?.hide()
        focusManager.clearFocus()
        immersive = true
    }
    // Zavírací tah na celé obrazovce; po návratu do galerie se karta vrátí na místo.
    val dismissDrag = remember { Animatable(0f) }
    LaunchedEffect(immersive) { if (!immersive) dismissDrag.animateTo(0f) }
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = immersive,
        onBackCompleted = { immersive = false },
    )

    val galleryAvailable = embeddedMediaPickerAvailable()
    // `WindowInsets.isImeVisible` je jen na Androidu; výška klávesnice funguje i na iOS.
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    // Na celé obrazovce galerie ustoupí: je to cizí okno nad vším a snímek by zakryla. Totéž
    // u úpravy fotky — editor ji Compose vrstvou nepřekryje (ověřeno na emulátoru); výběr si
    // galerie při dalším otevření obnoví sama, i s upravenou fotkou (`galleryPath`).
    val galleryShown = galleryAvailable && !imeVisible && attachments != null && !immersive && markupPath == null
    /*
     * Bez vestavěné galerie (Android pod 14, nebo 14 bez SDK Extensions 15) jde dávku doplnit
     * systémovým výběrem z ikony v poli — jinak by šlo poslat jen to, co přišlo sdílením.
     * Tamější fotky picker nevydá pod stejným identifikátorem jako sdílení, takže tu nejde
     * poznat, že uživatel vybral tutéž fotku podruhé.
     */
    val systemPicker = rememberAttachmentPicker(
        onPicked = viewModel::addAttachments,
        onError = viewModel::reportError,
    )
    val mediaSelection = rememberEmbeddedMediaSelection()

    var galleryExpanded by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(galleryShown) { if (!galleryShown) galleryExpanded = false }

    val density = LocalDensity.current
    val windowHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Obsah galerie jede pod navigační lištu, jako v sheetu v konverzaci.
    val collapsedHeight = navigationBar + minOf(windowHeight * GALLERY_COLLAPSED_FRACTION, GALLERY_COLLAPSED_MAX)
    var headerHeight by remember { mutableStateOf(0.dp) }
    // Kde začíná řádek s polem; pod ním už karta nesmí být.
    var captionTop by remember { mutableStateOf(windowHeight) }

    // Zpět rozbalenou galerii nejdřív sbalí, teprve další zpět odchází — jako šipka v hlavičce.
    // `NavigationBackHandler`, ne `BackHandler`, ten by zabil predictive back.
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = galleryShown && galleryExpanded,
        onBackCompleted = { galleryExpanded = false },
    )

    BoxWithConstraints(modifier.fillMaxSize().background(Color.Black)) {
        // Rozbalená galerie sahá až pod hlavičku; ta zůstává vidět, ať je jasné, komu se vybírá.
        val expandedHeight = maxHeight - headerHeight

        /*
         * Snímky jsou TENTÝŽ carousel jako v prohlížeči médií: sousedé vykukují u okrajů,
         * rozostřené pozadí jede s tahem. Karta se vepisuje mezi hlavičku a pole na popisek
         * (`MediaPageLayout`) — carousel sám jde přes celou obrazovku, lišty leží nad ním.
         */
        MediaCarousel(
            pagerState = pagerState,
            pageKey = { latestAttachments.getOrNull(it)?.path ?: it },
            immersion = immersion,
            modifier = Modifier.fillMaxSize(),
            backdrop = { index ->
                latestAttachments.getOrNull(index)?.let { attachment ->
                    AsyncImage(
                        // Coil potřebuje schéma, holá cesta by se vyhodnotila jako relativní URI.
                        model = localImage(attachment.previewPath),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            },
        ) { page ->
            latestAttachments.getOrNull(page.index)?.let { attachment ->
                // Stránky nejsou 1:1 s přílohami (odcházející snímek v nich ještě chvíli je),
                // takže se index do ViewModelu hledá podle cesty.
                val index = { attachments.orEmpty().indexOfFirst { it.path == attachment.path } }
                SharedPhoto(
                    attachment = attachment,
                    canSelfDestruct = state.canSelfDestruct,
                    leaving = shown.isLeaving(attachment.path),
                    onLeft = { onLeft(attachment.path) },
                    onRemove = { index().takeIf { it >= 0 }?.let(viewModel::removeAttachment) },
                    onSetMode = { mode -> index().takeIf { it >= 0 }?.let { viewModel.setMode(it, mode) } },
                    // Kreslit jde jen do fotky, a ne během vykreslování předchozí úpravy.
                    onEdit = if (attachment is OutgoingAttachment.Photo && viewModel.canMarkupPhotos && !state.markupBusy) {
                        { markupPath = attachment.path }
                    } else {
                        null
                    },
                    isCurrent = page.isCurrent,
                    immersive = immersive,
                    immersion = immersion,
                    dismissDrag = dismissDrag,
                    onToggleImmersive = { if (immersive) immersive = false else enterImmersive() },
                    onEngage = enterImmersive,
                    onLeaveImmersive = { immersive = false },
                    reservedTop = headerHeight + MEDIA_PAGE_VERTICAL_GAP,
                    // Horní odsazení řádku s polem dělá mezeru samo.
                    reservedBottom = (maxHeight - captionTop).coerceAtLeast(0.dp),
                    cardBias = page.cardBias,
                )
            }
        }

        // Ovládání leží na rozostřené fotce, takže bílá — role z `colorScheme` by ve světlém
        // motivu dala tmavý text na tmavé ploše. Tatáž výjimka jako v prohlížeči médií.
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = !immersive,
                    enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                    exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
                ) {
                Recipient(
                    title = state.chatTitle,
                    avatarFileId = state.avatarFileId,
                    chatId = state.chatId,
                    isSavedMessages = state.isSavedMessages,
                    kind = state.kind,
                    position = latestAttachments
                        .takeIf { it.size > 1 }
                        ?.let { stringResource(Res.string.media_position, pagerState.currentPage + 1, it.size) },
                    onClose = onClose,
                    onCollapseGallery = if (galleryShown && galleryExpanded) {
                        { galleryExpanded = false }
                    } else {
                        null
                    },
                    modifier = Modifier.onSizeChanged { headerHeight = with(density) { it.height.toDp() } },
                )
                }

                // Místo pro kartu; snímky samotné kreslí carousel pod touhle vrstvou.
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (attachments == null) {
                        // Soubory se ještě kopírují (velké video chvíli trvá) — obrazovka je
                        // vidět hned, ať je jasné, kam obsah míří.
                        Preparing()
                    } else if (attachments.isEmpty() && state.accessDenied) {
                        // Sdílený snímek nedorazil (Android k němu Plume nepustil) — radu, kde
                        // ho najít, místo prázdné plochy. Zmizí s prvním vybraným snímkem.
                        AccessDenied(
                            inGallery = galleryShown,
                            onPick = systemPicker::pickMedia,
                            modifier = Modifier.padding(horizontal = 32.dp),
                        )
                    }

                    // Nad polem, ne u spodku obrazovky: galerii kreslí cizí okno (`SurfaceView`),
                    // které leží nad vším v naší vrstvě, a hláška pod ním by nebyla vidět.
                    SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.BottomCenter)) {
                        Snackbar(it)
                    }
                }

                /*
                 * Pole na celé obrazovce zmizí (jen průhledností, takže do posledního snímku drží
                 * místo). Kde začínalo, si obrazovka pamatuje dál — karta se při návratu vepíše
                 * tam, odkud odjela.
                 */
                AnimatedVisibility(
                    visible = !immersive,
                    enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                    exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
                    modifier = Modifier.onGloballyPositioned {
                        if (!immersive) captionTop = with(density) { it.positionInParent().y.toDp() }
                    },
                ) {
                CaptionBar(
                    caption = viewModel.caption,
                    // Dokud se soubory připravují (i ty dobrané z galerie), není co poslat —
                    // odeslání by dávku poslalo bez nich.
                    // Vykreslovaná úprava fotky blokuje odeslání stejně jako kopírování z galerie.
                    enabled = !attachments.isNullOrEmpty() && !state.sending && !mediaSelection.preparing && !state.markupBusy,
                    sending = state.sending,
                    onSend = viewModel::send,
                    onAddMedia = if (!galleryAvailable && attachments != null) systemPicker::pickMedia else null,
                    // S galerií pod sebou spodní lišta pole nic neodsouvá — sahá k ní galerie.
                    modifier = if (galleryShown) Modifier else Modifier.navigationBarsPadding().imePadding(),
                )
                }

                /*
                 * Sbalená galerie má v rozvržení vlastní místo — snímek nad ní i pole jsou vidět
                 * celé. Rozbalená už místo nezabírá, jen vyjede PŘES snímek a pole až pod hlavičku
                 * (tak to dělají Google Zprávy); zmenšovat snímek na proužek by nic nepřineslo.
                 */
                if (galleryShown) Spacer(Modifier.height(collapsedHeight))
            }

            // Na celé obrazovce ztmavené systémové lišty, jako v prohlížeči.
            SystemBarShades(immersion, Modifier)

            if (galleryShown) {
                GalleryPanel(
                    expanded = galleryExpanded,
                    onExpandedChange = { galleryExpanded = it },
                    collapsedHeight = collapsedHeight,
                    expandedHeight = expandedHeight,
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) { pickerModifier ->
                    // Po odebrání snímku ✕ se galerie otevře znovu: zaškrtnutí si obnovuje jen
                    // při otevření a odebraná fotka by v ní jinak zůstala zaškrtnutá.
                    key(state.removals) {
                        EmbeddedMediaPicker(
                            selection = mediaSelection,
                            // Upravenou fotku zná galerie pod původní cestou.
                            pickedPaths = attachments.orEmpty().map { state.photoEdits.galleryPath(it.path) },
                            // Sdílená fotka je v galerii taky — ťuknutí na ni ji nepřidá podruhé.
                            sources = state.sources,
                            allowPhotos = true,
                            allowVideos = true,
                            expanded = galleryExpanded,
                            onPicked = viewModel::addAttachments,
                            onUnpicked = viewModel::removeAttachments,
                            onError = viewModel::reportError,
                            // „Hotovo" galerii nezavírá, jen ji vrátí dolů — panel má dvě polohy
                            // a zmizet nemá (vyjma klávesnice, viz výš).
                            onDone = { galleryExpanded = false },
                            modifier = pickerModifier,
                        )
                    }
                }
            }
        }

        // Editor úpravy fotky přes celou obrazovku, nad galerií i polem na popisek.
        PhotoMarkupOverlay(
            path = markupPath,
            attachments = attachments.orEmpty(),
            edits = state.photoEdits,
            onApply = viewModel::applyPhotoMarkup,
            onClose = { markupPath = null },
        )
    }
}

/** Sbalená galerie jen vykukuje, jako ve vzoru z Google Zpráv — fotka nahoře zůstává hlavní. */
private const val GALLERY_COLLAPSED_FRACTION = 0.28f
private val GALLERY_COLLAPSED_MAX = 300.dp
