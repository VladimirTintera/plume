package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.UpdateMessageSendFailed
import dev.g000sha256.tdl.dto.UpdateMessageSendSucceeded
import dev.g000sha256.tdl.dto.UpdateChatLastMessage
import kotlinx.coroutines.flow.mapNotNull
import dev.g000sha256.tdl.dto.UpdateSupergroupFullInfo
import dev.g000sha256.tdl.dto.UpdateSupergroup
import dev.g000sha256.tdl.dto.UpdateBasicGroup
import dev.g000sha256.tdl.dto.UpdateChatVideoChat
import dev.g000sha256.tdl.dto.ChatJoinRequestResultApproved
import dev.g000sha256.tdl.dto.ChatJoinRequestResultDeclined
import dev.g000sha256.tdl.dto.ChatJoinRequestResultQueued
import dev.g000sha256.tdl.dto.ChatJoinResult
import dev.g000sha256.tdl.dto.ChatJoinResultGuardBotApprovalRequired
import dev.g000sha256.tdl.dto.ChatJoinResultDeclined
import dev.g000sha256.tdl.dto.ChatJoinResultRequestSent
import dev.g000sha256.tdl.dto.ChatJoinResultSuccess
import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.toResult
import dev.g000sha256.tdl.dto.ChatList
import dev.g000sha256.tdl.dto.ChatListArchive
import dev.g000sha256.tdl.dto.ChatListFolder
import dev.g000sha256.tdl.dto.ChatFolderInfo
import dev.g000sha256.tdl.dto.ChatListMain
import dev.g000sha256.tdl.dto.ChatNotificationSettings
import dev.g000sha256.tdl.dto.ChatPosition
import dev.g000sha256.tdl.dto.ChatType
import dev.g000sha256.tdl.dto.ChatTypeBasicGroup
import dev.g000sha256.tdl.dto.ChatTypePrivate
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.Supergroup
import dev.g000sha256.tdl.dto.ChatAction
import dev.g000sha256.tdl.dto.ChatActionWatchingAnimations
import dev.g000sha256.tdl.dto.ChatActionCancel
import dev.g000sha256.tdl.dto.ChatActionChoosingSticker
import dev.g000sha256.tdl.dto.ChatActionRecordingVideo
import dev.g000sha256.tdl.dto.ChatActionRecordingVideoNote
import dev.g000sha256.tdl.dto.ChatActionRecordingVoiceNote
import dev.g000sha256.tdl.dto.ChatActionTyping
import dev.g000sha256.tdl.dto.ChatActionUploadingDocument
import dev.g000sha256.tdl.dto.ChatActionUploadingPhoto
import dev.g000sha256.tdl.dto.ChatActionUploadingVideo
import dev.g000sha256.tdl.dto.ChatActionUploadingVideoNote
import dev.g000sha256.tdl.dto.ChatActionUploadingVoiceNote
import dev.g000sha256.tdl.dto.ChatTypeSecret
import dev.g000sha256.tdl.dto.SecretChatStateReady
import dev.g000sha256.tdl.dto.SecretChatStatePending
import dev.g000sha256.tdl.dto.SecretChatStateClosed
import dev.g000sha256.tdl.dto.SecretChatState
import dev.g000sha256.tdl.dto.ChatActionBarReportAddBlock
import dev.g000sha256.tdl.dto.ChatActionBarReportSpam
import dev.g000sha256.tdl.dto.DraftMessage
import dev.g000sha256.tdl.dto.DraftMessageContentText
import dev.g000sha256.tdl.dto.MessageSender
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.UserTypeBot
import dev.g000sha256.tdl.dto.MessageSenderChat
import dev.g000sha256.tdl.dto.MessageTopicForum
import dev.g000sha256.tdl.dto.MessageSenderUser
import dev.g000sha256.tdl.dto.UserStatus
import dev.g000sha256.tdl.dto.UserStatusLastWeek
import dev.g000sha256.tdl.dto.UserStatusOffline
import dev.g000sha256.tdl.dto.UserStatusOnline
import dev.g000sha256.tdl.dto.UserStatusRecently
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlin.time.Duration
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import dev.g000sha256.tdl.dto.GroupCall
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.secret_chat_state_ready
import eu.tintera.plume.resources.secret_chat_state_pending
import eu.tintera.plume.resources.secret_chat_state_closed
import eu.tintera.plume.resources.chats_load_failed

/**
 * Živý seznam chatů nad TDLib.
 *
 * **Proč to není prosté `getChats()`:** TDLib nefunguje jako REST. `getChats` vrátí jen id těch
 * chatů, které už má v lokální databázi, a od té chvíle se **celý další vývoj děje updaty** —
 * nový chat, změna pořadí, nová poslední zpráva, přečtení. Klient si proto musí držet vlastní
 * mapu a řadit ji sám. Kdo tohle obejde periodickým dotazováním, dostane blikající seznam
 * a zbytečný provoz.
 *
 * **Řazení:** `ChatPosition.order` je int64, do kterého Telegram kóduje i připnutí — připnuté chaty
 * dostanou velmi vysoký order. Takže stačí řadit sestupně podle `order` a nic dopočítávat.
 * `order == 0` znamená, že chat v dané složce **není** — musí ze seznamu zmizet.
 *
 * **Drží se VŠECHNY chaty, které TDLib ohlásí, i ty mimo složky.** Složka je jen pozice
 * ([ChatStores.positions]); archivace je změna pozice, ne jiný chat. Dokud se držely jen chaty hlavního
 * seznamu, zahazovaly se updaty všech ostatních — archivovaný chat neukázal v hlavičce
 * konverzace „píše…" a po vrácení z archivu přišel o dostupnost protějšku.
 */
