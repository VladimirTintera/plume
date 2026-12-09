package eu.tintera.plume.core.storage

/**
 * Uplynulo od posledního úklidu ([lastRunAt], vteřiny; `null` = ještě nebyl) aspoň
 * [intervalSeconds]? Čas v budoucnosti (hodiny posunuté zpátky) se bere jako „dávno" — jinak by
 * se po posunu hodin neuklízelo, dokud je nedoženou, i dny. Úklid podle voleb na telefonu
 * (`cleanupDue`) i automatický úklid hodinek a televize ([AutoStorageCleaner]); ten druhý dřív
 * počítal jen rozdíl a po posunu hodin zpátky čekal.
 */
fun cleanupIntervalElapsed(lastRunAt: Long?, now: Long, intervalSeconds: Long): Boolean =
    lastRunAt == null || lastRunAt > now || now - lastRunAt >= intervalSeconds
