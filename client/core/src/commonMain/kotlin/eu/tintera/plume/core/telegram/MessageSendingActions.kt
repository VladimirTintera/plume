package eu.tintera.plume.core.telegram

/**
 * Odeslání zpráv jiných než prostý text: tlačítko klávesnice, anketa a seznam úkolů, kostka, samolepka, GIF, kontakt, poloha, inline výsledek, hlasovka, kolečko a soubory (i náhled odkazu a nedávné soubory).
 *
 * Část [ConversationRepository] — volající ji dědí přes něj; implementuje ji
 * `TdlConversationRepository` sám, protože metody potřebují stav konverzace.
 */
interface MessageSendingActions {
    /**
     * Text z tlačítka vlastní klávesnice jako zpráva. **Rozepsaný koncept nemaže** — na rozdíl od
     * [send] (`clearDraft`): ťuknutí na tlačítko není odeslání toho, co je v poli.
     */
    suspend fun sendKeyboardText(chatId: Long, text: String, replyToMessageId: Long?): Result<ChatMessage>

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

    /** Odešle seznam úkolů. Jen s Premium a ne do kanálu ani tajného chatu (viz [ContentAccess.checklists]). */
    suspend fun sendChecklist(
        chatId: Long,
        checklist: ChecklistDraft,
        replyToMessageId: Long?,
        quote: ReplyQuote? = null,
        options: SendOptions = SendOptions(),
    ): Result<ChatMessage>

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
}
