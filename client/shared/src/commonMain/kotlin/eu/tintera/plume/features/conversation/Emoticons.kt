package eu.tintera.plume.features.conversation

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.ui.text.TextRange

/**
 * Textové smajlíky, které se ve vstupním poli nahradí emoji. Jen jisté případy: `8)` nebo `B)`
 * by se pletly s číslovaným seznamem, `:))` s uzavírací závorkou („(díky :))"), `D:` s písmenem.
 * Smajlík musí být celé „slovo" — od mezery (nebo začátku) až po oddělovač, takže `https://`
 * ani `Ahoj:)` nic nenahradí.
 */
internal val EMOTICONS: Map<String, String> = buildMap {
    fun alias(emoji: String, vararg emoticons: String) = emoticons.forEach { put(it, emoji) }
    alias("🙂", ":)", ":-)") // 🙂
    alias("🙁", ":(", ":-(") // 🙁
    alias("😃", ":D", ":-D") // 😃
    alias("😉", ";)", ";-)") // 😉
    alias("😛", ":P", ":-P", ":p", ":-p") // 😛
    alias("😮", ":O", ":-O", ":o", ":-o") // 😮
    alias("😘", ":*", ":-*") // 😘
    alias("😢", ":'(") // 😢
    alias("😕", ":/", ":-/") // 😕
    alias("😐", ":|", ":-|") // 😐
    alias("😠", ">:(") // 😠
    alias("😎", "B-)") // 😎
    alias("😊", "^_^") // 😊
    alias("😆", "XD", "xD") // 😆
    alias("❤️", "<3") // ❤️
    alias("💔", "</3") // 💔
}

/** Úprava pole: `[start, end)` nahradit [text], kurzor na [cursor]. */
internal data class EmoticonEdit(val start: Int, val end: Int, val text: String, val cursor: Int)

/**
 * Nahrazování smajlíků při psaní. Smajlík se nahradí, když za něj uživatel napíše oddělovač
 * (mezeru, nový řádek, čárku, tečku…) — dřív nejde poznat, jestli psaní pokračuje (`:-` → `:-)`).
 * Backspace HNED po nahrazení smaže oddělovač a vrátí text smajlíku; ten pak zůstane i po další
 * mezeře ([kept]). Tak se dá napsat `:P`, aniž by bylo potřeba vypínat celé nahrazování.
 *
 * Pracuje jen s textem před úpravou a po ní ([onInput]), takže se testuje bez Compose. Stav
 * (co vrátit, co nechat) platí jen pro úpravu bezprostředně následující; každá jiná ho zahodí.
 */
internal class EmoticonReplacer {

    /** Právě nahrazený smajlík: emoji na [start], hned za ním oddělovač. */
    private data class Undo(val start: Int, val emoji: String, val emoticon: String)

    private var undo: Undo? = null

    /** Konec smajlíku, který uživatel backspacem vrátil — mezera za ním ho znovu nenahradí. */
    private var kept: Int? = null

    fun reset() {
        undo = null
        kept = null
    }

