package eu.tintera.plume.features.calls

import eu.tintera.plume.resources.locked_chat_notification_title
import androidx.compose.runtime.collectAsState
import eu.tintera.plume.core.lock.LockedChatsSession
import eu.tintera.plume.core.ui.rememberRestoringScrollState
import eu.tintera.plume.resources.call_busy_other_account_ok
import eu.tintera.plume.resources.call_busy_other_account_text
import eu.tintera.plume.resources.call_busy_other_account
import eu.tintera.plume.core.accounts.LocalAccount
import eu.tintera.plume.core.accounts.Accounts
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.AnimatedContent
import eu.tintera.plume.resources.videocam_off_24dp
import eu.tintera.plume.resources.mic_off_24dp
import eu.tintera.plume.core.ui.ShapeMorphs
import eu.tintera.plume.core.ui.MorphShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.runtime.derivedStateOf
import androidx.compose.animation.core.LinearEasing
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import eu.tintera.plume.core.adaptive.ContentWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.calls.CallVideo
import eu.tintera.plume.core.calls.rememberCallPictureInPicture
import androidx.compose.runtime.mutableFloatStateOf
import eu.tintera.plume.core.calls.CallVideoSource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import eu.tintera.plume.resources.call_camera
import eu.tintera.plume.resources.call_switch_camera
import eu.tintera.plume.resources.call_share_screen
import eu.tintera.plume.resources.cameraswitch_24dp
import eu.tintera.plume.resources.screen_share_24dp
import eu.tintera.plume.resources.videocam_24dp
import eu.tintera.plume.resources.video_call_incoming
import eu.tintera.plume.core.calls.CallRequests
import eu.tintera.plume.core.calls.PointerOverlayAsk
import eu.tintera.plume.core.calls.rememberCallCameraGranted
import eu.tintera.plume.core.calls.rememberCallCameraPermission
import eu.tintera.plume.core.calls.rememberCallMicrophonePermission
import eu.tintera.plume.core.calls.rememberPointerOverlayPermission
import eu.tintera.plume.core.calls.rememberScreenSharePermission
import org.jetbrains.compose.resources.DrawableResource
import eu.tintera.plume.resources.call_output_bluetooth
import eu.tintera.plume.resources.call_output_headset
import eu.tintera.plume.resources.call_output_phone
import eu.tintera.plume.resources.call_audio_output
import eu.tintera.plume.resources.bluetooth_24dp
import eu.tintera.plume.resources.headphones_24dp
import eu.tintera.plume.resources.smartphone_24dp
import eu.tintera.plume.resources.check_24dp
import eu.tintera.plume.core.ui.MenuAction
import eu.tintera.plume.core.ui.ExpressiveMenu
import eu.tintera.plume.core.calls.CallAudioOutput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import eu.tintera.plume.core.adaptive.rememberTabletopHinge
import kotlin.math.roundToInt
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.BoxScope
import eu.tintera.plume.core.telegram.ActiveCall
import eu.tintera.plume.core.telegram.CallPhase
import eu.tintera.plume.core.telegram.CallRepository
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.core.ui.HideSystemBars
import eu.tintera.plume.core.ui.statusBarArea
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.ui.model.formatDuration
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.call_24dp
import eu.tintera.plume.resources.call_answer
import eu.tintera.plume.resources.call_bar_calling
import eu.tintera.plume.resources.call_bar_ringing
import eu.tintera.plume.resources.call_bar_connecting
import eu.tintera.plume.resources.call_on_hold
import eu.tintera.plume.resources.call_resume
import eu.tintera.plume.resources.call_waiting_for_network
import eu.tintera.plume.resources.call_bar_ended
import eu.tintera.plume.resources.call_bar_dropped
import eu.tintera.plume.resources.call_bar_failed
import eu.tintera.plume.resources.call_emojis_hint
import eu.tintera.plume.resources.call_hang_up
import eu.tintera.plume.resources.call_incoming
import eu.tintera.plume.resources.call_minimize
import eu.tintera.plume.resources.call_mute
import eu.tintera.plume.resources.call_pointer_hint
import eu.tintera.plume.resources.call_pointer_permission_allow
import eu.tintera.plume.resources.call_pointer_permission_skip
import eu.tintera.plume.resources.call_pointer_permission_text
import eu.tintera.plume.resources.call_pointer_permission_title
import eu.tintera.plume.resources.call_speaker
import eu.tintera.plume.resources.keyboard_arrow_down_24dp
import eu.tintera.plume.resources.mic_24dp
import eu.tintera.plume.resources.notification_call_decline
import eu.tintera.plume.resources.volume_up_24dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.call_failed_microphone
import eu.tintera.plume.resources.call_failed_camera
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import kotlin.time.Clock

private val logger = Logger.withTag("CallOverlay")

/**
 * Probíhající hovor nad celou aplikací: nový hovor se ukáže přes celou obrazovku, zmenšit jde
 * do pruhu nahoře (šipka, nebo Zpět) a pruh ji zase otevře. Tak hovor přežije přechody mezi
 * obrazovkami a dá se během něj psát.
 *
 * Vyřizuje i požadavky z notifikace ([CallRequests]): „Přijmout" (po dotazu na mikrofon)
 * a ťuknutí / celoobrazovkovou výzvu, která obrazovku hovoru znovu rozbalí.
 */
