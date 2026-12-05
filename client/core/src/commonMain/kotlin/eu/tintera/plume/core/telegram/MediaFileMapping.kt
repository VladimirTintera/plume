package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.File
import dev.g000sha256.tdl.dto.Document
import dev.g000sha256.tdl.dto.AlternativeVideo
import dev.g000sha256.tdl.dto.Video
import dev.g000sha256.tdl.dto.Audio
import dev.g000sha256.tdl.dto.VoiceNote
import dev.g000sha256.tdl.dto.Photo
import dev.g000sha256.tdl.dto.PhotoSize
import dev.g000sha256.tdl.dto.Sticker
import dev.g000sha256.tdl.dto.StickerFormatTgs
import dev.g000sha256.tdl.dto.StickerFormatWebm
import dev.g000sha256.tdl.dto.StickerFormatWebp
import dev.g000sha256.tdl.dto.Thumbnail
import dev.g000sha256.tdl.dto.ThumbnailFormatJpeg
import dev.g000sha256.tdl.dto.ThumbnailFormatMpeg4
import dev.g000sha256.tdl.dto.ThumbnailFormatPng
import dev.g000sha256.tdl.dto.ThumbnailFormatWebp
import dev.g000sha256.tdl.dto.ThumbnailFormatWebm
import dev.g000sha256.tdl.dto.ThumbnailFormatTgs
import eu.tintera.plume.core.audio.decodeWaveform

/** Video, jak ho kreslí bublina — sdílí to zpráva s videem i video v anketě. */
internal fun Video.toMedia(
    hasSpoiler: Boolean = false,
    isSensitive: Boolean = false,
    isSecret: Boolean = false,
    selfDestructType: SelfDestructType? = null,
) = MessageMedia.Video(
    fileId = video.id,
    // Náhled ve formátu MPEG-4 (animovaný) obrázek není; Coil ho neotevře.
    thumbnailFileId = thumbnail?.takeIf { it.format !is ThumbnailFormatMpeg4 }?.file?.id,
    width = width,
    height = height,
    durationSeconds = duration,
    hasSpoiler = hasSpoiler,
    isSensitive = isSensitive,
    isSecret = isSecret,
    selfDestructType = selfDestructType,
    supportsStreaming = supportsStreaming,
    mimeType = mimeType,
    minithumbnail = minithumbnail?.toDomain(),
    fileKey = video.remote.uniqueId.ifBlank { null },
    sizeBytes = video.expectedSize,
    hasStickers = hasStickers,
    fileName = fileName.ifBlank { null },
)

/** Přepočítané kvality videa (zpráva i anketa) i s HLS seznamem, viz [VideoQuality]. */
internal fun Array<AlternativeVideo>.toQualities(): List<VideoQuality> = map { alternative ->
    VideoQuality(
        fileId = alternative.video.id,
        width = alternative.width,
        height = alternative.height,
        codec = alternative.codec.lowercase(),
        sizeBytes = alternative.video.expectedSize,
        isOriginal = false,
        hlsFileId = alternative.hlsFile.id,
    )
}

/** Skladba; [fallbackName] je název, když soubor nemá ani titul, ani jméno. Zpráva i článek. */
internal fun Audio.toMedia(fallbackName: String) = MessageMedia.Audio(
    fileId = audio.id,
    title = title.ifBlank { fileName }.ifBlank { fallbackName },
    performer = performer.ifBlank { null },
    fileName = fileName.ifBlank { title }.ifBlank { fallbackName },
    mimeType = mimeType,
    durationSeconds = duration,
    sizeBytes = audio.expectedSize,
    coverFileId = albumCoverThumbnail.picture()?.file?.id,
    coverMinithumbnail = albumCoverMinithumbnail?.toDomain(),
    fileKey = audio.remote.uniqueId.ifBlank { null },
)

/** Hlasovka. V článku se poslech nehlásí, takže je tam vždycky „poslechnutá". */
internal fun VoiceNote.toMedia(isListened: Boolean = true) = MessageMedia.VoiceNote(
    fileId = voice.id,
    durationSeconds = duration,
    waveform = decodeWaveform(waveform),
    isListened = isListened,
    transcript = speechRecognitionResult?.toTranscript(),
    fileKey = voice.remote.uniqueId.ifBlank { null },
)

/** Soubor; [fileName] podává volající, prázdný název se nahrazuje jinde podle místa. */
internal fun Document.toMedia(fileName: String = this.fileName) = MessageMedia.Document(
    fileId = document.id,
    fileName = fileName,
    mimeType = mimeType,
    // `expectedSize` je známá i před stažením; `size` je nula, dokud soubor nedorazí.
    sizeBytes = document.expectedSize,
    thumbnailFileId = thumbnail.picture()?.file?.id,
    thumbnailWidth = thumbnail.picture()?.width ?: 0,
    thumbnailHeight = thumbnail.picture()?.height ?: 0,
)

internal fun Sticker.toMedia(): MessageMedia.Sticker {
    val rasterThumbnail = thumbnail?.takeIf {
        it.format is ThumbnailFormatWebp ||
            it.format is ThumbnailFormatJpeg ||
            it.format is ThumbnailFormatPng
    }

    return MessageMedia.Sticker(
        stickerFileId = sticker.id,
        setId = setId,
        fileId = sticker.id.takeIf { format is StickerFormatWebp },
        animationFileId = sticker.id.takeIf { format is StickerFormatTgs },
        thumbnailFileId = rasterThumbnail?.file?.id,
        videoFileId = sticker.id.takeIf { format is StickerFormatWebm },
        width = width,
        height = height,
        emoji = emoji,
    )
}

