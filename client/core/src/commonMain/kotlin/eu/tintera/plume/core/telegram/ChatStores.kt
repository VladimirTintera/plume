package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.ChatNotificationSettings
import eu.tintera.plume.core.ui.UiText

/**
 * Jedna vlastnost chatů podle chatId (titulek, poslední zpráva, ztlumení…) s JEDNÍM
 * zapisovatelem: odběrem jednoho druhu updatu ([set], [update]). Snímek chatu (`UpdateNewChat`,
 * `getChat`) jen doplní záznam, který ještě chybí ([fill]).
 *
 * Proč takhle, viz [ChatStores]. Každý zápis, který hodnotu změní, si poznamená chat do [dirty]
 * — podle toho se přeskládají jen změněné řádky ([ChatListModel]). Volat pod zámkem toho, kdo
 * úložiště drží.
 */
internal class ChatStore<T>(private val dirty: MutableSet<Long>) {
    private val values = HashMap<Long, T>()

    /** Hodnota, nebo `null`, když o chatu tahle vlastnost ještě nic neví (i hodnota `null`). */
    operator fun get(chatId: Long): T? = values[chatId]

    operator fun contains(chatId: Long): Boolean = values.containsKey(chatId)

    /** Hodnota z updatu: přepíše, co tu bylo, i snímek. */
    fun set(chatId: Long, value: T) {
        if (values.containsKey(chatId) && values[chatId] == value) return
        values[chatId] = value
        dirty += chatId
    }

    /** Hodnota ze snímku: zapíše se, jen když o chatu ještě nic není. */
    fun fill(chatId: Long, value: T) {
        if (values.containsKey(chatId)) return
        values[chatId] = value
        dirty += chatId
    }

    /** Update, jehož výsledek závisí na dosavadní hodnotě; bez ní se nic nestane. */
    fun update(chatId: Long, transform: (T) -> T) {
        if (!values.containsKey(chatId)) return
        @Suppress("UNCHECKED_CAST")
        set(chatId, transform(values[chatId] as T))
    }

    fun clear() = values.clear()
}

/** Co se o chatu za jeho života nemění — bere se jen ze snímku. */
internal data class ChatIdentity(val kind: ChatKind, val isSecret: Boolean, val avatarColorId: Long)

/** Ztlumení chatu: vlastní ([isMuted]), nebo podle rozsahu ([isDefault]) — obojí z jednoho updatu. */
internal data class ChatMute(val isMuted: Boolean, val isDefault: Boolean)

internal fun ChatNotificationSettings.toChatMute() = ChatMute(isMuted = isMuted(), isDefault = useDefaultMuteFor)

/**
 * Ztlumení se pozná z `muteFor`, ne z nějakého příznaku.
 *
 * `useDefaultMuteFor` znamená, že chat jede podle globálního nastavení a sám ztlumený není —
 * číst v tom případě `muteFor` nemá smysl, TDLib tam dává zbytek po předchozím nastavení.
 */
internal fun ChatNotificationSettings.isMuted(): Boolean = !useDefaultMuteFor && muteFor > 0

/**
 * Snímek chatu (`Chat` od TDLib i s tím, co se dočítá lokálně) rozložený do úložišť. [summary]
 * má v náhledu poslední zprávy jen zprávu; stav tajného chatu je [secretState] zvlášť, protože
 * ho píše jiný update.
 */
internal class ChatSnapshot(val summary: ChatSummary, val secretState: UiText?)

