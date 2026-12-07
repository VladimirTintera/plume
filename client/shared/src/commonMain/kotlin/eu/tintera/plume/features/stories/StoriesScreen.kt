package eu.tintera.plume.features.stories

import eu.tintera.plume.core.stories.StoryKey
import eu.tintera.plume.core.stories.showPoster
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import androidx.lifecycle.compose.LifecycleResumeEffect
import org.koin.compose.koinInject
import eu.tintera.plume.core.ui.StoryVideo
import eu.tintera.plume.core.ui.rememberAttachmentPicker
import eu.tintera.plume.core.telegram.OutgoingAttachment
import eu.tintera.plume.core.telegram.StoryAudience
import eu.tintera.plume.resources.story_select_people
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.resources.invite_links_share_failed
import eu.tintera.plume.resources.story_link_copied
import eu.tintera.plume.core.files.MediaSharer
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.TextClipboard
import eu.tintera.plume.features.report.ReportSheet
import eu.tintera.plume.core.ui.DarkSystemBars
import eu.tintera.plume.core.ui.rememberFileState
import eu.tintera.plume.resources.Res
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

/**
 * Prohlížeč příběhů přes celou obrazovku.
 *
 * Autoři jsou stránky pageru (tah do strany), uvnitř autora se jde ťuknutím: levá třetina zpět,
 * zbytek dál. Podržení pozastaví, tah dolů zavře. Na široké obrazovce je příběh uprostřed
 * v poměru 9 : 16 — tak ho autor natočil.
 */
