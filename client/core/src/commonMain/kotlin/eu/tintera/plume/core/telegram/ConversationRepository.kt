package eu.tintera.plume.core.telegram

import eu.tintera.plume.core.location.GeoPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.datetime.TimeZone

/**
 * Přístup k obsahu jedné konverzace.
 *
 * Rozhraní je **záměrně bezstavové**. Stránkovací stav (kde jsme v historii, co už je načtené)
 * drží `ConversationViewModel`, ne tohle — jednak je ta logika tím testovatelná bez TDLib,
 * jednak je stav přirozeně vázaný na životnost obrazovky, ne na aplikaci.
 *
 * Protějšek je [ChatRepository], který je naopak stavový: seznam chatů je jeden pro celou
 * aplikaci a musí žít i když na něj nikdo nekouká.
 */
interface ConversationRepository {

    /**
     * První zpráva od okamžiku [epochSeconds] (začátek vybraného dne) — cíl skoku na datum.
     * `null`, když od té doby v chatu nic není (vybraný den je novější než poslední zpráva).
     */
    suspend fun firstMessageFrom(chatId: Long, epochSeconds: Int): Result<Long?> = Result.failure(UnsupportedOperationException())

    /**
     * Konverzace zúžená na jedno téma skupiny s tématy: historie, nové zprávy, přečtení, koncept,
     * „píše…" i odeslání patří tématu. Výchozí implementace (testy, podvrhy) zužovat neumí.
     */
    fun inForumTopic(topicId: Int): ConversationRepository = this

    /**
     * Konverzace zúžená na jedno téma Uložených zpráv (zprávy uložené z jednoho chatu): historie,
     * nové zprávy, hledání a připnuté. Odesílat do tématu TDLib nedovolí — psát se dá jen do
     * Mých poznámek, a ty jsou Uložené zprávy bez tématu.
     */
    fun inSavedTopic(topicId: Long): ConversationRepository = this

    /**
     * Konverzace zúžená na jedno vlákno přímých zpráv kanálu (správce s jedním odběratelem):
     * historie, nové zprávy, přečtení, koncept i odeslání patří vláknu.
     */
    fun inDirectTopic(topicId: Long): ConversationRepository = this

    /**
     * Načte [limit] zpráv **starších** než [fromMessageId] (i ji samu, když existuje).
     *
     * `fromMessageId = 0` znamená „od nejnovější". Prázdný výsledek znamená konec historie —
     * TDLib nevrací žádný explicitní příznak, pozná se to jen podle toho, že nic nepřišlo.
     *
     * Záporný [offset] přidá tolik zpráv NOVĚJŠÍCH než [fromMessageId] — okno kolem zprávy
     * a stránka směrem k přítomnosti ([limit] pak musí být aspoň `-offset`). TDLib smí vrátit
     * méně, než se chtělo, takže konec se i tady pozná jen podle toho, že nic nového nepřišlo.
     */
    suspend fun history(chatId: Long, fromMessageId: Long, limit: Int = 30, offset: Int = 0): Result<List<ChatMessage>>

    /**
     * Vlákno komentářů k příspěvku [messageId] kanálu [chatId] (`getMessageThread`). Selže
     * u příspěvku, který diskusi nemá, nebo když ji server nevydá (soukromá skupina).
     */
    suspend fun commentThread(chatId: Long, messageId: Long): Result<CommentThread>

    /**
     * Stránka vlákna [threadId] v chatu [chatId]; parametry jako u [history]. Kořenová zpráva
     * vlákna v ní NENÍ — tu si přidá [ThreadConversationRepository].
     */
    suspend fun threadHistory(chatId: Long, threadId: Long, fromMessageId: Long, limit: Int, offset: Int): Result<List<ChatMessage>>

    /**
     * Totéž co [searchInChat], jen ve vlákně komentářů [threadId] (`searchChatMessages`
     * s `MessageTopicThread`). Bez tématu by se hledalo v celé diskusní skupině.
     */
    suspend fun searchInThread(
        chatId: Long,
        threadId: Long,
        query: String,
        fromMessageId: Long = 0,
        senderUserId: Long? = null,
    ): Result<ChatSearchPage> = Result.success(ChatSearchPage(messageIds = emptyList(), total = 0, nextFromMessageId = null))

    /**
     * Totéž co [saveDraft], jen koncept vlákna komentářů [threadId]. Vlákno ho drží zvlášť od
     * chatu skupiny — koncept skupiny by se objevil v jejím hlavním chatu a v seznamu chatů.
     */
    suspend fun saveThreadDraft(
        chatId: Long,
        threadId: Long,
        text: String,
        replyToMessageId: Long?,
        linkPreview: LinkPreviewOptions? = null,
        quote: ReplyQuote? = null,
        formats: List<FormatSpan> = emptyList(),
    ): Result<Unit> = Result.success(Unit)

    /** Nové zprávy v tomhle chatu, jak přicházejí. */
    fun newMessages(chatId: Long): Flow<ChatMessage>

    /** Id smazaných zpráv. */
    fun deletedMessages(chatId: Long): Flow<List<Long>>

    /**
     * Zprávy, jimž se změnil obsah (editace) — nebo jen tlačítka bota pod nimi: bot klávesnici
     * přepisuje i beze změny textu (odpočet pokusů, další krok menu).
     */
    fun editedMessages(chatId: Long): Flow<ChatMessage>

    /**
     * Výchozí tichost odesílání v chatu (`toggleChatDefaultDisableNotification`). Použije ji TDLib
     * SÁM u každé zprávy do chatu (`create_message_to_send`), i když volby odeslání tichost
     * nežádají — „odeslat se zvukem" proto nejde, jen zvoneček vypnout. Globální volbou
     * `ignore_default_disable_notification` by to šlo obrátit, jenže pak by výchozí tichost
     * musela doplňovat každá cesta odeslání (sdílení, odpověď z notifikace, přeposlání) sama.
     */
    suspend fun setDefaultSilent(chatId: Long, silent: Boolean): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Co jde s historií chatu udělat, bez otevření konverzace (nabídka nad chatem v seznamu);
     * `null` = vymazat ji nejde. V konverzaci totéž nese [ChatInfo.clearHistory].
     */
    suspend fun clearHistoryRights(chatId: Long): Result<ClearHistoryRights?> =
        Result.failure(UnsupportedOperationException())

    /**
     * Vymaže historii chatu, chat v seznamu zůstane (`deleteChatHistory`). S [forAll] i protějšku
     * — jen kde to [ClearHistoryRights.forAll] dovolí.
     */
    suspend fun clearHistory(chatId: Long, forAll: Boolean): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Smaže zprávy mezi [fromDate] a [toDate] včetně (sekundy epochy, `deleteChatMessagesByDate`).
     * Zprávy z posledních 30 sekund TDLib nechá. [forAll] jen v soukromém chatu.
     */
    suspend fun clearHistoryBetween(chatId: Long, fromDate: Int, toDate: Int, forAll: Boolean): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /** Schválí navrhovaný příspěvek; kanál ho zveřejní v termínu návrhu, nebo hned. */
    suspend fun approveSuggestedPost(chatId: Long, messageId: Long): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /** Odmítne navrhovaný příspěvek; [comment] (nejvýš 128 znaků) dostane autor návrhu. */
    suspend fun declineSuggestedPost(chatId: Long, messageId: Long, comment: String): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Vrátí zprávě původní obsah, který jí bot nahradil mizejícím ([Ephemeral.replacesOriginal]).
     * Nový stav přinese update zprávy ([editedMessages]).
     */
    suspend fun showOriginalContent(chatId: Long, messageId: Long): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Ťuknutí na tlačítko bota se zpětným voláním ([BotButtonKind.Callback]).
     *
     * Tlačítko se určuje POZICÍ v klávesnici a data, která bot dostane, si repository dočte ze
     * zprávy samo — do domény nepatří (jsou to bajty od bota) a klávesnice se mezi vykreslením
     * a ťuknutím mohla změnit. Proto se kontroluje i [text]: když na tom místě už je jiné
     * tlačítko, nepošle se nic.
     *
     * Bot odpovídá, jak chce: textem, upozorněním, odkazem, nebo nijak (jen přepíše zprávu).
     */
    /**
     * Vlastní klávesnice bota nebo vynucená odpověď, která v chatu právě platí; `null` = žádná.
     *
     * Patří CHATU, ne zprávě: TDLib drží, ze které zprávy se bere (`Chat.replyMarkupMessageId`),
     * a změnu hlásí `UpdateChatReplyMarkup` — nová zpráva bota ji přepíše, jednorázová po použití
     * zmizí. Odběr stojí před prvním čtením, aby se změna mezi nimi neztratila.
     */
    fun replyMarkup(chatId: Long): Flow<ChatReplyMarkup?>

