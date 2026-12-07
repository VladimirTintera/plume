package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.TELEGRAM_SERVICE_NOTIFICATIONS_ID
import eu.tintera.plume.core.telegram.MediaReplacement
import eu.tintera.plume.core.telegram.SpeechTranscript
import eu.tintera.plume.core.currency.RateTable
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.telegram.RecentFile
import eu.tintera.plume.core.telegram.BotChatRequest
import eu.tintera.plume.core.telegram.BotUsersRequest
import eu.tintera.plume.core.telegram.SwitchInlineTarget
import eu.tintera.plume.core.telegram.LoginUrlPrompt
import eu.tintera.plume.core.telegram.GiveawayStatus
import eu.tintera.plume.core.telegram.FolderInvitePreview
import eu.tintera.plume.core.telegram.InvitePreview
import eu.tintera.plume.core.telegram.MessageBody
import eu.tintera.plume.core.telegram.OnDeviceFix
import eu.tintera.plume.core.telegram.SpeechTrial
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageInfo
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.MessageReaction
import eu.tintera.plume.core.telegram.OutgoingAttachment
import eu.tintera.plume.core.telegram.ReactionModeration
import eu.tintera.plume.core.telegram.ReactionDetail
import eu.tintera.plume.core.ui.UiText
import kotlinx.coroutines.launch

/** Otevřený náhled pozvánky; [joining] = přidávání běží a tlačítko je neaktivní. */
data class InviteSheetState(val link: String, val preview: InvitePreview, val joining: Boolean = false) : ConversationSheet

/**
 * Náhled sdílené složky. Vybrané jsou zpočátku všechny chaty, ke kterým se dá připojit — tak to
 * dělají oficiální klienti; kdo nechce do některého, odškrtne ho.
 */
data class FolderInviteSheetState(
    val link: String,
    val preview: FolderInvitePreview,
    val selected: Set<Long> = preview.missingChats.mapTo(LinkedHashSet()) { it.id },
    val adding: Boolean = false,
) : ConversationSheet {
    /**
     * Novou složku jde přidat i bez připojení k chatům, když v některých už uživatel je (složka
     * nebude prázdná). Do složky, kterou už má, se přidává jen to, co vybral.
     */
    val canAdd: Boolean
        get() = selected.isNotEmpty() || (preview.folderId == 0 && preview.alreadyJoined > 0)
}

/**
 * Otevřené informace o zprávě.
 *
 * [info] je `null`, dokud se načítají — sheet se otevře hned s indikátorem, místo aby vyskočil
 * prázdný a obsah do něj naskákal. Kus dat je v [message], protože ho konverzace už má: text,
 * odesílatel i stav doručení se kvůli sheetu nemusí ptát serveru znovu.
 */
data class MessageInfoSheet(
    val message: ChatMessage,
    val info: MessageInfo? = null,
) : ConversationSheet

/** Připomínka zprávy [messageId]; [suggestedAt] = termín ze zprávy (sekundy od epochy), `null` = žádný. */
/** Co rozhoduje o přepisu záznamu — viz [ConversationViewModel.transcribeContext]. */
data class TranscribeContext(
    val isPremium: Boolean = false,
    val trial: SpeechTrial? = null,
    /** Umí přepis model v telefonu (zapnutá AI a připravený model se zvukem). */
    val onDevice: Boolean = false,
    /** Co by přepis v telefonu umožnilo, když [onDevice] není. */
    val onDeviceFix: OnDeviceFix? = null,
    /** Přepisy z telefonu (a opravené modelem Telegramu) v tomhle chatu podle id zprávy. */
    val local: Map<Long, SpeechTranscript> = emptyMap(),
    /**
     * Jde hotový přepis opravit modelem Telegramu (`fixRecognizedTextWithAi`)? Ne v tajném chatu
     * (TDLib to zakazuje) a ne bez úložiště, kam by oprava šla.
     */
    val canFix: Boolean = false,
    /** Zprávy, jejichž přepis se právě opravuje. */
    val fixing: Set<Long> = emptySet(),
)

/**
 * Otevřený sheet akcí u zprávy [messageId]; [findings] jsou spočítané v okamžiku ťuknutí.
 * [rates] jen když je mezi nimi cizí měna — kurz se stahuje až s otevřením sheetu.
 */
data class ContextSheet(
    val messageId: Long,
    val findings: List<ContextFinding>,
    val homeCurrency: String? = null,
    val rates: RatesState? = null,
)

/** Kurzovní lístek pro převod měny v sheetu akcí. */
sealed interface RatesState {
    data object Loading : RatesState

    data class Loaded(val table: RateTable) : RatesState

    data object Failed : RatesState
}

/**
 * Nabízí zpráva akce ze svého textu? Ne systémová oznámení, mizející zprávy (ty nesmí ven, stejně
 * jako chráněný obsah), zprávy omezené serverem a zprávy služby Telegramu.
 */
