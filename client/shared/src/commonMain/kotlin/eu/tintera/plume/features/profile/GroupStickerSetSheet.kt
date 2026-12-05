package eu.tintera.plume.features.profile

import androidx.compose.material3.Icon
import org.jetbrains.compose.resources.painterResource
import eu.tintera.plume.resources.block_24dp
import eu.tintera.plume.core.ui.ChoiceListItem
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.StickerSetSummary
import eu.tintera.plume.features.conversation.StickerPreview
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.edit_chat_sticker_set
import eu.tintera.plume.resources.edit_chat_sticker_set_empty
import eu.tintera.plume.resources.edit_chat_sticker_set_explanation
import eu.tintera.plume.resources.edit_chat_sticker_set_none
import eu.tintera.plume.resources.stickers_count
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Výběr sady samolepek skupiny: „Žádná sada" a nainstalované sady uživatele. Tvarem jako výběr
 * diskusní skupiny ([DiscussionSheet]) — kolečko u vybrané volby, řádek nese klikání celý.
 *
 * **Bez potvrzení.** Na rozdíl od diskuse nic nezveřejní: sada je jen nabídka ve výběru samolepek
 * členů a jde vrátit stejnou cestou.
 *
 * Nabízí se jen sady, které má uživatel přidané — jako u oficiálních klientů. Cizí sadu si
 * napřed přidá (z detailu sady nebo hledání) a pak ji tu vybere.
 */
@Composable
internal fun GroupStickerSetSheet(
    current: StickerSetSummary?,
    candidates: List<StickerSetSummary>?,
    onSelect: (StickerSetSummary?) -> Unit,
    onDismiss: () -> Unit,
) {
    ChoiceSheet(
        title = stringResource(Res.string.edit_chat_sticker_set),
        explanation = stringResource(Res.string.edit_chat_sticker_set_explanation),
        loading = candidates == null,
        onDismiss = onDismiss,
    ) {
        // Současná sada mezi nainstalovanými být nemusí (nastavil ji jiný správce) — ukázat ji jde vždycky.
        val sets = (listOfNotNull(current) + candidates.orEmpty()).distinctBy { it.id }
        StickerSetChoice(
            selected = current == null,
            set = null,
            index = 0,
            count = sets.size + 1,
            onClick = { if (current != null) onSelect(null) },
        )
        sets.forEachIndexed { index, set ->
            StickerSetChoice(
                selected = set.id == current?.id,
                set = set,
                index = index + 1,
                count = sets.size + 1,
                onClick = { if (set.id != current?.id) onSelect(set) },
            )
        }
        if (candidates.isNullOrEmpty()) ChoiceSheetNote(stringResource(Res.string.edit_chat_sticker_set_empty))
    }
}

@Composable
private fun StickerSetChoice(selected: Boolean, set: StickerSetSummary?, index: Int, count: Int, onClick: () -> Unit) {
    ChoiceListItem(
        label = set?.title ?: stringResource(Res.string.edit_chat_sticker_set_none),
        selected = selected,
        index = index,
        count = count,
        onClick = onClick,
        supporting = set?.takeIf { it.size > 0 }?.let { pluralStringResource(Res.plurals.stickers_count, it.size, it.size) },
        // Obálka vlevo jako fotka v řádku; nehraje — v seznamu sad by se hýbalo všechno naráz
        // (jako záložky výběru). „Žádná sada" má na jejím místě znak, ať názvy lícují.
        leading = {
            Box(Modifier.size(COVER_SIZE), contentAlignment = Alignment.Center) {
                val cover = set?.cover
                if (cover != null) {
                    StickerPreview(cover, playing = false, modifier = Modifier.size(COVER_SIZE))
                } else {
                    Icon(painterResource(Res.drawable.block_24dp), contentDescription = null)
                }
            }
        },
    )
}

private val COVER_SIZE = 40.dp
