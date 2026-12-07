package eu.tintera.plume.features.profile

import eu.tintera.plume.core.ui.LoadMoreAtEnd
import eu.tintera.plume.core.accounts.LocalAccount
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import eu.tintera.plume.resources.profile_shared_music_play
import eu.tintera.plume.resources.profile_shared_music_pause
import eu.tintera.plume.resources.pause_24dp
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.ui.model.formatDuration
import eu.tintera.plume.core.audio.VoiceKey
import eu.tintera.plume.core.audio.VoicePlayback
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.ui.model.DocumentKind
import eu.tintera.plume.ui.model.documentKind
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageEntityType
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.GROUP_ITEM_SPACING
import eu.tintera.plume.core.ui.groupItemShape
import eu.tintera.plume.core.ui.RemoteImage
import eu.tintera.plume.core.ui.asDayLabel
import eu.tintera.plume.core.ui.fileSizeText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.description_24dp
import eu.tintera.plume.resources.image_24dp
import eu.tintera.plume.resources.language_24dp
import eu.tintera.plume.resources.play_arrow_24dp
import eu.tintera.plume.resources.profile_shared_file_meta
import eu.tintera.plume.resources.profile_shared_link
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Seznam záložky sdílených médií (soubory, hudba, hlasovky, odkazy): řádky v bloku pod sebou,
 * dočítání u konce a čekání dole. [select] vybere ze zprávy, co řádek kreslí (zpráva bez toho
 * se přeskočí), [row] dostane modifikátor s animací umístění a tvarem bloku.
 */
@Composable
private fun <T : Any> SharedMessageRows(
    messages: List<ChatMessage>,
    loading: Boolean,
    contentPadding: PaddingValues,
    onLoadMore: () -> Unit,
    modifier: Modifier,
    select: (ChatMessage) -> T?,
    row: @Composable (message: ChatMessage, content: T, modifier: Modifier) -> Unit,
) {
    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(GROUP_ITEM_SPACING),
        modifier = modifier.fillMaxSize(),
    ) {
        itemsIndexed(messages, key = { _, message -> message.id }) { index, message ->
            LoadMoreAtEnd(index, messages.size, onLoadMore)
            val content = select(message) ?: return@itemsIndexed
            row(message, content, Modifier.animateItem().clip(groupItemShape(index, messages.size)))
        }
        if (loading) item { TabLoading() }
    }
}

@Composable
internal fun SharedFilesList(
    messages: List<ChatMessage>,
    loading: Boolean,
    downloads: Map<Int, Float>,
    contentPadding: PaddingValues,
    onOpen: (messageId: Long) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SharedMessageRows(messages, loading, contentPadding, onLoadMore, modifier, select = { it.media as? MessageMedia.Document }) { message, document, rowModifier ->
        FileRow(
            message = message,
            document = document,
            progress = downloads[document.fileId],
            onOpen = { onOpen(message.id) },
            modifier = rowModifier,
        )
    }
}

/**
 * Záložka Hudba: skladby chatu pod sebou. Ťuknutí skladbu pustí přímo tady, bez odchodu do
 * konverzace — hraje týž přehrávač jako bublina, takže konverzace pod profilem ukazuje průběh
 * a po dohrání naváže další skladba. U hrající je místo délky uplynulý čas.
 */
@Composable
internal fun SharedMusicList(
    messages: List<ChatMessage>,
    loading: Boolean,
    playback: VoicePlayback?,
    chatId: Long,
    contentPadding: PaddingValues,
    onToggle: (messageId: Long) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SharedMessageRows(messages, loading, contentPadding, onLoadMore, modifier, select = { it.media as? MessageMedia.Audio }) { message, audio, rowModifier ->
        val current = playback?.takeIf { it.key == VoiceKey(LocalAccount.current.slot, chatId, message.id) }
        MusicRow(
            message = message,
            audio = audio,
            playback = current,
            onToggle = { onToggle(message.id) },
            modifier = rowModifier,
        )
    }
}

