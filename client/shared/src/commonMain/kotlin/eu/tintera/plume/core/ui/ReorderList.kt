package eu.tintera.plume.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.reorder_done
import org.jetbrains.compose.resources.stringResource

/**
 * Řádky [ReorderRow] pro `LazyColumn` v režimu uspořádání — připnuté chaty, připnutá témata
 * skupiny a Uložených zpráv, hudba v profilu, alba a příběhy v albu. Každý z pěti seznamů je dřív
 * skládal sám, i s posunem pro čtečku ([onMove] s položkou nad nebo pod) a tvarem bloku.
 *
 * S [animate] se položky při přeskládání animují (`animateItem`), kromě tažené: ta jede pod
 * prstem a animace umístění by se s tahem prala. V sheetu s krátkým seznamem se neanimuje.
 */
fun <T : Any> LazyListScope.reorderItems(
    items: List<T>,
    key: (T) -> Any,
    dragState: DragReorderState,
    onMove: (moved: T, target: T) -> Unit,
    title: @Composable (T) -> String,
    animate: Boolean = true,
    leading: @Composable (T) -> Unit,
) {
    itemsIndexed(items, key = { _, item -> key(item) }) { index, item ->
        val itemKey = key(item)
        val placement = if (animate && dragState.draggedKey != itemKey) Modifier.animateItem() else Modifier
        ReorderRow(
            key = itemKey,
            title = title(item),
            shape = groupItemShape(index, items.size),
            dragState = dragState,
            onMoveUp = items.getOrNull(index - 1)?.let { above -> { onMove(item, above) } },
            onMoveDown = items.getOrNull(index + 1)?.let { below -> { onMove(item, below) } },
            modifier = placement.draggedItem(dragState, itemKey),
        ) {
            leading(item)
        }
    }
}

/** Věta nad seznamem v režimu uspořádání („Pořadí změníš tažením…"). */
@Composable
fun ReorderHint(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
    )
}

/**
 * Uspořádání připnutých přímo v seznamu (chaty, témata): zpět režim zruší bez uložení
 * ([onCancel]), teprve další zpět odejde. Táhnout jde jen položky [movableIds]; `null` = režim
 * neběží. Pořadí drží ViewModel, [onMove] dostane klíče položek.
 */
@Composable
fun rememberPinnedReorderDrag(
    listState: LazyListState,
    movableIds: List<Any>?,
    onMove: (from: Any, to: Any) -> Unit,
    onCancel: () -> Unit,
): DragReorderState {
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = movableIds != null,
        onBackCompleted = onCancel,
    )
    return rememberDragReorderState(
        listState = listState,
        canMove = { key -> movableIds.orEmpty().contains(key) },
        onMove = onMove,
    )
}

/**
 * Místní pořadí k přeskládání v sheetu (hudba v profilu, alba, příběhy v albu). Drží se tady
 * a ven jde až „Hotovo" — tah po tahu by každé přetažení byl dotaz na server a nedokončené
 * přeskládání by nechalo pořadí napůl.
 */
@Stable
class LocalReorder<T : Any> internal constructor(
    val order: SnapshotStateList<T>,
    val listState: LazyListState,
    internal val key: (T) -> Any,
) {
    internal lateinit var dragState: DragReorderState

    /** Stav tahu pro [reorderItems]. */
    val drag: DragReorderState get() = dragState

    /** Přesune [moved] na místo [target] (posun pro čtečku i tah). */
    fun move(moved: T, target: T) = moveByKey(key(moved), key(target))

    internal fun moveByKey(from: Any, to: Any) {
        val fromIndex = order.indexOfFirst { key(it) == from }
        val toIndex = order.indexOfFirst { key(it) == to }
        if (fromIndex < 0 || toIndex < 0) return
        order.add(toIndex, order.removeAt(fromIndex))
    }
}

/** [LocalReorder] nad [items]; nový seznam (jiný počet, načtený obsah) pořadí založí znovu. */
@Composable
fun <T : Any> rememberLocalReorder(items: List<T>, key: (T) -> Any): LocalReorder<T> {
    val listState = rememberLazyListState()
    val reorder = remember(items) { LocalReorder(items.toMutableStateList(), listState, key) }
    reorder.dragState = rememberDragReorderState(listState = listState, canMove = { true }, onMove = reorder::moveByKey)
    return reorder
}

/**
 * Hlavička přeskládání v sheetu: [title] a „Hotovo" ([onDone], bez něj se nenabízí — třeba
 * u prázdného alba). [navigation] je šipka zpět, když sheet vede z jiného panelu.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ReorderSheetHeader(
    title: String,
    onDone: (() -> Unit)?,
    modifier: Modifier = Modifier,
    navigation: (@Composable () -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().padding(start = if (navigation != null) 8.dp else 24.dp, end = 12.dp),
    ) {
        navigation?.invoke()
        SheetTitle(title, maxLines = 1, modifier = Modifier.weight(1f))
        onDone?.let { done ->
            TextButton(onClick = done, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.reorder_done)) }
        }
    }
}

/**
 * Seznam k přeskládání v sheetu nad [reorder] (hudba v profilu, alba, příběhy v albu): řádky
 * s úchytem ([reorderItems] bez animace — seznam je krátký), nejvýš [ReorderSheetMaxHeight].
 */
@Composable
fun <T : Any> ReorderSheetList(
    reorder: LocalReorder<T>,
    title: @Composable (T) -> String,
    leading: @Composable (T) -> Unit,
) {
    LazyColumn(
        state = reorder.listState,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(GROUP_ITEM_SPACING),
        modifier = Modifier.fillMaxWidth().heightIn(max = ReorderSheetMaxHeight),
    ) {
        reorderItems(
            items = reorder.order,
            key = reorder.key,
            dragState = reorder.drag,
            onMove = reorder::move,
            title = title,
            animate = false,
            leading = leading,
        )
    }
}

/** Strop výšky seznamu k přeskládání v sheetu; delší se roluje a „Hotovo" zůstane nahoře vidět. */
val ReorderSheetMaxHeight = 480.dp
