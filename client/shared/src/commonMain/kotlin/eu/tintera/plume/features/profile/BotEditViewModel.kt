package eu.tintera.plume.features.profile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.BOT_FATHER_URL
import eu.tintera.plume.core.telegram.BotManagement
import eu.tintera.plume.core.telegram.OutgoingAttachment
import eu.tintera.plume.core.telegram.OwnBotCommand
import eu.tintera.plume.core.telegram.OwnBotPhoto
import eu.tintera.plume.core.telegram.OwnBotPreview
import eu.tintera.plume.core.telegram.StoryMedia
import eu.tintera.plume.core.telegram.OwnBotSetting
import eu.tintera.plume.core.telegram.OwnBotSettings
import eu.tintera.plume.core.telegram.OwnBotTexts
import eu.tintera.plume.core.telegram.ProfilePhotoFile
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.ui.CropRegion
import eu.tintera.plume.core.ui.ProfilePhotoCrop
import eu.tintera.plume.core.ui.StoryPhoto
import eu.tintera.plume.core.ui.StoryVideo
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.bot_edit_load_failed
import eu.tintera.plume.resources.bot_edit_save_failed
import eu.tintera.plume.resources.bot_edit_setting_failed
import eu.tintera.plume.resources.bot_edit_preview_failed
import eu.tintera.plume.resources.bot_edit_preview_video_unsupported
import eu.tintera.plume.resources.edit_chat_photo_failed
import eu.tintera.plume.resources.edit_profile_not_photo
import kotlinx.coroutines.launch

/**
 * Úprava vlastního bota ([BotManagement]): texty se ukládají tlačítkem (jako úprava skupiny),
 * přepínače hned po přepnutí — jako ostatní přepínače v aplikaci.
 *
 * **Přepnutí se ukáže hned** ([OwnBotSettings.with]) a server ho potvrdí updatem; když selže,
 * přepínač se vrátí a obrazovka řekne proč. Nápověda inline dotazu je text, ten jde s Uložit.
 */
