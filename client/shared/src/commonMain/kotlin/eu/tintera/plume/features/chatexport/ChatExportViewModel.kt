package eu.tintera.plume.features.chatexport

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.AccountRepository
import eu.tintera.plume.core.telegram.ChatInfo
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.asTimeOfDay
import eu.tintera.plume.core.ui.name
import eu.tintera.plume.core.ui.resolveNow
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.chat_export_failed
import eu.tintera.plume.resources.chat_export_html_edited
import eu.tintera.plume.resources.chat_export_html_forwarded
import eu.tintera.plume.resources.chat_export_html_language
import eu.tintera.plume.resources.chat_export_html_reply
import eu.tintera.plume.resources.chat_export_html_skipped
import eu.tintera.plume.resources.chat_export_html_subtitle
import eu.tintera.plume.resources.chat_export_messages
import eu.tintera.plume.resources.clear_history_period_range
import eu.tintera.plume.resources.date_day_month_year
import eu.tintera.plume.resources.saved_messages
import eu.tintera.plume.resources.summary_me
import eu.tintera.plume.ui.model.describeText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.use
import kotlin.time.Clock
import kotlin.time.Instant

/** Proč chat exportovat nejde. */
enum class ExportBlock { ProtectedContent, SecretChat }

enum class ExportPhase { Ready, Walking, Packing, Done, Failed }

/** Období exportu, oba dny včetně, jako MÍSTNÍ data; v exportu `null` = celá historie. */
@Immutable
data class ExportRange(val first: LocalDate, val last: LocalDate)

/** Hotový archiv v dočasné složce; uloží ho „Uložit jako…" (nebo sdílení na iOS). */
@Immutable
data class ExportResult(val path: String, val fileName: String, val sizeBytes: Long)

@Immutable
data class ChatExportState(
    /** Dokud se nenačtou údaje o chatu, `null`; pak jestli export jde. */
    val block: ExportBlock? = null,
    val infoLoaded: Boolean = false,
    val includePhotos: Boolean = true,
    /** Jen zprávy z těchto dnů; `null` = celá historie. */
    val range: ExportRange? = null,
    val phase: ExportPhase = ExportPhase.Ready,
    /** Kolik zpráv prošlo do exportu. */
    val messages: Int = 0,
    /** Kolik fotek je v archivu. */
    val photos: Int = 0,
    /** Zprávy, které se exportovat nesmějí (`canBeSaved`, mizející). */
    val skipped: Int = 0,
    val result: ExportResult? = null,
    val failure: UiText? = null,
)

/**
 * **Export chatu** (`ChatExportRoute`): celá historie do archivu ZIP s `chat.html` ke čtení,
 * `result.json` ve tvaru exportu Telegram Desktopu a fotkami ve složce `photos/`.
 *
 * - **Historie se prochází od nejnovější** (`history` po stránkách, smí na server) až do prázdné
 *   stránky. Zprávy se drží v paměti jako [ExportMessage] — oba soubory je chtějí od nejstarší.
 * - **Období ([ExportRange])** začne první zprávou po jeho konci (`firstMessageFrom`, jako skok
 *   na datum), takže se novější historie neprochází, a skončí stránkou, která sahá před jeho
 *   začátek. Dny jsou místní: od půlnoci prvního do půlnoci po posledním.
 * - **Co se vynášet nesmí, se vynechá**: chat s ochranou obsahu nejde vůbec (stejně jako se z něj
 *   nesmí kopírovat), tajný chat taky ne, a ze zbytku zprávy bez `canBeSaved` a mizející média.
 *   Kolik jich chybí, řekne obrazovka i hlavička HTML.
 * - **Fotky se stahují po jedné** během průchodu (největší varianta), s limitem na fotku; co
 *   nedoběhne, zůstane v exportu jen popsané.
 * - **Pracovní složka je v dočasném adresáři** a maže se při zrušení, novém exportu i zániku
 *   ViewModelu — archiv tam žije jen do uložení.
 */
