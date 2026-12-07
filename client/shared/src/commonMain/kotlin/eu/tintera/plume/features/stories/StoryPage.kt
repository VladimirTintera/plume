package eu.tintera.plume.features.stories

import androidx.compose.ui.semantics.contentDescription
import eu.tintera.plume.resources.media_photo
import eu.tintera.plume.resources.media_video
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.ShapeDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import eu.tintera.plume.core.telegram.ActiveStories
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.ConfirmDialog
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.delete_24dp
import eu.tintera.plume.resources.story_delete_confirm
import eu.tintera.plume.resources.story_delete_text
import eu.tintera.plume.resources.story_delete_title
import eu.tintera.plume.resources.stories_next
import eu.tintera.plume.resources.stories_previous
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun StoryPage(
    author: ActiveStories,
    index: Int,
    story: MessageMedia.Story?,
    live: LiveStoryState?,
    liveSupported: Boolean,
    playback: StoryPlayback,
    reactionChoices: List<String>,
    navigation: StoryNavigation,
    barActions: StoryBarActions,
    menu: StoryMenu,
) {
    var held by remember { mutableStateOf(false) }
    // Psaní odpovědi a výběr reakce příběh zastaví — jinak by uživateli odjel pod rukama.
    var composing by remember(author.chatId, index) { mutableStateOf(false) }
    // Velké emoji přes příběh po dané reakci; klíč roste, ať se táž reakce ukáže znovu.
    var burst by remember(author.chatId, index) { mutableStateOf<Pair<Int, String>?>(null) }
    val bar = story != null && story.isAvailable && !story.isLive && !story.isOwn
    val ownBar = story != null && story.isAvailable && story.isOwn
    // Chat vysílání: jen u cizího živého příběhu, který tu jde sledovat.
    val liveBar = story != null && story.live != null && liveSupported && !story.isOwn
    val liveRunning = live != null && (live.phase == LivePhase.Connecting || live.phase == LivePhase.Live)
    var confirmDelete by remember(author.chatId, index) { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                StoryCard(
                    author = author,
                    index = index,
                    story = story,
                    live = live,
                    liveSupported = liveSupported,
                    playback = playback.copy(paused = playback.paused || held || composing || confirmDelete),
                    onHeld = { held = it },
                    navigation = navigation,
                    menu = menu,
                )
                ReactionBurst(burst, Modifier.align(Alignment.Center))
                if (liveBar && liveRunning && live != null) {
                    LiveChatMessages(
                        messages = live.messages,
                        canModerate = live.canModerate,
                        onDelete = barActions.onLiveDelete,
                        // S klávesnicí jede lišta s polem nahoru a chat nad ni. Odsazení před
                        // výškou, ať se chat posune, a ne zmenší; místo pro lištu pod obrazem už je.
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .imePadding()
                            .fillMaxWidth()
                            .fillMaxHeight(LIVE_CHAT_HEIGHT),
                    )
                    LiveReactionBurst(live.reaction, Modifier.align(Alignment.Center))
                }
            }
            if (bar || ownBar || liveBar) Spacer(Modifier.height(STORY_BAR_HEIGHT))
        }
        if (ownBar && story != null) {
            OwnStoryBar(
                viewCount = story.viewCount,
                onViewers = barActions.onViewers,
                onDelete = { confirmDelete = true },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        if (confirmDelete) {
            ConfirmDialog(
                title = stringResource(Res.string.story_delete_title),
                text = stringResource(Res.string.story_delete_text),
                confirmLabel = stringResource(Res.string.story_delete_confirm),
                icon = Res.drawable.delete_24dp,
                destructive = true,
                onConfirm = {
                    confirmDelete = false
                    barActions.onDelete()
                },
                onDismiss = { confirmDelete = false },
            )
        }
        if (liveBar && liveRunning && live != null) {
            LiveMessageBar(live, barActions.onLiveSend, Modifier.align(Alignment.BottomCenter))
        }
        if (bar && story != null) {
            StoryReplyBar(
                story = story,
                reactionChoices = reactionChoices,
                onComposingChange = { composing = it },
                onReact = { reaction ->
                    if (reaction != story.chosenReaction) burst = ((burst?.first ?: 0) + 1) to reaction
                    barActions.onReact(reaction)
                },
                onReply = barActions.onReply,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/** Příběh sám: obsah, průběh a hlavička, ťuknutí a podržení. */
@Composable
private fun StoryCard(
    author: ActiveStories,
    index: Int,
    story: MessageMedia.Story?,
    live: LiveStoryState?,
    liveSupported: Boolean,
    playback: StoryPlayback,
    onHeld: (Boolean) -> Unit,
    navigation: StoryNavigation,
    menu: StoryMenu,
) {
    val onNext = navigation.onNext
    val onPrevious = navigation.onPrevious
    var progress by remember(author.chatId, index) { mutableFloatStateOf(0f) }
    // Otevřená nabídka autora příběh zastaví, jako podržení.
    var menuOpen by remember(author.chatId) { mutableStateOf(false) }
    // Rozbalený dlouhý popisek taky — kdo čte, nechce, aby mu příběh odjel.
    var captionExpanded by remember(author.chatId, index) { mutableStateOf(false) }
    val media = story?.content
    val isVideo = media is MessageMedia.Video && story.live == null
    val mediaLabel = when {
        isVideo -> stringResource(Res.string.media_video)
        media is MessageMedia.Photo -> stringResource(Res.string.media_photo)
        else -> null
    }
    val next = stringResource(Res.string.stories_next)
    val previous = stringResource(Res.string.stories_previous)

    Box(
        Modifier
            .aspectRatio(STORY_ASPECT, matchHeightConstraintsFirst = true)
            .clip(ShapeDefaults.Large)
            .background(Color.Black)
            .pointerInput(onNext, onPrevious) {
                detectTapGestures(
                    onPress = {
                        onHeld(true)
                        tryAwaitRelease()
                        onHeld(false)
                    },
                    // Prázdné podržení: bez něj by puštění po pauze počítalo jako ťuknutí a přeskočilo.
                    onLongPress = {},
                    onTap = { offset -> if (offset.x < size.width * BACK_ZONE) onPrevious() else onNext() },
                )
            }
            .semantics {
                // Čtečka jinak u fotky nic neřekne; popisek čte vlastní uzel pod ní.
                mediaLabel?.let { contentDescription = it }
                customActions = listOf(
                    CustomAccessibilityAction(next) { onNext(); true },
                    CustomAccessibilityAction(previous) { onPrevious(); true },
                )
            },
    ) {
        StoryContent(
            story = story,
            live = live,
            liveSupported = liveSupported,
            active = playback.active,
            paused = playback.paused || menuOpen || captionExpanded,
            restart = playback.restart,
            muted = playback.muted,
            onProgress = { progress = it },
            onFinished = onNext,
        )

        StoryHeader(
            author = author,
            index = index,
            progress = progress,
            postedAt = story?.postedAt?.takeIf { it > 0 } ?: author.stories.getOrNull(index)?.date ?: 0,
            liveViewers = if (story?.live != null && liveSupported) live?.viewers ?: 0 else null,
            onClose = navigation.onClose,
            menuOpen = menuOpen,
            onMenuOpenChange = { menuOpen = it },
            onToggleHidden = menu.onToggleHidden,
            onReport = menu.onReport.takeIf { story != null && story.isAvailable && !story.isOwn },
            onAlbums = menu.onAlbums.takeIf { story != null && story.isOwn && story.canBeAddedToAlbum },
            own = menu.own,
            share = menu.share,
            // Zvuk má video i fotka s hudbou; ztlumení platí pro obojí.
            sound = if (isVideo || story?.music != null && story.live == null) StorySound(playback.muted, playback.onToggleMuted) else null,
            music = story?.music?.takeIf { story.live == null },
        )

        val caption = story?.caption.orEmpty()
        if (caption.isNotBlank()) {
            StoryCaption(
                caption = caption,
                expanded = captionExpanded,
                onExpandedChange = { captionExpanded = it },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/** Poměr stran příběhu: na výšku, jak ho natáčí telefon. */
private const val STORY_ASPECT = 9f / 16f

/** Levá část příběhu, kde ťuknutí vrací zpět; zbytek jde dál (dál se ťuká častěji). */
private const val BACK_ZONE = 0.3f

/** Kolik výšky obrazu smí zabrat chat živého vysílání. */
private const val LIVE_CHAT_HEIGHT = 0.4f
