package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType
import eu.tintera.plume.core.ui.foldDiacritics
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Něco ve zprávě, s čím jde něco udělat — za tím je ikonka u zprávy a sheet s akcemi
 * (`MessageContextSheet`).
 */
sealed interface ContextFinding {
    /** Termín → událost v kalendáři. */
    data class Event(
        val start: LocalDateTime,
        /** Datum bez času („12. 10.") — celodenní událost. */
        val allDay: Boolean,
        val title: String,
        /** Místo; jen od modelu, pravidla ho nehledají. */
        val place: String? = null,
        /** Celý text zprávy, jde do popisu události. */
        val description: String,
        /** Název a místo doplnil a termín potvrdil model v zařízení. */
        val fromModel: Boolean = false,
    ) : ContextFinding

    /** Číslo účtu → QR platba a kopírování údajů. */
    data class Payment(
        /** Účet jako IBAN bez mezer; QR platba jinou podobu nezná. */
        val iban: String,
        /** Účet tak, jak se ukazuje: české číslo („19-2000145399/0800"), jinak IBAN po čtveřicích. */
        val account: String,
        /** Částka s desetinnou tečkou („1250.50"), nebo `null`, když ve zprávě není jednoznačná. */
        val amount: String? = null,
        /** Měna k [amount] (ISO 4217). */
        val currency: String? = null,
        val variableSymbol: String? = null,
    ) : ContextFinding

    /** Adresa → mapy. [text] je adresa tak, jak ve zprávě stojí („Vinohradská 12, Praha 2"). */
    data class Address(val text: String) : ContextFinding

    /**
     * Telefon nebo e-mail → uložit do kontaktů. [name] jen tam, kde ve zprávě jasně stojí u čísla
     * („Jan Novák: 602 123 456"); jinak ho uživatel vyplní v editoru kontaktu.
     */
    data class Contact(val name: String?, val phone: String?, val email: String?) : ContextFinding

    /** Číslo letu → stav letu. [airline] je kód IATA („OK"), [number] číslo („123"). */
    data class Flight(
        val airline: String,
        val number: String,
        /**
         * Čas letu ze zprávy (termín, který v ní našla pravidla), nebo `null` — stav letu se jinde
         * nezjistí. S ním jde let do kalendáře.
         */
        val at: LocalDateTime? = null,
        /** Ze zprávy je jen den, ne čas. */
        val allDay: Boolean = false,
        /** Čas je PŘÍLET („přistání ve 14:30"), ne odlet. */
        val arrival: Boolean = false,
        /** Letiště odletu a příletu z trasy ve zprávě („PRG → LHR"), kódy IATA z [AIRPORTS]. */
        val from: String? = null,
        val to: String? = null,
        /** Druhý čas ve zprávě s odletem — přistání („odlet 9:40, přílet 10:55"), místní čas letiště [to]. */
        val landsAt: LocalDateTime? = null,
    ) : ContextFinding {
        /** Jak se let píše na palubní vstupence a hledá: „OK123". */
        val code: String get() = airline + number
    }

    /** Wi-Fi s heslem → připojit (Android), zkopírovat heslo, QR kód sítě pro jiný telefon. */
    data class Wifi(val ssid: String, val password: String) : ContextFinding

    /** Kód rezervace (letenka, hotel, vlak) — do schránky, kde ho chce web nebo aplikace dopravce. */
    data class Booking(val value: String) : ContextFinding

    /** Kód ke zkopírování (slevový, ke dveřím, ověřovací) — jedním ťuknutím do schránky. */
    data class Code(val value: String) : ContextFinding

    /**
     * Částka v cizí měně → převod na měnu uživatele. [shown] je, jak ve zprávě stála („120 €"),
     * [amount] totéž jako číslo, [currency] kód ISO 4217.
     */
    data class Money(
        val shown: String,
        val amount: Double,
        val currency: String,
        /**
         * Měna je odhad z dvojznačné značky (`¥` = jen, nebo jüan; „pounds" = libry, nebo váha),
         * kterou okolí zprávy nerozhodlo. Sheet pak měnu řekne a nabídne i druhou možnost.
         */
        val assumed: Boolean = false,
    ) : ContextFinding

    /**
     * Míra v jednotkách „druhé" soustavy → převod („65 palců" ≈ 165,1 cm metrickému uživateli,
     * „5 km" ≈ 3,1 mi americkému). [shown] jak stála ve zprávě, [value] číslo, [unit] jednotka.
     */
    data class Measure(val shown: String, val value: Double, val unit: MeasureUnit) : ContextFinding

