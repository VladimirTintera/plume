package eu.tintera.plume.core.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.content.Intent
import android.provider.DocumentsContract
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.files.outgoingVideoName
import eu.tintera.plume.core.telegram.OutgoingAnimation
import eu.tintera.plume.core.telegram.OutgoingAttachment
import eu.tintera.plume.core.telegram.OutgoingThumbnail
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.video.mp4IndexBeforeData
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.attachment_camera_permission
import eu.tintera.plume.resources.attachment_camera_unavailable
import eu.tintera.plume.resources.attachment_prepare_failed
import java.io.File
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone

/**
 * Android: Photo Picker (`PickMultipleVisualMedia`) na fotky a videa, `OpenMultipleDocuments` na soubory.
 *
 * Photo Picker nepotřebuje žádné oprávnění ke čtení médií a na starších Androidech ho dodává
 * aktualizace Google Play služeb, jinak spadne na systémový výběr dokumentů.
 */
@Composable
actual fun rememberAttachmentPicker(
    onPicked: (List<OutgoingAttachment>) -> Unit,
    onError: (UiText) -> Unit,
): AttachmentPicker {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    val failed by rememberUpdatedState(onError)

    var preparing by remember { mutableStateOf(PendingAttachments.None) }

    /**
     * [describe] říká, kam se položka nad polem zařadí a pod jakým jménem, než je hotová (viz
     * [PendingAttachment]); `null` = všechno jsou fotky a videa (Photo Picker, fotoaparát).
     */
    fun prepare(uris: List<Uri>, describe: ((Uri) -> PendingAttachment)? = null, block: (Context, Uri) -> OutgoingAttachment) {
        if (uris.isEmpty()) return
        scope.launch {
            // Typ a jméno od poskytovatele jsou dotazy do cizího procesu — mimo hlavní vlákno, ale
            // hned: zástupné řádky mají naskočit dřív, než se začne kopírovat.
            val waiting = if (describe == null) {
                PendingAttachments.media(uris.size)
            } else {
                withContext(Dispatchers.IO) {
                    PendingAttachments(uris.map { runCatching { describe(it) }.getOrDefault(PendingAttachment(media = false)) })
                }
            }
            preparing += waiting
            // Kopie a zmenšení fotek jsou práce na disku a procesoru — mimo hlavní vlákno, souběžně.
            // `awaitAll` drží pořadí výběru.
            val results = try {
                uris
                    .map { uri -> async(AttachmentPrepareDispatcher) { runCatching { block(context, uri) } } }
                    .awaitAll()
            } finally {
                preparing -= waiting
            }
            results.forEach { result ->
                result.exceptionOrNull()?.let { failure ->
                    Logger.withTag("Attachments").w(failure) { "Přílohu se nepodařilo připravit." }
                }
            }
            val prepared = results.mapNotNull { it.getOrNull() }
            if (prepared.isNotEmpty()) picked(prepared)
            if (prepared.size < results.size) failed(UiText(Res.string.attachment_prepare_failed))
        }
    }

    val photoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = systemPickLimit()),
    ) { uris -> prepare(uris, block = ::prepareVisual) }
    val documentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        prepare(uris.take(PICK_LIMIT), describe = { pendingFile(context, it) }) { ctx, uri -> prepareFile(ctx, uri) }
    }
    val audioLauncher = rememberLauncherForActivityResult(OpenAudio()) { uri ->
        uri?.let { audio -> prepare(listOf(audio), describe = { pendingFile(context, it) }) { ctx, u -> prepareFile(ctx, u) } }
    }

    /*
     * Soubor, do kterého fotoaparát zapisuje. Fotoaparát je jiná aplikace a systém mezitím smí
     * proces Plume ukončit; výsledek pak doručí nově složené obrazovce a cestu by bez
     * `rememberSaveable` nikdo neznal — fotka by zůstala ležet v cache a do zprávy se nedostala.
     */
    var captureTarget by rememberSaveable { mutableStateOf<String?>(null) }

    fun captured(success: Boolean) {
        val file = captureTarget?.let(::File) ?: return
        captureTarget = null
        // Zpět z fotoaparátu nic nevyfotí, ale prázdný soubor po sobě nechá.
        if (!success || file.length() == 0L) {
            file.delete()
            return
        }
        prepare(listOf(cameraUri(context, file))) { ctx, uri ->
            // Zmenšená fotka a video jdou do `outgoing`; originál z fotoaparátu už není potřeba.
            try {
                prepareVisual(ctx, uri)
            } finally {
                file.delete()
            }
        }
    }

    val takePhotoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture(), ::captured)
    val captureVideoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo(), ::captured)

    /*
     * Fotoaparát se spouští záměrem, ale aplikace, která má CAMERA v manifestu (kvůli kolečkům ji
     * Plume má), ho bez uděleného oprávnění spustit nesmí — `ACTION_IMAGE_CAPTURE` skončí
     * `SecurityException`. Napřed se proto ptá na oprávnění, jako u koleček.
     */
    var pendingCapture by rememberSaveable { mutableStateOf<Boolean?>(null) }

    fun launchCapture(video: Boolean) {
        val file = cameraFile(context, video)
        captureTarget = file.absolutePath
        val uri = cameraUri(context, file)
        try {
            if (video) captureVideoLauncher.launch(uri) else takePhotoLauncher.launch(uri)
        } catch (e: ActivityNotFoundException) {
            // Fotoaparát je, ale aplikace, která by záměr přijala, ne (zakázaná, firemní profil).
            Logger.withTag("Attachments").w(e) { "Fotoaparát nejde otevřít." }
            captureTarget = null
            file.delete()
            failed(UiText(Res.string.attachment_camera_unavailable))
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val video = pendingCapture ?: return@rememberLauncherForActivityResult
        pendingCapture = null
        if (granted) launchCapture(video) else failed(UiText(Res.string.attachment_camera_permission))
    }

    fun capture(video: Boolean) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            launchCapture(video)
        } else {
            pendingCapture = video
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }

    return remember(photoLauncher, documentLauncher, audioLauncher, takePhotoLauncher, captureVideoLauncher, cameraPermissionLauncher) {
        object : AttachmentPicker {
            override fun pickMedia() =
                photoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))

            override fun pickDocument() = documentLauncher.launch(arrayOf("*/*"))

            override fun pickAudio() = audioLauncher.launch(arrayOf("audio/*"))

            override val canCapture = hasCamera

            override fun capturePhoto() = capture(video = false)

            override fun captureVideo() = capture(video = true)

            override val pending: PendingAttachments get() = preparing
        }
    }
}

