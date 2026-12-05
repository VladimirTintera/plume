package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlin.time.Duration
import kotlinx.coroutines.flow.StateFlow

/**
 * Seznamy chatů (hlavní a archiv), živě aktualizované.
 *
 * Doménová hranice — implementace nad TDLib je [TdlChatRepository]. Seznam není stránkovaný
 * v klasickém smyslu „načti stránku a vrať ji": TDLib drží lokální databázi a **posílá změny
 * updaty**. [loadMore] jen řekne TDLib, ať dotáhne další kus ze serveru; výsledek se objeví
 * v [chats] sám, až updaty dorazí.
 */
interface ChatRepository {

    /**
     * Chaty jedné složky. Archiv se začne načítat až prvním [loadMore] — do té doby je
     * [ChatListState.Loading]; hlavní seznam se načítá sám po přihlášení.
     */
    fun chats(folder: ChatFolder = ChatFolder.Main): StateFlow<ChatListState>

    /**
     * Složky Telegramu, živě (`UpdateChatFolders` — přichází hned po startu a po každé změně,
     * i z jiného zařízení). Bez složek je seznam prázdný a řádek nad chaty se nekreslí.
     */
    val chatFolders: StateFlow<ChatFolders>

    /**
     * Nepřečtené chaty ve složkách Telegramu podle id složky (`UpdateUnreadChatCount`). Počítá
     * TDLib, takže to platí i pro složku, kterou uživatel ještě neotevřel.
     */
    val folderUnread: StateFlow<Map<Int, ArchiveUnread>>

    /**
     * Co se v chatu zrovna děje („píše…") a kdo to dělá, bez ohledu na to, ve které složce chat
     * je — i v chatu, který není v žádné (otevřený z notifikace, z odkazu). `null`, když nic.
     */
    fun typing(chatId: Long): Flow<ChatTyping?>

    /**
     * Chaty s rozepsanou zprávou ([ChatSummary.draft]), nejčerstvější koncept první — přehled
     * v menu účtu. Jen chaty, které TDLib zná; koncept v chatu, který se v téhle relaci ještě
     * nenačetl (hluboko v archivu), tu není, dokud ho seznam nedotáhne.
     */
    val drafts: Flow<List<ChatSummary>> get() = flowOf(emptyList())

    /**
     * Smaže koncept celého chatu (ne témat a vláken komentářů) — přehled konceptů. Vrací, čím ho
     * vrátit CELÝ, i s odpovědí, formátováním a náhledem odkazu, které [ChatSummary.draft] nenese;
     * `null`, když koncept mezitím zmizel (odeslaný jinde).
     */
    suspend fun deleteDraft(chatId: Long): Result<DraftRestore?> = Result.failure(UnsupportedOperationException())

    /**
     * Smaže koncepty ve všech chatech najednou (`clearAllDraftMessages`), i v tajných. Server je
     * smaže na všech zařízeních účtu; vrátit je nejde.
     */
    suspend fun clearAllDrafts(): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Známé skupiny s tématy — pro koncepty v tématech ([TopicDrafts]), které se hledají po skupinách. */
    val forumChats: Flow<List<ChatSummary>> get() = flowOf(emptyList())

    /**
     * Id chatu Uložené zprávy; `null`, dokud není přihlášeno.
     *
     * Uložené zprávy jsou v Telegramu obyčejný soukromý chat s vlastním účtem, a id soukromého
     * chatu je id uživatele — takže je to id přihlášeného účtu. Kreslí se ale jinak (vlastní
     * název a ikona, ne jméno a fotka uživatele) a v seznamu chatů nejsou, pokud nejsou připnuté;
     * otevírají se z menu v horní liště.
     */
    val savedMessagesChatId: StateFlow<Long?>

    /**
     * Chaty zamčené v tomhle zařízení (`LockedChats`). Pro místa, která chat ukazují podle id
     * mimo seznamy — hovor (notifikace služby, Telecom, obrazovka hovoru) — a musí jméno schovat.
     */
    val lockedChatIds: StateFlow<Set<Long>> get() = NO_LOCKED_CHATS

