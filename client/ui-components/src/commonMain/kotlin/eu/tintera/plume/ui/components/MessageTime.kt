package eu.tintera.plume.ui.components

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.ui.asTimeOfDay
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.conversation_edited
import org.jetbrains.compose.resources.stringResource

/**
 * Čas zprávy, u upravené s „upraveno" před ním („upraveno 14:05") — televize a hodinky.
 *
 * „Upraveno" patří k času, protože u zprávy, kterou někdo přepsal, mění význam a odjinud se to
 * nedozvíme. Telefon čas u zprávy nemá (odkrývá se tahem) a „upraveno" kreslí samostatně pod
 * bublinou, proto tuhle funkci nevolá. Dřív stejná kopie na televizi i hodinkách.
 */
@Composable
fun messageTimeLabel(message: ChatMessage): String {
    val time = message.timestamp.asTimeOfDay()
    return if (message.isEdited) "${stringResource(Res.string.conversation_edited)} $time" else time
}
