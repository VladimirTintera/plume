package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.BotInviteNotice
import eu.tintera.plume.core.telegram.CounterpartAccount
import eu.tintera.plume.core.telegram.RegistrationMonth
import eu.tintera.plume.core.telegram.SpamBar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Kontext o odesílateli pro model z pruhu proti spamu ([scamContextOf]). */
class ScamContextTest {
    private fun bar(account: CounterpartAccount?, botInvite: BotInviteNotice? = null) =
        SpamBar(canReportSpam = true, canBlock = true, canAddContact = true, account = account, botInvite = botInvite)

    @Test
    fun cerstvyUcetSeZmenenymJmenem() {
        // Snímek z prosince 2026: registrace srpen 2026, jméno změněné před 12 minutami.
        val account = CounterpartAccount(
            registered = RegistrationMonth(month = 8, year = 2026),
            phoneCountryCode = "CZ",
            nameChangedAt = (NOW - 12 * 60).toInt(),
            photoChangedAt = null,
        )
        val context = scamContextOf("Telegarm", bar(account), NOW)
        assertEquals("Telegarm", context.senderName)
        assertTrue(context.firstContact)
        assertEquals(4, context.accountAgeMonths)
        assertEquals(0, context.nameChangedDaysAgo)
    }

    @Test
    fun staraZmenaJmenaSeNehlasi() {
        val account = CounterpartAccount(null, null, nameChangedAt = (NOW - 400 * 86_400L).toInt(), photoChangedAt = null)
        val context = scamContextOf("Jana", bar(account), NOW)
        assertNull(context.nameChangedDaysAgo)
        assertNull(context.accountAgeMonths)
    }

    @Test
    fun bezPruhuNicNevime() {
        val context = scamContextOf("Jana", null, NOW)
        assertFalse(context.firstContact)
        assertNull(context.accountAgeMonths)
        // Pozvánka k botovi je jiný pruh: píše bot, ke kterému uživatele někdo pozval.
        assertFalse(scamContextOf("Bot", bar(null, BotInviteNotice(inviterName = "Petr", ownerName = null)), NOW).firstContact)
    }

    private companion object {
        /** 15. 12. 2026 13:50 UTC. */
        const val NOW = 1_797_342_600L
    }
}
