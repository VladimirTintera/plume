package eu.tintera.plume.core.storage

/**
 * Místo na disku pro stahování: kolik je volného, jakou rezervu nechat a jak místo uvolnit.
 * Dodává ho platforma, která stahování hlídá (televize); bez něj se stahuje jako dřív.
 */
interface DownloadSpace {
    /** Volné místo na disku se staženými soubory. */
    fun freeBytes(): Long

    /** Kolik místa má po stahování zbýt — TDLib potřebuje kam zapsat svůj deník a databázi. */
    val reserveBytes: Long

    /** Uvolní místo úklidem stažených médií; vrací uvolněné bajty. */
    suspend fun makeRoom(): Long
}

/**
 * Brána, přes kterou `TdlFileRepository` pouští stahování, když platforma dodá [DownloadSpace].
 *
 * - **Proč:** na plném disku TDLib nezapíše svůj deník a ukončí proces (`LOG_IF(FATAL, …)
 *   "Failed to flush binlog"` v `Binlog.cpp`, `SIGABRT` bez výjimky v Kotlinu). Chyba zápisu
 *   stahovaného souboru by se ohlásit dala, jenže deník se zapisuje dřív. Stahování se proto musí
 *   zastavit, DOKUD místo je.
 * - **Před stahováním** ([allows]): vejde se zbytek souboru tak, aby zůstala rezerva? Když ne,
 *   zkusí se uklidit ([DownloadSpace.makeRoom], nejvýš jednou za [makeRoomIntervalMs], aby
 *   seznam fotek na plném disku nespouštěl úklid pro každou) a zeptá se znovu.
 * - **Během stahování** ([runningOut]): klesne-li volné místo pod rezervu, stahování se zastaví.
 *   Ptá se nejvýš jednou za [checkIntervalMs] — průběh chodí desítkykrát za vteřinu a stačí
 *   vědět, jak na tom disk je zhruba teď.
 */
class DownloadSpaceGate(
    private val space: DownloadSpace,
    private val nowMs: () -> Long,
    private val checkIntervalMs: Long = CHECK_INTERVAL_MS,
    private val makeRoomIntervalMs: Long = MAKE_ROOM_INTERVAL_MS,
) {
    private var lastCheckMs = Long.MIN_VALUE / 2
    private var lastMakeRoomMs = Long.MIN_VALUE / 2

    /** Smí se stáhnout ještě [remainingBytes] (0 = neznámo, jen rezerva)? */
    suspend fun allows(remainingBytes: Long): Boolean {
        if (fits(remainingBytes)) return true
        val now = nowMs()
        if (now - lastMakeRoomMs < makeRoomIntervalMs) return false
        lastMakeRoomMs = now
        space.makeRoom()
        return fits(remainingBytes)
    }

    /** Došlo místo během stahování? Mezi dvěma dotazy na disk vrací `false`. */
    fun runningOut(): Boolean {
        val now = nowMs()
        if (now - lastCheckMs < checkIntervalMs) return false
        lastCheckMs = now
        return space.freeBytes() < space.reserveBytes
    }

    private fun fits(remainingBytes: Long): Boolean =
        space.freeBytes() - remainingBytes.coerceAtLeast(0) >= space.reserveBytes

    private companion object {
        const val CHECK_INTERVAL_MS = 1_000L
        const val MAKE_ROOM_INTERVAL_MS = 60_000L
    }
}
