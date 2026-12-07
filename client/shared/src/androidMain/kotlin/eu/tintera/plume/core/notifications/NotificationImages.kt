package eu.tintera.plume.core.notifications

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.IconCompat
import co.touchlab.kermit.Logger

/**
 * Obrázky do notifikací: profilovky (dekódované jednou, viz [bitmaps]) a zmenšené kopie fotek
 * ze zpráv vydávané přes [FileProvider]. Stav drží [NotificationPresenter] na svém dispečeru.
 */
internal class NotificationImages(private val context: Context) {

    private val logger = Logger.withTag("Notifications")

    /**
     * Dekódované profilovky podle cesty.
     *
     * Drží se bitmapy, ne hotové ikony: tatáž fotka jde jednou k řádku jako `IconCompat`
     * a podruhé jako velká ikona notifikace, která bere `Bitmap`. Notifikace se navíc
     * překresluje při každé nové zprávě, takže číst soubor pokaždé znovu by bylo zbytečné.
     *
     * Sahá se na ně ze stejné korutiny jako na [conversations], takže bez zámku.
     */
    private val bitmaps = mutableMapOf<String, Bitmap>()

    /**
     * Fotka ze zprávy pro notifikaci jako `content://` URI.
     *
     * **Notifikaci kreslí jiný proces** (System UI), a ten do souborů aplikace nesmí — cesta
     * k souboru TDLib by mu nebyla k ničemu. Obrázek se proto vydává přes [FileProvider];
     * oprávnění ke čtení přidělí System UI sám `NotificationManager`, protože URI patří
     * aplikaci, která notifikaci posílá. Čtečkám notifikací (hodinky) se přiděluje ručně.
     *
     * **Vydává se zmenšená kopie v cache, ne soubor TDLib.** Provider tak nemusí zpřístupnit
     * celý adresář TDLib, kopie nezmizí, když TDLib uklidí soubory, a System UI nedekóduje víc
     * pixelů, než do notifikace vejde. Když se kopie nepovede, notifikace zůstane bez fotky.
     */
    fun notificationImage(path: String): Uri? = runCatching {
        imagesDirectory.mkdirs()
        pruneImages()

        val target = java.io.File(imagesDirectory, "${path.hashCode().toUInt()}.jpg")
        if (!target.exists()) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_IMAGE_EDGE) sample *= 2

            val bitmap = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return null
            target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, IMAGE_QUALITY, it) }
            bitmap.recycle()
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}$IMAGE_AUTHORITY_SUFFIX", target)
        // System UI oprávnění dostane automaticky, aplikace přeposílající notifikace ne —
        // hodinky (Wear) pak hlásily SecurityException a obrázek vynechaly. Obsah notifikace
        // tyhle aplikace čtou i tak, fotka navíc nic dalšího neprozradí.
        NotificationManagerCompat.getEnabledListenerPackages(context).forEach { listener ->
            context.grantUriPermission(listener, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        uri
    }
        .onFailure { logger.w(it) { "Fotku do notifikace se nepodařilo připravit." } }
        .getOrNull()

    /**
     * Zahodí kopie starší než [IMAGE_MAX_AGE_MS]. Notifikace tak dlouho na liště nevisí, a kdyby
     * přece, přijde jen o obrázek — text zůstane.
     */
    private fun pruneImages() {
        val threshold = System.currentTimeMillis() - IMAGE_MAX_AGE_MS
        imagesDirectory.listFiles()?.filter { it.lastModified() < threshold }?.forEach { it.delete() }
    }

    /** Musí sedět s `notification_images.xml` v manifestu aplikace. */
    private val imagesDirectory: java.io.File get() = java.io.File(context.cacheDir, IMAGES_DIRECTORY)

    /** Profilovka jako ikona řádku v notifikaci. */
    fun avatarIcon(path: String?): IconCompat? {
        // `createWithAdaptiveBitmap` kvůli kulatému ořezu — Android profilovky v notifikacích
        // kreslí v kruhu a čtvercová fotka by z řady vyčnívala.
        val bitmap = avatarBitmap(path) ?: return null
        return IconCompat.createWithAdaptiveBitmap(bitmap)
    }

    /** Chybu polyká schválně — soubor mohl zmizet a notifikace bez profilovky je lepší než žádná. */
    fun avatarBitmap(path: String?): Bitmap? {
        if (path == null) return null

        bitmaps[path]?.let { return it }

        val bitmap = runCatching { BitmapFactory.decodeFile(path) }.getOrNull() ?: return null
        bitmaps[path] = bitmap
        return bitmap
    }

    /** Úklid po odhlášení: profilovky v paměti i kopie fotek v cache. */
    fun clear() {
        bitmaps.clear()
        imagesDirectory.deleteRecursively()
    }

    private companion object {
        /** Podadresář cache s fotkami pro notifikace. Sdílí ho `res/xml/notification_images.xml`. */
        const val IMAGES_DIRECTORY = "notification_images"

        /** Přípona autority [FileProvider]u za `packageName`; stejná jako v manifestu. */
        const val IMAGE_AUTHORITY_SUFFIX = ".notificationimages"

        /** Delší hrana kopie. Notifikace obrázek ukáže nejvýš přes šířku lišty. */
        const val MAX_IMAGE_EDGE = 1024

        const val IMAGE_QUALITY = 85

        const val IMAGE_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
    }
}
