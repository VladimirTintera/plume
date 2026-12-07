package eu.tintera.plume.core.telegram

import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.MessageStory
import dev.g000sha256.tdl.dto.MessageSenderChat
import dev.g000sha256.tdl.dto.Story
import dev.g000sha256.tdl.TdlThrowable
import dev.g000sha256.tdl.toResult
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keše, které potřebuje převod zpráv ([TdlMessageConverter]) i repository konverzace:
 * odesílatelé (jméno a avatar), vlastní id účtu, veřejná jména inline botů, efekty zpráv
 * a sdílené příběhy. Každá platí jen pro klienta, pro kterého vznikla — po přihlášení jiného
 * účtu se zahodí.
 */
internal class TdlMessageCaches(private val holder: TelegramClientHolder) {
    private val logger = Logger.withTag("Conversation")

    private val client: TdlClient get() = holder.client

    /**
     * Keš odesílatelů (jméno + avatar).
     *
     * Ve skupině pošle padesát zpráv deset lidí a u reakcí se tytéž osoby opakují napříč emoji;
     * bez keše by to znamenalo desítky `getUser` volání jen kvůli hlavičkám bublin a avatarům.
     */
    private val senders = mutableMapOf<Long, SenderInfo>()

    private val sendersMutex = Mutex()

    /**
     * Klient, pro kterého keš [senders] platí. Po odhlášení a přihlášení jiného účtu může mít
     * tentýž uživatel jiné jméno (kontakty jsou per účet) a profilovky jiná `fileId`.
     */
    private var sendersClient: TdlClient? = null

    /**
     * Id vlastního účtu — a tím i id chatu Uložených zpráv (je to soukromý chat se sebou).
     *
     * Drží se stejně jako keš odesílatelů, tedy jen pro klienta, pro kterého platí: po odhlášení
     * a přihlášení jiného účtu je id jiné. `getMe` je lokální dotaz, takže tohle šetří jen
     * opakování, ne síť.
     */
    private var myId: Long? = null

    private var myIdClient: TdlClient? = null

    private val myIdMutex = Mutex()

    /**
     * Veřejné jméno inline bota u zprávy „přes @bot". Lokální dotaz, ale v historii se tentýž
     * bot opakuje u každé zprávy, takže se pamatuje — pro jednu instanci klienta, jako odesílatelé.
     * Bot bez veřejného jména (nemělo by nastat) = `null`, a značka se neukáže.
     */
    internal suspend fun botUsername(userId: Long): String? = botUsernamesMutex.withLock {
        val current = client
        val cache = botUsernames?.takeIf { it.first === current }?.second
            ?: mutableMapOf<Long, String?>().also { botUsernames = current to it }
        if (userId in cache) return@withLock cache[userId]
        val username = current.getUser(userId = userId).toResult().getOrNull()
            ?.usernames?.publicName()
        cache[userId] = username
        username
    }

    internal suspend fun story(posterChatId: Long, storyId: Int): MessageMedia.Story =
        MessageStory(storyPosterChatId = posterChatId, storyId = storyId, viaMention = false)
            .toMedia(sharedStory(posterChatId, storyId)) { id -> resolveSender(id)?.title }

    private var botUsernames: Pair<TdlClient, MutableMap<Long, String?>>? = null

    private val botUsernamesMutex = Mutex()

    /**
     * Efekt zprávy podle id. Efektů je pár desítek a v chatu se opakují, takže se pamatují —
     * pro jednu instanci klienta: `fileId` animace platí jen v databázi, ze které přišel.
     * Efekt, který server nevydá (zrušený, nedostupný), je `null` a zpráva se ukáže bez něj.
     */
    internal suspend fun messageEffect(effectId: Long): MessageEffect? = effectsMutex.withLock {
        val current = client
        val cache = effects?.takeIf { it.first === current }?.second
            ?: mutableMapOf<Long, MessageEffect?>().also { effects = current to it }
        if (effectId in cache) return@withLock cache[effectId]
        val effect = current.getMessageEffect(effectId = effectId).toResult()
            .onFailure { logger.w(it) { "Efekt zprávy $effectId se nepodařilo načíst" } }
            .getOrNull()
            ?.toMessageEffect()
        cache[effectId] = effect
        effect
    }

