package eu.tintera.plume.core.navigation

import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.accounts.AccountSlot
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
    /** Zpět z [route]: odebere SVOU položku, ať v zásobníku leží kdekoli (viz `pop`). */
    fun back(route: NavKey)

    /** Otevře [route] navrch; je-li tam už, nic (dvojí ťuknutí obrazovku nezdvojí). */
    fun open(route: NavKey)

    /** Chat je pryč (smazaný, opuštěný): zavře se všechno, co ho ukazuje, v obou větvích. */
    fun chatGone(slot: AccountSlot, chatId: Long)

    /** Základní skupina [old] se převedla na supergroupu [new] s jiným id. */
    fun chatUpgraded(slot: AccountSlot, old: Long, new: Long)

    /** Zpráva [messageId] chatu [chatId] nad touto obrazovkou, ve větvi [archive]. */
    fun openMessage(slot: AccountSlot, chatId: Long, messageId: Long, archive: Boolean)
}

/**
 * Serializery rout obrazovek s [ShellEntry] pro `NavSavedStateConfiguration`. Tělo (`actual`)
 * vygeneruje procesor; ručně se tyhle routy do seznamu nepíšou (byly by tam dvakrát a skládání
 * modulu serializerů by spadlo při startu).
 */
internal expect fun PolymorphicModuleBuilder<NavKey>.registerShellEntryRoutes()
