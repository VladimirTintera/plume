package eu.tintera.plume.features.media

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import eu.tintera.plume.core.video.PictureInPicture
import eu.tintera.plume.video.EnginePhase
import eu.tintera.plume.video.HostCommand
import eu.tintera.plume.video.VideoAction
import eu.tintera.plume.video.VideoKey
import eu.tintera.plume.video.VideoProgress
import eu.tintera.plume.video.VideoState
import eu.tintera.plume.video.VideoTimings
import kotlinx.coroutines.flow.MutableStateFlow
import eu.tintera.plume.resources.media_up_next
import eu.tintera.plume.resources.common_cancel
import eu.tintera.plume.core.ui.BackButton
import kotlinx.datetime.TimeZone
import eu.tintera.plume.core.files.savedFileName
import eu.tintera.plume.core.ui.rememberFileState
import eu.tintera.plume.core.ui.fileDragSupported
import eu.tintera.plume.core.ui.fileDragSource
import eu.tintera.plume.core.ui.DraggedFile
import androidx.compose.ui.input.pointer.PointerType
import eu.tintera.plume.video.VideoQualityChoice
import eu.tintera.plume.core.ui.longPress
import eu.tintera.plume.resources.media_seek_back
import eu.tintera.plume.resources.media_seek_forward
import eu.tintera.plume.resources.media_speed_boost
import eu.tintera.plume.core.video.VideoSource
import eu.tintera.plume.resources.media_video_from_start
import eu.tintera.plume.resources.media_video_resumed
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.material3.IconToggleButton
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import eu.tintera.plume.core.adaptive.rememberTabletopHinge
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.height
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import eu.tintera.plume.core.ui.HideSystemBars
import eu.tintera.plume.core.ui.KeepScreenOn
import eu.tintera.plume.core.ui.statusBarArea
import eu.tintera.plume.core.ui.toggle
import eu.tintera.plume.resources.lock_24dp
import eu.tintera.plume.resources.lock_open_24dp
import eu.tintera.plume.resources.media_lock_controls
import eu.tintera.plume.resources.media_rotate_screen
import eu.tintera.plume.resources.media_unlock_controls
import eu.tintera.plume.resources.screen_rotation_24dp
import androidx.compose.foundation.layout.width
import eu.tintera.plume.core.ui.ScreenBrightness
import eu.tintera.plume.core.ui.rememberScreenBrightness
import eu.tintera.plume.resources.media_volume
import eu.tintera.plume.core.ui.MediaVolume
import eu.tintera.plume.core.ui.rememberMediaVolume
import eu.tintera.plume.resources.light_mode_24dp
import eu.tintera.plume.resources.media_brightness
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.mutableIntStateOf
import eu.tintera.plume.core.ui.tick
import eu.tintera.plume.resources.media_unmute
import eu.tintera.plume.resources.media_mute
import eu.tintera.plume.resources.volume_up_24dp
import eu.tintera.plume.resources.volume_off_24dp
import androidx.compose.material3.IconButton
import eu.tintera.plume.features.conversation.SpeedChip
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import eu.tintera.plume.core.ui.MEDIA_CARD_CORNER
import eu.tintera.plume.core.ui.MediaPageLayout
import eu.tintera.plume.core.ui.aspectRatioOf
import eu.tintera.plume.core.ui.MorphShape
import eu.tintera.plume.core.ui.ShapeMorphs
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.audio.VoicePlayer
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.RemoteImage
import eu.tintera.plume.features.conversation.items.SpoilerOverlay
import eu.tintera.plume.core.ui.photoKey
import eu.tintera.plume.core.ui.sharedNavElement
import eu.tintera.plume.core.video.VideoSurface
import eu.tintera.plume.core.video.rememberVideoPlayer
import eu.tintera.plume.core.video.rememberPictureInPicture
import eu.tintera.plume.resources.picture_in_picture_alt_24dp
import eu.tintera.plume.resources.media_picture_in_picture
import eu.tintera.plume.ui.model.formatDuration
import eu.tintera.plume.resources.Res
import kotlinx.coroutines.flow.Flow
import eu.tintera.plume.resources.media_fullscreen_exit
import eu.tintera.plume.resources.media_fullscreen_enter
import eu.tintera.plume.resources.fullscreen_exit_24dp
import eu.tintera.plume.resources.fullscreen_24dp
import eu.tintera.plume.resources.media_play
import eu.tintera.plume.resources.media_video_download_failed
import eu.tintera.plume.resources.media_video_playback_failed
import androidx.compose.ui.text.style.TextAlign
import eu.tintera.plume.resources.play_arrow_24dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * Stránka prohlížeče s videem.
 *
 * - **V galerii je video jen náhled s tlačítkem přehrání.** Hraje se až na celé obrazovce:
 *   ťuknutí (kamkoli na stránku, nebo na tlačítko) přepne na celou obrazovku a tam se teprve
 *   začne stahovat a přehrávat. Galerie je přehled k listování; video, které se rozehraje samo
 *   pod prstem, do ní nepatří. Návrat do galerie video pozastaví a ukáže zase náhled.
 * - **Stahování začne, až je stránka vybraná na celé obrazovce** — soused složený dopředu
 *   stahovat nemá. Kde to jde, video se streamuje z rozestavěného souboru (session).
 * - **Velký průběh uprostřed jen do rozběhnutí videa**, pak ho vystřídá ovládání a stažený
 *   úsek je vidět na dráze posuvníku ([VideoSeekTrack]).
 * - **Hraje jen vybraná stránka**; odlistování pozastaví, návrat pokračuje.
 * - **Ovládání se schová** během přehrávání (pravidlo session, `VideoTimings.controlsHideMs`).
 *   Ťuknutí na celé obrazovce ho napřed vrátí, a teprve ťuknutí s ovládáním na očích vede
 *   zpátky do galerie. Jinak by se k posuvníku u hrajícího videa nedalo dostat.
 * - **Tah dolů/nahoru zavírá** jako u fotky; vodorovný tah nechává pageru. U videa na celé
 *   obrazovce mění svislý tah v levé půlce jas (viz „Jas tahem").
 * - **Karta jako u fotky** ([MediaPageLayout]): video se zaoblením, popisek pod ní. Ovládání
 *   přehrávače (posuvník, zámek) leží u okrajů stránky, ne na kartě.
 */
@Composable
internal fun VideoPage(
    video: MessageMedia.Video,
    messageId: Long,
    /** Čas v médiu: po načtení skočit sem (ms); nula = od začátku. */
    startMs: Long = 0L,
    caption: String,
    placement: MediaPagePlacement,
    dismissDrag: Animatable<Float, *>,
    gestures: MediaPageGestures,
    /**
     * Smí se přehrávat rozestavěný soubor. U mizejícího média ne: odpočet začíná až se staženým
     * souborem a video nesmí hrát dřív, než běží.
     */
    streaming: Boolean = true,
    /** Spoiler přes video; `null` = nic nezakrývá. Citlivý obsah doplní stránka z videa. */
    spoiler: MediaSpoiler? = null,
    modifier: Modifier = Modifier,
    /** Ztlumení; drží ho prohlížeč, aby platilo pro všechna videa, dokud je otevřený. `null` = bez tlačítka. */
    mute: VideoMute? = null,
    /** Obraz v obraze; `null` = nesmí (mizející médium — mělo by zůstat v aplikaci). */
    pictureInPicture: VideoPictureInPicture? = null,
    /** Ovládání celé obrazovky jako v přehrávači (lišty, zámek, otočení); `null` = bez něj. */
    fullscreen: VideoFullscreen? = null,
    /** Klávesy pro vybrané video ([rememberVideoKeys]). */
    commands: Flow<VideoKey>? = null,
    /** Pamatovat si, kde se přestalo sledovat ([VideoPageMedia.Message.rememberPosition]). */
    rememberPosition: Boolean = false,
    /** Zpráva, ze které video hraje, k pamatované pozici ([VideoPageMedia.Message.positionSource]). */
    positionSource: VideoSource? = null,
    /** Volba kvality v liště; `null` = bez nabídky (hraje se, co vybere automatika). */
    quality: VideoQualitySelection? = null,
    /** Hraje-li vybraná stránka (viz druhé [VideoPage]); prohlížeč podle toho vypíná listování. */
    onPlayingChange: ((Boolean) -> Unit)? = null,
    /** Čas zprávy pro jméno videa taženého z okna ven; `null` = video se ven netáhne. */
    dragSentAt: Int? = null,
) {
    // Ven jde původní soubor, a jen celý stažený — stav se sleduje, nic se kvůli tomu nestahuje.
    val original = rememberFileState(video.fileId.takeIf { dragSentAt != null && fileDragSupported }, download = false)
    val dragOut = if (dragSentAt != null && !spoiler.hidden) {
        {
            (original as? FileState.Ready)?.let { ready ->
                DraggedFile(ready.path, savedFileName(video.fileName, ready.path, dragSentAt, TimeZone.currentSystemDefault()))
            }
        }
    } else {
        null
    }
    VideoPage(
        media = VideoPageMedia.Message(
            video = video,
            messageId = messageId,
            linkStartMs = startMs,
            streaming = streaming,
            rememberPosition = rememberPosition,
            positionSource = positionSource,
        ),
        aspectRatio = aspectRatioOf(video.width, video.height),
        fullscreen = fullscreen,
        commands = commands,
        mute = mute,
        pictureInPicture = pictureInPicture,
        caption = caption,
        placement = placement,
        dismissDrag = dismissDrag,
        gestures = gestures.copy(dragOut = dragOut),
        onPlayingChange = onPlayingChange,
        quality = quality,
        spoiler = spoiler?.copy(sensitive = video.isSensitive),
        modifier = modifier,
        thumbnail = {
            // Náhled drží místo, dokud se video nestáhne; se sdíleným prvkem z bubliny.
            video.thumbnailFileId?.let { thumbnail ->
                RemoteImage(
                    fileId = thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    background = Color.Transparent,
                    modifier = Modifier
                        .fillMaxSize()
                        // Týž tvar jako karta kolem (viz níž); ta se během letu neuplatní.
                        .sharedNavElement(
                            photoKey(messageId),
                            shape = RoundedCornerShape(MEDIA_CARD_CORNER * (1f - placement.immersion())),
                            besidePanes = true,
                        )
                        .spoilerBlur(spoiler),
                )
            }
        },
    )
}

/**
 * Přehrávání videa na stránce carouselu — co přehrát, dodá volající ([VideoPageMedia]): video ze
 * zprávy (stahuje se z TDLib, i streamováním) i sdílený soubor, který už na disku je.
 *
 * Pravidla přehrávání (načítání, kvalita, pozice, přetáčení, rychlost, kdy je vidět ovládání,
 * chyby) má `VideoSession` z `:client:video`, táž jako na televizi ([rememberVideoPageSession]);
 * stránka jen kreslí a převádí gesta a klávesy na povely ([VideoAction]).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun VideoPage(
    media: VideoPageMedia,
    aspectRatio: Float,
    caption: String,
    placement: MediaPagePlacement,
    dismissDrag: Animatable<Float, *>,
    gestures: MediaPageGestures,
    /** Náhled přes celou kartu, dokud se video nepřehrává. */
    thumbnail: @Composable () -> Unit,
    /** Spoiler přes video; `null` = nic nezakrývá. */
    spoiler: MediaSpoiler? = null,
    modifier: Modifier = Modifier,
    /** Ovládání na kartě navíc (✕ a volba režimu ve sdílení); v galerii, na celé obrazovce ne. */
    overlay: @Composable BoxScope.() -> Unit = {},
    /** Ztlumení za běhu; `null` = bez tlačítka a nahlas (náhledy při sdílení a nad polem). */
    mute: VideoMute? = null,
    /**
     * Obraz v obraze: tlačítko v liště a samočinný přechod při odchodu z aplikace, dokud video
     * hraje. Jen v prohlížeči médií (`null` = bez něj) — náhled při sdílení a nad polem je
     * chvilková kontrola.
     */
    pictureInPicture: VideoPictureInPicture? = null,
    /**
     * Celá obrazovka jako v přehrávači: systémové lišty se schovávají spolu s ovládáním, zámek
     * proti dotykům a ruční otočení. Jen v prohlížeči médií; `null` = bez toho (náhledy).
     */
    fullscreen: VideoFullscreen? = null,
    /** Klávesy ([VideoKey]); vyřizuje je jen vybraná stránka na celé obrazovce. */
    commands: Flow<VideoKey>? = null,
    /** Volba kvality (čip v liště s nabídkou); `null` = bez ní (sdílení). */
    quality: VideoQualitySelection? = null,
    /**
     * Ozve se, když vybraná stránka začne nebo přestane hrát. Prohlížeč podle toho vypíná
     * listování — hrající video se nesmí odlistovat nechtěným tahem, pozastavené ano.
     */
    onPlayingChange: ((Boolean) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val voicePlayer = koinInject<VoicePlayer>()
    val isCurrent = placement.isCurrent
    val immersive = placement.immersive
    val immersion = placement.immersion
    val currentDismiss by rememberUpdatedState(gestures.onDismiss)
    // Tah videa ven myší ([MediaPageGestures.dragOut]); kde jde, myš stránku tahem nezavírá.
    val dragOut = gestures.dragOut?.takeIf { fileDragSupported }
    val currentDraggable by rememberUpdatedState(dragOut != null)

    // Hraje (a stahuje se) jen vybraná stránka na celé obrazovce.
    val active = isCurrent && immersive
    val currentTap by rememberUpdatedState(gestures.onTap)
    val currentImmersive by rememberUpdatedState(immersive)

    // Jednou spuštěné video stahuje dál, i když se odlistuje — rozstahované se nezahazuje.
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(active) { if (active) started = true }

    val player = rememberVideoPlayer()
    // Obraz v obraze vzniká až u hrajícího videa; služby platformy ho čtou, až je session chce.
    val pipHolder = remember { mutableStateOf<PictureInPicture?>(null) }
    val currentFullscreen by rememberUpdatedState(fullscreen)
    val host = remember { videoPageHost(pip = { pipHolder.value }, fullscreen = { currentFullscreen }) }
    val session = rememberVideoPageSession(player, media, started, quality?.choice ?: VideoQualityChoice.Auto, host)
    val dispatch: (VideoAction) -> Unit = { action -> session?.dispatch(action) }
    val idleState = remember { MutableStateFlow(VideoState()) }
    val idleProgress = remember { MutableStateFlow(VideoProgress(durationMs = media.video.durationSeconds * 1000L)) }
    val state by (session?.state ?: idleState).collectAsState()
    val played by (session?.progress ?: idleProgress).collectAsState()
    val loaded = state.load.loaded
    val playing = state.playing
    val ended = state.phase == EnginePhase.Ended
    val file = played.file
    // Chyba přehrávače (ne stahování): tlačítko přehrání zkusí zdroj znovu.
    val failed = state.failure != null && file !is FileState.Failed
    // Tah po posuvníku (místo pod prstem) — stav stránky, viz VideoSeekState.
    val seek = remember(session) { VideoSeekState(dispatch) }
    /*
     * Poměr stran podle přehrávače (poměr pixelu, otočení), jakmile ho zná; do té doby z rozměrů
     * ve zprávě. Karta se do skutečného poměru přelije, bez překmitu.
     */
    val targetAspect = state.aspectRatio ?: aspectRatio
    val shownAspect by animateFloatAsState(targetAspect, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "video-aspect")

    // Ztlumení drží session i přes další načtení (výměna kvality), viz VideoAction.SetMuted.
    val muted = mute?.muted == true
    LaunchedEffect(session, muted) { session?.dispatch(VideoAction.SetMuted(muted)) }

    LaunchedEffect(session, loaded, active) {
        if (session == null || !loaded) return@LaunchedEffect
        if (active) {
            // Hrající hlasovka by se s videem prala o reproduktor.
            voicePlayer.stop()
            session.dispatch(VideoAction.Play)
        } else {
            session.dispatch(VideoAction.Pause)
            session.save()
        }
    }

    val currentPlayingChange by rememberUpdatedState(onPlayingChange)
    LaunchedEffect(playing, isCurrent) { if (isCurrent) currentPlayingChange?.invoke(playing) }

    // Otevřená nabídka kvality drží ovládání na očích — se schovanou lištou by zmizela i ona.
    var qualityMenuOpen by remember { mutableStateOf(false) }
    // Na celou obrazovku se přichází s ovládáním na očích; během přehrávání se samo schová.
    LaunchedEffect(immersive, session) { if (immersive) session?.dispatch(VideoAction.ShowControls) }
    val controlsVisible = state.controlsVisible
    val currentControlsVisible by rememberUpdatedState(controlsVisible)

    /*
     * Obraz v obraze jen pro video, které právě hraje na celé obrazovce: parametry PiP platí pro
     * celou aktivitu, takže je smí nastavovat nejvýš jedna stránka. V okénku zůstane jen obraz —
     * ovládání v něm nejde ovládat prstem a zakrylo by půlku záběru.
     */
    val pip = if (pictureInPicture != null && active && loaded) {
        rememberPictureInPicture(
            player = player,
            aspectRatio = targetAspect,
            playing = playing,
            onTogglePlay = { dispatch(VideoAction.TogglePlay) },
            onReturn = pictureInPicture.onReturn,
        )
    } else {
        null
    }
    SideEffect { pipHolder.value = pip }
    val inPip = pip?.active == true
    // Desktop: video odešlo do vlastního okénka, prohlížeč se zavře a dá se psát dál.
    LaunchedEffect(inPip) { if (inPip && pip?.leavesViewer == true) currentDismiss?.invoke() }
    PageOutsideApp(player, session, inPip, active && loaded, leavesApp = pictureInPicture != null, media, caption, fullscreen?.skip)

    // Hrající video nenechá displej zhasnout, ani v okénku obrazu v obraze.
    if (active && playing) KeepScreenOn()

    /*
     * Zámek proti dotykům: video hraje dál, ale tah nezavírá, ťuknutí nepřepíná a ovládání se
     * neukáže — ťuknutí jen vytáhne zamčený zámek, kterým se odemyká. Listování vypíná prohlížeč.
     */
    val locked = fullscreen?.locked == true && active
    // Po dohrání odpočet do dalšího videa (fronta prohlížeče, [rememberUpNextOnEnd]).
    val upNext = rememberUpNextOnEnd(fullscreen?.skip, ended && active && !inPip && !locked)
    val currentLocked by rememberUpdatedState(locked)
    var lockHint by remember { mutableStateOf(false) }
    // Po zamčení se zámek na chvíli ukáže — je vidět, co se stalo a čím se to vrací.
    LaunchedEffect(locked) { lockHint = locked }
    LaunchedEffect(lockHint) {
        if (lockHint) {
            delay(VideoTimings.Default.controlsHideMs)
            lockHint = false
        }
    }
    /*
     * Zpět za zamčení nezavírá, jen ukáže zámek: zámek je proti nechtěným dotykům a tah od okraje
     * je ten nejčastější. `NavigationBackHandler`, ne `BackHandler` — ten by zabil predictive
     * back i odemčenému prohlížeči. Odemčený handler je vypnutý a gesto bere `NavDisplay`.
     */
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = locked,
        onBackCompleted = { lockHint = true },
    )

    /*
     * Systémové lišty jdou pryč spolu s ovládáním a vracejí se s ním (jako YouTube); zamčené
     * video je nechá schované. Tah od okraje je ukáže jen na chvíli.
     */
    if (fullscreen != null && active && loaded && !inPip) {
        HideSystemBars(hidden = locked || !controlsVisible)
    }

    /*
     * Gesta přehrávače: dvojí ťuknutí do levé / pravé půlky skočí o krok session zpět / vpřed
     * (víc ťuknutí rychle za sebou se sčítá), podržení pustí video dvojnásobnou rychlostí, dokud
     * prst leží. Zamčené video je nemá — zámek je právě proti náhodným dotykům.
     */
    val playerGestures = active && loaded && !locked && !inPip && !failed
    val pageHaptics = LocalHapticFeedback.current
    // Kolik se naskákalo a kterým směrem; ukazuje se u okraje, na který se ťuklo.
    var seekShown by remember { mutableLongStateOf(0L) }
    var seekRun by remember { mutableIntStateOf(0) }
    LaunchedEffect(seekRun) {
        if (seekRun > 0) {
            delay(SEEK_HINT_MS)
            seekShown = 0L
        }
    }
    fun seekBy(forward: Boolean) {
        val delta = if (forward) VideoTimings.Default.seekStepMs else -VideoTimings.Default.seekStepMs
        // Opačný směr nebo pauza mezi dvojťuky začne počítat znovu.
        seekShown = if (seekShown != 0L && (seekShown > 0) == forward) seekShown + delta else delta
        seekRun++
        dispatch(VideoAction.SeekBy(if (forward) 1 else -1))
        pageHaptics.tick()
    }
    // Předchozí v pozdější části videa (tlačítko i klávesa).
    fun restart() = dispatch(VideoAction.SeekTo(0))
    val currentSkip by rememberUpdatedState(fullscreen?.skip)
    LaunchedEffect(commands, session, active, loaded, locked) {
        if (commands == null || session == null || !active || !loaded || locked) return@LaunchedEffect
        commands.collect { key ->
            runVideoKey(key, session, currentSkip, ::restart)
        }
    }

    // Dvojklik přepíná celou obrazovku okna (desktop, jako YouTube) místo skoku o 10 s — myší se
    // dvojklikem neposouvá, na to jsou šipky.
    val windowToggle = fullscreen?.onWindowChange != null

    fun startBoost() {
        if (!playing) return
        dispatch(VideoAction.Boost(true))
        dispatch(VideoAction.HideControls)
        pageHaptics.longPress()
    }
    fun stopBoost() = dispatch(VideoAction.Boost(false))

    // Storyboard se stahuje, až video na celé obrazovce opravdu hraje — sousedé a galerie ne.
    val board = rememberStoryboard(media.video.storyboard, load = active && state.hasPlayed)

    /*
     * Jas tahem: svislý tah v levé půlce videa na celé obrazovce (jako MX Player nebo VLC; levá
     * i v RTL, je to zvyk přehrávačů, ne směr čtení). V pravé půlce svislý tah dál zavírá —
     * jinak by se z videa na celé obrazovce gestem nedalo odejít. Jas platí, jen dokud je stránka
     * na celé obrazovce: návrat do galerie, odlistování i zavření ho vrátí (jako YouTube).
     * V obrazu v obraze taky, jas okna by jinak svítil přes celý displej.
     */
    val brightness = if (fullscreen != null && active && loaded && !inPip) rememberScreenBrightness() else null
    val currentBrightness by rememberUpdatedState(brightness)
    /*
     * Hlasitost tahem v PRAVÉ půlce (zase jako MX Player a VLC): systémová hlasitost médií, táž
     * jako tlačítky na boku. Zavírat tahem pak video na celé obrazovce nejde (obě půlky mají
     * svoje), ven vede šipka v liště a zpět. Ztlumené video se zesílením tahem ozve.
     */
    val volume = if (fullscreen != null && active && loaded && !inPip) rememberMediaVolume() else null
    val currentVolume by rememberUpdatedState(volume)
    val currentMute by rememberUpdatedState(mute)
    var volumeShown by remember { mutableStateOf(false) }
    var volumeRun by remember { mutableIntStateOf(0) }
    LaunchedEffect(volumeRun) {
        if (volumeRun > 0) {
            delay(SEEK_HINT_MS)
            volumeShown = false
        }
    }
    val currentPlayerGestures by rememberUpdatedState(playerGestures)
    val currentBoosting by rememberUpdatedState(state.boosting)
    // Ukazatel jasu: během tahu a chvíli po něm.
    var brightnessShown by remember { mutableStateOf(false) }
    var brightnessRun by remember { mutableIntStateOf(0) }
    LaunchedEffect(brightnessRun) {
        if (brightnessRun > 0) {
            delay(SEEK_HINT_MS)
            brightnessShown = false
        }
    }

    /*
     * Skládačka na stole (napůl otevřená, pant vodorovně): video v půlce nad pantem, která stojí,
     * ovládání uprostřed ležící půlky pod ním — jako YouTube nebo Fotky Google na Foldu. Jen na celé
     * obrazovce; v galerii a v obrazu v obraze se nic nemění. Pant je v souřadnicích okna, stránka
     * si svou polohu v okně zapisuje při umístění (posun pageru do strany ji nemění).
     */
    val hinge = rememberTabletopHinge()?.takeIf { immersive && !inPip }
    var pageTop by remember { mutableFloatStateOf(0f) }
    var pageHeight by remember { mutableIntStateOf(0) }
    val tabletopTop = hinge?.let { (it.top - pageTop).roundToInt() }?.takeIf { it in 1 until pageHeight }
    val tabletopBottom = hinge?.let { (it.bottom - pageTop).roundToInt() }?.takeIf { tabletopTop != null }
    val qualityMenu = quality?.let { selection ->
        state.quality?.takeIf { it.choosable }?.let { played ->
            VideoQualityMenu(
                options = played.options,
                choice = selection.choice,
                playing = played.playing,
                autoPick = played.autoPick,
                onChoose = selection.onChoose,
            )
        }
    }

    MediaPageLayout(
        aspectRatio = shownAspect,
        caption = caption,
        reservedTop = placement.reservedTop,
        reservedBottom = placement.reservedBottom,
        immersion = immersion,
        captionAlpha = placement.captionAlpha,
        cardBias = placement.cardBias,
        tabletopSplit = { tabletopTop },
        modifier = modifier
            // Před posunem tahem (`offset` níž), ať se poloha stránky při zavírání tahem nemění.
            .onPlaced { coordinates ->
                if (hinge != null) {
                    pageTop = coordinates.positionInWindow().y
                    pageHeight = coordinates.size.height
                }
            }
            .pointerInput(Unit) {
                // Jen svislý tah (zavírání); vodorovný se nekonzumuje a patří pageru.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (down.type == PointerType.Mouse && currentDraggable) return@awaitEachGesture
                    var vertical: Boolean? = null
                    // Svislý tah v levé půlce videa na celé obrazovce: jas, v pravé hlasitost.
                    var dimming: ScreenBrightness? = null
                    var turning: MediaVolume? = null
                    var travel = Offset.Zero
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        val delta = change.position - change.previousPosition
                        if (vertical == null) {
                            travel += delta
                            if (travel.getDistance() > viewConfiguration.touchSlop) {
                                val upright = !currentLocked && abs(travel.y) > abs(travel.x) && event.changes.size == 1
                                val gesture = upright && currentPlayerGestures && !currentBoosting
                                val left = down.position.x < size.width / 2
                                dimming = currentBrightness?.takeIf { gesture && left }
                                turning = currentVolume?.takeIf { gesture && !left }?.also { it.sync() }
                                vertical = upright && (dimming != null || turning != null || currentDismiss != null)
                            }
                        }
                        if (vertical == true) {
                            val target = dimming
                            val loudness = turning
                            if (target != null) {
                                // Celý rozsah jasu na [BRIGHTNESS_DRAG_SPAN] výšky; nahoru = jasněji.
                                target.set(target.level - delta.y / (size.height * BRIGHTNESS_DRAG_SPAN))
                                brightnessShown = true
                                brightnessRun++
                            } else if (loudness != null) {
                                // Tentýž rozsah jako u jasu; nahoru = hlasitěji.
                                loudness.set(loudness.level - delta.y / (size.height * BRIGHTNESS_DRAG_SPAN))
                                val muteControl = currentMute
                                if (loudness.level > 0f && muteControl?.muted == true) muteControl.onToggle?.invoke()
                                volumeShown = true
                                volumeRun++
                            } else {
                                scope.launch { dismissDrag.snapTo(dismissDrag.value + delta.y) }
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })

                    if (vertical == true && dimming == null && turning == null) {
                        val dismiss = currentDismiss
                        if (dismiss != null && abs(dismissDrag.value) > size.height * DISMISS_THRESHOLD) {
                            dismiss()
                        } else {
                            scope.launch { dismissDrag.animateTo(0f) }
                        }
                    }
                }
            }
            /*
             * Tah přes práh není ťuknutí. `detectTapGestures` ruší ťuknutí jen u SPOTŘEBOVANÉHO
             * pohybu, ne podle vzdálenosti — dokud vodorovný tah bral pager, platilo to samo,
             * jenže video na celé obrazovce se nelistuje a švihnutí do strany pak přepnulo do
             * galerie. Spotřebovává se až ve fázi Final: pager (předek) i posuvník (potomek)
             * mají tah za sebou a ťuknutí pod tímhle modifikátorem zjistí, že bylo zrušené.
             */
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
                    var dragged = false
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!dragged) dragged = (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                        if (dragged) event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(spoiler.hidden, playerGestures, windowToggle, session) {
                val onTapPage: (Offset) -> Unit = {
                    if (spoiler.hidden) {
                        spoiler?.onReveal?.invoke()
                    } else if (currentLocked) {
                        lockHint = !lockHint
                    } else if (currentImmersive && !currentControlsVisible) {
                        dispatch(VideoAction.ShowControls)
                    } else {
                        currentTap()
                    }
                }
                /*
                 * Dvojí ťuknutí a podržení jen u hrajícího videa na celé obrazovce. Detektor
                 * s dvojím ťuknutím čeká s jednoduchým, jestli nepřijde druhé — v galerii by tak
                 * přepnutí na celou obrazovku zbytečně zdrželo.
                 */
                if (!playerGestures && windowToggle && !spoiler.hidden) {
                    detectTapGestures(
                        onTap = onTapPage,
                        onDoubleTap = { if (!currentLocked) dispatch(VideoAction.Host(HostCommand.Fullscreen)) },
                    )
                } else if (!playerGestures) {
                    detectTapGestures(onTap = onTapPage)
                } else {
                    detectTapGestures(
                        onTap = onTapPage,
                        onDoubleTap = { offset ->
                            if (windowToggle) dispatch(VideoAction.Host(HostCommand.Fullscreen)) else seekBy(forward = offset.x >= size.width / 2)
                        },
                        onLongPress = { startBoost() },
                        onPress = {
                            tryAwaitRelease()
                            stopBoost()
                        },
                    )
                }
            }
            /*
             * Posun přes `offset`, ne `graphicsLayer`: nativní view s videem (UIKit na iOS)
             * transformace vrstvy nedostane, jen pozici z layoutu. Čte se ve fázi umístění, takže
             * nic nerekomponuje.
             */
            .offset { IntOffset(0, dismissDrag.value.roundToInt()) },
        /*
         * Ovládání přehrávače patří STRÁNCE, ne kartě: posuvník u spodního a zámek u horního okraje
         * obrazovky, jako VLC, YouTube nebo Fotky Google. Video na výšku nebo čtvercové leží na
         * celé obrazovce uprostřed s černými pruhy a ovládání v kartě viselo přes obraz uprostřed
         * displeje; v pruzích obraz nezakrývá. Na kartě zůstává jen to, co patří k obrazu
         * (tlačítko přehrání, průběh, hlášky uprostřed).
         */
        chrome = {
            Box(Modifier.fillMaxSize()) {
                // Podržení: dokud prst leží, hraje se rychleji — a je to vidět.
                TopHint(visible = state.boosting) {
                    VideoHintPill(text = stringResource(Res.string.media_speed_boost))
                }

                // Jas tahem: kolik teď je, u horního okraje jako zrychlení podržením.
                LevelHint(
                    visible = brightnessShown,
                    level = brightness?.level,
                    icon = { Res.drawable.light_mode_24dp },
                    description = stringResource(Res.string.media_brightness),
                )

                // Hlasitost tahem: na stejném místě jako jas, oba naráz nejdou.
                LevelHint(
                    visible = volumeShown,
                    level = volume?.level,
                    icon = { level -> if (level > 0f) Res.drawable.volume_up_24dp else Res.drawable.volume_off_24dp },
                    description = stringResource(Res.string.media_volume),
                )

                // Posuvník leží u spodního okraje stránky s přechodem do tmava — na světlém záběru
                // by bílý posuvník jinak zmizel.
                AnimatedVisibility(
                    visible = immersive && loaded && controlsVisible && !inPip && !locked,
                    enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                    exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
                    modifier = if (tabletopBottom != null) {
                        // Skládačka na stole: uprostřed ležící půlky pod pantem, obraz nezakrývá.
                        val below = with(LocalDensity.current) { (pageHeight - tabletopBottom).coerceAtLeast(0).toDp() }
                        Modifier
                            .align(Alignment.TopCenter)
                            .offset { IntOffset(0, tabletopBottom) }
                            .height(below)
                            .wrapContentHeight(Alignment.CenterVertically)
                    } else {
                        Modifier.align(Alignment.BottomCenter)
                    },
                ) {
                    BoxWithConstraints(
                        Modifier
                            .fillMaxWidth()
                            .then(
                                // Pod pantem leží ovládání na černé, ne přes obraz — přechod netřeba.
                                if (tabletopBottom != null) {
                                    Modifier
                                } else {
                                    Modifier.background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f)),
                                        ),
                                    )
                                },
                            )
                            /*
                             * Ovládání se ukazuje jen na celé obrazovce, kde karta sahá až ke spodní
                             * hraně displeje. Bez odsazení ležel posuvník v POVINNÉ zóně systémových
                             * gest (na emulátoru Pixel 9 posledních 84 px) a vodorovný tah po něm
                             * přepnul aplikace, místo aby posunul video. Přechod do tmava jde dál
                             * až ke hraně, odsadí se jen obsah.
                             */
                            .windowInsetsPadding(
                                WindowInsets.navigationBars.union(WindowInsets.mandatorySystemGestures)
                                    .only(WindowInsetsSides.Bottom)
                                    // Na šířku leží navigační lišta nebo výřez po straně — lišta jde přes celou šířku stránky.
                                    .union(WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal)),
                            )
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        // Kolik je staženo — dřív zvláštní kroužek v rohu karty, teď na dráze posuvníku.
                        val seekBar: @Composable RowScope.() -> Unit = {
                            VideoSeekBar(
                                seek = seek,
                                positionMs = played.positionMs,
                                durationMs = played.durationMs,
                                buffered = played.buffered,
                                playing = playing,
                                onDrag = { dispatch(VideoAction.ShowControls) },
                            )
                        }
                        val extras: @Composable RowScope.() -> Unit = {
                            qualityMenu?.let { menu ->
                                VideoQualityChip(
                                    menu = menu,
                                    expanded = qualityMenuOpen,
                                    onExpandedChange = { open ->
                                        qualityMenuOpen = open
                                        dispatch(VideoAction.HoldControls(open))
                                    },
                                )
                            }
                            // Rychlost a zvuk za časem, jako u hlasovky; bílé na tmavém přechodu karty.
                            SpeedChip(
                                speed = state.speed,
                                accent = Color.White,
                                onAccent = Color.Black,
                                onClick = {
                                    dispatch(VideoAction.CycleSpeed)
                                    dispatch(VideoAction.ShowControls)
                                },
                            )
                            if (pip?.supported == true) {
                                IconButton(
                                    onClick = { dispatch(VideoAction.Host(HostCommand.EnterPip)) },
                                    colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                                    shapes = IconButtonDefaults.shapes(),
                                ) {
                                    Icon(
                                        painterResource(Res.drawable.picture_in_picture_alt_24dp),
                                        contentDescription = stringResource(Res.string.media_picture_in_picture),
                                    )
                                }
                            }
                            mute?.onToggle?.let { toggle ->
                                IconButton(
                                    onClick = {
                                        toggle()
                                        dispatch(VideoAction.ShowControls)
                                    },
                                    colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                                    shapes = IconButtonDefaults.shapes(),
                                ) {
                                    Icon(
                                        painterResource(if (muted) Res.drawable.volume_off_24dp else Res.drawable.volume_up_24dp),
                                        contentDescription = stringResource(if (muted) Res.string.media_unmute else Res.string.media_mute),
                                    )
                                }
                            }
                        }
                        /*
                         * Na úzké stránce (telefon na výšku) se do jednoho řádku s časy a tlačítky
                         * posuvník nevejde — zbyl by mu palec. Pak má vlastní řádek přes celou šířku
                         * a tlačítka jdou pod něj doprava.
                         */
                        val spacing = Arrangement.spacedBy(12.dp)
                        val width = maxWidth
                        Column {
                            /*
                             * Při tahu po posuvníku snímek z místa pod prstem (storyboard od serveru).
                             * Jede nad posuvníkem s prstem a u okrajů se zastaví, aby nevyjel z karty.
                             */
                            val seeking = seek.fraction
                            if (board != null && seeking != null) {
                                val thumbWidth = STORYBOARD_THUMB_WIDTH.coerceAtMost(width)
                                StoryboardThumb(
                                    storyboard = board,
                                    positionMs = (seeking * played.durationMs).toLong(),
                                    modifier = Modifier
                                        .padding(bottom = 8.dp)
                                        .offset(x = (width - thumbWidth) * seeking)
                                        .size(thumbWidth, thumbWidth * board.tileHeight / board.tileWidth),
                                )
                            }
                            if (width >= VIDEO_CONTROLS_ONE_LINE_WIDTH) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacing) {
                                    seekBar()
                                    extras()
                                }
                            } else {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacing) { seekBar() }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                                ) { extras() }
                            }
                        }
                    }
                }

                val header = fullscreen?.header
                if (fullscreen != null && header != null) {
                    VideoTopControls(
                        visible = immersive && loaded && !inPip && if (locked) lockHint else controlsVisible,
                        header = header,
                        locked = locked,
                        onLockChange = { on ->
                            fullscreen.onLockChange(on)
                            // Odemčení vrací ovládání hned; zamčení ho schová (podmínka `!locked`).
                            if (!on) dispatch(VideoAction.ShowControls)
                        },
                        onRotate = fullscreen.onRotate,
                        window = fullscreen.window,
                        onWindowChange = fullscreen.onWindowChange?.let { { _: Boolean -> dispatch(VideoAction.Host(HostCommand.Fullscreen)) } },
                    )
                }
            }
        },
    ) {
        // Zaoblení se ořezává v layoutu, ne ve vrstvě: nativní view s videem (UIKit) ořez
        // vrstvy nedostane. Na celé obrazovce je nulové, takže přechod se kreslí jen nad náhledem.
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(MEDIA_CARD_CORNER * (1f - immersion())))
                // Tah myší po obrazu vytáhne video ven; ovládání (posuvník, tlačítka) je nad kartou.
                .then(if (dragOut != null) Modifier.fileDragSource(dragOut) else Modifier),
        ) {
            thumbnail()
            // V galerii jen náhled; povrch se složí až na celé obrazovce.
            if (loaded && immersive) {
                VideoSurface(player, Modifier.fillMaxSize())
            }

            /*
             * Velký průběh uprostřed jen DO ROZBĚHNUTÍ videa. U streamovaného videa je načtené
             * hned, jenže přehrávač ještě čeká na data — procento staženého souboru by tam lhalo
             * (hraje se dávno před 100 %), proto se po načtení točí neurčitě. Jakmile video hraje,
             * stažený úsek ukazuje dráha posuvníku ([VideoSeekTrack]) a uprostřed je ovládání.
             */
            if (immersive && started && (!state.hasPlayed || state.load.swapping) && !failed && file !is FileState.Failed) {
                val progress = (file as? FileState.Downloading)?.progress?.takeIf { !loaded && it > 0f }
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(72.dp)
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f), CircleCornerShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (progress == null) {
                        CircularWavyProgressIndicator(color = Color.White, modifier = Modifier.size(48.dp))
                    } else {
                        CircularWavyProgressIndicator(progress = { progress }, color = Color.White, modifier = Modifier.size(48.dp))
                    }
                }
            }
            if (immersive && file is FileState.Failed) {
                Text(
                    text = stringResource(Res.string.media_video_download_failed),
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
            }
            // Chyba přehrávače (ne stahování): pod tlačítkem, které to zkusí znovu.
            if (immersive && failed && file !is FileState.Failed && !inPip) {
                Text(
                    text = stringResource(Res.string.media_video_playback_failed),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(top = IconButtonDefaults.largeContainerSize().height + 48.dp)
                        .padding(horizontal = 24.dp),
                )
            }

            // Skok dvojím ťuknutím: u okraje, na který se ťuklo, kolik se celkem přeskočilo.
            AnimatedVisibility(
                visible = seekShown != 0L && !inPip,
                enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
                modifier = Modifier
                    .align(if (seekShown < 0) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 32.dp),
            ) {
                // Poslední směr drží i během mizení, kdy už je `seekShown` nula.
                var lastSeek by remember { mutableLongStateOf(0L) }
                if (seekShown != 0L) lastSeek = seekShown
                VideoHintPill(
                    text = stringResource(
                        if (lastSeek < 0) Res.string.media_seek_back else Res.string.media_seek_forward,
                        (abs(lastSeek) / 1000).toInt(),
                    ),
                )
            }
            // Pokračuje se z pamatované pozice: říct to a nabídnout začátek (`resumedFromMs`).
            val resumedFrom = state.resumedFromMs
            AnimatedVisibility(
                visible = resumedFrom != null && immersive && !inPip && !locked,
                enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(top = IconButtonDefaults.largeContainerSize().height + 72.dp),
            ) {
                // Drží poslední čas i během mizení, kdy už je `resumedFromMs` pryč.
                var lastResumed by remember { mutableLongStateOf(0L) }
                if (resumedFrom != null) lastResumed = resumedFrom
                VideoActionPill(
                    text = stringResource(Res.string.media_video_resumed, formatDuration((lastResumed / 1000).toInt())),
                    action = stringResource(Res.string.media_video_from_start),
                ) { dispatch(VideoAction.FromBeginning) }
            }
            // Po dohrání odpočet do dalšího videa, na místě „Pokračuje od…" (jedno nastane na
            // začátku, druhé na konci). Zrušení nechá dohrané video stát.
            AnimatedVisibility(
                visible = upNext?.state?.collectAsState()?.value?.running == true && immersive && !inPip && !locked,
                enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
                modifier = Modifier.align(Alignment.Center).padding(top = IconButtonDefaults.largeContainerSize().height + 72.dp),
            ) {
                VideoActionPill(stringResource(Res.string.media_up_next, upNext?.state?.collectAsState()?.value?.remainingSeconds ?: 0), stringResource(Res.string.common_cancel)) { upNext?.cancel() }
            }

            // Tlačítko přehrání v galerii: jen přepne na celou obrazovku, video se spustí tam.
            AnimatedVisibility(
                visible = !immersive && !spoiler.hidden,
                enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
                modifier = Modifier.align(Alignment.Center),
            ) {
                FilledIconButton(
                    onClick = gestures.onEngage,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f),
                        contentColor = Color.White,
                    ),
                    // Klid / připraveno = sušenka, jako pozastavené video na celé obrazovce.
                    shape = MorphShape(ShapeMorphs.Rest, 1f, rotation = ShapeMorphs.REST_ROTATION),
                    modifier = Modifier.size(IconButtonDefaults.largeContainerSize()),
                ) {
                    Icon(
                        painterResource(Res.drawable.play_arrow_24dp),
                        contentDescription = stringResource(Res.string.media_play),
                        modifier = Modifier.size(IconButtonDefaults.largeIconSize),
                    )
                }
            }

            if (spoiler != null) {
                SpoilerOverlay(
                    visible = !spoiler.revealed,
                    modifier = Modifier.fillMaxSize(),
                    sensitive = spoiler.sensitive,
                )
            }

            AnimatedVisibility(
                visible = immersive && loaded && (state.hasPlayed || failed) && !state.load.swapping && controlsVisible && !inPip && !locked,
                enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
                modifier = Modifier.align(Alignment.Center),
            ) {
                VideoCenterControls(
                    playing = playing,
                    ended = ended,
                    onTogglePlay = { dispatch(VideoAction.TogglePlay) },
                    skip = fullscreen?.skip,
                    upNext = upNext,
                    positionMs = { session?.progress?.value?.positionMs ?: 0L },
                    onRestart = ::restart,
                )
            }

            if (!inPip) overlay()
        }
    }
}

