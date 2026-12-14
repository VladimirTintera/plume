package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.LinkPreviewTypeBotInvite
import dev.g000sha256.tdl.dto.LinkPreview as TdlLinkPreview
import dev.g000sha256.tdl.dto.LinkPreviewTypeArticle
import dev.g000sha256.tdl.dto.LinkPreviewTypeEmbeddedAnimationPlayer
import dev.g000sha256.tdl.dto.LinkPreviewTypeEmbeddedVideoPlayer
import dev.g000sha256.tdl.dto.LinkPreviewTypePhoto
import dev.g000sha256.tdl.dto.LinkPreviewTypeVideo
import dev.g000sha256.tdl.dto.LinkPreviewType
import dev.g000sha256.tdl.dto.LinkPreviewTypeApp
import dev.g000sha256.tdl.dto.LinkPreviewTypeChannelBoost
import dev.g000sha256.tdl.dto.LinkPreviewTypeChat
import dev.g000sha256.tdl.dto.LinkPreviewTypeLiveStory
import dev.g000sha256.tdl.dto.LinkPreviewTypeMessage
import dev.g000sha256.tdl.dto.LinkPreviewTypeSticker
import dev.g000sha256.tdl.dto.LinkPreviewTypeStickerSet
import dev.g000sha256.tdl.dto.LinkPreviewTypeStory
import dev.g000sha256.tdl.dto.LinkPreviewTypeSupergroupBoost
import dev.g000sha256.tdl.dto.LinkPreviewTypeUser
import dev.g000sha256.tdl.dto.LinkPreviewTypeWebApp
import dev.g000sha256.tdl.dto.LinkPreviewTypeAlbum
import dev.g000sha256.tdl.dto.LinkPreviewTypeAnimation
import dev.g000sha256.tdl.dto.LinkPreviewTypeDocument
import dev.g000sha256.tdl.dto.LinkPreviewAlbumMediaPhoto
import dev.g000sha256.tdl.dto.LinkPreviewAlbumMediaVideo
import dev.g000sha256.tdl.dto.InviteLinkChatTypeChannel
import dev.g000sha256.tdl.dto.ChatPhoto as TdlChatPhoto
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageText
import dev.g000sha256.tdl.dto.Photo
import dev.g000sha256.tdl.dto.PhotoSize
import dev.g000sha256.tdl.dto.Thumbnail
import dev.g000sha256.tdl.dto.ThumbnailFormatJpeg
import dev.g000sha256.tdl.dto.ThumbnailFormatPng
import dev.g000sha256.tdl.dto.ThumbnailFormatWebp

/**
 * Náhled odkazu, nebo `null`.
 *
 * Obrázek se bere jen z druhů, které nějaký nesou jako fotku: článek, fotka, obal videa, náhled
 * vloženého přehrávače. Ostatní (samolepka, hlasovka, chat, dárek…) mají jiné soubory, které
 * neumíme vykreslit; náhled u nich zůstane textový. Zcela prázdný náhled se zahodí — rámeček
 * bez obsahu by vypadal jako chyba načítání.
 */
internal fun Message.linkPreview(hideSensitive: Boolean = false): LinkPreview? =
    (content as? MessageText)?.linkPreview?.toDomain()?.let { preview ->
        // Obrázek citlivé zprávy se skrývá jako fotka se spoilerem — jinak by ho náhled odkazu
        // ukázal ostrý, zatímco stejná fotka poslaná přímo je rozostřená.
        if (hideSensitive) preview.copy(photo = preview.photo?.copy(hasSpoiler = true, isSensitive = true)) else preview
    }

/**
 * Náhled od TDLib v doménové podobě. Společné pro přijatou zprávu i náhled při psaní
 * (`getLinkPreview`), aby obojí vypadalo stejně a prázdný náhled se zahodil na jednom místě.
 */
internal fun TdlLinkPreview.toDomain(): LinkPreview? {
    val preview = this

    val photo = preview.type.previewPhoto()
    val stickers = when (val type = preview.type) {
        is LinkPreviewTypeStickerSet -> type.stickers.filterNotNull().take(LINK_PREVIEW_STICKERS).map { it.toMedia() }
        is LinkPreviewTypeSticker -> listOf(type.sticker.toMedia())
        else -> emptyList()
    }
    val target = preview.type.target()

    val result = LinkPreview(
        url = preview.url,
        siteName = previewText(preview.siteName),
        title = previewText(preview.title),
        // Album popis nemívá, jen text alba (`caption`) — ten se ukáže místo něj.
        description = previewText(preview.description.text) ?: (preview.type as? LinkPreviewTypeAlbum)?.caption?.let(::previewText),
        photo = photo,
        largePhoto = preview.showLargeMedia,
        showAboveText = preview.showAboveText,
        canChangeSize = preview.hasLargeMedia,
        isVideo = preview.type is LinkPreviewTypeVideo || preview.type is LinkPreviewTypeEmbeddedVideoPlayer,
        instantView = preview.instantViewVersion > 0,
        target = target,
        stickers = stickers,
    )
    if (result.siteName == null && result.title == null && result.description == null && photo == null &&
        stickers.isEmpty()
    ) {
        return null
    }
    return result
}

