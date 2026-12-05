package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.ui.rememberExpandedSheetState
import eu.tintera.plume.resources.delete_24dp
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import eu.tintera.plume.resources.reactions_recent_clear
import eu.tintera.plume.resources.reactions_recent_clear_title
import eu.tintera.plume.resources.reactions_recent_clear_text
import eu.tintera.plume.resources.reactions_recent_clear_confirm
import eu.tintera.plume.core.ui.ConfirmDialog
import eu.tintera.plume.core.telegram.customEmojiIdOf
import eu.tintera.plume.core.ui.CustomEmojiIcon
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.tintera.plume.core.ui.strayTapGuard
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.add_reaction_24dp
import eu.tintera.plume.resources.menu_more_reactions
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Pruh rychlých reakcí. */
@Composable
internal fun QuickReactions(
    menu: MessageMenu,
    onPick: (String) -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(QUICK_ROW_HEIGHT / 2),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 3.dp,
        modifier = modifier.height(QUICK_ROW_HEIGHT),
    ) {
        Row(
            // Nabídka se otevírá i omylem (palec chvíli stojí na zprávě) a pruh pak vyskočí pod
            // prstem, který pokračuje ve scrollu — takový dotyk reakci dát nesmí.
            Modifier.strayTapGuard(menu.messageId).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            menu.quickEmoji.forEach { emoji ->
                val chosen = emoji in menu.chosenEmoji

                Surface(
                    onClick = { onPick(emoji) },
                    shape = RoundedCornerShape(50),
                    // Už použitá reakce se zvýrazní, aby bylo poznat, že ťuknutí ji zase sundá.
                    color = if (chosen) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        Color.Transparent
                    },
                    modifier = Modifier.size(QUICK_EMOJI_SIZE),
                ) {
                    ReactionOption(emoji)
                }
            }

            // „+" má smysl jen tehdy, když je za ním něco navíc.
            if (menu.hasMoreEmoji) {
                Surface(
                    onClick = onMore,
                    shape = RoundedCornerShape(50),
                    color = Color.Transparent,
                    modifier = Modifier.size(QUICK_EMOJI_SIZE),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            painterResource(Res.drawable.add_reaction_24dp),
                            contentDescription = stringResource(Res.string.menu_more_reactions),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Plný výběr reakcí: **standardní `ModalBottomSheet`** s mřížkou všech nabídnutých emoji.
 *
 * Dokud byla nabídka `Popup`, musel být výběr vlastní napodobeninou sheetu uvnitř popupu (úchyt,
 * tažení, zavírání). S nabídkou jako vrstvou v okně jde vzít standardní sheet se vším, co umí —
 * animace, tažení, zpět i predictive back. **Vlastní závoj nemá**: ztmavení už dělá nabídka pod
 * ním, a pruh reakcí i zpráva nad sheetem musí zůstat vidět.
 *
 * Bez napůl rozbaleného stavu (`enabledValues`), stejně jako výběr samolepek; mřížka má pevnou
 * výšku, aby se sheet nenatahoval podle počtu emoji. Ve starém sheetu nešlo ťuknout na emoji —
 * podezřelý byl `FlowRow` bez scrollování a napůl rozbalený stav, obojí tady odpadá.
 *
 * **„Vymazat nedávné" je nahoře nad mřížkou** ([onClearRecent], jen když seznam nedávných
 * existuje), jako „Vymazat" v Nedávných samolepkách. Oddíl „Nedávno použité" tu NENÍ: které
 * reakce jsou nedávné, TDLib neřekne (viz `TdlConversationRepository.availableReactions`).
 */
@Composable
internal fun ReactionPickerSheet(
    emoji: List<String>,
    chosen: Set<String>,
    gridHeight: Dp,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    onClearRecent: (() -> Unit)? = null,
) {
    val sheetState = rememberExpandedSheetState()
    var confirmClear by remember { mutableStateOf(false) }
    if (confirmClear && onClearRecent != null) {
        ConfirmDialog(
            title = stringResource(Res.string.reactions_recent_clear_title),
            text = stringResource(Res.string.reactions_recent_clear_text),
            confirmLabel = stringResource(Res.string.reactions_recent_clear_confirm),
            onConfirm = {
                confirmClear = false
                onClearRecent()
            },
            onDismiss = { confirmClear = false },
            icon = Res.drawable.delete_24dp,
            destructive = true,
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        scrimColor = Color.Transparent,
    ) {
        LazyVerticalGrid(
            // Adaptivně, ne pevný počet sloupců: sheet je přes celou šířku okna a to se mezi
            // telefonem a širokým rozvržením liší.
            columns = GridCells.Adaptive(QUICK_EMOJI_SIZE + REACTION_SHEET_PADDING),
            modifier = Modifier.fillMaxWidth().height(gridHeight),
            contentPadding = PaddingValues(REACTION_SHEET_PADDING),
        ) {
            if (onClearRecent != null) {
                item(key = "clear-recent", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.animateItem(), contentAlignment = Alignment.CenterEnd) {
                        TextButton(onClick = { confirmClear = true }, shapes = ButtonDefaults.shapes()) {
                            Text(stringResource(Res.string.reactions_recent_clear))
                        }
                    }
                }
            }
            // Emoji jako klíč: `availableReactions` je vrací bez duplicit.
            items(emoji, key = { it }) { item ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Surface(
                        onClick = { onPick(item) },
                        shape = RoundedCornerShape(50),
                        // Už použitá reakce se zvýrazní, aby bylo poznat, že ťuknutí ji sundá.
                        color = if (item in chosen) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                        modifier = Modifier.size(QUICK_EMOJI_SIZE),
                    ) {
                        ReactionOption(item)
                    }
                }
            }
        }
    }
}

/**
 * Jedna reakce v pruhu rychlých reakcí a ve výběru: obyčejné emoji písmem, vlastní obrázkem
 * uprostřed kolečka.
 */
@Composable
private fun ReactionOption(reaction: String) {
    val customId = customEmojiIdOf(reaction)
    if (customId != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CustomEmojiIcon(customId, size = CUSTOM_REACTION_OPTION_SIZE)
        }
    } else {
        Text(
            text = reaction,
            // Mimo typografickou škálu schválně: u emoji je nosná celá kresba,
            // ne výška písmen, takže ve velikosti role působí menší.
            fontSize = 24.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 7.dp),
        )
    }
}

/** Vlastní emoji v pruhu a výběru reakcí — velké jako glyf 24sp emoji i s jeho okrajem. */
private val CUSTOM_REACTION_OPTION_SIZE = 28.dp
