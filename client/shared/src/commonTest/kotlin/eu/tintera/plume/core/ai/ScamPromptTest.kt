package eu.tintera.plume.core.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Prompt a čtení verdiktu modelu u podvodné zprávy. */
class ScamPromptTest {
    @Test
    fun promptNeseZpravu() {
        val prompt = scamPrompt("Vyhrál jsi iPhone, klikni na odkaz")
        assertTrue("Vyhrál jsi iPhone, klikni na odkaz" in prompt)
        assertTrue("UNSURE" in prompt)
    }

    @Test
    fun cteDruhIVObalu() {
        assertEquals(ScamKind.Phishing, parseScamVerdict("PHISHING"))
        assertEquals(ScamKind.Prize, parseScamVerdict("prize."))
        assertEquals(ScamKind.Money, parseScamVerdict("Answer: \"MONEY\""))
    }

    @Test
    fun veSpornemPripadeMlci() {
        assertNull(parseScamVerdict("SAFE"))
        assertNull(parseScamVerdict("UNSURE"))
        assertNull(parseScamVerdict(""))
        assertNull(parseScamVerdict("I think it is fine"))
        // Dva druhy naráz, nebo druh s pochybností: model si jistý není.
        assertNull(parseScamVerdict("PHISHING or PRIZE"))
        assertNull(parseScamVerdict("PHISHING, but UNSURE"))
    }

    @Test
    fun kontextOdesilateleJdeDoPromptu() {
        val prompt = scamPrompt(
            "Dokončete ověření účtu",
            context = ScamContext(
                senderName = "Telegarm",
                firstContact = true,
                accountAgeMonths = 4,
                nameChangedDaysAgo = 0,
                buttons = listOf(ScamButton("Ověřit", "https://example.com/verify")),
            ),
        )
        assertTrue("Sender name: \"Telegarm\"" in prompt)
        assertTrue("not in the user's contacts" in prompt)
        assertTrue("created 4 months ago" in prompt)
        assertTrue("changed their name today" in prompt)
        assertTrue("\"Ověřit\" -> https://example.com/verify" in prompt)
        // Kontext je před volbou verdiktu, ne až za ní.
        assertTrue(prompt.indexOf("Sender name") < prompt.indexOf("PHISHING"))
    }

    @Test
    fun bezKontextuPromptMlci() {
        assertFalse("What the app knows" in scamPrompt("Ahoj"))
    }

    @Test
    fun vydavaniSeModelNevraci() {
        // Druh, který pozná jen pravidlo, model nemá jak „vymyslet".
        assertNull(parseScamVerdict("IMPERSONATION"))
    }
}
