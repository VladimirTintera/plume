package eu.tintera.plume.di

import org.koin.core.scope.Scope
import eu.tintera.plume.core.connectivity.AppForeground
import eu.tintera.plume.core.accounts.LockedChats
import eu.tintera.plume.core.lock.LockedChatsSession
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.combine
import eu.tintera.plume.core.accounts.AccountVisibility
import eu.tintera.plume.core.accounts.notificationName
import eu.tintera.plume.core.accounts.AccountSwitchNotices
import eu.tintera.plume.core.accounts.SharedChats
import eu.tintera.plume.core.accounts.Accounts
import eu.tintera.ai.core.Connectivity
import eu.tintera.plume.core.ai.NetworkConnectivity
import eu.tintera.plume.features.chats.PendingChatDeletes
import eu.tintera.plume.core.di.APP_SCOPE
import eu.tintera.plume.core.di.coreModule
import eu.tintera.plume.core.webapp.MiniAppStorage
import eu.tintera.plume.core.webapp.DataStoreMiniAppStorage
import eu.tintera.plume.core.webapp.MiniAppSecureStorage
import eu.tintera.plume.core.webapp.SecretMiniAppSecureStorage
import eu.tintera.plume.core.secrets.MiniAppSecretStore
import eu.tintera.plume.features.chats.NaturalSearchModel
import eu.tintera.plume.features.conversation.LocalTranscripts
import eu.tintera.plume.features.conversation.OnDeviceTranscription
import eu.tintera.plume.features.media.PhotoDescriptions
import eu.tintera.plume.core.ai.BackgroundPhotoDescription
import eu.tintera.plume.features.media.BackgroundPhotoDescriber
import eu.tintera.plume.features.conversation.ScamWarnings
import eu.tintera.plume.features.chats.ChatTriage
import eu.tintera.plume.features.conversation.MessageContexts
import eu.tintera.plume.core.currency.ExchangeRates
import eu.tintera.plume.core.currency.TextDownloader
import eu.tintera.plume.features.conversation.ReminderTimeModel
import eu.tintera.plume.features.conversation.ConversationJumpRequests
import eu.tintera.plume.features.conversation.LoadedHistory
import eu.tintera.plume.features.profile.ProfileTabRequests
import eu.tintera.plume.features.conversation.ChatSwitcher
import eu.tintera.plume.core.bookmarks.MessageBookmarks
import eu.tintera.plume.core.drafts.CommentDrafts
import eu.tintera.plume.core.snooze.ChatSnoozes
import eu.tintera.plume.core.video.VideoPositions
import eu.tintera.plume.video.ContinueWatching
import eu.tintera.plume.core.settings.sync.BotCloudStore
import eu.tintera.plume.core.settings.sync.CloudSync
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.chatcolor.ChatColors
import eu.tintera.plume.core.chatlabels.ChatLabels
import eu.tintera.plume.core.ui.ProfilePhotoCrop
import eu.tintera.plume.core.storage.StorageCleaner
import eu.tintera.plume.core.settings.AccountSettings
import eu.tintera.plume.core.settings.AutoDownloadSync
import eu.tintera.plume.features.conversation.ConversationReplyRequests
import eu.tintera.plume.features.conversation.SponsoredLinkRequests
import eu.tintera.plume.features.conversation.InlineQueryRequests
import eu.tintera.plume.features.conversation.ConversationSearchRequests
import eu.tintera.plume.core.navigation.ChatOpenRequests
import eu.tintera.plume.core.navigation.InstantViewRequests
import eu.tintera.plume.core.navigation.LinkOpenRequests
import eu.tintera.plume.core.navigation.BotStartRequests
import eu.tintera.plume.core.navigation.ChannelLimitRequests
import eu.tintera.plume.core.navigation.ContactOffers
import eu.tintera.plume.features.channellimit.ChannelLimitViewModel
import eu.tintera.plume.features.channellimit.PublicLinkLimitViewModel
import eu.tintera.plume.core.share.ShareRequests
import eu.tintera.plume.features.conversation.StagedAttachmentsStore
import eu.tintera.plume.core.share.ShareTargets
import eu.tintera.plume.core.lock.AppLock
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.settings.DataStoreAppSettings
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.calls.callsAccountModule
import eu.tintera.plume.core.calls.callsModule
import eu.tintera.plume.core.notifications.NotificationActions
import eu.tintera.plume.core.telegram.TelegramSession
import eu.tintera.plume.features.downloads.PendingDownloadRemovals
import eu.tintera.plume.features.videochat.VideoChats
import eu.tintera.plume.core.files.ActiveTransfers
import eu.tintera.plume.core.connectivity.AutoDownloadPolicy
import eu.tintera.plume.core.files.AutosaveWorker
import eu.tintera.plume.core.files.MediaSaver
import eu.tintera.plume.core.files.autosavesToGallery
import eu.tintera.plume.core.ui.KeyboardShortcuts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.Module
import eu.tintera.plume.core.audio.VoicePlayer
import eu.tintera.plume.core.audio.MusicQueue
import eu.tintera.plume.core.audio.MusicRepositories
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.named
import org.koin.dsl.module