@Composable
fun CallOverlay(
    modifier: Modifier = Modifier,
    /**
     * Výška zmenšeného pruhu i se stavovou lištou, 0 = pruh není (žádný hovor, celá obrazovka,
     * okénko). Shell o ni obsah odsune, aby pruh neležel přes hlavičku a šipku zpět.
     */
    onBarHeight: (Int) -> Unit = {},
) {
    val calls = koinInject<CallRepository>()
    val requests = koinInject<CallRequests>()
    val call by calls.active.collectAsStateWithLifecycle()
    val answer by requests.answer.collectAsStateWithLifecycle()
    val show by requests.show.collectAsStateWithLifecycle()
    val accept = rememberAcceptCall(calls)
    val scope = rememberCoroutineScope()

    // Zvonící videohovor: náhled vlastní kamery, jen když už je povolená — kvůli zvonění se
    // systém na kameru neptá, dotaz přijde až s „Přijmout". Zastaví ho repository (přijetí bez
    // kamery, odmítnutí, konec) a odchod obrazovky hovoru z kompozice.
    val cameraGranted = rememberCallCameraGranted()
    val ringingVideo = call?.takeIf { it.phase == CallPhase.Ringing && it.isVideo }?.id
    DisposableEffect(ringingVideo, cameraGranted) {
        if (ringingVideo != null && cameraGranted) calls.previewCamera(true)
        onDispose { if (ringingVideo != null) calls.previewCamera(false) }
    }

    LaunchedEffect(answer, call?.id, call?.phase) {
        val callId = answer ?: return@LaunchedEffect
        val ringing = call?.takeIf { it.id == callId && it.phase == CallPhase.Ringing } ?: return@LaunchedEffect
        requests.consumeAnswer(callId)
        accept(ringing)
    }

    val current = call ?: return
    // Poměr stran obrazu protistrany — tvar okénka obrazu v obraze. Do prvního snímku na výšku.
    var remoteAspect by remember(current.id) { mutableFloatStateOf(PORTRAIT_ASPECT) }
    val video = !current.phase.ended && (current.remoteVideo || current.camera)
    val pip = rememberCallPictureInPicture(
        enabled = video,
        aspectRatio = if (current.remoteVideo) remoteAspect else PORTRAIT_ASPECT,
        muted = current.muted,
        onToggleMute = { calls.setMuted(!current.muted) },
        onHangUp = { scope.launch { calls.hangUp() } },
        // Zavřené okénko: hovor běží dál na pozadí, ale obraz z kamery by šel ven, aniž by
        // o něm uživatel věděl. Kamera se vypne, po návratu do aplikace jde zapnout znovu.
        onDismissed = { if (current.camera) calls.setCamera(false) },
    )
    if (pip.active) {
        CallPictureInPictureContent(current, modifier)
        return
    }
    // V okénku je něco jiného (video z prohlížeče): pruh hovoru by ležel přes něj.
    if (pip.elsewhere) return
    // Nový hovor (i nové „ukaž hovor" z notifikace) se otevírá přes celou obrazovku.
    var expanded by rememberSaveable(current.id, show) { mutableStateOf(true) }
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    AnimatedContent(
        targetState = expanded,
        transitionSpec = { fadeIn(effects) togetherWith fadeOut(effects) },
        modifier = modifier,
        label = "call-overlay",
    ) { full ->
        if (full) {
            CallScreen(current, calls, remoteAspect, onMinimize = { expanded = false }, onRemoteAspect = { remoteAspect = it })
        } else {
            CallBar(current, calls, onExpand = { expanded = true }, onHeight = onBarHeight)
        }
    }
}

/**
 * Jméno a fotka protějšku (soukromý chat má id uživatele). Zamčený chat (`LockedChats`) se
 * dokud nejsou zamčené chaty odemčené, jmenuje jen „Zamčený chat" a fotku nemá — obrazovka
 * hovoru leží přes celou aplikaci, i přes seznam chatů.
 */
@Composable
internal fun rememberPeer(userId: Long): Pair<String, Int?> {
    val chats = koinInject<ChatRepository>()
    val session = koinInject<LockedChatsSession>()
    val locked by chats.lockedChatIds.collectAsState()
    val unlocked by session.unlocked.collectAsState()
    var peer by remember(userId) { mutableStateOf("" to null as Int?) }
    LaunchedEffect(userId) {
        chats.summaries(listOf(userId)).firstOrNull()?.let { peer = it.title to it.avatarFileId }
    }
    if (userId in locked && !unlocked) return stringResource(Res.string.locked_chat_notification_title) to null
    return peer
}

/** Stav slovy, u běžícího hovoru čas od spojení. */
@Composable
internal fun callStatus(call: ActiveCall): String {
    var now by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }
    LaunchedEffect(call.connectedAt) {
        while (call.connectedAt != null) {
            now = Clock.System.now().toEpochMilliseconds()
            delay(500)
        }
    }
    // Konkrétní důvod (soukromí, omezení počtu hovorů, oprávnění) říká víc než obecný stav.
    call.failure?.let { return it.resolve() }
    return when (call.phase) {
        CallPhase.Ringing -> stringResource(if (call.isVideo) Res.string.video_call_incoming else Res.string.call_incoming)
        CallPhase.Calling -> stringResource(if (call.received) Res.string.call_bar_ringing else Res.string.call_bar_calling)
        CallPhase.Connecting, CallPhase.Active -> when {
            // Systém dal přednost jinému hovoru (GSM) — zvuk neteče.
            call.held -> stringResource(Res.string.call_on_hold)
            // Výpadek sítě (přepnutí Wi-Fi a dat): čas by běžel, i když nic neteče.
            call.networkLost -> stringResource(Res.string.call_waiting_for_network)
            call.phase == CallPhase.Connecting -> stringResource(Res.string.call_bar_connecting)
            else -> formatDuration(((now - (call.connectedAt ?: now)) / 1000).toInt())
        }
        CallPhase.Ended -> stringResource(Res.string.call_bar_ended)
        // Spojený hovor, který spadl (síť se do 20 s nevrátila), se „nespojil" neříká.
        CallPhase.Failed -> stringResource(if (call.connectedAt != null) Res.string.call_bar_dropped else Res.string.call_bar_failed)
    }
}