    /**
     * Emoji, které odejdou jako hod (kostka, šipky, míč…), když je zpráva složená jen z jednoho
     * z nich. Seznam posílá server (`UpdateDiceEmojis`) hned po startu klienta a jen jednou,
     * proto ho drží eager repository chatů, ne konverzace, která vzniká až s obrazovkou.
     */
    val diceEmojis: StateFlow<List<String>>

    /**
     * Efekty, se kterými jde poslat zprávu (nejdřív efekty reakcí, pak prémiových samolepek).
     * Stejně jako [diceEmojis] je server pošle jednou po startu (`UpdateAvailableMessageEffects`),
     * proto je drží eager repository chatů.
     */
    val availableEffectIds: StateFlow<List<Long>>

    /**
     * Zkušební přepisy řeči pro účet bez Premium. Server je pošle po startu
     * (`UpdateSpeechRecognitionTrial`) a po každém využitém přepisu; `null`, dokud nepřišly.
     */
    val speechTrial: StateFlow<SpeechTrial?>

    /** Jestli má přihlášený účet Premium; zjišťuje se po přihlášení. */
    val isPremium: StateFlow<Boolean>

    /**
     * Připraví chat Uložené zprávy k otevření a vrátí jeho id. TDLib ho zná, až když ho
     * vytvoří `createPrivateChat` — u účtu, který si nic neuložil, v databázi být nemusí.
     */
    suspend fun openSavedMessages(): Result<Long>

    /**
     * Co znamená odkaz ze zprávy. `null` = odkaz není interní, nebo je to druh, který aplikace
     * zatím neumí ukázat — ten patří do prohlížeče. Selhání = odkaz je interní, ale jeho cíl
     * se nenašel (neexistující jméno, neplatná pozvánka).
     */
    suspend fun resolveLink(url: String): Result<InternalLink?>

    /**
     * Co udělat s webovým odkazem po ťuknutí (`getExternalLinkInfo`): otevřít, nebo se zeptat,
     * jestli se na webu přihlásit účtem Telegramu ([LoginUrlPrompt.Confirm]).
     */
    suspend fun externalLinkInfo(url: String): Result<LoginUrlPrompt> = Result.failure(UnsupportedOperationException())

    /**
     * Adresa, která uživatele na webu [url] rovnou přihlásí (`getExternalLink`); prázdná =
     * přihlášení proběhlo a stačí to oznámit.
     */
    suspend fun externalLoginUrl(url: String, allowWriteAccess: Boolean): Result<String> =
        Result.failure(UnsupportedOperationException())

    /** Přidá se do chatu přes pozvánku ([InternalLink.Invite]). */
    suspend fun joinByInvite(link: String): Result<JoinResult>

    /**
     * Počká, jak strážní bot rozhodne o vstupu [JoinResult.GuardBot] s [queryId]. Rozhodnutí,
     * které přišlo dřív, než se začalo čekat, se neztratí (pár posledních si repository drží).
     * Když uživatel mini aplikaci zavře bez rozhodnutí, nepřijde nikdy — čekání patří do scope,
     * který s obrazovkou skončí.
     */
    suspend fun awaitGuardDecision(queryId: Long): GuardDecision = awaitCancellation()

    /**
     * Zablokování a odblokování odkudkoli, i z jiného zařízení (`updateChatBlockList`).
     * [BlockChange.chatId] je u člověka zároveň id uživatele.
     */
    fun blockChanges(): Flow<BlockChange> = emptyFlow()

    /**
     * Přidá sdílenou složku z pozvánky ([InternalLink.FolderInvite]) a přidá se do [chatIds] —
     * podmnožiny [FolderInvitePreview.missingChats], kterou si uživatel vybral.
     */
    suspend fun addFolderByInvite(link: String, chatIds: List<Long>): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /** Chat veřejného uživatele, skupiny nebo kanálu podle uživatelského jména (bez `@`). */
    suspend fun chatByUsername(username: String): Result<Long>

