package eu.tintera.plume.tv

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.tv_compose_voice
import eu.tintera.plume.resources.tv_compose_voice_prompt
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Dialog s polem pro text: nadpis, [header] (citace), pole s mikrofonem a tlačítko. Pole dostane
 * fokus hned, takže naskočí systémová klávesnice televize (na Google TV i s diktováním
 * z ovladače); OK na klávesnici rovnou odešle. [onSend] dostane oříznutý text; po úspěchu se
 * dialog zavře, po chybě ukáže [failedText] a zůstane.
 */
@Composable
internal fun TextInputDialog(
    title: String,
    header: (@Composable () -> Unit)?,
    initial: String,
    hint: String,
    sendLabel: String,
    failedText: String,
    onSend: suspend (String) -> Result<Unit>,
    onDismiss: () -> Unit,
    /** Smí se odeslat prázdné pole (odebrání popisku). */
    allowEmpty: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    // Kurzor na konec předvyplněného textu: s holým řetězcem stál na začátku a dopsat
    // k upravované zprávě slovo chtělo napřed dojet šipkami na konec (ověřeno na emulátoru).
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val text = value.text
    var sending by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val send = {
        if ((allowEmpty || text.isNotBlank()) && !sending) {
            sending = true
            failed = false
            scope.launch {
                onSend(text.trim()).onSuccess { onDismiss() }.onFailure { failed = true }
                sending = false
            }
        }
    }
    // Pole, Odeslat a mikrofon (fokus mezi nimi řídí šipky).
    val (field, sendButton, mic) = remember { List(3) { FocusRequester() } }
    // Nadiktovaný text se PŘIPOJÍ za napsaný (u úpravy za text zprávy), kurzor na konec; fokus
    // zpátky do pole, ať jde rovnou odeslat klávesnicí nebo dopsat.
    val voice = rememberVoiceInput(stringResource(Res.string.tv_compose_voice_prompt)) { spoken ->
        val joined = if (value.text.isBlank()) spoken else value.text.trimEnd() + " " + spoken
        value = TextFieldValue(joined, TextRange(joined.length))
        failed = false
        runCatching { field.requestFocus() }
    }
    LaunchedEffect(Unit) { runCatching { field.requestFocus() } }
    Dialog(onDismissRequest = onDismiss, properties = WideDialog) {
        DialogPanel {
            Text(title, style = MaterialTheme.typography.titleLarge)
            if (header != null) {
                Spacer(Modifier.height(12.dp))
                header()
            }
            Spacer(Modifier.height(20.dp))
            var focused by remember { mutableStateOf(false) }
            val colors = MaterialTheme.colorScheme
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (voice != null) {
                    MicButton(
                        voice,
                        stringResource(Res.string.tv_compose_voice),
                        Modifier.focusRequester(mic).onPreviewKeyEvent { event ->
                            // Z mikrofonu dolů na Odeslat, ne do prázdna vedle pole.
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown) {
                                runCatching { sendButton.requestFocus() }
                                true
                            } else {
                                false
                            }
                        },
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = {
                        value = it
                        failed = false
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { send() }),
                    textStyle = MaterialTheme.typography.titleMedium.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    // Jednořádkové: víceřádkové pole si šipku dolů bere na pohyb kurzoru a z pole se
                    // ovladačem nedalo odejít na Odeslat (ověřeno na emulátoru). I tak se šipka dolů
                    // posílá výslovně — v jednořádkovém poli ji Compose na všech verzích nepustí.
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(field)
                        .onFocusChanged { focused = it.isFocused }
                        .onPreviewKeyEvent { event ->
                            when {
                                event.type != KeyEventType.KeyDown -> false
                                event.key == Key.DirectionDown -> {
                                    runCatching { sendButton.requestFocus() }
                                    true
                                }
                                // Šipku vlevo pole bere na posun kurzoru; na začátku textu z něj
                                // odejde na mikrofon (jako v hledání).
                                event.key == Key.DirectionLeft && voice != null && value.selection.collapsed && value.selection.start == 0 -> {
                                    runCatching { mic.requestFocus() }
                                    true
                                }
                                else -> false
                            }
                        },
                    decorationBox = { inner ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .background(colors.surfaceVariant, RoundedCornerShape(16.dp))
                                .border(if (focused) 3.dp else 1.dp, if (focused) colors.primary else colors.border, RoundedCornerShape(16.dp))
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            // Na střed: minimální výška (56 dp) je víc než řádek s odsazením a text
                            // u horní hrany seděl o 4,5 dp nad středem pole (změřeno na emulátoru).
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (text.isEmpty()) {
                                Text(hint, style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
                            }
                            inner()
                        }
                    },
                )
            }
            if (failed) {
                Spacer(Modifier.height(8.dp))
                Text(failedText, style = MaterialTheme.typography.bodyMedium, color = colors.error)
            }
            Spacer(Modifier.height(20.dp))
            Button(onClick = send, enabled = (allowEmpty || text.isNotBlank()) && !sending, modifier = Modifier.focusRequester(sendButton)) {
                Text(sendLabel)
            }
        }
    }
}
