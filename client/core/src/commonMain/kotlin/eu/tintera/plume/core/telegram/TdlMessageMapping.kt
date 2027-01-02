package eu.tintera.plume.core.telegram

import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.conversation_send_failed_unknown
import eu.tintera.plume.resources.conversation_send_failed_upload_limit
import dev.g000sha256.tdl.dto.InputTextQuote
import dev.g000sha256.tdl.dto.TextEntityTypeBold
import dev.g000sha256.tdl.dto.TextEntityTypeItalic
import dev.g000sha256.tdl.dto.TextEntityTypeUnderline
import dev.g000sha256.tdl.dto.TextEntityTypeStrikethrough
import dev.g000sha256.tdl.dto.TextEntityTypeSpoiler
import dev.g000sha256.tdl.dto.TextEntityTypeCustomEmoji
import dev.g000sha256.tdl.dto.TextEntityType
import dev.g000sha256.tdl.dto.TextEntityTypeCode
import dev.g000sha256.tdl.dto.TextEntityTypePre
import dev.g000sha256.tdl.dto.TextEntityTypeBlockQuote
import dev.g000sha256.tdl.dto.TextEntityTypeExpandableBlockQuote
import dev.g000sha256.tdl.dto.TextEntityTypePreCode
import dev.g000sha256.tdl.dto.MessageContent
import dev.g000sha256.tdl.dto.MessagePhoto
import dev.g000sha256.tdl.dto.MessageVideo
import dev.g000sha256.tdl.dto.MessageAnimation
import dev.g000sha256.tdl.dto.MessageDocument
import dev.g000sha256.tdl.dto.MessageAudio
import dev.g000sha256.tdl.dto.MessageVoiceNote
import dev.g000sha256.tdl.dto.MessageWidget
import dev.g000sha256.tdl.dto.MessagePaidMedia
import dev.g000sha256.tdl.dto.LinkPreviewOptions as TdlLinkPreviewOptions
import dev.g000sha256.tdl.dto.TextEntityTypeTextUrl
import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.MessageSelfDestructType
import dev.g000sha256.tdl.dto.MessageSelfDestructTypeImmediately
import dev.g000sha256.tdl.dto.MessageSelfDestructTypeTimer
import dev.g000sha256.tdl.dto.MessageSender
import dev.g000sha256.tdl.dto.MessageSenderChat
import dev.g000sha256.tdl.dto.MessageSenderUser
import dev.g000sha256.tdl.dto.MessageSendingState
import dev.g000sha256.tdl.dto.MessageSendingStateFailed
import dev.g000sha256.tdl.dto.MessageSendingStatePending
import dev.g000sha256.tdl.dto.MessageText
import dev.g000sha256.tdl.dto.ReactionType
import dev.g000sha256.tdl.dto.ReactionTypeCustomEmoji
import dev.g000sha256.tdl.dto.ReactionTypeEmoji
import dev.g000sha256.tdl.dto.ReactionTypePaid
import dev.g000sha256.tdl.dto.TextEntity
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.mapNotNull

/** `MessageSender` je buď uživatel, nebo chat; pro naše účely stačí číselné id. */
internal fun MessageSender.plainId(): Long = when (this) {
    is MessageSenderUser -> userId
    is MessageSenderChat -> chatId
}

/**
 * Převod stavu odeslání.
 *
 * `null` znamená, že zpráva je na serveru — TDLib pole vyplňuje jen dokud je rozepsaná
 * nebo selhala.
 */
/**
 * Proč zpráva neodešla. `needAnotherSender` a `needDropReply` opakování nebrání — TDLib při
 * něm sám vezme výchozího odesílatele, resp. zahodí odpověď (`MessagesManager::resend_messages`).
 *
 * [canSendAgain]: zprávu umíme složit znovu sami, když ji TDLib kvůli přibrzděnému nahrávání
 * souboru opakovat odmítá ([MessageResend]).
 */
internal fun MessageSendingStateFailed.toSendFailure(canSendAgain: Boolean = false): SendFailure = SendFailure(
    canRetry = (canRetry && !needAnotherReplyQuote && requiredPaidMessageStarCount == 0L) ||
        (canSendAgain && isUploadLimit()),
    // Obecná hláška o limitu slibuje čas („zkus to za 15 s"), ten ale u nahrávání nic neříká.
    reason = if (isUploadLimit()) {
        UiText(Res.string.conversation_send_failed_upload_limit)
    } else {
        errorText(error.message, Res.string.conversation_send_failed_unknown)
    },
)

