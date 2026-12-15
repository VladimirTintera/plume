package eu.tintera.plume.features.profile

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.material3.ScaffoldDefaults
import eu.tintera.plume.core.share.ShareRequests
import eu.tintera.plume.core.share.ShareTarget
import eu.tintera.plume.core.telegram.BOT_FATHER_NEW_BOT_COMMAND
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import eu.tintera.plume.core.navigation.LinkOpenRequests
import eu.tintera.plume.core.telegram.BOT_FATHER_NEW_BOT_URL
import eu.tintera.plume.core.telegram.BotManagement
import eu.tintera.plume.resources.add_24dp
import eu.tintera.plume.resources.my_bots_new
import org.jetbrains.compose.resources.painterResource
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
    val links = koinInject<LinkOpenRequests>()
    val shares = koinInject<ShareRequests>()
    val bots = koinInject<ProfileRepository>()
    val scope = rememberCoroutineScope()
    MyBotsScreen(
        onBack = { back(route) },
        onOpenBot = { chatId -> openConversation(route.slot, chatId) },
        onNewBot = {
            // Jako bot ze seznamu: BotFather vedle seznamu, `/newbot` v poli stejnou cestou jako
            // `?text=` z odkazu. Odkaz zvenčí by seznam botů vyměnil za seznam chatů.
            scope.launch {
                val botFather = bots.botFatherChatId()
                if (botFather == null) {
                    links.request(BOT_FATHER_NEW_BOT_URL, route.slot, over = true)
                } else {
                    shares.start(BOT_FATHER_NEW_BOT_COMMAND, hasFiles = false, target = ShareTarget(route.slot, botFather, confirm = false))
                    openConversation(route.slot, botFather)
                }
            }
        },
    )
}

/**
 * Boti, které účet vlastní (`getOwnedBots`). Bez ViewModelu: seznam se čte při otevření a znovu
 * s každou zprávou od BotFathera ([BotManagement.ownedBotsLive]), takže nový bot přibude, jakmile
 * ho BotFather potvrdí. Úprava bota je v jeho profilu („Upravit"), ne tady. Nového bota zakládá
 * BotFather: FAB otevře chat s ním a `/newbot` připravený v poli ([BOT_FATHER_NEW_BOT_COMMAND]).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MyBotsScreen(onBack: () -> Unit, onOpenBot: (chatId: Long) -> Unit, onNewBot: () -> Unit, modifier: Modifier = Modifier) {
    val profiles = koinInject<ProfileRepository>()
    // `null` = načítá se; chyba je prázdný seznam (menu položku stejně ukazuje jen s boty).
    val bots by produceState<List<OwnedBot>?>(null, profiles) {
        profiles.ownedBotsLive().collect { result ->
            value = result.getOrElse { failure ->
                Logger.withTag("MyBots").w(failure) { "Vlastní boty se nepodařilo načíst." }
                value ?: emptyList()
            }
        }
    }
    ReportNothingToPick(bots?.isEmpty() == true)

    Scaffold(
        modifier = modifier,
        // Klávesnice z konverzace vedle (list-detail) by jinak FAB zakryla. Popis insetů, ne
        // čísla: hodnota se nemění se změnou scény (past s rozložením Foldu, viz CLAUDE.md).
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.union(WindowInsets.ime),
        topBar = {
            AccountTopAppBar(title = { Text(stringResource(Res.string.my_bots_title)) }, navigationIcon = { BackButton(onBack) })
        },
        floatingActionButton = {
            // Obsahová varianta, ne `text`/`icon`: ta popisek skrývá před čtečkou obrazovky.
            ExtendedFloatingActionButton(onClick = onNewBot) {
                Icon(painterResource(Res.drawable.add_24dp), contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(Res.string.my_bots_new))
            }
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
        LazyColumn(Modifier.fillMaxSize().widthIn(max = ContentWidth.Reading), contentPadding = PaddingValues(top = 8.dp, bottom = FAB_CLEARANCE)) {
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

/** Poslední bot nesmí zůstat pod FAB. */
private val FAB_CLEARANCE = 88.dp
