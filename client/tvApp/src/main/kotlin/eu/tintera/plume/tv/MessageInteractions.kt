package eu.tintera.plume.tv

import eu.tintera.plume.core.ui.compactCountText
import eu.tintera.plume.ui.model.quoteLine
import eu.tintera.plume.ui.model.quoteAuthor
import eu.tintera.plume.ui.components.ReactionChip
import eu.tintera.plume.ui.components.ReactionChipMetrics
import androidx.tv.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import eu.tintera.plume.ui.model.summaryText
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Button
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageActions
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.MessageReaction
import eu.tintera.plume.core.telegram.TranscribeOffer
import eu.tintera.plume.core.telegram.customEmojiIdOf
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.common_cancel
import eu.tintera.plume.resources.content_audio
import eu.tintera.plume.resources.content_file
import eu.tintera.plume.resources.content_gif
import eu.tintera.plume.resources.content_video_note
import eu.tintera.plume.resources.conversation_voice_message
import eu.tintera.plume.resources.delete_message_for_all
import eu.tintera.plume.resources.delete_message_for_self
import eu.tintera.plume.resources.delete_message_title
import eu.tintera.plume.resources.edit_24dp
import eu.tintera.plume.resources.format_quote_24dp
import eu.tintera.plume.resources.media_photo
import eu.tintera.plume.resources.media_sticker
import eu.tintera.plume.resources.media_video
import eu.tintera.plume.resources.menu_delete
import eu.tintera.plume.resources.menu_edit
import eu.tintera.plume.resources.menu_forward
import eu.tintera.plume.resources.reactions_title
import eu.tintera.plume.resources.transcript_hide
import eu.tintera.plume.resources.transcript_show
import eu.tintera.plume.resources.tv_action_reply
import eu.tintera.plume.resources.tv_action_show_quote
import eu.tintera.plume.resources.tv_compose_title
import eu.tintera.plume.resources.tv_compose_voice
import eu.tintera.plume.resources.tv_compose_voice_prompt
import eu.tintera.plume.resources.tv_delete_failed
import eu.tintera.plume.resources.tv_delete_for_all
import eu.tintera.plume.resources.tv_delete_for_me
import eu.tintera.plume.resources.tv_edit_failed
import eu.tintera.plume.resources.tv_edit_save
import eu.tintera.plume.resources.tv_edit_title
import eu.tintera.plume.resources.tv_reply_hint
import eu.tintera.plume.resources.tv_reply_send
import eu.tintera.plume.resources.tv_reply_title
import eu.tintera.plume.resources.tv_send_failed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Co je nad zprávou otevřené: nabídka (podržení OK, [actionsFor]), psaní odpovědi ([replyTo])
 * a psaní nové zprávy bez citace ([composing], tlačítko pod seznamem).
 * Jeden držák na obrazovku — konverzace i komentáře pod příspěvkem mají svůj.
 */
@Stable
class MessageInteractions {
    var actionsFor by mutableStateOf<ChatMessage?>(null)
    var replyTo by mutableStateOf<ChatMessage?>(null)
    var composing by mutableStateOf(false)

    /** Vlastní zpráva, jejíž text se upravuje. */
    var editing by mutableStateOf<ChatMessage?>(null)

    /** Zpráva (album celé), kterou se uživatel chystá smazat, a co server dovolí. */
    var deleting by mutableStateOf<Pair<ChatMessage, MessageActions>?>(null)

    /** Zpráva (album celé), pro kterou se vybírá chat, kam ji přeposlat. */
    var forwarding by mutableStateOf<ChatMessage?>(null)

    /** Zpráva, u které se ukazuje, kdo reagoval. */
    var reactors by mutableStateOf<ChatMessage?>(null)

    /** Přepisy hlasovek a koleček, o které si uživatel řekl ([Transcripts]). */
    val transcripts = Transcripts()
}

/** Tlačítko přepisu v nabídce nad zprávou: [shown] = přepis je pod záznamem vidět. */
class TranscriptAction(val shown: Boolean, val onToggle: () -> Unit)

/**
 * Nabídka nad zprávou a dialog odpovědi. Obojí je `Dialog` (vlastní okno): fokus z něj šipkou
 * neuteče na zprávy pod ním a Zpět ho zavře, aniž by zavřel konverzaci. Po zavření se fokus
 * vrátí do hlavního okna na zprávu, ze které se nabídka otevřela.
 */
