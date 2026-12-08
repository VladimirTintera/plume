package eu.tintera.plume.core.telegram

import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.auth_error_generic
import eu.tintera.plume.resources.error_password_invalid
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Hláška k nepovedenému kroku přihlášení (`loginError`) a odhlášený účet (`isSignedOut`). */
class LoginRulesTest {

    @Test
    fun hláškaPřihlášeníZTdlib() {
        assertEquals(UiText(Res.string.error_password_invalid), IllegalStateException("PASSWORD_HASH_INVALID").loginError())
        // Příliš mnoho pokusů: konkrétní věta s časem, ne obecné „Něco se nepovedlo".
        assertNotEquals(UiText(Res.string.auth_error_generic), IllegalStateException("FLOOD_WAIT_120").loginError())
        assertEquals(UiText(Res.string.auth_error_generic), IllegalStateException("Have no idea").loginError())
    }

    @Test
    fun odhlášenýJeKaždýKrokPřihlášeníIOdhlašování() {
        assertTrue(AuthStage.WaitPhoneNumber.isSignedOut)
        assertTrue(AuthStage.WaitQrConfirmation("tg://login?token=x").isSignedOut)
        assertTrue(AuthStage.LoggingOut.isSignedOut)
        assertFalse(AuthStage.Connecting.isSignedOut)
        assertFalse(AuthStage.Ready.isSignedOut)
    }
}
