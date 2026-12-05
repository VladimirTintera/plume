package eu.tintera.plume.features.conversation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import eu.tintera.plume.core.ui.standaloneName
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.key
import eu.tintera.plume.core.ui.RollingNumber
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.calendarMonth
import eu.tintera.plume.core.ui.grouped
import eu.tintera.plume.core.ui.monthTitle
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.chat_calendar_at_least
import eu.tintera.plume.resources.chat_calendar_messages
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.yearMonth
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Roční přehled: roky od nejnovějšího, v každém dvanáct malých měsíců s tečkou za den, sytou
 * podle počtu proti nejrušnějšímu dni ROKU — tady jde o srovnání měsíců mezi sebou. Ťuknutí na
 * měsíc přepne zpět na měsíce a posune na něj. Měsíce mimo osu (budoucí, před začátkem chatu)
 * jsou jen tlumené.
 */
@Composable
internal fun YearOverview(
    newest: YearMonth,
    oldest: YearMonth,
    today: LocalDate,
    status: (LocalDate) -> DayStatus,
    listState: LazyListState,
    onPickMonth: (YearMonth) -> Unit,
    /** U dnů ze serveru: dotáhnout starší, když se dojede k nejstaršímu roku. */
    onReachEnd: (() -> Unit)? = null,
) {
    val years = (newest.year downTo oldest.year).toList()
    LazyColumn(
        Modifier.fillMaxWidth(),
        state = listState,
        verticalArrangement = Arrangement.spacedBy(24.dp),
        contentPadding = monthListPadding(bottom = 16.dp),
    ) {
        itemsIndexed(years, key = { _, year -> year }) { index, year ->
            if (onReachEnd != null && index == years.size - 1) LaunchedEffect(oldest) { onReachEnd() }
            val max = remember(year, status) {
                (1..12).maxOf { m -> calendarMonth(YearMonth(year, m)).cells.filterNotNull().maxOfOrNull { status(it).count() } ?: 0 }
            }
            Column(MonthModifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(year.toString(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
                (1..12).chunked(MONTHS_PER_ROW).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { m ->
                            val month = YearMonth(year, m)
                            MiniMonth(
                                month = month,
                                enabled = month in oldest..newest && month <= today.yearMonth,
                                max = max,
                                today = today,
                                status = status,
                                onClick = { onPickMonth(month) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun DayStatus.count(): Int = (this as? DayStatus.Known)?.count ?: (this as? DayStatus.Partial)?.count ?: 0

/** Malý měsíc v ročním přehledu: název a tečka za každý den, bez čísel. */
@Composable
private fun MiniMonth(
    month: YearMonth,
    enabled: Boolean,
    max: Int,
    today: LocalDate,
    status: (LocalDate) -> DayStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val base = calendarBase()
    val cells = remember(month) { calendarMonth(month).cells }
    val title = stringResource(month.month.standaloneName())
    val dotFade = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .then(if (enabled) Modifier.clickable(role = Role.Button, onClickLabel = monthTitle(month), onClick = onClick) else Modifier)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = OFF_AXIS_ALPHA),
            modifier = Modifier.padding(start = 2.dp),
        )
        cells.chunked(DAYS_IN_WEEK).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(1.dp)) {
                        if (date != null) {
                            val day = status(date)
                            val level = heatLevel(day.count(), max)
                            val color = when {
                                !enabled || date > today || day == DayStatus.Unknown -> scheme.onSurfaceVariant.copy(alpha = MINI_UNKNOWN_ALPHA)
                                level == 0 -> scheme.surfaceContainerHighest
                                else -> scheme.primary.copy(alpha = HEAT_ALPHA[level]).compositeOver(base)
                            }
                            // Přehled se plní spolu s počítáním — tečky se prolnou jako dny v měsíci.
                            val shown by animateColorAsState(color, dotFade, label = "mini-day")
                            Box(Modifier.fillMaxSize().clip(CircleShape).background(shown))
                        }
                    }
                }
            }
        }
    }
}

/** Tři měsíce vedle sebe — na telefonu se tečky dne ještě rozeznají. */
private const val MONTHS_PER_ROW = 3

/** Den, o kterém se v přehledu neví nic (nebo mimo osu): jen náznak tečky. */
private const val MINI_UNKNOWN_ALPHA = 0.08f

/** Nadpis měsíce a jeho součet; `null` = bez součtu (prázdný měsíc). */
@Composable
internal fun MonthHeader(month: YearMonth, total: MonthTotal?) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
        Text(monthTitle(month), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        AnimatedVisibility(
            visible = total != null,
            enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        ) {
            // Při odchodu se drží poslední součet, ne nic.
            val last = remember { arrayOfNulls<MonthTotal>(1) }
            if (total != null) last[0] = total
            last[0]?.let { MonthTotalLabel(it) }
        }
    }
}

/** Součet měsíce; [atLeast] = měsíc, do kterého spočtené zprávy sahají jen zčásti („120+ zpráv"). */
@Immutable
internal data class MonthTotal(val count: Int, val atLeast: Boolean)

/**
 * „120+ zpráv" s přetáčeným číslem, jako „N nových zpráv" na tlačítku dolů: součet roste, jak
 * se kalendář dopočítává, a skoková výměna by problikla. Skloňování nese `plurals`, číslo se do
 * věty dosadí jako značka ([NUMBER_MARK]) a věta se kolem ní rozdělí.
 */
@Composable
private fun MonthTotalLabel(total: MonthTotal) {
    val style = MaterialTheme.typography.labelLarge.tabularNumbers()
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val template = pluralStringResource(Res.plurals.chat_calendar_messages, total.count, NUMBER_MARK)
    val before = template.substringBefore(NUMBER_MARK)
    val after = template.substringAfter(NUMBER_MARK, missingDelimiterValue = "")
    val atLeast = stringResource(Res.string.chat_calendar_at_least, NUMBER_MARK)
    val number = total.count.grouped()
    val label = pluralStringResource(
        Res.plurals.chat_calendar_messages,
        total.count,
        if (total.atLeast) atLeast.replace(NUMBER_MARK, number) else number,
    )
    Row(Modifier.clearAndSetSemantics { contentDescription = label }) {
        if (before.isNotEmpty()) Text(before, style = style, color = color)
        RollingNumber(
            value = total.count,
            style = style,
            color = color,
            format = { if (total.atLeast) atLeast.replace(NUMBER_MARK, it.grouped()) else it.grouped() },
        )
        if (after.isNotEmpty()) Text(after, style = style, color = color)
    }
}

/** Měsíc mimo osu v ročním přehledu (budoucí, před začátkem chatu): jen tlumený název. */
private const val OFF_AXIS_ALPHA = 0.3f
