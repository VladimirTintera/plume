package eu.tintera.plume.features.calls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import eu.tintera.plume.resources.call_output_bluetooth
import eu.tintera.plume.resources.call_output_headset
import eu.tintera.plume.resources.call_output_phone
import eu.tintera.plume.resources.call_audio_output
import eu.tintera.plume.resources.bluetooth_24dp
import eu.tintera.plume.resources.headphones_24dp
import eu.tintera.plume.resources.smartphone_24dp
import eu.tintera.plume.resources.check_24dp
import eu.tintera.plume.core.ui.MenuAction
import eu.tintera.plume.core.ui.ExpressiveMenu
import eu.tintera.plume.core.calls.CallAudioOutput
import androidx.compose.foundation.layout.Box
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.call_24dp
import eu.tintera.plume.resources.call_speaker
import eu.tintera.plume.resources.volume_up_24dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Kam jde zvuk. Jen sluchátko a reproduktor = přepínač „Reproduktor" (nejčastější případ,
 * jedno ťuknutí). S připojenou soupravou nebo sluchátky výběr z nabídky — přepínač by
 * nevěděl, kam se má vrátit; popisek pak říká, kam zvuk jde teď.
 *
 * Společné pro hovor ve dvou a videochat; kreslí se jen s víc než jedním výstupem.
 */
@Composable
internal fun AudioOutputButton(
    outputs: List<CallAudioOutput>,
    current: CallAudioOutput,
    onSelect: (CallAudioOutput) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Přepínač stačí jen na dvojici sluchátko telefonu ↔ reproduktor (Android bez soupravy);
    // desktop má výstupů víc a pojmenovaných (reproduktory počítače, monitoru, sluchátka).
    val toggle = outputs.all { it.name == null && (it.kind == CallAudioOutput.Kind.Earpiece || it.kind == CallAudioOutput.Kind.Speaker) }
    if (toggle) {
        LabeledButton(stringResource(Res.string.call_speaker), modifier) {
            FilledIconToggleButton(
                checked = current.kind == CallAudioOutput.Kind.Speaker,
                onCheckedChange = { on -> onSelect(if (on) CallAudioOutput.Speaker else CallAudioOutput.Earpiece) },
                shapes = IconButtonDefaults.toggleableShapes(),
                modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
            ) {
                Icon(painterResource(Res.drawable.volume_up_24dp), contentDescription = stringResource(Res.string.call_speaker), modifier = Modifier.size(IconButtonDefaults.mediumIconSize))
            }
        }
        return
    }
    var open by remember { mutableStateOf(false) }
    val currentLabel = outputLabel(current)
    LabeledButton(currentLabel, modifier) {
        Box {
            FilledTonalIconButton(
                onClick = { open = true },
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
            ) {
                Icon(
                    painterResource(outputIcon(current)),
                    contentDescription = stringResource(Res.string.call_audio_output, currentLabel),
                    modifier = Modifier.size(IconButtonDefaults.mediumIconSize),
                )
            }
            ExpressiveMenu(
                expanded = open,
                onDismiss = { open = false },
                groups = listOf(
                    outputs.map { output ->
                        MenuAction(
                            label = outputLabel(output),
                            icon = outputIcon(output),
                            trailing = if (output == current) {
                                { Icon(painterResource(Res.drawable.check_24dp), contentDescription = null) }
                            } else {
                                null
                            },
                            onClick = {
                                open = false
                                onSelect(output)
                            },
                        )
                    },
                ),
            )
        }
    }
}

@Composable
private fun outputLabel(output: CallAudioOutput): String = output.name ?: when (output.kind) {
    CallAudioOutput.Kind.Earpiece -> stringResource(Res.string.call_output_phone)
    CallAudioOutput.Kind.Speaker -> stringResource(Res.string.call_speaker)
    CallAudioOutput.Kind.Headset -> stringResource(Res.string.call_output_headset)
    CallAudioOutput.Kind.Bluetooth -> stringResource(Res.string.call_output_bluetooth)
}

private fun outputIcon(output: CallAudioOutput): DrawableResource = when (output.kind) {
    CallAudioOutput.Kind.Earpiece -> Res.drawable.smartphone_24dp
    CallAudioOutput.Kind.Speaker -> Res.drawable.volume_up_24dp
    CallAudioOutput.Kind.Headset -> Res.drawable.headphones_24dp
    CallAudioOutput.Kind.Bluetooth -> Res.drawable.bluetooth_24dp
}

@Composable
internal fun LabeledButton(label: String, modifier: Modifier = Modifier, button: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier) {
        button()
        Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Zavěšení je sluchátko otočené dolů na chybové ploše, jako v systémovém telefonu. */
@Composable
internal fun HangUpButton(
    description: String,
    large: Boolean = true,
    /**
     * Široké jen u probíhajícího hovoru, kde stojí mezi stejně velkými přepínači. Při zvonění
     * je vedle přijetí — širší odmítnutí by bylo výraznější než přijetí, a to je opačně.
     */
    wide: Boolean = false,
    onClick: () -> Unit,
) {
    FilledIconButton(
        onClick = onClick,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
        ),
        shapes = IconButtonDefaults.shapes(),
        // Široké (M3 Expressive `Wide`): zavěšení je jediná akce, která hovor ukončí, a mezi
        // stejně velkými přepínači by se ztrácelo — nese ho tvar i barva, ne jen barva.
        modifier = Modifier.size(
            when {
                large && wide -> IconButtonDefaults.largeContainerSize(IconButtonDefaults.IconButtonWidthOption.Wide)
                large -> IconButtonDefaults.largeContainerSize()
                wide -> IconButtonDefaults.mediumContainerSize(IconButtonDefaults.IconButtonWidthOption.Wide)
                else -> IconButtonDefaults.mediumContainerSize()
            },
        ),
    ) {
        Icon(
            painterResource(Res.drawable.call_24dp),
            contentDescription = description,
            modifier = Modifier.size(if (large) IconButtonDefaults.largeIconSize else IconButtonDefaults.mediumIconSize).rotate(135f),
        )
    }
}
