package eu.tintera.plume.core.telegram

/**
 * Pořadí fotky v chatu, pro počítadlo „3 z 12".
 *
 * Server ho hlásí přibližně (`getChatMessagePosition`), na orientaci to stačí. Obě čísla jdou
 * z jednoho místa, aby počítadlo neukázalo víc, než kolik je celkem.
 */
data class PhotoPosition(
    /** Od nejstarší, od 1. */
    val number: Int,
    val total: Int,
)

/** Přístup k chatu, jak se mění za běhu — viz [ConversationRepository.accessUpdates]. */
/**
 * Den v kalendáři sdílených médií: kolik fotek a videí ten den přišlo a PRVNÍ z nich (náhled
 * dne a kam ťuknutí vede).
 */
data class MediaCalendarDay(val count: Int, val message: ChatMessage)

/** Stránka kalendáře médií; konec se pozná prázdnou stránkou ([reachedEnd]). */
data class MediaCalendarPage(
    val days: List<MediaCalendarDay>,
    val nextFromMessageId: Long,
    val reachedEnd: Boolean,
)

/**
 * Druh sdíleného obsahu v profilu chatu. Každý je vlastní filtr `searchChatMessages` — hledání
 * s filtrem, ne procházení historie: sdíleného obsahu bývá zlomek zpráv.
 */
enum class SharedMediaKind {
    /** Fotky a videa; mizející a tajná se vyřazují stejně jako v prohlížeči. */
    Media,

    /** Soubory poslané jako dokument. */
    Files,

    /** Skladby (`MessageAudio`); hlasovky mezi ně nepatří — ty jsou řeč, ne hudba. */
    Music,

    /** Hlasovky; přehrávají se přímo v záložce, jako skladby. */
    Voice,

    /** Zprávy s odkazem — filtruje je server, ne my. */
    Links,

    /** GIFy (`MessageAnimation`). Prohlížeč je neumí, ťuknutí skočí na zprávu v konverzaci. */
    Gifs,

    /** Video kolečka; mizející se vyřazují. Ťuknutí skočí na zprávu, přehrávají se v konverzaci. */
    VideoNotes,
}

/**
 * Stránka sdíleného obsahu. [reachedEnd] pozná jen prázdná odpověď, stejně jako konec historie —
 * TDLib žádný příznak „jsi na konci" nedává.
 */
data class SharedMediaPage(
    val messages: List<ChatMessage>,
    val reachedEnd: Boolean,
    /**
     * Odkud číst další stránku: poslední zpráva, kterou server VRÁTIL, ne poslední ukázaná.
     * Stránka samých mizejících fotek je po odfiltrování prázdná, a pokračovat od poslední
     * ukázané by vrátilo tutéž stránku znovu.
     */
    val nextFromMessageId: Long = messages.lastOrNull()?.id ?: 0,
)

/** Kolik čeho v chatu je; podle toho profil řádek ukáže, nebo ne. */
data class SharedMediaCounts(
    val media: Int,
    val files: Int,
    val links: Int,
    val music: Int = 0,
    val gifs: Int = 0,
    val videoNotes: Int = 0,
    val voice: Int = 0,
) {
    fun of(kind: SharedMediaKind): Int = when (kind) {
        SharedMediaKind.Media -> media
        SharedMediaKind.Files -> files
        SharedMediaKind.Music -> music
        SharedMediaKind.Links -> links
        SharedMediaKind.Gifs -> gifs
        SharedMediaKind.VideoNotes -> videoNotes
        SharedMediaKind.Voice -> voice
    }

    companion object {
        val Empty = SharedMediaCounts(media = 0, files = 0, links = 0, music = 0)

        /**
         * Počty z `getChatMessageCounts` v pořadí [SharedMediaKind.entries] (tak se ptá
         * repository). `-1` je „lokálně neznámé" (`returnLocal`); s jediným neznámým druhem vrací
         * `null` — profil by z poloviční odpovědi schoval řádek, který v chatu je.
         */
        fun of(counts: IntArray): SharedMediaCounts? {
            if (counts.size != SharedMediaKind.entries.size || counts.any { it < 0 }) return null
            val byKind = SharedMediaKind.entries.zip(counts.toList()).toMap()
            return SharedMediaCounts(
                media = byKind.getValue(SharedMediaKind.Media),
                files = byKind.getValue(SharedMediaKind.Files),
                links = byKind.getValue(SharedMediaKind.Links),
                music = byKind.getValue(SharedMediaKind.Music),
                gifs = byKind.getValue(SharedMediaKind.Gifs),
                videoNotes = byKind.getValue(SharedMediaKind.VideoNotes),
                voice = byKind.getValue(SharedMediaKind.Voice),
            )
        }
    }
}

/**
 * Do jaké velikosti se GIF stáhne sám.
 *
 * GIFy z Telegramu bývají pod megabajt, ale limit serveru je mnohem výš. Bez stropu by
 * autoplay stáhl bez ptaní i desetimegabajtový soubor — nad ním se proto čeká na ťuknutí.
 */
const val MAX_AUTOPLAY_ANIMATION_BYTES: Long = 5L * 1024 * 1024

/** Sousední skladby v chatu; `null`, kde už žádná není. */
data class MusicNeighbors(val previous: ChatMessage?, val next: ChatMessage?)
