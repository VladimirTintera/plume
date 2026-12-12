package eu.tintera.plume.video

import eu.tintera.plume.core.settings.sync.OnDemandSync
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.video.RemovedPosition
import eu.tintera.plume.core.video.VideoPosition
import eu.tintera.plume.core.video.VideoSource
import eu.tintera.plume.core.video.withRestored
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.continue_watching_progress
import eu.tintera.plume.resources.sender_you
import eu.tintera.plume.ui.model.albumPrimary
import eu.tintera.plume.ui.model.chatPreviewLine
import eu.tintera.plume.ui.model.formatDuration
import eu.tintera.plume.ui.model.meaningfulFileName
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch

/**
 * Seznam pamatovaných pozic, nad kterým stojí [ContinueWatching]: telefon je drží v nastavení,
 * televize v `SharedPreferences`. Platforma dodá jen čtení a zápis celého seznamu; co se do něj
 * zapíše, rozhodují společná pravidla (`withPosition`, [ContinueWatching.remove]).
 */
interface VideoPositionList : VideoPositionStore {
    val all: StateFlow<List<VideoPosition>>

    /** Atomická změna celého seznamu (přehrávač, synchronizace a odebrání se nesmí přepsat). */
    fun update(transform: (List<VideoPosition>) -> List<VideoPosition>)
}

/** Rozkoukané video, jak ho ukáže seznam: pozice, zpráva s videem a chat. */
data class WatchingItem(
    val position: VideoPosition,
    val source: VideoSource,
    val chatTitle: String,
    val isOutgoing: Boolean,
    val senderName: String?,
    val video: MessageMedia.Video,
    /**
     * Text příspěvku (popisek videa), u alba popisek alba, ať je u kterékoli položky — bez něj
     * se v seznamu ztratí, o čem video je. Telefon ho ukáže v řádku, televize ho předá přehrávači.
     */
    val caption: String,
    /** Entity [caption] — kvůli zamaskování spoileru v řádku (`chatPreviewLine`). */
    val captionEntities: List<MessageEntity> = emptyList(),
) {
    val chatId: Long get() = source.chatId
    val messageId: Long get() = source.messageId

    /** Uložené zprávy: název chatu je jméno účtu, řádek ukáže „Uložené zprávy" jako jinde. */
    val isSavedMessages: Boolean get() = source.chatId == source.accountId

    /** Klíč seznamu: soubor je v seznamu nejvýš jednou. */
    val key: String get() = position.key

    /**
     * O čem video je — řádek pod názvem chatu na telefonu i televizi: text příspěvku jedním
     * odstavcem se zamaskovaným spoilerem ([chatPreviewLine]), a když chybí, jméno souboru, které
     * o videu něco říká ([meaningfulFileName], totéž jako název v přehrávači). Prázdný = video
     * bez popisku i smysluplného jména; samotný náhled a kanál by kontext ztratily.
     */
    val title: String
        get() = chatPreviewLine(caption, captionEntities).trim().replace(SPACES, " ")
            .ifBlank { meaningfulFileName(video.fileName).orEmpty() }

    /**
     * Řádek pod názvem: kdo video poslal (u vlastního „Vy", jinak jméno ze zprávy; kanál
     * a soukromý chat jméno nenesou, řekne ho název chatu) a „0:42 / 1:02:08". Platforma
     * položky jen přeloží a spojí tečkou.
     */
    val details: List<UiText>
        get() = listOfNotNull(
            if (isOutgoing) UiText(Res.string.sender_you) else senderName?.takeIf { it.isNotBlank() }?.let(UiText::Raw),
            position.progressText(video.durationSeconds),
        )
}

/**
 * „0:42 / 1:02:08" — kde se skončilo a celá délka; [durationSeconds] ze zprávy, a když ji
 * nenese, z pamatované pozice. Rozkoukaná videa i odznak na náhledu videa (televize).
 */
fun VideoPosition.progressText(durationSeconds: Int = 0): UiText = UiText(
    Res.string.continue_watching_progress,
    formatDuration((positionMs / 1000).toInt()),
    formatDuration(durationSeconds.takeIf { it > 0 } ?: (durationMs / 1000).toInt()),
)

/** Na kolik řádků se název rozkoukaného videa smí zalomit (telefon i televize). */
const val WATCHING_TITLE_MAX_LINES = 2

/** Víc mezer po sobě (z odstavců popisku) v řádku stačí jedna. */
private val SPACES = Regex(" {2,}")

