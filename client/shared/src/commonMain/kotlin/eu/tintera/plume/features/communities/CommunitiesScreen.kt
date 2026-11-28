package eu.tintera.plume.features.communities

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.accounts.AccountTopAppBar
import eu.tintera.plume.core.adaptive.ContentWidth
import eu.tintera.plume.core.telegram.CommunityRepository
import eu.tintera.plume.core.telegram.CommunityRole
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.core.ui.GroupedColumn
import eu.tintera.plume.core.ui.IntroEmptyState
import eu.tintera.plume.core.ui.rememberRestoringScrollState
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.arrow_back_24dp
import eu.tintera.plume.resources.common_back
import eu.tintera.plume.resources.communities_empty
import eu.tintera.plume.resources.communities_empty_title
import eu.tintera.plume.resources.communities_title
import eu.tintera.plume.resources.community_role_administrator
import eu.tintera.plume.resources.community_role_creator
import eu.tintera.plume.resources.community_role_member
import eu.tintera.plume.resources.group_24dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * Komunity účtu (menu účtu → Komunity). Seznam drží repository z updatů, takže obrazovka
 * ViewModel nepotřebuje; detail se otevře do téhož panelu ([onOpenCommunity]).
 */
@Composable
fun CommunitiesScreen(
    onBack: () -> Unit,
    onOpenCommunity: (communityId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val repository = koinInject<CommunityRepository>()
    val communities by repository.joined.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        topBar = {
            AccountTopAppBar(
                title = { Text(stringResource(Res.string.communities_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(Res.drawable.arrow_back_24dp), contentDescription = stringResource(Res.string.common_back))
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            if (communities.isEmpty()) {
                IntroEmptyState(
                    icon = Res.drawable.group_24dp,
                    title = stringResource(Res.string.communities_empty_title),
                    text = stringResource(Res.string.communities_empty),
                )
                return@Box
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .widthIn(max = ContentWidth.Reading)
                    .verticalScroll(rememberRestoringScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                GroupedColumn {
                    communities.forEach { community ->
                        val role = when (community.role) {
                            CommunityRole.Creator -> stringResource(Res.string.community_role_creator)
                            CommunityRole.Administrator -> stringResource(Res.string.community_role_administrator)
                            else -> stringResource(Res.string.community_role_member)
                        }
                        ListItem(
                            supportingContent = { Text(role) },
                            leadingContent = {
                                Avatar(
                                    chatId = community.id,
                                    title = community.name,
                                    avatarFileId = community.photoFileId,
                                    size = AVATAR_SIZE,
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { onOpenCommunity(community.id) },
                        ) { Text(community.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
    }
}

private val AVATAR_SIZE = 48.dp
