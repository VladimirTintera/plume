package eu.tintera.plume.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.asAndroidPath
import eu.tintera.plume.core.telegram.ChatKind

/*
 * Fotka avataru jako bitmapa — pro plochy, které Compose nekreslí a tvar oříznout neumí: widget
 * na ploše (Glance) a dlaždice hodinek (ProtoLayout). Tvar je tentýž jako v aplikaci
 * ([avatarPolygon]), vystředěný podle obrysu jako [avatarShape]. Podklad pod iniciály je
 * vektorový prostředek ([avatarMaskDrawable]).
 */

/**
 * Středový čtverec fotky [source] oříznutý do tvaru avataru [kind] o straně [edgePx] (PNG
 * s průhledností kolem tvaru).
 */
fun avatarPhotoBitmap(source: Bitmap, kind: ChatKind, edgePx: Int): Bitmap {
    val output = Bitmap.createBitmap(edgePx, edgePx, Bitmap.Config.ARGB_8888)
    val scale = edgePx.toFloat() / minOf(source.width, source.height)
    val matrix = Matrix().apply {
        setScale(scale, scale)
        postTranslate((edgePx - source.width * scale) / 2, (edgePx - source.height * scale) / 2)
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(matrix) }
    }
    Canvas(output).drawPath(avatarPath(kind, edgePx), paint)
    return output
}

/** Obrys avataru přes čtverec o straně [edgePx], vystředěný podle obrysu (jako [avatarShape]). */
private fun avatarPath(kind: ChatKind, edgePx: Int): android.graphics.Path {
    val path = kind.avatarPolygon().toUnitPath().asAndroidPath()
    path.transform(Matrix().apply { setScale(edgePx.toFloat(), edgePx.toFloat()) })
    val bounds = RectF().also { path.computeBounds(it, true) }
    path.offset(edgePx / 2f - bounds.centerX(), edgePx / 2f - bounds.centerY())
    return path
}