class TdlChatRepository(
    private val holder: TelegramClientHolder,
    private val session: TelegramSession,
    private val scope: CoroutineScope,
    /** Chaty zamčené v tomhle zařízení (`LockedChats`); bez aplikace (hodinky) žádné. */
    private val locked: Flow<Set<Long>> = flowOf(emptySet()),
) : ChatRepository,
    ChatBarActions by TdlChatBarActions(holder),
    SearchHistoryActions by TdlSearchHistoryActions(holder),
    ChatLinkActions by TdlChatLinkActions(holder),
    ChatListActions by TdlChatListActions(holder) {

    private val logger = Logger.withTag("Chats")

    private val client: TdlClient get() = holder.client

    /**
     * Zdroj pravdy: stav chatů po vlastnostech, každá s jediným zapisovatelem (viz [ChatStores],
     * kdo píše kterou, viz [collectChatState]). Drží se i chaty mimo složky. Pod [mutex].
     */
    private val stores = ChatStores()

    /** Seznamy složek složené ze [stores]; skládá jen změněné chaty. Pod [mutex]. */
    private val model = ChatListModel(stores)

    /**
     * Protějšek každého známého tajného chatu (chat → uživatel). Tajný chat má vlastní id, takže
     * updaty uživatele (dostupnost, ověření), které se na soukromý chat mapují přímo id, by ho
     * jinak minuly. Pod [mutex] jako [stores].
     */
    private val secretPeers = mutableMapOf<Long, Long>()

    /**
     * Zamčené chaty ([locked]). Mimo [ChatFolder.Locked] se nikde neukazují: [publish] je vynechá
     * ze složek, [summariesFor] z hledání a výběrů a [publishUnread] je odečte z počtů
     * nepřečtených, které posílá TDLib za celé složky. Pod [mutex] jako [stores].
     */
    private var hidden: Set<Long> = emptySet()

    /**
     * Přišla už sada zamčených? Do té doby se seznamy ani počty nevydají (zůstanou „načítá se"):
     * s prázdnou sadou by se zamčené chaty po startu na chvíli ukázaly. Nastavení se načte
     * dřív, než TDLib pošle první chaty, takže se na to v praxi nečeká.
     */
    private var hiddenLoaded = false

    /** Totéž co [hidden] pro toky nad [all] (koncepty): [all] se změnou zámku nezmění. */
    private val hiddenIds = MutableStateFlow<Set<Long>>(emptySet())

    override val lockedChatIds: StateFlow<Set<Long>> = hiddenIds.asStateFlow()
    private val mutex = Mutex()

    /**
     * Seznam každé složky, o kterou si někdo řekl. Hlavní seznam a archiv jsou tu od začátku,
     * složky Telegramu přibývají až s [chats] — publikovat seznam složky, kterou nikdo nečte,
     * by byla práce navíc při každém updatu. Mapa se jen rozšiřuje a čte bez zámku
     * (`chats` není `suspend`), proto `MutableStateFlow` s výměnou celé mapy.
     */
    private val lists = MutableStateFlow<Map<ChatFolder, MutableStateFlow<ChatListState>>>(
        listOf(ChatFolder.Main, ChatFolder.Archive).associateWith { MutableStateFlow(ChatListState.Loading) },
    )

    private fun listFor(folder: ChatFolder): MutableStateFlow<ChatListState> {
        lists.value[folder]?.let { return it }
        lists.update { current -> if (folder in current) current else current + (folder to MutableStateFlow(ChatListState.Loading)) }
        return lists.value.getValue(folder)
    }

    private val _chatFolders = MutableStateFlow(ChatFolders())

    override val chatFolders: StateFlow<ChatFolders> = _chatFolders.asStateFlow()

    private val _folderUnread = MutableStateFlow<Map<Int, ArchiveUnread>>(emptyMap())

    override val folderUnread: StateFlow<Map<Int, ArchiveUnread>> = _folderUnread.asStateFlow()

    /** Všechny známé chaty — pro [typing] a [drafts], kterým na složce nezáleží. */
    private val all = MutableStateFlow<Map<Long, ChatSummary>>(emptyMap())

    override val drafts: Flow<List<ChatSummary>> = combine(all, hiddenIds) { chats, locked ->
            chats.values
                // [all] zamčené nese (potřebuje je konverzace), přehled konceptů ne.
                .filter { it.draft != null && it.id !in locked }
                .sortedByDescending { it.draft?.timestamp ?: 0 }
        }
        .distinctUntilChanged()

    override val forumChats: Flow<List<ChatSummary>> = all
        .map { chats -> chats.values.filter { it.isForum } }
        .distinctUntilChanged()

    override suspend fun clearAllDrafts(): Result<Unit> =
        holder.client.clearAllDraftMessages(excludeSecretChats = false).toResult().map { }

    override suspend fun deleteDraft(chatId: Long): Result<DraftRestore?> {
        // Koncept se čte z TDLib, ne z [all]: tam je jen text a entity, a vrácení má obnovit
        // i odpověď a náhled odkazu. Datum se při vrácení přepíše na teď (ověřeno na emulátoru),
        // takže se vrácený koncept zařadí v přehledu nahoru.
        val draft = client.getChat(chatId = chatId).toResult().getOrElse { return Result.failure(it) }.draftMessage
            ?: return Result.success(null)
        return client.setChatDraftMessage(chatId = chatId, topicId = null, draftMessage = null)
            .toResult()
            .map {
                DraftRestore {
                    client.setChatDraftMessage(chatId = chatId, topicId = null, draftMessage = draft).toResult().map { }
                }
            }
    }

    /**
     * Kdo v chatu naposledy ohlásil činnost. `ChatSummary` nese jen DRUH činnosti (seznamu
     * chatů stačí „píše…"); konverzace ve skupině potřebuje i tvář. Zhasíná se spolu s činností
     * v [all], takže tu stará hodnota může zůstat — bez činnosti se nečte.
     */
    private val activitySenders = MutableStateFlow<Map<Long, ActivitySource>>(emptyMap())

    private val _archiveUnread = MutableStateFlow(ArchiveUnread())

    override val archiveUnread: StateFlow<ArchiveUnread> = _archiveUnread.asStateFlow()

    private val _mainUnread = MutableStateFlow(ArchiveUnread())

    override val mainUnread: StateFlow<ArchiveUnread> = _mainUnread.asStateFlow()

    private val _unreadMessages = MutableStateFlow<Int?>(null)

    override val unreadMessages: StateFlow<Int?> = _unreadMessages.asStateFlow()

    /**
     * Počty, jak je posílá TDLib za celé složky — i se zamčenými chaty. Veřejné hodnoty výš jsou
     * z nich odečtené ([publishUnread]); jinak by odznak prozradil zprávu v zamčeném chatu.
     */
    private var rawMainUnread = ArchiveUnread()
    private var rawArchiveUnread = ArchiveUnread()
    private var rawFolderUnread = emptyMap<Int, ArchiveUnread>()
    private var rawUnreadMessages: Int? = null

    override fun chats(folder: ChatFolder): StateFlow<ChatListState> {
        val list = listFor(folder)
        // Seznam složky, kterou už repository zná z pozic, se publikuje hned — jinak by do
        // prvního updatu ukazoval načítání, i když chaty v paměti jsou.
        // Zamčené chaty se skládají jen ze známých chatů, TDLib je sám neposílá.
        if (folder is ChatFolder.Custom || folder == ChatFolder.Locked) scope.launch { publish() }
        return list.asStateFlow()
    }

    override fun typing(chatId: Long): Flow<ChatTyping?> =
        combine(
            all.map { it[chatId]?.activity }.distinctUntilChanged(),
            activitySenders.map { it[chatId] }.distinctUntilChanged(),
        ) { activity, source ->
            if (activity != null && source != null) ChatTyping(activity, source.senderId, source.topicId) else null
        }
            .distinctUntilChanged()

    /** Složky, u kterých TDLib ohlásil, že další chaty už nejsou. */
    private val exhausted = mutableSetOf<ChatFolder>()

    /** Složky, které se aspoň jednou přečetly z lokální databáze — do té doby se načítají. */
    private val synced = mutableSetOf<ChatFolder>()
    private var started = false

    /** Id přihlášeného účtu; `null`, dokud přihlášení neproběhne. Je to i id Uložených zpráv. */
    private val me = MutableStateFlow<Long?>(null)
    private val myUserId: Long? get() = me.value

    override val savedMessagesChatId: StateFlow<Long?> = me.asStateFlow()

    private val dice = MutableStateFlow<List<String>>(emptyList())
    override val diceEmojis: StateFlow<List<String>> = dice.asStateFlow()

    private val effects = MutableStateFlow<List<Long>>(emptyList())
    override val availableEffectIds: StateFlow<List<Long>> = effects.asStateFlow()

    private val trial = MutableStateFlow<SpeechTrial?>(null)
    override val speechTrial: StateFlow<SpeechTrial?> = trial.asStateFlow()

    private val premium = MutableStateFlow(false)
    override val isPremium: StateFlow<Boolean> = premium.asStateFlow()

    /**
     * Rozhodnutí strážních botů (`updateChatJoinResult`) jako dvojice id dotazu a výsledku.
     * Odebírá se od startu a pár posledních se pamatuje: kdo začne čekat až po odpovědi na
     * `joinChat`, nesmí rozhodnutí minout, ani kdyby bot schválil hned.
     */
    private val guardDecisions = MutableSharedFlow<Pair<Long, GuardDecision>>(replay = GUARD_DECISIONS_KEPT)

    /**
     * Členové online po chatech (`updateChatOnlineMemberCount`). Odebírá se od startu: TDLib
     * počet pošle hned po `openChat`, klidně dřív, než konverzace stihne začít poslouchat.
     */
    private val onlineMembers = MutableStateFlow<Map<Long, Int>>(emptyMap())

    /** Odpočty zhasnutí „píše…", jeden na chat. */
    private val activityTimers = mutableMapOf<Long, Job>()

    init {
        start()
    }

    private fun start() {
        if (started) return
        started = true

        // Odběry musí stát dřív, než odejde první `loadChats` — jinak se první dávka updatů ztratí
        // a seznam zůstane prázdný, i když data v databázi jsou. Stejný důvod jako u auth automatu.
        logger.d { "Repository startuje — odběry se registrují." }
        collectUpdates()

        // Zamčené chaty: změna sady přestaví seznamy i počty. Zamčený chat, který repository ještě
        // nezná (archiv, který nikdo neotevřel), se dočte — bez něj by se nedal odečíst z počtů
        // nepřečtených a seznam zamčených by byl neúplný.
        scope.launch {
            locked.distinctUntilChanged().collect { ids ->
                val unknown = mutex.withLock {
                    hidden = ids
                    hiddenLoaded = true
                    ids.filterNot { it in stores.identity }
                }
                hiddenIds.value = ids
                if (unknown.isNotEmpty() && me.value != null) summariesFor(unknown.toLongArray(), includeLocked = true)
                publish()
            }
        }

        // Chaty se dají číst až po přihlášení; předtím TDLib odpoví chybou.
        scope.launch {
            session.authStage.collect { stage ->
                when (stage) {
                    AuthStage.Ready -> {
                        // Vlastní id se potřebuje u „píše…", aby se nehlásila naše vlastní
                        // činnost. Zjišťuje se jednou, ne při každém updatu.
                        me.value = session.me().getOrNull()?.id
                        premium.value = client.getMe().toResult().getOrNull()?.isPremium == true
                        // Uložené zprávy musí TDLib znát, jinak je nejde otevřít ani do nich
                        // přeposlat či sdílet — u účtu, který si nic neuložil, v databázi
                        // nejsou. `createPrivateChat` je lokální a nic neposílá.
                        me.value?.let { openSavedMessages() }
                        loadMore()
                    }

                    AuthStage.LoggingOut -> clear()
                    else -> Unit
                }
            }
        }
    }

    private fun collectUpdates() {
        scope.launch {
            holder.updates { diceEmojisUpdates }.collect { update -> dice.value = update.emojis.toList() }
        }
        scope.launch {
            holder.updates { speechRecognitionTrialUpdates }.collect { update ->
                logger.i {
                    "Zkušební přepisy: ${update.leftCount} z ${update.weeklyCount} za týden, " +
                        "do ${update.maxMediaDuration} s, obnova ${update.nextResetDate}"
                }
                trial.value = SpeechTrial(
                    maxMediaDurationSeconds = update.maxMediaDuration,
                    weeklyCount = update.weeklyCount,
                    leftCount = update.leftCount,
                    nextResetDate = update.nextResetDate.toLong(),
                )
            }
        }
        scope.launch {
            holder.updates { availableMessageEffectsUpdates }.collect { update ->
                effects.value = (update.reactionEffectIds.toList() + update.stickerEffectIds.toList()).distinct()
            }
        }

        collectChatState()

        scope.launch {
            holder.updates { chatOnlineMemberCountUpdates }.collect { update ->
                onlineMembers.update { it + (update.chatId to update.onlineMemberCount) }
            }
        }

        scope.launch {
            holder.updates { chatJoinResultUpdates }.collect { update ->
                val decision = when (update.result) {
                    is ChatJoinRequestResultApproved -> GuardDecision.Approved(update.chatId)
                    is ChatJoinRequestResultDeclined -> GuardDecision.Declined
                    is ChatJoinRequestResultQueued -> GuardDecision.Queued
                }
                logger.i { "Strážní bot rozhodl o vstupu ${update.queryId}: $decision" }
                guardDecisions.emit(update.queryId to decision)
            }
        }

        // Zavřený klient během odhlašování ještě stihne poslat updaty, které by do seznamu vrátily
        // chaty odhlášeného účtu. Úklid až po výměně klienta je poslední slovo.
        scope.launch {
            holder.replaced.collect { clear() }
        }

        /*
         * Počet nepřečtených chatů v hlavním seznamu, v archivu a ve složkách. Nepočítá se nad
         * [chats] — archiv i složka se načítají až při otevření, takže dokud je nikdo neotevřel,
         * není z čeho počítat; tohle chodí i bez nich. TDLib ho posílá jen se zapnutou databází
         * zpráv (`useMessageDatabase`).
         */
        scope.launch {
            holder.updates { unreadChatCountUpdates }.collect { update ->
                val unread = ArchiveUnread(chats = update.unreadCount, unmutedChats = update.unreadUnmutedCount)
                mutex.withLock {
                    when (val list = update.chatList) {
                        is ChatListMain -> rawMainUnread = unread
                        is ChatListArchive -> rawArchiveUnread = unread
                        is ChatListFolder -> rawFolderUnread = rawFolderUnread + (list.chatFolderId to unread)
                        else -> Unit
                    }
                }
                publishUnread()
            }
        }

        // Nepřečtené zprávy hlavního seznamu pro odznak na ikoně; stejná podmínka jako výš.
        scope.launch {
            holder.updates { unreadMessageCountUpdates }.collect { update ->
                if (update.chatList is ChatListMain) {
                    mutex.withLock { rawUnreadMessages = update.unreadUnmutedCount }
                    publishUnread()
                }
            }
        }

        /*
         * Složky Telegramu. Přijdou hned po startu klienta a po každé změně (i z jiného
         * zařízení) celé najednou, takže se seznam jen nahradí. Složka, která zmizela, nechá
         * po sobě pozice chatů — TDLib je ruší sám odebráním ze seznamu.
         */
        scope.launch {
            holder.updates { chatFoldersUpdates }.collect { update ->
                _chatFolders.value = ChatFolders(
                    folders = update.chatFolders.map { it.toTab() },
                    mainPosition = update.mainChatListPosition,
                )
            }
        }
    }

    /**
     * Odběry, které píšou stav chatů do [stores]: tady je celá tabulka „update → úložiště"
     * a každé úložiště má právě jeden řádek. Proč jeden zapisovatel, viz [ChatStores].
     *
     * Vlastní odběr na druh updatu, ne jeden na všechno: pomalý update (náhled zprávy se
     * dočítá) by jinak zdržel všechny ostatní. Společný odběr mají jen updaty, které píšou
     * TOTÉŽ — tam rozhoduje pořadí od TDLib.
     */
    private fun collectChatState() {
        // Nový chat: snímek doplní, co o chatu ještě neřekly updaty.
        scope.launch {
            holder.updates { newChatUpdates }.collect { update -> upsert(update.chat) }
        }

        // Pozice ve složkách: jeden odběr pro všechny updaty, které je nesou — viz [positionChange].
        scope.launch {
            holder.updates { allUpdates }.collect { update ->
                val change = update.positionChange() ?: return@collect
                write { positions.apply(change) }
            }
        }

        /*
         * Poslední zpráva a potvrzení jejího odeslání. Odeslaná zpráva dostane po potvrzení nové
         * id a jiný stav (hodiny → fajfka, nebo vykřičník), poslední zprávou ale zůstává, takže
         * se na `UpdateChatLastMessage` spoléhat nedá (témata to řeší stejně, `TdlForumRepository`).
         * Obojí píše [ChatStores.lastMessage], proto jeden odběr. Náhled se připraví před zápisem
         * (text z prostředků, jméno odesílatele, obrázek) — zápis běží pod zámkem.
         */
        scope.launch {
            holder.updates { allUpdates }.collect { update ->
                when (update) {
                    is UpdateChatLastMessage -> {
                        val last = update.lastMessage.toLastMessage(client, kindOf(update.chatId)) { myUserId }
                        write { lastMessage.set(update.chatId, last) }
                    }
                    is UpdateMessageSendSucceeded -> write { sent(update.oldMessageId, update.message) }
                    is UpdateMessageSendFailed -> write { sent(update.oldMessageId, update.message) }
                    else -> Unit
                }
            }
        }

        // Zmínky, reakce a hlasy v anketách: každý počet nesou dva updaty (jen počet, nebo
        // i zpráva, o kterou jde). Oba píšou totéž, proto jeden odběr v pořadí od TDLib.
        scope.launch {
            holder.updates { allUpdates }.collect { update ->
                val (chatId, counter) = update.unreadCounter() ?: return@collect
                write { counter.storeIn(this, chatId) }
            }
        }

        storeUpdates({ chatTitleUpdates }) { title.set(it.chatId, it.title) }
        // Nová (nebo smazaná) fotka skupiny i kontaktu.
        storeUpdates({ chatPhotoUpdates }) { avatar.set(it.chatId, it.photo?.small?.id) }
        storeUpdates({ chatEmojiStatusUpdates }) { emojiStatus.set(it.chatId, it.emojiStatus.statusEmojiId()) }
        // Protějšek přečetl vlastní zprávy — fajfka u poslední z nich zdvojí.
        storeUpdates({ chatReadOutboxUpdates }) { readOutbox.set(it.chatId, it.lastReadOutboxMessageId) }
        storeUpdates({ chatReadInboxUpdates }) { unread.set(it.chatId, it.unreadCount) }
        storeUpdates({ chatDraftMessageUpdates }) { draft.set(it.chatId, it.draftMessage?.toChatDraft()) }
        // Ztlumení a ruční nepřečtení se mění z nabídky akcí, ale potvrzení chodí updatem —
        // stav se tedy nepřepisuje lokálně, čeká se na TDLib jako u všeho ostatního.
        storeUpdates({ chatNotificationSettingsUpdates }) { muted.set(it.chatId, it.notificationSettings.isMuted()) }
        storeUpdates({ chatIsMarkedAsUnreadUpdates }) { markedUnread.set(it.chatId, it.isMarkedAsUnread) }
        // „Zobrazit jako zprávy / jako témata": drží ji server, update přijde i z jiného zařízení
        // a když správce témata vypne nebo zapne (TDLib hodnotu skládá i z toho, jestli je chat fórum).
        storeUpdates({ chatViewAsTopicsUpdates }) { viewAsTopics.set(it.chatId, it.viewAsTopics) }

        // Dostupnost protějšku: soukromý chat má id uživatele, tajné chaty s ním jsou v [secretPeers].
        // Update uživatele bez chatu se uloží taky — chat se může objevit později.
        storeUpdates({ userStatusUpdates }) { update ->
            chatsOfUser(update.userId).forEach { presence.set(it, update.status.toPresence()) }
        }

        /*
         * Ověření a štítek podvodu nese uživatel a supergroupa, ne chat. Soukromý chat má id
         * uživatele, supergroupa (skupina i kanál) id odvozené z jejího — dva odběry tak píšou
         * různé chaty. Témata bota (BotFather) se zapínají za běhu a nese je typ uživatele.
         */
        storeUpdates({ userUpdates }) { update ->
            val verified = update.user.verificationStatus.toVerification()
            chatsOfUser(update.user.id).forEach { verification.set(it, verified) }
            (update.user.type as? UserTypeBot)?.let { forum.set(update.user.id, it.hasTopics) }
        }
        storeUpdates({ supergroupUpdates }) { update ->
            val chatId = supergroupChatId(update.supergroup.id)
            verification.set(chatId, update.supergroup.verificationStatus.toVerification())
            forum.set(chatId, update.supergroup.isForum)
            directMessages.set(chatId, update.supergroup.isDirectMessagesGroup)
        }

        /*
         * Stav tajného chatu. Prázdný tajný chat nemá poslední zprávu, takže pod jménem stojí
         * jeho stav — a ten se mění, když se protějšek připojí nebo chat ukončí. Chat s historií
         * má náhled zprávy a stav se neukazuje (skládá to [ChatStores.compose]).
         */
        scope.launch {
            holder.updates { secretChatUpdates }.collect { update ->
                val chat = client.createSecretChat(secretChatId = update.secretChat.id).toResult().getOrNull()
                    ?: return@collect
                val state = update.secretChat.state.preview()
                write { secretState.set(chat.id, state) }
            }
        }

        /*
         * „Píše…" a spol.
         *
         * Vlastní činnost se zahazuje — v seznamu by vypadalo divně, že chat hlásí psaní,
         * když píšeme my. TDLib činnost ukončuje samostatným `ChatActionCancel`, ale spolehnout
         * se na něj nestačí: kdyby se ztratil, zůstalo by „píše…" viset napořád. Proto se
         * každá činnost sama zhasne, když ji TDLib do [ACTIVITY_TIMEOUT_MS] nezopakuje.
         */
        scope.launch {
            holder.updates { chatActionUpdates }.collect { update ->
                val fromMe = (update.senderId as? MessageSenderUser)?.userId == myUserId
                val activity = if (fromMe) null else update.action.toActivity()

                if (activity != null) {
                    val sender = when (val id = update.senderId) {
                        is MessageSenderUser -> id.userId
                        is MessageSenderChat -> id.chatId
                    }
                    val topicId = (update.topicId as? MessageTopicForum)?.forumTopicId
                    activitySenders.update { it + (update.chatId to ActivitySource(sender, topicId)) }
                }
                write { this.activity.set(update.chatId, activity) }

                if (activity != null) scheduleActivityExpiry(update.chatId, activity)
            }
        }
    }

    /** Odběr jednoho druhu updatu, který píše do [stores] bez dotazů na TDLib. */
    private fun <U> storeUpdates(select: TdlClient.() -> Flow<U>, into: ChatStores.(U) -> Unit) {
        scope.launch {
            holder.updates(select).collect { update -> write { into(update) } }
        }
    }

    /** Zápis do [stores] pod [mutex] a vydání toho, co se změnilo. */
    private suspend fun write(change: ChatStores.() -> Unit) {
        mutex.withLock { stores.change() }
        publish()
    }

    /** Potvrzení (nebo selhání) odeslání zprávy — viz [LastMessage.sent]. */
    private fun ChatStores.sent(oldMessageId: Long, message: Message) {
        lastMessage.update(message.chatId) { it.sent(oldMessageId, message.id, message.sendingState.toSendState()) }
    }

    /**
     * Druh chatu kvůli jménu odesílatele v náhledu. Chat, který ještě nezapsal snímek, se dočte
     * (`getChat`, lokální) — jeho poslední zpráva přijde často dřív, než doběhne `UpdateNewChat`.
     */
    private suspend fun kindOf(chatId: Long): ChatKind? =
        mutex.withLock { stores.identity[chatId]?.kind }
            ?: client.getChat(chatId = chatId).toResult().getOrNull()?.type?.chatKind()

    /**
     * Zhasnutí činnosti, pokud ji TDLib mezitím nezopakoval.
     *
     * Běží vždycky jen jedna úloha na chat: nová zpráva o psaní tu předchozí zruší, takže se
     * odpočet posouvá a při souvislém psaní nikdy nedoběhne.
     */
    private fun scheduleActivityExpiry(chatId: Long, activity: ChatActivity) {
        activityTimers.remove(chatId)?.cancel()

        activityTimers[chatId] = scope.launch {
            delay(ACTIVITY_TIMEOUT_MS)
            write { this.activity.update(chatId) { if (it == activity) null else it } }
        }
    }

    /**
     * Doplní počáteční dostupnost protějšku.
     *
     * `updateUserStatus` chodí jen na ZMĚNU, takže bez tohohle by zelená tečka naskočila až ve
     * chvíli, kdy se protějšek odpojí a zase připojí. V soukromém chatu je `chatId` shodné
     * s `userId`, takže není co dohledávat.
     */
    private suspend fun ChatSummary.withPresence(): ChatSummary {
        if (!isPrivate) return this

        // Tajný chat: protějšek z mapy, id chatu není id uživatele.
        val userId = mutex.withLock { secretPeers[id] } ?: id
        val status = client.getUser(userId).toResult().getOrNull()?.status ?: return this
        return copy(presence = status.toPresence())
    }

    override fun muted(chatId: Long): Flow<Boolean?> =
        all.map { it[chatId]?.isMuted }.distinctUntilChanged()

    override fun appearance(chatId: Long): Flow<ChatAppearance?> = all.map { it[chatId]?.toAppearance() }.distinctUntilChanged()
    override fun appearanceNow(chatId: Long): ChatAppearance? = all.value[chatId]?.toAppearance()

    /**
     * Počet členů se čte znovu po každém updatu skupiny (čtení je lokální, kromě prvního
     * `getSupergroupFullInfo`). U supergroupy jen z plného info: `Supergroup.memberCount` je
     * podle dokumentace známé jen u chatů z některých seznamů, jinak nula.
     */
    override fun groupMembers(chatId: Long): Flow<GroupMembers?> = flow {
        val counts: Flow<GroupMembers?> = when (val type = client.getChat(chatId).toResult().getOrNull()?.type) {
            is ChatTypeSupergroup -> holder.changes {
                (it is UpdateSupergroupFullInfo && it.supergroupId == type.supergroupId) ||
                    (it is UpdateSupergroup && it.supergroup.id == type.supergroupId)
            }
                .map {
                    val count = client.getSupergroupFullInfo(supergroupId = type.supergroupId).toResult().getOrNull()?.memberCount
                        ?: client.getSupergroup(supergroupId = type.supergroupId).toResult().getOrNull()?.memberCount
                    count?.takeIf { it > 0 }?.let { GroupMembers(it, online = 0, isChannel = type.isChannel) }
                }
            is ChatTypeBasicGroup -> holder.changes { it is UpdateBasicGroup && it.basicGroup.id == type.basicGroupId }
                .mapNotNull { client.getBasicGroup(basicGroupId = type.basicGroupId).toResult().getOrNull()?.memberCount }
                .map { count -> count.takeIf { it > 0 }?.let { GroupMembers(it, online = 0, isChannel = false) } }
            else -> return@flow
        }
        emitAll(
            combine(counts, onlineMembers.map { it[chatId] ?: 0 }) { members, online ->
                // Kanál online nepočítá, a kdyby, „12 online" u odběratelů nic neříká.
                members?.copy(online = if (members.isChannel) 0 else online)
            }.distinctUntilChanged(),
        )
    }

    /** Veřejné chaty, jejich limit a skupiny bez aktivity — viz [TdlPublicChats]. */
    private val publicChats = TdlPublicChats(holder, logger) { ids -> summariesFor(ids) }
    override suspend fun inactiveGroups(): Result<List<ChatSummary>> = publicChats.inactiveGroups()
    override suspend fun canCreatePublicChat(): Result<Boolean> = publicChats.canCreatePublicChat()
    override suspend fun createdPublicChats(): Result<List<PublicChat>> = publicChats.createdPublicChats()
    override suspend fun releasePublicLink(chatId: Long): Result<Unit> = publicChats.releasePublicLink(chatId)
    override suspend fun suitableDiscussionChats(): List<ChatSummary> = publicChats.suitableDiscussionChats()

    /** Historie hovorů napříč chaty — viz [TdlCallHistory]. */
    private val calls = TdlCallHistory(holder, logger) { ids -> summariesFor(ids) }
    override suspend fun callHistory(offset: String, onlyMissed: Boolean): Result<CallHistoryPage> = calls.callHistory(offset, onlyMissed)
    override suspend fun deleteCallHistory(revoke: Boolean): Result<Unit> = calls.deleteCallHistory(revoke)
    override suspend fun deleteCallEntries(chatId: Long, messageIds: List<Long>, revoke: Boolean): Result<Unit> = calls.deleteCallEntries(chatId, messageIds, revoke)

    override fun unreadCount(chatId: Long): Flow<Int> =
        all.map { it[chatId]?.unreadCount ?: 0 }.distinctUntilChanged()

    override suspend fun setMuted(chatId: Long, muted: Boolean): Result<Unit> =
        setMuteFor(chatId, if (muted) MUTE_FOREVER else 0)

    override suspend fun muteFor(chatId: Long, duration: Duration): Result<Unit> =
        setMuteFor(chatId, duration.inWholeSeconds.toInt())

    /**
     * Ztlumení se nastavuje **celým objektem nastavení**, ne jedním polem.
     *
     * Ostatní hodnoty se proto musí přenést z aktuálního stavu chatu — poslat nový objekt
     * s výchozími hodnotami by uživateli tiše přepsalo třeba vlastní zvuk nebo náhledy.
     *
     * `useDefaultMuteFor = false` je nutné: dokud je `true`, jede chat podle globálního
     * nastavení a `muteFor` se ignoruje.
     */
    private suspend fun setMuteFor(chatId: Long, seconds: Int): Result<Unit> {
        val current = when (val result = client.getChat(chatId)) {
            is TdlResult.Failure -> return Result.failure(IllegalStateException(result.message))
            is TdlResult.Success -> result.result.notificationSettings
        }

        val updated = current.withMuteFor(seconds)

        return client.setChatNotificationSettings(chatId = chatId, notificationSettings = updated)
            .toResult()
            .map { }
    }

    /** Rozbor odkazů (`t.me`, `tg://`, pozvánky, složky…) — viz [TdlLinkResolver]. */
    private val links = TdlLinkResolver(holder, logger, savedMessagesChatId = { savedMessagesChatId.value }) { ids -> summariesFor(ids) }
    override suspend fun resolveLink(url: String): Result<InternalLink?> = links.resolveLink(url)

    override suspend fun awaitGuardDecision(queryId: Long): GuardDecision =
        guardDecisions.first { it.first == queryId }.second

    override suspend fun opensAsTopics(chatId: Long): Boolean =
        mutex.withLock { stores.compose(chatId)?.opensAsTopics }
            ?: client.getChat(chatId = chatId).toResult().getOrNull()?.let { client.opensAsTopics(it) }
            ?: false

    override suspend fun groupsForBot(asAdmin: Boolean): List<ChatSummary> {
        // Pořadí jako v seznamu chatů: hlavní seznam, pak archiv.
        val listed = listOf(ChatFolder.Main, ChatFolder.Archive)
            .flatMap { folder -> (listFor(folder).value as? ChatListState.Ready)?.chats.orEmpty() }
            .distinctBy { it.id }
            .filter { it.kind == ChatKind.Group }
        return listed.filter { summary ->
            val chat = client.getChat(chatId = summary.id).toResult().getOrNull() ?: return@filter false
            canAddBot(
                status = client.ownMemberStatus(chat),
                membersCanInvite = chat.permissions.canInviteUsers,
                asAdmin = asAdmin,
            )
        }
    }

    override suspend fun inlineQueryTargets(target: SwitchInlineTarget.Chosen): List<ChatSummary> {
        val saved = savedMessagesChatId.value
        val listed = listOf(ChatFolder.Main, ChatFolder.Archive)
            .flatMap { folder -> (listFor(folder).value as? ChatListState.Ready)?.chats.orEmpty() }
            .distinctBy { it.id }
            .filter { it.id != saved }
        /*
         * Druh chatu nese položka seznamu, takže TDLib se ptá jen tam, kde chat projít může.
         * Dotaz na každý chat v seznamu (stovky) trval na emulátoru přes minutu.
         */
        return listed.filter { summary ->
            when (summary.kind) {
                // Do soukromého chatu se píše vždycky; bota od člověka rozliší až uživatel za
                // chatem (lokální dotaz), a jen když bot dovolil jedno a druhé ne.
                ChatKind.Private -> when {
                    target.users == target.bots -> target.users
                    else -> {
                        val isBot = client.getUser(userId = summary.id).toResult().getOrNull()?.type is UserTypeBot
                        target.allows(ChatKind.Private, isBot)
                    }
                }
                ChatKind.Group, ChatKind.Channel -> target.allows(summary.kind, isBot = false) && run {
                    val chat = client.getChat(chatId = summary.id).toResult().getOrNull() ?: return@run false
                    writeAccess(
                        isChannel = (chat.type as? ChatTypeSupergroup)?.isChannel == true,
                        status = client.ownMemberStatus(chat),
                        membersCanSend = chat.permissions.canSendBasicMessages,
                    ) == WriteAccess.Allowed
                }
            }
        }
    }

    override suspend fun contacts(): Result<List<ChatSummary>> =
        client.getContacts().toResult().map { users ->
            val chatIds = users.userIds.toList().mapNotNull { userId ->
                when (val chat = client.createPrivateChat(userId = userId, force = false)) {
                    is TdlResult.Success -> chat.result.id
                    is TdlResult.Failure -> {
                        logger.w { "createPrivateChat($userId) selhalo: ${chat.code} ${chat.message}" }
                        null
                    }
                }
            }
            val summaries = summariesFor(chatIds.toLongArray()).map { it.withPresence() }
            summaries.sortedBy { it.title.lowercase() }
        }

    // Na konkrétní chaty se ptá konverzace, profil a hovor — tam zamčený chat patří.
    override suspend fun summaries(chatIds: List<Long>): List<ChatSummary> = summariesFor(chatIds.toLongArray(), includeLocked = true)

    override suspend fun takesPartIn(chatId: Long): Boolean {
        // `getChat`, `getSupergroup` i `getBasicGroup` jsou u běžného účtu offline dotazy.
        // Neznámý chat (s tímhle člověkem účet nikdy nepsal) skončí chybou, tedy `false`.
        val chat = client.getChat(chatId = chatId).toResult().getOrNull() ?: return false
        return when (chat.type) {
            is ChatTypePrivate -> chat.lastMessage != null || chat.positions.isNotEmpty()
            is ChatTypeBasicGroup, is ChatTypeSupergroup -> client.ownMemberStatus(chat).isMember()
            else -> false
        }
    }

    override suspend fun openSavedMessages(): Result<Long> {
        val userId = me.value ?: session.me().getOrNull()?.id
            ?: return Result.failure(IllegalStateException("Účet není přihlášený."))
        return holder.client.createPrivateChat(userId = userId, force = false).toResult().map { it.id }
    }

    override suspend fun deleteOrLeave(chatId: Long): Result<Unit> {
        val (summary, sponsor) = mutex.withLock { stores.compose(chatId) to stores.positions[chatId]?.get(ChatFolder.Main)?.sponsor }
        summary ?: return Result.failure(IllegalStateException("Chat není známý."))

        // Oznámení od Telegramu se skrývá smazáním historie s odebráním ze seznamu; z kanálu se
        // neodchází, uživatel v něm není (TDLib `delete_dialog_history` u sponzorovaného chatu).
        val result = if (summary.isPrivate || sponsor is ChatSponsor.Announcement) {
            client.deleteChatHistory(
                chatId = chatId,
                // Chat zmizí i ze seznamu, ne jen vyprázdní.
                removeFromChatList = true,
                // `true` by smazalo zprávy i protějšku. Z položky v seznamu to nikdo nečeká.
                revoke = false,
            )
        } else {
            client.leaveChat(chatId = chatId)
        }

        return result.toResult().map { }
    }

    override suspend fun spamActions(chatId: Long): Result<SpamActions> = runCatching {
        val chat = client.getChat(chatId = chatId).toResult().getOrThrow()
        val userId = chat.blockableUserId()
        SpamActions(
            canBlock = userId != null,
            // Blokovaného pozná jen `UserFullInfo`; `Chat` to nenese.
            isBlocked = userId != null &&
                client.getUserFullInfo(userId = userId).toResult().getOrNull()?.blockList != null,
            canReport = chat.canBeReported || chat.reportsSpamDirectly(),
            reportsSpamDirectly = chat.reportsSpamDirectly(),
            ownerAfterLeaving = ownerAfterLeaving(chat),
        )
    }

    /**
     * Dědic chatu, jen když je uživatel jeho vlastníkem (lokální dotaz); jinak TDLib volání
     * odmítne a bez vlastnictví to stejně nic neznamená. Nezjištěný dědic sheet odchodu nezdrží.
     */
    private suspend fun ownerAfterLeaving(chat: Chat): OwnerAfterLeaving? {
        val status = client.ownMemberStatus(chat) as? OwnMemberStatus.Creator ?: return null
        if (!status.isMember) return null
        val immediately = chat.type is ChatTypeBasicGroup
        val heir = client.getChatOwnerAfterLeaving(chatId = chat.id).toResult().getOrElse { failure ->
            // Nemá kdo převzít — i to má vlastník vědět dřív, než odejde.
            if (failure.message == FUTURE_CREATOR_NONE) return OwnerAfterLeaving(name = null, immediately = immediately)
            logger.i { "Dědice chatu ${chat.id} se nepodařilo zjistit: ${failure.message}" }
            return null
        }
        val name = listOf(heir.firstName, heir.lastName).filter { it.isNotBlank() }.joinToString(" ").ifBlank { return null }
        return OwnerAfterLeaving(name = name, immediately = immediately)
    }

    /**
     * Chat říká, ŽE videochat je (`groupCallId`, nula = není), hovor, kolik v něm je lidí a jestli
     * teprve začne. Při změně hovoru se odběr přepne (`flatMapLatest`).
     *
     * **Pruh se ukáže hned, i když se hovor nenačte** (počet pak chybí): `getGroupCall` jde na
     * server a pruh, který naskočí až po něm, by poskočil. Skončený hovor (`isActive = false`
     * a nic naplánovaného) pruh schová, i kdyby update chatu ještě nedorazil.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun videoChat(chatId: Long): Flow<VideoChatInfo?> =
        holder.changes { it is UpdateChatVideoChat && it.chatId == chatId }
            .map { client.getChat(chatId = chatId).toResult().getOrNull()?.videoChat?.groupCallId ?: 0 }
            .distinctUntilChanged()
            .flatMapLatest { callId -> if (callId == 0) flowOf(null) else groupCall(chatId, callId) }
            .distinctUntilChanged()

    private fun groupCall(chatId: Long, callId: Int): Flow<VideoChatInfo?> = flow {
        val isChannel = (client.getChat(chatId = chatId).toResult().getOrNull()?.type as? ChatTypeSupergroup)?.isChannel == true
        emit(VideoChatInfo(groupCallId = callId, isLiveStream = isChannel, participantCount = null, scheduledStart = null, title = ""))
        client.getGroupCall(groupCallId = callId).toResult()
            .onSuccess { emit(it.toVideoChatInfo(isChannel)) }
            .onFailure { logger.w(it) { "Videochat $callId chatu $chatId se nepodařilo načíst." } }
        emitAll(
            holder.updates { groupCallUpdates }
                .filter { it.groupCall.id == callId }
                .map { it.groupCall.toVideoChatInfo(isChannel) },
        )
    }

    private fun GroupCall.toVideoChatInfo(isChannel: Boolean): VideoChatInfo? =
        if (!isActive && scheduledStartDate == 0) {
            null
        } else {
            VideoChatInfo(
                groupCallId = id,
                isLiveStream = isChannel || isRtmpStream,
                participantCount = participantCount,
                scheduledStart = scheduledStartDate.takeIf { it > 0 },
                title = title,
            )
        }

    /** Hledání chatů a zpráv, doporučené a nejčastější chaty — viz [TdlChatSearch]. */
    private val search = TdlChatSearch(holder, logger, myUserId = { myUserId }) { ids -> summariesFor(ids) }
    override suspend fun searchChats(query: String, onServer: Boolean): Result<List<ChatSummary>> = search.searchChats(query, onServer)
    override suspend fun searchPublicChats(query: String): Result<List<ChatSummary>> = search.searchPublicChats(query)
    override suspend fun searchMessages(query: String, offset: String, filter: MessageSearchFilter): Result<FoundMessagesPage> = search.searchMessages(query, offset, filter)
    override suspend fun recentPhotos(limit: Int): Result<List<RecentPhoto>> = search.recentPhotos(limit)
    override suspend fun searchPublicPosts(tag: String, offset: String): Result<FoundMessagesPage> = search.searchPublicPosts(tag, offset)
    override suspend fun recentlyFoundChats(): Result<List<ChatSummary>> = search.recentlyFoundChats()
    override suspend fun searchSponsoredChats(query: String): Result<List<SponsoredSearchChat>> = search.searchSponsoredChats(query)
    override suspend fun recommendedChannels(): Result<List<ChatSummary>> = search.recommendedChannels()
    override suspend fun topChats(): Result<List<ChatSummary>> = search.topChats()
    override suspend fun topForwardChats(): Result<List<ChatSummary>> = search.topForwardChats()

    /**
     * Položky pro chaty podle id, v pořadí id. Skoro vždy je repository zná (drží všechny,
     * které TDLib ohlásil); chybějící se dočtou a uloží. Složka se doplní podle pozice, aby
     * výsledek hledání věděl, že je chat v archivu.
     */
    /**
     * Chaty podle id pro hledání, výběry, historii hovorů a podobné SEZNAMY: zamčené se vynechají
     * ([includeLocked] jen tam, kde se ptá na konkrétní chat, viz [summaries]).
     */
    private suspend fun summariesFor(ids: LongArray, includeLocked: Boolean = false): List<ChatSummary> = ids.toList().mapNotNull { id ->
        if (!includeLocked && mutex.withLock { id in hidden }) return@mapNotNull null
        val cached = mutex.withLock { stores.compose(id)?.let { it to stores.positions[id] } }
        if (cached != null) {
            val (chat, folders) = cached
            return@mapNotNull chat.inFolderOf(folders)
        }
        when (val chat = client.getChat(id)) {
            is TdlResult.Success -> {
                upsert(chat.result)
                val summary = mutex.withLock { stores.compose(id) } ?: chat.result.toSummary()
                summary.inFolderOf(chat.result.positions.toFolderPositions())
            }
            is TdlResult.Failure -> {
                logger.w { "getChat($id) selhalo: ${chat.code} ${chat.message}" }
                null
            }
        }
    }

    private fun ChatSummary.inFolderOf(folders: Map<ChatFolder, FolderPosition>?): ChatSummary {
        // Podtitul „V archivu" říká, ve kterém z dvojice hlavní seznam / archiv chat je; složka
        // Telegramu je jen výběr vedle nich, a do odpovědi nepatří.
        val folder = folders?.keys?.firstOrNull { it !is ChatFolder.Custom } ?: return this
        val position = folders.getValue(folder)
        return copy(folder = folder, order = position.order, isPinned = position.isPinned, isArchived = folder == ChatFolder.Archive)
    }

    override suspend fun loadMore(folder: ChatFolder) {
        if (folder in exhausted) return
        // Zamčené chaty TDLib jako seznam nevede; skládá je [publish] ze známých chatů.
        val chatList = folder.toChatList() ?: return

        // `loadChats` vrací Ok, ne data — jen řekne TDLib, ať dotáhne další kus ze serveru.
        // Chyba 404 znamená „už není co načítat", což není selhání, ale konec seznamu.
        when (val result = client.loadChats(chatList = chatList, limit = PAGE_SIZE)) {
            is TdlResult.Failure -> {
                if (result.code == NOT_FOUND) {
                    exhausted += folder
                    logger.d { "Složka $folder je celá načtená." }
                } else {
                    logger.e { "loadChats($folder) selhalo: ${result.code} ${result.message}" }
                    // Když už nějaké chaty máme, chybu nedeklarujeme jako prázdný stav —
                    // uživatel by přišel o seznam kvůli selhání dotažení dalších.
                    if (mutex.withLock { stores.positions.count(folder) } == 0) {
                        listFor(folder).value = ChatListState.Failed(UiText(Res.string.chats_load_failed))
                        return
                    }
                }
            }

            is TdlResult.Success -> Unit
        }

        syncFromLocalDatabase(folder)
    }

    /**
     * Přečte aktuální obsah hlavní složky z **lokální databáze** TDLib a doplní ho do mapy.
     *
     * Proč to nestačí nechat na updatech: updaty chodí jen na ZMĚNY. Když se repository vytvoří
     * (nebo se odběr zaregistruje) až po `AuthorizationStateReady`, první dávka `UpdateNewChat`
     * už proletěla do prázdna a seznam by zůstal navždy prázdný. Tohle je ta pojistka — updaty
     * pak drží seznam živý, tenhle průchod ho jen spolehlivě nastartuje.
     */
    private suspend fun syncFromLocalDatabase(folder: ChatFolder) {
        val chatList = folder.toChatList() ?: return
        // Počítá se jen složka, ne všechny známé chaty — těch je (i mimo složky) víc.
        val limit = mutex.withLock { stores.positions.count(folder) } + PAGE_SIZE

        val chatIds = when (val result = client.getChats(chatList = chatList, limit = limit)) {
            is TdlResult.Failure -> {
                logger.e { "getChats($folder) selhalo: ${result.code} ${result.message}" }
                return
            }

            is TdlResult.Success -> result.result.chatIds
        }

        // Načte se všechno, teprve pak se zapíše a publikuje JEDNOU. Publikovat po každém chatu
        // by znamenalo tolik emisí, kolik je chatů (naměřeno 77 při 30 chatech) a stejný počet
        // zbytečných přeřazení celého seznamu.
        // `toList()` je nutný: `chatIds` je LongArray a `mapNotNull` je definované jen pro
        // `Array<T>` a `Iterable`, ne pro primitivní pole.
        val chats = chatIds.toList().mapNotNull { chatId ->
            when (val chat = client.getChat(chatId)) {
                is TdlResult.Success -> chat.result
                is TdlResult.Failure -> {
                    logger.w { "getChat($chatId) selhalo: ${chat.code} ${chat.message}" }
                    null
                }
            }
        }
        // Snímek jen DOPLNÍ, o čem updaty ještě nic neřekly (viz [ChatStores]); plný snímek se
        // proto počítá jen u chatů, které ještě žádný nezapsal — dotažení stránky tak nedělá
        // desítky dotazů nad známými.
        val unknown = mutex.withLock { chats.filter { it.id !in stores.identity } }
        val snapshots = unknown.map { it.snapshot() }

        mutex.withLock {
            snapshots.forEach(stores::fill)
            chats.forEach { stores.positions.fill(it.id, it.positions.toFolderPositions()) }
            synced += folder
        }

        // I prázdný výsledek je výsledek — bez tohohle by seznam bez chatů zůstal viset na spinneru.
        publish()
    }

    /** Snímek chatu (`UpdateNewChat`, dočtení neznámého); viz [ChatStores.fill]. */
    private suspend fun upsert(chat: Chat) {
        val snapshot = if (mutex.withLock { chat.id in stores.identity }) null else chat.snapshot()
        mutex.withLock {
            snapshot?.let(stores::fill)
            stores.positions.fill(chat.id, chat.positions.toFolderPositions())
        }
        publish()
    }

    /** Stav tajného chatu (pod jménem, dokud chat nemá zprávu); jiný chat `null`. Lokální dotaz. */
    private suspend fun secretChatPreview(type: ChatType): UiText? {
        val secret = type as? ChatTypeSecret ?: return null
        return client.getSecretChat(secretChatId = secret.secretChatId).toResult().getOrNull()?.state?.preview()
    }

    /**
     * Snímek chatu do [stores]: položka i s tím, co `Chat` nenese a dočítá se lokálně (ověření,
     * fórum, náhled poslední zprávy se jménem odesílatele, dostupnost protějšku, stav tajného chatu).
     */
    private suspend fun Chat.snapshot(): ChatSnapshot {
        // Protějšek tajného chatu si zapamatovat dřív, než se bude dohledávat dostupnost.
        (type as? ChatTypeSecret)?.let { secret -> mutex.withLock { secretPeers[id] = secret.userId } }
        val supergroup = (type as? ChatTypeSupergroup)
            ?.let { client.getSupergroup(supergroupId = it.supergroupId).toResult().getOrNull() }
        val bot = client.chatBot(this)
        val summary = toSummary().copy(
            verification = client.verificationOf(this),
            isForum = supergroup?.isForum == true || bot?.hasTopics == true,
            isDirectMessages = supergroup?.isDirectMessagesGroup == true,
        ).withLastMessage(lastMessage.toLastMessage(client, type.chatKind()) { myUserId })
        return ChatSnapshot(summary.withPresence(), secretState = secretChatPreview(type))
    }

    /** Soukromý chat s uživatelem (id uživatele) a všechny jeho známé tajné chaty. Pod [mutex]. */
    private fun chatsOfUser(userId: Long): List<Long> = listOf(userId) + secretPeers.filterValues { it == userId }.keys

    private suspend fun clear() {
        mutex.withLock {
            stores.clear()
            model.clear()
            secretPeers.clear()
            exhausted.clear()
            synced.clear()
            activityTimers.values.forEach { it.cancel() }
            activityTimers.clear()
            rawMainUnread = ArchiveUnread()
            rawArchiveUnread = ArchiveUnread()
            rawFolderUnread = emptyMap()
            rawUnreadMessages = null
        }
        me.value = null
        premium.value = false
        trial.value = null
        all.value = emptyMap()
        activitySenders.value = emptyMap()
        _archiveUnread.value = ArchiveUnread()
        _mainUnread.value = ArchiveUnread()
        _unreadMessages.value = null
        _folderUnread.value = emptyMap()
        _chatFolders.value = ChatFolders()
        lists.value.values.forEach { it.value = ChatListState.Loading }
    }

    /**
     * Vydá seznam každé složky. Složka je hotová, jakmile se jednou přečetla z databáze, nebo
     * když v ní už něco je — prázdný archiv, na který se ještě nikdo nezeptal, se načítá, není
     * „prázdný".
     *
     * Celé pod [mutex], i nastavení toků: vydání dvou souběžných volání se tak nepřehodí (starší
     * seznam po novějším). Souběžná volání se tím i slučují — první zpracuje všechny změny, které
     * do té doby přišly, a ta za ním už jen vydají totéž (nezměněné seznamy jsou tytéž instance,
     * `StateFlow` je pustí bez porovnávání). Skládá se jen to, co se změnilo ([ChatListModel]).
     */
    private suspend fun publish() = mutex.withLock {
        model.refresh(hidden)
        model.takeChats()?.let { all.value = it }
        if (!hiddenLoaded) return@withLock
        lists.value.forEach { (folder, list) ->
            val chats = model.list(folder)
            if (folder == ChatFolder.Locked || folder in synced || chats.isNotEmpty()) {
                list.value = ChatListState.Ready(chats = chats, canLoadMore = folder != ChatFolder.Locked && folder !in exhausted)
            }
        }
        publishUnreadLocked()
    }

    private suspend fun publishUnread() = mutex.withLock { publishUnreadLocked() }

    /**
     * Veřejné počty nepřečtených = počty od TDLib bez zamčených chatů. TDLib je posílá za celé
     * složky, takže se odečte, čím k nim zamčený chat přispívá: nepřečtený chat (i označený
     * jako nepřečtený), nepřečtený neztlumený a jeho neztlumené zprávy v hlavním seznamu.
     * Pod [mutex], po [ChatListModel.refresh].
     */
    private fun publishUnreadLocked() {
        if (!hiddenLoaded) return
        val unread = hidden.mapNotNull { id -> model.row(id)?.takeIf { it.hasUnread }?.let { it to stores.positions[id].orEmpty() } }
        fun minus(raw: ArchiveUnread, folder: ChatFolder): ArchiveUnread {
            val inFolder = unread.filter { (_, folders) -> folder in folders }
            return ArchiveUnread(
                chats = (raw.chats - inFolder.size).coerceAtLeast(0),
                unmutedChats = (raw.unmutedChats - inFolder.count { (chat, _) -> !chat.isMuted }).coerceAtLeast(0),
            )
        }
        val hiddenMessages = unread.filter { (chat, folders) -> ChatFolder.Main in folders && !chat.isMuted }.sumOf { it.first.unreadCount }
        _mainUnread.value = minus(rawMainUnread, ChatFolder.Main)
        _archiveUnread.value = minus(rawArchiveUnread, ChatFolder.Archive)
        _folderUnread.value = rawFolderUnread.mapValues { (id, raw) -> minus(raw, ChatFolder.Custom(id)) }
        _unreadMessages.value = rawUnreadMessages?.let { (it - hiddenMessages).coerceAtLeast(0) }
    }

    private companion object {
        const val PAGE_SIZE = 30

        /** TDLib hlásí „už není co načítat" jako 404. */
        const val NOT_FOUND = 404

        /**
         * Ztlumení „navždy". TDLib bere sekundy, ne příznak, takže se dává maximum Intu —
         * Telegram to takhle sám interpretuje jako trvalé ztlumení.
         */
        const val MUTE_FOREVER = Int.MAX_VALUE

        /**
         * Po jak dlouhém tichu se „píše…" zhasne samo. TDLib činnost při psaní opakuje
         * zhruba po pěti sekundách, takže tohle nechytne souvislé psaní, jen ztracený konec.
         */
        const val ACTIVITY_TIMEOUT_MS = 8_000L
    }
}

