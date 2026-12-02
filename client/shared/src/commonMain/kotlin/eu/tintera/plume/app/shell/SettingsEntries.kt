package eu.tintera.plume.app.shell

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.navigation.EditProfileRoute
import eu.tintera.plume.core.navigation.SettingsEntryScope
import eu.tintera.plume.core.navigation.SettingsRoute
import eu.tintera.plume.core.navigation.SettingsSection
import eu.tintera.plume.core.navigation.SheetRoute
import org.jetbrains.compose.resources.StringResource

/**
 * `entry` obrazovek s `@ShellEntry` na přijímači [SettingsEntryScope]. Tělo (`actual`) vygeneruje
 * procesor `:client:navigation-processor` pro každou platformu; ručně se sem nic nepíše.
 */
internal expect fun EntryProviderScope<NavKey>.settingsEntries(scope: SettingsEntryScope)

/** [SettingsEntryScope] nad zásobníkem Nastavení. */
internal class ShellSettingsEntryScope(
    private val stack: MutableList<NavKey>,
    private val navigation: AppNavigation,
    override val twoPane: Boolean,
    override val selectedSection: SettingsSection?,
) : SettingsEntryScope {
    override val accountSelected: Boolean get() = stack.getOrNull(1) == EditProfileRoute

    override val searchResetKey: Int get() = navigation.settingsOpenings

    override fun back(route: NavKey) {
        stack.pop(route)
    }

    override fun open(route: NavKey) = stack.addOnce(route)

    override fun push(route: NavKey) {
        stack.add(route)
    }

    override fun openSubpage(opener: NavKey, subpage: NavKey) = stack.openSubpage(opener, subpage)

    override fun replaceDetail(detail: NavKey) = stack.replaceSettingsDetail(detail)

    override fun closeSettings() = navigation.closeSettings()

    override fun openChat(slot: AccountSlot, chatId: Long) = navigation.openChat(slot, chatId)

    override fun openSearchResult(screens: List<NavKey>, highlight: StringResource?) =
        navigation.openSettingsSearchResult(screens, highlight)

    override fun openSheet(sheet: SheetRoute) = navigation.openSheet(SettingsRoute, sheet)

    override fun selectAccount(slot: AccountSlot) = navigation.selectSettingsAccount(slot)
}

/**
 * Klíč scény list-detail pro nastavení.
 *
 * Chaty i nastavení jsou dvě různé list-detail dvojice v jednom `NavDisplay`. Bez vlastního klíče
 * by obě skládaly scénu se stejnou identitou (výchozí `Unit`) a přepnutí sekce by pro NavDisplay
 * nebyla výměna scény, ale změna obsahu té stávající.
 */
internal const val SETTINGS_SCENE = "settings"

/**
 * Výběr v seznamu Nastavení: sekce, nebo úprava profilu z karty účtu. NAHRADÍ, co je otevřené
 * nad seznamem, i s obrazovkami, které se vrší nad sekci — jinak by zůstaly pod novou sekcí.
 * Opětovné ťuknutí na otevřené nic nemění. Pryč jde VŠECHNO nad seznamem kromě sheetu: dokud
 * se mazalo podle výčtu obrazovek nad sekcí, chyběla v něm úprava vlastní sady samolepek
 * a prohlížeč profilových fotek, a po výběru jiné sekce zůstávaly v zásobníku.
 */
internal fun MutableList<NavKey>.replaceSettingsDetail(detail: NavKey) {
    if (getOrNull(1) == detail && size == 2) return
    removeAll { it !is SettingsRoute && it !is SheetRoute }
    add(detail)
}
