package eu.tintera.plume.features.calls

import eu.tintera.plume.resources.locked_chat_notification_title
import androidx.compose.runtime.collectAsState
import eu.tintera.plume.core.lock.LockedChatsSession
import eu.tintera.plume.resources.call_busy_other_account_ok
import eu.tintera.plume.resources.call_busy_other_account_text
import eu.tintera.plume.resources.call_busy_other_account
import eu.tintera.plume.core.accounts.LocalAccount
import eu.tintera.plume.core.accounts.Accounts
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.calls.CallVideo
import eu.tintera.plume.core.calls.rememberCallPictureInPicture
import androidx.compose.runtime.mutableFloatStateOf
import eu.tintera.plume.core.calls.CallVideoSource
import eu.tintera.plume.resources.video_call_incoming
import eu.tintera.plume.core.calls.CallRequests
import eu.tintera.plume.core.calls.rememberCallCameraGranted
import eu.tintera.plume.core.calls.rememberCallCameraPermission
import eu.tintera.plume.core.calls.rememberCallMicrophonePermission
import eu.tintera.plume.core.telegram.ActiveCall
import eu.tintera.plume.core.telegram.CallPhase
import eu.tintera.plume.core.telegram.CallRepository
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.ui.model.formatDuration
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.call_24dp
import eu.tintera.plume.resources.call_answer
import eu.tintera.plume.resources.call_bar_calling
import eu.tintera.plume.resources.call_bar_ringing
import eu.tintera.plume.resources.call_bar_connecting
import eu.tintera.plume.resources.call_on_hold
import eu.tintera.plume.resources.call_waiting_for_network
import eu.tintera.plume.resources.call_bar_ended
import eu.tintera.plume.resources.call_bar_dropped
import eu.tintera.plume.resources.call_bar_failed
import eu.tintera.plume.resources.call_hang_up
import eu.tintera.plume.resources.call_incoming
import eu.tintera.plume.resources.call_mute
import eu.tintera.plume.resources.mic_24dp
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

internal val CallPhase.ended get() = this == CallPhase.Ended || this == CallPhase.Failed

/**
 * Přijetí hovoru: zeptá se na mikrofon, u videohovoru i na kameru. Kdo kameru nepovolí,
 * přijme bez ní — protistranu dál uvidí, jen ona jeho ne.
 */
@Composable
internal fun rememberAcceptCall(calls: CallRepository): (ActiveCall) -> Unit {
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
