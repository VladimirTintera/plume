package eu.tintera.plume.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Jak na sebe díly [SectionedCard] dosedají. Výchozí je [LocalCardJoin] — tam se styl mění pro
 * celou aplikaci; parametr `join` je na výjimku na jednom místě.
 */
@Immutable
sealed interface CardJoin {
    /** Jedna karta rozříznutá na díly: díly dosedají bez spáry, zaoblení má jen karta. */
    data object Seamless : CardJoin

    /**
     * Díly jako řádky bloku: mezi nimi spára [gap], na vnitřních hranách malá nároží [innerCorner].
     * Jde jen s tvarem karty z rohů (`RoundedCornerShape` a spol.); s jiným tvarem by nebylo z čeho
     * odvodit tvar dílu a karta zůstane [Seamless].
     */
    data class Seam(val gap: Dp = 2.dp, val innerCorner: Dp = 4.dp) : CardJoin
}

/** Styl spoje dílů pro všechny [SectionedCard] pod sebou (telefon, televize i hodinky). */
val LocalCardJoin = staticCompositionLocalOf<CardJoin> { CardJoin.Seamless }

/** Díly karty; skládá se v bloku [SectionedCard] voláním [section]. */
interface SectionedCardScope {
    /**
     * Díl karty s vlastní plochou [color] (`Color.Unspecified` = plocha karty, `Color.Transparent`
     * žádná — fotka přes celou šířku). Barvu popředí si obsah dává sám: každá platforma má jiný
     * `LocalContentColor` (material3, tv-material, wear) a sdílená komponenta žádný nezná.
     * Díl, který nic nenakreslí (nulová výška), se nepočítá: nemá plochu ani spáru.
     *
     * [anchor] = **díl, který určuje šířku karty** (snímek s hlavičkou a popiskem): změří se
     * první, v přirozené šířce, a ostatní díly dostanou jeho šířku napevno — dlouhý popisek se
     * zalomí do šířky fotky, místo aby se roztáhl vedle ní. Kotva je v kartě nejvýš jedna.
     */
    fun section(color: Color = Color.Unspecified, anchor: Boolean = false, content: @Composable () -> Unit)
}

/**
 * **Karta rozdělená na díly pod sebou** — citace nad odpovědí, zpráva s náhledem odkazu (text,
 * obrázek, popis webu), kanál se shrnutím v přehledu. Telefon, televize i hodinky ji skládají
 * odsud, takže pravidla níž platí všude stejně a styl spoje se mění na jednom místě
 * ([LocalCardJoin]).
 *
 * - **Tvar nese karta, díly uvnitř jsou rovné** — ne zaoblený blok vložený do jiné karty (karta
 *   v kartě, viz „Pás od kraje ke kraji, ne zaoblená plocha uvnitř"
 *   v `docs/poznatky/konverzace-zobrazeni.md`). Ořez i plochy dílů kreslí karta; dřív to dělala
 *   každá z kopií po svém (`drawBehind` s ručním dělením, `Surface` po dílech, `background`
 *   na sloupci).
 * - **Šířka s kotvou = šířka kotvy** (`section(anchor = true)`, snímek): kotva se změří první
 *   a ostatní díly dostanou její šířku napevno, zalomí se do ní.
 * - **Šířka bez kotvy = nejširší díl, díly se roztáhnou na šířku těch nad sebou.** Měří se
 *   postupně shora: každý díl dostane jako minimum šířku nejširšího dílu nad sebou, plocha se
 *   kreslí přes celou šířku karty. Díl nad širším dílem se tedy sám neroztáhne — u dílu s vlastní
 *   plochou to nevadí, u fotky ano (ta má být kotva). Bez intrinsických měr — v dílech bývá
 *   `BoxWithConstraints` (fotka, náhled odkazu), který je neumí, a aplikace by spadla (viz
 *   „Gotchas" v CLAUDE.md). Kde intrinsické míry jdou, srovná všechny díly
 *   `Modifier.width(IntrinsicSize.Max)` na kartě; pevná šířka (`width`, `fillMaxWidth`) jinak.
 * - **[modifier] je vně ořezu** (velikost, okraj, prstenec fokusu na televizi), **[inner] uvnitř**
 *   (klikání: vlnka po ťuknutí nepřeteče přes tvar karty, ani přes spáry).
 * - [backgroundAlpha] ztlumí plochy dílů, ne obsah — bublina poslední zprávy se tak za letu ze
 *   seznamu chatů dobarvuje (náhled v řádku plochu nemá).
 */
