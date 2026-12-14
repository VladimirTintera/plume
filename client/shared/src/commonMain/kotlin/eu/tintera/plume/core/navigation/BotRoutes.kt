package eu.tintera.plume.core.navigation

import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.telegram.InternalLink
import kotlinx.serialization.Serializable

/**
 * Výběr skupiny, do které přidat bota ze startovacího odkazu (`t.me/bot?startgroup=…`). Bez
 * metadat scény, jako přeposílání; po přidání ho nahradí konverzace skupiny.
 */
@Serializable
data class AddBotToGroupRoute(override val slot: AccountSlot, val url: String, val botChatId: Long, val asAdmin: Boolean) : AccountRoute

/** Výběr lidí, které vlastník pozve k botovi [botUserId] (pozvánka `t.me/bot?botinvite`). */
@Serializable
data class BotInviteRoute(override val slot: AccountSlot, val botUserId: Long) : AccountRoute

/** Boti, které účet vlastní (menu účtu); bot se otevře jako chat vedle. */
@Serializable
data class MyBotsRoute(override val slot: AccountSlot) : AccountRoute

/** Obrazovka výběru pro odkaz na bota — z konverzace i z odkazu zvenčí. */
fun InternalLink.BotPicker.toRoute(slot: AccountSlot): AccountRoute = when (this) {
    is InternalLink.BotStartInGroup -> AddBotToGroupRoute(slot, url, botChatId, asAdmin)
    is InternalLink.BotInvite -> BotInviteRoute(slot, botUserId)
}
