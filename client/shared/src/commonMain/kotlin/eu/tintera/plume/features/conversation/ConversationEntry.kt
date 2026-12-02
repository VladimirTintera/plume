package eu.tintera.plume.features.conversation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.accounts.SharedChats
import eu.tintera.plume.core.navigation.AddBotToGroupRoute
import eu.tintera.plume.core.navigation.AddMembersRoute
import eu.tintera.plume.core.navigation.ChatCalendarRoute
import eu.tintera.plume.core.navigation.ChatExportRoute
import eu.tintera.plume.core.navigation.ChatInsightsRoute
import eu.tintera.plume.core.navigation.ChatPlacesRoute
import eu.tintera.plume.core.navigation.ChatProfileRoute
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.ConversationRoute
import eu.tintera.plume.core.navigation.DirectTopicsRoute
import eu.tintera.plume.core.navigation.EditChatRoute
import eu.tintera.plume.core.navigation.EntryKind
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.ForwardRoute
import eu.tintera.plume.core.navigation.JoinRequestsRoute
import eu.tintera.plume.core.navigation.MediaRoute
import eu.tintera.plume.core.navigation.PostStatisticsRoute
import eu.tintera.plume.core.navigation.ReplyElsewhereRoute
import eu.tintera.plume.core.navigation.ShareContactRoute
import eu.tintera.plume.core.navigation.ShellEntry
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.telegram.opensAsTopics
import eu.tintera.plume.core.ui.LocalPanesSideBySide
import eu.tintera.plume.features.forum.TopicSidebarFrame
import eu.tintera.plume.ui.components.LocalSavedMessagesChatId
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Konverzace: detail vedle seznamu (vlákno komentářů v bočním sloupci jako třetí panel, viz
 * `shellEntryMetadata`), v hlavní větvi i v archivu. Kam vedou akce z ní, je
 * v [conversationNavigation].
 */
@ShellEntry(pane = EntryPane.Detail, ownSurface = true, headerOutside = true, kind = EntryKind.ChatScreen)
@Composable
internal fun ChatsEntryScope.ConversationEntry(route: ConversationRoute) {
    val sharedChats = koinInject<SharedChats>()
    ColoredChatContainer(route.chatId, fromList = remember(route) { liesOnChatList(route) }, onBack = { back(route) }) {
        val settings = koinInject<AppSettings>()
        val sideBySide = LocalPanesSideBySide.current
        val switchChat = rememberSwitchChat(route.slot)
        // Skupina s panelem témat po straně: téma se vybírá v panelu, ne v zásobníku.
        TopicSidebarFrame(
            chatId = route.chatId,
            initialTopicId = route.topicId,
            enabled = route.threadId == null && route.savedTopicId == null && route.directTopicId == null && !route.beside,
        ) { topicId, topicViewModels ->
            // Skok na zprávu a obnovená poloha patří tématu, se kterým se položka otevřela.
            val jumpTo = route.messageId.takeIf { topicId == route.topicId }
            val restoreTo = route.restoreMessageId.takeIf { topicId == route.topicId }
            ConversationScreen(
                // Klíč MUSÍ obsahovat chatId. ViewModel se cachuje podle klíče, takže
                // konstantní klíč znamená, že druhá otevřená konverzace dostane ViewModel
                // té první — i se zprávami. Koin navíc u cachované instance ignoruje
                // nové `parameters`, takže se to neprojeví ani chybou, jen špatným obsahem.
                viewModel = koinViewModel(
                    viewModelStoreOwner = topicViewModels,
                    key = "conversation-${route.chatId}-${jumpTo}-${route.threadId}-${topicId}-${route.savedTopicId}-${route.directTopicId}-${restoreTo}",
                    parameters = {
                        parametersOf(route.chatId, jumpTo, route.threadId, topicId, route.savedTopicId, route.directTopicId, restoreTo)
                    },
                ),
                navigation = conversationNavigation(route, topicId, sideBySide, settings, sharedChats, switchChat),
            )
        }
    }
}

