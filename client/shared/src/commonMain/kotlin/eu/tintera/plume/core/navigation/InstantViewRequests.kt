package eu.tintera.plume.core.navigation


/**
 * Žádost o čtečku Instant View. Přes sdílený objekt, ne přes parametr konverzace: obrazovku
 * konverzace drží na hraně počet registrů v dexu (viz CLAUDE.md), takže otevření čtečky
 * vyřídí shell, jako odkazy zvenčí ([LinkOpenRequests]).
 */
class InstantViewRequests : GlobalRequests<InstantViewRequest>() {
    fun request(url: String) = post(InstantViewRequest(url, serial++))

    private var serial = 0L
}

/** [serial] odliší dvakrát po sobě otevřenou tutéž stránku (zavřít a otevřít znovu). */
data class InstantViewRequest(val url: String, val serial: Long)