@Composable
fun MessageInteractionDialogs(state: ConversationState, interactions: MessageInteractions, chatTitle: String) {
    // Scope obrazovky, ne nabídky: nabídka se po výběru reakce hned zavře a s ní by skončila
    // i rozběhnutá reakce — požadavek by se zrušil a vrácení při chybě by neproběhlo.
    val scope = rememberCoroutineScope()
    interactions.actionsFor?.let { message ->
        // Přepis jen u hlasovky a kolečka a jen kde ho Telegram nabízí (Premium, zkušební přepisy).
        val speechSeconds = message.speechDurationSeconds()
        val offer = speechSeconds?.let { rememberTranscribeOffer(it) }
        MessageActionsDialog(
            state = state,
            message = message,
            scope = scope,
            chatTitle = chatTitle,
            onReply = {
                interactions.actionsFor = null
                interactions.replyTo = message
            },
            onJumpToQuote = message.replyToMessageId?.let { quoted ->
                {
                    interactions.actionsFor = null
                    scope.launch { state.jumpTo(quoted) }
                }
            },
            onEdit = {
                interactions.actionsFor = null
                interactions.editing = message
            },
            onDelete = { actions ->
                interactions.actionsFor = null
                interactions.deleting = message to actions
            },
            onForward = {
                interactions.actionsFor = null
                interactions.forwarding = message
            },
            onReactors = {
                interactions.actionsFor = null
                interactions.reactors = message
            },
            transcript = offer?.takeIf { it != TranscribeOffer.Hidden }?.let {
                TranscriptAction(shown = interactions.transcripts.of(message) != null) {
                    interactions.actionsFor = null
                    interactions.transcripts.toggle(state, message, it, scope)
                }
            },
            onDismiss = { interactions.actionsFor = null },
        )
    }
    interactions.editing?.let { message ->
        ReplyDialog(state, replyTo = null, chatTitle, editing = message, onDismiss = { interactions.editing = null })
    }
    interactions.deleting?.let { (message, actions) ->
        DeleteDialog(state, message, actions, scope, onDismiss = { interactions.deleting = null })
    }
    interactions.forwarding?.let { message ->
        ForwardDialog(state, message, chatTitle, scope, onDismiss = { interactions.forwarding = null })
    }
    interactions.reactors?.let { message ->
        ReactorsDialog(state, message, chatTitle, onDismiss = { interactions.reactors = null })
    }
    interactions.replyTo?.let { message ->
        ReplyDialog(state, message, chatTitle, onDismiss = { interactions.replyTo = null })
    }
    if (interactions.composing) {
        ReplyDialog(state, replyTo = null, chatTitle, onDismiss = { interactions.composing = false })
    }
}

/**
 * Rychlé reakce (sada chatu od TDLib, dokud se nenačte, nic) a „Odpovědět", když se smí psát.
 * Vybraná reakce se přepne a nabídka zavře; moje reakce je zvýrazněná a dá se jí odebrat.
 */
