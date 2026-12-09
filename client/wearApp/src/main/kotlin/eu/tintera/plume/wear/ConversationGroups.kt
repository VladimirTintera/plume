package eu.tintera.plume.wear

import eu.tintera.plume.ui.model.BotButtonRef
import eu.tintera.plume.core.telegram.ChatKind
import org.jetbrains.compose.resources.StringResource
import eu.tintera.plume.core.telegram.SpeechTranscript
import eu.tintera.plume.core.telegram.BotButton
import eu.tintera.plume.core.telegram.title
import eu.tintera.plume.core.telegram.ChatMessage

/** Hlavička konverzace: název a fotka chatu, jako v seznamu chatů. */
internal data class ChatHeader(
    val chatId: Long,
    val title: String,
    val avatarFileId: Int?,
    /** Druh chatu — tvar avataru jako v seznamu chatů. */
    val kind: ChatKind,
    /** Uložené zprávy — místo fotky jejich ikona. */
    val savedMessages: Boolean,
)

/** Pohyb v historii: dočítání starších zpráv a na kterou zprávu už seznam sjel. */
internal data class HistoryScroll(
    /** Dočítání starší historie právě běží. */
    val loadingOlder: Boolean,
    /** Seznam je u začátku — dočíst starší zprávy. */
    val onNearTop: () -> Unit,
    /** Nejnovější zpráva, na kterou už seznam sjel; `null` = ještě nikam (otevření konverzace). */
    val scrolledToId: Long?,
    val onScrolledTo: (Long?) -> Unit,
    /** Zprávy na displeji po chvíli klidu (klíče položek) — hlášení přečtení. */
    val onViewed: (Set<Long>) -> Unit,
)

/** Hlasovky v konverzaci: přehrávač, přepisy z hodinek a co s nimi jde udělat. */
internal data class VoiceNotes(
    val playback: VoicePlayback,
    /** Přepisy z hodinek (telefon, hodinky) podle id zprávy; přebíjí ten ze serveru ve zprávě. */
    val transcripts: Map<Long, SpeechTranscript>,
    /** Proč nevyšel nepovedený přepis v [transcripts]. */
    val transcribeFailures: Map<Long, TranscribeFailure>,
    val onPlay: (ChatMessage) -> Unit,
    val onTranscribe: (messageId: Long) -> Unit,
)

/** Hlasovka jedné zprávy v bublině: hraje-li, její přepis a co s ní jde udělat. */
internal data class VoiceNoteState(
    val playing: Boolean,
    val playback: VoicePlayback,
    val transcript: SpeechTranscript?,
    val transcribeFailure: TranscribeFailure?,
    val onPlay: () -> Unit,
    val onTranscribe: () -> Unit,
)

/**
 * Čím na konverzaci odpovědět: text (tlačítko dole), hlasovka, samolepka a poloha. `null` = do
 * chatu tohle poslat nejde (`canWriteTo` a `contentAccessOf` z `core`, jako na telefonu);
 * [readOnlyNote] říká proč, místo tlačítek.
 */
internal data class ReplyActions(
    val onReply: (() -> Unit)?,
    val onRecord: (() -> Unit)?,
    val onSticker: (() -> Unit)?,
    val onLocation: (() -> Unit)?,
    val readOnlyNote: StringResource? = null,
)

/** Akce odpovědi podle práv chatu: co do chatu poslat nejde, se nenabídne (`canWriteTo`, `contentAccessOf`). */
internal fun replyActions(
    model: ConversationViewModel,
    onReply: () -> Unit,
    onRecord: () -> Unit,
    onSticker: () -> Unit,
    onLocation: () -> Unit,
) = ReplyActions(
    onReply = onReply.takeIf { model.canWrite },
    onRecord = onRecord.takeIf { model.canWrite && model.content.voiceNotes },
    onSticker = onSticker.takeIf { model.canWrite && model.content.stickers },
    onLocation = onLocation.takeIf { model.canWrite },
    readOnlyNote = model.readOnlyNote,
)

/** Tlačítka bota pod zprávami: které čeká na odpověď, co bot odpověděl a ťuknutí na ně. */
internal data class BotKeyboardState(
    /** Tlačítko, u kterého se čeká na odpověď — naráz jen jedno v konverzaci (`BotCallbacks`). */
    val pressing: BotButtonRef?,
    /** Odpověď bota jako poznámka pod konverzací. */
    val note: String?,
    val onPress: (ChatMessage, row: Int, column: Int, BotButton) -> Unit,
)
