package eu.tintera.plume.tv

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import eu.tintera.plume.video.EnginePhase
import eu.tintera.plume.video.ScrubEvent
import eu.tintera.plume.video.VideoAction
import eu.tintera.plume.video.VideoSession
import eu.tintera.plume.video.VideoState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.media3.ui.PlayerView
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.error_24dp
import eu.tintera.plume.resources.media_video_playback_failed
import eu.tintera.plume.resources.tv_seek_confirm_hint
import eu.tintera.plume.resources.media_video_downloading_whole
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import eu.tintera.plume.ui.components.WatchingVideo
import eu.tintera.plume.ui.model.videoCaption
import org.koin.compose.koinInject

/**
 * Stav obrazovky přehrávače, který platí pro celé sledování (ne pro jedno video): co je otevřené
 * (řada akcí, dialogy) a jestli má box fokus. Stav videa i to, kdy je vidět ovládání, nese
 * session ([TvVideoPlayback.session]).
 */
@Stable
class PlayerUiState {
    /** Řada akcí pod průběhem (šipka dolů) — jediné místo, kde má přehrávač cíle fokusu. */
    var actionsOpen by mutableStateOf(false)
    var choosingQuality by mutableStateOf(false)
    var choosingChapter by mutableStateOf(false)
    var showingCaption by mutableStateOf(false)
    /** Dialog k reklamě nad videem (odkaz jako QR, informace o sponzorovi); `null` = žádný. */
    var adDialog by mutableStateOf<TvAdDialog?>(null)
    var focused by mutableStateOf(false)

    /** OK je stisknuté v přehrávači (ťuknutí se pozná až při puštění, `handlePlayerKey`). */
    var okDown = false

    /** Stisknuté OK přešlo v podržení (zrychlení 2×). */
    var okHeld = false

    /** Otevřený dialog (vlastní okno): fokus si po zavření vrací sám, ovládání zůstává vidět. */
    val dialogOpen: Boolean get() = choosingQuality || choosingChapter || showingCaption || adDialog != null

    /** Otevřené je něco, co ovládání potřebuje (session ho drží vidět, [VideoAction.HoldControls]). */
    val holdsControls: Boolean get() = dialogOpen || actionsOpen

    /**
     * Ovládání (lišta i hlavička) je vidět: podle session, a s otevřeným dialogem nebo řadou
     * akcí hned (session se o držení dozví až z efektu, o snímek později).
     */
    fun chromeVisible(state: VideoState): Boolean = state.controlsVisible || holdsControls
}

/**
 * Přehrávač videa: poskládání částí kolem JEDNOHO boxu s fokusem, který zůstává po celou dobu
 * sledování — videa z fronty se mění v [TvVideoPlayback] a pravidla jednoho videa nese
 * `VideoSession` z `:client:video` (kvalita, načtení, pozice a Rozkoukaná videa, přetáčení).
 * Obrazovka čte její `state` a `progress` a mění je jen povely (`dispatch`).
 *
 * - fokus: [playerFocusTarget] a [PlayerFocusGuard], klávesy: [handlePlayerKey],
 * - vrstvy přes video: hlavička ([PlayerHeader]), lišta ([PlayerControls]) s řadou akcí
 *   ([PlayerActions]), „Pokračuje od…" ([ResumeHint]), odpočet ([UpNextCard]), zmenšené okno
 *   ([MiniPlayerOverlay]); dialogy kvality, kapitol a popisku.
 *
 * Kdy je vidět ovládání, rozhoduje session (`VideoState.controlsVisible`): na televizi zmizí po
 * čtyřech vteřinách přehrávání ([TV_VIDEO_TIMINGS]) a vrátí se s každým stiskem. `MediaSession`
 * dává přehrávač systému — tlačítka médií a karta „Právě hraje" fungují i bez fokusu v aplikaci.
 */
