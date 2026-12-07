package eu.tintera.plume.features.profile

import co.touchlab.kermit.Logger
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.notifications.NotificationPermission
import eu.tintera.plume.core.telegram.ChatNotificationOption
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.NotificationSettingsRepository
import eu.tintera.plume.core.telegram.ProfileRepository
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.auto_delete_failed
import eu.tintera.plume.resources.profile_mute_failed
import eu.tintera.plume.resources.settings_notif_error
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource

/**
 * Upozornění a automatické mazání v profilu: ztlumení (i na dobu), sheet notifikací chatu
 * s volbami a jejich obnovením, systémové nastavení konverzace a sheet automatického mazání.
 *
 * Část [ChatProfileViewModel] — ten na ni deleguje.
 */
internal class ProfileNotifications(
    private val slot: AccountSlot,
    private val chatId: Long,
    private val state: MutableStateFlow<ChatProfileState>,
    private val scope: CoroutineScope,
    private val profiles: ProfileRepository,
    private val chats: ChatRepository,
    private val notificationSettings: NotificationSettingsRepository,
    private val notificationPermission: NotificationPermission,
    private val logger: Logger,
) {
    /** Ztlumit / zapnout upozornění. Stav se nepřepisuje lokálně — potvrzení přijde updatem. */
    fun toggleMute() {
        val muted = state.value.muted ?: return
        scope.launch {
            chats.setMuted(chatId, !muted).onFailure { failure ->
                state.update { it.copy(error = failure.reported(Res.string.profile_mute_failed)) }
            }
        }
    }

    fun openAutoDeleteSheet() = state.update { it.copy(autoDeleteSheet = true) }

    fun closeAutoDeleteSheet() = state.update { it.copy(autoDeleteSheet = false) }

    /**
     * Nastaví automatické mazání (0 = vypnout). Sheet se zavře hned; stav v profilu se přepíše až
     * po potvrzení serveru — do chatu přibude servisní zpráva a na tom se nic předbíhat nemá.
     */
    fun setAutoDelete(seconds: Int) {
        state.update { it.copy(autoDeleteSheet = false) }
        if (seconds == state.value.profile?.autoDeleteTime) return
        scope.launch {
            profiles.setAutoDeleteTime(chatId, seconds)
                .onSuccess {
                    state.update { state -> state.copy(profile = state.profile?.copy(autoDeleteTime = seconds)) }
                }
                .onFailure { failure ->
                    state.update { it.copy(error = failure.reported(Res.string.auto_delete_failed)) }
                }
        }
    }

    fun openNotificationSheet() = state.update { it.copy(notificationSheet = true) }

    fun closeNotificationSheet() = state.update { it.copy(notificationSheet = false) }

    /** Ztlumení na dobu; `null` = navždy. Sheet se zavře — rozhodnuto, víc tam není co dělat. */
    fun mute(duration: Duration?) {
        state.update { it.copy(notificationSheet = false) }
        scope.launch {
            val result = if (duration == null) chats.setMuted(chatId, true) else chats.muteFor(chatId, duration)
            result.onFailure { failure -> state.update { it.copy(error = failure.reported(Res.string.profile_mute_failed)) } }
        }
    }

    fun unmute() {
        state.update { it.copy(notificationSheet = false) }
        scope.launch {
            chats.setMuted(chatId, false).onFailure { failure ->
                state.update { it.copy(error = failure.reported(Res.string.profile_mute_failed)) }
            }
        }
    }

    /** Přepínač v sheetu; stav se nepřepisuje lokálně, potvrzení přijde updatem chatu. */
    fun setNotificationOption(option: ChatNotificationOption, value: Boolean) {
        scope.launch {
            notificationSettings.setChatOption(chatId, option, value).onFailure { failure ->
                state.update { it.copy(error = failure.reported(Res.string.settings_notif_error)) }
            }
        }
    }

    fun resetNotifications() {
        scope.launch {
            notificationSettings.resetToDefault(chatId).onFailure { failure ->
                state.update { it.copy(error = failure.reported(Res.string.settings_notif_error)) }
            }
        }
    }

    val supportsConversationSettings: Boolean = notificationPermission.supportsChannelSettings

    fun openConversationSettings() {
        val prefs = state.value.notifications ?: return
        val title = state.value.profile?.title ?: return
        notificationPermission.openConversationSettings(slot, chatId, title, prefs.scope.channel, prefs.soundId)
    }

    private fun Throwable.reported(message: StringResource): UiText {
        logger.w(this) { message.key }
        return userMessage(message)
    }
}
