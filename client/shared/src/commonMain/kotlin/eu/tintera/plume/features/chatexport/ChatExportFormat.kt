package eu.tintera.plume.features.chatexport

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType
import eu.tintera.plume.core.telegram.MessageMedia
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.time.Instant

/*
 * Export chatu: `result.json` ve tvaru exportu z Telegram Desktopu (jeden chat) a `chat.html`
 * ke čtení v prohlížeči. Tady jsou jen čisté převody bez TDLib a bez souborů, ať jdou testovat;
 * průchod historií, stahování fotek a ZIP dělá `ChatExportViewModel`.
 */

/** Druh chatu, jak ho jmenuje export Telegram Desktopu (`type` v kořeni `result.json`). */
enum class ExportChatType(val json: String) {
    Personal("personal_chat"),
    Group("private_group"),
    Channel("private_channel"),
    Saved("saved_messages"),
}

data class ExportChat(val id: Long, val name: String, val type: ExportChatType)

/** Fotka v exportu: cesta uvnitř archivu, nebo `null`, když se stáhnout nepodařilo. */
data class ExportPhoto(val path: String?, val width: Int, val height: Int)

/**
 * Zpráva připravená k zápisu. Vzniká z [ChatMessage] ([toExportMessage]) až s jmény a přeloženými
 * popisy — zápis už nic nedohledává.
 */
data class ExportMessage(
    val id: Long,
    val isService: Boolean,
    val date: Int,
    val editDate: Int,
    val from: String,
    val fromId: String,
    val isOutgoing: Boolean,
    val forwardedFrom: String?,
    val replyToMessageId: Long?,
    val viaBot: String?,
    val author: String?,
    val text: String,
    val entities: List<MessageEntity>,
    /** Popis obsahu („Hlasová zpráva", „Anketa: …"), když zpráva nese něco jiného než text. */
    val mediaLabel: String?,
    val media: MessageMedia?,
    val photo: ExportPhoto?,
    val reactions: List<Pair<String, Int>>,
)

/**
 * Převod zprávy. [from] je jméno odesílatele, jak ho export ukáže (vlastní jméno u odchozích,
 * název chatu v soukromém chatu a kanálu), [description] přeložený popis obsahu a [photo] fotka
 * v archivu.
 */
fun ChatMessage.toExportMessage(
    from: String,
    description: String?,
    mediaLabel: String?,
    photo: ExportPhoto?,
    /** Id přihlášeného účtu: vlastní zprávy (i servisní, kde TDLib dá za odesílatele chat) nesou jeho. */
    myUserId: Long? = null,
): ExportMessage = ExportMessage(
    id = serverMessageId(id),
    isService = isService,
    date = timestamp,
    editDate = editDate,
    from = from,
    fromId = peerJsonId(if (isOutgoing && myUserId != null) myUserId else senderId),
    isOutgoing = isOutgoing,
    forwardedFrom = forwardOrigin?.name,
    replyToMessageId = replyToMessageId?.let(::serverMessageId),
    viaBot = viaBot,
    author = authorSignature,
    // Popisná zpráva (anketa, servisní oznámení) nemá vlastní text, jen náš popis.
    text = text.ifBlank { description.orEmpty() },
    entities = if (text.isBlank()) emptyList() else entities,
    mediaLabel = mediaLabel,
    media = media,
    photo = photo,
    reactions = reactions.filter { it.count > 0 }.map { it.emoji to it.count },
)

/**
 * Id odesílatele po vzoru Telegram Desktopu: `user<id>` u lidí a botů, `channel<id>` u supergroupy
 * a kanálu (bez předpony -100), `chat<id>` u základní skupiny. TDLib dává chatům záporná id.
 */
fun peerJsonId(id: Long): String = when {
    id > 0 -> "user$id"
    id <= -1_000_000_000_000L -> "channel${-id - 1_000_000_000_000L}"
    else -> "chat${-id}"
}

