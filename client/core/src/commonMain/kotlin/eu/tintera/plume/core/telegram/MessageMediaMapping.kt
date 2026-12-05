package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.DiceStickers
import dev.g000sha256.tdl.dto.DiceStickersRegular
import dev.g000sha256.tdl.dto.DiceStickersSlotMachine
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageAnimatedEmoji
import dev.g000sha256.tdl.dto.MessageAnimation
import dev.g000sha256.tdl.dto.MessageAudio
import dev.g000sha256.tdl.dto.MessageCall
import dev.g000sha256.tdl.dto.CallDiscardReason
import dev.g000sha256.tdl.dto.CallDiscardReasonDeclined
import dev.g000sha256.tdl.dto.CallDiscardReasonDisconnected
import dev.g000sha256.tdl.dto.CallDiscardReasonEmpty
import dev.g000sha256.tdl.dto.CallDiscardReasonHungUp
import dev.g000sha256.tdl.dto.CallDiscardReasonMissed
import dev.g000sha256.tdl.dto.CallDiscardReasonUpgradeToGroupCall
import dev.g000sha256.tdl.dto.MessageContact
import dev.g000sha256.tdl.dto.MessageContent
import dev.g000sha256.tdl.dto.MessageDice
import dev.g000sha256.tdl.dto.MessageDocument
import dev.g000sha256.tdl.dto.MessageGame
import dev.g000sha256.tdl.dto.MessageInvoice
import dev.g000sha256.tdl.dto.MessageLiveLocation
import dev.g000sha256.tdl.dto.MessageLocation
import dev.g000sha256.tdl.dto.MessagePaidMedia
import dev.g000sha256.tdl.dto.PaidMediaPreview
import dev.g000sha256.tdl.dto.PaidMediaVideo
import dev.g000sha256.tdl.dto.PaidMediaPhoto
import dev.g000sha256.tdl.dto.MessagePhoto
import dev.g000sha256.tdl.dto.MessageSenderUser
import dev.g000sha256.tdl.dto.MessageSelfDestructType
import dev.g000sha256.tdl.dto.MessageSelfDestructTypeImmediately
import dev.g000sha256.tdl.dto.MessageSelfDestructTypeTimer
import dev.g000sha256.tdl.dto.MessageStakeDice
import dev.g000sha256.tdl.dto.MessageSticker
import dev.g000sha256.tdl.dto.MessageStory
import dev.g000sha256.tdl.dto.MessageVenue
import dev.g000sha256.tdl.dto.MessageVideo
import dev.g000sha256.tdl.dto.MessageVideoNote
import dev.g000sha256.tdl.dto.MessageVoiceNote
import dev.g000sha256.tdl.dto.MessageGiveaway
import dev.g000sha256.tdl.dto.MessageGiveawayWinners
import dev.g000sha256.tdl.dto.MessageGift
import dev.g000sha256.tdl.dto.MessageUpgradedGift
import dev.g000sha256.tdl.dto.MessageRefundedUpgradedGift
import dev.g000sha256.tdl.dto.MessageGiftedPremium
import dev.g000sha256.tdl.dto.MessagePremiumGiftCode
import dev.g000sha256.tdl.dto.MessageGiftedStars
import dev.g000sha256.tdl.dto.MessageGiveawayPrizeStars
import dev.g000sha256.tdl.dto.MessageGiftedGrams
import dev.g000sha256.tdl.dto.MessageGroupCall
import dev.g000sha256.tdl.dto.StickerFormatTgs
import dev.g000sha256.tdl.dto.Thumbnail
import dev.g000sha256.tdl.dto.ThumbnailFormatMpeg4
import dev.g000sha256.tdl.dto.ThumbnailFormatTgs
import org.jetbrains.compose.resources.getString
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.content_audio
import eu.tintera.plume.resources.content_file

/**
 * Kostka (🎲, 🎯, 🎰 …).
 *
 * Hozená hodnota je součástí *animace*, kterou neumíme přehrát, takže se dopisuje číslem —
 * bez něj by ze zprávy zbylo jen „hodil jsem kostkou" bez výsledku. Nula znamená, že server
 * výsledek ještě neposlal; dorazí updatem.
 */
/**
 * Konec sdílení živé polohy v sekundách od epochy. `livePeriod` se počítá od ODESLÁNÍ zprávy,
 * ne od teď; `0x7FFFFFFF` je sdílení bez konce ([Long.MAX_VALUE]).
 */
