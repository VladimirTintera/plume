package eu.tintera.plume.features.channellimit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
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
import eu.tintera.plume.core.ui.GroupEmptyRow
import eu.tintera.plume.core.ui.GroupTitle
import eu.tintera.plume.core.ui.SheetTitle
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.rememberExpandedSheetState
import eu.tintera.plume.core.ui.rememberRestoringScrollState
import eu.tintera.plume.core.ui.resolve

/** Texty [LimitSheet]u; liší se podle limitu (skupiny a kanály, veřejné odkazy). */
internal class LimitSheetTexts(
    val title: String,
    val text: String,
    /** Co by limit zvedlo s Premium; ukáže se jen bez něj. */
    val premium: String,
    val chatsTitle: String,
    val empty: String,
)

/**
 * Sheet narazeného limitu: proč akce nešla, že Premium limit zvedá (koupit ho Plume neumí, ale
 * vědět se to má), a chaty, kterými jde místo uvolnit — [rows] nad načtenými [chats], dokud
 * nejsou, čekání. Pod nimi chyba poslední akce a [footer] (tlačítko akce nad vybranými).
 * Seznam bývá dlouhý, proto sheet rovnou celý a obsah roluje.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> LimitSheet(
    texts: LimitSheetTexts,
    isPremium: Boolean,
    chats: List<T>?,
    error: UiText?,
    onDismiss: () -> Unit,
    rows: @Composable (List<T>) -> Unit,
    footer: @Composable ColumnScope.() -> Unit = {},
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberRestoringScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        ) {
            SheetTitle(texts.title)
            LimitSheetNote(texts.text)
            if (!isPremium) LimitSheetNote(texts.premium)
            GroupTitle(texts.chatsTitle, Modifier.padding(top = 16.dp))
            when {
                chats == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    LoadingIndicator()
                }
                chats.isEmpty() -> GroupEmptyRow(texts.empty)
                else -> rows(chats)
            }
            error?.let {
                Text(text = it.resolve(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            footer()
        }
    }
}

@Composable
private fun LimitSheetNote(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
