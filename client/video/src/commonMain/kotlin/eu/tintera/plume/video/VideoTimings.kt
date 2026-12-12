package eu.tintera.plume.video

/**
 * Čísla časovačů a kroků přehrávače ([VideoSession]). Výchozí sada je jedna pro všechny
 * platformy; platforma, která má důvod k jiné hodnotě, ji změní na jednom místě, kde session
 * skládá (`VideoTimings.Default.copy(…)`). **Jsou tu jen čísla, ne pravidla**: co se po
 * uplynutí stane, je v session pro všechny stejně (docs/navrh-video-prehravac.md, „Session").
 */
data class VideoTimings(
    /** Jak dlouho je po rozběhnutí z pamatované pozice vidět „Pokračuje od…". */
    val resumeHintMs: Long = 6_000,
    /** Skok ±: tlačítka přetáčení na ovladači, krok šipky při přetáčení, dvojí ťuknutí. */
    val seekStepMs: Long = 10_000,
    /** Jemný skok: šipka na klávesnici telefonu a desktopu (jako YouTube; dvojí ťuknutí skáče o [seekStepMs]). */
    val fineSeekStepMs: Long = 5_000,
    /**
     * Za jak dlouho po posledním kroku nepotvrzený cíl přetáčení zmizí. Tiše se ZRUŠÍ, ne
     * potvrdí: šipka zmáčknutá omylem nesmí sama přesunout místo, kde se člověk díval.
     */
    val scrubIdleCancelMs: Long = 8_000,
    /** Po kolika opakováních podržené šipky se přetáčí rychleji… */
    val fastScrubAfterRepeats: Int = 8,
    /** …a o kolik. */
    val fastScrubStepMs: Long = 30_000,
    /** Za jak dlouho po posledním doteku zmizí ovládání hrajícího videa. */
    val controlsHideMs: Long = 3_000,
) {
    companion object {
        val Default = VideoTimings()
    }
}
