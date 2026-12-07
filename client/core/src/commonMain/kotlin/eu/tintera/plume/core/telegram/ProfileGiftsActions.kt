package eu.tintera.plume.core.telegram


/**
 * Dárky v profilu: sbírky a přijaté dárky po stránkách.
 */
interface ProfileGiftsActions {
    /**
     * Sbírky dárků, do kterých si majitel dárky v profilu roztřídil (`getGiftCollections`).
     * Prázdný seznam = žádné. Dárky jedné sbírky čte [receivedGifts] s jejím `collectionId`.
     */
    suspend fun giftCollections(chatId: Long): Result<List<GiftCollection>> = Result.success(emptyList())

    /**
     * Dárky v profilu člověka nebo kanálu (`getReceivedGifts`), stránka po stránce od [offset]
     * (prázdný = první). Cizím TDLib vydá jen dárky vystavené v profilu.
     */
    suspend fun receivedGifts(chatId: Long, offset: String, collectionId: Int = 0): Result<ProfileGiftsPage> =
        Result.failure(UnsupportedOperationException())
}
