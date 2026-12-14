package eu.tintera.plume.features.profile

import eu.tintera.plume.core.telegram.BotManagement
import eu.tintera.plume.core.telegram.OwnBot
import eu.tintera.plume.core.telegram.OwnBotSetting
import eu.tintera.plume.core.telegram.OwnBotSettings
import eu.tintera.plume.core.telegram.OwnBotTexts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Úprava vlastního bota ([BotEditViewModel]). */
class BotEditViewModelTest {

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val settings = OwnBotSettings(
        canJoinGroups = true,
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
    private val texts = OwnBotTexts(name = "Pomocník", about = "Pomáhá", description = "Umí pomáhat.")

    private class FakeBots(
        private val bot: OwnBot,
        private val settingResult: Result<Unit> = Result.success(Unit),
    ) : BotManagement {
        val settingChanges = mutableListOf<OwnBotSetting>()
        val textChanges = mutableListOf<Pair<OwnBotTexts, OwnBotTexts>>()

        override suspend fun ownBot(botUserId: Long): Result<OwnBot> = Result.success(bot)
        override suspend fun setBotSetting(botUserId: Long, change: OwnBotSetting): Result<Unit> {
            settingChanges += change
            return settingResult
        }
        override suspend fun setBotTexts(botUserId: Long, before: OwnBotTexts, after: OwnBotTexts): Result<Unit> {
            textChanges += before to after
            return Result.success(Unit)
        }
    }

    @Test
    fun nacteniVyplniPoleAUlozitJeVypnute() = runTest {
        val viewModel = BotEditViewModel(1, FakeBots(OwnBot(texts, settings)))
        advanceUntilIdle()
        assertEquals("Pomocník", viewModel.name)
        assertEquals(settings, viewModel.settings)
        assertFalse(viewModel.canSave)
    }

    @Test
    fun prepnutiSeUkazeHnedAOdejde() = runTest {
        val bots = FakeBots(OwnBot(texts, settings))
        val viewModel = BotEditViewModel(1, bots)
        advanceUntilIdle()
        viewModel.toggle(OwnBotSetting.Inline(true))
        assertTrue(viewModel.settings?.isInline == true)
        advanceUntilIdle()
        assertEquals(listOf<OwnBotSetting>(OwnBotSetting.Inline(true)), bots.settingChanges)
    }

    @Test
    fun nepovedenePrepnutiSeVratiAHlasiChybu() = runTest {
        val viewModel = BotEditViewModel(1, FakeBots(OwnBot(texts, settings), Result.failure(RuntimeException("INTERNAL"))))
        advanceUntilIdle()
        viewModel.toggle(OwnBotSetting.JoinGroups(false))
        advanceUntilIdle()
        assertTrue(viewModel.settings?.canJoinGroups == true)
        assertNotNull(viewModel.notice)
    }

    @Test
    fun ulozeniPosleZmeneneTextyANapovedu() = runTest {
        val bots = FakeBots(OwnBot(texts, settings.copy(isInline = true)))
        val viewModel = BotEditViewModel(1, bots)
        advanceUntilIdle()
        viewModel.about = "  Pomáhá rychle  "
        viewModel.placeholder = "Hledat…"
        assertTrue(viewModel.canSave)
        viewModel.save()
        advanceUntilIdle()
        assertEquals(listOf(texts to texts.copy(about = "Pomáhá rychle")), bots.textChanges)
        assertEquals(listOf<OwnBotSetting>(OwnBotSetting.InlinePlaceholder("Hledat…")), bots.settingChanges)
        assertTrue(viewModel.saved)
    }

    @Test
    fun prazdneJmenoNejdeUlozit() = runTest {
        val viewModel = BotEditViewModel(1, FakeBots(OwnBot(texts, settings)))
        advanceUntilIdle()
        viewModel.name = "  "
        assertFalse(viewModel.canSave)
    }
}
