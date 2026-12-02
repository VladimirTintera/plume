package eu.tintera.plume.core.navigation

import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.telegram.AppScreen
import kotlinx.serialization.modules.PolymorphicModuleBuilder

/**
 * Obrazovka shellu: composable funkce, ze které procesor KSP (`:client:navigation-processor`)
 * vygeneruje `entry` pro `NavDisplay` a registraci serializeru její routy. Funkce leží v balíčku
 * své funkce (`features/…`), ne v `AppShell`:
 *
 * ```
 * @ShellEntry(pane = EntryPane.Extra, headerOutside = true)
 * @Composable
 * internal fun ChatsEntryScope.EditChatEntry(route: EditChatRoute) { … }
 * ```
 *
 * - **Jediný parametr je routa** (podtyp [Route]); co obrazovka smí udělat se zásobníkem, dává
 *   přijímač ([ChatsEntryScope]). Podle přijímače se `entry` skládají do funkce pro tentýž
 *   zásobník (`chatsEntries` v `app/shell`).
 * - **Metadata jsou jen tyhle parametry**: role panelu a dvě značky. Scénu (hlavní seznam, nebo
 *   archiv) doplní shell podle routy sám ([ChatBranchRoute.archive]), obrazovka ji neřeší.
 * - **Routa má právě jednu obrazovku.** Dvě funkce pro tutéž routu, routa, která není [Route],
 *   nebo funkce bez `@Composable` shodí překlad s hláškou procesoru.
 *
 * Jméno není `NavEntry`: tak se jmenuje třída Navigation 3, kterou shell importuje vedle.
 * Proč KSP a ne seznam v `AppShell` nebo Koin: viz „Obrazovky přes @ShellEntry"
 * v `docs/poznatky/navigace.md`.
 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.SOURCE)
annotation class ShellEntry(
    val pane: EntryPane = EntryPane.None,
    /** Obrazovka si kreslí vlastní plochu (konverzace, prohlížeč), ne kartu stránky. */
    val ownSurface: Boolean = false,
    /** Hlavička leží nad kartou panelu, ne v ní. */
    val headerOutside: Boolean = false,
    /**
     * Obrazovka chatu (konverzace, seznam témat): přechody mezi seznamem a chatem s ní počítají
     * jako s chatem (`ChatScreenMetadata` v `NavTransitions.kt`).
     */
    val chatScreen: Boolean = false,
    /**
     * Modální sheet nad scénou z položek pod ním (`SheetSceneStrategy`, [SheetRoute]), v zásobníku
     * sekce, ze které se otevřel. Zavřený sheet (tah, zpět) routu odebere sám; vede-li jinam,
     * zavře se NAPŘED ([ChatsEntryScope.closeSheet]), ať nová obrazovka nestojí nad ním. Se
     * `ownSurface`: barvy si bere z tématu, ne ze stránky s bloky řádků. Viz „Sheety jako
     * navigační destinace" v `docs/poznatky/navigace.md`.
     */
    val sheet: Boolean = false,
)

/** Role obrazovky v rozvržení panelů (`Panes`); [None] = přes celou plochu. */
enum class EntryPane { None, List, Detail, Extra }

/**
 * Co obrazovka v zásobníku Chatů smí udělat se zásobníkem. Implementuje ho shell
 * (`app/shell/ChatsEntries.kt`) nad pravidly v `ChatsStack.kt`; obrazovky ve `features` tak
 * nesahají na `app` a pravidla zásobníku zůstávají na jednom místě, otestovaná.
 *
 * Roste podle toho, co převáděné obrazovky potřebují — metoda patří sem, až ji volá aspoň
 * jedna obrazovka.
 */
interface ChatsEntryScope {
    /**
     * Seznam stojí vedle detailu (dva panely a víc). Jen pro vzhled list panelu
     * (`listPaneInsets`), ne pro navigaci — kam co vede, rozhoduje shell v metodách níž.
     */
    val twoPane: Boolean

    /**
     * Zpět z [route]: odebere SVOU položku, ať v zásobníku leží kdekoli (viz `pop`). Prohlížeč
     * a tvorba samolepky leží i v zásobníku Nastavení (profilové fotky vlastního účtu) — odebere
     * se z toho, kde je.
     */
    fun back(route: NavKey)

    /** Otevře [route] navrch; je-li tam už, nic (dvojí ťuknutí obrazovku nezdvojí). */
    fun open(route: NavKey)