internal fun MessageSendingState?.toSendState(): SendState = when (this) {
    is MessageSendingStatePending -> SendState.Sending
    is MessageSendingStateFailed -> SendState.Failed
    else -> SendState.Sent
}

/**
 * Citace úryvku pro TDLib: kde úryvek v původním textu doopravdy začíná a jeho formátování.
 *
 * [ReplyQuote.position] je jen odhad (dohledává se kolem něj, pak kdekoli); úryvek, který
 * v textu není, vrátí `null` — server by ho odmítl a odpověď bez citace je lepší než žádná.
 *
 * **Formátování se MUSÍ přenést.** TDLib: „Only Bold, Italic, Underline, Strikethrough, Spoiler,
 * and CustomEmoji entities are allowed to be kept and must be kept in the quote." Entity se
 * proto oříznou na úryvek a posunou na jeho začátek; ostatní druhy (odkazy, zmínky, kód…)
 * odpadnou.
 */
internal fun quoteInput(original: FormattedText, quote: ReplyQuote): InputTextQuote? {
    if (quote.text.isEmpty()) return null
    val start = original.text.indexOf(quote.text, startIndex = quote.position.coerceAtLeast(0))
        .takeIf { it >= 0 }
        ?: original.text.indexOf(quote.text).takeIf { it >= 0 }
        ?: return null
    val end = start + quote.text.length
    val entities = original.entities.mapNotNull { entity ->
        val kept = when (entity.type) {
            is TextEntityTypeBold, is TextEntityTypeItalic, is TextEntityTypeUnderline,
            is TextEntityTypeStrikethrough, is TextEntityTypeSpoiler, is TextEntityTypeCustomEmoji,
            -> true
            else -> false
        }
        val from = maxOf(entity.offset, start)
        val to = minOf(entity.offset + entity.length, end)
        if (!kept || from >= to) null else TextEntity(offset = from - start, length = to - from, type = entity.type)
    }
    // Citace z běžného textu, ne z článku (`richTexts` jen pro zprávy s bohatým obsahem).
    return InputTextQuote(
        text = FormattedText(text = quote.text, entities = entities.toTypedArray()),
        richTexts = emptyArray(),
        position = start,
    )
}

/**
 * Text zprávy, ze kterého jde citovat, i s formátováním — text nebo popisek přílohy. U druhů bez
 * vlastního textu `null`: nabídka tam citaci nenabídne, protože kopie nemá co označit.
 */
internal fun MessageContent.quotableText(): FormattedText? = when (this) {
    is MessageText -> text
    is MessagePhoto -> caption
    is MessageVideo -> caption
    is MessageAnimation -> caption
    is MessageDocument -> caption
    is MessageAudio -> caption
    is MessageVoiceNote -> caption
    is MessagePaidMedia -> caption
    is MessageWidget -> caption
    else -> null
}

/**
 * Médium sponzorované zprávy: fotka, video, nebo GIF — jiná média specifikace reklam nezná.
 * Video s přepočítanými kvalitami jako u běžné zprávy, přehrává se v prohlížeči.
 */
internal fun MessageContent.sponsoredMedia(): MessageMedia? = when (this) {
    is MessagePhoto -> photo.toMedia(hasSpoiler = hasSpoiler)
    is MessageVideo -> video.toMedia(hasSpoiler = hasSpoiler).copy(alternatives = alternativeVideos.toQualities())
    is MessageAnimation -> animation.toMedia().copy(hasSpoiler = hasSpoiler)
    else -> null
}

internal fun SelfDestructType.toTdl(): MessageSelfDestructType = when (this) {
    is SelfDestructType.Immediately -> MessageSelfDestructTypeImmediately()
    is SelfDestructType.Timer -> MessageSelfDestructTypeTimer(seconds)
}

/**
 * Volba náhledu odkazu v podobě pro TDLib; výchozí volba je `null` (rozhoduje server).
 * Vynucená velikost bez [LinkPreviewOptions.url] se odešle taky, TDLib ji pak jen ignoruje.
 */
