package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Správa vlastního bota (`UserTypeBot.canBeEdited`): jméno a popisy (`setBotName`,
 * `setBotInfoShortDescription`, `setBotInfoDescription`) a nastavení (`setBotSettings`, TDLib
 * 1.8.71) — to, co dřív šlo jen přes BotFathera.
 *
 * Texty jsou ty výchozí (jazyk `""`); překlady pro jednotlivé jazyky Plume nenabízí.
 */
interface BotManagement {
    /**
     * Boti, které účet vlastní (`getOwnedBots`), pro seznam „Moji boti" v menu účtu. Každý má
     * soukromý chat (`createPrivateChat`, lokálně) — bota, se kterým vlastník nikdy nepsal,
     * TDLib jako chat nezná, a ťuknutí ho otevírá jako chat.
     */
    suspend fun ownedBots(): Result<List<OwnedBot>> = Result.failure(UnsupportedOperationException())

    /**
     * [ownedBots] živě: přečte se hned a znovu s každou příchozí zprávou od BotFathera. TDLib
     * o nově vlastněném botovi update nepošle; založení ale BotFather vždy potvrdí zprávou
     * („Done! Congratulations…"), takže seznam vedle chatu s ním nového bota doplní sám.
     */
    fun ownedBotsLive(): Flow<Result<List<OwnedBot>>> = flow { emit(ownedBots()) }

    /** Chat s BotFatherem (`searchPublicChat`); `null`, když se ho nepodařilo najít. */
    suspend fun botFatherChatId(): Long? = null

    /** Jméno, popisy a nastavení vlastního bota; selže, když ho účet nevlastní. */
    suspend fun ownBot(botUserId: Long): Result<OwnBot> = Result.failure(UnsupportedOperationException())

    /** Nastavení bota živě (`updateUser`); `null`, dokud není známé nebo když bota účet nevlastní. */
    fun ownBotSettings(botUserId: Long): Flow<OwnBotSettings?> = flowOf(null)

    /** Uloží jméno ([OwnBotTexts.name]), krátký popis a popis — jen ty, které se změnily proti [before]. */
    suspend fun setBotTexts(botUserId: Long, before: OwnBotTexts, after: OwnBotTexts): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Fotka bota živě (`updateUser`): velká a náhled jako u profilu; `null`, když fotku nemá.
     * Po [setBotPhoto] dorazí sama, obrazovka ji nemusí číst znovu.
     */
    fun ownBotPhoto(botUserId: Long): Flow<OwnBotPhoto?> = flowOf(null)

    /** Nová fotka bota (`setBotProfilePhoto`); `null` ji odebere. */
    suspend fun setBotPhoto(botUserId: Long, photo: ProfilePhotoFile?): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Ukázky mini aplikace (`getBotMediaPreviews`) i s id souboru, podle kterého se mažou. Jen
     * u bota s hlavní mini aplikací ([OwnBot.hasMainWebApp]); výchozí jazyk.
     */
    suspend fun ownBotPreviews(botUserId: Long): Result<List<OwnBotPreview>> = Result.failure(UnsupportedOperationException())

    /** Přidá ukázku na začátek (`addBotMediaPreview`); médium už ve formátu příběhu ([StoryMedia]). */
    suspend fun addBotPreview(botUserId: Long, media: StoryMedia): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Smaže ukázku (`deleteBotMediaPreviews`) podle [OwnBotPreview.fileId]. */
    suspend fun deleteBotPreview(botUserId: Long, fileId: Int): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Změní jedno nastavení; ostatní zůstanou (`setBotSettings` mění jen poslané). */
    suspend fun setBotSetting(botUserId: Long, change: OwnBotSetting): Result<Unit> =
        Result.failure(UnsupportedOperationException())
}

/**
 * Texty bota: [name] v hlavičce, [about] (krátký popis) v profilu a při sdílení, [description]
 * v prázdném chatu s botem („Co tenhle bot umí").
 */
data class OwnBotTexts(val name: String, val about: String, val description: String)

data class OwnBot(
    val texts: OwnBotTexts,
    val settings: OwnBotSettings,
    /** Příkazy bota (výchozí rozsah a jazyk), jak je server ukazuje lidem. */
    val commands: List<OwnBotCommand> = emptyList(),
    /**
     * Kudy se příkazy upravují — vždy BotFather: `setCommands` smí volat jen bot sám, ne jeho
     * vlastník. Odkaz od serveru (`BotInfo.editCommandsLink` → `getInternalLink`), a když ho
     * nedá (u testovacích botů nedal), chat s BotFatherem ([BOT_FATHER_URL]).
     */
    val editCommandsUrl: String = BOT_FATHER_URL,
    /** Bot má hlavní mini aplikaci — jen pak má ukázky ([BotManagement.ownBotPreviews]). */
    val hasMainWebApp: Boolean = false,
    /** [editCommandsUrl] je odkaz od serveru — vede rovnou k úpravě, ne jen do chatu s BotFatherem. */
    val editCommandsDirect: Boolean = false,
)

