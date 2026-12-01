package eu.tintera.plume.core.settings

import kotlinx.serialization.json.booleanOrNull
import eu.tintera.plume.ui.tokens.ThemeColor
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.Json
import eu.tintera.plume.core.bookmarks.MessageBookmark
import eu.tintera.plume.core.drafts.CommentDraftThread
import eu.tintera.plume.core.snooze.ChatSnooze
import eu.tintera.plume.core.video.VideoPosition
import eu.tintera.plume.core.chatcolor.StoredChatColor
import eu.tintera.plume.core.chatlabels.StoredChatLabel
import eu.tintera.plume.core.chatlabels.StoredLabelAssignment
import eu.tintera.plume.core.shortcuts.TextShortcut
import eu.tintera.plume.core.ai.AiModels
import eu.tintera.plume.core.ai.AiProvider
import eu.tintera.plume.core.ai.AiTask
import eu.tintera.plume.core.ai.LiteRtModel
import eu.tintera.plume.core.audio.VoiceSpeed
import eu.tintera.plume.core.adaptive.ListPaneAnchor
import eu.tintera.plume.core.adaptive.ProfilePaneAnchor
import eu.tintera.plume.core.accounts.AccountSlot
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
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
interface AppSettings {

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

    val messageBookmarks: StateFlow<List<MessageBookmark>>

    /** Uloží záložky. Neblokuje. */
    fun setMessageBookmarks(bookmarks: List<MessageBookmark>)

    /**
     * Vlákna komentářů, ve kterých se psal koncept, všech účtů; spravuje je
     * [eu.tintera.plume.core.drafts.CommentDrafts] (TDLib koncepty vláken nehlásí).
     */
    val commentDraftThreads: StateFlow<List<CommentDraftThread>>

    /** Uloží vlákna s konceptem. Neblokuje. */
    fun setCommentDraftThreads(threads: List<CommentDraftThread>)

    /** Odložené chaty všech účtů; filtruje a spravuje je [eu.tintera.plume.core.snooze.ChatSnoozes]. */
    val chatSnoozes: StateFlow<List<ChatSnooze>>

    /** Uloží odložené chaty. Neblokuje. */
    fun setChatSnoozes(snoozes: List<ChatSnooze>)

    /** Kde se přestalo sledovat delší videa; spravuje je [eu.tintera.plume.core.video.VideoPositions]. */
    val videoPositions: StateFlow<List<VideoPosition>>

    /**
     * Upraví pozice videí. Neblokuje. Úprava běží nad ULOŽENÝM stavem (uvnitř `edit`), ne nad
     * [videoPositions] — zápisy přicházejí rychle za sebou (odlistování, zavření prohlížeče)
     * a ze zastaralé kopie by se navzájem přepsaly.
     */
    fun updateVideoPositions(transform: (List<VideoPosition>) -> List<VideoPosition>)

    /** Barvy konverzací všech účtů; filtruje a spravuje je [eu.tintera.plume.core.chatcolor.ChatColors]. */
    val chatColors: StateFlow<List<StoredChatColor>>

    /** Uloží barvy konverzací. Neblokuje. */
    fun setChatColors(colors: List<StoredChatColor>)

    /** Štítky chatů všech účtů; filtruje a spravuje je [eu.tintera.plume.core.chatlabels.ChatLabels]. */
    val chatLabels: StateFlow<List<StoredChatLabel>>

    /** Uloží štítky. Neblokuje. */
    fun setChatLabels(labels: List<StoredChatLabel>)

    /** Které chaty mají který štítek (všechny účty). */
    val labelAssignments: StateFlow<List<StoredLabelAssignment>>

    /** Uloží přiřazení štítků. Neblokuje. */
    fun setLabelAssignments(assignments: List<StoredLabelAssignment>)

    /** Vlastní textové zkratky („/adresa" → text), společné pro všechny účty. */
    val textShortcuts: StateFlow<List<TextShortcut>>

    /** Uloží textové zkratky. Neblokuje. */
    fun setTextShortcuts(shortcuts: List<TextShortcut>)

    /**
     * Hotové přepisy hlasovek a koleček z modelu v telefonu, všech účtů; filtruje a spravuje je
     * [eu.tintera.plume.features.conversation.LocalTranscripts].
     */
    val storedTranscripts: StateFlow<List<StoredTranscript>>

    /** Uloží přepisy. Neblokuje. */
    fun setStoredTranscripts(transcripts: List<StoredTranscript>)

    /**
     * Hotové popisy fotek z modelu v telefonu, všech účtů; filtruje a spravuje je
     * [eu.tintera.plume.features.media.PhotoDescriptions].
     */
    val storedPhotoDescriptions: StateFlow<List<StoredPhotoDescription>>

    /** Uloží popisy fotek. Neblokuje. */
    fun setStoredPhotoDescriptions(descriptions: List<StoredPhotoDescription>)

    /**
     * Posudky triáže chatů („čeká na odpověď") všech účtů, aby se po restartu nepřečtené chaty
     * neposuzovaly znovu; spravuje je `ChatTriage`.
     */
    val storedTriageVerdicts: StateFlow<List<StoredTriageVerdict>>

    /** Uloží posudky triáže. Neblokuje. */
    fun setStoredTriageVerdicts(verdicts: List<StoredTriageVerdict>)

    /** Tiché hodiny notifikací (Nastavení → Notifikace). Jen v zařízení, nesynchronizují se. */
    val quietHours: StateFlow<QuietHours>

    /** Uloží tiché hodiny; výchozí hodnoty se neukládají. Neblokuje. */
    fun setQuietHours(quietHours: QuietHours)

    /**
     * Experimentální funkce s jazykovým modelem v zařízení (shrnutí konverzace, viz `core/ai`).
     *
     * Výchozí je `false`: model má gigabajty a funkce je jen pro toho, kdo o ni stojí.
     */
    val onDeviceAiEnabled: StateFlow<Boolean>

    /** Zapne/vypne funkce s modelem v zařízení. Neblokuje, jako [recordRecentEmoji]. */
    fun setOnDeviceAiEnabled(enabled: Boolean)