/**
 * Obálka sady (`thumbnail` u `StickerSet` / `StickerSetInfo`, 100 × 100) ke kreslení jako
 * samolepka. Autor ji nastavit nemusí — pak je `null` a obálkou je první samolepka sady.
 */
internal fun Thumbnail.toSetCover(setId: Long): MessageMedia.Sticker? {
    val format = format
    if (format !is ThumbnailFormatWebp && format !is ThumbnailFormatPng &&
        format !is ThumbnailFormatTgs && format !is ThumbnailFormatWebm
    ) return null
    return MessageMedia.Sticker(
        stickerFileId = file.id,
        setId = setId,
        fileId = file.id.takeIf { format is ThumbnailFormatWebp || format is ThumbnailFormatPng },
        animationFileId = file.id.takeIf { format is ThumbnailFormatTgs },
        thumbnailFileId = null,
        videoFileId = file.id.takeIf { format is ThumbnailFormatWebm },
        width = width,
        height = height,
        emoji = "",
    )
}

/**
 * Vybere z nabízených velikostí tu k zobrazení a tu nejmenší jako rychlý náhled.
 *
 * TDLib drží fotku v několika velikostech (typy `s`, `m`, `x`, `y`, `w` — od miniatury po originál).
 * Do bubliny se bere největší varianta do [MAX_DISPLAY_EDGE]; originál by u fotky z foťáku znamenal
 * desítky megabajtů kvůli obrázku širokému pár set bodů.
 */
/** Obrázek do karty bota; bere se stejně jako fotka ve zprávě. */
internal fun Photo.toIntroPicture(): MessageMedia.Photo? = toMedia()

internal fun Photo.toMedia(
    hasSpoiler: Boolean = false,
    isSensitive: Boolean = false,
    isSecret: Boolean = false,
    selfDestructType: SelfDestructType? = null,
): MessageMedia.Photo? = photoMedia(
    sizes = sizes.filterNotNull(),
    minithumbnail = minithumbnail,
    hasStickers = hasStickers,
    hasSpoiler = hasSpoiler,
    isSensitive = isSensitive,
    isSecret = isSecret,
    selfDestructType = selfDestructType,
)

/**
 * Výběr velikostí z [sizes] — pro fotku ve zprávě i pro profilovou fotku (`ChatPhoto` nese
 * tytéž `PhotoSize`, jen v jiném obalu). Jedno pravidlo, aby se profilovka v prohlížeči
 * chovala jako fotka ze zprávy.
 */
internal fun photoMedia(
    sizes: List<PhotoSize>,
    minithumbnail: dev.g000sha256.tdl.dto.Minithumbnail?,
    hasSpoiler: Boolean = false,
    isSensitive: Boolean = false,
    isSecret: Boolean = false,
    selfDestructType: SelfDestructType? = null,
    hasStickers: Boolean = false,
): MessageMedia.Photo? {
    val available = sizes.ifEmpty { return null }

    val display = available
        .filter { maxOf(it.width, it.height) <= MAX_DISPLAY_EDGE }
        .maxByOrNull { it.width * it.height }
        // Když jsou všechny varianty větší než práh, vezme se ta nejmenší z nich.
        ?: available.minByOrNull { it.width * it.height }
        ?: return null

    val thumbnail = available.minByOrNull { it.width * it.height }
    // Do prohlížeče patří to nejlepší, co server má — ten strop nad [MAX_DISPLAY_EDGE] platí
    // jen pro bublinu.
    val full = available.maxByOrNull { it.width * it.height } ?: display

    return MessageMedia.Photo(
        fileId = display.photo.id,
        // Když je náhled tentýž soubor jako zobrazovaný, nemá smysl ho stahovat dvakrát.
        thumbnailFileId = thumbnail?.photo?.id?.takeIf { it != display.photo.id },
        fullFileId = full.photo.id,
        width = display.width,
        height = display.height,
        hasSpoiler = hasSpoiler,
        isSensitive = isSensitive,
        isSecret = isSecret,
        selfDestructType = selfDestructType,
        minithumbnail = minithumbnail?.toDomain(),
        hasStickers = hasStickers,
    )
}

/** Rozmazaný náhled ze zprávy; prázdná data jsou jako žádná. */
internal fun dev.g000sha256.tdl.dto.Minithumbnail.toDomain(): Minithumbnail? =
    data.takeIf { it.isNotEmpty() }?.let { Minithumbnail(it, width, height) }

/** Delší hrana zobrazované varianty fotky. Nad tím už jde o zbytečná data. */
private const val MAX_DISPLAY_EDGE = 1280

/**
 * Varianta fotky pro notifikaci: největší do [MAX_NOTIFICATION_EDGE], jinak nejmenší.
 *
 * Menší než do bubliny. Notifikace ji ukáže v pruhu široký pár set bodů a stahuje se v okně
 * pushe, kde rozhoduje každý kilobajt.
 */
internal fun Photo.notificationImage(): File? {
    val available = sizes.filterNotNull().ifEmpty { return null }
    val size = available
        .filter { maxOf(it.width, it.height) <= MAX_NOTIFICATION_EDGE }
        .maxByOrNull { it.width * it.height }
        ?: available.minByOrNull { it.width * it.height }
    return size?.photo
}

private const val MAX_NOTIFICATION_EDGE = 800
