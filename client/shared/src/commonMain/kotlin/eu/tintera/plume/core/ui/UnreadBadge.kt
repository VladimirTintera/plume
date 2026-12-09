package eu.tintera.plume.core.ui

import eu.tintera.plume.core.telegram.ChatSummary
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.tintera.plume.ui.model.UNREAD_BADGE_MAX
import eu.tintera.plume.ui.model.UnreadMark
import eu.tintera.plume.ui.model.UnreadSignals
import eu.tintera.plume.ui.model.unreadSignals
import eu.tintera.plume.ui.model.unreadBadgeText
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * **Odznak nepřečtených** — počet, který se při změně přetočí ([RollingNumber], tabulkové
 * číslice, nad [UNREAD_BADGE_MAX] „999+"), a s [count] 0 tečka (ručně označené jako
 * nepřečtené, zmínka v úzkém pruhu, kam se ikonové odznaky nevejdou). Jediný odznak počtu na
 * telefonu, desktopu a iOS: seznam chatů, témata fóra i jejich postranní pruh, přímé zprávy
 * kanálu, přepínač chatů, sbalený seznam. Dřív v každém z nich vlastní kopie a rozešly se
 * (jen jedna se přetáčela, jen jedna měla strop, ztlumený stav ve třech barvách).
 *
 * `Badge` je ve výchozím stavu chybově červený. Nepřečtená zpráva ale není chyba — v odlehčeném
 * seznamu byla ta červená jediná sytá barva na obrazovce a přebíjela všechno ostatní. Proto
 * `primary`, s [accent] barva konverzace (odznak je pak jediné místo v řádku, které ji nese).
 *
 * **Ztlumený ([muted]) je `outlineVariant` s `onSurfaceVariant`.** Zprávy tam jsou, ale nevolají,
 * takže odznak musí ustoupit, a přitom zůstat vidět na řádku (`surfaceBright`) i v nabídce
 * (`surfaceContainerHighest`). `surfaceContainerHighest` jako plocha odznaku (sbalený seznam,
 * zamčené chaty) v tmavém motivu s řádkem i nabídkou splývala, `outline` se `surface` (témata
 * fóra) byl tmavší a tedy hlasitější než nejeden neztlumený prvek. `outlineVariant` je
 * v obou motivech o stupeň vedle plochy a `onSurfaceVariant` na ní drží kontrast textu.
 *
 * Počet stojí i mimo řádek chatu (archiv, koncepty a záložky v nabídce účtu); tam je odznak
 * jediné, co číslo nese, a čtečce obrazovky patří věta ([contentDescription], „3 nepřečtené
 * chaty"), ne holé „3". Bez ní čtečka přečte číslo, jako v řádku, kde větu dává řádek sám.
 */
@Composable
fun UnreadBadge(
    count: Int,
    modifier: Modifier = Modifier,
    muted: Boolean = false,
    accent: ColorScheme? = null,
    contentDescription: String? = null,
) {
    val (container, content) = unreadBadgeColors(muted, accent)
    if (count > 0) {
        Badge(containerColor = container, contentColor = content, modifier = modifier) {
            RollingNumber(
                count,
                style = LocalTextStyle.current.tabularNumbers(),
                format = { unreadBadgeText(it, UNREAD_BADGE_MAX) },
                modifier = if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                },
            )
        }
    } else {
        Badge(containerColor = container, contentColor = content, modifier = modifier)
    }
}

/**
 * Kulatý odznak s ikonou ([UnreadMark]), velký jako [UnreadBadge] s jednou číslicí. Číslo nenese
 * (kolik jich je, řekne tlačítko v konverzaci) — jde o to, ŽE nějaké jsou. Čtečce popis.
 */
@Composable
fun UnreadMarkBadge(
    mark: UnreadMark,
    modifier: Modifier = Modifier,
    muted: Boolean = false,
    accent: ColorScheme? = null,
) {
    val (container, content) = unreadBadgeColors(muted, accent)
    val description = stringResource(mark.label)
    Badge(
        containerColor = container,
        contentColor = content,
        modifier = modifier.semantics { contentDescription = description },
    ) {
        Icon(painterResource(mark.icon), contentDescription = null, modifier = Modifier.size(12.dp))
    }
}

/**
 * Odznaky vpravo v řádku chatu nebo tématu: značky a počet nepřečtených ([UnreadSignals] —
 * co ukázat, v jakém pořadí a co ztlumit, rozhoduje `unreadSignals` z ui-model, společné
 * s televizí). Bez ničeho nekreslí nic: ručně označený chat bez počtu tečku v řadě nemá (nese
 * ho tučný název), na rozdíl od [UnreadBadge] s nulou.
 *
 * Tvar ikonového odznaku, ne štítek s textem — řádek nemá kam růst a slovní štítek by se pral
 * s časem i náhledem.
 */
@Composable
fun UnreadBadgeRow(signals: UnreadSignals, modifier: Modifier = Modifier, accent: ColorScheme? = null) {
    if (signals.isEmpty) return
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        signals.marks.forEach { UnreadMarkBadge(it, muted = signals.marksMuted, accent = accent) }
        if (signals.count > 0) UnreadBadge(signals.count, muted = signals.countMuted, accent = accent)
    }
}

/** [UnreadBadgeRow] z počtů (téma fóra). */
@Composable
fun UnreadBadgeRow(
    count: Int,
    modifier: Modifier = Modifier,
    reaction: Boolean = false,
    mention: Boolean = false,
    countMuted: Boolean = false,
) = UnreadBadgeRow(unreadSignals(count, reaction = reaction, mention = mention, countMuted = countMuted), modifier)

/** [UnreadBadgeRow] nad počty chatu ze seznamu (`ChatSummary.unreadSignals`). */
@Composable
fun UnreadBadgeRow(
    chat: ChatSummary,
    modifier: Modifier = Modifier,
    awaitingReply: Boolean = false,
    quiet: Boolean = false,
    accent: ColorScheme? = null,
) = UnreadBadgeRow(chat.unreadSignals(awaitingReply = awaitingReply, quiet = quiet), modifier, accent)

@Composable
private fun unreadBadgeColors(muted: Boolean, accent: ColorScheme?): Pair<Color, Color> {
    val scheme = MaterialTheme.colorScheme
    return when {
        muted -> scheme.outlineVariant to scheme.onSurfaceVariant
        accent != null -> accent.primary to accent.onPrimary
        else -> scheme.primary to scheme.onPrimary
    }
}
