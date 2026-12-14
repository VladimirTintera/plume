package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

/**
 * AI úpravy textu od SERVERU Telegramu (`fixTextWithAi`, `composeTextWithAi`) — protějšek
 * přepisu modelem v zařízení (`core/ai`). Text odchází na server, proto se volá jen na
 * výslovné ťuknutí a nikdy v tajném chatu (dokumentace obou metod to zakazuje).
 *
 * Bez Premium má účet omezený počet dotazů; po jeho vyčerpání vrátí server
 * `AICOMPOSE_FLOOD_PREMIUM` a [userMessage] z toho udělá větu o Premium.
 *
 * **Text jde i s formátováním** ([ComposedText]): obě metody berou `formattedText` a vracejí ho
 * s entitami posunutými na nový text. Dřív se posílal holý text a „Použít" tučné, odkazy
 * i vlastní emoji z konceptu smazalo.
 */
interface AiTextRepository {
    /**
     * Styly psaní, které server nabízí (`updateTextCompositionStyles`), v jeho pořadí — výchozí
     * i vlastní, které si uživatel přidal nebo založil. Prázdné, dokud update nedorazí: dotaz na
     * ně TDLib nemá, chodí jen updatem (i po přidání a odebrání stylu).
     */
    val styles: StateFlow<List<TextStyleOption>>

    /** Opraví překlepy, gramatiku a interpunkci; výsledek i s vyznačenými změnami. */
    suspend fun fix(text: ComposedText): Result<FixedDraft>

    /**
     * Opraví PŘEPIS řeči (`fixRecognizedTextWithAi`, TDLib 1.8.70): chyby rozpoznání
     * a interpunkci. Jiné volání než [fix] — model ví, že jde o mluvené slovo, a změny nevyznačuje.
     */
    suspend fun fixTranscript(text: String): Result<String>

    /**
     * Přepíše text: stylem [styleName] ([TextStyleOption.name]; prázdný = styl nechat), přeloží
     * ho do jazyka [translateTo] (kód jako u překladu zpráv; prázdný = nepřekládat) a s [addEmojis]
     * do něj doplní emoji. Volby jdou kombinovat, server je vyřídí jedním dotazem.
     */
    suspend fun compose(
        text: ComposedText,
        styleName: String = "",
        translateTo: String = "",
        addEmojis: Boolean = false,
    ): Result<ComposedText>

    /** Podrobnosti stylu podle jména — i stylu, který uživatel nemá (z odkazu `t.me/…`). */
    suspend fun style(name: String): Result<TextStyleDetails> = Result.failure(UnsupportedOperationException())

    /** Přidá cizí vlastní styl mezi uživatelovy (`addTextCompositionStyle`). */
    suspend fun addStyle(name: String): Result<Unit> = Result.failure(UnsupportedOperationException())

    /**
     * Odebere vlastní styl z uživatelových. Styl, který uživatel sám založil, jde jen smazat
     * ([deleteStyle]) — `removeTextCompositionStyle` ho nevezme.
     */
    suspend fun removeStyle(name: String): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Smaže vlastní styl, který uživatel založil — pro všechny, kdo si ho přidali. */
    suspend fun deleteStyle(name: String): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Odkaz na styl ke sdílení (`getInternalLink`), např. `https://t.me/…`. */
    suspend fun styleLink(name: String): Result<String> = Result.failure(UnsupportedOperationException())

    /**
     * Výchozí úprava textu v chatu (`Chat.textCompositionParameters`, TDLib 1.8.71) — server ji
     * drží pro účet, takže platí na všech zařízeních. Živě (`updateChatTextCompositionParameters`);
     * `null` = chat žádnou nemá.
     */
    fun compositionDefaults(chatId: Long): Flow<CompositionDefaults?> = flowOf(null)

    /** Uloží výchozí úpravu chatu; `null` ji zruší. Ne v tajném chatu (dokumentace TDLib). */
    suspend fun setCompositionDefaults(chatId: Long, defaults: CompositionDefaults?): Result<Unit> =
        Result.failure(UnsupportedOperationException())
}

/**
 * Výchozí úprava textu v chatu: přeložit do [translateTo] (prázdné = ne), stylem [styleName]
 * (prázdné = ne), doplnit emoji a opravit chyby jako [AiTextRepository.fix]. Co z toho jiný
 * klient nastavil, se kombinuje ([composeWith]).
 */
data class CompositionDefaults(
    val translateTo: String = "",
    val styleName: String = "",
    val addEmojis: Boolean = false,
    val fixText: Boolean = false,
) {
    /** Nic nedělá — taková se neukládá ani nenabízí. */
    val isEmpty: Boolean get() = translateTo.isEmpty() && styleName.isEmpty() && !addEmojis && !fixText

    /** Je potřeba `composeTextWithAi` (něco víc než oprava chyb)? */
    val composes: Boolean get() = translateTo.isNotEmpty() || styleName.isNotEmpty() || addEmojis
}

/**
 * Upraví [text] podle výchozí úpravy chatu: napřed oprava chyb (když ji chce), pak jedním
 * `composeTextWithAi` překlad, styl a emoji. Oprava jde první, aby překlad a styl dostaly
 * opravený text.
 */
suspend fun AiTextRepository.composeWith(text: ComposedText, defaults: CompositionDefaults): Result<ComposedText> {
    val fixed = if (defaults.fixText) fix(text).getOrElse { return Result.failure(it) }.text else text
    if (!defaults.composes) return Result.success(fixed)
    return compose(fixed, styleName = defaults.styleName, translateTo = defaults.translateTo, addEmojis = defaults.addEmojis)
}

/**
 * Styl psaní od serveru: [name] se posílá zpátky, [title] je v jazyce aplikace od serveru.
 * [customEmojiId] je ikona stylu (mají ji i výchozí); [isCustom] styl založil uživatel (on, nebo
 * někdo, od koho si ho přidal), [isCreator] ho založil on sám.
 */
data class TextStyleOption(
    val name: String,
    val title: String,
    val customEmojiId: Long? = null,
    val isCustom: Boolean = false,
    val isCreator: Boolean = false,
)

/**
 * Styl s tím, co se o něm ukáže v náhledu z odkazu: [prompt] (jen vlastní styly), kolik lidí
 * si ho přidalo ([installCount], 0 = neznámo) a příklad na anglickém textu ([example]).
 */
data class TextStyleDetails(
    val option: TextStyleOption,
    val prompt: String = "",
    val installCount: Int = 0,
    /** Jméno autora; `null`, když ho autor nechce ukázat nebo ho server nevydá. */
    val creatorName: String? = null,
    val example: TextStyleExample? = null,
)

/** Příklad stylu: text před ([source]) a po ([result]). */
data class TextStyleExample(val source: String, val result: String)

/** Opravený text ([text]) a tentýž text se změnami vyznačenými proti původnímu ([diff]). */
data class FixedDraft(val text: ComposedText, val diff: DraftDiff)

/**
 * Text, ve kterém jsou vidět změny: [text] obsahuje i SMAZANÉ kusy (označené [DraftChange.Kind.Delete]),
 * aby šlo ukázat, co zmizelo. Změny se nepřekrývají.
 */
data class DraftDiff(val text: String, val changes: List<DraftChange>)

/** Jedna změna v [DraftDiff.text]: rozsah v UTF-16 jako u entit zpráv. */
data class DraftChange(val offset: Int, val length: Int, val kind: Kind, val oldText: String? = null) {
    enum class Kind { Insert, Delete, Replace }
}
