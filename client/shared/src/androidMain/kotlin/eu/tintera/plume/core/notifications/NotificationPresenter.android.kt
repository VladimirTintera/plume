package eu.tintera.plume.core.notifications

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.pm.ShortcutManagerCompat
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.calls.CallJournal
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.share.shortcutChat
import eu.tintera.plume.core.snooze.ChatSnoozes
import eu.tintera.plume.core.telegram.ChatNotification
import eu.tintera.plume.core.telegram.NotificationRepository
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.notification_reply_failed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.getString
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Zobrazuje notifikace v Androidu. **Stav a pravidla jsou v `NotificationThreads`** z modulu
 * `:client:notifications` (společné s hodinkami): náhrada z pushe, odložené rušení prázdné,
 * obnova po restartu, ticho, vlastní odpověď. Tady je jen kreslení — bubliny, zkratky
 * konverzací, kanály se zvukem, obrázky, hovory — a úklid systémových věcí účtu.
 *
 * **Jeden chat = jedna notifikace.** Dřív měla každá zpráva vlastní notifikaci, seskupenou přes
 * `setGroup` a doplněnou hlavičkou skupiny — jenže seskupení znamená hromádku, kterou musí
 * uživatel rozbalit, ne jedno oznámení. Tři zprávy z jednoho chatu tak byly tři řádky v liště.
 * Teď se zprávy sbírají do `MessagingStyle` jedné notifikace, jak je na Androidu u chatů zvykem.
 *
 * **Id systémové notifikace je TDLib `notificationGroupId`**, protože ten je jeden na chat.
 * Jednotlivá `notificationId` se drží u řádků — TDLib podle nich ruší (`removedNotificationIds`)
 * a bez nich by se po přečtení jedné zprávy musela zahodit celá notifikace.
 */
