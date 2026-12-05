package eu.tintera.plume.features.profile

import eu.tintera.plume.resources.profile_action_failed
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.AdminRights
import eu.tintera.plume.core.telegram.OwnershipTransferCheck
import eu.tintera.plume.resources.error_transfer_needs_password
import eu.tintera.plume.resources.error_transfer_too_fresh
import eu.tintera.plume.resources.error_transfer_too_fresh_wait
import eu.tintera.plume.resources.member_banned
import eu.tintera.plume.resources.member_dismissed
import eu.tintera.plume.resources.member_load_failed
import eu.tintera.plume.resources.member_rights_saved
import eu.tintera.plume.resources.member_unrestricted
import eu.tintera.plume.resources.member_transferred
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.ProfileRepository
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.waitUiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.profile_failed
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration
import org.jetbrains.compose.resources.StringResource
import kotlinx.coroutines.CoroutineScope

/**
 * Akce nad členem v profilu skupiny: listy člena, práva správce, omezení a vyhození, štítek
 * a předání vlastnictví.
 *
 * Část [ChatProfileViewModel] — ten na ni deleguje.
 */
internal class ProfileMemberActions(
    private val chatId: Long,
    private val state: MutableStateFlow<ChatProfileState>,
    private val scope: CoroutineScope,
    private val profiles: ProfileRepository,
    private val chats: ChatRepository,
    /** Přečte znovu seznam členů (po akci, která ho mění). */
    private val reloadMembers: () -> Unit,
    /** Přečte znovu profil i členy (po předání vlastnictví). */
    private val reloadProfile: () -> Unit,
    private val logger: Logger,
) {
    fun openMember(userId: Long) {
        scope.launch {
            chats.privateChat(userId)
                .onSuccess { target -> state.update { it.copy(openChat = target) } }
                .onFailure { failure -> state.update { it.copy(error = failure.reported(Res.string.profile_failed)) } }
        }
    }

    // --- Správa členů ---

    /**
     * Dlouhý stisk na členovi. Člen se načítá až teď: `getChatMember` je dotaz na server
     * a ptát se na každého ze seznamu dopředu by znamenalo dvě stě dotazů za otevření profilu.
     *
     * Nabídka se otevře, jen když má co ukázat ([MemberActions.any]) — běžnému členovi by se
     * jinak otevřel prázdný sheet a vypadalo by to jako chyba.
     */
    fun openMemberActions(userId: Long) {
        scope.launch {
            profiles.member(chatId, userId)
                .onSuccess { member -> if (member.actions.any) state.update { it.copy(memberSheet = member) } }
                .onFailure { failure ->
                    state.update { it.copy(error = failure.reported(Res.string.member_load_failed)) }
                }
        }
    }

    fun closeMemberActions() = state.update { it.copy(memberSheet = null) }

    /** Nabídka se zavře a obrazovka otevře práva správce, nebo omezení — podle [admin]. */
    fun openMemberRights(admin: Boolean) {
        val member = state.value.memberSheet ?: return
        state.update {
            it.copy(memberSheet = null, openMemberRights = MemberRightsTarget(member.userId, admin))
        }
    }

    fun consumeOpenMemberRights() = state.update { it.copy(openMemberRights = null) }

    /** Sesazení je uložení prázdných práv — vlastní volání na to TDLib nemá. */
    fun dismissAdmin() {
        val member = state.value.memberSheet ?: return
        state.update { it.copy(memberSheet = null) }
        runMemberAction(UiText(Res.string.member_dismissed, member.name)) {
            profiles.setAdminRights(chatId, member.userId, AdminRights())
        }
    }

    fun unrestrictMember() {
        val member = state.value.memberSheet ?: return
        state.update { it.copy(memberSheet = null) }
        runMemberAction(UiText(Res.string.member_unrestricted)) {
            profiles.unrestrictMember(chatId, member.userId)
        }
    }

    fun confirmBan() {
        val member = state.value.memberSheet ?: return
        state.update { it.copy(memberSheet = null, memberBan = member) }
    }

    fun cancelBan() = state.update { it.copy(memberBan = null) }

    /** Vyhození; [duration] `null` = navždy. */
    fun banMember(duration: Duration?) {
        val member = state.value.memberBan ?: return
        state.update { it.copy(memberBan = null) }
        runMemberAction(UiText(Res.string.member_banned, member.name)) {
            profiles.banMember(chatId, member.userId, duration)
        }
    }

    fun editMemberTag() {
        val member = state.value.memberSheet ?: return
        state.update { it.copy(memberSheet = null, memberTag = member) }
    }

    fun cancelMemberTag() = state.update { it.copy(memberTag = null) }

    fun setMemberTag(tag: String) {
        val member = state.value.memberTag ?: return
        state.update { it.copy(memberTag = null) }
        runMemberAction(UiText(Res.string.member_rights_saved)) {
            profiles.setMemberTag(chatId, member.userId, tag.trim())
        }
    }

    /**
     * Jestli převod vůbec jde, se ptáme PŘED otevřením dialogu: bez dvoufázového ověření
     * (nebo s čerstvě nastaveným heslem) to Telegram nedovolí a uživatel by psal heslo zbytečně.
     */
    fun startOwnershipTransfer() {
        val member = state.value.memberSheet ?: return
        state.update { it.copy(memberSheet = null) }
        scope.launch {
            profiles.canTransferOwnership()
                .onSuccess { check ->
                    when (check) {
                        OwnershipTransferCheck.Ready -> state.update { it.copy(memberTransfer = member) }
                        OwnershipTransferCheck.PasswordNeeded ->
                            state.update { it.copy(error = UiText(Res.string.error_transfer_needs_password)) }
                        // Kdy to půjde, říká server; bez toho by uživatel zkoušel naslepo.
                        is OwnershipTransferCheck.TooFresh -> state.update {
                            it.copy(
                                error = if (check.retryAfter > 0) {
                                    UiText(Res.string.error_transfer_too_fresh_wait, waitUiText(check.retryAfter))
                                } else {
                                    UiText(Res.string.error_transfer_too_fresh)
                                },
                            )
                        }
                    }
                }
                .onFailure { failure ->
                    state.update { it.copy(error = failure.reported(Res.string.profile_action_failed)) }
                }
        }
    }

    fun cancelOwnershipTransfer() = state.update { it.copy(memberTransfer = null) }

    /** Heslo jde rovnou do repository a nikde se nedrží — ani ve stavu, ani v logu. */
    fun transferOwnership(password: String) {
        val member = state.value.memberTransfer ?: return
        state.update { it.copy(transferBusy = true) }
        scope.launch {
            profiles.transferOwnership(chatId, member.userId, password)
                .onSuccess {
                    state.update {
                        it.copy(
                            memberTransfer = null,
                            transferBusy = false,
                            error = UiText(Res.string.member_transferred, member.name),
                        )
                    }
                    // Vlastníkem je teď někdo jiný, takže se změnila i naše vlastní práva.
                    reloadProfile()
                }
                .onFailure { failure ->
                    // Dialog zůstane otevřený: chybné heslo se opravuje na místě.
                    state.update {
                        it.copy(transferBusy = false, error = failure.reported(Res.string.profile_action_failed))
                    }
                }
        }
    }

    /**
     * Akce nad členem: po úspěchu se seznam členů ČTE ZNOVU, nepřepisuje se lokálně. Co změna
     * postavení udělala (a jestli server vůbec poslechl), ví jen server — stejně jako u relací
     * v Nastavení → Zařízení.
     */
    private fun runMemberAction(success: UiText, action: suspend () -> Result<Unit>) {
        scope.launch {
            action()
                .onSuccess {
                    state.update { it.copy(error = success) }
                    reloadMembers()
                }
                .onFailure { failure ->
                    state.update { it.copy(error = failure.reported(Res.string.profile_action_failed)) }
                }
        }
    }

    /** Surovou příčinu do logu, uživateli naše věta. */
    private fun Throwable.reported(message: StringResource): UiText {
        logger.w(this) { message.key }
        return userMessage(message)
    }
}
