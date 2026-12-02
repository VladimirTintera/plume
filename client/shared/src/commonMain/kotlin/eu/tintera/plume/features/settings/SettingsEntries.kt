package eu.tintera.plume.features.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eu.tintera.plume.core.accounts.LocalAccount
import eu.tintera.plume.core.adaptive.listPaneInsets
import eu.tintera.plume.core.navigation.AccountPrivacyRoute
import eu.tintera.plume.core.navigation.AiPlaygroundRoute
import eu.tintera.plume.core.navigation.AppLockRoute
import eu.tintera.plume.core.navigation.BlockSenderRoute
import eu.tintera.plume.core.navigation.BlockedSendersRoute
import eu.tintera.plume.core.navigation.ChangePhoneRoute
import eu.tintera.plume.core.navigation.ChatFolderEditRoute
import eu.tintera.plume.core.navigation.ChatFoldersRoute
import eu.tintera.plume.core.navigation.DeleteAccountRoute
import eu.tintera.plume.core.navigation.EditProfileRoute
import eu.tintera.plume.core.navigation.EmojiSetsRoute
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.EntryScene
import eu.tintera.plume.core.navigation.EntryWidth
import eu.tintera.plume.core.navigation.LicensesRoute
import eu.tintera.plume.core.navigation.LoginEmailRoute
import eu.tintera.plume.core.navigation.MediaRoute
import eu.tintera.plume.core.navigation.MyQrCodeRoute
import eu.tintera.plume.core.navigation.NetworkUsageRoute
import eu.tintera.plume.core.navigation.OwnedStickerSetRoute
import eu.tintera.plume.core.navigation.PasskeysRoute
import eu.tintera.plume.core.navigation.PrivacySettingRoute
import eu.tintera.plume.core.navigation.ProxySettingsRoute
import eu.tintera.plume.core.navigation.SettingsEntryScope
import eu.tintera.plume.core.navigation.SettingsRoute
import eu.tintera.plume.core.navigation.SettingsSectionRoute
import eu.tintera.plume.core.navigation.ShellEntry
import eu.tintera.plume.core.navigation.StickerComposerRoute
import eu.tintera.plume.core.navigation.StickerSetsRoute
import eu.tintera.plume.core.navigation.TextShortcutsRoute
import eu.tintera.plume.core.navigation.TwoStepRoute
import eu.tintera.plume.core.stickers.StickerMaker
import eu.tintera.plume.core.telegram.StickerSetKind
import eu.tintera.plume.core.ui.LocalPanesSideBySide
import org.koin.compose.getKoin
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/*
 * Nastavení jako chaty s profilem: seznam | sekce (detail) | podstránka sekce (extra). Od Large
 * tři panely, pod ním sekce s podstránkou a seznam se schová, na telefonu po jedné obrazovce.
 * Podstránky ze sekce se navzájem NAHRAZUJÍ ([SettingsEntryScope.openSubpage]); co se otevírá
 * z podstránky (jedno nastavení soukromí, úprava složky), se vrší nad ní a zpět vede po nich.
 */

@ShellEntry(pane = EntryPane.List, scene = EntryScene.Settings)
@Composable
internal fun SettingsEntryScope.SettingsEntry(route: SettingsRoute) {
    val slot = LocalAccount.current.slot
    SettingsScreen(
        selectedSection = selectedSection,
        accountSelected = accountSelected,
        // Otevření jiné sekce ji NAHRADÍ, nevrší se zásobník — stejně jako u konverzací. Úprava
        // profilu z karty účtu stojí na místě sekce, stejně tak.
        onSectionClick = { section -> replaceDetail(SettingsSectionRoute(section)) },
        onEditProfile = { replaceDetail(EditProfileRoute) },
        // Sem se chodí z menu účtu na každé šířce, takže šipka zpět do Chatů je vždycky. Zavírá
        // Nastavení celá — v dvoupanelu je sekce otevřená pořád.
        onBack = { closeSettings() },
        onOpenChat = { chatId -> openChat(slot, chatId) },
        onOpenSearchResult = { screens, highlight -> openSearchResult(screens, highlight) },
        searchResetKey = searchResetKey,
        onMyQrCode = { openSheet(MyQrCodeRoute) },
        onSelectAccount = { account -> selectAccount(account) },
        modifier = Modifier.listPaneInsets(twoPane),
    )
}

