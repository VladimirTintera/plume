package eu.tintera.plume.core.calls

/**
 * Je nahraný nativní most pro macOS ([MacAudio], [MacCamera])?
 *
 * Knihovnu (`jvmMain/objc/` v `:client:shared`) staví a nahrává `shared` přes `MacNative`,
 * protože v ní jsou i notifikace a titulek okna; hovory se na ni jen ptají. Desktopový
 * `platformModule` ho nastaví při startu Koinu, dřív než kdo sáhne na kameru nebo zvuk —
 * [MacAudio.available] a [MacCamera.available] si odpověď pamatují.
 */
object MacCallNative {
    @Volatile
    var isLoaded: () -> Boolean = { false }
}
