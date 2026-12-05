package eu.tintera.plume.features.media

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.ui.rememberRestoringScrollState
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.common_close
import eu.tintera.plume.resources.content_copy_24dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Panel pod fotkou v prohlížeči, na místě pruhu reakcí: text z fotky ([PhotoTextPanel]) i popis
 * fotky od modelu ([PhotoDescriptionPanel]). Panel, ne modální sheet — sheet by fotku překryl
 * závojem a zvýraznění na ní by nebylo vidět. Nahoře [title] a Zavřít ([onClose]), pod tím
 * [content] (text a tlačítka) s odsazením, které končí u zavíracího tlačítka.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PhotoPanel(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .widthIn(max = PANEL_MAX_WIDTH)
            .fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(Res.drawable.close_24dp), contentDescription = stringResource(Res.string.common_close))
                }
            }
            content()
        }
    }
}

/**
 * Text panelu: jde v něm vybrat úsek (systémová nabídka nad výběrem nabídne Kopírovat), nad
 * [TEXT_MAX_HEIGHT] se posouvá — fotka nad panelem musí zůstat vidět. [modifier] se přidá na
 * konec (třeba `liveRegion` dopsaného popisu).
 */
@Composable
internal fun PhotoPanelText(text: String, modifier: Modifier = Modifier) {
    SelectionContainer {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .padding(end = 12.dp)
                .heightIn(max = TEXT_MAX_HEIGHT)
                .verticalScroll(rememberRestoringScrollState())
                .then(modifier),
        )
    }
}

/** Tónové tlačítko Kopírovat s ikonou v řadě pod textem panelu. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PhotoPanelCopyButton(label: String, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, shapes = ButtonDefaults.shapes()) {
        Icon(painterResource(Res.drawable.content_copy_24dp), contentDescription = null)
        Spacer(Modifier.padding(start = 8.dp))
        Text(label)
    }
}

/** Nad tuhle výšku se text v panelu posouvá; fotka nad ním musí zůstat vidět. */
private val TEXT_MAX_HEIGHT = 180.dp
private val PANEL_MAX_WIDTH = 560.dp
