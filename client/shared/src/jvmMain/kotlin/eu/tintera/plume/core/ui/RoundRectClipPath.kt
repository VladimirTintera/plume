package eu.tintera.plume.core.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.isSimple
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path

/**
 * Cesta, kterou desktop ořezává vrstvu ve tvaru zaobleného obdélníku s RŮZNÝMI rohy
 * (`RoundedCornerShape(topStart = 20.dp, bottomStart = 4.dp…)`), nebo `null` pro stejné rohy,
 * které vrstva ořezává sama jako zaoblený obdélník.
 *
 * Volá ji jen přepsaný `GraphicsLayer.setOutline` z jaru `ui-graphics-desktop`
 * (`plume.compose-clip-desktop`, `build-logic/…/ComposeClip.kt`) místo interního
 * `Outline.Rounded.roundRectPath` — jméno ani podpis se proto nesmějí změnit bez úpravy přepisu.
 *
 * **Proč:** cestu z `Path.addRoundRect` s různými rohy skiko v okně aplikace jako ořez vrstvy
 * nepoužije vůbec, a co se kreslí uvnitř `Modifier.clip`, přeteče přes rohy do obdélníku (vlnka
 * a zvýraznění pod myší u řádků bloků). Stejná cesta poskládaná z oblouků ořezává správně.
 * Viz „Ořez tvarem s různými rohy" v `docs/poznatky/desktop.md`.
 */
fun roundRectClipPath(outline: Outline.Rounded): Path? {
    val roundRect = outline.roundRect
    if (roundRect.isSimple) return null
    // `setOutline` se ptá dvakrát po sobě (jestli cesta je, pak pro ni), a vrstva si cestu
    // drží, takže stačí jedna poslední; dvojice jde v jednom poli, bez zámku.
    lastClipPath?.let { (rect, path) -> if (rect == roundRect) return path }
    return arcRoundRectPath(roundRect).also { lastClipPath = roundRect to it }
}

@Volatile
private var lastClipPath: Pair<RoundRect, Path>? = null

/** Obrys [roundRect] z rovných úseků a čtvrtoblouků po směru hodinových ručiček. */
internal fun arcRoundRectPath(roundRect: RoundRect): Path {
    val r = roundRect.normalized()
    val path = Path()
    path.moveTo(r.left + r.topLeftCornerRadius.x, r.top)
    path.lineTo(r.right - r.topRightCornerRadius.x, r.top)
    path.corner(r.right - 2 * r.topRightCornerRadius.x, r.top, r.topRightCornerRadius.x, r.topRightCornerRadius.y, start = 270f)
    path.lineTo(r.right, r.bottom - r.bottomRightCornerRadius.y)
    path.corner(
        r.right - 2 * r.bottomRightCornerRadius.x,
        r.bottom - 2 * r.bottomRightCornerRadius.y,
        r.bottomRightCornerRadius.x,
        r.bottomRightCornerRadius.y,
        start = 0f,
    )
    path.lineTo(r.left + r.bottomLeftCornerRadius.x, r.bottom)
    path.corner(r.left, r.bottom - 2 * r.bottomLeftCornerRadius.y, r.bottomLeftCornerRadius.x, r.bottomLeftCornerRadius.y, start = 90f)
    path.lineTo(r.left, r.top + r.topLeftCornerRadius.y)
    path.corner(r.left, r.top, r.topLeftCornerRadius.x, r.topLeftCornerRadius.y, start = 180f)
    path.close()
    return path
}

/** Čtvrtoblouk rohu s poloosami [rx], [ry], jehož opsaný obdélník začíná v [left], [top]; nulový roh je jen bod. */
private fun Path.corner(left: Float, top: Float, rx: Float, ry: Float, start: Float) {
    if (rx <= 0f || ry <= 0f) return
    arcTo(Rect(left, top, left + 2 * rx, top + 2 * ry), startAngleDegrees = start, sweepAngleDegrees = 90f, forceMoveTo = false)
}

/**
 * Rohy zmenšené tak, aby se na každé straně vešly, stejně jako je zmenšuje Skia
 * (`SkRRect::setRectRadii`). `RoundRect` je nechává, jak přišly, a oblouky přes sebe by obrys
 * zkroutily.
 */
private fun RoundRect.normalized(): RoundRect {
    var scale = 1f
    fun fit(sum: Float, side: Float) {
        if (sum > side && sum > 0f) scale = minOf(scale, side / sum)
    }
    fit(topLeftCornerRadius.x + topRightCornerRadius.x, width)
    fit(bottomLeftCornerRadius.x + bottomRightCornerRadius.x, width)
    fit(topLeftCornerRadius.y + bottomLeftCornerRadius.y, height)
    fit(topRightCornerRadius.y + bottomRightCornerRadius.y, height)
    if (scale >= 1f) return this
    return RoundRect(
        left = left,
        top = top,
        right = right,
        bottom = bottom,
        topLeftCornerRadius = topLeftCornerRadius * scale,
        topRightCornerRadius = topRightCornerRadius * scale,
        bottomRightCornerRadius = bottomRightCornerRadius * scale,
        bottomLeftCornerRadius = bottomLeftCornerRadius * scale,
    )
}
