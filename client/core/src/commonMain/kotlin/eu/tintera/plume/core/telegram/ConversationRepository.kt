package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Přístup k obsahu jedné konverzace.
 *
 * Rozhraní je **záměrně bezstavové**. Stránkovací stav (kde jsme v historii, co už je načtené)
 * drží `ConversationViewModel`, ne tohle — jednak je ta logika tím testovatelná bez TDLib,
 * jednak je stav přirozeně vázaný na životnost obrazovky, ne na aplikaci.
 *
 * Protějšek je [ChatRepository], který je naopak stavový: seznam chatů je jeden pro celou
 * aplikaci a musí žít i když na něj nikdo nekouká.
 *
 * **Ucelené skupiny metod jsou vlastní rozhraní** a volající to nepozná, dědí je tohle rozhraní.
 * Skupiny bez stavu konverzace (téma, keš odesílatelů, převod zprávy přes `toChatMessage`)
 * `TdlConversationRepository` deleguje přes `by` na samostatné třídy ([PollActions],
 * [ModerationActions], [SponsoredContentActions], [ChatImportActions], [BotActions]). Skupiny, které
 * potřebují téma konverzace nebo převod zpráv ([ReactionActions], [PinActions], [ChatMediaQueries]),
 * implementují samostatné třídy, na které repository přeposílá po metodách; zbylé
 * ([MessageSendingActions], [ContentInteractions], [InputSuggestions]) implementuje sám.
 */
interface ConversationRepository :
    PollActions,
    ModerationActions,
    SponsoredContentActions,
    ChatImportActions,
    BotActions,
    ReactionActions,
    PinActions,
    ChatMediaQueries,
    MessageSendingActions,
    ContentInteractions,
    InputSuggestions {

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

    /** Kdo hlasoval pro odpověď s [answerIndex] (v původním pořadí). */
    suspend fun pollVoters(chatId: Long, messageId: Long, answerIndex: Int, offset: Int): Result<PollVotersPage>

    /** Vlastní telefonní číslo jako kontakt — tlačítko bota „sdílet číslo", po potvrzení. */
    suspend fun shareOwnPhone(chatId: Long, replyToMessageId: Long?): Result<ChatMessage>

    /**
     * Co udělat s tlačítkem „přihlásit na web" ([BotButtonKind.LoginUrl]): otevřít rovnou, nebo
     * se napřed zeptat. Chyba = tlačítko se bere jako obyčejný odkaz (tak to chce TDLib).
     */
    suspend fun loginUrlInfo(chatId: Long, messageId: Long, buttonId: Long): Result<LoginUrlPrompt>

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
     * Pošle znovu zprávy, které neodešly ([SendState.Failed] s [SendFailure.canRetry]).
     *
     * **Neodeslaná zpráva se nahradí novou, s jiným id**: TDLib starou smaže (`deletedMessages`)
     * a novou ohlásí jako novou zprávu ve stavu odesílání (`newMessages`), takže obrazovka se
     * srovná sama z updatů. Album se posílá celé najednou, jinak by se rozpadlo na jednotlivé
     * zprávy.
     */
    suspend fun resend(chatId: Long, messageIds: List<Long>): Result<Unit>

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

    suspend fun answerProtectionDisableRequest(chatId: Long, messageId: Long, approve: Boolean): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Nastaví jako vlastní profilovku fotku, kterou protějšek navrhl zprávou [messageId]
     * (`MessageSuggestProfilePhoto`). Fotka se stáhne a nahraje znovu — je to cizí soubor.
     */
    suspend fun acceptSuggestedPhoto(chatId: Long, messageId: Long): Result<Unit> =
        Result.failure(UnsupportedOperationException())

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
