package eu.tintera.plume.core.telegram

import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.ui.UiText

/**
 * Videochat chatu pro pruh nad konverzací. Připojit se Plume neumí (přenos zvuku a obrazu chce
 * tgcalls, viz `docs/roadmap.md`, „Hovory"); pruh jen řekne, že se něco děje.
 */
data class VideoChatInfo(
    /** Hovor, ke kterému se připojuje obrazovka videochatu. */
    val groupCallId: Int,
    /** Živé vysílání (kanál, RTMP) — jiná věta než videochat skupiny. */
    val isLiveStream: Boolean,
    /** Kolik lidí je připojených; `null`, dokud se hovor nenačte. */
    val participantCount: Int?,
    /** Unixový čas naplánovaného začátku, nebo `null`, když už běží. */
    val scheduledStart: Int?,
    /** Název, který mu dal správce; prázdný = bez názvu. */
    val title: String,
)

/**
 * Druh chatu tak, jak ho rozlišuje uživatel: s člověkem (i tajný chat a bot), skupina (základní
 * i supergroup), kanál. TDLib má typů víc, ale pro filtr a tvar avataru na víc nezáleží.
 */
enum class ChatKind { Private, Group, Channel }

/**
 * Položka seznamu chatů.
 *
 * [order] je pořadové číslo z TDLib (`ChatPosition.order`) — ne index. Je to int64, do kterého
 * Telegram kóduje i připnutí, takže se podle něj řadí sestupně a nic dalšího se nedopočítává.
 * [order] i [isPinned] platí pro [folder], ve které chat právě je.
 */
