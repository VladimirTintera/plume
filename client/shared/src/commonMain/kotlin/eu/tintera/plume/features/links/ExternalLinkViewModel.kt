package eu.tintera.plume.features.links

import eu.tintera.plume.resources.bot_invite_not_owner
import eu.tintera.plume.core.telegram.NotBotOwnerException
import eu.tintera.plume.resources.ton_wallet_unsupported
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.accounts.Accounts
import eu.tintera.plume.core.navigation.ChannelLimitRequests
import eu.tintera.plume.core.navigation.ContactOffers
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.navigation.BotStartRequests
import eu.tintera.plume.core.navigation.LinkOpenRequest
import eu.tintera.plume.core.navigation.LinkOpenRequests
import eu.tintera.plume.core.share.ShareRequests
import eu.tintera.plume.core.share.ShareTarget
import eu.tintera.plume.core.telegram.AppScreen
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.ContactLinkExpiredException
import eu.tintera.plume.core.telegram.isChannelLimit
import eu.tintera.plume.core.telegram.GuardDecision
import eu.tintera.plume.core.telegram.InternalLink
import eu.tintera.plume.core.telegram.JoinResult
import eu.tintera.plume.core.telegram.LinkUserNotFoundException
import eu.tintera.plume.core.telegram.LoginLinkKind
import eu.tintera.plume.core.telegram.ProxyRepository
import eu.tintera.plume.core.telegram.UnsupportedProxyException
import eu.tintera.plume.core.telegram.withoutLinkParameters
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.UrlOpener
import eu.tintera.plume.core.navigation.ChatTarget
import eu.tintera.plume.features.conversation.FolderInviteSheetState
import eu.tintera.plume.features.conversation.InviteSheetState
import eu.tintera.plume.features.conversation.WebAppRequest
import eu.tintera.plume.features.proxy.ProxyLinkFlow
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.contact_link_expired
import eu.tintera.plume.resources.conversation_join_failed
import eu.tintera.plume.resources.conversation_link_failed
import eu.tintera.plume.resources.conversation_link_user_not_found
import eu.tintera.plume.resources.folder_invite_added
import eu.tintera.plume.resources.folder_invite_failed
import eu.tintera.plume.resources.folder_invite_joined
import eu.tintera.plume.resources.invite_request_sent
import eu.tintera.plume.resources.join_guard_declined
import eu.tintera.plume.resources.proxy_unsupported
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource

/**
 * Odkaz na Telegram zvenčí ([LinkOpenRequests]): z jiné aplikace přes systém, nebo z čtečky
 * QR kódů. Totéž, co konverzace dělá s odkazem ve zprávě (`ConversationViewModel.openLink`),
 * jen bez konverzace kolem — co ukazuje konverzace nad sebou (náhled pozvánky, sada samolepek,
 * proxy, varování před přihlašovacím odkazem), ukazuje tady shell.
 *
 * Rozdíly proti odkazu ve zprávě:
 * - **Chat se otevře nad srovnaným zásobníkem**, jako z notifikace — odkaz zvenčí s tím, co
 *   bylo v Plume zrovna otevřené, nesouvisí. Odkaz z obrazovky, ke které se má jít zpátky
 *   ([LinkOpenRequest.over], úprava bota → BotFather), jde naopak nad ni.
 * - **Bot se z odkazu nikdy nespouští sám** (`autostart`), chat jen nabídne Start. Odkaz zvenčí
 *   mohl poslat kdokoli a uživatel ho v Plume ještě neviděl.
 * - **Neznámý webový odkaz jde VÝSLOVNĚ do prohlížeče** ([UrlOpener.openInBrowser]). Systém
 *   by ho jinak mohl vrátit zase Plume, protože Plume adresy `t.me` přijímá.
 * - **S víc účty se pozvánka, sdílená složka a mini aplikace zeptají, kterým účtem**
 *   ([actsAsAccount], [ExternalLinkState.accountChoice]); ostatní odkazy otevře tenhle účet.
 *   Zvolený jiný účet dostane odkaz znovu přes [LinkOpenRequests] se svým slotem — jeho
 *   ViewModel ho vyřídí ve svém kontejneru.
 */