class ChatExportViewModel(
    val chatId: Long,
    private val repository: ConversationRepository,
    private val files: FileRepository,
    private val accounts: AccountRepository,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
    private val workRoot: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / WORK_DIR,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val zone: TimeZone = TimeZone.currentSystemDefault(),
    private val now: () -> Long = { Clock.System.now().epochSeconds },
    /** Překlad textů do souborů, v jazyce platném teď; testy ho podstrčí (prostředky na JVM nečtou). */
    private val resolve: suspend (UiText) -> String = { it.resolveNow() },
) : ViewModel() {

    private val logger = Logger.withTag("ChatExport")

    private val _state = MutableStateFlow(ChatExportState())
    val state: StateFlow<ChatExportState> = _state.asStateFlow()

    private var info: ChatInfo? = null
    private var job: Job? = null

    init {
        viewModelScope.launch {
            val loaded = repository.chatInfo(chatId).onFailure { logger.w(it) { "Údaje o chatu $chatId nejdou načíst." } }.getOrNull()
            info = loaded
            _state.update {
                it.copy(
                    infoLoaded = true,
                    block = when {
                        loaded?.protectsContent == true -> ExportBlock.ProtectedContent
                        loaded?.isSecret == true -> ExportBlock.SecretChat
                        else -> null
                    },
                )
            }
        }
    }

    fun setIncludePhotos(include: Boolean) {
        if (editable) _state.update { it.copy(includePhotos = include) }
    }

    /** Období exportu; `null` = celá historie. Hotový archiv zůstává, nový vznikne až dalším exportem. */
    fun setRange(range: ExportRange?) {
        if (editable) _state.update { it.copy(range = range?.let { r -> if (r.last < r.first) ExportRange(r.last, r.first) else r }) }
    }

    private val editable: Boolean
        get() = _state.value.phase.let { it == ExportPhase.Ready || it == ExportPhase.Done || it == ExportPhase.Failed }

    fun start() {
        val current = _state.value
        if (!current.infoLoaded || current.block != null || current.phase == ExportPhase.Walking || current.phase == ExportPhase.Packing) return
        job?.cancel()
        _state.update { it.copy(phase = ExportPhase.Walking, messages = 0, photos = 0, skipped = 0, result = null, failure = null) }
        job = viewModelScope.launch {
            runCatching { export(current.includePhotos, current.range) }
                .onSuccess { result -> _state.update { it.copy(phase = ExportPhase.Done, result = result) } }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    logger.w(error) { "Export chatu $chatId selhal." }
                    withContext(NonCancellable + io) { cleanUp() }
                    _state.update { it.copy(phase = ExportPhase.Failed, failure = UiText(Res.string.chat_export_failed)) }
                }
        }
    }

    /** Zruší běžící export a smaže, co stihl vyrobit. */
    fun cancel() {
        job?.cancel()
        job = null
        _state.update { it.copy(phase = ExportPhase.Ready, result = null) }
        viewModelScope.launch(io) { cleanUp() }
    }

    override fun onCleared() {
        job?.cancel()
        runCatching { cleanUp() }
    }

    private suspend fun export(includePhotos: Boolean, range: ExportRange?): ExportResult {
        val chat = info ?: repository.chatInfo(chatId).getOrThrow().also { info = it }
        val account = accounts.account.first()
        val me = account?.displayName?.takeIf { it.isNotBlank() } ?: resolve(UiText(Res.string.summary_me))
        val work = withContext(io) {
            cleanUp()
            val dir = workRoot / "chat-$chatId-${now()}"
            fileSystem.createDirectories(dir / PHOTOS_DIR)
            dir
        }

        val collected = ArrayList<ExportMessage>()
        val bounds = range?.let { it.first.atStartOfDayIn(zone).epochSeconds.toInt() until it.last.plus(DatePeriod(days = 1)).atStartOfDayIn(zone).epochSeconds.toInt() }
        // S obdobím od první zprávy po jeho konci; žádná taková není = od nejnovější.
        var from = bounds?.let { repository.firstMessageFrom(chatId, it.last + 1).getOrThrow() } ?: 0L
        while (true) {
            val page = repository.history(chatId, fromMessageId = from, limit = PAGE).getOrThrow()
            // Stránka může začínat zprávou `from` (TDLib ji vrací jen někdy); konec je, když nic nového.
            val fresh = page.filter { from == 0L || it.id < from }
            if (fresh.isEmpty()) break
            for (message in fresh) {
                if (bounds != null && message.timestamp !in bounds) continue
                if (!message.canBeSaved || message.selfDestructType != null) {
                    _state.update { it.copy(skipped = it.skipped + 1) }
                    continue
                }
                collected += prepare(message, chat, me, account?.id, work, includePhotos)
                _state.update { it.copy(messages = collected.size) }
            }
            // Stránka sahá před začátek období: starší historie už do exportu nepatří.
            if (bounds != null && fresh.minOf { it.timestamp } < bounds.first) break
            from = fresh.minOf { it.id }
        }

        _state.update { it.copy(phase = ExportPhase.Packing) }
        val chronological = collected.sortedWith(compareBy({ it.date }, { it.id }))
        // Uložené zprávy mají v TDLib za název jméno účtu; export je pojmenuje jako hlavička konverzace.
        val title = if (chat.isSavedMessages) resolve(UiText(Res.string.saved_messages)) else chat.title
        val exportChat = ExportChat(chat.id, title, chat.exportType())
        val texts = htmlTexts(title, chronological.size, _state.value.skipped, range)
        val dayHeadings = dayHeadings(chronological)
        val times = chronological.associate { it.id to it.date.asTimeOfDay(zone) }
        val fileName = archiveName(title, now(), zone, range)
        return withContext(io) {
            fileSystem.sink(work / JSON_FILE).buffer().use { sink ->
                sink.writeUtf8(exportJsonHeader(exportChat))
                chronological.forEachIndexed { index, message ->
                    if (index > 0) sink.writeUtf8(",\n")
                    sink.writeUtf8(messageJson(message, zone))
                }
                sink.writeUtf8(EXPORT_JSON_FOOTER)
            }
            fileSystem.sink(work / HTML_FILE).buffer().use { sink ->
                sink.writeUtf8(exportHtmlHeader(texts))
                chronological.forEach { message ->
                    sink.writeUtf8(messageHtml(message, texts, times.getValue(message.id), dayHeadings[message.id]))
                }
                sink.writeUtf8(EXPORT_HTML_FOOTER)
            }
            val archive = work / fileName
            ZipWriter(fileSystem, archive, Clock.System.now().toLocalDateTime(zone)).use { zip ->
                zip.add(HTML_FILE, work / HTML_FILE, compress = true)
                zip.add(JSON_FILE, work / JSON_FILE, compress = true)
                chronological.mapNotNull { it.photo?.path }.forEach { path -> zip.add(path, work / path, compress = false) }
            }
            ExportResult(archive.toString(), fileName, fileSystem.metadata(archive).size ?: 0L)
        }
    }

    private suspend fun prepare(message: ChatMessage, chat: ChatInfo, me: String, myUserId: Long?, work: Path, includePhotos: Boolean): ExportMessage {
        val from = when {
            message.isOutgoing -> me
            else -> message.senderName ?: chat.title
        }
        val description = message.description?.let { resolve(it) }
        val media = message.media
        val label = media
            ?.takeUnless { it is MessageMedia.AnimatedEmoji || it is MessageMedia.Dice }
            ?.describeText()
            ?.let { resolve(it) }
            ?.takeIf { it.isNotBlank() }
        val photo = (media as? MessageMedia.Photo)?.let { photo ->
            val path = if (includePhotos) downloadPhoto(photo, message, work) else null
            ExportPhoto(path, photo.width, photo.height)
        }
        return message.toExportMessage(from = from, description = description, mediaLabel = label, photo = photo, myUserId = myUserId)
    }

    /** Stáhne největší variantu fotky a zkopíruje ji do pracovní složky; `null`, když to nejde. */
    private suspend fun downloadPhoto(photo: MessageMedia.Photo, message: ChatMessage, work: Path): String? {
        val state = withTimeoutOrNull(PHOTO_TIMEOUT_MS) {
            files.file(photo.fullFileId).first { it is FileState.Ready || it is FileState.Failed }
        }
        val source = (state as? FileState.Ready)?.path ?: run {
            logger.w { "Fotka ${photo.fullFileId} zprávy ${message.id} se nestáhla: $state" }
            return null
        }
        val relative = exportPhotoPath(serverMessageId(message.id), message.timestamp, zone)
        return withContext(io) {
            runCatching { fileSystem.copy(source.toPath(), work / relative) }
                .onFailure { logger.w(it) { "Fotku $source nejde zkopírovat do exportu." } }
                .getOrNull()
                ?.let { relative }
        }?.also { _state.update { it.copy(photos = it.photos + 1) } }
    }

    private suspend fun htmlTexts(title: String, messages: Int, skipped: Int, range: ExportRange?): ExportHtmlTexts {
        val today = now().toInt().let { seconds -> dayText(seconds) }
        val count = resolve(UiText(Res.plurals.chat_export_messages, messages, messages))
        val period = when {
            range == null -> ""
            range.first == range.last -> " · " + dayText(range.first)
            else -> " · " + resolve(UiText(Res.string.clear_history_period_range, dayText(range.first), dayText(range.last)))
        }
        return ExportHtmlTexts(
            title = title,
            subtitle = resolve(UiText(Res.string.chat_export_html_subtitle, today, count)) + period,
            edited = resolve(UiText(Res.string.chat_export_html_edited)),
            forwardedFrom = resolve(UiText(Res.string.chat_export_html_forwarded)),
            replyTo = resolve(UiText(Res.string.chat_export_html_reply)),
            skippedNote = if (skipped > 0) resolve(UiText(Res.plurals.chat_export_html_skipped, skipped, skipped)) else null,
            language = resolve(UiText(Res.string.chat_export_html_language)),
        )
    }

    /** Předěl dne u první zprávy každého dne (místní datum). */
    private suspend fun dayHeadings(messages: List<ExportMessage>): Map<Long, String> {
        val result = HashMap<Long, String>()
        var previous: LocalDate? = null
        for (message in messages) {
            val date = Instant.fromEpochSeconds(message.date.toLong()).toLocalDateTime(zone).date
            if (date != previous) result[message.id] = dayText(message.date)
            previous = date
        }
        return result
    }

    private suspend fun dayText(seconds: Int): String = dayText(Instant.fromEpochSeconds(seconds.toLong()).toLocalDateTime(zone).date)

    private suspend fun dayText(date: LocalDate): String =
        resolve(UiText(Res.string.date_day_month_year, date.day, UiText(date.month.name()), date.year))

    private fun cleanUp() {
        runCatching { if (fileSystem.exists(workRoot)) fileSystem.deleteRecursively(workRoot) }
            .onFailure { logger.w(it) { "Pracovní složku exportu nejde smazat." } }
    }

    private companion object {
        const val WORK_DIR = "chat-export"
        const val PHOTOS_DIR = "photos"
        const val JSON_FILE = "result.json"
        const val HTML_FILE = "chat.html"
        const val PAGE = 100
        const val PHOTO_TIMEOUT_MS = 60_000L
    }
}

