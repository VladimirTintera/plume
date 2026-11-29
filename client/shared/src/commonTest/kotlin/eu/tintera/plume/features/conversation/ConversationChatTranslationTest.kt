package eu.tintera.plume.features.conversation

import co.touchlab.kermit.Logger
import eu.tintera.plume.core.language.LanguageDetector
import eu.tintera.plume.core.settings.UnimplementedAccountSettings
import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType
import eu.tintera.plume.core.telegram.testMessage
import eu.tintera.plume.core.translation.OnDeviceTranslator
import eu.tintera.plume.core.translation.TranslationPack
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationChatTranslationTest {

    /** Rozpozná jazyk podle předpony textu („en:", „pl:", „cs:"); krátký text bez předpony nepozná. */
    private val detector = LanguageDetector { text -> text.substringBefore(':', "").takeIf { it.length == 2 } }

    private class Translator(downloaded: Set<String>) : OnDeviceTranslator {
        val packs = downloaded.toMutableSet()
        val translated = mutableListOf<String>()
        override fun supports(language: String) = language in setOf("cs", "en", "pl")
        override suspend fun hasModels(source: String, target: String) = (source == "en" || source in packs) && (target == "en" || target in packs)
        override suspend fun download(source: String, target: String): Result<Unit> {
            packs += source
            packs += target
            return Result.success(Unit)
        }
        override suspend fun translate(text: String, source: String, target: String): Result<String> {
            translated += text
            return Result.success("[$target] ${text.substringAfter(':')}")
        }
        override suspend fun downloadedPacks(): List<TranslationPack> = packs.map { TranslationPack(it, null) }
        override suspend fun deletePack(language: String) = Result.success(Unit)
    }

    private class Account(initial: Set<Long>) : UnimplementedAccountSettings() {
        val chats = MutableStateFlow<Set<Long>?>(initial)
        override val translatedChats: StateFlow<Set<Long>?> get() = chats
        override fun setChatTranslated(chatId: Long, translated: Boolean) {
            chats.value = if (translated) chats.value.orEmpty() + chatId else chats.value.orEmpty() - chatId
        }
    }

    private fun TestScope.part(state: MutableStateFlow<ConversationState>, translator: Translator, account: Account = Account(emptySet())) =
        ConversationChatTranslation(
            chatId = TEST_CHAT,
            state = state,
            // Odběr zpráv běží napořád; `runCurrent`, ne `advanceUntilIdle` — to úlohy na pozadí nepouští.
            scope = backgroundScope,
            account = account,
            translator = translator,
            detector = detector,
            target = { "cs" },
            logger = Logger.withTag("test"),
        )

    @Test
    fun translatesForeignMessagesAndKeepsOwnLanguage() = runTest {
        val state = testState(
            testMessage(1, text = "en:Hello there"),
            testMessage(2, text = "cs:Ahoj"),
            testMessage(3, text = "ok"),
            testMessage(4, text = "Jo", outgoing = true),
        )
        val translator = Translator(downloaded = setOf("cs"))
        val account = Account(emptySet())
        part(state, translator, account).start()
        runCurrent()

        val translations = state.value.chatTranslation!!.translations
        assertEquals("[cs] Hello there", translations.getValue(1).text)
        assertTrue(2L !in translations, "zpráva v cílovém jazyce zůstane")
        assertEquals("[cs] ok", translations.getValue(3).text, "krátká příchozí dostane převládající jazyk chatu")
        assertTrue(4L !in translations, "vlastní krátká zpráva se nepřekládá z cizího jazyka")
        assertEquals(setOf(TEST_CHAT), account.chats.value, "zapnutí se pamatuje")
    }

    @Test
    fun missingPackIsOfferedAndDownloaded() = runTest {
        val state = testState(testMessage(1, text = "pl:Dzień dobry"))
        val translator = Translator(downloaded = emptySet())
        val part = part(state, translator)
        part.start()
        runCurrent()
        assertEquals(setOf("pl", "cs"), state.value.chatTranslation!!.missing, "chybí zdroj i cíl")
        assertTrue(translator.translated.isEmpty())

        part.downloadMissing()
        runCurrent()
        assertEquals("[cs] Dzień dobry", state.value.chatTranslation!!.translations.getValue(1).text)
        assertTrue(state.value.chatTranslation!!.missing.isEmpty())
    }

    @Test
    fun missingTargetIsNamedNotTheSource() = runTest {
        val state = testState(testMessage(1, text = "en:Good morning"))
        part(state, Translator(downloaded = emptySet())).start()
        runCurrent()
        assertEquals(setOf("cs"), state.value.chatTranslation!!.missing, "angličtina je vestavěná, chybí čeština")
    }

    @Test
    fun newAndEditedMessagesFollowAndStopForgets() = runTest {
        val state = testState(testMessage(1, text = "en:One"))
        val account = Account(emptySet())
        val part = part(state, Translator(setOf("cs")), account)
        part.start()
        runCurrent()
        state.value = state.value.copy(messages = listOf(testMessage(2, text = "en:Two"), testMessage(1, text = "en:One, edited")))
        runCurrent()
        val translations = state.value.chatTranslation!!.translations
        assertEquals("[cs] Two", translations.getValue(2).text)
        assertEquals("[cs] One, edited", translations.getValue(1).text)

        part.stop()
        assertNull(state.value.chatTranslation)
        assertEquals(emptySet(), account.chats.value)
    }

    @Test
    fun restoresRememberedChat() = runTest {
        val state = testState(testMessage(1, text = "en:Hi"))
        part(state, Translator(setOf("cs")), Account(setOf(TEST_CHAT))).restore()
        runCurrent()
        assertEquals("[cs] Hi", state.value.chatTranslation!!.translations.getValue(1).text)
    }

    @Test
    fun blocksShowTranslationUnlessOriginal() {
        val messages = listOf(testMessage(1, text = "Hello"), testMessage(2, text = "Ahoj"))
        val translation = ChatTranslation("cs", translations = mapOf(1L to TranslatedText("Ahoj", emptyList())))
        val shown = messages.withTranslations(translation)
        assertEquals(listOf("Ahoj", "Ahoj"), shown.map { it.text })
        assertSame(messages, messages.withTranslations(translation.copy(showOriginal = true)))
        assertSame(messages, messages.withTranslations(null))
    }

    @Test
    fun linksSurviveTranslationFormattingDoesNot() {
        val original = "See https://example.com and @jana now"
        val entities = listOf(
            MessageEntity(4, 19, MessageEntityType.Link("https://example.com")),
            MessageEntity(28, 5, MessageEntityType.Mention("jana")),
            MessageEntity(0, 3, MessageEntityType.Bold),
        )
        val carried = carryLinks(original, entities, "Podívej se na https://example.com a @jana hned")
        assertEquals(listOf(14, 36), carried.map { it.offset })
        assertTrue(carried.none { it.type == MessageEntityType.Bold })
        assertTrue(carryLinks(original, entities, "Úplně jiný text").isEmpty())
    }
}
