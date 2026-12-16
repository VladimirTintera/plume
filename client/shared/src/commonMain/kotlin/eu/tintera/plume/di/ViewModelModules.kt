package eu.tintera.plume.di

import eu.tintera.plume.features.profile.ProfileCommunityViewModel
import eu.tintera.plume.features.communities.CommunityViewModel
import eu.tintera.plume.features.settings.FolderSuggestions
import eu.tintera.plume.core.di.APP_SCOPE
import eu.tintera.plume.features.settings.ChangePhoneViewModel
import eu.tintera.plume.features.instantview.InstantViewViewModel
import eu.tintera.plume.features.settings.AutosaveViewModel
import eu.tintera.plume.features.settings.NotificationSoundsViewModel
import eu.tintera.plume.features.settings.NetworkUsageViewModel
import eu.tintera.plume.features.settings.PasskeysViewModel
import eu.tintera.plume.features.settings.DeleteAccountViewModel
import eu.tintera.plume.features.settings.LoginEmailViewModel
import eu.tintera.ai.core.DeviceLoad
import eu.tintera.ai.core.NoDeviceLoad
import eu.tintera.plume.core.drafts.CommentDraftTracking
import eu.tintera.plume.core.drafts.CommentDrafts
import eu.tintera.plume.features.settings.EditProfileViewModel
import eu.tintera.plume.features.settings.OwnProfileMusicViewModel
import eu.tintera.plume.features.profile.ChatProfileViewModel
import eu.tintera.plume.features.profile.BookmarksViewModel
import eu.tintera.plume.features.chats.DraftsViewModel
import eu.tintera.plume.features.forum.ForumTopicsViewModel
import eu.tintera.plume.features.saved.SavedTopicsViewModel
import eu.tintera.plume.features.webapp.WebAppViewModel
import eu.tintera.plume.features.webapp.PreparedShareViewModel
import eu.tintera.plume.features.settings.AccountPrivacyViewModel
import eu.tintera.plume.features.settings.PrivacySettingViewModel
import eu.tintera.plume.features.devices.DevicesViewModel
import eu.tintera.plume.features.settings.StorageViewModel
import eu.tintera.plume.core.telegram.ChatFolder
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.calls.LiveStreamMedia
import eu.tintera.plume.features.direct.DirectTopicsViewModel
import eu.tintera.plume.features.auth.AuthViewModel
import eu.tintera.plume.features.chats.ChatSearchViewModel
import eu.tintera.plume.core.settings.AccountSearchHistory
import eu.tintera.plume.core.telegram.TelegramSession
import eu.tintera.plume.features.chats.ChatsViewModel
import eu.tintera.plume.features.notices.AccountNoticesViewModel
import eu.tintera.plume.features.chats.NowPlayingViewModel
import eu.tintera.plume.features.conversation.ConversationViewModel
import eu.tintera.plume.core.telegram.ThreadConversationRepository
import eu.tintera.plume.features.conversation.StickerPickerViewModel
import eu.tintera.plume.features.conversation.GifPickerViewModel
import eu.tintera.plume.features.conversation.StickerSetViewModel
import eu.tintera.plume.features.conversation.StickerSuggestionsViewModel
import eu.tintera.plume.features.conversation.PollVotersViewModel
import eu.tintera.plume.features.conversation.PollComposerViewModel
import eu.tintera.plume.features.conversation.ChecklistComposerViewModel
import eu.tintera.plume.core.telegram.PollComposerMode
import eu.tintera.plume.core.telegram.ReplyQuote
import eu.tintera.plume.features.settings.AppearanceViewModel
import eu.tintera.plume.features.settings.AutoDownloadViewModel
import eu.tintera.plume.features.settings.ChatSwipeSettingsViewModel
import eu.tintera.plume.features.settings.QuickReactionSettingsViewModel
import eu.tintera.plume.features.settings.SettingsViewModel
import eu.tintera.plume.features.settings.BlockSenderViewModel
import eu.tintera.plume.features.settings.BlockedSendersViewModel
import eu.tintera.plume.features.settings.ChatFolderEditViewModel
import eu.tintera.plume.features.settings.ChatFoldersViewModel
import eu.tintera.plume.features.settings.StickerSetsViewModel
import eu.tintera.plume.features.proxy.ProxySettingsViewModel
import eu.tintera.plume.features.proxy.ProxyStatusViewModel
import eu.tintera.plume.features.settings.SensitiveContentViewModel
import eu.tintera.plume.features.settings.DefaultAutoDeleteViewModel
import eu.tintera.plume.features.settings.TwoStepViewModel
import eu.tintera.plume.features.settings.AppLockViewModel
import eu.tintera.plume.features.settings.NotificationSettingsViewModel
import eu.tintera.plume.features.settings.OnDeviceAiSettingsViewModel
import eu.tintera.plume.features.conversation.ChatCalendarViewModel
import eu.tintera.plume.features.conversation.ChatSummaryViewModel
import eu.tintera.plume.features.aiplayground.AiPlaygroundViewModel
import eu.tintera.plume.features.conversation.ReplySuggestionsViewModel
import eu.tintera.plume.features.conversation.DraftRewriteViewModel
import eu.tintera.plume.features.writingstyle.WritingStyleViewModel
import eu.tintera.plume.features.conversation.EmojiSuggestionsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.named
import org.koin.dsl.module

