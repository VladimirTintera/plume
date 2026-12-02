package eu.tintera.plume.core.files

import eu.tintera.plume.ui.model.DocumentFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.platform.DesktopOs
import eu.tintera.plume.core.platform.desktopOs
import eu.tintera.plume.core.ui.openInSystem
import eu.tintera.plume.core.ui.showLater
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Image
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.SystemFlavorMap
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Skia na desktopu HEIC nedekóduje; takové soubory otevře systém. Video přehraje FFmpeg. */
internal actual fun viewerUnsupportedFormats(): Set<DocumentFormat> = setOf(DocumentFormat.Heic)

/** Desktop: výchozí aplikace systému pro daný typ souboru. */
actual class FileOpener {

    private val logger = Logger.withTag("FileOpener")

    actual fun open(path: String, mimeType: String): Boolean = runCatching {
        val desktop = Desktop.getDesktop().takeIf { Desktop.isDesktopSupported() }
        if (desktop?.isSupported(Desktop.Action.OPEN) == true) desktop.open(File(path)) else openInSystem(File(path).toURI())
        true
    }.getOrElse {
        logger.w(it) { "Soubor nejde otevřít: $path" }
        false
    }
}

/**
 * Desktop galerii nemá; „Uložit do galerie" ukládá do Stažených souborů, pod jménem
 * [savedFileName]. Stejné jméno se nepřepíše, dostane pořadové číslo.
 */
actual class MediaSaver {

    private val logger = Logger.withTag("MediaSaver")

    actual suspend fun save(path: String, fileName: String, isVideo: Boolean): SavedMedia? = withContext(Dispatchers.IO) {
        runCatching {
            val directory = File(System.getProperty("user.home"), "Downloads").apply { mkdirs() }
            SavedMedia(file = File(path).copyTo(uniqueFile(directory, fileName)).path)
        }.getOrElse {
            logger.w(it) { "Soubor se nepodařilo uložit: $path" }
            null
        }
    }
}

private fun uniqueFile(directory: File, fileName: String): File {
    val base = fileName.substringBeforeLast('.')
    val extension = fileName.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
    return generateSequence(1) { it + 1 }
        .map { index -> File(directory, if (index == 1) fileName else "$base ($index)$extension") }
        .first { !it.exists() }
}

@Composable
actual fun rememberSavePermission(): SavePermission = remember {
    object : SavePermission {
        override fun request(onResult: (granted: Boolean) -> Unit) = onResult(true)
    }
}

/**
 * Systémový dialog sdílení desktop z JVM nedostane. Sdílení textu ho proto nahrazuje schránkou;
 * soubor se sdílet nedá — místo toho je kopírování do schránky ([copy]) a „Uložit jako…"
 * ([rememberSaveAs]).
 */
