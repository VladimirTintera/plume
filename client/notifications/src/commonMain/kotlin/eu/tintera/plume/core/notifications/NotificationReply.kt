package eu.tintera.plume.core.notifications

import co.touchlab.kermit.Logger
import kotlin.time.Duration
import kotlin.time.TimeSource

private val logger = Logger.withTag("NotificationReply")

/**
 * Odpověď z notifikace — postup JEDNOU pro telefon i hodinky (dřív každý vlastní, hodinky bez
 * citace a bez tématu, takže odpověď ve skupině s tématy skončila v obecném tématu):
 *
 * 1. hned vlastní řádek do notifikace ([NotificationThreads.ownReply]) — dokud se nepřekreslí,
 *    točí se v ní kolečko;
 * 2. odeslání ([NotificationActions.send]) s citací [replyTo] a do tématu [topicId];
 * 3. potvrzení od serveru ([NotificationActions.await]) a teprve pak přečtení chatu — kdyby se
 *    četlo hned a odeslání selhalo, notifikace by zmizela a nebylo by kde ukázat „Neodesláno";
 * 4. selhání = řádek s hláškou a znovu upozornit ([NotificationThreads.ownReplyFailed]).
 *
 * Co se nestihne potvrdit do [budget], předá se [onPending] (telefon: úloha WorkManageru);
 * TDLib zprávu drží v databázi a došle ji i tak.
 */
suspend fun NotificationActions.replyFromNotification(
    threads: NotificationThreads<*>,
    groupId: Int,
    chatId: Long,
    text: String,
    replyTo: Long?,
    topicId: Int?,
    readyTimeout: Duration,
    budget: Duration,
    onPending: suspend (PendingReply) -> Unit = {},
) {
    threads.ownReply(groupId, text)
    replyFromNotification(chatId, text, replyTo, topicId, readyTimeout, budget, onFailed = { threads.ownReplyFailed(groupId, text) }, onPending = onPending)
}

/**
 * Totéž bez stavu notifikací — kde notifikaci kreslí systém sám (iOS z APNs) nebo kde skupina
 * notifikace není známá: selhání ukáže [onFailed].
 */
suspend fun NotificationActions.replyFromNotification(
    chatId: Long,
    text: String,
    replyTo: Long?,
    topicId: Int?,
    readyTimeout: Duration,
    budget: Duration,
    onFailed: suspend () -> Unit,
    onPending: suspend (PendingReply) -> Unit = {},
) {
    val started = TimeSource.Monotonic.markNow()
    val reply = send(chatId, text, replyTo, readyTimeout, topicId).getOrElse {
        onFailed()
        return
    }
    when (await(reply, budget - started.elapsedNow())) {
        ReplyState.Sent -> logger.d { "Odpověď z notifikace odešla za ${started.elapsedNow().inWholeMilliseconds} ms." }
        ReplyState.Failed -> onFailed()
        ReplyState.Pending -> {
            logger.i { "Odpověď z notifikace se nestihla potvrdit." }
            onPending(reply)
        }
    }
}

/**
 * Zpráva, kterou odpověď z notifikace cituje: ve skupině ta nejnovější z notifikace (aby bylo
 * jasné, komu z více lidí se odpovídá — jako oficiální klient), v soukromém chatu žádná (citace
 * by byla šum). Telefon, hodinky, desktop i iOS.
 */
fun notificationReplyQuote(isGroup: Boolean, newestMessageId: Long?): Long? = newestMessageId.takeIf { isGroup }
