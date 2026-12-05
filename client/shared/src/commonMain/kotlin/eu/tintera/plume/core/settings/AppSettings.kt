package eu.tintera.plume.core.settings

import kotlinx.serialization.json.booleanOrNull
import eu.tintera.plume.ui.tokens.ThemeColor
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.Json
import eu.tintera.plume.core.adaptive.ListPaneAnchor
import eu.tintera.plume.core.adaptive.ProfilePaneAnchor
import eu.tintera.plume.core.accounts.AccountSlot
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import okio.Path.Companion.toPath

/**
 * Nastavení aplikace, která přežijí restart.
 *
 * Jen to, co si aplikace pamatuje o uživateli — ne data z Telegramu (ta drží TDLib). Hodnoty jsou
 * [StateFlow], načtené hned při startu: obrazovka je má k dispozici v prvním snímku a nic
 * neproblikne z výchozí hodnoty na uloženou.
 */
interface AppSettings :
    SavedListSettings,
    AiSettings,
    DisplaySettings,
    PlaybackSettings {

    /** Poslední otevřená část výběru ve vstupním poli — podle ní ikona i to, čím se výběr otevře. */
    val expressionMode: StateFlow<ExpressionMode>

    suspend fun setExpressionMode(mode: ExpressionMode)

    /**
     * Co nahraje podržení tlačítka v prázdném poli: hlasovku, nebo video kolečko. Přepíná se
     * ťuknutím na totéž tlačítko a pamatuje se, jako v Telegramu — kdo posílá kolečka, nechce
     * před každým přepínat.
     */
    val recordMode: StateFlow<RecordMode>

    suspend fun setRecordMode(mode: RecordMode)

    /**
     * Záložka výběru samolepek, na které uživatel naposledy byl (klíč od výběru: nedávné,
     * oblíbené, trendy, nebo sada). `null` = ještě žádná — výběr začne Nedávnými. Kdo posílá
     * z jedné sady, nemusí k ní pokaždé dojíždět.
     */
    val lastStickerTab: StateFlow<String?>

    /** Zapamatuje záložku. Neblokuje, jako [recordRecentEmoji]. */
    fun setLastStickerTab(key: String)

    /**
     * Emoji naposledy vybraná ve výběru, od nejnovějšího. Bez duplicit, nejvýš [MAX_RECENT_EMOJIS].
     * Vlastní emoji jsou v témž seznamu jako klíč se značkou (`recentKey` ve výběru emoji), ať se
     * s obyčejnými řadí podle toho, kdy je uživatel použil.
     */
    val recentEmojis: StateFlow<List<String>>

    /**
     * Zařadí emoji na začátek nedávných (už použité se přesune). Neblokuje — zápis běží v rozsahu
     * aplikace, aby ho nezrušil odchod z obrazovky hned po ťuknutí.
     */
    fun recordRecentEmoji(emoji: String)

    /**
     * Zvolený odstín pleti pro jednotlivá emoji: základ z katalogu → varianta. Emoji, které tu není,
     * se kreslí ve výchozí (žluté) podobě. Pamatuje se po emoji, ne jeden odstín pro všechna —
     * tak to dělá Telegram i systémové klávesnice.
     */
    val emojiSkinTones: StateFlow<Map<String, String>>

    /** Uloží odstín pro [base]; `null` vrátí emoji k výchozí podobě. Neblokuje, jako [recordRecentEmoji]. */
    fun setEmojiSkinTone(base: String, variant: String?)

    /**
     * Zvolený motiv, nebo `null`, dokud si uživatel nevybral.
     *
     * Kdo kreslí, spadne na [ThemeMode.SYSTEM].
     */
    val themeMode: StateFlow<ThemeMode?>

    /** Uloží motiv; `null` vrátí volbu na výchozí podle platformy. Neblokuje, jako [recordRecentEmoji]. */
    fun setThemeMode(mode: ThemeMode?)

    /**
     * Barvy z tapety (Material You), nebo `null`, dokud si uživatel nevybral.
     *
     * Výchozí hodnota se schválně NEUKLÁDÁ: liší se podle platformy (Android 12+ zapnuto, jinde
     * nejsou) a zapsaná hodnota by ten rozdíl zakonzervovala i na zařízení, kde neplatí. Kdo
     * kreslí, spadne na `supportsDynamicColor`.
     */
    val dynamicColor: StateFlow<Boolean?>

    /** Zapne/vypne barvy z tapety. Neblokuje, jako [recordRecentEmoji]. */
    fun setDynamicColor(enabled: Boolean)

    /**
     * Barva, ze které se dopočítá paleta, když neplatí barvy z tapety; `null` = výchozí
     * ([ThemeColor.BLUE]). Výchozí se neukládá, jako u motivu — kdyby se značková barva někdy
     * změnila, má ji dostat i ten, kdo si nikdy nic nevybral.
     */
    val themeColor: StateFlow<ThemeColor?>

    /** Uloží barvu palety. Neblokuje, jako [recordRecentEmoji]. */
    fun setThemeColor(color: ThemeColor)

    /**
     * Kotva, na kterou uživatel táhlem posunul seznam chatů vedle konverzace; `null` = výchozí
     * šířka ([ListPaneAnchor.Default]). Výchozí se neukládá, jako u motivu.
     */
    val listPaneAnchor: StateFlow<ListPaneAnchor?>

    /**
     * Kotva, na kterou uživatel táhlem posunul profil vedle konverzace; `null` = výchozí šířka
     * ([ProfilePaneAnchor.Default]). Výchozí se neukládá.
     */
    val profilePaneAnchor: StateFlow<ProfilePaneAnchor?>

    /** Uloží kotvu profilu. Neblokuje, jako [recordRecentEmoji]. */
    fun setProfilePaneAnchor(anchor: ProfilePaneAnchor)

    /** Uloží kotvu seznamu chatů. Neblokuje, jako [recordRecentEmoji]. */
    fun setListPaneAnchor(anchor: ListPaneAnchor)

    /**
     * Otevírají se Uložené zprávy jako seznam chatů, ze kterých se ukládalo (témata), místo
     * jedné konverzace? Výchozí `false` — tak se aplikace chovala dřív; přepíná se v hlavičce
     * Uložených zpráv a pamatuje se, jako u oficiálních klientů.
     */
    val savedMessagesAsChats: StateFlow<Boolean>

    fun setSavedMessagesAsChats(asChats: Boolean)

    /**
     * Kterým účtem se do chatu, který má víc účtů, naposledy psalo nebo který se pro něj naposledy
     * vybral (`SharedChats.preferred`): id chatu → účet, od nejnovějšího, nejvýš
     * [MAX_CHAT_ACCOUNTS]. Uložené natrvalo, ať volba přežije zabití procesu. Patří zařízení
     * (sloty jsou místní), takže se nesynchronizuje.
     */
    val chatAccounts: StateFlow<Map<Long, AccountSlot>> get() = NO_CHAT_ACCOUNTS

    /** Zapíše [slot] jako účet chatu [chatId] ([chatAccounts]). Neblokuje, jako [recordRecentEmoji]. */
    fun recordChatAccount(chatId: Long, slot: AccountSlot) {}

    /**
     * Ukazuje seznam chatů chaty všech účtů naráz (režim Vše), nebo jen výchozího účtu? Výchozí
     * `false`: s jedním účtem je to totéž a s druhým účtem je to, co uživatel znal.
     * Viz `docs/navrh-vice-uctu.md`, „Společný seznam chatů".
     */
    val chatListAllAccounts: StateFlow<Boolean>

    fun setChatListAllAccounts(all: Boolean)

    /**
     * Co dělá tah chatem doprava a doleva v seznamu chatů (Nastavení → Chaty).
     * Výchozí je archivace na obou stranách; výchozí hodnota strany se neukládá, jako u motivu.
     */
    val chatSwipeActions: StateFlow<ChatSwipeActions>

    /** Uloží akce tahu. Neblokuje, jako [recordRecentEmoji]. */
    fun setChatSwipeActions(actions: ChatSwipeActions)

    /**
     * Co se smí stáhnout samo na Wi-Fi, mobilních datech a v roamingu (Nastavení → Úložiště).
     * Výchozí hodnota sítě se neukládá, jako u motivu — kdyby se výchozí změnila, má ji dostat
     * i ten, kdo si nic nevybral.
     */
    val autoDownload: StateFlow<AutoDownloadSettings>

    /** Uloží úrovně automatického stahování. Neblokuje. */
    fun setAutoDownload(settings: AutoDownloadSettings)

    /**
     * [autoDownload] až po načtení souboru. StateFlow do té doby drží výchozí hodnotu, a podle
     * ní by synchronizace ([AutoDownloadSync]) usoudila, že si uživatel nic nevybral.
     */
    suspend fun loadedAutoDownload(): AutoDownloadSettings

    /**
     * Přepíše úrovně podle uložených, ATOMICKY vůči ostatním zápisům: [transform] dostane hodnotu
     * uloženou v okamžiku zápisu, ne tu, kterou volající přečetl dřív. Vrátí se až po zápisu.
     */
    suspend fun updateAutoDownload(transform: (AutoDownloadSettings) -> AutoDownloadSettings)

    /** Záložky zpráv všech účtů; filtruje a spravuje je [eu.tintera.plume.core.bookmarks.MessageBookmarks]. */
    /**
     * Hodnoty voleb, které se synchronizují přes účet (vzhled a přehrávání, viz
     * [eu.tintera.plume.core.settings.sync.CloudSync]): název klíče → hodnota. Chybí-li klíč,
     * platí výchozí hodnota. `null`, dokud se soubor nenačte.
     */
    val syncedPreferences: StateFlow<Map<String, JsonPrimitive>?> get() = MutableStateFlow(null)

    /** Zapíše volby ze synchronizace; `null` u klíče = smazat (výchozí hodnota). Neznámé klíče přeskočí. */
    suspend fun applySyncedPreferences(values: Map<String, JsonPrimitive?>) = Unit

    /** Tiché hodiny notifikací (Nastavení → Notifikace). Jen v zařízení, nesynchronizují se. */
    val quietHours: StateFlow<QuietHours>

    /** Uloží tiché hodiny; výchozí hodnoty se neukládají. Neblokuje. */
    fun setQuietHours(quietHours: QuietHours)

    /**
     * Textový smajlík napsaný do zprávy se nahradí emoji (`:)` a mezera → 🙂), viz
     * `EmoticonReplacer`. Výchozí `true`, jako v Telegram Desktop.
     */
    val replaceEmoticons: StateFlow<Boolean>

    /** Zapne nebo vypne nahrazování smajlíků. Neblokuje. */
    fun setReplaceEmoticons(enabled: Boolean)

    /**
     * `versionCode` aktualizace, jejíž kartu uživatel v seznamu chatů zavřel. Tatáž verze se
     * znovu nenabízí, další vydaná ano — `versionCode` se zvedá při každém releasu.
     */
    val dismissedUpdateVersionCode: StateFlow<Int?>

    /** Zapamatuje zavřenou kartu aktualizace. Neblokuje, jako [recordRecentEmoji]. */
    fun dismissUpdate(versionCode: Int)

    /**
     * Nápovědy gest, které uživatel už viděl (nebo gesto použil sám). Každá se ukáže jednou
     * za instalaci — kdo gesto zná, nemá ho mít vysvětlované dokola.
     */
    val seenGestureHints: StateFlow<Set<GestureHint>>

    /** Zapamatuje nápovědu jako viděnou. Neblokuje. */
    fun markGestureHintSeen(hint: GestureHint)

    /** Volby, které patří jednomu účtu ([AccountSettings]); stejný [slot] vrací tutéž instanci. */
    fun forAccount(slot: AccountSlot): AccountSettings

    /**
     * Do jakého jazyka se překládají zprávy; `null` = jazyk aplikace (výchozí). Platí pro celou
     * aplikaci, ne pro jeden chat: kdo si jednou vybere angličtinu, čte v ní i další překlady.
     */
    val translationLanguage: StateFlow<String?>

    /** Uloží jazyk překladu, `null` ho vrátí na jazyk aplikace. Neblokuje. */
    fun setTranslationLanguage(code: String?)

    /**
     * Překládat zprávy v telefonu (`core/translation`) místo na serveru — text neodchází
     * z telefonu. Výchozí `false`: první překlad v telefonu chce stáhnout jazykové balíčky.
     */
    val translateOnDevice: StateFlow<Boolean>

    fun setTranslateOnDevice(onDevice: Boolean)

    /**
     * Automaticky odstraňovat sledovací parametry (UTM, click ID, YouTube si atd.) z odkazů
     * při odesílání, otevírání a kopírování. Výchozí `true`.
     */
    val stripTrackingParameters: StateFlow<Boolean>

    /**
     * Diskrétní čtení: otevřená konverzace NEHLÁSÍ přečtení (`viewMessages`) ani „píše…"
     * (`sendChatAction`). Přečtení odejde, až uživatel v chatu sám něco pošle, nebo ťukne na
     * „Označit jako přečtené". Výchozí `false`.
     */
    val discreetReading: StateFlow<Boolean>

    /** Zapne/vypne diskrétní čtení. Neblokuje, jako [recordRecentEmoji]. */
    fun setDiscreetReading(enabled: Boolean)

    /** Zapne nebo vypne odstraňování sledovacích parametrů. Neblokuje. */
    fun setStripTrackingParameters(enabled: Boolean)

    /**
     * Jak dlouho držet stažená média, na která se nesáhlo (Nastavení → Úložiště). Výchozí
     * [KeepMedia.Forever] — aplikace bez výslovného přání nic nemaže.
     */
    val keepMedia: StateFlow<KeepMedia>

    /** Uloží dobu uchování médií. Neblokuje. */
    fun setKeepMedia(keep: KeepMedia)

    /**
     * Strop velikosti stažených médií (Nastavení → Úložiště). Výchozí [CacheLimit.None] —
     * aplikace bez výslovného přání nic nemaže.
     */
    val cacheLimit: StateFlow<CacheLimit>

    /** Uloží strop mezipaměti. Neblokuje. */
    fun setCacheLimit(limit: CacheLimit)

    /**
     * Webové odkazy otevírat uvnitř aplikace (Custom Tabs / `SFSafariViewController`), ne
     * v prohlížeči. Výchozí `true`, jako v oficiálním klientovi; odkaz, který si vezme jiná
     * aplikace (YouTube), jde do ní v obou režimech — viz `UrlOpener`.
     */
    val openLinksInApp: StateFlow<Boolean>

    /** Zapne nebo vypne otevírání odkazů v aplikaci. Neblokuje. */
    fun setOpenLinksInApp(enabled: Boolean)

    /**
     * Dvojité ťuknutí na zprávu přidá (a znovu odebere) rychlou reakci. Výchozí `true`, jako
     * v oficiálním klientovi. Kterou reakci, je nastavení účtu na serveru (`QuickReaction`).
     */
    val doubleTapReaction: StateFlow<Boolean>

    /** Zapne nebo vypne rychlou reakci dvojitým ťuknutím. Neblokuje. */
    fun setDoubleTapReaction(enabled: Boolean)

    /**
     * Pruh „Před rokem" nad konverzací: o čem se v chatu psalo v tentýž den před rokem (nebo
     * před víc lety). Výchozí `true`. Viz `ConversationOnThisDay`.
     */
    val onThisDay: StateFlow<Boolean>

    /** Zapne nebo vypne pruh „Před rokem". Neblokuje. */
    fun setOnThisDay(enabled: Boolean)

    /**
     * Pruhy „Před rokem" zavřené DNES, jako „den:chat" (den = `LocalDate.toEpochDays`). Zavřený
     * pruh se týž den neukáže znovu; záznamy jiných dnů se při dalším zavření zahodí, takže
     * seznam nikdy nenaroste přes chaty jednoho dne.
     */
    val onThisDayDismissed: StateFlow<Set<String>>

    /** Zavře pruh „Před rokem" chatu [chatId] na den [epochDay]. Neblokuje. */
    fun dismissOnThisDay(epochDay: Long, chatId: Long)
}