/**
 * Převod na doménový model. Pozice ve složce se nevyplňuje — tu drží repository zvlášť
 * a dosadí ji až do seznamu konkrétní složky.
 */
private suspend fun Chat.toSummary(): ChatSummary {
    return ChatSummary(
        id = id,
        title = title,
        unreadCount = unreadCount,
        lastMessagePreview = lastMessage?.previewText(),
        lastMessagePreviewEntities = lastMessage?.previewEntities().orEmpty(),
        unreadMentionCount = unreadMentionCount,
        unreadReactionCount = unreadReactionCount,
        unreadPollVoteCount = unreadPollVoteCount,
        isPinned = false,
        order = 0L,
        avatarFileId = photo?.small?.id,
        isMuted = notificationSettings.isMuted(),
        isMarkedAsUnread = isMarkedAsUnread,
        kind = type.chatKind(),
        isSecret = type is ChatTypeSecret,
        avatarColorId = (type as? ChatTypeSecret)?.userId ?: id,
        lastMessageTimestamp = lastMessage?.date,
        lastMessageId = lastMessage?.id,
        lastMessageOutgoing = lastMessage?.isOutgoing == true,
        // Jméno odesílatele a obrázek doplní `snapshot` — potřebují dotaz na klienta.
        lastMessageSendState = lastMessage?.takeIf { it.isOutgoing }?.let { it.sendingState.toSendState() },
        lastReadOutboxMessageId = lastReadOutboxMessageId,
        // Dostupnost `Chat` nenese — dorazí updatem. Do té doby je `null`, což UI kreslí
        // prostě bez tečky.
        presence = null,
        activity = null,
        draft = draftMessage?.toChatDraft(),
        emojiStatus = emojiStatus.statusEmojiId(),
        viewAsTopics = viewAsTopics,
    )
}

