package eu.tintera.plume.features.profile

import eu.tintera.plume.core.adaptive.paneScaffoldColor
import eu.tintera.plume.core.adaptive.PaneBody
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.layout.PaddingValues
import eu.tintera.plume.core.ui.BackButton
import eu.tintera.plume.core.adaptive.paneHeaderContainerColor
import eu.tintera.plume.core.adaptive.PaneHeader
import eu.tintera.plume.core.adaptive.PaneBandActions
import eu.tintera.plume.core.adaptive.inPaneBand
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.ui.LocalPanesSideBySide
import org.koin.compose.koinInject
import eu.tintera.plume.core.adaptive.WindowControlsEndSpace
import eu.tintera.plume.core.adaptive.WindowControlsSpace

/**
 * **Hlavička podstránky profilu** (pozvánky, žádosti, poslední akce, omezení, práva člena, úprava):
 * střední flexibilní bar M3 Expressive s podtitulkem = název chatu.
 *
 * Dřív to byl malý `TopAppBar` jen s názvem obrazovky, takže z hlavičky nebylo poznat, čeho se
 * týká — „Žádosti o vstup" vypadají u každé skupiny stejně a do podstránek se chodí i z jiné
 * skupiny, než je ta, jejíž konverzace leží pod nimi. Na jednom panelu se bar při posunu sbalí
 * (jako Nastavení, `exitUntilCollapsed`). Sbalený bar barvu nemění (`scrolledContainerColor =
 * surface`), stejně jako Nastavení.
 *
 * **Vedle konverzace je to malý `TopAppBar` s podtitulkem**, ne střední bar. Hlavičky panelů
 * leží v jednom pásu nad kartami (`PaneHeader`) a střední bar (přes 100 dp) by vedle 64dp
 * hlavičky konverzace začínal kartu níž — pás by se zlomil a podstránka vypadala jako cizí
 * okno. Název a podtitulek se do malého baru vejdou stejně jako jméno a stav v konverzaci.
 * V pásu (`PaneBand`) je bez šipky zpět a na konci nese akce konverzace ([PaneBandActions]).
 *
 * **V pásu nemá ani nadpis, jen své akce** (Uložit). Nadpis bočního panelu dělil řadu, kterou
 * vlevo začíná hlavička konverzace, na dvě hlavičky, a v úzkém sloupci se s akcemi panelu, akcemi
 * konverzace a tlačítky okna Windows stejně vešel jen jako „Upravit b…". Co panel je, říká jeho
 * obsah a přepínač panelu v pásu.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ProfileSubpageTopBar(
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior?,
    actions: @Composable RowScope.() -> Unit = {},
) {
    // Vedle konverzace leží nad kartou profilu (`PaneHeader`), jinak je obyčejná.
    val titleText: @Composable () -> Unit = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    val subtitleText: (@Composable () -> Unit)? = subtitle?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
    // V pásu vedle konverzace je to boční panel: zavírá ho přepínač panelu, šipku nemá.
    val inBand = inPaneBand()
    val back: @Composable () -> Unit = {
        if (!inBand) {
            BackButton(onBack)
        }
    }
    val colors = TopAppBarDefaults.topAppBarColors(
        containerColor = paneHeaderContainerColor(),
        scrolledContainerColor = paneHeaderContainerColor(),
    )
    PaneHeader {
        when {
            // Bez podtitulku (úprava chatu) obyčejný bar: prázdný podtitulek by název posunul nahoru.
            // V pásu nadpis nemá vůbec (viz KDoc): řada patří konverzaci vlevo.
            LocalPanesSideBySide.current && (subtitleText == null || inBand) -> TopAppBar(
                title = { if (!inBand) titleText() },
                navigationIcon = { WindowControlsSpace { back() } },
                actions = {
                    actions()
                    PaneBandActions()
                    WindowControlsEndSpace()
                },
                colors = colors,
                scrollBehavior = scrollBehavior,
            )
            LocalPanesSideBySide.current -> TopAppBar(
                title = titleText,
                subtitle = subtitleText ?: {},
                navigationIcon = { WindowControlsSpace { back() } },
                actions = {
                    actions()
                    PaneBandActions()
                    WindowControlsEndSpace()
                },
                colors = colors,
                scrollBehavior = scrollBehavior,
            )
            else -> MediumFlexibleTopAppBar(
                title = titleText,
                subtitle = subtitleText,
                navigationIcon = { WindowControlsSpace { back() } },
                actions = {
                    actions()
                    PaneBandActions()
                    WindowControlsEndSpace()
                },
                colors = colors,
                scrollBehavior = scrollBehavior,
            )
        }
    }
}

/**
 * **Kostra podstránky profilu**: [ProfileSubpageTopBar] se sbalováním na jednom panelu, plocha
 * panelu (`paneScaffoldColor`), snackbar a tělo pod hlavičkou v pásu (`PaneBody`). Obrazovka dává
 * jen obsah, který dostane odsazení pod hlavičkou. Dřív si ji jedenáct podstránek (úprava chatu,
 * pozvánky, žádosti, poslední akce, omezení, práva člena, statistiky, statistika chatu, místa,
 * export) skládalo samo, řádek po řádku stejně.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileSubpageScaffold(
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val subpageScroll = profileSubpageScrollBehavior()
    Scaffold(
        containerColor = paneScaffoldColor(),
        modifier = modifier.profileSubpageScroll(subpageScroll),
        snackbarHost = { snackbarHostState?.let { SnackbarHost(it) } },
        topBar = {
            ProfileSubpageTopBar(
                title = title,
                subtitle = subtitle,
                onBack = onBack,
                scrollBehavior = subpageScroll,
                actions = actions,
            )
        },
    ) { scaffoldPadding ->
        PaneBody(scaffoldPadding, content = content)
    }
}

/** Sbalování hlavičky podstránky: na jednom panelu ano, v dvoupanelu ne (`null`). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun profileSubpageScrollBehavior(): TopAppBarScrollBehavior? =
    if (LocalPanesSideBySide.current) null else TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

/** Obal Scaffoldu, přes který se posun obsahu dostane k hlavičce. */
@OptIn(ExperimentalMaterial3Api::class)
internal fun Modifier.profileSubpageScroll(behavior: TopAppBarScrollBehavior?): Modifier =
    if (behavior == null) this else nestedScroll(behavior.nestedScrollConnection)

/**
 * Název chatu pro podtitulek hlavičky, z místního přehledu (`summaries`). **Dokud nedorazí, je
 * prázdný řetězec, ne `null`**: flexibilní bar s podtitulkem je vyšší než bez něj, takže by
 * po načtení názvu poskočil.
 */
@Composable
internal fun rememberChatTitle(chatId: Long): String {
    val chats = koinInject<ChatRepository>()
    val title by produceState(initialValue = "", chatId) {
        value = chats.summaries(listOf(chatId)).firstOrNull()?.title.orEmpty()
    }
    return title
}