@Composable
fun SectionedCard(
    shape: Shape,
    color: Color,
    modifier: Modifier = Modifier,
    join: CardJoin = LocalCardJoin.current,
    inner: Modifier = Modifier,
    backgroundAlpha: (() -> Float)? = null,
    content: SectionedCardScope.() -> Unit,
) {
    val sections = SectionList().apply(content).sections
    val bands = remember { CardBands() }
    // Spára jde jen s tvarem z rohů — jinak není z čeho odvodit tvar dílu.
    val seam = (join as? CardJoin.Seam)?.takeIf { shape is CornerBasedShape }
    val colors = sections.map { if (it.color == Color.Unspecified) color else it.color }
    val anchor = sections.indexOfFirst { it.anchor }
    Layout(
        contents = sections.map { section -> { Box(propagateMinConstraints = true) { section.content() } } },
        modifier = modifier
            .graphicsLayer {
                clip = true
                this.shape = if (seam == null) shape else BandsShape(shape as CornerBasedShape, seam, bands.value)
            }
            .drawBehind {
                val alpha = backgroundAlpha?.invoke() ?: 1f
                bands.value.forEach { band ->
                    val bandColor = colors.getOrNull(band.index) ?: return@forEach
                    if (bandColor.alpha == 0f) return@forEach
                    val bandShape = bandShape(shape, seam, band)
                    val bandSize = Size(size.width, band.height.toFloat())
                    translate(top = band.top.toFloat()) {
                        drawOutline(bandShape.createOutline(bandSize, layoutDirection, this), bandColor, alpha = alpha)
                    }
                }
            }
            .then(inner),
        measurePolicy = remember(seam, anchor) { SectionedCardPolicy(seam, anchor, bands) },
    )
}

/** Díl karty: plocha a obsah. */
@Immutable
private class CardSection(val color: Color, val anchor: Boolean, val content: @Composable () -> Unit)

private class SectionList : SectionedCardScope {
    val sections = mutableListOf<CardSection>()

    override fun section(color: Color, anchor: Boolean, content: @Composable () -> Unit) {
        require(!anchor || sections.none { it.anchor }) { "SectionedCard má nejvýš jednu kotvu." }
        sections += CardSection(color, anchor, content)
    }
}

/** Nakreslený díl: kolikátý v [SectionedCard] (kvůli barvě), kde začíná a jak je vysoký, a jestli je krajní. */
@Immutable
private data class Band(val index: Int, val top: Int, val height: Int, val first: Boolean, val last: Boolean)

/**
 * Rozložení dílů z měření pro kreslení ploch a ořez. Stav, ne pole: ořez se spárou ([BandsShape])
 * se počítá ve vrstvě, která se po změně stavu přepočítá sama.
 */
@Stable
private class CardBands {
    var value by mutableStateOf(emptyList<Band>())
}

/** Tvar dílu: bez spáry obdélník (zaoblení dává ořez karty), se spárou rohy karty jen na krajích. */
private fun bandShape(card: Shape, seam: CardJoin.Seam?, band: Band): Shape {
    if (seam == null || card !is CornerBasedShape) return RectangleShape
    val inner = CornerSize(seam.innerCorner)
    return card.copy(
        topStart = if (band.first) card.topStart else inner,
        topEnd = if (band.first) card.topEnd else inner,
        bottomEnd = if (band.last) card.bottomEnd else inner,
        bottomStart = if (band.last) card.bottomStart else inner,
    )
}

/** Ořez karty se spárou: sjednocení tvarů dílů, spáry mezi nimi zůstanou průhledné. */
@Immutable
private data class BandsShape(val card: CornerBasedShape, val seam: CardJoin.Seam, val bands: List<Band>) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        bands.forEach { band ->
            val outline = bandShape(card, seam, band).createOutline(Size(size.width, band.height.toFloat()), layoutDirection, density)
            path.addPath(Path().apply { addOutline(outline) }, Offset(0f, band.top.toFloat()))
        }
        return Outline.Generic(path)
    }
}