    /**
     * Klávesnice nebo vynucená odpověď se použila a má zmizet. TDLib to po jednorázové klávesnici
     * a po vynucené odpovědi výslovně chce (`deleteChatReplyMarkup`) — sám to neudělá.
     */
    suspend fun dismissReplyMarkup(chatId: Long, messageId: Long): Result<Unit>

    /**
     * Text z tlačítka vlastní klávesnice jako zpráva. **Rozepsaný koncept nemaže** — na rozdíl od
     * [send] (`clearDraft`): ťuknutí na tlačítko není odeslání toho, co je v poli.
     */
    suspend fun sendKeyboardText(chatId: Long, text: String, replyToMessageId: Long?): Result<ChatMessage>

    /**
     * Hlas v anketě. [answerIndexes] jsou pozice odpovědí v PŮVODNÍM pořadí
     * ([PollAnswer.index]), ne v tom, v jakém se ukazují; prázdný seznam hlas zruší.
     *
     * Výsledek dorazí změnou obsahu zprávy ([editedMessages]) — napřed s `isBeingChosen`,
     * po potvrzení se skutečnými počty. Lokálně se nepřepisuje nic.
     */
    suspend fun vote(chatId: Long, messageId: Long, answerIndexes: List<Int>): Result<Unit>

    /**
     * Odešle anketu nebo kvíz. V kanálu je anketa vždycky anonymní — neanonymní server do
     * kanálu nepustí.
     */
    suspend fun sendPoll(
        chatId: Long,
        poll: PollDraft,
        replyToMessageId: Long?,
        quote: ReplyQuote? = null,
        options: SendOptions = SendOptions(),
    ): Result<ChatMessage>

    /** Meze nové ankety (`poll_answer_count_max`, `poll_open_period_max`). */
    suspend fun pollLimits(): PollLimits

    /** Uzavře anketu; smí jen autor (nebo správce), pozná se podle `canBeEdited`. */
    suspend fun stopPoll(chatId: Long, messageId: Long): Result<Unit>

    /**
     * Přidá do ankety vlastní odpověď ([ChatPoll.canAddOption]), případně s přílohou [media]
     * (tytéž druhy jako u odpovědi při zakládání ankety). Novou odpověď přinese úprava obsahu
     * zprávy (`editedMessages`), jako hlas.
     */
    suspend fun addPollOption(chatId: Long, messageId: Long, text: String, media: PollDraftMedia? = null): Result<Unit>

    /**
     * Odškrtne úkoly [done] a zruší odškrtnutí u [notDone] v seznamu úkolů ([ChatChecklist]).
     * Jen s Premium; nový stav přinese úprava obsahu zprávy (`editedMessages`), jako hlas v anketě.
     */
    suspend fun markChecklistTasks(chatId: Long, messageId: Long, done: List<Int>, notDone: List<Int>): Result<Unit>

    /** Doplní do seznamu úkoly [tasks] ([ChatChecklist.canAddTasks], jen s Premium). */
    suspend fun addChecklistTasks(chatId: Long, messageId: Long, tasks: List<String>): Result<Unit>

    /** Odešle seznam úkolů. Jen s Premium a ne do kanálu ani tajného chatu (viz [ContentAccess.checklists]). */
    suspend fun sendChecklist(
        chatId: Long,
        checklist: ChecklistDraft,
        replyToMessageId: Long?,
        quote: ReplyQuote? = null,
        options: SendOptions = SendOptions(),
    ): Result<ChatMessage>

    /**
     * Uloží upravený seznam úkolů ([ChatChecklist], vlastní zpráva s `canBeEdited`). Úkoly se
     * stávajícím id ([ChecklistDraft.taskIds]) si podrží odškrtnutí. Jen s Premium.
     */
    suspend fun editChecklist(chatId: Long, messageId: Long, checklist: ChecklistDraft): Result<Unit>

    /** Meze nového seznamu úkolů od serveru. */
    suspend fun checklistLimits(): ChecklistLimits

    /**
     * Smaže odpověď z ankety ([PollAnswer.canDelete], id [PollAnswer.id]). Bez odpovědi přijde
     * úprava obsahu zprávy, jako po přidání.
     */
    suspend fun deletePollOption(chatId: Long, messageId: Long, optionId: String): Result<Unit>

    /** Kdo hlasoval pro odpověď s [answerIndex] (v původním pořadí). */
    suspend fun pollVoters(chatId: Long, messageId: Long, answerIndex: Int, offset: Int): Result<PollVotersPage>

    /** Vlastní telefonní číslo jako kontakt — tlačítko bota „sdílet číslo", po potvrzení. */
    suspend fun shareOwnPhone(chatId: Long, replyToMessageId: Long?): Result<ChatMessage>

    /**
     * Co udělat s tlačítkem „přihlásit na web" ([BotButtonKind.LoginUrl]): otevřít rovnou, nebo
     * se napřed zeptat. Chyba = tlačítko se bere jako obyčejný odkaz (tak to chce TDLib).
     */
    suspend fun loginUrlInfo(chatId: Long, messageId: Long, buttonId: Long): Result<LoginUrlPrompt>

    /** Adresa, která uživatele na webu rovnou přihlásí; [allowWriteAccess] = bot mu smí psát. */
    suspend fun loginUrl(chatId: Long, messageId: Long, buttonId: Long, allowWriteAccess: Boolean): Result<String>

    suspend fun pressBotButton(
        chatId: Long,
        messageId: Long,
        row: Int,
        column: Int,
        text: String,
    ): Result<BotAnswer>

    /**
     * Id zpráv, jejichž obsah někdo otevřel — u hlasovky „poslechnuto". Chodí i pro naše
     * odchozí, když si je pustí protějšek.
     */
    fun contentOpenedUpdates(chatId: Long): Flow<Long>

    /** Nahlásí, že uživatel obsah zprávy otevřel (pustil hlasovku). */
    suspend fun openContent(chatId: Long, messageId: Long): Result<Unit>

    /**
     * Ťuknutí na animované emoji (`clickAnimatedEmojiMessage`). V soukromém chatu ho TDLib pošle
     * protějšku, který uvidí tentýž efekt ([emojiInteractions]), a vrátí velkou animaci, která se
     * přehraje kolem emoji: `fileId` `.tgs`, nebo `null`, když emoji vlastní efekt nemá (404)
     * a stačí odezva emoji samotného.
     */
    suspend fun clickAnimatedEmoji(chatId: Long, messageId: Long): Result<Int?>

    /**
     * Protějšek ťukl na animované emoji (`updateAnimatedEmojiMessageClicked`). Přehrát se má, jen
     * když je zpráva vidět, a pak to nahlásit [sendWatchingAnimation].
     */
    fun emojiInteractions(chatId: Long): Flow<EmojiInteraction>

    /** Protějšek uvidí „sleduje animaci" (`chatActionWatchingAnimations`) — jeho efekt jsme viděli. */
    suspend fun sendWatchingAnimation(chatId: Long, emoji: String): Result<Unit>

    /**
     * Požádá server o přepis hlasovky nebo kolečka. Výsledek nevrací — přijde úpravou obsahu
     * zprávy ([editedMessages]): napřed [SpeechTranscript.Pending], pak text nebo chyba.
     * Selhání tady znamená, že server přepis vůbec nepřijal (Premium, zpráva to neumí).
     */
    suspend fun recognizeSpeech(chatId: Long, messageId: Long): Result<Unit>

    /**
     * Přepíše zvukový soubor [path], který zpráva ještě není (`recognizeSpeechInFile`, TDLib
     * 1.8.70) — náhled vlastní hlasovky před odesláním. Soubor musí být Ogg/Opus do
     * [SPEECH_FILE_MAX_BYTES]; Premium a zkušební přepisy platí jako u [recognizeSpeech].
     * Rozpracovaný text chodí do [onPartial], hotový vrátí volání. Ne v tajném chatu.
     */
    suspend fun recognizeSpeechInFile(path: String, onPartial: (String) -> Unit = {}): Result<String> =
        Result.failure(UnsupportedOperationException())

