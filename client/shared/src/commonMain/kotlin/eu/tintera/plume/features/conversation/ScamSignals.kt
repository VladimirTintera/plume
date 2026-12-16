package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.ai.ScamButton
import eu.tintera.plume.core.ai.ScamContext
import eu.tintera.plume.core.telegram.BotButtonKind
import eu.tintera.plume.core.telegram.ChatBar
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageEntityType
import eu.tintera.plume.core.telegram.SpamBar
import eu.tintera.plume.core.telegram.Verification
import eu.tintera.plume.core.ui.foldDiacritics
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Stojí zpráva za to, aby ji posoudil model? Levný předfiltr, který rozhoduje, kdy model vůbec
 * běží: odkaz a aspoň jedno typické slovo, nebo aspoň dvě typická slova. Běžná zpráva („v kolik
 * přijdeš?") se k modelu nedostane, takže ho nestojí baterii a nemůže u ní zmýlit.
 *
 * Slova se porovnávají bez diakritiky, většinou jako ZAČÁTEK slova („prihlas" chytí „přihlásit"
 * i „přihlášení"); krátká slova celá, jinak by „won" chytilo „wonderful". Počítají se i popisky
 * tlačítek pod zprávou a tlačítko s adresou je odkaz: podvod rád schová odkaz za „Ověřit účet".
 */
fun isScamCandidate(message: ChatMessage): Boolean {
    if (!isJudgeable(message)) return false
    val hits = scamWordHits(message)
    return hits >= 2 || (hasLink(message) && hits >= 1)
}

/**
 * Vydává se odesílatel zprávy za Telegram? Neověřený účet se jménem, které Telegram napodobuje
 * ([looksLikeTelegram]: „Telegarm", „Telegram Support", „Теlegram" s cyrilicí), a zpráva mluví
 * o účtu, ověření, kódu nebo má odkaz.
 *
 * Tohle pozná PRAVIDLO, ne model: znaky jsou jednoznačné, varování nečeká na stažený model
 * a nemůže se v něm splést. Oficiální účet Telegramu má fajfku ověření, a ten se neposuzuje
 * vůbec ([isJudgeable], `scamCheckApplies`).
 *
 * [senderName] je jméno, jak ho uživatel vidí — v soukromém chatu název chatu.
 */
fun impersonatesTelegram(senderName: String?, message: ChatMessage): Boolean {
    if (senderName == null || !isJudgeable(message) || !looksLikeTelegram(senderName)) return false
    return scamWordHits(message) >= 1 || hasLink(message)
}

/**
 * Napodobuje jméno „Telegram"? Po převodu podobných znaků (cyrilice, řecká písmena, číslice
 * za písmena, „rn" za „m") stačí, když některé slovo jména je od „telegram" nejvýš dvě úpravy
 * daleko (přehozená písmena jsou jedna), nebo když se „telegram" nejvýš o jednu úpravu skrývá
 * uvnitř jména slepeného dohromady („TelegarmSupport", „T.e.l.e.g.r.a.m").
 *
 * Vědomě chytí i „Telegraph" nebo „Telegraf" (jedna záměna od „telegra…"). Varování z toho
 * plyne jen u neověřeného účtu, který k tomu píše o účtu, ověření nebo posílá odkaz
 * ([impersonatesTelegram]), a takový soukromý účet jménem „Telegraf" je vzácnější než podvod.
 */
fun looksLikeTelegram(name: String): Boolean {
    val folded = unconfuse(foldDiacritics(name).lowercase())
    val words = WORD.findAll(folded).map { it.value }.filter { it.length >= 6 }
    if (words.any { editDistance(it, TELEGRAM) <= 2 }) return true
    val compact = folded.filter { it.isLetter() }
    return (TELEGRAM.length - 1..TELEGRAM.length + 1).any { size ->
        compact.windowed(size).any { editDistance(it, TELEGRAM) <= 1 }
    }
}

/**
 * Kontext pro model: kdo píše ([senderName]) a co o něm prozradil pruh proti spamu ([bar]) —
 * že píše poprvé, jak starý má účet a kdy změnil jméno. [nowSeconds] = teď (Unix čas).
 *
 * Změna jména se hlásí jen do měsíce: „změnil jméno před dvěma lety" nic neznamená, kdežto
 * „před 12 minutami" u účtu, který píše jako Telegram, je přesně to, co má model vědět.
 */
fun scamContextOf(senderName: String?, bar: ChatBar?, nowSeconds: Long): ScamContext {
    val spam = (bar as? SpamBar)?.takeIf { it.botInvite == null }
    val account = spam?.account
    val now = Instant.fromEpochSeconds(nowSeconds).toLocalDateTime(TimeZone.UTC)
    return ScamContext(
        senderName = senderName,
        firstContact = spam != null,
        accountAgeMonths = account?.registered?.let { reg ->
            ((now.year * 12 + now.month.ordinal + 1) - (reg.year * 12 + reg.month)).coerceAtLeast(0)
        },
        nameChangedDaysAgo = account?.nameChangedAt?.let { changed ->
            ((nowSeconds - changed) / SECONDS_PER_DAY).toInt().takeIf { it in 0..NAME_CHANGE_DAYS }
        },
    )
}

/** Tlačítka pod zprávou, jak je dostane model: popisek a adresa, když nějaká je. */
fun scamButtons(message: ChatMessage): List<ScamButton> =
    message.keyboard?.rows.orEmpty().flatten().map { ScamButton(it.text, buttonUrl(it.kind)) }

/** Neposuzuje se odchozí, servisní, prázdná ani od ověřeného odesílatele (banka s fajfkou). */
private fun isJudgeable(message: ChatMessage): Boolean =
    !message.isOutgoing && !message.isService && message.text.isNotBlank() &&
        message.senderVerification !is Verification.Verified

private fun scamWordHits(message: ChatMessage): Int {
    val buttons = message.keyboard?.rows.orEmpty().flatten().joinToString(" ") { it.text }
    val words = WORD.findAll(foldDiacritics("${message.text} $buttons").lowercase()).map { it.value }.toList()
    return SCAM_STEMS.count { stem -> words.any { it.startsWith(stem) } } + SCAM_WORDS.count { it in words }
}

private fun hasLink(message: ChatMessage): Boolean =
    message.entities.any { it.type is MessageEntityType.Link } || LINK.containsMatchIn(message.text) ||
        message.keyboard?.rows.orEmpty().flatten().any { buttonUrl(it.kind) != null }

private fun buttonUrl(kind: BotButtonKind): String? = when (kind) {
    is BotButtonKind.Url -> kind.url
    is BotButtonKind.WebApp -> kind.url
    is BotButtonKind.LoginUrl -> kind.url
    else -> null
}

/** Znaky, které vypadají jako latinka, převedené na ni (a „rn" / „vv" na „m" / „w"). */
private fun unconfuse(text: String): String =
    buildString(text.length) { text.forEach { append(CONFUSABLES[it] ?: it) } }
        .replace("rn", "m")
        .replace("vv", "w")

/**
 * Damerauova–Levenshteinova vzdálenost (varianta „optimal string alignment"): kolik vložení,
 * smazání, záměn a přehození dvou sousedních znaků dělí [a] a [b]. „Telegarm" je od „telegram"
 * jedna úprava, ne dvě.
 */
private fun editDistance(a: String, b: String): Int {
    val d = Array(a.length + 1) { IntArray(b.length + 1) }
    for (i in 0..a.length) d[i][0] = i
    for (j in 0..b.length) d[0][j] = j
    for (i in 1..a.length) {
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
            }
        }
    }
    return d[a.length][b.length]
}