data class ChatSummary(
    val id: Long,
    val title: String,
    val unreadCount: Int,
    /** Náhled poslední zprávy: její text, nebo náš popis (Fotka); přeloží se až v řádku. */
    val lastMessagePreview: UiText?,
    /** Vlastní emoji (a spoilery) v [lastMessagePreview]; offsety platí pro jeho text. */
    val lastMessagePreviewEntities: List<MessageEntity> = emptyList(),
    /** Nepřečtené zmínky (i odpovědi na vlastní zprávy) — odznak „@" vedle počtu. */
    val unreadMentionCount: Int = 0,
    /** Nepřečtené reakce na vlastní zprávy — odznak „❤" vedle počtu. */
    val unreadReactionCount: Int = 0,
    /** Nepřečtené hlasy ve vlastních anketách — odznak s anketou vedle počtu. */
    val unreadPollVoteCount: Int = 0,
    val isPinned: Boolean,
    val order: Long,
    /** Složka, ze které položka pochází — v ní se připíná. */
    val folder: ChatFolder = ChatFolder.Main,
    /**
     * Chat je v archivu — podle toho se nabízí archivace, nebo vrácení. Nečte se z [folder]:
     * ve složce Telegramu může být archivovaný chat vedle nearchivovanými.
     */
    val isArchived: Boolean = folder == ChatFolder.Archive,
    /** `fileId` malé varianty avataru, nebo `null` když chat obrázek nemá. */
    val avatarFileId: Int?,
    /**
     * Chat je ztlumený SÁM ZA SEBE. Ztlumení celým rozsahem (Nastavení → Notifikace → Kanály)
     * sem nepatří, to říká [muteIsDefault]. TDLib notifikace řeší za nás, tohle je pro zobrazení.
     */
    val isMuted: Boolean,
    /**
     * Ztlumení chat nemá vlastní, jede podle výchozího nastavení svého rozsahu (`useDefaultMuteFor`).
     * Jestli je pak ztlumený, rozhoduje rozsah — viz `isEffectivelyMuted`.
     */
    val muteIsDefault: Boolean = false,
    /** Ruční příznak „nepřečteno" — nezávislý na [unreadCount]. */
    val isMarkedAsUnread: Boolean,
    /** Soukromý chat, skupina, nebo kanál — podle toho filtr v seznamu a tvar avataru. */
    val kind: ChatKind,
    /** Unixový čas poslední zprávy, nebo `null` u prázdného chatu. */
    val lastMessageTimestamp: Int?,
    /** Id poslední zprávy, nebo `null` u prázdného chatu — klíč pro výsledky nad ní (`ChatTriage`). */
    val lastMessageId: Long? = null,
    /** Poslední zprávu poslal uživatel sám — pak na odpověď nečeká nikdo jiný než on. */
    val lastMessageOutgoing: Boolean = false,
    /**
     * Kdo poslední zprávu ve SKUPINĚ napsal, jen křestní jméno („Jana: …" v náhledu). `null`
     * u vlastní zprávy (tu řádek pozná z [lastMessageOutgoing]), v soukromém chatu a kanálu
     * a u anonymního správce. Stejné pravidlo jako u témat (`TopicMessagePreview`).
     */
    val lastMessageSender: String? = null,
    /** `false` u oznámení se jménem ve větě: předpona „Jana:" / „Vy:" by ho zdvojila. */
    val lastMessageShowsSender: Boolean = true,
    /** Jak dopadlo odeslání vlastní poslední zprávy; u cizí `null`. Přečtení viz [lastMessageRead]. */
    val lastMessageSendState: SendState? = null,
    /**
     * Do které vlastní zprávy protějšek přečetl (`Chat.lastReadOutboxMessageId`). Chodí vlastním
     * updatem, ne s poslední zprávou, takže se drží zvlášť a „přečteno" se z něj odvozuje.
     */
    val lastReadOutboxMessageId: Long = 0,
    /** Obrázek k náhledu poslední zprávy (fotka, video, GIF, kolečko), nebo `null`. */
    val lastMessageThumbnail: ChatPreviewThumbnail? = null,
    /** Dostupnost protějšku. `null` u skupin a kanálů — ty žádnou nemají. */
    val presence: Presence?,
    /**
     * Co protějšek zrovna dělá. `null`, když nic.
     *
     * Je to **pomíjivý stav**, ne vlastnost chatu: TDLib ho posílá opakovaně, dokud činnost trvá,
     * a ukončuje ho zvlášť. V seznamu nahrazuje náhled poslední zprávy.
     */
    val activity: ChatActivity?,
    /**
     * Rozepsaná zpráva, nebo `null`. V seznamu nahrazuje náhled poslední zprávy — kdo se k chatu
     * vrací, hledá hlavně to, co tam nechal nedopsané.
     */
    val draft: ChatDraft?,
    /**
     * Ověřený, podvod, falešný (viz [Verification]); `null` u běžného účtu. `Chat` od TDLib ho
     * nenese — je na uživateli a supergroupě, dočítá se zvlášť a mění updatem.
     */
    /** Tajný chat — zámek u jména. Protějšek může mít vedle i obyčejný chat. */
    val isSecret: Boolean = false,
    /**
     * Z čeho se počítá barva avataru bez fotky. U tajného chatu id protějšku, jinak id chatu:
     * tajný chat má vlastní id, a každý tajný chat s týmž člověkem by tak měl jinou barvu
     * než on sám i než ten předchozí.
     */
    val avatarColorId: Long = id,
    val verification: Verification? = null,
    /** Vlastní emoji statusu za jménem (viz [statusEmojiId]), nebo `null`. */
    val emojiStatus: Long? = null,
    /**
     * Chat s tématy: skupina s tématy (fórum), nebo chat s botem s tématy (`UserTypeBot.hasTopics`).
     * Nese ho supergroupa nebo typ bota, ne `Chat`, a obojí se za běhu mění (`UpdateSupergroup`,
     * `UpdateUser`). Kam ťuknutí vede, rozhoduje [opensAsTopics].
     */
    val isForum: Boolean = false,
    /**
     * Přímé zprávy kanálu (`Supergroup.isDirectMessagesGroup`): chat nese název kanálu, takže
     * by v seznamu vypadal jako kanál podruhé. Řádek ho proto odliší ikonou obálky.
     */
    val isDirectMessages: Boolean = false,
    /**
     * Skupina s tématy se má otevírat seznamem témat (`Chat.viewAsTopics`), ne jedním proudem
     * zpráv. Volba „Zobrazit jako zprávy / jako témata" patří účtu, ne zařízení: drží ji server
     * a mění se updatem i z jiného klienta. Sama o sobě nic neříká — rozhoduje [opensAsTopics].
     * Výchozí `true`, aby se fórum z položky, která to neví, otevíralo jako dřív.
     */
    val viewAsTopics: Boolean = true,
    /**
     * Proč je v seznamu chat, do kterého uživatel nevstoupil (viz [ChatSponsor]); `null` u běžného
     * chatu. Patří POZICI ve složce, ne chatu — TDLib ho posílá jen v hlavním seznamu.
     */
    val sponsor: ChatSponsor? = null,
    /**
     * Účet, kterému chat patří, když se výsledky víc účtů míchají (hledání v režimu Všechny
     * účty); `null` = účet, ze kterého se chat četl. Repository ho nevyplňuje — slučuje se nad
     * ní a id chatu samo o účtu nic neříká (soukromý chat má v obou účtech totéž id).
     */
    val slot: AccountSlot? = null,
    /**
     * Položka za komunitu, jejíž chaty jsou v seznamu sbalené ([CommunityInfo.areChatsCollapsed]).
     * [id] je pak umělé (`communityRowId` ve `features/chats`) a nesmí se s ním zacházet jako
     * s chatem: ťuknutí otevře komunitu, tahy, výběr ani nabídka chatu se nenabízejí.
     */
    val community: CollapsedCommunity? = null,
) {
    /** Nepřečteno = nepřečtené zprávy NEBO ruční příznak. Obojí se v seznamu chová stejně. */
    val hasUnread: Boolean get() = unreadCount > 0 || isMarkedAsUnread

    /** Vlastní poslední zprávu protějšek přečetl (dvojitá fajfka). */
    val lastMessageRead: Boolean
        get() = lastMessageOutgoing && lastMessageSendState == SendState.Sent &&
            lastMessageId != null && lastMessageId <= lastReadOutboxMessageId
}