class BotEditViewModel(
    val botUserId: Long,
    private val bots: BotManagement,
    /** Výběr a ořez fotky na čtverec — tentýž jako u fotky skupiny a profilu. */
    val photoCrop: ProfilePhotoCrop,
    /** Převod ukázky mini aplikace do formátu příběhu — jako v editoru příběhů. */
    private val storyPhoto: StoryPhoto,
    private val storyVideo: StoryVideo,
) : ViewModel() {
    private val logger = Logger.withTag("BotEdit")

    /**
     * Texty, jak je bot měl. **Musí být stav**: [canSave] ho čte jako první a dokud je `null`,
     * vrátí `false` bez čtení čehokoli dalšího — z obyčejné proměnné by si lišta nezapsala
     * žádnou závislost a tlačítko Uložit by zůstalo vypnuté i po načtení a úpravě textu
     * (ověřeno na emulátoru).
     */
    private var original by mutableStateOf<OwnBotTexts?>(null)

    var name by mutableStateOf("")
    var about by mutableStateOf("")
    var description by mutableStateOf("")
    var placeholder by mutableStateOf("")

    var settings by mutableStateOf<OwnBotSettings?>(null)
        private set

    /** Příkazy bota; upravit je jde jen v BotFatherovi ([editCommandsUrl]). */
    var commands by mutableStateOf<List<OwnBotCommand>>(emptyList())
        private set
    var editCommandsUrl by mutableStateOf(BOT_FATHER_URL)
        private set

    /** Odkaz vede rovnou k úpravě příkazů (od serveru), ne jen do chatu s BotFatherem. */
    var editCommandsDirect by mutableStateOf(false)
        private set
    var loadFailed by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set

    /** Uloženo — obrazovka odchází. */
    var saved by mutableStateOf(false)
        private set
    var notice by mutableStateOf<UiText?>(null)
        private set

    /** Fotka bota; `null` = nemá. Živě z `updateUser`, takže po změně se nemusí číst znovu. */
    var photo by mutableStateOf<OwnBotPhoto?>(null)
        private set
    var photoBusy by mutableStateOf(false)
        private set

    /** Ukázky mini aplikace; `null` = bot mini aplikaci nemá (sekce se neukáže). */
    var previews by mutableStateOf<List<OwnBotPreview>?>(null)
        private set
    var previewsBusy by mutableStateOf(false)
        private set

    val canSave: Boolean
        get() {
            val before = original ?: return false
            return !saving && name.isNotBlank() &&
                (texts() != before || placeholder != settings?.inlinePlaceholder)
        }

    init {
        viewModelScope.launch {
            bots.ownBot(botUserId)
                .onSuccess { bot ->
                    original = bot.texts
                    name = bot.texts.name
                    about = bot.texts.about
                    description = bot.texts.description
                    placeholder = bot.settings.inlinePlaceholder
                    settings = bot.settings
                    commands = bot.commands
                    if (bot.hasMainWebApp) reloadPreviews()
                    editCommandsUrl = bot.editCommandsUrl
                    editCommandsDirect = bot.editCommandsDirect
                }
                .onFailure { failure ->
                    logger.w(failure) { "Bota $botUserId se nepodařilo načíst." }
                    loadFailed = true
                    notice = failure.userMessage(Res.string.bot_edit_load_failed)
                }
        }
        viewModelScope.launch { bots.ownBotPhoto(botUserId).collect { photo = it } }
        // Potvrzení od serveru i změna z jiného klienta (BotFather) přepíše přepínače.
        viewModelScope.launch { bots.ownBotSettings(botUserId).collect { fresh -> if (fresh != null) settings = fresh } }
    }

    fun toggle(change: OwnBotSetting) {
        val before = settings ?: return
        settings = before.with(change)
        viewModelScope.launch {
            bots.setBotSetting(botUserId, change).onFailure { failure ->
                logger.w(failure) { "Nastavení bota $botUserId se nepodařilo změnit: $change" }
                settings = before
                notice = failure.userMessage(Res.string.bot_edit_setting_failed)
            }
        }
    }

    fun save() {
        val before = original ?: return
        if (!canSave) return
        saving = true
        viewModelScope.launch {
            val after = texts()
            val result = bots.setBotTexts(botUserId, before, after).mapCatching {
                if (placeholder != settings?.inlinePlaceholder) {
                    bots.setBotSetting(botUserId, OwnBotSetting.InlinePlaceholder(placeholder.trim())).getOrThrow()
                }
            }
            result
                .onSuccess { saved = true }
                .onFailure { failure ->
                    logger.w(failure) { "Texty bota $botUserId se nepodařilo uložit." }
                    notice = failure.userMessage(Res.string.bot_edit_save_failed)
                }
            saving = false
        }
    }

    /** Z výběru příloh: první fotka nebo video jde do ořezu ([photoCrop]). */
    fun pickPhoto(attachments: List<OutgoingAttachment>) = photoAction {
        photoCrop.openOrNotice(attachments) { it.userMessage(Res.string.edit_chat_photo_failed) }?.let { notice = it }
    }

    /** Ořez na čtverec, jako u fotky skupiny: fotka se kreslí v kruhu a každý klient by ořízl jinak. */
    fun cropPhoto(region: CropRegion) = photoAction {
        photoCrop.cropAnd(region) { bots.setBotPhoto(botUserId, it.file).getOrThrow() }
            .onFailure { failed(it) }
    }

    /** Fotka z emoji ([EmojiPhotoSheet]) jde rovnou, bez ořezu — obrázek vyrobí server. */
    fun setEmojiPhoto(file: ProfilePhotoFile) = photoAction { bots.setBotPhoto(botUserId, file).onFailure { failed(it) } }

    fun deletePhoto() = photoAction { bots.setBotPhoto(botUserId, null).onFailure { failed(it) } }

    /**
     * Ukázky z výběru příloh: fotky a videa převedená do formátu příběhu (`addBotMediaPreview`
     * bere `inputStoryContent`), vyplněná na celou plochu jako v obchodě s aplikacemi. Server
     * dává novou ukázku na začátek, proto se přidávají odzadu — v řadě pak stojí v pořadí výběru.
     * První chyba přidávání zastaví; co prošlo, zůstane.
     */
    fun addPreview(attachments: List<OutgoingAttachment>) = previewAction {
        if (attachments.none { it is OutgoingAttachment.Photo || it is OutgoingAttachment.Video }) {
            notice = UiText(Res.string.edit_profile_not_photo)
            return@previewAction
        }
        for (picked in attachments.asReversed()) {
            val media = runCatching { storyMedia(picked) }.getOrElse { previewFailed(it); break } ?: continue
            if (bots.addBotPreview(botUserId, media).onFailure { previewFailed(it) }.isFailure) break
        }
        reloadPreviews()
    }

    /** `null` = příloha, která ukázkou být nemůže (soubor), nebo video tam, kde ho převést nejde. */
    private suspend fun storyMedia(picked: OutgoingAttachment): StoryMedia? = when (picked) {
        is OutgoingAttachment.Photo -> StoryMedia.Photo(storyPhoto.render(picked.path, fill = true))
        // Video převede jen platforma s kodérem; desktop ho nemá.
        is OutgoingAttachment.Video -> if (storyVideo.supported) {
            storyVideo.render(picked.path, fill = true).let { StoryMedia.Video(it.path, it.durationSeconds, it.hasAudio) }
        } else {
            notice = UiText(Res.string.bot_edit_preview_video_unsupported)
            null
        }
        else -> null
    }

    fun deletePreview(fileId: Int) = previewAction {
        bots.deleteBotPreview(botUserId, fileId).onSuccess { reloadPreviews() }.onFailure { previewFailed(it) }
    }

    private fun reloadPreviews() {
        viewModelScope.launch {
            bots.ownBotPreviews(botUserId)
                .onSuccess { previews = it }
                .onFailure { logger.w(it) { "Ukázky bota $botUserId se nepodařilo načíst." } }
        }
    }

    private fun previewAction(action: suspend () -> Unit) {
        previewsBusy = true
        viewModelScope.launch {
            action()
            previewsBusy = false
        }
    }

    private fun previewFailed(failure: Throwable) {
        logger.w(failure) { "Ukázku bota $botUserId se nepodařilo změnit." }
        notice = failure.userMessage(Res.string.bot_edit_preview_failed)
    }

    fun reportError(message: UiText) {
        notice = message
    }

    private fun photoAction(action: suspend () -> Unit) {
        photoBusy = true
        viewModelScope.launch {
            action()
            photoBusy = false
        }
    }

    private fun failed(failure: Throwable) {
        logger.w(failure) { "Fotku bota $botUserId se nepodařilo změnit." }
        notice = failure.userMessage(Res.string.edit_chat_photo_failed)
    }

    fun noticeShown() {
        notice = null
    }

    private fun texts() = OwnBotTexts(name.trim(), about.trim(), description.trim())
}