/** Ukázka mini aplikace: [fileId] je soubor média (podle něj ji TDLib maže), [media] k vykreslení. */
data class OwnBotPreview(val fileId: Int, val media: MessageMedia)

/** Chat s BotFatherem: tam se mění, co vlastník z aplikace měnit nesmí (příkazy). */
const val BOT_FATHER_URL = "https://t.me/BotFather"

/** Uživatelské jméno BotFathera, podle něj se hledá jeho chat. */
const val BOT_FATHER_USERNAME = "BotFather"

/**
 * Příkaz, kterým BotFather zakládá bota; Moji boti ho vloží do pole chatu s BotFatherem, odeslat
 * ho musí uživatel. Jinou cestu Telegram nemá — `createBot` v TDLib umí jen bota spravovaného
 * jiným botem.
 */
const val BOT_FATHER_NEW_BOT_COMMAND = "/newbot"

/** Totéž jako odkaz (`?text=`, `InternalLink.Chat.draftText`), když se chat s BotFatherem nenajde. */
const val BOT_FATHER_NEW_BOT_URL = "https://t.me/BotFather?text=%2Fnewbot"

/** Příkaz vlastního bota: `/command` a popis v nabídce příkazů. */
data class OwnBotCommand(val command: String, val description: String) {
    /** Jak se příkaz píše (`/start`) — jako [BotCommandItem.text] v soukromém chatu. */
    val text: String get() = botCommandText(command, botUsername = null, inGroup = false)
}

/** Fotka bota: [fileId] velká (do úpravy), [thumbnailFileId] malá, dokud se velká nestáhne. */
data class OwnBotPhoto(val fileId: Int, val thumbnailFileId: Int)

/** Řádek seznamu vlastních botů: [chatId] je soukromý chat s ním (shodný s id bota). */
data class OwnedBot(val userId: Long, val chatId: Long, val name: String, val username: String?, val avatarFileId: Int?)

/**
 * Nastavení bota, která TDLib umí přečíst (`UserTypeBot`) — jen ta se nabízejí; nastavení bez
 * čitelné hodnoty (komunikace s boty, režim callbacků, inline zpětná vazba) by obrazovka nemohla
 * ukázat pravdivě.
 */
data class OwnBotSettings(
    val canJoinGroups: Boolean,
    val canReadAllGroupMessages: Boolean,
    val isGuard: Boolean,
    val isInline: Boolean,
    val inlinePlaceholder: String,
    val needLocation: Boolean,
    val supportsGuestQueries: Boolean,
    val hasTopics: Boolean,
    val allowsUsersToCreateTopics: Boolean,
    val hasTopicSidebar: Boolean,
    val canConnectToBusiness: Boolean,
    val canManageBots: Boolean,
) {
    /** Stav po [change] — obrazovka ho ukáže hned, server ho potvrdí updatem. */
    fun with(change: OwnBotSetting): OwnBotSettings = when (change) {
        is OwnBotSetting.JoinGroups -> copy(canJoinGroups = change.on)
        is OwnBotSetting.ReadAllGroupMessages -> copy(canReadAllGroupMessages = change.on)
        is OwnBotSetting.Guard -> copy(isGuard = change.on)
        is OwnBotSetting.Inline -> copy(isInline = change.on)
        is OwnBotSetting.InlinePlaceholder -> copy(inlinePlaceholder = change.text)
        is OwnBotSetting.NeedLocation -> copy(needLocation = change.on)
        is OwnBotSetting.GuestQueries -> copy(supportsGuestQueries = change.on)
        is OwnBotSetting.Topics -> copy(hasTopics = change.on)
        is OwnBotSetting.UsersCreateTopics -> copy(allowsUsersToCreateTopics = change.on)
        is OwnBotSetting.TopicSidebar -> copy(hasTopicSidebar = change.on)
        is OwnBotSetting.ConnectToBusiness -> copy(canConnectToBusiness = change.on)
        is OwnBotSetting.ManageBots -> copy(canManageBots = change.on)
    }
}

/** Jedna změna nastavení bota (`BotSetting…`). */
sealed interface OwnBotSetting {
    data class JoinGroups(val on: Boolean) : OwnBotSetting
    data class ReadAllGroupMessages(val on: Boolean) : OwnBotSetting
    data class Guard(val on: Boolean) : OwnBotSetting
    data class Inline(val on: Boolean) : OwnBotSetting
    data class InlinePlaceholder(val text: String) : OwnBotSetting
    data class NeedLocation(val on: Boolean) : OwnBotSetting
    data class GuestQueries(val on: Boolean) : OwnBotSetting
    data class Topics(val on: Boolean) : OwnBotSetting
    data class UsersCreateTopics(val on: Boolean) : OwnBotSetting
    data class TopicSidebar(val on: Boolean) : OwnBotSetting
    data class ConnectToBusiness(val on: Boolean) : OwnBotSetting
    data class ManageBots(val on: Boolean) : OwnBotSetting
}
