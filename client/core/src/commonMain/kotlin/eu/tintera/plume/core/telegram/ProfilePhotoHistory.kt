package eu.tintera.plume.core.telegram


/**
 * Historie profilových fotek chatu a jestli jde o vlastní účet.
 */
interface ProfilePhotoHistory {
    /**
     * Profilové fotky chatu od nejnovější (té, kterou chat má teď) po nejstarší.
     *
     * U člověka a bota `getUserProfilePhotos`; osobní fotka, kterou si uživatel kontaktu nastavil
     * sám, ani veřejná fotka mezi nimi podle TDLib nejsou. U skupiny a kanálu vlastní historii
     * fotek TDLib nevede — skládá se z aktuální fotky a ze servisních zpráv o změně fotky
     * (`SearchMessagesFilterChatPhoto`), takže fotka, jejíž zprávu někdo smazal, chybí.
     */
    suspend fun profilePhotos(chatId: Long): Result<List<ProfilePhoto>>

    /** Je [chatId] chat s vlastním účtem (Uložené zprávy)? Jen tam jde profilovky spravovat. */
    suspend fun isOwnAccount(chatId: Long): Boolean
}
