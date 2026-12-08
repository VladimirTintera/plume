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
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.alternate_email_24dp
import eu.tintera.plume.resources.ballot_24dp
import eu.tintera.plume.resources.chats_awaiting_reply
import eu.tintera.plume.resources.chats_unread_mention
import eu.tintera.plume.resources.chats_unread_poll_vote
import eu.tintera.plume.resources.chats_unread_reaction
import eu.tintera.plume.resources.favorite_filled_24dp
import eu.tintera.plume.resources.reply_24dp
import eu.tintera.plume.ui.model.UNREAD_BADGE_MAX
import eu.tintera.plume.ui.model.unreadBadgeText
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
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

/** Proč je v chatu nebo tématu něco nepřečteného, i když to počet neřekne. Pořadí = pořadí v řadě. */
enum class UnreadMark(internal val icon: DrawableResource, internal val label: StringResource) {
    PollVote(Res.drawable.ballot_24dp, Res.string.chats_unread_poll_vote),
    Reaction(Res.drawable.favorite_filled_24dp, Res.string.chats_unread_reaction),
    Mention(Res.drawable.alternate_email_24dp, Res.string.chats_unread_mention),
    AwaitingReply(Res.drawable.reply_24dp, Res.string.chats_awaiting_reply),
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
 * Odznaky vpravo v řádku chatu nebo tématu: hlasování v anketě, reakce, zmínka, čeká na odpověď
 * a počet nepřečtených — v tomhle pořadí, počet u kraje. Bez ničeho nekreslí nic (ručně
 * označený chat bez počtu tečku v řadě nemá, na rozdíl od [UnreadBadge] s nulou).
 *
 * Zmínka a reakce mají vlastní odznak, protože se v počtu ztratí: „@" ve skupině se stovkou
 * nepřečtených je to jediné, kvůli čemu ji uživatel otevře. „Čeká na odpověď" stojí hned
 * u počtu: týká se právě těch nepřečtených zpráv. Tvar ikonového odznaku, ne štítek s textem —
 * řádek nemá kam růst a slovní štítek by se pral s časem i náhledem.
 *
 * Ztlumený chat ([countMuted]) má neutrální jen počet: zprávy v něm jsou, ale ztlumení říká, že
 * nevolají. Zmínka a reakce míří na uživatele a TDLib na ně upozorní i ve ztlumeném chatu, takže
 * akcent drží. [quiet] ztlumí všechno — odložený chat se má do té doby neozývat vůbec.
 */
@Composable
fun UnreadBadgeRow(
    count: Int,
    modifier: Modifier = Modifier,
    pollVote: Boolean = false,
    reaction: Boolean = false,
    mention: Boolean = false,
    awaitingReply: Boolean = false,
    countMuted: Boolean = false,
    quiet: Boolean = false,
    accent: ColorScheme? = null,
) {
    if (!pollVote && !reaction && !mention && !awaitingReply && count == 0) return
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (pollVote) UnreadMarkBadge(UnreadMark.PollVote, muted = quiet, accent = accent)
        if (reaction) UnreadMarkBadge(UnreadMark.Reaction, muted = quiet, accent = accent)
        if (mention) UnreadMarkBadge(UnreadMark.Mention, muted = quiet, accent = accent)
        if (awaitingReply) UnreadMarkBadge(UnreadMark.AwaitingReply, muted = quiet, accent = accent)
        if (count > 0) UnreadBadge(count, muted = quiet || countMuted, accent = accent)
    }
}

/** [UnreadBadgeRow] nad počty chatu ze seznamu: ztlumený chat má neutrální jen počet. */
@Composable
fun UnreadBadgeRow(
    chat: ChatSummary,
    modifier: Modifier = Modifier,
    awaitingReply: Boolean = false,
    quiet: Boolean = false,
    accent: ColorScheme? = null,
) = UnreadBadgeRow(
    count = chat.unreadCount,
    modifier = modifier,
    pollVote = chat.unreadPollVoteCount > 0,
    reaction = chat.unreadReactionCount > 0,
    mention = chat.unreadMentionCount > 0,
    awaitingReply = awaitingReply,
    countMuted = chat.isMuted,
    quiet = quiet,
    accent = accent,
)

@Composable
private fun unreadBadgeColors(muted: Boolean, accent: ColorScheme?): Pair<Color, Color> {
    val scheme = MaterialTheme.colorScheme
    return when {
        muted -> scheme.outlineVariant to scheme.onSurfaceVariant
        accent != null -> accent.primary to accent.onPrimary
        else -> scheme.primary to scheme.onPrimary
    }
}
