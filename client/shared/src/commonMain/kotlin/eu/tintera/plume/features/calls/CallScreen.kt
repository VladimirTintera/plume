package eu.tintera.plume.features.calls

import eu.tintera.plume.core.ui.rememberRestoringScrollState
import eu.tintera.plume.resources.videocam_off_24dp
import eu.tintera.plume.resources.mic_off_24dp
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
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import eu.tintera.plume.core.calls.CallVideo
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
import eu.tintera.plume.core.calls.PointerOverlayAsk
import eu.tintera.plume.core.calls.rememberCallCameraPermission
import eu.tintera.plume.core.calls.rememberPointerOverlayPermission
import eu.tintera.plume.core.calls.rememberScreenSharePermission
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
import eu.tintera.plume.core.ui.HideSystemBars
import eu.tintera.plume.core.ui.statusBarArea
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.call_24dp
import eu.tintera.plume.resources.call_answer
import eu.tintera.plume.resources.call_resume
import eu.tintera.plume.resources.call_emojis_hint
import eu.tintera.plume.resources.call_hang_up
import eu.tintera.plume.resources.call_minimize
import eu.tintera.plume.resources.call_mute
import eu.tintera.plume.resources.call_pointer_hint
import eu.tintera.plume.resources.call_pointer_permission_allow
import eu.tintera.plume.resources.call_pointer_permission_skip
import eu.tintera.plume.resources.call_pointer_permission_text
import eu.tintera.plume.resources.call_pointer_permission_title
import eu.tintera.plume.resources.keyboard_arrow_down_24dp
import eu.tintera.plume.resources.mic_24dp
import eu.tintera.plume.resources.notification_call_decline
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun CallScreen(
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

/** Plocha pod textem a ovládáním nad obrazem: obraz prosvítá, text je čitelný. */
private const val VEIL_ALPHA = 0.8f

/** Podíl šířky obrazovky pro fotku protějšku. */
private const val CALL_AVATAR_WIDTH_FRACTION = 0.7f

/** Na výšku nejvýš tolik z plochy nad tlačítky; zbytek patří jménu, stavu a emoji. */
private const val CALL_AVATAR_HEIGHT_FRACTION = 0.5f

/** Strop na tabletu a desktopu, kde by 70 % šířky byla obří fotka. */
private val CALL_AVATAR_MAX_SIZE = 320.dp
