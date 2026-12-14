package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.InternalLinkTypeBotInvite
import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.dto.InternalLinkTypeAuthenticationCode
import dev.g000sha256.tdl.dto.InternalLinkTypeBotStart
import dev.g000sha256.tdl.dto.InternalLinkTypeBotStartInGroup
import dev.g000sha256.tdl.dto.InternalLinkTypeChatFolderInvite
import dev.g000sha256.tdl.dto.InternalLinkTypeChatInvite
import dev.g000sha256.tdl.dto.InternalLinkTypeContactsPage
import dev.g000sha256.tdl.dto.InternalLinkTypeMainWebApp
import dev.g000sha256.tdl.dto.InternalLinkTypeMessage
import dev.g000sha256.tdl.dto.InternalLinkTypeMessageDraft
import dev.g000sha256.tdl.dto.InternalLinkTypeMyProfilePage
import dev.g000sha256.tdl.dto.InternalLinkTypeNewChannelChat
import dev.g000sha256.tdl.dto.InternalLinkTypeNewGroupChat
import dev.g000sha256.tdl.dto.InternalLinkTypeNewPrivateChat
import dev.g000sha256.tdl.dto.InternalLinkTypeProxy
import dev.g000sha256.tdl.dto.InternalLinkTypePublicChat
import dev.g000sha256.tdl.dto.InternalLinkTypeQrCodeAuthentication
import dev.g000sha256.tdl.dto.InternalLinkTypeSavedMessages
import dev.g000sha256.tdl.dto.InternalLinkTypeSearch
import dev.g000sha256.tdl.dto.InternalLinkTypeSettings
import dev.g000sha256.tdl.dto.InternalLinkTypeStickerSet
import dev.g000sha256.tdl.dto.InternalLinkTypeStory
import dev.g000sha256.tdl.dto.InternalLinkTypeTextCompositionStyle
import dev.g000sha256.tdl.dto.InternalLinkTypeTonConnect
import dev.g000sha256.tdl.dto.InternalLinkTypeTonWalletTransfer
import dev.g000sha256.tdl.dto.InternalLinkTypeUnknownDeepLink
import dev.g000sha256.tdl.dto.InternalLinkTypeUserPhoneNumber
import dev.g000sha256.tdl.dto.InternalLinkTypeUserToken
import dev.g000sha256.tdl.dto.InternalLinkTypeVideoChat
import dev.g000sha256.tdl.dto.InternalLinkTypeWebApp
import dev.g000sha256.tdl.dto.InviteLinkChatTypeChannel
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageTopicForum
import dev.g000sha256.tdl.dto.SettingsSection
import dev.g000sha256.tdl.dto.SettingsSectionAppearance
import dev.g000sha256.tdl.dto.SettingsSectionAskQuestion
import dev.g000sha256.tdl.dto.SettingsSectionBusiness
import dev.g000sha256.tdl.dto.SettingsSectionChatFolders
import dev.g000sha256.tdl.dto.SettingsSectionDataAndStorage
import dev.g000sha256.tdl.dto.SettingsSectionDevices
import dev.g000sha256.tdl.dto.SettingsSectionEditProfile
import dev.g000sha256.tdl.dto.SettingsSectionFaq
import dev.g000sha256.tdl.dto.SettingsSectionFeatures
import dev.g000sha256.tdl.dto.SettingsSectionInAppBrowser
import dev.g000sha256.tdl.dto.SettingsSectionLanguage
import dev.g000sha256.tdl.dto.SettingsSectionMyGrams
import dev.g000sha256.tdl.dto.SettingsSectionMyStars
import dev.g000sha256.tdl.dto.SettingsSectionNotifications
import dev.g000sha256.tdl.dto.SettingsSectionPowerSaving
import dev.g000sha256.tdl.dto.SettingsSectionPremium
import dev.g000sha256.tdl.dto.SettingsSectionPrivacyAndSecurity
import dev.g000sha256.tdl.dto.SettingsSectionPrivacyPolicy
import dev.g000sha256.tdl.dto.SettingsSectionQrCode
import dev.g000sha256.tdl.dto.SettingsSectionSearch
import dev.g000sha256.tdl.dto.SettingsSectionSendGift
import dev.g000sha256.tdl.dto.User
import dev.g000sha256.tdl.dto.UserTypeBot
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.flow.map

