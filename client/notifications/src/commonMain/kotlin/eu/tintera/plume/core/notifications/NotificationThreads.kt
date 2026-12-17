package eu.tintera.plume.core.notifications

import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.CallBack
import eu.tintera.plume.core.telegram.ChatNotification
import eu.tintera.plume.core.telegram.IncomingCall
import eu.tintera.plume.core.telegram.NotificationChannelKind
import eu.tintera.plume.core.telegram.NotificationRepository
import eu.tintera.plume.core.telegram.NotificationSoundChoice
import eu.tintera.plume.core.telegram.NotificationUpdate
import eu.tintera.plume.core.telegram.dismissUpTo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock
import kotlin.time.TimeSource

/**
 * Notifikace o zprávách po chatech — stav a pravidla JEDNOU pro telefon i hodinky (a dál desktop
 * a iOS). Dřív měl telefon (`NotificationPresenter` ve `shared`) a hodinky (`WearNotifications`)
 * každý vlastní kopii a hodinky zopakovaly chyby, které telefon už měl opravené: dvojí vibrace
 * po náhradě z pushe, okamžité zrušení prázdné notifikace, ztracené řádky po pádu procesu,
 * neřazené řádky, ticho podle všech zpráv místo nejnovější. Platforma jen kreslí ([NotificationSink]).
 *
 * **Jeden chat = jedna notifikace.** Id systémové notifikace je TDLib `notificationGroupId`
 * (jeden na chat); jednotlivá `notificationId` se drží u řádků — TDLib podle nich ruší
 * (`removedNotificationIds`) a bez nich by se po přečtení jedné zprávy musela zahodit celá.
 *
 * Všechno běží na jednom vlákně naráz ([dispatcher]) — kolektor updatů i odložené rušení
 * prázdných notifikací —, takže stav nepotřebuje zámek. [NotificationSink] se volá z něj.
 *
 * Specialita platformy jde dovnitř parametrem, ne kopií:
 * - [maxLines] — kolik zpráv notifikace drží (hodinky čtou míň),
 * - [pictures] — obrázky řádku, jak je platforma kreslí (Android: ikona odesílatele, fotka),
 * - [mayNotify] — smí se notifikace ukázat (spojená společná skupina víc účtů),
 * - [isQuiet] — upozornit potichu (tiché hodiny, odložený chat),
 * - [replyFailedText] — hláška u neodeslané odpovědi,
 * - [onCall] — příchozí hovor (telefon; hodinky hovory nemají).
 */
