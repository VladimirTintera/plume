package eu.tintera.plume.core.telegram

import kotlin.test.Test
import kotlin.test.assertEquals

class UploadProgressTest {

    @Test
    fun podilZNahranychBajtu() {
        assertEquals(0.25f, UploadProgress(uploadedBytes = 50, totalBytes = 200).fraction)
    }

    @Test
    fun bezZnameVelikostiJeNula() {
        assertEquals(0f, UploadProgress(uploadedBytes = 50, totalBytes = 0).fraction)
    }

    @Test
    fun odhadMensiNezNahraneNepresahneCelek() {
        assertEquals(1f, UploadProgress(uploadedBytes = 300, totalBytes = 200).fraction)
    }
}
