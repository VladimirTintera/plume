package eu.tintera.plume.core.ai

// Prompt je text pro MODEL, ne pro uživatele: česká slova v literálech sem patří, do
// composeResources ne. Nese to JMÉNO SOUBORU — `verifyNoHardcodedText` vypíná pravidlo
// o diakritice souborům `…Prompt.kt` v `core/ai`, a jen jim; slot v UI hlídá i tady.
// Nový prompt se proto musí jmenovat stejně. Proč to tak je: „Jazyky" v CLAUDE.md.

/** Delší zpráva se modelu nedává; podvod se pozná ze začátku a prompt by se natahoval. */
const val MAX_SCAM_MESSAGE_CHARS = 1_000

/**
 * Druh podvodu, před kterým se varuje. Uživatel dostane NAŠI větu podle druhu, ne text od
 * modelu: věta od modelu by mohla být v jiném jazyce, nesmyslná, nebo by zprávu „vysvětlovala"
 * tónem, za který aplikace nemůže ručit.
 */
enum class ScamKind {
    /** Chce přihlášení, ověření účtu, kód nebo heslo. */
    Phishing,

    /** Výhra, dárek, soutěž, které se musí „vyzvednout". */
    Prize,

    /** Peníze: investice, kryptoměny, doplatek za balík, naléhavá platba. */
    Money,

    /**
     * Neověřený odesílatel se jménem jako Telegram („Telegarm", „Telegram Support") píše
     * o účtu nebo ověření. Pozná to PRAVIDLO (`impersonatesTelegram`), ne model: znaky jsou
     * jednoznačné a varování nesmí čekat, až se model stáhne. Model tenhle druh nikdy nevrací.
     */
    Impersonation,
}

/** Druhy, mezi kterými volí model; [ScamKind.Impersonation] mezi nimi není. */
private val MODEL_KINDS = listOf(ScamKind.Phishing, ScamKind.Prize, ScamKind.Money)

/** Nejvýš tolik tlačítek pod zprávou dostane model; víc by jen natahovalo prompt. */
private const val MAX_SCAM_BUTTONS = 6

/** Delší adresa tlačítka se zkrátí; doména a začátek cesty stačí. */
private const val MAX_SCAM_URL_CHARS = 120

/**
 * Co aplikace ví o odesílateli a zprávě mimo její text — jako kontext pro [scamPrompt].
 * Malý model se z holého textu rozhoduje hůř: falešné „oznámení o účtu" od čerstvého účtu
 * jménem „Telegarm" s tlačítkem na cizí web je jasné až s tím, kdo a kam.
 *
 * Všechno je volitelné; co aplikace neví, model nedostane (žádné „unknown" řádky).
 */
data class ScamContext(
    /** Jméno odesílatele, jak ho uživatel vidí. */
    val senderName: String? = null,
    /** Píše poprvé někdo, kdo není v kontaktech (pruh proti spamu nad konverzací). */
    val firstContact: Boolean = false,
    /** Před kolika měsíci si odesílatel založil účet; `null` = neví se. */
    val accountAgeMonths: Int? = null,
    /** Před kolika dny změnil jméno; `null` = neví se nebo dávno. */
    val nameChangedDaysAgo: Int? = null,
    /** Tlačítka pod zprávou: popisek a adresa (u tlačítka, které nikam nevede, `null`). */
    val buttons: List<ScamButton> = emptyList(),
)

/** Tlačítko pod zprávou, jak ho vidí model: popisek a kam vede. */
data class ScamButton(val text: String, val url: String?)

/**
 * Prompt pro klasifikaci jedné příchozí zprávy.
 *
 * - **Odpověď je jedno slovo** (`SAFE`, `PHISHING`, `PRIZE`, `MONEY`, `UNSURE`). Z věty by se
 *   verdikt dolovat musel a model by ho rád obalil vysvětlením.
 * - **`UNSURE` je výslovná možnost**, ne zbytková: varování u legitimní zprávy je horší než
 *   žádné (roadmapa), takže model dostane cestu, jak se vyjádřit, aniž by varoval.
 * - Instrukce anglicky ze stejného důvodu jako u [summaryPrompt]: malé modely je drží líp,
 *   a zpráva sama může být v jakémkoli jazyce.
 * - [structured] = odpověď přijde jako [ScamAnswer] (`generateAnswer`); prompt pak o formátu
 *   mlčí a povolené hodnoty dá modelu schéma.
 */
