package eu.tintera.plume.features.settings

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.MyQrCodeRoute
import eu.tintera.plume.core.navigation.ShellEntry

/** Můj QR kód jako sheet nad sekcí, ze které se otevřel (menu účtu, Nastavení). */
@ShellEntry(ownSurface = true, sheet = true)
@Composable
internal fun ChatsEntryScope.MyQrCodeEntry(route: MyQrCodeRoute) {
    MyQrCodeSheet(onDismiss = { closeSheet(route) })
}