private val CallPhase.ended get() = this == CallPhase.Ended || this == CallPhase.Failed

@Composable
private fun CallScreen(
    call: ActiveCall,
    calls: CallRepository,
    remoteAspect: Float,
    onMinimize: () -> Unit,
    onRemoteAspect: (Float) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val accept = rememberAcceptCall(calls)
    val cameraPermission = rememberCallCameraPermission()
    val screenShare = rememberScreenSharePermission()?.takeIf { calls.supportsScreenSharing }
    val (name, avatarFileId) = rememberPeer(call.userId)
    // Zpět hovor neukončí, jen ho zmenší — jako u telefonu.
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = true,
        onBackCompleted = onMinimize,
    )
    val ongoing = !call.phase.ended
    // Přes celou plochu obraz protistrany, a když ho není, náš náhled; v rohu náš vedle jejího.
    val full = when {
        ongoing && call.remoteVideo -> CallVideoSource.Remote
        // Bez náhledu před spojením (desktop) by místo fotky zbyla prázdná plocha.
        ongoing && call.camera && (calls.previewsBeforeConnect || call.connectedAt != null) -> CallVideoSource.Local
        // Zvonící videohovor: náhled vlastní kamery za tlačítky Přijmout / Odmítnout.
        call.phase == CallPhase.Ringing && call.preview -> CallVideoSource.Local
        else -> null
    }
    val corner = CallVideoSource.Local.takeIf { full == CallVideoSource.Remote && call.camera }
    /*
     * Skládačka na stole (napůl otevřená, pant vodorovně): obraz nebo fotka v horní půlce, která
     * stojí, jméno a tlačítka v ležící dolní — jako videohovor na Foldu v Meet. Pant je
     * v souřadnicích okna, obrazovka hovoru si svou polohu v okně zapisuje při umístění.
     */
    val hinge = rememberTabletopHinge()
    var screenTop by remember { mutableFloatStateOf(0f) }
    var screenHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val tabletop = hinge?.let { h ->
        val top = (h.top - screenTop).roundToInt()
        val bottom = (h.bottom - screenTop).roundToInt()
        with(density) { TabletopSplit(top.toDp(), bottom.toDp()) }.takeIf { top in 1 until screenHeight }
    }
    // Na obrazu by text i popisky splynuly; stojí proto na průsvitné ploše. Na stole leží
    // ovládání pod obrazem, ne přes něj.
    val veil = if (full != null && tabletop == null) MaterialTheme.colorScheme.surface.copy(alpha = VEIL_ALPHA) else Color.Transparent
    // Přes obraz spojeného hovoru ovládání po chvíli zmizí a ťuknutí ho vrátí (viz [rememberCallControls]).
    // Na stole obraz nezakrývá, takže zůstává.
    val controls = rememberCallControls(autoHide = full != null && tabletop == null && call.phase == CallPhase.Active && !call.held)
    // Se schovaným ovládáním i bez systémových lišt: přes obraz (hlavně sdílenou obrazovku
    // protistrany, která má vlastní stavový řádek) by jinak ležely dvě lišty přes sebe.
    // Ťuknutí vrátí ovládání i lišty.
    HideSystemBars(hidden = !controls.visible)
    // Sdílená obrazovka protistrany: celá (okraje jsou důležité, hlavně pro ukazovátko)
    // a vždycky POD místem stavového řádku. Má svůj vlastní a ten náš by ležel přes něj —
    // i tam, kde ho schovat nejde (Pixel 5 s Androidem 14 ho za hovoru drží vynuceně
    // a aplikaci přitom hlásí, že je schovaný, takže se to poznat nedá).
    val remoteScreen = full == CallVideoSource.Remote && call.remoteScreen
    // Protistrana sdílí obrazovku a umí ukázat ukazovátko: podržením se na ni ukazuje.
    val pointing = full == CallVideoSource.Remote && call.remoteScreen && call.remotePointer
    val pointer = remember { CallPointerState() }
    // Sdílení obrazovky: napřed (jednou za běh) nabídnout oprávnění pro ukazovátko protistrany.
    val overlay = rememberPointerOverlayPermission()
    var askOverlay by remember { mutableStateOf(false) }
    val startSharing = { screenShare?.request { granted -> if (granted) calls.setScreenSharing(true) } }
    // Podržení a tlačítka hovoru: pod fotkou, nebo na šířku vpravo vedle ní.
    val controlPanel: @Composable ColumnScope.() -> Unit = {
        if (call.held && ongoing) {
            // Po GSM hovoru systém hovor sám nevrátí; bez tlačítka by zůstal viset podržený.
            Button(onClick = { scope.launch { calls.resume() } }, modifier = Modifier.padding(bottom = 24.dp), shapes = ButtonDefaults.shapes()) {
                Text(stringResource(Res.string.call_resume))
            }
        }
        CallControlsVisibility(controls.visible) {
            Surface(color = veil, shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth()) {
                when {
                    call.phase == CallPhase.Ringing -> Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                        LabeledButton(stringResource(Res.string.notification_call_decline)) {
                            HangUpButton(stringResource(Res.string.notification_call_decline)) { scope.launch { calls.hangUp() } }
                        }
                        // Odmítnout se zprávou — vlastní funkce, obrazovka hovoru je i tak dlouhá.
                        CallQuickReplyButton(call, calls)
                        LabeledButton(stringResource(Res.string.call_answer)) {
                            FilledIconButton(
                                onClick = { accept(call) },
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(IconButtonDefaults.largeContainerSize()),
                            ) {
                                Icon(
                                    painterResource(if (call.isVideo) Res.drawable.videocam_24dp else Res.drawable.call_24dp),
                                    contentDescription = stringResource(Res.string.call_answer),
                                    modifier = Modifier.size(IconButtonDefaults.largeIconSize),
                                )
                            }
                        }
                    }
                    ongoing -> Row(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                        // Jediný výstup (desktop: vybírá systém) není co přepínat.
                        if (call.outputs.size > 1) AudioOutputButton(call.outputs, call.output, calls::setOutput, Modifier.weight(1f))
                        if (calls.supportsVideo) LabeledButton(stringResource(Res.string.call_camera), Modifier.weight(1f)) {
                            FilledIconToggleButton(
                                checked = call.camera,
                                onCheckedChange = { on ->
                                    if (!on) {
                                        calls.setCamera(false)
                                    } else {
                                        cameraPermission.request { granted -> if (granted) calls.setCamera(true) }
                                    }
                                },
                                shapes = IconButtonDefaults.toggleableShapes(),
                                modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
                            ) {
                                // Stav nese i ikona, ne jen barva a tvar: přeškrtnutá kamera = protějšek nás nevidí.
                                Icon(
                                    painterResource(if (call.camera) Res.drawable.videocam_24dp else Res.drawable.videocam_off_24dp),
                                    contentDescription = stringResource(Res.string.call_camera),
                                    modifier = Modifier.size(IconButtonDefaults.mediumIconSize),
                                )
                            }
                        }
                        LabeledButton(stringResource(Res.string.call_mute), Modifier.weight(1f)) {
                            FilledIconToggleButton(
                                checked = call.muted,
                                onCheckedChange = calls::setMuted,
                                shapes = IconButtonDefaults.toggleableShapes(),
                                modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
                            ) {
                                // Ztlumený = přeškrtnutý mikrofon, jako v systémovém vytáčení.
                                Icon(
                                    painterResource(if (call.muted) Res.drawable.mic_off_24dp else Res.drawable.mic_24dp),
                                    contentDescription = stringResource(Res.string.call_mute),
                                    modifier = Modifier.size(IconButtonDefaults.mediumIconSize),
                                )
                            }
                        }
                        LabeledButton(stringResource(Res.string.call_hang_up), Modifier.weight(1f)) {
                            HangUpButton(stringResource(Res.string.call_hang_up), large = false, wide = true) { scope.launch { calls.hangUp() } }
                        }
                    }
                    // Konec: ovládání zmizí, plocha pod ním taky.
                    else -> Unit
                }
            }
        }
    }
    // Zmenšit, sdílení obrazovky a přepnutí kamery nahoře; stejné v každém rozvržení.
    val topBar: @Composable ColumnScope.() -> Unit = {
        CallControlsVisibility(controls.visible) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                FilledTonalIconButton(onClick = onMinimize, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(Res.drawable.keyboard_arrow_down_24dp), contentDescription = stringResource(Res.string.call_minimize))
                }
                Spacer(Modifier.weight(1f))
                // Sdílení obrazovky jen ve spojeném hovoru: posílá se místo kamery.
                if (screenShare != null && call.phase == CallPhase.Active) {
                    FilledTonalIconToggleButton(
                        checked = call.screenSharing,
                        onCheckedChange = { on ->
                            if (!on) {
                                calls.setScreenSharing(false)
                            } else if (overlay != null && !overlay.granted && !PointerOverlayAsk.asked) {
                                askOverlay = true
                            } else {
                                startSharing()
                            }
                        },
                        shapes = IconButtonDefaults.toggleableShapes(),
                    ) {
                        Icon(painterResource(Res.drawable.screen_share_24dp), contentDescription = stringResource(Res.string.call_share_screen))
                    }
                }
                if (ongoing && call.camera && calls.canSwitchCamera) {
                    FilledTonalIconButton(onClick = calls::switchCamera, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(Res.drawable.cameraswitch_24dp), contentDescription = stringResource(Res.string.call_switch_camera))
                    }
                }
            }
        }
    }
    // Obraz přes celou plochu (nebo přes horní půlku na stole) i s ukazovátkem.
    val fullVideo: @Composable (CallVideoSource) -> Unit = { source ->
        // Ukazovátko patří přímo na obraz: souřadnice se počítají z jeho plochy, i když
        // je posunutý pod stavový řádek. Jako potomek dostane dotyk dřív než `clickable`
        // ovládání na ploše kolem, takže podržení ovládání nepřepne.
        Box(
            Modifier
                .fillMaxSize()
                .then(if (remoteScreen) Modifier.windowInsetsPadding(statusBarArea()) else Modifier)
                .callPointer(pointing, remoteAspect, fit = remoteScreen, pointer) { x, y, down -> calls.sendPointer(x, y, down) },
        ) {
            CallVideo(
                source,
                mirror = source == CallVideoSource.Local && call.frontCamera,
                modifier = Modifier.fillMaxSize(),
                fit = remoteScreen,
                onAspectRatio = { if (source == CallVideoSource.Remote) onRemoteAspect(it) },
            )
            CallPointerFinger(pointer)
        }
    }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxSize().onPlaced { coordinates ->
            if (hinge != null) {
                screenTop = coordinates.positionInWindow().y
                screenHeight = coordinates.size.height
            }
        },
    ) {
        if (tabletop != null) {
            TabletopCallLayout(
                split = tabletop,
                modifier = Modifier.then(controls.modifier),
                top = {
                    full?.let { fullVideo(it) }
                    Column(
                        Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                            .padding(16.dp),
                    ) {
                        topBar()
                        if (full == null) {
                            BoxWithConstraints(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).fillMaxWidth()) {
                                CallAvatar(call, name, avatarFileId, minOf(maxWidth * CALL_AVATAR_WIDTH_FRACTION, maxHeight, CALL_AVATAR_MAX_SIZE))
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                            corner?.let { source ->
                                CallVideo(
                                    source,
                                    mirror = call.frontCamera,
                                    modifier = Modifier
                                        .align(Alignment.End)
                                        .size(width = 72.dp, height = 128.dp)
                                        .clip(MaterialTheme.shapes.large),
                                )
                            }
                        }
                    }
                },
                bottom = {
                    // Strop šířky až na vnitřním sloupci: `widthIn(max)` za `fillMaxSize` nic
                    // nezúží a tlačítka se na rozloženém Foldu rozjela přes celou šířku.
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                            .padding(horizontal = 16.dp),
                    ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .widthIn(max = ContentWidth.Form)
                            .verticalScroll(rememberRestoringScrollState()),
                    ) {
                        CallHeadline(call, name, compact = true)
                        if (pointing) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                stringResource(Res.string.call_pointer_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        controlPanel()
                    }
                    }
                },
            )
        } else Box(Modifier.fillMaxSize().then(controls.modifier)) {
            full?.let { fullVideo(it) }
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp)) {
                // Na šířku (telefon naležato, desktop) fotka vlevo, jméno s ovládáním vpravo —
                // pod sebou by se fotka do nízkého okna vešla jen malá. S obrazem ne: video
                // je přes celou plochu a ovládání leží přes něj.
                val sideBySide = full == null && maxWidth > maxHeight
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize()) {
                    topBar()
                    if (sideBySide) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).fillMaxWidth()) {
                            BoxWithConstraints(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).fillMaxHeight()) {
                                CallAvatar(call, name, avatarFileId, minOf(maxWidth * CALL_AVATAR_WIDTH_FRACTION, maxHeight, CALL_AVATAR_MAX_SIZE))
                            }
                            // Posun jen pro jistotu: na nízkém telefonu naležato se jméno s emoji
                            // a tlačítky vejdou tak tak.
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f).widthIn(max = ContentWidth.Form).verticalScroll(rememberRestoringScrollState()),
                            ) {
                                CallHeadline(call, name)
                                Spacer(Modifier.height(24.dp))
                                controlPanel()
                            }
                        }
                    } else {
                        if (full == null) {
                            // Fotka je to hlavní, podle čeho se protějšek pozná: bere většinu šířky,
                            // ale nejvýš polovinu plochy nad tlačítky — pod ní musí být vidět jméno a stav.
                            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                                val size = minOf(maxWidth * CALL_AVATAR_WIDTH_FRACTION, maxHeight * CALL_AVATAR_HEIGHT_FRACTION, CALL_AVATAR_MAX_SIZE)
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize()) {
                                    Spacer(Modifier.weight(0.6f))
                                    CallAvatar(call, name, avatarFileId, size)
                                    Spacer(Modifier.height(24.dp))
                                    CallHeadline(call, name)
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        } else {
                            CallControlsVisibility(controls.visible) {
                                Surface(color = veil, shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.padding(top = 16.dp)) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                                        CallHeadline(call, name, compact = true)
                                        if (pointing) {
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                stringResource(Res.string.call_pointer_hint),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.weight(1f))
                        }
                        // Náš náhled vedle obrazu protistrany: vpravo dole nad ovládáním, kde nepřekáží
                        // jménu ani tlačítkům nahoře.
                        corner?.let { source ->
                            CallVideo(
                                source,
                                mirror = call.frontCamera,
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .padding(bottom = 16.dp)
                                    .size(width = 108.dp, height = 192.dp)
                                    .clip(MaterialTheme.shapes.large),
                            )
                        }
                        controlPanel()
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
    if (askOverlay && overlay != null) {
        AlertDialog(
            onDismissRequest = { askOverlay = false },
            title = { Text(stringResource(Res.string.call_pointer_permission_title)) },
            text = { Text(stringResource(Res.string.call_pointer_permission_text)) },
            confirmButton = {
                TextButton(onClick = {
                    askOverlay = false
                    PointerOverlayAsk.asked = true
                    overlay.request { startSharing() }
                }, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.call_pointer_permission_allow)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    askOverlay = false
                    PointerOverlayAsk.asked = true
                    startSharing()
                }, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.call_pointer_permission_skip)) }
            },
        )
    }
}