/** Platformní část grafu — na Androidu potřebuje Context, na iOS ne. */
expect fun Module.platformModule()

/** Platformní část [appAccountModule]: co pracuje s repository účtu. */
expect fun Module.platformAccountModule()


/** DataStore úložiště mini aplikací (`DeviceStorage`), vedle nastavení aplikace. */
internal const val MINI_APP_STORAGE = "miniAppStorage"

/**
 * Co je v procesu jednou, ať je účtů kolik chce. Všechno ostatní je v [appAccountModule].
 *
 * **Nic odsud nesmí při vzniku sáhnout na definici účtu** (repository, `TelegramSession`): tady
 * žádné nejsou a ozvalo by se to až za běhu. Účty jsou v `Accounts`, a i na ten se smí až za běhu
 * (viz `coreModule`).
 */
fun appModule() = module {
    // Vrstva kolem TDLib (klient, přihlášení, repository, APP_SCOPE) — client/core, `coreModule()`.
    includes(coreModule(accountModules = { slot -> listOf(callsAccountModule(slot), appAccountModule()) }))
    // Hovory (:client:calls) — jen telefon, desktop a iOS.
    includes(callsModule())
    platformModule()

    single { KeyboardShortcuts() }
    // Online jen účty, které seznam chatů ukazuje: v režimu Všechny účty všechny, jinak výchozí
    // (`ConnectionController`). `Accounts` až za běhu, v toku (viz výš).
    single<AccountVisibility> {
        val koin = getKoin()
        val allAccounts = get<AppSettings>().chatListAllAccounts
        AccountVisibility { slot ->
            combine(allAccounts, flow { emitAll(koin.get<Accounts>().default) }) { all, default -> all || default.slot == slot }
                .distinctUntilChanged()
        }
    }
    // Zamčené chaty pro `core` (seznamy, hledání, počty, notifikace). Až po načtení nastavení:
    // výchozí prázdná sada by je po startu na chvíli ukázala.
    single<LockedChats> {
        val settings = get<AppSettings>()
        LockedChats { slot -> settings.forAccount(slot).lockedChats.filterNotNull() }
    }
    // Odemčení zamčených chatů: do odchodu do pozadí nebo zamčení aplikace (`LockedChatsSession`).
    single { LockedChatsSession(foreground = get<AppForeground>().isForeground, lock = get<AppLock>().state, scope = get(named(APP_SCOPE))) }
    single(createdAtStart = true) { AutoDownloadPolicy(levels = get<AppSettings>().autoDownload, network = get(), scope = get(named(APP_SCOPE))) }

    // Zámek aplikace musí znát stav dřív, než se složí první obrazovka, a sledovat popředí
    // i bez UI — proto eager, start má `startKoin`. Klíč k databázi s ním nesouvisí, push jde
    // dál bez ověření.
    single(createdAtStart = true) { AppLock(store = get(), scope = get(named(APP_SCOPE))) }

    // Eagerně: nastavení se načte při startu, aby ho první obrazovka měla hned (viz AppSettings).
    single<AppSettings>(createdAtStart = true) {
        DataStoreAppSettings(dataStore = get(), scope = get(named(APP_SCOPE)))
    }
    single<MiniAppStorage> {
        DataStoreMiniAppStorage(get(named(MINI_APP_STORAGE)))
    }
    // Trezor dodává platforma (`MiniAppSecretStore` v platformním modulu).
    single<MiniAppSecureStorage> { SecretMiniAppSecureStorage(store = get<MiniAppSecretStore>()) }

    // Jeden přehrávač hlasovek na aplikaci: hraje nejvýš jedna. Na hlavním vlákně, protože
    // systémové přehrávače se ovládají z něj.
    single {
        VoicePlayer(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
            // Nový engine na každou hlasovku; platformní konstruktor dodá Koin (Android chce Context).
            newEngine = { get() },
            settings = get(),
            earSensor = get(),
            positions = get(),
        )
    }
    // Hudba: fronta skladeb a systémové ovládání, jedna přes všechny účty jako přehrávač. Na
    // týchž vláknech jako přehrávač — spoléhá na to, že konec skladby a spuštění další uvidí ve
    // stejném pořadí, v jakém se staly. Sousedy a soubory bere z účtu skladby.
    single {
        // `Accounts` až při spuštění skladby, ne při vzniku fronty (viz výš).
        val koin = getKoin()
        MusicQueue(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
            player = get(),
            repositories = { slot -> koin.get<Accounts>().find(slot)?.let { MusicRepositories(it.get(), it.get()) } },
        )
    }
    single { VideoPositions(settings = get()) }
    // Běžící videochat přes všechny účty: pruh nad aplikací a služba v popředí podle něj.
    single {
        val koin = getKoin()
        VideoChats(accounts = { koin.get() }, scope = CoroutineScope(SupervisorJob() + Dispatchers.Main))
    }
    // Nahrávání přes všechny účty: podle něj drží proces naživu služba v popředí / úloha na pozadí.
    single {
        val koin = getKoin()
        ActiveTransfers(accounts = { koin.get() }, scope = CoroutineScope(SupervisorJob() + Dispatchers.Default))
    }
    single { ExchangeRates(TextDownloader()) }
    // Model v zařízení (ai-engine :ai-core): stahování modelu bere stav sítě od Plume.
    single<Connectivity> { NetworkConnectivity(get()) }

    // Mosty mezi platformním vstupem (ťuknutí na notifikaci, sdílení, odkaz) a navigací.
    single { ChatOpenRequests() }
    single { AccountSwitchNotices() }
    // Spojené společné skupiny režimu Všechny účty: přenáší přečtení a notifikace mezi účty.
    single {
        val koin = getKoin()
        // Účty líně, jako u nahrávání: kontejnery účtů si tohle berou už při svém zakládání.
        SharedChats(accountsProvider = { koin.get() }, settings = get(), scope = get(named(APP_SCOPE)))
    }
    single { LinkOpenRequests() }
    // Na Androidu s úložištěm (`ShareStore`): sdílení na čipu přežije zabití procesu.
    single { ShareRequests(store = getOrNull(), scope = get(named(APP_SCOPE))) }
}

