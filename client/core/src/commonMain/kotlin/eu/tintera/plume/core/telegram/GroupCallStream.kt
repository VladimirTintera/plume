package eu.tintera.plume.core.telegram

/**
 * Přenos skupinového hovoru k posluchači, jak ho mají živý příběh ([LiveStoryRepository])
 * i videochat ([VideoChatRepository]): přihlášení payloadem mediální knihovny ([join]) a obraz
 * se zvukem po segmentech ([streamTimestamp], [segment]). Obě obrazovky nad ním staví
 * hostitele knihovny (`GroupCallStreamHost` ve `shared`).
 */
interface GroupCallStream {
    /** Připojí se ztlumený a bez kamery; vrací odpověď serveru pro knihovnu. */
    suspend fun join(groupCallId: Int, payload: String, audioSourceId: Int): Result<String>

    /** Hovor ještě běží; `false` i tehdy, když se to nepodařilo zjistit. */
    suspend fun isActive(groupCallId: Int): Boolean

    /** Kde stream právě končí (unixové milisekundy); 0, dokud žádný není. */
    suspend fun streamTimestamp(groupCallId: Int): Result<Long>

    /** Segment streamu od [timeMs]: kanál 0 je zvuk, ostatní obraz účastníků. */
    suspend fun segment(groupCallId: Int, timeMs: Long, channelId: Int, quality: LiveVideoQuality?): Result<ByteArray>
}