    /** Číslo zásilky → sledování u dopravce. */
    data class Parcel(val carrier: ParcelCarrier, val number: String) : ContextFinding
}

enum class ParcelCarrier {
    /** Česká pošta: mezinárodní formát S10 končící `CZ`. */
    CzechPost,

    /** Zásilkovna (Packeta): `Z` a deset číslic. */
    Packeta,

    /** PPL: jedenáct číslic, jen se slovem „PPL" poblíž (holé číslo od telefonu nerozeznáš). */
    Ppl,

    /** DPD: čtrnáct číslic, jen se slovem „DPD" poblíž. */
    Dpd,

    /** S10 z jiné země; sleduje se přes 17TRACK, který zná pošty celého světa. */
    International,
}

/** Termín ze zprávy, než ho případně posoudí model. */
data class EventCandidate(
    val start: LocalDateTime,
    val allDay: Boolean,
    /**
     * Pravidla si jsou jistá sama: den I čas, datum číslem, nebo termín od Telegramu. Jen čas
     * („v 15:00") nebo jen den („v pátek") jistý není — „v 15:00 jsem byl u doktora" schůzka
     * není. Nejistý termín se nabídne, jen když ho potvrdí model.
     */
    val certain: Boolean,
)

/** Co pravidla ve zprávě našla. Levné a bez modelu; zbytek skládá [contextFindings]. */
data class MessageContext(
    val event: EventCandidate? = null,
    val payments: List<ContextFinding.Payment> = emptyList(),
    val addresses: List<ContextFinding.Address> = emptyList(),
    val contacts: List<ContextFinding.Contact> = emptyList(),
    val flights: List<ContextFinding.Flight> = emptyList(),
    val wifi: ContextFinding.Wifi? = null,
    val bookings: List<ContextFinding.Booking> = emptyList(),
    val codes: List<ContextFinding.Code> = emptyList(),
    val money: List<ContextFinding.Money> = emptyList(),
    val measures: List<ContextFinding.Measure> = emptyList(),
    val parcels: List<ContextFinding.Parcel> = emptyList(),
) {
    val isEmpty: Boolean
        get() = event == null && payments.isEmpty() && addresses.isEmpty() && contacts.isEmpty() &&
            flights.isEmpty() && wifi == null && bookings.isEmpty() && codes.isEmpty() && money.isEmpty() && measures.isEmpty() &&
            parcels.isEmpty()
}

/**
 * Rozpoznání kontextu zprávy pravidly — termín, účet, zásilka. Česky i anglicky, bez modelu:
 * pravidla jdou otestovat, běží všude (i na iOS a bez AI) a nic se kvůli nim nikam neposílá.
 *
 * - **Termín** bere pravidla připomínky ([textTime]) a termín, který ve zprávě vyznačil sám
 *   Telegram (`MessageEntityType.DateTime`, přesný okamžik).
 * - **Účet** jen ověřený kontrolním součtem: české číslo s kódem banky ze seznamu ČNB
 *   ([BANK_CODES]), IBAN přes modulo 97. „Č. j. 1234/2025" tak účtem není.
 * - **Adresa** jen s jasnou stavbou: ulice, číslo, čárka a město, a k tomu PSČ, nebo ulice, která
 *   jako ulice vypadá („Vinohradská", „nám. Míru", „Na Příkopě"); anglicky číslo, název a druh
 *   ulice („221B Baker Street"). „Kapitola 12, Praha" adresou není.
 * - **Kontakt** z telefonů a e-mailů, které ve zprávě vyznačil Telegram (`tel:`, `mailto:`), a kde
 *   značka chybí, z mezinárodního čísla nebo českých devíti číslic. Číslo, které je kusem účtu,
 *   kontaktem není.
 * - **Let** jen s kódem známé letecké společnosti ([AIRLINES]) a slovem o letu ve zprávě („let",
 *   „odlet", „letiště", „flight", „gate"…). Samo „OK 123" nebo „LO 5" je spíš cokoli jiného.
 * - **Wi-Fi** jen s názvem sítě I heslem o 8–63 znacích (víc ani míň WPA nedovolí):
 *   „Wi-Fi: Plume_Home, heslo: tajne1234", nebo zápis z QR kódu `WIFI:S:…;P:…;;`.
 * - **Kód rezervace** za „rezervace", „číslo rezervace", „booking", „confirmation", „PNR"…:
 *   5–16 znaků z velkých písmen a číslic (i s tečkami, „4123.456.789"), čistě číselný 6–12 číslic.
 *   Tatáž hodnota se pak nenabízí ještě jako obecný kód.
 * - **Kód** jen za klíčovým slovem („kód", „code", „voucher", „promo", „kupón", „PIN") a jen
 *   z velkých písmen a číslic: číselný 3–8 číslic, smíšený 4–16 znaků. **Ve zprávě, která
 *   zmiňuje Telegram, žádný** — přihlašovací kód Telegramu se nikam nekopíruje (ověřovací
 *   kód je přesně to, co podvodník chce, a zprávy od služby Telegramu akce nemají vůbec).
 * - **Cizí měna** jen se značkou nebo kódem u čísla („120 €", „$45", „300 PLN", „2 500 Ft")
 *   a jen jiná než [homeCurrency] — korunu Čechovi převádět nemá smysl.
 * - **Jednotky** jen té soustavy, kterou uživatel NEpoužívá ([metric]): metrickému míle, stopy,
 *   palce, libry, unce, galony, °F a mph; americkému km, m, cm, kg, g, litry, °C a km/h.
 * - **Zásilka** jen ve formátu, který dopravce jednoznačně určí: S10 s kontrolní číslicí
 *   a Zásilkovna. Holá čísla PPL (11 číslic) a DPD (14) kontrolní součet nemají a od telefonu
 *   nebo čísla objednávky je nerozeznáš — berou se jen se jménem dopravce poblíž
 *   ([CARRIER_WINDOW] znaků), napsaným velkými písmeny („ppl" je v angličtině „people").
 */
