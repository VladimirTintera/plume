package eu.tintera.plume.video

import eu.tintera.plume.core.telegram.MessageMedia
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PositionKeyTest {
    private fun video(fileKey: String? = "AgAD", isSecret: Boolean = false) = MessageMedia.Video(
        fileId = 1,
        thumbnailFileId = null,
        width = 1280,
        height = 720,
        durationSeconds = 300,
        isSecret = isSecret,
        fileKey = fileKey,
    )

    @Test
    fun keyIsTheFileOnTheServer() {
        assertEquals("AgAD", video().positionKey)
    }

    @Test
    fun disappearingVideoIsNotRemembered() {
        assertNull(video(isSecret = true).positionKey)
    }

    @Test
    fun videoNotOnTheServerYetIsNotRemembered() {
        assertNull(video(fileKey = null).positionKey)
    }
}