    /**
     * Nejpravděpodobnější jazyky řeči v hlasovkách chatu [chatId] (`getSpeechRecognitionLanguages`,
     * TDLib 1.8.70): 1–3 IETF tagy („cs-CZ"), od nejpravděpodobnějšího. Pro přepis v telefonu,
     * který jinak předpokládá jazyk aplikace.
     */
    suspend fun speechLanguages(chatId: Long): Result<List<String>> = Result.failure(UnsupportedOperationException())

    /** Reakce a počty příspěvku, které se u zprávy změnily. Klíč je `messageId`. */
    fun interactionUpdates(chatId: Long): Flow<MessageInteractions>

    /**
     * Počty nepřečtených zmínek a reakcí v chatu, živě. Na tlačítka „@" a „❤" nad tlačítkem dolů.
     */
    fun unreadMarks(chatId: Long): Flow<UnreadMarks>

    /**
     * Změny příznaku nepřečtených reakcí a hlasů u zpráv ([ChatMessage.hasUnreadReactions],
     * [ChatMessage.hasUnreadPollVotes]).
     */
    fun unreadMarkChanges(chatId: Long): Flow<UnreadMarkChange>

    /**
     * Nejstarší nepřečtená zmínka nebo zpráva s nepřečtenou reakcí; `null`, když žádná není.
     * Skáče se od nejstarší, jako u nepřečtených zpráv: přečtení skokem ji odebere a další
     * ťuknutí vede na následující.
     */
    suspend fun oldestUnreadMark(chatId: Long, kind: UnreadMarkKind): Result<Long?>

    /** Označí všechny zmínky, nebo všechny reakce v chatu za přečtené. */
    suspend fun readAllMarks(chatId: Long, kind: UnreadMarkKind): Result<Unit>

    /**
     * Nepřečtené zmínky uživatele a odpovědi na jeho zprávy (`SearchMessagesFilterUnreadMention`),
     * od NEJNOVĚJŠÍ, nejvýš [limit]. Nečte je (přečtení hlásí až otevřená konverzace).
     */
    suspend fun unreadMentions(chatId: Long, limit: Int): Result<List<ChatMessage>> = Result.success(emptyList())

    /**
     * Přidá nebo odebere reakci. TDLib má na to dvě samostatná volání, protože „přepnutí"
     * na jeho úrovni neexistuje — stav si musí pamatovat klient.
     */
    suspend fun setReaction(
        chatId: Long,
        messageId: Long,
        emoji: String,
        add: Boolean,
    ): Result<Unit>

    /** Emoji nabízená u téhle zprávy. Liší se chat od chatu — kanály si sadu omezují. */
    suspend fun availableReactions(chatId: Long, messageId: Long): Result<ReactionChoices>

    /**
     * Vymaže seznam nedávno použitých reakcí. Je v cloudu, takže zmizí na všech zařízeních
     * účtu; nejčastější reakce (pořadí rychlého řádku) drží server zvlášť a ty zůstanou.
     */
    suspend fun clearRecentReactions(): Result<Unit> = Result.success(Unit)

    /**
     * Kdo na zprávu reagoval a čím, od nejnovější reakce.
     *
     * Vrací **jednu stránku** (nejvýš [REACTION_DETAIL_LIMIT] řádků). U příspěvku s tisíci
     * reakcemi seznam nikdo neprojde a stránkovat ho by znamenalo držet offset ve stavu sheetu;
     * až to bude potřeba, přibude sem parametr.
     */
    /** Kdo a čím reagoval; [reaction] zúží výsledek na jednu reakci (filtruje server). */
    suspend fun reactionDetails(chatId: Long, messageId: Long, reaction: String? = null): Result<List<ReactionDetail>>

    /**
     * Co smí správce s cizími reakcemi u zprávy (`messageProperties.canDeleteReactions`,
     * `canReportReactions`). Nezjištěno = nic.
     */
    suspend fun reactionModeration(chatId: Long, messageId: Long): ReactionModeration = ReactionModeration()

    /** Smaže všechny reakce odesílatele [senderId] u zprávy (`deleteMessageReactionsFromSender`). */
    suspend fun deleteReactionsFrom(chatId: Long, messageId: Long, senderId: Long): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /** Nahlásí reakce odesílatele [senderId] u zprávy moderátorům (`reportMessageReactions`). */
    suspend fun reportReactionsFrom(chatId: Long, messageId: Long, senderId: Long): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Podrobnosti o zprávě pro sheet „Informace" — viz [MessageInfo].
     *
     * Dílčí dotazy (odkaz, zhlédnutí, čas přečtení) se ptají **současně** a selhání kteréhokoli
     * z nich sheet nezahodí: chybějící údaj se prostě nevypíše. Celé volání selže jen tehdy,
     * když se nepodaří načíst ani samotnou zprávu.
     */
    suspend fun messageInfo(chatId: Long, messageId: Long): Result<MessageInfo>

    /**
     * Co se dá s konkrétní zprávou udělat.
     *
     * Ptá se **až při otevření nabídky**, ne při načtení historie. TDLib tyhle příznaky ve zprávě
     * neposílá — jsou za samostatným `getMessageProperties`, takže načítat je dopředu by znamenalo
     * jeden dotaz na každou zprávu v historii kvůli nabídce, kterou uživatel skoro nikdy neotevře.
     */
    suspend fun messageActions(chatId: Long, messageId: Long): Result<MessageActions>

    /**
     * Přepošle zprávy do jiného chatu.
     *
     * [messageIds] musí být **vzestupně** — tak to TDLib vyžaduje; album se přeposílá celé, takže
     * v cíli zůstane albem. Přeposlané zprávy dorazí do cílového chatu updaty jako každé jiné.
     */
    suspend fun forward(
        fromChatId: Long,
        messageIds: List<Long>,
        toChatId: Long,
        options: ForwardOptions = ForwardOptions(),
    ): Result<Unit>

    /**
     * Odpověď v chatu [chatId] míří na zprávu z JINÉHO chatu ([reply]); `null` ji zruší.
     *
     * Všechna odeslání (text, média, anketa…) i koncept berou odpověď jako id zprávy a to by
     * bez chatu ukazovalo do [chatId]. Tady se jedno id označí za zprávu jinde: odeslání s tímhle
     * id pak odejde jako `InputMessageReplyToExternalMessage`, jiné id jako obyčejná odpověď.
     */
    fun setExternalReply(chatId: Long, reply: ExternalReplyTarget?) {}

    /**
     * Pošle příběh [storyId] autora [posterChatId] do chatu [toChatId] jako zprávu
     * (`InputMessageStory`) — příjemce ho otevře ťuknutím. Smí jen příběh s
     * [MessageMedia.Story.canBeForwarded].
     */
    suspend fun sendStory(toChatId: Long, posterChatId: Long, storyId: Int, options: SendOptions = SendOptions()): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Co přeposílané zprávy dovolí: jestli jdou poslat jako kopie bez odesílatele a jestli
     * nesou popisek, který by šlo vynechat. Když se to zjistit nepodaří, nedovolí nic — volba,
     * po které přijde chyba, je horší než volba, která tam není.
     */
    suspend fun forwardCapabilities(chatId: Long, messageIds: List<Long>): ForwardCapabilities

    /**
     * Smaže zprávy.
     *
     * [revoke] rozhoduje, jestli zmizí i protějšku. Není to volba klienta — co je povolené, říká
     * [MessageActions]; ve skupinách a kanálech je `revoke` vždycky `true`.
     */
    suspend fun deleteMessages(chatId: Long, messageIds: List<Long>, revoke: Boolean): Result<Unit>

    /** Smaže přijatý dárek ([MessageMedia.Gift.deletableGiftId], `deleteGift`). */
    suspend fun deleteGift(receivedGiftId: String): Result<Unit> = Result.failure(UnsupportedOperationException())

    /**
     * Co smí správce supergroupy při smazání [messageIds] udělat s jejich autorem navíc
     * ([senderModerationRights]). `null` = nic: zprávy od víc lidí nebo vlastní, soukromý chat,
     * kanál, základní skupina, chybějící práva.
     */
    suspend fun senderModeration(chatId: Long, messageIds: List<Long>): Result<SenderModeration?>

    /**
     * Smaže cizí zprávy a s jejich autorem udělá, co si správce zaškrtl. Pořadí: napřed
     * nahlášení (zprávy musí ještě existovat), pak smazání jeho nedávných reakcí, vyhození,
     * nakonec mazání — buď všeho od autora, nebo jen [messageIds]. Selhání jednoho kroku další nezastaví; vrátí se první chyba.
     */
    suspend fun deleteAsModerator(
        chatId: Long,
        messageIds: List<Long>,
        userId: Long,
        choice: ModerationChoice,
    ): Result<Unit>

