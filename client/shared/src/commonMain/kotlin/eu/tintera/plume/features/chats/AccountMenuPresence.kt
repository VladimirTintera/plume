package eu.tintera.plume.features.chats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.settings.AccountSettings
import eu.tintera.plume.core.telegram.CommunityRepository
import eu.tintera.plume.core.telegram.ProfileRepository
import org.koin.compose.koinInject

/**
 * Které podmíněné položky menu účtu ukázat: zamčené chaty, komunity a vlastní boty. Položka bez
 * obsahu chybí — nikomu neříká, že funkce existuje, a menu nebobtná.
 */
internal data class AccountMenuPresence(val lockedChats: Boolean, val communities: Boolean, val bots: Boolean) {
    /** Kam položky vedou; `null` u těch, které se neukážou. */
    fun places(navigation: ChatListNavigation) = AccountMenuPlaces(
        lockedChats = navigation.onOpenLockedChats.takeIf { lockedChats },
        communities = navigation.onOpenCommunities.takeIf { communities },
        bots = navigation.onOpenMyBots.takeIf { bots },
    )
}

/**
 * Podmíněné položky menu účtu ([AccountMenu]); `null` = položka chybí. Jedna skupina místo tří
 * parametrů — každá další podmíněná položka by jinak přidala parametr funkci, která jich má
 * kolem dvaceti.
 */
@Immutable
internal data class AccountMenuPlaces(
    val lockedChats: (() -> Unit)?,
    val communities: (() -> Unit)?,
    val bots: (() -> Unit)?,
)

/**
 * [AccountMenuPresence] účtu. Zamčené chaty a komunity jsou živé; vlastní boty se čtou jednou
 * (`getOwnedBots`, update na vlastnictví TDLib nemá) — nový bot od BotFathera přibude po
 * dalším otevření seznamu chatů.
 */
@Composable
internal fun rememberAccountMenuPresence(): AccountMenuPresence {
    val lockedChats by koinInject<AccountSettings>().lockedChats.collectAsStateWithLifecycle()
    val communities by koinInject<CommunityRepository>().joined.collectAsStateWithLifecycle()
    val profiles = koinInject<ProfileRepository>()
    val bots by produceState(false, profiles) { value = profiles.ownedBots().getOrNull()?.isNotEmpty() == true }
    return AccountMenuPresence(lockedChats = !lockedChats.isNullOrEmpty(), communities = communities.isNotEmpty(), bots = bots)
}