/** Klíč zavřeného pruhu „Před rokem" v [AppSettings.onThisDayDismissed]. */
fun onThisDayKey(epochDay: Long, chatId: Long): String = "$epochDay:$chatId"

/** Výchozí velikost písma zpráv (sp) — `bodyLarge`, jak ho zprávy měly odjakživa. */
const val DEFAULT_MESSAGE_TEXT_SIZE = 16

/** Nabízené velikosti písma zpráv (sp); výchozí stojí uprostřed. */
val MESSAGE_TEXT_SIZES = 12..20

/** Výchozí počet řádků náhledu zprávy v seznamu chatů. */
const val DEFAULT_CHAT_PREVIEW_LINES = 1

/** Nabízené počty řádků náhledu zprávy. */
val CHAT_PREVIEW_LINES = 1..3

/** Výchozí delší hrana samolepky ve zprávě (dp). Telegram je kreslí zhruba takhle velké. */
const val DEFAULT_STICKER_SIZE = 160

/** Rozsah velikosti samolepek (dp). */
val STICKER_SIZES = 100..200

/** Krok velikosti samolepek na posuvníku (dp). */
const val STICKER_SIZE_STEP = 20

/** Výchozí měřítko rozhraní (%): hustota, jakou okno dostalo od systému. */
const val DEFAULT_UI_SCALE = 100

