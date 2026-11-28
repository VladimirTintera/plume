package eu.tintera.plume.ui.components

import eu.tintera.plume.core.telegram.ChatKind

/**
 * Podklad pod iniciály v tvaru avataru [this] jako vektorový prostředek Androidu (bílý tvar,
 * plocha si ho obarví sama: `icon(tintColor)` na dlaždici hodinek, `ColorFilter.tint` ve widgetu
 * — barva tak jde z ciferníku nebo z tapety). Prostředek, ne bitmapa: ProtoLayout vložené
 * obrázky netónuje (podklad zůstal bílý, ověřeno na emulátoru).
 */
fun ChatKind.avatarMaskDrawable(): Int = when (this) {
    ChatKind.Private -> R.drawable.avatar_mask_private
    ChatKind.Group -> R.drawable.avatar_mask_group
    ChatKind.Channel -> R.drawable.avatar_mask_channel
}
