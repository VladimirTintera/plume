package eu.tintera.plume.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import eu.tintera.plume.core.telegram.OutgoingAttachment
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * Výběr fotek, videí nebo souborů k odeslání — víc najednou, nejvýš [PICK_LIMIT].
 *
 * Video se nepřekódovává, jen se zkopíruje (iOS ho přebalí do MP4 bez překódování) a přečtou
 * se z něj rozměry, délka a první snímek jako náhled ([VIDEO_THUMBNAIL_EDGE]).
 *
 * Platforma vybere soubor systémovým výběrem (Android Photo Picker / výběr dokumentu, iOS PHPicker /
 * UIDocumentPicker) a **zkopíruje ho do cache aplikace** — TDLib posílá podle cesty a systémové URI
 * neotevře. Fotka se přitom zmenší a uloží jako JPEG (viz [PHOTO_MAX_EDGE]); soubor zůstane beze
 * změny. Žádné oprávnění to nepotřebuje: oba systémové výběry dávají přístup jen k tomu, co
 * uživatel vybral.
 */
interface AttachmentPicker {
    /** Fotky a videa. */
    fun pickMedia()
    fun pickDocument()

    /**
     * Jen zvukové soubory (hudba do profilu). Kde systémový výběr filtr nemá (desktop), je to
     * obyčejný výběr souboru — co není skladba, odmítne volající.
     */
    fun pickAudio() = pickDocument()

    /**
     * Zařízení má fotoaparát a platforma umí vyfotit nebo natočit rovnou do zprávy ([capturePhoto],
     * [captureVideo]). Desktop ne; iOS simulátor kameru nemá, takže tam taky ne.
     */
    val canCapture: Boolean get() = false

    /**
     * Vyfotit systémovým fotoaparátem. Fotka přijde do `onPicked` stejně jako vybraná z galerie,
     * takže čeká nad polem na popisek a jde upravit, odebrat nebo přidat k albu.
     */
    fun capturePhoto() {}

    /** Natočit video systémovým fotoaparátem; přijde do `onPicked` jako vybrané video. */
    fun captureVideo() {}

    /**
     * Kolik vybraných příloh se ještě připravuje (stav Compose). Počet je známý hned po výběru,
     * kopie a náhledy trvají u velkého videa vteřiny — obrazovka mezitím ukáže zástupné dlaždice
     * a řádky, ať je vidět, že výběr zabral. Kde platforma nic nekopíruje (desktop), je prázdné.
     */
    val pending: PendingAttachments get() = PendingAttachments.None
}

/**
 * Jedna vybraná příloha, která se ještě připravuje: kam se nad polem postaví ([media] = fotka nebo
 * video nahoře, jinak řádek souboru) a pod jakým jménem ([name], jen u souborů; jméno je známé
 * hned, kopie trvá). Zástupce tak vypadá jako hotová příloha a po doběhnutí se vymění jen ikona.
 */
@Immutable
data class PendingAttachment(val media: Boolean, val name: String? = null)

/**
 * Přílohy, které už jsou vybrané, ale ještě se připravují, v pořadí výběru. Druh se odhaduje
 * z typu před přípravou; když příprava rozhodne jinak (video, které nejde přečíst, odejde jako
 * soubor), hotová příloha se prostě objeví o oddíl jinde.
 */
@Immutable
data class PendingAttachments(val items: List<PendingAttachment> = emptyList()) {
    val isEmpty: Boolean get() = items.isEmpty()

    /** Kolik dlaždic fotek a videí. */
    val media: Int get() = items.count { it.media }

    /** Řádky souborů v pořadí výběru. */
    val files: List<PendingAttachment> get() = items.filterNot { it.media }

    operator fun plus(other: PendingAttachments) =
        if (other.isEmpty) this else if (isEmpty) other else PendingAttachments(items + other.items)

    /** Odebere hotovou dávku — každou její položku jednou, ať souběžná dávka se stejným jménem zůstane. */
    operator fun minus(other: PendingAttachments): PendingAttachments {
        val rest = items.toMutableList()
        other.items.forEach { rest.remove(it) }
        return PendingAttachments(rest)
    }

    companion object {
        val None = PendingAttachments()

        /** [count] fotek nebo videí (Photo Picker, fotoaparát, galerie) — jméno se u nich neukazuje. */
        fun media(count: Int) = if (count <= 0) None else PendingAttachments(List(count) { PendingAttachment(media = true) })
    }
}

/**
 * [onPicked] dostane přílohy připravené k odeslání **v pořadí výběru** (připravují se souběžně),
 * [onError] hlášku, když se některý soubor nepodařilo připravit — ostatní se přesto předají.
 * Zrušení výběru nevolá nic.
 */