    /**
     * Soukromý chat s uživatelem. TDLib ho zná, až když ho vytvoří `createPrivateChat` (lokálně,
     * nic se neposílá) — u zmínky uživatele, se kterým se ještě nepsalo, v databázi není.
     */
    suspend fun privateChat(userId: Long): Result<Long>

    /**
     * Chat s podporou Telegramu (`getSupportUser`) — dobrovolníci, kteří odpovídají na otázky
     * k Telegramu. Založí se lokálně jako [privateChat], nic se neposílá.
     */
    suspend fun supportChat(): Result<Long> = Result.failure(UnsupportedOperationException())

    /**
     * Nový tajný chat s uživatelem; vrací jeho id. Každé volání založí NOVÝ — tajný chat patří
     * k jednomu zařízení na každé straně a starý se neobnovuje.
     */
    suspend fun createSecretChat(userId: Long): Result<Long> = Result.failure(UnsupportedOperationException())

    /** Ukončí tajný chat; historie zůstane, psát do něj už nepůjde (ani protějšku). */
    suspend fun closeSecretChat(chatId: Long): Result<Unit> = Result.failure(UnsupportedOperationException())

    /**
     * Otevírá se chat seznamem témat, ne konverzací (viz [opensAsTopics])? Lokální dotaz;
     * chat, který TDLib nezná, fórum není. Výchozí `false` pro podvrhy v testech.
     */
    suspend fun opensAsTopics(chatId: Long): Boolean = false

    /**
     * Skupina s tématy jako seznam témat ([viewAsTopics] `true`), nebo jako jeden proud zpráv
     * (`toggleChatViewAsTopics`). Volba se ukládá na serveru, takže platí i na ostatních
     * zařízeních; potvrzení chodí updatem do [ChatSummary.viewAsTopics].
     */
    suspend fun setViewAsTopics(chatId: Long, viewAsTopics: Boolean): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Skupiny, které jde připojit ke kanálu jako diskusi (`getSuitableDiscussionChats`): kde je
     * uživatel vlastníkem nebo správcem s potřebnými právy. Výchozí prázdné pro podvrhy v testech.
     */
    suspend fun suitableDiscussionChats(): List<ChatSummary> = emptyList()

    /**
     * Kontakty uživatele seřazené podle jména, s dostupností protějšku.
     * Pro každý kontakt zajistí privátní chat (lokálně v TDLib).
     */
    suspend fun contacts(): Result<List<ChatSummary>>

    /** Položky pro známé chaty [chatIds] v tomtéž pořadí; neznámé vypadnou (editor složky). */
    suspend fun summaries(chatIds: List<Long>): List<ChatSummary> = emptyList()

    /**
     * Je účet v chatu [chatId] doma: člen skupiny nebo kanálu, u soukromého chatu s historií?
     * Jen z místní databáze TDLib, bez sítě. Ptá se na to konverzace jiného účtu, aby poznala
     * chat, do kterého se dá napsat z obou účtů (společná skupina, tentýž člověk) — id takového
     * chatu je v obou účtech stejné. Tajný chat má id jen v jednom účtu, proto `false`.
     */
    suspend fun takesPartIn(chatId: Long): Boolean = false

    /**
     * Přečte chat [chatId] po zprávu [messageId] včetně, jako by ji uživatel viděl v historii.
     * Volá se za DRUHÝ účet společné skupiny nebo kanálu, když ji uživatel přečetl v prvním
     * (`SharedChats`): id zpráv jsou tam v obou účtech stejná. Zmínky a reakce zůstávají —
     * patří tomu účtu, kterého se týkají. Zpráva, kterou účet ještě nemá v databázi, se napřed
     * dočte; přečtení starší než to, co už účet přečetl, nic neudělá.
     */
    suspend fun readUpTo(chatId: Long, messageId: Long): Result<Unit> = Result.success(Unit)

    /**
     * Skupiny ze seznamu chatů (i archivu), do kterých smí uživatel přidat bota ([canAddBot]);
     * s [asAdmin] jen ty, kde ho smí i jmenovat správcem.
     */
    suspend fun groupsForBot(asAdmin: Boolean): List<ChatSummary>

