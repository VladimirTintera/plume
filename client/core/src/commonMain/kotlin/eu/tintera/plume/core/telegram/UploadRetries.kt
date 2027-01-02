package eu.tintera.plume.core.telegram

/** Neodeslaná zpráva se souborem — chat a (místní) id. */
data class FailedUpload(val chatId: Long, val messageId: Long)

/**
 * Zprávy, u nichž server přibrzdil nahrávání a které se po pauze pošlou znovu samy. Čistá logika
 * bez TDLib; vlákna a čekání řeší volající ([TdlTransferMonitor]).
 *
 * Účtu bez Premium server nahrávání brzdí (`FLOOD_PREMIUM_WAIT`). Oficiální klient prostě čeká,
 * TDLib ale po minutě čekání na jednu část nahrávání vzdá. Nahrané části zůstanou, takže po pauze
 * soubor naváže — pomalu, ale dojede.
 */
internal class UploadRetries {

    /** [file] je cesta k souboru: id zprávy se s každým pokusem mění a id souboru může taky. */
    class Entry(val file: String, val transferred: Long, val total: Long) {
        /** Už se posílá znovu: smazání staré zprávy je od nás, ne od uživatele. */
        var resending = false
    }

    private class Attempts(val transferred: Long, val stuck: Int)

    private val entries = mutableMapOf<FailedUpload, Entry>()
    private val attempts = mutableMapOf<String, Attempts>()

    val waiting: Set<FailedUpload> get() = entries.keys.toSet()

    /** Zprávy, které ještě jde zrušit: čekají, ale znovu se neposílají. */
    val cancellable: Set<FailedUpload> get() = entries.filterValues { !it.resending }.keys

    /**
     * Zpráva neodešla. Vrátí, za kolik sekund ji poslat znovu, nebo `null`, když se zkoušet nemá:
     * server chce dlouhou pauzu, nebo se soubor několikrát po sobě nepohnul.
     */
    fun failed(upload: FailedUpload, entry: Entry, waitSeconds: Int): Int? {
        val previous = attempts[entry.file]
        val stuck = if (previous != null && entry.transferred <= previous.transferred) previous.stuck + 1 else 0
        attempts[entry.file] = Attempts(entry.transferred, stuck)
        if (waitSeconds > MAX_WAIT_SECONDS || stuck >= MAX_STUCK) return null
        entries[upload] = entry
        return waitSeconds.coerceAtLeast(1)
    }

    /** Pauza uplynula; `false`, když zprávu mezitím někdo smazal nebo poslal ručně. */
    fun startResend(upload: FailedUpload): Boolean {
        val entry = entries[upload] ?: return false
        entry.resending = true
        return true
    }

    fun finished(upload: FailedUpload) {
        entries.remove(upload)
    }

    /** Zpráva z chatu zmizela. Posílá-li se znovu, zmizela kvůli tomu a drží se dál. */
    fun deleted(upload: FailedUpload) {
        if (entries[upload]?.resending == false) entries.remove(upload)
    }

    fun clear() {
        entries.clear()
        attempts.clear()
    }

    /**
     * Souhrn nahrávání: dokud se jen čeká na další pokus, je to pořád přenos. Jinak by skončila
     * služba v popředí a z pozadí by ji Android 12+ už spustit nedovolil.
     */
    fun summary(active: TransferActivity): TransferActivity =
        if (!active.isIdle || entries.isEmpty()) {
            active
        } else {
            active.copy(
                files = entries.size,
                transferredBytes = entries.values.sumOf { it.transferred },
                totalBytes = entries.values.sumOf { it.total },
                cancellable = cancellable.size,
            )
        }

    private companion object {
        /** Delší pauzu si server řekne u skutečného zákazu; tam rozhodne uživatel. */
        const val MAX_WAIT_SECONDS = 300
        const val MAX_STUCK = 5
    }
}
