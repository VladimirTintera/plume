package eu.tintera.plume.core.navigation

import eu.tintera.plume.core.accounts.AccountSlot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Odkaz na Telegram, který přišel zvenčí: z jiné aplikace (`t.me/…`, `tg://…` přes systém)
 * nebo z čtečky QR kódů. Otevírá ho shell ([eu.tintera.plume.features.links.ExternalLinkHost]),
 * ne obrazovka, ze které přišel — žádná tu být nemusí.
 *
 * Stav, ne událost, ze stejného důvodu jako [ChatOpenRequests]: odkaz může přijít do aplikace,
 * která teprve naběhla nebo visí na přihlášení, a musí si počkat, až ho bude mít kdo otevřít.
 * Čeká vždy jen jeden — novější přepíše starší, jako druhé ťuknutí na odkaz.
 *
 * **Účet odkazu** ([LinkOpenRequest.slot]): odkaz z jiné aplikace účet nemá (`null`) a otevře
 * ho výchozí účet, u pozvánky a mini aplikace se s víc účty zeptá kterým. Odkaz z obrazovky
 * jednoho účtu (Instant View, oznámení účtu, čtečka v nové konverzaci) nese její slot
 * a otevře se v ní bez ptaní.
 */
class LinkOpenRequests {

    private val pending = MutableStateFlow<LinkOpenRequest?>(null)

    val request: StateFlow<LinkOpenRequest?> = pending.asStateFlow()

    fun request(url: String, slot: AccountSlot? = null) {
        pending.value = LinkOpenRequest(url, serial++, slot)
    }

    /** Vyřízeno; porovnává se s tím, co volající opravdu vyzvedl (viz [ChatOpenRequests.consume]). */
    fun consume(request: LinkOpenRequest) {
        pending.compareAndSet(request, null)
    }

    private var serial = 0L
}

/**
 * Odkaz k otevření. [serial] odliší dvakrát po sobě poslaný tentýž odkaz — druhé naskenování
 * stejného kódu se má otevřít znovu, ne splynout s prvním. [slot] je účet, kterým se odkaz
 * otevře; `null` = odkaz zvenčí, rozhodne výchozí účet.
 */
data class LinkOpenRequest(val url: String, val serial: Long, val slot: AccountSlot? = null)

