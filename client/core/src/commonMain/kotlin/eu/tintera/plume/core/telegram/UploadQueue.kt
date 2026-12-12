package eu.tintera.plume.core.telegram

/**
 * Soubor, který čeká ve frontě nahrávání ([TransferMonitor.uploadQueue]).
 *
 * TDLib nahrává soubory účtu PO JEDNOM: všechna nahrávání sdílí rozpočet 4 MB rozpracovaných dílů
 * (`MAX_UPLOAD_RESOURCE_LIMIT` ve `FileUploadManager`) a `ResourceManager` ho dává celý souboru,
 * který začal dřív. Další soubor se rozjede, až prvnímu zbývá míň než rozpočet. Že čeká, TDLib
 * neřekne: soubor ve frontě má `isUploadingActive` jako ten, který se nahrává, jen s nulou
 * nahraných bajtů. Frontu proto odvozuje [TransferTracker.queue] z pořadí a průběhu,
 * viz „Fronta nahrávání" v `docs/poznatky/konverzace-psani.md`.
 */
data class QueuedUpload(
    /** Pořadí mezi čekajícími, od 1 — první se rozjede, až dojede ten, který se nahrává. */
    val position: Int,
    /** Chat zprávy, které čekající soubor patří; `null` u nahrávání mimo zprávu (fotka profilu). */
    val chatId: Long?,
    /** Soubor, na který se čeká; `null`, když se zrovna nenahrává nic jiného, co bychom znali. */
    val waitingFor: ActiveUpload?,
)

/** Soubor, který se právě nahrává a drží frontu. */
data class ActiveUpload(
    val fileId: Int,
    /** Nahraný podíl, `null`, dokud není známá velikost. */
    val fraction: Float?,
    /** Zpráva, které soubor patří; `null` u nahrávání mimo zprávu nebo u zprávy z minulého běhu. */
    val owner: UploadOwner?,
)

/** Rozesílaná zpráva, která soubor nahrává. */
data class UploadOwner(
    val chatId: Long,
    val messageId: Long,
    val kind: UploadKind,
    /** Jméno souboru u dokumentu a skladby; ostatní se pojmenují druhem ([kind]). */
    val fileName: String?,
)

/** Druh nahrávaného obsahu — jak ho pojmenovat, když soubor nemá jméno. */
enum class UploadKind { Photo, Video, Document, Audio, Animation, Voice, VideoNote, Sticker }

/** Místo souboru ve frontě, jak ho spočítal [TransferTracker.queue]; bez vazby na zprávy. */
data class QueueSlot(val position: Int, val waitingForFileId: Int?, val waitingForFraction: Float?)