internal fun LinkPreviewOptions.toTdl(): TdlLinkPreviewOptions? =
    takeUnless { it.isDefault }?.let {
        TdlLinkPreviewOptions(
            isDisabled = disabled,
            url = url.orEmpty(),
            forceSmallMedia = largeMedia == false,
            forceLargeMedia = largeMedia == true,
            showAboveText = aboveText,
        )
    }

/**
 * Volba uložená v konceptu zpátky v doménové podobě. Adresa vybraného odkazu se přenáší taky;
 * jestli v textu pořád stojí, ověří až první náhled ([LinkPreviewOptions.url]).
 */
internal fun TdlLinkPreviewOptions.toDomain(): LinkPreviewOptions? =
    LinkPreviewOptions(
        disabled = isDisabled,
        url = url.takeIf { it.isNotEmpty() },
        largeMedia = when {
            forceLargeMedia -> true
            forceSmallMedia -> false
            else -> null
        },
        aboveText = showAboveText,
    ).takeUnless { it.isDefault }

/**
 * Klíč reakce (viz [customEmojiReaction]). Placená reakce (hvězdičky) klíč nemá — neumíme ji
 * ukázat ani dát, a `when` bez `else` zařídí, že nový druh reakce v novější TDLib rozbije
 * překlad, místo aby tiše zmizel.
 */
internal fun ReactionType.toReactionKey(): String? = when (this) {
    is ReactionTypeEmoji -> emoji
    is ReactionTypeCustomEmoji -> customEmojiReaction(customEmojiId)
    is ReactionTypePaid -> null
}

internal fun String.toReactionType(): ReactionType =
    customEmojiIdOf(this)?.let { ReactionTypeCustomEmoji(customEmojiId = it) } ?: ReactionTypeEmoji(emoji = this)

/** Stojí popisek téhle přílohy nad médiem? Jen fotka, video, GIF a placené médium to umí. */
internal fun MessageContent?.showsCaptionAboveMedia(): Boolean = when (this) {
    is MessagePhoto -> showCaptionAboveMedia
    is MessageVideo -> showCaptionAboveMedia
    is MessageAnimation -> showCaptionAboveMedia
    is MessagePaidMedia -> showCaptionAboveMedia
    else -> false
}

/**
 * Ruční formátování z pole jako entity TDLib. Rozsahy mimo text se ořežou — server by celou
 * zprávu odmítl kvůli jednomu špatnému offsetu.
 */
internal fun List<FormatSpan>.toTdl(text: String): List<TextEntity> = mapNotNull { span ->
    // Odkaz bez adresy by server odmítl i s celou zprávou.
    if (span.format == TextFormat.Link && span.url.isNullOrEmpty()) return@mapNotNull null
    if (span.format == TextFormat.CustomEmoji && span.customEmojiId == null) return@mapNotNull null
    val start = span.start.coerceIn(0, text.length)
    val end = span.end.coerceIn(start, text.length)
    if (end > start) TextEntity(offset = start, length = end - start, type = span.toTdl()) else null
}

private fun FormatSpan.toTdl(): TextEntityType = when (format) {
    TextFormat.Bold -> TextEntityTypeBold()
    TextFormat.Italic -> TextEntityTypeItalic()
    TextFormat.Underline -> TextEntityTypeUnderline()
    TextFormat.Strikethrough -> TextEntityTypeStrikethrough()
    TextFormat.Spoiler -> TextEntityTypeSpoiler()
    TextFormat.Code -> TextEntityTypeCode()
    // Blok s jazykem je `preCode` — příjemce podle něj kód obarví.
    TextFormat.CodeBlock -> language?.takeIf { it.isNotEmpty() }?.let { TextEntityTypePreCode(language = it) } ?: TextEntityTypePre()
    TextFormat.Quote -> TextEntityTypeBlockQuote()
    TextFormat.ExpandableQuote -> TextEntityTypeExpandableBlockQuote()
    TextFormat.Link -> TextEntityTypeTextUrl(url = url.orEmpty())
    TextFormat.CustomEmoji -> TextEntityTypeCustomEmoji(customEmojiId = customEmojiId ?: 0)
}
