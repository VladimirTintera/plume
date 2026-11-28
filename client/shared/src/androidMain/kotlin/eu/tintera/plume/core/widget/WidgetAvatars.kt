package eu.tintera.plume.core.widget

import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.ui.components.avatarPhotoBitmap
import eu.tintera.plume.ui.components.decodeSampledBitmap
import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Miniatury fotek chatů pro widget v tvaru avataru podle druhu chatu, jako v aplikaci
 * (`filesDir/widget/avatars/<fileId>_<druh>.png`, ořez `avatarPhotoBitmap` z
 * `:client:ui-components`).
 *
 * **Připravují se při zápisu podkladů, ne při kreslení.** Launcher widget překresluje často
 * a dvanáct dekódování plné fotky (stovky kB) by to brzdilo; miniatura 128 px je pár kB
 * a ořez do tvaru je v ní už hotový — Glance obrázek do tvaru oříznout neumí.
 *
 * Soubor se jmenuje podle `fileId` (u dalších účtů se slotem, `fileId` je číslo jednoho klienta):
 * nová fotka chatu má nové id, takže stará miniatura se nikdy nepoužije omylem; druh ve jménu,
 * protože tvar je v miniatuře zapečený. Nepoužívané se po každém zápisu smažou ([prune]).
 */
internal object WidgetAvatars {

    private fun directory(context: Context) = File(context.filesDir, "widget/avatars")

    /** Miniatura fotky [sourcePath] s id [fileId]; vytvoří ji, když ještě není. `null` = nejde. */
    suspend fun thumbnail(context: Context, slot: AccountSlot, fileId: Int, sourcePath: String, kind: ChatKind): String? = withContext(Dispatchers.IO) {
        val shape = kind.name.lowercase()
        val name = if (slot.isPrimary) "${fileId}_$shape" else "${slot.id}_${fileId}_$shape"
        val target = File(directory(context), "$name.png")
        if (target.exists()) return@withContext target.absolutePath
        runCatching {
            val bitmap = decodeSampledBitmap(sourcePath, EDGE) ?: return@runCatching null
            val round = avatarPhotoBitmap(bitmap, kind, EDGE)
            target.parentFile?.mkdirs()
            val temp = File(target.parentFile, "$name.png.tmp")
            temp.outputStream().use { round.compress(Bitmap.CompressFormat.PNG, 100, it) }
            temp.renameTo(target)
            target.absolutePath
        }.getOrNull()
    }

    /** Smaže miniatury, které už žádný chat ve widgetu nepoužívá. */
    suspend fun prune(context: Context, keep: Set<String>) = withContext(Dispatchers.IO) {
        directory(context).listFiles()?.forEach { file -> if (file.absolutePath !in keep) file.delete() }
    }

    /** Strana miniatury v pixelech — widget ji kreslí na 40 dp, tedy do ~120 px. */
    private const val EDGE = 128
}