    /**
     * Nabízet návrhy odpovědi od modelu v zařízení.
     *
     * Vlastní volba vedle [onDeviceAiEnabled]: shrnutí se otevírá vědomě, kdežto návrhy vyskakují
     * samy pod rozhovorem, takže o ně nemusí stát ani ten, kdo shrnutí používá rád.
     * Výchozí `false`.
     */
    val replySuggestionsEnabled: StateFlow<Boolean>

    /** Zapne/vypne návrhy odpovědi. Neblokuje, jako [recordRecentEmoji]. */
    fun setReplySuggestionsEnabled(enabled: Boolean)

    /**
     * Varovat u příchozí zprávy, která vypadá jako podvod (posouzení modelem v zařízení, viz
     * `ScamWarnings`). Vlastní volba ze stejného důvodu jako [replySuggestionsEnabled]: model
     * běží sám, bez ťuknutí, a stojí baterii. Výchozí `false`.
     */
    val scamWarningsEnabled: StateFlow<Boolean>

    /** Zapne/vypne varování před podvody. Neblokuje, jako [recordRecentEmoji]. */
    fun setScamWarningsEnabled(enabled: Boolean)

    /**
     * Popisovat fotky z chatů modelem v zařízení předem, na pozadí — jen na nabíječce (viz
     * `BackgroundPhotoDescriber`), aby šly najít podle toho, co na nich je. Výchozí `false`:
     * model běží sám bez ťuknutí a stahuje fotky.
     */
    val backgroundPhotoDescriptions: StateFlow<Boolean>

    fun setBackgroundPhotoDescriptions(enabled: Boolean)

    /**
     * Odznak „čeká na odpověď" v seznamu chatů (posouzení modelem v zařízení, viz `ChatTriage`).
     * Vlastní volba ze stejného důvodu jako [scamWarningsEnabled]: model běží sám, bez ťuknutí.
     * Výchozí `false`.
     */
    val chatTriageEnabled: StateFlow<Boolean>

    /** Zapne/vypne odznak „čeká na odpověď". Neblokuje, jako [recordRecentEmoji]. */
    fun setChatTriageEnabled(enabled: Boolean)

    /**
     * Ikonka u zprávy, ve které je termín, číslo účtu nebo zásilky, a sheet s akcemi
     * (`findMessageContext`). Na rozdíl od [scamWarningsEnabled] výchozí `true`: rozpoznávají
     * pravidla v telefonu, nic se nestahuje ani neposílá a model se přidá, jen když si AI
     * v zařízení uživatel zapnul.
     */
    val messageContextEnabled: StateFlow<Boolean>

    /** Zapne/vypne akce u zpráv. Neblokuje, jako [recordRecentEmoji]. */
    fun setMessageContextEnabled(enabled: Boolean)

    /**
     * Zapnuté modely v zařízení (Gemini Nano, Gemma, i oba), jejich volby a ruční přiřazení
     * úloh. Funkce s modelem si z toho vybírá přes `variantFor(AiTask…)`, ne přímo. Výchozí
     * Gemini Nano, stabilní plná, všechno automaticky.
     */
    val onDeviceAiModels: StateFlow<AiModels>

    /** Uloží modely a přiřazení. Neblokuje, jako [recordRecentEmoji]. */
    fun setOnDeviceAiModels(models: AiModels)

    /**
     * Stahovat modely v zařízení jen přes Wi-Fi (neplacenou síť)? Mají stovky megabajtů až
     * gigabajty, takže výchozí `true`: mimo Wi-Fi se Nastavení před stažením zeptá a stahování
     * jinak počká. Jen kde platforma placenou síť pozná (`MeteredNetwork`).
     */
    val modelDownloadWifiOnly: StateFlow<Boolean>

    /** Zapne/vypne stahování modelů jen přes Wi-Fi. Neblokuje, jako [recordRecentEmoji]. */
    fun setModelDownloadWifiOnly(enabled: Boolean)

    /**
     * Rychlost přehrávání hlasovek. Platí pro celou aplikaci, ne pro jednu hlasovku: kdo poslouchá
     * na 1,5×, chce tak poslouchat i tu další. Výchozí [VoiceSpeed.Normal].
     */
    val voiceSpeed: StateFlow<VoiceSpeed>

    /** Uloží rychlost přehrávání hlasovek. Neblokuje, jako [recordRecentEmoji]. */
    fun setVoiceSpeed(speed: VoiceSpeed)

    /**
     * Rychlost přehrávání videa v prohlížeči. Zvlášť od [voiceSpeed]: kdo poslouchá hlasovky
     * na 2×, nemusí tak chtít dívat i na video. Stupně jsou tytéž. Výchozí [VoiceSpeed.Normal].
     */
    val videoSpeed: StateFlow<VoiceSpeed>

    /** Uloží rychlost přehrávání videa. Neblokuje. */
    fun setVideoSpeed(speed: VoiceSpeed)

    /**
     * Přeskakovat ticho v hlasovkách a audiu (Media3 `skipSilenceEnabled`): pauzy se zkrátí, hlas
     * se nezrychlí ani nezkreslí. Volba uživatele, ne automatika — výchozí `false`. Jen tam, kde
     * to platforma umí (`skipSilenceSupported`).
     */
    val skipSilence: StateFlow<Boolean>

    /** Zapne nebo vypne přeskakování ticha. Neblokuje. */
    fun setSkipSilence(enabled: Boolean)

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
     * Velikost písma textu zpráv v sp (Nastavení → Vzhled), v rozsahu [MESSAGE_TEXT_SIZES].
     * Výchozí [DEFAULT_MESSAGE_TEXT_SIZE] — tatáž velikost jako `bodyLarge`.
     */
    val messageTextSize: StateFlow<Int>

    /** Uloží velikost písma zpráv; výchozí se neukládá. Neblokuje. */
    fun setMessageTextSize(size: Int)

    /**
     * Kolik řádků má náhled zprávy v seznamu chatů (Nastavení → Vzhled), v rozsahu
     * [CHAT_PREVIEW_LINES]. Výchozí [DEFAULT_CHAT_PREVIEW_LINES].
     */
    val chatPreviewLines: StateFlow<Int>

