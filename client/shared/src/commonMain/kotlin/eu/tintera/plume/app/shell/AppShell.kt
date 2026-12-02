package eu.tintera.plume.app.shell

import eu.tintera.plume.core.accounts.AccountSwitchNotices
import eu.tintera.plume.core.accounts.Accounts
import eu.tintera.plume.core.accounts.AccountScope
import eu.tintera.plume.core.accounts.AccountViewModels
import eu.tintera.plume.core.accounts.CallAccountScope
import eu.tintera.plume.core.navigation.AccountRoute
import eu.tintera.plume.core.accounts.LocalAccount
import eu.tintera.plume.core.navigation.InstantViewRequests
import eu.tintera.plume.core.navigation.InstantViewRoute
import eu.tintera.plume.ui.components.LocalSavedMessagesChatId
import eu.tintera.plume.core.telegram.ChatRepository
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import eu.tintera.plume.core.adaptive.Panes
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import eu.tintera.plume.core.adaptive.rememberBookHinge
import eu.tintera.plume.core.adaptive.LocalPaneNeighbours
import eu.tintera.plume.core.adaptive.PaneCard
import eu.tintera.plume.core.adaptive.PaneNeighbours
import eu.tintera.plume.core.adaptive.PROFILE_CARD_MARGINS
import eu.tintera.plume.core.adaptive.RESERVE_BESIDE_LIST
import eu.tintera.plume.core.adaptive.rememberPaneCardDecorator
import eu.tintera.plume.core.adaptive.shownExtras
import eu.tintera.plume.core.adaptive.LocalProfilePaneResize
import eu.tintera.plume.core.adaptive.LocalListPaneResize
import eu.tintera.plume.core.adaptive.LocalPaneResizeOwners
import eu.tintera.plume.core.adaptive.LocalPaneBand
import eu.tintera.plume.core.adaptive.rememberPaneBand
import eu.tintera.plume.core.adaptive.PaneHandleOverlay
import eu.tintera.plume.core.adaptive.LocalExpandListPane
import eu.tintera.plume.core.adaptive.ListPaneToggle
import eu.tintera.plume.core.adaptive.LocalListPaneToggle
import eu.tintera.plume.core.adaptive.PaneInfo
import eu.tintera.plume.core.adaptive.PaneRole
import eu.tintera.plume.core.adaptive.THREE_PANE_MIN_WIDTH
import eu.tintera.plume.core.adaptive.paneInfo
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import eu.tintera.plume.core.adaptive.TWO_PANE_MIN_WIDTH
import eu.tintera.plume.core.adaptive.contentPaneScaffoldDirective
import eu.tintera.plume.features.calls.CallBackHost
import eu.tintera.plume.features.calls.CallOverlay
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.koinInject
import eu.tintera.plume.core.navigation.ChatOpenRequests
import eu.tintera.plume.features.calls.CallRatingHost
import eu.tintera.plume.core.navigation.ChatsRoute
import eu.tintera.plume.features.chats.LocalSearchMorph
import eu.tintera.plume.features.chats.SearchMorph
import eu.tintera.plume.core.adaptive.ListPaneAnchor
import eu.tintera.plume.core.navigation.ChatSearchRoute
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.ui.LocalHighlightTarget
import eu.tintera.plume.core.navigation.ShareToChatRoute
import eu.tintera.plume.core.navigation.SheetRoute
import eu.tintera.plume.core.share.ShareRequests
import eu.tintera.plume.core.share.rememberReturnToCaller
import eu.tintera.plume.core.navigation.SettingsRoute
import eu.tintera.plume.core.navigation.SettingsSection
import eu.tintera.plume.core.navigation.SettingsSectionRoute
import eu.tintera.plume.core.navigation.TopLevelRoute
import eu.tintera.plume.core.ui.LocalPanesSideBySide
import eu.tintera.plume.core.telegram.ChatListState
import eu.tintera.plume.features.conversation.ConversationPlaceholder
import eu.tintera.plume.features.share.SharedContentStrip
import eu.tintera.plume.core.share.SharedContent
import eu.tintera.plume.features.videochat.VideoChatAccountScope
import eu.tintera.plume.features.videochat.VideoChatOverlay
import eu.tintera.plume.features.channellimit.ChannelLimitHost
import eu.tintera.plume.features.links.ExternalLinkHost
import org.koin.compose.viewmodel.koinViewModel

/**
 * Kořenový shell přihlášené aplikace: dva zásobníky (Chaty, Nastavení) a list-detail pro chaty.
 *
 * **Sekční navigace není na žádné šířce.** Sekce jsou dvě a navigační lišta i rail mají podle M3
 * smysl od tří. Do Nastavení se chodí z menu účtu ve vyhledávací pilulce seznamu chatů a zpět;
 * spodek obrazovky patří plovoucímu toolbaru seznamu chatů. Rail na širší ploše kdysi zůstal,
 * ale jen zdvojoval menu účtu a ukusoval šířku panelům.
 *
 * **Insety:** shell žádné nekonzumuje, pod žádným chromem shellu nic neleží — každá obrazovka si
 * je řeší sama.
 */
