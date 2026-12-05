package eu.tintera.plume.core.telegram

import eu.tintera.plume.core.ui.UiText

/** Kolik posledních zpráv uvidí nový člen základní skupiny (`forwardLimit`, server bere nejvýš 100). */
const val BASIC_GROUP_HISTORY = 100

/** Chat otevřený k úpravě: co se dá změnit a jak to teď vypadá. */
data class EditableChat(
    val chatId: Long,
    val title: String,
    val description: String,
    val photoFileId: Int?,
    val photoThumbnailFileId: Int?,
    val isChannel: Boolean,
    val rights: ChatEditRights,
    /** Výchozí práva členů; u kanálu se nenabízejí a jsou tu jen jako výchozí hodnoty. */
    val permissions: GroupPermissions,
    /** Skupina má témata. */
    val isForum: Boolean = false,
    /**
     * Témata jde zapnout a vypnout: smí jen vlastník skupiny, a diskusní skupina kanálu je
     * mít nemůže (`toggleSupergroupIsForum`). U základní skupiny ([isBasicGroup]) jen zapnout,
     * a to po převodu na supergroupu.
     */
    val canToggleForum: Boolean = false,
    /**
     * Základní skupina: veřejný odkaz i témata chtějí napřed převod na supergroupu
     * ([ProfileRepository.upgradeToSupergroup]) — s jiným id chatu.
     */
    val isBasicGroup: Boolean = false,
    /** Diskusní skupina kanálu (u skupiny propojený kanál); `null` = žádná. */
    val linkedChat: LinkedChat? = null,
    /** Kanálu jde vybrat nebo odpojit diskusní skupinu (správce s právem měnit údaje). */
    val canSetDiscussion: Boolean = false,
    /** Sada samolepek skupiny (`SupergroupFullInfo.stickerSetId`); `null` = žádná. */
    val stickerSet: StickerSetSummary? = null,
    /**
     * Sadu skupiny jde nastavit. Rozhoduje server (`SupergroupFullInfo.canSetStickerSet`) —
     * malým skupinám ji nedovolí ani vlastníkovi, takže se to z práv vypočítat nedá.
     */
    val canSetStickerSet: Boolean = false,
    /** Současné veřejné jméno (`t.me/…`); prázdné = soukromý chat. */
    val username: String = "",
    /**
     * Veřejné jméno jde měnit: jen vlastník (`setSupergroupUsername`). Základní skupině se
     * nabízí taky, uložení ji ale napřed převede na supergroupu ([isBasicGroup]).
     */
    val canChangeUsername: Boolean = false,
    /** Seznamy omezených a vyhozených; `null` = nenabízí se (viz [MemberModeration]). */
    val moderation: MemberModeration? = null,
    /** Pomalý režim, reakce a přepínače; co se nenabízí, v něm není ([groupSettingsOffer]). */
    val settings: GroupSettings = GroupSettings(),
    /** Chat jde smazat pro všechny (`Chat.canBeDeletedForAllUsers`) — vlastník skupiny nebo kanálu. */
    val canDeleteForAll: Boolean = false,
    /** Poslední akce ([ProfileRepository.eventLog]): supergroup a kanál, vlastník a správce. */
    val canViewEventLog: Boolean = false,
    /**
     * Statistiky ([StatisticsRepository.chatStatistics]): `SupergroupFullInfo.canGetStatistics`,
     * tedy správce kanálu nebo skupiny, kterou server za dost velkou považuje.
     */
    val canGetStatistics: Boolean = false,
    /** Supergroup, ke které se dá zeptat na převod na gigaskupinu; `null` u kanálu a základní skupiny. */
    val supergroupId: Long? = null,
    /** Vlastník chatu — jen ten smí skupinu převést na gigaskupinu. */
    val isOwner: Boolean = false,
    /** Skupina už je gigaskupina (`Supergroup.isBroadcastGroup`). */
    val isBroadcastGroup: Boolean = false,
)

/**
 * Nabídnout převod na gigaskupinu (`toggleSupergroupIsBroadcastGroup`)? Jen vlastníkovi běžné
 * supergroupy (ne kanálu, ne už převedené), a jen když ho Telegram sám doporučil
 * (`suggestedActionConvertToBroadcastGroup`, [AccountNotices.broadcastGroupSuggestions]).
 * Server převod dovolí až skupině blízko stropu členů a hranici klientovi neříká jinak než
 * touhle doporučenou akcí — nabízet ho dřív by znamenalo tlačítko, které skončí chybou.
 */
fun offersBroadcastGroup(chat: EditableChat, suggested: Set<Long>): Boolean {
    val supergroupId = chat.supergroupId ?: return false
    return chat.isOwner && !chat.isChannel && !chat.isBroadcastGroup && supergroupId in suggested
}

/**
 * Kolik členů má správce omezených a vyhozených. Jen supergroup a kanál, a jen pro vlastníka nebo správce s právem omezovat:
 * nikomu jinému server seznamy nevydá. Základní skupina je nevede vůbec.
 */
data class MemberModeration(
    /** Omezení; `null` v kanálu — nikdo do něj nepíše, takže se tam jen vyhazuje. */
    val restrictedCount: Int?,
    val bannedCount: Int,
)

/** Propojený chat — diskusní skupina kanálu, nebo kanál, ke kterému skupina patří. */
data class LinkedChat(val chatId: Long, val title: String, val photoFileId: Int?)

/**
 * Výchozí práva členů skupiny, zúžená na to, co aplikace umí a na čem uživateli záleží.
 *
 * Druhy obsahu jsou tytéž jako v [ContentAccess] — tedy ty, které vstupní pole opravdu omezuje.
 * Hudba, video kolečka, ankety, náhledy odkazů a témata tu nejsou: aplikace je neposílá, takže
 * nabízet u nich přepínač by slibovalo vliv na něco, co stejně nejde udělat.
 */
data class GroupPermissions(
    val sendMessages: Boolean,
    val sendPhotos: Boolean,
    val sendVideos: Boolean,
    val sendDocuments: Boolean,
    val sendVoiceNotes: Boolean,
    /** Video kolečka — v TDLib vlastní právo, hlasovky ho nezahrnují. */
    val sendVideoNotes: Boolean,
    /** Samolepky, animovaná emoji a GIFy — TDLib je vede pod jedním `canSendOtherMessages`. */
    val sendStickers: Boolean,
    val sendPolls: Boolean,
    val react: Boolean,
    val inviteUsers: Boolean,
    val pinMessages: Boolean,
    /** Smí člen měnit název, popis a fotku skupiny. */
    val changeInfo: Boolean,
)

/**
 * Uvítací zpráva, kterou chat posílá novým členům. [text] je text zprávy nebo popisek média;
 * [description] slovní podoba obsahu bez textu („Fotka", „Samolepka"), aby šel řádek přečíst.
 */
data class WelcomeMessage(
    val id: Int,
    val text: String,
    val description: UiText?,
)