/**
 * Ovládání celé obrazovky, které drží prohlížeč, ne stránka: zámek musí vypnout i listování
 * a vynucená orientace má platit i pro další video.
 */
internal class VideoFullscreen(
    val locked: Boolean,
    val onLockChange: (Boolean) -> Unit,
    /** Otočí obrazovku do druhé orientace; `null`, kde ji platforma vynutit neumí. */
    val onRotate: (() -> Unit)?,
    /** Okno je přes celou obrazovku na žádost prohlížeče (desktop). */
    val window: Boolean = false,
    /** Přepne okno přes celou obrazovku; `null`, kde to platforma nemá (telefon). */
    val onWindowChange: ((Boolean) -> Unit)? = null,
    /** Předchozí a Další video u Přehrát; `null` = jiné video kolem není. */
    val skip: VideoSkip? = null,
    /**
     * Šipka zpět a titulek vlevo nahoře; `null` = horní lištu kreslí prohlížeč sám (mizející
     * médium má vlastní s odpočtem) a ovládání celé obrazovky nahoře není vůbec.
     */
    val header: VideoFullscreenHeader? = null,
)

/** Levá část horní lišty videa na celé obrazovce: cesta zpět a co hraje. */
internal class VideoFullscreenHeader(
    /** Zpět z celé obrazovky do galerie — totéž co systémové zpět a Esc. */
    val onBack: () -> Unit,
    /** Odesílatel a čas, jako v liště galerie. */
    val title: @Composable () -> Unit,
)

