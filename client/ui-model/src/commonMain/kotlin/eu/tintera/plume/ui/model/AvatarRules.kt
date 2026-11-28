package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatInfo
import eu.tintera.plume.core.telegram.ChatKind
import kotlin.math.absoluteValue

/**
 * Až dvě iniciály názvu chatu pro avatar bez fotky — telefon, televize, hodinky, dlaždice
 * i widget.
 *
 * Bere se první písmeno nebo číslice prvních dvou slov — u „GFN Catalog - Updates" tedy „GC",
 * ne „GC-U". Emoji a interpunkce na začátku slova se přeskakují, jinak by avatar ukázal pomlčku;
 * slovo bez písmene se nepočítá. Název bez jediného písmene dá „?".
 *
 * Dřív měl každý klient své: telefon dvě iniciály, televize, hodinky a dlaždice jednu (a prázdno
 * u názvu bez písmene), widget první znak včetně emoji.
 */
fun avatarInitials(title: String): String {
    val letters = title.trim()
        .split(' ', '\t', '\n')
        .mapNotNull { word -> word.firstOrNull { it.isLetterOrDigit() } }
    return if (letters.isEmpty()) "?" else letters.take(2).joinToString("").uppercase()
}

/**
 * Barevná dvojice avataru bez fotky. Konkrétní barvy dává téma platformy (role
 * `…Container` / `on…Container`); dvojice musí zůstat spárované — `onPrimaryContainer` na
 * `tertiaryContainer` je kontrastní nesmysl, který M3 negarantuje.
 */
enum class AvatarTone { Primary, Secondary, Tertiary, Error }

/**
 * Tón avataru **odvozený z id chatu**, ne náhodně: musí být stejný mezi spuštěními i na všech
 * zařízeních, jinak uživatel přijde o to, že chaty poznává „podle barvy".
 *
 * Výpočet je zachovaný z telefonu (`hashCode` id modulo počet tónů), aby avatary po sjednocení
 * nezměnily barvu.
 */
fun avatarTone(chatId: Long): AvatarTone {
    val tones = AvatarTone.entries
    return tones[chatId.hashCode().absoluteValue % tones.size]
}

/** Druh chatu z informací konverzace (hlavička): kanál TDLib počítá i do `isGroup`. */
val ChatInfo.kind: ChatKind
    get() = when {
        isChannel -> ChatKind.Channel
        isGroup -> ChatKind.Group
        else -> ChatKind.Private
    }