@Composable
fun VideoPlayerScreen(
    playback: TvVideoPlayback,
    /** Zavře přehrávač a otevře chat na zprávě s videem (řeší navigace). */
    onShowInChat: (VideoRequest) -> Unit,
) {
    val engine = playback.engine ?: return
    val session = playback.session ?: return
    // Mění se po povelu nebo události, ne s tiknutím pozice (to je `session.progress`).
    val state by session.state.collectAsState()
    val playing = state.playing
    // Kam vede odpočet dalšího videa; jen cíl, ne uběhlý čas (ten tiká po snímcích).
    val upNext by remember(playback) { playback.upNext.state.map { it.next }.distinctUntilChanged() }.collectAsState(null)
    val ui = remember { PlayerUiState() }
    val firstAction = remember { FocusRequester() }
    val minimized = playback.minimized
    // Zmenšené okno ne: aplikace pod ním se dá procházet a psát.
    if (playing && !minimized) WatchingVideo(koinInject())

    // Nové video z fronty: co bylo otevřené u předchozího, se zavře (fokus jde zpátky na box).
    LaunchedEffect(session) {
        ui.actionsOpen = false
        ui.choosingChapter = false
        ui.showingCaption = false
    }
    // Dohrané video: řada akcí se zavře (vepředu je odpočet dalšího videa, nebo konec).
    LaunchedEffect(state.phase) { if (state.phase == EnginePhase.Ended) ui.actionsOpen = false }
    PlayerFocusGuard(playback, ui, firstAction)

    // Zmenšený přehrávač Zpět nebere: patří aplikaci pod ním (zavře ho navigace, až Zpět nic
    // jiného nechce). Pozdější `BackHandler` mají přednost: odpočet, přetáčení, řada akcí.
    BackHandler(enabled = !minimized) { playback.close() }
    BackHandler(enabled = upNext != null && !minimized) { playback.upNext.cancel() }
    BackHandler(enabled = state.scrub != null) { session.dispatch(VideoAction.Scrub(ScrubEvent.Cancel)) }
    BackHandler(enabled = ui.actionsOpen) { ui.actionsOpen = false }

    // Řada akcí a dialogy drží ovládání vidět (pauza a přetáčení ho drží v session samy).
    val holds = ui.holdsControls
    LaunchedEffect(session, holds) { session.dispatch(VideoAction.HoldControls(holds)) }

    val canChooseQuality = state.quality?.choosable == true
    Box(
        Modifier
            .then(
                if (minimized) {
                    // Okno v pravém dolním rohu, v bezpečných okrajích televize.
                    Modifier
                        .fillMaxSize()
                        .wrapContentSize(Alignment.BottomEnd)
                        .padding(end = SAFE_HORIZONTAL, bottom = SAFE_VERTICAL)
                        .size(MINI_WIDTH, MINI_HEIGHT)
                } else {
                    Modifier.fillMaxSize()
                },
            )
            .background(Color.Black)
            // Zaostřené okno v rohu má prstenec (SurfaceView zaoblení neořízne, proto hranaté).
            .then(if (minimized && ui.focused) Modifier.border(3.dp, Color.White) else Modifier)
            .playerFocusTarget(playback, ui)
            .onPreviewKeyEvent { event -> handlePlayerKey(event, playback, session, ui, canChooseQuality) },
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    // Fokus Androidu nesmí dostat ani on, ani nic v něm (má FOCUS_AFTER_DESCENDANTS):
                    // klávesy pošle `AndroidComposeView` do Compose jen s fokusem na sobě.
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    isFocusable = false
                    isFocusableInTouchMode = false
                    useController = false
                    keepScreenOn = true
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { it.player = engine.player },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )
        if (minimized) {
            MiniPlayerOverlay(focused = ui.focused, progress = session.progress.collectAsState().value.fraction)
        } else {
            PlayerStatusLayer(session, state)
            PlayerChrome(playback, session, state, ui, upNext, firstAction, onShowInChat)
            TvVideoAdCard(playback)
        }
    }
    PlayerDialogs(playback, session, state, ui)
    TvVideoAds(playback, session, state, ui, upNextShown = upNext != null)
}


/** Chyba, nebo čekání (načítání, výměna kvality, stahování celého souboru po neúspěšném streamu). */
@Composable
private fun PlayerStatusLayer(session: VideoSession, state: VideoState) {
    val failure = state.failure
    when {
        // Neprůhledné pozadí: chyba přijde i uprostřed přehrávání (došlo místo) a text přes
        // poslední snímek videa nešel přečíst.
        failure != null -> MessageScreen(
            failure.message?.resolve() ?: stringResource(Res.string.media_video_playback_failed),
            Res.drawable.error_24dp,
            modifier = Modifier.background(Color.Black),
            error = true,
        )
        // Čeká se na celý soubor (stream se nerozběhl): kolik je staženo, ať to není nekonečné kolečko.
        state.downloadingWhole -> {
            val percent by remember(session) { session.progress.map { it.downloadedPercent }.distinctUntilChanged() }.collectAsState(0)
            LoadingScreen(stringResource(Res.string.media_video_downloading_whole, percent))
        }
        // Jen indikátor, jako běžné přehrávače; „Připojování…“ tu vypadalo jako výpadek spojení.
        state.waiting -> LoadingScreen()
    }
}

/**
 * Hlavička (odkud video je), lišta s průběhem a řadou akcí, „Pokračuje od…" a odpočet dalšího
 * videa. Hlavička i lišta se ukazují a schovávají spolu; během odpočtu ustoupí kartě.
 */