    /** Chat je pryč (smazaný, opuštěný): zavře se všechno, co ho ukazuje, v obou větvích. */
    fun chatGone(slot: AccountSlot, chatId: Long)

    /** Základní skupina [old] se převedla na supergroupu [new] s jiným id. */
    fun chatUpgraded(slot: AccountSlot, old: Long, new: Long)

    /**
     * Chat [target] nad touto obrazovkou ve větvi [archive]: zpráva, vlákno, téma, nebo seznam
     * témat (`openTarget` v `ChatsStack.kt`).
     */
    fun openTarget(slot: AccountSlot, target: ChatTarget, archive: Boolean)

    /** Přidá [route] navrch vždycky, i když je tam už stejná (prohlížeč, profil člena). */
    fun push(route: NavKey)

    /** Přidá [next] do zásobníku, kde je navrchu [route] (Chaty, nebo Nastavení). */
    fun pushAbove(route: NavKey, next: NavKey)

    /** [route] nahradí [replacement] na témže místě zásobníku; co leží pod ní, zůstane. */
    fun replace(route: NavKey, replacement: NavKey)

    /** Leží [route] přímo na seznamu chatů? Jen pak obrazovka chatu vyrůstá z řádku. */
    fun liesOnChatList(route: NavKey): Boolean

    /**
     * Šipka zpět v konverzaci: na telefonu o krok zpět, vedle seznamu zavře celou větev nad ním
     * (do archivu, hledání, nebo hlavního seznamu podle toho, odkud se otevřela).
     */
    fun closeConversation(route: ConversationRoute, sideBySide: Boolean)

    /**
     * Chat [target] NAD konverzací [from] (zmínka, odkaz, komentáře, téma) ve větvi [from];
     * komentáře na široké ploše do bočního sloupce vedle ní.
     */
    fun openChat(from: ConversationRoute, target: ChatTarget)

    /** Chat ze seznamu: nahradí konverzaci větve [archive] (výběr chatu, ne další vrstva). */
    fun openConversation(slot: AccountSlot, chatId: Long, archive: Boolean = false)

    /**
     * Téma ze seznamu témat (skupiny, Uložených zpráv, přímých zpráv) jako konverzace NAD
     * seznamem; je-li totéž téma už navrchu, nic (dvojí ťuknutí ho nezdvojí).
     */
    fun openTopic(topic: ConversationRoute)

    /** Skupina s tématy: místo konverzace větve [archive] seznam témat. */
    fun openForum(slot: AccountSlot, chatId: Long, archive: Boolean = false)

    /** Uložené zprávy po chatech místo konverzace (jen hlavní větev, Uložené archivovat nejdou). */
    fun openSavedTopics(slot: AccountSlot, chatId: Long)

    /** Profil chatu [owner] vedle něj; na široké ploše druhé ťuknutí profil zavře. */
    fun toggleProfile(owner: ChatBranchRoute)

    /** Kalendář zpráv vedle konverzace [owner]; byl-li otevřený, zavře se. */
    fun toggleCalendar(owner: ConversationRoute, calendar: ChatCalendarRoute)

    /** Hledání v seznamu chatů s dotazem [query] (hashtag z konverzace [from]). */
    fun openSearch(from: ConversationRoute, query: String)

    /** Obrazovka aplikace z odkazu nebo tlačítka bota v konverzaci [from] (Nastavení…). */
    fun openScreen(from: ConversationRoute, screen: AppScreen)

    fun openVideoChat(slot: AccountSlot, chatId: Long, groupCallId: Int)

    fun openCommunity(slot: AccountSlot, communityId: Long)

    /** Chat otevřený z archivu se vrátil mezi chaty: jeho konverzace se přestěhuje do hlavního seznamu. */
    fun moveToMain(route: ConversationRoute)

    /** Rychlý přepínač v konverzaci: chat jako po ťuknutí v seznamu. */
    fun switchChat(slot: AccountSlot, chatId: Long, forum: Boolean, savedTopics: Boolean)

    /** Spojený chat jiným účtem: táž konverzace na témže místě, účet [slot] s id [chatId]. */
    fun switchAccount(route: ConversationRoute, slot: AccountSlot, chatId: Long, position: Long?)

    /** Uložené zprávy jiného účtu (jiné id) na místě seznamu témat [route]. */
    fun switchSavedTopics(route: SavedTopicsRoute, slot: AccountSlot, chatId: Long)
    /** Konverzace nad touto obrazovkou (profil), není-li ta konverzace už navrchu. */
    fun openConversationAbove(slot: AccountSlot, chatId: Long, archive: Boolean)

