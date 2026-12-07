package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.Flow

/**
 * Otevření obsahu zprávy (mizející média), interakce s animovanými emoji a přepis řeči.
 *
 * Část [ConversationRepository] — volající ji dědí přes něj; implementuje ji
 * `TdlConversationRepository` sám, protože metody potřebují stav konverzace.
 */
interface ContentInteractions {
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
}
