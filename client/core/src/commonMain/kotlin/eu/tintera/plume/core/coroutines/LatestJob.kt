package eu.tintera.plume.core.coroutines

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Úloha, ze které platí jen POSLEDNÍ spuštění: nové zruší to, které ještě běží.
 *
 * Na „přečti znovu" po updatu. Spouštět čtení pro každý update vlastním `launch` znamená
 * souběžná čtení, která doběhnou v libovolném pořadí — a poslední zapíše, i když četlo
 * starší stav (seznam blokovaných bez právě vráceného odesílatele, počet členů před
 * vyhozením). Viz „Akce nad chatem" v `docs/poznatky/seznam-chatu.md`. Volat z jednoho vlákna
 * (ViewModel na `Dispatchers.Main`).
 */
class LatestJob(private val scope: CoroutineScope) {
    private var job: Job? = null

    fun launch(block: suspend CoroutineScope.() -> Unit) {
        job?.cancel()
        job = scope.launch(block = block)
    }
}
