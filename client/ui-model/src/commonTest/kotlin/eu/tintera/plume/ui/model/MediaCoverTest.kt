package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.SelfDestructType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Zakrytí média (`mediaCover`, `showsUncovered`) — telefon, televize i hodinky. */
class MediaCoverTest {

    private fun photo(spoiler: Boolean = false, sensitive: Boolean = false, secret: Boolean = false, timer: SelfDestructType? = null) =
        MessageMedia.Photo(fileId = 1, thumbnailFileId = null, fullFileId = 1, width = 10, height = 10, hasSpoiler = spoiler, isSensitive = sensitive, isSecret = secret, selfDestructType = timer)

    @Test
    fun citlivéASpoilerSeZakrývajíDokudSeNeodkryjí() {
        assertEquals(MediaCover.Spoiler, mediaCover(photo(spoiler = true), revealed = false))
        assertEquals(MediaCover.Sensitive, mediaCover(photo(sensitive = true), revealed = false))
        assertNull(mediaCover(photo(spoiler = true), revealed = true))
        assertNull(mediaCover(photo(), revealed = false))
    }

    @Test
    fun mizejícíJeZakrytéVždycky() {
        assertEquals(MediaCover.SelfDestruct, mediaCover(photo(secret = true), revealed = true))
        assertFalse(photo(secret = true).showsUncovered)
    }

    @Test
    fun náhledBezOdkrytíJenUObyčejného() {
        assertTrue(photo().showsUncovered)
        assertFalse(photo(sensitive = true).showsUncovered)
        assertFalse(photo(spoiler = true).showsUncovered)
    }
}
