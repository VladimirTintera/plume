package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.Update
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest

/**
 * Drží aktuální instanci [TdlClient] jednoho účtu.
 *
 * TDLib klient je jeden na účet — má vlastní spojení a lokální databázi v adresáři účtu
 * (`TelegramPaths` podle slotu). Dva klienti nad týmž adresářem by si databázi poškodili, proto
 * holder vzniká jednou v části účtu (`accountModule`). Existuje proto, aby klienta mohly sdílet
 * všechny implementace nad TDLib a přitom zůstal privátní vůči zbytku aplikace.
 *
 * **Instance se po odhlášení mění.** Odhlášením TDLib klienta zavře (`AuthorizationStateClosed`)
 * a wrapper ukončí všechny jeho update flows — dalšího přihlášení se zavřený klient nedočká.
 * Proto se nesmí zachytit do `val`: požadavky jdou přes [client] (vždy aktuální) a odběry přes
 * [updates], které se na nového klienta přepnou samy.
 */
class TelegramClientHolder {

    private val _clients = MutableStateFlow(TdlClient.create().also(::configureTdlibLog))

    /** Opakované odeslání; tady proto, že zámek a tiché zprávy musí být pro účet jedny. */
    internal val messageResend = MessageResend()

    val client: TdlClient get() = _clients.value

    /** Nová instance po odhlášení. Starou už TDLib zavřel, takže nemá co uklízet. */
    fun recreate(): TdlClient = TdlClient.create().also(::configureTdlibLog).also { _clients.value = it }

    /** Odběr updatů, který přežije výměnu klienta. */
    fun <T> updates(select: TdlClient.() -> Flow<T>): Flow<T> =
        _clients.flatMapLatest { it.select() }

    /**
     * Signál „přečti znovu" pro vzor „přečti a pak hlídej změny": první `Unit` přijde, až je
     * odběr updatů PŘIHLÁŠENÝ, další s každým updatem, na který [relevant] řekne ano. Viz
     * [changesFromSubscription] — proč ne `onStart { emit(Unit) }` nad [updates].
     */
    fun changes(relevant: (Update) -> Boolean): Flow<Unit> =
        _clients.flatMapLatest { it.allUpdates.changesFromSubscription(relevant) }

    /**
     * Updaty, na které [relevant] řekne ano, a před nimi `null` ve chvíli, kdy odběr stojí — viz
     * [fromSubscription]. Kde se data berou z updatu, ne z nového čtení.
     */
    fun updatesFromSubscription(relevant: (Update) -> Boolean): Flow<Update?> =
        _clients.flatMapLatest { it.allUpdates.fromSubscription(relevant) }

    /** Ozve se při každé výměně klienta — tedy po dokončeném odhlášení. Na úklid kešek. */
    val replaced: Flow<TdlClient> = _clients.drop(1)
}
