package eu.tintera.plume.core.telegram

/**
 * Formátovaný úsek textu zprávy.
 *
 * Telegram neposílá text s markupem, ale holý řetězec a k němu seznam rozsahů — odkaz, tučné,
 * kód. Bez nich je z odkazu jen text, na který se nedá kliknout.
 *
 * **[offset] i [length] jsou v UTF-16 jednotkách**, tedy přesně v tom, čím indexuje Kotlin
 * `String`. Žádný přepočet se nedělá; zároveň se s nimi nesmí míchat počítání emoji
 * ([ChatMessage.emojiOnlyCount]), které jde po celých emoji.
 *
 * Rozsahy se **můžou vnořovat** (tučný text uvnitř odkazu), ale nesmí se křížit. Vykreslení s tím
 * počítá tak, že každý rozsah jen přidá svůj styl na daný úsek — vnoření tím vznikne samo.
 */
data class MessageEntity(
    val offset: Int,
    val length: Int,
    val type: MessageEntityType,
)

/**
 * Co s úsekem textu udělat.
 *
 * Záměrně **není 1:1 s TDLib**. Ten rozlišuje `TextEntityTypeUrl` (odkaz je rovnou v textu)
 * a `TextEntityTypeTextUrl` (text je popisek, adresa je zvlášť); pro vykreslení je to totéž,
 * takže obojí skončí jako [Link]. Stejně tak e-mail a telefon — i z nich je otevíratelná adresa,
 * jen s jiným schématem.
 *
 * Typy, které neumíme dovést do konce, se sem **nemapují vůbec** a text po nich zůstane obyčejný.
 * Týká se to cashtagů: obarvit je umíme, ale kliknutí by nemělo kam vést. Modrý text, po kterém
 * se nic nestane, je horší než text černý.
 */
sealed interface MessageEntityType {

    /**
     * Otevíratelná adresa.
     *
     * [url] je vždycky úplná i se schématem, takže se předá do `UrlOpener` bez dalšího zkoumání.
     * U odkazu psaného bez schématu (`example.com`) ho doplní mapování z TDLib.
     */
    data class Link(val url: String) : MessageEntityType

    /**
     * `@jméno` přímo v textu. Vede na chat uvnitř aplikace (`searchPublicChat`), ne do
     * prohlížeče. [username] je bez zavináče.
     */
    data class Mention(val username: String) : MessageEntityType

    /**
     * Zmínka uživatele bez veřejného jména — text je jméno, uživatel je jen [userId]. Vede na
     * soukromý chat s ním.
     */
    data class MentionUser(val userId: Long) : MessageEntityType

    /** `#tag` — vede na hledání zpráv s tím tagem. [tag] je i s mřížkou, tak se i hledá. */
    data class Hashtag(val tag: String) : MessageEntityType

    /**
     * Příkaz bota (`/start`, ve skupině i `/start@bot`) — ťuknutí ho pošle do chatu, jako
     * u oficiálních klientů. [command] je celý text úseku i s lomítkem, tak se i posílá.
     */
    data class BotCommand(val command: String) : MessageEntityType

    /**
     * Čas v médiu („1:23"): ťuknutí pustí video, hlasovku, skladbu nebo kolečko od [seconds].
     * Médium je v téže zprávě, nebo ve zprávě, na kterou odpovídá
     * ([ChatMessage.hasTimestampedMedia]).
     */
    data class MediaTimestamp(val seconds: Int) : MessageEntityType

    /**
     * Datum a čas, které se mají ukázat v místním pásmu a v jazyce aplikace, ne tak, jak je
     * pisatel napsal („zítra v 18:00" u něj je jiný okamžik než u čtenáře v jiném pásmu).
     * [unixTime] je okamžik, [format] podoba; text úseku je jen náhradní, kdyby formát chyběl.
     */
    data class DateTime(val unixTime: Long, val format: DateTimeFormat) : MessageEntityType

    data object Bold : MessageEntityType

    data object Italic : MessageEntityType

    data object Underline : MessageEntityType