    /** Uloží počet řádků náhledu; výchozí se neukládá. Neblokuje. */
    fun setChatPreviewLines(lines: Int)

    /** Mezery mezi řádky seznamu chatů (Nastavení → Vzhled); bez nich je skupina souvislý panel. Výchozí ano. */
    val chatRowGaps: StateFlow<Boolean>

    /** Uloží volbu mezer; výchozí se neukládá. Neblokuje. */
    fun setChatRowGaps(gaps: Boolean)

    /**
     * Delší hrana samolepky ve zprávě v dp (Nastavení → Vzhled), v rozsahu [STICKER_SIZES].
     * Výchozí [DEFAULT_STICKER_SIZE].
     */
    val stickerSize: StateFlow<Int>

    /** Uloží velikost samolepek; výchozí se neukládá. Neblokuje. */
    fun setStickerSize(size: Int)

    /**
     * Měřítko celého rozhraní v procentech (Nastavení → Vzhled, jen desktop), v rozsahu
     * [UI_SCALES]. Výchozí [DEFAULT_UI_SCALE]. Patří monitoru, ne účtu — proto se nesynchronizuje.
     */
    val uiScale: StateFlow<Int>

    /** Uloží měřítko rozhraní; výchozí se neukládá. Neblokuje. */
    fun setUiScale(percent: Int)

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
 * **`dataStore.data` se odebírá JEDNOU a každý zápis počká, až ten odběr načte soubor**
 * ([preferences], [edit]). Obchází se tím chyba DataStore 1.2.x: nový odběr `data` čte úvodní
 * stav bez zámku, a když zrovna běží zápis, dostane STARÁ data s už zvýšenou verzí (zápis zvedá
 * verzi před zápisem souboru). Nová data se pak v odběru zahodí jako „už viděná"
 * (`dropWhile { version <= startState.version }`) a hodnota zůstane stará až do dalšího zápisu.
 * Opraveno v DataStore 1.3.0 (čtení bez zámku bere verzi z keše); do té doby se zápis do okna
 * úvodního čtení nesmí trefit — a s pěti odběry spuštěnými při vzniku a zápisem hned po něm se
 * pod zátěží trefoval.
 */
class DataStoreAppSettings(
    private val dataStore: DataStore<Preferences>,
    private val scope: CoroutineScope,
) : AppSettings {

    /**
     * Jediný odběr souboru; `null`, dokud se nenačte. Všechny hodnoty se z něj odvozují v paměti.
     *
     * Eagerly: čte se hned při startu aplikace, ne až při první obrazovce, která se zeptá.
     */
    private val preferences: StateFlow<Preferences?> = dataStore.data
        .stateIn(scope, SharingStarted.Eagerly, null)

    private fun <T> value(default: T, read: (Preferences) -> T): StateFlow<T> = preferences
        .map { it?.let(read) ?: default }
        .stateIn(scope, SharingStarted.Eagerly, default)

    /** Jako [value], ale `null`, dokud se soubor nenačte — kde výchozí hodnota nesmí nic prozradit. */
    private fun <T : Any> loadedValue(read: (Preferences) -> T): StateFlow<T?> = preferences
        .map { it?.let(read) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /**
     * Zápis, až je soubor načtený (viz dokumentace třídy). Po prvním načtení odběr sleduje keš
     * DataStore, a ta změnu nepropásne.
     */
    private suspend fun edit(transform: (MutablePreferences) -> Unit) {
        preferences.first { it != null }
        dataStore.edit(transform)
    }

    /**
     * Uložený stav TEĎ, i se zápisy, které právě doběhly — pro suspend čtení, podle kterých se
     * rozhoduje (`autoDownloadSync()`, `loadedAutoDownload()`).
     *
     * [preferences] na to nestačí: o zápisu se dozví až z odběru, který běží na jiném vlákně,
     * takže hned po `edit` ještě drží předchozí stav. `AutoDownloadSync` tak po zápisu `Synced`
     * přečetl `null` a místo ničeho stahoval ze serveru (viz `docs/poznatky/nastaveni.md`).
     * Jednorázové `data.first()` chybu DataStore 1.2.x z dokumentace třídy nemá: vezme keš
     * s aktuální verzí, a když zrovna běží zápis, soubor z posledního DOBĚHLÉHO zápisu. Zaseknout
     * se může jen odběr, který po úvodní hodnotě poslouchá dál.
     */
    private suspend fun current(): Preferences = dataStore.data.first()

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

    override val messageBookmarks: StateFlow<List<MessageBookmark>> = value(emptyList()) { preferences ->
        // Poškozený nebo cizí zápis nesmí shodit aplikaci; záložky se pak prostě nenačtou.
        preferences[MESSAGE_BOOKMARKS]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<MessageBookmark>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setMessageBookmarks(bookmarks: List<MessageBookmark>) {
        scope.launch {
            edit { preferences ->
                if (bookmarks.isEmpty()) preferences.remove(MESSAGE_BOOKMARKS) else preferences[MESSAGE_BOOKMARKS] = storedListJson.encodeToString(bookmarks)
            }
        }
    }

    override val commentDraftThreads: StateFlow<List<CommentDraftThread>> = value(emptyList()) { preferences ->
        preferences[COMMENT_DRAFT_THREADS]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<CommentDraftThread>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setCommentDraftThreads(threads: List<CommentDraftThread>) {
        scope.launch {
            edit { preferences ->
                if (threads.isEmpty()) {
                    preferences.remove(COMMENT_DRAFT_THREADS)
                } else {
                    preferences[COMMENT_DRAFT_THREADS] = storedListJson.encodeToString(threads)
                }
            }
        }
    }

    override val storedTranscripts: StateFlow<List<StoredTranscript>> = value(emptyList()) { preferences ->
        preferences[STORED_TRANSCRIPTS]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<StoredTranscript>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setStoredTranscripts(transcripts: List<StoredTranscript>) {
        scope.launch {
            edit { preferences ->
                if (transcripts.isEmpty()) {
                    preferences.remove(STORED_TRANSCRIPTS)
                } else {
                    preferences[STORED_TRANSCRIPTS] = storedListJson.encodeToString(transcripts)
                }
            }
        }
    }

    override val storedPhotoDescriptions: StateFlow<List<StoredPhotoDescription>> = value(emptyList()) { preferences ->
        preferences[STORED_PHOTO_DESCRIPTIONS]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<StoredPhotoDescription>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setStoredPhotoDescriptions(descriptions: List<StoredPhotoDescription>) {
        scope.launch {
            edit { preferences ->
                if (descriptions.isEmpty()) {
                    preferences.remove(STORED_PHOTO_DESCRIPTIONS)
                } else {
                    preferences[STORED_PHOTO_DESCRIPTIONS] = storedListJson.encodeToString(descriptions)
                }
            }
        }
    }

    override val storedTriageVerdicts: StateFlow<List<StoredTriageVerdict>> = value(emptyList()) { preferences ->
        preferences[STORED_TRIAGE_VERDICTS]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<StoredTriageVerdict>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setStoredTriageVerdicts(verdicts: List<StoredTriageVerdict>) {
        scope.launch {
            edit { preferences ->
                if (verdicts.isEmpty()) {
                    preferences.remove(STORED_TRIAGE_VERDICTS)
                } else {
                    preferences[STORED_TRIAGE_VERDICTS] = storedListJson.encodeToString(verdicts)
                }
            }
        }
    }

    override val chatSnoozes: StateFlow<List<ChatSnooze>> = value(emptyList()) { preferences ->
        preferences[CHAT_SNOOZES]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<ChatSnooze>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setChatSnoozes(snoozes: List<ChatSnooze>) {
        scope.launch {
            edit { preferences ->
                if (snoozes.isEmpty()) preferences.remove(CHAT_SNOOZES) else preferences[CHAT_SNOOZES] = storedListJson.encodeToString(snoozes)
            }
        }
    }

    override val videoPositions: StateFlow<List<VideoPosition>> = value(emptyList()) { preferences ->
        preferences.videoPositions()
    }

    override fun updateVideoPositions(transform: (List<VideoPosition>) -> List<VideoPosition>) {
        scope.launch {
            edit { preferences ->
                val updated = transform(preferences.videoPositions())
                if (updated.isEmpty()) preferences.remove(VIDEO_POSITIONS) else preferences[VIDEO_POSITIONS] = storedListJson.encodeToString(updated)
            }
        }
    }

    private fun Preferences.videoPositions(): List<VideoPosition> = this[VIDEO_POSITIONS]?.let { stored ->
        runCatching { storedListJson.decodeFromString<List<VideoPosition>>(stored) }.getOrNull()
    }.orEmpty()

    override val chatColors: StateFlow<List<StoredChatColor>> = value(emptyList()) { preferences ->
        preferences[CHAT_COLORS]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<StoredChatColor>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setChatColors(colors: List<StoredChatColor>) {
        scope.launch {
            edit { preferences ->
                if (colors.isEmpty()) preferences.remove(CHAT_COLORS) else preferences[CHAT_COLORS] = storedListJson.encodeToString(colors)
            }
        }
    }

    override val chatLabels: StateFlow<List<StoredChatLabel>> = value(emptyList()) { preferences ->
        preferences[CHAT_LABELS]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<StoredChatLabel>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setChatLabels(labels: List<StoredChatLabel>) {
        scope.launch {
            edit { preferences ->
                if (labels.isEmpty()) preferences.remove(CHAT_LABELS) else preferences[CHAT_LABELS] = storedListJson.encodeToString(labels)
            }
        }
    }

    override val labelAssignments: StateFlow<List<StoredLabelAssignment>> = value(emptyList()) { preferences ->
        preferences[LABEL_ASSIGNMENTS]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<StoredLabelAssignment>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setLabelAssignments(assignments: List<StoredLabelAssignment>) {
        scope.launch {
            edit { preferences ->
                if (assignments.isEmpty()) {
                    preferences.remove(LABEL_ASSIGNMENTS)
                } else {
                    preferences[LABEL_ASSIGNMENTS] = storedListJson.encodeToString(assignments)
                }
            }
        }
    }

    override val textShortcuts: StateFlow<List<TextShortcut>> = value(emptyList()) { preferences ->
        preferences[TEXT_SHORTCUTS]?.let { stored ->
            runCatching { storedListJson.decodeFromString<List<TextShortcut>>(stored) }.getOrNull()
        }.orEmpty()
    }

    override fun setTextShortcuts(shortcuts: List<TextShortcut>) {
        scope.launch {
            edit { preferences ->
                if (shortcuts.isEmpty()) preferences.remove(TEXT_SHORTCUTS) else preferences[TEXT_SHORTCUTS] = storedListJson.encodeToString(shortcuts)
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

    override val onDeviceAiEnabled: StateFlow<Boolean> = value(false) { preferences ->
        preferences[ON_DEVICE_AI_ENABLED] ?: false
    }

    override fun setOnDeviceAiEnabled(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[ON_DEVICE_AI_ENABLED] = enabled }
        }
    }

    override val replySuggestionsEnabled: StateFlow<Boolean> = value(false) { preferences ->
        preferences[REPLY_SUGGESTIONS_ENABLED] ?: false
    }

    override fun setReplySuggestionsEnabled(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[REPLY_SUGGESTIONS_ENABLED] = enabled }
        }
    }

    override val backgroundPhotoDescriptions: StateFlow<Boolean> = value(false) { preferences ->
        preferences[BACKGROUND_PHOTO_DESCRIPTIONS] ?: false
    }

    override fun setBackgroundPhotoDescriptions(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[BACKGROUND_PHOTO_DESCRIPTIONS] = enabled }
        }
    }

    override val scamWarningsEnabled: StateFlow<Boolean> = value(false) { preferences ->
        preferences[SCAM_WARNINGS_ENABLED] ?: false
    }

    override fun setScamWarningsEnabled(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[SCAM_WARNINGS_ENABLED] = enabled }
        }
    }

    override val chatTriageEnabled: StateFlow<Boolean> = value(false) { preferences ->
        preferences[CHAT_TRIAGE_ENABLED] ?: false
    }

    override fun setChatTriageEnabled(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[CHAT_TRIAGE_ENABLED] = enabled }
        }
    }

    override val messageContextEnabled: StateFlow<Boolean> = value(true) { preferences ->
        preferences[MESSAGE_CONTEXT_ENABLED] ?: true
    }

    override fun setMessageContextEnabled(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[MESSAGE_CONTEXT_ENABLED] = enabled }
        }
    }

    /*
     * Modely a model Gemmy se ukládají NÁZVEM (výčty, viz „Nastavení aplikace"), seznam jako
     * jeden řetězec oddělený mezerou, přiřazení jako „Úloha=Model". Neznámý název z novější
     * verze se přeskočí.
     *
     * Bez uloženého seznamu platí poskytovatel z doby, kdy šel vybrat jen jeden
     * (`on_device_ai_provider`), a bez něj Gemini Nano: kdo si Nano zapnul, nemá po aktualizaci
     * najednou stahovat gigabajty, a kdo měl Gemmu, nemá o ni přijít.
     */
    override val onDeviceAiModels: StateFlow<AiModels> = value(AiModels()) { preferences ->
        val legacy = AiProvider.entries.firstOrNull { it.name == preferences[ON_DEVICE_AI_PROVIDER] }
            ?: AiProvider.GeminiNano
        val enabled = preferences[ON_DEVICE_AI_MODELS]
            ?.split(' ')
            ?.mapNotNullTo(LinkedHashSet()) { name -> AiProvider.entries.firstOrNull { it.name == name } }
            ?.takeIf { it.isNotEmpty() }
            ?: setOf(legacy)
        AiModels(
            enabled = enabled,
            preview = preferences[ON_DEVICE_AI_PREVIEW] ?: false,
            fast = preferences[ON_DEVICE_AI_FAST] ?: false,
            gemma = LiteRtModel.entries.firstOrNull { it.name == preferences[ON_DEVICE_AI_GEMMA] }
                ?: LiteRtModel.E2B,
            // Výchozí je největší; na co zařízení nestačí, opraví `supportedModels`.
            qwen = LiteRtModel.entries.firstOrNull { it.provider == AiProvider.Qwen && it.name == preferences[ON_DEVICE_AI_QWEN] }
                ?: LiteRtModel.Qwen3_4B,
            euroLlm = LiteRtModel.entries.firstOrNull { it.provider == AiProvider.EuroLlm && it.name == preferences[ON_DEVICE_AI_EUROLLM] }
                ?: LiteRtModel.EuroLlm9B,
            aya = LiteRtModel.entries.firstOrNull { it.provider == AiProvider.Aya && it.name == preferences[ON_DEVICE_AI_AYA] }
                ?: LiteRtModel.AyaExpanse8B,
            assigned = preferences[ON_DEVICE_AI_TASKS].orEmpty().split(' ').mapNotNull { entry ->
                val parts = entry.split('=', limit = 2)
                val task = AiTask.entries.firstOrNull { it.name == parts.getOrNull(0) }
                val provider = AiProvider.entries.firstOrNull { it.name == parts.getOrNull(1) }
                if (task != null && provider != null) task to provider else null
            }.toMap(),
        )
    }

    override val modelDownloadWifiOnly: StateFlow<Boolean> = value(true) { preferences ->
        preferences[MODEL_DOWNLOAD_WIFI_ONLY] ?: true
    }

    override fun setModelDownloadWifiOnly(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[MODEL_DOWNLOAD_WIFI_ONLY] = enabled }
        }
    }

