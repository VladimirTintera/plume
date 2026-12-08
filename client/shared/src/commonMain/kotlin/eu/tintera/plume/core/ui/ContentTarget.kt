package eu.tintera.plume.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.FocusRequester

/**
 * Komu pole předá vložený nebo přetažený obsah: hotový ([onContent]), chybu přípravy ([onError])
 * a co se zatím kopíruje ([preparing]). Bez [preparing] se obsah ohlásí až hotový.
 */
@Stable
class ContentHandlers(
    val onContent: (KeyboardContent) -> Unit = {},
    val onError: (UiText) -> Unit = {},
    val preparing: PreparingContent? = null,
) {
    companion object {
        val None = ContentHandlers()
    }
}

/**
 * Přetažené soubory, které se ještě kopírují (stav Compose). Video z jiné aplikace má stovky MB
 * a kopie trvá vteřiny; obrazovka za ně mezitím ukáže zástupce nad polem jako u výběru ze sponky
 * ([PendingAttachments]) a odeslání počká. Zapisuje se z hlavního vlákna.
 */
@Stable
class PreparingContent {
    var pending: PendingAttachments by mutableStateOf(PendingAttachments.None)
        private set

    fun add(items: PendingAttachments) {
        pending += items
    }

    /** Hotové (nebo neúspěšné) položky; každá odejde jednou, souběžná se stejným jménem zůstane. */
    fun remove(items: PendingAttachments) {
        pending -= items
    }
}

/** Co pole právě přijme a komu to předat. Plocha ([ContentDropArea]) ho čte až při puštění. */
internal class ContentTarget(
    val acceptAnimations: Boolean,
    val acceptImages: Boolean,
    val acceptVideos: Boolean,
    val acceptFiles: Boolean,
    val handlers: ContentHandlers,
    /** Fokus pro pole — psaní mimo pole ho sem vrátí (desktop, [ContentDropArea]). */
    val focus: FocusRequester? = null,
) {
    val acceptsAny: Boolean get() = acceptAnimations || acceptImages || acceptVideos || acceptFiles
}

/** Pole přihlášené u plochy kolem; `null`, dokud žádné složené není. */
internal class ContentTargetSlot {
    var target: State<ContentTarget>? by mutableStateOf(null)
}

internal val LocalContentTargetSlot = staticCompositionLocalOf<ContentTargetSlot?> { null }

/**
 * Přihlásí pole u plochy kolem ([ContentDropArea]), dokud je složené. O tom, co plocha přijme,
 * tak rozhoduje pole se svými právy; bez pole (kanál jen ke čtení, výběr zpráv) plocha odmítne.
 */
@Composable
internal fun RegisterContentTarget(target: State<ContentTarget>) {
    val slot = LocalContentTargetSlot.current
    DisposableEffect(slot, target) {
        slot?.target = target
        onDispose { if (slot != null && slot.target === target) slot.target = null }
    }
}

/** Jak odejde přetažená položka ([ContentTarget.dropAs]). */
internal enum class DropAs { Animation, Photo, Video, File }

internal const val GIF_TYPE = "image/gif"

/** Statické obrázky, které jdou jako fotka (WebP bývá samolepka z klávesnice). */
internal val STILL_IMAGE_TYPES = listOf("image/png", "image/jpeg", "image/webp")

/**
 * Typy přetahovaného TEXTU (Android `ClipDescription`: prostý text, HTML z prohlížeče, odkaz,
 * intent zástupce aplikace) — ten patří do pole a to ho umí vzít samo. Celou rodinu `text/…`
 * vyřadit nejde, vyřadilo by i soubory `.xml` nebo `.csv`.
 */
private val TEXT_DRAG_TYPES = setOf("text/plain", "text/html", "text/uri-list", "text/vnd.android.intent")

/**
 * Jak odejde přetažená položka typu [type] se jménem [name], nebo `null`, když ji pole nepřijme.
 * GIF jako animace (hned, jako z klávesnice), statický obrázek jako fotka nad polem, video
 * z rodiny MP4 jako VIDEO nad polem ([isFileVideo], jako ze sponky „Soubor") a cokoli jiného
 * jako soubor. Video nesmí jít cestou GIFu z klávesnice (Gboard posílá GIFy jako MP4): odešlo
 * by hned, bez zvuku a bez popisku. Co chat jako médium nepřijme, spadne na soubor, když jsou
 * soubory dovolené.
 */
internal fun ContentTarget.dropAs(type: String, name: String?): DropAs? = when {
    type == GIF_TYPE && acceptAnimations -> DropAs.Animation
    type in STILL_IMAGE_TYPES && acceptImages -> DropAs.Photo
    acceptVideos && isFileVideo(name.orEmpty(), type) -> DropAs.Video
    acceptFiles && type !in TEXT_DRAG_TYPES -> DropAs.File
    else -> null
}

/** Přijme přetahovaný typ? Během tažení se jméno souboru nezná, rozhoduje jen typ. */
internal fun ContentTarget.accepts(type: String): Boolean = dropAs(type, name = null) != null