/** Přihlášení, seznam chatů a jeho hledání, koncepty, záložky, výběry samolepek a GIFů, ankety. Součást [appAccountModule]. */
internal fun chatListViewModels() = module {
    viewModelOf(::AuthViewModel)
    viewModelOf(::NowPlayingViewModel)
    viewModelOf(::AccountNoticesViewModel)
    // Složka je parametr: hlavní seznam i archiv jsou tentýž ViewModel. Bez parametru hlavní.
    viewModel { parameters ->
        ChatsViewModel(
            folder = parameters.getOrNull<ChatFolder>() ?: ChatFolder.Main,
            repository = get(),
            connection = get(),
            settings = get(),
            appUpdates = get(),
            devices = get(),
            accounts = get(),
            savedState = get(),
            folderRepository = get(),
            topicDrafts = get(),
            commentDrafts = get(),
            snoozes = get(),
            chatColorStore = get(),
            labelStore = get(),
            accountNotices = get(),
            session = get(),
            triage = get(),
            bookmarks = get(),
            stories = get(),
            pendingDeletes = get(),
            history = get(),
            shareTargets = get(),
            slot = get(),
            sharedChats = get(),
            communities = get(),
        )
    }
    // Hledání v seznamu chatů (docs/navrh-hledani.md); dřív součást ChatsViewModel.
    // Hledané výrazy jen v zařízení; odhlášením zmizí (`startAccount`).
    single {
        AccountSearchHistory(account = get(), authStage = get<TelegramSession>().authStage, scope = get(named(APP_SCOPE)))
    }
    viewModel {
        ChatSearchViewModel(
            repository = get(),
            naturalSearch = get(),
            bookmarks = get(),
            photoDescriptions = get(),
            queryHistory = get<AccountSearchHistory>(),
        )
    }
    // Sheety jako destinace (`SheetSceneStrategy`) mají vlastní úložiště ViewModelů, ten seznamu nevidí.
    viewModel { DraftsViewModel(repository = get(), topicDrafts = get(), commentDrafts = get(), workScope = get(named(APP_SCOPE))) }
    // Bez parametru záložky všech chatů (menu účtu), s id chatu jen toho (profil).
    viewModel { parameters -> BookmarksViewModel(chatId = parameters.getOrNull<Long>(), store = get(), repository = get()) }
    viewModelOf(::StickerPickerViewModel)
    viewModel { params -> GifPickerViewModel(chatId = params.get(), repository = get()) }
    viewModel { parameters ->
        StickerSetViewModel(
            setId = parameters.get(),
            repository = get(),
            clipboard = get(),
            sharer = get(),
            shareRequests = get(),
        )
    }
    viewModel { parameters ->
        // Indexem: odpověď (`Long?`) by se podle typu zaměnila s chatId.
        PollComposerViewModel(
            chatId = parameters.values[0] as Long,
            mode = parameters.values.getOrNull(1) as? PollComposerMode ?: PollComposerMode.Any,
            replyToMessageId = parameters.values.getOrNull(2) as? Long,
            replyQuote = parameters.values.getOrNull(3) as? ReplyQuote,
            repository = get(),
            session = get(),
            placeRepository = get(),
            replyRequests = get(),
        )
    }
    viewModel { parameters ->
        // Indexem: odpověď (`Long?`) by se podle typu zaměnila s chatId.
        ChecklistComposerViewModel(
            chatId = parameters.values[0] as Long,
            replyToMessageId = parameters.values.getOrNull(1) as? Long,
            replyQuote = parameters.values.getOrNull(2) as? ReplyQuote,
            repository = get(),
            replyRequests = get(),
            editMessageId = parameters.values.getOrNull(3) as? Long,
        )
    }
    // Dvě `Long` za sebou: parametry se čtou INDEXEM, podle typu by se chatId s messageId zaměnily.
    viewModel { parameters ->
        PollVotersViewModel(
            chatId = parameters.values[0] as Long,
            messageId = parameters.values[1] as Long,
            answerIndexes = @Suppress("UNCHECKED_CAST") (parameters.values[2] as List<Int>),
            repository = get(),
        )
    }
}