/**
 * Soubor pro fotoaparát v `cache/camera`, pojmenovaný jako ve fotoaparátu (`IMG_20261026_141500.jpg`)
 * — jméno videa TDLib posílá, a „VID_…" řekne příjemci víc než náhodné id. Přípona rozhoduje
 * o typu obsahu, který FileProvider ohlásí, a podle něj se pak příloha připraví jako video.
 */
private fun cameraFile(context: Context, video: Boolean): File {
    val directory = File(context.cacheDir, CAMERA_DIRECTORY).apply { mkdirs() }
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
    return File(directory, if (video) "VID_$stamp.mp4" else "IMG_$stamp.jpg")
}

/**
 * URI, které smí fotoaparát (jiná aplikace) zapsat. Provider s dokumenty z chatu; cestu
 * `camera/` má v `res/xml/documents.xml`. `TakePicture` / `CaptureVideo` přidají příznak zápisu
 * do záměru samy (`ClipData` + `FLAG_GRANT_WRITE_URI_PERMISSION`).
 */
private fun cameraUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.documents", file)

/** Podadresář cache, kam zapisuje fotoaparát; sedí s `res/xml/documents.xml` v aplikaci. */
private const val CAMERA_DIRECTORY = "camera"

/** Jméno videa, o kterém poskytovatel nic neřekl; [outgoingVideoName] ho nahradí datem natočení. */
private const val FALLBACK_VIDEO_NAME = "video.mp4"

/**
 * Výběr jedné skladby. S filtrem na zvukové typy ukazuje systémový výběr v úvodních „Nedávných"
 * prázdno (ověřeno na emulátoru, Android 16) a ke skladbám by se muselo bočním menu; otevře se
 * proto rovnou v kořeni Audio poskytovatele médií (`EXTRA_INITIAL_URI`). Kde ho systém nemá,
 * extra ignoruje a začne, kde je zvyklý.
 */
private class OpenAudio : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).putExtra(
            DocumentsContract.EXTRA_INITIAL_URI,
            DocumentsContract.buildRootUri("com.android.providers.media.documents", "audio_root"),
        )
}