    /**
     * Pošle znovu zprávy, které neodešly ([SendState.Failed] s [SendFailure.canRetry]).
     *
     * **Neodeslaná zpráva se nahradí novou, s jiným id**: TDLib starou smaže (`deletedMessages`)
     * a novou ohlásí jako novou zprávu ve stavu odesílání (`newMessages`), takže obrazovka se
     * srovná sama z updatů. Album se posílá celé najednou, jinak by se rozpadlo na jednotlivé
     * zprávy.
     */
    suspend fun resend(chatId: Long, messageIds: List<Long>): Result<Unit>

    /**
     * Všechny připnuté zprávy chatu, od nejnovější.
     *
     * Nese i to, jestli je smí uživatel odepnout — právo připínat je v chatu jedno pro všechny
     * zprávy, takže se zjišťuje jednou, ne dotazem na každou.
     */
    suspend fun pinnedMessages(chatId: Long): Result<PinnedMessages>

    /** Odepne zprávu. Potvrzení dorazí přes [pinnedMessageChanges]. */
    suspend fun unpin(chatId: Long, messageId: Long): Result<Unit>

    /**
     * Odepne všechny připnuté zprávy — v tématu skupiny jen ty z tématu
     * (`unpinAllForumTopicMessages`), jinak celého chatu (`unpinAllChatMessages`). Potvrzení
     * dorazí přes [pinnedMessageChanges].
     */
    suspend fun unpinAll(chatId: Long): Result<Unit>

    /**
     * Připne zprávu. Potvrzení dorazí přes [pinnedMessageChanges].
     *
     * [notify] upozorní členy skupiny nebo odběratele kanálu. [onlyForSelf] dává smysl jen
     * v soukromém chatu — jinde server připíná vždycky všem.
     *
     * Výchozí hodnoty (tiše, pro všechny) jsou pro „Vrátit" po odepnutí: to je oprava omylu,
     * ne nové oznámení.
     */
    suspend fun pin(
        chatId: Long,
        messageId: Long,
        notify: Boolean = false,
        onlyForSelf: Boolean = false,
    ): Result<Unit>

    /**
     * Ohlásí, že se v chatu něco připnulo nebo odepnulo.
     *
     * Nenese novou připnutou zprávu, jen signál — odepnutí nejnovější znamená, že nejnovější je
     * teď jiná, a tu zná jen TDLib. Volající si seznam znovu přečte přes [pinnedMessages].
     */
    fun pinnedMessageChanges(chatId: Long): Flow<Unit>

    /**
     * Zprávy s fotkou nebo videem kolem [messageId] (včetně ní), od nejstarší. Pro listování v prohlížeči.
     *
     * [older] a [newer] jsou horní meze — na začátku a konci chatu jich přijde míň. Konec se
     * pozná podle toho, že daným směrem nepřibyla žádná nová zpráva.
     */
    suspend fun visualMedia(chatId: Long, messageId: Long, older: Int, newer: Int): Result<List<ChatMessage>>

    /** Kolikátá fotka v chatu je [messageId] a kolik jich je celkem, nebo `null`, když to server neví. */
    suspend fun visualMediaPosition(chatId: Long, messageId: Long): Result<PhotoPosition?>

    /** Jedna konkrétní zpráva. Pro doplnění citace, která není v načtené historii. */
    /**
     * Stránka sdíleného obsahu od nejnovější dozadu.
     *
     * [fromMessageId] `0` začíná u nejnovější, jinak se pokračuje od poslední načtené (ta sama
     * ve výsledku není). Konec se pozná prázdnou stránkou. [query] zúží výsledky na zprávy,
     * v jejichž textu, popisku, názvu souboru nebo skladby slovo je — hledá server.
     *
     * Záporný [offset] vrátí [fromMessageId] SAMOTNOU a nad ní až tolik NOVĚJŠÍCH — okno kolem
     * zprávy, na kterou se skáče rychlým rolováním, a dotahování k novějším.
     */
    suspend fun sharedMedia(
        chatId: Long,
        kind: SharedMediaKind,
        fromMessageId: Long = 0,
        query: String = "",
        offset: Int = 0,
    ): Result<SharedMediaPage>

    /**
     * Řídké pozice sdíleného obsahu (`getChatSparseMessagePositions`): kolik ho je a u vybraných
     * zpráv, kolikátá od nejnovější je a kdy přišla. Pro rychlé rolování — podle nich se ukazuje
     * datum pod prstem a skáče se, aniž by se celá historie načetla.
     */
    suspend fun sharedMediaPositions(chatId: Long, kind: SharedMediaKind): Result<SharedMediaPositions>

    /**
     * Fotky a videa ze VŠECH chatů (hlavní seznam i archiv), od nejnovějších (`searchMessages`
     * s filtrem fotek a videí a prázdným dotazem) — pro galerii přes všechny chaty. [offset]
     * prázdný = od nejnovější, jinak [GalleryPage.nextOffset] předchozí stránky. Tajné chaty
     * hledání nepokrývá a mizející média se vynechají (jako ve sdílených médiích).
     */
    suspend fun galleryMedia(offset: String = ""): Result<GalleryPage> = Result.failure(UnsupportedOperationException())

    /** Počty pro všechny druhy naráz; profil podle nich schová prázdné řádky. */
    suspend fun sharedMediaCounts(chatId: Long): Result<SharedMediaCounts>

    /**
     * Zprávy druhu [kind] (výchozí fotky a videa) po dnech, od nejnovějšího dne
     * (`getChatMessageCalendar`) — pro kalendář ve sdílených médiích a v konverzaci. [fromMessageId]
     * `0` začíná u nejnovější zprávy, jinak se pokračuje od [MediaCalendarPage.nextFromMessageId].
     * Poslední den stránky bývá neúplný a na další stránce se objeví znovu; skládá je
     * [mergeCalendarDays]. Všechny zprávy bez rozdílu TDLib po dnech nevydá (filtr „prázdný"
     * odmítne: „The filter is not supported") — na ty je [messageCountsByDay].
     */
    suspend fun mediaCalendar(
        chatId: Long,
        fromMessageId: Long = 0,
        kind: SharedMediaKind = SharedMediaKind.Media,
    ): Result<MediaCalendarPage>

    /**
     * Zprávy po dnech pro kalendář konverzace: projde historii od [fromMessageId] (`0` = od
     * nejnovější) ke starším, nejvýš [maxMessages] zpráv. [onlyLocal] = jen to, co má TDLib
     * v lokální databázi — rychle a bez dotazů na server, ale jen tak daleko, kam uživatel kdy
     * dočetl; jinak se starší stahují ze serveru. Proč ne odhad z čísel zpráv ani kalendář od
     * TDLib, viz `docs/poznatky/konverzace-pohyb.md`, „Kalendář zpráv".
     */
    suspend fun messageCountsByDay(
        chatId: Long,
        fromMessageId: Long,
        onlyLocal: Boolean,
        maxMessages: Int,
        zone: TimeZone,
        /**
         * Započítat i [fromMessageId] — začíná-li se jinde než na konci předchozího úseku (ostrůvek
         * od zprávy, na které konverzace stojí).
         */
        includeFrom: Boolean = false,
    ): Result<HistoryCounts> = Result.failure(UnsupportedOperationException())

    /**
     * Zprávy pro statistiku chatu: projde historii jako [messageCountsByDay] (od [fromMessageId],
     * `0` = od nejnovější, ke starším, nejvýš [maxMessages] zpráv, [onlyLocal] = jen lokální
     * databáze TDLib), jen místo počtů po dnech vrátí otisk každé zprávy ([MessageStat]).
     * Zpráva [fromMessageId] sama ve výsledku není — je spočtená z předchozího úseku.
     */
    suspend fun messageStats(
        chatId: Long,
        fromMessageId: Long,
        onlyLocal: Boolean,
        maxMessages: Int,
    ): Result<MessageStatsPage> = Result.failure(UnsupportedOperationException())

    /**
     * Polohy a místa v chatu (i živé) pro „Místa v chatu": průchod historií jako [messageStats],
     * jen vrátí zprávy s polohou. TDLib filtr hledání na polohy nemá.
     */
    suspend fun chatLocations(
        chatId: Long,
        fromMessageId: Long,
        onlyLocal: Boolean,
        maxMessages: Int,
    ): Result<ChatLocationsPage> = Result.failure(UnsupportedOperationException())

