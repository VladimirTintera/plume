package eu.tintera.plume.features.conversation

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import eu.tintera.plume.core.telegram.POLL_MIN_CLOSE_AHEAD_SECONDS
import eu.tintera.plume.core.telegram.MIN_POLL_ANSWERS
import eu.tintera.plume.core.telegram.POLL_ANSWER_MAX
import eu.tintera.plume.core.telegram.POLL_EXPLANATION_MAX
import eu.tintera.plume.core.telegram.POLL_EXPLANATION_MAX_LINE_FEEDS
import eu.tintera.plume.core.telegram.POLL_QUESTION_MAX
import eu.tintera.plume.core.telegram.PollDraft
import eu.tintera.plume.core.telegram.PollLimits
import eu.tintera.plume.core.telegram.PollDraftMedia
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/*
 * Pravidla formuláře jsou čisté funkce (testy `PollComposerTest`): co se pošle, kdy je formulář
 * hotový a jak se chovají pole odpovědí. Uvnitř `@Composable` by se hraniční případy — prázdná
 * pole uprostřed, správná odpověď, která se vymazala, strop odpovědí — neověřily.
 */

/**
 * Pole odpovědí po úpravě: **na konci je vždycky jedno prázdné**, do kterého se píše další
 * odpověď, dokud se nedojde ke stropu [max]. Přebytečná prázdná pole na konci zmizí, ale
 * nejméně [MIN_POLL_ANSWERS] polí zůstává vždycky.
 *
 * Tak to dělají i oficiální klienti: tlačítko „Přidat odpověď" by bylo ťuknutí navíc u každé
 * odpovědi. Prázdné pole UPROSTŘED se nechává — uživatel ho mohl vymazat jen proto, aby ho
 * přepsal; odebírá se křížkem.
 */
internal fun normalizedAnswers(answers: List<String>, max: Int): List<String> =
    normalizedEntries(answers, min = MIN_POLL_ANSWERS, max = max)

/**
 * Pole formuláře po úpravě (odpovědi ankety, úkoly seznamu): doplní je na [min], uřízne
 * přebytečná prázdná na konci a dokud je místo do [max], nechá na konci jedno prázdné.
 */
internal fun normalizedEntries(entries: List<String>, min: Int, max: Int): List<String> {
    val list = entries.toMutableList()
    while (list.size < min) list += ""
    while (list.size > min && list.last().isBlank() && list[list.lastIndex - 1].isBlank()) {
        list.removeAt(list.lastIndex)
    }
    if (list.last().isNotBlank() && list.size < max) list += ""
    return list
}

/**
 * Správné odpovědi kvízu po odebrání pole [removed]: jeho index zmizí a vyšší se posunou —
 * správná odpověď musí zůstat u TÉHOŽ textu, ne na téže pozici.
 */
internal fun <T> Map<Int, T>.afterRemoval(removed: Int): Map<Int, T> =
    entries.mapNotNull { (index, value) ->
        when {
            index == removed -> null
            index > removed -> (index - 1) to value
            else -> index to value
        }
    }.toMap()

/** Přílohy odpovědí po odebrání pole: jako u správných odpovědí patří TEXTU, ne pozici. */
internal fun correctAfterRemoval(correct: Set<Int>, removed: Int): Set<Int> =
    correct.mapNotNull { index ->
        when {
            index == removed -> null
            index > removed -> index - 1
            else -> index
        }
    }.toSet()

/**
 * Co je ve formuláři nové ankety, jak to vidí pravidla ([pollDraftOf]): pole tak, jak je
 * uživatel vyplnil, už s omezeními podle chatu (v kanálu vždycky anonymní, omezení hlasujících
 * jen v kanálu). Ve ViewModelu je každé pole vlastní Compose stav; tohle je jejich snímek.
 */
