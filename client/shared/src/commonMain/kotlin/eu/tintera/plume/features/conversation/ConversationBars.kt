package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.BusinessBotBar
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import dev.chrisbanes.haze.HazeState
import eu.tintera.plume.core.adaptive.ContentWidth
import eu.tintera.plume.core.adaptive.centeredColumn
import eu.tintera.plume.core.audio.VoicePlayback
import eu.tintera.plume.core.telegram.ChatBar
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.InviteMembersBar
import eu.tintera.plume.core.telegram.JoinRequestBar
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.PendingJoinRequests
import eu.tintera.plume.core.telegram.SharePhoneBar
import eu.tintera.plume.core.telegram.SpamBar
import eu.tintera.plume.core.telegram.SponsoredMessage
import eu.tintera.plume.core.telegram.VideoChatInfo
import eu.tintera.plume.ui.components.chatTitle
import eu.tintera.plume.features.conversation.items.MessageAction
import eu.tintera.plume.features.conversation.items.SoundingVideoNote
import eu.tintera.plume.features.conversation.items.mapUrl

/**
 * Pruhy plovoucí nad seznamem: proti spamu a další oznámení o chatu, reklama u bota, žádosti
 * o vstup, videochat, připnuté zprávy, překlad a „Před rokem" — jako řádky jedné skleněné
 * plochy ([BannerStack]) — a pod nimi dock živé polohy a mini přehrávač. Seznam se odsazuje
 * o jejich změřenou výšku ([onPinnedHeight]).
 *
 * Stav pruhů (který je vidět, co je schované, otevřený sheet z pruhu) si drží sám.
 */