    suspend fun message(chatId: Long, messageId: Long): Result<ChatMessage>

    /**
     * Živé polohy, které v chatu někdo sdílí — vlastní i cizí, nejvýš jedna zpráva na člověka
     * (`searchChatRecentLocationMessages`). Čte se jednou při otevření chatu kvůli docku nad
     * konverzací; další přijdou jako nové zprávy. Jestli se ještě sdílí, rozhoduje volající
     * podle [MessageMedia.Location.liveUntil] — TDLib vrací i polohy, které už skončily.
     */
    suspend fun recentLiveLocations(chatId: Long): Result<List<ChatMessage>> = Result.success(emptyList())

    /**
     * Zpráva s CELÝM článkem. Dlouhý článek (`MessageRichMessage`) posílá TDLib useknutý
     * ([Article.isPartial]); tohle ho dočte ze serveru a další převody téže zprávy už ho dávají
     * celý. U jiné zprávy je to totéž co [message].
     */
    suspend fun fullArticle(chatId: Long, messageId: Long): Result<ChatMessage> = message(chatId, messageId)

    /**
     * Příběh podle autora a id — pro odpověď na příběh a odkaz `t.me/jméno/s/N`, kde zpráva
     * se sdíleným příběhem není. Příběh, který už není, má [MessageMedia.Story.isAvailable]
     * `false`; selhání se nevrací, výsledek se jen řekne jinak.
     */
    suspend fun story(posterChatId: Long, storyId: Int): MessageMedia.Story

    /**
     * Jak je na tom tenhle účet se soutěží ze zprávy [messageId]: účastní se, může se zapojit,
     * vyhrál… (`getGiveawayInfo`). Dotaz na server — volá ho až sheet podrobností.
     */
    suspend fun giveawayStatus(chatId: Long, messageId: Long): Result<GiveawayStatus> =
        Result.failure(UnsupportedOperationException())

    /**
     * Skladby v chatu hned před [messageId] a hned za ní — playlist hudby, který musí jít dál
     * i bez otevřené konverzace (přehrávání na pozadí, další skladba z notifikace).
     */
    suspend fun musicNeighbors(chatId: Long, messageId: Long): Result<MusicNeighbors>

    /**
     * Odešle zprávu a **okamžitě vrátí její rozepsanou podobu**.
     *
     * TDLib vrací zprávu hned, s dočasným id a stavem [SendState.Sending]; skutečné id přijde
     * až potvrzením v [sentMessageUpdates]. Díky tomu se dá bublina zobrazit bez čekání na server.
     *
     * [replyToMessageId] je `null` u běžné zprávy, [quote] je úryvek citované zprávy (jen
     * s [replyToMessageId]). [linkPreview] je volba odesílatele pro náhled odkazu; `null` nechá
     * rozhodnout server. [formats] je ruční formátování z pole (tučné, citace…); odkazy a zmínky
     * se dohledají v textu samy.
     */
    suspend fun send(
        chatId: Long,
        text: String,
        replyToMessageId: Long?,
        linkPreview: LinkPreviewOptions? = null,
        quote: ReplyQuote? = null,
        options: SendOptions = SendOptions(),
        mentions: List<NameMention> = emptyList(),
        formats: List<FormatSpan> = emptyList(),
    ): Result<ChatMessage>

    /**
     * Efekty, se kterými jde zprávu poslat, v pořadí od serveru ([ids] z
     * [ChatRepository.availableEffectIds]). Prémiové vynechá, když účet Premium nemá — odeslání
     * by skončilo chybou. Efekt, který server nevydá, vypadne.
     */
    suspend fun sendableEffects(ids: List<Long>): List<MessageEffect>

    /**
     * Po kolika sekundách se nové zprávy chatu samy mažou; 0 = nemažou. Živé přes
     * `UpdateChatMessageAutoDeleteTime` — mění se i z jiného zařízení nebo od protějšku.
     */
    fun autoDeleteTime(chatId: Long): Flow<Int>

    /**
     * Má chat naplánované zprávy? Živé — `UpdateChatHasScheduledMessages` přijde i tehdy, když
     * naplánovaná zpráva odejde nebo se naplánuje z jiného zařízení.
     */
    fun hasScheduledMessages(chatId: Long): Flow<Boolean>

    /**
     * Id toho, kým se do chatu právě píše (`Chat.messageSenderId`, konvence [SenderInfo.id]);
     * `null` = odesílatele tu měnit nejde. Živé přes `UpdateChatMessageSender` — mění se
     * i z jiného zařízení.
     */
    fun messageSender(chatId: Long): Flow<Long?>

    /** Kým jde do chatu psát (`getChatAvailableMessageSenders`), v pořadí od serveru. */
    suspend fun availableMessageSenders(chatId: Long): Result<List<MessageSenderOption>>

    /** Vybere, kým se do chatu bude psát (`setChatMessageSender`); [senderId] jako v [messageSender]. */
    suspend fun setMessageSender(chatId: Long, senderId: Long): Result<Unit>

    /**
     * Co bot o sobě říká v prázdném chatu („Co tento bot umí?"). `null`, když chat není
     * soukromý chat s botem — podle toho obrazovka pozná, že má nabízet tlačítko Start.
     */
    suspend fun botIntro(chatId: Long): Result<BotIntro?>

    /**
     * Úvodní stránka firemního účtu (Telegram Business, `businessInfo.startPage`) pro prázdný
     * chat; `null` u chatu, který ji nemá.
     */
    suspend fun businessIntro(chatId: Long): Result<BusinessIntro?> = Result.success(null)

    /**
     * Spustí bota (`sendBotStartMessage`) — v chatu se objeví „/start" a bot dostane [parameter]
     * (prázdný bez odkazu). Jako ostatní odesílání vrací rozepsanou zprávu hned.
     */
    suspend fun startBot(chatId: Long, parameter: String): Result<ChatMessage>

    /** Naplánované zprávy chatu, od nejdřív odcházející. */
    suspend fun scheduledMessages(chatId: Long): Result<List<ChatMessage>>

    /** Změní, kdy naplánovaná zpráva odejde; `null` = odeslat hned. */
    suspend fun reschedule(chatId: Long, messageId: Long, schedule: MessageSchedule?): Result<Unit>

    /**
     * Odkazy v [text] a náhled, jak by ho server připojil — k odkazu [url], je-li mezi nimi,
     * jinak k prvnímu.
     *
     * **Na síť se jde, jen když text odkaz opravdu obsahuje** (lokální `getTextEntities`).
     * `getLinkPreview` TDLib dokumentuje „do not call this function too often" a na text bez
     * odkazu vrací 404 — volat ho při psaní na každou pauzu by byl dotaz za nic.
     */
    suspend fun linkPreview(text: String, url: String? = null): Result<TextLinkPreview>

    /**
     * Hodí kostkou (nebo šipkami, míčem, automatem — podle [emoji] z [ChatRepository.diceEmojis]).
     * Výsledek určí server; rozepsaná zpráva ho ještě nemá a točí se úvodní animace.
     */
    suspend fun sendDice(
        chatId: Long,
        emoji: String,
        replyToMessageId: Long?,
        quote: ReplyQuote? = null,
    ): Result<ChatMessage>

    /**
     * Odešle samolepku. Stejně jako [send] vrací rozepsanou zprávu okamžitě.
     *
     * Samolepka se zároveň zařadí mezi nedávné, aby byla ve výběru příště nahoře. [options]
     * přichází z nabídky u podržené samolepky (bez zvuku, naplánovat).
     */
    suspend fun sendSticker(
        chatId: Long,
        sticker: StickerItem,
        replyToMessageId: Long?,
        quote: ReplyQuote? = null,
        options: SendOptions = SendOptions(),
    ): Result<ChatMessage>

    /**
     * Odešle GIF (z klávesnice) jako animaci, ne jako fotku — z fotky by zbyl první snímek.
     * Skutečný GIF převede na MP4 server sám. Vrací rozepsanou zprávu hned jako [send].
     */
    suspend fun sendAnimation(
        chatId: Long,
        animation: OutgoingAnimation,
        replyToMessageId: Long?,
        quote: ReplyQuote? = null,
    ): Result<ChatMessage>

    /**
     * Karta kontaktu, jak by odešla: jméno a číslo uživatele [userId] (lokální `getUser`).
     * Číslo je prázdné, když ho uživatel skrývá — takový kontakt poslat nejde.
     */
    suspend fun contactCard(userId: Long): Result<MessageMedia.Contact>

