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

/** Kolik videí dopředu fronta nese (dívá se v kuse, ale ne celou historii). */
const val MAX_VIDEO_QUEUE = 50

/**
 * Patří zpráva do prohlížeče fotek a videí? Fotka nebo video, ne mizející (otevření by ho
 * spotřebovalo); spoiler ano, prohlížeč ho zakryje do odkrytí.
 */
val ChatMessage.isViewerMedia: Boolean
    get() = (media is MessageMedia.Photo || media is MessageMedia.Video) && !isSelfDestruct