fun findMessageContext(
    text: String,
    entities: List<MessageEntity>,
    sentAt: LocalDateTime,
    zone: TimeZone,
    /** Měna uživatele (`homeCurrency`); částky v ní se nepřevádějí. `null` = převádí se všechno. */
    homeCurrency: String? = null,
    /** Používá uživatel metrické jednotky? Převádějí se jen jednotky té druhé soustavy. */
    metric: Boolean = true,
): MessageContext {
    if (text.isBlank()) return MessageContext()
    val payments = payments(text)
    val bookings = bookings(text)
    val event = eventCandidate(text, entities, sentAt, zone)
    return MessageContext(
        event = event,
        payments = payments,
        addresses = addresses(text),
        contacts = contacts(text, entities, payments),
        // Termín ve zprávě s letem je čas letu. Stačí i nejistý („let OK 123 v 9:40"): že jde
        // o let, víme z čísla letu, model to potvrzovat nemusí.
        flights = flights(text).map { flight ->
            val timed = event?.let { flight.copy(at = it.start, allDay = it.allDay) } ?: flight
            // Dva časy u odletu: druhý je přistání, ve stejný den (přes půlnoc dopočítá [schedule]).
            val landing = CLOCK_TIME.findAll(text).drop(1).firstOrNull()
                ?.takeIf { !timed.arrival && !timed.allDay && timed.at != null }
                ?.let { match -> runCatching { LocalTime(match.groupValues[1].toInt(), match.groupValues[2].toInt()) }.getOrNull() }
            timed.copy(landsAt = landing?.let { timed.at!!.date.atTime(it) })
        },
        wifi = wifi(text),
        bookings = bookings,
        codes = codes(text, payments).filterNot { code -> bookings.any { it.value == code.value } },
        money = money(text, homeCurrency),
        measures = measures(text, metric),
        parcels = parcels(text),
    )
}

/**
 * Co se uživateli nabídne. Termín podle posudku modelu [verdict]:
 *
 * - **bez posudku** (AI vypnutá, model nepřipravený) a **dokud model posuzuje** jen jistý termín
 *   z pravidel. Nejistý by naskočil a po odmítnutí zmizel; jistý model odmítne zřídka, a čekat
 *   na něj by znamenalo ikonku o vteřiny později u každé schůzky,
 * - **potvrzený** i s názvem a místem od modelu, **odmítnutý** vůbec.
 *
 * Termín, který už minul ([now]), se nenabízí: do kalendáře nepatří.
 */