/** Kam vedou akce z konverzace [route] (v tématu [topicId]): všechno jde přes [ChatsEntryScope]. */
private fun ChatsEntryScope.conversationNavigation(
    route: ConversationRoute,
    topicId: Int?,
    sideBySide: Boolean,
    settings: AppSettings,
    sharedChats: SharedChats,
    switchChat: (ChatSummary) -> Unit,
): ConversationNavigation {
    val slot = route.slot
    // Statistika, místa a export jen nad celým chatem, ne nad vláknem nebo tématem.
    val wholeChat = route.threadId == null && topicId == null && route.savedTopicId == null && route.directTopicId == null
    return ConversationNavigation(
        // Odebírá SVOU položku, ne poslední — viz `pop`. Vedle seznamu zavře celou větev nad ním.
        onBack = { closeConversation(route, sideBySide) },
        onChatGone = { chatGone(slot, route.chatId) },
        onOpenMedia = { messageId -> push(MediaRoute(slot, route.chatId, messageId)) },
        onOpenMediaAt = { messageId, seconds -> push(MediaRoute(slot, route.chatId, messageId, startSeconds = seconds)) },
        onOpenPollMedia = { messageId, index -> push(MediaRoute(slot, route.chatId, messageId, pollMedia = index)) },
        onOpenArticleMedia = { messageId, index -> push(MediaRoute(slot, route.chatId, messageId, articleMedia = index)) },
        onOpenSponsoredMedia = { messageId -> push(MediaRoute(slot, route.chatId, messageId, sponsored = true)) },
        onOpenStory = { story -> push(MediaRoute(slot, story.posterChatId, messageId = 0, storyId = story.storyId)) },
        onOpenVideoChat = { groupCallId -> openVideoChat(slot, route.chatId, groupCallId) },
        onForward = { messageIds -> push(ForwardRoute(slot, route.chatId, messageIds)) },
        onReplyElsewhere = { messageId -> push(ReplyElsewhereRoute(slot, route.chatId, messageId)) },
        // Zmínka i odkaz otevře chat NAD touhle konverzací (ne místo ní), takže zpět vede sem;
        // komentáře, téma a seznam témat rozliší `openTarget` v shellu.
        onOpenChat = { target -> openChat(route, target) },
        onSearch = { query -> openSearch(slot, query, archive = route.archive) },
        onOpenProfile = { toggleProfile(route) },
        // Kalendář zpráv jako třetí panel (na telefonu přes celou obrazovku) — tam, kde jde
        // skok na datum (ne vlákno komentářů, ne téma skupiny).
        onOpenCalendar = if (route.threadId == null && topicId == null) {
            { anchor ->
                toggleCalendar(
                    route,
                    ChatCalendarRoute(
                        slot,
                        route.chatId,
                        savedTopicId = route.savedTopicId,
                        directTopicId = route.directTopicId,
                        anchor = anchor,
                        archive = route.archive,
                    ),
                )
            }
        } else {
            null
        },
        onOpenUserProfile = { chatId -> push(ChatProfileRoute(slot, chatId, archive = route.archive)) },
        onOpenPostStatistics = { messageId -> open(PostStatisticsRoute(slot, route.chatId, messageId, archive = route.archive)) },
        onOpenInsights = if (wholeChat) ({ open(ChatInsightsRoute(slot, route.chatId, archive = route.archive)) }) else null,
        onOpenPlaces = if (wholeChat) ({ open(ChatPlacesRoute(slot, route.chatId, archive = route.archive)) }) else null,
        onOpenExport = if (wholeChat) ({ open(ChatExportRoute(slot, route.chatId, archive = route.archive)) }) else null,
        onCreatePoll = { request -> push(pollComposerRoute(slot, route.chatId, request)) },
        onCreateChecklist = { request -> push(checklistComposerRoute(slot, route.chatId, request)) },
        // Chat otevřený z archivu, který se vrátil mezi chaty, se přestěhuje do hlavního seznamu.
        onUnarchived = { if (route.archive) moveToMain(route) },
        onOpenWebApp = { request -> push(webAppRoute(slot, route.chatId, request, archive = route.archive)) },
        onOpenBotShare = { request -> push(botShareRoute(slot, route.chatId, request)) },
        onAddBotToGroup = { link -> push(AddBotToGroupRoute(slot, link.url, link.botChatId, link.asAdmin)) },
        onOpenScreen = { screen -> openScreen(slot, screen, archive = route.archive) },
        onOpenCommunity = { communityId -> openCommunity(slot, communityId) },
        onSwitchInline = { pick -> push(pick.toRoute(slot)) },
        onAddMembers = { open(AddMembersRoute(slot, route.chatId)) },
        onShareContact = { userId -> open(ShareContactRoute(slot, userId)) },
        onEditChat = { open(EditChatRoute(slot, route.chatId, archive = route.archive)) },
        onOpenJoinRequests = { open(JoinRequestsRoute(slot, route.chatId, archive = route.archive)) },
        // Uložené zprávy po chatech: volba se pamatuje a seznam témat nahradí konverzaci.
        onViewAsChats = {
            settings.setSavedMessagesAsChats(true)
            openSavedTopics(slot, route.chatId)
        },
        // Skupina s tématy otevřená jako zprávy: volbu uloží ViewModel, seznam témat nahradí konverzaci.
        onViewAsTopics = { openForum(slot, route.chatId, archive = route.archive) },
        // Spravované přímé zprávy kanálu: konverzaci nahradí seznam vláken na TÉMŽE místě.
        onViewAsDirectTopics = { replace(route, DirectTopicsRoute(slot, route.chatId, archive = route.archive)) },
        onSwitchChat = switchChat,
        // Spojený chat jiným účtem: táž konverzace na TÉMŽE místě a seznam ji tím účtem otevře příště.
        onSwitchAccount = { target, chatId, position ->
            sharedChats.prefer(chatId, target)
            switchAccount(route, target, chatId, position)
        },
    )
}

/**
 * Rychlý přepínač v konverzaci: chat jako po ťuknutí v seznamu — i s Uloženými zprávami po
 * chatech, když si je tak uživatel zvolil.
 */
@Composable
private fun ChatsEntryScope.rememberSwitchChat(slot: AccountSlot): (ChatSummary) -> Unit {
    val settings = koinInject<AppSettings>()
    val savedMessagesChatId = LocalSavedMessagesChatId.current
    return remember(this, slot, settings, savedMessagesChatId) {
        { chat ->
            switchChat(
                slot,
                chatId = chat.id,
                forum = chat.opensAsTopics,
                savedTopics = chat.id == savedMessagesChatId && settings.savedMessagesAsChats.value,
            )
        }
    }
}
