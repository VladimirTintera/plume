package eu.tintera.plume.wear

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.notifications.LinePictures
import eu.tintera.plume.core.notifications.NotificationRestore
import eu.tintera.plume.core.notifications.NotificationSink
import eu.tintera.plume.core.notifications.NotificationThread
import eu.tintera.plume.core.notifications.NotificationThreads
import eu.tintera.plume.core.telegram.NotificationRepository
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.wear_notification_channel
import eu.tintera.plume.resources.wear_notification_mark_read
import eu.tintera.plume.resources.wear_notification_me
import eu.tintera.plume.resources.wear_notification_not_sent
import eu.tintera.plume.resources.wear_quick_reply_1
import eu.tintera.plume.resources.wear_quick_reply_2
import eu.tintera.plume.resources.wear_quick_reply_3
import eu.tintera.plume.resources.wear_quick_reply_4
import eu.tintera.plume.resources.wear_quick_reply_5
import eu.tintera.plume.resources.wear_reply
import eu.tintera.plume.resources.wear_reply_label
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.compose.resources.getString

private val logger = Logger.withTag("WearNotifications")

private const val CHANNEL_ID = "messages"

/** Kolik zpráv drží notifikace jednoho chatu — na hodinkách se víc nečte. */
private const val MAX_LINES = 6

/**
 * Notifikace na hodinkách. **Stav a pravidla jsou v `NotificationThreads`** z modulu
 * `:client:notifications`, stejné jako na telefonu: náhrada dočasné notifikace z pushe (bez
 * dvojí vibrace), odložené rušení prázdné, převzetí řádků z lišty po pádu procesu, řazení podle
 * času, ticho podle nejnovější zprávy. Hodinky dřív měly vlastní kopii a všechny tyhle chyby,
 * které telefon už měl opravené. Tady je jen kreslení: jedna notifikace na chat
 * (`MessagingStyle`, id systémové notifikace = TDLib `notificationGroupId`), ťuknutí otevře chat.
 *
 * Akce **Odpovědět** (jen kde se smí psát; ve skupině s citací, do tématu), **Přečteno**
 * a odhrnutí vyřizuje [WearNotificationReceiver] stejným postupem jako telefon.
 */
class WearNotifications(private val context: Context, scope: CoroutineScope) {

    /** Notifikace podle TDLib; společná pravidla s telefonem. */
    val threads = NotificationThreads(
        scope = scope,
        sink = Sink(),
        maxLines = MAX_LINES,
        replyFailedText = { getString(Res.string.wear_notification_not_sent, it) },
    )

    private val restore = NotificationRestore(context, tag = null)

    fun start(repository: NotificationRepository) {
        // Hovory hodinky nemají, zamčené chaty neznají (sada je v nastavení telefonu).
        threads.start(repository, beforeFirst = ::createChannel)
    }