    /**
     * Chaty ze seznamu (i archivu), kam jde tlačítkem bota poslat inline dotaz: druh, který bot
     * dovolil ([SwitchInlineTarget.Chosen]), a smí se do nich psát. Bez Uložených zpráv — ty
     * výběr kreslí zvlášť.
     */
    suspend fun inlineQueryTargets(target: SwitchInlineTarget.Chosen): List<ChatSummary>

    /**
     * Přidá bota ze startovacího odkazu do skupiny [groupChatId] — jako správce s právy z odkazu,
     * když je odkaz chce — a spustí ho tam s parametrem (`sendBotStartMessage`).
     */
    suspend fun addBotToGroup(url: String, groupChatId: Long): Result<Unit>

    /**
     * Chaty podle názvu a uživatelského jména, ze VŠECH známých — i archivované a chaty mimo
     * složky, na rozdíl od filtru nad [chats]. Bez [onServer] se hledá jen v lokální databázi
     * (okamžitě), s ním se ptá serveru, který zná i chaty, jež lokálně ještě nejsou.
     *
     * Pořadí dává TDLib (jako v hlavním seznamu). Uložené zprávy se najdou pod jménem účtu, ne
     * pod svým názvem — volající je proto hledá podle přeloženého názvu sám.
     */
    suspend fun searchChats(query: String, onServer: Boolean = false): Result<List<ChatSummary>>

    /**
     * Veřejné kanály, skupiny a uživatelé, které uživatel ještě nesleduje („globální hledání").
     * Hledá server v uživatelských jménech a názvech; chaty, které uživatel už má, vynechává.
     */
    suspend fun searchPublicChats(query: String): Result<List<ChatSummary>>

    /**
     * Zprávy se [query] napříč všemi chaty (hlavní seznam i archiv), od nejnovější.
     * Další stránka se chce s [FoundMessagesPage.nextOffset] z předchozí; prázdný offset je první
     * stránka.
     */
    suspend fun searchMessages(query: String, offset: String = "", filter: MessageSearchFilter = MessageSearchFilter()): Result<FoundMessagesPage>

    /** Veřejné příspěvky kanálů s hashtagem [tag] (i s `#`), stránkované jako [searchMessages]. */
    suspend fun searchPublicPosts(tag: String, offset: String = ""): Result<FoundMessagesPage>

    /** Naposledy nalezené chaty (nejvýš 50), nejnovější první. Historii vede TDLib. */
    suspend fun recentlyFoundChats(): Result<List<ChatSummary>>

    /** Zapíše chat do historie hledání — volá se po ťuknutí na výsledek. */
    suspend fun addRecentlyFound(chatId: Long): Result<Unit>

    suspend fun clearRecentlyFound(): Result<Unit>

    /** Odebere jeden chat z historie hledání (`removeRecentlyFoundChat`). */
    suspend fun removeRecentlyFound(chatId: Long): Result<Unit>

    /**
     * Odebere člověka z nejčastějších (`removeTopChat`). Telegram ho tam vrátí, až si s ním
     * uživatel zase začne psát často — tak to dělají i oficiální klienti.
     */
    suspend fun removeTopChat(chatId: Long): Result<Unit>

    /**
     * Lidé, se kterými si uživatel píše nejčastěji. Prázdný seznam, když si to uživatel
     * v Telegramu vypnul (TDLib pak vrátí chybu, kterou tu nepovažujeme za selhání).
     */
    suspend fun topChats(): Result<List<ChatSummary>>

    /**
     * Chaty, do kterých uživatel nejčastěji přeposílá (`TopChatCategoryForwardChats`) — nahoře
     * ve výběru cíle přeposlání. Prázdný seznam, když si „nejčastější" v Telegramu vypnul.
     */
    suspend fun topForwardChats(): Result<List<ChatSummary>>

