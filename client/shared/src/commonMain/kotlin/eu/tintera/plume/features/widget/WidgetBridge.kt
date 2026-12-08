package eu.tintera.plume.features.widget

import kotlinx.serialization.json.JsonArray
import eu.tintera.plume.core.telegram.ChatWidget
import eu.tintera.plume.core.telegram.WidgetErrorCode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlin.time.Clock

/**
 * Most mezi skriptem widgetu (`TelegramWidget`, [WIDGET_SHIM]) a aplikací — čistá logika bez
 * WebView, jeden na widget na obrazovce.
 *
 * **Pravidla hlídá TADY, ne skript.** Skript běží ve stejné stránce jako kód od bota a ten
 * může most volat napřímo s čímkoli (třeba s tvrzením, že šlo o ťuknutí). Proto:
 *
 * - **Ťuknutí hlásí WebView, ne stránka** ([onTap] z dotykového posluchače). Jedno ťuknutí
 *   odemkne jedno volání (`request`, `copyText`, `openLink`, `openTelegramLink`), a jen krátce
 *   po něm ([TAP_WINDOW_MS]).
 * - **Dotaz bez ťuknutí** jen tam, kde to Bot API dovoluje: widget to smí
 *   (`canSendBackgroundQueries`), soukromý chat a originál, ne přeposlání; poprvé hned, pak
 *   nejvýš jednou za [BACKGROUND_INTERVAL_MS].
 * - **Jeden dotaz naráz** (`BUSY`), délky a tvar adres podle Bot API.
 * - **Peněženka TON se odmítá** (`NOT_ALLOWED`): Plume ji nemá a widget dostal `wallet: null`.
 *
 * Zprávy ze stránky jsou JSON (`{"t": "request", …}`), zpátky jde volání
 * `__plumeWidget.receive(json)` ([deliver]).
 */
internal class WidgetBridge(
    widget: ChatWidget,
    private val chatType: WidgetChatType?,
    private val isForward: Boolean,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    /** Widget se mění s úpravou zprávy (stav, oprávnění); kód ne. */
    var widget: ChatWidget = widget

    private var tapAt: Long? = null
    private var busy = false
    private var lastBackground: Long? = null
    private val haptics = ArrayDeque<Long>()

    /** Dotyk prstem (myší) na widgetu skončil ťuknutím — hlásí WebView. */
    fun onTap() {
        tapAt = now()
    }

    /** Spotřebuje ťuknutí, je-li čerstvé. */
    private fun takeTap(): Boolean {
        val at = tapAt ?: return false
        tapAt = null
        return now() - at <= TAP_WINDOW_MS
    }

    /** Dotaz doběhl (odpovědí i chybou); další smí jít. */
    fun requestFinished() {
        busy = false
    }

    /** Zpráva ze stránky → co s ní; `null` = nic (neznámá, nedovolená bez odpovědi). */
    fun handle(raw: String): WidgetCommand? {
        val message = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
        return when (message.string("t")) {
            "boot" -> WidgetCommand.Boot
            "ready" -> WidgetCommand.Ready
            "size" -> message.number("h")?.let { WidgetCommand.Resize(it.coerceAtLeast(0.0)) }
            "request" -> request(message)
            "copy" -> message.string("text")
                ?.takeIf { it.length in 1..MAX_COPY_LENGTH && takeTap() }
                ?.let { WidgetCommand.CopyText(it) }
            "link" -> message.string("url")
                ?.takeIf { isAllowedLink(it) && takeTap() }
                ?.let { WidgetCommand.OpenLink(it) }
            "tglink" -> message.string("url")
                ?.takeIf { isWidgetTelegramLink(it) && takeTap() }
                ?.let { WidgetCommand.OpenTelegramLink(it) }
            "haptic" -> haptic(message)
            "watch" -> message.boolean("on")?.takeIf { widget.isShared || !it }?.let { WidgetCommand.WatchPublicData(it) }
            "anchor" -> message.boolean("bottom")?.let { WidgetCommand.ResizeAnchor(bottom = it) }
            "claims" -> WidgetCommand.ClaimRegions(claimRegions(message))
            "gesture" -> WidgetCommand.Gesture(
                horizontal = message.boolean("h") == true,
                hold = message.boolean("hold") == true,
            )
            else -> null
        }
    }

    private fun request(message: JsonObject): WidgetCommand? {
        val id = message.int("id") ?: return null
        val data = message.string("data")
        fun reject(code: WidgetErrorCode) = WidgetCommand.Reject(id, code)
        // Skript to odmítne sám (TypeError), sem se dostane jen obejitím skriptu.
        if (data == null || data.encodeToByteArray().size !in 1..MAX_REQUEST_BYTES) return reject(WidgetErrorCode.NOT_ALLOWED)
        if (busy) return reject(WidgetErrorCode.BUSY)
        if (!widget.canSendQueries) return reject(WidgetErrorCode.NOT_ALLOWED)
        // Přeposlaný widget se ptá, jen když je sdílený (statický nemá u bota koho uvést).
        if (isForward && !widget.isShared) return reject(WidgetErrorCode.NOT_ALLOWED)
        if (message.boolean("wallet") == true) return reject(WidgetErrorCode.NOT_ALLOWED)
        val tapped = takeTap()
        if (!tapped) {
            val background = widget.canSendBackgroundQueries && chatType == WidgetChatType.Private && !isForward
            val last = lastBackground
            if (!background || (last != null && now() - last < BACKGROUND_INTERVAL_MS)) return reject(WidgetErrorCode.NOT_ALLOWED)
            lastBackground = now()
        }
        busy = true
        return WidgetCommand.Request(id, data)
    }

    private fun haptic(message: JsonObject): WidgetCommand? {
        val kind = when (message.string("kind")) {
            "impact" -> when (message.string("style")) {
                "light", "soft" -> WidgetHaptic.Light
                "medium", "heavy", "rigid" -> WidgetHaptic.Strong
                else -> return null
            }
            "notification" -> when (message.string("style")) {
                "success" -> WidgetHaptic.Success
                "error", "warning" -> WidgetHaptic.Failure
                else -> return null
            }
            "selection" -> WidgetHaptic.Selection
            else -> return null
        }
        // Nejvýš [MAX_HAPTICS_PER_SECOND] za vteřinu (Bot API); zbytek se tiše zahodí.
        val time = now()
        while (haptics.isNotEmpty() && time - haptics.first() >= 1000) haptics.removeFirst()
        if (haptics.size >= MAX_HAPTICS_PER_SECOND) return null
        haptics.addLast(time)
        return WidgetCommand.Haptic(kind)
    }

    companion object {
        /**
         * Ťuknutí odemyká volání jen chvíli — obsluha kliknutí ho má zavolat hned. Okno je
         * schválně volné: na emulátoru přišla zpráva ze stránky až 600 ms po zvednutí prstu
         * (a s vteřinovým oknem občas nestihla). Zneužít to nejde — ťuknutí je pořád jedno
         * na volání a hlásí ho WebView, ne stránka.
         */
        const val TAP_WINDOW_MS = 3_000L

        /** Dotaz na pozadí nejvýš jednou za 5 s (Bot API). */
        const val BACKGROUND_INTERVAL_MS = 5_000L

        const val MAX_REQUEST_BYTES = 64
        const val MAX_COPY_LENGTH = 256
        const val MAX_LINK_LENGTH = 256
        const val MAX_ANSWER_BYTES = 1024
        const val MAX_HAPTICS_PER_SECOND = 10
    }
}