@Composable
fun AppShell(modifier: Modifier = Modifier) {
    // Účet shellu (`AppRoot`): komu patří požadavky zvenčí, dokud nenesou slot.
    val slot = LocalAccount.current.slot
    val accounts = koinInject<Accounts>()
    val navigation = rememberAppNavigation()

    /*
     * Stav položek navigace žije TADY, nad `NavDisplay`: uložený stav obrazovek i jejich
     * ViewModely. Položky, které zrovna nejsou vidět (konverzace otevřená v Chatech, zatímco je
     * uživatel v Nastavení), tak o nic nepřijdou; zruší se až při skutečném odebrání ze
     * zásobníku nebo s celým shellem (odhlášení).
     *
     * Rodičem úložiště ViewModelů je `ViewModelStoreOwner` Activity: Nav3 pod ním drží úložiště
     * pro každou položku, otočení displeje přežije a při opuštění kompozice je vyčistí. Bez
     * tohoto dekorátoru žily ViewModely obrazovek v úložišti Activity napořád a `onCleared` se
     * při odchodu z konverzace nevolal.
     */
    val entryDecorators = listOf<NavEntryDecorator<NavKey>>(
        rememberSaveableStateHolderNavEntryDecorator(),
        rememberViewModelStoreNavEntryDecorator(),
    )

    /*
     * Otevření chatu zvenčí (ťuknutí na notifikaci).
     *
     * Zásobník se skládá znovu od kořene, ne jen přidáním konverzace: požadavek může přijít,
     * když je uživatel v Nastavení, a konverzace otevřená nad nimi by při návratu zpět vrátila
     * do Nastavení, což s notifikací nemá nic společného.
     */
    val chatOpenRequests = koinInject<ChatOpenRequests>()
    val openRequest by chatOpenRequests.request.collectAsStateWithLifecycle()

    val shellSettings = koinInject<AppSettings>()
    val switchNotices = koinInject<AccountSwitchNotices>()
    LaunchedEffect(openRequest) {
        val request = openRequest ?: return@LaunchedEffect
        // Chat jiného účtu: seznam ukazuje výchozí účet, takže se výchozím stane účet chatu
        // a požadavek vyřídí jeho shell (tenhle se se změnou výchozího účtu složí znovu).
        // Společný seznam (režim Vše) ukazuje všechny účty, tam se chat otevře rovnou.
        // Notifikace nebo zástupce můžou přežít odhlášení svého účtu; pak není co otevřít.
        val switchAccount = !shellSettings.chatListAllAccounts.value
        if (switchAccount && request.slot != slot && accounts.all.value.any { it.slot == request.slot }) {
            // Přepnutí je potichu a vede rovnou do konverzace; ta ho ohlásí (`AccountSwitchSnackbar`).
            switchNotices.switchedFor(request.slot, request.chatId)
            accounts.setDefault(request.slot)
            return@LaunchedEffect
        }
        if (accounts.find(request.slot) != null) navigation.openChat(request.slot, request.chatId, request.topicId)
        chatOpenRequests.consume(request)
    }

    /*
     * Sdílení bez vybraného chatu (nabídka „Sdílet" v jiné aplikaci, odkaz `t.me/share`). Stav,
     * ne událost — viz [ShareRequests]: sdílet jde i do aplikace, která teprve naběhla nebo
     * visela na přihlášení. Výběr chatu NENÍ: ukáže se obyčejný seznam chatů a obsah nese čip
     * nahoře ([SharedContentStrip] v `ShellContent`). Jen jednou za sdílení (`arrivalShown`),
     * jinak by obnova aktivity zavřela, co uživatel mezitím otevřel.
     */
    val shareRequests = koinInject<ShareRequests>()
    val incomingShare by shareRequests.incoming.collectAsStateWithLifecycle()
    val shareArrival by shareRequests.arrival.collectAsStateWithLifecycle()

    LaunchedEffect(shareArrival) {
        val id = shareArrival ?: return@LaunchedEffect
        navigation.showChatList()
        shareRequests.arrivalShown(id)
    }

    // Sdílení na čipu vydrží den; aplikace v popředí může běžet déle, než se proces restartuje.
    LifecycleStartEffect(shareRequests) {
        shareRequests.dropExpired()
        onStopOrDispose { }
    }

    /*
     * Direct Share: chat je vybraný už v systémové nabídce, takže se místo výběru otevře
     * potvrzení („Komu: …" s náhledem a popiskem). Klíčem je id sdílení i chat — dvě sdílení
     * po sobě do téhož chatu jsou tatáž obrazovka, do jiného ne.
     */
    // Zástupce může přežít odhlášení svého účtu; sdílení do něj nemá kam dojít.
    val orphanedShare = incomingShare?.takeIf { share -> share.targetSlot?.let { accounts.find(it) == null } == true }
    LaunchedEffect(orphanedShare?.id) {
        orphanedShare?.let { shareRequests.discard(it.id) }
    }

    val confirmShare = incomingShare?.takeIf { it.awaitingConfirmation && it !== orphanedShare }
    val confirmShareKey = confirmShare?.let { it.id to it.targetChatId }

    LaunchedEffect(confirmShareKey) {
        val chatId = confirmShare?.targetChatId ?: return@LaunchedEffect
        // Sdílení do chatu jiného účtu vyřídí shell toho účtu, jako otevření chatu výš.
        val target = confirmShare.targetSlot ?: slot
        if (target != slot && !shellSettings.chatListAllAccounts.value) {
            accounts.setDefault(target)
            return@LaunchedEffect
        }
        navigation.openShareTo(target, chatId)
    }

    /*
     * Odhlášený účet: jeho routy ze zásobníků pryč. Ve společném seznamu v nich můžou ležet chaty
     * jiného účtu než shellu, a ty by po odhlášení zůstaly prázdné (`inRouteAccount` je nesloží).
     */
    val signedIn by accounts.all.collectAsStateWithLifecycle()
    LaunchedEffect(signedIn) {
        val slots = signedIn.map { it.slot }.toSet()
        listOf(ChatsRoute, SettingsRoute).forEach { section ->
            navigation.stack(section).removeAll { it is AccountRoute && it.slot !in slots }
        }
        // Odhlášený z vlastních Nastavení: Nastavení zůstanou otevřená, za účet shellu.
        if (navigation.settingsAccount.let { it != null && it !in slots }) navigation.selectSettingsAccount(slot)
    }

    // Výška pruhu hovoru / videochatu i se stavovou lištou; 0 = pruh není. Naráz je jen jeden
    // (pruh videochatu hovoru ve dvou ustoupí), max je pojistka pro okamžik výměny.
    var callBarHeight by remember { mutableIntStateOf(0) }
    var videoChatBarHeight by remember { mutableIntStateOf(0) }
    val topBarHeight = maxOf(callBarHeight, videoChatBarHeight)
    val density = LocalDensity.current
    Box(modifier.fillMaxSize()) {
        ShellContent(
            navigation = navigation,
            entryDecorators = entryDecorators,
            sharedContent = incomingShare?.takeIf { it.carried },
            shareRequests = shareRequests,
            // Pruh hovoru i videochatu obsah odsune, ne překryje: ležel by přes hlavičku
            // obrazovky i se šipkou zpět a během hovoru by aplikace nešla ovládat. Stavovou
            // lištu má pruh nad sebou, obsah ji proto dostane jako spotřebovanou (jinak
            // dvojitá mezera).
            // Je to kořen shellu, ne položka NavDisplay — měnící se hodnota tu uzel neodpojí
            // (viz Gotchas o insetech v CLAUDE.md).
            modifier = Modifier.fillMaxSize().then(
                if (topBarHeight > 0) {
                    Modifier
                        .consumeWindowInsets(WindowInsets.statusBars)
                        .padding(top = with(density) { topBarHeight.toDp() })
                } else {
                    Modifier
                },
            ),
        )
        // Probíhající hovor nad vším — přes celou obrazovku, nebo zmenšený do pruhu nahoře.
        // Hovor může patřit jinému účtu než shellu; je jen jeden naráz.
        CallAccountScope { CallOverlay(Modifier.align(Alignment.TopCenter), onBarHeight = { callBarHeight = it }) }
        // Videochat, ze kterého uživatel odešel jen z obrazovky — pruh na stejném místě. Může
        // patřit jinému účtu než shellu; běží nejvýš jeden.
        VideoChatAccountScope {
            VideoChatOverlay(
                onOpen = { chatSlot, chatId, groupCallId -> navigation.openVideoChat(chatSlot, chatId, groupCallId) },
                modifier = Modifier.align(Alignment.TopCenter).onSizeChanged { videoChatBarHeight = it.height },
            )
        }
        // Hodnocení po hovoru, o které server požádal; až obrazovka hovoru zmizí.
        CallAccountScope { CallRatingHost() }
        // „Zavolat zpět" z notifikace o zmeškaném hovoru; vytáčí z účtu notifikace.
        CallBackHost()
    }
}

