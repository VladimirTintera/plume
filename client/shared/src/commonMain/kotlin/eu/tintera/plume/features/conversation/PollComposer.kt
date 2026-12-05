package eu.tintera.plume.features.conversation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.telegram.MIN_POLL_ANSWERS
import eu.tintera.plume.core.telegram.POLL_EXPLANATION_MAX
import eu.tintera.plume.core.telegram.POLL_EXPLANATION_MEDIA
import eu.tintera.plume.core.telegram.POLL_QUESTION_MAX
import eu.tintera.plume.core.telegram.PollComposerMode
import eu.tintera.plume.core.ui.durationText
import eu.tintera.plume.core.ui.GROUP_SPACING
import eu.tintera.plume.core.ui.groupItemShape
import eu.tintera.plume.core.ui.toggle
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.poll_compose_add_answer
import eu.tintera.plume.resources.poll_compose_answers
import eu.tintera.plume.resources.poll_compose_anonymous
import eu.tintera.plume.resources.poll_compose_allow_adding
import eu.tintera.plume.resources.poll_compose_anonymous_channel
import eu.tintera.plume.resources.poll_compose_explanation
import eu.tintera.plume.resources.poll_compose_explanation_hint
import eu.tintera.plume.resources.poll_compose_multiple
import eu.tintera.plume.resources.poll_compose_question
import eu.tintera.plume.resources.poll_compose_quiz
import eu.tintera.plume.resources.poll_compose_quiz_hint
import eu.tintera.plume.resources.poll_compose_send
import eu.tintera.plume.resources.poll_compose_settings
import eu.tintera.plume.resources.poll_compose_shuffle
import eu.tintera.plume.resources.poll_compose_title
import eu.tintera.plume.resources.poll_compose_title_quiz
import eu.tintera.plume.resources.poll_compose_too_many
import androidx.compose.runtime.remember
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.ui.ExpressiveMenu
import eu.tintera.plume.core.ui.MenuAction
import eu.tintera.plume.features.conversation.items.QuotedMessage
import eu.tintera.plume.resources.check_24dp
import eu.tintera.plume.resources.poll_compose_drop_reply
import eu.tintera.plume.resources.poll_compose_duration
import eu.tintera.plume.resources.poll_compose_hide_results
import eu.tintera.plume.resources.poll_duration_none
import eu.tintera.plume.core.telegram.flagEmoji
import eu.tintera.plume.core.telegram.localizedCountryName
import eu.tintera.plume.core.ui.CountryPickerSheet
import eu.tintera.plume.core.ui.asUpcomingTime
import eu.tintera.plume.resources.poll_compose_close_invalid
import eu.tintera.plume.resources.poll_compose_close_time
import eu.tintera.plume.resources.poll_compose_countries
import eu.tintera.plume.resources.poll_compose_countries_all
import eu.tintera.plume.resources.poll_compose_countries_count
import eu.tintera.plume.resources.poll_compose_countries_hint
import eu.tintera.plume.resources.poll_compose_countries_title
import eu.tintera.plume.resources.poll_compose_description
import eu.tintera.plume.resources.poll_compose_members_only
import eu.tintera.plume.resources.poll_compose_voters
import eu.tintera.plume.resources.poll_duration_custom
import kotlinx.coroutines.delay
import androidx.compose.ui.semantics.contentDescription
import eu.tintera.plume.core.telegram.POLL_QUESTION_MEDIA
import eu.tintera.plume.core.ui.rememberAttachmentPicker
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import eu.tintera.plume.core.ui.GroupTextField
import eu.tintera.plume.core.ui.GroupTitle
import eu.tintera.plume.core.ui.SwitchListItem
import eu.tintera.plume.core.ui.TitledGroup
import eu.tintera.plume.core.ui.groupRowBackground

