package eu.tintera.plume.core.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.chats_section_pinned
import eu.tintera.plume.resources.profile_open
import eu.tintera.plume.resources.push_pin_filled_24dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Řádek vlákna v seznamu uvnitř chatu: téma skupiny, téma Uložených zpráv, vlákno přímých zpráv
 * kanálu. Kostra je společná (plocha bloku, podržení jako u chatu, ikona nebo avatar [leading],
 * nad náhledem [preview] název a čas), liší se jen sloty: ikony za názvem [titleIcons] (zavřené,
 * ztlumené), odznaky vpravo přes celou výšku [trailing] a co je v náhledu. Dřív ji měl každý
 * seznam jako vlastní kopii; úprava jednoho by se do ostatních nedostala.
 *
 * Čas je pozdější z [timestamp]; s [unread] je název polotučný a čas v barvě `primary`, jako
 * nepřečtený chat v seznamu chatů.
 */
@Composable
fun TopicListRow(
    title: String,
    timestamp: Int?,
    shape: Shape,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    leading: @Composable () -> Unit,
    preview: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    pinned: Boolean = false,
    unread: Boolean = false,
    titleIcons: @Composable RowScope.() -> Unit = {},
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.groupRow,
        // Podržení otevře nabídku nad vláknem, jako podržení chatu v seznamu chatů.
        modifier = modifier.fillMaxWidth().clip(shape).contextClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            leading()
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (pinned) TopicRowIcon(Res.drawable.push_pin_filled_24dp, stringResource(Res.string.chats_section_pinned))
                    // Název a ikony za ním vyplní zbytek řádku, takže čas sedí na konci. Název
                    // uvnitř má váhu BEZ vyplnění — se dvěma vahami vedle sebe (název a mezera)
                    // si řádek rozdělily napůl a čas visel uprostřed.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (unread) FontWeight.SemiBold else null,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        titleIcons()
                    }
                    timestamp?.let {
                        Text(
                            text = it.asRelativeTime(),
                            style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                            color = if (unread) MaterialTheme.colorScheme.primary else secondaryColor,
                            maxLines = 1,
                        )
                    }
                }
                preview()
            }
            trailing()
        }
    }
}

/** Malá ikona v řádku názvu [TopicListRow] (špendlík, zámek, ztlumení); popis čte čtečka. */
@Composable
fun TopicRowIcon(icon: DrawableResource, description: String) {
    Icon(
        painterResource(icon),
        contentDescription = description,
        modifier = Modifier.size(14.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Náhled poslední zprávy v [TopicListRow]: jeden řádek, zalomení jako mezery, vlastní emoji
 * v textu. [prefix] (koncept, odesílatel) stojí před textem ve vlastním stylu.
 */
@Composable
fun TopicPreviewText(
    text: String,
    entities: List<MessageEntity>,
    modifier: Modifier = Modifier,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant,
    prefix: AnnotatedString? = null,
) {
    val customEmoji = mutableSetOf<Long>()
    val annotated = buildAnnotatedString {
        prefix?.let { append(it) }
        customEmoji += appendWithCustomEmoji(text.replace('\n', ' '), entities)
    }
    Text(
        text = annotated,
        inlineContent = customEmojiInlineContent(customEmoji),
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Velikost ikony nebo avataru vlákna v [TopicListRow]; menší než avatar chatu, váhu nese název. */
val TopicListRowLeadingSize = 44.dp

/**
 * Titul horní lišty seznamu vláken: avatar a název chatu, které přiletí ze seznamu chatů
 * (sdílené klíče jako v hlavičce konverzace), a pod nimi [subtitle] („Témata", „Přímé zprávy").
 * S [onOpenProfile] se ťuknutím otevře profil; vlnka je v zaobleném obdélníku, ne přes celou
 * výšku lišty. [avatarShape] je tvar podle druhu chatu, s jakým avatar přiletěl.
 */
@Composable
fun TopicListTitle(
    chatId: Long,
    title: String,
    subtitle: String,
    avatarFileId: Int?,
    modifier: Modifier = Modifier,
    avatarShape: Shape = androidx.compose.foundation.shape.CircleShape,
    isSavedMessages: Boolean = false,
    onOpenProfile: (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = if (onOpenProfile == null) {
            modifier
        } else {
            modifier
                .clip(ShapeDefaults.Medium)
                .clickable(onClickLabel = stringResource(Res.string.profile_open), onClick = onOpenProfile)
                .padding(4.dp)
        },
    ) {
        Avatar(
            chatId = chatId,
            title = title,
            avatarFileId = avatarFileId,
            size = 36.dp, // stejně jako avatar v hlavičce konverzace — je to tatáž plocha
            isSavedMessages = isSavedMessages,
            shape = avatarShape,
            modifier = Modifier.padding(end = 12.dp).sharedNavElement(chatAvatarKey(chatId)),
        )
        Column {
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.sharedNavText(chatTitleKey(chatId)),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