fun MessageContext.contextFindings(
    text: String,
    verdict: EventVerdict?,
    now: LocalDateTime,
): List<ContextFinding> = buildList {
    // Let, jehož čas už minul, do kalendáře nepatří; stav letu a číslo ke zkopírování zůstanou.
    val timedFlights = flights.map { flight ->
        val at = flight.at ?: return@map flight
        val passed = if (flight.allDay) at.date < now.date else at <= now
        if (passed) flight.copy(at = null) else flight
    }
    // Termín, který nese let, se nenabízí ještě jednou jako obecná událost („přistání na letišti").
    val flightCarriesTime = timedFlights.any { it.at != null }
    event?.takeIf { !flightCarriesTime && if (it.allDay) it.start.date >= now.date else it.start > now }?.let { candidate ->
        val fallback = ContextFinding.Event(
            start = candidate.start,
            allDay = candidate.allDay,
            title = eventTitle(text),
            description = text.trim(),
        )
        when (verdict) {
            null, EventVerdict.Unavailable, EventVerdict.Pending -> if (candidate.certain) add(fallback)
            EventVerdict.Rejected -> Unit
            is EventVerdict.Confirmed -> add(
                fallback.copy(
                    title = verdict.title ?: fallback.title,
                    place = verdict.place,
                    fromModel = true,
                ),
            )
        }
    }
    addAll(payments)
    addAll(addresses)
    addAll(contacts)
    addAll(timedFlights)
    wifi?.let(::add)
    addAll(bookings)
    addAll(codes)
    addAll(money)
    addAll(measures)
    addAll(parcels)
}

/** Posudek termínu modelem v zařízení (`MessageContexts`). */
sealed interface EventVerdict {
    /** Model zprávu teprve posoudí. */
    data object Pending : EventVerdict

    /** Model nejde použít (není připravený, selhal) — platí pravidla. */
    data object Unavailable : EventVerdict

    /** Je to schůzka nebo událost; název a místo, když je model dal. */
    data class Confirmed(val title: String?, val place: String?) : EventVerdict

    /** Není to nic do kalendáře („v 15:00 jsem byl u doktora"). */
    data object Rejected : EventVerdict
}

/** Odkaz na sledování zásilky; [language] je jazyk aplikace (Zásilkovna má stránku česky i anglicky). */
/**
 * Místo události pro mapy, nebo `null`, když s ním mapy neporadí. Model ho bere ze zprávy, jak
 * stálo, a bývá vágní („letišti", „u kina", samotné „Kotvy") — mapy pak ukážou něco náhodného
 * v okolí. Nabízí se jen místo, které vypadá jako adresa nebo vlastní jméno: s číslem („Vinohradská
 * 12", PSČ) nebo víc slov s vlastním jménem dál než na začátku („na Černém Mostě u kina",
 * „Café Louvre", „U Fleků"). Samotné místo se v kartě ukazuje dál — jen tlačítko map ne.
 */
fun ContextFinding.Event.mapsQuery(): String? {
    val text = place?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (text.any { it.isDigit() }) return text
    val words = text.split(' ', ',').filter { it.isNotBlank() }
    // Velké písmeno až od druhého slova: první může být velké jen proto, že model začal větou
    // („Na letišti"), kdežto „U Fleků" nebo „Náměstí Míru" mají vlastní jméno dál.
    return text.takeIf { words.drop(1).any { it.first().isUpperCase() } }
}

/**
 * Stav letu na FlightAware. Bere kód IATA („BA117") a sám ho převede na ICAO; ověřeno curlem
 * (Flightradar24 robotům vrací 403, takže se ověřit nedal).
 */
fun ContextFinding.Flight.trackingUrl(): String = "https://www.flightaware.com/live/flight/$code"

/**
 * Síť jako text QR kódu (`WIFI:T:WPA;S:…;P:…;;`), jak ho čte fotoaparát Androidu i iPhonu.
 * Zpětné lomítko, středník, čárka, dvojtečka a uvozovky se escapují lomítkem.
 */
fun ContextFinding.Wifi.qrText(): String = "WIFI:T:WPA;S:${wifiEscape(ssid)};P:${wifiEscape(password)};;"

private fun wifiEscape(value: String): String = buildString {
    value.forEach { char ->
        if (char in WIFI_SPECIAL) append('\\')
        append(char)
    }
}

private const val WIFI_SPECIAL = "\\;,:\""

