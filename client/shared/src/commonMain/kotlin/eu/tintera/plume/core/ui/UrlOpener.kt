package eu.tintera.plume.core.ui

/** Otevře odkaz v prohlížeči (nebo v aplikaci, která ho umí zpracovat). */
expect class UrlOpener {
    /**
     * [onUnavailable] dostane odkaz, který nikdo nepřevzal (schéma bez aplikace, třeba `ton://`
     * bez peněženky). Na iOS se volá z dokončení `openURL`, tedy později než návrat z [open].
     */
    fun open(url: String, onUnavailable: () -> Unit = {})

    /**
     * Webový odkaz výslovně v prohlížeči, i když ho jinak bere aplikace — včetně Plume samotné.
     * Pro odkaz `t.me/…`, který přišel zvenčí a Plume ho otevřít neumí: [open] by ho systém
     * mohl vrátit zase Plume. Vrací `false`, když se nepovedl.
     */
    fun openInBrowser(url: String): Boolean
}
