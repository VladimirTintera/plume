package eu.tintera.plume.features.profile

import eu.tintera.plume.core.ui.LoadMoreAtEnd
import eu.tintera.plume.core.ui.contextClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.ui.platform.LocalLayoutDirection
import eu.tintera.plume.core.ui.IntroEmptyState
import eu.tintera.plume.core.ui.SearchPill
import eu.tintera.plume.resources.chats_search_clear
import eu.tintera.plume.resources.chats_search_empty_hint
import eu.tintera.plume.resources.profile_members_hidden
import eu.tintera.plume.resources.profile_members_search
import eu.tintera.plume.resources.profile_members_search_empty
import eu.tintera.plume.resources.search_off_24dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.MemberRole
import eu.tintera.plume.core.telegram.ProfileMember
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.core.ui.GROUP_ITEM_SPACING
import eu.tintera.plume.core.ui.groupItemShape
import eu.tintera.plume.core.ui.sharedNavElement
import eu.tintera.plume.core.ui.sharedNavText
import eu.tintera.plume.ui.components.LocalSavedMessagesChatId
import eu.tintera.plume.core.ui.chatAvatarKey
import eu.tintera.plume.core.ui.chatTitleKey
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.profile_bot
import eu.tintera.plume.resources.smart_toy_24dp
import eu.tintera.plume.resources.shield_person_filled_24dp
import eu.tintera.plume.resources.star_filled_24dp
import eu.tintera.plume.resources.profile_role_admin
import eu.tintera.plume.resources.profile_role_owner
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Pole hledání nad členy; [query] je jen výchozí text, dál ho drží pole samo. */
internal class MemberSearch(val query: String, val onQueryChange: (String) -> Unit)

/**
 * Členové skupiny: bloky zaoblených řádků, stránkované a — u velké skupiny — s hledáním.
 *
 * **Pole hledání NEODJÍŽDÍ se seznamem**, stojí nad ním. Stejná úvaha jako u `ChatPicker`:
 * u skupiny s tisíci členy je hledání to hlavní, a zmizet by mělo přesně ve chvíli, kdy ho
 * uživatel po chvíli marného listování potřebuje.
 */
@Composable
internal fun ProfileMembersList(
    list: MemberList,
    contentPadding: PaddingValues,
    onOpen: (userId: Long) -> Unit,
    /** Dlouhý stisk: nabídka správy člena. Otevře se, jen když je co nabídnout. */
    onManage: (userId: Long) -> Unit,
    onLoadMore: () -> Unit,
    /** `null` = hledání se nenabízí (skupina se vejde na jednu stránku). */
    search: MemberSearch?,
    /** Skupina skrývá členy: server vydal jen správce a musí se to říct. */
    hidden: Boolean,
    modifier: Modifier = Modifier,
) {
    val layoutDirection = LocalLayoutDirection.current
    Column(modifier.fillMaxSize()) {
        if (hidden) {
            /*
             * Bez vysvětlení vypadalo šestnáct lidí u skupiny s jedenácti tisíci členy jako
             * nedotažený seznam. Tlačítko „zobrazit všechny" tu není čím nahradit — rozhodla
             * o tom skupina, ne aplikace.
             */
            Text(
                stringResource(Res.string.profile_members_hidden),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(
                    start = contentPadding.calculateStartPadding(layoutDirection) + 4.dp,
                    end = contentPadding.calculateEndPadding(layoutDirection) + 4.dp,
                    top = contentPadding.calculateTopPadding(),
                ),
            )
        }
        if (search != null) {
            SearchPill(
                initialQuery = search.query,
                onQueryChange = search.onQueryChange,
                placeholder = stringResource(Res.string.profile_members_search),
                clearDescription = stringResource(Res.string.chats_search_clear),
                modifier = Modifier.padding(
                    start = contentPadding.calculateStartPadding(layoutDirection),
                    end = contentPadding.calculateEndPadding(layoutDirection),
                    top = contentPadding.calculateTopPadding(),
                ),
            )
        }
        val members = list.members
        when {
            members == null -> Box(
                Modifier.fillMaxSize().padding(contentPadding),
                contentAlignment = Alignment.Center,
            ) { TabLoading() }

            // Prázdno bez dotazu je skupina, jejíž členy server nevydal; tam není co radit.
            members.isEmpty() && list.query.isNotEmpty() -> IntroEmptyState(
                icon = Res.drawable.search_off_24dp,
                title = stringResource(Res.string.profile_members_search_empty),
                text = stringResource(Res.string.chats_search_empty_hint),
                containerColor = Color.Transparent,
                modifier = Modifier.fillMaxSize().padding(bottom = contentPadding.calculateBottomPadding()),
            )

            else -> MemberRows(list, members, contentPadding, onOpen, onManage, onLoadMore)
        }
    }
}

