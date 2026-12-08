package eu.tintera.plume.core.notifications

import java.util.concurrent.ConcurrentHashMap
import java.util.Collections
import eu.tintera.plume.core.accounts.AccountSlot
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.calls.CallRequests
import eu.tintera.plume.core.navigation.ChatOpenRequests
import eu.tintera.plume.core.platform.DesktopTaskbar
import eu.tintera.plume.core.platform.DesktopWindow
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.snooze.ChatSnoozes
import eu.tintera.plume.core.telegram.ChatNotification
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.IncomingCall
import eu.tintera.plume.core.telegram.NotificationRepository
import org.jetbrains.compose.resources.getString
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.call_answer
import eu.tintera.plume.resources.notification_call_decline
import eu.tintera.plume.resources.notification_call_unknown
import eu.tintera.plume.resources.notification_call_video
import eu.tintera.plume.resources.notification_call_voice
import eu.tintera.plume.resources.notification_mark_read
import eu.tintera.plume.resources.notification_mute_hour
import eu.tintera.plume.resources.notification_reply
import eu.tintera.plume.resources.notification_reply_failed
import eu.tintera.plume.resources.notification_reply_send
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Notifikace na desktopu: TDLib je vydává, dokud aplikace běží (push tu není), a presenter je
 * předává systému přes [DesktopNotifier] — na macOS `UNUserNotificationCenter`, na Windows
 * toasty WinRT, na Linuxu AWT.
 *
 * - **Stav a pravidla notifikací jsou v `NotificationThreads`** z modulu `:client:notifications`
 *   (společné s telefonem a hodinkami: co je nové, ticho, citace, přečtení, odpověď a její
 *   selhání, zamčený chat). Tady je jen kreslení ([DesktopSink]) a věci desktopu.
 * - **Jedna zpráva = jedno oznámení**, seskupené po chatech (`thread`). Tak to na macOS dělají
 *   Zprávy i Telegram; skládat zprávy do jednoho oznámení jako `MessagingStyle` na Androidu
 *   tu nejde. Id oznámení je `groupId` + `notificationId`, takže se dá zrušit přesně to, co
 *   TDLib stáhne (přečtení jinde).
 * - **Z dávky se ukáže jen nejnovější zpráva chatu.** Po startu nebo po výpadku spojení vydá
 *   TDLib naráz všechno, co se nahromadilo — deset bannerů za sebou by byl šum. Ostatní se
 *   jen zapamatují, aby je pozdější update neukázal znovu.
 * - **Aktivní okno oznámení nedostane** ([DesktopWindow.focused]): uživatel se do aplikace
 *   právě dívá a nepřečtené vidí v seznamu. Tak to dělá i Telegram Desktop.
 * - **Tiché hodiny a odložené chaty** jako na Androidu: oznámení přijde, jen bez zvuku.
 * - **Odznak** je počet nepřečtených zpráv v neztlumených chatech hlavního seznamu, stejně jako
 *   na iOS: v Docku (macOS), na tlačítku okna (Windows). Viz [DesktopTaskbar].
 * - **Tlačítko okna na Windows blikne** u oznámení se zvukem, když okno není aktivní.
 * - **Tlačítka oznámení na macOS a toastu na Windows** (odpovědět, přečíst, ztlumit na hodinu)
 *   dělají totéž co akce notifikace na Androidu, přes sdílené [NotificationActions]. Běží na
 *   pozadí, okno se nevytahuje; nepovedená odpověď se ohlásí dalším oznámením.
 * - **Příchozí hovor, který tu jde přijmout** ([callsSupported]), má Přijmout a Odmítnout
 *   (macOS i Windows) a je tichý — zvoní `DesktopCallRinger` ve smyčce. Přijmout vytáhne okno
 *   a předá hovor obrazovce hovoru ([CallRequests]), ta se zeptá na mikrofon a přijme.
 */