class ExternalLinkViewModel(
    private val slot: AccountSlot,
    private val requests: LinkOpenRequests,
    private val chats: ChatRepository,
    private val shareRequests: ShareRequests,
    private val botStartRequests: BotStartRequests,
    private val urlOpener: UrlOpener,
    proxies: ProxyRepository,
    /** Kontaktní odkaz (QR kód): profil s „Přidat do kontaktů" jako hlavní akcí. */
    private val contactOffers: ContactOffers,
    /** Limit skupin a kanálů při vstupu: sheet s neaktivními k opuštění ukazuje shell. */
    private val channelLimit: ChannelLimitRequests,
    private val accounts: Accounts,
) : ViewModel() {

    private val logger = Logger.withTag("ExternalLink")

    val proxyLinkFlow = ProxyLinkFlow(viewModelScope, proxies)

    private val _state = MutableStateFlow(ExternalLinkState())
    val state: StateFlow<ExternalLinkState> = _state.asStateFlow()

    /**
     * Vyzvedne odkaz z [LinkOpenRequests] a otevře ho. Volá ho [ExternalLinkHost], ne `init`:
     * ViewModel žije v úložišti Activity i po odhlášení a odkaz musí počkat na přihlášený shell.
     */
    fun open(request: LinkOpenRequest) {
        requests.consume(request)
        viewModelScope.launch { resolve(request.url, ask = request.slot == null && severalAccounts(), over = request.over) }
    }

    private fun severalAccounts() = accounts.all.value.size > 1

    /**
     * [ask] = odkaz zvenčí s víc účty: u odkazu, který jedná za účet, se napřed zeptat kterým.
     * [over] = cíl jde nad to, co je otevřené ([LinkOpenRequest.over]).
     */
    private suspend fun resolve(url: String, ask: Boolean, over: Boolean) {
        chats.resolveLink(url)
            .onSuccess { link ->
                if (ask && link != null && link.actsAsAccount()) {
                    _state.update { it.copy(accountChoice = AccountChoice(url, link)) }
                } else {
                    handle(url, link, over)
                }
            }
            .onFailure { failure ->
                val message = when (failure) {
                    is LinkUserNotFoundException -> UiText(Res.string.conversation_link_user_not_found)
                    is ContactLinkExpiredException -> UiText(Res.string.contact_link_expired)
                    is UnsupportedProxyException -> UiText(Res.string.proxy_unsupported)
                    is NotBotOwnerException -> UiText(Res.string.bot_invite_not_owner)
                    else -> failure.reported(Res.string.conversation_link_failed)
                }
                _state.update { it.copy(message = message) }
            }
    }

    /**
     * Účet pro odkaz z [ExternalLinkState.accountChoice]: tenhle účet odkaz vyřídí hned (je už
     * rozparsovaný), jiný ho dostane znovu se svým slotem — náhled pozvánky i to, jestli je už
     * členem, se liší podle účtu, takže si ho rozparsuje sám.
     */
    fun chooseAccount(target: AccountSlot) {
        val choice = _state.value.accountChoice ?: return
        _state.update { it.copy(accountChoice = null) }
        if (target == slot) viewModelScope.launch { handle(choice.url, choice.link, over = false) } else requests.request(choice.url, target)
    }

    fun dismissAccountChoice() = _state.update { it.copy(accountChoice = null) }

    private suspend fun handle(url: String, link: InternalLink?, over: Boolean) {
        when (link) {
            // Druh, který Plume neumí (platby, dárky…): webový do prohlížeče, `tg://` nikam.
            null -> if (!url.isWebUrl() || !urlOpener.openInBrowser(url)) {
                // Adresa webu do logu nepatří (kód smí být i v cestě), u `tg:` je to jen druh odkazu.
                logger.w { "Odkaz neumíme otevřít: ${if (url.isWebUrl()) "web" else url.withoutLinkParameters()}" }
                _state.update { it.copy(message = UiText(Res.string.conversation_link_failed)) }
            }
            is InternalLink.Chat -> {
                link.draftText?.let { text ->
                    shareRequests.start(text, hasFiles = false, target = ShareTarget(slot, link.chatId, confirm = false))
                }
                if (link.offerContact) contactOffers.offer(link.chatId)
                navigate(over, ExternalDestination.Chat(chatTarget(link.chatId), profile = link.openProfile))
            }
            is InternalLink.Message ->
                navigate(over, ExternalDestination.Chat(ChatTarget(link.chatId, link.messageId, topicId = link.topicId)))
            // Sdílení bez vybraného chatu: obsah nese čip v shellu (viz ShareRequests).
            is InternalLink.ShareText -> shareRequests.start(link.text, hasFiles = false)
            is InternalLink.Proxy -> proxyLinkFlow.open(link.config)
            is InternalLink.Invite -> _state.update { it.copy(invite = InviteSheetState(link.link, link.preview)) }
            is InternalLink.FolderInvite -> _state.update {
                it.copy(folderInvite = FolderInviteSheetState(link.link, link.preview))
            }
            is InternalLink.StickerSet -> _state.update { it.copy(stickerSet = link.setId) }
            is InternalLink.WritingStyle -> _state.update { it.copy(writingStyle = link.name) }
            InternalLink.TonWallet -> _state.update { it.copy(message = UiText(Res.string.ton_wallet_unsupported)) }
            is InternalLink.BotStart -> {
                botStartRequests.request(link.chatId, link.parameter)
                navigate(over, ExternalDestination.Chat(ChatTarget(link.chatId)))
            }
            is InternalLink.BotPicker -> navigate(over, ExternalDestination.BotPicker(link))
            is InternalLink.MainWebApp -> navigate(over, 
                ExternalDestination.WebApp(
                    WebAppRequest(link.botUserId, url = "", launch = false, main = true, startParameter = link.startParameter),
                ),
            )
            is InternalLink.WebApp -> navigate(over, 
                ExternalDestination.WebApp(
                    WebAppRequest(
                        link.botUserId,
                        url = "",
                        launch = false,
                        startParameter = link.startParameter,
                        shortName = link.shortName,
                    ),
                ),
            )
            is InternalLink.Screen -> navigate(over, ExternalDestination.Screen(link.screen))
            is InternalLink.LoginWarning -> _state.update { it.copy(loginWarning = link.kind) }
            is InternalLink.DeepLinkInfo -> _state.update { it.copy(deepLinkInfo = link) }
            is InternalLink.Story -> navigate(over, ExternalDestination.Story(link.posterChatId, link.storyId))
        }
    }

    /** Skupina s tématy bez určeného tématu se otevře seznamem témat, jako ze seznamu chatů. */
    private suspend fun chatTarget(chatId: Long) = ChatTarget(chatId, forum = chats.opensAsTopics(chatId))

    /** [over] = cíl nad tím, co je otevřené ([LinkOpenRequest.over]); jinak nad srovnaný zásobník. */
    private fun navigate(over: Boolean, destination: ExternalDestination) {
        _state.update { it.copy(destination = destination, destinationOver = over) }
    }

    private fun navigate(destination: ExternalDestination) = navigate(over = false, destination)

    /** Shell cíl otevřel. */
    fun consumeDestination() = _state.update { it.copy(destination = null) }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    fun joinInvite() {
        val invite = _state.value.invite?.takeUnless { it.joining } ?: return
        _state.update { it.copy(invite = invite.copy(joining = true)) }
        viewModelScope.launch {
            chats.joinByInvite(invite.link)
                .onSuccess { result ->
                    when (result) {
                        is JoinResult.Joined -> {
                            _state.update { it.copy(invite = null) }
                            navigate(ExternalDestination.Chat(chatTarget(result.chatId)))
                        }
                        JoinResult.Requested ->
                            _state.update { it.copy(invite = null, message = UiText(Res.string.invite_request_sent)) }
                        JoinResult.Declined ->
                            _state.update { it.copy(invite = null, message = UiText(Res.string.join_guard_declined)) }
                        is JoinResult.GuardBot -> {
                            _state.update { it.copy(invite = null) }
                            awaitGuardBot(result)
                        }
                    }
                }
                .onFailure { failure ->
                    joinFailed(
                        failure,
                        fallback = Res.string.conversation_join_failed,
                        close = { it.copy(invite = null) },
                        retry = { it.copy(invite = it.invite?.copy(joining = false)) },
                    )
                }
        }
    }

    fun dismissInvite() = _state.update { it.copy(invite = null) }

    /**
     * Strážní bot schvaluje vstup: jako v konverzaci (`ConversationLinks.awaitGuardBot`), jen
     * schválený chat se otevře nad srovnaným zásobníkem. Mini aplikace pod ním nezůstane —
     * zavře se sama, jakmile bot rozhodne.
     */
    private fun awaitGuardBot(guard: JoinResult.GuardBot) {
        navigate(ExternalDestination.WebApp(WebAppRequest(guard.botUserId, url = "", launch = false, guardQueryId = guard.queryId)))
        viewModelScope.launch {
            when (val decision = chats.awaitGuardDecision(guard.queryId)) {
                is GuardDecision.Approved -> navigate(ExternalDestination.Chat(chatTarget(decision.chatId)))
                GuardDecision.Declined -> _state.update { it.copy(message = UiText(Res.string.join_guard_declined)) }
                GuardDecision.Queued -> _state.update { it.copy(message = UiText(Res.string.invite_request_sent)) }
            }
        }
    }

    fun toggleFolderInviteChat(chatId: Long) {
        _state.update { state ->
            val invite = state.folderInvite?.takeUnless { it.adding } ?: return@update state
            val selected = if (chatId in invite.selected) invite.selected - chatId else invite.selected + chatId
            state.copy(folderInvite = invite.copy(selected = selected))
        }
    }

    /** Jako v konverzaci: složka se pak objeví nad seznamem chatů sama, stačí hláška. */
    fun addFolderInvite() {
        val invite = _state.value.folderInvite?.takeUnless { it.adding || !it.canAdd } ?: return
        _state.update { it.copy(folderInvite = invite.copy(adding = true)) }
        viewModelScope.launch {
            chats.addFolderByInvite(invite.link, invite.preview.missingChats.map { it.id }.filter { it in invite.selected })
                .onSuccess {
                    val done = if (invite.preview.folderId == 0) Res.string.folder_invite_added else Res.string.folder_invite_joined
                    _state.update { it.copy(folderInvite = null, message = UiText(done, invite.preview.title)) }
                }
                .onFailure { failure ->
                    joinFailed(
                        failure,
                        fallback = Res.string.folder_invite_failed,
                        close = { it.copy(folderInvite = null) },
                        retry = { it.copy(folderInvite = it.folderInvite?.copy(adding = false)) },
                    )
                }
        }
    }

    fun dismissFolderInvite() = _state.update { it.copy(folderInvite = null) }

    /**
     * Vstup přes pozvánku nebo sdílenou složku se nepovedl. Narazil-li na limit skupin
     * a kanálů, sheet se zavře ([close]) a nabídne se uvolnit místo; jinak zůstane otevřený
     * k dalšímu pokusu ([retry]) a hláška řekne proč ([fallback], když chyba nic lepšího nenese).
     */
    private fun joinFailed(
        failure: Throwable,
        fallback: StringResource,
        close: (ExternalLinkState) -> ExternalLinkState,
        retry: (ExternalLinkState) -> ExternalLinkState,
    ) {
        if (failure.isChannelLimit()) {
            _state.update(close)
            channelLimit.request()
            return
        }
        val message = failure.reported(fallback)
        _state.update { retry(it).copy(message = message) }
    }

    fun dismissStickerSet() = _state.update { it.copy(stickerSet = null) }

    fun dismissWritingStyle() = _state.update { it.copy(writingStyle = null) }

    fun dismissLoginWarning() = _state.update { it.copy(loginWarning = null) }

    fun dismissDeepLinkInfo() = _state.update { it.copy(deepLinkInfo = null) }

    /** Odkaz uvnitř vysvětlení od serveru: zavře dialog a otevře se jako odkaz zvenčí. */
    fun openDeepLinkInfoLink(url: String) {
        dismissDeepLinkInfo()
        viewModelScope.launch { resolve(url, ask = severalAccounts(), over = false) }
    }

    private fun Throwable.reported(fallback: StringResource): UiText {
        logger.w(this) { "Odkaz zvenčí se nepodařilo otevřít." }
        return userMessage(fallback)
    }
}