/** Photo Picker vrací fotky i videa pomíchané; rozhoduje typ obsahu. */
internal fun prepareVisual(context: Context, uri: Uri): OutgoingAttachment =
    if (context.contentResolver.getType(uri)?.startsWith("video/") == true) {
        prepareVideo(context, uri)
    } else {
        preparePhoto(context, uri)
    }

/**
 * Zkopíruje video beze změny a přečte z něj, co server sám nezjistí: rozměry, délku a první snímek.
 *
 * **Rozměry se otáčejí podle metadat.** Video z foťáku na výšku je uložené naležato s příznakem
 * otočení; bez prohození by bublina měla poměr stran na šířku. Snímek z `getFrameAtTime` už
 * otočený je.
 *
 * Nepřekódovává se (to by znamenalo MediaCodec a minuty práce u delšího videa) ani nepřebaluje.
 * `streamable` (příznak `supportsStreaming`) podle skutečné stavby souboru ([indexBeforeData]):
 * u MP4 z foťáku bývá index na konci, video z jiné aplikace ho mívá na začátku.
 */
private fun prepareVideo(context: Context, uri: Uri): OutgoingAttachment.Video {
    val name = displayName(context, uri) ?: FALLBACK_VIDEO_NAME
    val target = outgoingFile(context, name)
    requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
        copyBounded(input, target)
    }
    return videoAt(target) { recordedAt ->
        renamedByRecordingDate(target, displayName = name.takeIf { it != FALLBACK_VIDEO_NAME }, recordedAt)
    }
}

/**
 * Video, které už leží v `outgoing` ([target]): rozměry, délka, náhled a příznak streamování.
 * [rename] dostane datum natočení z hlavičky a vrátí soubor, pod kterým video odejde — galerie
 * tak číselné jméno nahradí datem ([renamedByRecordingDate]). Soubor ze sponky „Soubor" si
 * jméno nechává: vybral ho uživatel i se jménem.
 */
private fun videoAt(target: File, rename: (recordedAt: String?) -> File = { target }): OutgoingAttachment.Video {
    val video = videoMetadata(target)
    val named = rename(video.recordedAt)
    return OutgoingAttachment.Video(
        path = named.absolutePath,
        width = video.width,
        height = video.height,
        durationSeconds = video.durationSeconds,
        thumbnail = video.thumbnail,
        streamable = indexBeforeData(named),
    )
}

/**
 * Přejmenuje kopii, když jméno od poskytovatele nic neříká (Google Fotky hlásí číslo položky,
 * `2143.mp4`), na datum natočení (`VID_20261125_192900.mp4`), viz [outgoingVideoName]. Jméno
 * je až po přečtení hlavičky, proto se kopie přejmenuje, ne pojmenuje rovnou. Nepovede-li se
 * to, odejde video pod jménem, které přišlo.
 */
private fun renamedByRecordingDate(target: File, displayName: String?, recordedAt: String?): File {
    val name = outgoingVideoName(displayName, recordedAt, TimeZone.currentSystemDefault())
    if (name == target.name) return target
    val renamed = File(target.parentFile, name.replace('/', '_').replace('\\', '_'))
    return if (target.renameTo(renamed)) renamed else target
}

/**
 * Leží v MP4 index (`moov`) před daty? Jen pak se smí poslat `supportsStreaming`: příjemce
 * podle něj přehrává soubor od začátku, jak se stahuje. Čtou se jen hlavičky boxů nejvyšší
 * úrovně ([mp4IndexBeforeData]); co není MP4 nebo nejde přečíst, odejde bez příznaku.
 */
private fun indexBeforeData(target: File): Boolean = try {
    RandomAccessFile(target, "r").use { file ->
        mp4IndexBeforeData(file.length()) { offset, count ->
            // `count` nikdy nesahá za konec souboru (hlídá to volaný).
            ByteArray(count).also { bytes ->
                file.seek(offset)
                file.readFully(bytes)
            }
        }
    }.also { Logger.withTag("VideoMetadata").d { "Index ${if (it) "před daty" else "za daty nebo neznámý"}: ${target.name}" } }
} catch (failure: Exception) {
    Logger.withTag("VideoMetadata").w(failure) { "Stavbu MP4 nejde přečíst, video odejde bez streamování." }
    false
}

