package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.Flow
import kotlin.time.Duration

/**
 * NotificationSettingsRepository pro testy: každé volání, které test nepřepsal, vyhodí chybu se jménem metody — test tak
 * hned řekne, na co ještě sahá. Po změně rozhraní stačí doplnit chybějící člen (překladač ho vyjmenuje).
 */
open class UnimplementedNotificationSettingsRepository : NotificationSettingsRepository {
    override fun scopeSettings(scope: NotificationScope): Flow<ScopeSettings?> = error("scopeSettings")
    override suspend fun setScopeSettings(scope: NotificationScope, settings: ScopeSettings): Result<Unit> = error("setScopeSettings")
    override suspend fun exceptions(scope: NotificationScope): Result<List<NotificationException>> = error("exceptions")
    override suspend fun resetToDefault(chatId: Long): Result<Unit> = error("resetToDefault")
    override suspend fun contactJoinedEnabled(): Result<Boolean> = error("contactJoinedEnabled")
    override suspend fun setContactJoinedEnabled(enabled: Boolean): Result<Unit> = error("setContactJoinedEnabled")
    override fun chatSettings(chatId: Long): Flow<ChatNotificationPrefs?> = error("chatSettings")
    override suspend fun setChatOption(chatId: Long, option: ChatNotificationOption, value: Boolean): Result<Unit> = error("setChatOption")
    override fun topicSettings(chatId: Long, topicId: Int): Flow<ChatNotificationPrefs?> = error("topicSettings")
    override suspend fun setTopicMute(chatId: Long, topicId: Int, duration: Duration?): Result<Unit> = error("setTopicMute")
    override suspend fun setTopicOption(chatId: Long, topicId: Int, option: ChatNotificationOption, value: Boolean): Result<Unit> =
        error("setTopicOption")
    override suspend fun resetTopic(chatId: Long, topicId: Int): Result<Unit> = error("resetTopic")
}
