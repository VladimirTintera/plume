package eu.tintera.plume.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.PopupProperties

actual val MenuPopupProperties: PopupProperties = PopupProperties(focusable = true)

actual val LeveledMenuPopupProperties: PopupProperties = MenuPopupProperties

@Composable
actual fun CloseOnTapOutside(onClose: () -> Unit) = Unit