/** Nabízená měřítka rozhraní (%): pod 100 hustší rozhraní na velký monitor, nad 100 větší. */
val UI_SCALES = 70..150

/** Krok měřítka rozhraní na posuvníku (%). */
const val UI_SCALE_STEP = 10

/** Kolik nedávných emoji se drží. Zhruba pět řádků mřížky na telefonu. */
const val MAX_RECENT_EMOJIS = 40

/**
 * Kolik chatů si [AppSettings.chatAccounts] pamatuje. Víc chatů, do kterých se píše z víc účtů,
 * skoro nikdo nemá; nejstarší volba vypadne a chat se pak otevře jako bez ní.
 */
const val MAX_CHAT_ACCOUNTS = 200

private val NO_CHAT_ACCOUNTS: StateFlow<Map<Long, AccountSlot>> = MutableStateFlow(emptyMap())

/** Část výběru: emoji se vkládají do textu, samolepky se posílají. */
enum class ExpressionMode { Emoji, Stickers, Gifs }

/** Co nahrává tlačítko v prázdném poli. */
enum class RecordMode { Voice, VideoNote }

/**
 * [AppSettings] nad DataStore Preferences.
 *
 * Hodnoty se ukládají jako **název** výčtu, ne pořadí — přidání nové hodnoty doprostřed by
 * jinak tiše změnilo význam uložených dat. Neznámý název (hodnota z novější verze aplikace
 * po návratu ke starší) spadne na výchozí.
 *
 * Soubor čte a zapisuje [PreferencesStore] (jediný odběr, viz tam); ucelené skupiny voleb
 * ([SavedListSettings], [AiSettings], [DisplaySettings], [PlaybackSettings]) a volby účtu
 * ([DataStoreAccountSettings]) jsou vlastní třídy nad týmž úložištěm.
 */
