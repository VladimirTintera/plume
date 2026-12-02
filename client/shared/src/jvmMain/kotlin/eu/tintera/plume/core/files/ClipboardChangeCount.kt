package eu.tintera.plume.core.files

import co.touchlab.kermit.Logger
import com.sun.jna.Function
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import eu.tintera.plume.core.platform.DesktopOs
import eu.tintera.plume.core.platform.desktopOs

private val logger = Logger.withTag("ClipboardChanges")

/**
 * Počítadlo změn systémové schránky; `null`, když ho systém nemá (Linux) nebo nejde přečíst.
 *
 * AWT nic takového nenabízí: `FlavorListener` se ozve jen při změně TYPŮ, takže text nahrazený
 * jiným textem nepozná, a `ClipboardOwner.lostOwnership` jen tehdy, když schránku zrovna
 * vlastníme. Proto přímo systém přes JNA.
 */
internal fun clipboardChangeCount(): Long? = runCatching {
    when (desktopOs) {
        DesktopOs.Windows -> User32Clipboard.INSTANCE.GetClipboardSequenceNumber().toLong()
        DesktopOs.MacOs -> MacPasteboard.changeCount()
        else -> null
    }
}.onFailure { logger.w(it) { "Počítadlo změn schránky nejde přečíst." } }.getOrNull()

/** Windows: `GetClipboardSequenceNumber` z user32 roste s každou změnou schránky. */
@Suppress("FunctionName")
private interface User32Clipboard : Library {
    fun GetClipboardSequenceNumber(): Int

    companion object {
        val INSTANCE: User32Clipboard by lazy { Native.load("user32", User32Clipboard::class.java) }
    }
}

/**
 * macOS: `[[NSPasteboard generalPasteboard] changeCount]` přes runtime Objective-C. AppKit je
 * v procesu načtený díky AWT; `objc_msgSend` se volá jen s ukazateli, takže varargs na arm64
 * nevadí.
 */
private object MacPasteboard {
    private val objc by lazy { NativeLibrary.getInstance("objc") }
    private val msgSend: Function by lazy { objc.getFunction("objc_msgSend") }
    private val pasteboard: Pointer by lazy {
        val pasteboardClass = objc.getFunction("objc_getClass").invokePointer(arrayOf("NSPasteboard"))
        msgSend.invokePointer(arrayOf(pasteboardClass, selector("generalPasteboard")))
    }
    private val changeCountSelector by lazy { selector("changeCount") }

    fun changeCount(): Long = msgSend.invokeLong(arrayOf(pasteboard, changeCountSelector))

    private fun selector(name: String): Pointer = objc.getFunction("sel_registerName").invokePointer(arrayOf(name))
}