/** Jméno, stav a emoji k ověření; [compact] nad obrazem (menší písmo, bez vysvětlivky). */
@Composable
private fun CallHeadline(call: ActiveCall, name: String, compact: Boolean = false) {
    Text(
        name,
        style = if (compact) MaterialTheme.typography.titleLargeEmphasized else MaterialTheme.typography.headlineMediumEmphasized,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(if (compact) 4.dp else 8.dp))
    Text(
        callStatus(call),
        style = MaterialTheme.typography.titleMedium.tabularNumbers(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    if (call.emojis.isNotEmpty() && !call.phase.ended) {
        Spacer(Modifier.height(if (compact) 8.dp else 24.dp))
        Text(call.emojis.joinToString("  "), style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium)
        if (!compact) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(Res.string.call_emojis_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp),
            )
        }
    }
}

/**
 * Přijetí hovoru: zeptá se na mikrofon, u videohovoru i na kameru. Kdo kameru nepovolí,
 * přijme bez ní — protistranu dál uvidí, jen ona jeho ne.
 */
@Composable
private fun rememberAcceptCall(calls: CallRepository): (ActiveCall) -> Unit {
    val scope = rememberCoroutineScope()
    val microphone = rememberCallMicrophonePermission()
    val camera = rememberCallCameraPermission()
    return remember(calls, microphone, camera) {
        { call ->
            val accept = { withCamera: Boolean ->
                scope.launch { calls.accept(camera = withCamera).onFailure { logger.w(it) { "Hovor ${call.id} se nepodařilo přijmout." } } }
                Unit
            }
            val denied = { calls.reportFailure(call.userId, call.isVideo, UiText(Res.string.call_failed_microphone)) }
            if (call.isVideo) {
                camera.request { granted -> if (granted) accept(true) else microphone.request { if (it) accept(false) else denied() } }
            } else {
                microphone.request { if (it) accept(false) else denied() }
            }
        }
    }
}