/**
 * Jedná odkaz za účet, kterým se otevře? Pozvánka a sdílená složka do něj přidají chaty, mini
 * aplikace se přihlásí jeho jménem (i přihlášení na webu z odkazu `t.me/oauth`, které TDLib
 * otevírá jako mini aplikaci). U takového se s víc účty ptá kterým; chat, zpráva nebo profil
 * se otevřou výchozím účtem.
 */
internal fun InternalLink.actsAsAccount(): Boolean =
    this is InternalLink.Invite || this is InternalLink.FolderInvite || this is InternalLink.WebApp || this is InternalLink.MainWebApp

private fun String.isWebUrl(): Boolean {
    val scheme = substringBefore(':', missingDelimiterValue = "").lowercase()
    return scheme == "http" || scheme == "https"
}

data class ExternalLinkState(
    /** Kam shell přejde; nuluje ho ([ExternalLinkViewModel.consumeDestination]). */
    val destination: ExternalDestination? = null,
    /** [destination] jde nad to, co je otevřené, ne nad srovnaný zásobník ([LinkOpenRequest.over]). */
    val destinationOver: Boolean = false,
    val invite: InviteSheetState? = null,
    val folderInvite: FolderInviteSheetState? = null,
    val stickerSet: Long? = null,
    /** Styl psaní z odkazu, jehož náhled je otevřený (`InternalLink.WritingStyle`). */
    val writingStyle: String? = null,
    val loginWarning: LoginLinkKind? = null,
    /** Vysvětlení neznámého `tg://` odkazu od serveru. */
    val deepLinkInfo: InternalLink.DeepLinkInfo? = null,
    /** Jednorázová hláška pro snackbar shellu. */
    val message: UiText? = null,
    /** Odkaz zvenčí, který jedná za účet: s víc účty čeká na volbu kterým ([ExternalLinkViewModel.chooseAccount]). */
    val accountChoice: AccountChoice? = null,
)

/** Rozparsovaný odkaz zvenčí čekající na volbu účtu. */
data class AccountChoice(val url: String, val link: InternalLink)

/** Obrazovka, na kterou odkaz zvenčí vede. Navigaci dělá shell, ViewModel jen říká kam. */
sealed interface ExternalDestination {
    /** [profile] = odkaz chce profil (`?profile`), otevře se nad konverzací. */
    data class Chat(val target: ChatTarget, val profile: Boolean = false) : ExternalDestination

    data class Story(val posterChatId: Long, val storyId: Int) : ExternalDestination

    /** Mini aplikace bota; pod ní chat s botem, aby zpět vedlo k němu. */
    data class WebApp(val request: WebAppRequest) : ExternalDestination

    /** Odkaz na bota s vlastním výběrem (skupina k přidání, lidé k pozvání). */
    data class BotPicker(val link: InternalLink.BotPicker) : ExternalDestination

    data class Screen(val screen: AppScreen) : ExternalDestination
}
