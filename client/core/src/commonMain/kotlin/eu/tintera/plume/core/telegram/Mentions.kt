package eu.tintera.plume.core.telegram

/** Rozepsaná zmínka u kurzoru: `ahoj @ja|` → zavináč na pozici `start`, dotaz „ja". */
typealias MentionQuery = TriggerWord

/**
 * [MentionQuery] u kurzoru, nebo `null`, když se u něj zmínka nepíše — pravidla
 * [triggerWordAt] („jana@firma.cz" zmínka není). Písmena i s diakritikou, protože se hledá
 * i podle jména („@Jiří"). Samotný zavináč je zmínka taky: nabídnou se členové, se kterými se
 * píše nejvíc.
 */
fun mentionQueryAt(text: String, cursor: Int): MentionQuery? = triggerWordAt(text, cursor, '@', MAX_MENTION_QUERY)

/** Delší „jméno" už zmínka není; uživatelské jméno má nejvýš 32 znaků. */
private const val MAX_MENTION_QUERY = 32

/**
 * Člen, kterého jde zmínit.
 *
 * S [username] se vloží `@jmeno` a odkaz z něj vyrobí server sám. Bez něj se vloží [firstName]
 * a zmínku nese entita s id uživatele ([NameMention]) — tak to dělají i oficiální klienti.
 */
data class MentionCandidate(
    val userId: Long,
    val name: String,
    val firstName: String,
    val username: String?,
    val avatarFileId: Int?,
)

/**
 * Zmínka jménem vložená z napovídání: text [name] v poli odkazuje na uživatele [userId].
 *
 * Pole je holý text, takže si entitu pamatuje ViewModel a do zprávy ji doplní až odeslání
 * ([nameMentionEntities]). Když uživatel jméno z pole smaže nebo přepíše, prostě se nenajde.
 */
data class NameMention(val name: String, val userId: Long)

/** Entita zmínky jménem v odesílaném textu. */
data class NameMentionEntity(val offset: Int, val length: Int, val userId: Long)

/**
 * Kde v odesílaném textu stojí zmínky jménem.
 *
 * Každá zmínka se hledá od konce té předchozí, v pořadí vkládání — tentýž člověk zmíněný dvakrát
 * dostane dvě entity. Jméno musí stát jako samostatné slovo (ne kus delšího) a nesmí zasahovat
 * do entity, kterou už text má ([occupied] — odkaz, `@jmeno`). Co se nenajde, se vynechá: jméno
 * mezitím z pole zmizelo.
 */
fun nameMentionEntities(
    text: String,
    mentions: List<NameMention>,
    occupied: List<IntRange> = emptyList(),
): List<NameMentionEntity> {
    val taken = occupied.toMutableList()
    val found = mutableListOf<NameMentionEntity>()
    val searchFrom = mutableMapOf<String, Int>()
    for (mention in mentions) {
        if (mention.name.isEmpty()) continue
        var from = searchFrom[mention.name] ?: 0
        while (true) {
            val index = text.indexOf(mention.name, from)
            if (index < 0) break
            val range = index until index + mention.name.length
            val wholeWord = (index == 0 || !text[index - 1].isTriggerWordChar()) &&
                (range.last + 1 >= text.length || !text[range.last + 1].isTriggerWordChar())
            if (wholeWord && taken.none { it.first <= range.last && range.first <= it.last }) {
                found += NameMentionEntity(index, mention.name.length, mention.userId)
                taken += range
                searchFrom[mention.name] = range.last + 1
                break
            }
            from = index + 1
        }
    }
    return found.sortedBy { it.offset }
}

/**
 * Text pole po výběru [candidate] z napovídání a kam patří kurzor: `@jmeno`, a bez uživatelského
 * jména křestní jméno; mezera za ním ([replaceTriggerWord]).
 */
fun mentionInsertion(text: String, cursor: Int, query: MentionQuery, candidate: MentionCandidate): Pair<String, Int> =
    replaceTriggerWord(
        text, cursor, query,
        inserted = candidate.username?.let(::usernameMention) ?: candidate.firstName,
        spaceAfter = true,
    )

/**
 * Hodí se kandidát k rozepsanému `@…`? Uživatelské jméno nebo některé slovo jména začíná
 * dotazem, bez ohledu na velikost písmen — tak hledá i server u členů. Pro nedávné inline boty,
 * které se filtrují u nás.
 */
fun MentionCandidate.matchesMention(query: String): Boolean =
    query.isEmpty() ||
        username?.startsWith(query, ignoreCase = true) == true ||
        name.split(' ').any { it.startsWith(query, ignoreCase = true) }

/** `@jmeno` — zmínka uživatelským jménem, jak se vkládá do pole i ukazuje v napovídání. */
fun usernameMention(username: String): String = "@$username"
