package eu.tintera.plume.core.connectivity

import co.touchlab.kermit.Logger
import eu.tintera.plume.core.settings.AutoDownloadLimits
import eu.tintera.plume.core.settings.AutoDownloadSettings
import eu.tintera.plume.core.settings.autoDownloadLevel
import eu.tintera.plume.core.settings.limits
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.runningReduce
import kotlinx.coroutines.flow.stateIn

/**
 * Síť, podle které se rozhoduje o médiích (automatické stahování, kvalita videa): **výpadek
 * ([NetworkKind.None]) drží poslední známou síť**. Přepnutí na limity mobilních dat by při
 * výpadku zmenšilo kvalitu přehrávaného videa a zahodilo rozstahovaný soubor, a bez sítě se
 * stejně nic nestáhne. Jen první hlášení projde, jaké je (výpadek pak platí jako mobilní data).
 *
 * Dřív to tak dělala jen televize; telefon při výpadku přepnul na mobilní data.
 */
fun Flow<NetworkStatus>.mediaNetworkKind(): Flow<NetworkKind> =
    map { it.kind }.runningReduce { last, next -> if (next == NetworkKind.None) last else next }

/**
 * Co se smí stáhnout samo PRÁVĚ TEĎ a jakou kvalitu videa automatika hraje — telefon, desktop,
 * iOS i televize: úroveň z nastavení ([levels]; televize nastavení nemá a dává výchozí) pro síť,
 * na které zařízení je ([mediaNetworkKind]), snížená spořičem dat ([autoDownloadLevel]).
 * Přepne se sama s výměnou sítě — kdo vyjde z Wi-Fi, nemá na mobilních datech dostahovat to,
 * co by doma stáhl.
 *
 * Jedna instance na proces (Koin `single`), aby se monitor sítě neodebíral za každou bublinu.
 */
class AutoDownloadPolicy(levels: StateFlow<AutoDownloadSettings>, network: NetworkMonitor, scope: CoroutineScope) {

    private val logger = Logger.withTag("AutoDownload")

    /** Ozvala se už síť? Do té doby platí mobilní data — opatrnější z obou možností. */
    val networkKnown: StateFlow<Boolean> = network.status.map { true }
        .stateIn(scope, SharingStarted.Eagerly, false)

    val limits: StateFlow<AutoDownloadLimits> = combine(
        levels,
        // Do první zprávy od monitoru platí mobilní data — opatrnější z obou možností.
        network.status.onStart { emit(NetworkStatus(NetworkKind.Mobile, generation = -1)) }.mediaNetworkKind(),
        network.saveData.onStart { emit(false) },
    ) { settings, kind, saveData ->
        Triple(autoDownloadLevel(settings, kind, saveData), kind, saveData)
    }
        // Android hlásí síť i při změně kvality signálu; zajímá nás jen jiná úroveň.
        .distinctUntilChanged { old, new -> old.first == new.first }
        .onEach { (level, kind, saveData) -> logger.i { "Automatické stahování: $level (síť $kind, spořič dat $saveData)" } }
        .map { (level) -> level.limits }
        .stateIn(
            scope,
            SharingStarted.Eagerly,
            autoDownloadLevel(levels.value, NetworkKind.Mobile, saveData = false).limits,
        )
}
