package eu.tintera.plume.core.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DateRangePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.common_cancel
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * **Výběr rozsahu dnů v minulosti** (vymazání historie za vybrané dny, export chatu za období):
 * kalendář M3 v dialogu, budoucí dny vybrat nejde, jediný den = začátek i konec stejný.
 * [onPick] dostane první a poslední den včetně jako MÍSTNÍ data.
 *
 * - **Kalendář počítá v UTC** (vrací půlnoc dne v UTC), takže se den čte přes UTC — ne přes
 *   místní pásmo, kde by se v Česku posunul o den zpátky. Na okamžiky ho převádí volající.
 * - **Hlavička je menší než výchozí**: výchozí „Datum zahájení – Datum ukončení" je
 *   `headlineLarge` stavěná na celou obrazovku a v dialogu se zalomila po písmenech. Přepínač
 *   na zadání textem chybí ze stejného důvodu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayRangeDialog(
    title: String,
    confirmLabel: String,
    onPick: (first: LocalDate, last: LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val today = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date }
    val state = rememberDateRangePickerState(
        selectableDates = remember(today) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    utcTimeMillis <= today.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()

                override fun isSelectableYear(year: Int): Boolean = year <= today.year
            }
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val start = state.selectedStartDateMillis ?: return@TextButton
                    onPick(utcDay(start), utcDay(state.selectedEndDateMillis ?: start))
                },
                enabled = state.selectedStartDateMillis != null,
                shapes = ButtonDefaults.shapes(),
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.common_cancel)) }
        },
    ) {
        DateRangePicker(
            state = state,
            headline = {
                ProvideTextStyle(MaterialTheme.typography.titleLarge) {
                    DateRangePickerDefaults.DateRangePickerHeadline(
                        selectedStartDateMillis = state.selectedStartDateMillis,
                        selectedEndDateMillis = state.selectedEndDateMillis,
                        displayMode = state.displayMode,
                        dateFormatter = remember { DatePickerDefaults.dateFormatter() },
                        modifier = Modifier.padding(start = 24.dp, end = 12.dp, bottom = 12.dp),
                    )
                }
            },
            showModeToggle = false,
            title = { Text(title, modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp)) },
            // Rozsahový kalendář roluje měsíce sám; bez omezení výšky by vytlačil tlačítka z dialogu.
            modifier = Modifier.weight(1f),
        )
    }
}

private fun utcDay(millis: Long): LocalDate = Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.UTC).date