/**
 * Číslo zprávy, jak ho zná server a Telegram Desktop (1, 2, 3…). TDLib ho u zpráv ze serveru
 * posouvá o 20 bitů (`1048576` = zpráva 1); místní zprávy (neodeslané) posun nemají a zůstanou,
 * jak jsou — ve výpisu jsou vzácné a s ničím se nepotkají.
 */
fun serverMessageId(id: Long): Long = if (id > 0 && id % SERVER_ID_SHIFT == 0L) id / SERVER_ID_SHIFT else id

private const val SERVER_ID_SHIFT = 1L shl 20

/** Id chatu v kořeni `result.json`: Telegram Desktop ho píše bez předpon a bez znaménka. */
fun chatJsonId(id: Long): Long = when {
    id > 0 -> id
    id <= -1_000_000_000_000L -> -id - 1_000_000_000_000L
    else -> -id
}

/** Datum jako v exportu Desktopu: místní čas bez pásma, `2026-11-29T14:05:00`. */
fun exportDate(unixSeconds: Int, zone: TimeZone): String {
    val time = Instant.fromEpochSeconds(unixSeconds.toLong()).toLocalDateTime(zone)
    fun two(value: Int) = value.toString().padStart(2, '0')
    return "${time.year}-${two(time.month.ordinal + 1)}-${two(time.day)}T${two(time.hour)}:${two(time.minute)}:${two(time.second)}"
}

/** Jméno fotky v archivu po vzoru Desktopu: `photos/photo_12@29-11-2026_14-05-00.jpg`. */
fun exportPhotoPath(messageId: Long, unixSeconds: Int, zone: TimeZone): String {
    val time = Instant.fromEpochSeconds(unixSeconds.toLong()).toLocalDateTime(zone)
    fun two(value: Int) = value.toString().padStart(2, '0')
    return "photos/photo_${messageId}@${two(time.day)}-${two(time.month.ordinal + 1)}-${time.year}_${two(time.hour)}-${two(time.minute)}-${two(time.second)}.jpg"
}

/** Kus textu se stejnou sadou entit — HTML je vnoří, JSON z nich vezme tu nejvýstižnější. */
data class TextRun(val text: String, val entities: List<MessageEntityType>)

/**
 * Rozdělí text podle hranic entit. Entity se smějí překrývat i vnořovat (tučný odkaz), takže
 * každý kus nese všechny, které ho pokrývají, v pořadí, v jakém začaly. Offsety jsou v UTF-16
 * jednotkách jako u TDLib i Kotlinu; entita přes konec textu se ořízne.
 */
fun textRuns(text: String, entities: List<MessageEntity>): List<TextRun> {
    if (text.isEmpty()) return emptyList()
    val valid = entities
        .map { it.copy(offset = it.offset.coerceIn(0, text.length), length = it.length.coerceAtLeast(0)) }
        .filter { it.length > 0 && it.offset < text.length }
    val cuts = (valid.flatMap { listOf(it.offset, minOf(it.offset + it.length, text.length)) } + 0 + text.length)
        .distinct()
        .sorted()
    return cuts.zipWithNext().mapNotNull { (start, end) ->
        if (start >= end) return@mapNotNull null
        val covering = valid.filter { it.offset <= start && it.offset + it.length >= end }.sortedBy { it.offset }
        TextRun(text.substring(start, end), covering.map { it.type })
    }
}

private val json = Json { prettyPrint = true }

/** Hlavička `result.json` až po otevřené pole zpráv; zprávy jdou za ní po jedné ([messageJson]). */
fun exportJsonHeader(chat: ExportChat): String =
    "{\n \"name\": ${JsonPrimitive(chat.name)},\n \"type\": \"${chat.type.json}\",\n \"id\": ${chatJsonId(chat.id)},\n \"messages\": [\n"

const val EXPORT_JSON_FOOTER: String = "\n ]\n}\n"

/** Text, kterým Desktop označí soubor, který v exportu není. */
const val FILE_NOT_INCLUDED: String = "(File not included. Change data exporting settings to download.)"

