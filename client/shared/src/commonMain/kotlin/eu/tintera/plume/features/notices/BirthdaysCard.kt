package eu.tintera.plume.features.notices

import eu.tintera.plume.core.ui.noticeTileShape
import eu.tintera.plume.core.ui.NoticeCardRow
import eu.tintera.plume.core.ui.NoticeTone
import eu.tintera.plume.core.ui.NoticeCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.BirthdayWhen
import eu.tintera.plume.core.telegram.CloseBirthday
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.birthday_today
import eu.tintera.plume.resources.birthday_today_age
import eu.tintera.plume.resources.birthday_tomorrow
import eu.tintera.plume.resources.birthday_tomorrow_age
import eu.tintera.plume.resources.birthday_yesterday
import eu.tintera.plume.resources.birthday_yesterday_age
import eu.tintera.plume.resources.birthdays_hide
import eu.tintera.plume.resources.birthdays_title
import eu.tintera.plume.resources.cake_24dp
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/**
 * Narozeniny kontaktů nahoře v hlavním seznamu: kdo měl včera, má dnes nebo bude mít zítra.
 * Ťuknutí na člověka otevře chat s ním, křížek kartu schová na 24 hodin (na serveru).
 *
 * `tertiaryContainer`, ne `secondaryContainer` doporučené akce: je to oslava, ne rada — a obě
 * karty můžou stát pod sebou.
 *
 * **Lidé stojí na vlastních dlaždicích** ([NoticeCardRow]): avatar v barvě karty by na ní zmizel.
 */
@Composable
fun BirthdaysCard(
    birthdays: List<CloseBirthday>,
    onOpen: (userId: Long) -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Den karty se počítá jednou za složení; přes půlnoc ji TDLib stejně pošle znovu.
    val today = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date }
    // Dnešní napřed, pak zítřejší, včerejší nakonec — co ještě jde stihnout, je nahoře.
    val sorted = remember(birthdays, today) {
        birthdays.sortedBy { (it.birthdate.closeTo(today) ?: BirthdayWhen.Yesterday).order }
    }

    NoticeCard(
        tone = NoticeTone.Tertiary,
        icon = Res.drawable.cake_24dp,
        title = stringResource(Res.string.birthdays_title),
        onHide = onHide,
        hideLabel = stringResource(Res.string.birthdays_hide),
        modifier = modifier,
    ) {
        Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            sorted.forEachIndexed { index, birthday ->
                NoticeCardRow(
                    avatarId = birthday.userId,
                    title = birthday.name,
                    avatarFileId = birthday.photoFileId,
                    subtitle = birthdayText(birthday, today),
                    shape = noticeTileShape(index, sorted.size),
                    onClick = { onOpen(birthday.userId) },
                )
            }
        }
    }
}

/** „Dnes slaví 30. narozeniny", bez roku „Dnes má narozeniny". */
@Composable
private fun birthdayText(birthday: CloseBirthday, today: LocalDate): String {
    val age = birthday.birthdate.turningOn(today)
    return when (birthday.birthdate.closeTo(today)) {
        BirthdayWhen.Today, null ->
            if (age != null) stringResource(Res.string.birthday_today_age, age) else stringResource(Res.string.birthday_today)
        BirthdayWhen.Tomorrow ->
            if (age != null) stringResource(Res.string.birthday_tomorrow_age, age) else stringResource(Res.string.birthday_tomorrow)
        BirthdayWhen.Yesterday ->
            if (age != null) stringResource(Res.string.birthday_yesterday_age, age) else stringResource(Res.string.birthday_yesterday)
    }
}

private val BirthdayWhen.order: Int
    get() = when (this) {
        BirthdayWhen.Today -> 0
        BirthdayWhen.Tomorrow -> 1
        BirthdayWhen.Yesterday -> 2
    }