    /**
     * Úprava, kterou má pole po vstupu od uživatele ještě udělat, nebo `null`. [cursor] je kurzor
     * po vstupu (`null` = výběr), [inCode] říká, jestli úsek `[start, end)` textu [before] leží
     * v kódu — tam se nenahrazuje.
     */
    fun onInput(before: String, after: String, cursor: Int?, inCode: (Int, Int) -> Boolean): EmoticonEdit? {
        val undo = undo
        val kept = kept
        if (before == after) {
            // Jen pohyb kurzoru, nebo klávesnice uzavřela skládání slova (Gboard to po mezeře
            // dělá). Stav platí, dokud kurzor stojí, kde stál.
            if (undo == null || cursor != undo.start + undo.emoji.length + 1) this.undo = null
            if (kept == null || cursor != kept) this.kept = null
            return null
        }
        this.undo = null
        this.kept = null
        if (cursor == null) return null

        if (undo != null) {
            val emojiEnd = undo.start + undo.emoji.length
            val deletedSeparator = after.length == before.length - 1 && cursor == emojiEnd &&
                before.removeRange(emojiEnd, emojiEnd + 1) == after
            if (deletedSeparator && after.startsWith(undo.emoji, undo.start)) {
                this.kept = undo.start + undo.emoticon.length
                return EmoticonEdit(undo.start, emojiEnd, undo.emoticon, cursor = undo.start + undo.emoticon.length)
            }
        }

        // Napsaný jeden znak — oddělovač — přímo před kurzor.
        val at = cursor - 1
        if (at < 0 || after.length != before.length + 1 || !after[at].endsEmoticon()) return null
        if (after.removeRange(at, at + 1) != before) return null
        if (at == kept) return null
        val start = emoticonStart(before, at) ?: return null
        if (inCode(start, at) || insideBackticks(before, start)) return null
        val emoticon = before.substring(start, at)
        val emoji = EMOTICONS.getValue(emoticon)
        this.undo = Undo(start, emoji, emoticon)
        return EmoticonEdit(start, at, emoji, cursor = start + emoji.length + 1)
    }

    /**
     * Smajlík na samém konci [text], který se má nahradit při odeslání, nebo `null`. Zpráva
     * „díky :)" odeslaná Enterem mezeru za smajlíkem nikdy nedostane. Vrácený smajlík ([kept])
     * zůstává.
     */
    fun atEnd(text: String, inCode: (Int, Int) -> Boolean): EmoticonEdit? {
        val end = text.length
        if (end == kept) return null
        val start = emoticonStart(text, end) ?: return null
        if (inCode(start, end) || insideBackticks(text, start)) return null
        val emoji = EMOTICONS.getValue(text.substring(start, end))
        return EmoticonEdit(start, end, emoji, cursor = start + emoji.length)
    }
}

/**
 * Začátek smajlíku, který končí na [end], nebo `null`. Smajlík je celý úsek od předchozí mezery
 * (nebo začátku textu) — `Ahoj:)` ani `https://` smajlíkem nejsou.
 */
internal fun emoticonStart(text: String, end: Int): Int? {
    var start = end
    while (start > 0 && !text[start - 1].isWhitespace()) start--
    if (end - start !in MIN_EMOTICON..MAX_EMOTICON) return null
    return start.takeIf { text.substring(start, end) in EMOTICONS }
}

/** Lichý počet obrácených apostrofů před smajlíkem = je uvnitř `kódu` psaného ručně. */
private fun insideBackticks(text: String, start: Int): Boolean = text.take(start).count { it == '`' } % 2 == 1

private fun Char.endsEmoticon(): Boolean = isWhitespace() || this in EMOTICON_END_PUNCTUATION

private const val EMOTICON_END_PUNCTUATION = ",.!?"

private val MIN_EMOTICON = EMOTICONS.keys.minOf { it.length }
private val MAX_EMOTICON = EMOTICONS.keys.maxOf { it.length }

/**
 * Nahrazení smajlíků ve vstupním poli. [InputTransformation] běží jen nad vstupem od uživatele
 * (klávesnice, vložení), ne nad textem, který do pole vloží aplikace (koncept, úprava zprávy),
 * a běží uvnitř úpravy pole: kdyby se nahrazovalo až v `ComposerDraft.update`, dorazilo by do
 * pole o snímek později a rychle napsané další písmeno by nahrazení přepsalo zpátky.
 */
internal class EmoticonInputTransformation(private val composer: ComposerDraft) : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        val cursor = selection.takeIf { it.collapsed }?.start
        val edit = composer.emoticonEdit(originalText.toString(), asCharSequence().toString(), cursor) ?: return
        replace(edit.start, edit.end, edit.text)
        selection = TextRange(edit.cursor)
    }
}
