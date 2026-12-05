package eu.tintera.plume.core.video

import org.bytedeco.ffmpeg.avcodec.AVCodec
import org.bytedeco.ffmpeg.avcodec.AVCodecContext
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avformat.AVStream
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.global.avcodec.avcodec_alloc_context3
import org.bytedeco.ffmpeg.global.avcodec.avcodec_find_decoder
import org.bytedeco.ffmpeg.global.avcodec.avcodec_free_context
import org.bytedeco.ffmpeg.global.avcodec.avcodec_open2
import org.bytedeco.ffmpeg.global.avcodec.avcodec_parameters_to_context
import org.bytedeco.ffmpeg.global.avformat.av_find_best_stream
import org.bytedeco.ffmpeg.global.avformat.avformat_find_stream_info
import org.bytedeco.ffmpeg.global.avutil.AV_NOPTS_VALUE
import org.bytedeco.ffmpeg.global.avutil.av_strerror
import org.bytedeco.javacpp.PointerPointer

/**
 * Otevřený dekodér jednoho proudu ([open]): proud, jeho kodek a časová základna
 * ([timeBaseNum] / [timeBaseDen], obě aspoň 1), začátek ([startTs] v jednotkách proudu)
 * a délka ([durationMs], 0 = neznámá).
 */
internal class FfmpegStream(
    val index: Int,
    val stream: AVStream,
    val codec: AVCodecContext,
    val timeBaseNum: Long,
    val timeBaseDen: Long,
    val startTs: Long,
    val durationMs: Long,
) {
    companion object {
        /**
         * Najde v [format] nejlepší proud [mediaType] (`AVMEDIA_TYPE_AUDIO` / `_VIDEO`) a otevře
         * pro něj dekodér s [threads] vlákny (`0` = podle jader). Když se něco nepovede, kodek
         * uvolní sám a vyhodí výjimku; vstup zavírá volající.
         */
        fun open(format: AVFormatContext, mediaType: Int, threads: Int): FfmpegStream {
            avformat_find_stream_info(format, null as PointerPointer<*>?).checked("avformat_find_stream_info")
            val index = av_find_best_stream(format, mediaType, -1, -1, null as AVCodec?, 0)
                .checked("av_find_best_stream")
            val stream = format.streams(index)
            val decoder = avcodec_find_decoder(stream.codecpar().codec_id())
                ?: throw IllegalStateException("avcodec_find_decoder: ${stream.codecpar().codec_id()}")
            val codec = avcodec_alloc_context3(decoder)
            try {
                avcodec_parameters_to_context(codec, stream.codecpar()).checked("avcodec_parameters_to_context")
                codec.thread_count(threads)
                avcodec_open2(codec, decoder, null as AVDictionary?).checked("avcodec_open2")
            } catch (failure: Throwable) {
                avcodec_free_context(codec)
                throw failure
            }

            val timeBase = stream.time_base()
            val num = timeBase.num().toLong().coerceAtLeast(1)
            val den = timeBase.den().toLong().coerceAtLeast(1)
            val start = stream.start_time().takeIf { it != AV_NOPTS_VALUE } ?: 0L
            val durationMs = when {
                stream.duration() != AV_NOPTS_VALUE && stream.duration() > 0 -> stream.duration() * num * 1000 / den
                format.duration() != AV_NOPTS_VALUE && format.duration() > 0 -> format.duration() / 1000
                else -> 0L
            }
            return FfmpegStream(index, stream, codec, num, den, start, durationMs)
        }
    }
}

/** Záporný návratový kód FFmpegu jako výjimka s jeho hláškou ([ffmpegErrorText]). */
internal fun Int.checked(call: String): Int =
    if (this < 0) throw IllegalStateException("$call: ${ffmpegErrorText(this)}") else this

/** Hláška FFmpegu k chybovému kódu (`av_strerror`) i s kódem. */
internal fun ffmpegErrorText(code: Int): String {
    val buffer = ByteArray(ERROR_BUFFER)
    av_strerror(code, buffer, buffer.size.toLong())
    return buffer.decodeToString().substringBefore('\u0000') + " ($code)"
}

private const val ERROR_BUFFER = 256
