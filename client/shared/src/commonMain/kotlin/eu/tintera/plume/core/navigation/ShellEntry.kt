package eu.tintera.plume.core.navigation

import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.telegram.AppScreen
import kotlinx.serialization.modules.PolymorphicModuleBuilder
import org.jetbrains.compose.resources.StringResource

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
    /** Druh obrazovky pro přechody mezi seznamem, chatem a hledáním (`NavTransitions.kt`). */
    val kind: EntryKind = EntryKind.Other,
    /**
     * Scéna panelů. Obrazovka chatu ([ChatBranchRoute]) ji má podle větve své routy a tohle se
     * u ní nepoužije; jinak archiv (seznam archivu) nebo hlavní scéna.
     */
    val scene: EntryScene = EntryScene.Main,
    /**
     * Modální sheet nad scénou z položek pod ním (`SheetSceneStrategy`, [SheetRoute]), v zásobníku
     * sekce, ze které se otevřel. Zavřený sheet (tah, zpět) routu odebere sám; vede-li jinam,
     * zavře se NAPŘED ([ChatsEntryScope.closeSheet]), ať nová obrazovka nestojí nad ním. Se
     * `ownSurface`: barvy si bere z tématu, ne ze stránky s bloky řádků. Viz „Sheety jako
     * navigační destinace" v `docs/poznatky/navigace.md`.
     */
    val sheet: Boolean = false,
    /** Strop šířky obsahu panelu (`ContentWidth`); [EntryWidth.Default] = podle scény. */
    val width: EntryWidth = EntryWidth.Default,
    /**
     * Zpět z obrazovky vede ze scény pryč (sekce Nastavení: v širokém okně se otevírá sama
     * a obyčejné zpět by ji efekt hned vrátil, `PaneSceneStrategy`).
     */
    val backLeavesScene: Boolean = false,
)

/** Role obrazovky v rozvržení panelů (`Panes`); [None] = přes celou plochu. */
enum class EntryPane { None, List, Detail, Extra }

/**
 * Druh obrazovky pro přechody: ze seznamu chatů ([ChatList], i archiv) chat ([ChatScreen]:
 * konverzace, seznam témat) vyrůstá z řádku; mezi seznamem a hledáním ([ChatSearch]) přechod
 * obstarají obrazovky samy.
 */
enum class EntryKind { Other, ChatList, ChatScreen, ChatSearch }

/** Scéna panelů obrazovky, která není [ChatBranchRoute] (u té rozhoduje její větev). */
enum class EntryScene { Main, Archive, Settings }

/** Strop šířky obsahu panelu: [Reading] = `ContentWidth.Reading` (Nastavení). */
enum class EntryWidth { Default, Reading }

/** Otevřený chat ve větvi zásobníku Chatů — jemu patří vybraný řádek seznamu. */
data class OpenChat(val slot: AccountSlot, val chatId: Long)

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

    /**
     * Hledání v seznamu chatů účtu [slot] s dotazem [query] (hashtag z konverzace). Konverzace
     * vedle zůstane jen z hlavní větve — hledání patří hlavnímu seznamu, ne archivu ([archive]).
     */
    fun openSearch(slot: AccountSlot, query: String, archive: Boolean = false)

    /** Obrazovka aplikace (Nastavení…) z odkazu, tlačítka bota nebo karty; [archive] = z archivní větve. */
    fun openScreen(slot: AccountSlot, screen: AppScreen, archive: Boolean = false)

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

    /**
     * Je vedle seznamu chatů otevřená konverzace hlavní větve? Profil ve třetím panelu ji
     * nezakrývá. Konverzace má vlastní přehrávač (dock) a druhý v seznamu by ho zdvojil.
     */
    fun conversationBesideList(): Boolean

    /** Chat otevřený ve větvi [archive] (konverzace nebo seznam na jejím místě); jemu patří vybraný řádek. */
    fun chatOpenInBranch(archive: Boolean): OpenChat?

    /** Zpět z archivu: odebere celou archivní větev, hlavní seznam se vrátí i s tím, co v něm bylo. */
    fun closeArchive()

    /** Chaty [chatIds] přešly do archivu ([archived]) nebo z něj: zavře se jejich konverzace v opuštěné větvi. */
    fun closeConversationsOf(slot: AccountSlot, chatIds: List<Long>, archived: Boolean)

    /** Chat, na který má seznam chatů dojet (vybraný v hledání); `null` = nikam. */
    val chatListScroll: Long?

    /** Seznam chatů dojel na [chatListScroll]. */
    fun consumeChatListScroll()

    /** Seznam chatů (pod hledáním) ať dojede na [chatId], aby byl po zavření hledání vidět. */
    fun scrollChatListTo(chatId: Long)

    /** Sekce Nastavení. */
    fun openSettings()

    fun openProxySettings(slot: AccountSlot)

    /** Složky chatů v Nastavení; s [create] rovnou editor nové složky. */
    fun openChatFolders(slot: AccountSlot, create: Boolean = false)

    fun openChatFolder(slot: AccountSlot, folderId: Int)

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
 * Serializery všech rout pro `NavSavedStateConfiguration`. Tělo (`actual`) vygeneruje procesor
 * z obrazovek s [ShellEntry]; `@Serializable` routa bez obrazovky neprojde překladem, takže
 * ruční seznam není potřeba.
 */
internal expect fun PolymorphicModuleBuilder<NavKey>.registerShellEntryRoutes()

/**
 * Co obrazovka Nastavení smí udělat se zásobníkem Nastavení (seznam | sekce | podstránka). Jako
 * [ChatsEntryScope], jen pro sekci Nastavení; implementace v `app/shell/SettingsEntries.kt`.
 */
interface SettingsEntryScope {
    /** Seznam stojí vedle detailu — jen pro vzhled (`listPaneInsets`, šipka zpět v detailu). */
    val twoPane: Boolean

    /** Sekce otevřená vedle seznamu (vybraný řádek). */
    val selectedSection: SettingsSection?

    /** Je místo sekce otevřená úprava profilu (vybraná karta účtu)? */
    val accountSelected: Boolean

    /** Klíč, se kterým se hledání v Nastavení vynuluje (každé otevření Nastavení). */
    val searchResetKey: Int

    /** Zpět z [route]: odebere SVOU položku (viz `pop`). */
    fun back(route: NavKey)

    /** Otevře [route] navrch; je-li tam už, nic. */
    fun open(route: NavKey)

    /** Přidá [route] navrch vždycky (prohlížeč fotek, samolepka, úprava sady). */
    fun push(route: NavKey)

    /**
     * Podstránka ze sekce [opener]: podstránky se navzájem NAHRAZUJÍ, nevrší se — od Medium je
     * sekce vidět vedle podstránky (`openSubpage`).
     */
    fun openSubpage(opener: NavKey, subpage: NavKey)

    /** Výběr v seznamu (sekce, úprava profilu) NAHRADÍ všechno, co je nad seznamem otevřené. */
    fun replaceDetail(detail: NavKey)

    /** Zavře Nastavení celá (v dvoupanelu je sekce otevřená pořád). */
    fun closeSettings()

    /** Chat z Nastavení (výsledek hledání, odkaz): přepne do Chatů a otevře ho. */
    fun openChat(slot: AccountSlot, chatId: Long)

    /** Výsledek hledání v Nastavení: obrazovky [screens] a zvýrazněný řádek [highlight]. */
    fun openSearchResult(screens: List<NavKey>, highlight: StringResource?)

    fun openSheet(sheet: SheetRoute)

    /** Účet, jehož Nastavení se ukazují (víc účtů). */
    fun selectAccount(slot: AccountSlot)
}
