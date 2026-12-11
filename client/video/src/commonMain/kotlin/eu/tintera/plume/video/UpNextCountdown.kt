package eu.tintera.plume.video

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.TimeSource

/**
 * Jak dlouho po dohrání videa běží odpočet, než se samo pustí další. Dost na přečtení, co
 * přijde, a na Zrušit; ne tolik, aby se čekalo.
 */
const val UP_NEXT_MS = 6_000L

/** Jak často odpočet hlásí uběhlý čas: po snímku, ať prstenec i proužek jedou plynule. */
private const val UP_NEXT_FRAME_MS = 16L

/**
 * Odpočet do dalšího videa po dohrání — JEDNO pravidlo pro všechny přehrávače: televize (kanál
 * jako pořad, další z fronty) i prohlížeč na telefonu, desktopu a iOS (další video v chatu).
 * Platforma dodá jen to, KAM se pokračuje ([T]: žádost o přehrání na televizi, skok pageru
 * v prohlížeči), jak to pustit ([play]) a jak odpočet nakreslit ([state]).
 *
 * - **Začíná dohráním** ([onEnded]); není-li kam pokračovat, neběží vůbec.
 * - **Zrušení nechá dohrané video stát** ([cancel]: Zpět, Zrušit, přehrát znovu, jiná klávesa).
 *   Znovu se rozběhne až s dalším dohráním.
 * - **Pustit hned** ([playNow]: OK, Další) vezme cíl a odpočet ukončí.
 * - **Po [UP_NEXT_MS] se cíl pustí sám** ([play]) — časovač běží v [scope], ne v kompozici, takže
 *   ho nezastaví schované ovládání a jde testovat ve virtuálním čase.
 *
 * Patří JEDNOMU videu (s dalším videem vzniká nový), takže odpočet nepřeteče do dalšího. Kdo
 * odpočet zahazuje dřív, než doběhl (jiné video, zavřený přehrávač), zavolá [cancel]: časovač
 * běží ve sdíleném scope a jinak by cíl pustil i po odchodu.
 */
class UpNextCountdown<T : Any>(
    private val scope: CoroutineScope,
    private val play: (T) -> Unit,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) {
    /** Kam odpočet vede a kolik z něj uběhlo. */
    data class State<T : Any>(
        /** Cíl; `null` = neběží. */
        val next: T? = null,
        /** Kolik z odpočtu uběhlo (ms); po zrušení zůstává (viz [cancel]). */
        val elapsedMs: Long = 0,
    ) {
        val running: Boolean get() = next != null

        /** Uběhlá část odpočtu, 0..1 (prstenec, proužek). */
        val progress: Float get() = (elapsedMs.toFloat() / UP_NEXT_MS).coerceIn(0f, 1f)

        /** Kolik celých vteřin zbývá („Další za 5 s"); nejméně 1, nula by se ukázala jen na snímek. */
        val remainingSeconds: Int get() = ((UP_NEXT_MS - elapsedMs + 999) / 1000).toInt().coerceAtLeast(1)
    }

    private val mutableState = MutableStateFlow(State<T>())
    val state: StateFlow<State<T>> = mutableState.asStateFlow()

    private var job: Job? = null

    /** Video dohrálo; [next] je, kam pokračovat (`null` = nikam, odpočet nezačne). */
    fun onEnded(next: T?) {
        job?.cancel()
        mutableState.value = State(next)
        if (next == null) return
        job = scope.launch {
            val start = timeSource.markNow()
            while (true) {
                val elapsed = start.elapsedNow().inWholeMilliseconds
                if (elapsed >= UP_NEXT_MS) break
                mutableState.value = State(next, elapsed)
                delay(UP_NEXT_FRAME_MS)
            }
            job = null
            mutableState.value = State(next = null, elapsedMs = UP_NEXT_MS)
            play(next)
        }
    }

    /**
     * Zrušit odpočet; dohrané video zůstane stát. Uběhlý čas se nechá: odjíždějící pilulka
     * nebo karta tak dál ukazuje vteřinu, na které se skončilo, ne zase plný odpočet.
     */
    fun cancel() {
        job?.cancel()
        job = null
        mutableState.value = mutableState.value.copy(next = null)
    }

    /** Pustit hned: cíl odpočtu (`null`, když neběží) a odpočet končí. */
    fun playNow(): T? = mutableState.value.next.also { cancel() }
}
