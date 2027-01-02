package eu.tintera.plume.features.conversation.items

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.FailedUpload
import eu.tintera.plume.core.telegram.QueuedUpload
import eu.tintera.plume.core.telegram.TransferMonitor
import eu.tintera.plume.core.telegram.UploadKind
import eu.tintera.plume.core.telegram.UploadProgress
import eu.tintera.plume.core.ui.fileSizeText
import eu.tintera.plume.core.ui.rememberUploadProgress
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.conversation_cancel_sending
import eu.tintera.plume.resources.saved_messages
import eu.tintera.plume.resources.transfer_notification_progress
import eu.tintera.plume.resources.upload_queue_animation
import eu.tintera.plume.resources.upload_queue_audio
import eu.tintera.plume.resources.upload_queue_document
import eu.tintera.plume.resources.upload_queue_file_name
import eu.tintera.plume.resources.upload_queue_in_chat
import eu.tintera.plume.resources.upload_queue_joined
import eu.tintera.plume.resources.upload_queue_other
import eu.tintera.plume.resources.upload_queue_photo
import eu.tintera.plume.resources.upload_queue_position
import eu.tintera.plume.resources.upload_queue_sticker
import eu.tintera.plume.resources.upload_queue_video
import eu.tintera.plume.resources.upload_queue_video_note
import eu.tintera.plume.resources.upload_queue_voice
import eu.tintera.plume.resources.upload_queue_waiting
import eu.tintera.plume.resources.upload_queue_waiting_unknown
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Co se vypíše pod kolečkem nahrávání. */
internal enum class UploadCaption {
    /** Nic — text má řádek vedle kolečka. */
    None,

    /** Jen nahraná a celková velikost; na dlaždici alba se víc nevejde. */
    Size,

    /** Velikost, pořadí ve frontě a na co soubor čeká. */
    Full,
}

/**
 * Průběh nahrávání odesílané přílohy, s křížkem, který odesílání zruší.
 *
 * Vlnitý kruh z M3 Expressive na tmavém kolečku — musí být čitelný přes jakoukoli fotku, proto
 * závoj `scrim` a bílá, stejně jako ovládání v prohlížeči médií. Dokud TDLib nahrávání neohlásí
 * (připravuje soubor), točí se neurčitě; pak ukazuje skutečný podíl.
 *
 * Pod kolečkem je podle [caption] i „42 MB z 235 MB": když Telegram nahrávání brzdí, kolečko
 * dlouho stojí a z něj samotného nejde poznat, kolik zbývá.
 *
 * Soubor, který čeká ve frontě ([QueuedUpload]), má u kolečka odznak s pořadím; s [UploadCaption.Full]
 * pod kolečkem i štítek, na co čeká („Čeká na fotku v chatu Jana (45 %)"). Bez toho visel na nule
 * a nedalo se poznat, jestli se něco děje — TDLib nahrává po jednom souboru.
 *
 * Křížek uprostřed kruhu je zvyk z Telegramu i jiných klientů: celé kolečko je tlačítko. Klikání
 * je `clickable`, ne `combinedClickable` — dlouhý stisk nad průběhem nabídku otevírat nemusí.
 */
@Composable
internal fun UploadIndicator(fileId: Int, onCancel: () -> Unit, modifier: Modifier = Modifier, caption: UploadCaption = UploadCaption.None) {
    val upload = rememberUploadProgress(fileId)
    val progress = upload?.fraction
    val size = upload?.let { uploadSizeText(it) }
    val queued = rememberQueuedUpload(fileId)
    val position = queued?.let { uploadQueuePosition(it) }
    val waiting = queued?.let { uploadQueueWaiting(it) }
    val described = position?.let { joinedQueueText(it, waiting) }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box {
            Box(
                Modifier
                    .size(UPLOAD_INDICATOR_SIZE)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f))
                    .clickable(onClickLabel = stringResource(Res.string.conversation_cancel_sending), onClick = onCancel)
                    .semantics { if (described != null) stateDescription = described },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(Res.drawable.close_24dp),
                    contentDescription = stringResource(Res.string.conversation_cancel_sending),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
                if (progress == null) {
                    CircularWavyProgressIndicator(color = Color.White, modifier = Modifier.size(36.dp))
                } else {
                    CircularWavyProgressIndicator(progress = { progress }, color = Color.White, modifier = Modifier.size(36.dp))
                }
            }
            if (queued != null) {
                QueueBadge(queued.position, Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 4.dp))
            }
        }
        val first = if (caption == UploadCaption.Full && position != null) joinedQueueText(position, size) else size
        if (caption != UploadCaption.None && first != null) {
            Column(
                Modifier
                    .widthIn(max = 220.dp)
                    .clip(ShapeDefaults.Small)
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CaptionLine(first, maxLines = 1)
                waiting?.takeIf { caption == UploadCaption.Full }?.let { CaptionLine(it, maxLines = 2) }
            }
        }
    }
}

