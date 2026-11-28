package eu.tintera.plume.ui.components

import eu.tintera.plume.core.telegram.ChatKind
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Vektorové podklady pod iniciály (`androidMain/res/drawable/avatar_mask_<druh>.xml`) jsou
 * vygenerované z polygonů avataru ([avatarMaskPathData]). Když se tvar změní (bump material3,
 * jiný tvar pro druh), test vypíše nový `pathData` — patří do souboru, jinak by dlaždice
 * a widget kreslily jiný tvar než aplikace.
 */
class AvatarMaskVectorsTest {

    @Test
    fun podkladySedíNaTvarAvataru() {
        ChatKind.entries.forEach { kind ->
            val file = File("src/androidMain/res/drawable/${avatarMaskName(kind)}.xml")
            val actual = Regex("""android:pathData="([^"]*)"""").find(file.readText())?.groupValues?.get(1)
            assertEquals(kind.avatarMaskPathData(), actual, "pathData v ${file.path}")
        }
    }
}
