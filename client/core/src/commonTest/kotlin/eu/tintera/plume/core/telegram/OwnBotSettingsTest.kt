package eu.tintera.plume.core.telegram

import kotlin.test.Test
import kotlin.test.assertEquals

/** Změna jednoho nastavení vlastního bota ([OwnBotSettings.with]) nesahá na ostatní. */
class OwnBotSettingsTest {

    private val off = OwnBotSettings(
        canJoinGroups = false,
        canReadAllGroupMessages = false,
        isGuard = false,
        isInline = false,
        inlinePlaceholder = "",
        needLocation = false,
        supportsGuestQueries = false,
        hasTopics = false,
        allowsUsersToCreateTopics = false,
        hasTopicSidebar = false,
        canConnectToBusiness = false,
        canManageBots = false,
    )

    @Test
    fun kazdaZmenaMeniJenSvePole() {
        val changes = listOf(
            OwnBotSetting.JoinGroups(true) to off.copy(canJoinGroups = true),
            OwnBotSetting.ReadAllGroupMessages(true) to off.copy(canReadAllGroupMessages = true),
            OwnBotSetting.Guard(true) to off.copy(isGuard = true),
            OwnBotSetting.Inline(true) to off.copy(isInline = true),
            OwnBotSetting.InlinePlaceholder("Hledat…") to off.copy(inlinePlaceholder = "Hledat…"),
            OwnBotSetting.NeedLocation(true) to off.copy(needLocation = true),
            OwnBotSetting.GuestQueries(true) to off.copy(supportsGuestQueries = true),
            OwnBotSetting.Topics(true) to off.copy(hasTopics = true),
            OwnBotSetting.UsersCreateTopics(true) to off.copy(allowsUsersToCreateTopics = true),
            OwnBotSetting.TopicSidebar(true) to off.copy(hasTopicSidebar = true),
            OwnBotSetting.ConnectToBusiness(true) to off.copy(canConnectToBusiness = true),
            OwnBotSetting.ManageBots(true) to off.copy(canManageBots = true),
        )
        changes.forEach { (change, expected) -> assertEquals(expected, off.with(change), "$change") }
    }
}

/** Zápis příkazu vlastního bota ([OwnBotCommand.text]). */
class OwnBotCommandTest {
    @Test
    fun prikazSePiseSLomitkemBezJmenaBota() {
        assertEquals("/start", OwnBotCommand("start", "Spustí bota").text)
    }
}
