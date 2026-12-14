package eu.tintera.plume.features.profile

import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.OutgoingAttachment
import eu.tintera.plume.core.telegram.OwnBotPreview
import eu.tintera.plume.core.telegram.StoryMedia
import eu.tintera.plume.core.ui.RenderedStoryVideo
import eu.tintera.plume.core.ui.StoryPhoto
import eu.tintera.plume.core.ui.StoryVideo
import kotlin.test.assertNull
import eu.tintera.plume.core.telegram.BotManagement
import eu.tintera.plume.core.telegram.OwnBot
import eu.tintera.plume.core.telegram.OwnBotCommand
import eu.tintera.plume.core.telegram.OwnBotSetting
import eu.tintera.plume.core.telegram.OwnBotSettings
import eu.tintera.plume.core.telegram.OwnBotTexts
import eu.tintera.plume.core.telegram.ProfilePhotoFile
import eu.tintera.plume.core.ui.CropRegion
import eu.tintera.plume.core.ui.ProfilePhotoCrop
import eu.tintera.plume.core.ui.ProfileVideo
import eu.tintera.plume.core.ui.SquarePhoto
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
    private val crop = ProfilePhotoCrop(
        object : SquarePhoto { override suspend fun crop(path: String, region: CropRegion?): String = path },
        object : ProfileVideo {
            override suspend fun durationMs(path: String): Long = 0
            override suspend fun frame(path: String, atMs: Long, edge: Int): String = path
            override suspend fun crop(path: String, region: CropRegion?, startMs: Long): String = path
        },
    )
    private val storyPhoto = object : StoryPhoto {
        override suspend fun render(path: String, fill: Boolean): String = "$path.story.jpg"
    }
    private val storyVideo = object : StoryVideo {
        override val supported = true
        override suspend fun durationMs(path: String): Long = 0
        override suspend fun frame(path: String, atMs: Long, edge: Int): String = path
        override suspend fun render(path: String, fill: Boolean, startMs: Long) = RenderedStoryVideo("$path.story.mp4", 5.0, hasAudio = false)
    }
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
        val photoChanges = mutableListOf<ProfilePhotoFile?>()
        override suspend fun setBotPhoto(botUserId: Long, photo: ProfilePhotoFile?): Result<Unit> {
            photoChanges += photo
            return Result.success(Unit)
        }
        val previews = mutableListOf<OwnBotPreview>()
        val added = mutableListOf<StoryMedia>()
        override suspend fun ownBotPreviews(botUserId: Long): Result<List<OwnBotPreview>> = Result.success(previews.toList())
        override suspend fun addBotPreview(botUserId: Long, media: StoryMedia): Result<Unit> {
            added += media
            previews.add(0, OwnBotPreview(100 + added.size, MessageMedia.Photo(fileId = 1, thumbnailFileId = null, fullFileId = 1, width = 9, height = 16)))
            return Result.success(Unit)
        }
        override suspend fun deleteBotPreview(botUserId: Long, fileId: Int): Result<Unit> {
            previews.removeAll { it.fileId == fileId }
            return Result.success(Unit)
        }
        override suspend fun setBotTexts(botUserId: Long, before: OwnBotTexts, after: OwnBotTexts): Result<Unit> {
            textChanges += before to after
            return Result.success(Unit)
        }
    }

    @Test
    fun nacteniVyplniPoleAUlozitJeVypnute() = runTest {
        val viewModel = BotEditViewModel(1, bots = FakeBots(OwnBot(texts, settings)), photoCrop = crop, storyPhoto = storyPhoto, storyVideo = storyVideo)
        advanceUntilIdle()
        assertEquals("Pomocník", viewModel.name)
        assertEquals(settings, viewModel.settings)
        assertFalse(viewModel.canSave)
    }

    @Test
    fun prepnutiSeUkazeHnedAOdejde() = runTest {
        val bots = FakeBots(OwnBot(texts, settings))
        val viewModel = BotEditViewModel(1, bots = bots, photoCrop = crop, storyPhoto = storyPhoto, storyVideo = storyVideo)
        advanceUntilIdle()
        viewModel.toggle(OwnBotSetting.Inline(true))
        assertTrue(viewModel.settings?.isInline == true)
        advanceUntilIdle()
        assertEquals(listOf<OwnBotSetting>(OwnBotSetting.Inline(true)), bots.settingChanges)
    }

    @Test
    fun nepovedenePrepnutiSeVratiAHlasiChybu() = runTest {
        val viewModel = BotEditViewModel(1, bots = FakeBots(OwnBot(texts, settings), Result.failure(RuntimeException("INTERNAL"))), photoCrop = crop, storyPhoto = storyPhoto, storyVideo = storyVideo)
        advanceUntilIdle()
        viewModel.toggle(OwnBotSetting.JoinGroups(false))
        advanceUntilIdle()
        assertTrue(viewModel.settings?.canJoinGroups == true)
        assertNotNull(viewModel.notice)
    }

    @Test
    fun ulozeniPosleZmeneneTextyANapovedu() = runTest {
        val bots = FakeBots(OwnBot(texts, settings.copy(isInline = true)))
        val viewModel = BotEditViewModel(1, bots = bots, photoCrop = crop, storyPhoto = storyPhoto, storyVideo = storyVideo)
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
        val viewModel = BotEditViewModel(1, bots = FakeBots(OwnBot(texts, settings)), photoCrop = crop, storyPhoto = storyPhoto, storyVideo = storyVideo)
        advanceUntilIdle()
        viewModel.name = "  "
        assertFalse(viewModel.canSave)
    }

    @Test
    fun fotkaZEmojiAOdebraniJdouNaServerAPakUzNicNeceka() = runTest {
        val bots = FakeBots(OwnBot(texts, settings))
        val viewModel = BotEditViewModel(1, bots = bots, photoCrop = crop, storyPhoto = storyPhoto, storyVideo = storyVideo)
        advanceUntilIdle()
        val emoji = ProfilePhotoFile.Still("emoji.png")
        viewModel.setEmojiPhoto(emoji)
        advanceUntilIdle()
        viewModel.deletePhoto()
        advanceUntilIdle()
        assertEquals(listOf<ProfilePhotoFile?>(emoji, null), bots.photoChanges)
        assertFalse(viewModel.photoBusy)
    }

    @Test
    fun prikazyAOdkazDoBotFatheraSeNactou() = runTest {
        val bot = OwnBot(texts, settings, commands = listOf(OwnBotCommand("start", "Spustí")), editCommandsUrl = "https://t.me/BotFather?start=x", editCommandsDirect = true)
        val viewModel = BotEditViewModel(1, bots = FakeBots(bot), photoCrop = crop, storyPhoto = storyPhoto, storyVideo = storyVideo)
        advanceUntilIdle()
        assertEquals(listOf(OwnBotCommand("start", "Spustí")), viewModel.commands)
        assertEquals("https://t.me/BotFather?start=x", viewModel.editCommandsUrl)
        assertTrue(viewModel.editCommandsDirect)
    }

    @Test
    fun ukazkyJenUBotaSMiniAplikaci() = runTest {
        val viewModel = BotEditViewModel(1, bots = FakeBots(OwnBot(texts, settings)), photoCrop = crop, storyPhoto = storyPhoto, storyVideo = storyVideo)
        advanceUntilIdle()
        assertNull(viewModel.previews)
    }

    @Test
    fun ukazkaSePrevedeNaFormatPribehuPridaASmaze() = runTest {
        val bots = FakeBots(OwnBot(texts, settings, hasMainWebApp = true))
        val viewModel = BotEditViewModel(1, bots = bots, photoCrop = crop, storyPhoto = storyPhoto, storyVideo = storyVideo)
        advanceUntilIdle()
        assertEquals(emptyList(), viewModel.previews)

        viewModel.addPreview(listOf(OutgoingAttachment.Photo("/a.jpg", 900, 1600)))
        advanceUntilIdle()
        assertEquals(listOf<StoryMedia>(StoryMedia.Photo("/a.jpg.story.jpg")), bots.added)
        viewModel.addPreview(listOf(OutgoingAttachment.Video("/b.mp4", 720, 1280, 5, thumbnail = null, streamable = false)))
        advanceUntilIdle()
        assertEquals(StoryMedia.Video("/b.mp4.story.mp4", 5.0, hasAudio = false), bots.added.last())
        assertEquals(listOf(102, 101), viewModel.previews?.map { it.fileId })

        viewModel.deletePreview(102)
        advanceUntilIdle()
        assertEquals(listOf(101), viewModel.previews?.map { it.fileId })
        assertFalse(viewModel.previewsBusy)
    }

    @Test
    fun vicUkazekNarazStojiVPoradiVyberu() = runTest {
        val bots = FakeBots(OwnBot(texts, settings, hasMainWebApp = true))
        val viewModel = BotEditViewModel(1, bots = bots, photoCrop = crop, storyPhoto = storyPhoto, storyVideo = storyVideo)
        advanceUntilIdle()
        viewModel.addPreview(listOf(OutgoingAttachment.Photo("/1.jpg", 9, 16), OutgoingAttachment.Photo("/2.jpg", 9, 16)))
        advanceUntilIdle()
        // Server dává novou na začátek: druhá se posílá první, aby v řadě stála první vybraná.
        assertEquals(listOf<StoryMedia>(StoryMedia.Photo("/2.jpg.story.jpg"), StoryMedia.Photo("/1.jpg.story.jpg")), bots.added)
        assertEquals(listOf(102, 101), viewModel.previews?.map { it.fileId })
    }
}