internal fun liveLocationUntil(sentAt: Int, livePeriod: Int): Long =
    if (livePeriod == LIVE_FOREVER) Long.MAX_VALUE else sentAt.toLong() + livePeriod

/** `livePeriod` živé polohy sdílené bez konce. */
const val LIVE_FOREVER: Int = 0x7FFFFFFF

internal fun MessageDice.diceText(): String = if (value > 0) "$emoji $value" else emoji

/**
 * Animace hodu, nebo `null` — pak zůstává text „🎲 6“.
 *
 * S výsledkem se bere koncová animace (`finalState`), bez něj úvodní. Automat se skládá z pěti
 * vrstev a všechny musí být `.tgs`: bez kterékoli z nich by na obrázku chyběl válec, a hod by
 * ukazoval jiný výsledek, než jaký padl. Koncová animace bez výsledku (nebo výsledek bez ní)
 * nedává smysl, takže se na druhý stav nepadá — radši text.
 */
internal fun MessageDice.toDiceMedia(): MessageMedia.Dice? = diceMedia(
    initialState = initialState,
    finalState = finalState,
    emoji = emoji,
    value = value,
    successFrame = successAnimationFrameNumber,
)

/**
 * Kostka se sázkou (TDLib 15): tentýž hod jako [MessageDice.toDiceMedia], navíc vklad a výhra
 * v TON. Emoji nenese — hází se vždycky kostkou — a snímek oslavy server neposílá.
 */
internal fun MessageStakeDice.toDiceMedia(): MessageMedia.Dice? = diceMedia(
    initialState = initialState,
    finalState = finalState,
    emoji = STAKE_DICE_EMOJI,
    value = value,
    successFrame = 0,
)?.copy(
    stake = MessageMedia.DiceStake(stake = stakeGramAmount, prize = prizeGramAmount.takeIf { value > 0 && it >= 0 }),
)

/** Kostka se sázkou se hází vždycky kostkou; `MessageStakeDice` emoji nenese. */
internal const val STAKE_DICE_EMOJI = "🎲"

private fun diceMedia(
    initialState: DiceStickers?,
    finalState: DiceStickers?,
    emoji: String,
    value: Int,
    successFrame: Int,
): MessageMedia.Dice? {
    val stickers = (if (value > 0) finalState else initialState) ?: return null
    val layers = when (stickers) {
        is DiceStickersRegular -> listOf(stickers.sticker)
        is DiceStickersSlotMachine -> listOf(
            stickers.background,
            stickers.lever,
            stickers.leftReel,
            stickers.centerReel,
            stickers.rightReel,
        )
    }
    if (layers.any { it.format !is StickerFormatTgs }) return null
    return MessageMedia.Dice(
        emoji = emoji,
        value = value,
        layers = layers.map { it.sticker.id },
        successFrame = successFrame.takeIf { value > 0 } ?: 0,
    )
}

/** Náhled, který jde nakreslit jako obrázek — animovaný MPEG-4 Coil neotevře. */
internal fun Thumbnail?.picture(): Thumbnail? = this?.takeIf { it.format !is ThumbnailFormatMpeg4 }

internal fun MessageSelfDestructType.toSelfDestructType(): SelfDestructType = when (this) {
    is MessageSelfDestructTypeImmediately -> SelfDestructType.Immediately
    is MessageSelfDestructTypeTimer -> SelfDestructType.Timer(selfDestructTime)
}

/**
 * Placené médium v doménové podobě.
 *
 * **Zaplacené je obyčejná fotka nebo video** (`PaidMediaPhoto` / `PaidMediaVideo`), a tak se
 * i kreslí — i s prohlížečem a reakcemi. Nezaplacené (`PaidMediaPreview`) jsou jen náhledy
 * s cenou, všech položek (konverzace je kreslí mřížkou). Ze ZAPLACENÝCH víc položek se ukazuje
 * PRVNÍ: prohlížeč i reakce stojí na tom, že jedna zpráva je jedna fotka (alba jsou jinak víc
 * zpráv), a ověřit by to nešlo — zaplatit Plume neumí.
 */
