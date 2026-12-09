package eu.tintera.plume.core.storage

import android.content.Context
import android.os.StatFs
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.AuthStage
import eu.tintera.plume.core.telegram.DEFAULT_CLEAR_CATEGORIES
import eu.tintera.plume.core.telegram.StorageCategory
import eu.tintera.plume.core.telegram.StorageRepository
import eu.tintera.plume.core.telegram.TelegramSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Automatický úklid stažených médií pro zařízení bez nastavení úložiště — hodinky a televizi.
 * Fotky, videa a hlasovky se stahují do mezipaměti TDLib; soubory zůstávají na serveru a stáhnou
 * se znovu, až je někdo otevře.
 *
 * - **Pevné meze, ne volby** jako na telefonu (`StorageCleaner` ve `shared`): média, na která se
 *   nesáhlo [keepSeconds], a pak nejdéle nepoužitá nad [maxBytes]. Každá aplikace si je dává
 *   sama (hodinky mají místa nejmíň, televize stahuje videa).
 * - **`optimizeStorage` přes [StorageRepository.cleanUp], ne `use_storage_optimizer`** — ten bere
 *   meze z dalších voleb TDLib s výchozími hodnotami, které nikdo nevolil (zdůvodnění u telefonu).
 *   Samolepky, avatary a náhledy úklid nechá být, soubor mladší než hodina taky — tedy i video,
 *   které se právě přehrává.
 * - **Nejvýš jednou za [intervalSeconds]**, kontroluje se po přihlášení a pak každých
 *   [checkPeriodMs], dokud proces běží: televize nechává aplikaci v paměti celé dny a jen po
 *   startu by úklid neproběhl nikdy. Kontrola je jen čtení času a volného místa.
 * - **Při nedostatku místa ([lowSpaceBytes]) hned a přísněji**, bez ohledu na čas posledního
 *   úklidu: strop [maxBytes] dělený [LOW_SPACE_DIVISOR] a čerstvé soubory nedotknutelné jen
 *   [LOW_SPACE_IMMUNITY_SECONDS]. Úklid jednou za den totiž strop drží jen v tu chvíli a soubory
 *   mladší než hodina do něj TDLib vůbec nepočítá: televize, která pouští videa z kanálu jedno
 *   za druhým, stáhne za večer gigabajty a zaplnila úložiště tak, že přehrávání padalo.
 *   Kontrolu si může vyžádat i ten, kdo se chystá stahovat ([requestCheck], přehrávač).
 * - Úklid a ruční vyčištění ([clearNow]) se nesmí potkat: souběžné `optimizeStorage` TDLib ruší.
 *   Proto má být čistič v procesu jeden.
 */
class AutoStorageCleaner(
    private val context: Context,
    private val repository: StorageRepository,
    private val scope: CoroutineScope,
    /** Soubor `SharedPreferences` s časem posledního úklidu (hodinky `wear_storage`). */
    private val prefsName: String,
    private val keepSeconds: Int,
    private val maxBytes: Long,
    /** Volné místo v zařízení, pod kterým se uklízí hned a přísněji; `null` = jen podle času. */
    private val lowSpaceBytes: Long? = null,
    private val checkPeriodMs: Long = HOUR_MS,
    private val intervalSeconds: Long = DAY_SECONDS,
    private val now: () -> Long = { System.currentTimeMillis() / 1000 },
    private val freeBytes: () -> Long = { StatFs(context.filesDir.path).availableBytes },
) {
    private val logger = Logger.withTag("AutoStorage")
    private val mutex = Mutex()

    fun start(session: TelegramSession) {
        scope.launch {
            session.authStage.collectLatest { stage ->
                if (stage != AuthStage.Ready) return@collectLatest
                while (true) {
                    runIfDue()
                    delay(checkPeriodMs)
                }
            }
        }
    }

    /**
     * Zkontroluje volné místo hned, ne až při další pravidelné kontrole — před stahováním velkého
     * souboru (video). Kontrola je levná; úklid proběhne, jen když je místa málo nebo je na řadě.
     */
    fun requestCheck() {
        scope.launch { runIfDue() }
    }

    private suspend fun runIfDue() = mutex.withLock {
        val free = runCatching(freeBytes).getOrNull()
        val low = lowSpaceBytes != null && free != null && free < lowSpaceBytes
        val last = prefs().getLong(KEY_LAST, 0L).takeIf { it > 0 }
        if (!low && !cleanupIntervalElapsed(last, now(), intervalSeconds)) return@withLock
        val result = if (low) {
            repository.cleanUp(
                olderThanSeconds = keepSeconds,
                maxBytes = maxBytes / LOW_SPACE_DIVISOR,
                immunitySeconds = LOW_SPACE_IMMUNITY_SECONDS,
            )
        } else {
            repository.cleanUp(olderThanSeconds = keepSeconds, maxBytes = maxBytes)
        }
        result.onSuccess { freed ->
            prefs().edit().putLong(KEY_LAST, now()).apply()
            logger.i { "Úklid úložiště ($prefsName${if (low) ", málo místa: $free B volných" else ""}) uvolnil $freed B" }
        }
    }

    /**
     * Uvolní místo pro stahování, které se jinak nevejde ([AndroidDownloadSpace]): smaže všechna
     * média starší než [FREE_UP_IMMUNITY_SECONDS] bez ohledu na strop (výchozí výběr TDLib, tedy
     * bez samolepek, avatarů a náhledů). Tvrdší než úklid při nedostatku místa, protože se volá,
     * až když se soubor, na který uživatel čeká, opravdu nevejde.
     */
    suspend fun freeUpNow(): Result<Long> = mutex.withLock {
        repository.cleanUp(olderThanSeconds = 0, maxBytes = 0, immunitySeconds = FREE_UP_IMMUNITY_SECONDS)
            .onSuccess { freed -> logger.i { "Uvolnění místa pro stahování ($prefsName) smazalo $freed B" } }
    }

    /**
     * Vyčistí stažené soubory hned (Nastavení hodinek a televize) — výchozí výběr jako v dialogu
     * telefonu: média ano, samolepky a avatary ne; v chatu [chatId], nebo všude. Vrací uvolněné
     * bajty.
     */
    suspend fun clearNow(categories: Set<StorageCategory> = DEFAULT_CLEAR_CATEGORIES, chatId: Long? = null): Result<Long> =
        mutex.withLock { repository.clear(categories, chatId) }

    private fun prefs() = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    private companion object {
        const val KEY_LAST = "last_cleanup"
        const val DAY_SECONDS = 24 * 3600L
        const val HOUR_MS = 3600_000L

        /** Při nedostatku místa smí stažená média zabrat jen čtvrtinu běžného stropu. */
        const val LOW_SPACE_DIVISOR = 4

        /**
         * Jak dlouho je čerstvý soubor nedotknutelný při nedostatku místa. Rozestahované video se
         * zapisuje pořád, takže zůstane. Hotové video, na které se někdo dívá déle, smazat jde
         * (TDLib nezná soubory otevřené přehrávačem, `optimizeStorage` je vyloučit neumí); je to
         * menší zlo než plné úložiště, na kterém nejde stáhnout nic.
         */
        const val LOW_SPACE_IMMUNITY_SECONDS = 10 * 60

        /** Při uvolňování místa pro stahování zůstane jen to, co se stáhlo v poslední minutě. */
        const val FREE_UP_IMMUNITY_SECONDS = 60
    }
}
