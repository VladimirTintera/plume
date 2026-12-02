package eu.tintera.plume.features.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.ForwardRoute
import eu.tintera.plume.core.navigation.MediaRoute
import eu.tintera.plume.core.navigation.NO_STORY
import eu.tintera.plume.core.navigation.ShellEntry
import eu.tintera.plume.core.navigation.StickerComposerRoute
import eu.tintera.plume.core.navigation.showsChatMessages
import eu.tintera.plume.core.telegram.SharedMediaKind
import eu.tintera.plume.core.ui.LocalArticleMediaFlight
import eu.tintera.plume.core.ui.LocalPollMediaFlight
import eu.tintera.plume.core.ui.LocalSharedMediaFlight
import eu.tintera.plume.core.video.ContinueWatching
import eu.tintera.plume.features.conversation.ConversationJumpRequests
import eu.tintera.plume.features.conversation.ConversationReplyRequests
import eu.tintera.plume.features.conversation.SponsoredLinkRequests
import eu.tintera.plume.features.profile.ProfileTabRequests
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Prohlížeč médií přes celou plochu: nemá roli panelu, takže ho scéna panelů nepřevezme
 * a `NavDisplay` ho vykreslí přes celou plochu — i na širokém rozvržení. Leží v zásobníku Chatů,
 * profilové fotky vlastního účtu v zásobníku Nastavení ([ChatsEntryScope.back] najde oba).
 */
@ShellEntry(pane = EntryPane.None, ownSurface = true)
@Composable
internal fun ChatsEntryScope.MediaViewerEntry(route: MediaRoute) {
    val slot = route.slot
    val replyRequests = koinInject<ConversationReplyRequests>()
    val sponsoredLinks = koinInject<SponsoredLinkRequests>()
    val jumpRequests = koinInject<ConversationJumpRequests>()
    val tabRequests = koinInject<ProfileTabRequests>()
    val continueWatching = koinInject<ContinueWatching>()
    /*
     * Klíč sdíleného prvku fotky nese, ODKUD se letí: táž fotka je v bublině i v mřížce
     * sdílených médií v profilu a se společným klíčem se ty dvě spárovaly mezi sebou —
     * při otevření profilu fotka letěla přes celou obrazovku (viz `photoKey`).
     */
    CompositionLocalProvider(
        LocalSharedMediaFlight provides route.fromSharedMedia,
        LocalPollMediaFlight provides route.pollMedia,
        LocalArticleMediaFlight provides route.articleMedia,
    ) {
        MediaViewerScreen(
            // Klíč musí rozlišovat zprávu ze stejného důvodu jako u konverzace: ViewModel se
            // cachuje podle klíče a Koin u cachované instance ignoruje nové parametry. U ankety
            // i přílohu — obrázků je pod jedním id víc.
            viewModel = koinViewModel(
                key = "media-${route.chatId}-${route.messageId}-${route.pollMedia}-${route.profilePhotos}-${route.articleMedia}-${route.storyId}-${route.sponsored}",
                parameters = {
                    parametersOf(
                        route.chatId,
                        route.messageId,
                        route.pollMedia,
                        route.profilePhotos,
                        route.articleMedia,
                        route.storyId,
                        route.sponsored,
                    )
                },
            ),
            onBack = { back(route) },
            onForward = { messageId -> push(ForwardRoute(slot, route.chatId, listOf(messageId))) },
            // Samolepka z fotky: nad prohlížeč, zpět z ní vede k fotce.
            onMakeSticker = { path, width, height -> pushAbove(route, StickerComposerRoute(slot, path, width, height)) },
            // Odpovědět jde jen tehdy, když prohlížeč leží přímo nad konverzací téhož chatu:
            // z profilu (mřížka médií) nebo ankety by nebylo kam se vrátit.
            onReply = conversationBelow(route)?.let { chatId ->
                { messageId: Long ->
                    replyRequests.request(chatId, messageId)
                    back(route)
                }
            },
            startSeconds = route.startSeconds,
            // Návrat z okénka obrazu v obraze (desktop): prohlížeč znovu, na téže zprávě v čase.
            // Příběh a reklama ne — příběh má vlastní prohlížeč a reklamu otevírá jen konverzace.
            onReopenAt = if (route.storyId == NO_STORY && !route.sponsored) {
                { messageId: Long, seconds: Int -> pushAbove(route, route.copy(messageId = messageId, startSeconds = seconds)) }
            } else {
                null
            },
            // Video reklamy se otevírá jen z konverzace, takže je pod prohlížečem a odkaz otevře ona.
            onOpenSponsoredLink = { url ->
                sponsoredLinks.request(route.chatId, url)
                back(route)
            },
            onShowInChat = if (route.showsChatMessages) {
                { messageId: Long -> if (showMessageInChat(route, messageId)) jumpRequests.request(route.chatId, messageId) }
            } else {
                null
            },
            onShowAllMedia = if (route.showsChatMessages) {
                { if (showAllMedia(route)) tabRequests.request(route.chatId, SharedMediaKind.Media) }
            } else {
                null
            },
            // Rozkoukaná videa otevírají zprávu znovu, takže jen média ze zpráv chatu.
            positionSource = if (route.showsChatMessages) {
                { messageId: Long -> continueWatching.sourceFor(route.chatId, messageId) }
            } else {
                null
            },
        )
    }
}