private const val TELEGRAM = "telegram"
private const val SECONDS_PER_DAY = 86_400L
private const val NAME_CHANGE_DAYS = 30

/**
 * Podobné znaky. Zapsané escape sekvencemi jako tabulka diakritiky v `SearchHighlight.kt`:
 * jsou to data pro stroj, ne text pro uživatele.
 */
private val CONFUSABLES: Map<Char, Char> = buildMap {
    fun map(from: String, to: Char) = from.forEach { put(it, to) }
    // cyrilice (malá, po lowercase): а е о р с у х к м т і ј г
    map("а", 'a'); map("е", 'e'); map("о", 'o'); map("р", 'p'); map("с", 'c')
    map("у", 'y'); map("х", 'x'); map("к", 'k'); map("м", 'm'); map("т", 't')
    map("і", 'i'); map("ј", 'j'); map("г", 'r')
    // řecká: α ε ο ρ τ ι ν κ μ
    map("α", 'a'); map("ε", 'e'); map("ο", 'o'); map("ρ", 'p'); map("τ", 't')
    map("ι", 'i'); map("ν", 'v'); map("κ", 'k'); map("μ", 'm')
    // číslice a znaky za písmena
    map("0", 'o'); map("1|!", 'l'); map("3", 'e'); map("4@", 'a'); map("6", 'g'); map("5$", 's'); map("7", 't')
}

private val LINK = Regex("https?://|www\\.|t\\.me/", RegexOption.IGNORE_CASE)

/** Začátky slov typických pro podvody, česky (bez diakritiky) a anglicky. */
private val SCAM_STEMS = listOf(
    // čeština
    "overit", "overen", "overte", "overuj", "overov", "neoverov", "ucet", "uctu", "heslo", "hesla",
    "prihlas", "vyhr", "vyher", "platb", "zaplat", "bank", "kart", "investi", "krypto", "bitcoin",
    "zablok", "pozastav", "omez", "darek", "darku", "zdarma", "balik", "zasilk", "doplat", "vyzvedn",
    "odmen",
    // angličtina
    "verif", "account", "card", "password", "login", "winner", "prize", "gift", "payment", "invest",
    "crypto", "suspend", "claim", "wallet", "parcel", "deliver", "reward", "urgent", "restrict",
)

/** Krátká slova, která se porovnávají celá. */
private val SCAM_WORDS = setOf("kod", "kodu", "kodem", "won", "free", "code")
