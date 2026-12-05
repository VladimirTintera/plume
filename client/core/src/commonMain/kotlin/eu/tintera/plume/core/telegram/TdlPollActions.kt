package eu.tintera.plume.core.telegram

import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.MessageChecklist
import dev.g000sha256.tdl.dto.Checklist
import dev.g000sha256.tdl.dto.InputChecklist
import dev.g000sha256.tdl.dto.InputChecklistTask
import dev.g000sha256.tdl.dto.OptionValueInteger
import dev.g000sha256.tdl.dto.InputPollMedia
import dev.g000sha256.tdl.dto.InputPollMediaAnimation
import dev.g000sha256.tdl.dto.InputPollMediaLink
import dev.g000sha256.tdl.dto.InputPollMediaLocation
import dev.g000sha256.tdl.dto.InputPollMediaSticker
import dev.g000sha256.tdl.dto.InputPollMediaVenue
import dev.g000sha256.tdl.dto.Location
import dev.g000sha256.tdl.dto.Venue
import dev.g000sha256.tdl.dto.InputPollMediaPhoto
import dev.g000sha256.tdl.dto.InputPollMediaVideo
import dev.g000sha256.tdl.dto.InputPollOption
import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.InputAnimation
import dev.g000sha256.tdl.dto.InputFileId
import dev.g000sha256.tdl.dto.InputFileLocal
import dev.g000sha256.tdl.dto.InputPhoto
import dev.g000sha256.tdl.dto.InputSticker
import dev.g000sha256.tdl.dto.InputThumbnail
import dev.g000sha256.tdl.dto.InputVideo
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.flow.map

/** Ankety a seznamy úkolů nad TDLib; [TdlConversationRepository] na ni deleguje [PollActions]. */
internal class TdlPollActions(private val holder: TelegramClientHolder) : PollActions {
    private val client: TdlClient get() = holder.client
    private val logger = Logger.withTag("Conversation")

    override suspend fun vote(chatId: Long, messageId: Long, answerIndexes: List<Int>): Result<Unit> =
        client.setPollAnswer(chatId = chatId, messageId = messageId, optionIds = answerIndexes.toIntArray())
            .toResult()
            .map { }

    override suspend fun pollLimits(): PollLimits {
        suspend fun option(name: String) =
            (client.getOption(name = name).toResult().getOrNull() as? OptionValueInteger)?.value?.toInt()
        val limits = PollLimits(
            maxAnswers = option("poll_answer_count_max")?.takeIf { it >= MIN_POLL_ANSWERS }
                ?: DEFAULT_POLL_ANSWER_COUNT_MAX,
            maxOpenPeriodSeconds = option("poll_open_period_max")?.coerceAtLeast(0) ?: 0,
            maxDescription = option("message_caption_length_max")?.takeIf { it > 0 } ?: DEFAULT_POLL_DESCRIPTION_MAX,
            maxCountries = option("poll_country_count_max")?.coerceAtLeast(0) ?: 0,
        )
        logger.d { "Meze ankety od serveru: $limits" }
        return limits
    }

    override suspend fun stopPoll(chatId: Long, messageId: Long): Result<Unit> =
        client.stopPoll(chatId = chatId, messageId = messageId, replyMarkup = null).toResult().map { }

    override suspend fun addPollOption(chatId: Long, messageId: Long, text: String, media: PollDraftMedia?): Result<Unit> =
        client.addPollOption(
            chatId = chatId,
            messageId = messageId,
            option = InputPollOption(text = FormattedText(text = text, entities = emptyArray()), media = media?.toPollMedia()),
        ).toResult().map { }

    override suspend fun deletePollOption(chatId: Long, messageId: Long, optionId: String): Result<Unit> =
        client.deletePollOption(chatId = chatId, messageId = messageId, optionId = optionId).toResult().map { }

    override suspend fun markChecklistTasks(chatId: Long, messageId: Long, done: List<Int>, notDone: List<Int>): Result<Unit> =
        client.markChecklistTasksAsDone(
            chatId = chatId,
            messageId = messageId,
            markedAsDoneTaskIds = done.toIntArray(),
            markedAsNotDoneTaskIds = notDone.toIntArray(),
        ).toResult().map { }

    override suspend fun addChecklistTasks(chatId: Long, messageId: Long, tasks: List<String>): Result<Unit> = runCatching {
        // Id nového úkolu volí klient a musí být v seznamu jedinečné; bere se za nejvyšším.
        val message = client.getMessage(chatId = chatId, messageId = messageId).toResult().getOrThrow()
        val existing = (message.content as? MessageChecklist)?.list?.tasks?.maxOfOrNull { it.id } ?: 0
        client.addChecklistTasks(
            chatId = chatId,
            messageId = messageId,
            tasks = tasks.mapIndexed { index, text -> checklistTask(existing + index + 1, text) }.toTypedArray(),
        ).toResult().getOrThrow()
    }

    override suspend fun editChecklist(chatId: Long, messageId: Long, checklist: ChecklistDraft): Result<Unit> = runCatching {
        // Formulář nese jen holý text. Co uživatel nezměnil, si podrží formátování ze zprávy —
        // úprava jednoho úkolu nesmí potichu smazat tučné písmo u ostatních.
        val current = (client.getMessage(chatId = chatId, messageId = messageId).toResult().getOrNull()?.content as? MessageChecklist)?.list
        client.editMessageChecklist(
            chatId = chatId,
            messageId = messageId,
            replyMarkup = null,
            checklist = checklist.toInput(current),
        ).toResult().getOrThrow()
    }

