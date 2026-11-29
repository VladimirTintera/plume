package eu.tintera.plume.features.forum

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Icon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import eu.tintera.plume.core.telegram.ForumTopic
import eu.tintera.plume.core.ui.ForumTopicIcon
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.add_24dp
import eu.tintera.plume.resources.forum_sidebar_all
import eu.tintera.plume.resources.forum_sidebar_topic_actions
import eu.tintera.plume.resources.forum_topic_new
import org.jetbrains.compose.resources.painterResource
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import org.jetbrains.compose.resources.stringResource

/**
 * Záložky témat nahoře v konverzaci ([eu.tintera.plume.core.telegram.ForumLayout.Tabs]): stav,
 * který rámeček položky (`TopicSidebarFrame`) podá hlavičce konverzace ([LocalTopicTabs]).
 *
 * Výběr i ViewModel témat patří rámečku, ne konverzaci: ta se s každým tématem skládá znovu
 * (`key`), a posun lišty i stránkování témat by se s ní ztratily.
 */
@Stable
class TopicTabs internal constructor(
    internal val viewModel: ForumTopicsViewModel,
    /** Vybrané téma; `null` = „Vše". */
    val selected: Int?,
    internal val onSelect: (Int?) -> Unit,
    internal val scroll: ScrollState,
    /** Podržení záložky tématu: nabídka nad tématem, jako v panelu a seznamu. */
    internal val onHold: (ForumTopic) -> Unit,
)

/**
 * Záložky témat pro hlavičku konverzace; `null` = konverzace žádné nemá (běžný chat, skupina se
 * seznamem témat nebo s panelem po straně). Lokál místo parametru: hlavička je o dvě úrovně níž
 * v `ConversationScreen` a záložky by se musely protáhnout přes ni i přes `ConversationNavigation`.
 */
val LocalTopicTabs = compositionLocalOf<TopicTabs?> { null }

/**
 * Lišta záložek pod hlavičkou: „Vše" a témata v pořadí seznamu témat, s ikonou tématu a počtem
 * nepřečtených. Standardní záložky M3 s podtržením (návrh A — žádné čipy); roluje do stran
 * a vybranou záložku si posune do obrazu sama. Podržení tématu otevře nabídku nad tématem,
 * a smí-li uživatel zakládat, na konci lišty je „Nové téma" (ikona plus, jako v panelu).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicTabsRow(tabs: TopicTabs, containerColor: Color) {
    val state by tabs.viewModel.state.collectAsState()
    val topics = state.topics
    // Index v liště („Vše" je nultá); -1 = vybrané téma ještě není načtené — bez podtržení.
    val index = when (val id = tabs.selected) {
        null -> 0
        else -> topics.indexOfFirst { it.id == id }.let { if (it >= 0) it + 1 else -1 }
    }
    // Další stránka témat, když lišta dojede ke konci (lišta není líná, roluje celá).
    LaunchedEffect(tabs.scroll) {
        snapshotFlow { tabs.scroll.maxValue > 0 && tabs.scroll.value >= tabs.scroll.maxValue - LOAD_MORE_DISTANCE }
            .distinctUntilChanged()
            .filter { it }
            .collect { tabs.viewModel.loadMore() }
    }
    PrimaryScrollableTabRow(
        selectedTabIndex = index.coerceAtLeast(0),
        scrollState = tabs.scroll,
        containerColor = containerColor,
        edgePadding = EDGE_PADDING,
        minTabWidth = MIN_TAB_WIDTH,
        indicator = {
            if (index >= 0) {
                TabRowDefaults.PrimaryIndicator(Modifier.tabIndicatorOffset(index, matchContentSize = true), width = Dp.Unspecified)
            }
        },
    ) {
        Tab(
            selected = tabs.selected == null,
            onClick = { tabs.onSelect(null) },
            text = { Text(stringResource(Res.string.forum_sidebar_all), maxLines = 1) },
        )
        val topicActions = stringResource(Res.string.forum_sidebar_topic_actions)
        topics.forEach { topic ->
            Tab(
                selected = tabs.selected == topic.id,
                onClick = { tabs.onSelect(topic.id) },
                modifier = Modifier.onHold(topicActions) { tabs.onHold(topic) },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ForumTopicIcon(icon = topic.icon, name = topic.name, isGeneral = topic.isGeneral, size = TAB_ICON)
                        Text(topic.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = MAX_NAME_WIDTH))
                        TopicUnreadBadge(topic)
                    }
                },
            )
        }
        if (state.rights.canCreate) {
            val newTopic = stringResource(Res.string.forum_topic_new)
            // Záložka, která nic nevybírá: založené téma se vybere samo (rámeček, `createdTopicId`).
            Tab(
                selected = false,
                onClick = tabs.viewModel::openCreate,
                modifier = Modifier.semantics { role = Role.Button },
                icon = { Icon(painterResource(Res.drawable.add_24dp), contentDescription = newTopic) },
            )
        }
    }
}

/** Ikona tématu v záložce, velikost písma popisku. */
private val TAB_ICON = 18.dp

/** Dlouhý název tématu se zkrátí, ať jedna záložka nezabere celou lištu. */
private val MAX_NAME_WIDTH = 160.dp

/** Výchozí M3 (52 dp) nechává u kraje díru; záložky mají začínat pod textem hlavičky. */
private val EDGE_PADDING = 8.dp

/** Výchozí M3 (90 dp) je na „Vše" a krátké názvy témat zbytečně široká. */
private val MIN_TAB_WIDTH = 48.dp

/** Jak blízko konci lišty se dočte další stránka témat (v pixelech posunu). */
private const val LOAD_MORE_DISTANCE = 600