    override fun setOnDeviceAiModels(models: AiModels) {
        scope.launch {
            edit { preferences ->
                preferences[ON_DEVICE_AI_MODELS] = models.enabled.joinToString(" ") { it.name }
                preferences[ON_DEVICE_AI_PREVIEW] = models.preview
                preferences[ON_DEVICE_AI_FAST] = models.fast
                preferences[ON_DEVICE_AI_GEMMA] = models.gemma.name
                preferences[ON_DEVICE_AI_QWEN] = models.qwen.name
                preferences[ON_DEVICE_AI_EUROLLM] = models.euroLlm.name
                preferences[ON_DEVICE_AI_AYA] = models.aya.name
                preferences[ON_DEVICE_AI_TASKS] =
                    models.assigned.entries.joinToString(" ") { (task, provider) -> "${task.name}=${provider.name}" }
            }
        }
    }

    override val voiceSpeed: StateFlow<VoiceSpeed> = value(VoiceSpeed.Normal) { preferences ->
        VoiceSpeed.entries.firstOrNull { it.name == preferences[VOICE_SPEED] } ?: VoiceSpeed.Normal
    }

    override fun setVoiceSpeed(speed: VoiceSpeed) {
        scope.launch {
            edit { preferences -> preferences[VOICE_SPEED] = speed.name }
        }
    }

