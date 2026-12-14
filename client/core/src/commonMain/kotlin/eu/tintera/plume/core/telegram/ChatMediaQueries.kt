package eu.tintera.plume.core.telegram

import kotlinx.datetime.TimeZone

/**
 * Sdílený obsah chatu: fotky a videa pro prohlížeč, záložky profilu, kalendář a počty po dnech, statistiky a místa na mapě.
 *
 * Část [ConversationRepository] — volající ji dědí přes něj; implementuje ji
 * `TdlConversationRepository` sám, protože metody potřebují stav konverzace.
 */
interface ChatMediaQueries {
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
     * Totéž bez sítě, z lokální databáze TDLib — profil podle nich ukáže řádky hned a server je
     * pak upřesní ([sharedMediaCounts]). `null`, když TDLib některý druh lokálně nezná.
     */
    suspend fun localSharedMediaCounts(chatId: Long): SharedMediaCounts? = null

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
}
