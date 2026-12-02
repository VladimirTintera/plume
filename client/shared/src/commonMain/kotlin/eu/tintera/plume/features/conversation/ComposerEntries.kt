package eu.tintera.plume.features.conversation

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.ChecklistComposerRoute
import eu.tintera.plume.core.navigation.PollComposerRoute
import eu.tintera.plume.core.navigation.ShellEntry
import eu.tintera.plume.core.navigation.SwitchInlineRoute
import eu.tintera.plume.core.telegram.PollComposerMode
import eu.tintera.plume.core.telegram.ReplyQuote
import eu.tintera.plume.core.telegram.SwitchInlineTarget
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Nová anketa přes celou plochu. Po odeslání odejde — pod ní je konverzace, do které přibyla. */
@ShellEntry
@Composable
internal fun ChatsEntryScope.PollComposerEntry(route: PollComposerRoute) {
    val mode = when {
        route.quizOnly -> PollComposerMode.QuizOnly
        route.regularOnly -> PollComposerMode.RegularOnly
        else -> PollComposerMode.Any
    }
    PollComposerScreen(
        viewModel = koinViewModel(
            key = "poll-composer-${route.chatId}-$mode-${route.replyToMessageId}",
            parameters = {
                parametersOf(
                    route.chatId,
                    mode,
                    route.replyToMessageId,
                    route.quoteText?.let { ReplyQuote(text = it, position = route.quotePosition) },
                )
            },
        ),
        onClose = { back(route) },
    )
}

/** Nový seznam úkolů. Po odeslání odejde, jako formulář ankety. */
@ShellEntry
@Composable
internal fun ChatsEntryScope.ChecklistComposerEntry(route: ChecklistComposerRoute) {
    ChecklistComposerScreen(
        viewModel = koinViewModel(
            key = "checklist-composer-${route.chatId}-${route.replyToMessageId}-${route.editMessageId}",
            parameters = {
                parametersOf(
                    route.chatId,
                    route.replyToMessageId,
                    route.quoteText?.let { ReplyQuote(text = it, position = route.quotePosition) },
                    route.editMessageId,
                )
            },
        ),
        onClose = { back(route) },
    )
}

/**
 * Výběr chatu pro inline dotaz z tlačítka bota. Po výběru ho nahradí vybraná konverzace
 * s `@bot dotaz` v poli; dotaz si vyzvedne sama (`InlineQueryRequests`), i když je to ta
 * pod výběrem.
 */
@ShellEntry
@Composable
internal fun ChatsEntryScope.SwitchInlineEntry(route: SwitchInlineRoute) {
    val inlineQueryRequests = koinInject<InlineQueryRequests>()
    SwitchInlinePickerScreen(
        viewModel = koinViewModel(
            key = "switch-inline-${route.bot}-${route.users}${route.bots}${route.groups}${route.channels}",
            parameters = {
                parametersOf(SwitchInlineTarget.Chosen(route.users, route.bots, route.groups, route.channels))
            },
        ),
        bot = route.bot,
        onBack = { back(route) },
        onPick = { chatId ->
            inlineQueryRequests.request(chatId, route.bot, route.query)
            replaceWithChat(route, route.slot, chatId)
        },
    )
}
