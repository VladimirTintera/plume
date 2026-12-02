package eu.tintera.plume.features.stories

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.ForwardRoute
import eu.tintera.plume.core.navigation.ShellEntry
import eu.tintera.plume.core.navigation.StoriesRoute
import eu.tintera.plume.core.navigation.StoryComposerRoute
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Prohlížeč příběhů přes celou plochu, jako prohlížeč médií. */
@ShellEntry(pane = EntryPane.None, ownSurface = true)
@Composable
internal fun ChatsEntryScope.StoriesEntry(route: StoriesRoute) {
    StoriesScreen(
        // Klíč s autorem ze stejného důvodu jako u prohlížeče médií (cachovaný ViewModel).
        viewModel = koinViewModel(
            key = "stories-${route.chatId}-${route.storyIds.hashCode()}-${route.startStoryId}",
            parameters = { parametersOf(route.chatId, route.storyIds, route.startStoryId) },
        ),
        onBack = { back(route) },
        onForward = { posterChatId, storyId -> push(ForwardRoute(route.slot, posterChatId, emptyList(), storyId)) },
        onReplaceMedia = { target, path, video ->
            push(
                StoryComposerRoute(
                    route.slot,
                    path = path,
                    video = video,
                    editPosterChatId = target.posterChatId,
                    editStoryId = target.storyId,
                    editCaption = target.caption,
                    editCoverOnly = target.coverOnly,
                ),
            )
        },
    )
}

/** Tvorba příběhu (i výměna média vlastního příběhu) přes celou plochu. */
@ShellEntry(pane = EntryPane.None, ownSurface = true)
@Composable
internal fun ChatsEntryScope.StoryComposerEntry(route: StoryComposerRoute) {
    StoryComposerScreen(
        viewModel = koinViewModel(
            key = "story-composer-${route.path}-${route.editStoryId}-${route.editCoverOnly}",
            parameters = {
                val edit = route.editStoryId?.let { id ->
                    route.editPosterChatId?.let { poster -> StoryEditTarget(poster, id, route.editCaption, coverOnly = route.editCoverOnly) }
                }
                parametersOf(route.path, route.video, edit)
            },
        ),
        onBack = { back(route) },
        onPosted = { back(route) },
    )
}
