package eu.tintera.plume.video

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Je vidět ovládání? Pravidlo pro všechny platformy ([VideoState.controlsVisible]):
 *
 * - **Drží se** ([pinned]), dokud video nehraje (pauza, čekání, konec), přetáčí se, nebo je
 *   otevřené něco, co ovládání potřebuje ([hold]: řada akcí, nabídka kvality, dialog).
 * - **Jinak zmizí** [hideMs] po posledním doteku ([touch]: stisk na ovladači, ťuknutí) nebo po
 *   tom, co držení skončilo — rozběhnuté video, potvrzené přetáčení i zavřený dialog nechají
 *   ovládání chvíli vidět, ne že zmizí v tom samém okamžiku.
 *
 * [onChange] se volá, když časovač ovládání schová (session pak stav zveřejní).
 */
internal class ControlsVisibility(
    private val scope: CoroutineScope,
    private val hideMs: Long,
    private val onChange: () -> Unit,
) {
    /** Ukázané dotekem, dokud nedoběhne časovač. */
    private var shown = true
    private var held = false
    private var wasPinned = true
    private var timer: Job? = null

    /** Doteky: ovládání se ukáže a časovač běží znovu. */
    fun touch() {
        shown = true
        restartTimer()
    }

    /** Schová hned (ťuknutí na ukázané ovládání); co ho drží, drží dál. */
    fun hide() {
        shown = false
        timer?.cancel()
    }

    fun hold(held: Boolean) {
        this.held = held
    }

    /**
     * Viditelnost pro stav, kde [pinnedByPlayback] říká, jestli ovládání drží přehrávání
     * (nehraje, přetáčí se). Konec držení spustí časovač, jako by se na ovladač sáhlo.
     */
    fun visible(pinnedByPlayback: Boolean): Boolean {
        val pinned = pinnedByPlayback || held
        if (wasPinned && !pinned) touch()
        wasPinned = pinned
        return pinned || shown
    }

    private fun restartTimer() {
        timer?.cancel()
        timer = scope.launch {
            delay(hideMs)
            shown = false
            onChange()
        }
    }
}
