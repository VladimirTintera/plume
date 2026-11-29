package eu.tintera.plume.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.PopupProperties

/**
 * Vlastnosti okna nabídky: fokusovatelné, ale klávesnici si NEBERE. Výchozí pro [ExpressiveMenu];
 * kdo kreslí `DropdownMenuPopup` sám, předá je taky.
 *
 * **Proč:** popup je na Androidu samostatné okno a fokusovatelné okno (výchozí M3) převezme
 * fokus od vstupního pole. Systém pak klávesnici schová — a animaci insetů už dostane okno
 * nabídky, takže hlavní okno dostane rovnou konečné insety a konverzace skokem spadne dolů.
 * Stávalo se to u každé nabídky nad otevřenou klávesnicí: sponka, podržení odesílacího tlačítka,
 * tlačítka dolů a ke zmínkám.
 *
 * **Android:** `FLAG_ALT_FOCUSABLE_IM` u fokusovatelného okna znamená „klávesnici nepotřebuje" —
 * totéž, co `PopupWindow.INPUT_METHOD_NOT_NEEDED` u systémových nabídek. Okno fokus dostane
 * (zpět zavře nabídku, dotyk mimo ni se nikam nepropíše, hardwarová klávesnice v ní chodí),
 * ale cílem klávesnice zůstane okno s polem, takže klávesnice zůstane i s psaním do pole.
 * Nabídka žádné pole nemá, takže o nic nepřichází.
 *
 * Dřív to řešila jen nabídka sponky nefokusovatelným oknem (`focusable = false`) a s ním si
 * musela dovyrobit zpět (nefokusovatelné okno ho nedostane) a pojistku proti znovuotevření
 * (dotyk mimo okno se propsal i do sponky pod ním). Tady obojí funguje samo.
 *
 * **iOS:** výchozí M3 (fokusovatelné); jen přeložené, chování klávesnice ověřené není.
 */
expect val MenuPopupProperties: PopupProperties

/**
 * Vlastnosti okna nabídky s úrovněmi (podnabídky vyměněné na místě, [ExpressiveMenu]): jako
 * [MenuPopupProperties], ale **dotyk mimo okno ho nezavírá hned při stisku** — zavírá ho
 * [CloseOnTapOutside], složený uvnitř okna, až po puštění prstu.
 *
 * **Proč (Android):** gesto zpět začíná u okraje obrazovky, tedy mimo okno nabídky. Okno
 * s `dismissOnClickOutside` bere první dotyk mimo sebe (DOWN) jako ťuknutí vedle a zavře se dřív,
 * než systém gesto pozná — gesto v podnabídce tak zavřelo celou nabídku místo o úroveň výš
 * (a s navigationevent do 1.1.x i shodilo aplikaci, `docs/poznatky/konverzace-akce.md`).
 * Když si gesto vezme systém, okno dostane místo puštění CANCEL, nabídka zůstane otevřená
 * a gesto obslouží její `NavigationBackHandler`.
 *
 * Nabídky bez úrovní to nepotřebují: gesto je zavře tak jako tak, jen o stisk dřív.
 * Na iOS a desktopu je to totéž co [MenuPopupProperties] a [CloseOnTapOutside] nic nedělá.
 */
expect val LeveledMenuPopupProperties: PopupProperties

/**
 * Zavře nabídku ([onClose]) ťuknutím mimo její okno, ale až po PUŠTĚNÍ prstu; dotyk, který si
 * vezme systém (gesto zpět), nabídku nezavře. Patří do obsahu okna s [LeveledMenuPopupProperties].
 */
@Composable
expect fun CloseOnTapOutside(onClose: () -> Unit)