/**
 * Koncept jako text, nebo `null`.
 *
 * Ukazuje se jen textový koncept. Rozpracovaná hlasovka nebo video kolečko jsou taky koncepty,
 * ale psát o nich „Koncept:" bez obsahu by nic neřeklo; zbude u nich náhled poslední zprávy.
 */
internal fun DraftMessage.toChatDraft(): ChatDraft? {
    val formatted = (content as? DraftMessageContentText)?.text ?: return null
    if (formatted.text.isBlank()) return null
    return ChatDraft(
        text = formatted.text,
        timestamp = date,
        entities = formatted.toBody().entities.filter {
            it.type is MessageEntityType.CustomEmoji || it.type == MessageEntityType.Spoiler
        },
    )
}

/**
 * Koho v chatu jde zablokovat, nebo `null`, když nikoho.
 *
 * Jen soukromý a tajný chat s NĚKÝM JINÝM: ve skupině a kanálu se blokuje jinak (vyhození člena)
 * a v Uložených zprávách by šlo o blokování sebe — to TDLib odmítne.
 */
internal fun Chat.blockableUserId(): Long? = when (val type = type) {
    is ChatTypePrivate -> type.userId
    is ChatTypeSecret -> type.userId
    else -> null
}

/**
 * Jde chat nahlásit jako spam JEDNÍM voláním?
 *
 * Rozhoduje action bar, ne `canBeReported`: ten říká jen „tohle jde nahlásit", zatímco
 * jednokrokové nahlášení s prázdnou volbou i seznamem zpráv slibuje dokumentace právě
 * u spamového action baru. Pravidlo projektu je nenabízet akci, která skončí chybou od serveru.
 */