/** Měření karty: s kotvou ([anchor] ≥ 0) její šířka pro všechny, bez ní postupně shora (viz [SectionedCard]). */
private class SectionedCardPolicy(
    private val seam: CardJoin.Seam?,
    private val anchor: Int,
    private val bands: CardBands,
) : MultiContentMeasurePolicy {
    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val gap = seam?.gap?.roundToPx() ?: 0
        val placeables = if (anchor in measurables.indices) {
            measureAroundAnchor(measurables, constraints)
        } else {
            measureTopDown(measurables, constraints)
        }
        val width = placeables.maxOfOrNull { it?.width ?: 0 }?.coerceAtLeast(constraints.minWidth) ?: constraints.minWidth
        val drawn = placeables.withIndex().filter { (it.value?.height ?: 0) > 0 }
        var top = 0
        val laidOut = drawn.mapIndexed { order, (index, placeable) ->
            Band(index, top, placeable!!.height, first = order == 0, last = order == drawn.lastIndex)
                .also { top += it.height + gap }
        }
        val height = (laidOut.lastOrNull()?.let { it.top + it.height } ?: 0).coerceAtLeast(constraints.minHeight)
        if (bands.value != laidOut) bands.value = laidOut
        return layout(width, height) {
            laidOut.forEach { band -> placeables[band.index]!!.placeRelative(0, band.top) }
        }
    }

    /** Každý díl dostane jako minimum šířku nejširšího dílu nad sebou. */
    private fun measureTopDown(measurables: List<List<Measurable>>, constraints: Constraints): List<Placeable?> {
        var width = constraints.minWidth
        return measurables.map { section ->
            section.firstOrNull()?.measure(
                Constraints(
                    minWidth = width.coerceAtMost(constraints.maxWidth),
                    maxWidth = constraints.maxWidth,
                    maxHeight = constraints.maxHeight,
                ),
            )?.also { width = maxOf(width, it.width) }
        }
    }

    /** Kotva v přirozené šířce, ostatní díly přesně v její šířce. */
    private fun measureAroundAnchor(measurables: List<List<Measurable>>, constraints: Constraints): List<Placeable?> {
        // V přirozené šířce, jako dřív `SameWidthStack`: i v kartě s pevnou šířkou dává šířku dílům snímek.
        val anchorPlaceable = measurables[anchor].firstOrNull()?.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val width = anchorPlaceable?.width ?: 0
        val fixed = Constraints(minWidth = width, maxWidth = width, maxHeight = constraints.maxHeight)
        return measurables.mapIndexed { index, section ->
            if (index == anchor) anchorPlaceable else section.firstOrNull()?.measure(fixed)
        }
    }

    // Intrinsické míry pro `Modifier.width(IntrinsicSize.Max)` na kartě: šířka nejširšího dílu,
    // výška součet dílů se spárami. Jen pro díly, které intrinsické míry umí (viz KDoc karty).
    // S kotvou šířka kotvy.
    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<List<IntrinsicMeasurable>>, height: Int): Int =
        if (anchor in measurables.indices) measurables[anchor].maxOfOrNull { it.maxIntrinsicWidth(height) } ?: 0 else measurables.maxOfOrNull { section -> section.maxOfOrNull { it.maxIntrinsicWidth(height) } ?: 0 } ?: 0

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<List<IntrinsicMeasurable>>, height: Int): Int =
        if (anchor in measurables.indices) measurables[anchor].maxOfOrNull { it.minIntrinsicWidth(height) } ?: 0 else measurables.maxOfOrNull { section -> section.maxOfOrNull { it.minIntrinsicWidth(height) } ?: 0 } ?: 0

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int =
        stackedHeight(measurables) { it.maxIntrinsicHeight(width) }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int =
        stackedHeight(measurables) { it.minIntrinsicHeight(width) }

    private fun IntrinsicMeasureScope.stackedHeight(
        measurables: List<List<IntrinsicMeasurable>>,
        height: (IntrinsicMeasurable) -> Int,
    ): Int {
        val heights = measurables.map { section -> section.maxOfOrNull(height) ?: 0 }.filter { it > 0 }
        return heights.sum() + (seam?.gap?.roundToPx() ?: 0) * (heights.size - 1).coerceAtLeast(0)
    }
}
