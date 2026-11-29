package eu.tintera.plume.core.ui

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.PopupProperties

// Základ jako `PopupProperties(focusable = true)` (jen FLAG_WATCH_OUTSIDE_TOUCH), navíc
// FLAG_ALT_FOCUSABLE_IM.
private const val MENU_WINDOW_FLAGS =
    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM

actual val MenuPopupProperties: PopupProperties = PopupProperties(flags = MENU_WINDOW_FLAGS)

actual val LeveledMenuPopupProperties: PopupProperties =
    PopupProperties(flags = MENU_WINDOW_FLAGS, dismissOnClickOutside = false)

/**
 * Posluchač dotyku na kořeni okna (`PopupLayout`, `LocalView.rootView`). Ten dostane jen dotyky,
 * které obsah okna nevzal — tedy hlavně ty MIMO okno: fokusovatelné okno bez
 * `FLAG_NOT_TOUCH_MODAL` dostává všechny dotyky na obrazovce, i mimo svůj rámeček. `PopupLayout`
 * by stisk mimo zavíral v `onTouchEvent` hned (`dismissOnClickOutside`); posluchač je před ním,
 * stisk si podrží a zavírá až při puštění. CANCEL přijde, když si dotyk vezme systém
 * (`pilferPointers` gesta zpět), a nabídku nechá otevřenou.
 */
@SuppressLint("ClickableViewAccessibility") // ťuknutí mimo nabídku není akce pro čtečku
@Composable
actual fun CloseOnTapOutside(onClose: () -> Unit) {
    val view = LocalView.current
    val close by rememberUpdatedState(onClose)
    DisposableEffect(view) {
        val window = view.rootView
        window.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                // `true` = zbytek dotyku přijde sem (MOVE, UP nebo CANCEL).
                MotionEvent.ACTION_DOWN -> event.isOutside(v)
                MotionEvent.ACTION_UP -> {
                    close()
                    true
                }
                // Dotyk v cizím okně (systémové lišty): tam gesto zpět nezačíná, zavře hned.
                MotionEvent.ACTION_OUTSIDE -> {
                    close()
                    true
                }
                else -> true
            }
        }
        onDispose { window.setOnTouchListener(null) }
    }
}

private fun MotionEvent.isOutside(view: View): Boolean =
    x < 0 || x >= view.width || y < 0 || y >= view.height
