package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.dto.ChatAdministratorRights
import dev.g000sha256.tdl.dto.ChatMember
import dev.g000sha256.tdl.dto.ChatMemberStatus
import dev.g000sha256.tdl.dto.SupergroupFullInfo
import dev.g000sha256.tdl.dto.Supergroup
import dev.g000sha256.tdl.dto.ChatMemberStatusMember
import dev.g000sha256.tdl.dto.ChatMemberStatusRestricted
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.ChatMemberStatusAdministrator
import dev.g000sha256.tdl.dto.ChatPermissions
import dev.g000sha256.tdl.dto.ChatMemberStatusBanned
import dev.g000sha256.tdl.dto.ChatMemberStatusCreator
import dev.g000sha256.tdl.dto.ChatMemberStatusLeft
import dev.g000sha256.tdl.dto.ChatTypeBasicGroup
import dev.g000sha256.tdl.dto.ChatTypePrivate
import dev.g000sha256.tdl.dto.ChatTypeSecret
import dev.g000sha256.tdl.dto.SecretChatStateClosed
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.UserFullInfo
import dev.g000sha256.tdl.dto.ImportedContact
import dev.g000sha256.tdl.dto.OptionValueInteger
import dev.g000sha256.tdl.dto.MessageSenderUser
import dev.g000sha256.tdl.dto.SupergroupMembersFilterAdministrators
import dev.g000sha256.tdl.dto.SupergroupMembersFilterBanned
import dev.g000sha256.tdl.dto.SupergroupMembersFilterRecent
import dev.g000sha256.tdl.dto.SupergroupMembersFilterRestricted
import dev.g000sha256.tdl.dto.SupergroupMembersFilterSearch
import dev.g000sha256.tdl.dto.UserTypeBot
import dev.g000sha256.tdl.toResult
import dev.g000sha256.tdl.dto.BusinessInfo
import dev.g000sha256.tdl.dto.BotVerification
import eu.tintera.plume.resources.content_audio
import eu.tintera.plume.resources.Res
import org.jetbrains.compose.resources.getString

/**
 * [ProfileRepository] nad TDLib: `getChat` + podrobnosti podle druhu chatu (`getUserFullInfo`,
 * `getBasicGroupFullInfo`, `getSupergroupFullInfo`), členy `getSupergroupMembers`
 * (u základní skupiny `searchChatMembers`).
 */