internal class DataStoreAppSettings private constructor(
    private val store: PreferencesStore,
) : StoredSettings(store),
    AppSettings,
    SavedListSettings by DataStoreSavedListSettings(store),
    AiSettings by DataStoreAiSettings(store),
    DisplaySettings by DataStoreDisplaySettings(store),
    PlaybackSettings by DataStorePlaybackSettings(store) {

    constructor(dataStore: DataStore<Preferences>, scope: CoroutineScope) : this(PreferencesStore(dataStore, scope))

    override val expressionMode: StateFlow<ExpressionMode> = value(ExpressionMode.Emoji) { preferences ->
        ExpressionMode.entries.firstOrNull { it.name == preferences[EXPRESSION_MODE] } ?: ExpressionMode.Emoji
    }

    override suspend fun setExpressionMode(mode: ExpressionMode) {
        edit { it[EXPRESSION_MODE] = mode.name }
    }

    override val recordMode: StateFlow<RecordMode> = value(RecordMode.Voice) { preferences ->
        RecordMode.entries.firstOrNull { it.name == preferences[RECORD_MODE] } ?: RecordMode.Voice
    }

    override suspend fun setRecordMode(mode: RecordMode) {
        edit { it[RECORD_MODE] = mode.name }
    }

    override val lastStickerTab: StateFlow<String?> = value(null) { preferences -> preferences[LAST_STICKER_TAB] }

    override fun setLastStickerTab(key: String) {
        scope.launch { edit { it[LAST_STICKER_TAB] = key } }
    }

    override val recentEmojis: StateFlow<List<String>> = value(emptyList()) { preferences ->
        preferences[RECENT_EMOJIS]?.decodeEmojis().orEmpty()
    }

    override fun recordRecentEmoji(emoji: String) {
        scope.launch {
            // Čte a zapisuje se uvnitř `edit`: dvě rychlá ťuknutí za sebou se nepřepíšou navzájem.
            edit { preferences ->
                val current = preferences[RECENT_EMOJIS]?.decodeEmojis().orEmpty()
                val updated = (listOf(emoji) + current.filterNot { it == emoji }).take(MAX_RECENT_EMOJIS)
                preferences[RECENT_EMOJIS] = updated.joinToString(EMOJI_SEPARATOR)
            }
        }
    }

    override val emojiSkinTones: StateFlow<Map<String, String>> = value(emptyMap()) { preferences ->
        preferences[EMOJI_SKIN_TONES]?.decodeTones().orEmpty()
    }

    override fun setEmojiSkinTone(base: String, variant: String?) {
        scope.launch {
            edit { preferences ->
                val current = preferences[EMOJI_SKIN_TONES]?.decodeTones().orEmpty()
                val updated = if (variant == null || variant == base) current - base else current + (base to variant)
                preferences[EMOJI_SKIN_TONES] = updated.entries.joinToString(TONE_ENTRY_SEPARATOR) { (k, v) ->
                    k + TONE_PAIR_SEPARATOR + v
                }
            }
        }
    }

    override val themeMode: StateFlow<ThemeMode?> = value(null) { preferences ->
        ThemeMode.entries.firstOrNull { it.name == preferences[THEME_MODE] }
    }

    override fun setThemeMode(mode: ThemeMode?) {
        scope.launch {
            edit { preferences ->
                if (mode == null) preferences.remove(THEME_MODE) else preferences[THEME_MODE] = mode.name
            }
        }
    }

    override val dynamicColor: StateFlow<Boolean?> = value(null) { preferences ->
        preferences[DYNAMIC_COLOR]
    }

    override fun setDynamicColor(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[DYNAMIC_COLOR] = enabled }
        }
    }

    override val themeColor: StateFlow<ThemeColor?> = value(null) { preferences ->
        ThemeColor.entries.firstOrNull { it.name == preferences[THEME_COLOR] }
    }

    override fun setThemeColor(color: ThemeColor) {
        scope.launch {
            edit { preferences -> preferences[THEME_COLOR] = color.name }
        }
    }

    override val profilePaneAnchor: StateFlow<ProfilePaneAnchor?> = value(null) { preferences ->
        ProfilePaneAnchor.entries.firstOrNull { it.name == preferences[PROFILE_PANE_ANCHOR] }
    }

    override fun setProfilePaneAnchor(anchor: ProfilePaneAnchor) {
        scope.launch {
            edit { preferences ->
                if (anchor == ProfilePaneAnchor.Default) preferences.remove(PROFILE_PANE_ANCHOR) else preferences[PROFILE_PANE_ANCHOR] = anchor.name
            }
        }
    }

    override val listPaneAnchor: StateFlow<ListPaneAnchor?> = value(null) { preferences ->
        ListPaneAnchor.entries.firstOrNull { it.name == preferences[LIST_PANE_ANCHOR] }
    }

    override fun setListPaneAnchor(anchor: ListPaneAnchor) {
        scope.launch {
            edit { preferences ->
                if (anchor == ListPaneAnchor.Default) preferences.remove(LIST_PANE_ANCHOR) else preferences[LIST_PANE_ANCHOR] = anchor.name
            }
        }
    }

    override val savedMessagesAsChats: StateFlow<Boolean> = value(false) { preferences ->
        preferences[SAVED_MESSAGES_AS_CHATS] ?: false
    }

    override fun setSavedMessagesAsChats(asChats: Boolean) {
        scope.launch {
            edit { preferences -> preferences[SAVED_MESSAGES_AS_CHATS] = asChats }
        }
    }

    override val chatAccounts: StateFlow<Map<Long, AccountSlot>> = value(emptyMap()) { preferences ->
        preferences[CHAT_ACCOUNTS]?.decodeChatAccounts().orEmpty()
    }

    override fun recordChatAccount(chatId: Long, slot: AccountSlot) {
        scope.launch {
            edit { preferences ->
                val current = preferences[CHAT_ACCOUNTS]?.decodeChatAccounts().orEmpty()
                if (current.entries.firstOrNull()?.let { it.key == chatId && it.value == slot } == true) return@edit
                val updated = (listOf(chatId to slot) + current.filterKeys { it != chatId }.toList()).take(MAX_CHAT_ACCOUNTS)
                preferences[CHAT_ACCOUNTS] = updated.joinToString(KEYBOARD_ENTRY_SEPARATOR) { (chat, account) ->
                    "$chat$TONE_PAIR_SEPARATOR${account.id}"
                }
            }
        }
    }

    override val chatListAllAccounts: StateFlow<Boolean> = value(false) { preferences ->
        preferences[CHAT_LIST_ALL_ACCOUNTS] ?: false
    }

    override fun setChatListAllAccounts(all: Boolean) {
        scope.launch {
            edit { preferences -> if (all) preferences[CHAT_LIST_ALL_ACCOUNTS] = true else preferences.remove(CHAT_LIST_ALL_ACCOUNTS) }
        }
    }

    override val chatSwipeActions: StateFlow<ChatSwipeActions> = value(ChatSwipeActions()) { preferences ->
        val default = ChatSwipeActions()
        ChatSwipeActions(
            right = ChatSwipeAction.entries.firstOrNull { it.name == preferences[CHAT_SWIPE_RIGHT] } ?: default.right,
            left = ChatSwipeAction.entries.firstOrNull { it.name == preferences[CHAT_SWIPE_LEFT] } ?: default.left,
        )
    }

    override fun setChatSwipeActions(actions: ChatSwipeActions) {
        val default = ChatSwipeActions()
        scope.launch {
            edit { preferences ->
                if (actions.right == default.right) preferences.remove(CHAT_SWIPE_RIGHT) else preferences[CHAT_SWIPE_RIGHT] = actions.right.name
                if (actions.left == default.left) preferences.remove(CHAT_SWIPE_LEFT) else preferences[CHAT_SWIPE_LEFT] = actions.left.name
            }
        }
    }

    override val autoDownload: StateFlow<AutoDownloadSettings> = value(AutoDownloadSettings(), ::readAutoDownload)

    private fun readAutoDownload(preferences: Preferences): AutoDownloadSettings {
        val default = AutoDownloadSettings()
        fun level(key: Preferences.Key<String>, fallback: AutoDownloadLevel) =
            AutoDownloadLevel.entries.firstOrNull { it.name == preferences[key] } ?: fallback
        return AutoDownloadSettings(
            wifi = level(AUTO_DOWNLOAD_WIFI, default.wifi),
            mobile = level(AUTO_DOWNLOAD_MOBILE, default.mobile),
            roaming = level(AUTO_DOWNLOAD_ROAMING, default.roaming),
        )
    }

    override suspend fun loadedAutoDownload(): AutoDownloadSettings =
        readAutoDownload(current())

    override fun setAutoDownload(settings: AutoDownloadSettings) {
        scope.launch { updateAutoDownload { settings } }
    }

    override suspend fun updateAutoDownload(transform: (AutoDownloadSettings) -> AutoDownloadSettings) {
        val default = AutoDownloadSettings()
        edit { preferences ->
            val settings = transform(readAutoDownload(preferences))
            fun put(key: Preferences.Key<String>, level: AutoDownloadLevel, fallback: AutoDownloadLevel) {
                if (level == fallback) preferences.remove(key) else preferences[key] = level.name
            }
            put(AUTO_DOWNLOAD_WIFI, settings.wifi, default.wifi)
            put(AUTO_DOWNLOAD_MOBILE, settings.mobile, default.mobile)
            put(AUTO_DOWNLOAD_ROAMING, settings.roaming, default.roaming)
        }
    }

    override val syncedPreferences: StateFlow<Map<String, JsonPrimitive>?> = loadedValue { preferences ->
        SYNCED_KEYS.mapNotNull { key -> key.read(preferences)?.let { key.name to it } }.toMap()
    }

    override suspend fun applySyncedPreferences(values: Map<String, JsonPrimitive?>) {
        edit { preferences ->
            values.forEach { (name, value) ->
                val key = SYNCED_KEYS.firstOrNull { it.name == name } ?: return@forEach
                if (value == null) key.remove(preferences) else key.write(preferences, value)
            }
        }
    }

    override val quietHours: StateFlow<QuietHours> = value(QuietHours()) { preferences ->
        val default = QuietHours()
        // Čas mimo den (poškozený nebo cizí zápis) spadne na výchozí, jinak by úsek nedával smysl.
        fun minute(key: Preferences.Key<Int>, fallback: Int) =
            preferences[key]?.takeIf { it in 0 until MINUTES_PER_DAY } ?: fallback
        QuietHours(
            enabled = preferences[QUIET_HOURS_ENABLED] ?: default.enabled,
            start = minute(QUIET_HOURS_START, default.start),
            end = minute(QUIET_HOURS_END, default.end),
        )
    }

    override fun setQuietHours(quietHours: QuietHours) {
        val default = QuietHours()
        scope.launch {
            edit { preferences ->
                if (quietHours.enabled == default.enabled) preferences.remove(QUIET_HOURS_ENABLED) else preferences[QUIET_HOURS_ENABLED] = quietHours.enabled
                if (quietHours.start == default.start) preferences.remove(QUIET_HOURS_START) else preferences[QUIET_HOURS_START] = quietHours.start
                if (quietHours.end == default.end) preferences.remove(QUIET_HOURS_END) else preferences[QUIET_HOURS_END] = quietHours.end
            }
        }
    }

    override val replaceEmoticons: StateFlow<Boolean> = value(true) { preferences ->
        preferences[REPLACE_EMOTICONS] ?: true
    }

    override fun setReplaceEmoticons(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[REPLACE_EMOTICONS] = enabled }
        }
    }

    override val dismissedUpdateVersionCode: StateFlow<Int?> = value(null) { preferences ->
        preferences[DISMISSED_UPDATE_VERSION_CODE]
    }

    override val seenGestureHints: StateFlow<Set<GestureHint>> = value(emptySet()) { preferences ->
        preferences[SEEN_GESTURE_HINTS].decodeHints()
    }

    override fun markGestureHintSeen(hint: GestureHint) {
        if (hint in seenGestureHints.value) return
        scope.launch {
            edit { preferences ->
                preferences[SEEN_GESTURE_HINTS] = (preferences[SEEN_GESTURE_HINTS].decodeHints() + hint)
                    .joinToString(" ") { it.name }
            }
        }
    }

    /** Názvy oddělené mezerou; neznámý název (novější verze aplikace) se zahodí. */
    private fun String?.decodeHints(): Set<GestureHint> =
        orEmpty().split(' ').mapNotNullTo(LinkedHashSet()) { name -> GestureHint.entries.firstOrNull { it.name == name } }

    override fun dismissUpdate(versionCode: Int) {
        scope.launch {
            edit { preferences -> preferences[DISMISSED_UPDATE_VERSION_CODE] = versionCode }
        }
    }

    override val translationLanguage: StateFlow<String?> = value(null) { preferences ->
        preferences[TRANSLATION_LANGUAGE]
    }

    override fun setTranslationLanguage(code: String?) {
        scope.launch {
            edit { preferences ->
                if (code == null) preferences.remove(TRANSLATION_LANGUAGE) else preferences[TRANSLATION_LANGUAGE] = code
            }
        }
    }

    override val translateOnDevice: StateFlow<Boolean> = value(false) { preferences ->
        preferences[TRANSLATE_ON_DEVICE] ?: false
    }

    override fun setTranslateOnDevice(onDevice: Boolean) {
        scope.launch {
            edit { preferences -> preferences[TRANSLATE_ON_DEVICE] = onDevice }
        }
    }

    override val discreetReading: StateFlow<Boolean> = value(false) { preferences ->
        preferences[DISCREET_READING] ?: false
    }

    override fun setDiscreetReading(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[DISCREET_READING] = enabled }
        }
    }

    override val stripTrackingParameters: StateFlow<Boolean> = value(true) { preferences ->
        preferences[STRIP_TRACKING_PARAMETERS] ?: true
    }

    override fun setStripTrackingParameters(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[STRIP_TRACKING_PARAMETERS] = enabled }
        }
    }

    override val keepMedia: StateFlow<KeepMedia> = value(KeepMedia.Forever) { preferences ->
        KeepMedia.entries.firstOrNull { it.name == preferences[KEEP_MEDIA] } ?: KeepMedia.Forever
    }

    override fun setKeepMedia(keep: KeepMedia) {
        scope.launch {
            edit { preferences -> preferences[KEEP_MEDIA] = keep.name }
        }
    }

    override val cacheLimit: StateFlow<CacheLimit> = value(CacheLimit.None) { preferences ->
        CacheLimit.entries.firstOrNull { it.name == preferences[CACHE_LIMIT] } ?: CacheLimit.None
    }

    override fun setCacheLimit(limit: CacheLimit) {
        scope.launch {
            edit { preferences -> preferences[CACHE_LIMIT] = limit.name }
        }
    }

    override val openLinksInApp: StateFlow<Boolean> = value(true) { preferences ->
        preferences[OPEN_LINKS_IN_APP] ?: true
    }

    override fun setOpenLinksInApp(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[OPEN_LINKS_IN_APP] = enabled }
        }
    }

    override val doubleTapReaction: StateFlow<Boolean> = value(true) { preferences ->
        preferences[DOUBLE_TAP_REACTION] ?: true
    }

    override fun setDoubleTapReaction(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[DOUBLE_TAP_REACTION] = enabled }
        }
    }

    override val onThisDay: StateFlow<Boolean> = value(true) { preferences ->
        preferences[ON_THIS_DAY] ?: true
    }

    override fun setOnThisDay(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[ON_THIS_DAY] = enabled }
        }
    }

    override val onThisDayDismissed: StateFlow<Set<String>> = value(emptySet()) { preferences ->
        preferences[ON_THIS_DAY_DISMISSED].orEmpty().split(" ").filter { it.isNotEmpty() }.toSet()
    }

    override fun dismissOnThisDay(epochDay: Long, chatId: Long) {
        scope.launch {
            edit { preferences ->
                // Jen dnešní záznamy: včerejší zavření už nic neznamená.
                val today = preferences[ON_THIS_DAY_DISMISSED].orEmpty().split(" ")
                    .filter { it.startsWith("$epochDay:") }
                preferences[ON_THIS_DAY_DISMISSED] = (today + onThisDayKey(epochDay, chatId)).distinct().joinToString(" ")
            }
        }
    }

    /** `základ:varianta` oddělené středníkem. Ani dvojtečka, ani středník v žádném emoji nejsou. */
    private fun String.decodeTones(): Map<String, String> =
        split(TONE_ENTRY_SEPARATOR)
            .mapNotNull { entry ->
                val parts = entry.split(TONE_PAIR_SEPARATOR, limit = 2)
                if (parts.size == 2 && parts[0].isNotEmpty() && parts[1].isNotEmpty()) parts[0] to parts[1] else null
            }
            .toMap()

    private val accounts = MutableStateFlow<Map<AccountSlot, AccountSettings>>(emptyMap())

    /** Kontejner účtu se ptá jednou; mapa jen hlídá, aby dva dotazy neodebíraly soubor dvakrát. */
    override fun forAccount(slot: AccountSlot): AccountSettings =
        accounts.updateAndGet { if (slot in it) it else it + (slot to DataStoreAccountSettings(slot, store)) }.getValue(slot)

    /*
     * Seznam jako jeden řetězec oddělený mezerou. `stringSetPreferencesKey` by ztratil pořadí,
     * a na tom tady záleží. Mezera v žádném emoji není (ani ve složeninách přes ZWJ).
     */
    private fun String.decodeEmojis(): List<String> = split(EMOJI_SEPARATOR).filter { it.isNotEmpty() }

    /** „id:slot id:slot" od nejnovějšího ([chatAccounts]); neplatná položka vypadne. */
    private fun String.decodeChatAccounts(): Map<Long, AccountSlot> =
        split(KEYBOARD_ENTRY_SEPARATOR).mapNotNull { entry ->
            val parts = entry.split(TONE_PAIR_SEPARATOR, limit = 2)
            val chat = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val slot = AccountSlot.parse(parts.getOrNull(1)) ?: return@mapNotNull null
            chat to slot
        }.toMap(LinkedHashMap())

}

