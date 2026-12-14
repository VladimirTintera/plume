package eu.tintera.plume.features.profile

import eu.tintera.plume.core.ui.OverflowMenuButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import eu.tintera.plume.resources.profile_stories_open
import eu.tintera.plume.ui.components.storyRing
import eu.tintera.plume.ui.components.storyRingState
import eu.tintera.plume.core.ui.MediumButtonIcon
import eu.tintera.plume.core.ui.MediumButton
import eu.tintera.plume.core.ui.label
import androidx.compose.material3.IconButtonDefaults
import eu.tintera.plume.resources.contact_add
import eu.tintera.plume.resources.contact_edit
import eu.tintera.plume.resources.verification_fake_warning
import eu.tintera.plume.resources.verification_scam_warning
import eu.tintera.plume.resources.verification_verified
import eu.tintera.plume.core.telegram.Verification
import eu.tintera.plume.resources.verification_by_bot
import eu.tintera.plume.resources.verification_by_bot_named
import eu.tintera.plume.core.telegram.BotVerificationNote
import eu.tintera.plume.core.ui.VerificationBadge
import eu.tintera.plume.core.ui.EmojiStatusBadge
import androidx.compose.ui.platform.LocalHapticFeedback
import eu.tintera.plume.core.ui.toggle
import eu.tintera.plume.resources.edit_24dp
import eu.tintera.plume.resources.profile_edit
import eu.tintera.plume.resources.chat_insights_title
import eu.tintera.plume.resources.bar_chart_24dp
import eu.tintera.plume.resources.chat_places_title
import eu.tintera.plume.resources.location_on_24dp
import eu.tintera.plume.core.ui.MenuAction
import androidx.compose.foundation.clickable
import eu.tintera.plume.ui.components.avatarShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.width
import eu.tintera.plume.core.ui.confirm
import androidx.compose.animation.fadeOut
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.ChatProfile
import eu.tintera.plume.core.telegram.ProfileKind
import eu.tintera.plume.core.ui.WithTooltip
import androidx.compose.material3.TooltipAnchorPosition
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.core.ui.grouped
import eu.tintera.plume.core.ui.chatAvatarKey
import eu.tintera.plume.core.ui.chatTitleKey
import eu.tintera.plume.core.ui.sharedNavElement
import eu.tintera.plume.core.ui.sharedNavText
import eu.tintera.plume.core.ui.describe
import eu.tintera.plume.resources.Res
import eu.tintera.plume.features.settings.label
import eu.tintera.plume.resources.person_add_24dp
import eu.tintera.plume.resources.profile_open_app
import eu.tintera.plume.resources.apps_24dp
import eu.tintera.plume.resources.channel_direct_message
import eu.tintera.plume.resources.direct_topics_subtitle
import eu.tintera.plume.resources.mail_24dp
import eu.tintera.plume.resources.invite_members
import eu.tintera.plume.resources.invite_subscribers
import eu.tintera.plume.resources.notifications_24dp
import eu.tintera.plume.resources.notifications_off_24dp
import eu.tintera.plume.resources.profile_bot
import eu.tintera.plume.resources.profile_photos_open
import eu.tintera.plume.resources.profile_mute
import eu.tintera.plume.resources.profile_search
import eu.tintera.plume.resources.profile_unmute
import eu.tintera.plume.resources.search_24dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ProfileHeader(
    state: ChatProfileState,
    profile: ChatProfile,
    /** Posun profilu v px; čte se až při kreslení avataru, scroll nic nerekomponuje. */
    scroll: () -> Int,
    /** Spodek jména v px od vršku hlavičky — odtud výš ho nese lišta. */
    onTitlePlaced: (Int) -> Unit,
    onOpenPhotos: () -> Unit,
    /** Ťuknutí na avatar s lemem: aktivní příběhy chatu. */
    onOpenStories: () -> Unit,
) {
    val avatarShape = profile.kind.chatKind().avatarShape()
    // Bez fotky (iniciály) není co prohlížet; Uložené zprávy profil nemají.
    val hasPhoto = (profile.photoFileId ?: profile.photoThumbnailFileId) != null &&
        profile.kind != ProfileKind.SavedMessages
    // Aktivní příběhy mají přednost před fotkami: lem slibuje, že ťuknutí je pustí (jako
    // v seznamu chatů). Historie fotek zůstává bez příběhů.
    val activeStories = state.activeStories
    val ring = activeStories?.storyRingState()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Avatar(
            chatId = profile.chatId,
            title = profile.title,
            avatarFileId = profile.photoFileId ?: profile.photoThumbnailFileId,
            size = HEADER_AVATAR_SIZE,
            // Stejný tvar jako v seznamu a hlavičce konverzace, odkud avatar přiletěl.
            shape = avatarShape,
            modifier = Modifier
                .sharedNavElement(chatAvatarKey(profile.chatId))
                .graphicsLayer {
                    /*
                     * Avatar se při sbalování zmenšuje do jména pod sebou a mizí, místo aby odjel
                     * pod lištu useknutý její hranou. Průběh je podíl výšky avataru, o který
                     * profil odjel. Zmenšuje se ke SPODKU a právě o tolik, o kolik odjel: vršek
                     * tím stojí těsně pod lištou a spodek jede se jménem. S menším zmenšením
                     * (zkoušeno 0,5) vršek dál utíkal pod lištu a byl useknutý. Posun (parallax)
                     * ne — avatar by najel na jméno, které jede plnou rychlostí.
                     */
                    val progress = (scroll() / size.height).coerceIn(0f, 1f)
                    val scale = 1f - progress
                    scaleX = scale
                    scaleY = scale
                    alpha = 1f - progress
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                // Lem příběhů PŘED ořezem — kreslí se ven z avataru a ořez by ho uřízl.
                .storyRing(
                    ring = ring,
                    shape = avatarShape,
                    unreadColor = if (ring?.closeFriends == true) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                    readColor = MaterialTheme.colorScheme.outlineVariant,
                    gap = HEADER_RING_GAP,
                    width = HEADER_RING_WIDTH,
                    readWidth = HEADER_RING_READ_WIDTH,
                )
                // Ořez před klikáním, jinak by vlnka přetekla přes tvar avataru do čtverce.
                .clip(avatarShape)
                .clickable(
                    enabled = hasPhoto || ring != null,
                    onClickLabel = stringResource(if (ring != null) Res.string.profile_stories_open else Res.string.profile_photos_open),
                    onClick = if (ring != null) onOpenStories else onOpenPhotos,
                ),
        )
        // Řádek se jménem a statusem; kde končí, hlásí řádek, ne text — text v něm má pozici
        // vůči řádku, ne vůči hlavičce.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            modifier = Modifier
                .padding(top = 8.dp)
                .onPlaced { onTitlePlaced((it.positionInParent().y + it.size.height).roundToInt()) },
        ) {
            Text(
                text = profile.title,
                style = MaterialTheme.typography.headlineMediumEmphasized,
                textAlign = TextAlign.Center,
                // Váha bez vyplnění: dlouhé jméno se zalomí, status za ním zůstane vidět.
                modifier = Modifier.weight(1f, fill = false).sharedNavText(chatTitleKey(profile.chatId)),
            )
            profile.emojiStatus?.let { EmojiStatusBadge(it, size = PROFILE_EMOJI_STATUS_SIZE) }
        }
        val subtitle = when (profile.kind) {
            ProfileKind.User -> state.presence?.describe()
            ProfileKind.Bot -> stringResource(Res.string.profile_bot)
            ProfileKind.Group -> profile.memberCount?.let { pluralStringResource(Res.plurals.invite_members, it, it.grouped()) }
            ProfileKind.Channel -> profile.memberCount?.let { pluralStringResource(Res.plurals.invite_subscribers, it, it.grouped()) }
            ProfileKind.SavedMessages -> null
        }
        subtitle?.let {
            Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        profile.verification?.let { ProfileVerification(it, profile.botVerification) }
    }
}

