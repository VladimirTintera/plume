package eu.tintera.plume.di

import eu.tintera.plume.features.chats.BotInviteViewModel
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.accounts.Accounts
import eu.tintera.plume.core.di.APP_SCOPE
import eu.tintera.plume.features.stories.StoryEditTarget
import eu.tintera.plume.features.profile.EventLogViewModel
import eu.tintera.plume.features.statistics.ChatStatisticsViewModel
import eu.tintera.plume.features.chatinsights.ChatInsightsViewModel
import eu.tintera.plume.features.places.ChatPlacesViewModel
import eu.tintera.plume.features.chatexport.ChatExportViewModel
import eu.tintera.plume.features.digest.ChannelDigestCache
import eu.tintera.plume.features.digest.ChannelDigestViewModel
import eu.tintera.plume.features.statistics.PostStatisticsViewModel
import eu.tintera.plume.features.forward.ShareContactViewModel
import eu.tintera.plume.features.profile.AddMembersViewModel
import eu.tintera.plume.features.forward.BotShareViewModel
import eu.tintera.plume.core.telegram.BotShareSource
import eu.tintera.plume.core.telegram.BotChatRequest
import eu.tintera.plume.core.telegram.BotUsersRequest
import eu.tintera.plume.features.profile.JoinRequestsViewModel
import eu.tintera.plume.features.profile.RemovedMembersViewModel
import eu.tintera.plume.features.profile.InviteLinksViewModel
import eu.tintera.plume.features.profile.ChatActionsViewModel
import eu.tintera.plume.features.profile.ChatAutosaveViewModel
import eu.tintera.plume.core.telegram.ProfileRepository
import eu.tintera.plume.features.profile.BotEditViewModel
import eu.tintera.plume.features.profile.EditChatViewModel
import eu.tintera.plume.features.profile.MemberRightsViewModel
import eu.tintera.plume.core.settings.AccountSettings
import eu.tintera.plume.features.conversation.SwitchInlinePickerViewModel
import eu.tintera.plume.core.navigation.NO_STORY
import eu.tintera.plume.core.share.ShareTargets
import eu.tintera.plume.features.chats.AddBotToGroupViewModel
import eu.tintera.plume.features.chats.NewChatViewModel
import eu.tintera.plume.features.links.ExternalLinkViewModel
import eu.tintera.plume.features.calls.CallsViewModel
import eu.tintera.plume.features.downloads.DownloadsViewModel
import eu.tintera.plume.features.watching.ContinueWatchingViewModel
import eu.tintera.plume.features.gallery.GalleryViewModel
import eu.tintera.plume.features.stories.MyStoriesViewModel
import eu.tintera.plume.features.settings.MyQrCodeViewModel
import eu.tintera.plume.features.chats.NewContactViewModel
import eu.tintera.plume.features.chats.CreateChatViewModel
import eu.tintera.plume.core.telegram.NO_ARTICLE_MEDIA
import eu.tintera.plume.core.telegram.NO_POLL_MEDIA
import eu.tintera.plume.features.media.MediaViewerViewModel
import eu.tintera.plume.features.stories.StoriesViewModel
import eu.tintera.plume.features.videochat.VideoChatSession
import eu.tintera.plume.features.videochat.VideoChatViewModel
import eu.tintera.plume.features.stories.StoryComposerViewModel
import eu.tintera.plume.features.stickers.OwnedStickerSetViewModel
import eu.tintera.plume.features.stickers.StickerComposerViewModel
import eu.tintera.plume.features.share.ShareToChatViewModel
import eu.tintera.plume.core.files.FileOpener
import org.koin.core.module.dsl.viewModel
import eu.tintera.plume.features.forward.ForwardViewModel
import eu.tintera.plume.features.forward.ReplyElsewhereViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.named
import org.koin.dsl.module

