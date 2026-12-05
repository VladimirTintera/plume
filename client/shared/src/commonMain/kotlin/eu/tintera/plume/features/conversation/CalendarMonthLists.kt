package eu.tintera.plume.features.conversation

import androidx.compose.runtime.MutableState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.key
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.lazy.LazyListState
import eu.tintera.plume.core.telegram.calendarMonthsOf
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.CalendarMonth
import eu.tintera.plume.core.telegram.monthsBetween
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.chat_calendar_failed
import eu.tintera.plume.resources.chat_calendar_kind_empty
import eu.tintera.plume.resources.chat_calendar_load_older
import eu.tintera.plume.resources.chat_calendar_month_empty
import eu.tintera.plume.resources.chat_calendar_older_missing
import eu.tintera.plume.resources.chat_calendar_start
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.yearMonth
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AllMessagesMonths(
    all: AllMessagesCalendar,
    calendar: ConversationCalendar,
    today: LocalDate,
    initialMonth: YearMonth?,
    actions: DayActions,
    listState: LazyListState,
    scrollTarget: MutableState<YearMonth?>,
) {
    val coveredFrom = all.coveredFrom
    if (coveredFrom == null) {
        when {
            all.counting -> CalendarLoading()
            all.failed -> CalendarNote(stringResource(Res.string.chat_calendar_failed))
            else -> CalendarNote(stringResource(Res.string.chat_calendar_month_empty))
        }
        return
    }
    // Osa jde až k měsíci první zprávy chatu, ne jen po souvislý úsek: kdo skočil na staré datum,
    // chce se v kalendáři dostat i tam — s tím, co z té doby v zařízení je, a s ťukatelnými dny.
    val coveredMonth = coveredFrom.yearMonth
    val axisEnd = all.firstMonth?.takeIf { !all.reachedStart && it < coveredMonth } ?: coveredMonth
    val months = remember(today.yearMonth, axisEnd) { monthsBetween(today.yearMonth, axisEnd) }
    // Den, od kterého dál do minulosti souvislý úsek nesahá; po začátek chatu je známé všechno.
    val partialDay = coveredFrom.takeUnless { all.reachedStart }
    // Otevře se na měsíci, který je v konverzaci zrovna vidět — kdo čte starou historii, chce
    // kolem ní, ne od dneška. Osa roste, jak se počítá, takže až měsíc na ose je.
    var scrolled by remember(listState) { mutableStateOf(false) }
    LaunchedEffect(months.size) {
        val index = initialMonth?.let { months.indexOf(it) } ?: -1
        if (!scrolled && index >= 0) {
            scrolled = true
            if (index > 0) listState.scrollToItem(index)
        }
    }
    ScrollToTarget(scrollTarget, listState) { target -> months.indexOf(target) }
    MonthAxis(listState) { motion ->
        itemsIndexed(months, key = { _, month -> month.toString() }) { _, month ->
            Column(monthItem(motion)) {
                Column(MonthModifier.animateContentSize(motion.resize), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (month >= coveredMonth) {
                        CoveredMonth(month, all.days, all.islands, partialDay, today, actions)
                    } else {
                        IslandMonth(month, all.islands, today, actions)
                    }
                }
                // „Načíst starší" patří k místu, kde souvislý úsek končí, ne na konec osy: pod ním
                // můžou být starší měsíce s ostrůvky, ale souvislý úsek se prodlužuje odtud.
                if (month == coveredMonth) OlderFooter(all, onLoadOlder = calendar::loadOlder)
            }
        }
        if (axisEnd < coveredMonth) {
            item(key = "start") {
                Column(MonthModifier, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(Res.string.chat_calendar_start),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Měsíc, kam sahá souvislý úsek od nejnovější zprávy. */
@Composable
private fun CoveredMonth(
    month: YearMonth,
    allDays: Map<LocalDate, Int>,
    islands: List<Island>,
    partialDay: LocalDate?,
    today: LocalDate,
    actions: DayActions,
) {
    val days = remember(allDays, month) { allDays.filterKeys { it.yearMonth == month } }
    val partial = partialDay?.takeIf { it.yearMonth == month }
    // Ostrůvky před koncem úseku v tomtéž měsíci se do součtu počítají taky (viz coveredDayStatus).
    val islandTotal = remember(islands, month) { islands.sumOf { island -> island.days.filterKeys { it.yearMonth == month }.values.sum() } }
    val empty = days.isEmpty() && partial == null
    // U prázdného měsíce by „0 zpráv" jen opakovalo řádek pod ním.
    MonthHeader(month, total = if (empty) null else MonthTotal(days.values.sum() + islandTotal, atLeast = partial != null))
    // Souhrn jen u měsíce spočteného celého: z poloviny dat by „nejrušnější den" lhal. Objeví
    // se, až se měsíc dopočítá — pozvolna, výšku měsíce mezitím natáhne `animateContentSize`.
    AnimatedVisibility(
        visible = !empty && partial == null,
        enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
        exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
    ) {
        MonthStatsLine(month, days, today)
    }
    if (empty) {
        // Prázdný měsíc jen řádkem: v chatu, kde se rok nepsalo, by jinak byly hlavně prázdné mřížky.
        Text(
            stringResource(Res.string.chat_calendar_month_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
    } else {
        MonthGrid(month, today, actions) { date -> coveredDayStatus(date, days, partial, islands) }
    }
}

/** Měsíc starší než souvislý úsek: dny ostrůvků, jsou-li, jinak samé neznámé (a ťukatelné) dny. */
@Composable
private fun IslandMonth(month: YearMonth, islands: List<Island>, today: LocalDate, actions: DayActions) {
    val total = islands.sumOf { island -> island.days.filterKeys { it.yearMonth == month }.values.sum() }
    MonthHeader(month, total = if (total > 0) MonthTotal(total, atLeast = true) else null)
    MonthGrid(month, today, actions) { date -> islandDayStatus(date, islands) }
}

/**
 * Pod měsícem, kde končí souvislý úsek: dál do minulosti ho zařízení nemá — kalendář to řekne
 * a nabídne starší stáhnout. Po začátek chatu už jen „Začátek chatu".
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OlderFooter(all: AllMessagesCalendar, onLoadOlder: () -> Unit) {
    Column(
        MonthModifier.padding(top = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val footer = when {
            all.counting || all.loadingOlder -> FooterState.Loading
            all.reachedStart -> FooterState.Start
            all.failed -> FooterState.Failed
            else -> FooterState.Missing
        }
        // Čekání → text s tlačítkem (a zpět) se prolne, ne vymění v jednom snímku.
        val enter = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        val exit = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
        AnimatedContent(
            targetState = footer,
            transitionSpec = { fadeIn(enter) togetherWith fadeOut(exit) },
            contentAlignment = Alignment.TopCenter,
            label = "calendar-older-footer",
        ) { state ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (state) {
                    FooterState.Loading -> LoadingIndicator()
                    FooterState.Start -> Text(
                        stringResource(Res.string.chat_calendar_start),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FooterState.Failed, FooterState.Missing -> {
                        Text(
                            stringResource(if (state == FooterState.Failed) Res.string.chat_calendar_failed else Res.string.chat_calendar_older_missing),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        FilledTonalButton(onClick = onLoadOlder, shapes = ButtonDefaults.shapes()) {
                            Text(stringResource(Res.string.chat_calendar_load_older))
                        }
                    }
                }
            }
        }
    }
}

private enum class FooterState { Loading, Start, Failed, Missing }

/**
 * Měsíce s aspoň jednou zprávou druhu nebo výsledkem hledání, od nejnovějšího; starší se
 * dotahují při dojetí. Nejstarší načtený měsíc je spočtený jen zčásti, dokud nepřijde další
 * stránka — součet má „+" a souhrn chybí.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ServerMonths(
    server: ServerDays,
    /** Den jako kruh s první fotkou (čip Média), jako kalendář v profilu. */
    thumbnails: Boolean,
    today: LocalDate,
    initialMonth: YearMonth?,
    onLoadMore: () -> Unit,
    actions: DayActions,
    onJumpToMessage: (messageId: Long) -> Unit,
    listState: LazyListState,
    scrollTarget: MutableState<YearMonth?>,
) {
    val months = remember(server.days) { calendarMonthsOf(server.days.keys) }
    val counts = remember(server.days) { server.days.mapValues { it.value.count } }
    val media = remember(server.days, thumbnails) {
        if (thumbnails) server.days.mapNotNull { (date, day) -> day.media?.let { date to it } }.toMap() else null
    }
    val serverActions = remember(actions, server.days) {
        DayActions(
            // Den za načtenými stránkami první zprávu nezná — skočí se na datum, jako u všech zpráv.
            onJump = { date -> server.days[date]?.let { onJumpToMessage(it.firstMessageId) } ?: actions.onJump(date) },
            onSummarize = actions.onSummarize,
            onClear = actions.onClear,
        )
    }
    if (months.isEmpty()) {
        if (server.loading) CalendarLoading() else CalendarNote(stringResource(Res.string.chat_calendar_kind_empty))
        return
    }
    var scrolled by remember(listState) { mutableStateOf(false) }
    LaunchedEffect(months.size) {
        // Jen měsíce, ve kterých něco je: nejbližší starší k viditelnému dni. Dokud k němu
        // stránky nedošly, čeká se — kalendář se otevře tam, kde konverzace stojí.
        val index = initialMonth?.let { target -> months.indexOfFirst { it.month <= target } } ?: -1
        if (!scrolled && (index >= 0 || server.reachedEnd)) {
            scrolled = true
            if (index > 0) listState.scrollToItem(index)
        }
    }
    // Druh má jen měsíce, ve kterých něco je: z přehledu na nejbližší starší.
    ScrollToTarget(scrollTarget, listState) { target -> months.indexOfFirst { it.month <= target } }
    MonthAxis(listState) { motion ->
        itemsIndexed(months, key = { _, month -> month.month.toString() }) { index, month: CalendarMonth ->
            // Dotahuje se, už když se ukáže předposlední měsíc. Klíčem je místo, odkud se
            // pokračuje, ne počet měsíců: stránka rušného kanálu přinese jen pár dnů téhož
            // měsíce a s počtem měsíců jako klíčem se další už nevyžádala.
            if (index >= months.size - 2) LaunchedEffect(server.next) { onLoadMore() }
            val days = counts.filterKeys { it.yearMonth == month.month }
            val complete = server.reachedEnd || index < months.size - 1
            Column(
                monthItem(motion)
                    .then(MonthModifier)
                    .animateContentSize(motion.resize),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MonthHeader(month.month, total = MonthTotal(days.values.sum(), atLeast = !complete))
                AnimatedVisibility(
                    visible = complete,
                    enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                    exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
                ) {
                    MonthStatsLine(month.month, days, today)
                }
                MonthGrid(
                    month = month.month,
                    today = today,
                    actions = serverActions,
                    media = media,
                ) { date -> DayStatus.Known(days[date] ?: 0) }
            }
        }
        if (server.loading) item { CalendarLoading() }
    }
}

/** Posune seznam na měsíc vybraný v ročním přehledu ([index] ho najde) a cíl odebere. */
@Composable
private fun ScrollToTarget(target: MutableState<YearMonth?>, listState: LazyListState, index: (YearMonth) -> Int) {
    val month = target.value
    LaunchedEffect(month) {
        if (month == null) return@LaunchedEffect
        val at = index(month)
        if (at >= 0) listState.scrollToItem(at)
        target.value = null
    }
}

/** Osa kalendáře (od nejnovějšího měsíce po nejstarší) a co se ví o kterém dni. */
internal class CalendarAxis(val newest: YearMonth, val oldest: YearMonth, val status: (LocalDate) -> DayStatus)

/**
 * Všechny zprávy: od běžného měsíce po první zprávu chatu (nebo konec souvislého úseku), den
 * jako v měsících — souvislý úsek, ostrůvky, jinak neznámý. Totéž čtou měsíce i přehled.
 */
internal fun allAxis(all: AllMessagesCalendar, today: LocalDate): CalendarAxis? {
    val coveredFrom = all.coveredFrom ?: return null
    val coveredMonth = coveredFrom.yearMonth
    val axisEnd = all.firstMonth?.takeIf { !all.reachedStart && it < coveredMonth } ?: coveredMonth
    val partialDay = coveredFrom.takeUnless { all.reachedStart }
    return CalendarAxis(today.yearMonth, axisEnd) { date ->
        if (date.yearMonth >= coveredMonth) coveredDayStatus(date, all.days, partialDay, all.islands) else islandDayStatus(date, all.islands)
    }
}

/** Druh nebo hledání: od nejnovějšího načteného dne; za nejstarší stránkou neznámo, dokud nepřijde další. */
internal fun serverAxis(server: ServerDays): CalendarAxis? {
    if (server.days.isEmpty()) return null
    val newest = server.days.keys.max()
    val oldest = server.days.keys.min()
    return CalendarAxis(newest.yearMonth, oldest.yearMonth) { date ->
        if (!server.reachedEnd && date < oldest) DayStatus.Unknown else DayStatus.Known(server.days[date]?.count ?: 0)
    }
}
