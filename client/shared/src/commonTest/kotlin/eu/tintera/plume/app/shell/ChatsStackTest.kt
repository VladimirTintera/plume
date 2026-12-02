package eu.tintera.plume.app.shell

import eu.tintera.plume.core.accounts.AccountSlot
import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.navigation.ArchiveRoute
import eu.tintera.plume.core.navigation.ChatProfileRoute
import eu.tintera.plume.core.navigation.ChatsRoute
import eu.tintera.plume.core.navigation.EventLogRoute
import eu.tintera.plume.core.navigation.MemberRightsRoute
import eu.tintera.plume.core.navigation.RemovedMembersRoute
import eu.tintera.plume.core.navigation.ConversationRoute
import eu.tintera.plume.core.navigation.EditChatRoute
import eu.tintera.plume.core.navigation.InviteLinksRoute
import eu.tintera.plume.core.navigation.ForumTopicsRoute
import eu.tintera.plume.core.navigation.MediaRoute
import eu.tintera.plume.core.telegram.ChatFolder
import eu.tintera.plume.features.chats.ArchiveChange
import eu.tintera.plume.features.conversation.ChatTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val slot = AccountSlot.Primary

/** Pravidla nad zásobníkem Chatů — viz `ChatsStack.kt`. */
class ChatsStackTest {