internal fun MessagePaidMedia.toPaidMedia(hideSensitive: Boolean): MessageMedia? {
    val items = media.filterNotNull()
    val first = items.firstOrNull() ?: return null
    val locked = items.any { it !is PaidMediaPhoto && it !is PaidMediaVideo }
    if (!locked) {
        return when (first) {
            is PaidMediaPhoto -> first.photo.toMedia(hasSpoiler = hideSensitive, isSensitive = hideSensitive)
            is PaidMediaVideo -> first.video.toMedia(hasSpoiler = hideSensitive, isSensitive = hideSensitive)
            else -> null
        }
    }
    return MessageMedia.PaidMedia(
        starCount = starCount,
        previews = items.map { item ->
            val preview = item as? PaidMediaPreview
            MessageMedia.PaidPreview(
                width = preview?.width ?: 0,
                height = preview?.height ?: 0,
                durationSeconds = preview?.duration ?: 0,
                minithumbnail = preview?.minithumbnail?.toDomain(),
            )
        },
    )
}

/**
 * Příloha citované zprávy z JINÉHO chatu (`MessageReplyToMessage.content`) — jen kvůli náhledu
 * v citaci. Celý převod ([messageMedia]) stojí na `Message`, kterou odtud nemáme; náhled stačí
 * u druhů, které obrázek nesou. Citlivost cizího chatu nevíme, spoiler ano.
 */
internal fun MessageContent.replyMedia(): MessageMedia? = when (this) {
    is MessagePhoto -> photo.toMedia(hasSpoiler = hasSpoiler, isSensitive = false, isSecret = isSecret, selfDestructType = null)
    is MessageVideo -> video.toMedia(hasSpoiler = hasSpoiler, isSensitive = false, isSecret = isSecret, selfDestructType = null)
    is MessageAnimation -> animation.toMedia().copy(hasSpoiler = hasSpoiler)
    is MessageSticker -> sticker.toMedia()
    else -> null
}

/**
 * Uživatel za sdíleným kontaktem, jak ho zná TDLib: profilovka a jestli jde přidat do kontaktů
 * (je na Telegramu, není to bot ani vlastní účet a v adresáři ještě není).
 */
internal class SharedContactUser(val photoFileId: Int?, val canBeAdded: Boolean)

/**
 * Příloha zprávy, nebo `null` u čistě textové.
 *
 * [hideSensitive] skryje fotku, video i GIF za rozostření jako spoiler (viz [SensitiveContent]);
 * rozhoduje o tom volající, protože k tomu potřebuje volbu z TDLib.
 */
