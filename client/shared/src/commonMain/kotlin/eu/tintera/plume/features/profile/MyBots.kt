package eu.tintera.plume.features.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.accounts.AccountTopAppBar
import eu.tintera.plume.core.adaptive.ContentWidth
import eu.tintera.plume.core.adaptive.ReportNothingToPick
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.MyBotsRoute
import eu.tintera.plume.core.navigation.ShellEntry
import eu.tintera.plume.core.telegram.OwnedBot
import eu.tintera.plume.core.telegram.ProfileRepository
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.core.ui.BackButton
import eu.tintera.plume.core.ui.IntroEmptyState
import eu.tintera.plume.core.ui.groupedItem
import eu.tintera.plume.core.ui.groupRow
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.my_bots_empty
import eu.tintera.plume.resources.my_bots_empty_title
import eu.tintera.plume.resources.my_bots_title
import eu.tintera.plume.resources.profile_username_value
import eu.tintera.plume.resources.smart_toy_24dp
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Moji boti (menu účtu): seznam vlevo, bot se otevře jako chat vedle — odtud profil a Upravit. */
@ShellEntry(pane = EntryPane.List)
@Composable
internal fun ChatsEntryScope.MyBotsEntry(route: MyBotsRoute) {
    MyBotsScreen(onBack = { back(route) }, onOpenBot = { chatId -> openConversation(route.slot, chatId) })
}

/**
 * Boti, které účet vlastní (`getOwnedBots`). Bez ViewModelu: seznam se čte jednou při otevření,
 * jako počty v menu účtu ([rememberAccountMenuPresence]); nový bot od BotFathera přibude při
 * dalším otevření. Úprava bota je v jeho profilu („Upravit"), ne tady.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MyBotsScreen(onBack: () -> Unit, onOpenBot: (chatId: Long) -> Unit, modifier: Modifier = Modifier) {
    val profiles = koinInject<ProfileRepository>()
    // `null` = načítá se; chyba je prázdný seznam (menu položku stejně ukazuje jen s boty).
    val bots by produceState<List<OwnedBot>?>(null, profiles) {
        value = profiles.ownedBots().getOrElse { failure ->
            Logger.withTag("MyBots").w(failure) { "Vlastní boty se nepodařilo načíst." }
            emptyList()
        }
    }
    ReportNothingToPick(bots?.isEmpty() == true)

    Scaffold(
        modifier = modifier,
        topBar = {
            AccountTopAppBar(title = { Text(stringResource(Res.string.my_bots_title)) }, navigationIcon = { BackButton(onBack) })
        },
    ) { padding ->
        val shown = bots
        when {
            shown == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { LoadingIndicator() }
            shown.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                IntroEmptyState(
                    icon = Res.drawable.smart_toy_24dp,
                    title = stringResource(Res.string.my_bots_empty_title),
                    text = stringResource(Res.string.my_bots_empty),
                )
            }
            else -> BotList(shown, padding, onOpenBot)
        }
    }
}

@Composable
private fun BotList(bots: List<OwnedBot>, padding: PaddingValues, onOpenBot: (Long) -> Unit) {
    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.fillMaxSize().widthIn(max = ContentWidth.Reading), contentPadding = PaddingValues(vertical = 8.dp)) {
            itemsIndexed(bots, key = { _, bot -> bot.userId }) { index, bot ->
                ListItem(
                    headlineContent = { Text(bot.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = bot.username?.let { username -> { Text(stringResource(Res.string.profile_username_value, username)) } },
                    leadingContent = { Avatar(chatId = bot.chatId, title = bot.name, avatarFileId = bot.avatarFileId, size = AVATAR_SIZE) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier
                        .groupedItem(index, bots.size, MaterialTheme.colorScheme.groupRow)
                        .clickable { onOpenBot(bot.chatId) },
                )
            }
        }
    }
}

private val AVATAR_SIZE = 48.dp