    data object Strikethrough : MessageEntityType

    /**
     * Kód — inline i blok ([block], `pre`). Kreslí se stejně; rozdíl se drží kvůli úpravě zprávy,
     * aby blok kódu neodešel zpátky jako kód v řádku. [language] je jazyk bloku (`pre` s jazykem),
     * prázdný bez něj.
     */
    data class Code(val block: Boolean = false, val language: String = "") : MessageEntityType

    /**
     * Skrytý text. Odkrývá se ťuknutím, do té doby musí být **opravdu nečitelný** — obarvit ho
     * jinak by obsah vyzradilo, což je přesně to, čemu se spoiler vyhýbá.
     */
    data object Spoiler : MessageEntityType

    /**
     * Vlastní emoji: úsek textu (náhradní emoji) se nahradí obrázkem [id]. Offsety zůstávají
     * nad původním textem, takže zvýraznění, spoilery i kopírování fungují beze změny.
     */
    data class CustomEmoji(val id: Long) : MessageEntityType

    /**
     * Citace uvnitř textu — úsek, který pisatel odněkud převzal.
     *
     * Kreslí se jako tónovaný blok za textem, ne proužkem vlevo: stejnou řečí mluví citace nad
     * odpovědí i popis webu u náhledu odkazu (viz `MessageBodyScope.insetColor`). Bez toho byl
     * převzatý text k nerozeznání od vlastních slov pisatele.
     *
     * [expandable] je citace, kterou Telegram v ostatních klientech sbaluje na pár řádků
     * („Zobrazit víc"). Zatím se kreslí celá — příznak se drží, aby se sbalení dalo doplnit.
     */
    data class Quote(val expandable: Boolean) : MessageEntityType
}

/** Podoba data a času v textu ([MessageEntityType.DateTime]). */
sealed interface DateTimeFormat {

    /** Vůči teď: „za 5 minut", „před 2 dny". */
    data object Relative : DateTimeFormat

    /** Pevné datum a čas s danou podrobností každé části a případně s dnem v týdnu. */
    data class Absolute(
        val time: DateTimePrecision,
        val date: DateTimePrecision,
        val dayOfWeek: Boolean,
    ) : DateTimeFormat
}

/** Podrobnost části data nebo času: vynechat, krátce („17. 3. 22", „22:45"), dlouze („17. března 2022", „22:45:00"). */
enum class DateTimePrecision { None, Short, Long }

/**
 * Může [text] být jen pár emoji? Krátký, bez písmen a bez formátování kromě vlastních emoji.
 * Jen síto před dotazem na TDLib ([emojiOnlyCount]): co projde, rozhodne TDLib.
 */
internal fun mayBeOnlyEmoji(text: String, entities: List<MessageEntity>): Boolean =
    text.isNotBlank() &&
        text.length <= MAX_EMOJI_ONLY_TEXT &&
        text.none { it in 'a'..'z' || it in 'A'..'Z' } &&
        entities.all { it.type is MessageEntityType.CustomEmoji }

/**
 * Počet emoji v [text], když v něm mimo emoji ([ranges] od `getTextEmojiRanges`: začátek a délka
 * v UTF-16) nejsou než mezery; jinak 0. „👍 👍" jsou dvě emoji, „👍 ok" žádné.
 */
internal fun emojiOnlyCount(text: String, ranges: List<Pair<Int, Int>>): Int {
    if (ranges.isEmpty()) return 0
    var position = 0
    for ((offset, length) in ranges.sortedBy { it.first }) {
        if (offset < position || length <= 0 || offset + length > text.length) return 0
        if (!text.substring(position, offset).isBlank()) return 0
        position = offset + length
    }
    return if (text.substring(position).isBlank()) ranges.size else 0
}

/**
 * Delší text se na emoji neptá: velká se kreslí nanejvýš tři (`MAX_LARGE_EMOJI`) a jedno emoji
 * má i se spojkami (rodina, vlajka regionu) kolem patnácti jednotek UTF-16.
 */
private const val MAX_EMOJI_ONLY_TEXT = 64