internal fun ChatMessage.offersContext(): Boolean =
    !isService && !isRestricted && selfDestructType == null && text.isNotBlank() && senderId != TELEGRAM_SERVICE_NOTIFICATIONS_ID

data class RemindRequest(
    val messageId: Long,
    val suggestedAt: Long?,
    /** Termín hledá model v zařízení (pravidla nic nenašla); sheet ukáže „Hledám termín…". */
    val suggesting: Boolean = false,
    /** [suggestedAt] je odhad modelu, ne pravidel — sheet to řekne ikonou. */
    val fromModel: Boolean = false,
) : ConversationSheet

/**
 * Otevřený překlad zprávy do jazyka [languageCode]. [body] je `null`, dokud překlad nedorazí;
 * [failed] = server ho nevydal.
 */
data class TranslationSheet(
    val message: ChatMessage,
    val languageCode: String,
    val body: MessageBody? = null,
    /** Proč se to nepovedlo; `null`, dokud se čeká nebo když se to povedlo. */
    val error: UiText? = null,
    /** Shrnutí od serveru místo překladu — tentýž sheet, jiné volání a jiné texty. */
    val summary: Boolean = false,
    /**
     * Jestli smí výsledek do schránky. Překlad se u chráněného obsahu nenabízí vůbec, shrnutí
     * ano (dostupnost řídí server) — jen bez kopírování, chráněný obsah ven nesmí ani převyprávěný.
     */
    val canCopy: Boolean = true,
    /** Překlad v telefonu, ne na serveru; `null` = telefon to neumí (přepínač se nekreslí). */
    val onDevice: Boolean? = null,
    /** Pro překlad v telefonu chybí jazykové balíčky; čeká se, až stažení uživatel potvrdí. */
    val needsDownload: Boolean = false,
    /** Stahují se jazykové balíčky (trvá to déle než překlad, sheet to říká). */
    val downloading: Boolean = false,
) : ConversationSheet

/**
 * Otevřený detail reakcí: kdo a čím reagoval.
 *
 * Načítá se až při otevření — čip u zprávy nese jen emoji a počet, takže jména a profilovky
 * nikdo jiný nepotřebuje. [loading] drží sheet otevřený s indikátorem, místo aby vyskočil
 * prázdný a obsah do něj naskákal.
 */
data class ReactionDetails(
    val messageId: Long,
    val loading: Boolean = true,
    val items: List<ReactionDetail> = emptyList(),
    /** Reakce zprávy s počty, jak byly při otevření — podle nich jsou tlačítka filtru. */
    val counts: List<MessageReaction> = emptyList(),
    /** Vybraný filtr (klíč reakce); `null` = všechny. */
    val filter: String? = null,
    /** Co smí správce s cizími reakcemi; zjišťuje se jednou při otevření. */
    val moderation: ReactionModeration = ReactionModeration(),
) : ConversationSheet

/** Výběr kontaktu ke sdílení; filtruje se lokálně podle jména, kontaktů bývají desítky. */
/**
 * Nedávno odeslané soubory k novému odeslání. [selected] drží pořadí ťuknutí — tak odejde album.
 */
data class RecentFilesSheet(
    /** `null` = načítá se. */
    val files: List<RecentFile>? = null,
    val query: String = "",
    val selected: List<Int> = emptyList(),
    val error: UiText? = null,
) : ConversationSheet {
    /** Album unese nejvýš deset souborů; další se vybrat nedá. */
    val canSelectMore: Boolean get() = selected.size < MAX_RECENT_FILES
}

/** Kolik souborů jde poslat najednou — album (`sendMessageAlbum`) víc neunese. */
const val MAX_RECENT_FILES = 10

data class ContactPicker(
    val loading: Boolean = false,
    val contacts: List<ChatSummary> = emptyList(),
    val query: String = "",
    /** Vlastní účet — řádek „Můj kontakt" nad kontakty; `null`, dokud se nenačte. */
    val me: MessageMedia.Contact? = null,
) : ConversationSheet {
    /** Vlastní kontakt se nabízí jen bez dotazu: hledá se v kontaktech, ne v sobě. */
    val showsMe: Boolean get() = me != null && query.isBlank()

    val shown: List<ChatSummary>
        get() = query.trim().let { q -> if (q.isEmpty()) contacts else contacts.filter { it.title.contains(q, ignoreCase = true) } }
}

/**
 * Mini aplikace, kterou chce konverzace otevřít. [launch] = přes `openWebApp` (tlačítko pod
 * zprávou, nabídka bota), jinak jen adresa (`getWebAppUrl`: vlastní klávesnice, tlačítko nad
 * výsledky inline bota). [keyboardButtonText] jen u vlastní klávesnice — s ním smí mini aplikace
 * poslat data. [main] = hlavní mini aplikace bota (`getMainWebApp`), [shortName] = pojmenovaná
 * z odkazu `t.me/bot/app`; [url] je u obou prázdná.
 */