/**
 * Obrazovka nové ankety: otázka, blok odpovědí, blok voleb. Odeslat je v liště (je to hlavní
 * akce obrazovky a s klávesnicí nahoře musí zůstat vidět); po odeslání obrazovka odejde a pod
 * ní je konverzace s novou anketou.
 *
 * Tentýž jazyk jako Nastavení a profil: bloky zaoblených řádků (`groupItemShape`), nadpis nad
 * blokem, přepínače, které nese celý řádek.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PollComposerScreen(
    viewModel: PollComposerViewModel,
    onClose: () -> Unit,
) {
    val status by viewModel.status.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    if (status.sent) {
        // Jednorázově: obrazovka odchází, stav s ní.
        LaunchedEffect(Unit) { onClose() }
    }
    val canSend = viewModel.draft != null && !status.sending
    val mediaPicker = rememberAttachmentPicker(onPicked = viewModel::attachMedia, onError = viewModel::reportError)
    /** Otevřený výběr přílohy (GIF, samolepka, odkaz, místo); fotku a video vybírá systém. */
    var choosing by remember { mutableStateOf<PollMediaKind?>(null) }
    val chooseMedia: (Int, PollMediaKind) -> Unit = { target, kind ->
        viewModel.pickMediaFor(target)
        if (kind == PollMediaKind.PhotoOrVideo) mediaPicker.pickMedia() else choosing = kind
    }
    var pickingCloseDay by remember { mutableStateOf(false) }
    var pickedCloseDay by remember { mutableStateOf<Long?>(null) }
    var pickingCountries by remember { mutableStateOf(false) }

    // Vlastní čas uzavření stárne i bez jediného úhozu: čas, který mezitím prošel, musí
    // Odeslat zašednout a obarvit, dřív než by ho odmítl server.
    LaunchedEffect(viewModel.closeDate) {
        while (viewModel.closeDate > 0) {
            viewModel.now = Clock.System.now().epochSeconds
            delay(CLOSE_DATE_TICK_MS)
        }
    }

    ComposerScaffold(
        title = stringResource(if (viewModel.quiz) Res.string.poll_compose_title_quiz else Res.string.poll_compose_title),
        sendLabel = stringResource(Res.string.poll_compose_send),
        canSend = canSend,
        busy = status.sending,
        error = status.error,
        onSend = { viewModel.send(it) },
        onError = viewModel::reportError,
        onClose = onClose,
        replyHeader = status.replyTo?.takeIf { viewModel.replyToMessageId != null }?.let { quoted ->
            {
                ReplyHeader(
                    message = quoted,
                    partnerName = status.chatTitle,
                    quoteText = viewModel.replyQuoteText,
                    onDrop = viewModel::dropReply,
                )
            }
        },
        menuAvailable = true,
        allowSilent = !status.isSavedMessages,
    ) {
        // Otázka a popis jsou jeden blok: popis patří k otázce, ne k odpovědím.
        item(key = "question") {
            GroupTextField(
                value = viewModel.question,
                onValueChange = { viewModel.question = it.take(POLL_QUESTION_MAX + ANSWER_OVERFLOW_ALLOWANCE) },
                placeholder = stringResource(Res.string.poll_compose_question),
                max = POLL_QUESTION_MAX,
                shape = groupItemShape(0, 2),
                singleLine = false,
                trailing = {
                    MediaSlot(
                        media = viewModel.questionMedia,
                        kinds = PollMediaKind.forQuestion,
                        onChoose = { kind -> chooseMedia(POLL_QUESTION_MEDIA, kind) },
                        onRemove = viewModel::removeQuestionMedia,
                    )
                },
            )
        }
        item(key = "description") {
            GroupTextField(
                value = viewModel.description,
                onValueChange = { viewModel.description = it.take(status.limits.maxDescription + ANSWER_OVERFLOW_ALLOWANCE) },
                placeholder = stringResource(Res.string.poll_compose_description),
                max = status.limits.maxDescription,
                shape = groupItemShape(1, 2),
                singleLine = false,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        item(key = "answers-title") {
            GroupTitle(stringResource(Res.string.poll_compose_answers), COMPOSER_TITLE_PADDING)
        }
        itemsIndexed(viewModel.answers, key = { index, _ -> "answer-$index" }) { index, answer ->
            AnswerField(
                index = index,
                value = answer,
                count = viewModel.answers.size,
                quiz = viewModel.quiz,
                multiple = viewModel.multipleAnswers,
                correct = index in viewModel.correct,
                removable = viewModel.answers.size > MIN_POLL_ANSWERS && answer.isNotBlank(),
                media = viewModel.answerMedia[index],
                onChooseMedia = { kind -> chooseMedia(index, kind) },
                onRemoveMedia = { viewModel.removeAnswerMedia(index) },
                onValueChange = { viewModel.setAnswer(index, it) },
                onToggleCorrect = {
                    haptics.toggle(index !in viewModel.correct)
                    viewModel.toggleCorrect(index)
                },
                onRemove = { viewModel.removeAnswer(index) },
            )
        }
        item(key = "answers-hint") {
            val filled = viewModel.answers.count { it.isNotBlank() }
            val hint = when {
                viewModel.quiz && viewModel.correct.isEmpty() -> stringResource(Res.string.poll_compose_quiz_hint)
                filled >= status.limits.maxAnswers -> stringResource(Res.string.poll_compose_too_many, status.limits.maxAnswers)
                else -> (status.limits.maxAnswers - filled).let { left ->
                    pluralStringResource(Res.plurals.poll_compose_add_answer, left, left)
                }
            }
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = if (viewModel.quiz && viewModel.correct.isEmpty()) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }

        item(key = "settings-title") {
            GroupTitle(stringResource(Res.string.poll_compose_settings), COMPOSER_TITLE_PADDING)
        }
        val settings = buildList {
            if (!status.isChannel) add(SettingRow.Anonymous)
            // Přidávat odpovědi TDLib dovolí jen u neanonymní ankety mimo kanál a ne u kvízu;
            // řádek se ukáže, až to platí, a ne jako zašedlý přepínač s nejasným důvodem.
            if (!status.isChannel && !viewModel.anonymous && !viewModel.quiz) add(SettingRow.AllowAdding)
            add(SettingRow.Multiple)
            if (viewModel.mode == PollComposerMode.Any) add(SettingRow.Quiz)
            add(SettingRow.Shuffle)
            if (status.durations.isNotEmpty()) add(SettingRow.Duration)
            // Výsledky až po skončení mají smysl jen s koncem ankety.
            if (viewModel.openPeriod > 0 || viewModel.closeDate > 0) add(SettingRow.HideResults)
        }
        itemsIndexed(settings, key = { _, row -> "setting-$row" }) { index, row ->
            val shape = groupItemShape(index, settings.size)
            when (row) {
                SettingRow.Anonymous -> SwitchListItem(
                    headline = stringResource(Res.string.poll_compose_anonymous),
                    checked = viewModel.anonymous,
                    onCheckedChange = { viewModel.anonymous = it },
                    modifier = Modifier.groupRowBackground(shape),
                )
                SettingRow.AllowAdding -> SwitchListItem(
                    headline = stringResource(Res.string.poll_compose_allow_adding),
                    checked = viewModel.allowAddingOptions,
                    onCheckedChange = { viewModel.allowAddingOptions = it },
                    modifier = Modifier.groupRowBackground(shape),
                )
                SettingRow.Multiple -> SwitchListItem(
                    headline = stringResource(Res.string.poll_compose_multiple),
                    checked = viewModel.multipleAnswers,
                    onCheckedChange = { viewModel.changeMultipleAnswers(it) },
                    modifier = Modifier.groupRowBackground(shape),
                )
                SettingRow.Quiz -> SwitchListItem(
                    headline = stringResource(Res.string.poll_compose_quiz),
                    checked = viewModel.quiz,
                    onCheckedChange = { viewModel.quiz = it },
                    modifier = Modifier.groupRowBackground(shape),
                )
                SettingRow.Shuffle -> SwitchListItem(
                    headline = stringResource(Res.string.poll_compose_shuffle),
                    checked = viewModel.shuffle,
                    onCheckedChange = { viewModel.shuffle = it },
                    modifier = Modifier.groupRowBackground(shape),
                )
                SettingRow.Duration -> DurationRow(
                    selected = viewModel.openPeriod.takeIf { viewModel.closeDate == 0L },
                    value = if (viewModel.closeDate > 0) viewModel.closeDate.asUpcomingTime() else durationLabel(viewModel.openPeriod),
                    valueIsError = viewModel.closeDateInvalid,
                    options = status.durations,
                    shape = shape,
                    onSelect = viewModel::chooseOpenPeriod,
                    onCustom = { pickingCloseDay = true },
                )
                SettingRow.HideResults -> SwitchListItem(
                    headline = stringResource(Res.string.poll_compose_hide_results),
                    checked = viewModel.hideResults,
                    onCheckedChange = { viewModel.hideResults = it },
                    modifier = Modifier.groupRowBackground(shape),
                )
            }
        }
        if (viewModel.closeDateInvalid) {
            item(key = "close-invalid") {
                Text(
                    text = stringResource(
                        Res.string.poll_compose_close_invalid,
                        (viewModel.now + status.limits.maxOpenPeriodSeconds).asUpcomingTime(),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
        }
        if (status.isChannel) {
            item(key = "channel-anonymous") {
                Text(
                    text = stringResource(Res.string.poll_compose_anonymous_channel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
        }

        // Kdo smí hlasovat: obojí jen v kanálu („for channel chats only").
        if (status.isChannel) {
            val voterRows = buildList {
                add(VoterRow.MembersOnly)
                if (status.limits.maxCountries > 0) add(VoterRow.Countries)
            }
            item(key = "voters-title") { GroupTitle(stringResource(Res.string.poll_compose_voters), COMPOSER_TITLE_PADDING) }
            itemsIndexed(voterRows, key = { _, row -> "voters-$row" }) { index, row ->
                val shape = groupItemShape(index, voterRows.size)
                when (row) {
                    VoterRow.MembersOnly -> SwitchListItem(
                        headline = stringResource(Res.string.poll_compose_members_only),
                        checked = viewModel.membersOnly,
                        onCheckedChange = { viewModel.membersOnly = it },
                        modifier = Modifier.groupRowBackground(shape),
                    )
                    VoterRow.Countries -> ValueRow(
                        label = stringResource(Res.string.poll_compose_countries),
                        value = countriesLabel(viewModel.countryCodes),
                        shape = shape,
                        onClick = {
                            viewModel.loadCountries()
                            pickingCountries = true
                        },
                    )
                }
            }
        }

        item(key = "explanation") {
            AnimatedVisibility(visible = viewModel.quiz) {
                Column(Modifier.animateContentSize()) {
                    GroupTitle(stringResource(Res.string.poll_compose_explanation), COMPOSER_TITLE_PADDING)
                    GroupTextField(
                        value = viewModel.explanation,
                        onValueChange = { viewModel.explanation = it.take(POLL_EXPLANATION_MAX + ANSWER_OVERFLOW_ALLOWANCE) },
                        placeholder = stringResource(Res.string.poll_compose_explanation_hint),
                        max = POLL_EXPLANATION_MAX,
                        shape = groupItemShape(0, 1),
                        singleLine = false,
                        trailing = {
                            MediaSlot(
                                media = viewModel.explanationMedia,
                                kinds = PollMediaKind.forQuestion,
                                onChoose = { kind -> chooseMedia(POLL_EXPLANATION_MEDIA, kind) },
                                onRemove = viewModel::removeExplanationMedia,
                            )
                        },
                    )
                }
            }
        }
    }

    if (pickingCloseDay) {
        FutureDayDialog(
            now = viewModel.now,
            maxAheadSeconds = status.limits.maxOpenPeriodSeconds.toLong(),
            onPick = { day ->
                pickingCloseDay = false
                pickedCloseDay = day
            },
            onDismiss = { pickingCloseDay = false },
        )
    }
    pickedCloseDay?.let { day ->
        TimeOfDayDialog(
            title = stringResource(Res.string.poll_compose_close_time),
            // Nabídne se čas, který zbyl z dosavadní volby — jinak za hodinu od teď.
            initial = viewModel.closeDate.takeIf { it > 0 } ?: (Clock.System.now().epochSeconds + HOUR),
            onPick = { hour, minute ->
                pickedCloseDay = null
                viewModel.chooseCloseDate(closeDateOf(day, hour, minute, TimeZone.currentSystemDefault()))
            },
            onDismiss = { pickedCloseDay = null },
        )
    }
    choosing?.let { kind ->
        PollMediaChooser(
            kind = kind,
            chatId = viewModel.chatId,
            places = viewModel.places,
            onChosen = { media ->
                choosing = null
                viewModel.setMedia(media)
            },
            onDismiss = { choosing = null },
        )
    }

    if (pickingCountries) {
        CountryPickerSheet(
            countries = status.countries,
            selectedCodes = viewModel.countryCodes.toSet(),
            onPick = { viewModel.toggleCountry(it.code) },
            onDismiss = { pickingCountries = false },
            title = stringResource(Res.string.poll_compose_countries_title),
            supportingText = pluralStringResource(Res.plurals.poll_compose_countries_hint, status.limits.maxCountries, status.limits.maxCountries),
            multiSelect = true,
            canPick = { viewModel.countryCodes.size < status.limits.maxCountries },
        )
    }
}

private enum class SettingRow { Anonymous, AllowAdding, Multiple, Quiz, Shuffle, Duration, HideResults }

private enum class VoterRow { MembersOnly, Countries }

/** „Všechny", jedna země jménem s vlajkou, víc zemí počtem — do řádku se víc jmen nevejde. */
@Composable
private fun countriesLabel(codes: List<String>): String = when (codes.size) {
    0 -> stringResource(Res.string.poll_compose_countries_all)
    1 -> codes.single().let { code -> listOfNotNull(flagEmoji(code), localizedCountryName(code) ?: code).joinToString(" ") }
    else -> pluralStringResource(Res.plurals.poll_compose_countries_count, codes.size, codes.size)
}

/** Odsazení nadpisu bloku ve formuláři ankety a seznamu úkolů (lazy seznam bez [TitledGroup]). */
internal val COMPOSER_TITLE_PADDING = Modifier.padding(top = GROUP_SPACING + 4.dp, bottom = 6.dp)

/** O kolik se text smí dostat přes strop, než ho pole utne — aby šlo vložit a zkrátit. */
internal const val ANSWER_OVERFLOW_ALLOWANCE = 50

/** Jak často se přepočítává, jestli vlastní čas uzavření ještě platí. */
private const val CLOSE_DATE_TICK_MS = 15_000L

/**
 * Citovaná zpráva nad otázkou, když se anketou odpovídá — tentýž prvek jako nad vstupním polem,
 * v terciární ploše (cizí obsah). Křížek odpověď zahodí; anketa pak odejde samostatně.
 */
@Composable
internal fun ReplyHeader(message: ChatMessage, partnerName: String?, quoteText: String?, onDrop: () -> Unit) {
    Surface(
        shape = groupItemShape(0, 1),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = Modifier.fillMaxWidth().padding(bottom = GROUP_SPACING),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            QuotedMessage(
                message = message,
                partnerName = partnerName,
                accent = MaterialTheme.colorScheme.onTertiaryContainer,
                contained = false,
                quoteText = quoteText,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onDrop, shapes = IconButtonDefaults.shapes()) {
                Icon(painterResource(Res.drawable.close_24dp), contentDescription = stringResource(Res.string.poll_compose_drop_reply))
            }
        }
    }
}

/**
 * Doba trvání: řádek s vybranou hodnotou, ťuknutí otevře nabídku (Expressive, jako výběr
 * období v hledání). Vybraná doba má v nabídce fajfku; poslední položka otevře výběr data
 * a času — [selected] je pak `null` a hodnota řádku je čas konce.
 */
@Composable
private fun DurationRow(
    selected: Int?,
    value: String,
    valueIsError: Boolean,
    options: List<Int>,
    shape: Shape,
    onSelect: (Int) -> Unit,
    onCustom: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val check: @Composable () -> Unit = { Icon(painterResource(Res.drawable.check_24dp), contentDescription = null) }
    Box {
        ValueRow(
            // „Doba trvání: zítra 18:48" by nesedělo — s konkrétním časem jde o konec ankety.
            label = stringResource(if (selected == null) Res.string.poll_compose_close_time else Res.string.poll_compose_duration),
            value = value,
            valueIsError = valueIsError,
            shape = shape,
            onClick = { expanded = true },
        )
        ExpressiveMenu(
            expanded = expanded,
            onDismiss = { expanded = false },
            groups = listOf(
                (listOf(0) + options).map { seconds ->
                    MenuAction(label = durationLabel(seconds), trailing = check.takeIf { seconds == selected }) { onSelect(seconds) }
                },
                // Vlastní čas je jiný druh volby než doba — vlastní skupina.
                listOf(MenuAction(label = stringResource(Res.string.poll_duration_custom), trailing = check.takeIf { selected == null }) { onCustom() }),
            ),
        )
    }
}

/** „Bez omezení", jinak délka v největší celé jednotce ([durationText]). */
@Composable
private fun durationLabel(seconds: Int): String =
    if (seconds <= 0) stringResource(Res.string.poll_duration_none) else durationText(seconds)

private const val HOUR = 60 * 60