    /**
     * Kanály, které Telegram uživateli doporučuje (`getRecommendedChats`) — podle toho, co
     * odebírá. Prázdný seznam, když server nic nedoporučí.
     */
    suspend fun recommendedChannels(): Result<List<ChatSummary>> = Result.success(emptyList())

    /**
     * Sponzorované chaty k dotazu v globálním hledání (`getSearchSponsoredChats`). Podle
     * [specifikace reklam](https://core.telegram.org/api/sponsored-messages) je klient zobrazit
     * MUSÍ, mezi vlastními a veřejnými výsledky. Prázdný seznam je běžný stav (žádná inzerce,
     * Premium).
     */
    suspend fun searchSponsoredChats(query: String): Result<List<SponsoredSearchChat>> = Result.success(emptyList())

    /** Sponzorovaný chat byl na obrazovce celý (`viewSponsoredChat`); hlásí se jednou. */
    suspend fun reportSponsoredChatView(uniqueId: Long): Result<Unit> = Result.success(Unit)

    /** Uživatel sponzorovaný chat otevřel (`openSponsoredChat`); hlásí se PŘED otevřením. */
    suspend fun reportSponsoredChatOpen(uniqueId: Long): Result<Unit> = Result.success(Unit)

    /** Krok nahlášení sponzorovaného chatu (`reportSponsoredChat`); `null` = první požadavek. */
    suspend fun reportSponsoredChat(uniqueId: Long, optionId: ReportOptionId?): Result<ReportStep> =
        Result.failure(UnsupportedOperationException())

    /**
     * Nejnovější fotky ze všech chatů (hlavní seznam i archiv; tajné chaty TDLib neprochází),
     * nejnovější první — pro popisy fotek na pozadí. [limit] nejvýš 100 (strop `searchMessages`).
     */
    suspend fun recentPhotos(limit: Int): Result<List<RecentPhoto>> = Result.success(emptyList())

    /**
     * Kolik chatů v archivu je nepřečtených. Archiv je schovaný v menu účtu, takže bez tohohle
     * není odkud se dozvědět, že v něm něco přibylo.
     *
     * Počítá TDLib (`UpdateUnreadChatCount`), ne my nad [chats]: archiv se načítá až při otevření,
     * takže dokud ho nikdo neotevřel, není z čeho počítat.
     */
    val archiveUnread: StateFlow<ArchiveUnread>

    /**
     * Kolik chatů v hlavním seznamu je nepřečtených (odznak na šipce zpět v konverzaci). Taky od
     * TDLib, ne nad [chats]: seznam se dotahuje po stránkách a nepřečtený chat hluboko v něm by
     * v počtu chyběl.
     */
    val mainUnread: StateFlow<ArchiveUnread>

    /**
     * Nepřečtené zprávy v neztlumených chatech hlavního seznamu — číslo na ikoně aplikace (iOS,
     * desktop). `null`, dokud ho TDLib neohlásil.
     *
     * Počítá TDLib (`UpdateUnreadMessageCount`), ne součet nad [chats]: hlavní seznam se načítá
     * po stránkách, takže součet nad ním chyběl u chatů, ke kterým se seznam ještě nedostal.
     */
    val unreadMessages: StateFlow<Int?>

    /**
     * Nastavení archivu. Čte se na vyžádání — TDLib na jeho změnu žádný update neposílá, takže
     * se pak drží u toho, kdo ho zobrazuje.
     */
    suspend fun archiveSettings(): Result<ArchiveSettings>

    /** Zapíše nastavení archivu. [ArchiveSettings.canArchiveUnknownSenders] se ignoruje — to říká server. */
    suspend fun setArchiveSettings(settings: ArchiveSettings): Result<Unit>

    /** Požádá TDLib o dotažení dalších chatů ze serveru. Výsledek přijde updaty do [chats]. */
    suspend fun loadMore(folder: ChatFolder = ChatFolder.Main)

