package eu.tintera.plume.core.storage

import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.KnownImagePaths
import eu.tintera.plume.core.telegram.StorageRepository
import eu.tintera.plume.core.telegram.StorageUsage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class StorageOverviewState(
    /** Databáze TDLib; `null` = ještě se nezjistila. */
    val databaseBytes: Long? = null,
    /** Podrobný přehled po druzích a chatech; `null` = ještě se počítá (u velké keše vteřiny). */
    val usage: StorageUsage? = null,
    /** Přehled se nenačetl a žádný starší není — místo čísel hláška. */
    val loadFailed: Boolean = false,
    /** Právě se maže — tlačítka se mezitím nedají stisknout znovu. */
    val clearing: Boolean = false,
)

/**
 * Přehled úložiště pro telefon i televizi: kolik zabírá databáze, kolik stažené soubory po
 * druzích a po chatech, a mazání. Platforma k němu přidá své (telefon modely AI, balíčky
 * překladu a volby úklidu, televize volné místo) a kreslí ho po svém.
 *
 * - **Po každém mazání se přehled čte znovu** — co se smazalo a co mezitím přibylo, ví jen TDLib.
 *   Načíst ho ale musí volající ([load]): jen on ví, jestli už jedno počítání neběží.
 * - **Rychlý přehled souborů se nebere** (`databaseBytes` z `getStorageStatisticsFast` ano):
 *   velikost souborů v něm je zastaralý odhad, viz [StorageRepository.databaseBytes].
 * - **Po úspěšném mazání se zapomenou cesty k obrázkům** ([KnownImagePaths]), jinak by obrázky
 *   sahaly na smazaný soubor.
 * - Samotné mazání dodává volající ([clear] bere akci): televize ho pouští přes
 *   `AutoStorageCleaner`, se kterým se nesmí potkat, telefon rovnou přes repository.
 */
class StorageOverview(
    private val repository: StorageRepository,
    private val knownImagePaths: KnownImagePaths,
) {
    private val logger = Logger.withTag("Storage")

    private val _state = MutableStateFlow(StorageOverviewState())
    val state: StateFlow<StorageOverviewState> = _state.asStateFlow()

    /** Databáze hned (rychlé), pak podrobný přehled (prochází celý adresář, vteřiny). */
    suspend fun load(): Result<StorageUsage> {
        repository.databaseBytes()
            .onSuccess { bytes -> _state.update { it.copy(databaseBytes = bytes) } }
            .onFailure { failure -> logger.w(failure) { "Velikost databáze se nepodařilo zjistit" } }
        return repository.usage()
            .onSuccess { usage -> _state.update { it.copy(usage = usage, loadFailed = false) } }
            .onFailure { failure ->
                logger.w(failure) { "Přehled úložiště se nepodařilo načíst" }
                _state.update { it.copy(loadFailed = it.usage == null) }
            }
    }

    /**
     * Pustí mazání [action] a vrátí uvolněné bajty. Když už jedno běží, nedělá nic
     * (`null`). Přehled po něm načte volající ([load]).
     */
    suspend fun clear(action: suspend () -> Result<Long>): Result<Long>? {
        if (_state.value.clearing) return null
        _state.update { it.copy(clearing = true) }
        val result = action()
        if (result.isSuccess) knownImagePaths.forget()
        _state.update { it.copy(clearing = false) }
        return result
    }
}
