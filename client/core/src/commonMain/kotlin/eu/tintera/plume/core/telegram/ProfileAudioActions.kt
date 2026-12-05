package eu.tintera.plume.core.telegram

/**
 * Hudba v profilu: seznam skladeb, přidání (ze zprávy i ze souboru), přesun a odebrání.
 */
interface ProfileAudioActions {
    /**
     * Hudba v profilu uživatele [userId] (`getUserProfileAudios`), v pořadí, které si nastavil,
     * nejvýš [PROFILE_AUDIO_LIMIT] skladeb. Prázdné = žádná, nebo ji uživatel soukromím skrývá.
     */
    suspend fun profileAudios(userId: Long): Result<List<MessageMedia.Audio>>

    /** Přidá skladbu na ZAČÁTEK hudby ve vlastním profilu (`addProfileAudio`). */
    suspend fun addProfileAudio(audio: MessageMedia.Audio): Result<Unit>

    /**
     * Nahraje skladbu [file] ze zařízení (název, interpret, délka a obal ze značek) a přidá ji
     * na ZAČÁTEK hudby ve vlastním profilu (`addProfileAudio` s místním souborem).
     */
    suspend fun addProfileAudioFile(file: OutgoingAttachment.Audio): Result<Unit>

    /**
     * Přesune skladbu [fileId] ve vlastním profilu hned za [afterFileId]; `0` = na začátek
     * (`setProfileAudioPosition`). Celé nové pořadí rozloží na tahy [profileAudioMoves].
     */
    suspend fun moveProfileAudio(fileId: Int, afterFileId: Int): Result<Unit>

    /** Odebere skladbu [fileId] z hudby ve vlastním profilu (`removeProfileAudio`). */
    suspend fun removeProfileAudio(fileId: Int): Result<Unit>

    /** Je skladba [fileId] v hudbě vlastního profilu? (`isProfileAudio`; 404 = není). */
    suspend fun isProfileAudio(fileId: Int): Boolean
}
