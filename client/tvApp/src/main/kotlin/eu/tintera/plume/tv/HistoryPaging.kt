package eu.tintera.plume.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow

/**
 * Dočítá historii [state], když se fokus blíží okraji načteného seznamu: starší, když poslední
 * viditelná položka ([lastVisible]) leží do [ahead] položek od konce ([itemCount]); novější
 * (jen s [newer], okno uprostřed historie), když první viditelná ([firstVisible]) leží do
 * [ahead] od začátku.
 *
 * **Hlídá se i počet načtených ZPRÁV, ne jen pozice v seznamu.** Seznam nemá položku za každou
 * zprávu: feed kanálu vynechá servisní zprávy a album složí do jedné karty. Stránka, ze které
 * nevznikla jediná nová položka (čtyřicet servisních zpráv za sebou), nepohnula se seznamem,
 * fokus stál na poslední kartě a dál šipkou nešel — a protože se dočítání spouštělo jen změnou
 * viditelného indexu, feed zůstal natrvalo useknutý, zatímco telefon (servisní zprávy kreslí)
 * starší příspěvky ukázal. Teď každá dočtená stránka vyhodnotí okraj znovu, takže se čte dál,
 * dokud nepřibude co ukázat nebo historie neskončí. Totéž zachrání okraj, na který fokus dojel
 * během čtení (volání se tehdy vrátí naprázdno).
 *
 * Nepovedené čtení počet zpráv nezmění, takže se nezačne opakovat dokola; zkusí se znovu až
 * s dalším pohybem fokusu.
 */
@Composable
fun PageHistoryNearEdges(
    state: ConversationState,
    ahead: Int,
    itemCount: Int,
    lastVisible: () -> Int?,
    firstVisible: (() -> Int?)? = null,
) {
    val count by rememberUpdatedState(itemCount)
    LaunchedEffect(state) {
        snapshotFlow { Triple(lastVisible(), count, state.messages?.size) }
            .collect { (last, items, _) -> if (last != null && last >= items - ahead) state.loadOlder() }
    }
    if (firstVisible == null) return
    LaunchedEffect(state) {
        snapshotFlow { firstVisible() to state.messages?.size }
            .collect { (first, _) -> if (first != null && first <= ahead) state.loadNewer() }
    }
}
