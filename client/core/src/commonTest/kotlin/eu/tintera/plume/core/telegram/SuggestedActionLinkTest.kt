package eu.tintera.plume.core.telegram

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** Kdy se ukáže vlastní doporučená akce od Telegramu — podle toho, kam vede její odkaz. */
class SuggestedActionLinkTest {

    private suspend fun opens(url: String, result: Result<InternalLink?>) =
        SuggestedAction.Custom(name = "x", title = "", description = "", url = url).opensInPlume { result }

    @Test
    fun odkazKteryNikamNevedeSeVynecha() = runTest {
        assertFalse(opens("tg://premium_multigift?ref=x", Result.success(null)))
        assertFalse(opens("TG:send_gift", Result.success(null)))
        assertFalse(opens("tg://send_gift", Result.success(InternalLink.DeepLinkInfo(MessageBody(text = "Update"), needsUpdate = true))))
        assertFalse(opens("tg://settings/send-gift", Result.success(InternalLink.Screen(AppScreen.Settings))))
    }

    @Test
    fun odkazKteryPlumeOtevreZustane() = runTest {
        assertTrue(opens("tg://settings/privacy", Result.success(InternalLink.Screen(AppScreen.Privacy))))
        assertTrue(opens("tg://resolve?domain=x", Result.success(InternalLink.Chat(1))))
        // Webový odkaz, který Plume nezná, otevře prohlížeč.
        assertTrue(opens("https://t.me/x", Result.success(null)))
    }

    @Test
    fun chybaDotazuKartuNeskryje() = runTest {
        assertTrue(opens("tg://resolve?domain=x", Result.failure(Exception("network"))))
    }

    @Test
    fun doLoguJdeOdkazBezParametru() {
        assertEquals("tg://giftcode", "tg://giftcode?slug=tajne".withoutLinkParameters())
    }
}