/**
 * Délka podle posledního vzorku. **Fragmentované MP4 délku v hlavičce nemá** (`mvhd` 0, bez
 * `mehd` — kolečko z kamery, viz `FragmentedVideoNoteMuxer`) a `MediaMetadataRetriever` pak
 * vrátí nulu; kolečko by se tvářilo jako vteřinové. `MediaExtractor` projde fragmenty a čas
 * posledního vzorku zná. Projde se jen hlavička vzorků, ne obsah — u minuty kolečka zlomek vteřiny.
 */
private fun lastSampleTimeMs(target: File): Long {
    val extractor = MediaExtractor()
    return try {
        extractor.setDataSource(target.absolutePath)
        for (track in 0 until extractor.trackCount) extractor.selectTrack(track)
        var lastUs = 0L
        while (extractor.sampleTime >= 0) {
            lastUs = maxOf(lastUs, extractor.sampleTime)
            if (!extractor.advance()) break
        }
        lastUs / 1000
    } catch (failure: Exception) {
        Logger.withTag("VideoMetadata").w(failure) { "Délku videa nejde dopočítat ze vzorků." }
        0L
    } finally {
        extractor.release()
    }
}

/**
 * Poměr stran pixelu (šířka ku výšce) první obrazové stopy; `1`, když ho soubor neuvádí.
 *
 * **`MediaMetadataRetriever` (a s ním MediaStore) hlásí ULOŽENÉ rozměry** a poměr pixelu
 * pomíjí: video 720 × 720 s SAR 9 : 16 (`pasp` v MP4, zobrazuje se 405 × 720) by odešlo jako
 * 720 × 720 a Telegram by ho všude kreslil jako čtverec — rozměry ve zprávě bere od nás, sám
 * je neměří. Poměr zná `MediaExtractor`. Klíče `sar-width` / `sar-height` jsou veřejné
 * (`KEY_PIXEL_ASPECT_RATIO_*`) až od Androidu 11, extraktor je ale plní i dřív; kde chybí,
 * zůstanou uložené rozměry jako dosud.
 */
private fun pixelAspect(target: File): Float {
    val extractor = MediaExtractor()
    return try {
        extractor.setDataSource(target.absolutePath)
        val format = (0 until extractor.trackCount)
            .map(extractor::getTrackFormat)
            .firstOrNull { it.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }
        val width = format?.takeIf { it.containsKey(SAR_WIDTH) }?.getInteger(SAR_WIDTH) ?: 0
        val height = format?.takeIf { it.containsKey(SAR_HEIGHT) }?.getInteger(SAR_HEIGHT) ?: 0
        if (width > 0 && height > 0) width.toFloat() / height else 1f
    } catch (failure: Exception) {
        Logger.withTag("VideoMetadata").w(failure) { "Poměr pixelu videa nejde přečíst." }
        1f
    } finally {
        extractor.release()
    }
}

/** `MediaFormat.KEY_PIXEL_ASPECT_RATIO_WIDTH` / `_HEIGHT` (API 30), tady i pro starší systémy. */
private const val SAR_WIDTH = "sar-width"
private const val SAR_HEIGHT = "sar-height"

internal class VideoMetadata(
    val width: Int,
    val height: Int,
    val durationSeconds: Int,
    val thumbnail: OutgoingThumbnail?,
    /** Datum natočení z hlavičky (`METADATA_KEY_DATE`, `20261125T182900.000Z`), viz [outgoingVideoName]. */
    val recordedAt: String? = null,
)