/** Jedna zpráva jako objekt pole `messages` (bez čárky mezi zprávami — tu přidá volající). */
fun messageJson(message: ExportMessage, zone: TimeZone): String =
    json.encodeToString(JsonElement.serializer(), messageJsonObject(message, zone))

internal fun messageJsonObject(message: ExportMessage, zone: TimeZone): JsonObject = buildJsonObject {
    put("id", message.id)
    put("type", if (message.isService) "service" else "message")
    put("date", exportDate(message.date, zone))
    put("date_unixtime", message.date.toString())
    if (message.editDate > 0) {
        put("edited", exportDate(message.editDate, zone))
        put("edited_unixtime", message.editDate.toString())
    }
    if (message.isService) {
        put("actor", message.from)
        put("actor_id", message.fromId)
    } else {
        put("from", message.from)
        put("from_id", message.fromId)
    }
    message.author?.let { put("author", it) }
    message.forwardedFrom?.let { put("forwarded_from", it) }
    message.replyToMessageId?.let { put("reply_to_message_id", it) }
    message.viaBot?.let { put("via_bot", "@$it") }
    putMedia(message)
    val runs = textRuns(message.text, message.entities)
    val textEntities = runs.map { runJson(it) }
    // Desktop píše prostý text jako řetězec, formátovaný jako pole řetězců a objektů.
    if (runs.all { primaryType(it) == null }) {
        put("text", message.text)
    } else {
        put("text", JsonArray(runs.map { run -> if (primaryType(run) == null) JsonPrimitive(run.text) else runJson(run) }))
    }
    put("text_entities", JsonArray(textEntities))
    if (message.reactions.isNotEmpty()) {
        putJsonArray("reactions") {
            message.reactions.forEach { (emoji, count) ->
                add(
                    buildJsonObject {
                        // Vlastní emoji (`customEmojiReaction`) Desktop vede jako „custom_emoji"; my klíč
                        // reakce nerozlišujeme jinak než podle tvaru, proto jen obyčejná emoji.
                        put("type", "emoji")
                        put("count", count)
                        put("emoji", emoji)
                    },
                )
            }
        }
    }
}

private fun kotlinx.serialization.json.JsonObjectBuilder.putMedia(message: ExportMessage) {
    when (val media = message.media) {
        is MessageMedia.Photo -> {
            put("photo", message.photo?.path ?: FILE_NOT_INCLUDED)
            put("width", media.width)
            put("height", media.height)
        }
        is MessageMedia.Video -> {
            put("file", FILE_NOT_INCLUDED)
            put("media_type", "video_file")
            if (media.mimeType.isNotBlank()) put("mime_type", media.mimeType)
            put("duration_seconds", media.durationSeconds)
            put("width", media.width)
            put("height", media.height)
        }
        is MessageMedia.Animation -> {
            put("file", FILE_NOT_INCLUDED)
            put("media_type", "animation")
            put("width", media.width)
            put("height", media.height)
        }
        is MessageMedia.VideoNote -> {
            put("file", FILE_NOT_INCLUDED)
            put("media_type", "video_message")
            put("duration_seconds", media.durationSeconds)
        }
        is MessageMedia.VoiceNote -> {
            put("file", FILE_NOT_INCLUDED)
            put("media_type", "voice_message")
            put("duration_seconds", media.durationSeconds)
        }
        is MessageMedia.Audio -> {
            put("file", FILE_NOT_INCLUDED)
            put("file_name", media.fileName)
            put("media_type", "audio_file")
            media.performer?.let { put("performer", it) }
            put("title", media.title)
            put("mime_type", media.mimeType)
            put("duration_seconds", media.durationSeconds)
        }
        is MessageMedia.Document -> {
            put("file", FILE_NOT_INCLUDED)
            put("file_name", media.fileName)
            put("mime_type", media.mimeType)
        }
        is MessageMedia.Sticker -> {
            put("file", FILE_NOT_INCLUDED)
            put("media_type", "sticker")
            put("sticker_emoji", media.emoji)
            put("width", media.width)
            put("height", media.height)
        }
        is MessageMedia.Location -> put(
            "location_information",
            buildJsonObject {
                put("latitude", media.latitude)
                put("longitude", media.longitude)
            },
        )
        is MessageMedia.Contact -> put(
            "contact_information",
            buildJsonObject {
                put("first_name", media.name)
                put("phone_number", media.phone)
            },
        )
        else -> Unit
    }
}