/** Akce nad chatem, jeho úprava, pozvánky, žádosti, statistiky, export a práva členů. Součást [appAccountModule]. */
internal fun chatManagementViewModels() = module {
    // Akce nad chatem: ⋮ konverzace i profilu (viz ChatActions).
    viewModel { parameters ->
        ChatActionsViewModel(
            chatId = parameters.get(),
            profiles = get(),
            chats = get(),
            clipboard = get(),
            photoCrop = get(),
            shareTargets = get(),
        )
    }

    viewModel { parameters -> ChatAutosaveViewModel(chatId = parameters.get(), autosave = get()) }

    // Vlastní bot: správa jde přes ProfileRepository (BotManagement).
    viewModel { parameters -> BotEditViewModel(
            botUserId = parameters.get(),
            bots = get<ProfileRepository>(),
            photoCrop = get(),
            storyPhoto = get(),
            storyVideo = get(),
        ) }
    viewModel { parameters ->
        EditChatViewModel(
            chatId = parameters.get(),
            repository = get(),
            photoCrop = get(),
            inviteLinks = get(),
            forums = get(),
            chats = get(),
            stickers = get(),
            quickReaction = get(),
            clipboard = get(),
            sharer = get(),
            notices = get(),
        )
    }

    viewModel { parameters ->
        InviteLinksViewModel(chatId = parameters.get(), repository = get(), clipboard = get(), sharer = get())
    }

    viewModel { parameters ->
        JoinRequestsViewModel(chatId = parameters.get(), repository = get())
    }

    viewModel { parameters ->
        EventLogViewModel(chatId = parameters.get(), repository = get())
    }

    viewModel { parameters ->
        ChatStatisticsViewModel(chatId = parameters.get(), repository = get())
    }

    viewModel { parameters ->
        ChatInsightsViewModel(chatId = parameters.get(), repository = get(), jumpRequests = get())
    }

    viewModel { parameters ->
        ChatPlacesViewModel(chatId = parameters.get(), repository = get(), jumpRequests = get())
    }

    // Výslovně: konstruktor má výchozí parametry (souborový systém, hodiny), viz Gotchas v CLAUDE.md.
    viewModel { parameters ->
        ChatExportViewModel(chatId = parameters.get(), repository = get(), files = get(), accounts = get())
    }

    single { ChannelDigestCache() }
    // Výslovně, ne `viewModelOf`: ten chce z Koinu i parametr s výchozí hodnotou (`now`) a spadne
    // až za běhu na „No definition found for type Function0".
    viewModel { ChannelDigestViewModel(chats = get(), conversations = get(), notifications = get(), ai = get(), settings = get(), cache = get()) }

    viewModel { parameters ->
        PostStatisticsViewModel(
            chatId = parameters.values[0] as Long,
            messageId = parameters.values[1] as Long,
            repository = get(),
        )
    }

    viewModel { parameters ->
        RemovedMembersViewModel(
            chatId = parameters.values[0] as Long,
            banned = parameters.values[1] as Boolean,
            repository = get(),
        )
    }

    /*
     * Tři parametry z routy, a dva z nich jsou `Long` — proto se čtou INDEXEM. `get()` bere
     * parametr podle typu, takže by chatId a userId zaměnilo (tatáž past jako u `messageId`
     * konverzace).
     */
    viewModel { parameters ->
        MemberRightsViewModel(
            chatId = parameters.values[0] as Long,
            userId = parameters.values[1] as Long,
            admin = parameters.values[2] as Boolean,
            repository = get(),
        )
    }
}

/** Sdílení a přeposlání, výběry pro boty, prohlížeč médií a příběhy. Součást [appAccountModule]. */
internal fun sharingAndMediaViewModels() = module {
    // Potvrzení sdílení do jednoho chatu (Direct Share): chatId je z routy, tedy runtime parametr.
    viewModel { parameters ->
        ShareToChatViewModel(
            slot = get(),
            chatId = parameters.get(),
            requests = get(),
            repository = get(),
            shareTargets = get(),
            appScope = get(named(APP_SCOPE)),
            photoMarkup = get(),
        )
    }

    // Zprávy k přeposlání jdou z routy, takže runtime parametry — stejně jako chatId konverzace.
    viewModel { parameters ->
        ForwardViewModel(
            fromChatId = parameters.get(),
            messageIds = parameters.get(),
            storyId = parameters.get<Int>().takeIf { it != NO_STORY },
            repository = get(),
            chatRepository = get(),
            reportUsed = get<ShareTargets>()::reportUsed,
        )
    }

    viewModel { parameters -> AddMembersViewModel(chatId = parameters.get(), profiles = get(), chats = get()) }

    viewModel { parameters ->
        ShareContactViewModel(userId = parameters.get(), repository = get(), chatRepository = get(), shareTargets = get())
    }

    viewModel { parameters -> ReplyElsewhereViewModel(fromChatId = parameters.get(), chatRepository = get()) }

    // Parametry INDEXEM: požadavky bývají `null`.
    viewModel { parameters ->
        BotShareViewModel(
            source = parameters.values[0] as BotShareSource,
            users = parameters.values[1] as? BotUsersRequest,
            chat = parameters.values[2] as? BotChatRequest,
            repository = get(),
            chatRepository = get(),
        )
    }

    // Parametry z routy. `get()` bez indexu je bere podle pořadí, ve kterém přišly; třetí
    // (příloha ankety) se čte indexem, protože u starších volání chybí.
    viewModel { parameters ->
        MediaViewerViewModel(
            chatId = parameters.get(),
            messageId = parameters.get(),
            pollMedia = parameters.values.getOrNull(2) as? Int ?: NO_POLL_MEDIA,
            profilePhotos = parameters.values.getOrNull(3) as? Boolean ?: false,
            articleMedia = parameters.values.getOrNull(4) as? Int ?: NO_ARTICLE_MEDIA,
            storyId = parameters.values.getOrNull(5) as? Int ?: NO_STORY,
            sponsored = parameters.values.getOrNull(6) as? Boolean ?: false,
            repository = get(),
            profileRepository = get(),
            files = get(),
            saver = get(),
            sharer = get(),
            timers = get(),
            appScope = get(named(APP_SCOPE)),
            textRecognizer = getOrNull(),
            stickerMaker = getOrNull(),
            clipboard = get(),
            onDeviceAi = getOrNull(),
            settings = get(),
            photoDescriptions = get(),
            stickers = get(),
        )
    }

    viewModel { parameters ->
        StoryComposerViewModel(
            path = parameters.get(),
            isVideo = parameters.get(),
            repository = get(),
            storyPhoto = get(),
            storyVideo = get(),
            edit = parameters.values.getOrNull(2) as? StoryEditTarget,
        )
    }
    viewModel { parameters ->
        StoriesViewModel(
            startChatId = parameters.get(),
            storyIds = (parameters.values.getOrNull(1) as? List<*>)?.filterIsInstance<Int>().orEmpty(),
            startStoryId = parameters.values.getOrNull(2) as? Int ?: 0,
            repository = get(),
            appScope = get(named(APP_SCOPE)),
            quickReaction = get(),
            liveRepository = get(),
            liveMedia = getOrNull(),
            storyVideo = get(),
        )
    }
}