    override val videoSpeed: StateFlow<VoiceSpeed> = value(VoiceSpeed.Normal) { preferences ->
        VoiceSpeed.entries.firstOrNull { it.name == preferences[VIDEO_SPEED] } ?: VoiceSpeed.Normal
    }

    override fun setVideoSpeed(speed: VoiceSpeed) {
        scope.launch {
            edit { preferences -> preferences[VIDEO_SPEED] = speed.name }
        }
    }

    override val skipSilence: StateFlow<Boolean> = value(false) { preferences ->
        preferences[SKIP_SILENCE] ?: false
    }

    override fun setSkipSilence(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[SKIP_SILENCE] = enabled }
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

    override val messageTextSize: StateFlow<Int> = value(DEFAULT_MESSAGE_TEXT_SIZE) { preferences ->
        // Hodnota mimo rozsah (z novější verze s jiným rozsahem) se přitáhne k nejbližší nabízené.
        preferences[MESSAGE_TEXT_SIZE]?.coerceIn(MESSAGE_TEXT_SIZES) ?: DEFAULT_MESSAGE_TEXT_SIZE
    }

    override fun setMessageTextSize(size: Int) {
        val clamped = size.coerceIn(MESSAGE_TEXT_SIZES)
        scope.launch {
            edit { preferences ->
                // Výchozí se neukládá, jako u motivu: výchozí velikost tak jde změnit bez migrace.
                if (clamped == DEFAULT_MESSAGE_TEXT_SIZE) {
                    preferences.remove(MESSAGE_TEXT_SIZE)
                } else {
                    preferences[MESSAGE_TEXT_SIZE] = clamped
                }
            }
        }
    }

