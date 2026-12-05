package eu.tintera.plume.features.profile

import eu.tintera.plume.core.ui.groupRowBackground
import eu.tintera.plume.features.webapp.BotLocationRow
import eu.tintera.plume.features.webapp.rememberBotLocation
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import eu.tintera.plume.core.telegram.CollectibleItem
import eu.tintera.plume.core.telegram.isCollectiblePhone
import eu.tintera.plume.core.ui.groupRow
import androidx.compose.ui.semantics.heading
import eu.tintera.plume.resources.profile_personal_channel
import eu.tintera.plume.resources.profile_personal_channel_subscribers
import eu.tintera.plume.core.telegram.Birthdate
import eu.tintera.plume.core.ui.label
import eu.tintera.plume.resources.birthdate_age
import eu.tintera.plume.resources.birthdate_row
import eu.tintera.plume.resources.birthdate_with_age
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import eu.tintera.plume.resources.profile_bookmarks_count
import eu.tintera.plume.resources.profile_bookmarks
import eu.tintera.plume.resources.contact_note
import eu.tintera.plume.core.ui.durationText
import androidx.compose.foundation.clickable
import eu.tintera.plume.resources.profile_notif_title
import eu.tintera.plume.core.telegram.ChatNotificationPrefs
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.ui.components.avatarShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.ChatProfile
import eu.tintera.plume.core.telegram.ProfileKind
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.core.ui.GROUP_ITEM_SPACING
import eu.tintera.plume.core.ui.groupItemShape
import eu.tintera.plume.core.ui.grouped
import eu.tintera.plume.core.ui.RichText
import eu.tintera.plume.core.ui.QuoteBlockStyle
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.business_address
import eu.tintera.plume.resources.business_hours
import eu.tintera.plume.resources.secret_chat_key_title
import eu.tintera.plume.resources.secret_chat_key_compare
import eu.tintera.plume.resources.chat_color_default
import eu.tintera.plume.resources.chat_color_title
import androidx.compose.foundation.shape.CircleShape
import eu.tintera.plume.ui.tokens.ThemeColor
import eu.tintera.plume.features.settings.label
import eu.tintera.plume.resources.invite_subscribers
import eu.tintera.plume.resources.profile_bio
import eu.tintera.plume.resources.profile_description
import eu.tintera.plume.resources.profile_info
import eu.tintera.plume.resources.profile_linked_channel
import eu.tintera.plume.resources.profile_linked_discussion
import eu.tintera.plume.resources.profile_phone
import eu.tintera.plume.resources.profile_username
import eu.tintera.plume.resources.profile_username_more
import eu.tintera.plume.resources.profile_username_value
import eu.tintera.plume.resources.auto_delete_title
import eu.tintera.plume.resources.auto_delete_off
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Údaje jako blok zaoblených řádků — stejný jazyk jako skupiny v seznamu chatů a obsah záložek
 * pod ním. Karta `SettingsGroup` (výplň `surfaceContainerHighest`) byla vedle světlých řádků
 * záložek tmavší plocha a profil z toho měl dva různé vzhledy pro „seznam věcí".
 */