fun ContextFinding.Parcel.trackingUrl(language: String): String = when (carrier) {
    ParcelCarrier.CzechPost -> "https://www.postaonline.cz/trackandtrace/-/zasilka/cislo?parcelNumbers=$number"
    ParcelCarrier.Packeta -> "https://tracking.packeta.com/${if (language == "cs") "cs" else "en"}/$number"
    ParcelCarrier.International -> "https://t.17track.net/en#nums=$number"
    // Adresy z vlastních stránek dopravců: PPL `tntSearchUrlCs/En` na ppl.cz s parametrem
    // `shipmentId`, DPD z vyhledávacího pole na dpd.com/cz (`lang=cz`, ne `cs`).
    ParcelCarrier.Ppl ->
        if (language == "cs") "https://www.ppl.cz/vyhledat-zasilku?shipmentId=$number"
        else "https://www.ppl.cz/en/track-a-shipment?shipmentId=$number"
    ParcelCarrier.Dpd ->
        "https://www.dpdgroup.com/cz/mydpd/my-parcels/search?lang=${if (language == "cs") "cz" else "en"}&parcelNumber=$number"
}

/**
 * QR platba (formát SPAYD, „QR Platba" České bankovní asociace), jak ji čtou české bankovní
 * aplikace. Hvězdička je v SPAYD oddělovač, takže v hodnotách být nesmí — žádná z nich ji
 * nenese (IBAN, číslo, kód měny, číslice).
 */
fun ContextFinding.Payment.spayd(): String = buildString {
    append("SPD*1.0*ACC:").append(iban)
    amount?.let { append("*AM:").append(it) }
    currency?.takeIf { amount != null }?.let { append("*CC:").append(it) }
    variableSymbol?.let { append("*X-VS:").append(it) }
}

/** Název události bez modelu: první řádek zprávy, zkrácený na celé slovo. */
internal fun eventTitle(text: String): String {
    val line = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
        .replace(WHITESPACE, " ")
    if (line.length <= MAX_TITLE_CHARS) return line
    val cut = line.take(MAX_TITLE_CHARS).substringBeforeLast(' ').ifEmpty { line.take(MAX_TITLE_CHARS) }
    return cut.trimEnd(',', '.', ';', ':', '-', ' ') + "…"
}

private fun eventCandidate(
    text: String,
    entities: List<MessageEntity>,
    sentAt: LocalDateTime,
    zone: TimeZone,
): EventCandidate? {
    // Termín od Telegramu je přesný okamžik, který pisatel výslovně vložil — jistější už nebude.
    entities.firstNotNullOfOrNull { it.type as? MessageEntityType.DateTime }?.let { stamp ->
        val at = Instant.fromEpochSeconds(stamp.unixTime).toLocalDateTime(zone)
        return EventCandidate(at, allDay = false, certain = true)
    }
    // Minulost („včera v 15:00 jsem byl…") do kalendáře nepatří. Pravidla vztažné „včera" neznají
    // a čas by posunula na příští den; model to pak posoudil jako schůzku (Gemma 4 E2B).
    if (PAST.containsMatchIn(foldDiacritics(text).lowercase())) return null
    val time = textTime(text, sentAt) ?: return null
    return when {
        time.hasDay && (time.hasClock || time.hasPart) -> EventCandidate(time.at, allDay = false, certain = true)
        // Datum číslem bez času („narozeniny 12. 10.") je celodenní událost.
        time.hasDate -> EventCandidate(time.at, allDay = true, certain = true)
        // Jen čas: rozhodne model. Český minulý čas („volal jsem ti v 9:30") ale ne — model ho
        // za schůzku vydával i s příkladem v promptu (Gemma 4 E2B). U termínu se dnem se
        // nekontroluje: „domluvili jsme se na zítra v 15" je minulý čas a přitom schůzka.
        time.hasClock && !PAST_TENSE.containsMatchIn(foldDiacritics(text).lowercase()) ->
            EventCandidate(time.at, allDay = false, certain = false)
        else -> null
    }
}

private const val MAX_TITLE_CHARS = 60
internal const val MAX_ACCOUNTS = 2
internal const val MAX_PARCELS = 3
internal const val PPL_DIGITS = 11
internal const val DPD_DIGITS = 14

