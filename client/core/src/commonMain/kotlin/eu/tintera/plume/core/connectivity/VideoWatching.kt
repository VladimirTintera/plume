package eu.tintera.plume.core.connectivity

import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update

/**
 * Dívá se uživatel na video? Po tu dobu nejsme pro ostatní online
 * ([eu.tintera.plume.core.telegram.ConnectionController]): aplikace je sice na obrazovce, ale
 * uživatel nečte a neodpoví, a zelená tečka protějškům slibovala opak.
 *
 * Jedna instance na proces. Hlásí ji přehrávač, dokud video hraje na celé obrazovce nebo
 * v okénku obrazu v obraze, které ho drží ([begin] / [end]). Držení se **počítají**: při
 * listování začne další video dřív, než předchozí skončí.
 */
class VideoWatching {

    private val holds = MutableStateFlow(0)

    /**
     * Začátek platí hned, konec až po [GRACE]: přehrávání se přeruší i dočítáním, přetočením
     * nebo přechodem na další video a ostatním by online pokaždé probliklo.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val watching: Flow<Boolean> = flow {
        var reported = false
        emitAll(
            holds.map { it > 0 }.distinctUntilChanged().transformLatest { playing ->
                if (!playing && reported) delay(GRACE)
                reported = playing
                emit(playing)
            },
        )
    }.distinctUntilChanged()

    fun begin() = holds.update { it + 1 }

    fun end() = holds.update { (it - 1).coerceAtLeast(0) }

    companion object {
        val GRACE = 10.seconds
    }
}
