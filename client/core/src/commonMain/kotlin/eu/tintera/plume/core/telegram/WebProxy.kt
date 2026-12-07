package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.UpdateWebProxyCarrierClosed
import dev.g000sha256.tdl.dto.UpdateWebProxyCarrierData
import dev.g000sha256.tdl.dto.UpdateWebProxyCarrierOpened
import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.dto.WebProxyCarrierErrorLoadFailed
import dev.g000sha256.tdl.dto.WebProxyCarrierErrorPaused
import dev.g000sha256.tdl.dto.WebProxyCarrierErrorTerminated
import dev.g000sha256.tdl.dto.WebProxyCarrierErrorUnsupported
import dev.g000sha256.tdl.dto.WebProxyCarrierMessageBinary
import dev.g000sha256.tdl.dto.WebProxyCarrierMessageText
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Nosič webové proxy (`webProxyCarrier`, TDLib 1.8.69), jak ho dostane platforma: přenosová
 * stránka, kterou musí aplikace nahrát ve skrytém WebView a předávat zprávy mezi ní a TDLib.
 * Rámce, multiplex spojení i časové limity dělá TDLib; platforma je jen trubka.
 *
 * - [url] nese oprávnění k proxy — **nesmí do logu ani na obrazovku**.
 * - Stránka smí jen na [origin] a jen pod [pathPrefix] (navigace i požadavky).
 * - Objekt [bridgeObjectName] (dnes vždy `TelegramWebProxy`) jen v horním dokumentu s originem
 *   přesně [origin]: `postMessage(ArrayBuffer | typované pole | řetězec)` a `onmessage`, kterým
 *   aplikace stránce doručuje data jako `{data: ArrayBuffer}`.
 * - [isTemporary] = jen pro test (`pingProxy`); po testu se zavře.
 */
data class WebProxyCarrierSpec(
    val id: Int,
    val url: String,
    val origin: String,
    val pathPrefix: String,
    val bridgeObjectName: String,
    val isTemporary: Boolean,
) {
    // URL nese oprávnění k proxy; datová třída by ji jinak vypsala celou.
    override fun toString() = "WebProxyCarrierSpec(id=$id, origin=$origin, temporary=$isTemporary)"
}

/** Zpráva, kterou stránka nosiče poslala do `postMessage` objektu mostu. */
sealed interface WebProxyMessage {
    data class Text(val text: String) : WebProxyMessage

    class Binary(val data: ByteArray) : WebProxyMessage
}

/** Proč nosič selhal (`webProxyCarrierError…`); TDLib podle toho zkouší znovu, nebo ne. */
sealed interface WebProxyError {
    /** Platforma skrytý WebView nebo objekt mostu neumí; TDLib to do dalšího zapnutí proxy nezkusí. */
    data object Unsupported : WebProxyError

    /** Teď ne (aplikace na pozadí); TDLib to zkusí po změně sítě nebo za chvíli. */
    data object Paused : WebProxyError

    /** Stránka se nenahrála (síť, TLS, HTTP, zakázaná navigace). [message] bez adresy. */
    data class LoadFailed(val message: String) : WebProxyError

    /** WebView nebo jeho proces skončil, nebo předání dat selhalo. */
    data object Terminated : WebProxyError
}

/** Otevřený nosič na platformě. Volá se z libovolného vlákna; implementace si přepne na hlavní. */
interface WebProxyCarrierHandle {
    /** Data od TDLib stránce, v pořadí updatů (`onmessage({data: ArrayBuffer})`). */
    fun deliver(data: ByteArray)

    /**
     * Zavře nosič. S [graceful] (stránka už něco poslala) dostane stránka `{"t":"close"}`
     * a WebView zanikne asi za 200 ms; jinak hned.
     */
    fun close(graceful: Boolean)
}

/**
 * Platforma, která nosiče hostí (skrytý WebView). Implementace je ve `shared` (Android); kde
 * žádná není (iOS, desktop, hodinky, televize), nosič se hned odmítne jako nepodporovaný.
 */
interface WebProxyCarrierHost {
    /** Umí platforma nosič vůbec otevřít? Bez toho se nabízí jen jako nepodporovaná proxy. */
    val supported: Boolean

    /**
     * Otevře nosič. Zprávy ze stránky jdou do [onMessage] v pořadí, chyby do [onError] (po chybě
     * je nosič mrtvý a WebView pryč). `null` = otevřít nejde ([WebProxyError.Unsupported]).
     */
    fun open(
        spec: WebProxyCarrierSpec,
        onMessage: (WebProxyMessage) -> Unit,
        onError: (WebProxyError) -> Unit,
    ): WebProxyCarrierHandle?
}

/** Platforma bez nosičů: webová proxy se odmítne a TDLib nečeká. */
object NoWebProxyCarrierHost : WebProxyCarrierHost {
    override val supported = false

    override fun open(
        spec: WebProxyCarrierSpec,
        onMessage: (WebProxyMessage) -> Unit,
        onError: (WebProxyError) -> Unit,
    ): WebProxyCarrierHandle? = null
}