/** Nastavení a AI v zařízení. Součást [appAccountModule]. */
internal fun settingsViewModels() = module {
    viewModelOf(::SettingsViewModel)
    viewModelOf(::BlockedSendersViewModel)
    single { FolderSuggestions(ai = get(), settings = get()) }
    viewModelOf(::ChatFoldersViewModel)
    viewModel { parameters -> StickerSetsViewModel(kind = parameters.get(), repository = get()) }
    viewModelOf(::ProxySettingsViewModel)
    viewModelOf(::ProxyStatusViewModel)
    // Id složky je Int a nic jiného téhož typu parametry nemají, `get()` ho nezamění.
    viewModel { parameters -> ChatFolderEditViewModel(folderId = parameters.get(), chats = get(), folders = get(), clipboard = get(), sharer = get()) }
    viewModelOf(::BlockSenderViewModel)
    viewModelOf(::SensitiveContentViewModel)
    viewModelOf(::AccountPrivacyViewModel)
    viewModel { parameters ->
        PrivacySettingViewModel(setting = parameters.get(), privacy = get(), chats = get())
    }
    viewModelOf(::DefaultAutoDeleteViewModel)
    viewModelOf(::TwoStepViewModel)
    viewModel { LoginEmailViewModel(passwords = get(), notices = get()) }
    viewModel { ChangePhoneViewModel(accounts = get(), session = get(), notices = get()) }
    viewModel { PasskeysViewModel(accounts = get()) }
    viewModel { NetworkUsageViewModel(storage = get()) }
    viewModel { AutosaveViewModel(autosave = get(), chats = get()) }
    viewModel { parameters -> InstantViewViewModel(url = parameters.get(), repository = get(), urlOpener = get(), linkRequests = get(), slot = get()) }
    viewModel { NotificationSoundsViewModel(sounds = get(), settings = get(), permission = get(), slot = get()) }
    viewModel { DeleteAccountViewModel(accounts = get(), passwords = get()) }
    viewModelOf(::AppLockViewModel)
    // Widget na plochu jen tam, kde ho platforma má (Android).
    viewModel { AppearanceViewModel(settings = get(), homeWidgets = getOrNull()) }
    viewModelOf(::ChatSwipeSettingsViewModel)
    viewModel { QuickReactionSettingsViewModel(settings = get(), quickReaction = get(), appScope = get(named(APP_SCOPE))) }
    viewModelOf(::DevicesViewModel)
    viewModel { parameters -> CommunityViewModel(communityId = parameters.get(), repository = get(), photoCrop = get()) }
    viewModel { parameters -> ProfileCommunityViewModel(chatId = parameters.get(), repository = get()) }
    // Překladač výslovně `getOrNull`: na iOS v DI není.
    viewModel {
        StorageViewModel(
            repository = get(),
            cleaner = get(),
            settings = get(),
            ai = get(),
            knownImagePaths = get(),
            translator = getOrNull(),
        )
    }
    viewModelOf(::AutoDownloadViewModel)
    viewModelOf(::NotificationSettingsViewModel)
    viewModelOf(::EditProfileViewModel)
    viewModelOf(::OwnProfileMusicViewModel)
    // Nastavení modelu (core/ai). Stahování modelu běží v aplikačním rozsahu — trvá minuty.
    viewModel {
        OnDeviceAiSettingsViewModel(
            settings = get(),
            ai = get(),
            appScope = get(named(APP_SCOPE)),
            tracksLoad = get<DeviceLoad>() !== NoDeviceLoad,
            meteredNetwork = get(),
        )
    }
    viewModelOf(::ChatSummaryViewModel)
    viewModelOf(::AiPlaygroundViewModel)
    // Kalendář zpráv v panelu: chat, téma Uložených zpráv, vlákno přímých zpráv a kotva z routy.
    viewModel { parameters ->
        val savedTopicId = parameters.values.getOrNull(1) as Long?
        val directTopicId = parameters.values.getOrNull(2) as Long?
        ChatCalendarViewModel(
            chatId = parameters.get(),
            repository = when {
                savedTopicId != null -> get<ConversationRepository>().inSavedTopic(savedTopicId)
                directTopicId != null -> get<ConversationRepository>().inDirectTopic(directTopicId)
                else -> get()
            },
            jumpRequests = get(),
            loadedHistory = get(),
            savedTopicId = savedTopicId,
            directTopicId = directTopicId,
            anchor = parameters.values.getOrNull(3) as Long?,
        )
    }
    viewModelOf(::ReplySuggestionsViewModel)
    // Překladač v telefonu je jen na Androidu; jinde `null` a sheet překlad v telefonu nenabídne.
    viewModel {
        DraftRewriteViewModel(
            ai = get(),
            settings = get(),
            aiText = get(),
            clipboard = get(),
            translator = getOrNull(),
            languageDetector = get(),
        )
    }
    viewModelOf(::EmojiSuggestionsViewModel)
    // Jméno stylu z odkazu je parametr, ne závislost z grafu.
    viewModel { parameters -> WritingStyleViewModel(name = parameters.get(), aiText = get()) }
    viewModelOf(::StickerSuggestionsViewModel)
}