/**
 * Ověření v profilu: štítek a u podvodu a falešného účtu i věta, CO to znamená. V seznamu
 * a v hlavičce na vysvětlení není místo; tady ano, a kdo účet zkoumá, je právě tady.
 */
/** Status za velkým jménem profilu — velký jako jeho písmo (`headlineMedium`). */
private val PROFILE_EMOJI_STATUS_SIZE = 28.dp

@Composable
private fun VerifiedLine(badge: Verification, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        VerificationBadge(badge)
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ProfileVerification(verification: Verification, botVerification: BotVerificationNote?) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(top = 8.dp, start = 24.dp, end = 24.dp),
    ) {
        if (verification is Verification.Verified) {
            /*
             * Dva řádky, každý se svou značkou: fajfka Telegramu a značka ověřovacího bota
             * s tím, kdo a proč ověřil. Na jednom řádku by značka od bota stála vedle věty
             * „Ověřeno Telegramem", jako by ji udělil Telegram.
             */
            if (verification.official) {
                VerifiedLine(Verification.Verified(), stringResource(Res.string.verification_verified))
            }
            val bot = verification.botIconEmojiId
            if (bot != null) {
                VerifiedLine(
                    Verification.Verified(official = false, botIconEmojiId = bot),
                    botVerification?.let { it.description ?: stringResource(Res.string.verification_by_bot_named, it.botName) }
                        ?: stringResource(Res.string.verification_by_bot),
                )
            }
        } else {
            VerificationBadge(verification)
            Text(
                stringResource(
                    if (verification == Verification.Scam) Res.string.verification_scam_warning
                    else Res.string.verification_fake_warning,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * „Přidat do kontaktů" jako HLAVNÍ akce profilu otevřeného z kontaktního odkazu nebo QR kódu
 * (`ChatProfileState.offerContact`). Kvůli tomu si lidé kód ukazují; v ⋮ by ho nikdo nehledal.
 * Plné tlačítko přes celou šířku, ne další dlaždice: dlaždice jsou pro to, co se v profilu dělá
 * pořád, a do třetiny šířky by se „Přidat do kontaktů" nevešlo. Po přidání zmizí (snackbar ho
 * potvrdí); odebrat jde dál v ⋮.
 */
@Composable
internal fun AddContactButton(onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    MediumButton(
        onClick = {
            haptics.confirm()
            onClick()
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        MediumButtonIcon(Res.drawable.person_add_24dp)
        Text(stringResource(Res.string.contact_add))
    }
}

@Composable
internal fun ProfileActions(
    muted: Boolean?,
    onToggleMute: () -> Unit,
    onSearch: () -> Unit,
    /**
     * Hlavní mini aplikace bota. Je PRVNÍ: u bota s aplikací je to to, kvůli čemu do profilu
     * přišel — oficiální klienti ji mají jako velké tlačítko „Open App".
     */
    onOpenApp: (() -> Unit)?,
    /**
     * Kanál má přímé zprávy: `false` = odběratel („Napsat"), `true` = správce („Přímé zprávy",
     * vlákna po odběratelích); `null` = kanál je nemá. Je první jako aplikace bota — u kanálu
     * je to jediná akce, která vede někam dál.
     */
    directMessages: Boolean? = null,
    onOpenDirectMessages: () -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        if (onOpenApp != null) {
            ProfileAction(
                icon = Res.drawable.apps_24dp,
                label = stringResource(Res.string.profile_open_app),
                onClick = onOpenApp,
                modifier = Modifier.weight(1f),
            )
        }
        if (directMessages != null) {
            ProfileAction(
                icon = Res.drawable.mail_24dp,
                label = stringResource(if (directMessages) Res.string.direct_topics_subtitle else Res.string.channel_direct_message),
                onClick = onOpenDirectMessages,
                modifier = Modifier.weight(1f),
            )
        }
        if (muted != null) {
            ProfileAction(
                icon = if (muted) Res.drawable.notifications_24dp else Res.drawable.notifications_off_24dp,
                label = stringResource(if (muted) Res.string.profile_unmute else Res.string.profile_mute),
                // Ztlumení je přepínač, i když vypadá jako dlaždice — Hledat vedle něj stav
                // nemá a haptiku proto nedostane.
                onClick = {
                    haptics.toggle(on = !muted)
                    onToggleMute()
                },
                checked = muted,
                modifier = Modifier.weight(1f),
            )
        }
        ProfileAction(
            icon = Res.drawable.search_24dp,
            label = stringResource(Res.string.profile_search),
            onClick = onSearch,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Akce jako tónovaná dlaždice: ikona nad popiskem.
 *
 * - **Stisk dlaždici zhranatí** ([ACTION_PRESSED_CORNER]), jako u tlačítek M3 Expressive —
 *   zpětná vazba tvarem, ne jen vlnkou.
 * - **Přepínač (ztlumení) nese stav tvarem a barvou** ([checked]): zapnutý je celý zakulacený
 *   a v `tertiaryContainer`, stejně jako vybraná záložka pod ním je celá kulatá. Dřív se stav
 *   poznal jen z popisku, který navíc říká opak („Zapnout zvuk" = teď je ztlumeno).
 *   Hledat stav nemá, a proto ho tvarem nenese — tvar jen tam, kde se mění stav.
 * - **Ikona a popisek se vymění přechodem**, ne skokem: změna přijde až s potvrzením serveru,
 *   o chvilku po ťuknutí, a skoková výměna se dala přehlédnout.
 */
@Composable
private fun ProfileAction(
    icon: DrawableResource,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    checked: Boolean? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = when {
            pressed -> ACTION_PRESSED_CORNER
            checked == true -> ACTION_CHECKED_CORNER
            else -> ACTION_CORNER
        },
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "profile-action-corner",
    )
    val container by animateColorAsState(
        if (checked == true) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "profile-action-container",
    )
    val content by animateColorAsState(
        if (checked == true) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "profile-action-content",
    )
    Surface(
        onClick = onClick,
        // Pružina přestřelí; záporné zaoblení `RoundedCornerShape` odmítne.
        shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        color = container,
        contentColor = content,
        interactionSource = interactionSource,
        modifier = modifier,
    ) {
        val enterFade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        val enterScale = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
        val exitFade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
        AnimatedContent(
            targetState = icon to label,
            transitionSpec = {
                (fadeIn(enterFade) + scaleIn(enterScale, initialScale = 0.6f)).togetherWith(fadeOut(exitFade))
            },
            contentAlignment = Alignment.Center,
            label = "profile-action-content",
        ) { (shownIcon, shownLabel) ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            ) {
                Icon(painterResource(shownIcon), contentDescription = null)
                Text(shownLabel, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private val ACTION_CORNER = 20.dp
private val ACTION_PRESSED_CORNER = 12.dp

/** Víc než polovina výšky dlaždice; `RoundedCornerShape` zaoblení na polovinu stáhne sám. */
private val ACTION_CHECKED_CORNER = 48.dp

private val HEADER_AVATAR_SIZE = 112.dp

/**
 * Úprava jako tlačítko v liště profilu, ne položka v ⋮: je to hlavní akce profilu a lišta vedle
 * konverzace jinak nesla jen ⋮ a vypadala prázdná. Úprava chatu (název, popis, práva —
 * `editRights`), u kontaktu bez ní úprava kontaktu (jméno, poznámka, vlastní fotka). Kdo nemůže
 * ani jedno, tlačítko nemá.
 */
@Composable
internal fun ProfileEditButton(profile: ChatProfile, onEdit: () -> Unit, onEditContact: () -> Unit) {
    val (label, onClick) = when {
        profile.editRights.any || profile.editsBot -> Res.string.profile_edit to onEdit
        profile.kind == ProfileKind.User && profile.userId != null && profile.contact != null -> Res.string.contact_edit to onEditContact
        else -> return
    }
    val text = stringResource(label)
    WithTooltip(label = text, position = TooltipAnchorPosition.Below) {
        IconButton(onClick = onClick, shapes = IconButtonDefaults.shapes()) {
            Icon(painterResource(Res.drawable.edit_24dp), contentDescription = text)
        }
    }
}

/**
 * ⋮ profilu, který stojí sám (telefon, profil člena bez konverzace s ním): akce nad chatem
 * ([ChatActions]) — odkaz, kontakt, hovor, tajný chat, blokování.
 *
 * Nahoře v liště, ne jako další dlaždice: dlaždice (Ztlumit, Hledat) jsou to, kvůli čemu se do
 * profilu chodí; tohle se dělá jednou za čas. Vedle konverzace s týmž chatem je tytéž akce
 * nabízí její ⋮ a profil ho nemá (`besideOwnConversation`).
 *
 * Statistika a místa v chatu ([history]) mají skupinu hned za běžnými akcemi: nejsou to akce
 * nad chatem, ale pohledy na jeho historii — v ⋮ konverzace stojí vedle kalendáře zpráv.
 */
@Composable
internal fun ProfileMenuButton(groups: ChatActionGroups, history: ProfileHistoryActions) {
    if (groups.isEmpty) return
    val views = listOf(
        MenuAction(stringResource(Res.string.chat_insights_title), Res.drawable.bar_chart_24dp, onClick = history.onOpenInsights),
        MenuAction(stringResource(Res.string.chat_places_title), Res.drawable.location_on_24dp, onClick = history.onOpenPlaces),
    )
    OverflowMenuButton(
        groups = listOf(groups.main, views) + groups.secondary + listOf(groups.block),
    )
}

/** Pohledy na historii chatu z ⋮ profilu (`ChatInsightsRoute`, `ChatPlacesRoute`), otevírá je shell. */
data class ProfileHistoryActions(val onOpenInsights: () -> Unit = {}, val onOpenPlaces: () -> Unit = {})

/** Lem příběhů kolem velkého avataru v hlavičce — o něco výraznější než v seznamu. */
private val HEADER_RING_GAP = 4.dp
private val HEADER_RING_WIDTH = 3.dp
private val HEADER_RING_READ_WIDTH = 2.dp
