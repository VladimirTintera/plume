package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.toResult
import dev.g000sha256.tdl.dto.DiffEntityTypeDelete
import dev.g000sha256.tdl.dto.DiffEntityTypeInsert
import dev.g000sha256.tdl.dto.DiffEntityTypeReplace
import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.InternalLinkTypeTextCompositionStyle
import dev.g000sha256.tdl.dto.TextCompositionParameters
import dev.g000sha256.tdl.dto.TextCompositionStyle
import dev.g000sha256.tdl.dto.UpdateChatTextCompositionParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * [AiTextRepository] nad TDLib.
 *
 * **Musí vznikat eagerně** (`createdAtStart`): styly chodí jen updatem po přihlášení a dotaz
 * na ně TDLib nemá — líná repository by první (a často jediný) update minula, stejně jako
 * seznam chatů (viz „Gotchas" v CLAUDE.md).
 */
class TdlAiTextRepository(
    private val holder: TelegramClientHolder,
    scope: CoroutineScope,
) : AiTextRepository {

    private val client: TdlClient get() = holder.client

    private val _styles = MutableStateFlow<List<TextStyleOption>>(emptyList())
    override val styles: StateFlow<List<TextStyleOption>> = _styles.asStateFlow()

    init {
        scope.launch {
            holder.updates { textCompositionStylesUpdates }.collect { update ->
                _styles.value = update.styles.map { it.toOption() }
            }
        }
    }

    override suspend fun fix(text: ComposedText): Result<FixedDraft> =
        client.fixTextWithAi(text = text.toFormattedText())
            .toResult()
            .map { fixed ->
                FixedDraft(
                    text = fixed.text.toComposedText(),
                    diff = DraftDiff(
                        text = fixed.diffText.text,
                        changes = fixed.diffText.entities.map { entity ->
                            when (val type = entity.type) {
                                is DiffEntityTypeInsert -> DraftChange(entity.offset, entity.length, DraftChange.Kind.Insert)
                                is DiffEntityTypeDelete -> DraftChange(entity.offset, entity.length, DraftChange.Kind.Delete)
                                is DiffEntityTypeReplace ->
                                    DraftChange(entity.offset, entity.length, DraftChange.Kind.Replace, oldText = type.oldText)
                            }
                        },
                    ),
                )
            }

    override suspend fun fixTranscript(text: String): Result<String> =
        client.fixRecognizedTextWithAi(text = FormattedText(text = text, entities = emptyArray()))
            .toResult()
            .map { it.text }

    override suspend fun compose(text: ComposedText, styleName: String, translateTo: String, addEmojis: Boolean): Result<ComposedText> =
        client.composeTextWithAi(
            text = text.toFormattedText(),
            translateToLanguageCode = translateTo,
            styleName = styleName,
            addEmojis = addEmojis,
        ).toResult().map { it.toComposedText() }

    /** Jako pruh nad konverzací: odběr před prvním čtením, po updatu se čte chat znovu. */
    override fun compositionDefaults(chatId: Long): Flow<CompositionDefaults?> =
        holder.changes { it is UpdateChatTextCompositionParameters && it.chatId == chatId }
            .map { client.getChat(chatId = chatId).toResult().getOrNull()?.textCompositionParameters?.toDefaults() }
            .distinctUntilChanged()

    override suspend fun setCompositionDefaults(chatId: Long, defaults: CompositionDefaults?): Result<Unit> =
        client.setChatTextCompositionParameters(
            chatId = chatId,
            textCompositionParameters = defaults?.takeUnless { it.isEmpty }?.let {
                TextCompositionParameters(
                    translateToLanguageCode = it.translateTo,
                    styleName = it.styleName,
                    addEmojis = it.addEmojis,
                    fixText = it.fixText,
                )
            },
        ).toResult().map { }

    override suspend fun style(name: String): Result<TextStyleDetails> =
        client.searchTextCompositionStyle(name = name).toResult().map { style ->
            TextStyleDetails(
                option = style.toOption(),
                prompt = style.prompt,
                installCount = style.installCount,
                creatorName = style.creatorUserId.takeIf { it != 0L }?.let { userId ->
                    client.getUser(userId = userId).toResult().getOrNull()
                        ?.let { listOf(it.firstName, it.lastName).filter(String::isNotBlank).joinToString(" ") }
                        ?.takeIf { it.isNotBlank() }
                },
                example = style.englishExample?.let { TextStyleExample(source = it.sourceText.text, result = it.resultText.text) },
            )
        }

    override suspend fun addStyle(name: String): Result<Unit> =
        client.addTextCompositionStyle(name = name).toResult().map { }

    override suspend fun removeStyle(name: String): Result<Unit> =
        client.removeTextCompositionStyle(name = name).toResult().map { }

    override suspend fun deleteStyle(name: String): Result<Unit> =
        client.deleteTextCompositionStyle(name = name).toResult().map { }

    override suspend fun styleLink(name: String): Result<String> =
        client.getInternalLink(type = InternalLinkTypeTextCompositionStyle(styleName = name), isHttp = true)
            .toResult()
            .map { it.url }

    private fun TextCompositionStyle.toOption() = TextStyleOption(
        name = name,
        title = title,
        customEmojiId = customEmojiId.takeIf { it != 0L },
        isCustom = isCustom,
        isCreator = isCreator,
    )
}

/**
 * Koncept i s ručním formátováním jako `formattedText` pro TDLib — stejné entity, jaké odchází
 * se zprávou ([toTdl]).
 */
internal fun ComposedText.toFormattedText(): FormattedText =
    FormattedText(text = text, entities = formats.toTdl(text).toTypedArray())

/**
 * Text od TDLib zpátky jako koncept: formátování, které pole nese, se vezme
 * ([draftFormatsOf]); odkazy psané v textu, zmínky a hashtagy dohledá server při odeslání znovu.
 */
internal fun FormattedText.toComposedText(): ComposedText =
    toBody().let { body -> ComposedText(body.text, draftFormatsOf(body.text, body.entities)) }

private fun TextCompositionParameters.toDefaults(): CompositionDefaults? =
    CompositionDefaults(translateToLanguageCode, styleName, addEmojis, fixText).takeUnless { it.isEmpty }