/** Konverzace. Součást [appAccountModule]. */
internal fun conversationViewModels() = module {
    // chatId přichází z navigační routy, ne z grafu → runtime parametr. Druhý parametr je zpráva,
    // na kterou se po otevření skočí; bývá `null`, a podle typu by se spletl s chatId — proto index.
    // Třetí parametr je vlákno komentářů (kořenová zpráva); s ním dostane konverzace repository
    // zúžené na vlákno.
    viewModel { parameters ->
        val threadRootId = parameters.values.getOrNull(2) as Long?
        val forumTopicId = parameters.values.getOrNull(3) as Int?
        // Pátý: téma Uložených zpráv (podle zdrojového chatu); `null` = všechny uložené zprávy.
        val savedTopicId = parameters.values.getOrNull(4) as Long?
        // Šestý: vlákno přímých zpráv kanálu (správce s jedním odběratelem).
        val directTopicId = parameters.values.getOrNull(5) as Long?
        // Sedmý: zpráva, na které konverzace začne bez zvýraznění (přepnutí účtu ve společné skupině).
        val restoreMessageId = parameters.values.getOrNull(6) as Long?
        ConversationViewModel(
            slot = get(),
            chatId = parameters.get(),
            initialMessageId = parameters.values.getOrNull(1) as Long?,
            restoreMessageId = restoreMessageId,
            threadRootId = threadRootId,
            forumTopicId = forumTopicId,
            savedTopicId = savedTopicId,
            directTopicId = directTopicId,
            repository = when {
                // Koncept vlákna se hlásí evidenci přehledu konceptů — TDLib ho nehlásí (`CommentDrafts`).
                threadRootId != null -> CommentDraftTracking(
                    delegate = ThreadConversationRepository(delegate = get(), rootMessageId = threadRootId),
                    threadId = threadRootId,
                    drafts = get(),
                )
                forumTopicId != null -> get<ConversationRepository>().inForumTopic(forumTopicId)
                savedTopicId != null -> get<ConversationRepository>().inSavedTopic(savedTopicId)
                directTopicId != null -> get<ConversationRepository>().inDirectTopic(directTopicId)
                else -> get()
            },
            chatRepository = get(),
            stickerRepository = get(),
            settings = get(),
            accountSettings = get(),
            appScope = get(named(APP_SCOPE)),
            urlOpener = get(),
            clipboard = get(),
            languageDetector = get(),
            fileRepository = get(),
            voicePlayer = get(),
            musicQueue = get(),
            audioRecorder = get(),
            fileOpener = get(),
            sharer = get(),
            shareRequests = get(),
            shareTargets = get(),
            connection = get(),
            searchRequests = get(),
            placeRepository = get(),
            botStartRequests = get(),
            contactOffers = get(),
            channelLimit = get(),
            replyRequests = get(),
            sponsoredLinks = get(),
            inlineQueryRequests = get(),
            inviteLinks = get(),
            proxies = get(),
            liveLocations = get(),
            quickReaction = get(),
            bookmarks = get(),
            profiles = get(),
            jumpRequests = get(),
            loadedHistory = get(),
            snoozes = get(),
            photoMarkup = get(),
            onDeviceTranslator = getOrNull(),
            reminderTimeModel = get(),
            onDeviceAi = getOrNull(),
            localTranscripts = get(),
            photoDescriptions = get(),
            scamWarnings = get(),
            messageContexts = get(),
            calendarEvents = getOrNull(),
            contactSaver = getOrNull(),
            wifiJoiner = getOrNull(),
            exchangeRates = get(),
            currency = getOrNull(),
            speechToText = getOrNull(),
            instantViewRequests = get(),
            downloads = get(),
            liveUploads = get(),
            stagedAttachments = get(),
            gifs = get(),
            liveStoriesSupported = getOrNull<LiveStreamMedia>() != null,
            sharedChats = get(),
            widgetRepository = get(),
            aiText = get(),
        )
    }

    viewModel { parameters ->
        ForumTopicsViewModel(
            chatId = parameters.get(),
            forums = get(),
            conversations = get(),
            notifications = get(),
            chats = get(),
            inviteLinks = get(),
            clipboard = get(),
        )
    }
}