    internal suspend fun sendableEffects(ids: List<Long>): List<MessageEffect> {
        val all = ids.mapNotNull { messageEffect(it) }
        // Na Premium se ptá, jen když je co odfiltrovat — a pokaždé znovu, předplatné se mění.
        val isPremium = all.none { it.needsPremium } ||
            client.getMe().toResult().getOrNull()?.isPremium == true
        return all.filter { isPremium || !it.needsPremium }
    }

    private var effects: Pair<TdlClient, MutableMap<Long, MessageEffect?>>? = null

    private val effectsMutex = Mutex()

    /**
     * Sdílený příběh pro kartu ve zprávě. Napřed lokálně (TDLib příběh ze zprávy obvykle zná),
     * pak ze serveru. Pamatuje se pro instanci klienta jako efekt — zpráva se převádí znovu při
     * každém přečtení a reakci, a dotaz na server kvůli tomu by byl zbytečný. **Pamatuje se
     * i „není"**, ale jen když to řekl server (chyba 4xx — vypršelý příběh je 404, autor, který
     * příběhy nikdy neměl, 400 `STORIES_NEVER_CREATED`): výpadek spojení příběh nezruší a příště
     * se zkusí znovu.
     *
     * **Dotaz na server má strop** ([STORY_FETCH_TIMEOUT]). Převod zprávy je součást načítání
     * historie a TDLib bez spojení na síť čeká — bez stropu by jeden sdílený příběh zdržel celou
     * konverzaci. Nedočkaný příběh se ukáže jako nedostupný a s další úpravou zprávy se zkusí znovu.
     */
    internal suspend fun sharedStory(posterChatId: Long, storyId: Int): Story? = storiesMutex.withLock {
        val current = client
        val cache = stories?.takeIf { it.first === current }?.second
            ?: mutableMapOf<Pair<Long, Int>, Story?>().also { stories = current to it }
        val key = posterChatId to storyId
        if (key in cache) return@withLock cache[key]
        current.getStory(storyPosterChatId = posterChatId, storyId = storyId, onlyLocal = true).toResult().getOrNull()
            ?.let { return@withLock it.also { story -> cache[key] = story } }
        val remote = withTimeoutOrNull(STORY_FETCH_TIMEOUT) {
            current.getStory(storyPosterChatId = posterChatId, storyId = storyId, onlyLocal = false).toResult()
        } ?: return@withLock null
        remote
            .onSuccess { cache[key] = it }
            .onFailure { failure ->
                if (failure is TdlThrowable && failure.code in CLIENT_ERRORS) {
                    cache[key] = null
                } else {
                    logger.w(failure) { "Příběh $posterChatId/$storyId se nepodařilo načíst" }
                }
            }
            .getOrNull()
    }

    private var stories: Pair<TdlClient, MutableMap<Pair<Long, Int>, Story?>>? = null

    private val storiesMutex = Mutex()

    internal suspend fun myId(): Long? = myIdMutex.withLock {
        if (myIdClient !== client) {
            myId = null
            myIdClient = client
        }
        myId ?: client.getMe().toResult().getOrNull()?.id?.also { myId = it }
    }

    internal suspend fun resolveSender(senderId: Long): SenderInfo? {
        if (senderId == 0L) return null

        sendersMutex.withLock {
            if (sendersClient !== client) {
                senders.clear()
                sendersClient = client
            }
            senders[senderId]
        }?.let { return it }

        val user = client.getUser(senderId).toResult().getOrNull()

        val resolved = if (user != null) {
            val name = listOf(user.firstName, user.lastName)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .ifBlank { null }
                ?: return null

            SenderInfo(
                id = senderId,
                title = name,
                avatarFileId = user.profilePhoto?.small?.id,
                verification = user.verificationStatus.toVerification(),
            )
        } else {
            // Odesílatel může být kanál (MessageSenderChat), ne uživatel — getUser pak selže.
            val chat = client.getChat(senderId).toResult().getOrNull() ?: return null
            SenderInfo(
                id = senderId,
                title = chat.title,
                avatarFileId = chat.photo?.small?.id,
                verification = client.verificationOf(chat),
            )
        }

        sendersMutex.withLock { senders[senderId] = resolved }
        return resolved
    }
}

/** Odpovědi serveru, které říkají „takový příběh není" — na rozdíl od výpadku spojení. */
private val CLIENT_ERRORS = 400..499

/** Jak dlouho smí převod zprávy čekat na sdílený příběh ze serveru. */
private val STORY_FETCH_TIMEOUT = 3.seconds
