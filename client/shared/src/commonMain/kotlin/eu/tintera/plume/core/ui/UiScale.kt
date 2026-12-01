package eu.tintera.plume.core.ui

/**
 * Nabízí platforma měřítko celého rozhraní (`AppSettings.uiScale`, Nastavení → Vzhled)?
 *
 * Jen desktop: na velkém monitoru je M3 Expressive vzdušné a změnit škálování systému by
 * zmenšilo všechny aplikace. Telefon a tablet mají velikost zobrazení v systému a druhá volba
 * nad ní by jen soupeřila. Měřítko zapojuje `UiScaled` v `jvmMain`.
 */
expect val supportsUiScale: Boolean