/** Rozměry (po otočení), délka a první snímek jako JPEG náhled vedle souboru. */
internal fun videoMetadata(target: File): VideoMetadata {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(target.absolutePath)
        fun metadata(key: Int) = retriever.extractMetadata(key)?.toIntOrNull() ?: 0
        // Uložená šířka roztažená podle poměru pixelu (viz [pixelAspect]).
        val storedWidth = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
        val pixelAspect = pixelAspect(target)
        val rawWidth = (storedWidth * pixelAspect).roundToInt()
        val rawHeight = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
        Logger.withTag("VideoMetadata").d { "Uloženo ${storedWidth}×$rawHeight, poměr pixelu $pixelAspect → ${rawWidth}×$rawHeight" }
        val rotated = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            ?.takeIf { it > 0 }
            ?: lastSampleTimeMs(target)

        val thumbnail = runCatching {
            val frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return@runCatching null
            val scale = minOf(1f, VIDEO_THUMBNAIL_EDGE.toFloat() / max(frame.width, frame.height))
            val scaled = Bitmap.createScaledBitmap(
                frame,
                (frame.width * scale).roundToInt().coerceAtLeast(1),
                (frame.height * scale).roundToInt().coerceAtLeast(1),
                true,
            )
            val file = File(target.parentFile, THUMBNAIL_NAME)
            file.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, PHOTO_JPEG_QUALITY, it) }
            OutgoingThumbnail(path = file.absolutePath, width = scaled.width, height = scaled.height)
        }.getOrNull()

        return VideoMetadata(
            width = if (rotated) rawHeight else rawWidth,
            height = if (rotated) rawWidth else rawHeight,
            durationSeconds = ((durationMs + 500) / 1000).toInt(),
            thumbnail = thumbnail,
            recordedAt = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE),
        )
    } finally {
        retriever.release()
    }
}

/**
 * Zkopíruje GIF (nebo MP4 bez zvuku) z klávesnice beze změny. Nic se nepřevádí: skutečný GIF
 * převede na MP4 server. Z GIFu stačí rozměry (hlavička, bez dekódování snímků); z MP4 se jako
 * u videa čte i délka a první snímek.
 *
 * **Přípona musí sedět s obsahem.** Jméno od klávesnice bývá prázdné nebo bez přípony a TDLib
 * podle ní pozná, co nahrává.
 */
internal fun prepareAnimation(context: Context, uri: Uri, isVideo: Boolean): OutgoingAnimation {
    val extension = if (isVideo) "mp4" else "gif"
    val name = displayName(context, uri)
        ?.let { if (it.endsWith(".$extension", ignoreCase = true)) it else "$it.$extension" }
        ?: "animation.$extension"
    val target = outgoingFile(context, name)
    requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
        copyBounded(input, target)
    }

    if (!isVideo) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(target.absolutePath, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "GIF nejde přečíst." }
        return OutgoingAnimation(
            path = target.absolutePath,
            width = bounds.outWidth,
            height = bounds.outHeight,
            durationSeconds = 0,
            thumbnail = null,
        )
    }

    val video = videoMetadata(target)
    return OutgoingAnimation(
        path = target.absolutePath,
        width = video.width,
        height = video.height,
        durationSeconds = video.durationSeconds,
        thumbnail = video.thumbnail,
    )
}

internal fun displayName(context: Context, uri: Uri): String? =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        ?.takeIf { it.isNotBlank() }

/**
 * Zmenší fotku na [PHOTO_MAX_EDGE] a uloží jako JPEG.
 *
 * **Orientace se musí použít, ne zahodit.** Fotka z foťáku je uložená naležato a otočení nese EXIF;
 * přepsaný JPEG EXIF nemá, takže bez otočení pixelů by odešla bokem. `ImageDecoder` (Android 9+)
 * orientaci použije sám, pro starší se otáčí podle `ExifInterface`.
 */
internal fun preparePhoto(context: Context, uri: Uri): OutgoingAttachment.Photo {
    val bitmap = decodeScaled(context, uri).opaque()
    val target = outgoingFile(context, "photo.jpg")
    target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, PHOTO_JPEG_QUALITY, it) }
    return OutgoingAttachment.Photo(path = target.absolutePath, width = bitmap.width, height = bitmap.height)
}

/**
 * JPEG průhlednost nemá a průhledné pixely z něj vyjdou ČERNÉ — samolepka z klávesnice nebo PNG
 * s průhledným pozadím by odešly na černém čtverci. Proto se průhledný obrázek skládá na bílou.
 */
private fun Bitmap.opaque(): Bitmap {
    if (!hasAlpha()) return this
    val flattened = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    Canvas(flattened).apply {
        drawColor(Color.WHITE)
        drawBitmap(this@opaque, 0f, 0f, null)
    }
    return flattened
}

