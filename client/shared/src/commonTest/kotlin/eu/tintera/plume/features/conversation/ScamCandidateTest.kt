package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.BotButton
import eu.tintera.plume.core.telegram.BotButtonKind
import eu.tintera.plume.core.telegram.BotKeyboard
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType
import eu.tintera.plume.core.telegram.SendState
import eu.tintera.plume.core.telegram.Verification
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Předfiltr, který rozhoduje, kdy se model ptá na podvod. */
class ScamCandidateTest {
    private fun message(
        text: String,
        outgoing: Boolean = false,
        entities: List<MessageEntity> = emptyList(),
        verification: Verification? = null,
        keyboard: BotKeyboard? = null,
    ) = ChatMessage(
        id = 1L,
        isOutgoing = outgoing,
        senderName = "Jana",
        senderAvatarFileId = null,
        senderId = 1L,
        text = text,
        entities = entities,
        media = null,
        linkPreview = null,
        reactions = emptyList(),
        sendState = SendState.Sent,
        replyToMessageId = null,
        isService = false,
        timestamp = 1,
        isEdited = false,
        senderVerification = verification,
        keyboard = keyboard,
    )

    @Test
    fun typickyPodvodJeKandidat() {
        assertTrue(isScamCandidate(message("Váš účet bude zablokován, ověřte se na https://telegrarn.org/login")))
        assertTrue(isScamCandidate(message("Gratulujeme, vyhrál jste dárek zdarma!")))
        assertTrue(isScamCandidate(message("Your parcel is waiting, pay the delivery fee: www.example.com")))
        // Odkaz jako entita (popisek bez adresy v textu) a jedno slovo.
        val link = MessageEntity(0, 6, MessageEntityType.Link("https://example.com"))
        assertTrue(isScamCandidate(message("Ověřit zde", entities = listOf(link))))
    }

    @Test
    fun beznaZpravaNeni() {
        assertFalse(isScamCandidate(message("V kolik přijdeš?")))
        assertFalse(isScamCandidate(message("Posílám článek https://example.com/clanek")))
        // Jedno slovo bez odkazu nestačí.
        assertFalse(isScamCandidate(message("Kód od garáže je na lednici")))
        // Celá slova: „won" nechytí „wonderful".
        assertFalse(isScamCandidate(message("What a wonderful day https://example.com")))
    }

    @Test
    fun vlastniAOverenaSeNeposuzuji() {
        val scam = "Váš účet bude zablokován, ověřte heslo"
        assertFalse(isScamCandidate(message(scam, outgoing = true)))
        assertFalse(isScamCandidate(message(scam, verification = Verification.Verified())))
        assertTrue(isScamCandidate(message(scam, verification = Verification.Scam)))
    }

    /**
     * Skutečný podvod (prosinec 2026): falešné „oznámení o účtu" od „Telegarm" bez odkazu
     * v textu. Tlačítko pod ním ukáže až zavření pruhu proti spamu, k čemuž zpráva navádí.
     */
    @Test
    fun falesneOznameniOUctu() {
        assertTrue(isScamCandidate(message(FAKE_ACCOUNT_NOTICE)))
        // I samotné „neověřování" a „omezeny" stačí na dvě slova.
        assertTrue(isScamCandidate(message("Kvůli neověřování budou funkce omezeny.")))
    }

    @Test
    fun tlacitkoSOdkazemJeOdkaz() {
        val button = BotKeyboard(listOf(listOf(BotButton("Ověřit", BotButtonKind.Url("https://example.com/v")))))
        // Jedno slovo (popisek tlačítka) a odkaz v tlačítku.
        assertTrue(isScamCandidate(message("Dokončete proces níže", keyboard = button)))
        assertFalse(isScamCandidate(message("Dokončete proces níže")))
    }

    @Test
    fun vydavaniSeZaTelegram() {
        assertTrue(impersonatesTelegram("Telegarm", message(FAKE_ACCOUNT_NOTICE)))
        assertTrue(impersonatesTelegram("Telegram Support", message("Your account will be restricted")))
        // Jméno je Telegram, ale zpráva o účtu ani ověření nemluví.
        assertFalse(impersonatesTelegram("Telegarm", message("Ahoj, jak se máš?")))
        // Ověřený účet (oficiální Telegram s fajfkou) se neposuzuje.
        assertFalse(impersonatesTelegram("Telegram", message(FAKE_ACCOUNT_NOTICE, verification = Verification.Verified())))
        assertFalse(impersonatesTelegram("Jana", message(FAKE_ACCOUNT_NOTICE)))
        assertFalse(impersonatesTelegram(null, message(FAKE_ACCOUNT_NOTICE)))
    }

    @Test
    fun jmenoNapodobujiciTelegram() {
        listOf(
            "Telegram", "Telegarm", "Telegrarn", "TeIegram", "Te1egram", "Tělegram", "Telegram Support",
            "TelegramSupport", "T.e.l.e.g.r.a.m", "Telegarm Security", "\u0422\u0435legram", "Teleqram",
        ).forEach { assertTrue(looksLikeTelegram(it), it) }
        listOf("Jana Nováková", "Tele", "Gram", "Integral", "Petr Telecký", "Grammar Telecom")
            .forEach { assertFalse(looksLikeTelegram(it), it) }
    }

    private companion object {
        const val FAKE_ACCOUNT_NOTICE = "⚠️ Oznámení o účtu Telegram: Váš účet byl označen jako podezřelý z důvodu " +
            "delšího neověřování. Některé funkce budou brzy omezeny. Dokončete prosím proces ověření do 24 hodin " +
            "pomocí tlačítka níže.\n\n🖥️Klikněte prosím na „X“ v pravém horním rohu ↗️, čímž zobrazíte tlačítko " +
            "pro ověření.\n\n⬇️Zahajte proces ověřování⬇️"
    }
}
