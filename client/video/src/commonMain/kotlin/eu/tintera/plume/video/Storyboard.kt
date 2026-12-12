package eu.tintera.plume.video

import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.VideoStoryboard
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlin.coroutines.cancellation.CancellationException

/** Dlaždice storyboardu platná od [atMs]: levý horní roh v obrázku ([left], [top], px). */
data class StoryboardFrame(val atMs: Long, val left: Int, val top: Int)

/**
 * Mapa storyboardu (soubor `application/x-tgstoryboardmap`).
 *
 * Formát není nikde popsaný; převzatý z oficiálního klienta pro Android (`VideoSeekPreviewImage.
 * parseStoryBoardMap`): řádky `file=mtproto:<id>`, `frame_width=`, `frame_height=` (rozměry
 * dlaždice — ty dává TDLib i sama) a pak `čas,x,y` — čas v sekundách s desetinnou částí,
 * souřadnice dlaždice v obrázku. Neznámé a vadné řádky se přeskočí, pořadí se srovná.
 */
fun parseStoryboardMap(text: String): List<StoryboardFrame> = text.lineSequence()
    .mapNotNull { line ->
        val parts = line.trim().split(',')
        if (parts.size != 3) return@mapNotNull null
        val seconds = parts[0].toDoubleOrNull() ?: return@mapNotNull null
        val left = parts[1].toIntOrNull() ?: return@mapNotNull null
        val top = parts[2].toIntOrNull() ?: return@mapNotNull null
        StoryboardFrame((seconds * 1000).toLong(), left, top)
    }
    .sortedBy { it.atMs }
    .toList()

/** Dlaždice pro čas [ms]: poslední, která začíná nejpozději v něm (před první ta první). */
fun List<StoryboardFrame>.frameAt(ms: Long): StoryboardFrame? {
    if (isEmpty()) return null
    var low = 0
    var high = lastIndex
    while (low < high) {
        val mid = (low + high + 1) / 2
        if (this[mid].atMs <= ms) low = mid else high = mid - 1
    }
    return this[low]
}

/**
 * Storyboard hrajícího videa, jak ho čte UI ([VideoState.storyboard]): dlaždice podle času
 * ([frames]) v obrázku [imageFileId], každá [tileWidth] × [tileHeight] px. Obrázek si načítá UI
 * (dekódování bitmapy je věc platformy), mapu dlaždic session.
 */
data class StoryboardTiles(
    val frames: List<StoryboardFrame>,
    val imageFileId: Int,
    val tileWidth: Int,
    val tileHeight: Int,
)

/**
 * Dočte mapu storyboardu: počká na stažení souboru mapy (odběr `files.file` stahování spustí)
 * a rozebere ho. `null`, když se mapu nepodařilo přečíst nebo je prázdná — přetáčení pak
 * ukáže snímek z náhledového přehrávače, ne prázdný rámeček.
 */
internal suspend fun loadStoryboard(
    files: FileRepository,
    storyboard: VideoStoryboard,
    readText: suspend (path: String) -> String,
): StoryboardTiles? {
    val path = files.file(storyboard.mapFileId).filterIsInstance<FileState.Ready>().first().path
    val frames = runCatching { parseStoryboardMap(readText(path)) }
        .onFailure { if (it is CancellationException) throw it }
        .getOrDefault(emptyList())
    if (frames.isEmpty()) return null
    return StoryboardTiles(frames, storyboard.imageFileId, storyboard.tileWidth, storyboard.tileHeight)
}
