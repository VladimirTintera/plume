package eu.tintera.plume.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import eu.tintera.plume.core.telegram.AuthStage
import eu.tintera.plume.core.telegram.TelegramSession
import eu.tintera.plume.core.ui.UiText
import kotlinx.coroutines.launch

/**
 * Rozcestník přihlášení pro zařízení bez klávesnice na číslo a kód (televize, hodinky): jen QR
 * kód a heslo dvoufázového ověření, po přihlášení [ready]. Telefonní číslo se nezadává — místo
 * něj se rovnou spustí QR přihlášení; kód, e-mail a registrace ([qrOnly]) nabídnou návrat
 * k QR kódu. Obrazovky jsou sloty, každá platforma je kreslí svou knihovnou.
 */
@Composable
fun QrOnlyLogin(
    session: TelegramSession,
    ready: @Composable () -> Unit,
    qr: @Composable (link: String) -> Unit,
    password: @Composable (AuthStage.WaitPassword) -> Unit,
    connecting: @Composable () -> Unit,
    failed: @Composable (UiText) -> Unit,
    qrOnly: @Composable (onShowQr: () -> Unit) -> Unit,
) {
    val stage by session.authStage.collectAsState()
    val scope = rememberCoroutineScope()
    when (val current = stage) {
        AuthStage.Ready -> ready()
        is AuthStage.WaitQrConfirmation -> qr(current.link)
        is AuthStage.WaitPassword -> password(current)
        AuthStage.WaitPhoneNumber -> {
            LaunchedEffect(Unit) { session.startQrLogin() }
            connecting()
        }
        is AuthStage.Failed -> failed(current.message)
        AuthStage.Connecting, AuthStage.LoggingOut -> connecting()
        else -> qrOnly { scope.launch { session.restartLogin() } }
    }
}