/** Typ kusu textu pro JSON; `null` = prostý text. Odkaz a zmínka mají přednost před řezem písma. */
private fun primaryType(run: TextRun): MessageEntityType? =
    run.entities.firstOrNull { it is MessageEntityType.Link || it is MessageEntityType.Mention || it is MessageEntityType.MentionUser }
        ?: run.entities.firstOrNull { it !is MessageEntityType.MediaTimestamp && it !is MessageEntityType.DateTime }

private fun runJson(run: TextRun): JsonObject = buildJsonObject {
    when (val type = primaryType(run)) {
        null -> put("type", "plain")
        is MessageEntityType.Link -> if (type.url == run.text) {
            put("type", "link")
        } else {
            put("type", "text_link")
        }
        is MessageEntityType.Mention -> put("type", "mention")
        is MessageEntityType.MentionUser -> put("type", "mention_name")
        is MessageEntityType.Hashtag -> put("type", if (run.text.startsWith("$")) "cashtag" else "hashtag")
        is MessageEntityType.BotCommand -> put("type", "bot_command")
        MessageEntityType.Bold -> put("type", "bold")
        MessageEntityType.Italic -> put("type", "italic")
        MessageEntityType.Underline -> put("type", "underline")
        MessageEntityType.Strikethrough -> put("type", "strikethrough")
        MessageEntityType.Spoiler -> put("type", "spoiler")
        is MessageEntityType.Code -> put("type", if (type.block) "pre" else "code")
        is MessageEntityType.CustomEmoji -> put("type", "custom_emoji")
        is MessageEntityType.Quote -> put("type", "blockquote")
        is MessageEntityType.MediaTimestamp, is MessageEntityType.DateTime -> put("type", "plain")
    }
    put("text", run.text)
    when (val type = primaryType(run)) {
        is MessageEntityType.Link -> if (type.url != run.text) put("href", type.url)
        is MessageEntityType.MentionUser -> put("user_id", type.userId)
        is MessageEntityType.Code -> if (type.block) put("language", type.language)
        is MessageEntityType.CustomEmoji -> put("document_id", type.id.toString())
        is MessageEntityType.Quote -> put("collapsed", type.expandable)
        else -> Unit
    }
}

/** Texty HTML, které se překládají; skládá je ViewModel z prostředků. */
data class ExportHtmlTexts(
    val title: String,
    /** „Exportováno z Plume 29. 11. 2026, 1 234 zpráv" — věta pod nadpisem. */
    val subtitle: String,
    val edited: String,
    val forwardedFrom: String,
    val replyTo: String,
    /** Věta, když jsou zprávy, které se exportovat nesmějí (ochrana obsahu). */
    val skippedNote: String?,
    val language: String,
)

fun exportHtmlHeader(texts: ExportHtmlTexts): String = buildString {
    append("<!DOCTYPE html>\n<html lang=\"").append(escape(texts.language)).append("\">\n<head>\n<meta charset=\"utf-8\">\n")
    append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
    append("<title>").append(escape(texts.title)).append("</title>\n<style>\n").append(EXPORT_CSS).append("</style>\n</head>\n<body>\n")
    append("<header><h1>").append(escape(texts.title)).append("</h1><p>").append(escape(texts.subtitle)).append("</p>")
    texts.skippedNote?.let { append("<p class=\"note\">").append(escape(it)).append("</p>") }
    append("</header>\n<main>\n")
}