internal data class PollForm(
    val question: String,
    val answers: List<String>,
    val anonymous: Boolean,
    val multipleAnswers: Boolean,
    val shuffle: Boolean,
    val quiz: Boolean,
    /** Správné odpovědi kvízu jako indexy POLÍ v [answers]. */
    val correct: Set<Int>,
    val explanation: String,
    /** Za kolik sekund se anketa uzavře; `0` = bez omezení (nebo vlastní čas). */
    val openPeriodSeconds: Int = 0,
    val hideResultsUntilClose: Boolean = false,
    val description: String = "",
    /** Vlastní čas uzavření (unixový); `0` = podle [openPeriodSeconds]. */
    val closeDate: Long = 0,
    val membersOnly: Boolean = false,
    val countryCodes: List<String> = emptyList(),
    /** Příloha otázky. */
    val media: PollDraftMedia? = null,
    /** Přílohy odpovědí podle indexu POLE, jako [correct]. */
    val answerMedia: Map<Int, PollDraftMedia> = emptyMap(),
    /** Příloha vysvětlení; bere se jen u kvízu, jako vysvětlení samo. */
    val explanationMedia: PollDraftMedia? = null,
    /** Ostatní smějí přidávat odpovědi; bere se jen u běžné neanonymní ankety. */
    val allowAddingOptions: Boolean = false,
)

/**
 * Hotová anketa z formuláře, nebo `null`, dokud se poslat nedá (tlačítko Odeslat je pak
 * zašedlé). Prázdná pole odpovědí se vynechají; [PollForm.correct] jsou indexy POLÍ a přepočítají
 * se na indexy odpovědí, které opravdu odejdou.
 *
 * Konec ankety je buď doba ([PollForm.openPeriodSeconds]), nebo čas ([PollForm.closeDate]); čas,
 * který vzhledem k [now] vypršel nebo leží za stropem serveru ([closeDateValid]), formulář
 * neodešle — server by ho odmítl až po odeslání. Meze ([limits]) jsou od serveru.
 */
internal fun pollDraftOf(form: PollForm, limits: PollLimits, now: Long = 0): PollDraft? {
    val text = form.question.trim()
    if (text.isEmpty() || text.length > POLL_QUESTION_MAX) return null

    val filled = form.answers.mapIndexedNotNull { index, answer -> answer.trim().takeIf { it.isNotEmpty() }?.let { index to it } }
    if (filled.size !in MIN_POLL_ANSWERS..limits.maxAnswers) return null
    if (filled.any { (_, answer) -> answer.length > POLL_ANSWER_MAX }) return null

    val correctAnswers = if (form.quiz) {
        filled.mapIndexedNotNull { position, (field, _) -> position.takeIf { field in form.correct } }.toSet()
    } else {
        null
    }
    if (correctAnswers != null) {
        if (correctAnswers.isEmpty()) return null
        // Bez víc odpovědí je správná jen jedna — výběr to hlídá, tohle je pojistka.
        if (!form.multipleAnswers && correctAnswers.size > 1) return null
    }
    val why = if (form.quiz) form.explanation.trim() else ""
    if (why.length > POLL_EXPLANATION_MAX || why.count { it == '\n' } > POLL_EXPLANATION_MAX_LINE_FEEDS) return null

    val about = form.description.trim()
    if (about.length > limits.maxDescription) return null

    val closeDate = form.closeDate
    if (closeDate > 0 && !closeDateValid(closeDate, now, limits.maxOpenPeriodSeconds)) return null
    // Doba i čas jsou dvě podoby téže volby; čas má přednost.
    val period = if (closeDate > 0) 0 else form.openPeriodSeconds.coerceAtLeast(0)
    val closes = closeDate > 0 || period > 0

    if (form.countryCodes.size > limits.maxCountries) return null
    // Samolepku a odkaz otázka nesmí — server by odmítl celou anketu. Formulář je u otázky
    // nenabízí, tohle je pojistka.
    val media = form.media
    if (media != null && !media.allowedForQuestion) return null
    val whyMedia = form.explanationMedia.takeIf { form.quiz }
    if (whyMedia != null && !whyMedia.allowedForQuestion) return null

    return PollDraft(
        question = text,
        answers = filled.map { it.second },
        anonymous = form.anonymous,
        multipleAnswers = form.multipleAnswers,
        shuffle = form.shuffle,
        correctAnswers = correctAnswers,
        explanation = why,
        explanationMedia = whyMedia,
        openPeriodSeconds = period,
        closeDate = closeDate.coerceAtLeast(0),
        // Výsledky až po uzavření jen s koncem ankety — bez něj by je nikdo nikdy neviděl.
        hideResultsUntilClose = form.hideResultsUntilClose && closes,
        description = about,
        membersOnly = form.membersOnly,
        countryCodes = form.countryCodes.distinct(),
        media = media,
        // Příloha prázdného pole neodejde: pole bez textu se vynechává, a s ním i ona.
        answerMedia = filled.map { (field, _) -> form.answerMedia[field] }.takeIf { list -> list.any { it != null } }.orEmpty(),
        allowAddingOptions = form.allowAddingOptions && !form.quiz && !form.anonymous,
    )
}