private fun decodeScaled(context: Context, uri: Uri, maxEdge: Int = PHOTO_MAX_EDGE): Bitmap {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val (width, height) = fitInto(info.size.width, info.size.height, maxEdge)
            decoder.setTargetSize(width, height)
            // Softwarová bitmapa: hardwarová se nedá zkomprimovat do JPEG.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }

    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
    // Nejbližší mocnina dvou nad cílem: načte se menší bitmapa a doškáluje se přesně níž.
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
    val decoded = resolver.openInputStream(uri).use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: error("Obrázek nejde dekódovat.")

    val rotation = resolver.openInputStream(uri).use { stream ->
        when (ExifInterface(requireNotNull(stream)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    }
    val (width, height) = fitInto(decoded.width, decoded.height, maxEdge)
    val matrix = Matrix().apply {
        postScale(width.toFloat() / decoded.width, height.toFloat() / decoded.height)
        postRotate(rotation)
    }
    return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
}

/** Rozměry zmenšené tak, aby delší strana nepřesáhla [maxEdge]. Menší fotka se nezvětšuje. */
private fun fitInto(width: Int, height: Int, maxEdge: Int = PHOTO_MAX_EDGE): Pair<Int, Int> {
    val longest = max(width, height)
    if (longest <= maxEdge) return width to height
    val scale = maxEdge.toFloat() / longest
    return (width * scale).roundToInt() to (height * scale).roundToInt()
}

/**
 * Zástupce souboru ze sponky „Soubor", než se zkopíruje: jméno, pod kterým ho uživatel vybral,
 * a jestli odejde jako video ([prepareFile] — tentýž úsudek z typu a jména, jen před kopií).
 */
internal fun pendingFile(context: Context, uri: Uri): PendingAttachment {
    val name = displayName(context, uri)
    val type = context.contentResolver.getType(uri)
    return PendingAttachment(media = isFileVideo(name.orEmpty(), type), name = name)
}

/** Zkopíruje soubor beze změny a se jménem, pod kterým ho uživatel vybral — to jméno TDLib pošle. */
internal fun prepareDocument(context: Context, uri: Uri): OutgoingAttachment.Document {
    val name = displayName(context, uri) ?: "soubor"
    val target = outgoingFile(context, name)
    requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
        copyBounded(input, target)
    }
    return OutgoingAttachment.Document(path = target.absolutePath)
}

/**
 * Soubor ze sponky „Soubor": hudba odejde jako skladba (s názvem, interpretem a obalem ze
 * souboru), video z rodiny MP4 jako video ([isFileVideo]) a všechno ostatní beze změny jako
 * soubor. Rozhoduje typ obsahu od systému.
 *
 * Video odtud nese jméno, pod kterým leží v souborech — výběr z galerie ho dává taky, jen tam
 * uživatel soubor nepojmenovává. Poslat ho jako soubor jde dál přes režim přílohy („Jako soubor").
 * Ze smíšeného výběru jde video jako video taky: nad polem čeká v carouselu nad řádky
 * souborů a odejde vlastním albem (`stageAttachments`, `attachmentBatches`). [videos] = `false`
 * nechá video souborem beze změny: export chatu ze sdílení (`ShareIntake`).
 */
internal fun prepareFile(context: Context, uri: Uri, videos: Boolean = true): OutgoingAttachment {
    val document = prepareDocument(context, uri)
    val type = context.contentResolver.getType(uri)
    val file = File(document.path)
    // Soubor, který se jako skladba nebo video přečíst nedá, odejde aspoň jako soubor.
    return when {
        type?.startsWith("audio/") == true -> runCatching { audioMetadata(file) }.getOrNull() ?: document
        videos && isFileVideo(file.name, type) -> runCatching { videoAt(file) }.getOrNull()
            ?.takeIf { it.width > 0 && it.height > 0 }
            ?: document.withPreview(context, type)
        else -> document.withPreview(context, type)
    }
}

/**
 * Soubor, který je obrázek nebo video, dostane náhled (JPEG do [VIDEO_THUMBNAIL_EDGE] vedle
 * kopie): nad polem ho kreslí řádek souboru a odejde se souborem, takže ho příjemce vidí
 * v bublině místo ikony. Co náhled nemá nebo ho nejde vyrobit, zůstane bez něj.
 */
private fun OutgoingAttachment.Document.withPreview(context: Context, type: String?): OutgoingAttachment.Document {
    val file = File(path)
    val preview = runCatching {
        when {
            type == null -> null
            type.startsWith("video/") -> videoMetadata(file).thumbnail
            type.startsWith("image/") && type != "image/svg+xml" -> {
                val bitmap = decodeScaled(context, Uri.fromFile(file), VIDEO_THUMBNAIL_EDGE).opaque()
                // Soubor sám se může jmenovat „thumbnail.jpg"; náhled ho nesmí přepsat.
                val target = File(file.parentFile, if (file.name == THUMBNAIL_NAME) "preview.jpg" else THUMBNAIL_NAME)
                target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, PHOTO_JPEG_QUALITY, it) }
                OutgoingThumbnail(path = target.absolutePath, width = bitmap.width, height = bitmap.height)
            }
            else -> null
        }
    }.onFailure { Logger.withTag("Attachments").w(it) { "Náhled souboru nejde vyrobit." } }.getOrNull()
    return if (preview != null) copy(thumbnail = preview) else this
}