@Composable
private fun MessageActionsDialog(
    state: ConversationState,
    message: ChatMessage,
    scope: CoroutineScope,
    chatTitle: String,
    onReply: () -> Unit,
    /** Skok na zprávu, na kterou tahle odpovídá; `null` = neodpovídá na nic. */
    onJumpToQuote: (() -> Unit)?,
    onEdit: () -> Unit,
    onDelete: (MessageActions) -> Unit,
    onForward: () -> Unit,
    onReactors: () -> Unit,
    /** Přepsat do textu / skrýt přepis; `null` = zpráva není záznam nebo se přepis nenabízí. */
    transcript: TranscriptAction?,
    onDismiss: () -> Unit,
) {
    // Upravit a smazat jen tam, kde to server dovolí (`messageActions`): vlastní zprávu jde
    // upravit omezenou dobu, smazat cizí jen správce.
    val actions by produceState<MessageActions?>(null, message.id) { value = state.actions(message.id) }
    val choices by produceState<List<String>?>(null, message.id) {
        value = state.reactionChoices(message.id).filter { customEmojiIdOf(it) == null }.take(MAX_QUICK_REACTIONS)
    }
    Dialog(onDismissRequest = onDismiss, properties = WideDialog) {
        DialogPanel {
            QuoteCard(message, chatTitle)
            Spacer(Modifier.height(20.dp))
            val first = remember { FocusRequester() }
            val shown = choices
            if (!shown.isNullOrEmpty()) {
                LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    shown.forEachIndexed { index, emoji ->
                        val chosen = state.reactionMessage(message).reactions.any { it.emoji == emoji && it.isChosen }
                        Surface(
                            onClick = {
                                scope.launch { state.toggleReaction(message, emoji) }
                                onDismiss()
                            },
                            modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                            shape = ClickableSurfaceDefaults.shape(CircleShape),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = if (chosen) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            ),
                        ) {
                            Text(emoji, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(10.dp))
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.canWrite) {
                    val reply = remember { FocusRequester() }
                    if (shown != null && shown.isEmpty()) LaunchedEffect(Unit) { runCatching { reply.requestFocus() } }
                    Button(onClick = onReply, modifier = Modifier.focusRequester(reply)) {
                        Text(stringResource(Res.string.tv_action_reply))
                    }
                }
                val allowed = actions
                if (allowed?.canEdit == true && message.text.isNotBlank() && state.canEditKeepingFormat(message)) {
                    Button(onClick = onEdit) { Text(stringResource(Res.string.menu_edit)) }
                }
                // Kdo reagoval: jen u zprávy s reakcemi. V kanálu to server neprozradí (dialog
                // to pak řekne), ve skupině a v soukromém chatu ano.
                if (state.reactionMessage(message).reactions.isNotEmpty()) {
                    Button(onClick = onReactors) { Text(stringResource(Res.string.reactions_title)) }
                }
                if (transcript != null) {
                    Button(onClick = transcript.onToggle) {
                        Text(stringResource(if (transcript.shown) Res.string.transcript_hide else Res.string.transcript_show))
                    }
                }
                if (allowed?.canForward == true) {
                    Button(onClick = onForward) { Text(stringResource(Res.string.menu_forward)) }
                }
                if (allowed != null && (allowed.canDeleteForAll || allowed.canDeleteForSelf)) {
                    Button(onClick = { onDelete(allowed) }) { Text(stringResource(Res.string.menu_delete)) }
                }
                if (onJumpToQuote != null) {
                    // Bez reakcí i odpovědi (kanál bez reakcí) by fokus v nabídce nebyl nikde.
                    val showQuote = remember { FocusRequester() }
                    if (shown != null && shown.isEmpty() && !state.canWrite) LaunchedEffect(Unit) { runCatching { showQuote.requestFocus() } }
                    Button(onClick = onJumpToQuote, modifier = Modifier.focusRequester(showQuote)) {
                        Text(stringResource(Res.string.tv_action_show_quote))
                    }
                }
            }
        }
    }
}

/**
 * Odpověď ([replyTo]) nebo nová zpráva (`null`, bez citace; ve vlákně komentářů jde kořeni):
 * citace, pole a Odeslat. Pole a odesílání je [TextInputDialog] (bere ho i odpověď na příběh).
 */
@Composable
private fun ReplyDialog(
    state: ConversationState,
    replyTo: ChatMessage?,
    chatTitle: String,
    /** Úprava vlastní zprávy: pole začíná jejím textem a Odeslat ho uloží. */
    editing: ChatMessage? = null,
    onDismiss: () -> Unit,
) {
    TextInputDialog(
        title = stringResource(
            when {
                editing != null -> Res.string.tv_edit_title
                replyTo != null -> Res.string.tv_reply_title
                else -> Res.string.tv_compose_title
            },
        ),
        header = replyTo?.let { { QuoteCard(it, chatTitle) } },
        initial = editing?.text.orEmpty(),
        hint = stringResource(Res.string.tv_reply_hint),
        sendLabel = stringResource(if (editing != null) Res.string.tv_edit_save else Res.string.tv_reply_send),
        failedText = stringResource(if (editing != null) Res.string.tv_edit_failed else Res.string.tv_send_failed),
        onSend = { text ->
            if (editing != null) {
                if (text == editing.text) Result.success(Unit) else state.edit(editing, text)
            } else {
                state.send(text, replyTo?.id)
            }
        },
        onDismiss = onDismiss,
    )
}

