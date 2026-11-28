package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.LinkPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SiteLabelTest {

    private fun preview(url: String, siteName: String? = null) = LinkPreview(
        url = url, siteName = siteName, title = "Titulek", description = null, photo = null, largePhoto = false, showAboveText = false,
    )

    @Test
    fun názevWebuMáPřednost() = assertEquals("Example", preview("https://www.example.com/a", siteName = "Example").siteLabel())

    @Test
    fun bezNázvuDoménaBezWww() {
        assertEquals("example.com", preview("https://www.example.com/clanek?x=1#y").siteLabel())
        assertEquals("example.com", preview("http://user:pass@example.com:8080/").siteLabel())
        assertEquals("example.com", preview("example.com/cesta").siteLabel())
    }

    @Test
    fun bezDoményNic() {
        assertNull(preview("tg://resolve?domain=x").siteLabel())
        assertNull(preview("").siteLabel())
    }
}