    /**
     * Zpráva z profilu: profil chatu se zavře a konverzace pod ním se ukáže, bez ní se otevře
     * rovnou na zprávě. Skok na zprávu (`ConversationJumpRequests`) si obrazovka zařídí sama.
     */
    fun showMessageBelowProfile(slot: AccountSlot, chatId: Long, messageId: Long, archive: Boolean)

    /**
     * Nalezená zpráva (seznam z menu účtu, záložka, koncept): nahradí otevřenou konverzaci
     * hlavního seznamu; zpráva v tématu [topicId] se otevře v tématu nad seznamem témat. Bez
     * [messageId] se chat (téma) jen otevře.
     */
    fun openFoundMessage(slot: AccountSlot, chatId: Long, messageId: Long?, topicId: Int? = null)

    /** Vlákno komentářů (koncept v něm): nahradí otevřenou konverzaci hlavního seznamu. */
    fun openCommentThread(slot: AccountSlot, chatId: Long, threadId: Long)

    /**
     * Výběr chatu [route] (přeposlání, odpověď jinde, sdílení kontaktu, bot) odchází a otevře se
     * vybraný chat [chatId] nad tím, odkud se výběr otevřel — není-li už navrchu.
     */
    fun replaceWithChat(route: NavKey, slot: AccountSlot, chatId: Long)

    /**
     * Nový chat (kontakt, skupina, kanál) je založený: průvodce (nová zpráva, výběr členů,
     * formulář) zmizí a otevře se chat — zpět z něj vede do seznamu, ne do formuláře.
     */
    fun openNewChat(slot: AccountSlot, chatId: Long)

    /** Sdílení do chatu vybraného v systému je odeslané: potvrzení zmizí a otevře se ten chat. */
    fun shareSent(slot: AccountSlot, chatId: Long)

    /** Sdílení do chatu ze systému se zavřelo bez odeslání: zpět do aplikace, ze které přišlo. */
    fun closeShare()

    /** Zavře sheet [sheet] (zavřený tahem nebo zpět ho odebere `SheetSceneStrategy` sama). */
    fun closeSheet(sheet: SheetRoute)

    /** Prohlížeč příběhů chatu [chatId] (s výběrem [storyIds] od [startStoryId]); dvojí ťuknutí ho nezdvojí. */
    fun openStories(slot: AccountSlot, chatId: Long, storyIds: List<Int> = emptyList(), startStoryId: Int = 0)

    /** Sheet nad sekcí Chatů (záložky profilu). */
    fun openSheet(sheet: SheetRoute)

    /** Sekce Nastavení s AI v zařízení (přehled kanálů). */
    fun openAiSettings(slot: AccountSlot)

    /** Stojí [route] přímo nad konverzací nebo seznamem témat, tedy jako kořen bočního panelu? */
    fun standsOnDetail(route: NavKey): Boolean

    /** Stojí profil [route] přímo nad konverzací s CELÝM týmž chatem (pak nabídka patří konverzaci)? */
    fun standsOnOwnConversation(route: NavKey): Boolean

    /** Chat konverzace přímo pod prohlížečem [route], je-li to konverzace téhož chatu; jinak `null`. */
    fun conversationBelow(route: MediaRoute): Long?

    /**
     * „Zobrazit v chatu": prohlížeč se zavře a konverzace pod ním (nebo nová) se ukáže. `true` =
     * zavřel se; pak obrazovka požádá o skok na zprávu (`ConversationJumpRequests`).
     */
    fun showMessageInChat(route: MediaRoute, messageId: Long): Boolean

    /**
     * „Všechna média": prohlížeč se zavře a ukáže se profil chatu. `true` = zavřel se; pak obrazovka
     * požádá o záložku Média (`ProfileTabRequests`).
     */
    fun showAllMedia(route: MediaRoute): Boolean
}

/**
 * Serializery rout obrazovek s [ShellEntry] pro `NavSavedStateConfiguration`. Tělo (`actual`)
 * vygeneruje procesor; ručně se tyhle routy do seznamu nepíšou (byly by tam dvakrát a skládání
 * modulu serializerů by spadlo při startu).
 */
internal expect fun PolymorphicModuleBuilder<NavKey>.registerShellEntryRoutes()