const val EXPORT_HTML_FOOTER: String = "</main>\n</body>\n</html>\n"

/**
 * Jedna zpráva jako blok HTML. [dayHeading] je předěl dne, když zpráva začíná nový den; [time]
 * hotový čas („14:05"). Text se escapuje, odkazy dostanou `rel="noopener"`.
 */
fun messageHtml(message: ExportMessage, texts: ExportHtmlTexts, time: String, dayHeading: String?): String = buildString {
    dayHeading?.let { append("<h2 class=\"day\">").append(escape(it)).append("</h2>\n") }
    if (message.isService) {
        append("<p class=\"service\" id=\"m").append(message.id).append("\">").append(escape(message.text)).append("</p>\n")
        return@buildString
    }
    append("<article class=\"msg").append(if (message.isOutgoing) " out" else "").append("\" id=\"m").append(message.id).append("\">")
    append("<div class=\"meta\"><b>").append(escape(message.from)).append("</b>")
    message.author?.takeIf { it != message.from }?.let { append(" · ").append(escape(it)) }
    append(" <time>").append(escape(time)).append("</time>")
    if (message.editDate > 0) append(" <span class=\"edited\">").append(escape(texts.edited)).append("</span>")
    append("</div>")
    message.forwardedFrom?.let { append("<div class=\"fwd\">").append(escape(texts.forwardedFrom)).append(" ").append(escape(it)).append("</div>") }
    message.replyToMessageId?.let { append("<a class=\"reply\" href=\"#m").append(it).append("\">").append(escape(texts.replyTo)).append("</a>") }
    message.photo?.path?.let { path ->
        append("<a href=\"").append(escape(path)).append("\"><img src=\"").append(escape(path)).append("\" alt=\"\" loading=\"lazy\"")
        if (message.photo.width > 0 && message.photo.height > 0) {
            append(" width=\"").append(message.photo.width).append("\" height=\"").append(message.photo.height).append("\"")
        }
        append("></a>")
    }
    message.mediaLabel?.takeIf { message.photo?.path == null }?.let { append("<div class=\"media\">").append(escape(it)).append("</div>") }
    if (message.text.isNotEmpty()) append("<div class=\"text\">").append(textHtml(message.text, message.entities)).append("</div>")
    if (message.reactions.isNotEmpty()) {
        append("<div class=\"reactions\">")
        message.reactions.forEach { (emoji, count) -> append("<span>").append(escape(emoji)).append(" ").append(count).append("</span>") }
        append("</div>")
    }
    append("</article>\n")
}

/** Text s formátováním jako HTML; vnořené entity se vnoří, konce řádků jsou `<br>`. */
internal fun textHtml(text: String, entities: List<MessageEntity>): String = buildString {
    textRuns(text, entities).forEach { run ->
        val tags = run.entities.mapNotNull { htmlTag(it) }
        tags.forEach { append(it.first) }
        append(escape(run.text).replace("\n", "<br>"))
        tags.asReversed().forEach { append(it.second) }
    }
}

private fun htmlTag(type: MessageEntityType): Pair<String, String>? = when (type) {
    MessageEntityType.Bold -> "<b>" to "</b>"
    MessageEntityType.Italic -> "<i>" to "</i>"
    MessageEntityType.Underline -> "<u>" to "</u>"
    MessageEntityType.Strikethrough -> "<s>" to "</s>"
    MessageEntityType.Spoiler -> "<span class=\"spoiler\">" to "</span>"
    is MessageEntityType.Code -> if (type.block) "<pre>" to "</pre>" else "<code>" to "</code>"
    is MessageEntityType.Quote -> "<blockquote>" to "</blockquote>"
    is MessageEntityType.Link -> safeHref(type.url)?.let { "<a href=\"${escape(it)}\" rel=\"noopener\">" to "</a>" }
    is MessageEntityType.Mention -> "<a href=\"https://t.me/${escape(type.username.removePrefix("@"))}\" rel=\"noopener\">" to "</a>"
    is MessageEntityType.Hashtag, is MessageEntityType.BotCommand, is MessageEntityType.MentionUser -> "<span class=\"tag\">" to "</span>"
    else -> null
}