private const val THUMBNAIL_NAME = "thumbnail.jpg"

/** Název, interpret, délka a obal alba (JPEG do 320 px vedle souboru) ze značek skladby. */
private fun audioMetadata(target: File): OutgoingAttachment.Audio {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(target.absolutePath)
        fun text(key: Int) = retriever.extractMetadata(key)?.trim()?.takeIf { it.isNotEmpty() }
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            ?.takeIf { it > 0 }
            ?: lastSampleTimeMs(target)
        val cover = runCatching {
            val bytes = retriever.embeddedPicture ?: return@runCatching null
            val picture = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching null
            val scale = minOf(1f, VIDEO_THUMBNAIL_EDGE.toFloat() / max(picture.width, picture.height))
            val scaled = Bitmap.createScaledBitmap(
                picture,
                (picture.width * scale).roundToInt().coerceAtLeast(1),
                (picture.height * scale).roundToInt().coerceAtLeast(1),
                true,
            )
            val file = File(target.parentFile, "cover.jpg")
            file.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, PHOTO_JPEG_QUALITY, it) }
            OutgoingThumbnail(path = file.absolutePath, width = scaled.width, height = scaled.height)
        }.getOrNull()
        return OutgoingAttachment.Audio(
            path = target.absolutePath,
            title = text(MediaMetadataRetriever.METADATA_KEY_TITLE),
            performer = text(MediaMetadataRetriever.METADATA_KEY_ARTIST),
            durationSeconds = ((durationMs + 500) / 1000).toInt(),
            cover = cover,
        )
    } finally {
        retriever.release()
    }
}

/**
 * Soubor v cache aplikace. Každá příloha má vlastní podadresář, takže dva soubory stejného jména
 * se nepřepíšou a jméno zůstane přesně takové, jaké bylo. Cache smí systém vyčistit — TDLib si
 * soubor při odeslání načte a nahrává ze své kopie.
 */
private fun outgoingFile(context: Context, name: String): File {
    val directory = File(context.cacheDir, "$OUTGOING_DIRECTORY/${UUID.randomUUID()}").apply { mkdirs() }
    // Jméno z cizího zdroje: bez lomítek, aby nemohlo vést mimo adresář.
    return File(directory, name.replace('/', '_').replace('\\', '_'))
}

/**
 * Kolik fotek pustí systémový výběr: [PICK_LIMIT], nebo méně, hlásí-li systém nižší strop.
 * Výběr s vyšším `maxItems`, než systém dovolí, androidx odmítne výjimkou rovnou při otevření.
 */
internal fun systemPickLimit(): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) minOf(PICK_LIMIT, MediaStore.getPickImagesMaxLimit()) else PICK_LIMIT

/**
 * Kopie z cizího poskytovatele se stropem [MAX_ATTACHMENT_BYTES] (víc Telegram nepřijme ani
 * s Premium). Poskytovatel jiné aplikace mohl vracet nekonečný proud a sdílení (až stovky
 * souborů u importu chatu) by zaplnilo disk; nedokončená kopie se smaže.
 */
private fun copyBounded(input: java.io.InputStream, target: File) {
    try {
        target.outputStream().use { output ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_ATTACHMENT_BYTES) throw java.io.IOException("Příloha je větší než ${MAX_ATTACHMENT_BYTES / BYTES_PER_GIB} GiB.")
                output.write(buffer, 0, read)
            }
        }
    } catch (failure: Throwable) {
        target.delete()
        throw failure
    }
}

/** Největší soubor, který Telegram přijme (4 GiB s Premium, 2 GiB bez). */
private const val MAX_ATTACHMENT_BYTES = 4L * 1024 * 1024 * 1024

private const val BYTES_PER_GIB = 1024L * 1024 * 1024