/** Nový chat, hovory, stahování, galerie, vlastní samolepky, videochat a založení chatu. Součást [appAccountModule]. */
internal fun accountExtrasViewModels() = module {
    viewModelOf(::NewChatViewModel)
    viewModelOf(::NewContactViewModel)
    viewModelOf(::MyQrCodeViewModel)
    viewModelOf(::ExternalLinkViewModel)
    viewModelOf(::CallsViewModel)
    viewModel {
        DownloadsViewModel(
            downloads = get(),
            files = get(),
            removals = get(),
            openInSystem = get<FileOpener>()::open,
        )
    }
    viewModelOf(::MyStoriesViewModel)
    viewModelOf(::ContinueWatchingViewModel)
    viewModel { GalleryViewModel(repository = get(), lockedChats = get<AccountSettings>().lockedChats) }
    viewModel { parameters ->
        StickerComposerViewModel(
            sourcePath = parameters.get(),
            width = parameters.values[1] as Int,
            height = parameters.values[2] as Int,
            stickers = get(),
            maker = get(),
            markupRenderer = getOrNull(),
            targetSetId = parameters.values.getOrNull(3) as? Long,
        )
    }
    viewModel { parameters ->
        OwnedStickerSetViewModel(setId = parameters.get(), stickers = get(), files = get(), maker = getOrNull())
    }
    // Videochat žije s aplikací, ne s obrazovkou: posluchač v něm zůstává i mimo ni.
    // Videochat má každý účet vlastní, přenos je jeden: připojení opustí videochat v ostatních.
    single {
        val slot = get<AccountSlot>()
        val koin = getKoin()
        VideoChatSession(
            repository = get(),
            media = getOrNull(),
            appScope = get(named(APP_SCOPE)),
            leaveElsewhere = {
                koin.get<Accounts>().all.value.filter { it.slot != slot }.forEach { it.get<VideoChatSession>().leave() }
            },
        )
    }
    viewModel { parameters ->
        VideoChatViewModel(
            chatId = parameters.get(),
            groupCallId = parameters.values[1] as Int,
            session = get(),
        )
    }

    // Druh a členové jdou z routy; indexem, `get()` by bral podle typu.
    viewModel { parameters ->
        @Suppress("UNCHECKED_CAST")
        CreateChatViewModel(
            channel = parameters.values[0] as Boolean,
            memberChatIds = parameters.values[1] as List<Long>,
            creation = get(),
            profiles = get(),
            photoCrop = get(),
            conversations = get(),
            channelLimit = get(),
            chats = get(),
        )
    }

    viewModel { parameters -> BotInviteViewModel(botUserId = parameters.get(), chats = get()) }

    // Odkaz, bot a jestli chce správce jdou z routy; indexem, `get()` by bral podle typu.
    viewModel { parameters ->
        AddBotToGroupViewModel(
            url = parameters.values[0] as String,
            botChatId = parameters.values[1] as Long,
            asAdmin = parameters.values[2] as Boolean,
            chatRepository = get(),
            conversationRepository = get(),
        )
    }

    viewModel { parameters ->
        SwitchInlinePickerViewModel(target = parameters.get(), chatRepository = get())
    }
}
