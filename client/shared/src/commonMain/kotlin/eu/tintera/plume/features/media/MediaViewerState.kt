package eu.tintera.plume.features.media

import eu.tintera.plume.core.ocr.RecognizedText
import eu.tintera.plume.ui.model.DocumentKind
import eu.tintera.plume.ui.model.documentKind
import eu.tintera.plume.core.files.opensInViewer
import eu.tintera.plume.core.telegram.MessageActions
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.MessageReaction
import eu.tintera.plume.core.telegram.PhotoPosition
import eu.tintera.plume.core.telegram.SelfDestructType
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.features.conversation.PendingDelete
import eu.tintera.plume.resources.Res
import eu.tintera.plume.core.telegram.StickerSetSummary
import eu.tintera.plume.resources.media_unsupported
import org.jetbrains.compose.resources.StringResource

/**
 * Obrázek nebo video poslané jako soubor, převedené na stránku prohlížeče.
 *
 * Ostrá verze je soubor sám; náhled od serveru poslouží jako okamžitý obrázek, než se dotáhne
 * (u fotky je to role `fileId`). Rozměry jsou z náhledu — jiné TDLib u dokumentu nedává — a bez
 * náhledu zůstanou nulové; karta pak dostane obrázek vepsaný, ne oříznutý.
 */
internal fun MessageMedia.Document.asViewerMedia(): MessageMedia? {
    if (!opensInViewer(fileName, mimeType)) return null
    return when (documentKind(fileName, mimeType)) {
        DocumentKind.Image -> MessageMedia.Photo(
            fileId = thumbnailFileId ?: fileId,
            thumbnailFileId = null,
            fullFileId = fileId,
            width = thumbnailWidth,
            height = thumbnailHeight,
        )
        DocumentKind.Video -> MessageMedia.Video(
            fileId = fileId,
            thumbnailFileId = thumbnailFileId,
            width = thumbnailWidth,
            height = thumbnailHeight,
            // Délku dokument nenese; přehrávač ji zjistí sám, jakmile video otevře.
            durationSeconds = 0,
            // MP4 poslané jako soubor (desktop tak posílá každé video) se streamuje taky.
            mimeType = mimeType,
            fileName = fileName.ifBlank { null },
        )
        DocumentKind.Other -> null
    }
}

/** Co s médiem právě běží; podle toho ukazuje průběh to tlačítko, na které uživatel ťukl. */
enum class MediaTask { Gallery, Share, Copy, SaveAs, Text, Describe, Sticker }

/** Stažená fotka, ze které se má udělat samolepka — obrazovka ji předá tvorbě samolepky. */
data class StickerSource(val path: String, val width: Int, val height: Int)

/**
 * Text rozpoznaný na fotce [messageId] — zvýrazní se jen na ní, jinde ne. [selected] jsou řádky
 * vybrané ťuknutím na fotce (indexy do [RecognizedText.lines]); prázdný = platí celý text.
 */
data class PhotoText(val messageId: Long, val text: RecognizedText, val selected: Set<Int> = emptySet()) {
    /** Co ukáže panel a co se zkopíruje: vybrané řádky, jinak všechno. */
    val shownText: String get() = text.text(selected)
}

/**
 * Popis fotky [messageId] od modelu v telefonu. [text] roste, jak model píše; [done] = dopsáno,
 * [error] = nepovedlo se (text pak nic neznamená).
 */
data class PhotoDescription(
    val messageId: Long,
    val text: String = "",
    val done: Boolean = false,
    val error: UiText? = null,
)

/** Stažený soubor připravený k uložení nebo sdílení, se jménem, pod kterým se má objevit. */
data class PreparedMedia(val path: String, val fileName: String, val isVideo: Boolean)

/**
 * Jméno souboru od odesílatele, pod kterým se médium uloží a sdílí. Soubor a video ho nesou,
 * fotka nikdy (server ji překóduje do vlastních velikostí a jméno zahodí).
 */
internal val MessageMedia.originalFileName: String?
    get() = when (this) {
        is MessageMedia.Document -> fileName.ifBlank { null }
        is MessageMedia.Video -> fileName
        else -> null
    }

data class ViewerItem(
    val messageId: Long,
    /** [MessageMedia.Photo], nebo [MessageMedia.Video] — i soubor se na jedno z nich převede. */
    val media: MessageMedia,
    /** Popisek pod fotkou. Prázdný u fotky bez textu. */
    val caption: String,
    val isOutgoing: Boolean,
    /** Vyplněné jen ve skupinách; v soukromém chatu je odesílatelem chat sám ([MediaViewerState.chatTitle]). */
    val senderName: String?,
    val timestamp: Int,
    val reactions: List<MessageReaction> = emptyList(),
    /** Původní jméno souboru od odesílatele ([originalFileName]); fotka ho nemá nikdy, video jen někdy. */
    val fileName: String? = null,
)