/**
 * Smí anketa skončit v [closeDate]? Nejdřív za [POLL_MIN_CLOSE_AHEAD_SECONDS] od [now]
 * a nejpozději za strop serveru; bez stropu (`0`) vlastní čas nejde vůbec.
 */
internal fun closeDateValid(closeDate: Long, now: Long, maxOpenPeriodSeconds: Int): Boolean =
    maxOpenPeriodSeconds > 0 && closeDate - now in POLL_MIN_CLOSE_AHEAD_SECONDS..maxOpenPeriodSeconds.toLong()

/**
 * Čas uzavření z výběru data a času. Výběr data vrací **půlnoc vybraného dne v UTC**
 * ([dateUtcMillis], viz filtry hledání) — den se z ní vezme v UTC a hodina s minutou platí
 * v MÍSTNÍM pásmu [zone], protože tak je uživatel zadal.
 */
internal fun closeDateOf(dateUtcMillis: Long, hour: Int, minute: Int, zone: TimeZone): Long {
    val day = Instant.fromEpochMilliseconds(dateUtcMillis).toLocalDateTime(TimeZone.UTC).date
    return LocalDateTime(day, LocalTime(hour, minute)).toInstant(zone).epochSeconds
}

/**
 * Dny, které výběr data nabídne: od dneška po den, kdy vyprší strop serveru — obojí v MÍSTNÍM
 * pásmu. [utcTimeMillis] je půlnoc dne v UTC, jak ji výběr data posílá.
 */
internal fun closeDaySelectable(utcTimeMillis: Long, now: Long, maxOpenPeriodSeconds: Int, zone: TimeZone): Boolean =
    futureDaySelectable(utcTimeMillis, now, maxOpenPeriodSeconds.toLong(), zone)

/**
 * Adresa odkazu u odpovědi, nebo `null`, když to adresa není. Bez schématu dostane `https://`
 * (tak se odkazy píšou); jiné schéma než http(s) se nebere — `tg://` ani `javascript:` do
 * ankety nepatří. Mezera uvnitř znamená, že jde o text, ne o adresu.
 */
internal fun pollLinkOf(text: String): String? {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null
    val schemeEnd = trimmed.indexOf("://")
    val url = if (schemeEnd < 0) "https://$trimmed" else trimmed
    val scheme = url.substringBefore("://").lowercase()
    if (scheme != "http" && scheme != "https") return null
    val host = url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
    // Doména s tečkou a něčím před i za ní; „localhost" ani holé slovo adresou pro anketu nejsou.
    if (!host.contains('.') || host.startsWith('.') || host.endsWith('.')) return null
    return url
}

/**
 * Nabízené doby trvání ankety v sekundách, jen do stropu serveru ([maxOpenPeriodSeconds]).
 * Bez stropu (`0`) se nenabízí žádná — volba doby se pak nekreslí.
 */
internal fun pollDurations(maxOpenPeriodSeconds: Int): List<Int> =
    POLL_DURATION_PRESETS.filter { it <= maxOpenPeriodSeconds }

private val POLL_DURATION_PRESETS = listOf(
    5 * 60,
    60 * 60,
    24 * 60 * 60,
    3 * 24 * 60 * 60,
    7 * 24 * 60 * 60,
)
