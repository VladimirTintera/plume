package eu.tintera.plume.features.widget

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Barvy a typografie, které widget dostane: `TelegramWidget.themeParams`, `colorScheme`
 * a proměnné `--tg-*` na kořeni dokumentu.
 *
 * **Barvy jsou z BUBLINY, ne z celé aplikace** (Bot API: „derive variables from the bubble
 * palette") — widget leží v bublině a v odchozí je plocha `primary`. Pozadí je barva bubliny,
 * text její popředí, odkaz a tlačítko akcent bubliny (ten v odchozí bublině nese barvu popředí,
 * viz `MessageBodyScope.accent`).
 *
 * **Druhá plocha (`secondary_bg_color`) je bublina tónovaná jejím popředím**, ne tónovaná plocha
 * vloženého obsahu (`insetColor`): widgety píšou na druhou plochu `text_color`, jako mini
 * aplikace. `tertiaryContainer` je v odchozí bublině světlý a bílý text na něm nebyl vidět
 * (ověřeno na emulátoru).
 */
@Immutable
internal data class WidgetTheme(
    /** `light` / `dark`: motiv chatu, ne systému (řídí i `prefers-color-scheme`). */
    val colorScheme: String,
    val params: Map<String, String>,
    val vars: Map<String, String>,
) {
    val isDark: Boolean get() = colorScheme == "dark"

    fun paramsJson(): JsonObject = buildJsonObject { params.forEach { (key, value) -> put(key, value) } }

    fun varsJson(): JsonObject = buildJsonObject { vars.forEach { (key, value) -> put(key, value) } }
}

/** Barvy plochy, na které widget leží. */
internal data class WidgetColors(
    val background: Color,
    val content: Color,
    val accent: Color,
    val error: Color,
)

internal fun widgetTheme(colors: WidgetColors, dark: Boolean, fontSizeSp: Float): WidgetTheme {
    val hint = colors.content.copy(alpha = HINT_ALPHA).compositeOver(colors.background)
    val separator = colors.content.copy(alpha = SEPARATOR_ALPHA).compositeOver(colors.background)
    val secondary = colors.content.copy(alpha = SECONDARY_ALPHA).compositeOver(colors.background)
    val params = linkedMapOf(
        "bg_color" to colors.background.hex(),
        "text_color" to colors.content.hex(),
        "hint_color" to hint.hex(),
        "link_color" to colors.accent.hex(),
        "button_color" to colors.accent.hex(),
        "button_text_color" to colors.background.hex(),
        "secondary_bg_color" to secondary.hex(),
        "accent_text_color" to colors.accent.hex(),
        "subtitle_text_color" to hint.hex(),
        "destructive_text_color" to colors.error.hex(),
        // Kvůli mini aplikacím (Bot API je vyplňuje taky).
        "section_bg_color" to colors.background.hex(),
        "section_header_text_color" to colors.accent.hex(),
        "section_separator_color" to separator.hex(),
        "header_bg_color" to colors.background.hex(),
        "bottom_bar_bg_color" to colors.background.hex(),
    )
    val vars = linkedMapOf<String, String>()
    params.forEach { (key, value) -> vars["--tg-theme-" + key.replace('_', '-')] = value }
    vars["--tg-color-scheme"] = if (dark) "dark" else "light"
    vars["--tg-text-font-size"] = "${fontSizeSp.formatPx()}px"
    vars["--tg-text-line-height"] = "1.35"
    vars["--tg-text-padding"] = "8px 12px"
    vars["--tg-button-bg"] = colors.accent.hex()
    vars["--tg-button-text"] = colors.background.hex()
    // Tlačítka M3 jsou pilulky (výška 40, zaoblení půlka).
    vars["--tg-button-radius"] = "20px"
    vars["--tg-button-font"] = "500 ${fontSizeSp.formatPx()}px/1.2 system-ui, sans-serif"
    vars["--tg-button-padding"] = "0 16px"
    vars["--tg-button-height"] = "40px"
    vars["--tg-button-pressed-opacity"] = "0.8"
    vars["--tg-button-disabled-opacity"] = "0.38"
    // Čas a stav doručení v bublině nejsou (jsou pod ní), takže widgetu nic nepřekrývá.
    listOf("top", "right", "bottom", "left").forEach { vars["--tg-content-safe-area-inset-$it"] = "0px" }
    vars["--tg-content-safe-area-corner-left"] = "0px"
    vars["--tg-content-safe-area-corner-right"] = "0px"
    return WidgetTheme(colorScheme = if (dark) "dark" else "light", params = params, vars = vars)
}

/** `#rrggbb` malými písmeny, jak je chce Bot API. Průhlednost se ignoruje. */
internal fun Color.hex(): String = "#" + (toArgb() and 0xFFFFFF).toString(16).padStart(6, '0')

private fun Float.formatPx(): String = if (this % 1f == 0f) toInt().toString() else ((this * 10).toInt() / 10f).toString()

private const val HINT_ALPHA = 0.7f
private const val SEPARATOR_ALPHA = 0.12f
private const val SECONDARY_ALPHA = 0.1f
