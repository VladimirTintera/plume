package eu.tintera.plume.features.conversation.items

import eu.tintera.plume.ui.model.hasSpoilerCover
import eu.tintera.plume.ui.model.isSelfDestruct
import eu.tintera.plume.features.conversation.aspectRatio
import eu.tintera.plume.features.media.LocalPhotoDescriptions
import androidx.compose.material3.ShapeDefaults
import eu.tintera.plume.core.ui.LocalAutoDownload
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.ui.model.showsLargePreview
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import eu.tintera.plume.core.ui.contextClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.koin.compose.koinInject
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.audio.VoicePlayback
import eu.tintera.plume.core.audio.VoiceSpeed
import eu.tintera.plume.core.files.opensInViewer
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.RemoteImage
import eu.tintera.plume.core.ui.label
import eu.tintera.plume.core.ui.photoKey
import eu.tintera.plume.core.ui.rememberUploadProgress
import eu.tintera.plume.core.ui.sharedNavElement
import eu.tintera.plume.features.conversation.AudioContent
import eu.tintera.plume.features.conversation.VoiceNoteContent
import eu.tintera.plume.features.conversation.photoFrame
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.conversation_cancel_sending
import eu.tintera.plume.resources.media_photo
import eu.tintera.plume.core.telegram.CallRepository
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription

