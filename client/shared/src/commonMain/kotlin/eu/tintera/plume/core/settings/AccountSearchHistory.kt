package eu.tintera.plume.core.settings

import eu.tintera.plume.core.telegram.AuthStage
import eu.tintera.plume.ui.model.SearchQueryHistory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/**
 * Historie hledaných výrazů účtu ([SearchQueryHistory] pro `ChatSearch`) ve volbách účtu
 * ([AccountSettings.searchQueries]) — jen v zařízení, nesynchronizuje se.
 *
 * **Odhlášením zmizí** ([start]): slot účtu se po odhlášení použije pro další přihlášení,
 * a ten by jinak viděl, co hledal předchozí účet. Ostatní volby účtu odhlášení přežívají (zamčené
 * chaty, klávesnice botů), ty ale nesou id chatů, která v cizím účtu nic neznamenají; hledaný
 * text čitelný je.
 */
class AccountSearchHistory(
    private val account: AccountSettings,
    /** `TelegramSession.authStage`. */
    private val authStage: StateFlow<AuthStage>,
    private val scope: CoroutineScope,
) : SearchQueryHistory {

    override suspend fun queries(): List<String> = account.searchQueries()

    override suspend fun setQueries(queries: List<String>) = account.setSearchQueries(queries)

    fun start() {
        scope.launch {
            authStage.filter { it.signedOut }.collect {
                if (account.searchQueries().isNotEmpty()) account.setSearchQueries(emptyList())
            }
        }
    }
}