/** Co most ze zprávy stránky vyrobil. */
internal sealed interface WidgetCommand {
    /** Skript se rozběhl — od teď jde do stránky doručovat. */
    data object Boot : WidgetCommand

    /** `TelegramWidget.ready()`: první stav je nakreslený. */
    data object Ready : WidgetCommand

    /** Výška obsahu v CSS pixelech (= dp / pt). */
    data class Resize(val height: Double) : WidgetCommand

    data class Request(val id: Int, val data: String) : WidgetCommand

    /** Dotaz, který neprojde; odpověď jde do stránky hned. */
    data class Reject(val id: Int, val code: WidgetErrorCode) : WidgetCommand

    data class CopyText(val text: String) : WidgetCommand

    data class OpenLink(val url: String) : WidgetCommand

    data class OpenTelegramLink(val url: String) : WidgetCommand

    data class Haptic(val kind: WidgetHaptic) : WidgetCommand

    data class WatchPublicData(val on: Boolean) : WidgetCommand

    /** `setResizeAnchor`: při změně výšky zůstane na místě spodní ([bottom]), jinak horní okraj. */
    data class ResizeAnchor(val bottom: Boolean) : WidgetCommand

    /**
     * Co si právě stisknutý prvek nárokuje podle CSS `touch-action`: [horizontal] vodorovný tah
     * (`pan-y`, `none`), [hold] podržení (`none`). Svislý tah patří chatu vždycky.
     */
    data class Gesture(val horizontal: Boolean, val hold: Boolean) : WidgetCommand

    /** Kde ve widgetu leží prvky s vlastním `touch-action` — WebView podle nich rozhodne už při stisku. */
    data class ClaimRegions(val regions: List<WidgetClaimRegion>) : WidgetCommand
}

/**
 * Prvek s vlastním `touch-action` v CSS pixelech widgetu (= dp): [horizontal] si bere vodorovný
 * tah, [hold] podržení; [depth] hloubka v DOM — u vnořených prvků rozhoduje ten nejhlubší.
 */
internal data class WidgetClaimRegion(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
    val horizontal: Boolean,
    val hold: Boolean,
    val depth: Int,
)