/**
 * Sekce: v dvoupanelu je seznam sekcí pořád vidět vedle, takže šipka zpět nemá kam vést; na
 * telefonu je sekce samostatná obrazovka a zpět se z ní chodí. Zpět ze sekce vede z Nastavení pryč
 * (`backLeavesScene`): v širokém okně se sekce otevírá sama a obyčejné zpět by ji hned vrátilo.
 */
@ShellEntry(pane = EntryPane.Detail, scene = EntryScene.Settings, width = EntryWidth.Reading, backLeavesScene = true)
@Composable
internal fun SettingsEntryScope.SettingsSectionEntry(route: SettingsSectionRoute) {
    val popSection: () -> Unit = { back(route) }
    SettingsSectionScreen(
        section = route.section,
        onBack = popSection.takeUnless { LocalPanesSideBySide.current },
        onOpenBlocked = { openSubpage(route, BlockedSendersRoute) },
        onOpenFolders = { openSubpage(route, ChatFoldersRoute) },
        onOpenStickerSets = { openSubpage(route, StickerSetsRoute) },
        onOpenEmojiSets = { openSubpage(route, EmojiSetsRoute) },
        onOpenTextShortcuts = { openSubpage(route, TextShortcutsRoute) },
        onOpenProxy = { openSubpage(route, ProxySettingsRoute) },
        onOpenAccountPrivacy = { openSubpage(route, AccountPrivacyRoute) },
        onOpenTwoStep = { openSubpage(route, TwoStepRoute) },
        onOpenLoginEmail = { openSubpage(route, LoginEmailRoute) },
        onOpenPasskeys = { openSubpage(route, PasskeysRoute) },
        onOpenNetworkUsage = { openSubpage(route, NetworkUsageRoute) },
        onOpenAppLock = { openSubpage(route, AppLockRoute) },
        onOpenAiPlayground = { openSubpage(route, AiPlaygroundRoute) },
        onOpenLicenses = { openSubpage(route, LicensesRoute) },
    )
}