/**
 * Co patří jednomu účtu: stav nad jeho repository a ViewModely, které se z něj skládají. Žije
 * v kontejneru účtu (`coreModule`); co tu není, Koin hledá v [appModule].
 *
 * ViewModely jsou tady, ne v globální části, protože si repository berou přes `get()`: obrazovka
 * si je vyžádá z kontejneru svého účtu (`AccountScope`), a tím dostane repository toho účtu.
 */
fun appAccountModule() = module {
    platformAccountModule()

    // Volby účtu (adresář, souhlasy s mini aplikacemi, klávesnice botů) — viz `AccountSettings`.
    single<AccountSettings> { get<AppSettings>().forAccount(get()) }

    // Ořez nové profilovky drží stav pro jednu obrazovku, proto factory.
    factory { ProfilePhotoCrop(squarePhoto = get(), profileVideo = get()) }


    if (autosavesToGallery) {
        single(createdAtStart = true) {
            val saver = get<MediaSaver>()
            val policy = get<AutoDownloadPolicy>()
            AutosaveWorker(
                autosave = get(),
                files = get(),
                save = { path, fileName, isVideo -> saver.save(path, fileName, isVideo) != null },
                limits = { policy.limits.value },
                scope = get(named(APP_SCOPE)),
            ).also { it.start() }
        }
    }


    // Odpověď z notifikace. Nad ConversationRepository, ne v něm: jde o pořadí kroků (odeslat,
    // dočkat se potvrzení, pak teprve přečíst), ne o další volání TDLib.
    single {
        NotificationActions(
            session = get(),
            conversations = get(),
            chats = get(),
            notifications = get(),
            onReadUpTo = { chatId, upTo -> get<SharedChats>().readUpTo(get(), chatId, upTo) },
        )
    }






    single { InstantViewRequests() }
    single { BotStartRequests() }
    single { ContactOffers() }
    single { ChannelLimitRequests() }
    viewModelOf(::ChannelLimitViewModel)
    viewModelOf(::PublicLinkLimitViewModel)
    single { ConversationSearchRequests() }
    single { ConversationJumpRequests() }
    single { LoadedHistory() }
    single { ProfileTabRequests() }
    single { LocalTranscripts(settings = get(), chats = get()) }
    // Přepis v telefonu i pro hodinky (WatchTranscriptionService); AI a systémový přepis jen na Androidu.
    single { OnDeviceTranscription(settings = get(), files = get(), local = get(), onDeviceAi = getOrNull(), speechToText = getOrNull()) }
    single { PhotoDescriptions(settings = get(), chats = get(), locked = get<AccountSettings>().lockedChats) }
    single<BackgroundPhotoDescription> { BackgroundPhotoDescriber(settings = get(), chats = get(), files = get(), ai = get(), descriptions = get(), load = get()) }
    factory { ReminderTimeModel(ai = get(), settings = get()) }
    factory { NaturalSearchModel(ai = get(), settings = get()) }
    single { ScamWarnings(ai = get(), settings = get(), appScope = get(named(APP_SCOPE)), load = get()) }
    single { ChatTriage(ai = get(), settings = get(), conversations = get(), appScope = get(named(APP_SCOPE)), load = get()) }
    single { MessageContexts(ai = get(), settings = get(), appScope = get(named(APP_SCOPE)), load = get()) }
    single { ChatSwitcher(chats = get()) }
    single { MessageBookmarks(settings = get(), chats = get(), locked = get<AccountSettings>().lockedChats) }
    single { continueWatching() }
    single { CommentDrafts(settings = get(), chats = get(), threads = get()) }
    // Smazání chatu s „Vrátit" doběhne i po zavření archivu, proto ve scope aplikace.
    single { PendingChatDeletes(repository = get(), scope = get(named(APP_SCOPE))) }
    // Odebrání ze Stahování s „Vrátit" doběhne i po odchodu z obrazovky.
    single { PendingDownloadRemovals(scope = get(named(APP_SCOPE))) }
    single { ChatSnoozes(settings = get(), chats = get(), reminders = getOrNull(), slot = get()) }
    single { ChatColors(settings = get(), chats = get()) }
    single { ChatLabels(settings = get(), chats = get()) }
    single { ConversationReplyRequests() }
    single { SponsoredLinkRequests() }
    single { InlineQueryRequests() }
    // Nastavení, rozkoukaná videa a záložky mezi zařízeními přes úložiště @PlumeSyncBot.
    single { cloudSync() }
    single {
        AutoDownloadSync(
            settings = get(),
            account = get(),
            presets = get(),
            authStage = get<TelegramSession>().authStage,
            scope = get(named(APP_SCOPE)),
        )
    }
    single {
        StorageCleaner(
            repository = get(),
            settings = get(),
            account = get(),
            session = get(),
            foreground = get(),
            scope = get(named(APP_SCOPE)),
        )
    }
    // Přílohy nad polem mezi odchodem z chatu a návratem; jedno úložiště na proces.
    single { StagedAttachmentsStore() }
    // Eager: po přihlášení zaregistruje Uložené zprávy jako cíl sdílení (viz init).
    single(createdAtStart = true) {
        ShareTargets(
            slot = get(),
            repository = get(),
            chats = get(),
            files = get(),
            publisher = get(),
            scope = get(named(APP_SCOPE)),
            accountName = { get<Accounts>().notificationName(get()) },
            locked = get<AccountSettings>().lockedChats,
        )
    }

    includes(
        chatListViewModels(),
        settingsViewModels(),
        conversationViewModels(),
        topicAndProfileViewModels(),
        chatManagementViewModels(),
        sharingAndMediaViewModels(),
        accountExtrasViewModels(),
    )
}

/**
 * Rozkoukaná videa účtu. Otevřený seznam se synchronizuje s ostatními zařízeními častěji
 * (video rozkoukané na televizi); `CloudSync` se bere líně, až při odběru seznamu.
 */
private fun Scope.continueWatching(): ContinueWatching {
    val scope = this
    return ContinueWatching(
        store = get<VideoPositions>(),
        chats = get(),
        conversations = get(),
        locked = get<AccountSettings>().lockedChats,
        refresh = { scope.get<CloudSync>().syncNow() },
    )
}

/**
 * Synchronizace přes úložiště bota pro účet kontejneru (`CloudSync` nad `CloudSyncEngine`, jako
 * televize). I po návratu do popředí: druhé zařízení mezitím pokračovalo.
 */
private fun Scope.cloudSync() = CloudSync(
    settings = get(),
    account = get(),
    store = BotCloudStore(webApps = get(), chats = get()),
    accountId = get<ChatRepository>().savedMessagesChatId,
    authStage = get<TelegramSession>().authStage,
    scope = get(named(APP_SCOPE)),
    positions = get<VideoPositions>(),
    foreground = get<AppForeground>().isForeground,
)