    /**
     * Připne nebo odepne chat ve složce, ve které je. Připnutí je vlastnost pozice ve složce,
     * ne chatu: archiv má vlastní připnuté.
     *
     * Počet připnutých chatů je omezený (`pinned_chat_count_max`, v archivu
     * `pinned_archived_chat_count_max`) a Premium ho zvedá; při překročení vrátí TDLib chybu,
     * kterou je potřeba ukázat — jinak to vypadá, že se nic nestalo.
     */
    suspend fun setPinned(chatId: Long, folder: ChatFolder, pinned: Boolean): Result<Unit>

    /**
     * Označí jako přečtené všechny chaty složky (`readChatList`): zprávy, zmínky i reakce. Nové
     * počty přijdou updaty, nic se nepřepisuje lokálně.
     */
    suspend fun readAll(folder: ChatFolder): Result<Unit>

    /**
     * Nové pořadí připnutých chatů ve složce, jedním voláním (`setPinnedChats`).
     *
     * **[chatIds] musí být VŠECHNY připnuté chaty složky**: TDLib bere seznam jako nový stav
     * připnutých, ne jako přeskládání — chat, který v něm chybí, by odepnul. Nové pořadí přijde
     * zpátky updaty pozic, seznam chatů se přeskládá sám.
     */
    suspend fun setPinnedOrder(folder: ChatFolder, chatIds: List<Long>): Result<Unit>

    /**
     * Přesune chat do archivu nebo z něj zpátky do hlavního seznamu. Vratné, takže bez potvrzení.
     * Uložené zprávy archivovat nejdou (TDLib to odmítne), nabídka je proto u nich nemá.
     */
    suspend fun setArchived(chatId: Long, archived: Boolean): Result<Unit>

    /** Je chat ztlumený? Živě, pro profil chatu; `null`, dokud chat repository nezná. */
    fun muted(chatId: Long): Flow<Boolean?>

    /**
     * Název a fotka chatu, živě — pro hlavičku otevřené konverzace, která je jinak načte jen
     * jednou při otevření. `null`, dokud chat repository nezná.
     */
    fun appearance(chatId: Long): Flow<ChatAppearance?>

    /** Totéž co [appearance], ale hned, z paměti seznamu chatů — viz [ChatAppearance]. */
    fun appearanceNow(chatId: Long): ChatAppearance? = null

    /**
     * Počet členů skupiny nebo odběratelů kanálu a kolik členů je právě online, živě — pro
     * podtitul hlavičky konverzace. U soukromého chatu nic, `null`, dokud se počet nezjistí.
     * Online počítá TDLib jen u OTEVŘENÉHO chatu (`openChat`), jinak je nula.
     */
    fun groupMembers(chatId: Long): Flow<GroupMembers?> = emptyFlow()

    /**
     * Naposledy hledané hashtagy (`getSearchedForTags`), od nejnovějšího. Zapisuje je TDLib sám
     * při hledání podle tagu; aplikace je jen čte a odebírá ([removeSearchedTag], [clearSearchedTags]).
     */
    suspend fun searchedTags(): Result<List<String>> = Result.success(emptyList())

    /** Jeden hashtag z historie hledání pryč (`removeSearchedForTag`). */
    suspend fun removeSearchedTag(tag: String): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Všechny hashtagy z historie hledání pryč (`clearSearchedForTags`); cashtagy Plume nehledá. */
    suspend fun clearSearchedTags(): Result<Unit> = Result.failure(UnsupportedOperationException())

    /**
     * Historie hovorů napříč chaty (`searchCallMessages`), od nejnovějšího; [offset] z předchozí
     * stránky, napoprvé prázdný. [onlyMissed] = jen zmeškané a odmítnuté.
     */

    suspend fun callHistory(offset: String, onlyMissed: Boolean): Result<CallHistoryPage> =
        Result.failure(UnsupportedOperationException())

    /** Smaže všechny zprávy o hovorech (`deleteAllCallMessages`); [revoke] = i protějškům. */
    suspend fun deleteCallHistory(revoke: Boolean): Result<Unit> = Result.failure(UnsupportedOperationException())

