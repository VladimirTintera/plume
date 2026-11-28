package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatPoll
import eu.tintera.plume.core.telegram.PollRestriction
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.asUpcomingTime
import eu.tintera.plume.core.ui.grouped
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.poll_answers
import eu.tintera.plume.resources.poll_closes_at
import eu.tintera.plume.resources.poll_kind_anonymous
import eu.tintera.plume.resources.poll_kind_anonymous_quiz
import eu.tintera.plume.resources.poll_kind_closed
import eu.tintera.plume.resources.poll_kind_public
import eu.tintera.plume.resources.poll_kind_quiz
import eu.tintera.plume.resources.poll_multiple
import eu.tintera.plume.resources.poll_no_answers
import eu.tintera.plume.resources.poll_no_votes
import eu.tintera.plume.resources.poll_restricted_country
import eu.tintera.plume.resources.poll_restricted_membership
import eu.tintera.plume.resources.poll_restricted_other
import eu.tintera.plume.resources.poll_subtitle_joined
import eu.tintera.plume.resources.poll_votes
import org.jetbrains.compose.resources.StringResource

/**
 * Podtitul ankety: „Anonymní kvíz · víc odpovědí · končí zítra v 18:00", u uzavřené „Konečné
 * výsledky". Telefon i hodinky (hodinky dřív jen druh ankety, bez víc odpovědí a konce).
 *
 * Konec jen dokud nenastal ([nowSeconds]): po něm server anketu uzavře a podtitul řekne
 * „Konečné výsledky". Čas se nepřepočítává každou vteřinu — hodina a den stačí a uzavření
 * přijde updatem.
 */
fun ChatPoll.subtitleText(nowSeconds: Long): UiText {
    if (isClosed) return UiText(Res.string.poll_kind_closed)
    val kind = UiText(
        when {
            quiz != null && isAnonymous -> Res.string.poll_kind_anonymous_quiz
            quiz != null -> Res.string.poll_kind_quiz
            isAnonymous -> Res.string.poll_kind_anonymous
            else -> Res.string.poll_kind_public
        },
    )
    val withMultiple = if (multipleAnswers) UiText(Res.string.poll_subtitle_joined, kind, UiText(Res.string.poll_multiple)) else kind
    val closesAt = closeDate.takeIf { it > nowSeconds } ?: return withMultiple
    return UiText(Res.string.poll_subtitle_joined, withMultiple, UiText(Res.string.poll_closes_at, closesAt.toLong().asUpcomingTime()))
}

/**
 * Počet hlasů pod anketou, u kvízu odpovědí („12 odpovědí"), s oddělovači tisíců. Hodinky dřív
 * psaly „hlasy" i u kvízu a bez oddělovačů. Počet je vidět i před hlasováním — kolik lidí už
 * hlasovalo, server prozradí vždycky, jen ne jak.
 */
fun ChatPoll.votesText(): UiText = when {
    totalVoters == 0 -> UiText(if (quiz != null) Res.string.poll_no_answers else Res.string.poll_no_votes)
    quiz != null -> UiText(Res.plurals.poll_answers, totalVoters, totalVoters.grouped())
    else -> UiText(Res.plurals.poll_votes, totalVoters, totalVoters.grouped())
}

/**
 * Proč hlasovat nejde (omezení serveru), nebo `null`. Uzavřená anketa to říká podtitulem,
 * neodeslaná (vlastní odesílaná) nic — obojí je vidět jinak. Po hlasování už nic.
 */
val ChatPoll.restrictionText: StringResource?
    get() = when (restriction) {
        null, PollRestriction.Closed, PollRestriction.NotSent -> null
        PollRestriction.MembershipRequired -> Res.string.poll_restricted_membership
        PollRestriction.CountryRestricted -> Res.string.poll_restricted_country
        PollRestriction.Other -> Res.string.poll_restricted_other
    }.takeUnless { hasVoted }
