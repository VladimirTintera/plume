package eu.tintera.plume.core.telegram

import eu.tintera.plume.core.ui.UiText
import dev.g000sha256.tdl.dto.PollMedia
import dev.g000sha256.tdl.dto.PollMediaAnimation
import dev.g000sha256.tdl.dto.PollMediaAudio
import dev.g000sha256.tdl.dto.PollMediaDocument
import dev.g000sha256.tdl.dto.PollMediaLink
import dev.g000sha256.tdl.dto.PollMediaLocation
import dev.g000sha256.tdl.dto.PollMediaPhoto
import dev.g000sha256.tdl.dto.PollMediaSticker
import dev.g000sha256.tdl.dto.PollMediaVenue
import dev.g000sha256.tdl.dto.PollMediaVideo
import dev.g000sha256.tdl.dto.MessageChecklist
import dev.g000sha256.tdl.dto.MessagePoll
import dev.g000sha256.tdl.dto.PollTypeQuiz
import dev.g000sha256.tdl.dto.PollVoteRestrictionReason
import dev.g000sha256.tdl.dto.PollVoteRestrictionReasonClosed
import dev.g000sha256.tdl.dto.PollVoteRestrictionReasonCountryRestricted
import dev.g000sha256.tdl.dto.PollVoteRestrictionReasonMembershipRequired
import dev.g000sha256.tdl.dto.PollVoteRestrictionReasonOther
import dev.g000sha256.tdl.dto.PollVoteRestrictionReasonScheduled
import dev.g000sha256.tdl.dto.PollVoteRestrictionReasonYetUnsent

/**
 * Příloha ankety nebo odpovědi (TDLib 15). Fotka, video, GIF, samolepka a soubor jsou tytéž
 * [MessageMedia] jako u zprávy, takže je nakreslí tentýž kód; odkaz a místo vlastní tvar nemají.
 *
 * `when` bez `else`: nový druh v novější TDLib rozbije překlad, místo aby tiše zmizel.
 */
internal fun PollMedia.toAttachment(): PollAttachment? = when (this) {
    is PollMediaPhoto -> photo.toMedia()?.let { PollAttachment.Media(it) }
    is PollMediaVideo -> PollAttachment.Media(video.toMedia().copy(alternatives = alternativeVideos.toQualities()))
    is PollMediaAnimation -> PollAttachment.Media(animation.toMedia())
    is PollMediaSticker -> PollAttachment.Media(sticker.toMedia())
    is PollMediaDocument -> PollAttachment.Media(document.toMedia())
    is PollMediaAudio -> PollAttachment.Media(
        MessageMedia.Attachment(
            label = UiText.Raw(
                listOf(audio.performer, audio.title).filter { it.isNotBlank() }.joinToString(" – ")
                    .ifBlank { audio.fileName },
            ),
            thumbnailFileId = audio.albumCoverThumbnail.picture()?.file?.id,
            fileId = audio.audio.id,
        ),
    )
    is PollMediaLink -> PollAttachment.Link(
        url = url,
        title = linkPreview?.let { previewText(it.title) ?: previewText(it.siteName) },
        photo = linkPreview?.toDomain()?.photo,
    )
    is PollMediaLocation -> PollAttachment.Media(MessageMedia.Location(location.latitude, location.longitude))
    is PollMediaVenue -> PollAttachment.Media(
        MessageMedia.Location(
            latitude = venue.location.latitude,
            longitude = venue.location.longitude,
            title = previewText(venue.title),
            address = previewText(venue.address),
        ),
    )
}

/**
 * Anketa do domény. Odpovědi jdou v pořadí, v jakém se mají ukázat (`optionOrder`, prázdné =
 * původní), a každá si nese svůj PŮVODNÍ index — tím se hlasuje.
 *
 * Neplatné indexy v `optionOrder` se zahodí a co v něm chybí, se připojí na konec: odpověď,
 * která se kvůli nesouladu pořadí neukáže, by šla přehlédnout i při hlasování.
 */
internal fun MessagePoll.toChatPoll(): ChatPoll {
    val all = poll.options.mapIndexed { index, option ->
        PollAnswer(
            index = index,
            text = option.text.text,
            voters = option.voterCount,
            percentage = option.votePercentage.coerceIn(0, 100),
            isChosen = option.isChosen,
            isBeingChosen = option.isBeingChosen,
            media = option.media?.toAttachment(),
            id = option.id,
        )
    }
    val order = poll.optionOrder.filter { it in all.indices }.distinct()
    val ordered = order.map { all[it] } + all.filterIndexed { index, _ -> index !in order }
    val description = description.toBody()
    return ChatPoll(
        question = poll.question.text,
        media = media?.toAttachment(),
        description = description.text,
        descriptionEntities = description.entities,
        options = ordered,
        totalVoters = poll.totalVoterCount,
        isAnonymous = poll.isAnonymous,
        multipleAnswers = poll.allowsMultipleAnswers,
        allowsRevoting = poll.allowsRevoting,
        isClosed = poll.isClosed,
        closeDate = poll.closeDate,
        canSeeResults = poll.canSeeResults,
        canGetVoters = poll.canGetVoters,
        quiz = (poll.type as? PollTypeQuiz)?.let { quiz ->
            val explanation = quiz.explanation.toBody()
            PollQuiz(
                correct = quiz.correctOptionIds.toSet(),
                explanation = explanation.text,
                explanationEntities = explanation.entities,
                explanationMedia = quiz.explanationMedia?.toAttachment(),
            )
        },
        restriction = poll.voteRestrictionReason?.toRestriction(),
        canAddOption = canAddOption && !poll.isClosed,
    )
}

/**
 * Seznam úkolů do domény. Kdo úkol odškrtl, je tu jen id ([ChecklistItem.doneById]); jméno
 * a fotku dohledá repository z keše odesílatelů, jako u tváří hlasujících v anketě.
 */
internal fun MessageChecklist.toChatChecklist(): ChatChecklist {
    val title = list.title.toBody()
    return ChatChecklist(
        title = title.text,
        titleEntities = title.entities,
        tasks = list.tasks.map { task ->
            val text = task.text.toBody()
            ChecklistItem(
                id = task.id,
                text = text.text,
                entities = text.entities,
                doneAt = task.completionDate,
                doneById = task.completedBy?.plainId() ?: 0,
            )
        },
        othersCanAddTasks = list.othersCanAddTasks,
        othersCanMarkTasksAsDone = list.othersCanMarkTasksAsDone,
        canAddTasks = list.canAddTasks,
        canMarkTasksAsDone = list.canMarkTasksAsDone,
    )
}

/** `when` bez `else`: nový důvod v novější TDLib rozbije překlad, místo aby tiše zmizel. */
private fun PollVoteRestrictionReason.toRestriction(): PollRestriction = when (this) {
    is PollVoteRestrictionReasonClosed -> PollRestriction.Closed
    is PollVoteRestrictionReasonMembershipRequired -> PollRestriction.MembershipRequired
    is PollVoteRestrictionReasonCountryRestricted -> PollRestriction.CountryRestricted
    is PollVoteRestrictionReasonScheduled, is PollVoteRestrictionReasonYetUnsent -> PollRestriction.NotSent
    is PollVoteRestrictionReasonOther -> PollRestriction.Other
}