/**
 * Obsah okénka obrazu v obraze: jen obraz (protistrany, a když ho není, náš), bez ovládání —
 * na ťuknutí by okénko bylo malé a akce Ztlumit / Zavěsit dává systém pod okénkem.
 */
@Composable
private fun CallPictureInPictureContent(call: ActiveCall, modifier: Modifier) {
    Surface(color = MaterialTheme.colorScheme.surface, modifier = modifier.fillMaxSize()) {
        val source = if (call.remoteVideo) CallVideoSource.Remote else CallVideoSource.Local
        CallVideo(source, mirror = source == CallVideoSource.Local && call.frontCamera, modifier = Modifier.fillMaxSize())
    }
}

/**
 * Kam jde zvuk. Jen sluchátko a reproduktor = přepínač „Reproduktor" (nejčastější případ,
 * jedno ťuknutí). S připojenou soupravou nebo sluchátky výběr z nabídky — přepínač by
 * nevěděl, kam se má vrátit; popisek pak říká, kam zvuk jde teď.
 *
 * Společné pro hovor ve dvou a videochat; kreslí se jen s víc než jedním výstupem.
 */
@Composable
internal fun AudioOutputButton(
    outputs: List<CallAudioOutput>,
    current: CallAudioOutput,
    onSelect: (CallAudioOutput) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Přepínač stačí jen na dvojici sluchátko telefonu ↔ reproduktor (Android bez soupravy);
    // desktop má výstupů víc a pojmenovaných (reproduktory počítače, monitoru, sluchátka).
    val toggle = outputs.all { it.name == null && (it.kind == CallAudioOutput.Kind.Earpiece || it.kind == CallAudioOutput.Kind.Speaker) }
    if (toggle) {
        LabeledButton(stringResource(Res.string.call_speaker), modifier) {
            FilledIconToggleButton(
                checked = current.kind == CallAudioOutput.Kind.Speaker,
                onCheckedChange = { on -> onSelect(if (on) CallAudioOutput.Speaker else CallAudioOutput.Earpiece) },
                shapes = IconButtonDefaults.toggleableShapes(),
                modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
            ) {
                Icon(painterResource(Res.drawable.volume_up_24dp), contentDescription = stringResource(Res.string.call_speaker), modifier = Modifier.size(IconButtonDefaults.mediumIconSize))
            }
        }
        return
    }
    var open by remember { mutableStateOf(false) }
    val currentLabel = outputLabel(current)
    LabeledButton(currentLabel, modifier) {
        Box {
            FilledTonalIconButton(
                onClick = { open = true },
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
            ) {
                Icon(
                    painterResource(outputIcon(current)),
                    contentDescription = stringResource(Res.string.call_audio_output, currentLabel),
                    modifier = Modifier.size(IconButtonDefaults.mediumIconSize),
                )
            }
            ExpressiveMenu(
                expanded = open,
                onDismiss = { open = false },
                groups = listOf(
                    outputs.map { output ->
                        MenuAction(
                            label = outputLabel(output),
                            icon = outputIcon(output),
                            trailing = if (output == current) {
                                { Icon(painterResource(Res.drawable.check_24dp), contentDescription = null) }
                            } else {
                                null
                            },
                            onClick = {
                                open = false
                                onSelect(output)
                            },
                        )
                    },
                ),
            )
        }
    }
}

