package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.Chat
import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.ChatNotificationSettings
import dev.g000sha256.tdl.dto.NotificationSettingsScope
import dev.g000sha256.tdl.dto.NotificationSettingsScopeChannelChats
import dev.g000sha256.tdl.dto.NotificationSettingsScopeGroupChats
import dev.g000sha256.tdl.dto.NotificationSettingsScopePrivateChats
import dev.g000sha256.tdl.dto.OptionValueBoolean
import dev.g000sha256.tdl.dto.ScopeNotificationSettings
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlin.time.Clock
import kotlin.time.Duration

/** Nastavení notifikací nad TDLib. */
class TdlNotificationSettingsRepository(
    private val holder: TelegramClientHolder,
) : NotificationSettingsRepository {

    private val logger = Logger.withTag("NotificationSettings")

    private val client: TdlClient get() = holder.client

    /**
     * Update se nepřekládá, jen spouští nové čtení — a odběr stojí PŘED prvním čtením, aby se
     * změna mezi nimi neztratila. Změna z jiného zařízení i vlastní zápis přijdou touž cestou.
     */
    override fun scopeSettings(scope: NotificationScope): Flow<ScopeSettings?> =
        holder.updates { scopeNotificationSettingsUpdates }
            .filter { it.scope.toDomain() == scope }
            .map { }
            .onStart { emit(Unit) }
            .map {
                client.getScopeNotificationSettings(scope = scope.toTdl())
                    .toResult()
                    .onFailure { logger.w(it) { "Nastavení rozsahu $scope se nepodařilo přečíst." } }
                    .getOrNull()
                    ?.toDomain()
            }

    /**
     * Rozsah se zapisuje **celým objektem**, stejně jako ztlumení chatu. Co v [ScopeSettings]
     * není (zvuk, zvuk příběhů), se přenese z aktuálního stavu — jinak by se uživateli tiše
     * přepsal třeba zvuk nastavený v jiném klientovi.
     */
    override suspend fun setScopeSettings(scope: NotificationScope, settings: ScopeSettings): Result<Unit> {
        val current = client.getScopeNotificationSettings(scope = scope.toTdl()).toResult()
            .getOrElse { return Result.failure(it) }
        val updated = ScopeNotificationSettings(
            muteFor = if (settings.enabled) 0 else MUTE_FOREVER,
            soundId = current.soundId,
            showPreview = settings.showPreview,
            useDefaultMuteStories = settings.storyAlerts == StoryAlerts.TopContacts,
            // U „nejčastějších kontaktů" `muteStories` nic neznamená; nechá se, jak bylo.
            muteStories = when (settings.storyAlerts) {
                StoryAlerts.TopContacts -> current.muteStories
                StoryAlerts.All -> false
                StoryAlerts.None -> true
            },
            storySoundId = current.storySoundId,
            showStoryPoster = settings.showStoryPoster,
            disablePinnedMessageNotifications = !settings.pinnedMessages,
            disableMentionNotifications = !settings.mentions,
        )
        if (onlyStoriesDiffer(current, updated)) {
            // Obcházka chyby TDLib: změna JEN v příbězích se zahodí — viz [onlyStoriesDiffer].
            // Napřed se zapíše s maličko jiným ztlumením (TDLib změnu vezme a pošle na server
            // celé nastavení i s příběhy), pak se ztlumení vrátí.
            write(scope, updated.withMuteFor(nudgedMuteFor(current.muteFor))).onFailure { return Result.failure(it) }
        }
        return write(scope, updated)
    }

    private suspend fun write(scope: NotificationScope, settings: ScopeNotificationSettings): Result<Unit> =
        client.setScopeNotificationSettings(scope = scope.toTdl(), notificationSettings = settings)
            .toResult()
            .map { }
            .onFailure { logger.w(it) { "Nastavení rozsahu $scope se nepodařilo uložit." } }

    override suspend fun exceptions(scope: NotificationScope): Result<List<NotificationException>> =
        client.getChatNotificationSettingsExceptions(scope = scope.toTdl(), compareSound = false)
            .toResult()
            .map { chats ->
                chats.chatIds.toList().mapNotNull { chatId ->
                    val chat = client.getChat(chatId).toResult().getOrNull() ?: return@mapNotNull null
                    val settings = chat.notificationSettings
                    NotificationException(
                        chatId = chat.id,
                        title = chat.title,
                        avatarFileId = chat.photo?.small?.id,
                        kind = chat.type.chatKind(),
                        state = when {
                            settings.useDefaultMuteFor -> ExceptionState.Custom
                            settings.muteFor > 0 -> ExceptionState.Muted
                            else -> ExceptionState.Enabled
                        },
                    )
                }
            }
            .onFailure { logger.w(it) { "Výjimky rozsahu $scope se nepodařilo načíst." } }

    /** Všechny `useDefault*` zapnuté: chat jede celý podle rozsahu, včetně zvuku. */
    override suspend fun resetToDefault(chatId: Long): Result<Unit> =
        client.setChatNotificationSettings(
            chatId = chatId,
            notificationSettings = defaultChatNotificationSettings(),
        )
            .toResult()
            .map { }
            .onFailure { logger.w(it) { "Nastavení chatu $chatId se nepodařilo vrátit." } }

    /** Rozsahy se ozvou updatem ([scopeSettings]), výjimky si volající přečte znovu. */
    override suspend fun resetAll(): Result<Unit> =
        client.resetAllNotificationSettings()
            .toResult()
            .map { }
            .onFailure { logger.w(it) { "Nastavení notifikací se nepodařilo obnovit." } }

    /** Nenastavená volba přijde jako `OptionValueEmpty` — tedy „nevypnuto". */
    override suspend fun contactJoinedEnabled(): Result<Boolean> =
        client.getOption(name = CONTACT_JOINED_OPTION)
            .toResult()
            .map { (it as? OptionValueBoolean)?.value != true }

    override suspend fun setContactJoinedEnabled(enabled: Boolean): Result<Unit> =
        client.setOption(name = CONTACT_JOINED_OPTION, value = OptionValueBoolean(value = !enabled))
            .toResult()
            .map { }
            .onFailure { logger.w(it) { "Volbu o nových kontaktech se nepodařilo uložit." } }

    /**
     * Čte se znovu na změnu chatu i na změnu rozsahu — chat, který jede podle rozsahu, se
     * s ním mění. Odběr stojí před prvním čtením, stejně jako u rozsahu samotného.
     */
    override fun chatSettings(chatId: Long): Flow<ChatNotificationPrefs?> =
        merge(
            holder.updates { chatNotificationSettingsUpdates }.filter { it.chatId == chatId }.map { },
            holder.updates { scopeNotificationSettingsUpdates }.map { },
        )
            .onStart { emit(Unit) }
            .map { readChatSettings(chatId) }

    private suspend fun readChatSettings(chatId: Long): ChatNotificationPrefs? {
        val chat = client.getChat(chatId).toResult()
            .onFailure { logger.w(it) { "Chat $chatId se nepodařilo přečíst." } }
            .getOrNull() ?: return null
        val scope = chat.notificationScope()
        val defaults = readScope(scope) ?: return null
        return notificationPrefs(
            own = chat.notificationSettings,
            inherited = null,
            scopeDefaults = defaults,
            scope = scope,
            nowEpochSeconds = Clock.System.now().epochSeconds,
        )
    }

    private fun Chat.notificationScope(): NotificationScope = when (type.chatKind()) {
        ChatKind.Private -> NotificationScope.Private
        ChatKind.Group -> NotificationScope.Groups
        ChatKind.Channel -> NotificationScope.Channels
    }

    override suspend fun setChatOption(chatId: Long, option: ChatNotificationOption, value: Boolean): Result<Unit> {
        val current = client.getChat(chatId).toResult().getOrElse { return Result.failure(it) }.notificationSettings
        return client.setChatNotificationSettings(chatId = chatId, notificationSettings = current.withOption(option, value))
            .toResult()
            .map { }
            .onFailure { logger.w(it) { "Nastavení chatu $chatId se nepodařilo uložit." } }
    }

    override suspend fun setChatSound(chatId: Long, soundId: Long?): Result<Unit> {
        val current = client.getChat(chatId).toResult().getOrElse { return Result.failure(it) }.notificationSettings
        return client.setChatNotificationSettings(chatId = chatId, notificationSettings = current.withSound(soundId))
            .toResult()
            .map { }
            .onFailure { logger.w(it) { "Zvuk chatu $chatId se nepodařilo uložit." } }
    }

    /**
     * Téma se mění se sebou, se skupinou i s výchozím nastavením skupin — každá z těch vrstev
     * může rozhodnout o volbě, kterou téma nemá vlastní ([notificationPrefs]).
     */
    override fun topicSettings(chatId: Long, topicId: Int): Flow<ChatNotificationPrefs?> =
        merge(
            // Jen změna: `readTopicSettings` čte téma a to samo vyvolá update (viz [forumTopicChanges]).
            holder.forumTopicChanges(chatId, topicId),
            holder.updates { chatNotificationSettingsUpdates }.filter { it.chatId == chatId }.map { },
            holder.updates { scopeNotificationSettingsUpdates }.map { },
        )
            .onStart { emit(Unit) }
            .map { readTopicSettings(chatId, topicId) }

    private suspend fun readTopicSettings(chatId: Long, topicId: Int): ChatNotificationPrefs? {
        val topic = client.getForumTopic(chatId = chatId, forumTopicId = topicId).toResult()
            .onFailure { logger.w(it) { "Téma $topicId ve skupině $chatId se nepodařilo přečíst." } }
            .getOrNull() ?: return null
        val chat = client.getChat(chatId).toResult().getOrNull() ?: return null
        // Témata má supergroupa (rozsah skupin) a chat s botem s vlákny (rozsah soukromých chatů).
        val scope = chat.notificationScope()
        val defaults = readScope(scope) ?: return null
        return notificationPrefs(
            own = topic.notificationSettings,
            inherited = chat.notificationSettings,
            scopeDefaults = defaults,
            scope = scope,
            nowEpochSeconds = Clock.System.now().epochSeconds,
        )
    }

    override suspend fun setTopicMute(chatId: Long, topicId: Int, duration: Duration?): Result<Unit> =
        updateTopic(chatId, topicId) { it.withMuteFor(duration?.inWholeSeconds?.toInt() ?: MUTE_FOREVER) }

    override suspend fun setTopicOption(chatId: Long, topicId: Int, option: ChatNotificationOption, value: Boolean): Result<Unit> =
        updateTopic(chatId, topicId) { it.withOption(option, value) }

    override suspend fun setTopicSound(chatId: Long, topicId: Int, soundId: Long?): Result<Unit> =
        updateTopic(chatId, topicId) { it.withSound(soundId) }

    /** Všechna `useDefault*` zapnutá: téma jede celé podle skupiny, včetně zvuku. */
    override suspend fun resetTopic(chatId: Long, topicId: Int): Result<Unit> =
        updateTopic(chatId, topicId) { defaultChatNotificationSettings() }

    /** Zápis celým objektem, přečteným z aktuálního tématu, jako u chatu. */
    private suspend fun updateTopic(
        chatId: Long,
        topicId: Int,
        change: (ChatNotificationSettings) -> ChatNotificationSettings,
    ): Result<Unit> {
        val current = client.getForumTopic(chatId = chatId, forumTopicId = topicId).toResult()
            .getOrElse { return Result.failure(it) }
            .notificationSettings
        return client.setForumTopicNotificationSettings(
            chatId = chatId,
            forumTopicId = topicId,
            notificationSettings = change(current),
        )
            .toResult()
            .map { }
            .onFailure { logger.w(it) { "Nastavení tématu $topicId ve skupině $chatId se nepodařilo uložit." } }
    }

    private suspend fun readScope(scope: NotificationScope): ScopeNotificationSettings? =
        client.getScopeNotificationSettings(scope = scope.toTdl()).toResult()
            .onFailure { logger.w(it) { "Nastavení rozsahu $scope se nepodařilo přečíst." } }
            .getOrNull()

    private fun NotificationScope.toTdl(): NotificationSettingsScope = when (this) {
        NotificationScope.Private -> NotificationSettingsScopePrivateChats()
        NotificationScope.Groups -> NotificationSettingsScopeGroupChats()
        NotificationScope.Channels -> NotificationSettingsScopeChannelChats()
    }

    private fun NotificationSettingsScope.toDomain(): NotificationScope = when (this) {
        is NotificationSettingsScopePrivateChats -> NotificationScope.Private
        is NotificationSettingsScopeGroupChats -> NotificationScope.Groups
        is NotificationSettingsScopeChannelChats -> NotificationScope.Channels
    }

    private fun ScopeNotificationSettings.toDomain() = ScopeSettings(
        enabled = muteFor == 0,
        showPreview = showPreview,
        pinnedMessages = !disablePinnedMessageNotifications,
        mentions = !disableMentionNotifications,
        soundId = soundId,
        storyAlerts = when {
            useDefaultMuteStories -> StoryAlerts.TopContacts
            muteStories -> StoryAlerts.None
            else -> StoryAlerts.All
        },
        showStoryPoster = showStoryPoster,
    )

    override suspend fun setScopeSound(scope: NotificationScope, soundId: Long): Result<Unit> {
        val current = client.getScopeNotificationSettings(scope = scope.toTdl()).toResult()
            .getOrElse { return Result.failure(it) }
        val updated = ScopeNotificationSettings(
            muteFor = current.muteFor,
            soundId = soundId,
            showPreview = current.showPreview,
            useDefaultMuteStories = current.useDefaultMuteStories,
            muteStories = current.muteStories,
            storySoundId = current.storySoundId,
            showStoryPoster = current.showStoryPoster,
            disablePinnedMessageNotifications = current.disablePinnedMessageNotifications,
            disableMentionNotifications = current.disableMentionNotifications,
        )
        return client.setScopeNotificationSettings(scope = scope.toTdl(), notificationSettings = updated)
            .toResult()
            .map { }
            .onFailure { logger.w(it) { "Zvuk rozsahu $scope se nepodařilo uložit." } }
    }

    private companion object {
        /** „Navždy" — stejná hodnota jako u ztlumení chatu. */
        const val MUTE_FOREVER = Int.MAX_VALUE

        /** Volba se jmenuje zápornou formou: `true` = NEupozorňovat. */
        const val CONTACT_JOINED_OPTION = "disable_contact_registered_notifications"
    }
}