@Composable
private fun MemberRows(
    list: MemberList,
    members: List<ProfileMember>,
    contentPadding: PaddingValues,
    onOpen: (userId: Long) -> Unit,
    onManage: (userId: Long) -> Unit,
    onLoadMore: () -> Unit,
) {
    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(GROUP_ITEM_SPACING),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(members, key = { _, it -> it.sender.id }) { index, member ->
            if (list.nextOffset != null) LoadMoreAtEnd(index, members.size, onLoadMore)
            /*
             * Ťuknutí otevře soukromý chat s členem (id chatu = id uživatele), takže avatar
             * a jméno letí do hlavičky konverzace týmiž klíči jako ze seznamu chatů. Kromě
             * vlastního účtu: ten vede do Uložených zpráv, které mají místo fotky záložku.
             */
            val flies = member.sender.id != LocalSavedMessagesChatId.current
            ListItem(
                leadingContent = {
                    Avatar(
                        chatId = member.sender.id,
                        title = member.sender.title,
                        avatarFileId = member.sender.avatarFileId,
                        size = MEMBER_AVATAR_SIZE,
                        modifier = if (flies) Modifier.sharedNavElement(chatAvatarKey(member.sender.id)) else Modifier,
                    )
                },
                // Bot je pod jménem, ne ve štítku: štítek patří roli a bot bývá i správce.
                supportingContent = if (member.isBot) {
                    { BotLabel() }
                } else {
                    null
                },
                trailingContent = if (member.hasLabel) {
                    { MemberRoleLabel(member) }
                } else {
                    null
                },
                colors = rowColors(),
                modifier = Modifier
                    .animateItem()
                    .clip(groupItemShape(index, members.size))
                    /*
                     * Ťuknutí otevírá konverzaci jako dřív; správa je dlouhý stisk, stejně jako
                     * akce nad chatem v seznamu. Kdyby ťuknutí otevíralo nabídku, zmizela by
                     * nejčastější cesta „napsat tomuhle člověku".
                     */
                    .contextClickable(
                        onClick = { onOpen(member.sender.id) },
                        onLongClick = { onManage(member.sender.id) },
                    ),
            ) {
                Text(
                    member.sender.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (flies) Modifier.sharedNavText(chatTitleKey(member.sender.id)) else Modifier,
                )
            }
        }
        if (list.loadingMore) {
            item(key = MEMBERS_LOADING_KEY) { TabLoading() }
        }
    }
}

/** Štítek na konci řádku má vlastník, správce a každý, komu skupina dala vlastní štítek. */
internal val ProfileMember.hasLabel: Boolean
    get() = role != MemberRole.Member || tag != null

/**
 * Role jako tonální štítek — holé barevné slovo na konci řádku vypadalo jako odkaz.
 *
 * - **Vlastník a správce se liší barvou I ikonou.** Vlastník je terciární s hvězdou, správce
 *   sekundární se štítem: se stejnou barvou se vlastník mezi správci ztrácel, a barva sama
 *   nestačí (barvoslepost, paleta se zvýšeným kontrastem) — proto i ikona.
 * - **Vlastní štítek člena ([ProfileMember.tag]) nahrazuje slovo role**, ikona a barva role
 *   zůstávají — „Moderátor" se hvězdou pořád říká, že jde o vlastníka. Tak to ukazují i oficiální
 *   klienti. Běžný člen se štítkem má neutrální štítek bez ikony: nic neřídí.
 */
@Composable
private fun MemberRoleLabel(member: ProfileMember) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (member.role) {
        MemberRole.Owner -> colors.tertiaryContainer to colors.onTertiaryContainer
        MemberRole.Admin -> colors.secondaryContainer to colors.onSecondaryContainer
        MemberRole.Member -> colors.surfaceContainerHigh to colors.onSurfaceVariant
    }
    val icon = when (member.role) {
        MemberRole.Owner -> Res.drawable.star_filled_24dp
        MemberRole.Admin -> Res.drawable.shield_person_filled_24dp
        MemberRole.Member -> null
    }
    val text = member.tag ?: when (member.role) {
        MemberRole.Owner -> stringResource(Res.string.profile_role_owner)
        MemberRole.Admin -> stringResource(Res.string.profile_role_admin)
        MemberRole.Member -> return
    }
    Surface(shape = RoundedCornerShape(percent = 50), color = container, contentColor = content) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .padding(start = if (icon != null) 8.dp else 10.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        ) {
            if (icon != null) {
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(ROLE_ICON_SIZE))
            }
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // Štítek píše skupina a může být dlouhý; jméno člena má přednost.
                modifier = Modifier.widthIn(max = MAX_TAG_WIDTH),
            )
        }
    }
}

@Composable
private fun BotLabel() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(painterResource(Res.drawable.smart_toy_24dp), contentDescription = null, modifier = Modifier.size(ROLE_ICON_SIZE))
        Text(stringResource(Res.string.profile_bot))
    }
}

private const val MEMBERS_LOADING_KEY = "members-loading"
private val ROLE_ICON_SIZE = 14.dp
private val MAX_TAG_WIDTH = 120.dp