    private suspend fun createChannel() {
        val channel = NotificationChannel(CHANNEL_ID, getString(Res.string.wear_notification_channel), NotificationManager.IMPORTANCE_HIGH)
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private inner class Sink : NotificationSink<LinePictures> {
        override suspend fun show(groupId: Int, thread: NotificationThread<LinePictures>, silent: Boolean) =
            this@WearNotifications.show(groupId, thread, silent)

        override fun cancel(groupId: Int) = NotificationManagerCompat.from(context).cancel(groupId)

        override fun recover(groupId: Int) = restore.recover(groupId)

        override suspend fun appendToExisting(groupId: Int, text: String, silent: Boolean, replacing: String?) =
            restore.appendToExisting(groupId, text, silent, replacing)

        override fun cleared(groupIds: Set<Int>) = NotificationManagerCompat.from(context).cancelAll()

        override fun chatLocked(chatId: Long, groupIds: Set<Int>) = groupIds.forEach { cancel(it) }
    }

    private suspend fun show(groupId: Int, thread: NotificationThread<LinePictures>, silent: Boolean) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            logger.d { "Notifikace na hodinkách nejsou povolené — skupina $groupId se nevydá." }
            return
        }
        val me = Person.Builder().setName(getString(Res.string.wear_notification_me)).build()
        val chat = Person.Builder().setName(thread.title).build()
        // Název konverzace jen ve skupině (řádky mají odesílatele): v soukromém chatu je odesílatel
        // totéž co název a titulek by zněl „Notifikator: Notifikator".
        val style = NotificationCompat.MessagingStyle(me)
            .setConversationTitle(thread.title.takeIf { thread.isGroup })
            .setGroupConversation(thread.isGroup)
        thread.lines.forEach { line ->
            // `null` osoba = uživatel sám (vlastní odpověď z notifikace).
            val sender = if (line.isOwn) null else line.sender?.let { Person.Builder().setName(it).build() } ?: chat
            style.addMessage(line.text, line.timestampMs, sender)
        }
        // Ťuknutí otevře konverzaci (jako chat v dlaždici). Request code podle skupiny, aby se
        // intenty různých chatů neslily; běžící aktivitě (`singleTop`) id doručí `onNewIntent`.
        val open = PendingIntent.getActivity(
            context,
            groupId,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(MainActivity.EXTRA_CHAT_ID, thread.chatId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(open)
            // Odhrnutí řekne TDLib i stavu notifikací, že je pryč — jinak se odhrnuté zprávy
            // s další zprávou téhož chatu vrátily (na telefonu opravené dřív).
            .setDeleteIntent(broadcast(groupId, WearNotificationReceiver.intent(context, WearNotificationReceiver.ACTION_DISMISS, groupId, thread), mutable = false))
            .setAutoCancel(true)
            .setSilent(silent)
            .apply { if (thread.canReply) addAction(replyAction(groupId, thread)) }
            .addAction(readAction(groupId, thread))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(groupId, notification) }
            .onFailure { logger.w(it) { "Notifikace skupiny $groupId se na hodinkách nevydala." } }
    }

    /** Broadcast pro akci; request code podle skupiny a akce, ať se intenty neslily. */
    private fun broadcast(groupId: Int, intent: Intent, mutable: Boolean): PendingIntent = PendingIntent.getBroadcast(
        context,
        31 * groupId + intent.action.hashCode(),
        intent,
        (if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE) or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private suspend fun replyAction(groupId: Int, thread: NotificationThread<LinePictures>): NotificationCompat.Action {
        val input = RemoteInput.Builder(WearNotificationReceiver.EXTRA_REPLY)
            .setLabel(getString(Res.string.wear_reply_label))
            .setChoices(
                arrayOf(
                    getString(Res.string.wear_quick_reply_1),
                    getString(Res.string.wear_quick_reply_2),
                    getString(Res.string.wear_quick_reply_3),
                    getString(Res.string.wear_quick_reply_4),
                    getString(Res.string.wear_quick_reply_5),
                ),
            )
            .build()
        // MUTABLE: systém do intentu vkládá napsaný text; s IMMUTABLE by RemoteInput vrátil null.
        val intent = broadcast(groupId, WearNotificationReceiver.intent(context, WearNotificationReceiver.ACTION_REPLY, groupId, thread), mutable = true)
        return NotificationCompat.Action.Builder(R.drawable.ic_notification, getString(Res.string.wear_reply), intent)
            .addRemoteInput(input)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            // Hodinky umí samy navrhnout odpovědi podle zprávy.
            .setAllowGeneratedReplies(true)
            .setShowsUserInterface(false)
            .build()
    }

    private suspend fun readAction(groupId: Int, thread: NotificationThread<LinePictures>): NotificationCompat.Action {
        val intent = broadcast(groupId, WearNotificationReceiver.intent(context, WearNotificationReceiver.ACTION_READ, groupId, thread), mutable = false)
        return NotificationCompat.Action.Builder(R.drawable.ic_notification, getString(Res.string.wear_notification_mark_read), intent)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()
    }
}