/**
 * Stav seznamu chatů rozložený na vlastnosti, každá v [ChatStore] s jediným zapisovatelem;
 * položku seznamu z nich skládá [compose] (a seznamy složek [ChatListModel]).
 *
 * **Proč ne jedna mapa `chatId → ChatSummary`.** Do ní psalo přes dvacet odběrů updatů a tři
 * cesty se snímkem chatu, každý celou položku. Pořadí mezi nimi neplatí (každý odběr je vlastní
 * korutina a před zápisem se dočítá), takže starší snímek vracel smazaný chat do seznamu
 * a přečtený označil za nepřečtený, a update chatu, který ještě nebyl zapsaný, se zahodil (chat
 * po startu bez poslední zprávy). Pořadí se pak lepilo několika pravidly naráz: jeden společný
 * odběr, „snímek jen doplní neznámý chat", odložené úpravy neznámých chatů. Viz „Akce nad
 * chatem" v `docs/poznatky/seznam-chatu.md`.
 *
 * **Jedna vlastnost = jeden zapisovatel.** Pořadí updatů má smysl jen v rámci jednoho odběru:
 * TDLib je posílá v pořadí a odběr je zpracuje za sebou, takže poslední zpracovaný update je
 * aktuální stav. Dvě vlastnosti, které píšou různé updaty, se tak nepotkají nikdy; vlastnost,
 * kterou nesou dva updaty (počet zmínek, poslední zpráva a potvrzení jejího odeslání, pozice),
 * má jeden odběr, který čte oba (`allUpdates` v [TdlChatRepository]). Kdo zapisuje kterou
 * vlastnost, říká KDoc u ní.
 *
 * **Snímek jen doplní, co o chatu updaty ještě neřekly — po vlastnostech.** Update se ukládá
 * i pro chat, který ještě nikdo nezapsal ([identity] chybí, řádek se zatím neskládá), takže se
 * nic nezahazuje ani neodkládá: když snímek doběhne, doplní jen vlastnosti, ke kterým žádný
 * update nepřišel. Ty jsou ve snímku aktuální — změna by přišla updatem. Starší snímek tak
 * nevrátí nic, co update změnil, a pozdní snímek nezahodí update, který ho předběhl.
 *
 * Záznamy chatů, které nikdy nebudou v seznamu (dostupnost uživatele bez chatu), tu zůstávají
 * do odhlášení: drobné hodnoty a jen pro uživatele, o kterých TDLib ví.
 *
 * Volat pod zámkem repository; skládání je čistá funkce bez dotazů ([LastMessage] je hotový
 * náhled).
 */
internal class ChatStores {
    private val dirty = HashSet<Long>()
    private val stores = mutableListOf<ChatStore<*>>()

    private fun <T> store(): ChatStore<T> = ChatStore<T>(dirty).also { stores += it }

    /** Jen snímek. Bez něj se řádek neskládá — nebylo by co ukázat místo jména. */
    val identity = store<ChatIdentity>()

    /** `UpdateChatTitle`. */
    val title = store<String>()

    /** `UpdateChatPhoto`: `fileId` malé varianty, nebo `null` bez fotky. */
    val avatar = store<Int?>()

    /** `UpdateChatEmojiStatus`. */
    val emojiStatus = store<Long?>()

    /** `UpdateChatViewAsTopics`. */
    val viewAsTopics = store<Boolean>()

    /** `UpdateChatNotificationSettings`. */
    val muted = store<ChatMute>()

    /** `UpdateChatIsMarkedAsUnread`. */
    val markedUnread = store<Boolean>()

    /** `UpdateChatReadInbox`. */
    val unread = store<Int>()

    /** `UpdateChatReadOutbox`. */
    val readOutbox = store<Long>()

    /** Počty zmínek, reakcí a hlasů: každý nesou dva updaty, píše je jeden odběr ([unreadCounter]). */
    val mentions = store<Int>()
    val reactions = store<Int>()
    val pollVotes = store<Int>()

    /** `UpdateChatLastMessage` a potvrzení odeslání (`UpdateMessageSend…`), jedním odběrem. */
    val lastMessage = store<LastMessage>()

    /** `UpdateSecretChat`: stav tajného chatu, ukazuje se pod jménem, dokud chat nemá zprávu. */
    val secretState = store<UiText?>()

    /** `UpdateChatDraftMessage`. */
    val draft = store<ChatDraft?>()

    /** `UpdateUserStatus` (soukromý chat a tajné chaty s tímž člověkem). */
    val presence = store<Presence?>()