@Composable
fun StoriesScreen(
    viewModel: StoriesViewModel,
    onBack: () -> Unit,
    /** Poslat příběh do chatu: výběr cílů nad prohlížečem (tentýž jako u přeposlání zpráv). */
    onForward: (posterChatId: Long, storyId: Int) -> Unit = { _, _ -> },
    /** Vyměnit médium vlastního příběhu: editor nad prohlížečem s vybranou fotkou nebo videem. */
    onReplaceMedia: (target: StoryEditTarget, path: String, video: Boolean) -> Unit = { _, _, _ -> },
) {
    // Podklad je tmavý v každém motivu, ikony lišt proto světlé (jako prohlížeč médií).
    DarkSystemBars()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val reactionChoices by viewModel.reactionChoices.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val viewers by viewModel.viewers.collectAsStateWithLifecycle()
    val reportWizard by viewModel.report.wizard.collectAsStateWithLifecycle()
    val albumsSheet by viewModel.albums.collectAsStateWithLifecycle()
    val audienceSheet by viewModel.audience.collectAsStateWithLifecycle()
    val captionEdit by viewModel.captionEdit.collectAsStateWithLifecycle()
    val musicEdit by viewModel.musicEdit.collectAsStateWithLifecycle()
    // Hudba k vlastnímu příběhu: systémový výběr zvukových souborů (jako hudba do profilu).
    val musicPicker = rememberAttachmentPicker(
        onPicked = { picked -> picked.firstOrNull()?.let(viewModel::chooseMusic) },
        onError = { },
    )
    val pickingPeople by viewModel.pickingPeople.collectAsStateWithLifecycle()
    val pinned by viewModel.pinned.collectAsStateWithLifecycle()
    val storyVideoSupported = koinInject<StoryVideo>().supported
    val clipboard = koinInject<TextClipboard>()
    val sharer = koinInject<MediaSharer>()
    // Ztlumení platí pro všechna videa až do zavření prohlížeče, jako v oficiální aplikaci.
    var muted by rememberSaveable { mutableStateOf(false) }
    // Nad prohlížečem je jiná obrazovka (editor příběhu): příběh pod ní stojí. Jinak dojel,
    // prohlížeč se zavřel a po uložení nebylo kam se vrátit (ověřeno na emulátoru).
    // collectAsState, ne …WithLifecycle: to by sběr při zastavení vypnulo a změnu nepoznalo.
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val covered = !lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    // Příběh, kterému se vybírá nové médium. **Po dobu výběru příběh stojí**: výběr fotek je
    // panel přes aplikaci, ne celá obrazovka, takže prohlížeč pod ním dál běží — příběh dojel,
    // prohlížeč se zavřel a vybraná fotka pak neměla kam dojít (ověřeno na emulátoru).
    var replaceKey by remember { mutableStateOf<StoryKey?>(null) }
    // Návrat z editoru po výměně média: příběh se dočte znovu (nové soubory). Zrušený výběr
    // nic nevrátí — pauza se po návratu uvolní sama, až by výsledek přišel (příprava fotky trvá).
    LifecycleResumeEffect(viewModel) {
        viewModel.reloadReplaced()
        onPauseOrDispose { }
    }
    val replaceScope = rememberCoroutineScope()
    LifecycleResumeEffect(replaceKey) {
        val pending = replaceKey
        val release = if (pending != null) {
            replaceScope.launch {
                delay(REPLACE_PICK_GRACE_MS)
                if (replaceKey == pending) replaceKey = null
            }
        } else {
            null
        }
        onPauseOrDispose { release?.cancel() }
    }
    val replacePicker = rememberAttachmentPicker(
        onPicked = { picked ->
            val key = replaceKey ?: return@rememberAttachmentPicker
            replaceKey = null
            val target = StoryEditTarget(key.posterChatId, key.storyId, state.pages[key]?.caption.orEmpty())
            when (val first = picked.firstOrNull()) {
                is OutgoingAttachment.Photo -> {
                    viewModel.replacingMedia(key)
                    onReplaceMedia(target, first.path, false)
                }
                // Video převede jen platforma s kodérem (desktop ho nemá).
                is OutgoingAttachment.Video -> if (storyVideoSupported) {
                    viewModel.replacingMedia(key)
                    onReplaceMedia(target, first.path, true)
                }
                else -> Unit
            }
        },
        onError = {},
    )
    pickingPeople?.let { sheet ->
        StoryAudiencePicker(
            title = stringResource(Res.string.story_select_people),
            initial = (sheet.audience as? StoryAudience.Selected)?.userIds.orEmpty().toSet(),
            contactsOnly = false,
            onDone = viewModel::confirmPeople,
            onBack = viewModel::closePeoplePicker,
        )
        return
    }
    val live by viewModel.live.collectAsStateWithLifecycle()
    val currentOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(state.closed) { if (state.closed) currentOnBack() }
    if (state.posters.isEmpty()) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim))
        return
    }

    val pager = rememberPagerState(initialPage = state.poster) { state.posters.size }
    // Tahem vybraný autor do stavu, ťuknutím vybraný (konec příběhů autora) do pageru.
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { viewModel.showPoster(it) }
    }
    LaunchedEffect(state.poster) {
        if (pager.currentPage != state.poster) pager.animateScrollToPage(state.poster)
    }

    val scope = rememberCoroutineScope()
    val dismiss = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    var height by remember { mutableFloatStateOf(1f) }
    val dragState = rememberDraggableState { delta ->
        scope.launch { dismiss.snapTo((dismiss.value + delta).coerceAtLeast(0f)) }
    }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { height = it.height.toFloat().coerceAtLeast(1f) }
            .graphicsLayer { alpha = 1f - (dismiss.value / height * DISMISS_FADE).coerceIn(0f, 0.6f) }
            .background(MaterialTheme.colorScheme.scrim)
            // Lišty a výřez, ne klávesnice: s ní by se příběh zmenšil. Nad klávesnici jde jen
            // lišta s odpovědí (`imePadding` v ní; lišty tu už spotřebované odečte sama).
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            .draggable(
                state = dragState,
                orientation = Orientation.Vertical,
                onDragStarted = { dragging = true },
                onDragStopped = {
                    dragging = false
                    if (dismiss.value > height * DISMISS_THRESHOLD) currentOnBack() else dismiss.animateTo(0f)
                },
            ),
    ) {
        HorizontalPager(
            state = pager,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize().graphicsLayer { translationY = dismiss.value },
        ) { page ->
            val author = state.posters[page]
            val index = state.storyIndex(page)
            val key = state.keyAt(page)
            val active = page == state.poster && pager.settledPage == page && !pager.isScrollInProgress
            val story = key?.let { state.pages[it] }
            // Správa vlastního příběhu v ⋮: jen co TDLib u příběhu dovolí.
            val own = if (key != null && story != null && story.isOwn && story.isAvailable) {
                val isPinned = key.storyId in pinned[key.posterChatId].orEmpty()
                // Obálka jen u videa; editor potřebuje video stažené — dokud není, položka chybí.
                val coverVideo = (story.content as? MessageMedia.Video)?.takeIf { story.canBeEdited }
                val coverPath = coverVideo?.let { (rememberFileState(it.fileId) as? FileState.Ready)?.path }
                OwnStoryMenu(
                    onEditCaption = { viewModel.openCaptionEdit(key) }.takeIf { story.canBeEdited },
                    onEditCover = coverPath?.let { path ->
                        {
                            viewModel.replacingMedia(key)
                            onReplaceMedia(StoryEditTarget(key.posterChatId, key.storyId, story.caption, coverOnly = true), path, true)
                        }
                    },
                    onReplaceMedia = {
                        replaceKey = key
                        replacePicker.pickMedia()
                    }.takeIf { story.canBeEdited },
                    onAudience = { viewModel.openAudience(key) }.takeIf { story.audience != null },
                    onEditMusic = { viewModel.openMusicEdit(key) }.takeIf { story.canBeEdited },
                    hasMusic = story.music != null,
                    onRemoveMusic = { viewModel.removeMusic(key) }.takeIf { story.canBeEdited && story.music != null },
                    onToggleProfile = { viewModel.setOnProfile(key, !story.isOnProfile) }.takeIf { story.canToggleOnProfile },
                    onProfile = story.isOnProfile,
                    // Připnout jde jen příběh, který v profilu je.
                    onTogglePin = { viewModel.setPinned(key, !isPinned) }.takeIf { story.canToggleOnProfile && story.isOnProfile },
                    pinned = isPinned,
                )
            } else {
                null
            }
            // Poslat dál a odkaz: jen co TDLib u příběhu dovolí (`canBeForwarded`, veřejné jméno autora).
            val share = if (key != null && story != null && story.isAvailable && story.canBeForwarded) {
                val link = story.link
                StoryShare(
                    onForward = { onForward(key.posterChatId, key.storyId) },
                    onCopyLink = link?.let {
                        {
                            scope.launch {
                                clipboard.copy(it)
                                if (!clipboard.confirmsCopy) viewModel.showNotice(UiText(Res.string.story_link_copied))
                            }
                        }
                    },
                    onShareLink = link?.let {
                        { if (!sharer.shareText(it)) viewModel.showNotice(UiText(Res.string.invite_links_share_failed)) }
                    },
                )
            } else {
                null
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // Sousední autor se při tahu lehce zmenší — stránky nejsou jedna plocha.
                        val offset = abs(pager.getOffsetDistanceInPages(page)).coerceIn(0f, 1f)
                        val scale = 1f - offset * PAGE_SCALE
                        scaleX = scale
                        scaleY = scale
                    },
                contentAlignment = Alignment.Center,
            ) {
                StoryPage(
                    author = author,
                    index = index,
                    story = story,
                    live = live?.takeIf { it.key == key },
                    liveSupported = viewModel.liveSupported,
                    playback = StoryPlayback(
                        active = active,
                        // Seznam diváků přes příběh — příběh pod ním stojí.
                        paused = dragging || viewers != null || reportWizard != null || albumsSheet != null ||
                            audienceSheet != null || captionEdit != null || musicEdit != null || replaceKey != null || covered,
                        restart = state.restart,
                        muted = muted,
                        onToggleMuted = { muted = !muted },
                    ),
                    reactionChoices = reactionChoices,
                    navigation = StoryNavigation(
                        onNext = viewModel::next,
                        onPrevious = viewModel::previous,
                        onClose = onBack,
                    ),
                    barActions = StoryBarActions(
                        onReact = { reaction -> key?.let { viewModel.react(it, reaction) } },
                        onReply = { text, onResult -> key?.let { viewModel.reply(it, text, onResult) } },
                        onLiveSend = viewModel::sendLiveMessage,
                        onLiveDelete = { message, spam -> viewModel.deleteLiveMessage(message.id, spam) },
                        onDelete = { key?.let(viewModel::delete) },
                        onViewers = { key?.let(viewModel::openViewers) },
                    ),
                    menu = StoryMenu(
                        onToggleHidden = { viewModel.toggleHidden(author.chatId) },
                        onReport = { key?.let(viewModel::reportStory) },
                        onAlbums = { key?.let(viewModel::openAlbums) },
                        own = own,
                        share = share,
                    ),
                )
            }
        }

        audienceSheet?.let { sheet ->
            StoryAudiencePickerSheet(
                sheet = sheet,
                onChoose = viewModel::setAudience,
                onDismiss = viewModel::closeAudience,
                onPickPeople = viewModel::pickPeople,
            )
        }

        musicEdit?.let { edit ->
            StoryMusicSheet(
                edit = edit,
                onPick = musicPicker::pickAudio,
                onRemoveChoice = viewModel::clearMusicChoice,
                onStartChange = viewModel::setMusicStart,
                onSave = viewModel::saveMusic,
                onDismiss = viewModel::closeMusicEdit,
            )
        }

        captionEdit?.let { key ->
            StoryCaptionDialog(
                initial = state.pages[key]?.caption.orEmpty(),
                onConfirm = viewModel::editCaption,
                onDismiss = viewModel::closeCaptionEdit,
            )
        }

        albumsSheet?.let { albums ->
            StoryAlbumsSheet(
                state = albums,
                onToggle = viewModel::toggleAlbum,
                onCreate = viewModel::createAlbum,
                onRename = viewModel::renameAlbum,
                onDelete = viewModel::deleteAlbum,
                onReorder = viewModel::reorderAlbums,
                onOpenAlbumStories = viewModel::openAlbumStories,
                onReorderAlbumStories = viewModel::reorderAlbumStories,
                onCloseAlbumStories = viewModel::closeAlbumStories,
                onDismiss = viewModel::closeAlbums,
            )
        }

        reportWizard?.let { wizard ->
            ReportSheet(
                wizard = wizard,
                onChoose = viewModel.report::choose,
                onSubmitText = viewModel.report::submitText,
                onDismiss = viewModel.report::cancel,
            )
        }

        viewers?.let { opened ->
            StoryViewersSheet(
                state = opened,
                viewCount = state.pages[state.current]?.viewCount,
                onLoadMore = viewModel::loadMoreViewers,
                onDismiss = viewModel::closeViewers,
            )
        }

        StoryNotice(
            notice = notice,
            onShown = viewModel::noticeShown,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = STORY_BAR_HEIGHT + 8.dp),
        )
    }
}

private const val PAGE_SCALE = 0.08f

/** Jak daleko dolů (v podílu výšky) musí tah zajít, aby se prohlížeč zavřel. */
private const val DISMISS_THRESHOLD = 0.18f

/** Jak rychle při zavíracím tahu prosvítá obsah pod prohlížečem. */
private const val DISMISS_FADE = 2.5f

/** Jak dlouho po návratu z výběru fotek čekat na výsledek, než se pauza uvolní (zrušený výběr nic nevrátí). */
private const val REPLACE_PICK_GRACE_MS = 3_000L