class TdlProfileRepository(
    private val holder: TelegramClientHolder,
) : ProfileRepository,
    ProfileAudioActions by TdlProfileAudioActions(holder),
    GroupSettingsActions by TdlGroupSettingsActions(holder),
    MemberManagementActions by TdlMemberManagementActions(holder),
    ProfilePhotoManagement by TdlProfilePhotoManagement(holder),
    RelatedChatsActions by TdlRelatedChatsActions(holder),
    ProfileGiftsActions by TdlProfileGiftsActions(holder),
    WelcomeMessageActions by TdlWelcomeMessageActions(holder),
    ChatEditingQueries by TdlChatEditingQueries(holder),
    ProfilePhotoHistory by TdlProfilePhotoHistory(holder),
    ChatAdminActions by TdlChatAdminActions(holder),
    BotManagement by TdlBotManagement(holder) {

    private val client: TdlClient get() = holder.client

    override suspend fun suggestBirthdate(userId: Long, birthdate: Birthdate): Result<Unit> =
        client.suggestUserBirthdate(userId = userId, birthdate = birthdate.toTdl()).toResult().map { }

    override suspend fun setAutoDeleteTime(chatId: Long, seconds: Int): Result<Unit> =
        client.setChatMessageAutoDeleteTime(chatId = chatId, messageAutoDeleteTime = seconds)
            .toResult()
            .map { }

    override suspend fun profile(chatId: Long): Result<ChatProfile> = runCatching {
        val chat = client.getChat(chatId = chatId).toResult().getOrThrow()
        val base = ChatProfile(
            chatId = chatId,
            title = chat.title,
            kind = ProfileKind.Group,
            photoFileId = chat.photo?.big?.id,
            photoThumbnailFileId = chat.photo?.small?.id,
            emojiStatus = chat.emojiStatus.statusEmojiId(),
            autoDeleteTime = chat.messageAutoDeleteTime,
            usernames = emptyList(),
            about = "",
            aboutEntities = emptyList(),
            phone = null,
            memberCount = null,
            canListMembers = false,
        )
        // Bez `else`: nový druh chatu v novější TDLib má rozbít překlad, ne tiše skončit jako skupina.
        val profile = when (val type = chat.type) {
            is ChatTypePrivate -> userProfile(base, type.userId)
            is ChatTypeSecret -> {
                val secret = client.getSecretChat(secretChatId = type.secretChatId).toResult().getOrNull()
                userProfile(base, type.userId).copy(
                    isSecretChat = true,
                    secretChatOpen = secret?.state.let { it != null && it !is SecretChatStateClosed },
                    secretChatKey = secret?.keyHash?.let(SecretChatKey::of),
                )
            }

            is ChatTypeBasicGroup -> {
                val group = client.getBasicGroup(basicGroupId = type.basicGroupId).toResult().getOrNull()
                val full = client.getBasicGroupFullInfo(basicGroupId = type.basicGroupId).toResult().getOrNull()
                base.withAbout(describe(full?.description.orEmpty())).copy(
                    memberCount = group?.memberCount?.takeIf { it > 0 },
                    // Malá skupina členy vydá vždycky.
                    canListMembers = true,
                    inviteLink = full?.inviteLink?.inviteLink?.takeIf { it.isNotBlank() },
                    isMember = client.ownMemberStatus(chat).isMember(),
                    canAddMembers = canInviteMembers(
                        status = client.ownMemberStatus(chat),
                        isChannel = false,
                        membersCanInvite = chat.permissions.canInviteUsers,
                    ),
                    editRights = chatEditRights(
                        isChannel = false,
                        status = client.ownMemberStatus(chat),
                        membersCanChangeInfo = chat.permissions.canChangeInfo,
                    ),
                )
            }

            is ChatTypeSupergroup -> {
                val group = client.getSupergroup(supergroupId = type.supergroupId).toResult().getOrNull()
                val full = client.getSupergroupFullInfo(supergroupId = type.supergroupId).toResult().getOrNull()
                base.withAbout(describe(full?.description.orEmpty())).copy(
                    kind = if (type.isChannel) ProfileKind.Channel else ProfileKind.Group,
                    mainTab = full?.mainProfileTab?.toDomain(),
                    verification = group?.verificationStatus.toVerification(),
                    botVerification = botVerificationNote(full?.botVerification),
                    usernames = group?.usernames?.activeUsernames?.toList().orEmpty(),
                    collectibleUsernames = collectibleUsernames(
                        group?.usernames?.activeUsernames?.toList().orEmpty(),
                        group?.usernames?.editableUsername,
                    ),
                    linkedChat = full?.linkedChatId?.takeIf { it != 0L }?.let { linkedId ->
                        // Lokální dotaz; chat, který TDLib nezná (soukromý kanál bez členství), se vynechá.
                        client.getChat(chatId = linkedId).toResult().getOrNull()
                            ?.let { LinkedChat(chatId = it.id, title = it.title, photoFileId = it.photo?.small?.id) }
                    },
                    communityId = full?.communityId?.takeIf { it != 0L },
                    canCreateCommunity = full != null && full.communityId == 0L &&
                        client.ownMemberStatus(chat).let { it is OwnMemberStatus.Creator && it.isMember },
                    directMessagesChatId = full?.directMessagesChatId?.takeIf { type.isChannel && it != 0L },
                    // Dárky mají jen kanály, skupiny ne.
                    giftCount = full?.giftCount?.takeIf { type.isChannel } ?: 0,
                    directMessagesAdmin = full?.directMessagesChatId?.takeIf { type.isChannel && it != 0L }
                        ?.let { client.getChat(chatId = it).toResult().getOrNull()?.type as? ChatTypeSupergroup }
                        ?.let { client.getSupergroup(supergroupId = it.supergroupId).toResult().getOrNull() }
                        ?.isAdministeredDirectMessagesGroup == true,
                    memberCount = (full?.memberCount ?: group?.memberCount)?.takeIf { it > 0 },
                    // Kanál členy vydá jen správcům a skupina se skrytými členy vůbec.
                    canListMembers = !type.isChannel && full?.canGetMembers == true,
                    // Skryté členy vidí jen správci; ostatním server vrací samé správce.
                    membersHidden = full?.hasHiddenMembers == true &&
                        client.ownMemberStatus(chat).let { it !is OwnMemberStatus.Creator && it !is OwnMemberStatus.Admin },
                    inviteLink = full?.inviteLink?.inviteLink?.takeIf { it.isNotBlank() },
                    isMember = client.ownMemberStatus(chat).isMember(),
                    canAddMembers = canInviteMembers(
                        status = client.ownMemberStatus(chat),
                        isChannel = type.isChannel,
                        membersCanInvite = chat.permissions.canInviteUsers,
                    ),
                    editRights = chatEditRights(
                        isChannel = type.isChannel,
                        status = client.ownMemberStatus(chat),
                        membersCanChangeInfo = chat.permissions.canChangeInfo,
                    ),
                )
            }
        }
        profile.copy(
            canSetAutoDelete = when (chat.type) {
                // Uložené zprávy nikdo jiný nečte a tajný chat má vlastní časovač zpráv.
                is ChatTypePrivate -> profile.kind != ProfileKind.SavedMessages
                // Tajný chat má časovač zpráv; nastavit jde, dokud chat běží.
            is ChatTypeSecret -> profile.secretChatOpen
                is ChatTypeBasicGroup, is ChatTypeSupergroup -> profile.editRights.canChangeInfo
            },
        )
    }

    private suspend fun userProfile(base: ChatProfile, userId: Long): ChatProfile {
        val user = client.getUser(userId = userId).toResult().getOrThrow()
        val full = client.getUserFullInfo(userId = userId).toResult().getOrNull()
        val me = client.getMe().toResult().getOrNull()?.id
        val isBot = user.type is UserTypeBot
        // Bot bio nemá; o sobě říká v krátkém popisu. Vlastní bot ho bere přímo
        // (`getBotInfoShortDescription`): `UserFullInfo` po úpravě ještě chvíli vrací starý.
        val ownBotAbout = if ((user.type as? UserTypeBot)?.canBeEdited == true) {
            client.getBotInfoShortDescription(botUserId = userId, languageCode = "").toResult().getOrNull()?.text
        } else {
            null
        }
        val about = full?.bio?.takeIf { it.text.isNotBlank() }?.toBody()
            ?: (ownBotAbout ?: full?.botInfo?.shortDescription)?.let { describe(it) }
            ?: MessageBody.Empty
        return base.withAbout(about).copy(
            kind = when {
                userId == me -> ProfileKind.SavedMessages
                isBot -> ProfileKind.Bot
                else -> ProfileKind.User
            },
            usernames = user.usernames?.activeUsernames?.toList().orEmpty(),
            collectibleUsernames = collectibleUsernames(
                user.usernames?.activeUsernames?.toList().orEmpty(),
                user.usernames?.editableUsername,
            ),
            // TDLib posílá číslo bez „+"; prázdné = uživatel ho neukazuje.
            phone = user.phoneNumber.takeIf { it.isNotBlank() }?.let { "+$it" },
            birthdate = full?.birthdate?.toDomain(),
            mainTab = full?.mainProfileTab?.toDomain(),
            personalChannel = full?.personalChatId?.takeIf { it != 0L }?.let { client.personalChannel(it) },
            userId = userId,
            isBlocked = full?.blockList != null,
            isContact = user.isContact,
            verification = user.verificationStatus.toVerification(),
            botVerification = botVerificationNote(full?.botVerification),
            hasMainWebApp = (user.type as? UserTypeBot)?.hasMainWebApp == true,
            editsBot = (user.type as? UserTypeBot)?.canBeEdited == true,
            firstProfileAudio = full?.firstProfileAudio?.toMedia(fallbackName = getString(Res.string.content_audio)),
            business = full?.businessInfo?.toDetails(),
            // Vlastní dárky (Uložené zprávy) se tu neukazují — spravují se v oficiální aplikaci.
            giftCount = full?.giftCount?.takeIf { userId != me } ?: 0,
            contact = if (user.isContact && userId != me) contactDetails(user.firstName, user.lastName, full) else null,
        )
    }

    /**
     * Profil firmy: adresa a otevírací doba. Bere se doba v MÍSTNÍM čase uživatele
     * (`localOpeningHours`) — „otevřeno do 17:00" musí sedět s hodinami v telefonu, ne s časovým
     * pásmem firmy. Firma bez adresy i bez otevírací doby profil firmy nemá.
     */
    private fun BusinessInfo.toDetails(): BusinessDetails? {
        val hours = (localOpeningHours ?: openingHours)?.openingHours?.filterNotNull()
            ?.map { OpeningInterval(startMinute = it.startMinute, endMinute = it.endMinute) }
            .orEmpty()
        val address = location?.address?.takeIf { it.isNotBlank() }
        if (address == null && hours.isEmpty()) return null
        return BusinessDetails(
            address = address,
            latitude = location?.location?.latitude,
            longitude = location?.location?.longitude,
            openingHours = hours,
        )
    }

    /** Jméno uložené v kontaktech je u kontaktu přímo `User.firstName` / `lastName`. */
    private suspend fun contactDetails(firstName: String, lastName: String, full: UserFullInfo?): ContactDetails {
        val note = full?.note?.toBody() ?: MessageBody.Empty
        val maxLength = (client.getOption(name = "user_note_text_length_max").toResult().getOrNull() as? OptionValueInteger)
            ?.value?.toInt() ?: 0
        return ContactDetails(
            firstName = firstName,
            lastName = lastName,
            note = note.text,
            noteEntities = note.entities,
            noteMaxLength = maxLength,
            hasPersonalPhoto = full?.personalPhoto != null,
        )
    }

    override suspend fun editContact(userId: Long, firstName: String, lastName: String, note: String?): Result<Unit> =
        client.addContact(
            userId = userId,
            // Číslo stačí prázdné: kontakt se upravuje podle id.
            contact = ImportedContact(
                phoneNumber = "",
                firstName = firstName,
                lastName = lastName,
                note = note?.let { FormattedText(text = it, entities = emptyArray()) },
            ),
            sharePhoneNumber = false,
        ).toResult().map { }

    /** Ověření od bota pro profil; jméno bota je lokální dotaz (TDLib ho zná s plnými údaji). */
    private suspend fun botVerificationNote(verification: BotVerification?): BotVerificationNote? {
        verification ?: return null
        val bot = client.getUser(userId = verification.botUserId).toResult().getOrNull()
        val name = bot?.usernames?.activeUsernames?.firstOrNull()?.let { "@$it" }
            ?: listOf(bot?.firstName, bot?.lastName).filterNot { it.isNullOrBlank() }.joinToString(" ")
        return BotVerificationNote(
            description = verification.customDescription.text.takeIf { it.isNotBlank() },
            botName = name,
        )
    }

    private fun ChatProfile.withAbout(body: MessageBody) = copy(about = body.text, aboutEntities = body.entities)

    /**
     * Popis skupiny chodí jako holý text. Odkazy a zmínky v něm dohledá TDLib (`getTextEntities`,
     * lokálně), aby byly klikatelné stejně jako v bio a ve zprávách.
     */
    private suspend fun describe(text: String): MessageBody {
        if (text.isBlank()) return MessageBody.Empty
        val entities = client.getTextEntities(text = text).toResult().getOrNull()?.entities ?: emptyArray()
        return FormattedText(text = text, entities = entities).toBody()
    }

    override suspend fun members(
        chatId: Long,
        query: String,
        offset: Int,
        limit: Int,
        filter: MemberFilter,
    ): Result<MemberPage> =
        runCatching {
            val search = query.trim()
            val chat = client.getChat(chatId = chatId).toResult().getOrThrow()
            val type = chat.type
            if (filter != MemberFilter.Recent) {
                // Základní skupina vyhozené ani omezené nevede; prázdný seznam je pravda.
                if (type !is ChatTypeSupergroup) return@runCatching MemberPage(emptyList(), nextOffset = null)
                return@runCatching removedMembers(type.supergroupId, filter, search, offset, limit)
            }
            if (type !is ChatTypeSupergroup) {
                // Základní skupina vydá všechny naráz; stránkovat se nemá co.
                val found = client.searchChatMembers(
                    chatId = chatId,
                    query = search,
                    limit = MAX_MEMBERS_REQUEST,
                    filter = null,
                ).toResult().getOrThrow()
                val members = found.members.filterNotNull().toProfileMembers()
                return@runCatching MemberPage(
                    members = if (search.isEmpty()) members.sortedBy { it.role.ordinal } else members,
                    nextOffset = null,
                )
            }

            val page = client.getSupergroupMembers(
                supergroupId = type.supergroupId,
                filter = if (search.isEmpty()) SupergroupMembersFilterRecent() else SupergroupMembersFilterSearch(query = search),
                offset = offset,
                limit = limit.coerceIn(1, MAX_MEMBERS_REQUEST),
            ).toResult().getOrThrow()
            val raw = page.members.filterNotNull()
            // Konec: prázdná stránka, nebo server říká, že víc jich není. Posun z SUROVÉ odpovědi.
            val next = offset + raw.size
            val nextOffset = next.takeIf { raw.isNotEmpty() && it < page.totalCount }

            /*
             * Vlastník a správci napřed, jen na první stránce bez dotazu. Nedávní je vracejí
             * někde mezi ostatními; setřídit je nejde, protože další stránky přicházejí až potom.
             * Selhání tohohle dotazu stránku nezahodí — správci se pak objeví mezi nedávnými.
             */
            val admins = if (offset == 0 && search.isEmpty()) {
                client.getSupergroupMembers(
                    supergroupId = type.supergroupId,
                    filter = SupergroupMembersFilterAdministrators(),
                    offset = 0,
                    limit = MAX_MEMBERS_REQUEST,
                ).toResult().getOrNull()?.members?.filterNotNull().orEmpty()
                    .toProfileMembers()
                    .sortedBy { it.role.ordinal }
            } else {
                emptyList()
            }
            MemberPage(
                members = (admins + raw.toProfileMembers()).distinctBy { it.sender.id },
                nextOffset = nextOffset,
            )
        }

    /**
     * Stránka omezených nebo vyhozených. Filtr `Banned` / `Restricted` bere dotaz rovnou (hledá
     * se jen mezi nimi), takže samostatné hledání jako u běžných členů potřeba není.
     */
    private suspend fun removedMembers(
        supergroupId: Long,
        filter: MemberFilter,
        query: String,
        offset: Int,
        limit: Int,
    ): MemberPage {
        val page = client.getSupergroupMembers(
            supergroupId = supergroupId,
            filter = if (filter == MemberFilter.Banned) {
                SupergroupMembersFilterBanned(query = query)
            } else {
                SupergroupMembersFilterRestricted(query = query)
            },
            offset = offset,
            limit = limit.coerceIn(1, MAX_MEMBERS_REQUEST),
        ).toResult().getOrThrow()
        val raw = page.members.filterNotNull()
        val next = offset + raw.size
        val members = raw.mapNotNull { member ->
            val userId = (member.memberId as? MessageSenderUser)?.userId ?: return@mapNotNull null
            val until = when (val status = member.status) {
                is ChatMemberStatusBanned -> status.bannedUntilDate
                is ChatMemberStatusRestricted -> status.restrictedUntilDate
                // Mezitím ho někdo vpustil zpátky nebo omezení zrušil.
                else -> return@mapNotNull null
            }
            client.memberInfo(userId)?.let { (sender, isBot) ->
                ProfileMember(
                    sender = sender,
                    role = MemberRole.Member,
                    isBot = isBot,
                    until = until.takeIf { it != FOREVER },
                )
            }
        }
        return MemberPage(
            members = members.distinctBy { it.sender.id },
            nextOffset = next.takeIf { raw.isNotEmpty() && it < page.totalCount },
        )
    }

    private suspend fun List<ChatMember>.toProfileMembers(): List<ProfileMember> = mapNotNull { member ->
        val userId = (member.memberId as? MessageSenderUser)?.userId ?: return@mapNotNull null
        val role = when (member.status) {
            is ChatMemberStatusCreator -> MemberRole.Owner
            is ChatMemberStatusAdministrator -> MemberRole.Admin
            // Kdo odešel nebo byl vyhozen, člen není.
            is ChatMemberStatusLeft, is ChatMemberStatusBanned -> return@mapNotNull null
            else -> MemberRole.Member
        }
        client.memberInfo(userId)?.let { (sender, isBot) ->
            ProfileMember(
                sender = sender,
                role = role,
                tag = member.tag.trim().ifEmpty { null },
                isBot = isBot,
            )
        }
    }

    // --- Správa členů ---

    override suspend fun member(chatId: Long, userId: Long): Result<MemberDetail> = runCatching {
        val chat = client.getChat(chatId = chatId).toResult().getOrThrow()
        val kind = chat.memberGroupKind()
            ?: error("Chat $chatId nemá členy, které by šlo spravovat.")
        val chatMember = client.getChatMember(chatId = chatId, memberId = MessageSenderUser(userId = userId))
            .toResult().getOrThrow()
        val (sender, isBot) = client.memberInfo(userId) ?: error("Uživatele $userId se nepodařilo načíst.")
        val status = chatMember.status
        val restricted = status as? ChatMemberStatusRestricted
        val isForum = (chat.type as? ChatTypeSupergroup)?.let { type ->
            client.getSupergroup(supergroupId = type.supergroupId).toResult().getOrNull()?.isForum
        } == true

        MemberDetail(
            chatId = chatId,
            userId = userId,
            name = sender.title,
            avatarFileId = sender.avatarFileId,
            isBot = isBot,
            role = status.role(),
            kind = kind,
            isForum = isForum,
            tag = chatMember.tag.trim().ifEmpty { null },
            // Kdo správce není, dostane běžnou moderátorskou sadu jako výchozí nabídku; ve skupině
            // s tématy k ní patří i jejich správa, jinde to právo nedává smysl.
            adminRights = (status as? ChatMemberStatusAdministrator)?.rights?.toAdminRights()
                ?: AdminRights.Default.copy(manageTopics = isForum),
            // Omezený člen má vlastní práva, ostatní výchozí práva skupiny.
            permissions = (restricted?.permissions ?: chat.permissions).toGroupPermissions(),
            isRestricted = restricted != null,
            restrictedUntil = restricted?.restrictedUntilDate?.takeIf { it != FOREVER },
            actions = memberActions(
                own = client.ownMemberStatus(chat),
                target = TargetMember(
                    role = status.role(),
                    canBeEdited = (status as? ChatMemberStatusAdministrator)?.canBeEdited == true,
                    isSelf = userId == client.getMe().toResult().getOrNull()?.id,
                    isBot = isBot,
                ),
                kind = kind,
            ),
        )
    }

    /**
     * Změna člena a změna plných údajů skupiny. Počet členů nese `SupergroupFullInfo`, a ten má
     * TDLib v keši až minutu — přečíst ho hned po vyhození vrátí starý počet. Když se změní,
     * TDLib pošle `UpdateSupergroupFullInfo`, a teprve na ten profil počet opraví.
     */
    /**
     * Odkud se profil skládá, se zjistí z druhu chatu: u člověka (i v tajném chatu) jeho `User`
     * a `UserFullInfo`, u skupiny její `BasicGroup` / `Supergroup`. Plné info skupin hlídá už
     * [memberUpdates], tady by bylo podruhé.
     */
    override fun profileUpdates(chatId: Long): Flow<Unit> = flow {
        // Bez chatu aspoň první signál: na něj se profil čte poprvé (a ohlásí chybu).
        val chat = client.getChat(chatId = chatId).toResult().getOrNull() ?: return@flow emit(Unit)
        val type = chat.type
        val userId = when (type) {
            is ChatTypePrivate -> type.userId
            is ChatTypeSecret -> type.userId
            else -> null
        }
        emitAll(holder.changes { it.changesProfile(chatId, type, userId) })
    }

    override fun memberUpdates(chatId: Long): Flow<Unit> = merge(
        holder.updates { chatMemberUpdates }.filter { it.chatId == chatId }.map { },
        holder.updates { supergroupFullInfoUpdates }.filter { supergroupChatId(it.supergroupId) == chatId }.map { },
        holder.updates { basicGroupFullInfoUpdates }.filter { -it.basicGroupId == chatId }.map { },
    )

}

