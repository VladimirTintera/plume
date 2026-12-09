package eu.tintera.plume.tv

import eu.tintera.plume.ui.components.storyRingStateIn
import eu.tintera.plume.core.telegram.ChatFolder
import eu.tintera.plume.ui.components.StoryRingState
import eu.tintera.plume.ui.components.storyRingState
import eu.tintera.plume.ui.components.storyRing
import eu.tintera.plume.ui.components.ChatAvatar
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import eu.tintera.plume.core.telegram.ActiveStories
import eu.tintera.plume.core.telegram.StoryRepository
import org.koin.compose.koinInject

/** Avatar s lemem: dílek na příběh, od horního středu po směru hodinových ručiček, nejstarší první. */
@Composable
internal fun StoryAvatar(poster: ActiveStories, title: String, shape: Shape) {
    val ring = poster.storyRingState()
    Box(
        Modifier
            .padding(4.dp)
            .size(STORY_AVATAR + 12.dp)
            // Lem na kraji zaostřitelné plochy (záporná mezera = dovnitř), sdílený s telefonem.
            .storyRing(
                ring = ring,
                shape = shape,
                unreadColor = ringUnreadColor(ring, onInverse = false),
                readColor = ringReadColor(onInverse = false),
                gap = -STORY_ROW_RING,
                width = STORY_ROW_RING,
                readWidth = STORY_ROW_RING * READ_SHARE,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Vlastní příběh má fotku účtu (u Uložených zpráv by ChatAvatar dal záložku).
        ChatAvatar(chatId = poster.chatId, title = title, photoFileId = poster.avatarFileId, size = STORY_AVATAR, savedMessages = false, shape = shape)
    }
}

/**
 * Lem příběhů KOLEM avataru chatu [chatId] (v řádku seznamu, v hlavičce konverzace), když má
 * autor aktivní příběh; jinak nic. Kreslí se mimo plochu avataru — velikost řádku se nezmění,
 * ať má lem, nebo ne. Jde po tvaru avataru ([shape]). Vlastní příběhy (Uložené zprávy) lem
 * nemají: řádek nese záložku, ne fotku účtu, a „Moje příběhy" jsou v řadě nad seznamem.
 *
 * Jen ukazatel: OK na řádku otevře chat jako dřív, příběhy se otevírají z řady nad seznamem
 * (avatar v řádku nejde ovladačem zaostřit zvlášť).
 */
@Composable
fun Modifier.storyRing(
    chatId: Long,
    shape: Shape,
    savedMessages: Boolean = false,
    /**
     * Avatar leží na inverzní ploše — zaostřený řádek seznamu (`inverseSurface`, v tmavém motivu
     * světlá). `primary` na ní skoro nebylo vidět (ověřeno na emulátoru), patří tam
     * `inversePrimary`. Řádek to musí říct sám: odvodit to z `LocalContentColor` uvnitř avataru
     * na emulátoru nefungovalo (barva se nepřepnula), proč, zjištěné není.
     */
    onInverse: Boolean = false,
    /** Řádek v seznamu této složky: skrytý autor se mimo archiv nehlásí (`storyRingStateIn`). */
    folder: ChatFolder? = null,
): Modifier {
    if (savedMessages) return this
    val active by koinInject<StoryRepository>().active.collectAsState()
    val poster = active[chatId]?.takeIf { it.stories.isNotEmpty() } ?: return this
    val ring = folder?.let(poster::storyRingStateIn) ?: poster.storyRingState()
    // Kreslení a dílky jsou sdílené s telefonem (`storyRing` z :client:ui-components).
    return storyRing(
        ring = ring,
        shape = shape,
        unreadColor = ringUnreadColor(ring, onInverse),
        readColor = ringReadColor(onInverse),
        gap = RING_GAP,
        width = RING_STROKE,
        readWidth = RING_STROKE * READ_SHARE,
    )
}

/**
 * Barva nezhlédnutých dílků: `primary`, u příběhu jen pro blízké přátele `tertiary` (jako
 * telefon a zelený kroužek oficiální aplikace); na inverzní ploše jejich inverzní protějšek.
 */
@Composable
private fun ringUnreadColor(ring: StoryRingState, onInverse: Boolean): Color {
    val colors = MaterialTheme.colorScheme
    return when {
        onInverse -> colors.inversePrimary
        ring.closeFriends -> colors.tertiary
        else -> colors.primary
    }
}

/** Zhlédnuté dílky: tlumené popředí plochy (tv-material nemá `outlineVariant` jako telefon). */
@Composable
private fun ringReadColor(onInverse: Boolean): Color {
    val colors = MaterialTheme.colorScheme
    return (if (onInverse) colors.inverseOnSurface else colors.onSurfaceVariant).copy(alpha = 0.45f)
}

private val RING_STROKE = 2.5.dp
private val RING_GAP = 3.dp

/** Lem v řadě příběhů nad seznamem: silnější, leží na kraji zaostřitelné plochy. */
private val STORY_ROW_RING = 3.dp

/** Zhlédnutý dílek je tenčí. */
private const val READ_SHARE = 0.6f