/**
 * Rozbor odkazů pro [TdlChatRepository]: co odkaz otevře (chat, zpráva, uživatel, pozvánka,
 * složka, proxy, samolepky, obrazovka aplikace…). Chaty skládá [summariesFor] repository.
 */
internal class TdlLinkResolver(
    private val holder: TelegramClientHolder,
    private val logger: Logger,
    /** Id Uložených zpráv, pokud ho repository už zná. */
    private val savedMessagesChatId: () -> Long?,
    /** Chaty podle id, bez zamčených (`TdlChatRepository.summariesFor`). */
    private val summariesFor: suspend (LongArray) -> List<ChatSummary>,
) {
    private val client: TdlClient get() = holder.client

    /** Bot s hlavní mini aplikací ji otevře; bez ní (nebo jiný účet) se otevře jen chat. */
    private suspend fun mainWebAppLink(botUsername: String, startParameter: String): Result<InternalLink> =
        client.searchPublicChat(username = botUsername).toResult().map { chat ->
            val bot = client.getUser(userId = chat.id).toResult().getOrNull()?.type as? UserTypeBot
            if (bot?.hasMainWebApp == true) InternalLink.MainWebApp(chat.id, startParameter) else InternalLink.Chat(chat.id)
        }

    /** Zvát smí jen vlastník bota; jinému by výběr lidí skončil chybou až po odeslání. */
    private suspend fun botInviteLink(botUsername: String): Result<InternalLink> =
        client.searchPublicChat(username = botUsername).toResult().mapCatching { chat ->
            val bot = client.getUser(userId = chat.id).toResult().getOrNull()?.type as? UserTypeBot
            if (bot?.canBeEdited != true) throw NotBotOwnerException()
            InternalLink.BotInvite(chat.id)
        }

    suspend fun resolveLink(url: String): Result<InternalLink?> {
        // Neinterní odkaz TDLib hlásí chybou — to není selhání, jen adresa pro prohlížeč.
        val type = client.getInternalLinkType(link = url).toResult().getOrNull()
            ?: return Result.success(null)
        return when (type) {
            is InternalLinkTypePublicChat ->
                client.searchPublicChat(username = type.chatUsername).toResult().map {
                    InternalLink.Chat(it.id, draftText = type.draftText.ifBlank { null }, openProfile = type.openProfile)
                }

            // Člověk podle čísla (`t.me/+420…`). Server ho vydá, jen když číslo neskrývá, nebo je
            // v kontaktech; jinak 400/404, a to má vlastní větu.
            is InternalLinkTypeUserPhoneNumber ->
                privateChatLink(
                    client.searchUserByPhoneNumber(phoneNumber = type.phoneNumber, onlyLocal = false),
                    draftText = type.draftText,
                    openProfile = type.openProfile,
                )

            // Kontaktní odkaz (`t.me/contact/…`), který si člověk vyrobil ve svém profilu (i z QR
            // kódu). Kdo v kontaktech ještě není, dostane profil s „Přidat do kontaktů" jako hlavní
            // akcí (`contactOffer`); kontakt a vlastní odkaz (Uložené zprávy) otevřou chat jako dřív.
            is InternalLinkTypeUserToken ->
                privateChatLink(
                    client.searchUserByToken(token = type.token),
                    draftText = "",
                    openProfile = false,
                    notFound = ::ContactLinkExpiredException,
                    offerContact = true,
                )

            // `t.me/share/url?url=…&text=…`. TDLib adresu i text složí do jednoho textu sám.
            is InternalLinkTypeMessageDraft ->
                Result.success(type.text.text.takeIf { it.isNotBlank() }?.let { InternalLink.ShareText(it) })

            // Bez proxy = druh, který tahle TDLib nezná; do prohlížeče by to nevedlo nikam. Webovou
            // proxy odmítne až dialog, kde ji platforma neumí (`WebProxyCarrierHost.supported`).
            is InternalLinkTypeProxy -> type.proxy?.toProxyConfig()?.let { Result.success(InternalLink.Proxy(it)) }
                ?: Result.failure(UnsupportedProxyException())

            is InternalLinkTypeSavedMessages -> {
                val saved = savedMessagesChatId() ?: client.getMe().toResult().getOrNull()?.id
                Result.success(saved?.let { InternalLink.Chat(it) })
            }

            is InternalLinkTypeMessage ->
                client.getMessageLinkInfo(url = type.url).toResult().mapCatching { info ->
                    // Nula = chat není k dispozici vůbec (soukromý, uživatel v něm není).
                    check(info.chatId != 0L) { "Chat z odkazu na zprávu není dostupný." }
                    InternalLink.Message(
                        chatId = info.chatId,
                        messageId = info.message?.id,
                        // Téma nese odkaz (`t.me/c/…/téma/zpráva`), jinak zpráva sama.
                        topicId = (info.topicId as? MessageTopicForum)?.forumTopicId
                            ?: (info.message?.topicId as? MessageTopicForum)?.forumTopicId,
                    )
                }

            is InternalLinkTypeChatInvite ->
                client.checkChatInviteLink(inviteLink = type.inviteLink).toResult().map { info ->
                    // Nenulové id = chat je dostupný už teď (uživatel v něm je, nebo je veřejný
                    // a nabídne „Přidat se" sám). Náhled pozvánky je jen pro chat za ní.
                    if (info.chatId != 0L) {
                        InternalLink.Chat(info.chatId)
                    } else {
                        InternalLink.Invite(
                            link = type.inviteLink,
                            preview = InvitePreview(
                                title = info.title,
                                description = info.description,
                                memberCount = info.memberCount,
                                isChannel = info.type is InviteLinkChatTypeChannel,
                                avatarFileId = info.photo?.small?.id,
                                createsJoinRequest = info.createsJoinRequest,
                            ),
                        )
                    }
                }

            is InternalLinkTypeBotStart ->
                client.searchPublicChat(username = type.botUsername).toResult().map { chat ->
                    InternalLink.BotStart(chat.id, type.startParameter, type.autostart)
                }

            is InternalLinkTypeBotInvite -> botInviteLink(type.botUsername)

            is InternalLinkTypeBotStartInGroup ->
                client.searchPublicChat(username = type.botUsername).toResult().map { chat ->
                    InternalLink.BotStartInGroup(url, chat.id, asAdmin = type.administratorRights != null)
                }

            // Režim (kompaktní / přes celou obrazovku) se neřeší: Plume mini aplikaci kreslí vždy
            // přes celou obrazovku. Panel s podmínkami pro boty v nabídce příloh
            // (`getAttachmentMenuBot`) taky ne — nabídku příloh botů Plume nemá.
            is InternalLinkTypeMainWebApp -> mainWebAppLink(type.botUsername, type.startParameter)

            // Odkaz na pojmenovanou mini aplikaci: tady se jen ověří, že je to bot. Jestli ji bot
            // má, řekne `searchWebApp` až obrazovka mini aplikace (tam je i souhlas a chyba).
            is InternalLinkTypeWebApp ->
                client.searchPublicChat(username = type.botUsername).toResult().map { chat ->
                    val isBot = client.getUser(userId = chat.id).toResult().getOrNull()?.type is UserTypeBot
                    if (isBot) InternalLink.WebApp(chat.id, type.webAppShortName, type.startParameter) else InternalLink.Chat(chat.id)
                }

            is InternalLinkTypeChatFolderInvite ->
                client.checkChatFolderInviteLink(inviteLink = type.inviteLink).toResult().map { info ->
                    val folder = info.chatFolderInfo
                    val title = folder.name.text.toBody()
                    InternalLink.FolderInvite(
                        link = type.inviteLink,
                        preview = FolderInvitePreview(
                            title = title.text,
                            titleEntities = title.entities,
                            iconName = folder.icon.name,
                            folderId = folder.id,
                            missingChats = summariesFor(info.missingChatIds),
                            alreadyJoined = info.addedChatIds.size,
                        ),
                    )
                }

            is InternalLinkTypeStickerSet ->
                client.searchStickerSet(name = type.stickerSetName, ignoreCache = false).toResult()
                    .map { InternalLink.StickerSet(it.id) }

            is InternalLinkTypeSettings -> Result.success(InternalLink.Screen(type.section.toAppScreen()))
            is InternalLinkTypeMyProfilePage -> Result.success(InternalLink.Screen(AppScreen.EditProfile))
            is InternalLinkTypeNewGroupChat -> Result.success(InternalLink.Screen(AppScreen.NewGroup))
            is InternalLinkTypeNewChannelChat -> Result.success(InternalLink.Screen(AppScreen.NewChannel))
            is InternalLinkTypeNewPrivateChat -> Result.success(InternalLink.Screen(AppScreen.NewChat))
            is InternalLinkTypeContactsPage -> Result.success(InternalLink.Screen(AppScreen.NewChat))
            is InternalLinkTypeSearch -> Result.success(InternalLink.Screen(AppScreen.Search))

            // Připojit se k videochatu Plume neumí; chat ukáže pruh s videochatem a ťuknutí na
            // něj vysvětlí proč. Je to víc, než kdyby odkaz skončil v prohlížeči.
            is InternalLinkTypeVideoChat ->
                client.searchPublicChat(username = type.chatUsername).toResult().map { InternalLink.Chat(it.id) }

            is InternalLinkTypeStory ->
                client.searchPublicChat(username = type.storyPosterUsername).toResult().map {
                    InternalLink.Story(posterChatId = it.id, storyId = type.storyId)
                }

            is InternalLinkTypeTextCompositionStyle -> Result.success(InternalLink.WritingStyle(type.styleName))

            is InternalLinkTypeAuthenticationCode -> Result.success(InternalLink.LoginWarning(LoginLinkKind.Code))
            is InternalLinkTypeQrCodeAuthentication -> Result.success(InternalLink.LoginWarning(LoginLinkKind.QrCode))
            is InternalLinkTypeTonWalletTransfer, is InternalLinkTypeTonConnect -> Result.success(InternalLink.TonWallet)

            // `tg://…`, které TDLib nezná: server k některým má vysvětlení. Když nemá (404), zůstává
            // to, co dřív — prohlížeč, který odkaz případně předá oficiálnímu klientovi.
            is InternalLinkTypeUnknownDeepLink -> Result.success(
                client.getDeepLinkInfo(link = type.link).toResult().getOrNull()
                    ?.takeIf { it.text.text.isNotBlank() }
                    ?.let { InternalLink.DeepLinkInfo(it.text.toBody(), needsUpdate = it.needUpdateApplication) },
            )

            // Ostatní druhy (platby, alba příběhů, dárky, témata vzhledu…) zatím neumíme; prohlížeč
            // je aspoň otevře v oficiálním klientovi, když ho uživatel má.
            else -> Result.success(null)
        }
    }

    /**
     * Soukromý chat s uživatelem, kterého vydalo hledání podle čísla nebo kontaktního odkazu.
     * Chat se založí lokálně (`createPrivateChat`), jinak by ho TDLib neznal a nešel by otevřít.
     * [notFound] je chyba, když server nikoho nevydá — u čísla a u kontaktního odkazu to
     * znamená něco jiného (viz [ContactLinkExpiredException]).
     */
    private suspend fun privateChatLink(
        user: TdlResult<User>,
        draftText: String,
        openProfile: Boolean,
        notFound: () -> Throwable = ::LinkUserNotFoundException,
        /** Kontaktní odkaz: nabídnout přidání do kontaktů, když to má smysl ([contactOffer]). */
        offerContact: Boolean = false,
    ): Result<InternalLink?> =
        when (user) {
            is TdlResult.Failure ->
                if (user.code == BAD_REQUEST || user.code == NOT_FOUND) {
                    logger.i { "Uživatel z odkazu nenalezen: ${user.code} ${user.message}" }
                    Result.failure(notFound())
                } else {
                    user.toResult().map { null }
                }
            is TdlResult.Success ->
                client.createPrivateChat(userId = user.result.id, force = false).toResult().map { chat ->
                    val offer = offerContact && contactOffer(
                        isContact = user.result.isContact,
                        isBot = user.result.type is UserTypeBot,
                        isSelf = chat.id == savedMessagesChatId(),
                    )
                    InternalLink.Chat(
                        chat.id,
                        draftText = draftText.ifBlank { null },
                        openProfile = openProfile || offer,
                        offerContact = offer,
                    )
                }
        }

    private companion object {
        /** Hledání uživatele podle čísla nebo tokenu hlásí neexistující účet i jako 400. */
        const val BAD_REQUEST = 400

        /** Uživatel podle jména nebo čísla neexistuje. */
        const val NOT_FOUND = 404
    }
}

