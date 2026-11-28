package eu.tintera.plume.core.files

import eu.tintera.plume.ui.model.DocumentFormat
import eu.tintera.plume.ui.model.documentFormat

/**
 * Otevře se soubor v prohlížeči médií, nebo ho předáme systému?
 *
 * Tady už rozhoduje platforma, ne jen formát: prohlížeč kreslí přes Coil a přehrává přes
 * ExoPlayer / AVPlayer a každá strana umí něco jiného (viz [viewerUnsupportedFormats]). Co
 * prohlížeč neotevře, jde systému — stejně jako soubor, který obrázkem ani videem není.
 */
fun opensInViewer(fileName: String, mimeType: String): Boolean {
    val format = documentFormat(fileName, mimeType) ?: return false
    return format !in viewerUnsupportedFormats()
}

/** Formáty, které prohlížeč médií na téhle platformě neotevře. */
internal expect fun viewerUnsupportedFormats(): Set<DocumentFormat>
