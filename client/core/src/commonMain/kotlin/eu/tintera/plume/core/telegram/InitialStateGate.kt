package eu.tintera.plume.core.telegram

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Vstup stavů přihlášení JEDNOHO klienta TDLib: ze dvou cest dělá jednu.
 *
 * **Úvodní stav se může ztratit.** TDLib pošle `updateAuthorizationState(WaitTdlibParameters)`
 * hned po PRVNÍM požadavku, který klient dostane, a wrapper updaty rozesílá přes `SharedFlow`
 * bez paměti — kdo v tu chvíli neodebírá, o update přijde. Na desktopu prvnímu klientovi posílá
 * požadavek nastavení logu TDLib (`configureTdlibLog`, z `Dispatchers.IO`, hned při vzniku
 * klienta), takže závodí s přihlášením odběru v session. Když vyhrál, `setTdlibParameters`
 * neodešly nikdy a aplikace zůstala natrvalo na „Připojuji se“ (TDLib při zavření hlásil
 * `Close Td in state 0`, tedy pořád čekal na parametry); pomohl jen restart.
 *
 * **Proto se bere i odpověď na `getAuthorizationState`** — ta stav vrací přímo, nejen updatem.
 * Použije se jen tehdy, když ještě žádný update nepřišel ([response]); jinak je update novější
 * a odpověď by ho přepsala starším stavem.
 *
 * **Úvodní stav se nesmí zpracovat dvakrát.** Přijde-li odpověď dřív než (neztracený) update,
 * dorazí týž stav ještě jednou. `setTdlibParameters` podruhé by TDLib odmítla a start by skončil
 * chybou, proto se první update stejný jako zpracovaná odpověď ([isInitial]) zahodí.
 *
 * Zámek drží zpracování po jednom, jako dřív samotný `collect` — odpověď a update běží
 * v různých korutinách na `Dispatchers.Default`. Samostatná třída kvůli testu, uvnitř session
 * s živým klientem by se to neotestovalo (jako [unlockDatabase]).
 */
internal class InitialStateGate<S : Any>(
    private val isInitial: (S) -> Boolean,
    private val handle: suspend (S) -> Unit,
) {
    private val mutex = Mutex()
    private var updateSeen = false
    private var initialFromResponse = false

    /** Stav z updatu. */
    suspend fun update(state: S) {
        mutex.withLock {
            val duplicate = !updateSeen && initialFromResponse && isInitial(state)
            updateSeen = true
            if (!duplicate) handle(state)
        }
    }

    /**
     * Stav z odpovědi na `getAuthorizationState`. Vrací `true`, když se použil — tedy když do té
     * doby nepřišel žádný update.
     */
    suspend fun response(state: S): Boolean = mutex.withLock {
        if (updateSeen) return@withLock false
        initialFromResponse = isInitial(state)
        handle(state)
        true
    }
}
