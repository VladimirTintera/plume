package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.LinkPreview
import eu.tintera.plume.core.telegram.MessageEntityType
import eu.tintera.plume.core.telegram.MessageEntity

/**
 * Vypadá text jako odkaz na Telegram? Hrubé síto pro přečtený QR kód: co odkaz doopravdy
 * znamená, rozhodne až TDLib (`getInternalLinkType`). Tady se jen nepustí dál QR kód Wi-Fi,
 * vizitka nebo cizí web — ty by skončily obecnou hláškou „odkaz nejde otevřít", ze které
 * uživatel nepozná, že naskenoval něco jiného.
 *
 * Domény jsou tytéž, které Plume přijímá z jiných aplikací (`AndroidManifest.xml`). Bere to
 * i televize (odkaz v textu zprávy vede do Telegramu, ne na web): dřív měla vlastní kontrolu
 * přes `java.net.URI`, která pouštěla jakékoli schéma a prázdné `tg:` a odmítala adresy
 * s nezakódovanými znaky.
 */
fun isTelegramLink(text: String): Boolean {
    val scheme = text.substringBefore(':', missingDelimiterValue = "").lowercase()
    // `tg:resolve?…` i `tg://resolve?…` — obojí TDLib bere.
    if (scheme == "tg") return text.substringAfter(':').trimStart('/').isNotEmpty()
    if ((scheme != "http" && scheme != "https") || "://" !in text) return false
    val host = text.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        .substringAfterLast('@').substringBefore(':').lowercase()
    return host in TELEGRAM_HOSTS || TELEGRAM_HOSTS.any { host.endsWith(".$it") }
}

/** `t.me` a jeho starší podoby; subdoména (`jmeno.t.me`) je veřejný chat. */
private val TELEGRAM_HOSTS = setOf("t.me", "telegram.me", "telegram.dog")

/**
 * Popisek webu v náhledu odkazu: název, který pošle server (`siteName`), a když chybí, doména
 * z adresy bez „www." — telefon, televize i hodinky. Dřív doménu jako zálohu měla jen televize
 * a telefon nad nadpisem nechal prázdno. `null`, když nejde ani jedno.
 *
 * Doména se čte z textu adresy, ne přes `java.net.URI` (to `commonMain` nemá a nezná ani adresy
 * s nezakódovanými znaky, které servery posílají).
 */
fun LinkPreview.siteLabel(): String? = siteName?.takeIf { it.isNotBlank() } ?: hostOf(url)

/** Doména z adresy bez schématu, přihlášení, portu a „www."; `null`, když v ní žádná není. */
fun hostOf(url: String): String? {
    val afterScheme = url.substringAfter("://", missingDelimiterValue = url)
    val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
    val host = authority.substringAfterLast('@').substringBefore(':').removePrefix("www.")
    return host.takeIf { it.isNotBlank() && '.' in it }
}

/**
 * První odkaz na Telegram v textu zprávy ([entities]): `t.me/…`, `telegram.me/…`, `tg://…`
 * nebo zmínka `@jméno` (jako `https://t.me/jméno`). `null`, když žádný není.
 *
 * Odkazy na web se vynechávají schválně: televize je otevřít neumí (prohlížeč na ní obvykle
 * není), a kdyby OK na příspěvku s webovým odkazem jen ohlásilo „neotevřu", vzalo by příspěvku
 * skok na citovanou zprávu, který OK dělalo dřív.
 */
fun telegramLinkOf(entities: List<MessageEntity>): String? = entities.firstNotNullOfOrNull { entity ->
    when (val type = entity.type) {
        is MessageEntityType.Link -> type.url.takeIf(::isTelegramLink)
        is MessageEntityType.Mention -> "https://t.me/${type.username}"
        else -> null
    }
}
