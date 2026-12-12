package eu.tintera.plume.video

import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.VideoAd
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Reklamy nad videem z kanálu na celé obrazovce (`getVideoMessageAdvertisements`) — jedno
 * pravidlo pro prohlížeč na telefonu, desktopu a iOS i pro přehrávač na televizi
 * ([VideoFeature.Ads]). Platforma jen hlásí, co hraje ([setPlaying]), kreslí [shown] a převádí
 * akce uživatele (zavřít, otevřít, nahlásit přes [drop]).
 *
 * - **Ptá se při prvním přehrání videa**, které je mít může (zjistí repository z
 *   `canGetVideoAdvertisements`); jakmile reklamy jsou, platí pro celé sledování — další video
 *   téhož kanálu se neptá znovu ani nezačíná od nuly (specifikace).
 * - **Čas běží jen při přehrávání** ([setPlaying]): tiká po [TICK_MS] a posílá úseky do
 *   [VideoAdSchedule]. Stojí i tehdy, když je u reklamy otevřená nabídka nebo dialog ([setHeld],
 *   [held]).
 * - **Zhlédnutí se hlásí, jakmile se reklama ukáže** — rámeček ji ukazuje celou, neořezanou —
 *   a jen jednou. Hlášení jede v [appScope]: přehrávač se může zavřít hned potom.
 */
class VideoAdRotation(
    private val chatId: Long,
    /** Video ze zprávy chatu; profilové fotky, příběh, anketa ani reklama samotná reklamy nemají. */
    private val enabled: Boolean,
    private val scope: CoroutineScope,
    private val appScope: CoroutineScope,
    private val repository: ConversationRepository,
    private val logger: Logger,
    /** Další důvod, proč čas reklamy stojí (průvodce nahlášením na telefonu). */
    private val held: () -> Boolean = { false },
) {
    private val _shown = MutableStateFlow<ShownVideoAd?>(null)

    /** Reklama nad videem právě teď; `null` = žádná. */
    val shown: StateFlow<ShownVideoAd?> = _shown.asStateFlow()

    private var schedule: VideoAdSchedule? = null
    private val tried = HashSet<Long>()
    private val viewed = HashSet<Long>()
    private var playing: Long? = null
    /** Nabídka nebo informace o sponzorovi u reklamy jsou otevřené ([setHeld]). */
    private var menuOpen = false
    private var ticker: Job? = null
    private var loading: Job? = null

    /** Které video právě hraje na celé obrazovce; `null` = žádné (pozastavené, galerie, zavřené). */
    fun setPlaying(messageId: Long?) {
        playing = messageId
        if (messageId == null) {
            ticker?.cancel()
            ticker = null
            return
        }
        if (schedule == null) load(messageId) else startTicker()
    }

    /**
     * Reklama se drží, dokud je u ní otevřená nabídka nebo informace o sponzorovi (na televizi
     * řada akcí a dialog s odkazem) — čas mezitím neběží. Jinak by se po `maxDisplayDuration` skryla i s nabídkou,
     * kterou uživatel právě čte (ověřeno na emulátoru: ⋮ zmizelo pod prstem).
     */
    fun setHeld(value: Boolean) {
        menuOpen = value
    }

    /** ✕ na reklamě; jde až po `minDisplayDuration`. */
    fun close() {
        if (schedule?.close() == true) publish()
    }

    /** Ťuknutí na reklamu: kliknutí se nahlásí a vrátí se odkaz inzerenta k otevření. */
    fun open(): String? {
        val ad = _shown.value?.ad ?: return null
        appScope.launch {
            repository.reportVideoAdClick(ad.uniqueId)
                .onFailure { logger.w(it) { "Kliknutí na reklamu ve videu ${ad.uniqueId} se nepodařilo nahlásit." } }
        }
        return ad.url
    }

    /**
     * Nahlášená reklama zmizí hned, i před minimem (odpověď na akci uživatele); průvodce
     * nahlášením si nese platforma.
     */
    fun drop(uniqueId: Long) {
        schedule?.drop(uniqueId)
        publish()
    }

    private fun load(messageId: Long) {
        if (!enabled || loading?.isActive == true || !tried.add(messageId)) return
        loading = scope.launch {
            repository.videoAds(chatId, messageId)
                .onSuccess { ads ->
                    if (ads != null && schedule == null) {
                        schedule = VideoAdSchedule(ads)
                        if (playing != null) startTicker()
                    }
                }
                .onFailure { logger.w(it) { "Reklamy k videu $messageId se nepodařilo načíst." } }
        }
    }

    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = scope.launch {
            while (true) {
                delay(TICK_MS)
                val current = schedule ?: break
                if (menuOpen || held()) continue
                current.advance(TICK_MS)
                publish()
                if (current.finished) break
            }
        }
    }

    private fun publish() {
        val current = schedule
        val ad = current?.current
        val next = ad?.let { ShownVideoAd(it, canClose = current.canClose) }
        if (next != _shown.value) _shown.value = next
        if (ad != null && viewed.add(ad.uniqueId)) {
            appScope.launch {
                repository.reportVideoAdView(ad.uniqueId)
                    .onFailure { logger.w(it) { "Zhlédnutí reklamy ve videu ${ad.uniqueId} se nepodařilo nahlásit." } }
            }
        }
    }

    private companion object {
        /**
         * Krok časovače: zavřít jde nejpozději čtvrt vteřiny po minimu. Pozastavení zahodí
         * rozběhnutý krok, takže se reklama s každou pauzou opozdí nejvýš o tolik — to nikdo nepozná.
         */
        const val TICK_MS = 250L
    }
}

/** Reklama nad videem a jestli ji uživatel smí zavřít. */
data class ShownVideoAd(val ad: VideoAd, val canClose: Boolean)
