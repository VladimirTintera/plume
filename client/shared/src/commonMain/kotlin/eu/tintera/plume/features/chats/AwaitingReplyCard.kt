package eu.tintera.plume.features.chats

import eu.tintera.plume.ui.model.chatPreviewLine
import eu.tintera.plume.core.ui.noticeTileShape
import eu.tintera.plume.core.ui.NoticeCardRow
import eu.tintera.plume.core.ui.NoticeTone
import eu.tintera.plume.core.ui.NoticeCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.awaiting_reply_hide
import eu.tintera.plume.resources.awaiting_reply_more
import eu.tintera.plume.resources.chats_awaiting_reply
import eu.tintera.plume.resources.reply_24dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * „Co jsem zmeškal": nahoře v hlavním seznamu chaty, ve kterých na uživatele čeká odpověď
 * (`ChatTriage`). V seznamu je mají i ony samy (odznak se šipkou), jenže mezi desítkami
 * nepřečtených se ztratí — karta je vytáhne na jedno místo hned po otevření aplikace.
 *
 * - **Ťuknutí na chat ho otevře**, přečtením z karty zmizí (už nečeká na triáž, ale na uživatele).
 * - **Křížek kartu schová**, dokud nepřibude chat, který na kartě nebyl
 *   (`ChatsViewModel.hideAwaitingReply`). Schovat ji natrvalo jde vypnutím volby v AI v zařízení.
 * - **Nejvýš [MAX_ROWS] chatů**, zbytek jako „a další N" — karta nemá vytlačit seznam
 *   z obrazovky, a ostatní jsou v seznamu pod ní s odznakem.
 * - Řádky na dlaždicích ([NoticeCardRow]): avatar v barvě karty by na ní zmizel.
 */
@Composable
fun AwaitingReplyCard(
    chats: List<ChatSummary>,
    onOpen: (ChatSummary) -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = chats.take(MAX_ROWS)
    NoticeCard(
        tone = NoticeTone.Primary,
        icon = Res.drawable.reply_24dp,
        title = stringResource(Res.string.chats_awaiting_reply),
        onHide = onHide,
        hideLabel = stringResource(Res.string.awaiting_reply_hide),
        modifier = modifier,
    ) {
        Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            shown.forEachIndexed { index, chat ->
                NoticeCardRow(
                    avatarId = chat.avatarColorId,
                    title = chat.title,
                    avatarFileId = chat.avatarFileId,
                    // Jednořádkový náhled: zalomení by ho useklo hned na začátku.
                    subtitle = chat.lastMessagePreview?.resolve()?.let { chatPreviewLine(it, chat.lastMessagePreviewEntities) },
                    shape = noticeTileShape(index, shown.size),
                    onClick = { onOpen(chat) },
                )
            }
        }
        val more = chats.size - shown.size
        if (more > 0) {
            Text(
                pluralStringResource(Res.plurals.awaiting_reply_more, more, more),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}

/** Kolik chatů karta ukáže; zbytek je v seznamu pod ní. */
private const val MAX_ROWS = 4

