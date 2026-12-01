package eu.tintera.plume.features.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.settings.DEFAULT_UI_SCALE
import eu.tintera.plume.core.settings.UI_SCALES
import eu.tintera.plume.core.settings.UI_SCALE_STEP
import eu.tintera.plume.core.ui.highlightAnchor
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.settings_ui_scale
import eu.tintera.plume.resources.settings_ui_scale_default
import eu.tintera.plume.resources.settings_ui_scale_summary
import eu.tintera.plume.resources.settings_ui_scale_value
import org.jetbrains.compose.resources.stringResource

/**
 * Měřítko rozhraní okna (desktop): posuvník v procentech a věta, co dělá.
 *
 * **Uloží se až po puštění a teprve pak se okno přeměří.** Náhled za tahu by nešel: měřítko
 * změní i posuvník pod myší, takže by uskočil a táhlo by se dál z jiného místa. Proto tu není
 * ani podobizna jako u písma a samolepek — náhledem je celé okno po puštění.
 */
@Composable
internal fun UiScaleSetting(stored: Int, onChange: (Int) -> Unit) {
    // Klíč `stored`: změna odjinud (obnovené nastavení) přepíše rozpracovaný tah.
    var percent by remember(stored) { mutableIntStateOf(stored) }

    Column(Modifier.highlightAnchor(stringResource(Res.string.settings_ui_scale)).padding(bottom = 12.dp)) {
        SizeSlider(
            title = Res.string.settings_ui_scale,
            size = percent,
            default = DEFAULT_UI_SCALE,
            range = UI_SCALES,
            step = UI_SCALE_STEP,
            valueText = Res.string.settings_ui_scale_value,
            defaultText = Res.string.settings_ui_scale_default,
            onSizeChange = { percent = it },
            onChangeFinished = { onChange(percent) },
        )
        Text(
            stringResource(Res.string.settings_ui_scale_summary),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}
