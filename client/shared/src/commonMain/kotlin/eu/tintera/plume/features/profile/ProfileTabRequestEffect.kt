package eu.tintera.plume.features.profile

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/**
 * Vyřídí záložku vyžádanou zvenčí („Všechna média" v prohlížeči, [ProfileTabRequests]): profil
 * na ni přeskočí, jakmile ji v [tabs] má, a sbalí hlavičku ([scrollState] až dolů), ať je obsah
 * záložky vidět hned. [onHandled] dá vědět, že hlavní záložka chatu už přeskakovat nemá.
 * Nevyřízený požadavek (chat záložku nemá) se zahodí s profilem, jinak by přeskočil až při
 * některém dalším otevření.
 *
 * **Požadavek NESMÍ být klíčem efektu, který ho spotřebuje.** Dřív to byl `LaunchedEffect(požadavek,
 * záložky)`, který zavolal `consume` a pak posouval: `consume` požadavek vynuluje, další
 * rekompozice změní klíč a Compose běžící efekt zruší — uprostřed `animateScrollTo`. Profil pak
 * zůstal nahoře u údajů; přeskok na stránku nebylo vidět, protože Média bývají první záložka.
 * Zrušit ho uměly i záložky, které dorážejí s počty (Společné skupiny o 300 ms později). Proto
 * jeden efekt po celou dobu profilu sleduje požadavek a záložky jako tok a posun běží ve vlastní
 * korutině, které změna požadavku ani záložek nesahá.
 */
@Composable
internal fun ProfileTabRequestEffect(
    requests: ProfileTabRequests,
    chatId: Long,
    tabs: List<ProfileTab>,
    pagerState: PagerState,
    scrollState: ScrollState,
    onHandled: () -> Unit,
) {
    val currentTabs by rememberUpdatedState(tabs)
    val currentOnHandled by rememberUpdatedState(onHandled)
    LaunchedEffect(requests, chatId, pagerState, scrollState) {
        combine(requests.request, snapshotFlow { currentTabs }) { request, tabs ->
            request?.takeIf { it.first == chatId }
                ?.let { (_, kind) -> tabs.indexOf(ProfileTab.Shared(kind)) }
                ?.takeIf { it >= 0 }
        }.filterNotNull().collect { index ->
            requests.consume(chatId)
            currentOnHandled()
            // Vlastní korutina: posun přeruší tah prstem (výjimka zrušení), a ta nesmí ukončit
            // sběr dalších požadavků.
            launch {
                pagerState.scrollToPage(index)
                // Hlavička během posunu ještě roste (dorážejí údaje), takže cíl z prvního kola
                // nemusí být dno. Pár kol stačí; nekonečná smyčka nad měnícím se obsahem ne.
                repeat(COLLAPSE_ATTEMPTS) {
                    if (scrollState.value >= scrollState.maxValue) return@launch
                    scrollState.animateScrollTo(scrollState.maxValue)
                }
            }
        }
    }
    DisposableEffect(requests, chatId) { onDispose { requests.consume(chatId) } }
}

private const val COLLAPSE_ATTEMPTS = 3
