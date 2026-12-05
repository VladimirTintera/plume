package eu.tintera.plume.core.telegram

/**
 * Úpravy profilových fotek: hlavní fotka, smazání, nahlášení, vlastní a navržená fotka kontaktu.
 */
interface ProfilePhotoManagement {
    /**
     * Starší vlastní profilovka [photoId] bude zase hlavní (`setProfilePhoto` s
     * `InputChatPhotoPrevious`). Jen pro vlastní účet — u skupiny TDLib starší fotku znovu
     * použít neumí.
     */
    suspend fun setMainProfilePhoto(photoId: Long): Result<Unit>

    /** Smaže vlastní profilovku [photoId] z historie (`deleteProfilePhoto`). */
    suspend fun deleteProfilePhoto(photoId: Long): Result<Unit>

    /** Jdou fotky chatu nahlásit moderátorům (`Chat.canBeReported`)? */
    suspend fun canReportPhotos(chatId: Long): Boolean = false

    /** Nahlásí profilovou fotku chatu moderátorům Telegramu (`reportChatPhoto`); [text] nepovinný. */
    suspend fun reportPhoto(chatId: Long, fileId: Int, reason: PhotoReportReason, text: String): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Vlastní fotka kontaktu, kterou vidí jen uživatel (`setUserPersonalProfilePhoto`); `null`
     * ji odebere a vrátí se fotka, kterou si kontakt nastavil sám.
     */
    suspend fun setPersonalPhoto(userId: Long, photo: ProfilePhotoFile?): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /** Navrhne uživateli [userId] profilovou fotku (`suggestUserProfilePhoto`), oříznutou jako vlastní. */
    suspend fun suggestPhoto(userId: Long, photo: ProfilePhotoFile): Result<Unit> =
        Result.failure(UnsupportedOperationException())
}
