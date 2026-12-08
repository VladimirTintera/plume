package eu.tintera.plume.core.files

/**
 * Jméno souboru z cizího zdroje (odesílatel zprávy, poskytovatel sdíleného souboru) tak, aby
 * nemohlo vést mimo cílovou složku a šlo uložit na každé platformě:
 *
 * - **lomítka** (`/` i `\`) a znaky, které Windows ve jménu nedovolí (`<>:"|?*`), i řídicí
 *   znaky se nahradí podtržítkem — `../../.bashrc` z odesílatele by jinak vedlo ze Stažených
 *   jinam, a na desktopu s Windows by uložení s dvojtečkou selhalo;
 * - **`.` a `..`** (i jen tečky a mezery) nejsou jméno — dostanou [fallback];
 * - koncové tečky a mezery Windows ořízne samo a jméno by se změnilo, proto pryč hned.
 *
 * TDLib jméno odesílatele (`Document.file_name`) ze serveru nečistí — jeho `clean_filename` se
 * týká jen cest v jeho vlastní složce. Jedno pravidlo pro Android, iOS i desktop: dřív Android
 * čistil `/` i `\`, iOS jen `/` a desktop (Stažené) nic.
 */
fun safeFileName(name: String, fallback: String = "file"): String {
    val cleaned = name.map { char -> if (char in FORBIDDEN || char.code < 0x20) '_' else char }
        .joinToString("")
        .trimEnd('.', ' ')
    return if (cleaned.isBlank() || cleaned.all { it == '.' || it == ' ' }) fallback else cleaned
}

private val FORBIDDEN = setOf('/', '\\', '<', '>', ':', '"', '|', '?', '*')