@Composable
private fun BoxScope.PlayerChrome(
    playback: TvVideoPlayback,
    session: VideoSession,
    state: VideoState,
    ui: PlayerUiState,
    upNext: VideoRequest?,
    firstAction: FocusRequester,
    onShowInChat: (VideoRequest) -> Unit,
) {
    val request = playback.current ?: return
    val video = session.video
    // Popisek se do dvou řádků v liště nevešel: v řadě akcí je tlačítko Popisek.
    var captionTruncated by remember(session) { mutableStateOf(false) }
    // Popisek zprávy, a když není, název souboru — jen když o videu něco říká (`videoCaption`).
    val caption = videoCaption(request.caption, video.fileName)
    // Odkud video je (chat, odesílatel, den); kapitoly z popisku a storyboard čte session.
    val origin = rememberVideoOrigin(request.chatId, request.messageId)
    val chapters = state.chapters
    val storyboard = rememberTvStoryboard(state.storyboard)
    val failed = state.failure != null
    val chromeVisible = ui.chromeVisible(state) && !failed && upNext == null
    AnimatedVisibility(
        visible = origin != null && chromeVisible,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(300)),
        modifier = Modifier.align(Alignment.TopStart).fillMaxWidth(),
    ) {
        // Přes video tmavý přechod shora.
        Box(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent)))
                .padding(start = SAFE_HORIZONTAL, end = SAFE_HORIZONTAL, top = SAFE_VERTICAL, bottom = 48.dp),
        ) {
            origin?.let { PlayerHeader(it) }
        }
    }
    val seekHint = stringResource(Res.string.tv_seek_confirm_hint)
    AnimatedVisibility(
        visible = chromeVisible,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(300)),
        modifier = Modifier.align(Alignment.BottomCenter),
    ) {
        // Pozice a soubor jen tady, při vidět ovládání: tikají čtyřikrát za vteřinu (a se
        // stahováním) a překreslit mají jen lištu.
        val progress by session.progress.collectAsState()
        val quality = state.quality
        val scrub = state.scrub
        PlayerControls(
            caption = caption,
            playing = state.playing,
            positionMs = scrub?.targetMs ?: progress.positionMs,
            durationMs = progress.durationMs,
            downloaded = downloadedSpan(progress.file),
            chapters = chapters,
            endsAt = endsAtLabel(progress),
            onCaptionTruncated = { captionTruncated = it },
            scrub = scrub?.let { { ScrubPreview(session, state, storyboard, it, seekHint) } },
            actions = if (!ui.actionsOpen) null else {
                {
                    val hasNext = playback.queue.upcoming() != null
                    PlayerActions(
                        firstFocus = firstAction,
                        ad = rememberAdActions(playback, ui),
                        onPrevious = {
                            session.dispatch(VideoAction.Scrub(ScrubEvent.Cancel))
                            playback.previous()
                        },
                        onNext = if (hasNext) { { playback.next() } } else null,
                        speed = state.speed.rate,
                        // Stupně dokola; pamatuje se pro další videa (session, `TvVideoSpeedStore`).
                        onSpeed = { session.dispatch(VideoAction.CycleSpeed) },
                        quality = quality?.playing?.takeIf { quality.choosable }?.let { qualityLabel(it) },
                        onQuality = { ui.choosingQuality = true },
                        onChapters = if (chapters.isEmpty()) null else { { ui.choosingChapter = true } },
                        onCaption = if (!captionTruncated) null else { { ui.showingCaption = true } },
                        onShowInChat = { onShowInChat(request) },
                        // Zmenšení do rohu: zavře, co je v přehrávači otevřené.
                        onMinimize = {
                            ui.actionsOpen = false
                            playback.minimize()
                        },
                    )
                }
            },
        )
    }
    AnimatedVisibility(
        visible = state.resumedFromMs != null && !failed,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(300)),
        // Pod úrovní hlavičky vlevo nahoře, ať se s ní nepřekrývá.
        modifier = Modifier.align(Alignment.TopCenter).padding(top = SAFE_VERTICAL + PLAYER_HEADER_HEIGHT + 16.dp),
    ) {
        // Poslední hodnota i během mizení (stav už nápovědu nemá).
        val resumedFrom = remember(session) { mutableLongStateOf(0L) }
        state.resumedFromMs?.let { resumedFrom.longValue = it }
        ResumeHint(resumedFrom.longValue)
    }
    BoostHint(visible = state.boosting && !failed)
    upNext?.let { next ->
        UpNextCard(next, playback.upNext, Modifier.align(Alignment.BottomEnd).padding(end = SAFE_HORIZONTAL, bottom = SAFE_VERTICAL))
    }
}

/** Výběr kvality, kapitoly a celý popisek. Zavření vrátí fokus přehrávači a zavře řadu akcí. */
@Composable
private fun PlayerDialogs(playback: TvVideoPlayback, session: VideoSession, state: VideoState, ui: PlayerUiState) {
    val request = playback.current ?: return
    val close = {
        ui.choosingQuality = false
        ui.choosingChapter = false
        ui.showingCaption = false
        ui.actionsOpen = false
        session.dispatch(VideoAction.ShowControls)
        runCatching { playback.focus.requestFocus() }
        Unit
    }
    if (ui.choosingChapter) {
        ChaptersDialog(
            chapters = state.chapters,
            current = session.progress.value.chapter,
            onChoose = { chapter ->
                session.dispatch(VideoAction.SeekTo(chapter.startMs))
                close()
            },
            onDismiss = close,
        )
    }
    if (ui.showingCaption) {
        CaptionDialog(videoCaption(request.caption, session.video.fileName), onDismiss = close)
    }
    val quality = state.quality
    if (ui.choosingQuality && quality != null) {
        VideoQualityDialog(
            quality = quality,
            onChoose = { choice ->
                playback.chooseQuality(choice)
                close()
            },
            onDismiss = close,
        )
    }
}
