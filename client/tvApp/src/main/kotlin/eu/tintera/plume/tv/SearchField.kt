package eu.tintera.plume.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.search_24dp
import org.jetbrains.compose.resources.painterResource

/**
 * Pole hledání s mikrofonem ([voice], systémové diktování z [rememberVoiceInput]; bez něj jen
 * pole) — hledání chatů i výběr cíle přeposlání. tv-material textové pole nemá, takže je to
 * `BasicTextField` v pilulce s lupou; fokus nese plná plocha a rámeček v barvě `primary`, na
 * televizi je fokus jediný kurzor, který uživatel vidí. [containerColor] je plocha pole: na
 * obrazovce `surfaceVariant`, v dialogu (panel má sám tónovanou plochu) `surface`.
 *
 * Jednořádkové pole šipku dolů nepustí (viz odpověď v konverzaci): pošle se výslovně. Šipku
 * vlevo pole bere na posun kurzoru; na začátku textu z něj odejde na mikrofon. Hodnota se drží
 * s kurzorem, aby šlo poznat, kde kurzor stojí; [query] zvenčí (diktování) kurzor dá na konec.
 */
@Composable
fun SearchField(
    query: String,
    onQuery: (String) -> Unit,
    hint: String,
    voice: VoiceInput?,
    voiceLabel: String,
    containerColor: Color,
    modifier: Modifier = Modifier,
    micModifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    var value by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }
    LaunchedEffect(query) {
        if (value.text != query) value = TextFieldValue(query, TextRange(query.length))
    }
    var focused by remember { mutableStateOf(false) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (voice != null) MicButton(voice, voiceLabel, micModifier)
        BasicTextField(
            value = value,
            onValueChange = {
                value = it
                onQuery(it.text)
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.moveFocus(FocusDirection.Down) }),
            textStyle = MaterialTheme.typography.titleMedium.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focused = it.isFocused }
                .onPreviewKeyEvent { event ->
                    when {
                        event.type != KeyEventType.KeyDown -> false
                        event.key == Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
                        event.key == Key.DirectionLeft && value.selection.collapsed && value.selection.start == 0 ->
                            focusManager.moveFocus(FocusDirection.Left)
                        else -> false
                    }
                },
            decorationBox = { inner ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(containerColor.copy(alpha = if (focused) 1f else 0.6f), FieldShape)
                        .border(2.dp, if (focused) colors.primary else Color.Transparent, FieldShape)
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(Res.drawable.search_24dp), contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f)) {
                        if (value.text.isEmpty()) {
                            Text(hint, style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
                        }
                        inner()
                    }
                }
            },
        )
    }
}

private val FieldShape = RoundedCornerShape(24.dp)