private fun Chat.reportsSpamDirectly(): Boolean =
    actionBar is ChatActionBarReportSpam || actionBar is ChatActionBarReportAddBlock

/** `getChatOwnerAfterLeaving`: vlastnictví nemá kdo převzít. */
private const val FUTURE_CREATOR_NONE = "FUTURE_CREATOR_NONE"

/** Kolik posledních rozhodnutí strážních botů se pamatuje pro pozdě příchozí čekání. */
private const val GUARD_DECISIONS_KEPT = 8

/**
 * Výsledek `joinChat` i `joinChatByInviteLink`. Obě volání vracejí totéž a strážní bot může
 * hlídat chat bez ohledu na to, jak se do něj vstupuje.
 */
internal fun ChatJoinResult.toJoinResult(): JoinResult = when (this) {
    is ChatJoinResultSuccess -> JoinResult.Joined(chatId)
    // Pozvánka nebo veřejná skupina se schválením: žádost odešla a čeká na správce.
    is ChatJoinResultRequestSent -> JoinResult.Requested
    is ChatJoinResultDeclined -> JoinResult.Declined
    is ChatJoinResultGuardBotApprovalRequired -> JoinResult.GuardBot(botUserId = botUserId, queryId = queryId)
}

/** Kladné id je uživatel, záporné chat — konvence [BlockedSender.id] a [SenderInfo.id]. */
internal fun Long.toMessageSender(): MessageSender =
    if (this > 0) MessageSenderUser(userId = this) else MessageSenderChat(chatId = this)