/**
 * Dialog s polem pro text: nadpis, [header] (citace), pole s mikrofonem a tlačítko. Pole dostane
 * fokus hned, takže naskočí systémová klávesnice televize (na Google TV i s diktováním
 * z ovladače); OK na klávesnici rovnou odešle. [onSend] dostane oříznutý text; po úspěchu se
 * dialog zavře, po chybě ukáže [failedText] a zůstane.
 */
@Composable
internal fun TextInputDialog(
    title: String,
    header: (@Composable () -> Unit)?,
    initial: String,
    hint: String,
    sendLabel: String,
    failedText: String,
    onSend: suspend (String) -> Result<Unit>,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // Kurzor na konec předvyplněného textu: s holým řetězcem stál na začátku a dopsat
    // k upravované zprávě slovo chtělo napřed dojet šipkami na konec (ověřeno na emulátoru).
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val text = value.text
    var sending by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val send = {
        if (text.isNotBlank() && !sending) {
            sending = true
            failed = false
            scope.launch {
                onSend(text.trim()).onSuccess { onDismiss() }.onFailure { failed = true }
                sending = false
            }
        }
    }
    val field = remember { FocusRequester() }
    val sendButton = remember { FocusRequester() }
    val mic = remember { FocusRequester() }
    // Nadiktovaný text se PŘIPOJÍ za napsaný (u úpravy za text zprávy), kurzor na konec; fokus
    // zpátky do pole, ať jde rovnou odeslat klávesnicí nebo dopsat.
    val voice = rememberVoiceInput(stringResource(Res.string.tv_compose_voice_prompt)) { spoken ->
        val joined = if (value.text.isBlank()) spoken else value.text.trimEnd() + " " + spoken
        value = TextFieldValue(joined, TextRange(joined.length))
        failed = false
        runCatching { field.requestFocus() }
    }
    LaunchedEffect(Unit) { runCatching { field.requestFocus() } }
    Dialog(onDismissRequest = onDismiss, properties = WideDialog) {
        DialogPanel {
            Text(title, style = MaterialTheme.typography.titleLarge)
            if (header != null) {
                Spacer(Modifier.height(12.dp))
                header()
            }
            Spacer(Modifier.height(20.dp))
            var focused by remember { mutableStateOf(false) }
            val colors = MaterialTheme.colorScheme
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (voice != null) {
                    MicButton(
                        voice,
                        stringResource(Res.string.tv_compose_voice),
                        Modifier.focusRequester(mic).onPreviewKeyEvent { event ->
                            // Z mikrofonu dolů na Odeslat, ne do prázdna vedle pole.
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown) {
                                runCatching { sendButton.requestFocus() }
                                true
                            } else {
                                false
                            }
                        },
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = {
                        value = it
                        failed = false
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { send() }),
                    textStyle = MaterialTheme.typography.titleMedium.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    // Jednořádkové: víceřádkové pole si šipku dolů bere na pohyb kurzoru a z pole se
                    // ovladačem nedalo odejít na Odeslat (ověřeno na emulátoru). I tak se šipka dolů
                    // posílá výslovně — v jednořádkovém poli ji Compose na všech verzích nepustí.
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(field)
                        .onFocusChanged { focused = it.isFocused }
                        .onPreviewKeyEvent { event ->
                            when {
                                event.type != KeyEventType.KeyDown -> false
                                event.key == Key.DirectionDown -> {
                                    runCatching { sendButton.requestFocus() }
                                    true
                                }
                                // Šipku vlevo pole bere na posun kurzoru; na začátku textu z něj
                                // odejde na mikrofon (jako v hledání).
                                event.key == Key.DirectionLeft && voice != null && value.selection.collapsed && value.selection.start == 0 -> {
                                    runCatching { mic.requestFocus() }
                                    true
                                }
                                else -> false
                            }
                        },
                    decorationBox = { inner ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .background(colors.surfaceVariant, RoundedCornerShape(16.dp))
                                .border(if (focused) 3.dp else 1.dp, if (focused) colors.primary else colors.border, RoundedCornerShape(16.dp))
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            // Na střed: minimální výška (56 dp) je víc než řádek s odsazením a text
                            // u horní hrany seděl o 4,5 dp nad středem pole (změřeno na emulátoru).
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (text.isEmpty()) {
                                Text(hint, style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
                            }
                            inner()
                        }
                    },
                )
            }
            if (failed) {
                Spacer(Modifier.height(8.dp))
                Text(failedText, style = MaterialTheme.typography.bodyMedium, color = colors.error)
            }
            Spacer(Modifier.height(20.dp))
            Button(onClick = send, enabled = text.isNotBlank() && !sending, modifier = Modifier.focusRequester(sendButton)) {
                Text(sendLabel)
            }
        }
    }
}