/** Témata, mini aplikace a profil chatu. Součást [appAccountModule]. */
internal fun topicAndProfileViewModels() = module {
    viewModel { parameters ->
        SavedTopicsViewModel(chatId = parameters.get(), repository = get(), settings = get())
    }

    viewModel { parameters ->
        DirectTopicsViewModel(chatId = parameters.get(), repository = get(), conversations = get())
    }

    // Parametry INDEXEM: chat a bot jsou dvě `Long` a podle typu by se zaměnily.
    viewModel { parameters ->
        WebAppViewModel(
            chatId = parameters.values[0] as Long,
            botUserId = parameters.values[1] as Long,
            url = parameters.values[2] as String,
            launch = parameters.values[3] as Boolean,
            keyboardButtonText = parameters.values.getOrNull(4) as? String,
            main = parameters.values.getOrNull(5) as? Boolean ?: false,
            startParameter = parameters.values.getOrNull(6) as? String ?: "",
            shortName = parameters.values.getOrNull(7) as? String ?: "",
            guardQueryId = parameters.values.getOrNull(8) as? Long ?: 0,
            repository = get(),
            settings = get(),
            chats = get(),
            urlOpener = get(),
            downloader = get(),
            appScope = get(named(APP_SCOPE)),
            storage = get(),
            secureStorage = get(),
        )
    }

    viewModel { parameters ->
        PreparedShareViewModel(message = parameters.get(), conversations = get(), chatRepository = get())
    }

    viewModel { parameters ->
        ChatProfileViewModel(
            slot = get(),
            chatId = parameters.get(),
            profiles = get(),
            chats = get(),
            conversations = get(),
            files = get(),
            fileOpener = get(),
            urlOpener = get(),
            notificationSettings = get(),
            notificationPermission = get(),
            voicePlayer = get(),
            musicQueue = get(),
            bookmarks = get(),
            chatColors = get(),
            contactOffers = get(),
            stories = get(),
        )
    }
}
