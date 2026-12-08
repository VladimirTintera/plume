package eu.tintera.plume.core.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ContentTargetTest {
    private fun target(
        animations: Boolean = true,
        images: Boolean = true,
        videos: Boolean = true,
        files: Boolean = true,
    ) = ContentTarget(animations, images, videos, files, ContentHandlers.None)

    @Test
    fun droppedMp4IsVideoNotGif() {
        // Gboard posílá GIFy jako MP4; přetažené MP4 je ale video s popiskem a zvukem.
        assertEquals(DropAs.Video, target().dropAs("video/mp4", "dovolena.mp4"))
        assertEquals(DropAs.Video, target().dropAs("video/quicktime", "IMG_0001.MOV"))
    }

    @Test
    fun gifAndStillImages() {
        assertEquals(DropAs.Animation, target().dropAs("image/gif", "kocka.gif"))
        assertEquals(DropAs.Photo, target().dropAs("image/jpeg", "foto.jpg"))
    }

    @Test
    fun videoOutsideMp4FamilyStaysFile() {
        assertEquals(DropAs.File, target().dropAs("video/webm", "klip.webm"))
    }

    @Test
    fun forbiddenMediaFallsBackToFile() {
        assertEquals(DropAs.File, target(videos = false).dropAs("video/mp4", "dovolena.mp4"))
        assertEquals(DropAs.File, target(animations = false).dropAs("image/gif", "kocka.gif"))
        assertNull(target(videos = false, files = false).dropAs("video/mp4", "dovolena.mp4"))
    }

    @Test
    fun draggedTextBelongsToTheField() {
        assertFalse(target().accepts("text/plain"))
        assertFalse(target().accepts("text/uri-list"))
        // Soubor `.csv` je taky `text/…`, ale přetažený soubor to je.
        assertTrue(target().accepts("text/csv"))
    }

    @Test
    fun videoAcceptedByTypeWhileDragging() {
        // Během tažení se jméno nezná: o videu rozhodne typ.
        assertTrue(target(files = false).accepts("video/mp4"))
        assertFalse(target(videos = false, files = false).accepts("video/mp4"))
    }
}
