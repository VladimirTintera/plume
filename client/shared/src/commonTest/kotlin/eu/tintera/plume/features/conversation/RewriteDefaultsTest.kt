package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.ai.RewriteStyle
import eu.tintera.plume.core.telegram.CompositionDefaults
import eu.tintera.plume.core.telegram.TextStyleOption
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Které volby přepisu jde uložit jako výchozí úpravu chatu ([asDefaults]). */
class RewriteDefaultsTest {

    @Test
    fun volbyOdServeruSeUlozi() {
        assertEquals(CompositionDefaults(fixText = true), RewriteChoice.ServerFix.asDefaults())
        assertEquals(CompositionDefaults(translateTo = "en"), RewriteChoice.ServerTranslate("en").asDefaults())
        assertEquals(CompositionDefaults(addEmojis = true), RewriteChoice.ServerEmoji.asDefaults())
        assertEquals(CompositionDefaults(styleName = "formal"), RewriteChoice.ServerStyle(TextStyleOption("formal", "Formal")).asDefaults())
        val combined = CompositionDefaults(translateTo = "de", addEmojis = true)
        assertEquals(combined, RewriteChoice.ServerDefaults(combined).asDefaults())
    }

    @Test
    fun prepisVTelefonuServerNeulozi() {
        assertNull(RewriteChoice.Local(RewriteStyle.entries.first()).asDefaults())
        assertNull(RewriteChoice.LocalTranslate("en").asDefaults())
    }
}