@Composable
expect fun rememberAttachmentPicker(
    onPicked: (List<OutgoingAttachment>) -> Unit,
    onError: (UiText) -> Unit,
): AttachmentPicker

/**
 * Delší strana odesílané fotky.
 *
 * TDLib přijme fotku nejvýš 10 MB a do 10 000 px; fotka z foťáku bývá větší. Telegram ji stejně
 * zmenšuje na 2560 px, takže větší rozlišení by jen prodloužilo nahrávání.
 */
const val PHOTO_MAX_EDGE = 2560

/** Kvalita JPEG odesílané fotky. Pod ní jsou vidět artefakty, nad ní roste velikost bez přínosu. */
const val PHOTO_JPEG_QUALITY = 87

/** Delší strana náhledu videa. TDLib přijme náhled nejvýš 320 × 320. */
const val VIDEO_THUMBNAIL_EDGE = 320

/**
 * Kolik souborů jde vybrat najednou. Album v Telegramu má nejvýš 10 položek, víc se při odeslání
 * rozdělí do několika alb (`attachmentBatches`). Sto je i strop systémového výběru fotek na
 * Androidu (`MediaStore.getPickImagesMaxLimit`).
 */
const val PICK_LIMIT = 100

/**
 * Na čem se vybrané přílohy připravují (kopie, zmenšení fotky, náhled videa): **nejvýš čtyři
 * naráz**. Se stropem 10 stačilo `Dispatchers.IO`, jenže to pustí až 64 souběžných dekódování
 * a sto fotek z foťáku po ~50 MB v bitmapě by na telefonu skončilo pádem na paměť. Pořadí výběru
 * dál drží `awaitAll`.
 */
val AttachmentPrepareDispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(4)

/** Podadresář cache pro připravené přílohy. */
const val OUTGOING_DIRECTORY = "outgoing"

/**
 * Odejde soubor ze sponky „Soubor" jako video (s náhledem a přehrávačem), ne jako obecný soubor?
 * Jen kontejnery z rodiny MP4 (MP4, M4V, QuickTime MOV): ty přehraje každý klient Telegramu
 * a přehrávač na Androidu je umí streamovat. MKV, AVI nebo WebM zůstanou souborem — jako video by
 * se jinde nemusely přehrát vůbec a nic se nepřekódovává.
 *
 * Rozhoduje typ od systému, a když ho poskytovatel nezná (`application/octet-stream`), přípona.
 * Jméno souboru zůstane, jak bylo: TDLib ho pošle s videem (`Video.fileName`) a příjemce ho
 * dostane při uložení.
 */
fun isFileVideo(name: String, mimeType: String? = null): Boolean {
    val type = mimeType?.lowercase()?.substringBefore(';')?.trim()
    if (type != null && type.startsWith("video/")) return type in FILE_VIDEO_TYPES
    return name.substringAfterLast('.', missingDelimiterValue = "").lowercase() in FILE_VIDEO_EXTENSIONS
}

private val FILE_VIDEO_TYPES = setOf("video/mp4", "video/x-m4v", "video/quicktime")
private val FILE_VIDEO_EXTENSIONS = setOf("mp4", "m4v", "mov")

/** Jak odejde soubor ze sponky „Soubor" (i sdílený do aplikace) — Android i iOS. */
enum class PickedFileKind {
    /** Skladba s názvem, interpretem a obalem ze značek; nejde-li přečíst, soubor. */
    Audio,

    /** Video ([isFileVideo]); bez obrazové stopy ([hasPicture]) nebo nečitelné soubor s náhledem. */
    Video,

    /** Soubor beze změny, s náhledem, je-li to obrázek nebo video. */
    Document,
}

/**
 * Jak soubor odejde: zvuk jako skladba, video z rodiny MP4 jako video (jen když [videos] — export
 * chatu ze sdílení nechává video souborem, import páruje přílohy podle jmen), zbytek jako soubor.
 * Platforma pozná jen typ souboru (Android z `ContentResolver`, iOS z přípony přes `UTType`).
 */
fun pickedFileKind(isAudio: Boolean, isVideo: Boolean, videos: Boolean): PickedFileKind = when {
    isAudio -> PickedFileKind.Audio
    videos && isVideo -> PickedFileKind.Video
    else -> PickedFileKind.Document
}

/** Video má obrazovou stopu (rozměry); bez ní odejde jako soubor. */
val OutgoingAttachment.Video.hasPicture: Boolean get() = width > 0 && height > 0

/** Jméno náhledu vedle souboru [fileName]: `thumbnail.jpg`, u souboru téhož jména `preview.jpg`, ať ho nepřepíše. */
fun previewFileName(fileName: String): String = if (fileName == THUMBNAIL_NAME) "preview.jpg" else THUMBNAIL_NAME

internal const val THUMBNAIL_NAME = "thumbnail.jpg"