internal suspend fun Message.messageMedia(
    hideSensitive: Boolean = false,
    /** Uživatel sdíleného kontaktu (`MessageContact.userId`); `getUser` je na klientovi, ne tady. */
    contactUser: SharedContactUser? = null,
    /**
     * Jméno odesílatele podle id ve tvaru odesílatele zprávy (kladné uživatel, záporné chat) —
     * kanály soutěže a její výherci. Dohledává se na klientovi, ne tady.
     */
    senderName: suspend (Long) -> String? = { null },
    /**
     * Sdílený příběh podle autora a id (`getStory`); `null` = už není. Dotaz na server, proto
     * na klientovi a s keší — ostatní zprávy na něj nesáhnou.
     */
    story: suspend (posterChatId: Long, storyId: Int) -> dev.g000sha256.tdl.dto.Story? = { _, _ -> null },
): MessageMedia? = when (val content = this.content) {
    is MessagePhoto -> content.photo.toMedia(
        hasSpoiler = content.hasSpoiler || hideSensitive,
        isSensitive = hideSensitive,
        isSecret = content.isSecret,
        selfDestructType = selfDestructType?.toSelfDestructType(),
    )

    is MessageVideo -> content.toVideoMedia(hideSensitive, selfDestructType?.toSelfDestructType())

    is MessageAnimation -> content.animation.toMedia().copy(
        hasSpoiler = content.hasSpoiler || hideSensitive,
        isSensitive = hideSensitive,
    )

    is MessagePaidMedia -> content.toPaidMedia(hideSensitive)

    is MessageDocument -> content.document.toMedia(
        fileName = content.document.fileName.ifBlank { getString(Res.string.content_file) },
    ).copy(isSensitive = hideSensitive)

    is MessageAudio -> content.audio.toMedia(fallbackName = getString(Res.string.content_audio))
    is MessageVoiceNote -> content.voiceNote.toMedia(isListened = content.isListened)
    is MessageSticker -> content.sticker.toMedia().copy(isSensitive = hideSensitive)

    // O textu a příloze rozhoduje jedna funkce, `animationFileId` — obě větve se nesmí rozejít.
    is MessageAnimatedEmoji -> content.animationFileId()?.let { fileId ->
        MessageMedia.AnimatedEmoji(animationFileId = fileId, emoji = content.emoji)
    }

    is MessageDice -> content.toDiceMedia()
    is MessageStakeDice -> content.toDiceMedia()

    is MessageVideoNote -> MessageMedia.VideoNote(
        fileId = content.videoNote.video.id,
        thumbnailFileId = content.videoNote.thumbnail.picture()?.file?.id,
        durationSeconds = content.videoNote.duration,
        sizeBytes = content.videoNote.video.expectedSize,
        isViewed = content.isViewed,
        minithumbnail = content.videoNote.minithumbnail?.toDomain(),
        transcript = content.videoNote.speechRecognitionResult?.toTranscript(),
    )

    is MessageGame -> MessageMedia.Product(
        kind = ProductKind.Game,
        title = content.game.title,
        description = content.game.description,
        photo = content.game.photo.toMedia(),
        price = null,
    )

    is MessageLocation -> MessageMedia.Location(content.location.latitude, content.location.longitude)
    is MessageVenue -> MessageMedia.Location(
        latitude = content.venue.location.latitude,
        longitude = content.venue.location.longitude,
        title = content.venue.title.ifBlank { null },
        address = content.venue.address.ifBlank { null },
    )
    is MessageLiveLocation -> content.toLocationMedia(sentAt = date, canSetProximityAlert = canSetProximityAlert())

    is MessageCall -> MessageMedia.Call(
        outcome = content.outcome(isOutgoing),
        isVideo = content.isVideo,
        durationSeconds = content.duration,
    )

    // Skupinový hovor mimo chat (TDLib 15, i v soukromém chatu). Dřív bublina se slovem
    // „Skupinový hovor" — bez směru, zmeškání a délky, které má hovor ve dvou.
    is MessageGroupCall -> MessageMedia.Call(
        outcome = content.outcome(isOutgoing),
        isVideo = content.isVideo,
        durationSeconds = content.duration,
        isGroup = true,
        isActive = content.isActive,
    )

    is MessageContact -> MessageMedia.Contact(
        name = "${content.contact.firstName} ${content.contact.lastName}".trim(),
        phone = contactPhone(content.contact.phoneNumber),
        userId = content.contact.userId.takeIf { it != 0L },
        photoFileId = contactUser?.photoFileId,
        // Soukromý chat má id uživatele (Uložené zprávy id vlastního účtu).
        isThisChat = content.contact.userId != 0L && content.contact.userId == chatId,
        canAddToContacts = contactUser?.canBeAdded == true,
    )

    is MessageGiveaway -> content.toMedia(senderName)
    is MessageGiveawayWinners -> content.toMedia(senderName)
    is MessageGift -> content.toMedia(senderName)
    is MessageUpgradedGift -> content.toMedia(senderName)
    is MessageRefundedUpgradedGift -> content.toMedia(senderName)
    is MessageGiftedPremium -> content.toMedia(senderName)
    is MessagePremiumGiftCode -> content.toMedia(senderName)
    is MessageGiftedStars -> content.toMedia(senderName)
    is MessageGiveawayPrizeStars -> content.toMedia(senderName)
    is MessageGiftedGrams -> content.toMedia(senderName)
    is MessageStory -> content.toMedia(story(content.storyPosterChatId, content.storyId), senderName)

    is MessageInvoice -> MessageMedia.Product(
        kind = ProductKind.Invoice,
        title = content.productInfo.title,
        description = content.productInfo.description.text,
        photo = content.productInfo.photo?.toMedia(),
        price = Price(amount = content.totalAmount, currency = content.currency),
        isTest = content.isTest,
        isPaid = content.receiptMessageId != 0L,
    )

    else -> null
}

/** Video zprávy: [MessageVideo] k tomu, co nese samo video, přidá začátek, kvality a náhledový pás. */
private fun MessageVideo.toVideoMedia(hideSensitive: Boolean, selfDestructType: SelfDestructType?): MessageMedia.Video =
    video.toMedia(
        hasSpoiler = hasSpoiler || hideSensitive,
        isSensitive = hideSensitive,
        isSecret = isSecret,
        selfDestructType = selfDestructType,
    ).copy(
        startSeconds = startTimestamp,
        alternatives = alternativeVideos.toQualities(),
        // Server jich posílá víc velikostí; větší dlaždice je ostřejší a pořád jde o jeden JPEG.
        storyboard = storyboards.maxByOrNull { it.width }?.let { board ->
            VideoStoryboard(
                imageFileId = board.storyboardFile.id,
                mapFileId = board.mapFile.id,
                tileWidth = board.width,
                tileHeight = board.height,
            )
        },
    )