@Composable
private fun outputLabel(output: CallAudioOutput): String = output.name ?: when (output.kind) {
    CallAudioOutput.Kind.Earpiece -> stringResource(Res.string.call_output_phone)
    CallAudioOutput.Kind.Speaker -> stringResource(Res.string.call_speaker)
    CallAudioOutput.Kind.Headset -> stringResource(Res.string.call_output_headset)
    CallAudioOutput.Kind.Bluetooth -> stringResource(Res.string.call_output_bluetooth)
}

private fun outputIcon(output: CallAudioOutput): DrawableResource = when (output.kind) {
    CallAudioOutput.Kind.Earpiece -> Res.drawable.smartphone_24dp
    CallAudioOutput.Kind.Speaker -> Res.drawable.volume_up_24dp
    CallAudioOutput.Kind.Headset -> Res.drawable.headphones_24dp
    CallAudioOutput.Kind.Bluetooth -> Res.drawable.bluetooth_24dp
}

@Composable
internal fun LabeledButton(label: String, modifier: Modifier = Modifier, button: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier) {
        button()
        Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Zavěšení je sluchátko otočené dolů na chybové ploše, jako v systémovém telefonu. */
@Composable
internal fun HangUpButton(
    description: String,
    large: Boolean = true,
    /**
     * Široké jen u probíhajícího hovoru, kde stojí mezi stejně velkými přepínači. Při zvonění
     * je vedle přijetí — širší odmítnutí by bylo výraznější než přijetí, a to je opačně.
     */
    wide: Boolean = false,
    onClick: () -> Unit,
) {
    FilledIconButton(
        onClick = onClick,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
        ),
        shapes = IconButtonDefaults.shapes(),
        // Široké (M3 Expressive `Wide`): zavěšení je jediná akce, která hovor ukončí, a mezi
        // stejně velkými přepínači by se ztrácelo — nese ho tvar i barva, ne jen barva.
        modifier = Modifier.size(
            when {
                large && wide -> IconButtonDefaults.largeContainerSize(IconButtonDefaults.IconButtonWidthOption.Wide)
                large -> IconButtonDefaults.largeContainerSize()
                wide -> IconButtonDefaults.mediumContainerSize(IconButtonDefaults.IconButtonWidthOption.Wide)
                else -> IconButtonDefaults.mediumContainerSize()
            },
        ),
    ) {
        Icon(
            painterResource(Res.drawable.call_24dp),
            contentDescription = description,
            modifier = Modifier.size(if (large) IconButtonDefaults.largeIconSize else IconButtonDefaults.mediumIconSize).rotate(135f),
        )
    }
}

