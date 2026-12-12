package eu.tintera.plume.core.video

import androidx.compose.runtime.Composable
import eu.tintera.plume.video.SystemControl

/**
 * Systémové ovládání videa, které hraje na stránce prohlížeče, dokud je composable v kompozici:
 * na Androidu `MediaSession` ve službě s notifikací (lišta, zamčená obrazovka, hodinky, tlačítka
 * sluchátek), na iOS Now Playing (zamčená obrazovka, Ovládací centrum, sluchátka; sdílené
 * s hudbou v `NowPlayingControls`). Na desktopu (mediální klávesy) zatím nic
 * (`VideoFeature.SystemControls`).
 *
 * [title] jde do notifikace; [onControl] dostane Další a Předchozí (fronta prohlížeče).
 * Přehrát a pozastavit jdou rovnou na engine [player]u. Na pozadí (aplikace bez okna, ne obraz
 * v obraze) se z relace pustit nedá — video tam stojí, viz „MediaSession pro video"
 * v `docs/poznatky/prohlizec-medii.md`.
 */
@Composable
internal expect fun VideoSystemControls(player: VideoPlayer, title: String, onControl: (SystemControl) -> Unit)