actual class NotificationPresenter internal constructor(
    private val chats: ChatRepository,
    private val settings: AppSettings,
    private val slot: AccountSlot,
    private val chatOpenRequests: ChatOpenRequests,
    private val notifier: DesktopNotifier,
    private val scope: CoroutineScope,
    /** Odložené chaty: dokud spí, přijdou jejich oznámení potichu. */
    private val snoozes: ChatSnoozes? = null,
    /** Tlačítka toastu; bez nich se tlačítka nenabízejí. */
    private val actions: NotificationActions? = null,
    /** Přijetí hovoru z oznámení; bez něj oznámení hovoru tlačítka nemá. */
    private val callRequests: CallRequests? = null,
    /** Hovory tu jde přijmout (ntgcalls je přibalená). */
    private val callsSupported: Boolean = false,
    /** Jméno účtu do podtitulu oznámení, když je účtů víc; jinak `null`. */
    private val accountName: suspend () -> String? = { null },
    /** Kolik je v aplikaci jiných účtů; úklid po odhlášení podle toho nechá jejich oznámení být. */
    private val otherAccounts: () -> Int = { 0 },
    /**
     * Má hovor jiný účet? Příchozí hovor pak repository účtu odmítne (hovor je přes účty jeden),
     * oznámení hovoru ale vydá TDLib vlastní cestou — to se pak neukazuje.
     */
    private val callBusy: () -> Boolean = { false },
    /**
     * Smí se oznámení ukázat? Ve spojené společné skupině ho ohlásí každý účet, ukáže se jen
     * od prvního (`SharedChats.mayNotify`).
     */
    private val mayNotify: suspend (ChatNotification) -> Boolean = { true },
) {

    private val logger = Logger.withTag("Notifications")

    /** Skupiny notifikací příchozích hovorů; zruší je odebrání s týmž `groupId`. */
    private val calls: MutableSet<Int> = ConcurrentHashMap.newKeySet()

    /** Ukázané příchozí hovory podle id hovoru — Odmítnout potřebuje vědět, jestli šlo o video. */
    private val incoming = ConcurrentHashMap<Int, IncomingCall>()

    /**
     * Slot účtu v oznámení a jeho id; primární účet nic nenese, takže oznámení z doby před víc
     * účty i jejich vlákna zůstávají, jak byla. `groupId` je jedinečné jen v rámci účtu, a se
     * dvěma účty by se oznámení přepisovala.
     */
    private val accountKey: String? = slot.id.takeUnless { slot.isPrimary }
    private val idPrefix: String = accountKey?.let { "$it-" }.orEmpty()

    /** Id všech ukázaných oznámení — úklid po odhlášení vedle jiných účtů stáhne jen ta. */
    private val shown: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    private fun show(notification: DesktopNotification) {
        shown += notification.id
        notifier.show(notification)
    }

    /** Notifikace podle TDLib; společná pravidla s telefonem a hodinkami (`:client:notifications`). */
    private val threads = NotificationThreads(
        scope = scope,
        sink = DesktopSink(),
        maxLines = MAX_LINES,
        replyFailedText = { getString(Res.string.notification_reply_failed, it) },
        // Obrázek zprávy do oznámení (cesta k souboru).
        pictures = { it.imagePath },
        mayNotify = mayNotify,
        // Tiché hodiny a odložené chaty jako na Androidu: oznámení přijde, jen bez zvuku.
        isQuiet = { settings.quietHours.value.silences(it.channel, minuteOfDay()) || snoozes?.isSleeping(it.chatId) == true },
        onCall = { showCall(it) },
    )

    /**
     * Kreslení pro [NotificationThreads]: z vlákna chatu se ukáže jen NOVÁ nejnovější zpráva
     * (po startu nebo výpadku vydá TDLib naráz všechno, deset bannerů by byl šum), oznámení
     * řádků, které z vlákna zmizely (přečteno jinde), se stáhnou. Volá se z vlákna stavu.
     */
    private inner class DesktopSink : NotificationSink<String> {

        /** Řádky (`notificationId`) už ukázané nebo přeskočené, po skupinách. */
        private val seen = mutableMapOf<Int, MutableSet<Int>>()

        override suspend fun show(groupId: Int, thread: NotificationThread<String>, silent: Boolean) {
            val present = thread.lines.mapNotNull { it.notificationId }.toSet()
            val known = seen.getOrPut(groupId) { mutableSetOf() }
            val gone = known.filter { it !in present }
            if (gone.isNotEmpty()) {
                notifier.remove(gone.map { id(groupId, it) })
                known -= gone.toSet()
            }
            val newest = thread.lines.lastOrNull() ?: return
            // Vlastní odpověď se neukazuje, jen její selhání (stav ho chce ohlásit se zvukem).
            if (newest.isOwn) {
                if (!silent) showReplyFailed(thread, newest.text)
                return
            }
            val fresh = newest.notificationId?.let(known::add) == true
            known += present
            if (!fresh) return
            if (DesktopWindow.focused.value) {
                logger.d { "Okno je aktivní, oznámení skupiny $groupId se neukazuje." }
                return
            }
            logger.d { "Oznámení skupiny $groupId, potichu=$silent." }
            val labels = if (actions != null) buttonLabels() else null
            // Popisky se mohly změnit s jazykem; na macOS jsou v kategoriích, ne v oznámení.
            if (labels != null) prepareActions(labels)
            show(
                DesktopNotification(
                    id = id(groupId, newest.notificationId ?: return),
                    thread = thread(thread.chatId),
                    title = thread.title,
                    // S víc účty i jméno účtu: jinak není poznat, komu zpráva přišla.
                    subtitle = listOfNotNull(newest.sender, accountName()).joinToString(" · ").ifEmpty { null },
                    account = accountKey,
                    body = newest.text,
                    chatId = thread.chatId,
                    topicId = thread.topicId,
                    silent = silent,
                    imagePath = newest.pictures,
                    avatarPath = thread.avatarPath,
                    timestamp = newest.timestampMs / 1000,
                    // Zamčený chat: bez tlačítek (odpověď a přečtení by šly bez PINu).
                    buttons = labels?.takeUnless { thread.isLocked }?.let {
                        NotificationButtons(
                            messageId = newest.messageId,
                            quoteMessageId = thread.replyQuoteId,
                            canReply = thread.canReply,
                            canMute = thread.canMute,
                            labels = it,
                        )
                    },
                ),
            )
            if (!silent) DesktopTaskbar.requestAttention()
        }

        override fun cancel(groupId: Int) {
            if (calls.remove(groupId)) {
                incoming.values.removeAll { it.groupId == groupId }
                notifier.remove(listOf(callId(groupId)))
                return
            }
            seen.remove(groupId)?.let { ids -> notifier.remove(ids.map { id(groupId, it) }) }
        }

        /** Oznámení z minulého běhu nepřežijí (TDLib je po startu vydá znovu). */
        override fun recover(groupId: Int) = emptyList<ThreadLine<String>>()

        override suspend fun appendToExisting(groupId: Int, text: String, silent: Boolean, replacing: String?) = Unit

        override fun cleared(groupIds: Set<Int>) {
            seen.clear()
            calls.clear()
            incoming.clear()
            // Jsou-li jiné účty, jen oznámení tohoto; jinak všechna, i z minulého běhu procesu.
            if (otherAccounts() == 0) notifier.removeAll() else notifier.remove(synchronized(shown) { shown.toList() })
            shown.clear()
            DesktopTaskbar.setUnread(slot.id, 0)
        }

        /** Chat se zamkl: jeho oznámení (se jménem a textem) pryč z centra oznámení. */
        override fun chatLocked(chatId: Long, groupIds: Set<Int>) = groupIds.forEach(::cancel)
    }

    /** „Neodesláno: …" jako nové oznámení ve vlákně chatu; původní oznámení systém po akci zavřel. */
    private suspend fun showReplyFailed(thread: NotificationThread<String>, text: String) {
        show(
            DesktopNotification(
                id = "${idPrefix}reply-failed-${thread.chatId}-${Clock.System.now().toEpochMilliseconds()}",
                thread = thread(thread.chatId),
                title = thread.title,
                subtitle = accountName(),
                account = accountKey,
                body = text,
                chatId = thread.chatId,
                topicId = thread.topicId,
                silent = false,
                imagePath = null,
                avatarPath = null,
            ),
        )
    }

    actual fun start(repository: NotificationRepository) {
        // Oznamovač je v procesu jeden; aktivace jde účtu, kterému oznámení patří.
        NotificationActivations.register(notifier, slot) { activation ->
            when (activation) {
                is ToastActivation.Open -> {
                    logger.d { "Klik na oznámení: chat ${activation.chatId}, téma ${activation.topicId}." }
                    chatOpenRequests.request(slot, activation.chatId, activation.topicId)
                    DesktopWindow.activate()
                }
                else -> scope.launch { act(activation) }
            }
        }
        if (!notifier.available) logger.i { "Systémová oznámení tu nejsou k dispozici (ladicí běh na macOS?)." }
        if (answerable || actions != null) {
            scope.launch { prepareActions(if (actions != null) buttonLabels() else null) }
        }

        threads.start(repository)
        startBadge()
    }

    /**
     * Popisky tlačítek dopředu (viz [DesktopNotifier.prepareActions]): hovoru, když ho tu jde
     * přijmout, a zpráv podle [buttons]. Znovu před každým oznámením kvůli změně jazyka;
     * notifier přepisuje, jen když se popisky liší.
     */
    private suspend fun prepareActions(buttons: NotificationButtons.Labels?) {
        notifier.prepareActions(call = if (answerable) callLabels() else null, buttons = buttons)
    }

    private suspend fun buttonLabels() = NotificationButtons.Labels(
        reply = getString(Res.string.notification_reply),
        send = getString(Res.string.notification_reply_send),
        markRead = getString(Res.string.notification_mark_read),
        mute = getString(Res.string.notification_mute_hour),
    )

    /**
     * Tlačítko toastu. Aplikace běží (jinak by aktivátor nebyl), ale po studeném startu z Centra
     * oznámení se TDLib teprve přihlašuje — proto štědré čekání. Odpověď jde společným
     * postupem s telefonem a hodinkami; TDLib pak toast stáhne sám.
     */
    private suspend fun act(activation: ToastActivation) {
        val actions = actions ?: return
        when (activation) {
            is ToastActivation.Reply -> {
                logger.d { "Odpověď z toastu do chatu ${activation.chatId}." }
                // Společný postup (`replyFromNotification`): odeslat, dočkat se potvrzení, přečíst;
                // selhání ukáže stav notifikací jako nové oznámení ve vlákně chatu.
                val groupId = threads.groupOf(activation.chatId)
                if (groupId != null) {
                    actions.replyFromNotification(
                        threads, groupId, activation.chatId, activation.text, activation.quoteMessageId, activation.topicId,
                        readyTimeout = READY_TIMEOUT, budget = DELIVERY_TIMEOUT,
                    )
                } else {
                    actions.replyFromNotification(
                        activation.chatId, activation.text, activation.quoteMessageId, activation.topicId,
                        readyTimeout = READY_TIMEOUT, budget = DELIVERY_TIMEOUT,
                        onFailed = { logger.w { "Odpověď z toastu do chatu ${activation.chatId} neodešla." } },
                    )
                }
            }
            is ToastActivation.MarkRead -> actions.markRead(activation.chatId, activation.messageId, READY_TIMEOUT)
                .onSuccess { logger.d { "Chat ${activation.chatId} přečten z toastu." } }
            is ToastActivation.Mute -> actions.mute(activation.chatId, READY_TIMEOUT)
                .onSuccess { logger.d { "Chat ${activation.chatId} ztlumen z toastu." } }
            is ToastActivation.AnswerCall -> {
                logger.d { "Přijmout hovor ${activation.callId} z oznámení." }
                callRequests?.answer(activation.callId)
                DesktopWindow.activate()
            }
            is ToastActivation.DeclineCall -> {
                val isVideo = incoming[activation.callId]?.isVideo ?: false
                actions.declineCall(activation.callId, isVideo, READY_TIMEOUT)
                    .onSuccess { logger.d { "Hovor ${activation.callId} odmítnut z oznámení." } }
                    .onFailure { logger.w(it) { "Hovor ${activation.callId} nejde odmítnout." } }
            }
            is ToastActivation.Open -> Unit
        }
    }

    /**
     * Příchozí hovor. Aktivní okno oznámení nedostane — obrazovka hovoru je v něm vidět a zvoní
     * se tak jako tak. Hovor, který tu přijmout nejde, zůstává jako dřív: jen „Volá ti" a klik
     * otevře chat.
     */
    private suspend fun showCall(call: IncomingCall) {
        if (callBusy()) {
            logger.d { "Hovor ${call.callId} odmítnutý kvůli hovoru v jiném účtu se neoznamuje." }
            return
        }
        if (DesktopWindow.focused.value) {
            logger.d { "Okno je aktivní, příchozí hovor ${call.callId} se neoznamuje." }
            return
        }
        logger.d { "Oznamuji příchozí hovor ${call.callId}, přijmout jde tady: $answerable." }
        calls += call.groupId
        val buttons = if (answerable) {
            incoming[call.callId] = call
            prepareActions(if (actions != null) buttonLabels() else null)
            callLabels().copy(callId = call.callId)
        } else {
            null
        }
        show(
            DesktopNotification(
                id = callId(call.groupId),
                thread = thread(call.chatId),
                title = call.callerName.ifBlank { getString(Res.string.notification_call_unknown) },
                subtitle = accountName(),
                account = accountKey,
                body = getString(if (call.isVideo) Res.string.notification_call_video else Res.string.notification_call_voice),
                chatId = call.chatId,
                topicId = null,
                // Zvoní DesktopCallRinger; zvuk oznámení by ho zdvojil.
                silent = buttons != null,
                imagePath = null,
                avatarPath = call.avatarPath,
                call = buttons,
            ),
        )
    }

    private val answerable: Boolean get() = callsSupported && callRequests != null && actions != null

    private suspend fun callLabels() = CallButtons(
        callId = 0,
        answer = getString(Res.string.call_answer),
        decline = getString(Res.string.notification_call_decline),
    )

    private fun startBadge() {
        DesktopTaskbar.start(scope)
        scope.launch {
            // Počet od TDLib, ne součet nad načtenou částí seznamu (viz `ChatRepository.unreadMessages`).
            chats.unreadMessages
                .filterNotNull()
                .distinctUntilChanged()
                .collect { count -> DesktopTaskbar.setUnread(slot.id, count) }
        }
    }

    private fun minuteOfDay(): Int {
        val time = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        return time.hour * 60 + time.minute
    }

    private fun id(groupId: Int, notificationId: Int) = "${idPrefix}g$groupId-n$notificationId"

    private fun callId(groupId: Int) = "${idPrefix}call-$groupId"

    private fun thread(chatId: Long) = "chat-$idPrefix$chatId"

    private companion object {
        /** Na přihlášení TDLib po studeném startu z toastu. */
        val READY_TIMEOUT = 30.seconds

        /** Na potvrzení odpovědi od serveru. */
        val DELIVERY_TIMEOUT = 1.minutes

        /** Kolik zpráv chatu drží stav (oznámení je stejně po jedné). */
        const val MAX_LINES = 10
    }
}

/**
 * Rozcestník aktivací oznámení podle účtu. [DesktopNotifier] je v procesu jeden a aktivaci hlásí
 * jediným `onActivated`; dokud si ho přepisoval presenter každého účtu, šla odpověď z oznámení
 * prvního účtu do toho, který se nastartoval poslední. Účet nese aktivace sama
 * ([ToastActivation.account]), oznámení bez něj patří primárnímu účtu.
 */
internal object NotificationActivations {

    private val handlers = ConcurrentHashMap<String, (ToastActivation) -> Unit>()

    fun register(notifier: DesktopNotifier, slot: AccountSlot, handler: (ToastActivation) -> Unit) {
        handlers[slot.id] = handler
        notifier.onActivated = { activation -> handlers[activation.account ?: AccountSlot.Primary.id]?.invoke(activation) }
    }
}