/**
 * Rozkoukaná videa přihlášeného účtu — jedno pravidlo pro telefon (menu účtu → Rozkoukaná videa)
 * i televizi (záložka Rozkoukaná videa): pamatované pozice ([VideoPositionList]), které vědí, ze
 * které zprávy video hrálo ([VideoSource]).
 *
 * - **Jen videa tohoto účtu a bez zamčených chatů** ([positions]). Pozice jsou společné pro celou
 *   aplikaci (klíč je soubor), seznam ale patří účtu: zpráva se otevírá v jeho chatu. Účet je id
 *   Uložených zpráv, jako u záložek. Dokud účet nebo sada zamčených chatů není známá, je seznam
 *   prázdný — zamčený chat nesmí ani probliknout.
 * - **Zpráva se načte jednou a pamatuje se** ([items]): pozice se za přehrávání zapisuje každých
 *   pár vteřin a seznam by jinak pokaždé znovu četl všechny zprávy. Napřed se načtou chaty —
 *   video rozkoukané na druhém zařízení může být z chatu, který tohle ještě nenačetlo, a
 *   `getMessage` by bez něj selhal.
 * - **Zpráva, která už není** (smazaná, chat opuštěný) **nebo v ní není video, se tiše
 *   nevykreslí**; pozice zůstává, dokud ji nevytlačí novější (jako proužek v bublině).
 * - **Popisek alba se dohledá** ([captionOf]): v albu ho nese jen jedna zpráva, často jiná než
 *   ta s videem, a řádek by jinak zůstal bez textu příspěvku.
 * - **Otevřený seznam si sám říká o synchronizaci** ([sync]) hned a pak každých
 *   [REFRESH_PERIOD_MS]: úložiště změny neohlašuje, a kdo přešel od televize k telefonu (nebo
 *   naopak), chce vidět, kde na druhém zařízení skončil — ne stav z poslední pravidelné
 *   synchronizace. Telefon i televize jen dodají svou synchronizaci, kdy se volá, je tady.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ContinueWatching(
    private val store: VideoPositionList,
    private val chats: ChatRepository,
    private val conversations: ConversationRepository,
    /** Zamčené chaty: jejich videa seznam neukáže. `null` = sada se ještě čte. */
    locked: Flow<Set<Long>?> = flowOf(emptySet()),
    /** Synchronizace s ostatními zařízeními, dokud je seznam otevřený; `null` = bez ní. */
    private val sync: OnDemandSync? = null,
) {

    /** Nejnověji sledované první; jen videa ze zpráv tohoto účtu, bez zamčených chatů. */
    val positions: Flow<List<VideoPosition>> = combine(store.all, chats.savedMessagesChatId, locked) { list, account, hidden ->
        if (account == null || hidden == null) {
            emptyList()
        } else {
            list.filter { position ->
                val source = position.source
                source != null && source.accountId == account && source.chatId !in hidden
            }
        }
    }

    /**
     * Rozkoukaná videa i se zprávami, nejnověji sledovaná první. Načtené zprávy si pamatuje každý
     * odběr zvlášť (obrazovka, ViewModel), ne třída: ta žije s účtem a zprávy by v ní zastaraly.
     */
    fun items(): Flow<List<WatchingItem>> = channelFlow {
        // Výsledek synchronizace přijde změnou seznamu pozic, seznam na ni nečeká.
        sync?.let { onDemand ->
            launch {
                while (true) {
                    onDemand.syncNow()
                    delay(REFRESH_PERIOD_MS)
                }
            }
        }
        // Načtené zprávy; `null` = zpráva není nebo v ní video není.
        val loaded = mutableMapOf<VideoSource, WatchingItem?>()
        positions.mapLatest { list -> resolve(list, loaded) }.collect { send(it) }
    }

    /** Zdroj pro zápis pozice; `null`, dokud účet není znám (pozice se zapíše i tak, jen bez něj). */
    fun sourceFor(chatId: Long, messageId: Long): VideoSource? =
        chats.savedMessagesChatId.value?.let { account -> VideoSource(account, chatId, messageId) }

    /** Zapomene pozici (Odebrat); vrací ji i s pořadím kvůli „Vrátit". */
    fun remove(key: String): RemovedPosition? {
        var removed: RemovedPosition? = null
        store.update { list ->
            val index = list.indexOfFirst { it.key == key }
            if (index < 0) {
                list
            } else {
                removed = RemovedPosition(list[index], index)
                list.filterNot { it.key == key }
            }
        }
        return removed
    }

    /** Vrátí odebranou pozici na její místo — jen když se mezitím nezapsala nová. */
    fun restore(removed: RemovedPosition) = store.update { it.withRestored(removed) }

    private suspend fun resolve(positions: List<VideoPosition>, loaded: MutableMap<VideoSource, WatchingItem?>): List<WatchingItem> {
        val missing = positions.mapNotNull { it.source }.filterNot { it in loaded }
        if (missing.isNotEmpty()) {
            val titles = chats.summaries(missing.map { it.chatId }.distinct()).associate { it.id to it.title }
            missing.forEach { source ->
                val message = conversations.message(source.chatId, source.messageId).getOrNull()
                val video = message?.media as? MessageMedia.Video
                loaded[source] = if (message != null && video != null) {
                    val caption = captionOf(source.chatId, message)
                    WatchingItem(
                        position = VideoPosition("", 0, 0),
                        source = source,
                        chatTitle = titles[source.chatId].orEmpty(),
                        isOutgoing = message.isOutgoing,
                        senderName = message.senderName,
                        video = video,
                        caption = caption.text,
                        captionEntities = caption.entities,
                    )
                } else {
                    null
                }
            }
        }
        return positions.mapNotNull { position -> position.source?.let(loaded::get)?.copy(position = position) }
    }

    /**
     * Zpráva, která nese text příspěvku: sama, nebo u alba bez vlastního textu ta položka alba,
     * která popisek má ([albumPrimary], totéž pravidlo jako bublina). Album má nejvýš
     * [ALBUM_MAX_ITEMS] zpráv s id po sobě, takže stačí okno kolem videa na obě strany. Když se
     * okno nenačte, zůstane vlastní (prázdný) text — seznam kvůli tomu o video nepřijde.
     */
    private suspend fun captionOf(chatId: Long, message: ChatMessage): ChatMessage {
        if (message.text.isNotBlank() || message.mediaAlbumId == 0L) return message
        val window = conversations.history(
            chatId = chatId,
            fromMessageId = message.id,
            limit = 2 * ALBUM_MAX_ITEMS - 1,
            offset = -(ALBUM_MAX_ITEMS - 1),
        ).getOrNull() ?: return message
        val album = window.filter { it.mediaAlbumId == message.mediaAlbumId }
        return if (album.isEmpty()) message else albumPrimary(album)
    }

    private companion object {
        /** Nejvíc položek v jednom albu (Telegram). */
        const val ALBUM_MAX_ITEMS = 10

        /** Jak často si otevřený seznam říká o synchronizaci. */
        const val REFRESH_PERIOD_MS = 30_000L
    }
}