    /**
     * `UpdateChatAction`. Zhasnutí po tichu ([TdlChatRepository.scheduleActivityExpiry]) smaže
     * jen tu činnost, kterou odběr zapsal, a novější nechá být — druhý zapisovatel to tedy není.
     * Snímek činnost nenese.
     */
    val activity = store<ChatActivity?>()

    /**
     * `UpdateUser` (soukromé a tajné chaty) a `UpdateSupergroup` (skupiny a kanály). Dva odběry,
     * ale každý píše jiné chaty — id soukromého chatu je id uživatele, supergroupa má vlastní.
     */
    val verification = store<Verification?>()

    /** `UpdateUser` (bot s tématy, jeho chat) a `UpdateSupergroup` — jiné chaty, viz [verification]. */
    val forum = store<Boolean>()

    /** `UpdateSupergroup`. */
    val directMessages = store<Boolean>()

    /** Pozice ve složkách, se stejným pravidlem pro snímek po složkách. */
    val positions = ChatPositionStore(dirty)

    /** Chaty, o kterých se od minula něco změnilo; tím se zapomenou. */
    fun takeDirty(): Set<Long> {
        if (dirty.isEmpty()) return emptySet()
        return dirty.toSet().also { dirty.clear() }
    }

    fun clear() {
        stores.forEach { it.clear() }
        positions.clear()
        dirty.clear()
    }

    /** Snímek doplní každou vlastnost, ke které ještě nepřišel update. */
    fun fill(snapshot: ChatSnapshot) {
        val chat = snapshot.summary
        val id = chat.id
        identity.fill(id, ChatIdentity(kind = chat.kind, isSecret = chat.isSecret, avatarColorId = chat.avatarColorId))
        title.fill(id, chat.title)
        avatar.fill(id, chat.avatarFileId)
        emojiStatus.fill(id, chat.emojiStatus)
        viewAsTopics.fill(id, chat.viewAsTopics)
        muted.fill(id, ChatMute(isMuted = chat.isMuted, isDefault = chat.muteIsDefault))
        markedUnread.fill(id, chat.isMarkedAsUnread)
        unread.fill(id, chat.unreadCount)
        readOutbox.fill(id, chat.lastReadOutboxMessageId)
        mentions.fill(id, chat.unreadMentionCount)
        reactions.fill(id, chat.unreadReactionCount)
        pollVotes.fill(id, chat.unreadPollVoteCount)
        lastMessage.fill(id, chat.lastMessage())
        if (chat.isSecret) secretState.fill(id, snapshot.secretState)
        draft.fill(id, chat.draft)
        // Dostupnost, kterou snímek nezjistil (`null` i u člověka), doplní až další snímek nebo update.
        chat.presence?.let { presence.fill(id, it) }
        verification.fill(id, chat.verification)
        forum.fill(id, chat.isForum)
        directMessages.fill(id, chat.isDirectMessages)
    }

    /**
     * Položka seznamu z úložišť, bez pozice ve složce (tu dosadí [inFolder]); `null`, dokud chat
     * nezapsal snímek. Čistá funkce: volá se při každé změně chatu.
     */
    fun compose(chatId: Long): ChatSummary? {
        val identity = identity[chatId] ?: return null
        val last = lastMessage[chatId] ?: LastMessage.None
        return ChatSummary(
            id = chatId,
            title = title[chatId].orEmpty(),
            unreadCount = unread[chatId] ?: 0,
            lastMessagePreview = last.preview ?: secretState[chatId],
            lastMessagePreviewEntities = last.entities,
            unreadMentionCount = mentions[chatId] ?: 0,
            unreadReactionCount = reactions[chatId] ?: 0,
            unreadPollVoteCount = pollVotes[chatId] ?: 0,
            isPinned = false,
            order = 0L,
            avatarFileId = avatar[chatId],
            isMuted = muted[chatId]?.isMuted == true,
            muteIsDefault = muted[chatId]?.isDefault == true,
            isMarkedAsUnread = markedUnread[chatId] == true,
            kind = identity.kind,
            lastMessageTimestamp = last.timestamp,
            lastMessageId = last.id,
            lastMessageOutgoing = last.outgoing,
            lastMessageSender = last.sender,
            lastMessageShowsSender = last.showsSender,
            lastMessageSendState = last.sendState,
            lastReadOutboxMessageId = readOutbox[chatId] ?: 0,
            lastMessageThumbnail = last.thumbnail,
            presence = presence[chatId],
            activity = activity[chatId],
            draft = draft[chatId],
            isSecret = identity.isSecret,
            avatarColorId = identity.avatarColorId,
            verification = verification[chatId],
            emojiStatus = emojiStatus[chatId],
            isForum = forum[chatId] == true,
            isDirectMessages = directMessages[chatId] == true,
            viewAsTopics = viewAsTopics[chatId] ?: true,
        )
    }
}