actual class MediaSharer {

    private val logger = Logger.withTag("MediaSharer")

    actual suspend fun share(path: String, fileName: String): Boolean = false

    actual fun shareText(text: String): Boolean = runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
        true
    }.getOrDefault(false)

    /**
     * Do schránky jde **seznam souborů** (Průzkumník a Finder ho vloží jako soubor, Outlook
     * a webové aplikace jako přílohu) a u obrázku navíc **obrázek** (Malování, Word, editor
     * fotek). Obrázek se čte ImageIO; co nepřečte (HEIC, WebP), jde jen jako soubor. Na macOS
     * jde obojí jinudy než přes typy AWT, viz [macClipboardEntries].
     */
    actual suspend fun copy(path: String, fileName: String, isImage: Boolean): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val directory = File(System.getProperty("java.io.tmpdir"), CLIPBOARD_DIRECTORY)
            // Předchozí kopie ve schránce už není; hromadit je by jen plnilo dočasný adresář.
            directory.deleteRecursively()
            directory.mkdirs()
            val copy = linkOrCopy(File(path), File(directory, fileName))
            val image = if (isImage) runCatching { ImageIO.read(copy) }.getOrNull() else null
            val selection = when (desktopOs) {
                DesktopOs.MacOs -> MacClipboardSelection(copy, macClipboardEntries(copy, image))
                else -> FileSelection(copy, image)
            }
            Toolkit.getDefaultToolkit().systemClipboard.setContents(selection, null)
            true
        }.getOrElse {
            logger.w(it) { "Soubor $path se nepodařilo zkopírovat do schránky." }
            false
        }
    }

    actual fun watchClipboard(): ClipboardWatch = ClipboardCountWatch(::clipboardChangeCount)

    /**
     * Pevný odkaz na soubor TDLib pod čitelným jménem, kopie jen tam, kde odkaz nejde (jiný
     * svazek, FAT). Odkaz je hotový hned a nezabere místo: video o 1 GB by se jinak kopírovalo
     * (na SSD Macu ~250 ms, na pomalém disku s antivirem vteřiny) a leželo by na disku dvakrát,
     * dokud ho nenahradí další kopírování. Smazání odkazu soubor TDLib nechá být a smazání
     * souboru TDLib (úklid úložiště) nechá data odkazu.
     */
    private fun linkOrCopy(source: File, target: File): File =
        runCatching { Files.createLink(target.toPath(), source.toPath()).toFile() }
            .getOrElse { source.copyTo(target, overwrite = true) }

    private companion object {
        const val CLIPBOARD_DIRECTORY = "plume-clipboard"
    }
}

/** Soubor ve schránce nebo v tahu ven: seznam s jedním souborem a k obrázku i obrázek sám. */
internal class FileSelection(private val file: File, private val image: Image? = null) : Transferable {

    private val flavors = buildList {
        add(DataFlavor.javaFileListFlavor)
        if (image != null) add(DataFlavor.imageFlavor)
    }

    override fun getTransferDataFlavors(): Array<DataFlavor> = flavors.toTypedArray()

    override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = flavor in flavors

    override fun getTransferData(flavor: DataFlavor): Any = when {
        flavor == DataFlavor.javaFileListFlavor -> listOf(file)
        flavor == DataFlavor.imageFlavor && image != null -> image
        else -> throw UnsupportedFlavorException(flavor)
    }
}

/**
 * Schránka macOS: data pod přesně těmi typy, které má vidět druhá strana, viz [macClipboardEntries].
 *
 * [DataFlavor.javaFileListFlavor] umí, ale nenabízí. AWT zapisuje jen to, co vrátí
 * [getTransferDataFlavors], kdežto pole zprávy v Plume se ptá přímo tohohle objektu, ne obsahu
 * schránky, a soubor v něm hledá přes [isDataFlavorSupported].
 */
internal class MacClipboardSelection(private val file: File, private val entries: List<MacClipboardEntry>) : Transferable {

    override fun getTransferDataFlavors(): Array<DataFlavor> = entries.map { it.flavor }.toTypedArray()

    override fun isDataFlavorSupported(flavor: DataFlavor): Boolean =
        flavor == DataFlavor.javaFileListFlavor || entries.any { it.flavor == flavor }

    override fun getTransferData(flavor: DataFlavor): Any =
        if (flavor == DataFlavor.javaFileListFlavor) {
            listOf(file)
        } else {
            entries.firstOrNull { it.flavor == flavor }?.let { ByteArrayInputStream(it.bytes) }
                ?: throw UnsupportedFlavorException(flavor)
        }
}

/** Data ve schránce pod typem, který doopravdy nesou. */
internal class MacClipboardEntry(val flavor: DataFlavor, val bytes: ByteArray)

/**
 * Obsah schránky macOS: odkaz na soubor a u obrázku skutečné PNG, u fotky v JPEG i její původní data.
 *
 * Typy AWT tu nejdou, Chromium (webové aplikace a Electron) by ze schránky nic nedostal.
 * [DataFlavor.imageFlavor] zapíše do `public.png`, `public.jpeg` i `public.tiff` tatáž data TIFF
 * a po [DataFlavor.javaFileListFlavor] vrací čtení odkazu přes `NSURL` prázdno: Chromium vidí, že
 * odkaz ve schránce je, soubor nedostane a obrázek už nehledá. Proto vlastní typy, které AWT zapíše
 * tak, jak jsou.
 */