class NotificationThreads<P>(
    private val scope: CoroutineScope,
    private val sink: NotificationSink<P>,
    private val maxLines: Int,
    private val replyFailedText: suspend (String) -> String,
    private val pictures: suspend (ChatNotification) -> P? = { null },
    private val mayNotify: suspend (ChatNotification) -> Boolean = { true },
    private val isQuiet: (NotificationThread<P>) -> Boolean = { false },
    private val onCall: suspend (IncomingCall) -> Unit = {},
    /** Monotónní čas v ms — okno náhrady. */
    private val elapsedMs: () -> Long = monotonicMs(),
    /** Čas zprávy v ms pro vlastní řádek. */
    private val wallMs: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    /** Jediné vlákno pro stav i pro [sink] (testy podstrčí svůj plánovač). */
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1),
) {
    private val logger = Logger.withTag("Notifications")

    private val threads = mutableMapOf<Int, NotificationThread<P>>()

    /**
     * Řádky, které TDLib nedávno odebral — kvůli rozpoznání NÁHRADY. Z pushe vydá TDLib dočasnou
     * notifikaci a jakmile dostane skutečnou zprávu, dočasnou odebere a přidá novou k téže zprávě.
     * Pozná se podle id zprávy, ne podle textu (push u fotky předřazuje popisku 🖼). Pro systém je
     * to nová zpráva, takže bez tohohle zařízení upozornilo dvakrát (ověřeno v `notification_alert`
     * event logu telefonu).
     */
    private val recentlyRemoved = mutableListOf<RemovedLine>()

    /** Repository z [start]: nevydané notifikace a stav přečtení pro čekání na náhradu. */
    private var repository: NotificationRepository? = null

    private val pending: Flow<Boolean> get() = repository?.hasPendingNotifications ?: flowOf(false)

    /** Odebírá updaty notifikací od TDLib a vede podle nich notifikace. */
    fun start(repository: NotificationRepository, beforeFirst: suspend () -> Unit = {}) {
        this.repository = repository
        scope.launch(dispatcher) {
            beforeFirst()
            repository.updates.collect { update ->
                when (update) {
                    is NotificationUpdate.Added -> add(update.notifications)
                    is NotificationUpdate.Removed -> remove(update.groupId, update.notificationIds)
                    is NotificationUpdate.Call -> onCall(update.call)
                    NotificationUpdate.Cleared -> clear()
                    is NotificationUpdate.ChatLocked -> forgetChat(update.chatId)
                }
            }
        }
    }

    /**
     * Připíše odpověď, kterou uživatel právě odeslal z notifikace. Android čeká, až aplikace
     * notifikaci po odpovědi překreslí (do té doby se v ní točí kolečko), a řádek zároveň ukáže,
     * co odešlo; po potvrzení se chat přečte a TDLib notifikaci stáhne.
     */
    suspend fun ownReply(groupId: Int, text: String) = withContext(dispatcher) {
        appendOwnLine(groupId, text, silent = true, replacing = null)
    }

    /**
     * Odpověď neodešla: řádek s ní se nahradí hláškou i s textem (ten by se jinak ztratil)
     * a notifikace upozorní znovu — selhání je jediné, co uživatel zaregistrovat musí.
     */
    suspend fun ownReplyFailed(groupId: Int, text: String) = withContext(dispatcher) {
        appendOwnLine(groupId, replyFailedText(text), silent = false, replacing = text)
    }

    /**
     * Uživatel notifikaci odhrnul: zapomenout její řádky, jinak by je další zpráva téhož chatu
     * vrátila. TDLib o odhrnutí řekne [NotificationActions.dismiss] zvlášť.
     */
    suspend fun dismissed(groupId: Int) = withContext(dispatcher) {
        threads.remove(groupId)
        recentlyRemoved.removeAll { it.groupId == groupId }
        logger.d { "Notifikace $groupId odhrnuta, řádky zapomenuty." }
    }

    /** Skupina notifikace chatu [chatId], když ji stav zná (akce desktopu nesou jen chat). */
    suspend fun groupOf(chatId: Long): Int? = withContext(dispatcher) { threads.entries.firstOrNull { it.value.chatId == chatId }?.key }

    private suspend fun add(incoming: List<ChatNotification>) {
        val notifications = incoming.filter { mayNotify(it) }
        if (notifications.size < incoming.size) logger.d { "${incoming.size - notifications.size} notifikací ukazuje jiný účet." }
        // Jeden update může nést zprávy z několika chatů; každý se překreslí jednou.
        notifications.groupBy { it.groupId }.forEach { (groupId, batch) ->
            val newest = batch.maxBy { it.timestamp }
            // Po restartu procesu je mapa prázdná, ale notifikace v liště zůstaly; bez převzetí
            // jejich řádků by nová zpráva přepsala předchozí.
            val thread = threads.getOrPut(groupId) {
                NotificationThread(newest.chatId, newest.chatTitle, newest.isSavedMessages, lines = sink.recover(groupId))
            }
            thread.updateFrom(newest)
            val added = batch
                .filter { line -> thread.lines.none { it.notificationId == line.notificationId } }
                .map { it.toLine(pictures(it)) }
            thread.lines = (thread.lines + added).sortedBy { it.timestampMs }.takeLast(maxLines)

            // Potichu, když nic nového nepřibylo, nebo jen to, co TDLib právě nahradil; když to
            // chce TDLib (nejnovější zpráva) nebo platforma (tiché hodiny, odložený chat).
            val onlyReplacements = added.all { consumeRemoved(groupId, it.messageId) }
            val quiet = isQuiet(thread)
            val silent = newest.isSilent || onlyReplacements || quiet
            if (silent) logger.d { "Notifikace potichu: od TDLib=${newest.isSilent}, jen náhrady=$onlyReplacements, ticho=$quiet" }
            sink.show(groupId, thread, silent)
        }
    }

    private suspend fun remove(groupId: Int, ids: List<Int>) {
        val thread = threads[groupId]
        // Neznámá skupina = notifikace z minulého běhu procesu: řádky nemáme s čím spárovat,
        // jde pryč celá (TDLib stejně ruší po přečtení celý chat naráz).
        if (thread == null) {
            logger.d { "Skupina $groupId není v paměti, ruším celou notifikaci." }
            sink.cancel(groupId)
            return
        }
        val removed = ids.toSet()
        val now = elapsedMs()
        val removedLines = thread.lines.filter { it.notificationId in removed }
        removedLines.forEach { line -> line.messageId?.let { recentlyRemoved += RemovedLine(groupId, it, now) } }
        thread.lines = thread.lines.filterNot { it.notificationId in removed }
        // Jen dočasné řádky z pushe: TDLib je nahradí skutečnými, ale třeba až po odkladu.
        val awaitReplacement = removedLines.isNotEmpty() && removedLines.all { it.isTemporary }
        val removedMessages = removedLines.mapNotNull { it.messageId }

        // Vlastní odpověď z notifikace TDLib nezná, takže ji nikdy neodebere; přečtení chatu má
        // notifikaci zavřít, i když v ní odpověď ještě visí.
        if (!thread.lines.all { it.isOwn }) {
            sink.show(groupId, thread, silent = true)
            return
        }
        /*
         * Prázdná notifikace se ruší AŽ PO CHVILCE. TDLib dočasnou notifikaci z pushe nahrazuje
         * odebráním a hned přidáním skutečné (naměřeno 5 ms od sebe). Okamžité zrušení ji smazalo
         * dřív, než systém stihl upozornit, a náhrada je tichá: zařízení nezavibrovalo vůbec.
         * Když náhrada dorazí, jen stávající notifikaci přepíše a upozornění zůstane.
         *
         * Po DOČASNÉ notifikaci z pushe se čeká déle: skutečnou TDLib odkládá, a když je účet
         * online jinde (emulátor, nedávno aktivní desktop), až o 30 s. S pevnou sekundou karta
         * zmizela a za půl minuty se notifikace potichu vrátila (tichá náhrada). Čeká se, dokud
         * TDLib nějakou notifikaci drží; přečte-li se zpráva jinde, odloženou zahodí, příznak
         * spadne a notifikace zmizí. Viz [awaitDelayedReplacement].
         */
        scope.launch(dispatcher) {
            delay(EMPTY_CANCEL_DELAY_MS)
            if (awaitReplacement) awaitDelayedReplacement(groupId, thread, removedMessages)
            if (threads[groupId] === thread && thread.lines.all { it.isOwn }) {
                threads.remove(groupId)
                sink.cancel(groupId)
                logger.d { "Skupina $groupId zůstala prázdná, ruším notifikaci." }
            }
        }
    }

    /**
     * Čeká na skutečnou notifikaci za odebranou dočasnou z pushe, dokud ji TDLib drží odloženou.
     * Příznak nevydaných je ale za celý účet: drží-li TDLib odložené jiného chatu (zprávy odjinud
     * chodí pořád), nespadne. Po stropu se proto nerozhoduje naslepo — přečtená nebo smazaná
     * zpráva (i když to zjistit nejde) notifikaci zruší, nepřečtená ji nechá a čeká se dál.
     */
    private suspend fun awaitDelayedReplacement(groupId: Int, thread: NotificationThread<P>, messageIds: List<Long>) {
        while (pending.first()) {
            if (withTimeoutOrNull(REPLACEMENT_WAIT_MS) { pending.first { !it } } != null) break
            if (threads[groupId] !== thread || !thread.lines.all { it.isOwn }) return
            if (messageIds.none { repository?.isUnread(thread.chatId, it) == true }) return
            logger.d { "Skupina $groupId: zpráva z pushe je pořád nepřečtená, notifikace zůstává." }
            // Náhrada po okně by upozornila znovu, karta přitom už upozornila: okno se prodlouží.
            val now = elapsedMs()
            recentlyRemoved.removeAll { it.groupId == groupId && it.messageId in messageIds }
            messageIds.forEach { recentlyRemoved += RemovedLine(groupId, it, now) }
        }
        // Update se skupinou a příznak chodí různými proudy: náhrada smí dorazit až po něm.
        delay(EMPTY_CANCEL_DELAY_MS)
    }

    private suspend fun appendOwnLine(groupId: Int, text: String, silent: Boolean, replacing: String?) {
        val thread = threads[groupId]
        if (thread == null) {
            // Akce z notifikace umí probudit mrtvý proces: notifikaci z minulého běhu přestaví
            // platforma z té, která je v liště.
            sink.appendToExisting(groupId, text, silent, replacing)
            return
        }
        val own = ThreadLine<P>(notificationId = null, sender = null, text = text, timestampMs = wallMs(), isOwn = true)
        thread.lines = (thread.lines.filterNot { it.isOwn && it.text == replacing } + own).takeLast(maxLines)
        sink.show(groupId, thread, silent)
    }

    /** Odhlášení: notifikace účtu pryč; platforma uklidí i to, co v paměti není. */
    private fun clear() {
        val ids = threads.keys.toSet()
        threads.clear()
        recentlyRemoved.clear()
        sink.cleared(ids)
    }

    /** Zamčený chat: jeho notifikace (nesou jméno a text) pryč. */
    private fun forgetChat(chatId: Long) {
        val ids = threads.filterValues { it.chatId == chatId }.keys.toSet()
        ids.forEach(threads::remove)
        sink.chatLocked(chatId, ids)
    }

    /** Najde a spotřebuje nedávno odebraný řádek téže zprávy. */
    private fun consumeRemoved(groupId: Int, messageId: Long?): Boolean {
        if (messageId == null) return false
        val now = elapsedMs()
        recentlyRemoved.removeAll { now - it.removedAtMs > REPLACEMENT_WINDOW_MS }
        val match = recentlyRemoved.firstOrNull { it.groupId == groupId && it.messageId == messageId } ?: return false
        recentlyRemoved.remove(match)
        return true
    }

    private class RemovedLine(val groupId: Int, val messageId: Long, val removedAtMs: Long)

    private companion object {
        /** Jak dlouho po odebrání se nový řádek téže zprávy považuje za náhradu. */
        const val REPLACEMENT_WINDOW_MS = 60_000L

        /** Jak dlouho prázdná notifikace čeká na náhradu, než se zruší. */
        const val EMPTY_CANCEL_DELAY_MS = 1_000L

        /**
         * Jak dlouho čeká notifikace po odebrané dočasné na odloženou náhradu, než se podívá, jestli
         * je zpráva přečtená. TDLib odkládá nejvýš o `notification_cloud_delay_ms` (30 s) od času
         * zprávy; vejde se do okna náhrady.
         */
        const val REPLACEMENT_WAIT_MS = 45_000L
    }
}