data class WebAppRequest(
    val botUserId: Long,
    val url: String,
    val launch: Boolean,
    val keyboardButtonText: String? = null,
    val main: Boolean = false,
    val startParameter: String = "",
    /** Pojmenovaná mini aplikace z odkazu `t.me/bot/app` (`getWebAppLinkUrl`). */
    val shortName: String = "",
    /** Strážní bot schvalující vstup do chatu (`getGuardBotWebAppUrl`); jinak 0. */
    val guardQueryId: Long = 0,
)

/** Výběr pro tlačítko bota „vyber lidi" ([users]) / „vyber chat" ([chat]) ve zprávě [messageId]. */
data class BotShareRequest(val messageId: Long, val users: BotUsersRequest? = null, val chat: BotChatRequest? = null)

/** Přihlášení na web z tlačítka bota, které čeká na potvrzení. */
data class LoginRequest(val messageId: Long, val buttonId: Long, val prompt: LoginUrlPrompt.Confirm)

/** Tlačítko bota s inline dotazem do chatu, který se teprve vybere ([SwitchInlineTarget.Chosen]). */
data class SwitchInlinePick(val bot: String, val query: String, val target: SwitchInlineTarget.Chosen)

/** Sheet se stavem účasti v soutěži ze zprávy [messageId]; [status] je `null`, dokud nedorazí. */
data class GiveawaySheet(
    val messageId: Long,
    val status: GiveawayStatus? = null,
    val failed: Boolean = false,
    val codeCopied: Boolean = false,
) : ConversationSheet

/** Příběh, který se má otevřít v prohlížeči: kdo ho zveřejnil a jeho id. */
data class StoryTarget(val posterChatId: Long, val storyId: Int)

/** Cesta, pod kterou přílohu zná vestavěná galerie (viz [galleryPath] nad záznamy úprav). */
fun ConversationState.galleryPath(path: String): String = photoEdits.galleryPath(path)

/** Požadavek na hovor ze zprávy o hovoru; každý je nová instance, i dva stejné po sobě. */
class CallRequest(val video: Boolean)

/**
 * Kolik emoji se vejde do rychlého řádku.
 *
 * Šest jako v Google Messages — na jeden řádek se vejdou i na úzkém telefonu vedle tlačítka „+".
 */
internal const val MAX_QUICK_REACTIONS = 6

/** Médium článku podle pořadí; jen z načtené zprávy — co je vidět, je načtené. */
internal fun ConversationState.articleMedia(messageId: Long, index: Int): MessageMedia? =
    messages.firstOrNull { it.id == messageId }?.article?.media?.firstOrNull { it.index == index }?.media

/** Ze kterého výběru se bere nová příloha při úpravě: fotky a videa, soubory, nebo GIFy. */
enum class ReplaceMedia { Visual, File, Gif }

/**
 * Čím jde přílohu zprávy vyměnit. Fotka a video jen fotkou nebo videem (v albu server dovolí
 * právě tuhle záměnu), soubor a skladba souborem, GIF GIFem z výběru; ostatní (hlasovka,
 * kolečko, samolepka) se při úpravě nevyměňují. Rozhoduje i server ([canEditMedia] z `MessageProperties`): mizející zprávu
 * vyměnit nedovolí.
 */
internal fun replaceableMedia(message: ChatMessage, canEditMedia: Boolean): ReplaceMedia? {
    if (!canEditMedia) return null
    return when (message.media) {
        is MessageMedia.Photo, is MessageMedia.Video -> ReplaceMedia.Visual
        is MessageMedia.Document, is MessageMedia.Audio -> ReplaceMedia.File
        is MessageMedia.Animation -> ReplaceMedia.Gif
        else -> null
    }
}

/** Sedí nová příloha k tomu, co se vyměňuje? Fotku nelze vyměnit za soubor ani naopak. */
internal fun ReplaceMedia.accepts(attachment: OutgoingAttachment): Boolean = when (this) {
    ReplaceMedia.Visual -> attachment is OutgoingAttachment.Photo || attachment is OutgoingAttachment.Video
    ReplaceMedia.File -> attachment is OutgoingAttachment.Document || attachment is OutgoingAttachment.Audio
    // GIF se bere z výběru GIFů ([MediaReplacement.Gif]), ne jako soubor z telefonu.
    ReplaceMedia.Gif -> false
}

/** Odpověď [optionId] ankety ve zprávě [messageId] čeká na potvrzení smazání; [text] ji v dialogu pojmenuje. */
data class PendingPollOptionDelete(val messageId: Long, val optionId: String, val text: String)

/** Odkaz [link] ze zprávy, na jehož web se dá přihlásit ([prompt] říká kam a co web dostane). */
data class ExternalLogin(val link: String, val prompt: LoginUrlPrompt.Confirm)
