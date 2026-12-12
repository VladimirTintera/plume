package eu.tintera.plume.ui.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Název souboru v přehrávači jen tehdy, když o videu něco říká (`meaningfulFileName`). */
class MeaningfulFileNameTest {

    @Test
    fun generatedNamesAreHidden() {
        listOf(
            null,
            "",
            "video.mp4",
            "VID_20261129_183512.mp4",
            "IMG_1234.MOV",
            "PXL_20261129_183512345.TS.mp4",
            "WhatsApp Video 2026-11-29 at 18.35.12.mp4",
            "screen-20260923-231634-1790198166941.mp4",
            "Screen Recording 2026-11-29 at 18.35.12.mov",
            "GX010123.MP4",
            "3f9a2c1e4b5d6e7f8a9b.mp4",
            "123456.mp4",
        ).forEach { assertNull(meaningfulFileName(it), "„$it“ by se ukázat nemělo") }
    }

    @Test
    fun descriptiveNamesStayWithoutExtension() {
        assertEquals("Přednáška 3 – Kotlin", meaningfulFileName("Přednáška 3 – Kotlin.mp4"))
        assertEquals("Video z dovolené", meaningfulFileName("Video z dovolené.mp4"))
        assertEquals("movie trailer", meaningfulFileName("movie trailer.mkv"))
        assertEquals("Koncert", meaningfulFileName("Koncert"))
    }
}

/** Název videa v systémovém ovládání (`videoTitle`). */
class VideoTitleTest {

    @Test
    fun firstCaptionLineWins() {
        assertEquals("Výlet na hory", videoTitle("\n  Výlet na hory  \nDruhý řádek", "Přednáška.mp4"))
    }

    @Test
    fun withoutCaptionTheMeaningfulFileName() {
        assertEquals("Přednáška 3", videoTitle(" \n ", "Přednáška 3.mp4"))
        assertNull(videoTitle("", "VID_20261129_183512.mp4"))
        assertNull(videoTitle("", null))
    }

    @Test
    fun captionKeepsAllLinesAndFallsBackToTheFileName() {
        assertEquals("Výlet\nna hory", videoCaption("Výlet\nna hory", "Přednáška.mp4"))
        assertEquals("Přednáška 3", videoCaption("  ", "Přednáška 3.mp4"))
        assertEquals("", videoCaption("", "VID_20261129_183512.mp4"))
    }
}