/**
 * Upozornění chatu celá podle rozsahu (všechna `useDefault*`), včetně zvuku. Sdílí ho obnovení
 * výjimky v Nastavení i vrácení automaticky archivovaného chatu z pruhu nad konverzací.
 */
internal fun defaultChatNotificationSettings() = ChatNotificationSettings(
    useDefaultMuteFor = true,
    muteFor = 0,
    useDefaultSound = true,
    soundId = 0,
    useDefaultShowPreview = true,
    showPreview = false,
    useDefaultMuteStories = true,
    muteStories = false,
    useDefaultStorySound = true,
    storySoundId = 0,
    useDefaultShowStoryPoster = true,
    showStoryPoster = false,
    useDefaultDisablePinnedMessageNotifications = true,
    disablePinnedMessageNotifications = false,
    useDefaultDisableMentionNotifications = true,
    disableMentionNotifications = false,
)

/**
 * Liší se nastavení rozsahu JEN v příbězích? **TDLib takovou změnu zahodí**:
 * `NotificationSettingsManager::update_scope_notification_settings` (ověřeno ve zdroji, master
 * 2026-10) porovnává jen ztlumení, zvuk, náhled, připnuté a zmínky — pole příběhů
 * (`useDefaultMuteStories`, `muteStories`, `showStoryPoster`, zvuk příběhů) ne, takže se změna
 * neuloží ani nepošle na server. U chatu (`need_update_dialog_notification_settings`) je porovnává.
 */
