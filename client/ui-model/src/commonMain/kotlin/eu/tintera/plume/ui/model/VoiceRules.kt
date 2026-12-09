package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia

/** Mizející nebo tajné médium (časovač, jednou zobrazit, tajný chat). */
val MessageMedia?.isSelfDestruct: Boolean
    get() = when (this) {
        is MessageMedia.Photo -> isSecret || selfDestructType != null
        is MessageMedia.Video -> isSecret || selfDestructType != null
        else -> false
    }

/**
 * Mizející zpráva: médium s časovačem, nebo jednorázová hlasovka a kolečko (ty nesou časovač
 * jen na zprávě, ne v médiu). Otevřením se spotřebuje — nesmí se pustit ani ukázat samo.
 */
val ChatMessage.isSelfDestruct: Boolean
    get() = selfDestructType != null || media.isSelfDestruct

/**
 * Hlasovka, která hraje po dohrání [finishedId] — telefon, desktop, iOS i televize (dřív každý
 * jinak: telefon jen nejbližší neposlechnutou, televize všechny načtené hlasovky po sobě, i vlastní
 * a už poslechnuté, i jednorázové).
 *
 * Řetězí se poslech dávky hlasovek, které někdo poslal za sebou — to je ten případ, kvůli kterému
 * přehrávání dál existuje. Přeskakovat k neposlechnuté někde dál v historii by naopak překvapilo:
 * uživatel si pustil jednu starou hlasovku a najednou hraje něco úplně jiného. Bere se proto jen
 * NEJBLIŽŠÍ novější hlasovka a řetěz na ní končí, když:
 * - je vlastní (odchozí) — tu nikdo „neposlechl",
 * - je už poslechnutá,
 * - je jednorázová ([isSelfDestruct]) — pustit ji samo by ji spotřebovalo, otevírá se vědomě.
 *
 * Skladby se tímhle neřetězí (hrají dál ve frontě hudby). [messages] v libovolném pořadí.
 */
fun nextChainedVoice(messages: List<ChatMessage>, finishedId: Long): ChatMessage? {
    val finished = messages.firstOrNull { it.id == finishedId }
    if (finished != null && finished.media !is MessageMedia.VoiceNote) return null
    val next = messages.filter { it.id > finishedId && it.media is MessageMedia.VoiceNote }.minByOrNull { it.id } ?: return null
    val voice = next.media as MessageMedia.VoiceNote
    return next.takeUnless { it.isOutgoing || voice.isListened || it.isSelfDestruct }
}

/**
 * Hlasovka [startId] a za ní všechny, které po ní podle [nextChainedVoice] dohrají, v pořadí
 * přehrávání — fronta pro přehrávač, který si ji skládá dopředu (televize).
 */
fun voiceChain(messages: List<ChatMessage>, startId: Long): List<ChatMessage> {
    val start = messages.firstOrNull { it.id == startId && it.media is MessageMedia.VoiceNote } ?: return emptyList()
    return generateSequence(start) { nextChainedVoice(messages, it.id) }.toList()
}

/**
 * Nahlásit poslech, když se tahle zpráva pustí (`openContent`)? Jen u CIZÍ hlasovky, která ještě
 * není poslechnutá, a u cizího kolečka, které ještě nikdo nezhlédl — vlastní zprávu nikdo
 * „neposlechl" a poslechnutou hlásit znovu nemá smysl. Telefon, televize i hodinky (hodinky dřív
 * hlásily poslech při každém puštění, i u vlastní a už poslechnuté hlasovky).
 */
val ChatMessage.awaitsListening: Boolean
    get() = !isOutgoing && when (val media = media) {
        is MessageMedia.VoiceNote -> !media.isListened
        is MessageMedia.VideoNote -> !media.isViewed
        else -> false
    }

/**
 * Délka nahrané hlasovky v celých vteřinách, jak ji dostane Telegram: ZAOKROUHLENÁ (1,6 s → 2 s).
 * Telefon i hodinky; hodinky dřív uřízly (1,9 s → 1 s) a na stejnou nahrávku ukázaly jinou délku.
 */
fun voiceDurationSeconds(elapsedMs: Long): Int = ((elapsedMs + 500) / 1000).toInt()

/**
 * Kratší nahrávka (hlasovka, kolečko) se zahodí: je to skoro jistě omylem ťuknuté tlačítko.
 * Telefon, desktop i hodinky; dřív měl každý vlastní konstantu.
 */
const val MIN_RECORDING_MS = 1_000L
