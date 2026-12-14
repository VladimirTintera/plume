package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.MessageTimeline
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.telegram.WriteAccess
import eu.tintera.plume.core.telegram.ContentAccess
import eu.tintera.plume.core.telegram.ChatInfo
import eu.tintera.plume.core.telegram.testMessage
import eu.tintera.plume.core.telegram.BotIntro
import eu.tintera.plume.core.telegram.BusinessIntro
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BotStartTest {

    private val bot = BotIntro(description = "Umím hody kostkou.")

    @Test
    fun prazdnyChatSBotemNabidneStart() {
        assertTrue(showsBotStart(ConversationState(timeline = MessageTimeline(reachedStart = true), botIntro = bot, loading = false)))
    }

    @Test
    fun pozvankaKBotoviStartNeskryje() {
        // Pozvaný má v chatu jen servisní „X tě pozval(a) k tomuto botovi" — bot nespuštěný.
        val invite = testMessage(1, text = "").copy(isService = true)
        val state = ConversationState(timeline = MessageTimeline(messages = listOf(invite), reachedStart = true), botIntro = bot, loading = false)
        assertTrue(showsBotStart(state))
        // Profil bota přes celou plochu ne: oznámení o pozvání musí zůstat vidět.
        assertFalse(showsBotIntro(state))
        // Jakmile je v chatu skutečná zpráva, Start zmizí.
        val written = state.copy(timeline = state.timeline.copy(messages = listOf(invite, testMessage(2))))
        assertFalse(showsBotStart(written))
    }

    @Test
    fun predPrvnimNactenimSeStartNenabizi() {
        // Výchozí stav je prázdný a nenačítá — historie ale ještě nebyla ani vyžádaná.
        assertFalse(showsBotStart(ConversationState(botIntro = bot)))
    }

    @Test
    fun behemNacitaniSeStartNenabizi() {
        // Prázdná historie, která se ještě načítá, by se tvářila jako nespuštěný bot.
        assertFalse(showsBotStart(ConversationState(timeline = MessageTimeline(reachedStart = true), botIntro = bot, loading = true)))
    }

    @Test
    fun parametrZOdkazuNabidneStartIVRozepsanemChatu() {
        val state = ConversationState(botIntro = bot, loading = false, botStartParameter = "hello")
        assertTrue(showsBotStart(state))
    }

    @Test
    fun bezBotaStartNeni() {
        assertFalse(showsBotStart(ConversationState(botIntro = null, loading = false)))
        assertFalse(showsBotStart(ConversationState(botIntro = null, loading = false, botStartParameter = "x")))
    }

    @Test
    fun profilBotaJenVPrazdnemNactenemChatu() {
        assertTrue(showsBotIntro(ConversationState(timeline = MessageTimeline(reachedStart = true), botIntro = bot)))
        // Parametr z odkazu Start nabídne hned, profil až nad načtenou prázdnou historií.
        assertFalse(showsBotIntro(ConversationState(botIntro = bot, botStartParameter = "x")))
        assertFalse(showsBotIntro(ConversationState(timeline = MessageTimeline(reachedStart = true), botIntro = null)))
    }

    private val business = BusinessIntro(title = "Vítejte", message = "Odpovídáme do hodiny.")

    /** Úvodní stránka firmy jen nad načtenou prázdnou historií, jako profil bota. */
    @Test
    fun uvodniStrankaFirmyJenVPrazdnemNactenemChatu() {
        assertTrue(showsBusinessIntro(ConversationState(timeline = MessageTimeline(reachedStart = true), businessIntro = business)))
        assertFalse(showsBusinessIntro(ConversationState(businessIntro = business)))
        assertFalse(showsBusinessIntro(ConversationState(timeline = MessageTimeline(reachedStart = true), businessIntro = business, loading = true)))
        assertFalse(showsBusinessIntro(ConversationState(timeline = MessageTimeline(reachedStart = true), businessIntro = null)))
    }

    /** Firma bez bota Start nenabízí; bot s úvodní stránkou firmy má přednost svou stránkou. */
    @Test
    fun firmaStartNenabiziABotMaPrednost() {
        val firm = ConversationState(timeline = MessageTimeline(reachedStart = true), businessIntro = business)
        assertFalse(showsBotStart(firm))
        assertTrue(showsIntroPage(firm))

        val botFirm = ConversationState(timeline = MessageTimeline(reachedStart = true), botIntro = bot, businessIntro = business)
        assertTrue(showsBotIntro(botFirm))
        assertFalse(showsBusinessIntro(botFirm))
    }

    private val person = testChatInfo().copy(isWithPerson = true)
    private fun empty(info: ChatInfo = person) = ConversationState(timeline = MessageTimeline(reachedStart = true), info = info)

    /** Samolepka na pozdrav: prázdný načtený chat s člověkem, kam se smí psát i posílat samolepky. */
    @Test
    fun pozdravJenVPrazdnemChatuSClovekem() {
        assertTrue(showsGreetingSticker(empty()))
        assertFalse(showsGreetingSticker(ConversationState(info = person)), "před načtením historie ne")
        assertFalse(showsGreetingSticker(empty().withMessages(listOf(testMessage(1)))), "chat se zprávami ne")
        assertFalse(showsGreetingSticker(empty(testChatInfo())), "bot, Uložené zprávy, skupina ne")
    }

    @Test
    fun pozdravUstoupiStranceBotaFirmyAZakazum() {
        assertFalse(showsGreetingSticker(empty().copy(botIntro = bot)))
        assertFalse(showsGreetingSticker(empty().copy(businessIntro = business)), "firma má vlastní samolepku")
        assertFalse(showsGreetingSticker(empty(person.copy(content = ContentAccess.All.copy(stickers = false)))))
        assertFalse(showsGreetingSticker(empty(person.copy(writeAccess = WriteAccess.entries.first { it != WriteAccess.Allowed }))))
        assertFalse(showsGreetingSticker(empty().copy(error = UiText.Raw("chyba"))), "chybu hlásí prázdný stav")
    }
}
