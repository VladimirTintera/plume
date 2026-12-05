package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.Flow

/**
 * Videochat skupiny (v kanálu živé vysílání) z pohledu posluchače. Je to tentýž skupinový
 * hovor jako u živého příběhu ([LiveStoryRepository]) a tentýž přenos (ntgcalls), jen se
 * připojuje jinou funkcí a má účastníky, kteří mluví a posílají obraz každý zvlášť.
 */
interface VideoChatRepository : GroupCallStream {
    suspend fun leave(groupCallId: Int)

    suspend fun call(groupCallId: Int): Result<VideoChatCall>

    override suspend fun isActive(groupCallId: Int): Boolean = call(groupCallId).getOrNull()?.isActive == true

    /** Změny hovoru (počet účastníků, konec) pro všechny hovory; filtruje volající. */
    val callUpdates: Flow<VideoChatCall>

    /** Dočte účastníky — přijdou v [participantUpdates]. Jen v připojeném hovoru. */
    suspend fun loadParticipants(groupCallId: Int)

    /** Účastníci přicházejí a mění se jen updaty, pro všechny hovory; filtruje volající. */
    val participantUpdates: Flow<VideoChatParticipantUpdate>

    /**
     * Ztlumí, nebo odtlumí účastníka [participantId] pro všechny. Sebe odtlumit smí jen ten,
     * komu to správce dovolil ([VideoChatParticipant.canUnmuteSelf]).
     */
    suspend fun setMuted(groupCallId: Int, participantId: Long, muted: Boolean): Result<Unit>

    /** Zvedne, nebo spustí ruku — žádost o slovo, když mluvit nesmí. */
    suspend fun setHandRaised(groupCallId: Int, participantId: Long, raised: Boolean): Result<Unit>

    /** Název chatu, kterému videochat patří — nadpis, když správce videochat nepojmenoval. */
    suspend fun chatTitle(chatId: Long): String?
}

data class VideoChatCall(
    val groupCallId: Int,
    val isActive: Boolean,
    val participantCount: Int,
    /** Název od správce; prázdný = bez názvu. */
    val title: String,
    /** Živé vysílání přes RTMP — vysílá server, účastníci jen poslouchají. */
    val isRtmp: Boolean,
)

/** Účastník videochatu, jak ho potřebuje seznam i přenos (obraz podle endpointu). */
data class VideoChatParticipant(
    val id: Long,
    val name: String,
    val avatarFileId: Int?,
    val camera: LiveVideo?,
    val screen: LiveVideo?,
    /** Ztlumený pro všechny — sám, nebo správcem. */
    val isMuted: Boolean,
    /** Ztlumený, ale smí se odtlumit sám; `false` u ztlumeného = ztlumil ho správce. */
    val canUnmuteSelf: Boolean,
    val isHandRaised: Boolean,
    val isCurrentUser: Boolean,
    /** Pořadí v seznamu; porovnává se jako text, větší výš. */
    val order: String,
)

/** Změna účastníka; prázdné [VideoChatParticipant.order] znamená, že ze seznamu odešel. */
data class VideoChatParticipantUpdate(val groupCallId: Int, val participant: VideoChatParticipant)