/** Do odkazu jen webové, poštovní a telefonní adresy, ne `javascript:` z cizí zprávy. */
private fun safeHref(url: String): String? {
    val lower = url.trim().lowercase()
    return when {
        lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("mailto:") ||
            lower.startsWith("tel:") || lower.startsWith("tg://") -> url.trim()
        "://" !in lower && ':' !in lower.substringBefore('/') -> "https://${url.trim()}"
        else -> null
    }
}

internal fun escape(text: String): String = buildString(text.length) {
    text.forEach { char ->
        when (char) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&#39;")
            else -> append(char)
        }
    }
}

/** Vzhled stránky: sloupec zpráv, odchozí vpravo, světlý i tmavý podle systému. */
private const val EXPORT_CSS = """
:root { color-scheme: light dark; --bg: #f7f7fb; --card: #ffffff; --out: #dfe6ff; --text: #1b1b21; --muted: #5d5e67; --accent: #3755c3; }
@media (prefers-color-scheme: dark) { :root { --bg: #121318; --card: #1f1f25; --out: #2c3a6e; --text: #e4e1e9; --muted: #a9a9b4; --accent: #b6c4ff; } }
* { box-sizing: border-box; }
body { margin: 0; background: var(--bg); color: var(--text); font: 16px/1.4 system-ui, -apple-system, "Segoe UI", Roboto, sans-serif; }
header, main { max-width: 760px; margin: 0 auto; padding: 16px; }
header h1 { margin: 8px 0 4px; font-size: 28px; }
header p { margin: 0 0 4px; color: var(--muted); }
header .note { margin-top: 8px; }
.day { text-align: center; font-size: 14px; font-weight: 600; color: var(--muted); margin: 24px 0 8px; }
.service { text-align: center; color: var(--muted); font-size: 14px; margin: 8px 0; }
.msg { background: var(--card); border-radius: 16px; padding: 8px 12px; margin: 6px 64px 6px 0; overflow-wrap: anywhere; }
.msg.out { background: var(--out); margin: 6px 0 6px 64px; }
.meta { font-size: 14px; color: var(--muted); margin-bottom: 2px; }
.meta b { color: var(--text); }
.edited, .fwd { font-size: 13px; color: var(--muted); }
.reply { display: block; font-size: 13px; color: var(--accent); text-decoration: none; border-left: 3px solid var(--accent); padding-left: 6px; margin: 4px 0; }
.media { font-style: italic; color: var(--muted); }
img { display: block; max-width: 100%; height: auto; border-radius: 12px; margin: 4px 0; }
a { color: var(--accent); }
pre, code { font-family: ui-monospace, Menlo, Consolas, monospace; font-size: 14px; }
pre { white-space: pre-wrap; background: rgba(127,127,127,.12); padding: 8px; border-radius: 8px; margin: 4px 0; }
blockquote { margin: 4px 0; padding-left: 8px; border-left: 3px solid var(--accent); }
.spoiler { background: var(--muted); color: transparent; border-radius: 4px; }
.spoiler:hover, .spoiler:focus { background: none; color: inherit; }
.tag { color: var(--accent); }
.reactions { margin-top: 4px; display: flex; flex-wrap: wrap; gap: 4px; }
.reactions span { font-size: 13px; background: rgba(127,127,127,.15); border-radius: 12px; padding: 1px 8px; }
"""

/** Konec pole zpráv a celý dokument — pro test a malé exporty. */
internal fun exportJsonDocument(chat: ExportChat, messages: List<ExportMessage>, zone: TimeZone): String =
    exportJsonHeader(chat) + messages.joinToString(",\n") { messageJson(it, zone) } + EXPORT_JSON_FOOTER