/**
 * Kreslení notifikací — to jediné, co dělá platforma. Volá se z vlákna [NotificationThreads].
 */
interface NotificationSink<P> {
    /** Vydá (přepíše) notifikaci chatu. */
    suspend fun show(groupId: Int, thread: NotificationThread<P>, silent: Boolean)

    /** Notifikace skupiny zmizí (prázdná, nebo neznámá z minulého běhu procesu). */
    fun cancel(groupId: Int)

    /** Řádky notifikace, která v liště zůstala z minulého běhu procesu; jinak prázdný seznam. */
    fun recover(groupId: Int): List<ThreadLine<P>>

    /** Vlastní řádek do notifikace z minulého běhu procesu, kterou [NotificationThreads] nezná. */
    suspend fun appendToExisting(groupId: Int, text: String, silent: Boolean, replacing: String?)

    /** Odhlášení: [groupIds] jsou notifikace v paměti; platforma uklidí i ty z minulého běhu. */
    fun cleared(groupIds: Set<Int>)

    /** Zamčený chat [chatId]: [groupIds] jsou jeho notifikace v paměti. */
    fun chatLocked(chatId: Long, groupIds: Set<Int>)
}

/**
 * Notifikace jednoho chatu. Mění ji jen [NotificationThreads] (na svém vlákně); platforma ji čte
 * v [NotificationSink.show]. Co z řádků plyne (skupina, citace, přečtení, odhrnutí), je tady,
 * ne v kreslení — telefon i hodinky to počítaly každý po svém.
 */