/** Seznam TDLib pro složku; zamčené chaty TDLib nezná (`null`). */
internal fun ChatFolder.toChatList(): ChatList? = when (this) {
    ChatFolder.Main -> ChatListMain()
    ChatFolder.Archive -> ChatListArchive()
    is ChatFolder.Custom -> ChatListFolder(chatFolderId = id)
    ChatFolder.Locked -> null
}

private fun ChatFolderInfo.toTab(): ChatFolderTab {
    val body = name.text.toBody()
    return ChatFolderTab(
        id = id,
        title = body.text,
        titleEntities = body.entities,
        iconName = icon.name,
        isShareable = isShareable,
        hasMyInviteLinks = hasMyInviteLinks,
    )
}

/**
 * Ztlumení se pozná z `muteFor`, ne z nějakého příznaku.
 *
 * `useDefaultMuteFor` znamená, že chat jede podle globálního nastavení a sám ztlumený není —
 * číst v tom případě `muteFor` nemá smysl, TDLib tam dává zbytek po předchozím nastavení.
 */
private fun ChatNotificationSettings.isMuted(): Boolean = !useDefaultMuteFor && muteFor > 0

/** Stav uživatele na doménovou dostupnost. Neznámé a prázdné stavy se tváří jako „dávno". */
internal fun UserStatus.toPresence(): Presence = when (this) {
    is UserStatusOnline -> Presence.Online
    is UserStatusOffline -> Presence.Offline(wasOnline)
    is UserStatusRecently -> Presence.Recently
    is UserStatusLastWeek -> Presence.LastWeek
    else -> Presence.LastMonth
}