/** Poslední zpráva z položky snímku; protějšek [compose]. */
internal fun ChatSummary.lastMessage(): LastMessage = LastMessage(
    preview = lastMessagePreview,
    entities = lastMessagePreviewEntities,
    timestamp = lastMessageTimestamp,
    id = lastMessageId,
    outgoing = lastMessageOutgoing,
    sender = lastMessageSender,
    showsSender = lastMessageShowsSender,
    sendState = lastMessageSendState,
    thumbnail = lastMessageThumbnail,
)

/** Položka s poslední zprávou [last]. */
internal fun ChatSummary.withLastMessage(last: LastMessage): ChatSummary = copy(
    lastMessagePreview = last.preview,
    lastMessagePreviewEntities = last.entities,
    lastMessageTimestamp = last.timestamp,
    lastMessageId = last.id,
    lastMessageOutgoing = last.outgoing,
    lastMessageSender = last.sender,
    lastMessageShowsSender = last.showsSender,
    lastMessageSendState = last.sendState,
    lastMessageThumbnail = last.thumbnail,
)

/**
 * Pozice chatů ve složkách. Píše je jeden odběr všech updatů, které pozice nesou ([apply],
 * [positionChange]); snímek doplní jen složky, o kterých u chatu ještě nic nevíme ([fill],
 * [fillingFrom]) — i odebrání ze složky je „vědění".
 */
internal class ChatPositionStore(private val dirty: MutableSet<Long>) {
    private val positions = HashMap<Long, Map<ChatFolder, FolderPosition>>()

    /** Složky, o kterých už u chatu víme (přidání i odebrání), ať je snímek nepřepíše. */
    private val seen = HashMap<Long, Set<ChatFolder>>()

    /** Pozice chatu; chat mimo všechny složky nemá záznam. */
    operator fun get(chatId: Long): Map<ChatFolder, FolderPosition>? = positions[chatId]

    /** Pozice z updatu; složky, kterých se týká, už snímek nepřepíše. */
    fun apply(change: PositionChange) {
        val folders = change.positions.mapNotNull { it.list.folder() }
        if (folders.isEmpty()) return
        seen[change.chatId] = seen[change.chatId].orEmpty() + folders
        store(change.chatId, positions[change.chatId].orEmpty().applying(change.positions))
    }

    /** Pozice ze snímku chatu doplní jen neznámé složky. */
    fun fill(chatId: Long, snapshot: Map<ChatFolder, FolderPosition>) {
        val known = seen[chatId].orEmpty()
        store(chatId, positions[chatId].orEmpty().fillingFrom(snapshot, known))
        seen[chatId] = known + snapshot.keys
    }

    /** Počet chatů ve složce. */
    fun count(folder: ChatFolder): Int = positions.values.count { folder in it }

    fun clear() {
        positions.clear()
        seen.clear()
    }

    private fun store(chatId: Long, updated: Map<ChatFolder, FolderPosition>) {
        if (updated == positions[chatId].orEmpty()) return
        if (updated.isEmpty()) positions.remove(chatId) else positions[chatId] = updated
        dirty += chatId
    }
}