    override suspend fun checklistLimits(): ChecklistLimits {
        suspend fun option(name: String) =
            (client.getOption(name = name).toResult().getOrNull() as? OptionValueInteger)?.value?.toInt()?.takeIf { it > 0 }
        val limits = ChecklistLimits(
            maxTitle = option("checklist_title_length_max") ?: DEFAULT_CHECKLIST_TITLE_MAX,
            maxTasks = option("checklist_task_count_max") ?: DEFAULT_CHECKLIST_TASK_COUNT_MAX,
            maxTaskText = option("checklist_task_text_length_max") ?: DEFAULT_CHECKLIST_TASK_TEXT_MAX,
        )
        logger.d { "Meze seznamu úkolů od serveru: $limits" }
        return limits
    }
}

/**
 * Příloha do ankety. Fotka a video se nahrávají podle cesty, jako u zprávy; GIF a samolepka
 * jsou soubory, které server už má (`InputFileId`). Popisek příloha ankety nemá — „without
 * caption" v dokumentaci TDLib.
 */
internal fun PollDraftMedia.toPollMedia(): InputPollMedia? = when (this) {
    is PollDraftMedia.File -> when (val file = attachment) {
        is OutgoingAttachment.Photo -> InputPollMediaPhoto(
            photo = InputPhoto(
                photo = InputFileLocal(path = file.path),
                thumbnail = null,
                video = null,
                addedStickerFileIds = intArrayOf(),
                width = file.width,
                height = file.height,
            ),
        )
        is OutgoingAttachment.Video -> InputPollMediaVideo(
            video = InputVideo(
                video = InputFileLocal(path = file.path),
                thumbnail = file.thumbnail?.let {
                    InputThumbnail(thumbnail = InputFileLocal(path = it.path), width = it.width, height = it.height)
                },
                cover = null,
                startTimestamp = 0,
                addedStickerFileIds = intArrayOf(),
                duration = file.durationSeconds,
                width = file.width,
                height = file.height,
                supportsStreaming = file.streamable,
            ),
        )
        // Formulář soubor nenabízí; kdyby se sem dostal, anketa odejde bez něj.
        is OutgoingAttachment.Document, is OutgoingAttachment.Audio -> null
    }
    is PollDraftMedia.Gif -> InputPollMediaAnimation(
        animation = InputAnimation(
            animation = InputFileId(id = animation.fileId),
            thumbnail = null,
            addedStickerFileIds = intArrayOf(),
            duration = 0,
            width = animation.width,
            height = animation.height,
        ),
    )
    is PollDraftMedia.Sticker -> InputPollMediaSticker(
        sticker = InputSticker(
            sticker = InputFileId(id = sticker.sendFileId),
            thumbnail = null,
            width = sticker.preview.width,
            height = sticker.preview.height,
        ),
    )
    is PollDraftMedia.Link -> InputPollMediaLink(url = url)
    is PollDraftMedia.Location -> if (place.id.isEmpty() && place.title.isBlank()) {
        InputPollMediaLocation(location = Location(latitude = place.latitude, longitude = place.longitude, horizontalAccuracy = 0.0))
    } else {
        InputPollMediaVenue(
            venue = Venue(
                location = Location(latitude = place.latitude, longitude = place.longitude, horizontalAccuracy = 0.0),
                title = place.title,
                address = place.address,
                provider = place.provider,
                id = place.id,
                type = place.type,
            ),
        )
    }
}

/**
 * Id úkolů volí klient: kladná a v seznamu jedinečná ([resolvedTaskIds]). Text, který se
 * oproti [current] nezměnil, jde i s jeho entitami.
 */
internal fun ChecklistDraft.toInput(current: Checklist? = null): InputChecklist {
    val ids = resolvedTaskIds()
    val currentTasks = current?.tasks?.associateBy { it.id }.orEmpty()
    return InputChecklist(
        title = current?.title?.takeIf { it.text == title } ?: FormattedText(text = title, entities = emptyArray()),
        tasks = tasks.mapIndexed { index, text ->
            val kept = currentTasks[ids[index]]?.text?.takeIf { it.text == text }
            if (kept != null) InputChecklistTask(id = ids[index], text = kept) else checklistTask(ids[index], text)
        }.toTypedArray(),
        othersCanAddTasks = othersCanAddTasks,
        othersCanMarkTasksAsDone = othersCanMarkTasksAsDone,
    )
}

internal fun checklistTask(id: Int, text: String) =
    InputChecklistTask(id = id, text = FormattedText(text = text, entities = emptyArray()))

/**
 * Texty úkolů ze zprávy se seznamem podle id, jen z lokální databáze (`getMessageLocally`):
 * servisní věta se skládá při převodu každé zprávy a kvůli ní se nemá čekat na server. Když
 * seznam lokálně není, věta úkol jen spočítá.
 */
internal suspend fun TdlClient.checklistTaskTexts(chatId: Long, messageId: Long): Map<Int, String>? =
    (getMessageLocally(chatId = chatId, messageId = messageId).toResult().getOrNull()?.content as? MessageChecklist)
        ?.list?.tasks?.associate { it.id to it.text.text }

/** Když server strop počtu odpovědí nepošle; dlouho platná hodnota Telegramu. */
private const val DEFAULT_POLL_ANSWER_COUNT_MAX = 10