@Composable
internal fun ProfileInfo(
    profile: ChatProfile,
    notifications: ChatNotificationPrefs?,
    bookmarkCount: Int,
    onOpenBookmarks: () -> Unit,
    onLinkClick: (String) -> Unit,
    onOpenLinkedChat: () -> Unit,
    onOpenPersonalChannel: () -> Unit,
    onOpenNotifications: () -> Unit,
    /** Ukládání do galerie v tomhle chatu; `null` = řádek se neukazuje (desktop, tajný chat, Uložené). */
    autosave: ChatAutosave?,
    onOpenAutosave: () -> Unit,
    /** `null` = mazání měnit nesmí; řádek se pak jen ukáže, když je zapnuté. */
    onOpenAutoDelete: (() -> Unit)?,
    onOpenSecretKey: () -> Unit,
    /** Barva konverzace; `null` = barvy aplikace. */
    chatColor: ThemeColor?,
    /** `null` = barvu nastavit nejde a řádek se neukazuje. */
    onOpenChatColor: (() -> Unit)?,
    onOpenBusinessHours: () -> Unit,
    onOpenBusinessAddress: () -> Unit,
    /** Sběratelská jména nebo číslo z Fragmentu — ťuknutí na řádek ukáže, kdy a za kolik se koupily. */
    onOpenCollectible: (List<CollectibleItem>) -> Unit,
) {
    // Poloha pro mini aplikaci bota: řádek jen u bota, který se na ni už ptal.
    val botLocation = profile.userId?.takeIf { profile.kind == ProfileKind.Bot }?.let { rememberBotLocation(it) }
    val rows = buildList<@Composable (Shape) -> Unit> {
        profile.usernames.firstOrNull()?.let { username ->
            val collectibles = profile.usernames.filter { it in profile.collectibleUsernames }.map { CollectibleItem.Username(it) }
            add { shape ->
                ProfileInfoRow(
                    label = stringResource(Res.string.profile_username),
                    shape = shape,
                    onClick = { onOpenCollectible(collectibles) }.takeIf { collectibles.isNotEmpty() },
                ) {
                    Column {
                        Text(stringResource(Res.string.profile_username_value, username), style = MaterialTheme.typography.bodyLarge)
                        // Další zapnutá jména (sběratelská z Fragmentu) pod hlavním — najdou ho podle všech.
                        val others = profile.usernames.drop(1)
                        if (others.isNotEmpty()) {
                            val joined = others.map { stringResource(Res.string.profile_username_value, it) }.joinToString(", ")
                            Text(
                                stringResource(Res.string.profile_username_more, joined),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        profile.phone?.let { phone ->
            add { shape ->
                ProfileInfoRow(
                    label = stringResource(Res.string.profile_phone),
                    shape = shape,
                    onClick = { onOpenCollectible(listOf(CollectibleItem.Phone(phone))) }.takeIf { isCollectiblePhone(phone) },
                ) {
                    Text(phone, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        profile.birthdate?.let { birthdate ->
            add { shape ->
                ProfileInfoRow(label = stringResource(Res.string.birthdate_row), shape = shape) {
                    Text(birthdateWithAge(birthdate), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (profile.about.isNotBlank()) {
            val isPerson = profile.kind == ProfileKind.User || profile.kind == ProfileKind.Bot
            add { shape ->
                ProfileInfoRow(
                    label = stringResource(if (isPerson) Res.string.profile_bio else Res.string.profile_description),
                    shape = shape,
                ) {
                    RichText(
                        text = profile.about,
                        entities = profile.aboutEntities,
                        style = MaterialTheme.typography.bodyLarge,
                        onLinkClick = onLinkClick,
                        // Bio i popis skupiny můžou nést citaci; řádek stojí na
                        // `groupRow`, takže blok musí mít plochu jinou.
                        quote = QuoteBlockStyle(background = MaterialTheme.colorScheme.surfaceContainerHigh),
                    )
                }
            }
        }
        // Firma: otevírací doba a adresa hned za popisem — kvůli nim se do profilu firmy chodí.
        profile.business?.let { business ->
            if (business.openingHours.isNotEmpty()) {
                add { shape ->
                    ProfileInfoRow(label = stringResource(Res.string.business_hours), shape = shape, onClick = onOpenBusinessHours) {
                        Text(openingStateText(business.openingHours), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            business.address?.let { address ->
                add { shape ->
                    ProfileInfoRow(label = stringResource(Res.string.business_address), shape = shape, onClick = onOpenBusinessAddress) {
                        Text(address, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
        // Poznámka ke kontaktu (vidí ji jen uživatel) patří k člověku jako bio — hned za ním.
        profile.contact?.takeIf { it.note.isNotBlank() }?.let { contact ->
            add { shape ->
                ProfileInfoRow(label = stringResource(Res.string.contact_note), shape = shape) {
                    RichText(
                        text = contact.note,
                        entities = contact.noteEntities,
                        style = MaterialTheme.typography.bodyLarge,
                        onLinkClick = onLinkClick,
                    )
                }
            }
        }
        // Osobní kanál patří k člověku jako bio — hned za ním. Ťuknutí kanál otevře.
        profile.personalChannel?.let { channel ->
            add { shape ->
                ProfileInfoRow(
                    label = channel.subscribers?.let { count ->
                        stringResource(
                            Res.string.profile_personal_channel_subscribers,
                            pluralStringResource(Res.plurals.invite_subscribers, count, count.grouped()),
                        )
                    } ?: stringResource(Res.string.profile_personal_channel),
                    shape = shape,
                    onClick = onOpenPersonalChannel,
                    trailing = {
                        Avatar(
                            chatId = channel.chatId,
                            title = channel.title,
                            avatarFileId = channel.photoFileId,
                            size = 40.dp,
                            shape = ChatKind.Channel.avatarShape(),
                        )
                    },
                ) {
                    Text(channel.title, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        // Propojený chat je údaj o chatu jako popis — za ním, před nastaveními. Ťuknutí ho otevře.
        profile.linkedChat?.let { linked ->
            add { shape ->
                ProfileInfoRow(
                    label = stringResource(
                        if (profile.kind == ProfileKind.Channel) Res.string.profile_linked_discussion else Res.string.profile_linked_channel,
                    ),
                    shape = shape,
                    onClick = onOpenLinkedChat,
                ) {
                    Text(linked.title, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        // Šifrovací klíč tajného chatu je údaj o chatu — za údaji o člověku, před nastaveními.
        profile.secretChatKey?.let { key ->
            add { shape ->
                SettingRow(
                    title = stringResource(Res.string.secret_chat_key_title),
                    value = stringResource(Res.string.secret_chat_key_compare),
                    shape = shape,
                    onClick = onOpenSecretKey,
                    trailing = { SecretChatIdenticon(key, size = 40.dp) },
                )
            }
        }
        // Automatické mazání je nastavení chatu jako upozornění, takže stojí u nich — před nimi,
        // protože se týká všech v chatu, upozornění jen mě.
        if (onOpenAutoDelete != null || profile.autoDeleteTime > 0) {
            add { shape ->
                SettingRow(
                    title = stringResource(Res.string.auto_delete_title),
                    value = profile.autoDeleteTime.takeIf { it > 0 }?.let { durationText(it) }
                        ?: stringResource(Res.string.auto_delete_off),
                    shape = shape,
                    onClick = onOpenAutoDelete,
                )
            }
        }
        // Záložky jsou moje, ne údaj o chatu — za údaji, před nastaveními. Jen když nějaké jsou:
        // přidávají se v nabídce nad zprávou a prázdný řádek by nic neřekl.
        if (bookmarkCount > 0) {
            add { shape ->
                SettingRow(
                    title = stringResource(Res.string.profile_bookmarks),
                    value = pluralStringResource(Res.plurals.profile_bookmarks_count, bookmarkCount, bookmarkCount),
                    shape = shape,
                    onClick = onOpenBookmarks,
                )
            }
        }
        // Upozornění poslední: údaje o chatu napřed, jeho nastavení až za nimi. Řádek vede do
        // sheetu s dobou ztlumení a volbami; dlaždice Ztlumit nahoře zůstává rychlým přepínačem.
        notifications?.let { prefs ->
            add { shape ->
                SettingRow(
                    title = stringResource(Res.string.profile_notif_title),
                    value = prefs.summary(),
                    shape = shape,
                    onClick = onOpenNotifications,
                )
            }
        }
        // Ukládání do galerie je nastavení účtu pro tenhle chat — vedle upozornění. Ťuknutí
        // výjimku založí, upraví nebo odebere (v Úložišti jde jen upravit a odebrat).
        // Souhlas s polohou je nastavení účtu pro tohohle bota — mezi nastaveními, tady se dá odvolat.
        botLocation?.let { location ->
            add { shape -> BotLocationRow(location, Modifier.groupRowBackground(shape)) }
        }
        autosave?.let { current ->
            add { shape ->
                SettingRow(title = chatAutosaveLabel(), value = chatAutosaveText(current), shape = shape, onClick = onOpenAutosave)
            }
        }
        // Barva je čistě moje a jen vzhled — až za upozorněními. Puntík nese barvu, jakou chat
        // má: profil sám leží v barvě chatu, takže je to jeho `primary`.
        onOpenChatColor?.let { onClick ->
            add { shape ->
                SettingRow(
                    title = stringResource(Res.string.chat_color_title),
                    value = stringResource(chatColor?.label ?: Res.string.chat_color_default),
                    shape = shape,
                    onClick = onClick,
                    trailing = chatColor?.let {
                        {
                            Box(Modifier.size(CHAT_COLOR_DOT).background(MaterialTheme.colorScheme.primary, CircleShape))
                        }
                    },
                )
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(Res.string.profile_info),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp).semantics { heading() },
        )
        Column(verticalArrangement = Arrangement.spacedBy(GROUP_ITEM_SPACING)) {
            rows.forEachIndexed { index, row -> row(groupItemShape(index, rows.size)) }
        }
    }
}

/** Údaj: hodnota a pod ní, co to je — jako v kontaktech. */
@Composable
private fun ProfileInfoRow(
    label: String,
    shape: Shape,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    value: @Composable () -> Unit,
) {
    ListItem(
        supportingContent = { Text(label) },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.groupRow),
        modifier = Modifier.clip(shape).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        content = value,
    )
}

/**
 * Nastavení chatu: název a pod ním hodnota, jako řádky v Nastavení. Dokud šla nastavení přes
 * [ProfileInfoRow], četl se profil „Vypnuto / Automatické mazání" a „Zapnuto / Upozornění": u údaje
 * o kontaktu je hodnota to, co člověk hledá, u nastavení je to název.
 */
@Composable
private fun SettingRow(
    title: String,
    value: String,
    shape: Shape,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    ListItem(
        supportingContent = { Text(value) },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.groupRow),
        modifier = Modifier.clip(shape).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) { Text(title) }
}

/** „12. října 1990 (35 let)", bez roku jen datum. */
@Composable
private fun birthdateWithAge(birthdate: Birthdate): String {
    val today = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date }
    val label = birthdate.label()
    val age = birthdate.ageOn(today) ?: return label
    return stringResource(Res.string.birthdate_with_age, label, pluralStringResource(Res.plurals.birthdate_age, age, age))
}

private val CHAT_COLOR_DOT = 24.dp
