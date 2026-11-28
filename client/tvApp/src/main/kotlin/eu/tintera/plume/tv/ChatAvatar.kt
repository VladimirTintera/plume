package eu.tintera.plume.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.ImageBitmap
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.saved_messages
import eu.tintera.plume.ui.components.rememberFileBitmap
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/*
 * Avatar chatu je sdílený (`ChatAvatar` a `avatarShape` z `:client:ui-components`, stejný jako na
 * telefonu a hodinkách); barvy mu dává `LocalPlumeColors` a fotky `LocalFileImageLoader`
 * z kořene aplikace (`TvApp`). Tady zbývá, co televize používá i mimo avatar.
 */

/**
 * Obrázek souboru TDLib zmenšený na [targetPx] (kratší strana); `null`, dokud se nestáhne
 * (`rememberFileBitmap` z `:client:ui-components`: dekóduje rovnou zmenšené — levné televize
 * mají paměti málo — a při změně souboru hned vrátí `null`).
 */
@Composable
fun rememberImage(fileId: Int?, targetPx: Int): ImageBitmap? =
    rememberFileBitmap(koinInject<FileRepository>(), fileId, targetPx)

/**
 * Id chatu Uložené zprávy (= id přihlášeného účtu), `null` dokud ho TDLib neohlásil. V TDLib
 * nesou jméno a fotku vlastního účtu; všichni klienti je ukazují jako „Uložené zprávy".
 */
@Composable
fun savedMessagesChatId(): Long? {
    val id by koinInject<ChatRepository>().savedMessagesChatId.collectAsState()
    return id
}

/** Název chatu, jak ho má vidět uživatel: Uložené zprávy svým jménem, ne jménem účtu. */
@Composable
fun chatTitle(chatId: Long, title: String, savedMessagesId: Long?): String =
    if (chatId == savedMessagesId) stringResource(Res.string.saved_messages) else title
