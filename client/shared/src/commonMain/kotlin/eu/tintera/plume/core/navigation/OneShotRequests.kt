package eu.tintera.plume.core.navigation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Jednorázový požadavek mezi částmi aplikace, které o sobě nevědí: jedna ho vyšle ([post]),
 * druhá ho při zobrazení vyřídí a spotřebuje. Drží se ve `StateFlow`, ne v kanálu, aby ho
 * obrazovka, která vznikne až po vyslání (otevřený chat, profil po přepnutí), ještě zastihla.
 *
 * Spotřebuje se přes `compareAndSet` s tím, co se vyřídilo: novější požadavek, který mezitím
 * přišel, tak nezmizí s tím starým. Dřív to bylo deset tříd se stejnými řádky; teď je v nich jen
 * to, čím se liší (data požadavku, kdo ho smí vyřídit).
 */
abstract class OneShotRequests<T : Any> {
    private val pending = MutableStateFlow<T?>(null)

    /** Čekající požadavek, nebo `null`. */
    val request: StateFlow<T?> = pending.asStateFlow()

    fun post(request: T) {
        pending.value = request
    }

    protected fun clear(matches: (T) -> Boolean) {
        pending.value?.takeIf(matches)?.let { pending.compareAndSet(it, null) }
    }
}

/** Požadavek pro kohokoli (otevřít chat, odkaz, článek); vyřizuje se přesně ten, který přišel. */
open class GlobalRequests<T : Any> : OneShotRequests<T>() {
    fun consume(request: T) = clear { it == request }
}

/**
 * Požadavek pro obrazovku jednoho chatu (skok na zprávu, odpověď, hledání, záložka profilu):
 * spotřebuje ho jen obrazovka téhož chatu, jinak by ho otevřený cizí chat „vyřídil" a ztratil.
 */
open class PerChatRequests<T : Any>(private val chatIdOf: (T) -> Long) : OneShotRequests<T>() {
    fun consume(chatId: Long) = clear { chatIdOf(it) == chatId }
}