/**
 * Hlasovky: řádky s tlačítkem přehrání, délkou (při přehrávání pozice / délka) a kdo a kdy.
 * Hrají přímo tady, tímtéž přehrávačem jako v konverzaci.
 */
@Composable
internal fun SharedVoiceList(
    messages: List<ChatMessage>,
    loading: Boolean,
    playback: VoicePlayback?,
    chatId: Long,
    contentPadding: PaddingValues,
    onToggle: (messageId: Long) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SharedMessageRows(messages, loading, contentPadding, onLoadMore, modifier, select = { it.media as? MessageMedia.VoiceNote }) { message, voice, rowModifier ->
        VoiceRow(
            message = message,
            voice = voice,
            playback = playback?.takeIf { it.key == VoiceKey(LocalAccount.current.slot, chatId, message.id) },
            onToggle = { onToggle(message.id) },
            modifier = rowModifier,
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun VoiceRow(
    message: ChatMessage,
    voice: MessageMedia.VoiceNote,
    playback: VoicePlayback?,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playing = playback?.playing == true
    val time = if (playback != null && playback.durationMs > 0) {
        "${formatDuration((playback.positionMs / 1000).toInt())} / ${formatDuration((playback.durationMs / 1000).toInt())}"
    } else {
        formatDuration(voice.durationSeconds)
    }
    // Kdo mluví, jen ve skupině; v soukromém chatu je to jasné z profilu, který je otevřený.
    val meta = listOfNotNull(message.senderName?.ifBlank { null }, message.timestamp.asDayLabel()).joinToString(" · ")
    val actionLabel = stringResource(if (playing) Res.string.profile_shared_music_pause else Res.string.profile_shared_music_play)
    ListItem(
        supportingContent = { Text(meta, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingContent = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(FILE_ICON_SIZE)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
            ) {
                when {
                    playback?.loading == true && !playing -> CircularWavyProgressIndicator(Modifier.size(24.dp))
                    else -> Icon(
                        painterResource(if (playing) Res.drawable.pause_24dp else Res.drawable.play_arrow_24dp),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        },
        colors = rowColors(),
        modifier = modifier.clickable(onClickLabel = actionLabel, onClick = onToggle),
    ) { Text(time, style = LocalTextStyle.current.tabularNumbers(), maxLines = 1) }
}

/** Řádek skladby: obal (nebo nota) s tlačítkem, název a pod ním interpret s délkou. */
@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun MusicRow(
    message: ChatMessage,
    audio: MessageMedia.Audio,
    playback: VoicePlayback?,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playing = playback?.playing == true
    val time = trackTime(audio, playback)
    val meta = listOfNotNull(audio.performer?.ifBlank { null }, time, message.timestamp.asDayLabel())
        .joinToString(" · ")
    val actionLabel = stringResource(if (playing) Res.string.profile_shared_music_pause else Res.string.profile_shared_music_play)
    ListItem(
        supportingContent = {
            Text(meta, style = LocalTextStyle.current.tabularNumbers(), maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        leadingContent = { TrackCover(audio, playback) },
        colors = rowColors(),
        modifier = modifier.clickable(onClickLabel = actionLabel, onClick = onToggle),
    ) {
        Text(audio.title.ifBlank { audio.fileName }, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Řádek souboru: náhled nebo ikona podle druhu, název a pod ním velikost s datem. */
@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun FileRow(
    message: ChatMessage,
    document: MessageMedia.Document,
    progress: Float?,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val unit = fileSizeText(document.sizeBytes)
    ListItem(
        // Oddělovač i pořadí patří překladu, ne slepenci v kódu.
        supportingContent = {
            Text(stringResource(Res.string.profile_shared_file_meta, unit, message.timestamp.asDayLabel()))
        },
        leadingContent = {
            Box(Modifier.size(FILE_ICON_SIZE), contentAlignment = Alignment.Center) {
                val thumbnailFileId = document.thumbnailFileId
                when {
                    // Průběh nahrazuje náhled, aby bylo hned vidět, že se něco děje.
                    progress != null -> CircularWavyProgressIndicator()
                    thumbnailFileId != null -> RemoteImage(
                        fileId = thumbnailFileId,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(FILE_ICON_CORNER)),
                    )
                    else -> Icon(painterResource(document.icon()), contentDescription = null)
                }
            }
        },
        colors = rowColors(),
        modifier = modifier.clickable(onClick = onOpen),
    ) { Text(document.fileName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/** Ikona podle druhu souboru; poznává se podle přípony, ne podle `mimeType` od odesílatele. */
private fun MessageMedia.Document.icon(): DrawableResource = when (documentKind(fileName, mimeType)) {
    DocumentKind.Image -> Res.drawable.image_24dp
    DocumentKind.Video -> Res.drawable.play_arrow_24dp
    DocumentKind.Other -> Res.drawable.description_24dp
}

@Composable
internal fun SharedLinksList(
    messages: List<ChatMessage>,
    loading: Boolean,
    contentPadding: PaddingValues,
    onOpen: (url: String) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SharedMessageRows(messages, loading, contentPadding, onLoadMore, modifier, select = { it.sharedUrl() }) { message, url, rowModifier ->
        SharedLinkRow(
            message = message,
            url = url,
            onOpen = { onOpen(url) },
            modifier = rowModifier,
        )
    }
}

/**
 * Řádek odkazu: titulek webu (nebo text zprávy) a pod ním adresa.
 *
 * Náhled skládá server, takže se bere, co poslal; bez něj zbyde text zprávy, ve kterém odkaz je.
 */
@Composable
private fun SharedLinkRow(message: ChatMessage, url: String, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val preview = message.linkPreview
    val title = preview?.title?.takeIf { it.isNotBlank() }
        ?: preview?.siteName?.takeIf { it.isNotBlank() }
        ?: message.text.takeIf { it.isNotBlank() }
        ?: url
    ListItem(
        supportingContent = {
            Column {
                Text(
                    displayUrl(url),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(message.timestamp.asDayLabel(), style = MaterialTheme.typography.bodySmall)
            }
        },
        leadingContent = {
            Box(Modifier.size(FILE_ICON_SIZE), contentAlignment = Alignment.Center) {
                val photo = preview?.photo
                if (photo != null) {
                    RemoteImage(
                        fileId = photo.fileId,
                        thumbnailFileId = photo.thumbnailFileId,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(FILE_ICON_CORNER)),
                    )
                } else {
                    Icon(
                        painterResource(Res.drawable.language_24dp),
                        contentDescription = stringResource(Res.string.profile_shared_link),
                    )
                }
            }
        },
        colors = rowColors(),
        modifier = modifier.clickable(onClick = onOpen),
    ) { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) }
}

/**
 * Adresa, kterou zpráva sdílí.
 *
 * Náhled od serveru má přednost — je to ten odkaz, který Telegram ze zprávy vybral. Bez náhledu
 * se vezme první odkaz z entit; zpráva se do záložky dostala proto, že v ní nějaký je.
 */
private fun ChatMessage.sharedUrl(): String? =
    linkPreview?.url ?: entities.firstNotNullOfOrNull { (it.type as? MessageEntityType.Link)?.url }

private val FILE_ICON_SIZE = 44.dp
private val FILE_ICON_CORNER = 8.dp

/**
 * Adresa, jak ji uvidí uživatel.
 *
 * `mailto:` se zahazuje — filtr odkazů od TDLib bere i e-maily a schéma u nich nic neříká;
 * ostatní schémata se nechávají, protože `https` od `tg` odlišit potřeba je.
 */
internal fun displayUrl(url: String): String = url.removePrefix("mailto:")