/**
 * Ztlumení za běhu a tlačítko v liště. Drží ho volající (prohlížeč), ne stránka: ztlumené video
 * by jinak po odlistování na další zase hrálo nahlas.
 */
internal data class VideoMute(
    val muted: Boolean,
    val onToggle: () -> Unit,
)

/** Smí video do obrazu v obraze (tlačítko v liště, samočinný přechod při odchodu z aplikace). */
internal data class VideoPictureInPicture(
    /** Okénko obrazu v obraze se vrací do prohlížeče na téže zprávě v čase (ms); desktop. */
    val onReturn: ((positionMs: Long) -> Unit)? = null,
)

/** Zvolená kvalita a její změna; drží je prohlížeč, aby platily i pro další videa (jako ztlumení). */
@Immutable
internal data class VideoQualitySelection(
    val choice: VideoQualityChoice,
    val onChoose: (VideoQualityChoice) -> Unit,
)

/**
 * Horní lišta videa na celé obrazovce: vlevo šipka zpět a titulek, vpravo akce (otočení, celá
 * obrazovka okna, zámek) — rozložení jako YouTube nebo Fotky Google. Časová osa a ovládání
 * přehrávání jsou dole.
 *
 * - **Dřív tu byl jen zámek a otočení vlevo** a cesta ven nebyla vidět vůbec: lišta galerie se na
 *   celé obrazovce schová a do galerie vedlo jen ťuknutí na obraz.
 * - **Zamčené video ukazuje jen zámek**, vyplněný, na TÉMŽE místě vpravo: ťuknutí kamkoli ho
 *   vytáhne, ťuknutí na něj odemkne. Stav nese výplň, ne jen tvar ikony. Zpět ani titulek za
 *   zamčení nejsou — zámek je proti nechtěným dotykům.
 * - **Dole místo není**: čas, posuvník, rychlost, obraz v obraze a zvuk. S dalšími tlačítky by
 *   posuvníku na telefonu na výšku zbyl palec.
 * - **Lišta ustupuje stavové liště, výřezu a navigační liště, jen kam stránka opravdu sahá**
 *   (insety samy nevědí, kde prvek leží, takže se porovnávají s polohou v okně), na obou
 *   stranách — naležato bývá výřez vlevo a navigační lišta vpravo.
 *   Bere se místo lišty i schované ([statusBarArea]): vrací se spolu s ovládáním a tlačítka by
 *   jinak během jejího vyjetí poskočila.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BoxScope.VideoTopControls(
    visible: Boolean,
    header: VideoFullscreenHeader,
    locked: Boolean,
    onLockChange: (Boolean) -> Unit,
    onRotate: (() -> Unit)?,
    window: Boolean,
    onWindowChange: ((Boolean) -> Unit)?,
) {
    val density = LocalDensity.current
    val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val safe = statusBarArea()
        .union(WindowInsets.displayCutout)
        .union(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
    var insetTop by remember { mutableFloatStateOf(0f) }
    var insetLeft by remember { mutableFloatStateOf(0f) }
    var insetRight by remember { mutableFloatStateOf(0f) }
    val haptics = LocalHapticFeedback.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
        exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
        modifier = Modifier
            .align(Alignment.TopStart)
            .fillMaxWidth()
            .onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInWindow()
                val windowWidth = coordinates.findRootCoordinates().size.width
                insetTop = (safe.getTop(density) - bounds.top).coerceAtLeast(0f)
                insetLeft = (safe.getLeft(density, LayoutDirection.Ltr) - bounds.left).coerceAtLeast(0f)
                insetRight = (safe.getRight(density, LayoutDirection.Ltr) - (windowWidth - bounds.right)).coerceAtLeast(0f)
            },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f), Color.Transparent),
                    ),
                )
                .padding(
                    start = with(density) { (if (ltr) insetLeft else insetRight).toDp() },
                    end = with(density) { (if (ltr) insetRight else insetLeft).toDp() },
                    top = with(density) { insetTop.toDp() },
                )
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!locked) {
                BackButton(onClick = header.onBack, colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White))
                Box(Modifier.weight(1f).padding(start = 4.dp, end = 8.dp)) { header.title() }
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (onRotate != null && !locked) {
                IconButton(
                    onClick = onRotate,
                    colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(
                        painterResource(Res.drawable.screen_rotation_24dp),
                        contentDescription = stringResource(Res.string.media_rotate_screen),
                    )
                }
            }
            if (onWindowChange != null && !locked) {
                IconButton(
                    onClick = { onWindowChange(!window) },
                    colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(
                        painterResource(if (window) Res.drawable.fullscreen_exit_24dp else Res.drawable.fullscreen_24dp),
                        contentDescription = stringResource(if (window) Res.string.media_fullscreen_exit else Res.string.media_fullscreen_enter),
                    )
                }
            }
            IconToggleButton(
                checked = locked,
                onCheckedChange = { on ->
                    haptics.toggle(on)
                    onLockChange(on)
                },
                colors = IconButtonDefaults.iconToggleButtonColors(
                    contentColor = Color.White,
                    checkedContainerColor = Color.White,
                    checkedContentColor = Color.Black,
                ),
                shapes = IconButtonDefaults.toggleableShapes(),
            ) {
                Icon(
                    painterResource(if (locked) Res.drawable.lock_24dp else Res.drawable.lock_open_24dp),
                    contentDescription = stringResource(if (locked) Res.string.media_unlock_controls else Res.string.media_lock_controls),
                )
            }
        }
    }
}

private val CircleCornerShape = androidx.compose.foundation.shape.CircleShape

private const val SEEK_HINT_MS = 800L

/** Jakou část výšky stránky projede prst od tmy po plný jas. */
private const val BRIGHTNESS_DRAG_SPAN = 0.6f

/** Šířka náhledu snímku nad posuvníkem; výška podle dlaždice. */
private val STORYBOARD_THUMB_WIDTH = 160.dp

/**
 * Od jaké šířky stránky se posuvník vejde do jednoho řádku s časy a tlačítky. Časy, rychlost,
 * obraz v obraze a zvuk zaberou kolem 320 dp; posuvníku má zbýt aspoň půlka telefonu.
 */
private val VIDEO_CONTROLS_ONE_LINE_WIDTH = 480.dp
