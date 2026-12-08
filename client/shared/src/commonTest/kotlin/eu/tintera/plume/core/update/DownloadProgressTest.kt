package eu.tintera.plume.core.update

import eu.tintera.plume.core.url.UrlCleaner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Průběh stahování aktualizace a adresa k otevření — Android, iOS i desktop. */
class DownloadProgressTest {

    @Test
    fun průběhStahování() {
        assertNull(downloadProgress(10, 0))
        assertEquals(0.25f, downloadProgress(25, 100))
        assertEquals(1f, downloadProgress(150, 100))
    }

    @Test
    fun adresaKOtevřeníBezSledování() {
        val url = "https://example.com/a?utm_source=x&q=1"
        assertEquals("https://example.com/a?q=1", UrlCleaner.forOpening(url, strip = true))
        assertEquals(url, UrlCleaner.forOpening(url, strip = false))
    }
}
