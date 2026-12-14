package eu.tintera.plume.features.chats

import eu.tintera.plume.core.navigation.BotInviteRoute
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eu.tintera.plume.core.adaptive.listPaneInsets
import eu.tintera.plume.core.navigation.AddBotToGroupRoute
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.CreateChatRoute
import eu.tintera.plume.core.navigation.DraftsRoute
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.NewChatRoute
import eu.tintera.plume.core.navigation.NewContactRoute
import eu.tintera.plume.core.navigation.NewGroupMembersRoute
import eu.tintera.plume.core.navigation.ShellEntry
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.telegram.opensAsTopics
import eu.tintera.plume.ui.components.LocalSavedMessagesChatId
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/*
 * Zahájení nové konverzace a založení chatu. Formuláře (kontakt, členové, skupina, kanál) jdou
 * přes celou plochu i na široké obrazovce; po založení celá větev zmizí a otevře se nový chat
 * ([ChatsEntryScope.openNewChat]) — zpět z něj vede do seznamu, ne zpátky do formuláře.
 */

/** Nová zpráva: list panel jako Chaty a Archiv, vlevo nahradí seznam chatů. */
@ShellEntry(pane = EntryPane.List)
@Composable
internal fun ChatsEntryScope.NewChatEntry(route: NewChatRoute) {
    val slot = route.slot
    NewChatScreen(
        // Klíč s účtem: po změně účtu je to jiná routa, ale ať se ViewModel jiného účtu
        // nepotká s tímhle ani mimo úložiště položky.
        viewModel = koinViewModel(key = "new-chat-${slot.id}"),
        onBack = { back(route) },
        onChatSelected = { chatId ->
            back(route)
            openConversation(slot, chatId)
        },
        onNewGroup = { open(NewGroupMembersRoute(slot)) },
        onNewChannel = { push(CreateChatRoute(slot, channel = true)) },
        onNewContact = { open(NewContactRoute(slot)) },
        // Jiný účet = jiná routa na tomtéž místě zásobníku; obrazovka se složí v jeho kontejneru.
        onSwitchAccount = { other -> if (other != slot) replace(route, NewChatRoute(other)) },
        modifier = Modifier.listPaneInsets(twoPane),
    )
}

@ShellEntry
@Composable
internal fun ChatsEntryScope.NewContactEntry(route: NewContactRoute) {
    NewContactScreen(
        viewModel = koinViewModel(),
        onBack = { back(route) },
        onAdded = { chatId -> openNewChat(route.slot, chatId) },
    )
}

@ShellEntry
@Composable
internal fun ChatsEntryScope.NewGroupMembersEntry(route: NewGroupMembersRoute) {
    NewGroupMembersScreen(
        // Vlastní klíč: výběr členů nesmí sdílet hledání s „Novou zprávou" pod sebou.
        viewModel = koinViewModel(key = "new-group-members-${route.slot.id}"),
        onBack = { back(route) },
        onNext = { members -> push(CreateChatRoute(route.slot, channel = false, memberChatIds = members)) },
    )
}

@ShellEntry
@Composable
internal fun ChatsEntryScope.CreateChatEntry(route: CreateChatRoute) {
    CreateChatScreen(
        viewModel = koinViewModel(
            key = "create-chat-${route.channel}-${route.memberChatIds.joinToString(",")}",
            parameters = { parametersOf(route.channel, route.memberChatIds) },
        ),
        onBack = { back(route) },
        onCreated = { chatId -> openNewChat(route.slot, chatId) },
    )
}

/**
 * Výběr skupiny pro bota ze startovacího odkazu (`t.me/bot?startgroup=…`). Po přidání ho
 * nahradí skupina, kde bot právě odpověděl — jako u přeposílání.
 */
@ShellEntry
@Composable
internal fun ChatsEntryScope.AddBotToGroupEntry(route: AddBotToGroupRoute) {
    AddBotToGroupScreen(
        viewModel = koinViewModel(
            key = "add-bot-${route.url}-${route.asAdmin}",
            parameters = { parametersOf(route.url, route.botChatId, route.asAdmin) },
        ),
        onBack = { back(route) },
        onAdded = { chatId -> replaceWithChat(route, route.slot, chatId) },
    )
}

/** Pozvání lidí k vlastnímu botovi; po odeslání se vrátí, odkud přišel. */
@ShellEntry
@Composable
internal fun ChatsEntryScope.BotInviteEntry(route: BotInviteRoute) {
    BotInviteScreen(
        viewModel = koinViewModel(key = "bot-invite-${route.botUserId}", parameters = { parametersOf(route.botUserId) }),
        onBack = { back(route) },
        onDone = { back(route) },
    )
}

/** Přehled konceptů (sheet): koncept vede tam, kam ťuknutí v seznamu chatů. */
@ShellEntry(ownSurface = true, sheet = true)
@Composable
internal fun ChatsEntryScope.DraftsEntry(route: DraftsRoute) {
    val settings = koinInject<AppSettings>()
    val savedMessagesChatId = LocalSavedMessagesChatId.current
    DraftsDestination(
        viewModel = koinViewModel(),
        onOpen = { item ->
            closeSheet(route)
            val slot = route.slot
            val chatId = item.chat.id
            val topic = item.topic
            val thread = item.thread
            // Kam vede koncept, stejně jako ťuknutí v seznamu chatů (i Uložené zprávy po chatech).
            when {
                thread != null -> openCommentThread(slot, chatId, thread.id)
                topic != null -> openFoundMessage(slot, chatId, messageId = null, topicId = topic.id)
                item.chat.opensAsTopics -> openForum(slot, chatId)
                chatId == savedMessagesChatId && settings.savedMessagesAsChats.value -> openSavedTopics(slot, chatId)
                else -> openConversation(slot, chatId)
            }
        },
        onDismiss = { closeSheet(route) },
    )
}
