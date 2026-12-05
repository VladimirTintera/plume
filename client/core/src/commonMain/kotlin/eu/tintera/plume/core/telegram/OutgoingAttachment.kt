package eu.tintera.plume.core.telegram

/** Režim odesílání přílohy: běžné zobrazení, spoiler, samozničení nebo odeslání jako soubor. */
sealed interface AttachmentMode {
    /** Běžné zobrazení v bublině konverzace. */
    data object Standard : AttachmentMode

    /** Skryté pod rozostřením se třpytivou texturou, dokud příjemce neklepne. */
    data object Spoiler : AttachmentMode

    /** Jednorázové zhlédnutí: po zavření zaniká. */
    data object ViewOnce : AttachmentMode

    /** Odpočet po zadaný počet sekund od otevření. */
    data class Timer(val seconds: Int) : AttachmentMode

    /** Odeslat jako nekomprimovaný soubor (v plné kvalitě a bez úprav). */
    data object AsFile : AttachmentMode
}

/**
 * Čím se při úpravě zprávy vymění její příloha: soubor z telefonu, který se nahraje, nebo GIF
 * z výběru, který na serveru už je (posílá se jen jeho id, jako při odeslání z výběru).
 */
sealed interface MediaReplacement {
    data class File(val attachment: OutgoingAttachment) : MediaReplacement

    data class Gif(val gif: GifItem) : MediaReplacement
}

/**
 * Příloha k odeslání, už připravená na disku aplikace.
 *
 * TDLib posílá soubor podle **cesty** (`InputFileLocal`), takže výběr z galerie nebo souborů ho musí
 * nejdřív zkopírovat k sobě — systémové URI (`content://`, iOS security-scoped URL) TDLib neotevře.
 */
sealed interface OutgoingAttachment {
    val path: String
    val mode: AttachmentMode get() = AttachmentMode.Standard
    val hasSpoiler: Boolean get() = mode is AttachmentMode.Spoiler
    val selfDestructType: SelfDestructType?
        get() = when (val m = mode) {
            is AttachmentMode.ViewOnce -> SelfDestructType.Immediately
            is AttachmentMode.Timer -> SelfDestructType.Timer(m.seconds)
            else -> null
        }

    /**
     * Fotka jako fotka (s náhledem v bublině). [width] a [height] jsou rozměry připraveného souboru;
     * server je může přepsat, ale bez nich by bublina odesílané zprávy neměla poměr stran.
     */
    data class Photo(
        override val path: String,
        val width: Int,
        val height: Int,
        override val mode: AttachmentMode = AttachmentMode.Standard,
    ) : OutgoingAttachment

    /**
     * Video jako video (přehrávatelná zpráva, v albu s fotkami). [durationSeconds], [width]
     * a [height] čte platforma ze souboru — server video nerozebírá a bez nich by zpráva neměla
     * délku ani poměr stran. [thumbnail] je první snímek jako JPEG do 320 px; ukazuje se nad
     * vstupním polem a odejde jako náhled. [streamable] jen u souboru, který má index na začátku
     * (iOS ho tak ukládá); u jiného by přehrávání během stahování nefungovalo.
     */
    data class Video(
        override val path: String,
        val width: Int,
        val height: Int,
        val durationSeconds: Int,
        val thumbnail: OutgoingThumbnail?,
        val streamable: Boolean,
        override val mode: AttachmentMode = AttachmentMode.Standard,
    ) : OutgoingAttachment

    /**
     * Cokoli jako soubor, beze změny. Název souboru se bere z cesty. [thumbnail] je náhled (JPEG
     * do 320 px) u obrázku, videa nebo skladby s obalem: kreslí se v řádku nad polem a odejde
     * se souborem, takže ho příjemce uvidí v bublině místo ikony.
     */
    data class Document(override val path: String, val thumbnail: OutgoingThumbnail? = null) : OutgoingAttachment {
        override val mode: AttachmentMode get() = AttachmentMode.AsFile
    }

    /**
     * Hudba jako skladba (`InputMessageAudio`): v konverzaci s přehrávačem, názvem a interpretem,
     * ne jako obecný soubor. Údaje čte platforma ze souboru (ID3 a spol.) — server je doplní jen
     * někdy. [title] a [performer] můžou chybět, [cover] je obal alba jako JPEG do 320 px.
     *
     * Do alba jde jen s dalšími skladbami; se soubory se pošle jako soubor (viz `sendAttachments`).
     */
    data class Audio(
        override val path: String,
        val title: String?,
        val performer: String?,
        val durationSeconds: Int,
        val cover: OutgoingThumbnail?,
    ) : OutgoingAttachment {
        override val mode: AttachmentMode get() = AttachmentMode.Standard

        /** Tentýž soubor jako obecný soubor — tam, kde skladba nesmí (právo chatu, album se soubory). */
        fun asDocument(): Document = Document(path, thumbnail = cover)
    }
}

/** Soubor z nedávno odeslaných ([ConversationRepository.recentFiles]). */
data class RecentFile(
    /** Soubor v TDLib — znovu se posílá podle něj, bez nahrávání. */
    val fileId: Int,
    val name: String,
    val size: Long,
    /** Kdy odešel naposledy (sekundy unixu). */
    val sentAt: Int,
)

/**
 * GIF připravený na disku (GIF nebo MP4 bez zvuku). [durationSeconds] je u GIFu nula — délku zná
 * až server, který ho převádí; [thumbnail] má jen MP4, GIFu náhled vyrobí server.
 */
data class OutgoingAnimation(
    val path: String,
    val width: Int,
    val height: Int,
    val durationSeconds: Int,
    val thumbnail: OutgoingThumbnail?,
)

/** Nahrané video kolečko připravené k odeslání: čtvercové MP4, jeho strana v px, délka a první snímek. */
data class OutgoingVideoNote(
    val path: String,
    val length: Int,
    val durationSeconds: Int,
    val thumbnail: OutgoingThumbnail?,
    /** Soubor už nahraný do Telegramu během nahrávání ([LiveUploads]); `null` = posílá se [path]. */
    val uploadedFileId: Int? = null,
)

/** Náhled přílohy připravený na disku (JPEG). */
data class OutgoingThumbnail(val path: String, val width: Int, val height: Int)

/**
 * Přílohy tak, jak smějí odejít jedním albem. Skladby jdou do alba jen se skladbami a soubory
 * jen se soubory (TDLib: „Documents and audio files can be only grouped in an album with
 * messages of the same type"); skladby mezi soubory proto odejdou jako soubory — tak je uživatel
 * vybíral. Samotná skladba nebo samé skladby zůstávají skladbami, i vedle fotek a videí: ty
 * odejdou vlastním albem (dělení podle druhu je ve `shared`, `attachmentBatches`).
 */
fun sendableTogether(attachments: List<OutgoingAttachment>): List<OutgoingAttachment> {
    val mixed = attachments.any { it is OutgoingAttachment.Audio } &&
        attachments.any { it !is OutgoingAttachment.Audio && it.mode == AttachmentMode.AsFile }
    if (!mixed) return attachments
    return attachments.map { if (it is OutgoingAttachment.Audio) it.asDocument() else it }
}