    @Test
    fun bezArchivuJeVidetHlavniSeznam() {
        val stack = listOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 1))

        assertEquals(ChatFolder.Main, stack.shownChatFolder())
    }

    @Test
    fun sArchivemNahoreJeVidetArchiv() {
        val stack = listOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 1), ArchiveRoute)

        assertEquals(ChatFolder.Archive, stack.shownChatFolder())
    }

    @Test
    fun rozhodujePosledniListPanelNeJenPritomnostArchivu() {
        // Konverzace ani profil nad archivem seznam vlevo nemění — pořád je to archiv.
        val stack = listOf<NavKey>(
            ChatsRoute,
            ArchiveRoute,
            ConversationRoute(slot, chatId = 2, archive = true),
            ChatProfileRoute(slot, chatId = 2, archive = true),
        )

        assertEquals(ChatFolder.Archive, stack.shownChatFolder())
    }

    @Test
    fun otevrenaKonverzaceHlavnihoSeznamuNeniOtevrenaKonverzaceArchivu() {
        // Regrese: prázdný archiv nad otevřenou konverzací hlavního seznamu musí dostat
        // celou šířku, jinak vedle prázdného stavu stojí placeholder „vyber chat vlevo".
        val stack = listOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 1), ArchiveRoute)

        assertFalse(stack.hasOpenConversation(ChatFolder.Archive))
        assertTrue(stack.hasOpenConversation(ChatFolder.Main))
    }

    @Test
    fun otevrenaKonverzaceArchivuNeniOtevrenaKonverzaceHlavnihoSeznamu() {
        val stack = listOf<NavKey>(ChatsRoute, ArchiveRoute, ConversationRoute(slot, chatId = 2, archive = true))

        assertTrue(stack.hasOpenConversation(ChatFolder.Archive))
        assertFalse(stack.hasOpenConversation(ChatFolder.Main))
    }

    @Test
    fun zpetZArchivuOdebereCelouJehoVetevAZanechaOtevrenyChat() {
        val mainChat = ConversationRoute(slot, chatId = 1)
        val stack = mutableListOf<NavKey>(
            ChatsRoute,
            mainChat,
            ArchiveRoute,
            ConversationRoute(slot, chatId = 2, archive = true),
            ChatProfileRoute(slot, chatId = 2, archive = true),
        )

        stack.closeArchive()

        assertEquals(listOf<NavKey>(ChatsRoute, mainChat), stack)
    }

    /**
     * Celou větev i s úpravou skupiny a podstránkami nad ní. Dokud měl archiv vlastní typy rout,
     * výčet v `closeArchive` je vynechával a po návratu z archivu zůstávaly v zásobníku.
     */
    @Test
    fun zpetZArchivuOdeberIUpravuSkupinyNadProfilem() {
        val mainChat = ConversationRoute(slot, chatId = 1)
        val stack = mutableListOf<NavKey>(
            ChatsRoute,
            mainChat,
            ArchiveRoute,
            ConversationRoute(slot, chatId = 2, archive = true),
            ChatProfileRoute(slot, chatId = 2, archive = true),
            EditChatRoute(slot, chatId = 2, archive = true),
            InviteLinksRoute(slot, chatId = 2, archive = true),
        )

        stack.closeArchive()

        assertEquals(listOf<NavKey>(ChatsRoute, mainChat), stack)
    }

    /** Nalezená zpráva nahradí konverzaci HLAVNÍHO seznamu; archivní je teď téhož typu a musí zůstat. */
    @Test
    fun nalezenaZpravaNeodebereKonverzaciArchivu() {
        val archived = ConversationRoute(slot, chatId = 2, archive = true)
        val stack = mutableListOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 1), ArchiveRoute, archived)

        stack.openFoundMessage(slot, chatId = 3, messageId = 30, topicId = null)

        assertEquals(listOf<NavKey>(ChatsRoute, ArchiveRoute, archived, ConversationRoute(slot, chatId = 3, messageId = 30)), stack)
    }

    @Test
    fun archivaceZavreKonverzaciVHlavnimSeznamu() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 1))

        stack.closeConversationOf(slot, ArchiveChange(chatId = 1, archived = true))

        assertEquals(listOf<NavKey>(ChatsRoute), stack)
    }

    /** Výběr víc chatů archivuje naráz — zavře se konverzace kteréhokoli z nich. */
    @Test
    fun archivaceVyberuZavreKonverzaciKterehokoliChatu() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 3))

        stack.closeConversationOf(slot, ArchiveChange(chatIds = listOf(1, 3), archived = true))

        assertEquals(listOf<NavKey>(ChatsRoute), stack)
    }

    @Test
    fun vraceniZArchivuZavreKonverzaciVArchivu() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ArchiveRoute, ConversationRoute(slot, chatId = 2, archive = true))

        stack.closeConversationOf(slot, ArchiveChange(chatId = 2, archived = false))

        assertEquals(listOf<NavKey>(ChatsRoute, ArchiveRoute), stack)
    }

    @Test
    fun zaviraSeJenVetevZeKtereChatOdesel() {
        val mainChat = ConversationRoute(slot, chatId = 2)
        val archiveChat = ConversationRoute(slot, chatId = 2, archive = true)

        // Archivace se týká hlavního seznamu, archivní konverzace téhož chatu zůstane.
        val archiving = mutableListOf<NavKey>(ChatsRoute, mainChat, ArchiveRoute, archiveChat)
        archiving.closeConversationOf(slot, ArchiveChange(chatId = 2, archived = true))
        assertEquals(listOf<NavKey>(ChatsRoute, ArchiveRoute, archiveChat), archiving)

        // A naopak.
        val unarchiving = mutableListOf<NavKey>(ChatsRoute, mainChat, ArchiveRoute, archiveChat)
        unarchiving.closeConversationOf(slot, ArchiveChange(chatId = 2, archived = false))
        assertEquals(listOf<NavKey>(ChatsRoute, mainChat, ArchiveRoute), unarchiving)
    }

    /** Vrácení z pruhu stěhuje konverzaci z archivu do hlavního seznamu, ne ji zavírá. */
    @Test
    fun vraceniZPruhuPrestehujeKonverzaciDoHlavnihoSeznamu() {
        val stack = mutableListOf<NavKey>(
            ChatsRoute,
            ConversationRoute(slot, chatId = 1),
            ChatProfileRoute(slot, chatId = 1),
            ArchiveRoute,
            ChatProfileRoute(slot, chatId = 3, archive = true),
            EditChatRoute(slot, chatId = 3, archive = true),
            ConversationRoute(slot, chatId = 2, archive = true),
        )

        stack.moveConversationToMain(slot, chatId = 2)

        // Z archivu nezbylo nic a konverzace hlavního seznamu (i s profilem) je nahrazená.
        assertEquals(listOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 2)), stack)
    }

    @Test
    fun vraceniZPruhuMimoArchivNicNemeni() {
        // Chat z archivu otevřený z hledání nebo notifikace stojí v hlavní větvi; tam není kam stěhovat.
        val stack = mutableListOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 2))

        stack.moveConversationToMain(slot, chatId = 2)

        assertEquals(listOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 2)), stack)
    }

    @Test
    fun jinyChatSeNezavira() {
        val mainChat = ConversationRoute(slot, chatId = 1)
        val profile = ChatProfileRoute(slot, chatId = 1)
        val stack = mutableListOf<NavKey>(ChatsRoute, mainChat, profile)

        stack.closeConversationOf(slot, ArchiveChange(chatId = 99, archived = true))

        assertEquals(listOf<NavKey>(ChatsRoute, mainChat, profile), stack)
    }

    /** Po smazání chatu z profilu nesmí zůstat jeho profil ani konverzace — ostatní ano. */
    @Test
    fun zavreniChatuOdeberJenJehoRouty() {
        val stack = mutableListOf<NavKey>(
            ChatsRoute,
            ConversationRoute(slot, chatId = 1),
            ChatProfileRoute(slot, chatId = 2),
            ConversationRoute(slot, chatId = 2),
            ChatProfileRoute(slot, chatId = 1),
            MediaRoute(slot, chatId = 1, messageId = 5),
            ArchiveRoute,
            ConversationRoute(slot, chatId = 1, archive = true),
            ChatProfileRoute(slot, chatId = 1, archive = true),
        )

        stack.closeChat(slot, 1)

        assertEquals(listOf<NavKey>(ChatsRoute, ChatProfileRoute(slot, chatId = 2), ConversationRoute(slot, chatId = 2), ArchiveRoute), stack)
    }

    @Test
    fun seznamTematJeOtevrenaKonverzaceSveVetve() {
        // Nad prázdným archivem se podle toho rozhoduje, jestli zůstane dvoupanel.
        val main = listOf<NavKey>(ChatsRoute, ForumTopicsRoute(slot, chatId = 1), ArchiveRoute)
        assertTrue(main.hasOpenConversation(ChatFolder.Main))
        assertFalse(main.hasOpenConversation(ChatFolder.Archive))

        val archive = listOf<NavKey>(ChatsRoute, ArchiveRoute, ForumTopicsRoute(slot, chatId = 1, archive = true))
        assertTrue(archive.hasOpenConversation(ChatFolder.Archive))
    }

    @Test
    fun zavreniArchivuOdeberTemaIKonverzaciTematu() {
        val stack = mutableListOf<NavKey>(
            ChatsRoute,
            ArchiveRoute,
            ForumTopicsRoute(slot, chatId = 2, archive = true),
            ConversationRoute(slot, chatId = 2, topicId = 7, archive = true),
        )

        stack.closeArchive()

        assertEquals(listOf<NavKey>(ChatsRoute), stack)
    }

    @Test
    fun zavreniChatuOdeberITemata() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ForumTopicsRoute(slot, chatId = 1), ConversationRoute(slot, chatId = 1, topicId = 3))

        stack.closeChat(slot, 1)

        assertEquals(listOf<NavKey>(ChatsRoute), stack)
    }

    @Test
    fun archivaceForaZavreJehoTemata() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ForumTopicsRoute(slot, chatId = 1), ConversationRoute(slot, chatId = 1, topicId = 3))

        stack.closeConversationOf(slot, ArchiveChange(chatId = 1, archived = true))

        assertEquals(listOf<NavKey>(ChatsRoute), stack)
    }

    @Test
    fun odkazNaTemaOtevreTemaNadKonverzaci() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 1))

        stack.openTarget(slot, ChatTarget(chatId = 2, messageId = 50, topicId = 7), archive = false)

        assertEquals(
            listOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 1), ConversationRoute(slot, chatId = 2, messageId = 50, topicId = 7)),
            stack,
        )
    }

    @Test
    fun odkazDoOtevrenehoTematuHoNezdvoji() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ForumTopicsRoute(slot, chatId = 2), ConversationRoute(slot, chatId = 2, topicId = 7))

        stack.openTarget(slot, ChatTarget(chatId = 2, messageId = 50, topicId = 7), archive = false)

        assertEquals(3, stack.size)
    }

    @Test
    fun odkazDoJinehoTematuTeheSkupinyHoPrida() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ForumTopicsRoute(slot, chatId = 2), ConversationRoute(slot, chatId = 2, topicId = 7))

        stack.openTarget(slot, ChatTarget(chatId = 2, topicId = 8), archive = false)

        assertEquals(ConversationRoute(slot, chatId = 2, topicId = 8), stack.last())
    }

    @Test
    fun skupinaSTematyBezTematuOtevreSeznamTemat() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 1))

        stack.openTarget(slot, ChatTarget(chatId = 2, forum = true), archive = false)
        stack.openTarget(slot, ChatTarget(chatId = 2, forum = true), archive = false)

        assertEquals(listOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 1), ForumTopicsRoute(slot, chatId = 2)), stack)
    }

    @Test
    fun obycejnyChatSeNezdvoji() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 1))

        stack.openTarget(slot, ChatTarget(chatId = 1), archive = false)

        assertEquals(listOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 1)), stack)
    }

    @Test
    fun zTematuVedeOdkazDoCeleSkupiny() {
        // Téma téže skupiny není „otevřený chat": zpráva mimo téma se musí otevřít.
        val stack = mutableListOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 2, topicId = 7))

        stack.openTarget(slot, ChatTarget(chatId = 2, messageId = 50), archive = false)

        assertEquals(ConversationRoute(slot, chatId = 2, messageId = 50), stack.last())
    }

    @Test
    fun vlaknoKomentaruSeOteviraVzdy() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 1))

        stack.openTarget(slot, ChatTarget(chatId = 3, threadId = 9), archive = false)

        assertEquals(ConversationRoute(slot, chatId = 3, threadId = 9), stack.last())
    }

    @Test
    fun vArchivuSeOteviraArchivniVetev() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ArchiveRoute, ConversationRoute(slot, chatId = 1, archive = true))

        stack.openTarget(slot, ChatTarget(chatId = 2, topicId = 7), archive = true)
        stack.openTarget(slot, ChatTarget(chatId = 4, forum = true), archive = true)

        assertEquals(
            listOf<NavKey>(
                ChatsRoute,
                ArchiveRoute,
                ConversationRoute(slot, chatId = 1, archive = true),
                ConversationRoute(slot, chatId = 2, topicId = 7, archive = true),
                ForumTopicsRoute(slot, chatId = 4, archive = true),
            ),
            stack,
        )
    }

    @Test
    fun nalezenaZpravaVTematuMaPodSebouSeznamTemat() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ForumTopicsRoute(slot, chatId = 1), ConversationRoute(slot, chatId = 1, topicId = 3))

        stack.openFoundMessage(slot, chatId = 2, messageId = 50, topicId = 7)

        assertEquals(
            listOf<NavKey>(ChatsRoute, ForumTopicsRoute(slot, chatId = 2), ConversationRoute(slot, chatId = 2, messageId = 50, topicId = 7)),
            stack,
        )
    }

    @Test
    fun nalezenaZpravaMimoTemaNahradiKonverzaci() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 1))

        stack.openFoundMessage(slot, chatId = 2, messageId = 50, topicId = null)

        assertEquals(listOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 2, messageId = 50)), stack)
    }

    @Test
    fun prevedenaSkupinaPrepiseKonverzaciAProfilUpravaZustava() {
        val stack = mutableListOf<NavKey>(
            ChatsRoute,
            ConversationRoute(slot, chatId = 5, messageId = 7),
            MediaRoute(slot, chatId = 5, messageId = 7),
            ChatProfileRoute(slot, 5),
            EditChatRoute(slot, 5),
            InviteLinksRoute(slot, 5),
        )

        stack.replaceUpgradedChat(slot, old = 5, new = 9)

        // Bez skoku na zprávu: id zpráv v nové skupině jsou jiná. Úprava zůstává se starým id,
        // její ViewModel se přepnul sám.
        assertEquals(listOf<NavKey>(ChatsRoute, ConversationRoute(slot, 9), ChatProfileRoute(slot, 9), EditChatRoute(slot, 5)), stack)
    }

    @Test
    fun prevodSkupinyVArchivuNesahaNaJineChaty() {
        val stack = mutableListOf<NavKey>(
            ChatsRoute,
            ConversationRoute(slot, chatId = 1),
            ArchiveRoute,
            ConversationRoute(slot, chatId = 5, archive = true),
            ChatProfileRoute(slot, 5, archive = true),
            EditChatRoute(slot, 5, archive = true),
        )

        stack.replaceUpgradedChat(slot, old = 5, new = 9)

        assertEquals(
            listOf<NavKey>(ChatsRoute, ConversationRoute(slot, 1), ArchiveRoute, ConversationRoute(slot, 9, archive = true), ChatProfileRoute(slot, 9, archive = true), EditChatRoute(slot, 5, archive = true)),
            stack,
        )
    }

    @Test
    fun konverzacePrimoNaSeznamuVyrustaZRadku() {
        val conversation = ConversationRoute(slot, chatId = 1)
        val archived = ConversationRoute(slot, chatId = 9, archive = true)

        assertTrue(listOf<NavKey>(ChatsRoute, conversation).liesOnChatList(conversation))
        assertTrue(listOf<NavKey>(ChatsRoute, ArchiveRoute, archived).liesOnChatList(archived))
    }

    @Test
    fun tematoNadSeznamemTematNevyrustaZRadku() {
        val topic = ConversationRoute(slot, chatId = 1, topicId = 5)
        val stack = listOf<NavKey>(ChatsRoute, ForumTopicsRoute(slot, chatId = 1), topic)

        assertTrue(stack.liesOnChatList(ForumTopicsRoute(slot, chatId = 1)))
        assertFalse(stack.liesOnChatList(topic))
    }

    @Test
    fun odebranaPolozkaNeleziNaSeznamu() {
        assertFalse(listOf<NavKey>(ChatsRoute).liesOnChatList(ConversationRoute(slot, chatId = 1)))
        assertFalse(listOf<NavKey>(ConversationRoute(slot, chatId = 1)).liesOnChatList(ConversationRoute(slot, chatId = 1)))
    }

    /** Skupina smazaná pro všechny se maže z úpravy — zmizet musí i ta a všechno nad ní. */
    @Test
    fun smazanyChatZavreIUpravuAObrazovkyNadNi() {
        val stack = mutableListOf<NavKey>(
            ChatsRoute,
            ConversationRoute(slot, chatId = 1),
            ChatProfileRoute(slot, chatId = 1),
            EditChatRoute(slot, chatId = 1),
            RemovedMembersRoute(slot, chatId = 1, banned = true),
            MemberRightsRoute(slot, chatId = 1, userId = 5, admin = false),
            EventLogRoute(slot, chatId = 1),
        )

        stack.closeChat(slot, 1)

        assertEquals(listOf<NavKey>(ChatsRoute), stack)
    }
}