internal fun macClipboardEntries(file: File, image: BufferedImage?): List<MacClipboardEntry> {
    val fileUrl = MacClipboardEntry(macFileUrlFlavor, file.toPath().toUri().toString().toByteArray())
    if (image == null) return listOf(fileUrl)
    val bytes = file.readBytes()
    val png = if (bytes.startsWith(PNG_SIGNATURE)) {
        bytes
    } else {
        ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
    }
    return listOfNotNull(
        MacClipboardEntry(macPngFlavor, png),
        MacClipboardEntry(macJpegFlavor, bytes).takeIf { bytes.startsWith(JPEG_SIGNATURE) },
        fileUrl,
    )
}

private val macPngFlavor by lazy { macClipboardFlavor("application/x-plume-png", "public.png") }
private val macJpegFlavor by lazy { macClipboardFlavor("application/x-plume-jpeg", "public.jpeg") }
private val macFileUrlFlavor by lazy { macClipboardFlavor("application/x-plume-file-url", "public.file-url") }

/** Vlastní typ MIME napojený přímo na typ schránky macOS, ať AWT data nepřevádí. */
private fun macClipboardFlavor(mimeType: String, pasteboardType: String): DataFlavor {
    val flavor = DataFlavor("$mimeType; class=java.io.InputStream")
    val flavorMap = SystemFlavorMap.getDefaultFlavorMap() as SystemFlavorMap
    flavorMap.addUnencodedNativeForFlavor(flavor, pasteboardType)
    flavorMap.addFlavorForUnencodedNative(pasteboardType, flavor)
    return flavor
}

private fun ByteArray.startsWith(prefix: ByteArray): Boolean =
    size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }

private val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
private val JPEG_SIGNATURE = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())

actual val fileShareSupported: Boolean = false

actual val copiesAnyFile: Boolean = true

@Composable
actual fun rememberSaveAs(): SaveAsLauncher? = remember {
    object : SaveAsLauncher {
        override fun launch(path: String, fileName: String, onResult: (saved: Boolean?) -> Unit) {
            // Modální dialog ne přímo odsud: volá se z korutiny Compose, viz [showLater].
            FileDialog(null as Frame?, null, FileDialog.SAVE).apply { file = fileName }.showLater { dialog ->
                val name = dialog.file ?: return@showLater onResult(null)
                val target = File(dialog.directory, name)
                onResult(runCatching { File(path).copyTo(target, overwrite = true) }.isSuccess)
            }
        }
    }
}

actual val saveAsSupported: Boolean = true

actual val autosavesToGallery: Boolean = false

/**
 * Windows `explorer /select,<soubor>`, macOS `open -R` — obojí otevře složku se souborem
 * vybraným. Jinde (Linux) jen složka: `Desktop.browseFileDirectory` umí jen některá prostředí.
 */
actual fun revealInFolder(path: String): Boolean = runCatching {
    val file = File(path)
    when (desktopOs) {
        DesktopOs.Windows -> ProcessBuilder("explorer.exe", "/select,${file.absolutePath}").start()
        DesktopOs.MacOs -> ProcessBuilder("open", "-R", file.absolutePath).start()
        else -> {
            val desktop = Desktop.getDesktop().takeIf { Desktop.isDesktopSupported() }
            if (desktop?.isSupported(Desktop.Action.BROWSE_FILE_DIR) == true) desktop.browseFileDirectory(file)
            else openInSystem(file.parentFile.toURI())
        }
    }
    true
}.getOrElse {
    Logger.withTag("MediaSaver").w(it) { "Složku se souborem $path nejde otevřít." }
    false
}