/**
 * Obrázek vedle náhledu poslední zprávy v seznamu chatů, aby „Fotka" nebyla jen slovo.
 *
 * [fileId] je nejmenší varianta, která čtvereček ještě zaplní ostře — originál se kvůli seznamu
 * stahovat nemá. [hidden] = spoiler nebo citlivý obsah: kreslí se JEN rozmazaný [placeholder]
 * a nic se nestahuje, stejně jako u citace v konverzaci.
 */
data class ChatPreviewThumbnail(
    val fileId: Int?,
    val placeholder: Minithumbnail?,
    val hidden: Boolean = false,
    /** Video kolečko je i v náhledu kolečko. */
    val round: Boolean = false,
)

/**
 * Cizí chat, který do hlavního seznamu dal někdo jiný než uživatel (TDLib `ChatSource`).
 *
 * - [Proxy]: kanál, který si do seznamu přidá provozovatel MTProto proxy, přes kterou se
 *   aplikace připojuje. Smazat ani opustit ho nejde (TDLib „Can't delete the chat"); zmizí, až
 *   se proxy vypne.
 * - [Announcement]: veřejné oznámení od Telegramu. Skrýt jde (`deleteChatHistory` s odebráním
 *   ze seznamu, viz [ChatRepository.deleteOrLeave]); [text] je věta od serveru a může být prázdná.
 */
sealed interface ChatSponsor {
    data object Proxy : ChatSponsor

    data class Announcement(val type: String, val text: String) : ChatSponsor
}