    /**
     * Přidá kontakt sdílený zprávou [messageId] do adresáře účtu — se jménem a číslem z karty,
     * ne z účtu (odesílatel ho mohl pojmenovat po svém). Vrací id přidaného uživatele.
     * Svoje číslo protějšku nesdílí; to je samostatné rozhodnutí o soukromí.
     */
    suspend fun addSharedContact(chatId: Long, messageId: Long): Result<Long>

    /**
     * Nastaví vlastní datum narození na to, které protějšek navrhl zprávou [messageId]
     * (`MessageSuggestBirthdate`). Kdo datum uvidí, řídí dál soukromí účtu.
     */
    suspend fun acceptSuggestedBirthdate(chatId: Long, messageId: Long): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /** Skladba [audioFileId] se poslouchala [durationSeconds] vteřin (`listenToAudio`). */
    suspend fun listenToAudio(audioFileId: Int, durationSeconds: Int): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Odpoví na žádost protějšku o vypnutí ochrany obsahu ([approve] = povolit), zpráva
     * [messageId] je ta žádost (`processChatHasProtectedContentDisableRequest`).
     */
    /**
     * Zablokuje původního odesílatele zprávy [messageId] v chatu Odpovědi
     * (`blockMessageSenderFromReplies`); volitelně smaže zprávu, všechny jeho zprávy, nahlásí spam.
     */
    suspend fun blockFromReplies(messageId: Long, deleteMessage: Boolean, deleteAll: Boolean, reportSpam: Boolean): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Je [head] (prvních až sto řádků souboru) export chatu z jiné aplikace (`getMessageFileType`)?
     * `null` = není, nebo ho Telegram nezná.
     */
    suspend fun chatExportKind(head: String): Result<ChatExportKind?> = Result.success(null)

    /**
     * Věta, kterou má uživatel před importem do chatu [chatId] potvrdit (`getMessageImportConfirmationText`).
     * Selže i tam, kam export druhu [kind] nepatří: soukromý jen do soukromého chatu, skupinový do skupiny.
     */
    suspend fun importConfirmation(chatId: Long, kind: ChatExportKind): Result<String> = Result.failure(UnsupportedOperationException())

    /**
     * Naimportuje zprávy ze souboru [messageFile] (s přílohami [attachedFiles], párovanými podle
     * jména souboru) do chatu [chatId] (`importMessages`). Hotovo = server import převzal.
     */
    suspend fun importMessages(chatId: Long, messageFile: String, attachedFiles: List<String>): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    suspend fun answerProtectionDisableRequest(chatId: Long, messageId: Long, approve: Boolean): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Nastaví jako vlastní profilovku fotku, kterou protějšek navrhl zprávou [messageId]
     * (`MessageSuggestProfilePhoto`). Fotka se stáhne a nahraje znovu — je to cizí soubor.
     */
    suspend fun acceptSuggestedPhoto(chatId: Long, messageId: Long): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Pošle kontakt [userId] (`InputMessageContact`): jméno a číslo z účtu, s id uživatele, takže
     * u příjemce jde rovnou „Napsat zprávu". Vrací rozepsanou zprávu hned jako [send].
     */
    suspend fun sendContact(
        chatId: Long,
        userId: Long,
        replyToMessageId: Long?,
        quote: ReplyQuote?,
    ): Result<ChatMessage>

    /**
     * Odešle polohu, nebo místo s názvem a adresou (`InputMessageVenue`), když [place] název má.
     * Holá poloha („Moje poloha") jde jako `InputMessageLocation`. Vrací rozepsanou zprávu hned
     * jako [send].
     */
    suspend fun sendLocation(
        chatId: Long,
        place: Place,
        replyToMessageId: Long?,
        quote: ReplyQuote? = null,
    ): Result<ChatMessage>

    /**
     * Začne sdílet živou polohu: zpráva s [fix] na [livePeriod] sekund (nebo [LIVE_FOREVER]).
     * Další polohy do ní posílá [LiveLocationRepository] — zpráva se tím objeví v jeho seznamu
     * aktivních. Vrací rozepsanou zprávu hned jako [send].
     */
    suspend fun sendLiveLocation(
        chatId: Long,
        fix: LiveFix,
        livePeriod: Int,
        replyToMessageId: Long?,
        quote: ReplyQuote? = null,
    ): Result<ChatMessage>

    /**
     * Odešle GIF z výběru — soubor, který na serveru už je, takže se nic nenahrává. GIF se
     * zároveň zařadí na začátek uložených, jako samolepka mezi nedávné. [options] jako
     * u [sendSticker].
     */
    suspend fun sendGif(
        chatId: Long,
        gif: GifItem,
        replyToMessageId: Long?,
        quote: ReplyQuote? = null,
        options: SendOptions = SendOptions(),
    ): Result<ChatMessage>

    /**
     * Inline bot podle jména z pole (`@gif`), nebo `null`, když takový účet botem není.
     *
     * Jestli bot inline dotazy UMÍ, se tu nezjistí — TDLib 15 příznak `is_inline` v `userTypeBot`
     * nenese. Pozná se to až odpovědí na dotaz ([inlineResults] selže).
     */
    suspend fun inlineBot(username: String): Result<InlineBotInfo?>

    /**
     * Jedna stránka výsledků inline dotazu. [offset] je [InlineResultsPage.nextOffset] předchozí
     * stránky, na začátku prázdný. [chatId] chce bot vědět, kam se píše; [location] jen botům,
     * kteří o ni stojí ([InlineBotInfo.needLocation]).
     */
    suspend fun inlineResults(
        botUserId: Long,
        chatId: Long,
        query: String,
        offset: String,
        location: GeoPoint?,
    ): Result<InlineResultsPage>

    /**
     * Odešle výsledek inline dotazu (`sendInlineQueryResultMessage`). Obsah zprávy si připravil
     * bot a u zprávy bude „přes @bot". Jako ostatní odesílání vrací rozepsanou zprávu hned.
     */
    suspend fun sendInlineResult(
        chatId: Long,
        queryId: Long,
        resultId: String,
        replyToMessageId: Long?,
        quote: ReplyQuote? = null,
    ): Result<ChatMessage>

    /**
     * Odešle přílohy z disku zařízení, s popiskem. Jedna příloha jde jako obyčejná zpráva, víc jako
     * **album** (`sendMessageAlbum`, 2–10) — Telegram víc příloh v jedné zprávě nenese.
     *
     * Stejně jako [send] vrací rozepsané zprávy okamžitě; nahrávání běží na pozadí a jeho průběh
     * hlásí [FileRepository.uploadProgress]. [caption] patří první příloze, jak to dělá Telegram;
     * prázdný popisek se nepošle.
     */
    /**
     * Odešle nahranou hlasovku. [waveform] je už zabalený (5 bitů na hodnotu), [path] Ogg/Opus
     * nebo M4A. Jako ostatní odesílání vrací rozepsanou zprávu hned.
     */
    suspend fun sendVoiceNote(
        chatId: Long,
        path: String,
        durationSeconds: Int,
        waveform: ByteArray,
        replyToMessageId: Long?,
        quote: ReplyQuote? = null,
        options: SendOptions = SendOptions(),
        /** Soubor nahraný už během nahrávání ([LiveUploads]); `null` = posílá se [path]. */
        uploadedFileId: Int? = null,
    ): Result<ChatMessage>

    /**
     * Odešle nahrané video kolečko. Soubor musí být ČTVERCOVÉ MP4 (strana [OutgoingVideoNote.length]);
     * klienti ho kreslí do kruhu a neobdélníkové by každý ořízl jinak. Vrací rozepsanou zprávu hned.
     */
    suspend fun sendVideoNote(
        chatId: Long,
        videoNote: OutgoingVideoNote,
        replyToMessageId: Long?,
        quote: ReplyQuote? = null,
        options: SendOptions = SendOptions(),
    ): Result<ChatMessage>

    suspend fun sendAttachments(
        chatId: Long,
        attachments: List<OutgoingAttachment>,
        caption: String,
        replyToMessageId: Long?,
        quote: ReplyQuote? = null,
        options: SendOptions = SendOptions(),
        mentions: List<NameMention> = emptyList(),
        formats: List<FormatSpan> = emptyList(),
    ): Result<List<ChatMessage>>

    /**
     * Soubory, které uživatel nedávno poslal kamkoli (`searchOutgoingDocumentMessages`), od
     * nejnovějšího; tentýž soubor poslaný víckrát jen jednou. [query] hledá v názvu a popisku.
     */
    suspend fun recentFiles(query: String = ""): Result<List<RecentFile>>