    /**
     * Smaže z historie jednotlivé hovory — jsou to zprávy v chatu [chatId] (`deleteMessages`);
     * [revoke] = i protějšku.
     */
    suspend fun deleteCallEntries(chatId: Long, messageIds: List<Long>, revoke: Boolean): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Skupiny a kanály, ve kterých se uživatel dlouho neozval (`getInactiveSupergroupChats`) —
     * kandidáti na opuštění, když narazí na limit skupin a kanálů ([isChannelLimit]).
     */
    suspend fun inactiveGroups(): Result<List<ChatSummary>> = Result.failure(UnsupportedOperationException())

    /**
     * Jde uživateli udělat další chat veřejným (`checkCreatedPublicChatsLimit`)? `false` = má
     * nejvíc veřejných skupin a kanálů, kolik server dovolí ([isPublicChatsLimit]); pak se
     * nabídne odebrat odkaz některému z [createdPublicChats].
     */
    suspend fun canCreatePublicChat(): Result<Boolean> = Result.failure(UnsupportedOperationException())

    /** Vlastní veřejné skupiny a kanály (`getCreatedPublicChats`) s jejich odkazem. */
    suspend fun createdPublicChats(): Result<List<PublicChat>> = Result.failure(UnsupportedOperationException())

    /**
     * Udělá z vlastního veřejného chatu soukromý: odkaz se uvolní a může si ho vzít kdokoli.
     * Tím se uvolní místo pod limitem veřejných chatů.
     */
    suspend fun releasePublicLink(chatId: Long): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Kolik je v chatu nepřečtených zpráv, živě (`UpdateChatReadInbox`); neznámý chat = 0. */
    fun unreadCount(chatId: Long): Flow<Int> = flowOf(0)

    /** Ztlumí chat natrvalo, nebo ztlumení zruší. */
    suspend fun setMuted(chatId: Long, muted: Boolean): Result<Unit>

    /** Ztlumí chat na [duration]; pak se zvuk vrátí sám (odpočet vede server). */
    suspend fun muteFor(chatId: Long, duration: Duration): Result<Unit>

    /** Ruční příznak nepřečtení. Nezávislý na počtu nepřečtených zpráv. */
    suspend fun setMarkedAsUnread(chatId: Long, unread: Boolean): Result<Unit>

    /**
     * Přečte chat celý: nejnovější zprávu (a tím všechny před ní), zmínky, reakce a ruční
     * příznak nepřečtení. [setMarkedAsUnread] s `false` NESTAČÍ — shodí jen ruční příznak
     * a nepřečtené zprávy nechá, jak jsou.
     */
    suspend fun readChat(chatId: Long): Result<Unit>

    /**
     * Odstraní chat ze seznamu. **Nevratné.**
     *
     * U soukromého chatu smaže historii jen u nás (`revoke = false`), u skupiny a kanálu z něj
     * odejde. `deleteChat` se schválně nepoužívá: ten maže obsah VŠEM členům, což je něco úplně
     * jiného, než uživatel od položky v seznamu čeká.
     */
    suspend fun deleteOrLeave(chatId: Long): Result<Unit>

    /**
     * Co jde s chatem udělat proti spamu — viz [SpamActions].
     *
     * Čte se až při otevření nabídky nad chatem, jako práva u nabídky nad zprávou: [ChatSummary]
     * to nenese a zjišťovat to dopředu by znamenalo dotaz na každý chat v seznamu kvůli nabídce,
     * kterou uživatel skoro nikdy neotevře.
     */
    suspend fun spamActions(chatId: Long): Result<SpamActions>

    /**
     * Zablokuje protějšek soukromého chatu, nebo blokování zruší (`setMessageSenderBlockList`).
     *
     * Blokovaný nenapíše ani nezavolá; u bota je to zároveň jeho zastavení. Chat v seznamu
     * ZŮSTÁVÁ — blokování a mazání jsou dvě různé věci a nabídka je nabízí každou zvlášť.
     */
    suspend fun setBlocked(chatId: Long, blocked: Boolean): Result<Unit>

