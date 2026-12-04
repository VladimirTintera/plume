package eu.tintera.plume.core.ui

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.material3.ShapeDefaults
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * Řádek nabídky v bottom sheetu — akce nad chatem v seznamu i nad členem skupiny.
 *
 * Sdílený kus, ne kopie v každé nabídce: dvě samostatné verze by se rozešly hned při prvním
 * ladění odsazení a nabídky by se pak lišily podle toho, odkud se otevřely.
 */
@Composable
fun SheetActionRow(
    /** `null` = varianta položky nad ní; místo ikony zůstane odsazení, aby popisky lícovaly. */
    icon: DrawableResource?,
    label: String,
    shape: CornerBasedShape,
    onClick: () -> Unit,
    color: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    /**
     * Bez ikony nechat místo, aby popisek lícoval s položkami nad ním (varianty položky). Seznam,
     * ve kterém ikonu nemá žádná položka, místo držet nemá — text by byl odsazený bez důvodu.
     */
    reserveIconSpace: Boolean = true,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = color,
        contentColor = contentColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (icon != null) {
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
            } else if (reserveIconSpace) {
                Spacer(Modifier.size(20.dp))
            }
            Text(text = label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            trailing?.invoke()
        }
    }
}

/**
 * Tvar položky v nabídce: velké zaoblení nahoře u první a dole u poslední, malé mezi nimi —
 * tentýž jazyk jako skupiny v seznamu chatů a bloky v profilu.
 */
fun sheetActionShape(index: Int, count: Int) = RoundedCornerShape(
    topStart = if (index == 0) SHEET_GROUP_CORNER else SHEET_INNER_CORNER,
    topEnd = if (index == 0) SHEET_GROUP_CORNER else SHEET_INNER_CORNER,
    bottomStart = if (index == count - 1) SHEET_GROUP_CORNER else SHEET_INNER_CORNER,
    bottomEnd = if (index == count - 1) SHEET_GROUP_CORNER else SHEET_INNER_CORNER,
)

private val SHEET_GROUP_CORNER = GROUP_CORNER
private val SHEET_INNER_CORNER = INNER_CORNER

/**
 * Řádek sheetu, který na místě rozbalí své varianty ([content]): doby ztlumení, časy odložení,
 * seznam složek. Varianty patří k položce nad nimi, proto ne další sheet — nabídka pod prstem
 * zůstane stejná. Šipka vpravo se při rozbalení otočí ([ExpandArrow]); rozbalení přežije otočení
 * displeje. Varianty kreslí volající, obvykle [SheetActionRow] bez ikony na ploše
 * `surfaceContainer` (o stupeň níž).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpandableSheetAction(
    icon: DrawableResource,
    label: String,
    shape: CornerBasedShape = ShapeDefaults.ExtraSmall,
    content: @Composable () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    SheetActionRow(
        icon = icon,
        label = label,
        shape = shape,
        onClick = { expanded = !expanded },
        trailing = { ExpandArrow(expanded, Modifier.size(20.dp)) },
    )
    AnimatedVisibility(
        visible = expanded,
        enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
            fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
        exit = shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()) +
            fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
    ) {
        content()
    }
}
