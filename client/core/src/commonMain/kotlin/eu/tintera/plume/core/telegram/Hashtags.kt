package eu.tintera.plume.core.telegram

/** Rozepsaný hashtag u kurzoru: `ahoj #pl|` → mřížka na pozici `start`, dotaz „pl". */
typealias HashtagQuery = TriggerWord

/**
 * [HashtagQuery] u kurzoru, nebo `null`, když se u něj hashtag nepíše — pravidla
 * [triggerWordAt] („C#" hashtag není). Samotná `#` je dotaz taky: nabídnou se naposledy
 * použité hashtagy.
 */
fun hashtagQueryAt(text: String, cursor: Int): HashtagQuery? = triggerWordAt(text, cursor, '#', MAX_HASHTAG_QUERY)

/** Delší „hashtag" se už nenapovídá; tak dlouhý nikdo nepoužívá opakovaně. */
private const val MAX_HASHTAG_QUERY = 64

/** Text pole po výběru [hashtag] (bez `#`) z napovídání a kam patří kurzor; mezera za ním ([replaceTriggerWord]). */
fun hashtagInsertion(text: String, cursor: Int, query: HashtagQuery, hashtag: String): Pair<String, Int> =
    replaceTriggerWord(text, cursor, query, hashtagText(hashtag), spaceAfter = true)

/** `#hashtag` — jak se hashtag vkládá do pole i ukazuje v napovídání. */
fun hashtagText(hashtag: String): String = "#$hashtag"