/** Živá poloha; okruh upozornění na blízkost jen tam, kde ho jde nastavit ([canSetProximityAlert]). */
private fun MessageLiveLocation.toLocationMedia(sentAt: Int, canSetProximityAlert: Boolean): MessageMedia.Location =
    MessageMedia.Location(
        latitude = location.location.latitude,
        longitude = location.location.longitude,
        liveUntil = liveLocationUntil(sentAt = sentAt, livePeriod = location.livePeriod),
        heading = location.heading.takeIf { it in 1..360 } ?: 0,
        proximityAlertRadius = location.proximityAlertRadius.takeIf { canSetProximityAlert },
    )

/**
 * Jak hovor dopadl z pohledu uživatele. [isOutgoing] je z TDLib, ne přepsaný jako u Uložených
 * zpráv — hovor sám se sebou neexistuje, takže tam nic nepřepisujeme.
 */
internal fun MessageCall.outcome(isOutgoing: Boolean): CallOutcome =
    callOutcome(isOutgoing = isOutgoing, end = discardReason.toCallEnd())

/** `wasMissed` u skupinového hovoru je „nevzal ani odmítl" — z pohledu volajícího totéž. */
internal fun MessageGroupCall.outcome(isOutgoing: Boolean): CallOutcome =
    callOutcome(isOutgoing = isOutgoing, end = if (wasMissed) CallEnd.Missed else CallEnd.HungUp)

private fun CallDiscardReason.toCallEnd(): CallEnd = when (this) {
    is CallDiscardReasonMissed -> CallEnd.Missed
    is CallDiscardReasonDeclined -> CallEnd.Declined
    is CallDiscardReasonDisconnected -> CallEnd.Disconnected
    is CallDiscardReasonHungUp -> CallEnd.HungUp
    // Hovor přešel do skupinového — mluvilo se, jen jinde.
    is CallDiscardReasonUpgradeToGroupCall -> CallEnd.HungUp
    is CallDiscardReasonEmpty -> CallEnd.Unknown
}

/**
 * Samolepka na to, co se dá vykreslit.
 *
 * Coil umí `.webp`; `.tgs` je gzipovaná Lottie animace a `.webm` video — ani jedno se nedá poslat
 * do obrázkové knihovny. U nich zbývá statický náhled, který TDLib k samolepce dává, takže
 * z animované samolepky je aspoň nehybný obrázek místo slova „Samolepka".
 *
 * Náhled se bere jen v rastrovém formátu: `ThumbnailFormatTgs` a `Mpeg4` mají tentýž problém
 * jako samotná samolepka, takže by se jen přeneslo o úroveň níž.
 */
/**
 * Smí si odesílatel u téhle živé polohy nastavit upozornění na blízkost? Jen u vlastní zprávy
 * (poloměr cizí polohy TDLib neposílá) a ne v kanálu ani v Uložených zprávách — tam ho TDLib
 * nepovolí („Can't be enabled in direct messages chats, channels and Saved Messages").
 * Uložené zprávy se poznají tak, že chat je vlastní účet odesílatele.
 */
internal fun Message.canSetProximityAlert(): Boolean =
    isOutgoing && !isChannelPost && (senderId as? MessageSenderUser)?.userId != chatId

/**
 * Animace emoji, pokud je v přehratelném formátu.
 *
 * Společné rozhodnutí pro `captionBody()` i `messageMedia()`: kdyby každá větev rozhodovala sama,
 * mohla by zpráva skončit bez textu i bez přílohy, nebo s obojím.
 */
internal fun MessageAnimatedEmoji.animationFileId(): Int? =
    animatedEmoji.sticker?.takeIf { it.format is StickerFormatTgs }?.sticker?.id

/**
 * Číslo kontaktu, jak se ukazuje: s „+" na začátku. TDLib ho posílá, jak ho odesílatel uložil —
 * mezinárodní bez plusu („420777…"), s plusem, nebo místní s mezerami. Plus se doplní jen
 * číslu ze samých číslic; cokoli jiného zůstane, jak přišlo, protože nevíme, jak ho číst.
 */
internal fun contactPhone(raw: String): String {
    val trimmed = raw.trim()
    return if (trimmed.isNotEmpty() && trimmed.all { it.isDigit() }) "+$trimmed" else trimmed
}
