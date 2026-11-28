package eu.tintera.plume.ui.components

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.circle
import androidx.graphics.shapes.rectangle
import eu.tintera.plume.core.telegram.ChatKind
import kotlin.math.cos
import kotlin.math.sin

/**
 * Tvar avataru podle druhu chatu: člověk kruh, skupina čtyřlaločná „sušenka", kanál zaoblený
 * čtverec. Druh se tak pozná dřív, než se dočte název — stejně jako v Google Messages. Platí na
 * telefonu, televizi, hodinkách, v dlaždici i ve widgetu.
 *
 * **Statický tvar nese DRUH, morf nese STAV** (`ShapeMorphs` ve `shared`). Avatary se proto
 * nehýbou a nesahají po tvarech, které už něco znamenají (šesti- a dvanáctistranná sušenka,
 * SoftBurst). Tvar musí být stejný všude, kam avatar letí sdíleným prvkem (seznam → hlavička
 * konverzace → profil); jinak by uprostřed letu přeskočil.
 *
 * Tvar je jedna instance na druh (ne `remember` v kompozici), takže jde volat i mimo ni.
 */
fun ChatKind.avatarShape(): Shape = when (this) {
    ChatKind.Private -> CircleShape
    ChatKind.Group -> GroupShape
    ChatKind.Channel -> ChannelShape
}

/** Obrys avataru jako polygon — pro kreslení do bitmapy (dlaždice hodinek, widget na ploše). */
fun ChatKind.avatarPolygon(): RoundedPolygon = when (this) {
    ChatKind.Private -> AvatarPolygons.circle
    ChatKind.Group -> AvatarPolygons.cookie4
    ChatKind.Channel -> AvatarPolygons.square
}

// Líně: cesta Compose potřebuje grafickou implementaci platformy, a ta v testu nad polygony
// (AvatarMaskVectorsTest na JVM) není.
private val GroupShape: Shape by lazy { PolygonShape(AvatarPolygons.cookie4) }
private val ChannelShape: Shape by lazy { PolygonShape(AvatarPolygons.square) }

/**
 * Polygony tvarů avataru — **kopie definic z `MaterialShapes`** (material3 1.5 / CMP 1.13:
 * `Cookie4Sided`, `Square`, `Circle`), normalizované do jednotkového čtverce jako originál.
 *
 * Kopie proto, že `MaterialShapes` je v material3 a tuhle knihovnu berou i hodinky, které
 * material3 nemají (a kvůli dvěma tvarům ji tahat nemají). Že kopie sedí na originál (stejné
 * kubiky), hlídá `AvatarShapesTest` ve `shared`, kde material3 je — po bumpu material3 se
 * tedy rozjetí ozve testem, ne až pohledem na avatar.
 */
object AvatarPolygons {
    val circle: RoundedPolygon by lazy { RoundedPolygon.circle(numVertices = 10).normalized() }

    val square: RoundedPolygon by lazy {
        RoundedPolygon.rectangle(width = 1f, height = 1f, rounding = CornerRounding(radius = 0.3f)).normalized()
    }

    val cookie4: RoundedPolygon by lazy {
        repeatedPolygon(
            points = listOf(
                Offset(1.237f, 1.236f) to CornerRounding(0.258f),
                Offset(0.500f, 0.918f) to CornerRounding(0.233f),
            ),
            reps = 4,
        ).normalized()
    }

    /** `customPolygon` z `MaterialShapes` bez zrcadlení: body se opakují po [reps] dílech kruhu. */
    private fun repeatedPolygon(points: List<Pair<Offset, CornerRounding>>, reps: Int): RoundedPolygon {
        val center = Offset(0.5f, 0.5f)
        val all = (0 until points.size * reps).map { index ->
            val (point, rounding) = points[index % points.size]
            point.rotateDegrees((index / points.size) * 360f / reps, center) to rounding
        }
        return RoundedPolygon(
            vertices = FloatArray(all.size * 2) { ix -> all[ix / 2].first.let { if (ix % 2 == 0) it.x else it.y } },
            perVertexRounding = all.map { it.second },
            centerX = center.x,
            centerY = center.y,
        )
    }

    private fun Offset.rotateDegrees(angle: Float, center: Offset): Offset {
        val radians = angle / 360f * 2 * kotlin.math.PI.toFloat()
        val offset = this - center
        return Offset(offset.x * cos(radians) - offset.y * sin(radians), offset.x * sin(radians) + offset.y * cos(radians)) + center
    }
}

/** Obrys polygonu jako cesta v jednotkovém čtverci (kubiky za sebou, uzavřená). */
fun RoundedPolygon.toUnitPath(path: Path = Path()): Path {
    path.rewind()
    cubics.forEachIndexed { index, cubic ->
        if (index == 0) path.moveTo(cubic.anchor0X, cubic.anchor0Y)
        path.cubicTo(cubic.control0X, cubic.control0Y, cubic.control1X, cubic.control1Y, cubic.anchor1X, cubic.anchor1Y)
    }
    path.close()
    return path
}

/**
 * Polygon jako [Shape]: roztáhne se na plochu a vystředí podle svého obrysu — totéž, co dělá
 * `RoundedPolygon.toShape()` v material3, jen bez `remember` (instance je jedna na tvar).
 */
private class PolygonShape(polygon: RoundedPolygon) : Shape {
    private val unitPath = polygon.toUnitPath()

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        // Nová cesta pro každý obrys: instance je sdílená všemi avatary téhož druhu a Compose
        // si obrys drží, takže přepisovat jednu cestu by měnilo obrysy už nakreslených avatarů.
        val path = Path().apply {
            addPath(unitPath)
            transform(Matrix().apply { scale(x = size.width, y = size.height) })
        }
        path.translate(size.center - path.getBounds().center)
        return Outline.Generic(path)
    }
}

/**
 * Obrys avataru jako `pathData` vektorového drawable Androidu ve čtverci [viewport] — z téhož
 * polygonu jako [avatarShape]. Drawable `avatar_mask_<druh>` v `androidMain/res` jsou z něj
 * vygenerované a `AvatarMaskVectorsTest` hlídá, že se od tvaru neodchýlí: podklad pod iniciály
 * na dlaždici hodinek a ve widgetu musí být prostředek Androidu, jinak ho plocha neobarví
 * (ProtoLayout vložené obrázky netónuje).
 */
fun ChatKind.avatarMaskPathData(viewport: Float = AVATAR_MASK_VIEWPORT): String = buildString {
    fun coordinate(value: Float) = (kotlin.math.round(value * viewport * 1000.0) / 1000.0).toString()
    avatarPolygon().cubics.forEachIndexed { index, cubic ->
        if (index == 0) append("M").append(coordinate(cubic.anchor0X)).append(',').append(coordinate(cubic.anchor0Y))
        append(" C").append(coordinate(cubic.control0X)).append(',').append(coordinate(cubic.control0Y))
        append(' ').append(coordinate(cubic.control1X)).append(',').append(coordinate(cubic.control1Y))
        append(' ').append(coordinate(cubic.anchor1X)).append(',').append(coordinate(cubic.anchor1Y))
    }
    append(" Z")
}

/** Velikost plochy vektorových podkladů `avatar_mask_<druh>`. */
const val AVATAR_MASK_VIEWPORT = 24f

/** Jméno vektorového podkladu pod iniciály pro druh chatu (`androidMain/res/drawable`). */
fun avatarMaskName(kind: ChatKind): String = "avatar_mask_${kind.name.lowercase()}"
