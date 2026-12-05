package eu.tintera.plume.features.profile

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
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
import eu.tintera.plume.core.ui.SheetTitle
import eu.tintera.plume.core.ui.rememberExpandedSheetState
import eu.tintera.plume.core.ui.rememberRestoringScrollState

/**
 * Sheet s výběrem jedné volby v úpravě skupiny nebo kanálu (diskusní skupina, sada samolepek):
 * nadpis, vysvětlení ([ChoiceSheetNote]), do načtení voleb čekání ([loading]), pak [choices]
 * jako skupina voleb, která se nad 480 dp posouvá.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ChoiceSheet(
    title: String,
    explanation: String,
    loading: Boolean,
    onDismiss: () -> Unit,
    choices: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
        SheetTitle(title, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp))
        ChoiceSheetNote(explanation)
        if (loading) {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
            return@ModalBottomSheet
        }
        Column(
            Modifier
                .selectableGroup()
                .heightIn(max = 480.dp)
                .verticalScroll(rememberRestoringScrollState())
                .padding(top = 8.dp, bottom = 16.dp),
            content = choices,
        )
    }
}

/** Věta v [ChoiceSheet]u: vysvětlení pod nadpisem, nebo „není z čeho vybírat" pod volbami. */
@Composable
internal fun ChoiceSheetNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
    )
}