/**
 * Soukromý chat s jedním člověkem.
 *
 * Rozhoduje o tom, co znamená odstranění: u soukromého chatu smazání historie, u skupiny
 * a kanálu odchod. Jsou to dvě různé věci a nabídnout je pod jedním popiskem by lhalo.
 */
val ChatSummary.isPrivate: Boolean get() = kind == ChatKind.Private

/**
 * Otevřít chat seznamem témat místo konverzace: skupina s tématy, kterou si uživatel (na kterémkoli
 * zařízení) nepřepnul na „Zobrazit jako zprávy". Bot s tématy se otevírá konverzací s panelem
 * nebo záložkami (viz [botForumLayout]); `viewAsTopics` od TDLib nikdy nemá a seznam je u něj
 * jen volba ⋮ → Zobrazit jako témata, která se neukládá.
 */
val ChatSummary.opensAsTopics: Boolean
    get() = isForum && kind != ChatKind.Private && viewAsTopics

/** Rozepsaná zpráva chatu, jak ji drží TDLib (a s ním i ostatní zařízení). */
data class ChatDraft(
    val text: String,
    /** Unixový čas uložení konceptu. */
    val timestamp: Int,
    /** Vlastní emoji (a spoilery) v [text] — koncept je smí nést, když ho psal jiný klient. */
    val entities: List<MessageEntity> = emptyList(),
)

/**
 * Dostupnost uživatele.
 *
 * Telegram ji záměrně rozmazává: kdo si to v soukromí vypne, je vidět jen jako „naposledy nedávno"
 * a přesný čas nedostaneme. Proto to nejsou hodiny, ale několik pojmenovaných stupňů.
 */
sealed interface Presence {

    data object Online : Presence

    /** [wasOnline] je unixový čas posledního připojení. */
    data class Offline(val wasOnline: Int) : Presence

    /** Uživatel si přesný čas nepřeje zveřejňovat. */
    data object Recently : Presence

    data object LastWeek : Presence

    data object LastMonth : Presence
}

/**
 * Činnost v chatu i s tím, kdo ji dělá. [senderId] je id uživatele, u anonymního správce nebo
 * kanálu id chatu — ve skupině podle něj konverzace kreslí tvář toho, kdo píše. [topicId] je
 * téma skupiny s tématy, ve kterém se píše (`null` mimo témata) — konverzace tématu ukazuje jen
 * psaní v něm.
 */
data class ChatTyping(val activity: ChatActivity, val senderId: Long, val topicId: Int? = null)

/**
 * Činnost v chatu („píše…").
 *
 * Neznámé a exotické druhy spadnou do [Other] — hlásit „něco dělá" je pořád lepší než mlčet,
 * protože uživatele zajímá hlavně to, že protějšek je u telefonu.
 */
sealed interface ChatActivity {
    data object Typing : ChatActivity
    data object RecordingVoice : ChatActivity
    data object RecordingVideo : ChatActivity
    data object SendingPhoto : ChatActivity
    data object SendingVideo : ChatActivity
    data object SendingFile : ChatActivity
    data object ChoosingSticker : ChatActivity

    /**
     * Sleduje efekt animovaného emoji, na které jsme ťukli (`chatActionWatchingAnimations`).
     * [emoji] je to emoji („sleduje 🎉…"), prázdné, když ho TDLib nepošle.
     */
    data class WatchingAnimation(val emoji: String) : ChatActivity
    data object Other : ChatActivity
}

/** Vrácení smazaného konceptu ([ChatRepository.deleteDraft]). */
fun interface DraftRestore {
    suspend fun restore(): Result<Unit>
}

/**
 * Chat je opravdu ztlumený: sám za sebe, nebo jede podle rozsahu a ten je ztlumený
 * ([scopeMuted], Nastavení → Notifikace). Chat s vlastním „zapnuto" ztlumený rozsah přebije.
 */
fun ChatSummary.isEffectivelyMuted(scopeMuted: Boolean): Boolean = isMuted || (muteIsDefault && scopeMuted)
