package eu.tintera.plume.features.profile

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatStatisticsRoute
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EditChatRoute
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.EventLogRoute
import eu.tintera.plume.core.navigation.InviteLinksRoute
import eu.tintera.plume.core.navigation.JoinRequestsRoute
import eu.tintera.plume.core.navigation.MemberRightsRoute
import eu.tintera.plume.core.navigation.RemovedMembersRoute
import eu.tintera.plume.core.navigation.ShellEntry
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/*
 * Podstránky profilu skupiny a kanálu ve třetím panelu: úprava a co se vrší nad ní. Obrazovka
 * otevřená odsud dědí větev (`archive`) routy, ze které se otevřela — v archivu zůstává v archivní
 * scéně. `entry` z nich generuje procesor `@ShellEntry`.
 */

/** Úprava se vrší nad profil, ve třetím panelu ho nahradí. */
@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.EditChatEntry(route: EditChatRoute) {
    EditChatScreen(
        viewModel = koinViewModel(key = "edit-chat-${route.chatId}", parameters = { parametersOf(route.chatId) }),
        onBack = { back(route) },
        onOpenInviteLinks = { open(InviteLinksRoute(route.slot, route.chatId, archive = route.archive)) },
        onOpenJoinRequests = { open(JoinRequestsRoute(route.slot, route.chatId, archive = route.archive)) },
        onOpenRemoved = { banned -> open(RemovedMembersRoute(route.slot, route.chatId, banned, archive = route.archive)) },
        onOpenEventLog = { open(EventLogRoute(route.slot, route.chatId, archive = route.archive)) },
        onOpenStatistics = { open(ChatStatisticsRoute(route.slot, route.chatId, archive = route.archive)) },
        onDeleted = { chatGone(route.slot, route.chatId) },
        onUpgraded = { old, new -> chatUpgraded(route.slot, old, new) },
    )
}

/** Pozvánky a žádosti se vrší nad úpravu, taky ve třetím panelu. */
@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.InviteLinksEntry(route: InviteLinksRoute) {
    InviteLinksScreen(
        viewModel = koinViewModel(key = "invite-links-${route.chatId}", parameters = { parametersOf(route.chatId) }),
        onBack = { back(route) },
    )
}

@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.JoinRequestsEntry(route: JoinRequestsRoute) {
    JoinRequestsScreen(
        viewModel = koinViewModel(key = "join-requests-${route.chatId}", parameters = { parametersOf(route.chatId) }),
        onBack = { back(route) },
    )
}

@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.EventLogEntry(route: EventLogRoute) {
    EventLogScreen(
        viewModel = koinViewModel(key = "event-log-${route.chatId}", parameters = { parametersOf(route.chatId) }),
        onBack = { back(route) },
    )
}

/**
 * Omezení a vyhození se vrší nad úpravu. Klíč nese i druh seznamu: ViewModel se cachuje podle
 * klíče a Koin u cachované instance ignoruje nové parametry.
 */
@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.RemovedMembersEntry(route: RemovedMembersRoute) {
    RemovedMembersScreen(
        viewModel = koinViewModel(
            key = "removed-members-${route.chatId}-${route.banned}",
            parameters = { parametersOf(route.chatId, route.banned) },
        ),
        onBack = { back(route) },
        onOpenRestriction = { userId -> open(MemberRightsRoute(route.slot, route.chatId, userId, admin = false, archive = route.archive)) },
    )
}

/**
 * Práva člena se vrší nad profil stejně jako úprava skupiny a ve třetím panelu ho nahradí. Klíč
 * nese i `userId` a druh práv (cache ViewModelů podle klíče, viz výš).
 */
@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.MemberRightsEntry(route: MemberRightsRoute) {
    MemberRightsScreen(
        viewModel = koinViewModel(
            key = "member-rights-${route.chatId}-${route.userId}-${route.admin}",
            parameters = { parametersOf(route.chatId, route.userId, route.admin) },
        ),
        onBack = { back(route) },
    )
}
