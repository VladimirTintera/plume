package eu.tintera.plume.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.adaptive.WindowControlsEndSpace
import eu.tintera.plume.core.adaptive.WindowControlsSpace

/**
 * Lišta formuláře, který něco zakládá nebo posílá (nová skupina nebo kanál, nový kontakt,
 * příběh): [title], šipka zpět a hlavní akce [saveLabel]. Během akce ([busy]) je šipka zamčená
 * a místo tlačítka je indikátor čekání.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FormTopBar(
    title: String,
    onBack: () -> Unit,
    saveLabel: String,
    canSave: Boolean,
    busy: Boolean,
    onSave: () -> Unit,
) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            WindowControlsSpace {
                BackButton(onClick = onBack, enabled = !busy)
            }
        },
        actions = {
            SaveActionButton(onClick = onSave, enabled = canSave, busy = busy) { Text(saveLabel) }
            WindowControlsEndSpace()
        },
    )
}

/**
 * Obsah formuláře pod lištou `Scaffold`u ([padding]): posouvá se, uhne klávesnici, pole jsou od
 * sebe 16 dp. Fotka nahoře se zarovnává na střed ([horizontalAlignment]).
 */
@Composable
internal fun FormColumn(
    padding: PaddingValues,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(padding)
            .imePadding()
            .verticalScroll(rememberRestoringScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = horizontalAlignment,
        content = content,
    )
}