/**
 * DataStore nad souborem [path].
 *
 * Musí vzniknout **jednou za proces** (v Koinu jako `single`) — dvě instance nad týmž souborem
 * DataStore odmítne. Přípona `.preferences_pb` je povinná.
 */
fun createSettingsDataStore(path: String): DataStore<Preferences> =
    PreferenceDataStoreFactory.createWithPath(produceFile = { path.toPath() })

/** Název souboru nastavení; adresář dodává platforma (`settingsFilePath`). */
const val SETTINGS_FILE_NAME = "app_settings.preferences_pb"

/** Seznamy uložené jako JSON (záložky, odložené chaty); neznámá pole z novější verze se přeskočí. */
internal val storedListJson = Json { ignoreUnknownKeys = true }

/** Klíč DataStore, který se synchronizuje: čtení a zápis přes JSON podle typu. */
internal sealed class SyncedKey(val name: String) {
    abstract fun read(preferences: Preferences): JsonPrimitive?

    abstract fun write(preferences: MutablePreferences, value: JsonPrimitive)

    abstract fun remove(preferences: MutablePreferences)

    class Text(private val key: Preferences.Key<String>) : SyncedKey(key.name) {
        override fun read(preferences: Preferences) = preferences[key]?.let(::JsonPrimitive)
        override fun write(preferences: MutablePreferences, value: JsonPrimitive) {
            if (value.isString) preferences[key] = value.content
        }
        override fun remove(preferences: MutablePreferences) {
            preferences.remove(key)
        }
    }

