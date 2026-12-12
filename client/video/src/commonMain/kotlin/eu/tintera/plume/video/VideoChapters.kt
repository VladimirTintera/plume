package eu.tintera.plume.video

import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType
import eu.tintera.plume.ui.model.formatDuration

/** Kapitola videa: od kdy (ms) a název z řádku popisku; název může být prázdný. */
data class VideoChapter(val startMs: Long, val title: String)

/**
 * Kapitoly z časů v popisku („0:00 Úvod", „2:15 – Demo"). Časy hledá TDLib sám a dává je jako
 * entity [MessageEntityType.MediaTimestamp] (Telegram je v aplikacích dělá klikatelné), takže
 * se tu nic neparsuje z textu — jen se k času vezme zbytek jeho řádku jako název.
 *
 * Kapitoly jsou až od DVOU různých časů v délce videa: jeden čas v popisku („od 3:20 je to
 * dobré") osnova není. Časy za koncem videa se zahodí (popisek může mluvit o jiném videu).
 */
fun videoChapters(text: String, entities: List<MessageEntity>, durationMs: Long): List<VideoChapter> {
    val chapters = entities.mapNotNull { entity ->
        val seconds = (entity.type as? MessageEntityType.MediaTimestamp)?.seconds ?: return@mapNotNull null
        val startMs = seconds * 1000L
        if (durationMs > 0 && startMs >= durationMs) return@mapNotNull null
        val start = entity.offset.coerceIn(0, text.length)
        val end = (entity.offset + entity.length).coerceIn(start, text.length)
        val lineStart = text.lastIndexOf('\n', start - 1) + 1
        val lineEnd = text.indexOf('\n', end).let { if (it < 0) text.length else it }
        // Název = řádek bez času samotného a bez oddělovačů kolem něj („0:00 - Úvod", „Úvod (0:00)").
        val title = (text.substring(lineStart, start) + " " + text.substring(end, lineEnd)).trim(*TITLE_TRIM)
        VideoChapter(startMs, title)
    }
        .distinctBy { it.startMs }
        .sortedBy { it.startMs }
    return if (chapters.size >= 2) chapters else emptyList()
}

private val TITLE_TRIM = charArrayOf(' ', '\t', '-', '–', '—', ':', '|', '•', '·', '(', ')', '[', ']', '.', ',')

/** Kapitola, ve které leží [positionMs]; `null` před první kapitolou nebo bez kapitol. */
fun List<VideoChapter>.chapterAt(positionMs: Long): VideoChapter? = lastOrNull { it.startMs <= positionMs }

/**
 * Kde v posuvníku leží předěly kapitol (zlomek délky) — mezery v dráze na telefonu i televizi.
 * Kapitola od nuly předěl nemá (začátek dráhy) a bez známé délky nejsou žádné.
 */
fun List<VideoChapter>.marks(durationMs: Long): List<Float> =
    if (durationMs <= 0) emptyList() else filter { it.startMs in 1 until durationMs }.map { it.startMs.toFloat() / durationMs }

/** Jak se kapitola jmenuje v seznamu a v ovládání: název z popisku, bez něj její čas („2:15"). */
val VideoChapter.label: String get() = title.ifBlank { formatDuration((startMs / 1000).toInt()) }