@Composable
internal fun BoxScope.ConversationBars(
    state: ConversationState,
    viewModel: ConversationViewModel,
    navigation: ConversationNavigation,
    sheets: ConversationSheets,
    chatHidden: Boolean,
    listHaze: HazeState,
    /**
     * Klíč nejvyšší viditelné zprávy, podle kterého pruh připnutých volí zprávu. Lambda, ne
     * hodnota: mění se s každou zprávou, která nahoře přejede, a čtená při volání by skládala
     * všechno kolem pruhu.
     */
    topVisibleKey: () -> Long?,
    /** Živé polohy, jejichž zpráva odjela z obrazovky. */
    liveLocations: List<ChatMessage>,
    dockReveal: () -> Float,
    dockExpanded: Boolean,
    onDockExpandedChange: (Boolean) -> Unit,
    playerDock: PlayerDock,
    voicePlayback: State<VoicePlayback?>,
    soundingVideoNote: State<SoundingVideoNote?>,
    onPinnedHeight: (Dp) -> Unit,
    /** Výška pruhů BEZ řádku docku živé polohy — od jejich spodku se měří, kolik ze zprávy zajelo. */
    onBarsHeight: (Dp) -> Unit,
) {
    val chatBar by viewModel.chatBar.collectAsStateWithLifecycle()
    val videoChat by viewModel.videoChat.collectAsStateWithLifecycle()
    val joinRequests by viewModel.joinRequests.collectAsStateWithLifecycle()
    // ✕ schová pruh do té doby, než přibude další žádost — pamatuje se počet, u kterého se
    // schoval. Napořád by správce o nové žádosti nevěděl; při každém otevření chatu by zase
    // otravoval tím, co už viděl.
    var joinRequestsHiddenAt by rememberSaveable(viewModel.chatId) { mutableIntStateOf(0) }
    val spamBar = chatBar as? SpamBar
    var confirmSharePhone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(chatBar) { if (chatBar !is SharePhoneBar) confirmSharePhone = false }
    if (confirmSharePhone) {
        ContactSharePhoneDialog(
            name = state.info?.title.orEmpty(),
            onConfirm = {
                confirmSharePhone = false
                viewModel.sharePhoneNumber()
            },
            onDismiss = { confirmSharePhone = false },
        )
    }
    /** Otevřený sheet z pruhu proti spamu; `null` = zavřený. */
    var spamBarAction by rememberSaveable { mutableStateOf<SpamBarAction?>(null) }



    // Pruh mezitím zmizel (přidán kontakt, zavřeno jinde) — sheet nemá čeho se týkat.
    LaunchedEffect(spamBar) { if (spamBar == null) spamBarAction = null }
    val openSpamBar = spamBar
    val openSpamAction = spamBarAction
    if (openSpamBar != null && openSpamAction != null) {
        SpamBarSheet(
            action = openSpamAction,
            bar = openSpamBar,
            title = state.info?.let { chatTitle(it.id, it.title) }.orEmpty(),
            onConfirm = { cleanup ->
                spamBarAction = null
                viewModel.resolveSpamBar(cleanup)
            },
            onDismiss = { spamBarAction = null },
        )
    }

    /*
     * Připnuté zprávy.
     *
     * Plavou nad seznamem jako vstupní pole, ne v hlavičce Scaffoldu: seznam pod nimi zajíždí
     * a odsazuje se o jejich ZMĚŘENOU výšku. Kdyby byly součástí `topBar`, ukusovaly by místo
     * i ve chvíli, kdy odjíždějí, a obsah by pod nimi na konci animace poskočil.
     *
     * Ukazuje se jedna zpráva (viz `PinnedMessagesBar`), a **která, rozhoduje scroll**
     * (`pinnedForScroll`): ta, kterou uživatel právě míjí. Pruh tím slouží i jako
     * orientace v historii. Nedrží se proto žádný stav — odvozuje se z klíče nejvyšší
     * viditelné položky, takže nová připnutá zpráva výběr nerozhodí.
     */

    val density = LocalDensity.current
    /*
     * Pruhy a docky plavou nad seznamem spolu a měří se spolu: seznam se odsazuje o výšku
     * všech. Spam stojí nahoře — je důležitější než připnutá zpráva.
     *
     * Na široké ploše ve sloupci uprostřed, stejně jako zprávy pod nimi a vstupní pole: přes
     * celý panel se pilulka připnutých táhla od okraje k okraji, daleko za bubliny.
     */
    Column(
        Modifier
            .align(Alignment.TopCenter)
            .centeredColumn(ContentWidth.Conversation)
            .onSizeChanged { onPinnedHeight(with(density) { it.height.toDp() }) },
    ) {
        // Pruhy jako řádky JEDNÉ plochy (viz `BannerStack`), v pořadí priority: co varuje nebo
        // čeká na rozhodnutí nahoře, co jen připomíná dole — nahoře zůstanou i ve sbaleném stohu.
        // Každý řádek kreslí při odjezdu poslední známý stav (stav je v tu chvíli už prázdný).
        val businessBot by viewModel.businessBotBar.collectAsStateWithLifecycle()
        // Omezený chat neukazuje pruhy o obsahu (reklama, žádosti, videochat, připnuté…).
        val botAd = state.sponsored.firstOrNull { it.inBotChat }
        val shownJoinRequests = joinRequests?.takeIf { it.count > joinRequestsHiddenAt }
        val lastChatBar = remember { arrayOf<ChatBar?>(null) }
        val lastBusinessBot = remember { arrayOf<BusinessBotBar?>(null) }
        val lastBotAd = remember { arrayOf<SponsoredMessage?>(null) }
        val lastJoinRequests = remember { arrayOf<PendingJoinRequests?>(null) }
        val lastVideoChat = remember { arrayOf<VideoChatInfo?>(null) }
        val lastPinned = remember { arrayOf(emptyList<ChatMessage>()) }
        val lastTranslation = remember { arrayOf<ChatTranslation?>(null) }
        val lastOnThisDay = remember { arrayOf<OnThisDay?>(null) }
        if (chatBar != null) lastChatBar[0] = chatBar
        if (businessBot != null) lastBusinessBot[0] = businessBot
        if (botAd != null) lastBotAd[0] = botAd
        if (shownJoinRequests != null) lastJoinRequests[0] = shownJoinRequests
        if (videoChat != null) lastVideoChat[0] = videoChat
        if (state.pinned.isNotEmpty()) lastPinned[0] = state.pinned
        if (state.chatTranslation != null) lastTranslation[0] = state.chatTranslation
        if (state.onThisDay != null) lastOnThisDay[0] = state.onThisDay
        // Rozbalený stoh platí pro tenhle chat; jiný chat začíná sbalený.
        var bannersExpanded by rememberSaveable(viewModel.chatId) { mutableStateOf(false) }
        val glass = pillGlass(listHaze)
        BannerStack(
            glass = glass,
            expanded = bannersExpanded,
            onExpandedChange = { bannersExpanded = it },
            modifier = Modifier.onSizeChanged { onBarsHeight(with(density) { it.height.toDp() }) },
            rows = listOf(
                BannerRow("chat-bar", chatBar != null) {
                    when (val bar = lastChatBar[0]) {
                        is SpamBar -> SpamBarCard(
                            bar = bar,
                            onBlock = { spamBarAction = SpamBarAction.Block },
                            onReport = { spamBarAction = SpamBarAction.Report },
                            onAddContact = viewModel::addSpamBarContact,
                            onUnarchive = viewModel::unarchiveFromSpamBar,
                            onDismiss = viewModel::dismissChatBar,
                            glass = glass,
                        )
                        SharePhoneBar, InviteMembersBar, is JoinRequestBar -> ChatNoticeBarCard(
                            bar = bar,
                            onSharePhone = { confirmSharePhone = true },
                            onInviteMembers = navigation.onAddMembers,
                            onDismiss = viewModel::dismissChatBar,
                            glass = glass,
                        )
                        null -> Unit
                    }
                },
                // Firemní bot (Telegram Business) pod pruhem proti spamu: stav chatu, ne oznámení.
                BannerRow("business-bot", businessBot != null) {
                    lastBusinessBot[0]?.let { bar ->
                        BusinessBotBarPill(
                            bar = bar,
                            onSetPaused = viewModel::setBusinessBotPaused,
                            onManage = { viewModel.openBusinessBotManage(bar.manageUrl) },
                            onRemove = viewModel::removeBusinessBot,
                            glass = glass,
                        )
                    }
                },
                // Reklama u bota hned pod spamem — u bota je to jeho „akční lišta" (viz `SponsoredBar`).
                BannerRow("bot-ad", botAd != null && !chatHidden) {
                    lastBotAd[0]?.let { ad ->
                        // Zhlédnutí jako u karty v kanálu: až pruh chvíli stojí celý na obrazovce
                        // (text se neořezává), jednou za relaci — hlídá `reportSponsoredSeen`.
                        if (botAd != null) {
                            LaunchedEffect(ad.messageId) {
                                delay(SPONSORED_BAR_VIEW_DELAY_MS)
                                viewModel.reportSponsoredSeen(ad.messageId)
                            }
                        }
                        SponsoredBar(
                            sponsored = ad,
                            onClick = { viewModel.onSponsoredClick(ad) },
                            onReport = { viewModel.reportSponsored(ad) },
                            glass = glass,
                        )
                    }
                },
                // Žádosti o vstup hned pod spamem: čekají na rozhodnutí, jako on.
                BannerRow("join-requests", shownJoinRequests != null && !chatHidden) {
                    lastJoinRequests[0]?.let { requests ->
                        JoinRequestsBar(
                            requests = requests,
                            onClick = navigation.onOpenJoinRequests,
                            onHide = { joinRequestsHiddenAt = requests.count },
                            glass = glass,
                        )
                    }
                },
                // Videochat mezi spamem a připnutými: o dění v chatu, ne o obsahu.
                BannerRow("video-chat", videoChat != null && !chatHidden) {
                    lastVideoChat[0]?.let { info ->
                        VideoChatBar(
                            info = info,
                            onClick = { viewModel.videoChatToOpen(info)?.let(navigation.onOpenVideoChat) },
                            glass = glass,
                        )
                    }
                },
                // Omezený chat: připnutá zpráva by ukázala obsah, který se ukázat nesmí.
                BannerRow("pinned", state.pinned.isNotEmpty() && !chatHidden) {
                    val pinned = lastPinned[0]
                    PinnedMessagesBar(
                        messages = pinned,
                        index = pinnedIndex(pinned, pinnedForScroll(pinned, topVisibleKey())),
                        canUnpin = state.canUnpin,
                        // Ťuknutí skočí na ukázanou zprávu, a to KOTVOU NAHORU: zpráva pak stojí nad
                        // viditelnou částí, takže pruh přejde na předchozí připnutou a další ťuknutí
                        // vede o krok zpět. Se středem se nad cílem odkryje kus historie a pruh
                        // přeskočí rovnou k nejstarší.
                        onOpen = { message -> viewModel.jumpToMessage(message.id, anchor = ScrollAnchor.Top) },
                        onUnpin = viewModel::unpin,
                        onShowAll = { sheets.allPinned = true },
                        glass = glass,
                    )
                },
                // Překlad chatu před „Před rokem": říká, že text v bublinách není originál.
                BannerRow("translation", state.chatTranslation != null && !chatHidden) {
                    lastTranslation[0]?.let { translation ->
                        ChatTranslationBar(
                            translation = translation,
                            onToggleOriginal = viewModel::toggleChatTranslationOriginal,
                            onDownload = viewModel::downloadChatTranslationModels,
                            onStop = viewModel::stopChatTranslation,
                            glass = glass,
                        )
                    }
                },
                // „Před rokem" poslední: nic nehlásí a nečeká na rozhodnutí, jen připomíná.
                BannerRow("on-this-day", state.onThisDay != null && !chatHidden) {
                    lastOnThisDay[0]?.let { memory ->
                        OnThisDayBar(
                            memory = memory,
                            partnerName = state.partnerTitle,
                            isChannel = state.info?.isChannel == true,
                            onOpen = viewModel::openOnThisDay,
                            onDismiss = viewModel::dismissOnThisDay,
                            onHideInChat = viewModel::hideOnThisDayInChat,
                            onTurnOff = viewModel::turnOffOnThisDay,
                            glass = glass,
                        )
                    }
                },
            ),
        )

        /*
         * Dock živé polohy: poslední řádek pod pruhy, vysouvá se tím, jak zpráva s polohou
         * odjíždí z obrazovky. Ve vlákně komentářů polohy nejsou (`liveLocations` prázdné).
         */
        if (!chatHidden && liveLocations.isNotEmpty()) {
            LiveLocationDockBar(
                locations = liveLocations,
                reveal = dockReveal,
                expanded = dockExpanded,
                onToggle = { onDockExpandedChange(!dockExpanded) },
                chatTitle = state.info?.title.orEmpty(),
                onOpenMap = { message ->
                    (message.media as? MessageMedia.Location)?.let {
                        viewModel.onAction(message.id, MessageAction.OpenLink(it.mapUrl))
                    }
                },
                onShowMessage = { message ->
                    onDockExpandedChange(false)
                    viewModel.jumpToMessage(message.id)
                },
                onStop = { message -> viewModel.onAction(message.id, MessageAction.StopLiveLocation) },
                onProximityAlert = { message -> viewModel.onAction(message.id, MessageAction.SetProximityAlert) },
                glass = glass,
            )
        }

        // Skladbu z jiného chatu ukazuje i omezený chat — neprozradí z něj nic a zastavit ji jinde nejde.
        ConversationPlayerDock(
            dock = playerDock,
            chatHidden = chatHidden,
            viewModel = viewModel,
            voicePlayback = voicePlayback,
            soundingVideoNote = soundingVideoNote,
            onOpenChat = navigation.onOpenChat,
            glass = glass,
        )
    }
}

/** Jak dlouho musí pruh reklamy u bota stát na obrazovce, než se zhlédnutí nahlásí (jako u karty). */
private const val SPONSORED_BAR_VIEW_DELAY_MS = 1000L