/**
 * Vlastní navigační plocha.
 *
 * Rozvržení panelů se počítá ze šířky **content-oblasti** (`BoxWithConstraints`), ne z okna —
 * scéna má rozhodovat podle místa, které opravdu dostane.
 */
@Composable
private fun ShellContent(
    navigation: AppNavigation,
    entryDecorators: List<NavEntryDecorator<NavKey>>,
    /** Sdílení bez vybraného chatu, které nese čip nahoře; `null`, když žádné není. */
    sharedContent: SharedContent?,
    shareRequests: ShareRequests,
    modifier: Modifier = Modifier,
) {
    val slot = LocalAccount.current.slot
    val accounts = koinInject<Accounts>()
    // Levý okraj plochy scény v okně (px): meze pantu jsou v souřadnicích okna (`rememberBookHinge`).
    var shellLeft by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(modifier.onGloballyPositioned { shellLeft = it.positionInWindow().x }) {
        val base = contentPaneScaffoldDirective(maxWidth, maxHeight)
        val wide = maxWidth >= TWO_PANE_MIN_WIDTH

        val chatsStack = navigation.stack(ChatsRoute)
        val settingsStack = navigation.stack(SettingsRoute)

        /*
         * V dvoupanelu je v Nastavení vždycky otevřená nějaká sekce.
         *
         * Placeholder („vyber sekci") by tu byl k ničemu: prázdný panel vedle dvou řádků vypadá
         * jako nedodělek.
         *
         * Sekce se do zásobníku ZAPISUJE ([AppNavigation.ensureSettingsSection]) — zpět musí
         * odebírat položky, které v zásobníku opravdu jsou. Efekt stojí tady, v shellu, a ptá se
         * na vybranou sekci: dřív byl v obrazovce seznamu sekcí a když ta ještě dobíhala
         * odchodovou animací, přidal sekci nastavení do zásobníku, který už patřil Chatům.
         * Velikost zásobníku je v klíči kvůli ťuknutí na už vybrané Nastavení (návrat na kořen).
         *
         * Než efekt doběhne, sekce se pro kreslení jen dopočítá — jinak by na jeden snímek
         * problikl seznam sekcí přes celou šířku.
         */
        LaunchedEffect(wide, navigation.section, settingsStack.size) {
            if (wide && navigation.section == SettingsRoute) navigation.ensureSettingsSection()
        }
        /*
         * Sheety navrchu ([SheetRoute], `SheetSceneStrategy`) se kreslí NAD scénou ze zbytku
         * zásobníku, takže pravidla o panelech, sekci Nastavení a čipu sdílení se počítají
         * bez nich — jako by tam nebyly. Ke kreslení se přidají zpátky navrch. Sheet uprostřed
         * (obrazovka položená nad otevřený sheet) se nekreslí vůbec a efekt ho ze zásobníku
         * odklidí — stejný vzor jako sekce Nastavení níž: kreslí se rovnou opravený.
         */
        val sheetBuried = settingsStack.hasBuriedSheet() || chatsStack.hasBuriedSheet()
        LaunchedEffect(sheetBuried) { if (sheetBuried) navigation.dropBuriedSheets() }
        val settingsBase = settingsStack.withoutSheets()
        val settingsSheets = settingsStack.trailingSheets()
        val settingsDisplayed: List<NavKey> =
            if (wide && settingsBase.lastOrNull() == SettingsRoute) {
                settingsBase + SettingsSectionRoute(SettingsSection.entries.first())
            } else {
                settingsBase
            }

        /*
         * Na široké ploše jsou dva panely VŽDYCKY, i bez otevřeného chatu — vpravo je pak
         * placeholder (`ConversationPlaceholder`). Dřív dostal seznam bez konverzace celou
         * šířku: vyhledávací pilulka s pevnou maximální šířkou v něm visela a řádky chatů se
         * natáhly přes celý rozložený Fold. Otevření chatu tak navíc nemění rozvržení, jen obsah
         * pravého panelu.
         */
        /*
         * Výjimka: seznam, ze kterého není co vybrat. Prázdný archiv (nebo prázdný hlavní
         * seznam) vedle placeholderu „vyber chat vlevo" by byly dva prázdné stavy vedle sebe
         * a ten pravý by radil něco, co udělat nejde. Scéna proto přejde na jeden panel
         * a prázdný stav seznamu dostane celou plochu. Počítá se jen se seznamem, který je
         * vidět (poslední list panel), a jen bez otevřené konverzace. Načítání prázdné není —
         * jinak by se rozvržení přepínalo tam a zpátky, než seznam dorazí.
         */
        val chatRepository = koinInject<ChatRepository>()
        val shownFolder = chatsStack.shownChatFolder()
        val shownList by remember(shownFolder) { chatRepository.chats(shownFolder) }.collectAsStateWithLifecycle()
        // Otevřená konverzace se hledá jen v TÉ větvi, jejíž seznam je vidět — viz hasOpenConversation.
        val nothingToPick = navigation.section == ChatsRoute &&
            !chatsStack.hasOpenConversation(shownFolder) &&
            (shownList as? ChatListState.Ready)?.chats?.isEmpty() == true

        val twoPane = wide && !nothingToPick

        // Chaty na široké ploše kreslí vlastní scéna (`PaneScene.kt`), ne třípanel z knihovny.
        val sideBesideList = maxWidth >= THREE_PANE_MIN_WIDTH

        /*
         * Zavření obrazovky „Komu: …" (Direct Share) vrací do aplikace, ze které se sdílelo, ne
         * do Plume: chat byl vybraný už v systémové nabídce, takže tu uživatel nic jiného
         * nedělal. Obrazovka se napřed odebere, aby příští otevření Plume začalo tam, kde bylo
         * před sdílením. Sdílení bez chatu (čip) tohle nemá — zpět je tam obyčejná navigace.
         */
        val returnToCaller = rememberReturnToCaller()
        val closeShare = {
            chatsStack.removeAll { it is ShareToChatRoute }
            returnToCaller()
        }
        /*
         * Role panelu se čte z metadat položky (`Panes`), a ty zná jen poskytovatel položek.
         * Ptá se na ni i on sám (seznam chatů: je konverzace vidět?), proto odkaz přes proměnnou.
         * Šířky panelů v metadatech nejsou: Chaty rozvrhuje scéna Chatů (`PaneSceneLayout`).
         */
        lateinit var entryProvider: (NavKey) -> NavEntry<NavKey>
        val paneOf: (NavKey) -> PaneInfo? = { entryProvider(it).paneInfo }
        entryProvider = shellEntryProvider(
            chatsStack = chatsStack,
            settingsStack = settingsStack,
            selectedSettingsSection = settingsDisplayed.filterIsInstance<SettingsSectionRoute>()
                .lastOrNull()?.section,
            wide = wide,
            twoPane = twoPane,
            paneOf = paneOf,
            closeShare = closeShare,
            navigation = navigation,
        ).inRouteAccount(accounts)

        /*
         * Profil ve třetím panelu patří ke konverzaci pod sebou. Otevře-li se nad ním jiná
         * konverzace (jiný chat ze seznamu, zmínka, „Napsat zprávu" členovi skupiny), panel
         * zůstane otevřený a přejde na profil té nové (`followProfile`) — scéna by jinak nechala
         * starý profil vedle cizího chatu. Stejný vzor jako sekce Nastavení výš: efekt zásobník
         * opraví, kreslí se rovnou opravený. Na telefonu ne: tam je profil pod konverzací
         * obyčejná historie a zpět se do něj vrací.
         */
        val chatsBase = chatsStack.withoutSheets()
        val chatsSheets = chatsStack.trailingSheets()
        val chatsDisplayed: List<NavKey> = if (wide) chatsBase.withProfileFollowing(paneOf) else chatsBase
        val profileMoved = chatsDisplayed !== chatsBase
        LaunchedEffect(profileMoved) {
            if (profileMoved) chatsStack.followProfile(paneOf)
        }

        /*
         * Tři panely vedle sebe (seznam | detail | boční sloupec) jen s boční položkou navrchu
         * a od THREE_PANE_MIN_WIDTH; pod ní boční sloupec seznam vytlačí (`PaneScene`). Rozhoduje
         * poslední položka s rolí — obrazovka přes celou plochu (prohlížeč nad profilem) roli nemá.
         * Platí pro zásobník vybrané sekce aplikace: v Chatech profil, v Nastavení podstránka sekce.
         */
        val shownStack = if (navigation.section == SettingsRoute) settingsDisplayed else chatsDisplayed
        val extraShown = shownStack.lastOrNull { paneOf(it) != null }?.let(paneOf)?.role == PaneRole.Extra
        val threePane = twoPane && extraShown && maxWidth >= THREE_PANE_MIN_WIDTH

        /*
         * Pant v pozici kniha (napůl otevřená skládačka, svislý ohyb): hranice dvou viditelných
         * sloupců leží na něm, ať přes pant nevede seznam ani karta. Seznam | detail: seznam končí
         * u levého okraje pantu. Detail | boční sloupec (seznam ustoupil): boční sloupec začíná za
         * pantem. Se třemi sloupci se pant neřeší — nevešly by se. Táhla v pozici kniha nejsou,
         * hranici by z pantu odtáhla. Dřív to dělal knihovní scaffold podle `excludedBounds`.
         */
        val density = LocalDensity.current
        val bookHinge = rememberBookHinge()?.let { hinge ->
            with(density) { (hinge.left - shellLeft).toDp()..(hinge.right - shellLeft).toDp() }
        }?.takeIf { twoPane && !threePane && it.start > 0.dp && it.endInclusive < maxWidth }
        val hingeGap = bookHinge?.let { it.endInclusive - it.start } ?: 0.dp
        // Boční sloupec za pantem: od pravého okraje pantu do kraje plochy.
        val sideBeyondHinge = bookHinge?.let { maxWidth - it.endInclusive }

        /*
         * Táhlo jen mezi HLAVNÍM seznamem chatů a konverzací. Archiv, nová zpráva a Nastavení
         * mají svou výchozí šířku: sbalený archiv by byl jen sloupec avatarů bez vysvětlení,
         * co je to za seznam. Šířku seznamu i profilu dostává scéna Chatů (`PaneSceneLayout`).
         */
        val listExpansion = rememberListPaneExpansion()
        // Pilulka ↔ pole hledání (`SearchMorph`): kde stála pilulka, a návrat z hledání.
        val searchMorph = remember { SearchMorph() }
        // Hledání je seznam chatů v jiné podobě (`docs/navrh-hledani.md`): táhlo i šířka platí
        // dál, jinak by panel při otevření hledání skočil na výchozí šířku.
        val shownListRoute = chatsDisplayed.lastOrNull { paneOf(it)?.role == PaneRole.List }
        val searchShown = navigation.section == ChatsRoute && shownListRoute is ChatSearchRoute
        val mainListShown = navigation.section == ChatsRoute && (shownListRoute == ChatsRoute || searchShown)
        // Táhlo seznamu je vlastní (`rememberListPaneResize`), i ve dvou panelech: Chaty kreslí
        // scéna Chatů, knihovní táhlo tam není. Bez bočního sloupce vedle seznamu zbývá jen konverzace.
        val listResize = rememberListPaneResize(
            listExpansion,
            base.defaultPanePreferredWidth,
            maxWidth,
            reserve = RESERVE_BESIDE_LIST.takeIf { !threePane },
        )
        // Seznam je vidět, dokud ho boční sloupec pod THREE_PANE_MIN_WIDTH nevytlačí.
        val sceneListShown = twoPane && mainListShown && (!extraShown || threePane)
        val listResizeShown = listResize.resize.takeIf { sceneListShown && bookHinge == null }
        val expandList: () -> Unit = { listResize.settleTo(listExpansion.expandedAnchor) }
        // Hledání ve sbaleném sloupci (zkratka, nabídka, hashtag) by bylo nečitelné: panel se rozbalí.
        LaunchedEffect(searchShown, twoPane) {
            if (searchShown && twoPane && listExpansion.anchor == ListPaneAnchor.Collapsed) expandList()
        }
        /*
         * Tlačítko a zkratka sbalení: jen u hlavního seznamu vedle konverzace, ne v hledání (to
         * seznam rozbaluje samo). Dojede táhlo seznamu jako po puštění.
         */
        val listAnchor = listResize.anchor
        val listToggle = if (twoPane && mainListShown && !searchShown) {
            ListPaneToggle {
                val target = if (listAnchor == ListPaneAnchor.Collapsed) listExpansion.expandedAnchor else ListPaneAnchor.Collapsed
                listResize.settleTo(target)
            }
        } else {
            null
        }

        /*
         * Co stojí vedle karty (`PaneCard`): seznam vlevo, profil vpravo. Pod THREE_PANE_MIN_WIDTH
         * profil seznam vytlačí a karta začíná u kraje okna. Bere se zásobník sekce, která je
         * vidět — Nastavení mají vlastní (podstránka sekce je tam třetí panel).
         */
        val extraBeside = twoPane && extraShown
        val paneNeighbours = PaneNeighbours(
            listBeside = twoPane && (!extraBeside || threePane),
            extraBeside = extraBeside,
            // Nezávisle na tom, jestli je profil otevřený: zavíraný odjíždí ještě jako karta.
            extraCard = navigation.section == ChatsRoute,
        )

        /*
         * Šířka profilu vedle konverzace: táhlo v kartě profilu (`ProfilePaneResize`), dva
         * i tři panely; dostává ji scéna Chatů. Za tahu platí šířka tahu, po puštění kotva.
         */
        val profileBeside = navigation.section == ChatsRoute && extraBeside
        val profileResize = rememberProfilePaneResize(
            defaultWidth = base.defaultPanePreferredWidth,
            total = maxWidth,
            listWidth = listResize.width.takeIf { threePane && mainListShown } ?: base.defaultPanePreferredWidth.takeIf { threePane },
        )
        // Za tahu vlastním táhlem a za jeho dojezdu řídí pohyb táhlo, ne pružina scény (`DraggedWidth`).
        val instantPaneBounds = (listResizeShown != null && listResize.resizing) || (profileBeside && profileResize.resizing)
        // Čí karta hlásí polohu táhlům: jen to, co je v Chatech opravdu vidět (`LocalPaneResizeOwners`).
        val paneResizeOwners = setOfNotNull(
            chatsDisplayed.shownExtras(paneOf).lastOrNull()?.takeIf { profileBeside },
            chatsDisplayed.lastOrNull { paneOf(it)?.role == PaneRole.List }?.takeIf { listResizeShown != null },
        ).mapTo(HashSet()) { entryProvider(it).contentKey }

        ShellShortcuts(navigation = navigation, chatsStack = chatsStack, twoPane = twoPane, listToggle = listToggle)
        LaunchedEffect(navigation.section) { navigation.closeSheetsOutside(navigation.section) }

        // Široká plocha se hlásí dolů: obrazovky podle ní poznají, že se nevyměňují,
        // a sdílený prvek nezaloží — viz LocalPanesSideBySide.
        // Id Uložených zpráv pro všechno, co kreslí chat (název, záložka místo fotky).
        val savedMessagesChatId by chatRepository.savedMessagesChatId.collectAsStateWithLifecycle()

        // Plocha okna: leží na ní seznam a vedle něj karta (`PaneCard`).
        if (wide) Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.surfaceContainer))

        /*
         * Čip „Sdílíte: …" nahoře: nad seznamem, archivem, konverzací i profilem, ne nad
         * obrazovkou přes celou plochu (prohlížeč) ani v Nastavení. „Vložit sem" jen tam, kde je
         * vidět konverzace. Pruh zabírá vlastní místo a obsahu pod ním se horní inset zkonzumuje
         * — po celou dobu, kdy je pruh ve stromu, i během animace (viz [SharedContentStrip]).
         */
        val chipShown = sharedContent != null &&
            navigation.section == ChatsRoute &&
            chatsDisplayed.showsShareChip(paneOf)
        val chipState = remember { MutableTransitionState(false) }
        chipState.targetState = chipShown
        val chipPresent = chipState.currentState || chipState.targetState
        val topInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top)

        Column(Modifier.fillMaxSize()) {
            if (chipPresent) {
                SharedContentStrip(
                    visibleState = chipState,
                    content = sharedContent,
                    insertChat = chatsDisplayed.shareInsertChat(paneOf, sideBySide = twoPane),
                    onInsert = { chat -> shareRequests.choose(chat.slot, chat.chatId) },
                    onDiscard = shareRequests::discard,
                    // Na široké ploše leží pruh na ploše okna, na telefonu nad obrazovkou jako lišta.
                    background = if (wide) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer,
                )
            }
            val paneBand = rememberPaneBand()
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .then(if (chipPresent) Modifier.consumeWindowInsets(topInsets) else Modifier),
            ) {
                CompositionLocalProvider(
                    LocalPanesSideBySide provides wide,
                    LocalPaneNeighbours provides paneNeighbours,
                    LocalSavedMessagesChatId provides savedMessagesChatId,
                    // I ve třech panelech: zvolená kotva tam určuje šířku seznamu, takže rozbalení zabere i bez táhla.
                    LocalExpandListPane provides expandList.takeIf { twoPane && mainListShown },
                    LocalSearchMorph provides searchMorph,
                    LocalListPaneToggle provides listToggle,
                    LocalProfilePaneResize provides profileResize.resize.takeIf { profileBeside && bookHinge == null },
                    LocalListPaneResize provides listResizeShown,
                    LocalPaneResizeOwners provides paneResizeOwners,
                    // Jeden pás hlavičky přes konverzaci a boční panel (akce konverzace nad panelem).
                    LocalPaneBand provides paneBand,
                    // Volba z hledání v Nastavení, na kterou se sekce doscrolluje.
                    LocalHighlightTarget provides navigation.settingsHighlight,
                ) {
                    val paneCard = rememberPaneCardDecorator()
                    val decorators = remember(entryDecorators, paneCard) { entryDecorators + paneCard }
                    /*
                     * Položky Chatů se staví samy, ne přes `rememberDecoratedNavEntries(zásobník, …)`:
                     * ta si je pamatuje jen podle klíčů, a šířka seznamu ve třech panelech je v jeho
                     * METADATECH — po změně kotvy by zůstala stará.
                     */
                    // Odjezd bočního sloupce drží scéna panelů sama (`PaneScene`).
                    val chatsDrawn = chatsDisplayed + chatsSheets
                    val settingsDrawn = settingsDisplayed + settingsSheets
                    val chatsEntries = remember(chatsDrawn.toList()) { chatsDrawn.map(entryProvider) }
                    /*
                     * Položky se dekorují pro KAŽDOU sekci, i tu, která není vidět. Zásobník, který se
                     * zrovna nedekoruje, by pro Nav3 vypadal jako odebraný a jeho ViewModely by se zrušily.
                     */
                    val entriesBySection = mapOf<TopLevelRoute, List<NavEntry<NavKey>>>(
                        ChatsRoute to rememberDecoratedNavEntries(chatsEntries, decorators),
                        SettingsRoute to rememberDecoratedNavEntries(settingsDrawn, decorators, entryProvider.inSettingsAccount(navigation)),
                    )

                    val transitions = rememberNavTransitions(chatContainer = !wide)
                    NavDisplay(
                        entries = navigation.visibleSections.flatMap { entriesBySection.getValue(it) },
                        transitionSpec = transitions.forward(),
                        popTransitionSpec = transitions.pop(),
                        predictivePopTransitionSpec = transitions.predictivePop(),
                        sceneDecoratorStrategies = remember { listOf(PredictiveBackCorners()) },
                        onBack = {
                            // Zpět z „Komu: …" je totéž co ✕ — vrátit uživatele tam, odkud sdílel.
                            if (chatsStack.lastOrNull() is ShareToChatRoute) closeShare() else navigation.goBack()
                        },
                        sceneStrategies = listOf(
                            // Sheet navrchu se kreslí nad scénou, kterou z položek pod ním spočítá list-detail.
                            remember { SheetSceneStrategy() },
                            // Chaty, archiv i Nastavení na široké ploše kreslí scéna panelů; na telefonu
                            // vrací null a NavDisplay vyměňuje obrazovky (`SinglePaneScene`).
                            PaneSceneStrategy { scene ->
                                when {
                                    !wide -> null
                                    scene == SETTINGS_SCENE -> PaneSceneSpec(
                                        // Seznam sekcí a podstránka mají výchozí šířku panelu, bez táhla.
                                        layout = PaneSceneLayout(
                                            twoPane = true,
                                            sideBesideList = sideBesideList,
                                            listWidth = bookHinge?.start ?: base.defaultPanePreferredWidth,
                                            sideWidth = sideBeyondHinge ?: base.defaultPanePreferredWidth,
                                            instant = false,
                                            hingeGap = hingeGap,
                                        ),
                                        // Sekce je v širokém Nastavení otevřená vždycky (`ensureSettingsSection`).
                                        detailPlaceholder = null,
                                        conversationActions = false,
                                    )
                                    else -> PaneSceneSpec(
                                        layout = PaneSceneLayout(
                                            twoPane = twoPane,
                                            sideBesideList = sideBesideList,
                                            // Archiv a ostatní seznamy táhlo nemají, stojí na výchozí šířce.
                                            listWidth = bookHinge?.start
                                                ?: if (mainListShown) listResize.width else base.defaultPanePreferredWidth,
                                            sideWidth = sideBeyondHinge
                                                ?: (profileResize.width + PROFILE_CARD_MARGINS),
                                            instant = instantPaneBounds,
                                            hingeGap = hingeGap,
                                        ),
                                        detailPlaceholder = ChatDetailPlaceholder,
                                        conversationActions = true,
                                    )
                                }
                            },
                        ),
                    )
                    // Vlastní táhla nad panely (seznam ve třech panelech, profil) — viz `PaneResize`.
                    PaneHandleOverlay(listOfNotNull(listResizeShown, profileResize.resize.takeIf { profileBeside && bookHinge == null }))
                }
            }
        }

        /*
         * Odkaz zvenčí (`t.me/…` z jiné aplikace, naskenovaný QR kód). Nad celým shellem: přijít
         * může nad kteroukoli obrazovkou a sheet pozvánky nebo hláška nepatří žádné z nich.
         */
        // Čtečka Instant View z náhledu odkazu: konverzace požádá, shell přidá obrazovku nad ni.
        val instantViews = koinInject<InstantViewRequests>()
        val instantView by instantViews.request.collectAsStateWithLifecycle()
        LaunchedEffect(instantView) {
            val request = instantView ?: return@LaunchedEffect
            instantViews.consume(request)
            navigation.stack(ChatsRoute).add(InstantViewRoute(slot, request.url))
        }

        // Za každý účet: zvolí-li uživatel u pozvánky jiný účet, vyřídí ji ViewModel z jeho
        // kontejneru. Odkaz bez účtu (zvenčí) bere výchozí účet, tedy tenhle shell.
        val signedIn by accounts.all.collectAsStateWithLifecycle()
        signedIn.forEach { session ->
            key(session.slot) {
                val host: @Composable () -> Unit = {
                    ExternalLinkHost(
                        viewModel = koinViewModel(),
                        accepts = { request -> request.slot == session.slot || (request.slot == null && session.slot == slot) },
                        onNavigate = { destination -> navigation.openExternal(session.slot, destination, twoPane) },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
                if (session.slot == slot) host() else AccountScope(session) { AccountViewModels(session.slot, host) }
            }
        }
        // Limit skupin a kanálů: přijít může ze vstupu i založení kdekoli, sheet patří nad vše.
        ChannelLimitHost()
    }
}

