package eu.tintera.plume.ui.model

/**
 * „Informace o sponzorovi" u reklamy: kdo ji platí (`sponsor.info`) a doplňující text od
 * Telegramu (`additional_info`, třeba na čem je reklama založená). Podle
 * [specifikace](https://core.telegram.org/api/sponsored-messages) je klient musí nabídnout, kdykoli
 * je aspoň jedno vyplněné. Prázdný výsledek = volba se nenabízí. Telefon ho ukazuje v dialogu
 * z nabídky reklamy, televize v dialogu z řady akcí přehrávače.
 */
fun sponsorInfoText(sponsorInfo: String?, additionalInfo: String?): String =
    listOfNotNull(sponsorInfo, additionalInfo).filter { it.isNotBlank() }.joinToString("\n\n")

