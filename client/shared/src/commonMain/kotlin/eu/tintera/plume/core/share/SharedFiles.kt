package eu.tintera.plume.core.share

import eu.tintera.plume.core.ui.PICK_LIMIT

/**
 * Vypadá sdílení jako export chatu (WhatsApp: `.txt` se všemi médii najednou)? Víc souborů
 * a mezi nimi `.txt`. Jestli to export opravdu je, pozná až konverzace (`ConversationImport`);
 * tady jde jen o to, aby se přílohy neořízly a nepřepočítaly — import je páruje podle jmen.
 *
 * Android i iOS ([sharedFileLimit]); [fileNames] jsou jména VŠECH sdílených souborů, `null`, když
 * jméno nejde zjistit.
 */
fun looksLikeChatExport(fileNames: List<String?>): Boolean =
    fileNames.size > 1 && fileNames.any { it?.endsWith(".txt", ignoreCase = true) == true }

/**
 * Kolik sdílených souborů se vezme: export chatu ([looksLikeChatExport]) až [EXPORT_FILE_LIMIT],
 * jinak strop výběru příloh [PICK_LIMIT].
 *
 * **Rozhoduje se z VŠECH sdílených souborů, ne z oříznutých.** iOS dřív napřed ořízl na
 * [PICK_LIMIT] a export poznal až potom, takže export s víc než sto soubory přišel o přílohy.
 */
fun sharedFileLimit(fileNames: List<String?>): Int =
    if (looksLikeChatExport(fileNames)) EXPORT_FILE_LIMIT else PICK_LIMIT

/** Kolik souborů se vezme ze sdílení, které vypadá jako export chatu (`.txt` s přílohami). */
const val EXPORT_FILE_LIMIT = 300