/**
 * Most mezi TDLib a nosiči webové proxy jednoho účtu: `updateWebProxyCarrierOpened` otevře
 * nosič na platformě ([WebProxyCarrierHost]), zprávy stránky jdou do
 * `processWebProxyCarrierMessage`, data `updateWebProxyCarrierData` zpátky stránce
 * a `updateWebProxyCarrierClosed` nosič zavře. Chyby platformy hlásí `reportWebProxyCarrierError`.
 *
 * **Vzniká eagerně** (`createdAtStart`): proxy platí už před přihlášením a TDLib nosič otevře
 * hned po startu; odběr vzniklý až s obrazovkou proxy by ho zmeškal a spojení by viselo.
 * Zprávy stránky jdou do TDLib PO JEDNÉ a v pořadí (kanál a jedna korutina) — rámce relace
 * se přeházet nesmějí.
 */
class TdlWebProxyCarriers(
    private val holder: TelegramClientHolder,
    private val host: WebProxyCarrierHost,
    scope: CoroutineScope,
) {
    private val logger = Logger.withTag("WebProxy")

    private class Open(val handle: WebProxyCarrierHandle) {
        /** Stránka už něco poslala — zavření jí pak řekne `{"t":"close"}`. */
        var spoke = false
    }

    /** Otevřené nosiče podle id. Sahá se na ně jen z [confined] — odběry běží souběžně. */
    private val carriers = mutableMapOf<Int, Open>()

    private val confined = Dispatchers.Default.limitedParallelism(1)

    private sealed interface Outgoing {
        val carrierId: Int

        class Message(override val carrierId: Int, val message: WebProxyMessage) : Outgoing

        class Error(override val carrierId: Int, val error: WebProxyError) : Outgoing
    }

    private val outgoing = Channel<Outgoing>(Channel.UNLIMITED)

    init {
        // Otevření, data a zavření jedním proudem v pořadí od TDLib: ze tří odběrů mohla data
        // předběhnout otevření (ztracený rámec) a zavření otevření (WebView, které nikdo nezavře).
        scope.launch(confined) {
            holder.updates { allUpdates }.collect { update ->
                when (update) {
                    is UpdateWebProxyCarrierOpened -> {
                        val carrier = update.carrier
                        open(
                            WebProxyCarrierSpec(
                                id = carrier.id,
                                url = carrier.url,
                                origin = carrier.origin,
                                pathPrefix = carrier.pathPrefix,
                                bridgeObjectName = carrier.bridgeObjectName,
                                isTemporary = carrier.isTemporary,
                            ),
                        )
                    }
                    is UpdateWebProxyCarrierData -> carriers[update.carrierId]?.handle?.deliver(update.data)
                    is UpdateWebProxyCarrierClosed -> {
                        val open = carriers.remove(update.carrierId) ?: return@collect
                        logger.i { "Nosič ${update.carrierId} zavřen TDLib." }
                        open.handle.close(graceful = open.spoke)
                    }
                    else -> Unit
                }
            }
        }
        // Nový klient (odhlášení) staré nosiče nezná; jejich WebView nemají komu sloužit.
        scope.launch(confined) {
            holder.replaced.collect {
                carriers.values.forEach { it.handle.close(graceful = false) }
                carriers.clear()
            }
        }
        scope.launch(confined) {
            for (item in outgoing) {
                when (item) {
                    is Outgoing.Message -> {
                        // Po zavření TDLib zprávy nosiče nechce („must be ignored").
                        val open = carriers[item.carrierId] ?: continue
                        open.spoke = true
                        holder.client.processWebProxyCarrierMessage(
                            carrierId = item.carrierId,
                            message = when (val message = item.message) {
                                is WebProxyMessage.Text -> WebProxyCarrierMessageText(text = message.text)
                                is WebProxyMessage.Binary -> WebProxyCarrierMessageBinary(data = message.data)
                            },
                        ).toResult().onFailure { logger.w(it) { "Zprávu nosiče ${item.carrierId} TDLib nepřijal." } }
                    }
                    is Outgoing.Error -> {
                        carriers.remove(item.carrierId)
                        report(item.carrierId, item.error)
                    }
                }
            }
        }
    }

    private suspend fun open(spec: WebProxyCarrierSpec) {
        logger.i { "Nosič ${spec.id} otevřít ($spec)." }
        if (!host.supported) {
            report(spec.id, WebProxyError.Unsupported)
            return
        }
        val handle = host.open(
            spec,
            onMessage = { message -> outgoing.trySend(Outgoing.Message(spec.id, message)) },
            onError = { error -> outgoing.trySend(Outgoing.Error(spec.id, error)) },
        )
        if (handle == null) {
            report(spec.id, WebProxyError.Unsupported)
            return
        }
        carriers[spec.id] = Open(handle)
    }

    private suspend fun report(carrierId: Int, error: WebProxyError) {
        logger.w { "Nosič $carrierId selhal: $error" }
        holder.client.reportWebProxyCarrierError(
            carrierId = carrierId,
            error = when (error) {
                WebProxyError.Unsupported -> WebProxyCarrierErrorUnsupported()
                WebProxyError.Paused -> WebProxyCarrierErrorPaused()
                is WebProxyError.LoadFailed -> WebProxyCarrierErrorLoadFailed(message = error.message)
                WebProxyError.Terminated -> WebProxyCarrierErrorTerminated()
            },
        ).toResult().onFailure { logger.w(it) { "Chybu nosiče $carrierId TDLib nepřijal." } }
    }
}