/**
 * Příloha uvnitř bubliny.
 *
 * Fotka si drží **poměr stran z metadat zprávy**, ne z načteného obrázku — díky tomu má bublina
 * správnou výšku od začátku a seznam nepodskočí, až se obrázek dotáhne.
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun MessageAttachment(
    media: MessageMedia,
    messageId: Long,
    onOpen: () -> Unit,
    onRequestMenu: () -> Unit,
    file: FileTransfer = FileTransfer.None,
    voice: VoiceHandlers = VoiceHandlers.None,
    videoNote: VideoNoteHandlers = VideoNoteHandlers.None,
    /** Barva popředí bubliny — v odchozí `primary` bublině nesmí být `primary`. */
    accent: Color = Color.Unspecified,
    /**
     * Tvar fotky a videa, když se kreslí bez bubliny — přebírá zaoblení bubliny, aby snímek
     * navázal na sousedy i na popisek pod sebou. `null` znamená obrázek uvnitř bubliny.
     */
    mediaShape: Shape? = null,
    /** Fotka a video využijí celou nabízenou šířku (u fotky s popiskem, aby se popisek nelámal). */
    fillWidth: Boolean = false,
    emoji: EmojiPlay = EmojiPlay.None,
    /** Akce z karty s vlastními prvky (soutěž: kanály, výherci, podrobnosti). */
    onAction: (MessageAction) -> Unit = {},
) {
    val shape = ShapeDefaults.Medium
    // Náhled souboru zůstává malý čtvereček bez ohledu na tvar bubliny — velké zaoblení bubliny
    // by z 48dp náhledu udělalo kolečko.
    val pictureShape = mediaShape ?: shape

    when (media) {
        is MessageMedia.Photo -> {
            val isSelfDestruct = media.isSelfDestruct
            val reveal = rememberMediaReveal(messageId, media.hasSpoilerCover, selfDestruct = isSelfDestruct)

            if (reveal.expired) {
                ExpiredMediaRow(
                    isVideo = false,
                    accent = accent,
                    modifier = Modifier.contextClickable(
                        onClick = {},
                        onLongClick = onRequestMenu,
                    ),
                )
            } else {
                // Rámeček i jeho pravidla jsou v `photoFrame` (s testy): fotka se zužuje, neořezává.
                BoxWithConstraints {
                    val frame = photoFrame(maxWidth, aspectRatio(media.width, media.height), fillWidth)
                    val revealed = reveal.revealed
                    val spoilerStyle = rememberSpoilerBlurStyle()

                    Box(
                        modifier = Modifier
                            .size(frame)
                            .clip(pictureShape)
                            .sharedNavElement(photoKey(messageId), shape = pictureShape, besidePanes = true)
                            /*
                             * Gesta patří FOTCE, ne celé bublině.
                             *
                             * Kdyby ťuknutí odchytávala bublina, sebralo by ho i odkazům v popisku.
                             * Dlouhý stisk se musí zopakovat tady: potomek s vlastním klikáním ho
                             * nepustí k rodiči, takže by nad fotkou nešla otevřít nabídka.
                             */
                            .contextClickable(onClick = { reveal.tap(onOpen) }, onLongClick = onRequestMenu)
                            // Myší ven do složky (desktop): ostrá verze, a není-li stažená, ta z bubliny.
                            // Mizející a zakrytá fotka ne — tah by obešel, co skrytí chrání.
                            .mediaDragOut(
                                messageId = messageId,
                                fileId = media.fullFileId,
                                fallbackFileId = media.fileId,
                                enabled = !isSelfDestruct && revealed && !file.uploading,
                            ),
                    ) {
                        RemoteImage(
                            fileId = media.fileId,
                            thumbnailFileId = media.thumbnailFileId,
                            placeholder = media.minithumbnail,
                            autoDownload = LocalAutoDownload.current.photos,
                            contentDescription = LocalPhotoDescriptions.current[messageId] ?: stringResource(Res.string.media_photo),
                            // `Crop` dořeší podlahu šířky (extrémně vysoká fotka, fotka s popiskem):
                            // poměr stran zůstává a vidět je prostředek. Jinak není co ořezávat.
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .spoilerBlur(reveal.blurred, revealed = false, spoilerStyle),
                        )

                        if (isSelfDestruct) {
                            SelfDestructBadge(
                                selfDestructType = media.selfDestructType,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        } else if (media.hasSpoilerCover) {
                            SpoilerOverlay(visible = !revealed, sensitive = media.isSensitive)
                        }

                        if (file.uploading) {
                            UploadIndicator(
                                fileId = media.fileId,
                                onCancel = file.onCancelUpload,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                    }
                }
            }
        }

        is MessageMedia.PaidMedia -> PaidMediaPreview(
            media = media,
            shape = pictureShape,
            fillWidth = fillWidth,
            modifier = Modifier.contextClickable(onClick = onOpen, onLongClick = onRequestMenu),
        )

        is MessageMedia.Attachment -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val uploadingFile = media.fileId?.takeIf { file.uploading }
            if (uploadingFile != null) {
                // Místo náhledu průběh: u odesílaného souboru je to jediná informace, která se mění.
                UploadIndicator(fileId = uploadingFile, onCancel = file.onCancelUpload)
            } else {
                media.thumbnailFileId?.let { thumbnail ->
                    RemoteImage(
                        fileId = thumbnail,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp).clip(shape),
                    )
                }
            }
            Text(
                text = media.label.resolve(),
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        is MessageMedia.Product -> ProductCard(media, accent)
        is MessageMedia.Giveaway -> GiveawayCard(media, accent, onAction)
        // Dárek kreslí vlastní blok oznámení (GiftNoticeItem); sem se dostane jen kdyby přestal být oznámením.
        is MessageMedia.Gift -> GiftCard(media, onAction)
        // Příběh je fotka nebo video — kreslí se toutéž cestou, jen se značkou v rohu.
        is MessageMedia.Story -> StoryPreview(
            story = media,
            shape = pictureShape,
            onOpen = onOpen,
            onRequestMenu = onRequestMenu,
        ) { inner ->
            MessageAttachment(
                media = inner,
                messageId = messageId,
                onOpen = onOpen,
                onRequestMenu = onRequestMenu,
                accent = accent,
                mediaShape = mediaShape,
                fillWidth = fillWidth,
            )
        }

        is MessageMedia.Sticker -> StickerImage(
            sticker = media,
            messageId = messageId,
            onRequestMenu = onRequestMenu,
            /*
             * Ťuknutí otevře sadu. Bez vlnky: samolepka je průhledný tvar bez bubliny a obdélníková
             * vlnka přes něj by vypadala jako chyba. Dlouhý stisk se musí zopakovat — potomek
             * s vlastním klikáním ho k bublině nepustí (stejná past jako u fotky).
             */
            modifier = Modifier.contextClickable(
                interactionSource = null,
                indication = null,
                onClick = onOpen,
                onLongClick = onRequestMenu,
            ),
        )
        is MessageMedia.AnimatedEmoji -> AnimatedEmojiImage(
            emoji = media,
            messageId = messageId,
            bursts = emoji.bursts,
            isOutgoing = emoji.isOutgoing,
            onRequestMenu = onRequestMenu,
        )
        is MessageMedia.Dice -> {
            val stake = media.stake
            if (stake == null) {
                DiceImage(media, throwNow = emoji.diceThrow, celebrate = emoji.diceCelebrate, seed = messageId)
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DiceImage(media, throwNow = emoji.diceThrow, celebrate = emoji.diceCelebrate, seed = messageId)
                    DiceStakeLabel(stake)
                }
            }
        }
        is MessageMedia.Location -> LocationMap(
            location = media,
            shape = pictureShape,
            onOpen = onOpen,
            onRequestMenu = onRequestMenu,
            fillWidth = fillWidth,
        )
        is MessageMedia.Animation -> BoxWithConstraints {
            // Stejný rámeček jako fotka a video: GIF na výšku se zúží, místo aby přišel o kraje.
            val reveal = rememberMediaReveal(messageId, media.hasSpoilerCover)
            AnimationBubble(
                animation = media,
                shape = pictureShape,
                onRequestMenu = onRequestMenu,
                modifier = Modifier.size(photoFrame(maxWidth, aspectRatio(media.width, media.height), fillWidth)),
                revealed = reveal.revealed,
                onReveal = reveal::reveal,
                file = file,
            )
        }

        is MessageMedia.Video -> {
            val isSelfDestruct = media.isSelfDestruct
            val reveal = rememberMediaReveal(messageId, media.hasSpoilerCover, selfDestruct = isSelfDestruct)

            if (reveal.expired) {
                ExpiredMediaRow(
                    isVideo = true,
                    accent = accent,
                    modifier = Modifier.contextClickable(
                        onClick = {},
                        onLongClick = onRequestMenu,
                    ),
                )
            } else {
                BoxWithConstraints {
                    // Stejný rámeček jako fotka: video na výšku se zúží, místo aby přišlo o kraje.
                    val frame = photoFrame(maxWidth, media.albumRatio(), fillWidth)
                    val revealed = reveal.revealed
                    VideoThumbnail(
                        video = media,
                        messageId = messageId,
                        uploading = file.uploading,
                        onCancelUpload = file.onCancelUpload,
                        revealed = revealed,
                        isSelfDestruct = isSelfDestruct,
                        shape = pictureShape,
                        modifier = Modifier
                            .size(frame)
                            .clip(pictureShape)
                            // Dlouhý stisk se opakuje — potomek s vlastním klikáním ho k bublině nepustí.
                            .contextClickable(onClick = { reveal.tap(onOpen) }, onLongClick = onRequestMenu)
                            .mediaDragOut(
                                messageId,
                                media.fileId,
                                originalName = media.fileName,
                                enabled = !isSelfDestruct && revealed && !file.uploading,
                            ),
                    )
                }
            }
        }

        // Obrázek nebo video jako soubor, s náhledem, na ploše bez bubliny: velký snímek jako fotka.
        is MessageMedia.Document -> if (mediaShape != null && media.showsLargePreview) {
            LargeDocumentPreview(
                document = media,
                messageId = messageId,
                progress = file.documentProgress(media.fileId),
                uploading = file.uploading,
                onCancelUpload = file.onCancelUpload,
                onOpen = if (opensInViewer(media.fileName, media.mimeType)) onOpen else file.onOpenDocument,
                onRequestMenu = onRequestMenu,
                shape = pictureShape,
                fillWidth = fillWidth,
            )
        } else DocumentContent(
            messageId = messageId,
            document = media,
            progress = file.documentProgress(media.fileId),
            uploading = file.uploading,
            onCancelUpload = file.onCancelUpload,
            // Obrázek a video, které prohlížeč umí, se otevřou v něm; ostatní dostane systém.
            onOpen = if (opensInViewer(media.fileName, media.mimeType)) onOpen else file.onOpenDocument,
            onRequestMenu = onRequestMenu,
            accent = accent,
        )

        is MessageMedia.Call -> CallRow(
            call = media,
            accent = accent,
            onCallBack = if (koinInject<CallRepository>().supported && !media.isGroup) { { onAction(MessageAction.CallBack) } } else null,
            onRequestMenu = onRequestMenu,
        )

        is MessageMedia.VideoNote -> VideoNoteBubble(note = media, handlers = videoNote, onRequestMenu = onRequestMenu)

        is MessageMedia.Contact -> ContactCard(
            contact = media,
            accent = accent,
            onWrite = onOpen,
            onAddContact = { onAction(MessageAction.AddContact) },
        )

        is MessageMedia.Audio -> AudioContent(
            audio = media,
            playback = voice.playback,
            speed = voice.speed,
            onToggle = voice.onToggle,
            onSeek = voice.onSeek,
            onCycleSpeed = voice.onCycleSpeed,
            accent = voice.accent,
            onAccent = voice.onAccent,
        )

        is MessageMedia.VoiceNote -> VoiceNoteContent(
            voice = media,
            playback = voice.playback,
            speed = voice.speed,
            onToggle = voice.onToggle,
            onSeek = voice.onSeek,
            onCycleSpeed = voice.onCycleSpeed,
            accent = voice.accent,
            onAccent = voice.onAccent,
            transcript = voice.transcript,
        )
    }
}

/**
 * Průběh nahrávání odesílané přílohy, s křížkem, který odesílání zruší.
 *
 * Vlnitý kruh z M3 Expressive na tmavém kolečku — musí být čitelný přes jakoukoli fotku, proto
 * závoj `scrim` a bílá, stejně jako ovládání v prohlížeči médií. Dokud TDLib nahrávání neohlásí
 * (připravuje soubor), točí se neurčitě; pak ukazuje skutečný podíl.
 *
 * Křížek uprostřed kruhu je zvyk z Telegramu i jiných klientů: celé kolečko je tlačítko. Klikání
 * je `clickable`, ne `combinedClickable` — dlouhý stisk nad průběhem nabídku otevírat nemusí.
 */
@Composable
internal fun UploadIndicator(fileId: Int, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val progress = rememberUploadProgress(fileId)

    Box(
        modifier
            .size(UPLOAD_INDICATOR_SIZE)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f))
            .clickable(onClickLabel = stringResource(Res.string.conversation_cancel_sending), onClick = onCancel),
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
            CircularWavyProgressIndicator(
                progress = { progress },
                color = Color.White,
                modifier = Modifier.size(36.dp),
            )
        }
    }
}