actual class NotificationPresenter(
    private val slot: AccountSlot,
    private val context: Context,
    private val scope: CoroutineScope,
    private val settings: AppSettings,
    /** Odložené chaty: dokud spí, přijdou jejich notifikace potichu. */
    private val snoozes: ChatSnoozes? = null,
    /** Umí Plume hovor přijmout (mediální vrstva, `CallRepository.supported`)? */
    private val callsSupported: Boolean = false,
    private val now: () -> Instant = { Clock.System.now() },
    /** Deník hovorů: zvonění bez celoobrazovkové výzvy je stopa k „zamčený telefon jen zvonil". */
    private val journal: CallJournal? = null,
    /**
     * Jméno účtu, když je účtů víc; jinak `null`. Jde do podtextu notifikace (`setSubText`),
     * který systém ukáže v záhlaví vedle názvu aplikace — jinak není poznat, komu zpráva přišla.
     */
    private val accountName: suspend () -> String? = { null },
    /**
     * Má hovor jiný účet? Příchozí hovor pak repository účtu odmítne (hovor je přes účty jeden),
     * ale notifikaci hovoru vydá TDLib vlastní cestou, nezávisle na ní — bez tohohle se na
     * okamžik ukázala i s celoobrazovkovou výzvou (ověřeno na Pixelu 5).
     */
    private val callBusy: () -> Boolean = { false },
    /**
     * Smí se notifikace ukázat? Ve spojené společné skupině ji ohlásí každý účet, ukáže se jen
     * od prvního (`SharedChats.mayNotify`).
     */
    private val mayNotify: suspend (ChatNotification) -> Boolean = { true },
) {

    private val logger = Logger.withTag("Notifications")

    private val manager = NotificationManagerCompat.from(context)

    /**
     * Tag systémových notifikací účtu: `notificationGroupId` je jedinečné jen v rámci účtu, a se
     * dvěma účty by se notifikace přepisovaly. Primární účet tag nemá, takže jeho notifikace
     * z dřívějška (a z bublin) zůstávají tytéž.
     */
    private val tag: String? = slot.id.takeUnless { slot.isPrimary }

    /** Vlákno notifikací hovorů (stav zvonění). */
    private val dispatcher = Dispatchers.Default.limitedParallelism(1)

    private val images = NotificationImages(context)
    private val actions = ChatNotificationActions(context, slot)
    private val chats = ConversationNotifications(context, slot, tag, manager, accountName, callsSupported, images, actions)
    private val calls = CallNotifications(context, slot, tag, manager, dispatcher, journal, callBusy, callsSupported, accountName, images, actions)
    private val restore = NotificationRestore(context, tag)

    /** Notifikace podle TDLib; společná pravidla s hodinkami (`:client:notifications`). */
    val threads = NotificationThreads(
        scope = scope,
        sink = Sink(),
        maxLines = MAX_LINES,
        replyFailedText = { getString(Res.string.notification_reply_failed, it) },
        pictures = { LinePictures(images.avatarIcon(it.avatarPath), it.imagePath?.let(images::notificationImage)) },
        mayNotify = mayNotify,
        // V tichých hodinách upozorní jen zmínky a odpovědi; zbytek přijde na lištu potichu.
        // Odložený chat se do konce odložení neozývá — potichu, ne vůbec, z téhož důvodu.
        isQuiet = { settings.quietHours.value.silences(it.channel, minuteOfDay()) || snoozes?.isSleeping(it.chatId) == true },
        onCall = { calls.showCall(it) },
    )

    /** Stáhne notifikaci hovoru po „Odmítnout se zprávou" ([CallNotifications.dismissRepliedCall]). */
    suspend fun dismissRepliedCall(groupId: Int) = calls.dismissRepliedCall(groupId)

    actual fun start(repository: NotificationRepository) {
        // Názvy kanálů i jméno „Já" se čtou z prostředků (`suspend`), takže se zakládá až tady.
        threads.start(repository, beforeFirst = { createNotificationChannels(context) })
    }

    /** Uživatel notifikaci odhrnul ([NotificationThreads.dismissed]). */
    suspend fun dismissed(groupId: Int) = threads.dismissed(groupId)

    /** Odpověď z notifikace odešla ([NotificationThreads.ownReply]). */
    suspend fun showReply(groupId: Int, text: String) = threads.ownReply(groupId, text)

    /** Odpověď z notifikace neodešla ([NotificationThreads.ownReplyFailed]). */
    suspend fun showReplyFailed(groupId: Int, text: String) = threads.ownReplyFailed(groupId, text)

    /** Kreslení pro [NotificationThreads]: telefon s bublinami, zkratkami a kanály. */
    private inner class Sink : NotificationSink<LinePictures> {
        override suspend fun show(groupId: Int, thread: NotificationThread<LinePictures>, silent: Boolean) = chats.show(groupId, thread, silent)

        override fun cancel(groupId: Int) {
            if (!keepBubble(groupId)) manager.cancel(tag, groupId)
        }

        override fun recover(groupId: Int) = restore.recover(groupId)

        override suspend fun appendToExisting(groupId: Int, text: String, silent: Boolean, replacing: String?) =
            restore.appendToExisting(groupId, text, silent, replacing)

        override fun cleared(groupIds: Set<Int>) = clear(groupIds)

        override fun chatLocked(chatId: Long, groupIds: Set<Int>) = forgetChat(chatId, groupIds)
    }

    /**
     * Notifikace, ze které je bublina, se NESMÍ zrušit: se zrušenou notifikací systém zruší
     * i bublinu (`reason=NOTIF_CANCEL`). A rušila by se hned — otevřená bublina zprávy přečte
     * a TDLib notifikaci stáhne. Místo zrušení se proto přepíše s potlačením v liště
     * (`setSuppressNotification`): z lišty zmizí, bublina zůstane. Další zpráva ji pošle znovu
     * normálně. Obnovuje se z AKTIVNÍ notifikace (`recoverBuilder`), takže to jde
     * i po restartu procesu, kdy presenter konverzaci v paměti nemá. Vrací, jestli tak udělal.
     */
    private fun keepBubble(groupId: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val platform = context.getSystemService(NotificationManager::class.java) ?: return false
        val active = platform.activeNotifications.firstOrNull {
            it.id == groupId && it.tag == tag && it.notification.flags and Notification.FLAG_BUBBLE != 0
        } ?: return false
        val bubble = active.notification.bubbleMetadata ?: return false
        if (bubble.isNotificationSuppressed) return true
        val intent = bubble.intent ?: return false
        val icon = bubble.icon ?: return false
        val suppressed = Notification.Builder.recoverBuilder(context, active.notification)
            .setBubbleMetadata(
                Notification.BubbleMetadata.Builder(intent, icon)
                    .setDesiredHeight(bubble.desiredHeight)
                    .setSuppressNotification(true)
                    .build(),
            )
            // Přepis existující notifikace nesmí znovu upozornit.
            .setOnlyAlertOnce(true)
            .build()
        platform.notify(tag, groupId, suppressed)
        return true
    }

    /** Minuta dne v místním čase zařízení — v něm si uživatel tiché hodiny nastavil. */
    private fun minuteOfDay(): Int {
        val time = now().toLocalDateTime(TimeZone.currentSystemDefault())
        return time.hour * 60 + time.minute
    }

    /**
     * Úklid po odhlášení: notifikace i zkratky konverzací. Zkratky nesou názvy chatů a fotky
     * a visí v nabídce ikony aplikace — po odhlášení by tam zůstaly chaty cizího účtu.
     */
    private fun clear(groupIds: Set<Int>) {
        groupIds.forEach { manager.cancel(tag, it) }
        // Profilovky v paměti a fotky z notifikací odhlášeného účtu, které nemají v cache co dělat.
        images.clear()
        // Notifikace z minulého běhu procesu v paměti nejsou. Jen tohoto účtu (podle
        // tagu): ostatní účty zůstávají přihlášené.
        manager.activeNotifications.filter { it.tag == tag }.forEach { manager.cancel(tag, it.id) }
        runCatching { deleteConversationChannels(context, slot) }
            .onFailure { logger.w(it) { "Kanály konverzací se nepodařilo smazat." } }
        // Zvukové kanály tohoto účtu (nesou slot v id, primární účet bez něj).
        runCatching { deleteSoundChannels(context, slot) }
            .onFailure { logger.w(it) { "Kanály se zvukem se nepodařilo smazat." } }
        // Dlouhověké zkratky si systém drží i mimo dynamické, `removeAllDynamicShortcuts` by
        // je v keši nechal.
        runCatching {
            val ids = ShortcutManagerCompat.getShortcuts(
                context,
                ShortcutManagerCompat.FLAG_MATCH_DYNAMIC or ShortcutManagerCompat.FLAG_MATCH_CACHED,
            ).map { it.id }.filter { shortcutChat(it)?.slot == slot }
            ShortcutManagerCompat.removeLongLivedShortcuts(context, ids)
        }
            .onFailure { logger.w(it) { "Zkratky konverzací se nepodařilo odebrat." } }
        logger.d { "Odhlášení: notifikace a zkratky uklizeny." }
    }

    /**
     * Chat se zamkl: pryč s jeho notifikacemi (nesou jméno a text) i se zkratkou konverzace, kterou
     * kvůli nim dostal systém (Direct Share, nabídka ikony, jméno v Android Auto). Notifikace
     * z minulého běhu procesu presenter v paměti nemá; pozná se podle zkratky, kterou nese.
     */
    private fun forgetChat(chatId: Long, groupIds: Set<Int>) {
        groupIds.forEach { manager.cancel(tag, it) }
        manager.activeNotifications
            .filter { it.tag == tag && shortcutChat(it.notification.shortcutId)?.let { target -> target.slot == slot && target.chatId == chatId } == true }
            .forEach { manager.cancel(tag, it.id) }
        runCatching {
            val ids = ShortcutManagerCompat.getShortcuts(
                context,
                ShortcutManagerCompat.FLAG_MATCH_DYNAMIC or ShortcutManagerCompat.FLAG_MATCH_CACHED or ShortcutManagerCompat.FLAG_MATCH_PINNED,
            ).map { it.id }.filter { id -> shortcutChat(id)?.let { it.slot == slot && it.chatId == chatId } == true }
            ShortcutManagerCompat.removeLongLivedShortcuts(context, ids)
            // Zkratku připnutou na ploše aplikace odebrat nesmí, jen vypnout: ťuknutí pak nic neotevře.
            ShortcutManagerCompat.disableShortcuts(context, ids, null)
        }.onFailure { logger.w(it) { "Zkratku zamčeného chatu se nepodařilo odebrat." } }
        logger.d { "Chat $chatId zamčen: notifikace a zkratka uklizeny." }
    }

    private companion object {
        /** Kolik zpráv se v notifikaci drží. Android jich stejně vykreslí jen posledních pár. */
        const val MAX_LINES = 10
    }
}