/**
 * Činnost v chatu.
 *
 * `ChatActionCancel` znamená konec, ne druh činnosti — proto `null`. Nahrávání a odesílání se
 * rozlišuje, protože „nahrává hlasovku" je pro čekajícího jiná informace než „píše".
 */
internal fun ChatAction.toActivity(): ChatActivity? = when (this) {
    is ChatActionCancel -> null
    is ChatActionTyping -> ChatActivity.Typing
    is ChatActionRecordingVoiceNote -> ChatActivity.RecordingVoice
    is ChatActionRecordingVideo, is ChatActionRecordingVideoNote -> ChatActivity.RecordingVideo
    is ChatActionUploadingPhoto -> ChatActivity.SendingPhoto
    is ChatActionUploadingVideo, is ChatActionUploadingVideoNote -> ChatActivity.SendingVideo
    is ChatActionUploadingDocument, is ChatActionUploadingVoiceNote -> ChatActivity.SendingFile
    is ChatActionChoosingSticker -> ChatActivity.ChoosingSticker
    is ChatActionWatchingAnimations -> ChatActivity.WatchingAnimation(emoji)
    else -> ChatActivity.Other
}

/** Druh chatu: tajný chat a bot jsou soukromé, základní skupina i supergroup skupina. */
internal fun ChatType.chatKind(): ChatKind = when (this) {
    is ChatTypeSupergroup -> if (isChannel) ChatKind.Channel else ChatKind.Group
    is ChatTypeBasicGroup -> ChatKind.Group
    is ChatTypePrivate, is ChatTypeSecret -> ChatKind.Private
}

/** Kdo v chatu naposledy něco dělal, a v jakém tématu (skupina s tématy). */
private data class ActivitySource(val senderId: Long, val topicId: Int?)

/** Stav tajného chatu slovy — pod jménem chatu, dokud v něm není žádná zpráva. */
private fun SecretChatState.preview(): UiText = UiText(
    when (this) {
        is SecretChatStatePending -> Res.string.secret_chat_state_pending
        is SecretChatStateReady -> Res.string.secret_chat_state_ready
        is SecretChatStateClosed -> Res.string.secret_chat_state_closed
    },
)