/** Co bublina potřebuje k hlasovce; u ostatních příloh se nepoužije. */
internal class VoiceHandlers(
    val playback: () -> VoicePlayback?,
    val speed: () -> VoiceSpeed,
    val onToggle: () -> Unit,
    val onSeek: (Float) -> Unit,
    val onCycleSpeed: () -> Unit,
    val accent: Color,
    val onAccent: Color,
    /** Přepis hlasovky (tlačítko a text pod ní); `null` = bez přepisu (kopie v nabídce, náhledy). */
    val transcript: TranscriptState? = null,
) {
    companion object {
        val None = VoiceHandlers({ null }, { VoiceSpeed.Normal }, {}, {}, {}, Color.Unspecified, Color.Unspecified)
    }
}

/**
 * Přenos souboru přílohy: nahrávání odesílané zprávy (s jeho zrušením) a stahování dokumentu,
 * který uživatel otevírá.
 */
internal data class FileTransfer(
    /** Odesílaná zpráva: přes přílohu se kreslí průběh nahrávání. */
    val uploading: Boolean = false,
    val onCancelUpload: () -> Unit = {},
    /** Průběh stahování souboru, který uživatel otevírá; `null`, když se nestahuje. */
    val documentProgress: (fileId: Int) -> Float? = { null },
    val onOpenDocument: () -> Unit = {},
) {
    companion object {
        val None = FileTransfer()
    }
}

/** Kostka a animované emoji: jestli se hází před očima a co z toho uvidí obě strany. */
internal data class EmojiPlay(
    /** Hod kostkou proběhne před očima; jinak je vidět rovnou výsledek (viz [DiceImage]). */
    val diceThrow: Boolean = false,
    /**
     * Výhru hodu oslaví konfety — jen u VLASTNÍHO hodu, který proběhl před očima; server snímek
     * výhry posílá právě kvůli odeslanému hodu (viz [DiceImage]).
     */
    val diceCelebrate: Boolean = false,
    /** Efekty animovaného emoji, které vidí obě strany; `null` = emoji na ťuknutí nereaguje. */
    val bursts: EmojiBursts? = null,
    /** Odchozí zpráva — efekt animovaného emoji letí od ní na druhou stranu. */
    val isOutgoing: Boolean = false,
) {
    companion object {
        val None = EmojiPlay()
    }
}

/** Kolečko s průběhem nahrávání přes přílohu. */
internal val UPLOAD_INDICATOR_SIZE = 48.dp

/**
 * Animované emoji. Menší než samolepka — je to pořád „jedno emoji", ne obrázek — ale větší než
 * znak v `displayLarge`, protože animace má kolem kresby vlastní vzduch.
 */
