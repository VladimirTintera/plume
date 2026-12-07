package eu.tintera.plume.features.stories

import androidx.compose.material3.IconToggleButton
import androidx.compose.ui.semantics.contentDescription
import eu.tintera.plume.resources.music_note_24dp
import eu.tintera.plume.resources.music_off_24dp
import eu.tintera.plume.resources.story_music_remove_menu
import eu.tintera.plume.resources.story_music_add_menu
import eu.tintera.plume.resources.story_music_change
import eu.tintera.plume.resources.media_mute
import eu.tintera.plume.resources.media_unmute
import eu.tintera.plume.resources.volume_off_24dp
import eu.tintera.plume.resources.volume_up_24dp
import eu.tintera.plume.resources.story_cover_menu
import eu.tintera.plume.resources.image_24dp
import eu.tintera.plume.resources.story_replace_media
import eu.tintera.plume.resources.add_photo_alternate_24dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.ActiveStories
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.core.ui.ExpressiveMenu
import eu.tintera.plume.resources.story_share_link
import eu.tintera.plume.resources.story_copy_link
import eu.tintera.plume.resources.story_forward
import eu.tintera.plume.resources.share_24dp
import eu.tintera.plume.resources.link_24dp
import eu.tintera.plume.resources.forward_24dp
import eu.tintera.plume.core.ui.MenuAction
import eu.tintera.plume.core.ui.asRelativeTime
import eu.tintera.plume.ui.components.avatarShape
import eu.tintera.plume.features.media.ON_SCRIM
import eu.tintera.plume.resources.push_pin_24dp
import eu.tintera.plume.resources.keep_off_24dp
import eu.tintera.plume.resources.history_toggle_off_24dp
import eu.tintera.plume.resources.visibility_24dp
import eu.tintera.plume.resources.edit_24dp
import eu.tintera.plume.resources.story_pin
import eu.tintera.plume.resources.story_unpin
import eu.tintera.plume.resources.story_profile_add
import eu.tintera.plume.resources.story_profile_remove
import eu.tintera.plume.resources.story_audience_menu
import eu.tintera.plume.resources.story_edit_caption
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.archive_24dp
import eu.tintera.plume.resources.flag_24dp
import eu.tintera.plume.resources.folder_24dp
import eu.tintera.plume.resources.story_albums_menu
import eu.tintera.plume.resources.story_report
import eu.tintera.plume.resources.profile_more
import eu.tintera.plume.resources.more_vert_24dp
import eu.tintera.plume.resources.story_hide
import eu.tintera.plume.resources.story_unhide
import eu.tintera.plume.resources.unarchive_24dp
import eu.tintera.plume.resources.common_close
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Dílky průběhu, autor, čas a zavření. */
@Composable
internal fun BoxScope.StoryHeader(
    author: ActiveStories,
    index: Int,
    progress: Float,
    postedAt: Int,
    /** Kolik lidí sleduje živý příběh; `null` = není živý (ukáže se čas zveřejnění). */
    liveViewers: Int?,
    onClose: () -> Unit,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onToggleHidden: () -> Unit,
    /** Nahlásit tenhle příběh; `null` = nejde (vlastní, nenačtený). */
    onReport: (() -> Unit)?,
    /** Alba vlastního příběhu; `null` = nejde (cizí, nesmí do alba). */
    onAlbums: (() -> Unit)?,
    /** Správa vlastního příběhu; `null` u cizího. */
    own: OwnStoryMenu?,
    /** Poslat dál a odkaz; `null`, když příběh dál poslat nejde. */
    share: StoryShare?,
    /** Ztlumení u videa a u fotky s hudbou; `null` u fotky bez hudby a živého příběhu. */
    sound: StorySound?,
    /** Hudba příběhu — štítek pod jménem autora; `null` = bez hudby. */
    music: MessageMedia.Audio?,
) {
    Column(
        Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = SHADE_ALPHA), Color.Transparent)))
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 16.dp),
    ) {
        Row(Modifier.padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            author.stories.forEachIndexed { i, _ ->
                val fill = when {
                    i < index -> 1f
                    i == index -> progress
                    else -> 0f
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(ON_SCRIM.copy(alpha = TRACK_ALPHA)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(fill)
                            .height(3.dp)
                            .background(ON_SCRIM),
                    )
                }
            }
        }
        Row(
            Modifier.padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Avatar(
                chatId = author.avatarColorId,
                title = author.title,
                avatarFileId = author.avatarFileId,
                size = 36.dp,
                shape = author.kind.avatarShape(),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    author.title,
                    color = ON_SCRIM,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (liveViewers != null) {
                    LiveStoryBadge(liveViewers)
                } else if (postedAt > 0) {
                    Text(
                        postedAt.asRelativeTime(),
                        color = ON_SCRIM.copy(alpha = SECONDARY_ALPHA),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                music?.let { StoryMusicLabel(it, color = ON_SCRIM.copy(alpha = SECONDARY_ALPHA)) }
            }
            // Skrýt do archivu / vrátit z něj. `canBeArchived` platí jen v hlavním seznamu —
            // u skrytého autora je `false`, a vrátit ho jít musí. Vlastní příběhy nejdou ani jedno.
            val archive = if (author.canBeArchived || author.isHidden) {
                if (author.isHidden) {
                    MenuAction(stringResource(Res.string.story_unhide), Res.drawable.unarchive_24dp) {
                        onMenuOpenChange(false)
                        onToggleHidden()
                    }
                } else {
                    MenuAction(stringResource(Res.string.story_hide), Res.drawable.archive_24dp) {
                        onMenuOpenChange(false)
                        onToggleHidden()
                    }
                }
            } else {
                null
            }
            // Alba jen u vlastního příběhu, který do nich jít smí (`canBeAddedToAlbum`).
            val albums = onAlbums?.let { open ->
                MenuAction(stringResource(Res.string.story_albums_menu), Res.drawable.folder_24dp) {
                    onMenuOpenChange(false)
                    open()
                }
            }
            fun action(label: String, icon: DrawableResource, run: () -> Unit) = MenuAction(label, icon) {
                onMenuOpenChange(false)
                run()
            }
            // Poslat dál a odkaz nahoře: u cizího příběhu je to nejčastější volba v nabídce.
            val shareGroup = listOfNotNull(
                share?.onForward?.let { action(stringResource(Res.string.story_forward), Res.drawable.forward_24dp, it) },
                share?.onCopyLink?.let { action(stringResource(Res.string.story_copy_link), Res.drawable.link_24dp, it) },
                share?.onShareLink?.let { action(stringResource(Res.string.story_share_link), Res.drawable.share_24dp, it) },
            )
            val ownEdit = listOfNotNull(
                own?.onEditCaption?.let { action(stringResource(Res.string.story_edit_caption), Res.drawable.edit_24dp, it) },
                own?.onReplaceMedia?.let { action(stringResource(Res.string.story_replace_media), Res.drawable.add_photo_alternate_24dp, it) },
                own?.onEditCover?.let { action(stringResource(Res.string.story_cover_menu), Res.drawable.image_24dp, it) },
                own?.onAudience?.let { action(stringResource(Res.string.story_audience_menu), Res.drawable.visibility_24dp, it) },
                own?.onEditMusic?.let {
                    action(stringResource(if (own.hasMusic) Res.string.story_music_change else Res.string.story_music_add_menu), Res.drawable.music_note_24dp, it)
                },
                own?.onRemoveMusic?.let { action(stringResource(Res.string.story_music_remove_menu), Res.drawable.music_off_24dp, it) },
            )
            val ownProfile = listOfNotNull(
                own?.onToggleProfile?.let {
                    if (own.onProfile) {
                        action(stringResource(Res.string.story_profile_remove), Res.drawable.history_toggle_off_24dp, it)
                    } else {
                        action(stringResource(Res.string.story_profile_add), Res.drawable.history_toggle_off_24dp, it)
                    }
                },
                own?.onTogglePin?.let {
                    if (own.pinned) {
                        action(stringResource(Res.string.story_unpin), Res.drawable.keep_off_24dp, it)
                    } else {
                        action(stringResource(Res.string.story_pin), Res.drawable.push_pin_24dp, it)
                    }
                },
            )
            // Nahlásit jde cizí příběh, který je vidět; vlastní ne. Vlastní skupina a chybová
            // barva, jako u každé nevratné akce v nabídce.
            val report = onReport?.let { report ->
                MenuAction(stringResource(Res.string.story_report), Res.drawable.flag_24dp, destructive = true) {
                    onMenuOpenChange(false)
                    report()
                }
            }
            sound?.let { sound ->
                val label = stringResource(if (sound.muted) Res.string.media_unmute else Res.string.media_mute)
                IconToggleButton(checked = sound.muted, onCheckedChange = { sound.onToggle() }, shapes = IconButtonDefaults.toggleableShapes()) {
                    Icon(
                        painterResource(if (sound.muted) Res.drawable.volume_off_24dp else Res.drawable.volume_up_24dp),
                        contentDescription = label,
                        tint = ON_SCRIM,
                    )
                }
            }
            if (archive != null || report != null || albums != null || shareGroup.isNotEmpty() || ownEdit.isNotEmpty() || ownProfile.isNotEmpty()) {
                Box {
                    IconButton(onClick = { onMenuOpenChange(true) }, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(Res.drawable.more_vert_24dp), stringResource(Res.string.profile_more), tint = ON_SCRIM)
                    }
                    ExpressiveMenu(
                        expanded = menuOpen,
                        onDismiss = { onMenuOpenChange(false) },
                        groups = listOf(shareGroup, ownEdit, ownProfile + listOfNotNull(albums), listOfNotNull(archive), listOfNotNull(report))
                            .filter { it.isNotEmpty() },
                    )
                }
            }
            IconButton(onClick = onClose, shapes = IconButtonDefaults.shapes()) {
                Icon(painterResource(Res.drawable.close_24dp), stringResource(Res.string.common_close), tint = ON_SCRIM)
            }
        }
    }
}

private const val TRACK_ALPHA = 0.35f
private const val SECONDARY_ALPHA = 0.75f