private fun ChatInfo.exportType(): ExportChatType = when {
    isSavedMessages -> ExportChatType.Saved
    isChannel -> ExportChatType.Channel
    isGroup -> ExportChatType.Group
    else -> ExportChatType.Personal
}

/**
 * Jméno archivu: název chatu bez znaků, které systémy souborů nesnesou, a datum exportu —
 * `Jana Nováková 2026-11-29.zip`, s obdobím [range] jeho dny (`… 2026-11-01 - 2026-11-29.zip`).
 * Bez „Plume" na začátku: u testovacích chatů „Plume test…" by se zdvojilo a jméno aplikace
 * v souboru nikomu nepomůže.
 */
internal fun archiveName(title: String, nowSeconds: Long, zone: TimeZone, range: ExportRange? = null): String {
    val date = range?.let { if (it.first == it.last) "${it.first}" else "${it.first} - ${it.last}" }
        ?: exportDate(nowSeconds.toInt(), zone).substringBefore('T')
    val safe = title.map { char -> if (char in FORBIDDEN || char.code < 32) ' ' else char }.joinToString("")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(MAX_TITLE)
        .ifBlank { "Chat" }
    return "$safe $date.zip"
}

private const val FORBIDDEN = "\\/:*?\"<>|"
private const val MAX_TITLE = 80
