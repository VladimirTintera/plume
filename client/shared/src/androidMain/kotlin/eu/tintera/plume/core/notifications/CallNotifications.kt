package eu.tintera.plume.core.notifications

import android.Manifest
import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import co.touchlab.kermit.Logger
import eu.tintera.plume.client.R
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.calls.CallJournal
import eu.tintera.plume.core.telegram.IncomingCall
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.notification_call_answer_elsewhere
import eu.tintera.plume.resources.notification_call_decline
import eu.tintera.plume.resources.notification_call_unknown
import eu.tintera.plume.resources.notification_call_video
import eu.tintera.plume.resources.notification_call_voice
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getString

/**
 * Notifikace příchozího hovoru účtu (vlastní, nebo `CallStyle`, když hovor umí přijmout Plume)
 * a její úklid po „Odmítnout se zprávou". Volá ji [NotificationPresenter] na svém dispečeru.
 */
internal class CallNotifications(
    private val context: Context,
    private val slot: AccountSlot,
    private val tag: String?,
    private val manager: NotificationManagerCompat,
    private val dispatcher: CoroutineDispatcher,
    private val journal: CallJournal?,
    private val callBusy: () -> Boolean,
    private val callsSupported: Boolean,
    private val accountName: suspend () -> String?,
    private val images: NotificationImages,
    private val actions: ChatNotificationActions,
) {

    private val logger = Logger.withTag("Notifications")

    /**
     * Příchozí hovor. Vlastní notifikace v kanálu hovorů, ne řádek konverzace: hovor není zpráva
     * a „Odpovědět" ani „Přečteno" k němu nepatří.
     *
     * - **`CallStyle` z Androidu ne**: od Androidu 12 chce službu v popředí, nebo celoobrazovkový
     *   intent, a přijmout hovor stejně nejde. Text proto řekne, kde ho přijmout.
     * - **Id je id skupiny notifikací**, jako u zpráv: konec hovoru přijde jako `Removed` téže
     *   skupiny a [remove] ji zruší celou (skupinu hovoru v [conversations] nedržíme).
     * - **Stáhne se i sama po [CALL_TIMEOUT_MS]** — vyzvánění dávno skončí, kdyby se zrušení
     *   z nějakého důvodu ztratilo.
     */
    suspend fun showCall(call: IncomingCall) {
        if (callBusy()) {
            journal?.record("Ringing notification skipped: a call is running in another account", call.callId)
            return
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return
        if (callsSupported) {
            showAnswerableCall(call)
            return
        }
        val name = call.callerName.ifBlank { getString(Res.string.notification_call_unknown) }
        val built = NotificationCompat.Builder(context, CALLS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setLargeIcon(images.avatarBitmap(call.avatarPath))
            .setContentTitle(name)
            .setContentText(getString(if (call.isVideo) Res.string.notification_call_video else Res.string.notification_call_voice))
            .setSubText(accountName())
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    getString(if (call.isVideo) Res.string.notification_call_video else Res.string.notification_call_voice) +
                        "\n" + getString(Res.string.notification_call_answer_elsewhere),
                ),
            )
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            // Dokud zvoní, nemá jít smáznout omylem; konec hovoru ji stáhne sám.
            .setOngoing(true)
            .setTimeoutAfter(CALL_TIMEOUT_MS)
            .addAction(
                NotificationCompat.Action.Builder(
                    IconCompat.createWithResource(context, R.drawable.ic_notification_mute),
                    getString(Res.string.notification_call_decline),
                    NotificationIntents.declineCall(context, slot, call.groupId, call.chatId, call.callId, call.isVideo),
                )
                    .setShowsUserInterface(false)
                    .build(),
            )
            .addAction(actions.declineWithMessageAction(call))
            .setContentIntent(NotificationIntents.openChat(context = context, slot = slot, notificationId = call.groupId, chatId = call.chatId))
            .build()
        logger.d { "Zobrazuji příchozí hovor ${call.callId} (${if (call.isVideo) "video" else "hlas"})." }
        manager.notify(tag, call.groupId, built)
    }

    /**
     * Příchozí hovor, který Plume umí přijmout: `CallStyle` s „Přijmout" a „Odmítnout" od
     * systému a celoobrazovková výzva (na zamčeném telefonu otevře aplikaci rovnou na hovoru).
     *
     * - **`CallStyle` chce službu v popředí, nebo celoobrazovkový intent** — služba při
     *   zvonění neběží (spouští se až přijetím), takže intent je povinný, ne ozdoba.
     * - **„Přijmout" otevírá aplikaci** ([NotificationIntents.answerCall]), přijetí pak zařídí
     *   shell po dotazu na mikrofon. Broadcast by aplikaci do popředí nedostal a bez popředí
     *   Android službě hovoru mikrofon nedá.
     * - **Celoobrazovková výzva se ukáže jen se zamčeným nebo zhasnutým displejem**; jinak
     *   systém dá místo ní plovoucí notifikaci. Od Androidu 14 ji smí jen aplikace s oprávněním
     *   `USE_FULL_SCREEN_INTENT` (Play ho dá aplikacím na hovory); bez něj zbude plovoucí.
     */
    private suspend fun showAnswerableCall(call: IncomingCall) {
        val name = call.callerName.ifBlank { getString(Res.string.notification_call_unknown) }
        val person = Person.Builder()
            .setName(name)
            .setIcon(images.avatarBitmap(call.avatarPath)?.let { IconCompat.createWithBitmap(it) })
            .setImportant(true)
            .build()
        val decline = NotificationIntents.declineCall(context, slot, call.groupId, call.chatId, call.callId, call.isVideo)
        val answer = NotificationIntents.answerCall(context, call.groupId, call.callId) ?: return
        // Tichý kanál: zvoní `CallRinger` tónem ve smyčce, zvuk notifikace by ho zdvojil.
        val built = NotificationCompat.Builder(context, INCOMING_CALLS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setStyle(NotificationCompat.CallStyle.forIncomingCall(person, decline, answer).setIsVideo(call.isVideo))
            // `CallStyle` k Odmítnout a Přijmout ukáže ještě jednu vlastní akci.
            .addAction(actions.declineWithMessageAction(call))
            .setContentText(getString(if (call.isVideo) Res.string.notification_call_video else Res.string.notification_call_voice))
            .setSubText(accountName())
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setTimeoutAfter(CALL_TIMEOUT_MS)
            .setFullScreenIntent(NotificationIntents.showCall(context), true)
            .setContentIntent(NotificationIntents.showCall(context))
            .build()
        logger.d { "Zobrazuji příchozí hovor ${call.callId}, přijmout jde v Plume." }
        val fullScreen = manager.canUseFullScreenIntent()
        journal?.record("Ringing notification${if (fullScreen) "" else " WITHOUT full-screen intent (not allowed)"}", call.callId)
        manager.notify(tag, call.groupId, built)
    }

    /**
     * Stáhne notifikaci hovoru po „Odmítnout se zprávou".
     *
     * **Android 15+ drží notifikaci po přímé odpovědi naživu** (`FLAG_LIFETIME_EXTENDED_BY_DIRECT_REPLY`)
     * a `cancel` z aplikace ji nezruší, systém ji jen znovu vyvěsí (`ONLY_ALERT_ONCE`): TDLib
     * hovor po odmítnutí ukončil, presenter notifikaci zrušil ([remove]) a v liště přesto zůstala
     * s točícím se kolečkem a nešla smáznout (emulátor, Android 16). Příznak shodí až překreslení
     * z aplikace — u zpráv to dělá řádek s odpovědí ([showReply]). Hovor nemá co ukázat, takže
     * se vyvěsí jeho tichá kopie, počká se, až ji systém ukazuje bez příznaku, a pak se zruší.
     *
     * - **Kopie, ne holá notifikace.** Holou (bez `CallStyle`) systém tiše zahodil a v liště
     *   zůstala původní; kopie se stylem hovoru projde.
     * - **Napřed se čeká, až příznak System UI nastaví.** Přijímač akce je rychlejší a dřívější
     *   překreslení by nic nezměnilo.
     * - **`notify` i `cancel` jen zařadí do fronty systému**, proto se čeká na zveřejnění kopie
     *   a pak ještě [REPLY_SETTLE], než System UI zapomene rozepsanou odpověď.
     *
     * Pod Androidem 15 příznak není a nic se nedělá.
     */
    suspend fun dismissRepliedCall(groupId: Int) = withContext(dispatcher) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return@withContext
        val extended = waitForCallNotification(groupId) { it.flags and FLAG_LIFETIME_EXTENDED_BY_DIRECT_REPLY != 0 }
        logger.d { "Notifikace hovoru po odpovědi: prodloužená=$extended." }
        if (extended != true) return@withContext
        // Víc pokusů: konec hovoru od TDLib zruší notifikaci po svém ([remove]) a když to padne
        // mezi kopii a zrušení, systém ji vyvěsí znovu s příznakem (ověřeno na emulátoru).
        // Pořadí obou zrušení řídit nejde, tak se úklid opakuje, dokud příznak v liště je.
        repeat(REPLY_DISMISS_ATTEMPTS) {
            val existing = manager.activeNotifications.firstOrNull { it.id == groupId && it.tag == tag }?.notification
                ?: return@withContext
            if (existing.flags and FLAG_LIFETIME_EXTENDED_BY_DIRECT_REPLY == 0) {
                manager.cancel(tag, groupId)
                return@withContext
            }
            manager.notify(tag, groupId, NotificationCompat.Builder(context, existing).setSilent(true).build())
            waitForCallNotification(groupId) { it.flags and FLAG_LIFETIME_EXTENDED_BY_DIRECT_REPLY == 0 }
            // System UI drží u notifikace stav rozepsané odpovědi a zruší ho až po překreslení;
            // zrušení hned po zveřejnění kopie systém obešel stejně jako výš.
            delay(REPLY_SETTLE)
            manager.cancel(tag, groupId)
            delay(REPLY_SETTLE)
        }
        logger.w { "Notifikaci hovoru $groupId se po odpovědi nepodařilo stáhnout." }
    }

    /**
     * Počká nejvýš [REPLY_EXTENSION_WAIT], až notifikace [groupId] splní [condition]: `true`,
     * `false` když z lišty zmizela, `null` když čas vypršel.
     */
    private suspend fun waitForCallNotification(groupId: Int, condition: (Notification) -> Boolean): Boolean? =
        withTimeoutOrNull(REPLY_EXTENSION_WAIT) {
            var met = false
            while (!met) {
                val active = manager.activeNotifications.firstOrNull { it.id == groupId && it.tag == tag }
                    ?: return@withTimeoutOrNull false
                met = condition(active.notification)
                if (!met) delay(REPLY_EXTENSION_POLL)
            }
            true
        }

    private companion object {
        /** Déle než minutu nikdo nevyzvání; notifikace hovoru pak zmizí i bez zrušení od TDLib. */
        const val CALL_TIMEOUT_MS = 90_000L

        /** Jak dlouho čekat, než System UI označí notifikaci po přímé odpovědi ([dismissRepliedCall]). */
        val REPLY_EXTENSION_WAIT = 2.seconds
        val REPLY_EXTENSION_POLL = 100.milliseconds

        /** Pauza mezi překreslením notifikace hovoru a jejím zrušením ([dismissRepliedCall]). */
        val REPLY_SETTLE = 1.seconds

        const val REPLY_DISMISS_ATTEMPTS = 3

        /**
         * `Notification.FLAG_LIFETIME_EXTENDED_BY_DIRECT_REPLY` (Android 15+). V SDK je skrytá
         * (`@TestApi`), v `dumpsys notification` se ukazuje jako `LIFETIME_EXTENDED_BY_DIRECT_REPLY`.
         */
        const val FLAG_LIFETIME_EXTENDED_BY_DIRECT_REPLY = 1 shl 16
    }
}
