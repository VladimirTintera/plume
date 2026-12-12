package eu.tintera.plume.video

import eu.tintera.plume.core.audio.VoiceSpeed
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.UnimplementedFileRepository
import eu.tintera.plume.core.telegram.VideoQuality
import eu.tintera.plume.core.telegram.VideoStoryboard
import eu.tintera.plume.core.video.VideoPosition
import eu.tintera.plume.core.video.VideoSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent

// Společné pro testy session (VideoSessionTest, VideoSessionFeaturesTest): falešné soubory
// a pozice, session nad FakeVideoEngine a video s pevnými id.

internal class FakeFiles : UnimplementedFileRepository() {
    val states = mutableMapOf<Int, MutableStateFlow<FileState>>()
    val cancelled = mutableListOf<Int>()
    val requested = mutableListOf<Pair<Int, Long>>()

    fun of(fileId: Int) = states.getOrPut(fileId) { MutableStateFlow(FileState.Pending) }

    override fun file(fileId: Int): Flow<FileState> = of(fileId)

    override fun observe(fileId: Int): Flow<FileState> = of(fileId)

    override suspend fun cancelDownload(fileId: Int) {
        cancelled += fileId
    }

    override suspend fun downloadFrom(fileId: Int, offset: Long) {
        requested += fileId to offset
    }
}

internal class FakePositions(private val remembered: Map<String, Long> = emptyMap()) : VideoPositionStore {
    val records = mutableListOf<Pair<Long, Long>>()

    override fun of(key: String) = remembered[key]?.let { VideoPosition(key, it, DURATION_MS) }

    override fun record(key: String, positionMs: Long, durationMs: Long, source: VideoSource?) {
        records += positionMs to durationMs
    }
}

internal class Harness(
    val engine: FakeVideoEngine,
    val files: FakeFiles,
    val positions: FakePositions,
    val lines: MutableStateFlow<Int?>,
    val choice: MutableStateFlow<VideoQualityChoice>,
    val session: VideoSession,
    val ended: () -> Int,
)

internal fun TestScope.harness(
    video: MessageMedia.Video = video(),
    remembered: Map<String, Long> = emptyMap(),
    liveScrub: Boolean = false,
    networkKnown: Boolean = true,
    host: VideoHost = VideoHost {},
    speed: VideoSpeedStore = MemoryVideoSpeedStore(VoiceSpeed.Fast),
    conversations: ConversationRepository? = null,
    readText: (suspend (String) -> String)? = null,
    linkStartMs: Long = 0,
    engine: FakeVideoEngine = FakeVideoEngine(liveScrub),
    streaming: Boolean = true,
    localPath: String? = null,
): Harness {
    val files = FakeFiles()
    val positions = FakePositions(remembered)
    val lines = MutableStateFlow(if (networkKnown) Int.MAX_VALUE else null)
    val choice = MutableStateFlow<VideoQualityChoice>(VideoQualityChoice.Auto)
    var ended = 0
    val session = VideoSession(
        engine = engine,
        video = video,
        chatId = 1,
        messageId = 2,
        deps = deps(files, positions, lines, choice, backgroundScope, speed, conversations, readText, streaming),
        host = host,
        linkStartMs = linkStartMs,
        onEnded = { ended++ },
        localPath = localPath,
    )
    runCurrent()
    return Harness(engine, files, positions, lines, choice, session) { ended }
}

internal fun TestScope.deps(
    files: FakeFiles,
    positions: FakePositions,
    lines: MutableStateFlow<Int?>,
    choice: MutableStateFlow<VideoQualityChoice>,
    scope: CoroutineScope,
    speed: VideoSpeedStore = MemoryVideoSpeedStore(VoiceSpeed.Fast),
    conversations: ConversationRepository? = null,
    readText: (suspend (String) -> String)? = null,
    streaming: Boolean = true,
) = VideoSessionDeps(
    files = files,
    positions = positions,
    accountId = { 7 },
    maxVideoLines = lines,
    qualityChoice = choice,
    decoder = { VideoDecoder.Hardware },
    scope = scope,
    cleanupScope = scope,
    speed = speed,
    conversations = conversations,
    readText = readText,
    streaming = streaming,
    timeSource = testScheduler.timeSource,
)

/** Rozběhne video na [positionMs] (stav, jak by ho ohlásil přehrávač). */
internal fun Harness.playAt(positionMs: Long) {
    engine.emit { it.copy(phase = EnginePhase.Playing, positionMs = positionMs, durationMs = DURATION_MS, playWhenReady = true) }
}

internal const val ORIGINAL_ID = 10
internal const val CONVERTED_ID = 11
internal const val KEY = "AgAD"
internal const val DURATION_MS = 600_000L

internal fun quality(fileId: Int, lines: Int, original: Boolean = false) = VideoQuality(
    fileId = fileId,
    width = lines * 16 / 9,
    height = lines,
    codec = if (original) null else "h264",
    sizeBytes = 1_000,
    isOriginal = original,
)

internal fun video(
    streaming: Boolean = false,
    alternatives: List<VideoQuality> = emptyList(),
    storyboard: VideoStoryboard? = null,
) = MessageMedia.Video(
    fileId = ORIGINAL_ID,
    thumbnailFileId = null,
    width = 1280,
    height = 720,
    durationSeconds = (DURATION_MS / 1000).toInt(),
    supportsStreaming = streaming,
    mimeType = "video/mp4",
    fileKey = KEY,
    alternatives = alternatives,
    storyboard = storyboard,
)
