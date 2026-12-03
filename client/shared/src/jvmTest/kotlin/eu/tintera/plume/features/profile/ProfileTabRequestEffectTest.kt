package eu.tintera.plume.features.profile

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.SharedMediaKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Záložka vyžádaná zvenčí („Všechna média" v prohlížeči): profil na ni přeskočí a sbalí hlavičku.
 * Dřív efekt požadavek spotřeboval a tím sám sebe zrušil uprostřed posunu — profil zůstal nahoře.
 */
@OptIn(ExperimentalTestApi::class)
class ProfileTabRequestEffectTest {

    private val requests = ProfileTabRequests()
    private val tabs = mutableStateOf(listOf(ProfileTab.Shared(SharedMediaKind.Media), ProfileTab.Shared(SharedMediaKind.Links)))
    private var handled = 0
    private lateinit var scroll: ScrollState
    private lateinit var pager: PagerState

    /** Hlavička vyšší než okno, pod ní záložky jako v profilu (pager s pevnou výškou). */
    private fun ComposeUiTest.profile() = setContent {
        val currentTabs by rememberUpdatedState(tabs.value)
        scroll = rememberScrollState()
        pager = rememberPagerState { currentTabs.size }
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                Box(Modifier.fillMaxWidth().height(2000.dp))
                HorizontalPager(pager, Modifier.fillMaxWidth().height(400.dp)) { Box(Modifier.fillMaxSize()) }
            }
        }
        ProfileTabRequestEffect(
            requests = requests,
            chatId = CHAT,
            tabs = tabs.value,
            pagerState = pager,
            scrollState = scroll,
            onHandled = { handled++ },
        )
    }

    private fun assertCollapsed(page: Int) {
        assertTrue(scroll.maxValue > 0)
        assertEquals(scroll.maxValue, scroll.value, "hlavička se nesbalila")
        assertEquals(page, pager.currentPage)
        assertEquals(null, requests.request.value)
        assertEquals(1, handled)
    }

    /** Média jako první záložka: přeskok na stránku nic nedělá, celé to nese posun hlavičky. */
    @Test
    fun prvniZalozkaSbaliHlavicku() = runComposeUiTest {
        requests.request(CHAT, SharedMediaKind.Media)
        profile()
        waitForIdle()

        assertCollapsed(page = 0)
    }

    /** Požadavek, který přijde do už otevřeného profilu (prohlížeč z mřížky v profilu). */
    @Test
    fun pozadavekDoOtevrenehoProfilu() = runComposeUiTest {
        profile()
        waitForIdle()
        requests.request(CHAT, SharedMediaKind.Links)
        waitForIdle()

        assertCollapsed(page = 1)
    }

    /** Záložka, která dorazí až s počty: požadavek čeká, pak se vyřídí celý. */
    @Test
    fun zalozkaDorazilaPozdeji() = runComposeUiTest {
        tabs.value = listOf(ProfileTab.Shared(SharedMediaKind.Links))
        requests.request(CHAT, SharedMediaKind.Media)
        profile()
        waitForIdle()
        assertEquals(0, scroll.value)
        assertEquals(CHAT to SharedMediaKind.Media, requests.request.value)

        tabs.value = listOf(ProfileTab.Shared(SharedMediaKind.Links), ProfileTab.Shared(SharedMediaKind.Media))
        waitForIdle()

        assertCollapsed(page = 1)
    }

    /** Požadavek pro jiný chat profil nechá být a nespotřebuje ho. */
    @Test
    fun ciziChatNechaByt() = runComposeUiTest {
        requests.request(OTHER_CHAT, SharedMediaKind.Media)
        profile()
        waitForIdle()

        assertEquals(0, scroll.value)
        assertEquals(OTHER_CHAT to SharedMediaKind.Media, requests.request.value)
        assertEquals(0, handled)
    }

    private companion object {
        const val CHAT = 7L
        const val OTHER_CHAT = 8L
    }
}
