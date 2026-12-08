package eu.tintera.plume.core.audio

import eu.tintera.plume.core.telegram.OutgoingAttachment
import eu.tintera.plume.core.telegram.OutgoingThumbnail
import eu.tintera.plume.core.ui.VIDEO_THUMBNAIL_EDGE
import eu.tintera.plume.core.ui.writeJpeg
import eu.tintera.plume.core.video.FfmpegInput
import eu.tintera.plume.core.video.checked
import eu.tintera.plume.core.video.ffmpegErrorText
import eu.tintera.plume.core.video.openInput
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.roundToInt
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avformat.AVStream
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.avutil.AVDictionaryEntry
import org.bytedeco.ffmpeg.global.avformat.AV_DISPOSITION_ATTACHED_PIC
import org.bytedeco.ffmpeg.global.avformat.avformat_find_stream_info
import org.bytedeco.ffmpeg.global.avutil.AVMEDIA_TYPE_AUDIO
import org.bytedeco.ffmpeg.global.avutil.AV_NOPTS_VALUE
import org.bytedeco.ffmpeg.global.avutil.av_dict_get
import org.bytedeco.javacpp.PointerPointer

/**
 * Skladba ze značek souboru (název, interpret, délka, obal alba) přes FFmpeg — totéž, co na
 * Androidu dává `MediaMetadataRetriever` a na iOS `AVURLAsset`. `null`, když soubor zvukový
 * proud nemá (FFmpeg ho otevře, ale je to třeba obrázek s příponou `.mp3`); výjimka, když ho
 * FFmpeg neotevře vůbec. Obojí volající pošle jako obyčejný soubor.
 *
 * - **Značky se hledají v kontejneru, pak u zvukového proudu.** MP3 (ID3), M4A a FLAC je nesou
 *   v kontejneru, Ogg (Vorbis, Opus) u proudu. Klíče jsou bez ohledu na velikost písmen
 *   (`av_dict_get` bez `AV_DICT_MATCH_CASE`): Vorbis píše `TITLE`, ID3 se převádí na `title`.
 * - **Obal je proud s `AV_DISPOSITION_ATTACHED_PIC`**: FFmpeg z ID3 `APIC`, MP4 `covr` i FLAC
 *   `PICTURE` udělá „video" s jediným paketem — hotovým JPEG nebo PNG. Zmenší se na
 *   [VIDEO_THUMBNAIL_EDGE] jako na mobilech a uloží jako JPEG do dočasného souboru (desktop
 *   skladbu nekopíruje, takže vedle ní nic ukládat nejde). Obal, který nejde přečíst, se vynechá.
 */
internal fun readAudioTags(file: File): OutgoingAttachment.Audio? =
    openInput(FfmpegInput.File(file.path), ::ffmpegErrorText).use { opened ->
        val format = opened.format
        avformat_find_stream_info(format, null as PointerPointer<*>?).checked("avformat_find_stream_info")
        val streams = (0 until format.nb_streams()).map { format.streams(it) }
        val audio = streams.firstOrNull { it.codecpar().codec_type() == AVMEDIA_TYPE_AUDIO } ?: return@use null
        fun tag(key: String) = (format.metadata().text(key) ?: audio.metadata().text(key))
        OutgoingAttachment.Audio(
            path = file.path,
            title = tag("title"),
            performer = tag("artist") ?: tag("album_artist"),
            durationSeconds = ((durationMs(format, audio) + 500) / 1000).toInt(),
            cover = streams.firstOrNull { it.disposition() and AV_DISPOSITION_ATTACHED_PIC != 0 }
                ?.let { runCatching { cover(it) }.getOrNull() },
        )
    }

/** Délka v ms: proudu, jinak kontejneru (MP3 bez hlavičky Xing ji má jen odhadnutou), jinak 0. */
private fun durationMs(format: AVFormatContext, audio: AVStream): Long {
    val timeBase = audio.time_base()
    val num = timeBase.num().toLong()
    val den = timeBase.den().toLong()
    return when {
        audio.duration() != AV_NOPTS_VALUE && audio.duration() > 0 && num > 0 && den > 0 -> audio.duration() * num * 1000 / den
        format.duration() != AV_NOPTS_VALUE && format.duration() > 0 -> format.duration() / 1000
        else -> 0L
    }
}

private fun AVDictionary?.text(key: String): String? {
    if (this == null || isNull) return null
    val entry: AVDictionaryEntry = av_dict_get(this, key, null as AVDictionaryEntry?, 0) ?: return null
    if (entry.isNull) return null
    return entry.value()?.getString("UTF-8")?.trim()?.takeIf { it.isNotEmpty() }
}

private fun cover(stream: AVStream): OutgoingThumbnail? {
    val packet = stream.attached_pic()
    val size = packet.size()
    if (size <= 0) return null
    val bytes = ByteArray(size)
    packet.data().get(bytes, 0, size)
    val picture = ImageIO.read(ByteArrayInputStream(bytes)) ?: return null
    val scale = minOf(1.0, VIDEO_THUMBNAIL_EDGE.toDouble() / maxOf(picture.width, picture.height))
    val width = (picture.width * scale).roundToInt().coerceAtLeast(1)
    val height = (picture.height * scale).roundToInt().coerceAtLeast(1)
    // JPEG průhlednost neunese; obal s ní (PNG) se podloží bílou.
    val rgb = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
    rgb.createGraphics().apply {
        color = Color.WHITE
        fillRect(0, 0, width, height)
        setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        drawImage(picture, 0, 0, width, height, null)
        dispose()
    }
    val target = File.createTempFile("plume-cover-", ".jpg")
    writeJpeg(rgb, target)
    return OutgoingThumbnail(path = target.path, width = width, height = height)
}

/** Přípony, u kterých se zkouší skladba; ostatní soubory FFmpeg ani neotevírá. */
internal val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "flac", "ogg", "oga", "opus", "wav", "wma", "alac", "aiff", "aif")
