package eu.tintera.plume.tv

import eu.tintera.plume.core.settings.sync.CloudSyncEngine
import eu.tintera.plume.video.VideoPositionsSync
import android.app.Application
import android.content.Context
import eu.tintera.plume.core.accounts.LockedChats
import eu.tintera.plume.core.accounts.defaultAccount
import eu.tintera.plume.core.connectivity.AppForeground
import eu.tintera.plume.core.connectivity.AutoDownloadPolicy
import eu.tintera.plume.core.settings.AutoDownloadSettings
import kotlinx.coroutines.flow.MutableStateFlow
import eu.tintera.plume.core.di.APP_SCOPE
import eu.tintera.plume.core.di.coreModule
import eu.tintera.plume.core.logging.configureLogging
import eu.tintera.plume.core.settings.sync.BotCloudStore
import eu.tintera.plume.core.storage.AndroidDownloadSpace
import eu.tintera.plume.core.storage.AutoStorageCleaner
import eu.tintera.plume.core.storage.DownloadSpace
import eu.tintera.plume.core.storage.rescueLowStorage
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.ConnectionController
import eu.tintera.plume.core.telegram.StorageRepository
import eu.tintera.plume.core.telegram.TelegramSession
import eu.tintera.plume.video.ContinueWatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.qualifier.named
import org.koin.core.scope.Scope
import org.koin.dsl.module

/**
 * Televize dostane vrstvu kolem TDLib celou z `coreModule()` — klient, přihlášení, repository
 * i s eager odběry — stejně jako hodinky. UI telefonu (`appModule()` ve `shared`) sem nejde.
 */
class TvApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        // Kermit do logcatu a do Crashlytics (release), PŘED grafem závislostí: eager singletony
        // a start TDLib logují už uvnitř `startKoin` (docs/poznatky/release.md, „Hlášení pádů").
        configureLogging()
        // Na plném úložišti TDLib po startu hned shodí proces a úklid níž by nedostal šanci.
        rescueLowStorage(this, minFreeBytes = RESCUE_BELOW_BYTES, targetFreeBytes = RESCUE_TARGET_BYTES)
        val koin = startKoin {
            androidContext(this@TvApplication)
            modules(
                coreModule(
                    accountModules = {
                        listOf(
                            module {
                                single { storageCleaner(androidContext(), get(), get(named(APP_SCOPE))) }
                                // Stahování se zastaví dřív, než dojde místo (TDLib by na plném disku spadl).
                                single<DownloadSpace> { AndroidDownloadSpace(androidContext(), get(), reserveBytes = DOWNLOAD_RESERVE_BYTES) }
                                // Rozkoukaná videa: společná pravidla s telefonem (`:client:video`). Zamčené
                                // chaty televize nemá (zamyká se v zařízení), `LockedChats` by je dodal.
                                // Otevřená záložka se synchronizuje s telefonem sama (`sync`), jako seznam tam.
                                single {
                                    ContinueWatching(
                                        store = get<TvVideoPositions>(),
                                        chats = get(),
                                        conversations = get(),
                                        locked = getOrNull<LockedChats>()?.locked(get()) ?: flowOf(emptySet()),
                                        sync = get<CloudSyncEngine>(),
                                    )
                                }
                                single { positionsSync() }
                            },
                        )
                    },
                ),
                module {
                    single { TvVideoPositions(androidContext()) }
                    // Strop kvality videa podle sítě: tatáž politika jako na telefonu, s výchozími
                    // úrovněmi (televize nastavení stahování nemá).
                    single(createdAtStart = true) {
                        AutoDownloadPolicy(levels = MutableStateFlow(AutoDownloadSettings()), network = get(), scope = get(named(APP_SCOPE)))
                    }
                },
            )
        }.koin.defaultAccount()

        // TDLib se startuje s procesem, ne s první obrazovkou — jako na telefonu a hodinkách:
        // bez toho by zůstal ve WaitTdlibParameters.
        koin.get<CoroutineScope>(named(APP_SCOPE)).launch { koin.get<TelegramSession>().start() }

        // Hlášení sítě a popředí: spojení, které systém v pozadí zabil, se po návratu obnoví.
        koin.get<ConnectionController>().start()

        // Rozkoukaná videa s telefonem přes úložiště bota (`positionsSync`).
        koin.get<CloudSyncEngine>().start()

        koin.get<AutoStorageCleaner>().start(koin.get())
    }
}

/**
 * Úklid stažených médií, jeden na proces: automatický úklid, kontrola před přehráváním
 * a ruční vyčištění v Nastavení se nesmí potkat. Levné televize mají kolem 8 GB a videa
 * z kanálů (i přehrávaná po sobě) a příběhy by je zaplnila. 3 dny a 1 GB — strop výš než na
 * hodinkách, video má desítky MB a rozkoukané se smazáním souboru neztratí (pozice je zvlášť).
 * Pod 1,5 GB volného místa v televizi uklízí hned a přísněji; kontrola každých 10 minut,
 * protože přehrávání videí po sobě stáhne za hodinu i gigabajty.
 */
private fun storageCleaner(context: Context, repository: StorageRepository, scope: CoroutineScope) = AutoStorageCleaner(
    context = context,
    repository = repository,
    scope = scope,
    prefsName = "tv_storage",
    keepSeconds = 3 * 24 * 3600,
    maxBytes = GIB,
    lowSpaceBytes = GIB * 3 / 2,
    checkPeriodMs = 10 * 60_000L,
)

private const val GIB = 1024L * 1024 * 1024

/**
 * Kolik místa musí po stahování zbýt: menší soubor se nespustí a běžící stahování se pod touhle
 * hranicí zastaví (`DownloadSpaceGate`). Výš než záchrana před startem, ať k ní nedojde.
 */
private const val DOWNLOAD_RESERVE_BYTES = 300L * 1024 * 1024

/** Pod tímhle volným místem se před startem TDLib maže z disku ([rescueLowStorage]) … */
private const val RESCUE_BELOW_BYTES = 200L * 1024 * 1024

/** … dokud volné místo nedosáhne tohohle (nebo nezbude co smazat). */
private const val RESCUE_TARGET_BYTES = GIB

/**
 * Rozkoukaná videa s telefonem přes úložiště bota: tentýž `CloudSyncEngine` jako `CloudSync`
 * na telefonu, jen se skupinou pozic (ostatní skupiny televize nemá a nepřepisuje). V kontejneru
 * účtu, protože ho bere i [ContinueWatching] (synchronizace otevřené záložky).
 */
private fun Scope.positionsSync(): CloudSyncEngine {
    val positions = get<TvVideoPositions>()
    return CloudSyncEngine(
        groups = listOf(VideoPositionsSync(positions)),
        store = BotCloudStore(webApps = get(), chats = get()),
        loadBase = { positions.syncBase },
        saveBase = { positions.syncBase = it },
        accountId = get<ChatRepository>().savedMessagesChatId,
        authStage = get<TelegramSession>().authStage,
        foreground = getOrNull<AppForeground>()?.isForeground,
        scope = get(named(APP_SCOPE)),
        logTag = "TvPositionSync",
    )
}
