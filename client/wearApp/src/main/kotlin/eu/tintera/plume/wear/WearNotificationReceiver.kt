package eu.tintera.plume.wear

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.di.APP_SCOPE
import eu.tintera.plume.core.accounts.defaultAccount
import eu.tintera.plume.core.notifications.LinePictures
import eu.tintera.plume.core.notifications.NotificationActions
import eu.tintera.plume.core.notifications.NotificationThread
import eu.tintera.plume.core.notifications.replyFromNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext
import org.koin.core.qualifier.named
import kotlin.time.Duration.Companion.seconds

private val logger = Logger.withTag("WearNotificationActions")

/** Na rozběhnutí TDLib po probuzení mrtvého procesu. */
private val READY_TIMEOUT = 5.seconds

/** `goAsync` dává přijímači zhruba deset vteřin; s rezervou na úklid. */
private val BUDGET = 8.seconds

/**
 * Akce z notifikace na hodinkách — stejným postupem jako telefon (`NotificationActions`
 * a `replyFromNotification` z modulu `:client:notifications`). Probudí i mrtvý proces (jako push):
 * `WearApplication` rozběhne TDLib a akce počká na přihlášení.
 *
 * - **Odpovědět:** vlastní řádek hned, odeslání (ve skupině s citací, do tématu) a přečtení až
 *   po potvrzení od serveru. Dřív hodinky odpovídaly bez citace a bez tématu, takže odpověď ve
 *   skupině s tématy skončila v obecném tématu. Telefon na pomalé potvrzení zařadí úlohu
 *   WorkManageru; hodinky ne — co se nestihne do [BUDGET], zůstane odeslané, ale nepřečtené.
 * - **Přečteno:** přečte po nejnovější zprávu notifikace; notifikaci stáhne TDLib.
 * - **Odhrnutí:** TDLib skupinu přestane držet a stav notifikací zapomene její řádky — jinak se
 *   s další zprávou vrátily (hodinky dřív odhrnutí nehlásily vůbec).
 */
class WearNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val koin = GlobalContext.getOrNull()?.defaultAccount() ?: return
        val groupId = intent.getIntExtra(EXTRA_GROUP_ID, 0)
        val chatId = intent.getLongExtra(EXTRA_CHAT_ID, 0L)
        if (chatId == 0L) return
        val newestMessageId = intent.longExtra(EXTRA_MESSAGE_ID)
        val reply = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(EXTRA_REPLY)?.toString()?.trim()

        val pending = goAsync()
        koin.get<CoroutineScope>(named(APP_SCOPE)).launch {
            try {
                val actions = koin.get<NotificationActions>()
                val threads = koin.get<WearNotifications>().threads
                when (intent.action) {
                    ACTION_REPLY -> if (!reply.isNullOrEmpty()) {
                        actions.replyFromNotification(
                            threads = threads,
                            groupId = groupId,
                            chatId = chatId,
                            text = reply,
                            replyTo = intent.longExtra(EXTRA_QUOTE_ID),
                            topicId = if (intent.hasExtra(EXTRA_TOPIC_ID)) intent.getIntExtra(EXTRA_TOPIC_ID, 0) else null,
                            readyTimeout = READY_TIMEOUT,
                            budget = BUDGET,
                        )
                    }
                    ACTION_READ -> actions.markRead(chatId, newestMessageId, READY_TIMEOUT)
                    ACTION_DISMISS -> {
                        threads.dismissed(groupId)
                        // Bez id od TDLib (jen vlastní odpovědi, řádky po restartu) nemá TDLib co odebrat.
                        if (intent.hasExtra(EXTRA_MAX_NOTIFICATION_ID)) {
                            actions.dismiss(groupId, intent.getIntExtra(EXTRA_MAX_NOTIFICATION_ID, 0), READY_TIMEOUT)
                        }
                    }
                }
            } catch (e: Exception) {
                logger.w(e) { "Akce z notifikace (${intent.action}) selhala." }
            } finally {
                pending.finish()
            }
        }
    }

    private fun Intent.longExtra(key: String): Long? = getLongExtra(key, 0L).takeIf { it != 0L }

    companion object {
        const val ACTION_REPLY = "eu.tintera.plume.wear.REPLY"
        const val ACTION_READ = "eu.tintera.plume.wear.READ"
        const val ACTION_DISMISS = "eu.tintera.plume.wear.DISMISS"
        const val EXTRA_REPLY = "reply"
        private const val EXTRA_GROUP_ID = "groupId"
        private const val EXTRA_CHAT_ID = "chatId"
        private const val EXTRA_MESSAGE_ID = "messageId"
        private const val EXTRA_QUOTE_ID = "quoteId"
        private const val EXTRA_TOPIC_ID = "topicId"
        private const val EXTRA_MAX_NOTIFICATION_ID = "maxNotificationId"

        /** Intent akce nad notifikací [thread]; co odpověď cituje a kam míří, určuje společný stav. */
        fun intent(context: Context, action: String, groupId: Int, thread: NotificationThread<LinePictures>): Intent =
            Intent(context, WearNotificationReceiver::class.java)
                .setAction(action)
                .putExtra(EXTRA_GROUP_ID, groupId)
                .putExtra(EXTRA_CHAT_ID, thread.chatId)
                .putExtra(EXTRA_MESSAGE_ID, thread.newestMessageId ?: 0L)
                .putExtra(EXTRA_QUOTE_ID, thread.replyQuoteId ?: 0L)
                .apply {
                    thread.topicId?.let { putExtra(EXTRA_TOPIC_ID, it) }
                    thread.maxNotificationId?.let { putExtra(EXTRA_MAX_NOTIFICATION_ID, it) }
                }
    }
}