/**
 * Obrázek náhledu: fotka stránky (článek, fotka, obal videa, vložený přehrávač), u odkazu na
 * Telegram profilovka chatu nebo obrázek mini aplikace. Profilovka nese tytéž `PhotoSize` jako
 * fotka ([photoMedia]).
 */
internal fun LinkPreviewType.previewPhoto(): MessageMedia.Photo? = when (this) {
    is LinkPreviewTypeArticle -> photo?.toMedia()
    is LinkPreviewTypePhoto -> photo?.toMedia()
    // Bez obalu aspoň náhled videa (snímek, který server k videu má).
    is LinkPreviewTypeVideo -> cover?.toMedia() ?: video.thumbnail?.toPreviewPhoto(video.minithumbnail)
    // GIF, soubor a album (odkaz na zprávu s médiem, přímý odkaz na soubor): náhled, který k nim
    // server posílá. GIF zůstane stát — animace by běžela v každé zprávě s odkazem.
    is LinkPreviewTypeAnimation -> animation.thumbnail?.toPreviewPhoto(animation.minithumbnail)
    is LinkPreviewTypeDocument -> document.thumbnail?.toPreviewPhoto(document.minithumbnail)
    is LinkPreviewTypeAlbum -> media.filterNotNull().firstNotNullOfOrNull { item ->
        when (item) {
            is LinkPreviewAlbumMediaPhoto -> item.photo.toMedia()
            is LinkPreviewAlbumMediaVideo -> item.video.thumbnail?.toPreviewPhoto(item.video.minithumbnail)
        }
    }
    is LinkPreviewTypeEmbeddedVideoPlayer -> thumbnail?.toMedia()
    is LinkPreviewTypeEmbeddedAnimationPlayer -> thumbnail?.toMedia()
    is LinkPreviewTypeChat -> photo?.toMedia()
    is LinkPreviewTypeUser -> photo?.toMedia()
    is LinkPreviewTypeChannelBoost -> photo?.toMedia()
    is LinkPreviewTypeSupergroupBoost -> photo?.toMedia()
    is LinkPreviewTypeWebApp -> photo?.toMedia()
    is LinkPreviewTypeApp -> photo?.toMedia()
    else -> null
}

/**
 * Náhled souboru (`Thumbnail`) jako obrázek náhledu odkazu. Jen rastrový — JPEG, WebP a PNG;
 * GIF a MPEG4 náhled (u animací bývá) Coil v kartě nekreslí, takže pak obrázek žádný.
 */
internal fun Thumbnail.toPreviewPhoto(minithumbnail: dev.g000sha256.tdl.dto.Minithumbnail?): MessageMedia.Photo? {
    val raster = format is ThumbnailFormatJpeg || format is ThumbnailFormatWebp || format is ThumbnailFormatPng
    if (!raster || width <= 0 || height <= 0) return null
    return MessageMedia.Photo(
        fileId = file.id,
        thumbnailFileId = null,
        fullFileId = file.id,
        width = width,
        height = height,
        minithumbnail = minithumbnail?.toDomain(),
    )
}

private fun TdlChatPhoto.toMedia(): MessageMedia.Photo? = photoMedia(sizes = sizes.filterNotNull(), minithumbnail = minithumbnail)

/** Kam vede odkaz na Telegram; `null` u běžné stránky a u druhů, ke kterým nemáme co říct. */
internal fun LinkPreviewType.target(): LinkPreviewTarget? = when (this) {
    is LinkPreviewTypeChat -> if (type is InviteLinkChatTypeChannel) LinkPreviewTarget.Channel else LinkPreviewTarget.Group
    is LinkPreviewTypeUser -> if (isBot) LinkPreviewTarget.Bot else LinkPreviewTarget.User
    is LinkPreviewTypeChannelBoost, is LinkPreviewTypeSupergroupBoost -> LinkPreviewTarget.Boost
    is LinkPreviewTypeStickerSet, is LinkPreviewTypeSticker -> LinkPreviewTarget.Stickers
    is LinkPreviewTypeWebApp, is LinkPreviewTypeApp -> LinkPreviewTarget.App
    is LinkPreviewTypeMessage -> LinkPreviewTarget.Message
    is LinkPreviewTypeStory, is LinkPreviewTypeLiveStory -> LinkPreviewTarget.Story
    is LinkPreviewTypeBotInvite -> LinkPreviewTarget.BotInvite
    else -> null
}

/**
 * Text náhledu odkazu, nebo `null`, když nic neříká.
 *
 * **Server posílá u některých odkazů titulek doslova jako řetězec „null"** (třeba
 * `share.google/…` — stránka zřejmě do `og:title` vypsala prázdnou hodnotu z JavaScriptu).
 * `ifBlank` ho nechytí a v bublině i v záložce Odkazy pak stálo „null". Slovo samo o sobě
 * není nic, co by uživateli něco řeklo, takže se zahazuje jako prázdný text.
 */
internal fun previewText(raw: String): String? =
    raw.trim().takeUnless { it.isEmpty() || it.equals("null", ignoreCase = true) }