class NotificationThread<P>(
    val chatId: Long,
    val title: String,
    /** Uložené zprávy (zkratka se záložkou). */
    val isSavedMessages: Boolean,
    lines: List<ThreadLine<P>>,
) {
    var lines: List<ThreadLine<P>> = lines
        internal set

    /** Fotka chatu; doplňuje se i u rozepsané notifikace (na začátku nemusela být stažená). */
    var avatarPath: String? = null
        private set

    /** Nabídnout „Odpovědět" (kanál ne; práva se mění, platí nejnovější zpráva). */
    var canReply: Boolean = true
        private set

    /** Nabídnout „Ztlumit". */
    var canMute: Boolean = true
        private set

    /** Systémový kanál; TDLib drží zmínky v jiné skupině než běžné zprávy téhož chatu. */
    var channel: NotificationChannelKind = NotificationChannelKind.Private
        private set

    /** Zvuk podle Telegramu. */
    var sound: NotificationSoundChoice = NotificationSoundChoice.Default
        private set

    /**
     * Téma nejnovější zprávy ve skupině s tématy; `null` = celý chat. Ťuknutí i odpověď míří tam,
     * kam se uživatel právě dívá; z pushe téma nepřijde a staré se nedrží (otevřelo by předchozí).
     */
    var topicId: Int? = null
        private set

    /** Zamčený chat: notifikace bez jména a textu. */
    var isLocked: Boolean = false
        private set

    /** Skupinová konverzace — řádky nesou odesílatele (v soukromém chatu ne). */
    val isGroup: Boolean get() = lines.any { !it.isOwn && it.sender != null }

    /** Nejnovější zpráva notifikace — po ni se chat přečte; co přišlo mezitím, uživatel neviděl. */
    val newestMessageId: Long? get() = lines.lastOrNull { !it.isOwn && it.messageId != null }?.messageId

    /**
     * Zpráva, kterou odpověď z notifikace cituje: ve skupině nejnovější (aby bylo jasné, komu se
     * odpovídá), v soukromém chatu žádná.
     */
    val replyQuoteId: Long? get() = notificationReplyQuote(isGroup, newestMessageId)

    /** Po kterou notifikaci TDLib zapomene při odhrnutí; `null` = nic k odebrání. */
    val maxNotificationId: Int? get() = dismissUpTo(lines.map { it.notificationId })

    /** Zmeškaný hovor, kterému jde zavolat zpátky (nejnovější). */
    val callBack: CallBack? get() = lines.lastOrNull { it.callBack != null }?.callBack

    internal fun updateFrom(newest: ChatNotification) {
        avatarPath = newest.chatAvatarPath ?: avatarPath
        isLocked = newest.isLocked
        canReply = newest.canReply
        canMute = newest.canMute
        channel = newest.channel
        sound = newest.sound
        topicId = newest.topicId
    }
}

