package eu.tintera.plume.app.shell

import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.navigation.ChatBranchRoute
import eu.tintera.plume.core.navigation.ChatsRoute
import eu.tintera.plume.core.navigation.toRoute
import eu.tintera.plume.features.conversation.webAppRoute
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.navigation.ChatProfileRoute
import eu.tintera.plume.core.navigation.ConversationRoute
import eu.tintera.plume.core.navigation.ForumTopicsRoute
import eu.tintera.plume.core.navigation.MediaRoute
import eu.tintera.plume.features.links.ExternalDestination

/**
 * Cíl odkazu zvenčí ([eu.tintera.plume.features.links.ExternalLinkViewModel]). Chaty se srovnají
 * na seznam a cíl jde nad něj ([AppNavigation.openOverChats]); pod téma a mini aplikaci se vloží
 * to, odkud by se k nim uživatel proklikal sám (seznam témat, chat s botem), aby zpět vedlo tam.
 * Obrazovka aplikace (`tg://settings/…`) jde cestou odkazu ze zprávy ([AppNavigation.openScreen]).
 *
 * S [over] (odkaz z obrazovky, ke které se má jít zpátky, `LinkOpenRequest.over`) se nic
 * nesrovnává: cíl jde nad to, co je v Chatech otevřené ([openOverCurrent]).
 */
internal fun AppNavigation.openExternal(slot: AccountSlot, destination: ExternalDestination, twoPane: Boolean, over: Boolean = false) {
    val open: (MutableList<NavKey>.(archive: Boolean) -> Unit) -> Unit =
        if (over) { build -> openOverCurrent(build) } else { build -> openOverChats { build(false) } }
    when (destination) {
        is ExternalDestination.Screen -> openScreen(slot, destination.screen, twoPane)
        is ExternalDestination.Chat -> open { archive ->
            val target = destination.target
            if (target.topicId != null) add(ForumTopicsRoute(slot, target.chatId, archive = archive))
            openTarget(slot, target, archive = archive)
            if (destination.profile) add(ChatProfileRoute(slot, target.chatId, archive = archive))
        }
        is ExternalDestination.Story -> open {
            add(MediaRoute(slot, destination.posterChatId, messageId = 0, storyId = destination.storyId))
        }
        is ExternalDestination.WebApp -> open { archive ->
            val bot = destination.request.botUserId
            // Strážní bot jen schvaluje vstup do cizího chatu — jeho vlastní chat pod ním nemá co dělat.
            if (destination.request.guardQueryId == 0L) add(ConversationRoute(slot, bot, archive = archive))
            add(webAppRoute(slot, bot, destination.request, archive = archive))
        }
        is ExternalDestination.BotPicker -> open { add(destination.link.toRoute(slot)) }
    }
}

/**
 * Cíl odkazu NAD tím, co je v Chatech otevřené (úprava bota → BotFather): zpět vede zpátky.
 * Větev (hlavní seznam / archiv) se bere z vrcholu zásobníku. První přidaná konverzace je
 * vrstva ([ConversationRoute.layer]), aby ji boční panel pod ní na široké ploše nenásledoval
 * a úprava v něm přežila i s rozepsaným obsahem.
 */
private fun AppNavigation.openOverCurrent(build: MutableList<NavKey>.(archive: Boolean) -> Unit) {
    val chats = stack(ChatsRoute)
    val archive = (chats.lastOrNull() as? ChatBranchRoute)?.archive ?: false
    val from = chats.size
    chats.build(archive)
    val first = (from until chats.size).firstOrNull { chats[it] is ConversationRoute } ?: return
    chats[first] = (chats[first] as ConversationRoute).copy(layer = true)
}
