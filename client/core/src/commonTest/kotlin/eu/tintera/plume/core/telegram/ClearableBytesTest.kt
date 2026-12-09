package eu.tintera.plume.core.telegram

import kotlin.test.Test
import kotlin.test.assertEquals

class ClearableBytesTest {
    private val usage = listOf(
        CategoryUsage(StorageCategory.Videos, bytes = 500, count = 2),
        CategoryUsage(StorageCategory.Stickers, bytes = 40, count = 10),
        CategoryUsage(StorageCategory.Other, bytes = 7, count = 3),
    )

    @Test
    fun defaultClearCountsOnlyMedia() {
        assertEquals(500, usage.clearableBytes())
    }

    @Test
    fun chosenCategoriesAreSummed() {
        assertEquals(540, usage.clearableBytes(setOf(StorageCategory.Videos, StorageCategory.Stickers)))
    }
}