    /**
     * Stránka blokovaných odesílatelů (`getBlockedMessageSenders`, hlavní seznam blokování).
     * Blokovat jde i chat (kanál, skupinu), ne jen člověka — proto odesílatel, ne uživatel.
     */
    suspend fun blockedSenders(offset: Int, limit: Int): Result<BlockedSendersPage>

    /**
     * Zablokuje odesílatele, nebo blokování zruší — podle [BlockedSender.id], tedy bez chatu.
     * Seznam blokovaných nese i ty, se kterými uživatel chat smazal; [setBlocked] by na ně
     * nedosáhl, protože stojí na chatu.
     */
    suspend fun setSenderBlocked(senderId: Long, blocked: Boolean): Result<Unit>

    /**
     * Jeden krok nahlášení chatu moderátorům Telegramu (`reportChat`).
     *
     * Je to PRŮVODCE, ne jedno volání: na úvodní prázdný [ReportRequest] server odpoví, co chce
     * dál — volbu důvodu, text, nebo zprávy —, a teprve po posledním kroku vrátí
     * [ReportStep.Done]. Jen chat se spamovým action barem ([SpamActions.reportsSpamDirectly])
     * nahlásí jako spam hned úvodní požadavek.
     */
    suspend fun report(chatId: Long, request: ReportRequest): Result<ReportStep>

    /**
     * Pruh nad konverzací, živě (`UpdateChatActionBar`); `null` = žádný (viz [ChatBar]).
     */
    fun chatBar(chatId: Long): Flow<ChatBar?>

    /**
     * Pruh firemního bota (`updateChatBusinessBotManageBar`, jen účty s Telegram Business):
     * bot, který za uživatele odpovídá v tomhle chatu; `null` = žádný.
     */
    fun businessBotBar(chatId: Long): Flow<BusinessBotBar?> = kotlinx.coroutines.flow.flowOf(null)

    /** Pozastavit / obnovit firemního bota v chatu (`toggleBusinessConnectedBotChatIsPaused`). */
    suspend fun setBusinessBotPaused(chatId: Long, paused: Boolean): Result<Unit> = Result.failure(UnsupportedOperationException())

    /**
     * Firemní bot v chatu přestane odpovídat napořád (`removeBusinessConnectedBotFromChat`):
     * chat přibude mezi vyloučené v nastavení Business.
     */
    suspend fun removeBusinessBotFromChat(chatId: Long): Result<Unit> = Result.failure(UnsupportedOperationException())

    /**
     * Probíhající nebo naplánovaný videochat (ve skupině) či živé vysílání (v kanálu), nebo
     * `null`. Živé: chat hlásí začátek a konec (`UpdateChatVideoChat`), hovor počet účastníků
     * (`UpdateGroupCall`).
     */
    fun videoChat(chatId: Long): Flow<VideoChatInfo?>

    /** Zavře pruh nad konverzací napořád (`removeChatActionBar`). */
    suspend fun dismissChatBar(chatId: Long): Result<Unit>

    /** Nasdílí vlastní telefonní číslo protějšku, který ho nevidí ([SharePhoneBar]). */
    suspend fun sharePhoneNumber(chatId: Long): Result<Unit>

    /**
     * Vrátí automaticky archivovaný chat mezi chaty ([SpamBar.canUnarchive]). Podle TDLib to
     * jsou DVĚ věci naráz: `addChatToList(ChatListMain)` a upozornění chatu zpátky na výchozí
     * — server chat od neznámého při archivaci i ztlumil. Pruh si pak TDLib upraví sám
     * (nahlášení a blokování z něj zmizí, přidání kontaktu zůstane).
     */
    suspend fun unarchiveFromSpamBar(chatId: Long): Result<Unit>

    /** Přidá protějšek soukromého chatu do kontaktů pod jménem, které má v Telegramu. */
    suspend fun addToContacts(chatId: Long): Result<Unit>

    /** Odebere uživatele [userId] z adresáře účtu (`removeContacts`); chat s ním zůstane. */
    suspend fun removeContact(userId: Long): Result<Unit>
}

private val NO_LOCKED_CHATS: StateFlow<Set<Long>> = MutableStateFlow(emptySet())
