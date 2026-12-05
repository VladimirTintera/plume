package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.map
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.toResult
import eu.tintera.plume.resources.content_audio
import eu.tintera.plume.resources.Res
import org.jetbrains.compose.resources.getString
import dev.g000sha256.tdl.dto.InputFileId
import dev.g000sha256.tdl.dto.InputAudio
import dev.g000sha256.tdl.dto.InputThumbnail
import dev.g000sha256.tdl.dto.InputFileLocal

/** Hudba v profilu nad TDLib; [TdlProfileRepository] na ni deleguje [ProfileAudioActions]. */
internal class TdlProfileAudioActions(private val holder: TelegramClientHolder) : ProfileAudioActions {
    private val client: TdlClient get() = holder.client

    override suspend fun profileAudios(userId: Long): Result<List<MessageMedia.Audio>> {
        val fallback = getString(Res.string.content_audio)
        return client.getUserProfileAudios(userId = userId, offset = 0, limit = PROFILE_AUDIO_LIMIT)
            .toResult()
            .map { audios -> audios.audios.map { it.toMedia(fallback) } }
    }

    override suspend fun addProfileAudio(audio: MessageMedia.Audio): Result<Unit> =
        client.addProfileAudio(
            audio = InputAudio(
                // Soubor už na serveru je (skladba ze zprávy), TDLib ho podle id nenahrává znovu.
                audio = InputFileId(id = audio.fileId),
                albumCoverThumbnail = null,
                duration = audio.durationSeconds,
                title = audio.title,
                performer = audio.performer.orEmpty(),
            ),
        ).toResult().map { }

    override suspend fun addProfileAudioFile(file: OutgoingAttachment.Audio): Result<Unit> =
        client.addProfileAudio(
            audio = InputAudio(
                audio = InputFileLocal(path = file.path),
                albumCoverThumbnail = file.cover?.let {
                    InputThumbnail(thumbnail = InputFileLocal(path = it.path), width = it.width, height = it.height)
                },
                duration = file.durationSeconds,
                // Bez značky název souboru — prázdný název by profil ukázal jako „Audio".
                title = file.title ?: file.path.substringAfterLast('/').substringBeforeLast('.'),
                performer = file.performer.orEmpty(),
            ),
        ).toResult().map { }

    override suspend fun moveProfileAudio(fileId: Int, afterFileId: Int): Result<Unit> =
        client.setProfileAudioPosition(fileId = fileId, afterFileId = afterFileId).toResult().map { }

    override suspend fun removeProfileAudio(fileId: Int): Result<Unit> =
        client.removeProfileAudio(fileId = fileId).toResult().map { }

    override suspend fun isProfileAudio(fileId: Int): Boolean =
        client.isProfileAudio(fileId = fileId).toResult().isSuccess
}
