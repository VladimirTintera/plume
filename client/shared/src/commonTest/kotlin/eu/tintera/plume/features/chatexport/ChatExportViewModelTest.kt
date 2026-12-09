package eu.tintera.plume.features.chatexport

import eu.tintera.plume.core.telegram.AccountInfo
import eu.tintera.plume.core.telegram.AccountRepository
import eu.tintera.plume.core.telegram.ChatInfo
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ContactLink
import eu.tintera.plume.core.telegram.EditableProfile
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.ProfilePhotoFile
import eu.tintera.plume.core.telegram.UnimplementedConversationRepository
import eu.tintera.plume.core.telegram.UnimplementedFileRepository
import eu.tintera.plume.core.telegram.UsernameCheck
import eu.tintera.plume.core.telegram.testMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.features.conversation.testChatInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ChatExportViewModelTest {

    private val main = StandardTestDispatcher()
    private val fs = FileSystem.SYSTEM
    private val root: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "plume-export-test-${Random.nextLong().toULong()}"

    @BeforeTest
    fun setUp() = Dispatchers.setMain(main)

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
        fs.deleteRecursively(root)
    }

    private class Repository(private val info: ChatInfo, private val all: List<ChatMessage>) : UnimplementedConversationRepository() {
        val requests = mutableListOf<Long>()

        override suspend fun chatInfo(chatId: Long) = Result.success(info)

        // Jako TDLib: od nejnovější, stránka ke starším, `from` sám ve výsledku občas je.
        override suspend fun history(chatId: Long, fromMessageId: Long, limit: Int, offset: Int): Result<List<ChatMessage>> {
            requests += fromMessageId
            val newest = all.sortedByDescending { it.id }
            val page = if (fromMessageId == 0L) newest else newest.filter { it.id <= fromMessageId }
            return Result.success(page.take(2))
        }

        override suspend fun firstMessageFrom(chatId: Long, epochSeconds: Int): Result<Long?> =
            Result.success(all.filter { it.timestamp >= epochSeconds }.minByOrNull { it.timestamp }?.id)
    }

    private inner class Files(private val photo: Path) : UnimplementedFileRepository() {
        override fun file(fileId: Int): Flow<FileState> = flowOf(FileState.Ready(photo.toString()))
    }

    private class Accounts : AccountRepository {
        override val account: Flow<AccountInfo?> = flowOf(AccountInfo(id = 1, firstName = "Vlastní", lastName = "Jméno", phoneNumber = "", username = null))
        override suspend fun editableProfile(): Result<EditableProfile> = Result.failure(UnsupportedOperationException())
        override suspend fun setName(firstName: String, lastName: String) = Result.success(Unit)
        override suspend fun setUsername(username: String) = Result.success(Unit)
        override suspend fun checkUsername(username: String): Result<UsernameCheck> = Result.failure(UnsupportedOperationException())
        override suspend fun setBio(bio: String) = Result.success(Unit)
        override suspend fun setPhoto(photo: ProfilePhotoFile) = Result.success(Unit)
        override suspend fun deletePhoto() = Result.success(Unit)
        override suspend fun contactLink(): Result<ContactLink> = Result.failure(UnsupportedOperationException())
    }

    private fun viewModel(info: ChatInfo, messages: List<ChatMessage>, photo: Path, repository: Repository = Repository(info, messages)) = ChatExportViewModel(
        chatId = info.id,
        repository = repository,
        files = Files(photo),
        accounts = Accounts(),
        fileSystem = fs,
        workRoot = root / "work",
        io = main,
        zone = TimeZone.UTC,
        now = { 1_700_000_000 },
        resolve = { text -> (text as? UiText.Raw)?.text ?: "text" },
    )

    @Test
    fun exportsSaveableMessagesWithPhotos() = runTest(main) {
        fs.createDirectories(root)
        val photo = root / "source.jpg"
        fs.write(photo) { writeUtf8("jpeg") }
        val messages = listOf(
            testMessage(1, text = "první", outgoing = true),
            testMessage(2, text = "chráněná").copy(canBeSaved = false),
            testMessage(3, text = "").copy(media = MessageMedia.Photo(fileId = 1, thumbnailFileId = null, fullFileId = 9, width = 4, height = 3)),
            testMessage(4, text = "poslední"),
            testMessage(5, text = "mizející").copy(selfDestructType = eu.tintera.plume.core.telegram.SelfDestructType.Immediately),
        )
        val model = viewModel(testChatInfo(), messages, photo)
        advanceUntilIdle()
        model.start()
        advanceUntilIdle()

        val state = model.state.value
        assertEquals(ExportPhase.Done, state.phase)
        assertEquals(3, state.messages)
        assertEquals(2, state.skipped)
        assertEquals(1, state.photos)
        val result = assertNotNull(state.result)
        assertEquals("Test 2023-11-14.zip", result.fileName)
        assertTrue(fs.exists(result.path.toPath()))
        val json = fs.read(result.path.toPath().parent!! / "result.json") { readUtf8() }
        assertTrue(json.indexOf("první") in 0 until json.indexOf("poslední"), "od nejstarší")
        assertTrue("Vlastní Jméno" in json, "vlastní zprávy nesou jméno účtu")
        assertTrue("chráněná" !in json && "mizející" !in json)
        assertTrue("photos/photo_3@" in json)
    }

    @Test
    fun protectedChatIsBlocked() = runTest(main) {
        val model = viewModel(testChatInfo().copy(protectsContent = true), emptyList(), root / "none")
        advanceUntilIdle()
        assertEquals(ExportBlock.ProtectedContent, model.state.value.block)
        model.start()
        advanceUntilIdle()
        assertEquals(ExportPhase.Ready, model.state.value.phase)
    }

    @Test
    fun cancelRemovesWorkFolder() = runTest(main) {
        val model = viewModel(testChatInfo(), listOf(testMessage(1)), root / "none")
        advanceUntilIdle()
        model.start()
        advanceUntilIdle()
        assertTrue(fs.exists(root / "work"))
        model.cancel()
        advanceUntilIdle()
        assertEquals(ExportPhase.Ready, model.state.value.phase)
        assertTrue(!fs.exists(root / "work"))
    }

    @Test
    fun exportsOnlyTheChosenDays() = runTest(main) {
        // Zpráva N v poledne N. listopadu 2023 (UTC); období 3.–4. listopadu.
        val messages = (1L..6L).map { day -> testMessage(day, text = "den $day").copy(timestamp = NOV_1_2023 + ((day - 1) * DAY + DAY / 2).toInt()) }
        val repository = Repository(testChatInfo(), messages)
        val model = viewModel(testChatInfo(), messages, root / "none", repository)
        advanceUntilIdle()
        model.setRange(ExportRange(LocalDate(2023, 11, 4), LocalDate(2023, 11, 3)))
        model.start()
        advanceUntilIdle()

        val state = model.state.value
        assertEquals(ExportPhase.Done, state.phase)
        assertEquals(ExportRange(LocalDate(2023, 11, 3), LocalDate(2023, 11, 4)), state.range, "obrácený výběr se srovná")
        assertEquals(2, state.messages)
        val result = assertNotNull(state.result)
        assertEquals("Test 2023-11-03 - 2023-11-04.zip", result.fileName)
        val json = fs.read(result.path.toPath().parent!! / "result.json") { readUtf8() }
        assertTrue("den 3" in json && "den 4" in json && "den 2" !in json && "den 5" !in json)
        // Novější historie se neprochází (začíná se zprávou po období) a po stránce před ním konec.
        assertEquals(5L, repository.requests.first())
        assertTrue(repository.requests.none { it == 0L })
    }

    private companion object {
        const val NOV_1_2023 = 1_698_796_800
        const val DAY = 86_400L
    }
}
