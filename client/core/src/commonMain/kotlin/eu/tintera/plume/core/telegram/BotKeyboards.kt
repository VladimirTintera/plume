package eu.tintera.plume.core.telegram

/**
 * Tlačítka bota pod zprávou (inline klávesnice), po řádcích.
 *
 * Vlastní klávesnice místo systémové (`ReplyMarkupShowKeyboard`) a vynucená odpověď sem
 * nepatří — ty nejsou tlačítka zprávy, ale vstupního pole.
 */
data class BotKeyboard(val rows: List<List<BotButton>>)

data class BotButton(
    val text: String,
    val kind: BotButtonKind,
    val style: BotButtonStyle = BotButtonStyle.Default,
    /** Vlastní emoji před popiskem, jak ho bot tlačítku dal (`iconCustomEmojiId`); `null` = žádné. */
    val iconCustomEmojiId: Long? = null,
)

/** Co tlačítko udělá. Data zpětného volání tu nejsou — viz [ConversationRepository.pressBotButton]. */
sealed interface BotButtonKind {
    /** Zpětné volání botovi — kontrolní otázky, menu botů. */
    data object Callback : BotButtonKind

    /** Odkaz. Adresa na tlačítku vidět není, proto se odkaz mimo Telegram napřed potvrzuje. */
    data class Url(val url: String) : BotButtonKind

    data class CopyText(val text: String) : BotButtonKind

    /** Uživatel, na kterého tlačítko ukazuje. */
    data class User(val userId: Long) : BotButtonKind

    /** Bot tlačítko vypnul; kreslí se zašedlé a ťuknout nejde. */
    data object Disabled : BotButtonKind

    /** Mini aplikace bota (`openWebApp` s touto adresou). */
    data class WebApp(val url: String) : BotButtonKind

    /**
     * Odkaz, který uživatele na webu přihlásí účtem Telegramu (`getLoginUrlInfo`). [url] je
     * záloha: když přihlášení selže, otevře se jako obyčejný odkaz.
     */
    data class LoginUrl(val url: String, val buttonId: Long) : BotButtonKind

    /**
     * Inline dotaz na bota [bot] (bez zavináče): do pole se dá `@bot dotaz`, buď v tomhle
     * chatu, nebo v chatu, který si uživatel vybere ([target]).
     */
    data class SwitchInline(val bot: String, val query: String, val target: SwitchInlineTarget) : BotButtonKind

    /**
     * Druh, který Plume zatím neumí. Tlačítko je VIDĚT a ťuknutí to vysvětlí — schované by
     * z klávesnice bota vykouslo řádek a změnilo, co bot nabízí.
     */
    data class Unsupported(val feature: UnsupportedBotButton) : BotButtonKind
}

enum class UnsupportedBotButton { SwitchInline, Buy, Game, Password }

/** Kam tlačítko s inline dotazem vede. */
sealed interface SwitchInlineTarget {
    /** Do pole tohohle chatu. */
    data object Current : SwitchInlineTarget

    /** Do chatu, který si uživatel vybere — jen z druhů, které bot dovolil. */
    data class Chosen(
        val users: Boolean,
        val bots: Boolean,
        val groups: Boolean,
        val channels: Boolean,
    ) : SwitchInlineTarget {
        /** Smí se do chatu daného druhu ([isBot] jen u soukromého chatu)? */
        fun allows(kind: ChatKind, isBot: Boolean): Boolean = when (kind) {
            ChatKind.Private -> if (isBot) bots else users
            ChatKind.Group -> groups
            ChatKind.Channel -> channels
        }
    }
}

/** Odpověď na tlačítko „přihlásit na web". */
sealed interface LoginUrlPrompt {
    /** Otevřít rovnou; [skipConfirmation] = bez obvyklého potvrzení odkazu (server webu věří). */
    data class Open(val url: String, val skipConfirmation: Boolean) : LoginUrlPrompt

    /**
     * Zeptat se, jestli se na [domain] přihlásit. Web se dozví jméno, uživatelské jméno a fotku
     * účtu; s [requestWriteAccess] se zároveň ptá, jestli smí bot [botName] psát.
     */
    data class Confirm(
        val url: String,
        val domain: String,
        val botName: String,
        val requestWriteAccess: Boolean,
    ) : LoginUrlPrompt
}

/** Co bot chce od vstupního pole. */
sealed interface ChatReplyMarkup {
    /** Zpráva bota, ze které klávesnice nebo vynucená odpověď pochází. */
    val messageId: Long

    /** Nápověda do prázdného pole, kterou si bot přeje; prázdná = výchozí. */
    val placeholder: String