/** Jak daleko (ve znacích) od čísla smí stát jméno dopravce, aby se číslo bralo jako zásilka. */
internal const val CARRIER_WINDOW = 80
internal const val MAX_ADDRESSES = 2
internal const val MAX_CONTACTS = 2
internal const val MAX_FLIGHTS = 2
internal const val MAX_CODES = 2
internal const val MAX_BOOKINGS = 2
internal const val MAX_MONEY = 2
internal const val MAX_MEASURES = 3
internal const val MIN_PHONE_DIGITS = 9
internal const val MAX_PHONE_DIGITS = 15
internal const val MIN_IBAN = 15
internal const val MAX_IBAN = 34

private val WHITESPACE = Regex("\\s+")

internal val ACCOUNT_WEIGHTS = listOf(6, 3, 7, 9, 10, 5, 8, 4, 2, 1)
internal val S10_WEIGHTS = listOf(8, 6, 4, 2, 3, 5, 9, 7)

internal val CZECH_ACCOUNT = Regex("(?<![\\d/-])(?:(\\d{1,6})-)?(\\d{2,10})/(\\d{4})(?![\\d/])")
internal val IBAN = Regex("(?<![A-Za-z0-9])[A-Z]{2}\\d{2}(?: ?[A-Z0-9]{4}){2,7}(?: ?[A-Z0-9]{1,3})?(?![A-Za-z0-9])")

/**
 * Český minulý čas: příčestí na -l s pomocným slovesem („volal jsem", „jsem tam byl"). Jen pro
 * termín bez dne, viz [eventCandidate].
 */
private val PAST_TENSE = Regex(
    "(?<![\\p{L}])(?:\\p{L}+(?:l|la|li|lo|ly)\\s+(?:jsem|jsi|jsme|jste)|(?:jsem|jsi|jsme|jste)\\s+(?:\\p{L}+\\s+)?\\p{L}+(?:l|la|li|lo|ly))(?![\\p{L}])",
)

/** Slova minulosti, česky bez diakritiky a anglicky. */
private val PAST = Regex(
    "(?<![\\p{L}])(?:vcera|vcerejs\\p{L}*|predevcirem|minul(?:y|ou|e|eho|ym)|yesterday|last (?:week|night|month|year|monday|tuesday|wednesday|thursday|friday|saturday|sunday)|ago)(?![\\p{L}])",
)

/** Velkým písmenem začínající slovo, i se spojovníkem („Frydek-Mistek"). */
internal const val CAP_WORD = "\\p{Lu}[\\p{L}\\-]*"

/** Město: slovo, a za ním nejvýš číslo obvodu („Praha 10") nebo „nad/pod X" („Usti nad Labem"). */
internal const val CITY = "$CAP_WORD(?:\\s\\d{1,2}(?![\\d/])|\\s(?:nad|pod)\\s$CAP_WORD)?"

/** Slovo: souvislý úsek písmen a číslic (sdílí ho rozpoznání kontextu i varování před podvodem). */
internal val WORD = Regex("[\\p{L}\\p{N}]+")

/** Čas s dvojtečkou („9:40", „10:55") — pro druhý čas ve zprávě s letem (přistání). */
private val CLOCK_TIME = Regex("(?<![\\d.:])([01]?\\d|2[0-3]):([0-5]\\d)(?![\\d.:])")

/**
 * Kódy IATA běžných leteckých společností (Evropa a největší světové). Chybějící kód jen znamená,
 * že se let nerozpozná. `VS` (Virgin Atlantic) tu schválně není: v češtině je to variabilní symbol.
 */
internal val AIRLINES = setOf(
    "OK", "QS", "FR", "W6", "W4", "U2", "LH", "LX", "OS", "LO", "AF", "KL", "BA", "IB", "VY", "SK",
    "AY", "TK", "PC", "EK", "QR", "EY", "LY", "A3", "TP", "SN", "EI", "DY", "D8", "EW", "HV", "TO",
    "X3", "BY", "LS", "AZ", "JU", "RO", "FB", "OU", "BT", "LG", "UA", "AA", "DL", "AC", "B6", "NH",
    "JL", "CX", "SQ", "QF", "ET", "MS", "SV", "AI", "CA", "MU", "CZ", "KE", "OZ", "TG", "VN", "NZ",
    "LA", "AV", "AM", "WN", "G9", "FZ", "XQ", "KM", "V7", "EN", "DE", "PS", "4U", "WK", "BJ", "J2",
)

/** Hodnota: v uvozovkách (i českých), nebo bez nich do mezery, čárky či středníku. */
internal const val WIFI_VALUE = "(?:\"([^\"\\n]{1,63})\"|\u201e([^\u201c\"\\n]{1,63})[\u201c\"]|([^\\s,;\"]{1,63}))"

