package eu.tintera.plume.features.conversation

import eu.tintera.plume.ui.model.hasSpoilerCover
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import eu.tintera.plume.core.ui.RollingNumber
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import eu.tintera.plume.resources.chat_calendar_stats_average
import eu.tintera.plume.resources.chat_calendar_stats_busiest
import eu.tintera.plume.resources.chat_calendar_stats_streak
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import eu.tintera.plume.core.telegram.CalendarDayMedia
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.ExpressiveMenu
import eu.tintera.plume.core.ui.MenuAction
import eu.tintera.plume.core.ui.RemoteImage
import eu.tintera.plume.core.ui.contextClickable
import eu.tintera.plume.resources.arrow_forward_24dp
import eu.tintera.plume.resources.chat_calendar_day_actions
import eu.tintera.plume.resources.chat_calendar_day_clear
import eu.tintera.plume.resources.chat_calendar_day_go
import eu.tintera.plume.resources.chat_calendar_day_summarize
import eu.tintera.plume.resources.chat_calendar_key_hold
import eu.tintera.plume.resources.chat_calendar_key_partial
import eu.tintera.plume.resources.chat_calendar_key_unknown
import androidx.compose.foundation.layout.FlowRow
import eu.tintera.plume.resources.delete_sweep_24dp
import eu.tintera.plume.resources.summarize_24dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.calendarMonth
import eu.tintera.plume.core.ui.grouped
import eu.tintera.plume.core.ui.name
import eu.tintera.plume.core.ui.shortName
import eu.tintera.plume.core.ui.strongestAccentOn
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.chat_calendar_at_least
import eu.tintera.plume.resources.chat_calendar_count_thousands
import eu.tintera.plume.resources.chat_calendar_day_unknown
import eu.tintera.plume.resources.chat_calendar_messages
import eu.tintera.plume.resources.date_day_month
import eu.tintera.plume.resources.decimal_number
import eu.tintera.plume.resources.profile_calendar_day
import kotlin.math.ceil
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Co se o dni ví: spočtený celý, jen zčásti („+"), nebo nic, protože jeho zprávy v zařízení nejsou. */
@Immutable
internal sealed interface DayStatus {
    data class Known(val count: Int) : DayStatus
    data class Partial(val count: Int) : DayStatus
    data object Unknown : DayStatus
}

/**
 * Den v měsíci souvislého úseku. Před jeho nejstarším dnem ([partialDay]) rozhodují ostrůvky —
 * i ve stejném měsíci: skok o tři týdny zpátky přinese ostrůvek v měsíci, kde úsek končí, a bez
 * nich by tam zůstaly samé neznámé dny, přestože jsou spočtené.
 */
internal fun coveredDayStatus(date: LocalDate, counts: Map<LocalDate, Int>, partialDay: LocalDate?, islands: List<Island>): DayStatus = when {
    partialDay != null && date < partialDay -> islandDayStatus(date, islands)
    date == partialDay -> DayStatus.Partial((counts[date] ?: 0) + islands.sumOf { it.days[date] ?: 0 })
    else -> DayStatus.Known(counts[date] ?: 0)
}

/** Den starší než souvislý úsek: známý jen uvnitř ostrůvku, jeho krajní dny zčásti. */
internal fun islandDayStatus(date: LocalDate, islands: List<Island>): DayStatus {
    val island = islands.firstOrNull { date in it.oldestDay..it.newestDay } ?: return DayStatus.Unknown
    val count = island.days[date] ?: 0
    return if (date == island.oldestDay || date == island.newestDay) DayStatus.Partial(count) else DayStatus.Known(count)
}

/**
 * Mřížka měsíce od pondělí. Neznámé dny ([DayStatus.Unknown]) se kreslí tlumeně a bez počtu, ne
 * jako „nic" — prázdný den by tvrdil, že se ten den nepsalo; ťuknout na ně jde, skok na datum se
 * ptá serveru.
 */
@Composable
internal fun MonthGrid(
    month: YearMonth,
    today: LocalDate,
    actions: DayActions,
    /** První fotka dne u čipu Média; `null` = bez náhledů. */
    media: Map<LocalDate, CalendarDayMedia>? = null,
    status: (LocalDate) -> DayStatus,
) {
    val cells = remember(month) { calendarMonth(month).cells }
    val statuses = cells.filterNotNull().associateWith(status)
    val max = statuses.values.maxOfOrNull { (it as? DayStatus.Known)?.count ?: (it as? DayStatus.Partial)?.count ?: 0 } ?: 0
    Row(Modifier.fillMaxWidth()) {
        DayOfWeek.entries.forEach { day ->
            Text(
                stringResource(day.shortName()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
    cells.chunked(DAYS_IN_WEEK).forEach { week ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            week.forEach { date ->
                Box(Modifier.weight(1f).aspectRatio(1f)) {
                    if (date != null) {
                        val day = statuses.getValue(date)
                        val count = (day as? DayStatus.Known)?.count ?: (day as? DayStatus.Partial)?.count ?: 0
                        DayCell(
                            date = date,
                            count = count,
                            level = heatLevel(count, max),
                            unknown = day == DayStatus.Unknown && date <= today,
                            partial = day is DayStatus.Partial,
                            isToday = date == today,
                            actions = actions,
                            media = media?.get(date),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Den: číslo a pod ním počet, kruh za nimi tím sytější, čím víc zpráv proti nejrušnějšímu dni
 * měsíce. Měřítko je po měsících — v chatu, kde se jednou psalo tisíc zpráv denně a jindy
 * deset, by jinak klidné měsíce vyšly celé bledé. [unknown] = o dni se neví nic (jeho zprávy
 * v zařízení nejsou), ťuknutí na něj skočí na datum přes server.
 */
@Composable
private fun DayCell(
    date: LocalDate,
    count: Int,
    level: Int,
    unknown: Boolean,
    partial: Boolean,
    isToday: Boolean,
    actions: DayActions,
    /** První fotka dne (čip Média): den je pak kruh s jejím náhledem. */
    media: CalendarDayMedia? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val base = calendarBase()
    val photo = media?.message?.media as? MessageMedia.Photo
    val video = media?.message?.media as? MessageMedia.Video
    // Skryté médium (spoiler) náhled neukáže, jako kalendář v profilu — odkrývá se až v chatu.
    val hidden = photo.hasSpoilerCover || video.hasSpoilerCover
    val thumbnail = (photo?.thumbnailFileId ?: video?.thumbnailFileId).takeUnless { hidden }
    val background = if (level == 0) base else scheme.primary.copy(alpha = HEAT_ALPHA[level]).compositeOver(base)
    // Na syté ploše `primary` je čitelný `onPrimary`, na bledé `onSurface` — vybere se podle
    // skutečného kontrastu, ne podle úrovně (v tmavém motivu je `primary` světlá). Přes fotku
    // bílá na ztmavení, jako v profilu.
    val content = when {
        thumbnail != null -> Color.White
        level == 0 -> scheme.onSurface
        else -> strongestAccentOn(background, scheme.onSurface, scheme.onPrimary)
    }
    // Neznámý den jde ťuknout (skok na datum) a o prázdném se ví, že nic nemá — neznámý je
    // proto čitelnější a nese přerušovaný kroužek, prázdný je jen tlumené číslo. Dřív se lišily
    // jen sytostí čísla (0,3 proti 0,6) a nedaly se rozeznat.
    val numberColor = when {
        count > 0 -> content
        unknown -> scheme.onSurfaceVariant
        else -> scheme.onSurfaceVariant.copy(alpha = EMPTY_DAY_ALPHA)
    }
    // Dopočtený den se prolne, neprobliká: kalendář se plní po úsecích a panel se přepočítává,
    // když konverzace vedle načte další okno. Kontrast se rozhoduje z CÍLOVÝCH barev (výš),
    // prolíná se až výsledek — jinak by popředí uprostřed přechodu přeskočilo.
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
    val shownBackground by animateColorAsState(background, effects, label = "day-background")
    val shownContent by animateColorAsState(content, effects, label = "day-content")
    val shownNumber by animateColorAsState(numberColor, effects, label = "day-number")
    val shownOutline by animateColorAsState(
        if (unknown) scheme.outlineVariant else scheme.outlineVariant.copy(alpha = 0f),
        effects,
        label = "day-outline",
    )
    val countFormat = rememberCellCountFormat(partial)
    // Počet, který se ukazoval naposled — při odchodu (den vymazaný) se nemá přepsat na nulu.
    val lastCount = remember { intArrayOf(count) }
    if (count > 0) lastCount[0] = count
    val dayName = stringResource(Res.string.date_day_month, date.day, stringResource(date.month.name()))
    val description = when {
        count > 0 -> stringResource(
            Res.string.profile_calendar_day,
            dayName,
            pluralStringResource(
                Res.plurals.chat_calendar_messages,
                count,
                count.grouped().let { if (partial) stringResource(Res.string.chat_calendar_at_least, it) else it },
            ),
        )
        unknown -> stringResource(Res.string.chat_calendar_day_unknown, dayName)
        else -> null
    }
    // Podržení u dne se zprávami i u neznámého: shrnutí si den stáhne ze serveru a mazání jde
    // podle data, takže obojí funguje i bez zpráv v zařízení. Jen den, o kterém se ví, že je
    // prázdný, nabídku nemá — není s ním co dělat.
    val menuActions = dayMenu(date, actions).takeIf { count > 0 || unknown }
    var menuOpen by remember { mutableStateOf(false) }
    val actionsLabel = stringResource(Res.string.chat_calendar_day_actions)
    Box {
        Box(
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(shownBackground)
                .drawBehind { if (shownOutline.alpha > 0f) drawUnknownOutline(shownOutline) }
                .then(if (isToday) Modifier.border(2.dp, scheme.primary, CircleShape) else Modifier)
                .then(
                    if (description != null) {
                        Modifier
                            .contextClickable(
                                role = Role.Button,
                                onLongClick = menuActions?.let { { menuOpen = true } },
                                onClick = { actions.onJump(date) },
                            )
                            .clearAndSetSemantics {
                                contentDescription = description
                                role = Role.Button
                                onClick { actions.onJump(date); true }
                                if (menuActions != null) onLongClick(actionsLabel) { menuOpen = true; true }
                            }
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (thumbnail != null) {
                RemoteImage(
                    fileId = thumbnail,
                    placeholder = (photo?.minithumbnail ?: video?.minithumbnail),
                    modifier = Modifier.fillMaxSize(),
                )
                // Bílé číslo na fotce potřebuje podklad — na světlé fotce by zaniklo.
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = DAY_SCRIM_ALPHA)))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    date.day.toString(),
                    style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                    color = shownNumber,
                )
                // Počet pod číslem vyjede, číslo dne se posune nahoru plynule; další dopočtení
                // počet přetočí jako odznak.
                AnimatedVisibility(
                    visible = count > 0,
                    enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                        expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
                    exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                        shrinkVertically(MaterialTheme.motionScheme.fastEffectsSpec()),
                ) {
                    RollingNumber(
                        value = lastCount[0],
                        style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                        color = shownContent,
                        format = countFormat,
                    )
                }
            }
        }
        if (menuActions != null) {
            ExpressiveMenu(expanded = menuOpen, onDismiss = { menuOpen = false }, groups = menuActions)
        }
    }
}

/**
 * Přerušovaný kroužek neznámého dne ([DayStatus.Unknown]) — „tady něco může být, jen to v zařízení
 * není", na rozdíl od prázdného dne bez kroužku. Uvnitř ořezu kruhu, proto o půl tahu menší.
 */
private fun DrawScope.drawUnknownOutline(color: Color) {
    val stroke = UNKNOWN_OUTLINE_WIDTH.toPx()
    val dash = UNKNOWN_OUTLINE_DASH.toPx()
    drawCircle(
        color = color,
        radius = size.minDimension / 2 - stroke / 2,
        style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))),
    )
}

private val UNKNOWN_OUTLINE_WIDTH = 1.5.dp
private val UNKNOWN_OUTLINE_DASH = 3.dp

/**
 * Nabídka z podržení dne: přejít, shrnout den modelem v zařízení a vymazat historii za den.
 * Mazání ve vlastní skupině v chybové barvě, jako všude ([MenuAction.destructive]).
 */
@Composable
private fun dayMenu(date: LocalDate, actions: DayActions): List<List<MenuAction>>? {
    val summarize = actions.onSummarize
    val clear = actions.onClear
    if (summarize == null && clear == null) return null
    return listOf(
        listOfNotNull(
            MenuAction(stringResource(Res.string.chat_calendar_day_go), Res.drawable.arrow_forward_24dp) { actions.onJump(date) },
            summarize?.let { MenuAction(stringResource(Res.string.chat_calendar_day_summarize), Res.drawable.summarize_24dp) { it(date) } },
        ),
        listOfNotNull(
            clear?.let {
                MenuAction(stringResource(Res.string.chat_calendar_day_clear), Res.drawable.delete_sweep_24dp, destructive = true) { it(date) }
            },
        ),
    )
}

/**
 * Co jde se dnem udělat — ťuknutí ([onJump]) a nabídka z podržení. Jedna skupina místo tří
 * lambd v každé funkci mřížky (viz „Parametry funkce" v CLAUDE.md).
 */
@Immutable
internal class DayActions(
    val onJump: (LocalDate) -> Unit,
    val onSummarize: ((LocalDate) -> Unit)?,
    val onClear: ((LocalDate) -> Unit)?,
)

/**
 * Pod čipy klíč místo vět: kroužek neznámého dne, „+" u dne spočteného zčásti (jen u všech
 * zpráv — druhy počítá server celé) a že den jde podržet. Dřív to byly dvě věty na tři řádky,
 * které zůstávaly nad kalendářem napořád; klíč se vejde na řádek, v úzkém panelu na dva.
 */
@Composable
internal fun CalendarLegend(allMessages: Boolean, hasActions: Boolean) {
    if (!allMessages && !hasActions) return
    val style = MaterialTheme.typography.bodySmall
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    FlowRow(
        // Klíč se mění s čipem (u druhů bez prvních dvou) — obsah pod ním se posune plynule.
        Modifier
            .fillMaxWidth()
            .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())
            .padding(start = 24.dp, end = 24.dp, top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (allMessages) {
            val outline = MaterialTheme.colorScheme.outlineVariant
            LegendKey(stringResource(Res.string.chat_calendar_key_unknown), style, color) {
                Box(Modifier.size(LEGEND_SWATCH).drawBehind { drawUnknownOutline(outline) })
            }
            LegendKey(stringResource(Res.string.chat_calendar_key_partial), style, color) {
                Text(
                    stringResource(Res.string.chat_calendar_at_least, ""),
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        if (hasActions) Text(stringResource(Res.string.chat_calendar_key_hold), style = style, color = color)
    }
}

/** Jedna položka klíče: značka a co znamená. */
@Composable
private fun LegendKey(text: String, style: TextStyle, color: Color, swatch: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        swatch()
        Text(text, style = style, color = color)
    }
}

/** Kroužek v klíči — jako den, jen zmenšený. */
private val LEGEND_SWATCH = 16.dp

/**
 * Počet v políčku: do tisíce celý, výš v tisících („1,2k"), aby se vešel do kruhu; u dne
 * spočteného zčásti s „+". Jako funkce pro [RollingNumber], která není `@Composable` — šablony
 * se proto vezmou z prostředků se značkami místo čísel ([NUMBER_MARK]) a čísla se do nich
 * dosadí až při formátování.
 */
@Composable
private fun rememberCellCountFormat(partial: Boolean): (Int) -> String {
    val thousands = stringResource(Res.string.chat_calendar_count_thousands, NUMBER_MARK)
    val decimal = stringResource(Res.string.decimal_number, NUMBER_MARK, DECIMAL_MARK)
    val atLeast = stringResource(Res.string.chat_calendar_at_least, NUMBER_MARK)
    return remember(thousands, decimal, atLeast, partial) {
        { count ->
            val text = if (count < 1000) {
                count.toString()
            } else {
                val whole = count / 1000
                val tenths = count % 1000 / 100
                val number = if (whole < 10 && tenths != 0) {
                    decimal.replace(NUMBER_MARK, whole.toString()).replace(DECIMAL_MARK, tenths.toString())
                } else {
                    whole.toString()
                }
                thousands.replace(NUMBER_MARK, number)
            }
            if (partial) atLeast.replace(NUMBER_MARK, text) else text
        }
    }
}

/** Druhá značka čísla (desetiny v „1,2k"), vedle [NUMBER_MARK]. */
private const val DECIMAL_MARK = "\uE001"

/** Sytost dne: 0 = žádná zpráva, 1–4 podle podílu na nejrušnějším dni měsíce. */
internal fun heatLevel(count: Int, max: Int): Int =
    if (count <= 0 || max <= 0) 0 else ceil(HEAT_LEVELS * count.toDouble() / max).toInt().coerceIn(1, HEAT_LEVELS)

/**
 * Pod nadpisem měsíce: nejrušnější den, průměr za den a nejdelší série dnů se zprávami.
 * Z počtů, které kalendář už má — nic se nedotahuje.
 */
@Composable
internal fun MonthStatsLine(month: YearMonth, counts: Map<LocalDate, Int>, today: LocalDate) {
    val stats = remember(month, counts, today) { monthStats(month, counts, today) } ?: return
    val busiest = stringResource(
        Res.string.chat_calendar_stats_busiest,
        stringResource(Res.string.date_day_month, stats.busiest.day, stringResource(stats.busiest.month.name())),
        stats.busiestCount.grouped(),
    )
    val average = stringResource(
        Res.string.chat_calendar_stats_average,
        if (stats.perDayTenths % 10 == 0) {
            (stats.perDayTenths / 10).toString()
        } else {
            stringResource(Res.string.decimal_number, (stats.perDayTenths / 10).toString(), (stats.perDayTenths % 10).toString())
        },
    )
    // Série jednoho dne nic neříká.
    val streak = stats.longestStreak.takeIf { it >= 2 }?.let { pluralStringResource(Res.plurals.chat_calendar_stats_streak, it, it) }
    Text(
        listOfNotNull(busiest, average, streak).joinToString(" · "),
        style = MaterialTheme.typography.labelMedium.tabularNumbers(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 4.dp),
    )
}

/** Souhrn měsíce ([monthStats]); průměr v desetinách, ať se zaokrouhlí jednou a celočíselně. */
internal data class MonthStats(val busiest: LocalDate, val busiestCount: Int, val perDayTenths: Int, val longestStreak: Int)

/**
 * Nejrušnější den (při shodě ten dřívější), průměr za den a nejdelší série dnů se zprávami.
 * Běžný měsíc se počítá jen po dnešek — průměr za dny, které ještě nebyly, by ho tlačil dolů.
 * `null`, když v měsíci nic není.
 */
internal fun monthStats(month: YearMonth, counts: Map<LocalDate, Int>, today: LocalDate): MonthStats? {
    val days = calendarMonth(month).cells.filterNotNull().filter { it <= today }
    if (days.isEmpty()) return null
    val active = days.filter { (counts[it] ?: 0) > 0 }
    if (active.isEmpty()) return null
    val busiest = active.maxWith(compareBy<LocalDate> { counts.getValue(it) }.thenByDescending { it })
    val total = active.sumOf { counts.getValue(it) }
    var longest = 0
    var run = 0
    for (day in days) {
        run = if ((counts[day] ?: 0) > 0) run + 1 else 0
        longest = maxOf(longest, run)
    }
    return MonthStats(
        busiest = busiest,
        busiestCount = counts.getValue(busiest),
        perDayTenths = (total * 10 + days.size / 2) / days.size,
        longestStreak = longest,
    )
}

/** Den bez zpráv je jen orientační; plnou barvu mají dny, na které jde ťuknout. */
private const val EMPTY_DAY_ALPHA = 0.6f

/**
 * Ztmavení náhledu fotky pod číslem dne a počtem. Silnější než v profilu (0,3): tam je přes
 * fotku jen číslo dne, tady dva řádky a pestré obálky je bez něj přebíjely.
 */
private const val DAY_SCRIM_ALPHA = 0.4f

private const val HEAT_LEVELS = 4