    override val chatRowGaps: StateFlow<Boolean> = value(true) { preferences ->
        preferences[CHAT_ROW_GAPS] ?: true
    }

    override fun setChatRowGaps(gaps: Boolean) {
        scope.launch {
            edit { preferences ->
                if (gaps) preferences.remove(CHAT_ROW_GAPS) else preferences[CHAT_ROW_GAPS] = false
            }
        }
    }

    override val chatPreviewLines: StateFlow<Int> = value(DEFAULT_CHAT_PREVIEW_LINES) { preferences ->
        preferences[CHAT_PREVIEW_LINES_KEY]?.coerceIn(CHAT_PREVIEW_LINES) ?: DEFAULT_CHAT_PREVIEW_LINES
    }

    override fun setChatPreviewLines(lines: Int) {
        val clamped = lines.coerceIn(CHAT_PREVIEW_LINES)
        scope.launch {
            edit { preferences ->
                if (clamped == DEFAULT_CHAT_PREVIEW_LINES) {
                    preferences.remove(CHAT_PREVIEW_LINES_KEY)
                } else {
                    preferences[CHAT_PREVIEW_LINES_KEY] = clamped
                }
            }
        }
    }

    override val stickerSize: StateFlow<Int> = value(DEFAULT_STICKER_SIZE) { preferences ->
        preferences[STICKER_SIZE]?.coerceIn(STICKER_SIZES) ?: DEFAULT_STICKER_SIZE
    }

    override fun setStickerSize(size: Int) {
        val clamped = size.coerceIn(STICKER_SIZES)
        scope.launch {
            edit { preferences ->
                if (clamped == DEFAULT_STICKER_SIZE) {
                    preferences.remove(STICKER_SIZE)
                } else {
                    preferences[STICKER_SIZE] = clamped
                }
            }
        }
    }

    override val uiScale: StateFlow<Int> = value(DEFAULT_UI_SCALE) { preferences ->
        preferences[UI_SCALE]?.coerceIn(UI_SCALES) ?: DEFAULT_UI_SCALE
    }