data class MediaViewerState(
    /** Zpráva, na které se prohlížeč otevřel. Pager na ní startuje. */
    val initialMessageId: Long,
    /** Fotka připravená pro tvorbu samolepky; obrazovka ji vyzvedne a otevře tvorbu. */
    val stickerSource: StickerSource? = null,
    /** Načtený výřez fotek chatu, od nejstarší. Pager jde zleva doprava k novějším. */
    val items: List<ViewerItem> = emptyList(),
    /**
     * Pořadí otevřené fotky v chatu. Počítadlo u ostatních stránek se od něj odvozuje posunem
     * indexu — výřez je souvislý, takže to sedí.
     */
    val initialPosition: PhotoPosition? = null,
    val chatTitle: String? = null,
    /** Reakce, které chat u zprávy nabízí, podle id. Chybí, dokud se nenačtou. */
    val availableReactions: Map<Long, List<String>> = emptyMap(),
    /** Co se se zprávou smí, podle id. Chybí, dokud se nenačte — akce se do té doby nenabízejí. */
    val actions: Map<Long, MessageActions> = emptyMap(),
    val pendingDelete: PendingDelete? = null,
    /**
     * Profilovky vlastního účtu — jde je nastavit jako hlavní a mazat (`setMainProfilePhoto`,
     * `deleteProfilePhoto`). Cizí profilovky a fotky skupin ne: TDLib to umí jen u vlastního účtu.
     */
    val ownProfilePhotos: Boolean = false,
    /** Cizí profilovky, které jde nahlásit: id fotky → plná velikost (`reportChatPhoto`). */
    val reportablePhotos: Map<Long, Int> = emptyMap(),
    /** Profilovka, u které se vybírá důvod nahlášení. */
    val reportingPhoto: Long? = null,
    /** Víc sad samolepek na fotce — vybírá se, kterou otevřít. */
    val attachedStickerSets: List<StickerSetSummary>? = null,
    /** Otevřená sada samolepek (z fotky). */
    val openStickerSetId: Long? = null,
    /** Vlastní profilovka čekající na potvrzení smazání. */
    val pendingProfilePhotoDelete: Long? = null,
    /**
     * Stránka, na kterou má pager dojet — jednorázově, obrazovka ji po posunu vynuluje
     * ([MediaViewerViewModel.focusShown]). Fotka nastavená jako hlavní se přesune na konec
     * (a dostane nové id) a pager by jinak zůstal na indexu, tedy na jiné fotce.
     */
    val focusMessageId: Long? = null,
    /** Zprávy, se kterými právě běží uložení nebo sdílení, a co to je — průběh místo tlačítka. */
    val busy: Map<Long, BusyMedia> = emptyMap(),
    /** Akce čeká na dlouhé stahování originálu — snackbar řekne proč ([ViewerDownloads]). */
    val downloadHint: DownloadHint? = null,
    /** Jednorázová hláška do snackbaru (nepovedená reakce, mazání, uložení). */
    val notice: UiText? = null,
    /** Akce u hlášky [notice] („Zobrazit ve složce", „Kopírovat"); `null` = hláška bez akce. */
    val noticeAction: NoticeAction? = null,
    /** Text z fotky, zvýrazněný na ní; `null` = žádný. */
    val recognizedText: PhotoText? = null,
    /** Nabídnout popis fotky modelem v telefonu ([MediaViewerViewModel.describePhoto]). */
    val canDescribePhoto: Boolean = false,
    /** Popis fotky od modelu v telefonu; `null` = žádný. */
    val photoDescription: PhotoDescription? = null,
    /** Zmizela poslední fotka (smazaná odsud nebo odjinud) — prohlížeč se zavře. */
    val closed: Boolean = false,
    val reachedOldest: Boolean = false,
    val reachedNewest: Boolean = false,
    val loading: Boolean = true,
    val error: UiText? = null,
    val isSelfDestruct: Boolean = false,
    val selfDestructType: SelfDestructType? = null,
    val remainingSeconds: Int? = null,
    /** Médium reklamy: štítek místo data a tlačítko pod snímkem; `null` mimo reklamu. */
    val sponsored: ViewerSponsored? = null,
)

/** Reklama v prohlížeči: popisek tlačítka od Telegramu (nepřekládá se), cíl a druh štítku. */
data class ViewerSponsored(val buttonText: String, val url: String, val isRecommended: Boolean)

/**
 * Jediná stránka bez listování (příloha ankety, médium článku, příběh, reklama): [item], nebo
 * [missing], když se ukázat nedá — prázdný stav by vypadal jako chyba načítání.
 */
internal fun MediaViewerState.singlePage(item: ViewerItem?, missing: StringResource = Res.string.media_unsupported) = copy(
    items = listOfNotNull(item),
    initialPosition = null,
    reachedOldest = true,
    reachedNewest = true,
    loading = false,
    error = if (item == null) UiText(missing) else null,
)
