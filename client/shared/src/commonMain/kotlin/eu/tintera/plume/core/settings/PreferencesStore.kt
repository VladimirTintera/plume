package eu.tintera.plume.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Jediný odběr souboru nastavení a zápis do něj, společný pro [DataStoreAppSettings] a všechny
 * jeho části ([StoredSettings]).
 *
 * **`dataStore.data` se odebírá JEDNOU a každý zápis počká, až ten odběr načte soubor**
 * ([preferences], [edit]). Obchází se tím chyba DataStore 1.2.x: nový odběr `data` čte úvodní
 * stav bez zámku, a když zrovna běží zápis, dostane STARÁ data s už zvýšenou verzí (zápis zvedá
 * verzi před zápisem souboru). Nová data se pak v odběru zahodí jako „už viděná"
 * (`dropWhile { version <= startState.version }`) a hodnota zůstane stará až do dalšího zápisu.
 * Opraveno v DataStore 1.3.0 (čtení bez zámku bere verzi z keše); do té doby se zápis do okna
 * úvodního čtení nesmí trefit — a s pěti odběry spuštěnými při vzniku a zápisem hned po něm se
 * pod zátěží trefoval.
 */
internal class PreferencesStore(
    private val dataStore: DataStore<Preferences>,
    val scope: CoroutineScope,
) {
    /**
     * Jediný odběr souboru; `null`, dokud se nenačte. Všechny hodnoty se z něj odvozují v paměti.
     *
     * Eagerly: čte se hned při startu aplikace, ne až při první obrazovce, která se zeptá.
     */
    val preferences: StateFlow<Preferences?> = dataStore.data
        .stateIn(scope, SharingStarted.Eagerly, null)

    fun <T> value(default: T, read: (Preferences) -> T): StateFlow<T> = preferences
        .map { it?.let(read) ?: default }
        .stateIn(scope, SharingStarted.Eagerly, default)

    /** Jako [value], ale `null`, dokud se soubor nenačte — kde výchozí hodnota nesmí nic prozradit. */
    fun <T : Any> loadedValue(read: (Preferences) -> T): StateFlow<T?> = preferences
        .map { it?.let(read) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /**
     * Zápis, až je soubor načtený (viz dokumentace třídy). Po prvním načtení odběr sleduje keš
     * DataStore, a ta změnu nepropásne.
     */
    suspend fun edit(transform: (MutablePreferences) -> Unit) {
        preferences.first { it != null }
        dataStore.edit(transform)
    }

    /**
     * Uložený stav TEĎ, i se zápisy, které právě doběhly — pro suspend čtení, podle kterých se
     * rozhoduje (`autoDownloadSync()`, `loadedAutoDownload()`).
     *
     * [preferences] na to nestačí: o zápisu se dozví až z odběru, který běží na jiném vlákně,
     * takže hned po `edit` ještě drží předchozí stav. `AutoDownloadSync` tak po zápisu `Synced`
     * přečetl `null` a místo ničeho stahoval ze serveru (viz `docs/poznatky/nastaveni.md`).
     * Jednorázové `data.first()` chybu DataStore 1.2.x z dokumentace třídy nemá: vezme keš
     * s aktuální verzí, a když zrovna běží zápis, soubor z posledního DOBĚHLÉHO zápisu. Zaseknout
     * se může jen odběr, který po úvodní hodnotě poslouchá dál.
     */
    suspend fun current(): Preferences = dataStore.data.first()
}

/**
 * Základ tříd nastavení nad společným [PreferencesStore]: čtení hodnoty jako `StateFlow`, zápis
 * a okamžitý stav. Odběr souboru je jeden pro všechny, viz [PreferencesStore].
 */
internal abstract class StoredSettings(private val store: PreferencesStore) {
    protected val preferences: StateFlow<Preferences?> get() = store.preferences

    protected val scope: CoroutineScope get() = store.scope

    protected fun <T> value(default: T, read: (Preferences) -> T): StateFlow<T> = store.value(default, read)

    protected fun <T : Any> loadedValue(read: (Preferences) -> T): StateFlow<T?> = store.loadedValue(read)

    protected suspend fun edit(transform: (MutablePreferences) -> Unit) = store.edit(transform)

    protected suspend fun current(): Preferences = store.current()
}