/** Role z postavení člena; `when` bez `else`, takže nový stav v TDLib rozbije překlad. */
internal fun ChatMemberStatus.role(): MemberRole = when (this) {
    is ChatMemberStatusCreator -> MemberRole.Owner
    is ChatMemberStatusAdministrator -> MemberRole.Admin
    is ChatMemberStatusMember, is ChatMemberStatusRestricted -> MemberRole.Member
    // Kdo odešel nebo byl vyhozen, členem není; role „Member" je tu jen proto, aby se
    // nabídka dala postavit — co s ním jde dělat, rozhoduje `memberActions`.
    is ChatMemberStatusLeft, is ChatMemberStatusBanned -> MemberRole.Member
}

private fun ChatAdministratorRights.toAdminRights() = AdminRights(
    changeInfo = canChangeInfo,
    postMessages = canPostMessages,
    editMessages = canEditMessages,
    deleteMessages = canDeleteMessages,
    restrictMembers = canRestrictMembers,
    inviteUsers = canInviteUsers,
    pinMessages = canPinMessages,
    promoteMembers = canPromoteMembers,
    anonymous = isAnonymous,
    manageTopics = canManageTopics,
)

internal fun ChatPermissions.toGroupPermissions() = GroupPermissions(
    sendMessages = canSendBasicMessages,
    sendPhotos = canSendPhotos,
    sendVideos = canSendVideos,
    sendDocuments = canSendDocuments,
    sendVoiceNotes = canSendVoiceNotes,
    sendVideoNotes = canSendVideoNotes,
    sendStickers = canSendOtherMessages,
    sendPolls = canSendPolls,
    react = canReactToMessages,
    inviteUsers = canInviteUsers,
    pinMessages = canPinMessages,
    changeInfo = canChangeInfo,
)