    /**
     * Pošle už nahrané soubory znovu ([RecentFile.fileId], `InputFileId`) — bez nového nahrávání
     * a bez kopie na disku. Víc souborů jde albem (2–10).
     */
    suspend fun sendFiles(
        chatId: Long,
        fileIds: List<Int>,
        replyToMessageId: Long?,
        quote: ReplyQuote? = null,
        options: SendOptions = SendOptions(),
    ): Result<List<ChatMessage>>

    /**
     * Nahradí text odeslané zprávy.
     *
     * Výsledek se do konverzace dostane updatem (`editedMessages`), stejně jako cizí úpravy —
     * návratová hodnota se proto nevrací. Entity se dohledávají jako při odeslání.
     *
     * [linkPreview] je volba náhledu upravené zprávy, jak ji úprava převzala z původní
     * ([ChatMessage.linkPreviewOptions]) a případně změnila; `null` = výchozí volba serveru.
     * [formats] je ruční formátování, jak ho úprava převzala ([composedFormatsOf]) a změnila.
     */
    suspend fun editText(
        chatId: Long,
        messageId: Long,
        text: String,
        linkPreview: LinkPreviewOptions?,
        formats: List<FormatSpan> = emptyList(),
    ): Result<Unit>

    /**
     * Upraví popisek přílohy. Je to JINÉ volání než [editText] — úprava textu by popisek nezměnila
     * a naopak.
     *
     * Prázdný [caption] popisek odebere; to je v Telegramu platná úprava, na rozdíl od prázdného
     * textu zprávy.
     */
    suspend fun editCaption(
        chatId: Long,
        messageId: Long,
        caption: String,
        formats: List<FormatSpan> = emptyList(),
    ): Result<Unit>

    /**
     * Vymění přílohu zprávy za [replacement] a s ní uloží popisek (`editMessageMedia`) — popisek
     * je součást nového obsahu, prázdný ho odebere. Jen u zprávy s [MessageActions.canEditMedia].
     */
    suspend fun editMedia(
        chatId: Long,
        messageId: Long,
        replacement: MediaReplacement,
        caption: String,
        formats: List<FormatSpan> = emptyList(),
    ): Result<Unit>

    /**
     * Potvrzení nebo selhání odeslané zprávy.
     *
     * Nese **staré i nové id**: TDLib po potvrzení zprávě id změní, takže ji nestačí aktualizovat,
     * musí se v seznamu nahradit.
     */
    fun sentMessageUpdates(chatId: Long): Flow<SentMessageUpdate>

    /** Posun ukazatele „protějšek přečetl až sem". */
    fun readOutboxUpdates(chatId: Long): Flow<Long>

    /**
     * Kde ukazatel „protějšek přečetl až sem" stojí TEĎ — jen ten, bez zbytku [chatInfo].
     *
     * Konverzace ho potřebuje dřív, než se vykreslí první zprávy: [chatInfo] se skládá z řady
     * dotazů za sebou (téma, práva, supergroup, hovory) a historie z lokální databáze ho
     * předběhne. Do té doby by každá odchozí zpráva dostala fajfku „odesláno", která by se po
     * příchodu ukazatele u všech kromě poslední animovaně sbalila a seznam by poskočil.
     */
    suspend fun lastReadOutboxMessageId(chatId: Long): Result<Long> =
        Result.failure(UnsupportedOperationException())

    /**
     * Dostupnost protějšku, jak se mění.
     *
     * Samostatný flow, ne pole v [ChatInfo]: hlavička se skládá jednou, ale „naposledy viděn"
     * se mění nezávisle na všem ostatním. U skupin a kanálů nevydá nic.
     */
    fun presenceUpdates(chatId: Long): Flow<Presence>

    /**
     * Ohlásí protějšku, že píšeme, nebo že jsme přestali.
     *
     * Server činnost sám zhasne zhruba po šesti vteřinách, takže při souvislém psaní se musí
     * opakovat — o to se stará volající. Selhání se jen zaloguje: kvůli „píše…" nemá smysl
     * uživatele obtěžovat chybou.
     */
    suspend fun sendTyping(chatId: Long, typing: Boolean): Result<Unit>

    /** Označí zprávy za přečtené. Bez tohohle zůstane odznak nepřečtených viset napořád. */
    suspend fun markRead(chatId: Long, messageIds: List<Long>): Result<Unit>

    /**
     * Totéž co [markRead], jen ve vlákně komentářů. Server přečtení vlákna vede zvlášť a posune
     * ho jen se zdrojem `MessageSourceMessageThreadHistory` — jinak by se příště skákalo na
     * tentýž „první nepřečtený" komentář znovu.
     */
    suspend fun markThreadRead(chatId: Long, messageIds: List<Long>): Result<Unit> = markRead(chatId, messageIds)

    /**
     * Řekne TDLib, že se uživatel na chat dívá.
     *
     * Není to jen informace navíc: u otevřeného chatu TDLib **odloží notifikaci aspoň o vteřinu**
     * (`min_delay_ms` v `add_new_message_notification`, platí, když je klient online), takže ji
     * stihne zrušit hlášení přečtení z [markRead] a na liště ani neproblikne. Kromě toho drží
     * zprávy chatu načtené, zvedá prioritu stahování souborů a u supergroup a kanálů se podle
     * toho řídí doručování updatů.
     *
     * Musí být v páru s [closeChat] — TDLib si otevření počítá.
     */
    suspend fun openChat(chatId: Long): Result<Unit>

    /** Protějšek [openChat]. Volá se při odchodu z konverzace. */
    suspend fun closeChat(chatId: Long): Result<Unit>

    suspend fun chatInfo(chatId: Long): Result<ChatInfo>

    /**
     * Příkazy botů v chatu (`/start`…) pro napovídání a seznam příkazů. V soukromém chatu
     * příkazy toho bota, ve skupině všech botů v ní; kanál a chat s člověkem žádné.
     */
    suspend fun botCommands(chatId: Long): Result<List<BotCommandItem>>

    /**
     * Tlačítko nabídky bota (`BotInfo.menuButton`): mini aplikace, kterou bot nabízí u pole
     * místo seznamu příkazů. Jen v soukromém chatu s botem; `null` = bot žádné nemá.
     */
    suspend fun botMenuApp(chatId: Long): Result<BotMenuApp?>

    /**
     * Sdílí účty [userIds] s botem přes tlačítko klávesnice z [source]. S [onlyCheck] se jen
     * ověří, že je tlačítko přijme (bot, prémiový účet…) — nic neodejde.
     */
    suspend fun shareUsersWithBot(source: BotShareSource, buttonId: Int, userIds: List<Long>, onlyCheck: Boolean): Result<Unit>

    /**
     * Sdílí chat [sharedChatId] s botem. S [onlyCheck] jen ověří omezení tlačítka; to, jestli
     * bot do chatu smí (člen, správce), se ověří až při skutečném sdílení — TDLib ho tam případně
     * přidá a práva udělí sám.
     */
    suspend fun shareChatWithBot(source: BotShareSource, buttonId: Int, sharedChatId: Long, onlyCheck: Boolean): Result<Unit>

    /**
     * Změny toho, jestli se do chatu smí psát a jestli se k němu jde přidat (správce změní
     * práva, uživatel se přidá nebo odejde). Soukromý chat nic nevydá — tam se píše vždycky.
     */
    fun accessUpdates(chatId: Long): Flow<ChatAccess>

    /**
     * Pomalý režim ve skupině: kdy (epoch ms) půjde poslat další zpráva, nebo `null`, když se
     * čekat nemusí. Platí jen pro uživatele, kterého režim omezuje — správcům TDLib čekání
     * nehlásí. Mimo skupiny s pomalým režimem nevydá nic.
     */
    fun slowModeUpdates(chatId: Long): Flow<Long?> = emptyFlow()

    /**
     * Uloží rozepsanou zprávu do TDLib, odkud ji vidí seznam chatů i ostatní zařízení.
     *
     * Prázdný [text] koncept **smaže** — i kdyby zbývala citace. Odpověď bez textu Telegram jako
     * koncept nedrží a ponechat ji by znamenalo koncept, který v seznamu nic neukazuje.
     * Ruční formátování ([formats]) koncept nese, aby se vrátilo do pole i na jiném zařízení.
     */
    suspend fun saveDraft(
        chatId: Long,
        text: String,
        replyToMessageId: Long?,
        linkPreview: LinkPreviewOptions? = null,
        quote: ReplyQuote? = null,
        formats: List<FormatSpan> = emptyList(),
    ): Result<Unit>