/**
 * Potvrzení smazání: otázka, věta s následkem a tlačítka podle toho, co server dovolí —
 * „Smazat pro všechny" (ve skupině a kanálu jediná možnost) a „Smazat jen pro mě". Album
 * se maže celé (zprávy se stejným `mediaAlbumId` z načtené historie).
 */
@Composable
private fun DeleteDialog(state: ConversationState, message: ChatMessage, actions: MessageActions, scope: CoroutineScope, onDismiss: () -> Unit) {
    val ids = state.albumIds(message)
    var failed by remember { mutableStateOf(false) }
    val delete = { revoke: Boolean ->
        scope.launch {
            state.delete(ids, revoke).onSuccess { onDismiss() }.onFailure { failed = true }
        }
    }
    val cancel = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { cancel.requestFocus() } }
    Dialog(onDismissRequest = onDismiss, properties = WideDialog) {
        DialogPanel {
            Text(stringResource(Res.string.delete_message_title), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(if (actions.canDeleteForAll) Res.string.delete_message_for_all else Res.string.delete_message_for_self),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (failed) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(Res.string.tv_delete_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // Výchozí fokus na Zrušit, ne na smazání: OK zmáčknuté o jednou víc (dialog
                // naskočí pod prstem hned po výběru v nabídce) smazalo zprávu pro všechny —
                // stalo se při ověřování na emulátoru.
                Button(onClick = onDismiss, modifier = Modifier.focusRequester(cancel)) {
                    Text(stringResource(Res.string.common_cancel))
                }
                if (actions.canDeleteForAll) {
                    Button(onClick = { delete(true) }) {
                        Text(stringResource(Res.string.tv_delete_for_all))
                    }
                }
                if (actions.canDeleteForSelf) {
                    Button(onClick = { delete(false) }) {
                        Text(stringResource(Res.string.tv_delete_for_me))
                    }
                }
            }
        }
    }
}

/**
 * Tlačítko pod seznamem zpráv, které otevře psaní nové zprávy. Pod seznamem, ne v něm: je vidět
 * pořád a šipka dolů z nejnovější zprávy na něj skočí. Pole se rovnou nekreslí — na televizi by
 * klávesnice naskočila při každém průchodu fokusu.
 */
@Composable
fun ComposeButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(onClick = onClick, modifier = modifier) {
        Icon(painterResource(Res.drawable.edit_24dp), contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(label)
    }
}

/**
 * Dialog bez výchozí šířky platformy: ta je kolem 440 dp a strop panelu (640 dp) by se neuplatnil
 * — řada rychlých reakcí v nabídce se pak uřízla (ověřeno na emulátoru).
 */
internal val WideDialog = DialogProperties(usePlatformDefaultWidth = false)

/**
 * Plocha dialogu: zaoblená, šířka do 640 dp, v barvě `surfaceContainerHigh` jako `AlertDialog`
 * na telefonu ([TvSurfaces]).
 *
 * **Ne `surfaceVariant`:** na té ploše stojí i nezaostřené `Button` z tv-material (výchozí
 * `surfaceVariant` s průhledností 0,8), takže tlačítka s dialogem splývala a jako tlačítko bylo
 * vidět jen to zaostřené — ostatní vypadala jako holý text na šedé ploše.
 */
@Composable
internal fun DialogPanel(content: @Composable ColumnScope.() -> Unit) {
    // Strop výšky: obrazovka bez bezpečných okrajů nahoře a dole (na TV 540 − 2 × 28 = 484 dp).
    // Seznam v dialogu (přeposlání, kdo reagoval) má `weight(1f, fill = false)` a zkrátí se,
    // kolik je potřeba; pevný strop seznamu nestačil, protože s písmem systému roste i nadpis,
    // citace a pole nad ním (při písmu 1,3 měl dialog přeposlání 493 dp, změřeno na emulátoru).
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp - SAFE_VERTICAL * 2
    Column(
        Modifier
            .widthIn(min = 420.dp, max = 640.dp)
            .heightIn(max = maxHeight)
            .clip(RoundedCornerShape(28.dp))
            .background(TvColors.surfaces.containerHigh)
            .padding(28.dp),
        content = content,
    )
}

