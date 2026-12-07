package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.ChatList
import dev.g000sha256.tdl.dto.ChatListArchive
import dev.g000sha256.tdl.dto.ChatListFolder
import dev.g000sha256.tdl.dto.ChatListMain
import dev.g000sha256.tdl.dto.ChatPosition
import dev.g000sha256.tdl.dto.ChatSource
import dev.g000sha256.tdl.dto.ChatSourceMtprotoProxy
import dev.g000sha256.tdl.dto.ChatSourcePublicServiceAnnouncement
import dev.g000sha256.tdl.dto.Update
import dev.g000sha256.tdl.dto.UpdateChatDraftMessage
import dev.g000sha256.tdl.dto.UpdateChatLastMessage
import dev.g000sha256.tdl.dto.UpdateChatPosition
import dev.g000sha256.tdl.dto.UpdateChatRemovedFromList

/** Pozice chatu v jedné složce. */
internal data class FolderPosition(val order: Long, val isPinned: Boolean, val sponsor: ChatSponsor? = null)

/**
 * Pozice chatu ve složkách, jak je hlásí jeden update. Nula v `order` znamená, že chat ze
 * složky odchází; složky, které update nejmenuje, se nemění.
 */
internal class PositionChange(val chatId: Long, val positions: List<ChatPosition>)

/**
 * Pozice z updatu, nebo `null`, když update pozice nenese.
 *
 * **Pozice ze všech čtyř updatů se musí zpracovat v JEDNÉ korutině, v pořadí od TDLib.**
 * Smazání chatu (`deleteChatHistory` s odebráním ze seznamu) pošle nejdřív
 * `UpdateChatLastMessage` bez zprávy, ale se STAROU nenulovou pozicí — `update_dialog_pos`
 * nechá u neprázdného chatu dosavadní `order` — a hned za ním `UpdateChatPosition` s nulou
 * (TDLib `clear_dialog_message_list`). Dokud měl každý update vlastní odběr, doběhla nula
 * dřív: náhled poslední zprávy se před zápisem pozic dočítá (u prázdné zprávy `getChat`).
 * Stará pozice pak chat do seznamu vrátila a smazaný chat v něm visel až do restartu.
 */
internal fun Update.positionChange(): PositionChange? = when (this) {
    is UpdateChatPosition -> PositionChange(chatId, listOf(position))
    is UpdateChatLastMessage -> PositionChange(chatId, positions.toList())
    is UpdateChatDraftMessage -> PositionChange(chatId, positions.toList())
    // Odebrání ze složky je totéž co pozice s nulou.
    is UpdateChatRemovedFromList -> PositionChange(chatId, listOf(ChatPosition(list = chatList, order = 0L, isPinned = false, source = null)))
    else -> null
}

/** Pozice po změně [positions]; nula ze složky odebírá, složky mimo seznam zůstávají. */
internal fun Map<ChatFolder, FolderPosition>.applying(positions: List<ChatPosition>): Map<ChatFolder, FolderPosition> =
    positions.fold(this) { acc, position ->
        val folder = position.list.folder() ?: return@fold acc
        if (position.order == 0L) acc - folder else acc + (folder to position.toFolderPosition())
    }

/**
 * Pozice ze SNÍMKU chatu (`getChat`, objekt v `UpdateNewChat`) doplní jen složky, o kterých ještě
 * nic nevíme ([seen]: složky, kterých se týkal update nebo dřívější snímek, i odebrání).
 *
 * Snímek je starší, než vypadá: seed z lokální databáze čte desítky chatů a u každého dělá
 * několik dotazů, `UpdateNewChat` je u chatu vůbec první update. Co mezitím přinesly updaty, je
 * novější. Dokud snímek přepisoval všechno, vrátil smazaný chat do seznamu, kdykoli při
 * smazání zrovna běželo dotažení další stránky. Snímek je tu jen pro chaty, jejichž updaty
 * proletěly dřív, než je kdo odebíral.
 */
internal fun Map<ChatFolder, FolderPosition>.fillingFrom(
    snapshot: Map<ChatFolder, FolderPosition>,
    seen: Set<ChatFolder>,
): Map<ChatFolder, FolderPosition> = this + snapshot.filterKeys { it !in seen }

internal fun Array<ChatPosition>.toFolderPositions(): Map<ChatFolder, FolderPosition> =
    emptyMap<ChatFolder, FolderPosition>().applying(toList())

private fun ChatPosition.toFolderPosition() =
    FolderPosition(order = order, isPinned = isPinned, sponsor = source?.toSponsor())

/** `when` bez `else`: nový zdroj v novější TDLib rozbije překlad, ne tiše řádek. */
private fun ChatSource.toSponsor(): ChatSponsor = when (this) {
    is ChatSourceMtprotoProxy -> ChatSponsor.Proxy
    is ChatSourcePublicServiceAnnouncement -> ChatSponsor.Announcement(type = type, text = text)
}

internal fun ChatList?.folder(): ChatFolder? = when (this) {
    is ChatListMain -> ChatFolder.Main
    is ChatListArchive -> ChatFolder.Archive
    is ChatListFolder -> ChatFolder.Custom(chatFolderId)
    else -> null
}
