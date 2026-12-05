package eu.tintera.plume.features.conversation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.ui.SearchPill
import eu.tintera.plume.core.ui.SheetTitle
import eu.tintera.plume.core.ui.rememberExpandedSheetState
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.conversation_search_clear
import org.jetbrains.compose.resources.stringResource

/**
 * Sheet výběru přílohy se seznamem a hledáním (sponka → Kontakt, Poslední soubory): nadpis,
 * pilulka hledání a seznam pevné výšky, aby se sheet při psaní nenatahoval a nesmršťoval. Do
 * načtení ([loading]) čekání, s [empty] místo seznamu věta; pod seznamem [footer] (Odeslat).
 *
 * Jen celý: napůl rozbalený sheet schoval seznam pod spodní okraj (viz „Výběr samolepek").
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SearchListSheet(
    title: String,
    initialQuery: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    loading: Boolean,
    empty: String?,
    onDismiss: () -> Unit,
    footer: @Composable ColumnScope.() -> Unit = {},
    list: @Composable BoxScope.() -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
        SheetTitle(title, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
        SearchPill(
            initialQuery = initialQuery,
            onQueryChange = onQueryChange,
            placeholder = placeholder,
            clearDescription = stringResource(Res.string.conversation_search_clear),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Box(Modifier.fillMaxWidth().height(SEARCH_LIST_HEIGHT)) {
            when {
                loading -> LoadingIndicator(Modifier.align(Alignment.Center))
                empty != null -> Text(
                    text = empty,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
                )
                else -> list()
            }
        }
        footer()
    }
}

private val SEARCH_LIST_HEIGHT = 420.dp