/**
 * Fotka protějšku. **Dokud hovor čeká** (zvoní, vytáčí se, spojuje), dýchá v tvaru
 * [ShapeMorphs.Live] — kruh ↔ SoftBurst, tentýž „živý signál" jako tlačítko při nahrávání.
 * Tvar je ořez fotky, ne plocha za ní: fotka se nedeformuje, mění se jen to, kudy vede její
 * okraj. Po spojení fotka dosedne zpátky do kruhu — hovor už nečeká, a co se hýbe pořád,
 * přestane cokoli znamenat.
 *
 * Dech je mělký ([CALL_BREATH_DEPTH], jen půl cesty k SoftBurstu — celý byl na fotce zubatý)
 * a střídá směr: jeden nádech se tvar pootočí doprava, další doleva, takže se fotka netočí
 * pořád jedním směrem. Obojí jede po sinusoidě z jednoho cyklu o dvou nádeších, a tak sedí
 * v kroku: vrchol otočení připadne na vrchol nádechu a v kruhu je úhel nulový.
 *
 * Průběh se čte až při kreslení (`graphicsLayer`), takže se fotka ani iniciály každý snímek
 * nesestavují znovu.
 */
@Composable
private fun CallAvatar(call: ActiveCall, name: String, avatarFileId: Int?, size: Dp) {
    val waiting = call.phase == CallPhase.Ringing || call.phase == CallPhase.Calling || call.phase == CallPhase.Connecting
    // Násobí dýchání: po spojení tvar plynule dojede do kruhu, místo aby skočil z půlky morfu.
    val strength = animateFloatAsState(
        targetValue = if (waiting) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "call-breath-strength",
    )
    val breathes by remember { derivedStateOf { strength.value > 0f } }
    // Fáze cyklu dvou nádechů, 0..1.
    val cycle = if (breathes) {
        rememberInfiniteTransition(label = "call-breath").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(CALL_BREATH_MS * 4, easing = LinearEasing)),
            label = "call-breath-cycle",
        )
    } else {
        null
    }
    Avatar(
        chatId = call.userId,
        title = name,
        avatarFileId = avatarFileId,
        size = size,
        // Ořez dělá vrstva; kruh z avataru by tvar seřízl na kruh.
        shape = RectangleShape,
        modifier = Modifier.graphicsLayer {
            val phase = 2f * PI.toFloat() * (cycle?.value ?: 0f)
            val inhale = (1f - cos(2f * phase)) / 2f
            shape = MorphShape(
                ShapeMorphs.Live,
                progress = strength.value * CALL_BREATH_DEPTH * inhale,
                angle = strength.value * CALL_BREATH_ROTATION * sin(phase),
            )
            clip = true
        },
    )
}

/** Podíl šířky obrazovky pro fotku protějšku. */
private const val CALL_AVATAR_WIDTH_FRACTION = 0.7f

/** Na výšku nejvýš tolik z plochy nad tlačítky; zbytek patří jménu, stavu a emoji. */
private const val CALL_AVATAR_HEIGHT_FRACTION = 0.5f

/** Strop na tabletu a desktopu, kde by 70 % šířky byla obří fotka. */
private val CALL_AVATAR_MAX_SIZE = 320.dp

/** Půlperioda dýchání — pomalejší než nahrávání (900 ms): čekání na hovor není spěch. */
private const val CALL_BREATH_MS = 1400

/** Nejvyšší průběh morfu: polovina cesty ke SoftBurstu, vlny tak zůstanou mělké. */
private const val CALL_BREATH_DEPTH = 0.5f

