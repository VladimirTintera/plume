package eu.tintera.plume.video

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis

/**
 * Jak dlouho po dohrání videa běží odpočet, než se samo pustí další. Dost na přečtení, co
 * přijde, a na Zrušit; ne tolik, aby se čekalo.
 */
const val UP_NEXT_MS = 6_000L

/**
 * Odpočet do dalšího videa po dohrání — JEDNO pravidlo pro všechny přehrávače: televize (kanál
 * jako pořad, další z fronty) i prohlížeč na telefonu, desktopu a iOS (další video v chatu).
 * Platforma dodá jen to, KAM se pokračuje ([T]: žádost o přehrání na televizi, skok pageru
 * v prohlížeči), jak to pustit ([UpNextEffect]) a jak odpočet nakreslit.
 *
 * - **Začíná dohráním** ([onEnded]); není-li kam pokračovat, neběží vůbec.
 * - **Zrušení nechá dohrané video stát** ([cancel]: Zpět, Zrušit, přehrát znovu, jiná klávesa).
 *   Znovu se rozběhne až s dalším dohráním.
 * - **Pustit hned** ([playNow]: OK, Další) vezme cíl a odpočet ukončí.
 * - **Po [UP_NEXT_MS] se cíl pustí sám** ([UpNextEffect]); čas jde po snímcích, takže prstenec
 *   nebo proužek odpočtu jede plynule.
 *
 * Drží ho stav JEDNOHO videa (s dalším videem vzniká nový), takže odpočet nepřeteče do dalšího.
 */
@Stable
class UpNextCountdown<T : Any> {
    /** Kam odpočet vede; `null` = neběží. */
    var next: T? by mutableStateOf(null)
        private set

    /** Kolik z odpočtu uběhlo (ms). */
    var elapsedMs by mutableLongStateOf(0L)
        internal set

    val running: Boolean get() = next != null

    /** Uběhlá část odpočtu, 0..1 (prstenec, proužek). */
    val progress: Float get() = (elapsedMs.toFloat() / UP_NEXT_MS).coerceIn(0f, 1f)

    /** Kolik celých vteřin zbývá („Další za 5 s"); nejméně 1, nula by se ukázala jen na snímek. */
    val remainingSeconds: Int get() = ((UP_NEXT_MS - elapsedMs + 999) / 1000).toInt().coerceAtLeast(1)

    /** Video dohrálo; [next] je, kam pokračovat (`null` = nikam, odpočet nezačne). */
    fun onEnded(next: T?) {
        this.next = next
        elapsedMs = 0L
    }

    /**
     * Zrušit odpočet; dohrané video zůstane stát. Uběhlý čas se nechá: odjíždějící pilulka
     * nebo karta tak dál ukazuje vteřinu, na které se skončilo, ne zase plný odpočet.
     */
    fun cancel() {
        next = null
    }

    /** Pustit hned: cíl odpočtu (`null`, když neběží) a odpočet končí. */
    fun playNow(): T? = next.also { cancel() }
}

/**
 * Běh odpočtu [countdown]: po snímcích počítá uběhlý čas a po [UP_NEXT_MS] cíl pustí ([play]).
 * Patří k přehrávači, ne k tomu, co odpočet kreslí — schované ovládání ho nesmí zastavit.
 */
@Composable
fun <T : Any> UpNextEffect(countdown: UpNextCountdown<T>, play: (T) -> Unit) {
    val currentPlay by rememberUpdatedState(play)
    val next = countdown.next
    LaunchedEffect(countdown, next) {
        if (next == null) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (countdown.elapsedMs < UP_NEXT_MS) {
            countdown.elapsedMs = withFrameMillis { it } - start
        }
        countdown.playNow()?.let(currentPlay)
    }
}