/**
 * Pár slov mezi klíčovým slovem a dvojtečkou („Wi-Fi na chatě: …", „heslo do sítě doma: …").
 * V alternativě PRVNÍ: kratší varianta by jinak uspěla s hodnotou „na" a regulár by se k této
 * už nevrátil (filtr hodnoty běží až po nálezu).
 */
internal const val WIFI_WORDS_COLON = "(?:\\s+[\\p{L}\\-]+){1,3}\\s*:"

/** Číslo s tisíci (mezerou, tečkou, čárkou) a nejvýš dvěma desetinnými místy. */
internal const val MONEY_NUMBER = "(\\d{1,3}(?:[ \\u00A0\\u202F,.]\\d{3})+(?:[.,]\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)"

internal val UNIT_WORDS: Map<String, MeasureUnit> = buildMap {
    listOf("km/h", "kmh").forEach { put(it, MeasureUnit.KilometersPerHour) }
    put("mph", MeasureUnit.MilesPerHour)
    listOf("\u00B0F", "\u2109").forEach { put(it, MeasureUnit.Fahrenheit) }
    listOf("\u00B0C", "\u2103").forEach { put(it, MeasureUnit.Celsius) }
    listOf("miles", "mile", "mi").forEach { put(it, MeasureUnit.Mile) }
    listOf("feet", "foot", "ft").forEach { put(it, MeasureUnit.Foot) }
    listOf("inches", "inch", "palec").forEach { put(it, MeasureUnit.Inch) }
    listOf("yards", "yard", "yd").forEach { put(it, MeasureUnit.Yard) }
    listOf("pounds", "pound", "lbs", "lb").forEach { put(it, MeasureUnit.Pound) }
    listOf("ounces", "ounce", "oz").forEach { put(it, MeasureUnit.Ounce) }
    put("floz", MeasureUnit.FluidOunce)
    listOf("gallons", "gallon", "gal").forEach { put(it, MeasureUnit.Gallon) }
    put("km", MeasureUnit.Kilometer)
    put("m", MeasureUnit.Meter)
    put("cm", MeasureUnit.Centimeter)
    put("kg", MeasureUnit.Kilogram)
    put("g", MeasureUnit.Gram)
    put("ml", MeasureUnit.Milliliter)
    listOf("l", "L", "liters", "litres", "liter", "litre").forEach { put(it, MeasureUnit.Liter) }
}

internal val S10 = Regex("(?<![A-Za-z0-9])([A-Z]{2})(\\d{9})([A-Z]{2})(?![A-Za-z0-9])")
/**
 * Jedenáct (PPL) nebo čtrnáct (DPD) číslic v kuse. Nesmí být kusem delšího čísla, účtu
 * („…/0800", „19-…"), kódu s písmeny ani desetinného čísla.
 */
internal val CARRIER_NUMBER = Regex("(?<![\\p{L}\\d+/\\-])(?:\\d{14}|\\d{11})(?![\\p{L}\\d/]|[.,]\\d)")

/** Jméno dopravce jako samostatné slovo, velkými písmeny. */
internal val PPL = Regex("(?<![\\p{L}\\d])PPL(?![\\p{L}\\d])")
internal val DPD = Regex("(?<![\\p{L}\\d])DPD(?![\\p{L}\\d])")
internal val PACKETA = Regex("(?<![A-Za-z0-9])Z ?(\\d{3}) ?(\\d{4}) ?(\\d{3})(?![\\d])")

/**
 * Kódy bank a spořitelen v Česku (číselník ČNB). Chybějící kód znamená jen to, že se účet
 * nerozpozná — bezpečný směr; seznam je tu kvůli tomu, aby „č. j. 1234/2025" účtem nebylo.
 */
internal val BANK_CODES = setOf(
    "0100", "0300", "0600", "0710", "0800", "2010", "2020", "2030", "2060", "2070", "2100", "2200",
    "2220", "2250", "2260", "2275", "2600", "2700", "3030", "3050", "3060", "3500", "4000", "4300",
    "5500", "5800", "6000", "6100", "6200", "6210", "6300", "6363", "6700", "6800", "7910", "7950",
    "7960", "7970", "7990", "8030", "8040", "8060", "8090", "8150", "8190", "8198", "8199", "8200",
    "8220", "8230", "8240", "8250", "8255", "8265", "8270", "8280", "8293", "8299", "8500",
)