internal fun onlyStoriesDiffer(current: ScopeNotificationSettings, updated: ScopeNotificationSettings): Boolean {
    val storiesDiffer = current.useDefaultMuteStories != updated.useDefaultMuteStories ||
        current.muteStories != updated.muteStories ||
        current.showStoryPoster != updated.showStoryPoster ||
        current.storySoundId != updated.storySoundId
    val restDiffers = current.muteFor != updated.muteFor ||
        current.soundId != updated.soundId ||
        current.showPreview != updated.showPreview ||
        current.disablePinnedMessageNotifications != updated.disablePinnedMessageNotifications ||
        current.disableMentionNotifications != updated.disableMentionNotifications
    return storiesDiffer && !restDiffers
}

/**
 * Ztlumení na chvilku jiné, aby TDLib změnu vzal: zapnutý rozsah na 1 s (kdyby druhý zápis
 * selhal, samo vyprší), ztlumený napořád na 10 let (pořád „navždy", viz [muteState]), ztlumený
 * dočasně o sekundu déle.
 */
internal fun nudgedMuteFor(muteFor: Int): Int = when {
    muteFor <= 0 -> 1
    muteFor > TEN_YEARS_SECONDS -> TEN_YEARS_SECONDS
    else -> muteFor + 1
}

private const val TEN_YEARS_SECONDS = 10 * 365 * 24 * 60 * 60

private fun ScopeNotificationSettings.withMuteFor(seconds: Int) = ScopeNotificationSettings(
    muteFor = seconds,
    soundId = soundId,
    showPreview = showPreview,
    useDefaultMuteStories = useDefaultMuteStories,
    muteStories = muteStories,
    storySoundId = storySoundId,
    showStoryPoster = showStoryPoster,
    disablePinnedMessageNotifications = disablePinnedMessageNotifications,
    disableMentionNotifications = disableMentionNotifications,
)