/**
 * Sekce Nastavení z odkazu `tg://settings/…`. Co Plume nemá (jazyk, Premium, hvězdy…),
 * otevře Nastavení na kořeni — lepší než prohlížeč, který s `tg://` nic neudělá. `when` je bez
 * `else`: nová sekce v novější TDLib rozbije překlad, místo aby tiše skončila na kořeni.
 */
private fun SettingsSection?.toAppScreen(): AppScreen = when (this) {
    null -> AppScreen.Settings
    is SettingsSectionEditProfile -> AppScreen.EditProfile
    // Podsekce „passkey" a „passkey/create" vedou na seznam klíčů; přidat klíč Plume neumí.
    is SettingsSectionPrivacyAndSecurity -> if (subsection.startsWith("passkey")) AppScreen.Passkeys else AppScreen.Privacy
    is SettingsSectionNotifications -> AppScreen.Notifications
    is SettingsSectionAppearance -> AppScreen.Appearance
    is SettingsSectionDevices, is SettingsSectionQrCode -> AppScreen.Devices
    is SettingsSectionChatFolders -> AppScreen.ChatFolders
    is SettingsSectionDataAndStorage -> AppScreen.Storage
    is SettingsSectionAskQuestion, is SettingsSectionBusiness,
    is SettingsSectionFaq, is SettingsSectionFeatures, is SettingsSectionInAppBrowser,
    is SettingsSectionLanguage, is SettingsSectionMyGrams, is SettingsSectionMyStars,
    is SettingsSectionPowerSaving, is SettingsSectionPremium, is SettingsSectionPrivacyPolicy,
    is SettingsSectionSearch, is SettingsSectionSendGift -> AppScreen.Settings
}

/**
 * Nabídnout u kontaktního odkazu „Přidat do kontaktů" (a otevřít proto profil, ne chat)?
 *
 * Jen u člověka, který v kontaktech NENÍ. Kontakt se otevře chatem jako dřív — přidávat není co
 * a kdo si vyměnil odkaz s někým, koho už má, chce psát. Vlastní odkaz vede do Uložených zpráv,
 * které profil nemají, a bota do kontaktů nikdo nepřidává.
 */
internal fun contactOffer(isContact: Boolean, isBot: Boolean, isSelf: Boolean): Boolean =
    !isContact && !isBot && !isSelf
