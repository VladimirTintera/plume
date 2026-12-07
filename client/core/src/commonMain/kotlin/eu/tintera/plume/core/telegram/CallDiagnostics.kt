package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.CallDiscardReason
import dev.g000sha256.tdl.dto.CallDiscardReasonDeclined
import dev.g000sha256.tdl.dto.CallDiscardReasonDisconnected
import dev.g000sha256.tdl.dto.CallDiscardReasonEmpty
import dev.g000sha256.tdl.dto.CallDiscardReasonHungUp
import dev.g000sha256.tdl.dto.CallDiscardReasonMissed
import dev.g000sha256.tdl.dto.CallDiscardReasonUpgradeToGroupCall
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * Ladicí data hovoru pro Telegram (`sendCallDebugInformation`, formát je na aplikaci): JSON
 * s klientem, verzí, telefonem, systémem a řádky deníku k hovoru.
 */
internal fun callDebugInformation(applicationVersion: String, journal: List<String>): String =
    buildJsonObject {
        put("client", JsonPrimitive("Plume"))
        put("version", JsonPrimitive(applicationVersion))
        put("device", JsonPrimitive(platformDeviceModel))
        put("system", JsonPrimitive(platformSystemVersion))
        put("journal", JsonArray(journal.map { JsonPrimitive(it) }))
    }.toString()

/** Důvod konce do deníku; `when` bez `else`, ať nový důvod v TDLib rozbije překlad, ne deník. */
internal fun CallDiscardReason.journalName(): String = when (this) {
    is CallDiscardReasonHungUp -> "hung up"
    is CallDiscardReasonDeclined -> "declined"
    is CallDiscardReasonMissed -> "missed"
    is CallDiscardReasonDisconnected -> "disconnected"
    is CallDiscardReasonEmpty -> "no reason (accepted on another device, or cancelled before connecting)"
    is CallDiscardReasonUpgradeToGroupCall -> "upgraded to a group call"
}
