package eu.tintera.plume.features.digest

import eu.tintera.ai.core.Generated
import eu.tintera.ai.core.ModelInfo
import eu.tintera.ai.core.ModelVariant
import eu.tintera.ai.core.OnDeviceAiStatus
import eu.tintera.plume.core.ai.AiModels
import eu.tintera.plume.core.ai.AiProvider
import eu.tintera.plume.core.ai.UnimplementedOnDeviceAi
import eu.tintera.plume.core.ai.channelDigestPrompt
import eu.tintera.plume.core.ai.digestLine
import eu.tintera.plume.core.settings.UnimplementedAppSettings
import eu.tintera.plume.core.telegram.ChatFolder
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.ChatListState
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.telegram.NotificationScope
import eu.tintera.plume.core.telegram.ScopeSettings
import eu.tintera.plume.core.telegram.UnimplementedChatRepository
import eu.tintera.plume.core.telegram.UnimplementedConversationRepository
import eu.tintera.plume.core.telegram.UnimplementedNotificationSettingsRepository
import eu.tintera.plume.core.telegram.testMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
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

@OptIn(ExperimentalCoroutinesApi::class)
class ChannelDigestViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val now = 1_800_000_000

    private fun chat(
        id: Long,
        kind: ChatKind = ChatKind.Channel,
        muted: Boolean = true,
        unread: Int = 3,
        ageSeconds: Int = 3600,
        muteIsDefault: Boolean = false,
    ) = ChatSummary(
        id = id,
        title = "Kanál $id",
        unreadCount = unread,
        lastMessagePreview = null,
        isPinned = false,
        order = id,
        avatarFileId = null,
        isMuted = muted,
        muteIsDefault = muteIsDefault,
        isMarkedAsUnread = false,
        kind = kind,
        lastMessageTimestamp = now - ageSeconds,
        presence = null,
        activity = null,
        draft = null,
        lastMessageId = id * 100,
    )

    private class FakeChats(list: List<ChatSummary>, val failRead: Boolean = false) : UnimplementedChatRepository() {
        private val state = MutableStateFlow<ChatListState>(ChatListState.Ready(list, canLoadMore = false))
        val read = mutableListOf<Long>()
        override fun chats(folder: ChatFolder): StateFlow<ChatListState> = state
        override suspend fun readChat(chatId: Long): Result<Unit> {
            if (failRead) return Result.failure(IllegalStateException("offline"))
            read += chatId
            return Result.success(Unit)
        }
    }

    private inner class FakeConversations : UnimplementedConversationRepository() {
        val asked = mutableListOf<Long>()
        override suspend fun history(chatId: Long, fromMessageId: Long, limit: Int, offset: Int): Result<List<ChatMessage>> {
            asked += chatId
            // Tři příspěvky od nejnovějšího, nejstarší přes dva dny starý.
            return Result.success(
                listOf(
                    testMessage(chatId * 100, text = "Nové $chatId").copy(timestamp = now - 60),
                    testMessage(chatId * 100 - 1, text = "Dřívější $chatId").copy(timestamp = now - 120),
                    testMessage(chatId * 100 - 2, text = "Předvčerejší $chatId").copy(timestamp = now - 2 * 86_400),
                ).take(limit),
            )
        }
    }

    /** Rozsah kanálů: [channelsEnabled] = upozornění zapnutá (`null` = nastavení nejde přečíst). */
    private class FakeNotifications(val channelsEnabled: Boolean? = true) : UnimplementedNotificationSettingsRepository() {
        override fun scopeSettings(scope: NotificationScope): Flow<ScopeSettings?> {
            assertEquals(NotificationScope.Channels, scope)
            return flowOf(
                channelsEnabled?.let {
                    ScopeSettings(enabled = it, showPreview = true, pinnedMessages = true, mentions = true)
                },
            )
        }
    }

    private class FakeSettings(enabled: Boolean = true, mutedOnly: Boolean = false) : UnimplementedAppSettings() {
        override val onDeviceAiEnabled: StateFlow<Boolean> = MutableStateFlow(enabled)
        override val onDeviceAiModels: StateFlow<AiModels> = MutableStateFlow(AiModels(enabled = setOf(AiProvider.GeminiNano)))
        override val digestMutedOnly = MutableStateFlow(mutedOnly)
        override fun setDigestMutedOnly(mutedOnly: Boolean) {
            digestMutedOnly.value = mutedOnly
        }
    }

    private class FakeAi(val status: OnDeviceAiStatus = OnDeviceAiStatus.Ready) : UnimplementedOnDeviceAi() {
        val prompts = mutableListOf<String>()
        override suspend fun status(variant: ModelVariant) = status
        override suspend fun info(variant: ModelVariant) = ModelInfo("test", null)
        override fun generate(variant: ModelVariant, prompt: String): Flow<Generated> {
            prompts += prompt
            return flow {
                emit(Generated("Shrnutí"))
                emit(Generated("Shrnutí kanálu."))
            }
        }
    }

    private fun model(
        chats: List<ChatSummary>,
        repository: FakeChats = FakeChats(chats),
        conversations: FakeConversations = FakeConversations(),
        notifications: FakeNotifications = FakeNotifications(),
        ai: FakeAi = FakeAi(),
        settings: FakeSettings = FakeSettings(),
        cache: ChannelDigestCache = ChannelDigestCache(),
    ) = ChannelDigestViewModel(repository, conversations, notifications, ai, settings, cache)

    @Test
    fun vybereVsechnyKanalySNeprectenymBezOhleduNaStari() {
        val picked = digestChannels(
            listOf(
                chat(1),
                chat(2, muted = false),
                chat(3, kind = ChatKind.Group),
                chat(4, unread = 0),
                chat(5, ageSeconds = 5 * 86_400),
                chat(6, ageSeconds = 60),
            ),
        )
        // Nejnovější napřed; neztlumený i dny starý kanál patří do přehledu taky.
        assertEquals(listOf(6L, 1L, 2L, 5L), picked.map { it.id })
    }

    @Test
    fun ztlumenyJeIKanalPodleRozsahu() = runTest(dispatcher) {
        val list = listOf(
            // Vlastní ztlumení.
            chat(1),
            // Podle výchozího nastavení kanálů.
            chat(2, muted = false, muteIsDefault = true, ageSeconds = 7200),
            // Vlastní „zapnuto" přebije ztlumené kanály.
            chat(3, muted = false, ageSeconds = 10_800),
        )
        val scopeMuted = model(list, notifications = FakeNotifications(channelsEnabled = false), settings = FakeSettings(enabled = false))
        val scopeOn = model(list, notifications = FakeNotifications(channelsEnabled = true), settings = FakeSettings(enabled = false))
        val unknown = model(list, notifications = FakeNotifications(channelsEnabled = null), settings = FakeSettings(enabled = false))
        advanceUntilIdle()

        assertEquals(listOf(true, true, false), scopeMuted.state.value.channels!!.map { it.isMuted })
        assertEquals(listOf(true, false, false), scopeOn.state.value.channels!!.map { it.isMuted })
        assertEquals(listOf(true, false, false), unknown.state.value.channels!!.map { it.isMuted })
    }

    @Test
    fun cipZtlumeneUkazeJenZtlumeneAPamatujeSi() = runTest(dispatcher) {
        val settings = FakeSettings(enabled = false)
        val model = model(listOf(chat(1), chat(2, muted = false, ageSeconds = 60)), settings = settings)
        advanceUntilIdle()
        assertEquals(listOf(2L, 1L), model.state.value.visible!!.map { it.chatId })

        model.setMutedOnly(true)
        assertEquals(listOf(1L), model.state.value.visible!!.map { it.chatId })
        assertTrue(settings.digestMutedOnly.value)
    }

    @Test
    fun shrneKanalyPoJednomAZapamatujeSi() = runTest(dispatcher) {
        val ai = FakeAi()
        val conversations = FakeConversations()
        val cache = ChannelDigestCache()
        val list = listOf(chat(1), chat(2, ageSeconds = 60))
        val first = model(list, conversations = conversations, ai = ai, cache = cache)
        advanceUntilIdle()

        val channels = first.state.value.channels!!
        assertEquals(DigestAi.Ready, first.state.value.ai)
        assertEquals(listOf(DigestSummary.Done("Shrnutí kanálu."), DigestSummary.Done("Shrnutí kanálu.")), channels.map { it.summary })
        // Do promptu nepřečtené příspěvky od nejstaršího, i ty starší než den.
        val prompt = ai.prompts.first()
        assertTrue(prompt.indexOf("Předvčerejší 2") < prompt.indexOf("Dřívější 2"))
        assertTrue(prompt.indexOf("Dřívější 2") < prompt.indexOf("Nové 2"))

        // Znovu otevřený přehled bere shrnutí z paměti, model nepouští.
        val again = model(list, conversations = conversations, ai = ai, cache = cache)
        advanceUntilIdle()
        assertEquals(2, ai.prompts.size)
        assertTrue(again.state.value.channels!!.all { it.summary is DigestSummary.Done })
    }

    @Test
    fun shrnujePoDavkachAShrnoutDalsiPridaDalsi() = runTest(dispatcher) {
        val ai = FakeAi()
        val list = (1L..BATCH + 3L).map { chat(it, ageSeconds = it.toInt() * 60) }
        val model = model(list, ai = ai)
        advanceUntilIdle()

        val summaries = model.state.value.channels!!.map { it.summary }
        assertEquals(BATCH, summaries.count { it is DigestSummary.Done })
        assertEquals(3, summaries.count { it == DigestSummary.NotRequested })
        assertTrue(model.state.value.canSummarizeMore)

        model.summarizeMore()
        advanceUntilIdle()
        assertTrue(model.state.value.channels!!.all { it.summary is DigestSummary.Done })
        assertFalse(model.state.value.canSummarizeMore)
        assertEquals(BATCH + 3, ai.prompts.size)
    }

    @Test
    fun prepnutiCipuShrneNapredViditelne() = runTest(dispatcher) {
        // Ztlumený kanál je až za první dávkou neztlumených.
        val list = (1L..BATCH.toLong()).map { chat(it, muted = false, ageSeconds = it.toInt() * 60) } +
            chat(99, ageSeconds = 86_400)
        val model = model(list, settings = FakeSettings(mutedOnly = true))
        advanceUntilIdle()

        val muted = model.state.value.channels!!.single { it.chatId == 99L }
        assertEquals(DigestSummary.Done("Shrnutí kanálu."), muted.summary)
    }

    @Test
    fun prectenyKanalZmiziZPrehledu() = runTest(dispatcher) {
        val repository = FakeChats(listOf(chat(1), chat(2, muted = false, ageSeconds = 60)))
        val model = model(emptyList(), repository = repository, settings = FakeSettings(enabled = false))
        advanceUntilIdle()

        model.markRead(1)
        advanceUntilIdle()
        assertEquals(listOf(2L), model.state.value.channels!!.map { it.chatId })

        model.markAllRead()
        advanceUntilIdle()
        assertEquals(listOf(1L, 2L), repository.read)
        assertTrue(model.state.value.channels!!.isEmpty())
    }

    @Test
    fun nepovedeneOznaceniNechaKanalAOhlasiSe() = runTest(dispatcher) {
        val model = model(emptyList(), repository = FakeChats(listOf(chat(1)), failRead = true), settings = FakeSettings(enabled = false))
        advanceUntilIdle()

        model.markRead(1)
        advanceUntilIdle()
        assertEquals(listOf(1L), model.state.value.channels!!.map { it.chatId })
        assertNotNull(model.state.value.error)
    }

    @Test
    fun bezModeluJenSeznam() = runTest(dispatcher) {
        val off = model(listOf(chat(1)), settings = FakeSettings(enabled = false))
        val missing = model(listOf(chat(1)), ai = FakeAi(OnDeviceAiStatus.Downloadable))
        advanceUntilIdle()

        assertEquals(DigestAi.Off, off.state.value.ai)
        assertEquals(DigestAi.Missing, missing.state.value.ai)
        assertEquals(listOf<DigestSummary>(DigestSummary.None), missing.state.value.channels!!.map { it.summary })
        assertFalse(missing.state.value.canSummarizeMore)
    }

    @Test
    fun promptBereNejnovejsiKdyzSeNevejde() {
        val prompt = channelDigestPrompt("Kanál", listOf("a".repeat(500), "b".repeat(500), "konec"), "cs", maxChars = 520)
        assertTrue("konec" in prompt && "b".repeat(500) in prompt)
        assertTrue("a".repeat(500) !in prompt)
        assertTrue("Czech" in prompt)
    }

    @Test
    fun odpovedNaJedenOdstavec() {
        assertEquals("První věta. Druhá věta.", digestLine("- První věta.\n- Druhá věta."))
    }
}