/**
 * Obsah citace: ikona uvozovek a jméno citovaného, pod nimi první řádek textu (nebo popis obsahu).
 * Bez svislého proužku — ten je jazyk M2 a telefon ho dávno nahradil tónovanou plochou
 * (docs/poznatky/konverzace-zobrazeni.md, „Odpověď je karta ze dvou částí"). Plochu si dává
 * volající: v bublině horní díl karty odpovědi ([QuotedCard]), v dialogu samostatná kartička
 * ([QuoteCard]). Barvy jsou `onTertiaryContainer` na `tertiaryContainer` — dvojice, kterou M3
 * garantuje; `tertiary` na `tertiaryContainer` kontrast nezaručuje (CLAUDE.md, „Akcent na
 * tónované ploše").
 */
@Composable
fun QuoteContent(message: ChatMessage, chatTitle: String, snippet: String? = null) {
    // Autor a řádek citace: pravidla `quoteAuthor` a `quoteLine` z :client:ui-model (jako telefon
    // a hodinky); [snippet] je úryvek, který odpovídající vybral (`replyQuote` odpovědi).
    val sender = message.quoteAuthor(chatTitle).resolve()
    val color = MaterialTheme.colorScheme.onTertiaryContainer
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Ikona vždy před jménem, jako na telefonu: říká, k čemu se obsah vztahuje.
            Icon(painterResource(Res.drawable.format_quote_24dp), contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(sender, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // Jeden řádek jako na telefonu a hodinkách: úryvek, jinak popis přílohy, spoiler
        // zamaskovaný; smazaná citovaná zpráva řádek nemá (vše řekne jméno).
        message.quoteLine(snippet)?.let { line ->
            Spacer(Modifier.height(2.dp))
            Text(line.resolve(), style = MaterialTheme.typography.bodyMedium, color = color.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Citace jako samostatná tónovaná kartička — v nabídce nad zprávou a v dialogu odpovědi. */
@Composable
fun QuoteCard(message: ChatMessage, chatTitle: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) { QuoteContent(message, chatTitle) }
}

/**
 * Reakce pod zprávou na ploše konverzace: sdílený čip z `:client:ui-components` (kolečko
 * s emoji, počet jako odznak až od dvou, vlastní reakce kroužkem a odznakem v `primary`, výplň
 * neutrální), jako na telefonu. Dřív pilulka s plnou `primary` pro vlastní reakci — stavěná do
 * bubliny; na ploše a vedle barevných emoji byla zbytečně hlučná. Vlastní emoji jako obrázek
 * ([ReactionEmoji]). Řádky se zalomí, když se nevejdou; čipy nejsou zaostřitelné (detail je
 * v nabídce nad zprávou).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReactionChips(reactions: List<MessageReaction>, modifier: Modifier = Modifier) {
    if (reactions.isEmpty()) return
    val emojiColor = MaterialTheme.colorScheme.onSurface
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        reactions.forEach { reaction ->
            key(reaction.emoji) {
                ReactionChip(
                    count = reaction.count,
                    chosen = reaction.isChosen,
                    onClick = null,
                    countStyle = MaterialTheme.typography.labelMedium.tabular(),
                    metrics = TV_REACTION_CHIP,
                    // Zkráceně, jako dřív vlastní pilulka televize („4,7 tis.").
                    countText = compactCountText(reaction.count),
                ) {
                    // Jednobarevné vlastní emoji se tónuje barvou popředí čipu.
                    CompositionLocalProvider(LocalContentColor provides emojiColor) {
                        ReactionEmoji(reaction.emoji, TV_REACTION_CHIP.emojiStyle)
                    }
                }
            }
        }
    }
}

/** Čip reakce na televizi: větší než na telefonu (30 dp), čte se ze tří metrů. */
private val TV_REACTION_CHIP = ReactionChipMetrics(
    chip = 40.dp,
    badgeRoom = 9.dp,
    selectedRing = 2.dp,
    badgeHorizontalPadding = 6.dp,
    badgeVerticalPadding = 1.dp,
    emojiSize = 20.sp,
)

/** Kolik rychlých reakcí nabídka ukáže; víc se do řady na televizi nevejde. */
internal const val MAX_QUICK_REACTIONS = 7