/**
 * Jedna zpráva v notifikaci. [notificationId] a [messageId] jsou `null` u řádku převzatého
 * z lišty po restartu (TDLib je do notifikace nepředává) a u vlastní odpovědi ([isOwn]).
 * [pictures] jsou obrázky, jak je kreslí platforma.
 */
class ThreadLine<P>(
    val notificationId: Int?,
    val messageId: Long? = null,
    val sender: String?,
    val text: String,
    val timestampMs: Long,
    /** Odpověď odeslaná z notifikace. TDLib o ní neví, takže ji neodebere. */
    val isOwn: Boolean = false,
    val imageCaption: String? = null,
    /** Zmeškaný hovor, kterému jde zavolat zpátky; po restartu procesu se nepřevezme. */
    val callBack: CallBack? = null,
    val pictures: P? = null,
    /** Dočasný řádek z pushe ([ChatNotification.isTemporary]). */
    val isTemporary: Boolean = false,
)

private fun <P> ChatNotification.toLine(pictures: P?) = ThreadLine(
    notificationId = notificationId,
    messageId = messageId,
    sender = senderName,
    text = text,
    timestampMs = timestamp * 1000L,
    imageCaption = imageCaption,
    callBack = callBack,
    pictures = pictures,
    isTemporary = isTemporary,
)

private fun monotonicMs(): () -> Long {
    val start = TimeSource.Monotonic.markNow()
    return { start.elapsedNow().inWholeMilliseconds }
}
