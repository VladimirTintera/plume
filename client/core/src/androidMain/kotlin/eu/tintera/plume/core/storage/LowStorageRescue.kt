package eu.tintera.plume.core.storage

import android.content.Context
import android.os.StatFs
import co.touchlab.kermit.Logger
import java.io.File

/**
 * Nouzový úklid stažených médií PŘED startem TDLib, když v zařízení skoro nezbývá místo.
 *
 * - **Proč mimo TDLib:** na plném úložišti TDLib nezapíše do své databáze a ukončí proces
 *   (`SIGABRT` ve vlákně `TDL-Sender-Thread`, bez výjimky v Kotlinu). Stane se to hned po
 *   startu, takže aplikace padá pořád dokola a [AutoStorageCleaner] (běží až po přihlášení)
 *   se ke slovu nedostane. Ověřeno na emulátoru TV s úplně zaplněným `/data`.
 * - **Maže soubory přímo z disku**, nejdéle neměněné napřed, dokud volné místo nedosáhne
 *   [targetFreeBytes]. TDLib si chybějící soubor při dalším použití všimne a stáhne ho znovu
 *   (soubory zůstávají na serveru); databázi (`tdlib`) ani přihlášení se to netýká.
 * - **Jen média, která jdou stáhnout znovu** ([MEDIA_DIRECTORIES]): samolepky, avatary
 *   a tapety jsou malé a pořád potřeba. Proces TDLib ještě neběží, takže se nic nestahuje.
 * - Za běhu se o místo stará [AutoStorageCleaner] přes `optimizeStorage`; tohle je jen záchrana
 *   pro stav, kdy už je pozdě.
 *
 * Vrací uvolněné bajty (0, když místa je dost).
 */
fun rescueLowStorage(context: Context, minFreeBytes: Long, targetFreeBytes: Long): Long {
    val logger = Logger.withTag("AutoStorage")
    val free = runCatching { StatFs(context.filesDir.path).availableBytes }.getOrElse { return 0 }
    if (free >= minFreeBytes) return 0
    val files = tdlibFileDirectories(context.filesDir)
        .flatMap { root -> MEDIA_DIRECTORIES.map { File(root, it) } }
        .flatMap { dir -> dir.walkTopDown().filter { it.isFile && it.name != NO_MEDIA }.toList() }
        .sortedBy { it.lastModified() }
    var freed = 0L
    for (file in files) {
        if (free + freed >= targetFreeBytes) break
        val size = file.length()
        if (file.delete()) freed += size
    }
    logger.w { "Málo místa před startem TDLib ($free B volných): smazáno $freed B stažených médií" }
    return freed
}

/** Adresáře souborů TDLib všech účtů (`tdlib-files`, u dalších účtů `accounts/<id>/tdlib-files`). */
private fun tdlibFileDirectories(filesDir: File): List<File> =
    filesDir.walkTopDown().maxDepth(3).filter { it.isDirectory && it.name == TDLIB_FILES }.toList()

private const val TDLIB_FILES = "tdlib-files"
private const val NO_MEDIA = ".nomedia"

/** Podadresáře TDLib s médii, která jdou kdykoli stáhnout znovu (`temp` = rozestahované). */
private val MEDIA_DIRECTORIES = listOf("videos", "video_notes", "temp", "documents", "music", "voice", "animations", "photos")