    override fun setUiScale(percent: Int) {
        val clamped = percent.coerceIn(UI_SCALES)
        scope.launch {
            edit { preferences ->
                if (clamped == DEFAULT_UI_SCALE) {
                    preferences.remove(UI_SCALE)
                } else {
                    preferences[UI_SCALE] = clamped
                }
            }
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
        accounts.updateAndGet { if (slot in it) it else it + (slot to DataStoreAccountSettings(slot)) }.getValue(slot)

    /**
     * Volby účtu v tomtéž souboru, klíč s příponou slotu ([AccountSlot.secretName]). Primární účet
     * má klíče beze změny, takže to, co si uložil před víc účty, platí dál.
     */
    private inner class DataStoreAccountSettings(slot: AccountSlot) : AccountSettings {
        private val autoDownloadSyncKey = stringPreferencesKey(slot.secretName("auto_download_sync"))
        private val contactSyncKey = booleanPreferencesKey(slot.secretName("contact_sync_enabled"))
        private val webAppBotsKey = stringPreferencesKey(slot.secretName("confirmed_web_app_bots"))
        private val lockedChatsKey = stringPreferencesKey(slot.secretName("locked_chats"))
        private val translatedChatsKey = stringPreferencesKey(slot.secretName("translated_chats"))
        private val onThisDayHiddenKey = stringPreferencesKey(slot.secretName("on_this_day_hidden_chats"))
        private val keyboardsKey = stringPreferencesKey(slot.secretName("used_one_time_keyboards"))
        private val storageCleanupKey = longPreferencesKey(slot.secretName("last_storage_cleanup"))
        private val cloudSyncBaseKey = stringPreferencesKey(slot.secretName("cloud_sync_base"))

        override suspend fun cloudSyncBase(): String? = current()[cloudSyncBaseKey]

        override suspend fun setCloudSyncBase(value: String) {
            edit { preferences -> preferences[cloudSyncBaseKey] = value }
        }

        override suspend fun autoDownloadSync(): SettingsSync? {
            val stored = current()[autoDownloadSyncKey] ?: return null
            // Neznámý název z novější verze: stáhnout ze serveru je bezpečné, nic se neztratí.
            return SettingsSync.entries.firstOrNull { it.name == stored } ?: SettingsSync.Pull
        }

        override suspend fun setAutoDownloadSync(state: SettingsSync) {
            edit { preferences -> preferences[autoDownloadSyncKey] = state.name }
        }

        override val contactSyncEnabled: StateFlow<Boolean> = value(false) { preferences ->
            preferences[contactSyncKey] ?: false
        }

        override fun setContactSyncEnabled(enabled: Boolean) {
            scope.launch {
                edit { preferences -> preferences[contactSyncKey] = enabled }
            }
        }

        override val confirmedWebAppBots: StateFlow<Set<Long>> = value(emptySet()) { preferences ->
            preferences[webAppBotsKey]?.split(' ')?.mapNotNullTo(HashSet()) { it.toLongOrNull() }.orEmpty()
        }

        override fun confirmWebAppBot(botUserId: Long) {
            scope.launch {
                edit { preferences ->
                    val current = preferences[webAppBotsKey]?.split(' ')?.filter { it.isNotBlank() }.orEmpty()
                    preferences[webAppBotsKey] = (current + botUserId.toString()).distinct().joinToString(" ")
                }
            }
        }

        override val lockedChats: StateFlow<Set<Long>?> = loadedValue { preferences ->
            preferences[lockedChatsKey]?.split(' ')?.mapNotNullTo(HashSet()) { it.toLongOrNull() }.orEmpty()
        }

        override fun setChatLocked(chatId: Long, locked: Boolean) {
            scope.launch {
                edit { preferences ->
                    val current = preferences[lockedChatsKey]?.split(' ')?.mapNotNull { it.toLongOrNull() }.orEmpty()
                    val next = if (locked) (current + chatId).distinct() else current - chatId
                    if (next.isEmpty()) preferences.remove(lockedChatsKey) else preferences[lockedChatsKey] = next.joinToString(" ")
                }
            }
        }

        override val translatedChats: StateFlow<Set<Long>?> = loadedValue { preferences ->
            preferences[translatedChatsKey]?.split(' ')?.mapNotNullTo(HashSet()) { it.toLongOrNull() }.orEmpty()
        }

        override fun setChatTranslated(chatId: Long, translated: Boolean) {
            scope.launch {
                edit { preferences ->
                    val current = preferences[translatedChatsKey]?.split(' ')?.mapNotNull { it.toLongOrNull() }.orEmpty()
                    val next = if (translated) (current + chatId).distinct() else current - chatId
                    if (next.isEmpty()) preferences.remove(translatedChatsKey) else preferences[translatedChatsKey] = next.joinToString(" ")
                }
            }
        }

        override val onThisDayHiddenChats: StateFlow<Set<Long>?> = loadedValue { preferences ->
            preferences[onThisDayHiddenKey]?.split(' ')?.mapNotNullTo(HashSet()) { it.toLongOrNull() }.orEmpty()
        }

        override fun setOnThisDayHidden(chatId: Long, hidden: Boolean) {
            scope.launch {
                edit { preferences ->
                    val current = preferences[onThisDayHiddenKey]?.split(' ')?.mapNotNull { it.toLongOrNull() }.orEmpty()
                    val next = if (hidden) (current + chatId).distinct() else current - chatId
                    if (next.isEmpty()) preferences.remove(onThisDayHiddenKey) else preferences[onThisDayHiddenKey] = next.joinToString(" ")
                }
            }
        }

        override fun clearOnThisDayHidden() {
            scope.launch {
                edit { preferences -> preferences.remove(onThisDayHiddenKey) }
            }
        }

        override fun setOnThisDayHiddenChats(chats: Set<Long>) {
            scope.launch {
                edit { preferences ->
                    if (chats.isEmpty()) preferences.remove(onThisDayHiddenKey) else preferences[onThisDayHiddenKey] = chats.joinToString(" ")
                }
            }
        }

        override val usedOneTimeKeyboards: StateFlow<Map<Long, Long>> = value(emptyMap()) { preferences ->
            preferences[keyboardsKey]?.decodeKeyboards().orEmpty()
        }

        override fun markOneTimeKeyboardUsed(chatId: Long, messageId: Long) {
            scope.launch {
                edit { preferences ->
                    // Nejnovější na konec; nejstarší chaty vypadnou, aby záznam nerostl donekonečna.
                    val current = preferences[keyboardsKey]?.decodeKeyboards().orEmpty() - chatId
                    preferences[keyboardsKey] = (current + (chatId to messageId)).entries
                        .toList()
                        .takeLast(MAX_USED_KEYBOARDS)
                        .joinToString(KEYBOARD_ENTRY_SEPARATOR) { "${it.key}$TONE_PAIR_SEPARATOR${it.value}" }
                }
            }
        }

        override val lastStorageCleanup: StateFlow<Long?> = value(null) { preferences ->
            preferences[storageCleanupKey]
        }

        override fun setLastStorageCleanup(epochSeconds: Long) {
            scope.launch {
                edit { preferences -> preferences[storageCleanupKey] = epochSeconds }
            }
        }

        /** `chat:zpráva` oddělené mezerou, v pořadí od nejstaršího. */
        private fun String.decodeKeyboards(): Map<Long, Long> =
            split(KEYBOARD_ENTRY_SEPARATOR).mapNotNull { entry ->
                val parts = entry.split(TONE_PAIR_SEPARATOR, limit = 2)
                val chat = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
                val message = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
                chat to message
            }.toMap(LinkedHashMap())
    }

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

    private companion object {
        /**
         * Volby synchronizované přes účet ([syncedPreferences]). Názvy skupin vede
         * `CloudSyncGroups` v balíčku `sync`; test hlídá, že každý název odsud jde zapsat.
         * Vědomě ne: motiv a barva aplikace (desktop vždy tmavý, telefon podle tapety — volba
         * zařízení), barvy z tapety, kotvy panelů a vše vázané na zařízení.
         */
        val SYNCED_KEYS: List<SyncedKey> by lazy {
            listOf(
                SyncedKey.Flag(CHAT_ROW_GAPS),
                SyncedKey.Number(MESSAGE_TEXT_SIZE),
                SyncedKey.Number(CHAT_PREVIEW_LINES_KEY),
                SyncedKey.Number(STICKER_SIZE),
                SyncedKey.Text(VOICE_SPEED),
                SyncedKey.Text(VIDEO_SPEED),
                SyncedKey.Flag(SKIP_SILENCE),
                SyncedKey.Flag(DOUBLE_TAP_REACTION),
                SyncedKey.Flag(REPLACE_EMOTICONS),
                SyncedKey.Flag(ON_THIS_DAY),
                SyncedKey.Flag(OPEN_LINKS_IN_APP),
                SyncedKey.Flag(STRIP_TRACKING_PARAMETERS),
                SyncedKey.Text(CHAT_SWIPE_RIGHT),
                SyncedKey.Text(CHAT_SWIPE_LEFT),
                SyncedKey.Text(SEEN_GESTURE_HINTS),
            )
        }

        val EXPRESSION_MODE = stringPreferencesKey("expression_mode")
        val RECORD_MODE = stringPreferencesKey("record_mode")
        val RECENT_EMOJIS = stringPreferencesKey("recent_emojis")
        val LAST_STICKER_TAB = stringPreferencesKey("last_sticker_tab")
        val EMOJI_SKIN_TONES = stringPreferencesKey("emoji_skin_tones")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val THEME_COLOR = stringPreferencesKey("theme_color")
        val LIST_PANE_ANCHOR = stringPreferencesKey("list_pane_anchor")
        val PROFILE_PANE_ANCHOR = stringPreferencesKey("profile_pane_anchor")
        val CHAT_ROW_GAPS = booleanPreferencesKey("chat_row_gaps")
        val SAVED_MESSAGES_AS_CHATS = booleanPreferencesKey("saved_messages_as_chats")
        val CHAT_ACCOUNTS = stringPreferencesKey("chat_accounts")
        val CHAT_LIST_ALL_ACCOUNTS = booleanPreferencesKey("chat_list_all_accounts")
        val TRANSLATE_ON_DEVICE = booleanPreferencesKey("translate_on_device")
        val CHAT_SWIPE_RIGHT = stringPreferencesKey("chat_swipe_right")
        val CHAT_SWIPE_LEFT = stringPreferencesKey("chat_swipe_left")
        val AUTO_DOWNLOAD_WIFI = stringPreferencesKey("auto_download_wifi")
        val AUTO_DOWNLOAD_MOBILE = stringPreferencesKey("auto_download_mobile")
        val AUTO_DOWNLOAD_ROAMING = stringPreferencesKey("auto_download_roaming")
        val QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val MESSAGE_BOOKMARKS = stringPreferencesKey("message_bookmarks")
        val COMMENT_DRAFT_THREADS = stringPreferencesKey("comment_draft_threads")
        val CHAT_SNOOZES = stringPreferencesKey("chat_snoozes")
        val VIDEO_POSITIONS = stringPreferencesKey("video_positions")
        val CHAT_COLORS = stringPreferencesKey("chat_colors")
        val CHAT_LABELS = stringPreferencesKey("chat_labels")
        val LABEL_ASSIGNMENTS = stringPreferencesKey("chat_label_assignments")
        val TEXT_SHORTCUTS = stringPreferencesKey("text_shortcuts")
        val STORED_TRANSCRIPTS = stringPreferencesKey("stored_transcripts")
        val STORED_PHOTO_DESCRIPTIONS = stringPreferencesKey("stored_photo_descriptions")
        val STORED_TRIAGE_VERDICTS = stringPreferencesKey("stored_triage_verdicts")
        val QUIET_HOURS_START = intPreferencesKey("quiet_hours_start")
        val QUIET_HOURS_END = intPreferencesKey("quiet_hours_end")
        val ON_DEVICE_AI_ENABLED = booleanPreferencesKey("on_device_ai_enabled")
        val REPLY_SUGGESTIONS_ENABLED = booleanPreferencesKey("reply_suggestions_enabled")
        val SCAM_WARNINGS_ENABLED = booleanPreferencesKey("scam_warnings_enabled")
        val BACKGROUND_PHOTO_DESCRIPTIONS = booleanPreferencesKey("background_photo_descriptions")
        val CHAT_TRIAGE_ENABLED = booleanPreferencesKey("chat_triage_enabled")
        val MESSAGE_CONTEXT_ENABLED = booleanPreferencesKey("message_context_enabled")
        val ON_DEVICE_AI_PREVIEW = booleanPreferencesKey("on_device_ai_preview")
        val ON_DEVICE_AI_FAST = booleanPreferencesKey("on_device_ai_fast")
        /** Jediný poskytovatel z doby před [ON_DEVICE_AI_MODELS]; čte se jen jako výchozí. */
        val ON_DEVICE_AI_PROVIDER = stringPreferencesKey("on_device_ai_provider")
        val ON_DEVICE_AI_MODELS = stringPreferencesKey("on_device_ai_models")
        val ON_DEVICE_AI_TASKS = stringPreferencesKey("on_device_ai_tasks")
        val ON_DEVICE_AI_GEMMA = stringPreferencesKey("on_device_ai_gemma")
        val ON_DEVICE_AI_QWEN = stringPreferencesKey("on_device_ai_qwen")
        val ON_DEVICE_AI_EUROLLM = stringPreferencesKey("on_device_ai_eurollm")
        val ON_DEVICE_AI_AYA = stringPreferencesKey("on_device_ai_aya")
        val MODEL_DOWNLOAD_WIFI_ONLY = booleanPreferencesKey("model_download_wifi_only")
        val VOICE_SPEED = stringPreferencesKey("voice_speed")
        val VIDEO_SPEED = stringPreferencesKey("video_speed")
        val SKIP_SILENCE = booleanPreferencesKey("skip_silence")
        val REPLACE_EMOTICONS = booleanPreferencesKey("replace_emoticons")
        val DISMISSED_UPDATE_VERSION_CODE = intPreferencesKey("dismissed_update_version_code")
        val TRANSLATION_LANGUAGE = stringPreferencesKey("translation_language")
        val SEEN_GESTURE_HINTS = stringPreferencesKey("seen_gesture_hints")
        val STRIP_TRACKING_PARAMETERS = booleanPreferencesKey("strip_tracking_parameters")
        val DISCREET_READING = booleanPreferencesKey("discreet_reading")
        val KEEP_MEDIA = stringPreferencesKey("keep_media")
        val CACHE_LIMIT = stringPreferencesKey("cache_limit")
        val MESSAGE_TEXT_SIZE = intPreferencesKey("message_text_size")
        val CHAT_PREVIEW_LINES_KEY = intPreferencesKey("chat_preview_lines")
        val STICKER_SIZE = intPreferencesKey("sticker_size")
        val UI_SCALE = intPreferencesKey("ui_scale")
        val OPEN_LINKS_IN_APP = booleanPreferencesKey("open_links_in_app")
        val DOUBLE_TAP_REACTION = booleanPreferencesKey("double_tap_reaction")
        val ON_THIS_DAY = booleanPreferencesKey("on_this_day")
        val ON_THIS_DAY_DISMISSED = stringPreferencesKey("on_this_day_dismissed")
        const val KEYBOARD_ENTRY_SEPARATOR = " "
        const val MAX_USED_KEYBOARDS = 200
        const val EMOJI_SEPARATOR = " "
        const val TONE_ENTRY_SEPARATOR = ";"
        const val TONE_PAIR_SEPARATOR = ":"
    }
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
private val storedListJson = Json { ignoreUnknownKeys = true }

/** Klíč DataStore, který se synchronizuje: čtení a zápis přes JSON podle typu. */
private sealed class SyncedKey(val name: String) {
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
