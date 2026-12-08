package eu.tintera.plume.core.notifications

import android.content.Context
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.graphics.drawable.IconCompat

/** Obrázky řádku notifikace na Androidu: ikona odesílatele a fotka ze zprávy (`content://`). */
class LinePictures(val icon: IconCompat?, val image: Uri? = null)

/**
 * Notifikace z minulého běhu procesu — telefon i hodinky stejně (`MessagingStyle` v liště).
 * Push i akce z notifikace probouzejí mrtvý proces, takže to není okrajový případ: bez převzetí
 * by třetí zpráva nahradila notifikaci se dvěma předchozími (hodinky to tak dřív měly).
 *
 * [tag] je tag systémových notifikací účtu (`null` u primárního).
 */
class NotificationRestore(private val context: Context, private val tag: String?) {

    private val manager = NotificationManagerCompat.from(context)

    /**
     * Řádky notifikace, která v liště zůstala. Nemají `notificationId` — TDLib ho do notifikace
     * nepředává — takže se jednotlivě zrušit nedají a odejdou až s celou notifikací.
     */
    fun recover(groupId: Int): List<ThreadLine<LinePictures>> {
        val existing = manager.activeNotifications.firstOrNull { it.id == groupId && it.tag == tag } ?: return emptyList()
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(existing.notification) ?: return emptyList()
        // Jméno u řádku je odesílatel jen ve skupině. V soukromém chatu nese osoba řádku název
        // chatu, a převzaté jako odesílatel by z konverzace udělalo skupinu:
        // „Pixel 5: Zmeškaný hovor" pod nadpisem „Pixel 5: Pixel 5".
        val isGroup = style.isGroupConversation
        return style.messages.map { message ->
            ThreadLine(
                notificationId = null,
                sender = message.person?.name?.toString()?.takeIf { isGroup },
                text = message.text?.toString().orEmpty(),
                timestampMs = message.timestamp,
                // Bez osoby = uživatel sám, tedy odpověď odeslaná z notifikace.
                isOwn = message.person == null,
                // Profilovka i fotka se převezmou — znovu je z cesty poskládat nejde, tu už nemáme.
                pictures = LinePictures(
                    icon = message.person?.icon,
                    image = message.dataUri?.takeIf { message.dataMimeType?.startsWith("image/") == true },
                ),
            )
        }
    }

    /**
     * Vlastní řádek do notifikace, kterou proces v paměti nemá: poskládat ji znovu z TDLib nejde
     * (fotku chatu ani zkratku už nemáme), přestaví se tedy z té v liště.
     */
    fun appendToExisting(groupId: Int, text: String, silent: Boolean, replacing: String?) {
        val existing = manager.activeNotifications.firstOrNull { it.id == groupId && it.tag == tag }?.notification ?: return
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(existing) ?: return
        if (replacing != null) style.messages.removeAll { it.person == null && it.text?.toString() == replacing }
        style.addMessage(text, System.currentTimeMillis(), null as Person?)
        val rebuilt = NotificationCompat.Builder(context, existing)
            .setStyle(style)
            .setSilent(silent)
            .build()
        runCatching { manager.notify(tag, groupId, rebuilt) }
    }
}