/** Úhel ve vrcholu nádechu, střídavě na obě strany. */
private const val CALL_BREATH_ROTATION = 20f

/**
 * Zmenšený hovor: pruh nahoře, ťuknutí ho rozbalí. Svou výšku hlásí ([onHeight]) — i s okraji
 * a stavovou lištou, proto se měří první v řetězu — a při odchodu z kompozice ji vrátí na 0.
 */
@Composable
private fun CallBar(call: ActiveCall, calls: CallRepository, onExpand: () -> Unit, onHeight: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    val (name, _) = rememberPeer(call.userId)
    val height by rememberUpdatedState(onHeight)
    DisposableEffect(Unit) { onDispose { height(0) } }
    Surface(
        onClick = onExpand,
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier
            .onSizeChanged { height(it.height) }
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(callStatus(call), style = MaterialTheme.typography.bodyMedium.tabularNumbers(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (call.phase == CallPhase.Ringing) {
                Button(onClick = onExpand, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.call_answer)) }
            } else if (!call.phase.ended) {
                FilledIconToggleButton(
                    checked = call.muted,
                    onCheckedChange = calls::setMuted,
                    shapes = IconButtonDefaults.toggleableShapes(),
                ) {
                    Icon(painterResource(Res.drawable.mic_24dp), contentDescription = stringResource(Res.string.call_mute))
                }
            }
            if (!call.phase.ended) {
                FilledTonalIconButton(
                    onClick = { scope.launch { calls.hangUp() } },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(
                        painterResource(Res.drawable.call_24dp),
                        contentDescription = stringResource(Res.string.call_hang_up),
                        modifier = Modifier.rotate(135f),
                    )
                }
            }
        }
    }
}

/**
 * Akce „Zavolat" / „Videohovor" pro profil člověka (argument `video`): zeptá se na mikrofon,
 * u videohovoru i na kameru, a vytočí. `null`, když hovory na téhle platformě nejsou (bez
 * mediální vrstvy), nebo profil není člověk.
 */
@Composable
fun rememberStartCall(userId: Long?): ((video: Boolean) -> Unit)? {
    val calls = koinInject<CallRepository>()
    if (!calls.supported || userId == null) return null
    val scope = rememberCoroutineScope()
    val microphone = rememberCallMicrophonePermission()
    val camera = rememberCallCameraPermission()
    /*
     * Hovor je přes všechny účty jeden. Repository by se vytočit nedalo a selhání by zapsala
     * do pruhu hovoru, jenže pruh ukazuje účet, ve kterém hovor běží — ťuknutí by pak nic
     * neudělalo. Proto se to řekne hned u ťuknutí (ověřeno na Pixelu 5).
     */
    val accounts = koinInject<Accounts>()
    val slot = LocalAccount.current.slot
    var busyElsewhere by remember { mutableStateOf(false) }
    if (busyElsewhere) {
        AlertDialog(
            onDismissRequest = { busyElsewhere = false },
            title = { Text(stringResource(Res.string.call_busy_other_account)) },
            text = { Text(stringResource(Res.string.call_busy_other_account_text)) },
            confirmButton = {
                TextButton(onClick = { busyElsewhere = false }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(Res.string.call_busy_other_account_ok))
                }
            },
        )
    }
    return remember(userId, microphone, camera, slot) {
        start@{ requested ->
            if (accounts.inCallElsewhere(slot)) {
                busyElsewhere = true
                return@start
            }
            // Bez obrazu (desktop) se videohovor vytočí jako hlasový — kamera tam ani není.
            val video = requested && calls.supportsVideo
            (if (video) camera else microphone).request { granted ->
                if (granted) {
                    // Selhání ukáže obrazovka hovoru (`ActiveCall.failure`), tady zbývá log.
                    scope.launch { calls.call(userId, video).onFailure { logger.w(it) { "Hovor se nepodařilo zahájit." } } }
                } else {
                    // Bez oprávnění (zvlášť trvale odepřeného, kdy se systém už nezeptá) by
                    // ťuknutí neudělalo vůbec nic.
                    calls.reportFailure(userId, video, UiText(if (video) Res.string.call_failed_camera else Res.string.call_failed_microphone))
                }
            }
        }
    }
}

/** Hovory umí i obraz — jinak se videohovor nenabízí (desktop). */
@Composable
fun rememberVideoCallsSupported(): Boolean = koinInject<CallRepository>().supportsVideo

/** Poměr stran obrazu z telefonu na výšku (šířka / výška). */
private const val PORTRAIT_ASPECT = 9f / 16f

/** Plocha pod textem a ovládáním nad obrazem: obraz prosvítá, text je čitelný. */
private const val VEIL_ALPHA = 0.8f

/** Kde je pant skládačky na stole, od horní hrany obrazovky hovoru: horní a spodní hrana pantu. */
private data class TabletopSplit(val top: Dp, val bottom: Dp)

/**
 * Hovor na skládačce na stole: [top] v půlce nad pantem (obraz nebo fotka, horní lišta, náš
 * náhled), [bottom] v půlce pod ním (jméno, stav a tlačítka). Pant sám (u Pixel Foldu nulové
 * výšky) zůstává prázdný.
 */
@Composable
private fun TabletopCallLayout(
    split: TabletopSplit,
    modifier: Modifier,
    top: @Composable BoxScope.() -> Unit,
    bottom: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(split.top), content = top)
        Box(Modifier.fillMaxSize().padding(top = split.bottom), content = bottom)
    }
}