    /**
     * Vlastní klávesnice (`ReplyMarkupShowKeyboard`) — tlačítka posílají text nebo žádají
     * o sdílení. [oneTime] = po prvním použití zmizí.
     */
    data class Keyboard(
        override val messageId: Long,
        override val placeholder: String,
        val rows: List<List<ReplyKeyboardButton>>,
        val oneTime: Boolean,
    ) : ChatReplyMarkup

    /** Vynucená odpověď: pole se samo přepne na odpověď na tuhle zprávu. */
    data class ForceReply(
        override val messageId: Long,
        override val placeholder: String,
    ) : ChatReplyMarkup
}

data class ReplyKeyboardButton(
    val text: String,
    val kind: ReplyKeyboardButtonKind,
    val style: BotButtonStyle = BotButtonStyle.Default,
    /** Vlastní emoji před popiskem (`iconCustomEmojiId`); `null` = žádné. */
    val iconCustomEmojiId: Long? = null,
)

sealed interface ReplyKeyboardButtonKind {
    /** Pošle svůj text jako zprávu. */
    data object Text : ReplyKeyboardButtonKind

    /** Pošle vlastní telefonní číslo jako kontakt — po potvrzení, je to údaj o uživateli. */
    data object PhoneNumber : ReplyKeyboardButtonKind

    /** Pošle přesnou polohu zařízení — po potvrzení, je to údaj o uživateli (jen soukromý chat). */
    data object Location : ReplyKeyboardButtonKind

    /** Výběr lidí, jejichž účty dostane bot (`shareUsersWithBot`). */
    data class Users(val request: BotUsersRequest) : ReplyKeyboardButtonKind

    /** Výběr skupiny nebo kanálu, který dostane bot (`shareChatWithBot`). */
    data class Chat(val request: BotChatRequest) : ReplyKeyboardButtonKind

    /** Otevře formulář nové ankety; bot si smí vynutit kvíz, nebo běžnou anketu. */
    data class Poll(val mode: PollComposerMode) : ReplyKeyboardButtonKind

    /** Druh, který Plume zatím neumí; tlačítko je vidět a ťuknutí to vysvětlí. */
    /** Mini aplikace (`getWebAppUrl`); data, která pošle, dostane bot jako zprávu. */
    data class WebApp(val url: String) : ReplyKeyboardButtonKind

    data class Unsupported(val feature: UnsupportedKeyboardButton) : ReplyKeyboardButtonKind
}

enum class UnsupportedKeyboardButton { ManagedBot }

/** Odkud je tlačítko „vyber lidi / chat", se kterým se s botem sdílí. */
sealed interface BotShareSource {
    /** Tlačítko vlastní klávesnice ve zprávě bota. */
    data class Message(val chatId: Long, val messageId: Long) : BotShareSource

    /** Tlačítko, které bot připravil mini aplikaci (`requestChat`, `savePreparedKeyboardButton`). */
    data class WebApp(val botUserId: Long, val preparedButtonId: String) : BotShareSource
}

/**
 * Tlačítko bota „vyber lidi". [buttonId] patří botovi (podle něj pozná, na co odpověď je).
 * [bots] = jen boti / jen lidé / `null` kdokoli; [maxQuantity] nejvýš kolik. Prémiové omezení
 * se ověří až serverem.
 *
 * **Jestli bot chce i jméno, uživatelské jméno a fotku, klient NEVÍ**: `request_name` a spol.
 * jsou v TDLib „bots only" a uživatelský klient je dostane vždycky `false` (ověřeno — bot
 * o jméno žádal, TDLib hlásil `false`). Karta výběru proto říká, co bot dostat MŮŽE.
 */
data class BotUsersRequest(
    val buttonId: Int,
    val bots: Boolean?,
    val maxQuantity: Int,
)

/**
 * Tlačítko bota „vyber chat". [channel] = kanál, jinak skupina; [forum] = jen s tématy / bez
 * nich / `null` jedno. [botIsMember] = bot se do chatu přidá, [botAdministrator] = dostane
 * práva správce — obojí se před sdílením výslovně potvrzuje. Zbytek omezení (vlastník, veřejné
 * jméno, práva uživatele) ověří server (`onlyCheck`). Název, jméno a fotku viz [BotUsersRequest].
 */
data class BotChatRequest(
    val buttonId: Int,
    val channel: Boolean,
    val forum: Boolean?,
    val botIsMember: Boolean,
    val botAdministrator: Boolean,
)

/** Barva, kterou si bot pro tlačítko přeje (TDLib `ButtonStyle`). */
enum class BotButtonStyle { Default, Primary, Success, Danger }

/**
 * Odpověď bota na zpětné volání. Všechno může být prázdné — bot často neodpoví nic a jen
 * přepíše zprávu nad tlačítky.
 */
data class BotAnswer(
    val text: String,
    /** Bot si přeje upozornění, které se musí potvrdit, ne jen krátkou hlášku. */
    val alert: Boolean,
    val url: String,
)