fun scamPrompt(text: String, structured: Boolean = false, context: ScamContext = ScamContext()): String = buildString {
    appendLine("You protect a user of a chat app from scams. Classify the incoming message below.")
    appendLine()
    appendLine("Message:")
    appendLine("\"\"\"")
    appendLine(text.take(MAX_SCAM_MESSAGE_CHARS))
    appendLine("\"\"\"")
    appendLine()
    appendContext(context)
    appendLine(if (structured) "Choose the verdict:" else "Answer with exactly one word:")
    appendLine("PHISHING - it asks the user to log in, verify or unlock an account, scan a QR code, or send a code or password")
    appendLine("PRIZE - it claims the user won something or gets a free gift they must claim, pay for, or log in for")
    appendLine("MONEY - it pushes an investment, crypto, a fee for a parcel or delivery, or an urgent payment to a stranger")
    appendLine("SAFE - an ordinary message, including real notices, friends talking about money, codes or links")
    appendLine("UNSURE - anything you are not sure about")
    appendLine("Only answer PHISHING, PRIZE or MONEY when the message is clearly a scam. When in doubt, answer UNSURE.")
    if (!structured) append("Answer:")
}.trimEnd()

/**
 * Verdikt z výstupu modelu, nebo `null` — tedy mlčet. Tolerantní k obalu (model přidá tečku,
 * uvozovky, malá písmena), ale **varuje jen při jednoznačné odpovědi**: když výstup jmenuje víc
 * druhů nebo zároveň `SAFE` / `UNSURE`, model si jistý není a varování by bylo hádání.
 */
fun parseScamVerdict(output: String): ScamKind? {
    val words = WORD.findAll(output.uppercase()).map { it.value }.toSet()
    if ("SAFE" in words || "UNSURE" in words) return null
    val kinds = MODEL_KINDS.filter { it.name.uppercase() in words }
    return kinds.singleOrNull()
}

/**
 * Kontext o odesílateli pod zprávou. Fakta, ne závěry: co z nich plyne, říká jediná věta na
 * konci, a ta výslovně brání tomu, aby model varoval jen kvůli neznámému odesílateli — cizí
 * lidé píšou běžně a varování u legitimní zprávy je horší než žádné.
 *
 * Jméno a popisky tlačítek píše odesílatel, proto jsou v uvozovkách stejně jako zpráva.
 */
private fun StringBuilder.appendContext(context: ScamContext) {
    val facts = buildList {
        context.senderName?.takeIf { it.isNotBlank() }?.let { add("Sender name: \"${it.take(64)}\"") }
        if (context.firstContact) add("The sender is not in the user's contacts and is writing for the first time.")
        context.accountAgeMonths?.let { months ->
            add(if (months < 1) "The sender's account was created this month." else "The sender's account was created $months months ago.")
        }
        context.nameChangedDaysAgo?.let { days ->
            add(if (days < 1) "The sender changed their name today." else "The sender changed their name $days days ago.")
        }
        context.buttons.take(MAX_SCAM_BUTTONS).forEach { button ->
            val target = button.url?.let { " -> ${it.take(MAX_SCAM_URL_CHARS)}" }.orEmpty()
            add("Button under the message: \"${button.text.take(64)}\"$target")
        }
    }
    if (facts.isEmpty()) return
    appendLine("What the app knows about the sender:")
    facts.forEach { appendLine("- $it") }
    appendLine("A stranger, a new account or a name like a company or Telegram makes a scam more likely, but is not a scam by itself.")
    appendLine()
}

private val WORD = Regex("[A-Z]+")

/** Verdikt ze strukturované odpovědi — týmiž pravidly jako z textu ([parseScamVerdict]). */
fun scamVerdictOf(answer: ScamAnswer): ScamKind? = parseScamVerdict(answer.verdict.orEmpty())
