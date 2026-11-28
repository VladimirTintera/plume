package eu.tintera.plume.ui.model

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
