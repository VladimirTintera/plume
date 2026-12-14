package eu.tintera.plume.core.telegram

import co.touchlab.kermit.Logger
import kotlin.concurrent.Volatile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * Doplní do odpovědi TDLib pole, která TDLib v praxi vynechává, přestože je dokumentace vede
 * jako povinná — DŘÍV, než odpověď dostane parser `tdl-coroutines`.
 *
 * Wrapper si nullabilitu pole odvozuje jen z textu dokumentace v `td_api.tl` („may be null",
 * „pass null"). Povinné objektové pole čte `getValue` / `getObject`, takže chybějící klíč vyhodí
 * `NoSuchElementException` (od 18.0.0 `IllegalArgumentException: Required value … is missing`)
 * na vlákně `TDL-Receiver-Thread`. Tam ji nikdo nechytá: přijímací
 * smyčka skončí a výjimka shodí celý proces. Viz „Dárek" v docs/poznatky/typy-zprav.md.
 *
 * Na Androidu se volá z bajtkódu wrapperu (`TdlibReceiveHook`, instrumentace v
 * `client/androidApp/build.gradle.kts`), na iOS zatím nijak — Kotlin/Native knihovnu přepsat
 * nedovolí.
 */
object TdlibJsonRepair {

    /**
     * Typ objektu → chybějící pole → co doplnit. Do tabulky patří jen pole ověřená ve zdroji
     * TDLib (konstruktor dostane `nullptr`) nebo pádem — nic preventivně.
     *
     * - `communityFullInfo.photo` (wrapper 18.0.0 i 19.0.0, TDLib 1.8.70–71) — ověřeno pádem: komunita bez
     *   fotky přišla v `updateCommunityFullInfo` bez pole `photo` a `getObject` vyhodil
     *   „Required value 'photo' is missing". Doplní se prázdná fotka (bez velikostí), kterou
     *   nikdo nekreslí; `Community.photo` (náhled v seznamu) je nullable a nedotkne se jí to.
     * - `linkPreviewTypeApp.photo` (wrapper 18.0.0 i 19.0.0) — ověřeno ve zdroji TDLib:
     *   `WebPagesManager.cpp` předá `get_photo_object`, který pro prázdnou fotku vrací `nullptr`
     *   (dokumentaci opravil tdlib/td#3817). Zpráva s odkazem na aplikaci v obchodě bez obrázku
     *   by shodila proces. Doplněná fotka nemá velikosti, takže náhled obrázek nedostane
     *   (`photoMedia` vrátí `null`), stejně jako kdyby pole přišlo jako null.
     *
     * Dřívější `gift.background` čte wrapper od 17.0.0 jako nullable (g000sha256/tdl-coroutines#162).
     */
    private val defaults: Map<String, Map<String, JsonObject>> = mapOf(
        "communityFullInfo" to mapOf(
            "photo" to buildJsonObject {
                put("@type", "chatPhoto")
                put("id", "0")
                put("added_date", 0)
                put("sizes", JsonArray(emptyList()))
            },
        ),
        "linkPreviewTypeApp" to mapOf(
            "photo" to buildJsonObject {
                put("@type", "photo")
                put("has_stickers", false)
                put("sizes", JsonArray(emptyList()))
            },
        ),
    )

    private val logger = Logger.withTag("TdlibJsonRepair")

    @Volatile
    private var reported = emptySet<String>()

    /** Jestli opravou prošla aspoň jedna odpověď — tedy jestli je zapojená. */
    @Volatile
    var isHooked: Boolean = false
        private set

    /** Nikdy nevyhodí: chyba tady by shodila přijímací smyčku stejně jako ta, které brání. */
    fun repair(json: String): String {
        isHooked = true
        if (defaults.isEmpty()) return json
        return repair(json, defaults)
    }

    /** Oprava podle zadané tabulky; veřejná [repair] bere [defaults], testy vlastní. */
    internal fun repair(json: String, defaults: Map<String, Map<String, JsonObject>>): String {
        // TDLib píše JSON bez mezer, takže typ se pozná podřetězcem a zbytek odpovědí se
        // neparsuje. Uzavírací uvozovka je součást vzoru: `"@type":"gift"` nesmí chytit
        // `giftBackground`.
        if (defaults.keys.none { json.contains("\"@type\":\"$it\"") }) return json
        return try {
            val repaired = Repairing(defaults)
            val root = repaired.visit(Json.parseToJsonElement(json))
            if (repaired.filled.isEmpty()) {
                json
            } else {
                report(repaired.filled)
                root.toString()
            }
        } catch (e: Exception) {
            logger.w(e) { "Odpověď TDLib se nepodařilo opravit." }
            json
        }
    }

    private class Repairing(private val defaults: Map<String, Map<String, JsonObject>>) {
        val filled = mutableSetOf<String>()

        fun visit(element: JsonElement): JsonElement = when (element) {
            is JsonObject -> visitObject(element)
            is JsonArray -> JsonArray(element.map(::visit))
            is JsonPrimitive -> element
        }

        private fun visitObject(element: JsonObject): JsonObject {
            val children = element.mapValues { (_, value) -> visit(value) }
            val type = (element["@type"] as? JsonPrimitive)?.contentOrNull
            val missing = defaults[type]?.filterKeys { it !in children }.orEmpty()
            missing.keys.forEach { filled += "$type.$it" }
            return JsonObject(children + missing)
        }
    }

    /** Jednou za pole a běh procesu: dárků bývá v historii hodně. */
    private fun report(fields: Set<String>) {
        val fresh = fields - reported
        if (fresh.isEmpty()) return
        reported = reported + fresh
        logger.i { "TDLib vynechal povinné pole, doplněno: ${fresh.joinToString()}" }
    }
}

/**
 * Jestli na téhle platformě odpovědi TDLib [TdlibJsonRepair] opravdu procházejí. Když ano
 * a po přihlášení přesto [TdlibJsonRepair.isHooked] neplatí, instrumentace se rozpojila
 * (bump wrapperu, přejmenování) — hlásí to `TdlTelegramSession`.
 */
internal expect val tdlibJsonRepairWired: Boolean
