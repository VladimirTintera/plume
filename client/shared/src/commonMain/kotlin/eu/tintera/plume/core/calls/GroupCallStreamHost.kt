package eu.tintera.plume.core.calls

import eu.tintera.plume.core.telegram.GroupCallStream
import eu.tintera.plume.core.telegram.LiveVideoQuality

/**
 * Hostitel knihovny nad přenosem skupinového hovoru [groupCallId] (živý příběh, videochat):
 * připojení, čas a segmenty streamu. Co se děje se stavem obrazovky (spojení, obraz, výstupy
 * zvuku), si dopisuje každá obrazovka sama.
 *
 * Nepovedené připojení se ještě ověří: když vysílání mezitím skončilo (server pak odpoví
 * `GROUPCALL_FORBIDDEN`), není to nezdar připojení, ale konec — a obrazovka má říct to druhé
 * ([onCallEnded]). Obojí platí jen pro hovor, který se ještě sleduje ([isWatching]).
 */
internal abstract class GroupCallStreamHost(
    protected val groupCallId: Int,
    private val stream: GroupCallStream,
) : LiveStreamHost {

    /** Tenhle hovor se pořád sleduje (mezitím se mohl otevřít jiný). */
    protected abstract val isWatching: Boolean

    /** Server posluchače přijal — od teď má smysl z hovoru odcházet. */
    protected abstract fun onJoinAccepted()

    /** Vysílání skončilo dřív, než se stihlo připojit. */
    protected abstract fun onCallEnded()

    override suspend fun join(payload: String, audioSourceId: Int): String? {
        val response = stream.join(groupCallId, payload, audioSourceId).getOrNull()
        if (response != null) {
            if (isWatching) onJoinAccepted()
            return response
        }
        if (isWatching && !stream.isActive(groupCallId)) onCallEnded()
        return null
    }

    override suspend fun timestamp(): Long = stream.streamTimestamp(groupCallId).getOrDefault(0L)

    override suspend fun segment(timeMs: Long, channelId: Int, quality: LiveVideoQuality?): ByteArray? =
        stream.segment(groupCallId, timeMs, channelId, quality).getOrNull()
}
