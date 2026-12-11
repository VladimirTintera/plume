package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia

/** Směr fronty videí v čase: k novějším zprávám, nebo ke starším. */
enum class QueueOrder { Newer, Older }

/**
 * Videa ze zpráv [messages] v daném pořadí jako fronta pro přehrávač (nejvýš [MAX_VIDEO_QUEUE]),
 * každé převedené [video] na položku přehrávače platformy. Jen videa, která se dají přehrát (ne
 * mizející ani tajná) a smí se pustit sama: video se spoilerem nebo citlivým obsahem by se po
 * předchozím ukázalo bez odkrytí ([showsUncovered]).
 */
fun <T> videoQueue(messages: List<ChatMessage>, video: (ChatMessage, MessageMedia.Video) -> T): List<T> =
    messages.asSequence()
        .mapNotNull { message ->
            val media = message.media as? MessageMedia.Video ?: return@mapNotNull null
            if (message.isSelfDestruct || !media.showsUncovered) null else video(message, media)
        }
        .take(MAX_VIDEO_QUEUE)
        .toList()

/**
 * Index nejbližšího videa od položky [from] směrem [step] (`1` další, `-1` předchozí), nebo
 * `null`, když tím směrem žádné není. Prohlížeč fotek a videí na telefonu, desktopu a iOS
 * listuje oběma druhy spolu; tlačítka Předchozí a Další u videa fotky přeskočí, jako fronta
 * přehrávače na televizi ([videoQueue]). Video se spoilerem se nepřeskakuje: prohlížeč ho
 * nechá zakryté do odkrytí, takže se bez něj neukáže.
 */
fun <T> adjacentVideoIndex(items: List<T>, from: Int, step: Int, isVideo: (T) -> Boolean): Int? {
    require(step == 1 || step == -1) { "step je 1 nebo -1, ne $step" }
    var index = from + step
    while (index in items.indices) {
        if (isVideo(items[index])) return index
        index += step
    }
    return null
}

/** Kolik videí dopředu fronta nese (dívá se v kuse, ale ne celou historii). */
const val MAX_VIDEO_QUEUE = 50

/**
 * Patří zpráva do prohlížeče fotek a videí? Fotka nebo video, ne mizející (otevření by ho
 * spotřebovalo); spoiler ano, prohlížeč ho zakryje do odkrytí.
 */
val ChatMessage.isViewerMedia: Boolean
    get() = (media is MessageMedia.Photo || media is MessageMedia.Video) && !isSelfDestruct
