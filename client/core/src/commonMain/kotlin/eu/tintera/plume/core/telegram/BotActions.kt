package eu.tintera.plume.core.telegram

import eu.tintera.plume.core.location.GeoPoint
import kotlinx.coroutines.flow.Flow

/**
 * Tlačítka pod zprávou a klávesnice bota, nabídka mini aplikace, sdílení s botem, inline výsledky a úvod bota.
 */
interface BotActions {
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

    suspend fun pressBotButton(
        chatId: Long,
        messageId: Long,
        row: Int,
        column: Int,
        text: String,
    ): Result<BotAnswer>

    /** Adresa, která uživatele na webu rovnou přihlásí; [allowWriteAccess] = bot mu smí psát. */
    suspend fun loginUrl(chatId: Long, messageId: Long, buttonId: Long, allowWriteAccess: Boolean): Result<String>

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
     * Co bot o sobě říká v prázdném chatu („Co tento bot umí?"). `null`, když chat není
     * soukromý chat s botem — podle toho obrazovka pozná, že má nabízet tlačítko Start.
     */
    suspend fun botIntro(chatId: Long): Result<BotIntro?>
}
