package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.map
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.InputChatPhotoPrevious
import dev.g000sha256.tdl.toResult
import dev.g000sha256.tdl.dto.ReportReasonChildAbuse
import dev.g000sha256.tdl.dto.ReportReasonCopyright
import dev.g000sha256.tdl.dto.ReportReasonCustom
import dev.g000sha256.tdl.dto.ReportReasonFake
import dev.g000sha256.tdl.dto.ReportReasonIllegalDrugs
import dev.g000sha256.tdl.dto.ReportReasonPersonalDetails
import dev.g000sha256.tdl.dto.ReportReasonPornography
import dev.g000sha256.tdl.dto.ReportReasonSpam
import dev.g000sha256.tdl.dto.ReportReasonViolence

/** Úpravy profilových fotek nad TDLib; [TdlProfileRepository] na ni deleguje [ProfilePhotoManagement]. */
internal class TdlProfilePhotoManagement(private val holder: TelegramClientHolder) : ProfilePhotoManagement {
    private val client: TdlClient get() = holder.client

    override suspend fun setMainProfilePhoto(photoId: Long): Result<Unit> =
        client.setProfilePhoto(photo = InputChatPhotoPrevious(chatPhotoId = photoId), isPublic = false)
            .toResult().map { }

    override suspend fun deleteProfilePhoto(photoId: Long): Result<Unit> =
        client.deleteProfilePhoto(profilePhotoId = photoId).toResult().map { }

    override suspend fun canReportPhotos(chatId: Long): Boolean =
        client.getChat(chatId = chatId).toResult().getOrNull()?.canBeReported == true

    override suspend fun reportPhoto(chatId: Long, fileId: Int, reason: PhotoReportReason, text: String): Result<Unit> =
        client.reportChatPhoto(
            chatId = chatId,
            fileId = fileId,
            reason = when (reason) {
                PhotoReportReason.Spam -> ReportReasonSpam()
                PhotoReportReason.Violence -> ReportReasonViolence()
                PhotoReportReason.Pornography -> ReportReasonPornography()
                PhotoReportReason.ChildAbuse -> ReportReasonChildAbuse()
                PhotoReportReason.Copyright -> ReportReasonCopyright()
                PhotoReportReason.Fake -> ReportReasonFake()
                PhotoReportReason.IllegalDrugs -> ReportReasonIllegalDrugs()
                PhotoReportReason.PersonalDetails -> ReportReasonPersonalDetails()
                PhotoReportReason.Other -> ReportReasonCustom()
            },
            text = text.take(REPORT_TEXT_MAX),
        ).toResult().map { }

    override suspend fun setPersonalPhoto(userId: Long, photo: ProfilePhotoFile?): Result<Unit> =
        client.setUserPersonalProfilePhoto(userId = userId, photo = photo?.toInputChatPhoto()).toResult().map { }

    override suspend fun suggestPhoto(userId: Long, photo: ProfilePhotoFile): Result<Unit> =
        client.suggestUserProfilePhoto(userId = userId, photo = photo.toInputChatPhoto()).toResult().map { }
}

/** `reportChatPhoto` bere popis nejvýš 1024 znaků. */
private const val REPORT_TEXT_MAX = 1024