@Composable
private fun CaptionLine(text: String, maxLines: Int) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.tabularNumbers(),
        color = Color.White,
        textAlign = TextAlign.Center,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** „42 MB z 235 MB"; dokud se nenahrálo nic, jen velikost, a `null`, když ji TDLib ještě nezná. */
@Composable
internal fun uploadSizeText(upload: UploadProgress): String? = when {
    upload.totalBytes <= 0 -> null
    upload.uploadedBytes <= 0 -> fileSizeText(upload.totalBytes)
    else -> stringResource(
        Res.string.transfer_notification_progress,
        fileSizeText(upload.uploadedBytes.coerceAtMost(upload.totalBytes)),
        fileSizeText(upload.totalBytes),
    )
}

/** Totéž pro řádek vedle kolečka; `null`, když se soubor nenahrává. */
@Composable
internal fun rememberUploadSizeText(fileId: Int): String? = rememberUploadProgress(fileId)?.let { uploadSizeText(it) }

/** Pořadí a na co se čeká v jedné větě — pro čtečku obrazovky a řádek souboru. */
@Composable
internal fun joinedQueueText(first: String, second: String?): String =
    if (second != null) stringResource(Res.string.upload_queue_joined, first, second) else first

/** Pořadí ve frontě jako odznak u kolečka — na dlaždici alba se víc nevejde. */
@Composable
private fun QueueBadge(position: Int, modifier: Modifier = Modifier) {
    Box(
        modifier
            .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.inverseSurface)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = position.toString(),
            style = MaterialTheme.typography.labelSmall.tabularNumbers(),
            color = MaterialTheme.colorScheme.inverseOnSurface,
        )
    }
}

/** Místo souboru ve frontě nahrávání, nebo `null`, když se nahrává (nebo nenahrává vůbec). */
@Composable
internal fun rememberQueuedUpload(fileId: Int): QueuedUpload? {
    val monitor = koinInject<TransferMonitor>()
    val queue by monitor.uploadQueue.collectAsStateWithLifecycle()
    return queue[fileId]
}

/** Přibrzděné nahrávání se po pauze pošle znovu samo ([TransferMonitor.retrying]). */
@Composable
internal fun rememberUploadRetrying(upload: FailedUpload): Boolean {
    val monitor = koinInject<TransferMonitor>()
    val retrying by monitor.retrying.collectAsStateWithLifecycle()
    return upload in retrying
}

/** „Ve frontě · 2." */
@Composable
internal fun uploadQueuePosition(queued: QueuedUpload): String =
    stringResource(Res.string.upload_queue_position, queued.position)

/**
 * Na co soubor čeká: „Čeká na „fronta1.bin" v chatu Uložené zprávy (45 %)". Chat se jmenuje,
 * jen když je jiný než ten čekajícího souboru; `null`, když se nenahrává nic, co bychom znali.
 */
@Composable
internal fun uploadQueueWaiting(queued: QueuedUpload): String? {
    val ahead = queued.waitingFor ?: return null
    val owner = ahead.owner
    val what = when {
        owner == null -> stringResource(Res.string.upload_queue_other)
        owner.fileName != null -> stringResource(Res.string.upload_queue_file_name, owner.fileName.orEmpty())
        else -> stringResource(owner.kind.accusative())
    }
    val chat = owner?.chatId?.takeIf { it != queued.chatId }?.let { rememberChatLabel(it) }
    val target = if (chat != null) stringResource(Res.string.upload_queue_in_chat, what, chat) else what
    val percent = ahead.fraction?.let { (it * 100).toInt() }
    return if (percent != null) {
        stringResource(Res.string.upload_queue_waiting, target, percent)
    } else {
        stringResource(Res.string.upload_queue_waiting_unknown, target)
    }
}

private fun UploadKind.accusative(): StringResource = when (this) {
    UploadKind.Photo -> Res.string.upload_queue_photo
    UploadKind.Video -> Res.string.upload_queue_video
    UploadKind.Document -> Res.string.upload_queue_document
    UploadKind.Audio -> Res.string.upload_queue_audio
    UploadKind.Animation -> Res.string.upload_queue_animation
    UploadKind.Voice -> Res.string.upload_queue_voice
    UploadKind.VideoNote -> Res.string.upload_queue_video_note
    UploadKind.Sticker -> Res.string.upload_queue_sticker
}

/** Název chatu pro větu o frontě; Uložené zprávy pod svým jménem, ne pod jménem účtu. */
@Composable
private fun rememberChatLabel(chatId: Long): String? {
    val repository = koinInject<ConversationRepository>()
    val info by produceState<Pair<String, Boolean>?>(null, repository, chatId) {
        value = repository.chatInfo(chatId).getOrNull()?.let { it.title to it.isSavedMessages }
    }
    val savedTitle = stringResource(Res.string.saved_messages)
    return info?.let { (title, saved) -> if (saved) savedTitle else title }
}
