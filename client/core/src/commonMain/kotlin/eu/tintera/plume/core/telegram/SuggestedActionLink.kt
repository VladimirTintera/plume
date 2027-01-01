package eu.tintera.plume.core.telegram

/**
 * Vede odkaz vlastní akce ([SuggestedAction.Custom]) někam, kam Plume dojde? Server tak posílá
 * i reklamy na placené služby (vánoční „Send a gift to family and friends"), které jako typované
 * akce vynechává `toDomain`; poznají se až podle odkazu — název i text server mění.
 *
 * Ptá se jen u `tg:`, webový odkaz otevře nejhůř prohlížeč. Chyba dotazu (síť, limit) kartu
 * NEskryje: druh odkazu Plume zná, jen se teď nepodařilo zjistit cíl.
 */
internal suspend fun SuggestedAction.Custom.opensInPlume(resolveLink: suspend (String) -> Result<InternalLink?>): Boolean {
    if (!url.trim().startsWith("tg:", ignoreCase = true)) return true
    return resolveLink(url).fold(
        onSuccess = { link ->
            when (link) {
                // Jen vysvětlení, proč se nic neotevře.
                null, is InternalLink.DeepLinkInfo, is InternalLink.LoginWarning, InternalLink.TonWallet -> false
                // Kořen Nastavení je náhrada za sekce, které Plume nemá (dárky, Premium, hvězdy).
                is InternalLink.Screen -> link.screen != AppScreen.Settings
                else -> true
            }
        },
        onFailure = { true },
    )
}

/** Odkaz do logu bez parametrů: smí v nich být token nebo kód a log jde i do hlášení pádů. */
fun String.withoutLinkParameters(): String = substringBefore('?').substringBefore('#')
