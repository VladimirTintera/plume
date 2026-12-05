package eu.tintera.plume.core.telegram

/**
 * Dárek v profilu: obsah jako karta dárku ve zprávě ([MessageMedia.Gift], kreslí ho tatáž
 * `GiftCard`) plus kdy přišel a jestli ho majitel připnul nahoru. [key] je stálý klíč do mřížky.
 */
data class ProfileGift(
    val key: String,
    val gift: MessageMedia.Gift,
    val date: Int,
    val isPinned: Boolean,
)

/** Stránka dárků; [nextOffset] `null` = dál nic není. */
/** Sbírka dárků v profilu: jméno, kolik dárků obsahuje. */
data class GiftCollection(
    val id: Int,
    val name: String,
    val giftCount: Int,
)

data class ProfileGiftsPage(
    val gifts: List<ProfileGift>,
    val total: Int,
    val nextOffset: String?,
)