    /**
     * Zprávy s [query] v tomhle chatu, od nejnovější. Další stránka od [fromMessageId]
     * z předchozí ([ChatSearchPage.nextFromMessageId]); nula je první stránka.
     */
    suspend fun searchInChat(
        chatId: Long,
        query: String,
        fromMessageId: Long = 0,
        /** Jen zprávy tohohle uživatele; s ním smí být [query] i prázdný (všechny jeho zprávy). */
        senderUserId: Long? = null,
    ): Result<ChatSearchPage>

    /**
     * Členové skupiny podle jména, pro hledání podle odesílatele. Jen uživatelé — anonymní správce
     * vystupující za skupinu ani kanál se filtrovat nedá. Server u velké skupiny vrátí jen část,
     * proto se hledá podle [query], ne listuje.
     */
    suspend fun searchMembers(chatId: Long, query: String): Result<List<SenderInfo>>

    /**
     * Členové, které jde v chatu zmínit a jejichž jméno (nebo uživatelské jméno) začíná
     * [query]; prázdný dotaz vrátí ty, se kterými se v chatu píše nejvíc. Vlastní účet ne.
     */
    suspend fun mentionCandidates(chatId: Long, query: String): Result<List<MentionCandidate>>

    /**
     * Nedávno použití inline boti (`getRecentInlineBots`, nejvýš 20, od posledního) jako kandidáti
     * do napovídání po `@`. Lokální, bez serveru.
     */
    suspend fun recentInlineBots(): Result<List<MentionCandidate>>

    /**
     * Dříve použité hashtagy začínající [prefix] (bez `#`), od nejčastějších (`searchHashtags`).
     * Vrací je bez `#`. Lokální — TDLib si je pamatuje z odeslaných zpráv a hledání.
     */
    suspend fun recentHashtags(prefix: String): Result<List<String>>

    /** Odebere [hashtag] (bez `#`) z historie, ze které čte [recentHashtags] (`removeRecentHashtag`). */
    suspend fun removeRecentHashtag(hashtag: String): Result<Unit>

    /**
     * Shrnutí zprávy od serveru, jen u zprávy s [ChatMessage.summaryLanguage]. [languageCode]
     * = jazyk, do kterého se shrnutí přeloží; `null` = v jazyce zprávy.
     */
    suspend fun summarizeMessage(chatId: Long, messageId: Long, languageCode: String?): Result<MessageBody>

    /**
     * Text (nebo popisek) zprávy přeložený do jazyka [languageCode] (`translateMessageText`).
     * Překládá server; bez Premium přijde prostý text, s ním i s formátováním.
     */
    suspend fun translateMessage(chatId: Long, messageId: Long, languageCode: String): Result<MessageBody>

    /**
     * Jméno a fotka uživatele nebo chatu s tímhle id — pro tvář toho, kdo ve skupině píše.
     * Z keše odesílatelů, takže opakované „píše…" téhož člověka se na nic neptá.
     */
    suspend fun sender(senderId: Long): Result<SenderInfo>

    /**
     * Sponzorované zprávy pro daný chat. Mimo kanály a chaty s botem vrací prázdný seznam;
     * reklama u bota má [SponsoredMessage.inBotChat].
     *
     * Zobrazení je podle Telegram ToS **povinné** — výsledek se nesmí filtrovat ani skrývat.
     */
    suspend fun sponsoredMessages(chatId: Long): Result<List<SponsoredMessage>>

    /**
     * Přidá se k veřejné skupině nebo kanálu (nalezenému v globálním hledání). I tady může vstup
     * hlídat strážní bot ([JoinResult.GuardBot]) nebo schvalovat správce ([JoinResult.Requested]).
     */
    suspend fun joinChat(chatId: Long): Result<JoinResult>

    /**
     * Správce zapnul nebo vypnul ochranu obsahu (`updateChatHasProtectedContent`).
     * [ChatInfo.protectsContent] se čte jednou při otevření; bez odběru by výběr textu zůstal
     * zapnutý i v chatu, který mezitím obsah ochránil.
     */
    fun protectedContentUpdates(chatId: Long): Flow<Boolean> = emptyFlow()

    /**
     * Nahlásí, že uživatel sponzorovanou zprávu viděl.
     *
     * Volá se teprve, když je na obrazovce **celý text** reklamy (bez tlačítka) — tak to
     * vyžaduje TDLib. Hlásit ji při prvním pixelu by znamenalo vykazovat zhlédnutí, která
     * se nestala.
     */
    suspend fun reportSponsoredView(chatId: Long, messageId: Long): Result<Unit>

    /**
     * Reklamy k videu zprávy na celé obrazovce (`getVideoMessageAdvertisements`); `null`, když je
     * zpráva mít nemůže (`canGetVideoAdvertisements`) nebo server žádnou nedal.
     */
    suspend fun videoAds(chatId: Long, messageId: Long): Result<VideoAds?> = Result.success(null)

    /** Reklama nad videem byla celá na obrazovce (`viewVideoMessageAdvertisement`); jednou. */
    suspend fun reportVideoAdView(uniqueId: Long): Result<Unit> = Result.success(Unit)

    /** Ťuknutí na reklamu nad videem (`clickVideoMessageAdvertisement`); hlásí se PŘED otevřením. */
    suspend fun reportVideoAdClick(uniqueId: Long): Result<Unit> = Result.success(Unit)

    /** Krok nahlášení reklamy nad videem (`reportVideoMessageAdvertisement`); `null` = první požadavek. */
    suspend fun reportVideoAd(uniqueId: Long, optionId: ReportOptionId?): Result<ReportStep> =
        Result.failure(UnsupportedOperationException())

    /**
     * Nahlásí kliknutí. Musí odejít dřív, než se otevře odkaz.
     *
     * [isMediaClick] = ťuknutí na médium reklamy, ne na tlačítko; [fromFullscreen] = kliknutí
     * z videa reklamy na celé obrazovce (tlačítko v prohlížeči médií).
     */
    suspend fun reportSponsoredClick(
        chatId: Long,
        messageId: Long,
        isMediaClick: Boolean = false,
        fromFullscreen: Boolean = false,
    ): Result<Unit>

    /**
     * Krok nahlášení sponzorované zprávy moderátorům (`reportChatSponsoredMessage`). Průvodce
     * jako u chatu: úvodní požadavek bez [optionId], server se zeptá na důvod ([ReportStep.ChooseOption]).
     * Mezi důvody bývá i „skrýt reklamy", které bez Premium skončí [ReportStep.Ended].
     */
    suspend fun reportSponsored(chatId: Long, messageId: Long, optionId: ReportOptionId?): Result<ReportStep> =
        Result.failure(UnsupportedOperationException())

    /**
     * Jak dlouho a jak celou uživatel zprávu viděl (TDLib `sendMessageViewMetrics`).
     *
     * TDLib to PŘIKAZUJE: volá se, když zpráva zmizí z obrazovky na víc než 300 ms, obrazovka
     * zanikne, nebo zobrazení přesáhne 5 minut. Kdy přesně, počítá `MessageViewMetricsTracker`.
     */
    suspend fun reportViewMetrics(chatId: Long, metrics: MessageViewMetrics): Result<Unit>

    /**
     * Rozepsané odpovědi bota v chatu (TDLib `updatePendingMessage`) — AI boti tak posílají
     * odpověď průběžně, ještě než ji dopíšou. V tématu jen ty z tématu.
     *
     * Kdy ji ukázat a kdy smazat, předepisuje TDLib a hlídá to `ConversationPendingReplies`.
     */
    fun pendingMessages(chatId: Long): Flow<PendingBotMessage>

    /** Rozepsaná odpověď, kterou uživatel zastavil jinde (`updateStopMessageDraft`): `draftId`. */
    fun stoppedPendingMessages(chatId: Long): Flow<Long>

    /** Tlačítko Zastavit u rozepsané odpovědi: bot přestane generovat (`stopPendingMessage`). */
    suspend fun stopPendingMessage(chatId: Long, draftId: Long): Result<Unit>

    /**
     * Nejdelší doba, po kterou se rozepsaná odpověď smí ukazovat (`pending_text_message_period`),
     * v sekundách. Když ji TDLib nevydá, výchozí hodnota.
     */
    suspend fun pendingMessagePeriodSeconds(): Int
}