/** Úprava profilu z karty účtu, místo sekce. V dvoupanelu bez šipky zpět (seznam je vedle). */
@ShellEntry(pane = EntryPane.Detail, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.EditProfileEntry(route: EditProfileRoute) {
    val slot = LocalAccount.current.slot
    val close: () -> Unit = { back(route) }
    EditProfileScreen(
        viewModel = koinViewModel(),
        onBack = close.takeUnless { LocalPanesSideBySide.current },
        // Prohlížeč se vrší nad Nastavení; zavírá se z toho zásobníku, ve kterém leží.
        onOpenPhotos = { userId -> push(MediaRoute(slot, userId, messageId = 0L, profilePhotos = true)) },
        onChangePhone = { openSubpage(route, ChangePhoneRoute) },
    )
}

/** Změna čísla nad úpravou profilu. */
@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.ChangePhoneEntry(route: ChangePhoneRoute) {
    ChangePhoneScreen(viewModel = koinViewModel(), onBack = { back(route) })
}

/** Soukromí účtu nad sekcí Soukromí, jedno nastavení s výjimkami nad ním. */
@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.AccountPrivacyEntry(route: AccountPrivacyRoute) {
    AccountPrivacyScreen(
        viewModel = koinViewModel(),
        onBack = { back(route) },
        onOpen = { setting -> open(PrivacySettingRoute(setting)) },
        onDeleteAccount = { open(DeleteAccountRoute) },
    )
}

@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.PrivacySettingEntry(route: PrivacySettingRoute) {
    PrivacySettingScreen(
        viewModel = koinViewModel(key = "privacy-${route.setting}", parameters = { parametersOf(route.setting) }),
        onBack = { back(route) },
    )
}

@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.DeleteAccountEntry(route: DeleteAccountRoute) {
    DeleteAccountScreen(viewModel = koinViewModel(), onBack = { back(route) })
}

/** Seznam blokovaných nad sekcí Soukromí; výběr k zablokování nad ním. */
@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.BlockedSendersEntry(route: BlockedSendersRoute) {
    BlockedSendersScreen(viewModel = koinViewModel(), onBack = { back(route) }, onBlockUser = { open(BlockSenderRoute) })
}

@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.BlockSenderEntry(route: BlockSenderRoute) {
    BlockSenderScreen(viewModel = koinViewModel(), onBack = { back(route) })
}

/** Dvoufázové ověření nad sekcí Soukromí. */
@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.TwoStepEntry(route: TwoStepRoute) {
    TwoStepScreen(viewModel = koinViewModel(), onBack = { back(route) })
}

/** Přihlašovací e-mail nad sekcí Soukromí. */
@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.LoginEmailEntry(route: LoginEmailRoute) {
    LoginEmailScreen(viewModel = koinViewModel(), onBack = { back(route) })
}

/** Přístupové klíče nad sekcí Soukromí. */
@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.PasskeysEntry(route: PasskeysRoute) {
    PasskeysScreen(viewModel = koinViewModel(), onBack = { back(route) })
}

/** Zámek aplikace nad sekcí Soukromí. */
@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.AppLockEntry(route: AppLockRoute) {
    AppLockScreen(viewModel = koinViewModel(), onBack = { back(route) })
}

/** Přenesená data nad sekcí Úložiště. */
@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.NetworkUsageEntry(route: NetworkUsageRoute) {
    NetworkUsageScreen(viewModel = koinViewModel(), onBack = { back(route) })
}

/** Licence knihoven nad sekcí O aplikaci. */
@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.LicensesEntry(route: LicensesRoute) {
    LicensesScreen(onBack = { back(route) })
}

/** Složky chatů nad sekcí Chaty; editor složky nad nimi. */
@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.ChatFoldersEntry(route: ChatFoldersRoute) {
    val slot = LocalAccount.current.slot
    ChatFoldersScreen(viewModel = koinViewModel(), onBack = { back(route) }, onEdit = { id -> open(ChatFolderEditRoute(slot, id)) })
}

@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.ChatFolderEditEntry(route: ChatFolderEditRoute) {
    ChatFolderEditScreen(
        viewModel = koinViewModel(key = "chat-folder-${route.folderId}", parameters = { parametersOf(route.folderId) }),
        onBack = { back(route) },
    )
}

/** Vlastní textové zkratky nad sekcí Chaty. */
@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.TextShortcutsEntry(route: TextShortcutsRoute) {
    TextShortcutsScreen(onBack = { back(route) })
}

/** Sady samolepek nad sekcí Chaty; samolepka z fotky jen kde jde vyrobit (Android). */
@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.StickerSetsEntry(route: StickerSetsRoute) {
    val slot = LocalAccount.current.slot
    val stickersCanBeMade = getKoin().getOrNull<StickerMaker>() != null
    StickerSetsScreen(
        kind = StickerSetKind.Stickers,
        viewModel = koinViewModel(key = "sticker-sets") { parametersOf(StickerSetKind.Stickers) },
        onBack = { back(route) },
        onCreateSticker = if (stickersCanBeMade) {
            { path, width, height -> push(StickerComposerRoute(slot, path, width, height)) }
        } else {
            null
        },
        onEditSet = { setId -> push(OwnedStickerSetRoute(slot, setId)) },
    )
}

/** Sady vlastních emoji: táž obrazovka jako samolepky, jiný seznam. */
@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.EmojiSetsEntry(route: EmojiSetsRoute) {
    StickerSetsScreen(
        kind = StickerSetKind.Emoji,
        viewModel = koinViewModel(key = "emoji-sets") { parametersOf(StickerSetKind.Emoji) },
        onBack = { back(route) },
    )
}