    class Number(private val key: Preferences.Key<Int>) : SyncedKey(key.name) {
        override fun read(preferences: Preferences) = preferences[key]?.let(::JsonPrimitive)
        override fun write(preferences: MutablePreferences, value: JsonPrimitive) {
            value.intOrNull?.let { preferences[key] = it }
        }
        override fun remove(preferences: MutablePreferences) {
            preferences.remove(key)
        }
    }

    class Flag(private val key: Preferences.Key<Boolean>) : SyncedKey(key.name) {
        override fun read(preferences: Preferences) = preferences[key]?.let(::JsonPrimitive)
        override fun write(preferences: MutablePreferences, value: JsonPrimitive) {
            value.booleanOrNull?.let { preferences[key] = it }
        }
        override fun remove(preferences: MutablePreferences) {
            preferences.remove(key)
        }
    }
}

/**
 * Množina id uložená jako čísla oddělená mezerou (zamčené a překládané chaty, skryté
 * „Před rokem", boti s potvrzenou mini aplikací). Pořadí zápisu zůstává.
 */
internal fun Preferences.ids(key: Preferences.Key<String>): Set<Long> =
    this[key]?.split(' ')?.mapNotNullTo(LinkedHashSet()) { it.toLongOrNull() }.orEmpty()

/** Zapíše množinu [ids] pod [key]; prázdná klíč smaže. */
internal fun MutablePreferences.writeIds(key: Preferences.Key<String>, ids: Collection<Long>) {
    if (ids.isEmpty()) remove(key) else this[key] = ids.joinToString(" ")
}

/** Přidá [id] do množiny pod [key] ([present]), nebo ho z ní odebere. */
internal fun MutablePreferences.markId(key: Preferences.Key<String>, id: Long, present: Boolean) {
    val current = ids(key)
    writeIds(key, if (present) current + id else current - id)
}
