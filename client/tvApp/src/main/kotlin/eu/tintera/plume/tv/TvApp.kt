package eu.tintera.plume.tv

import androidx.compose.foundation.layout.Box
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.ui.components.LocalSavedMessagesChatId
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.ui.components.BitmapFileImageLoader
import eu.tintera.plume.ui.components.LocalFileImageLoader
import eu.tintera.plume.ui.tokens.LocalPlumeColors
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import eu.tintera.plume.core.accounts.Accounts
import eu.tintera.plume.core.telegram.AuthStage
import eu.tintera.plume.core.telegram.TelegramSession
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.connection_connecting
import eu.tintera.plume.resources.error_24dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.KoinIsolatedContext
import org.koin.compose.koinInject

/**
 * Televize má jeden účet: `koinInject` míří do kontejneru primárního účtu (`Accounts`), jako hodinky.
 * Účet se čte jako stav, ne `.value`: kdyby se výchozí účet vyměnil (nový klient po odhlášení),
 * obsah se složí znovu nad novým kontejnerem, ne nad starým (tentýž `key(slot)` jako telefon).
 */
@Composable
fun PrimaryAccountScope(content: @Composable () -> Unit) {
    val account by koinInject<Accounts>().default.collectAsState()
    key(account.slot) {
        KoinIsolatedContext(account.application, content)
    }
}

/**
 * Rozcestník podle stavu přihlášení: na televizi jen QR kód (a heslo dvoufázového ověření),
 * pak seznam chatů. Telefonní číslo a kód se ovladačem nepíšou. [openChat] je chat k otevření
 * zvenčí; otevře se až po přihlášení.
 */
@Composable
fun TvApp(openChat: Long? = null, onChatOpened: () -> Unit = {}) {
    val session = koinInject<TelegramSession>()
    val stage by session.authStage.collectAsState()
    val scope = rememberCoroutineScope()

    TvTheme {
        when (val current = stage) {
            AuthStage.Ready -> TvNavigation(openChat = openChat, onChatOpened = onChatOpened)
            is AuthStage.WaitQrConfirmation -> QrLoginScreen(link = current.link)
            is AuthStage.WaitPassword -> PasswordScreen(stage = current)
            AuthStage.WaitPhoneNumber -> {
                LaunchedEffect(Unit) { session.startQrLogin() }
                LoadingScreen(stringResource(Res.string.connection_connecting))
            }
            is AuthStage.Failed -> MessageScreen(current.message.resolve(), Res.drawable.error_24dp, error = true)
            AuthStage.Connecting, AuthStage.LoggingOut -> LoadingScreen(stringResource(Res.string.connection_connecting))
            // Kód, e-mail a registrace: na televizi nepsat, vrátit se k QR kódu.
            else -> QrOnlyScreen(onShowQr = { scope.launch { session.restartLogin() } })
        }
    }
}

/**
 * Téma a plocha každé obrazovky. Televize je vždy tmavá (doporučení Google pro TV: světlá
 * plocha v tmavém obýváku oslňuje) a barvy z tapety nemá; paleta je z barvy Plume jako na
 * telefonu ([TvColors]). Písma jsou tatáž jako na telefonu ([tvTypography]).
 */
@Composable
fun TvTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = TvColors.scheme, typography = tvTypography()) {
        // Sdílené komponenty (avatar z :client:ui-components) čtou barvy a fotky odsud, ne
        // z tv-material: stejná komponenta běží na telefonu a hodinkách s jiným tématem.
        val savedMessagesId by koinInject<ChatRepository>().savedMessagesChatId.collectAsState()
        CompositionLocalProvider(
            LocalPlumeColors provides TvColors.plume,
            LocalFileImageLoader provides FileImages,
            // Uložené zprávy svým jménem a se záložkou (chatTitle, isSavedMessages), jako na telefonu.
            LocalSavedMessagesChatId provides savedMessagesId,
        ) {
            TvSurface(content)
        }
    }
}

/** Fotky pro sdílené komponenty: dekódování bitmapy, Coil televize nemá. */
private val FileImages = BitmapFileImageLoader { koinInject<FileRepository>() }

@Composable
private fun TvSurface(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Box(Modifier.fillMaxSize()) { content() }
    }
}