/**
 * Obrazovky obou sekcí. Každá navigace píše do zásobníku SVÉ sekce ([chatsStack],
 * [settingsStack]), ne do toho vybraného — obrazovka může být zrovna na odchodu.
 */
private fun shellEntryProvider(
    chatsStack: MutableList<NavKey>,
    settingsStack: MutableList<NavKey>,
    selectedSettingsSection: SettingsSection?,
    wide: Boolean,
    twoPane: Boolean,
    paneOf: (NavKey) -> PaneInfo?,
    closeShare: () -> Unit,
    navigation: AppNavigation,
): (NavKey) -> NavEntry<NavKey> = entryProvider {
    // Všechny obrazovky mají `@ShellEntry` ve `features` (vygenerované, viz `ChatsEntries.kt`
    // a `SettingsEntries.kt`).
    chatsEntries(ShellChatsEntryScope(chatsStack, settingsStack, navigation, twoPane = twoPane, wide = wide, closeShare = closeShare, paneOf = paneOf))
    settingsEntries(ShellSettingsEntryScope(settingsStack, navigation, twoPane = twoPane, selectedSection = selectedSettingsSection))
}

/** Pravý panel Chatů bez otevřeného chatu („vyber chat vlevo") pro scénu Chatů. */
private val ChatDetailPlaceholder: @Composable () -> Unit = {
    PaneCard(PaneRole.Detail, ownSurface = true, headerOutside = true) { ConversationPlaceholder() }
}