/** `{"r":[[left,top,width,height,bity,hloubka],…]}`; bit 1 vodorovný tah, bit 2 podržení. Nejvýš 64. */
private fun claimRegions(message: JsonObject): List<WidgetClaimRegion> =
    (message["r"] as? JsonArray).orEmpty().take(MAX_CLAIM_REGIONS).mapNotNull { item ->
        val values = (item as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.intOrNull } ?: return@mapNotNull null
        if (values.size < 6) return@mapNotNull null
        WidgetClaimRegion(
            left = values[0],
            top = values[1],
            width = values[2],
            height = values[3],
            horizontal = values[4] and 1 != 0,
            hold = values[4] and 2 != 0,
            depth = values[5],
        )
    }

private const val MAX_CLAIM_REGIONS = 64

/** Haptika widgetu převedená na slovník aplikace (`core/ui/Haptics.kt`). */
internal enum class WidgetHaptic { Light, Strong, Success, Failure, Selection }

/** `https://`, nejvýš 256 znaků, bez jména a hesla v adrese, ne na Telegram (na to je `openTelegramLink`). */
internal fun isAllowedLink(url: String): Boolean {
    if (url.length > WidgetBridge.MAX_LINK_LENGTH || !url.startsWith("https://")) return false
    val authority = url.removePrefix("https://").takeWhile { it != '/' && it != '?' && it != '#' }
    if (authority.isEmpty() || '@' in authority || authority.any { it.isWhitespace() }) return false
    val host = authority.substringBefore(':').lowercase().trimEnd('.')
    return host.isNotEmpty() && host !in TELEGRAM_HOSTS
}

/**
 * Odkaz do Telegramu, který smí widget otevřít: jen `https://t.me/…`, nejvýš 256 znaků. Přísnější
 * než obecné `isTelegramLink` z `ui-model` (to bere i `tg:` a další domény) — widget je cizí kód
 * a otevírá se jen to nejběžnější. Jméno vlastní, ať obecné pravidlo nezastiňuje.
 */
internal fun isWidgetTelegramLink(url: String): Boolean =
    url.length <= WidgetBridge.MAX_LINK_LENGTH && url.startsWith("https://t.me/") && url.none { it.isWhitespace() }

private val TELEGRAM_HOSTS = setOf("t.me", "telegram.me", "telegram.dog")

/** Volání do stránky: `__plumeWidget.receive(<json>)`. JSON je platný literál JavaScriptu. */
internal fun deliver(payload: JsonObject): String =
    "window.__plumeWidget&&window.__plumeWidget.receive(${payload.toString().jsSafe()});"

/** Odpověď bota na dotaz [id]; delší než 1024 bajtů skript nepřijme (`INVALID_ANSWER`). */
internal fun answerPayload(id: Int, result: String?): JsonObject =
    if (result != null && result.encodeToByteArray().size > WidgetBridge.MAX_ANSWER_BYTES) {
        errorPayload(id, WidgetErrorCode.INVALID_ANSWER)
    } else {
        buildJsonObject {
            put("t", "answer")
            put("id", id)
            put("result", result?.let(::JsonPrimitive) ?: JsonNull)
        }
    }

internal fun errorPayload(id: Int, code: WidgetErrorCode): JsonObject = buildJsonObject {
    put("t", "error")
    put("id", id)
    put("code", code.name)
}

/** Nový stav od bota; skript ohlásí `publicDataChanged` / `chatDataChanged` jen u změny. */
internal fun statePayload(publicData: String?, chatData: String?): JsonObject = buildJsonObject {
    put("t", "state")
    put("publicData", publicData?.let(::JsonPrimitive) ?: JsonNull)
    put("chatData", chatData?.let(::JsonPrimitive) ?: JsonNull)
}

/** Podržení prvku, který si ho nárokuje (`touch-action: none`) — stránka dostane `contextmenu`. */
internal fun holdPayload(): JsonObject = buildJsonObject { put("t", "hold") }

internal fun activePayload(active: Boolean): JsonObject = buildJsonObject {
    put("t", "active")
    put("v", active)
}

internal fun themePayload(theme: WidgetTheme): JsonObject = buildJsonObject {
    put("t", "theme")
    put("colorScheme", theme.colorScheme)
    put("themeParams", theme.paramsJson())
    put("vars", theme.varsJson())
}

/**
 * U+2028 a U+2029 jsou v JSON povolené, ve starších enginech ale ukončí řádek uprostřed
 * literálu; `</` by v dokumentu ukončilo `<script>`.
 */
internal fun String.jsSafe(): String =
    replace("\u2028", "\\u2028").replace("\u2029", "\\u2029").replace("</", "<\\/").replace("<!--", "<\\!--")

private fun JsonObject.primitive(key: String): JsonPrimitive? = (get(key) as? JsonPrimitive)?.takeIf { it !is JsonNull }

private fun JsonObject.string(key: String): String? = primitive(key)?.takeIf { it.isString }?.contentOrNull

private fun JsonObject.boolean(key: String): Boolean? = primitive(key)?.booleanOrNull

private fun JsonObject.int(key: String): Int? = primitive(key)?.intOrNull

private fun JsonObject.number(key: String): Double? = primitive(key)?.doubleOrNull
