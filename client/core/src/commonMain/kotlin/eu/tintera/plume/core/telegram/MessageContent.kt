package eu.tintera.plume.core.telegram

import eu.tintera.plume.core.ui.orText
import eu.tintera.plume.core.ui.UiText
import dev.g000sha256.tdl.dto.PushMessageContentBasicGroupChatCreate
import dev.g000sha256.tdl.dto.PushMessageContentChatChangeTitle
import dev.g000sha256.tdl.dto.PushMessageContentChatChangePhoto
import dev.g000sha256.tdl.dto.PushMessageContentChatAddMembers
import dev.g000sha256.tdl.dto.PushMessageContentChatDeleteMember
import dev.g000sha256.tdl.dto.PushMessageContentChatJoinByLink
import dev.g000sha256.tdl.dto.PushMessageContentChatJoinByRequest
import dev.g000sha256.tdl.dto.PushMessageContentChatSetBackground
import dev.g000sha256.tdl.dto.PushMessageContentChatSetTheme
import dev.g000sha256.tdl.dto.PushMessageContentChecklistTasksAdded
import dev.g000sha256.tdl.dto.PushMessageContentChecklistTasksDone
import dev.g000sha256.tdl.dto.PushMessageContentContactRegistered
import dev.g000sha256.tdl.dto.PushMessageContentInviteVideoChatParticipants
import dev.g000sha256.tdl.dto.PushMessageContentMessageForwards
import dev.g000sha256.tdl.dto.PushMessageContentPollOptionAdded
import dev.g000sha256.tdl.dto.PushMessageContentProximityAlertTriggered
import dev.g000sha256.tdl.dto.PushMessageContentRecurringPayment
import dev.g000sha256.tdl.dto.PushMessageContentScreenshotTaken
import dev.g000sha256.tdl.dto.PushMessageContentSuggestProfilePhoto
import dev.g000sha256.tdl.dto.PushMessageContentSuggestBirthdate
import dev.g000sha256.tdl.dto.PushMessageContentVideoChatStarted
import dev.g000sha256.tdl.dto.PushMessageContentVideoChatEnded
import eu.tintera.plume.resources.push_group_created
import eu.tintera.plume.resources.push_title_changed
import eu.tintera.plume.resources.push_photo_changed
import eu.tintera.plume.resources.push_member_returned
import eu.tintera.plume.resources.push_added_you
import eu.tintera.plume.resources.push_member_added
import eu.tintera.plume.resources.push_member_left
import eu.tintera.plume.resources.push_removed_you
import eu.tintera.plume.resources.push_member_removed
import eu.tintera.plume.resources.push_joined_by_link
import eu.tintera.plume.resources.push_joined_by_request
import eu.tintera.plume.resources.push_contact_joined
import eu.tintera.plume.resources.push_video_chat_invited_you
import eu.tintera.plume.resources.push_forwarded_messages
import eu.tintera.plume.resources.push_recurring_payment
import eu.tintera.plume.resources.push_screenshot
import eu.tintera.plume.resources.push_game_score
import eu.tintera.plume.resources.service_background_changed
import eu.tintera.plume.resources.service_theme_reset
import eu.tintera.plume.resources.service_theme_changed
import eu.tintera.plume.resources.service_checklist_tasks_added
import eu.tintera.plume.resources.service_checklist_tasks_done
import eu.tintera.plume.resources.service_video_chat_invite
import eu.tintera.plume.resources.service_poll_option_added_named
import eu.tintera.plume.resources.service_poll_option_added
import eu.tintera.plume.resources.service_nearby
import eu.tintera.plume.resources.service_video_chat_started
import eu.tintera.plume.resources.service_video_chat_ended
import eu.tintera.plume.core.ui.grouped
import eu.tintera.plume.core.ui.distanceUiText
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageAnimatedEmoji
import dev.g000sha256.tdl.dto.MessageAnimation
import dev.g000sha256.tdl.dto.Audio
import dev.g000sha256.tdl.dto.MessageAudio
import dev.g000sha256.tdl.dto.MessageCall
import dev.g000sha256.tdl.dto.MessageChecklist
import dev.g000sha256.tdl.dto.MessageContact
import dev.g000sha256.tdl.dto.MessageContent
import dev.g000sha256.tdl.dto.MessageDice
import dev.g000sha256.tdl.dto.MessageDocument
import dev.g000sha256.tdl.dto.MessageGame
import dev.g000sha256.tdl.dto.MessageInvoice
import dev.g000sha256.tdl.dto.MessageLiveLocation
import dev.g000sha256.tdl.dto.MessageLocation
import dev.g000sha256.tdl.dto.MessagePaidMedia
import dev.g000sha256.tdl.dto.MessagePhoto
import dev.g000sha256.tdl.dto.MessagePoll
import dev.g000sha256.tdl.dto.MessageStakeDice
import dev.g000sha256.tdl.dto.MessageSticker
import dev.g000sha256.tdl.dto.MessageStory
import dev.g000sha256.tdl.dto.MessageText
import dev.g000sha256.tdl.dto.MessageTonConnectRequest
import dev.g000sha256.tdl.dto.MessageTonWalletTransfer
import dev.g000sha256.tdl.dto.MessageUnsupported
import dev.g000sha256.tdl.dto.MessageVenue
import dev.g000sha256.tdl.dto.MessageVideo
import dev.g000sha256.tdl.dto.MessageVideoNote
import dev.g000sha256.tdl.dto.MessageVoiceNote
import dev.g000sha256.tdl.dto.MessageWidget
import dev.g000sha256.tdl.dto.MessageGiveaway
import dev.g000sha256.tdl.dto.MessageGiveawayWinners
import dev.g000sha256.tdl.dto.MessageGroupCall
import dev.g000sha256.tdl.dto.MessageRichMessage
import dev.g000sha256.tdl.dto.PageBlock
import dev.g000sha256.tdl.dto.PageBlockHeader
import dev.g000sha256.tdl.dto.PageBlockKicker
import dev.g000sha256.tdl.dto.PageBlockParagraph
import dev.g000sha256.tdl.dto.PageBlockSectionHeading
import dev.g000sha256.tdl.dto.PageBlockSubheader
import dev.g000sha256.tdl.dto.PageBlockSubtitle
import dev.g000sha256.tdl.dto.PageBlockTitle
import dev.g000sha256.tdl.dto.PushMessageContentGift
import dev.g000sha256.tdl.dto.PushMessageContentGiveaway
import dev.g000sha256.tdl.dto.PushMessageContentMediaAlbum
import dev.g000sha256.tdl.dto.PushMessageContentPremiumGiftCode
import dev.g000sha256.tdl.dto.PushMessageContentUpgradedGift
import dev.g000sha256.tdl.dto.RichText
import dev.g000sha256.tdl.dto.RichTextAnchorLink
import dev.g000sha256.tdl.dto.RichTextBankCardNumber
import dev.g000sha256.tdl.dto.RichTextBold
import dev.g000sha256.tdl.dto.RichTextBotCommand
import dev.g000sha256.tdl.dto.RichTextCashtag
import dev.g000sha256.tdl.dto.RichTextCustomEmoji
import dev.g000sha256.tdl.dto.RichTextDateTime
import dev.g000sha256.tdl.dto.RichTextDiff
import dev.g000sha256.tdl.dto.RichTextEmailAddress
import dev.g000sha256.tdl.dto.RichTextFixed
import dev.g000sha256.tdl.dto.RichTextHashtag
import dev.g000sha256.tdl.dto.RichTextItalic
import dev.g000sha256.tdl.dto.RichTextMarked
import dev.g000sha256.tdl.dto.RichTextMention
import dev.g000sha256.tdl.dto.RichTextMentionName
import dev.g000sha256.tdl.dto.RichTextPhoneNumber
import dev.g000sha256.tdl.dto.RichTextPlain
import dev.g000sha256.tdl.dto.RichTextReference
import dev.g000sha256.tdl.dto.RichTextReferenceLink
import dev.g000sha256.tdl.dto.RichTextStrikethrough
import dev.g000sha256.tdl.dto.RichTextSubscript
import dev.g000sha256.tdl.dto.RichTextSuperscript
import dev.g000sha256.tdl.dto.RichTextTonAddress
import dev.g000sha256.tdl.dto.RichTextUnderline
import dev.g000sha256.tdl.dto.RichTextUrl
import dev.g000sha256.tdl.dto.RichTexts
import dev.g000sha256.tdl.dto.PushMessageContent
import dev.g000sha256.tdl.dto.PushMessageContentAnimation
import dev.g000sha256.tdl.dto.PushMessageContentAudio
import dev.g000sha256.tdl.dto.PushMessageContentChecklist
import dev.g000sha256.tdl.dto.PushMessageContentContact
import dev.g000sha256.tdl.dto.PushMessageContentDocument
import dev.g000sha256.tdl.dto.PushMessageContentGame
import dev.g000sha256.tdl.dto.PushMessageContentGameScore
import dev.g000sha256.tdl.dto.PushMessageContentHidden
import dev.g000sha256.tdl.dto.PushMessageContentInvoice
import dev.g000sha256.tdl.dto.PushMessageContentLocation
import dev.g000sha256.tdl.dto.PushMessageContentPaidMedia
import dev.g000sha256.tdl.dto.PushMessageContentPhoto
import dev.g000sha256.tdl.dto.PushMessageContentPoll
import dev.g000sha256.tdl.dto.PushMessageContentSticker
import dev.g000sha256.tdl.dto.PushMessageContentStory
import dev.g000sha256.tdl.dto.PushMessageContentText
import dev.g000sha256.tdl.dto.PushMessageContentTonConnectRequest
import dev.g000sha256.tdl.dto.PushMessageContentTonWalletTransfer
import dev.g000sha256.tdl.dto.PushMessageContentVideo
import dev.g000sha256.tdl.dto.PushMessageContentVideoNote
import dev.g000sha256.tdl.dto.PushMessageContentVoiceNote
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.content_album
import eu.tintera.plume.resources.content_audio
import eu.tintera.plume.resources.content_gift
import eu.tintera.plume.resources.content_giveaway
import eu.tintera.plume.resources.content_giveaway_winners
import eu.tintera.plume.resources.content_rich_message
import eu.tintera.plume.resources.content_stake_dice
import eu.tintera.plume.resources.content_suggested_birthdate
import eu.tintera.plume.resources.content_suggested_photo
import eu.tintera.plume.resources.content_ton_connect_request
import eu.tintera.plume.resources.content_ton_connect_request_named
import eu.tintera.plume.resources.content_ton_received
import eu.tintera.plume.resources.content_ton_received_comment
import eu.tintera.plume.resources.content_ton_sent
import eu.tintera.plume.resources.content_ton_sent_comment
import eu.tintera.plume.resources.ton_amount
import eu.tintera.plume.resources.content_checklist
import eu.tintera.plume.resources.content_contact
import eu.tintera.plume.resources.content_file
import eu.tintera.plume.resources.content_game
import eu.tintera.plume.resources.content_gif
import eu.tintera.plume.resources.content_invoice
import eu.tintera.plume.resources.content_live_location
import eu.tintera.plume.resources.content_location
import eu.tintera.plume.resources.content_paid
import eu.tintera.plume.resources.content_poll
import eu.tintera.plume.resources.content_story
import eu.tintera.plume.resources.content_widget
import eu.tintera.plume.resources.content_unsupported
import eu.tintera.plume.resources.content_venue
import eu.tintera.plume.resources.content_video_note
import eu.tintera.plume.resources.conversation_voice_message
import eu.tintera.plume.resources.media_photo
import eu.tintera.plume.resources.media_self_destruct_photo
import eu.tintera.plume.resources.media_self_destruct_video
import eu.tintera.plume.resources.media_sticker
import eu.tintera.plume.resources.media_video
import eu.tintera.plume.resources.notification_new_message
import eu.tintera.plume.resources.notification_pinned
import eu.tintera.plume.resources.service_message_pinned
import co.touchlab.kermit.Logger
import kotlin.concurrent.Volatile
import kotlin.math.abs

/**
 * Textová podoba obsahu zprávy pro **náhled v seznamu chatů**.
 *
 * V seznamu není kam kreslit obrázek, takže i fotka musí mít slovní podobu. Text se bere doslova,
 * u médií se použije popisek, a když ho zpráva nemá, název typu — prázdný řádek u fotky vypadá
 * jako chyba načítání.
 */
internal fun Message.previewText(): UiText =
    previewTextOrNull() ?: UiText(Res.string.content_unsupported)

/**
 * Text zprávy pro **notifikaci**: totéž co [previewText], jen typ, který neumíme popsat, dostane
 * „Nová zpráva". Věta „tenhle typ zprávy zatím neumíme zobrazit" patří do aplikace, kde stojí na
 * místě zprávy; na liště vypadá jako chybové hlášení místo zprávy.
 */
internal fun Message.notificationText(): UiText =
    previewTextOrNull() ?: UiText(Res.string.notification_new_message)

// Omezená zpráva má místo obsahu důvod — i v náhledu a v notifikaci, jinak by tam obsah prosákl.
private fun Message.previewTextOrNull(): UiText? =
    restrictionText?.let(UiText::Raw) ?: content.previewTextOrNull(
        isOutgoing = isOutgoing,
        isChannelPost = isChannelPost,
        selfDestructs = selfDestructType != null,
    )

/** Entity náhledu v seznamu chatů; omezená zpráva má místo obsahu důvod, a ten entity nenese. */
internal fun Message.previewEntities(): List<MessageEntity> =
    if (restrictionText != null) emptyList() else content.previewEntities(selfDestructs = selfDestructType != null)

/**
 * Slovní podoba obsahu, i bez celé zprávy — odpověď na zprávu z jiného chatu nese jen obsah
 * citované zprávy, ne zprávu samotnou. [isOutgoing] je směr zprávy, které obsah patří (podle
 * něj se jmenuje zpráva o hovoru); u citace z jiného chatu ho neznáme a je `false`.
 * [isChannelPost] je `Message.isChannelPost` téže zprávy (kanál, nebo skupina, viz [serviceText]).
 * [selfDestructs] = mizející médium (`Message.selfDestructType`); citace ho nezná a je `false`.
 */
internal fun MessageContent.previewTextOrNull(
    isOutgoing: Boolean,
    isChannelPost: Boolean,
    selfDestructs: Boolean = false,
): UiText? = when (val content = this) {
    is MessageText -> UiText.Raw(content.text.text)
    // Mizející médium jménem, ne „Fotka": v seznamu ani v notifikaci by se nepoznalo, že se
    // otevře jen jednou. Popisek k mizejícímu obsahu patří, takže se do náhledu nedává.
    is MessagePhoto -> if (selfDestructs) {
        UiText(Res.string.media_self_destruct_photo)
    } else {
        content.caption.text.orText(Res.string.media_photo)
    }
    is MessageVideo -> if (selfDestructs) {
        UiText(Res.string.media_self_destruct_video)
    } else {
        content.caption.text.orText(Res.string.media_video)
    }
    is MessageAnimation -> content.caption.text.orText(Res.string.content_gif)
    is MessageDocument -> content.caption.text.orText(Res.string.content_file)
    // Skladba se v náhledu pozná jménem — „Audio" u každé by v seznamu nic neřeklo.
    is MessageAudio -> content.caption.text.ifBlank {
        listOf(content.audio.performer, content.audio.title).filter { it.isNotBlank() }.joinToString(" – ")
    }.orText(Res.string.content_audio)
    is MessageVoiceNote -> content.caption.text.orText(Res.string.conversation_voice_message)
    is MessageSticker -> content.sticker.emoji.orText(Res.string.media_sticker)
    is MessageAnimatedEmoji -> UiText.Raw(content.emoji)
    is MessageDice -> UiText.Raw(content.diceText())
    // Směr a zmeškání zná jen zpráva (`isOutgoing`), obsah sám ne — proto tady, ne v `describe`.
    is MessageCall -> UiText(content.outcome(isOutgoing).title(content.isVideo))
    is MessageGroupCall -> UiText(content.outcome(isOutgoing).title(content.isVideo, isGroup = true, isActive = content.isActive))
    else -> content.describe(isChannelPost)
}

/**
 * Vlastní emoji v náhledu ([previewTextOrNull]) — rozsahy platí pro týž text, protože náhled
 * bere text zprávy nebo popisek doslova. Spoilery jdou s nimi: emoji ve skrytém úseku má zůstat
 * náhradním znakem, jako v bublině (`appendWithCustomEmoji`). Ostatní formátování náhled nenese.
 *
 * U popisku, který je prázdný, stojí v náhledu název typu („Fotka") — a prázdný popisek žádné
 * entity nemá, takže se rozsahy s textem nerozejdou.
 */
internal fun MessageContent.previewEntities(selfDestructs: Boolean = false): List<MessageEntity> {
    val formatted = when (this) {
        is MessageText -> text
        // Mizející médium má v náhledu název, ne popisek ([previewTextOrNull]).
        is MessagePhoto -> caption.takeIf { !selfDestructs } ?: return emptyList()
        is MessageVideo -> caption.takeIf { !selfDestructs } ?: return emptyList()
        is MessageAnimation -> caption
        is MessageDocument -> caption
        is MessageAudio -> caption
        is MessageVoiceNote -> caption
        else -> return emptyList()
    }
    return formatted.toBody().entities.filter {
        it.type is MessageEntityType.CustomEmoji || it.type == MessageEntityType.Spoiler
    }
}

/**
 * Text notifikace z obsahu **rozšifrovaného z pushe** (`NotificationTypeNewPushMessage`).
 *
 * Push nese vlastní, chudší podobu obsahu než zpráva — TDLib ji vydá, když samotnou zprávu ještě
 * nemá. Slova jsou stejná jako v [previewText], ať notifikace nevypadá jinak podle toho, kudy
 * přišla. Co push nepopisuje nijak užitečně (servisní události), dostane obecné
 * „Nová zpráva" — pravdivé a bez doslovného názvu typu.
 */
internal fun PushMessageContent.previewText(): UiText {
    val content = contentText()
    return when {
        !isPinned() -> content ?: UiText(Res.string.notification_new_message)
        content != null -> UiText(Res.string.notification_pinned, content)
        else -> UiText(Res.string.service_message_pinned)
    }
}

/**
 * Připnutí zprávy chodí v pushi jako TENTÝŽ typ obsahu, jen s `isPinned` — „Alice připnula
 * Fotku" je `PushMessageContentPhoto(isPinned = true)`. Dokud se příznak nečetl, ukázala
 * notifikace připnutou zprávu jako novou, i se starým textem. Příznak nese jen dvacet typů,
 * proto výčet: ostatní připnout nejde.
 */
private fun PushMessageContent.isPinned(): Boolean = when (this) {
    is PushMessageContentText -> isPinned
    is PushMessageContentPhoto -> isPinned
    is PushMessageContentVideo -> isPinned
    is PushMessageContentAnimation -> isPinned
    is PushMessageContentDocument -> isPinned
    is PushMessageContentAudio -> isPinned
    is PushMessageContentVoiceNote -> isPinned
    is PushMessageContentVideoNote -> isPinned
    is PushMessageContentSticker -> isPinned
    is PushMessageContentPoll -> isPinned
    is PushMessageContentChecklist -> isPinned
    is PushMessageContentLocation -> isPinned
    is PushMessageContentContact -> isPinned
    is PushMessageContentGame -> isPinned
    is PushMessageContentGameScore -> isPinned
    is PushMessageContentInvoice -> isPinned
    is PushMessageContentStory -> isPinned
    is PushMessageContentPaidMedia -> isPinned
    is PushMessageContentGiveaway -> isPinned
    is PushMessageContentHidden -> isPinned
    else -> false
}

/** Popis obsahu z pushe, nebo `null`, když ho popsat neumíme. */
private fun PushMessageContent.contentText(): UiText? = when (this) {
    is PushMessageContentText -> UiText.Raw(text)
    // `isSecret` je v pushi mizející médium; slova jako u zprávy ([previewTextOrNull]).
    is PushMessageContentPhoto -> if (isSecret) UiText(Res.string.media_self_destruct_photo) else caption.orText(Res.string.media_photo)
    is PushMessageContentVideo -> if (isSecret) UiText(Res.string.media_self_destruct_video) else caption.orText(Res.string.media_video)
    is PushMessageContentAnimation -> caption.orText(Res.string.content_gif)
    is PushMessageContentDocument -> UiText(Res.string.content_file)
    is PushMessageContentAudio -> UiText(Res.string.content_audio)
    is PushMessageContentVoiceNote -> UiText(Res.string.conversation_voice_message)
    is PushMessageContentVideoNote -> UiText(Res.string.content_video_note)
    is PushMessageContentSticker -> emoji.orText(Res.string.media_sticker)
    is PushMessageContentPoll -> UiText(Res.string.content_poll, question)
    is PushMessageContentChecklist -> UiText(Res.string.content_checklist, title)
    is PushMessageContentLocation ->
        UiText(if (isLive) Res.string.content_live_location else Res.string.content_location)
    is PushMessageContentContact -> UiText(Res.string.content_contact, name)
    is PushMessageContentGame -> UiText(Res.string.content_game, title)
    is PushMessageContentStory -> UiText(Res.string.content_story)
    is PushMessageContentPaidMedia -> UiText(Res.string.content_paid)
    is PushMessageContentMediaAlbum -> UiText(Res.string.content_album)
    is PushMessageContentGift, is PushMessageContentUpgradedGift, is PushMessageContentPremiumGiftCode ->
        UiText(Res.string.content_gift)
    is PushMessageContentGiveaway -> UiText(Res.string.content_giveaway)
    // Push nese jen přijaté převody a částku jako text od serveru (TDLib `MESSAGE_GRAM_TRANSFER`
    // ji předá beze změny). Jestli v ní jednotka je, z TDLib poznat nejde — přidá se jen, když chybí.
    is PushMessageContentTonWalletTransfer -> tonTransferText(
        amount = amount.trim().let { if (it.contains("TON", ignoreCase = true)) UiText.Raw(it) else UiText(Res.string.ton_amount, it) },
        isOutgoing = false,
        comment = comment,
    )
    is PushMessageContentTonConnectRequest -> tonConnectRequestText(dappName)
    else -> pushServiceText()
}

/** Převod TON slovy, stejně ve zprávě i v pushi: „Přijato 1,5 TON: Za pizzu". */
private fun tonTransferText(amount: UiText, isOutgoing: Boolean, comment: String?): UiText {
    val text = comment?.trim().orEmpty()
    return when {
        text.isEmpty() -> UiText(if (isOutgoing) Res.string.content_ton_sent else Res.string.content_ton_received, amount)
        isOutgoing -> UiText(Res.string.content_ton_sent_comment, amount, text)
        else -> UiText(Res.string.content_ton_received_comment, amount, text)
    }
}

/** Žádost aplikace (dApp) přes TON Connect; jméno aplikace TDLib nemusí znát. */
private fun tonConnectRequestText(dappName: String): UiText =
    dappName.trim().ifEmpty { null }?.let { UiText(Res.string.content_ton_connect_request_named, it) }
        ?: UiText(Res.string.content_ton_connect_request)

/**
 * Servisní událost z pushe. Věta nemá podmět: řádek notifikace už nese jméno odesílatele
 * („Jana: Změnil(a) název na „Výlet""), a to je u těchhle událostí právě ten, kdo je udělal.
 * Dřív dostaly všechny „Nová zpráva", i když push nese, co se stalo.
 */
private fun PushMessageContent.pushServiceText(): UiText? = when (this) {
    is PushMessageContentBasicGroupChatCreate -> UiText(Res.string.push_group_created)
    is PushMessageContentChatChangeTitle -> UiText(Res.string.push_title_changed, title)
    is PushMessageContentChatChangePhoto -> UiText(Res.string.push_photo_changed)
    is PushMessageContentChatAddMembers -> when {
        isReturned -> UiText(Res.string.push_member_returned)
        isCurrentUser -> UiText(Res.string.push_added_you)
        else -> UiText(Res.string.push_member_added, memberName)
    }
    is PushMessageContentChatDeleteMember -> when {
        isLeft -> UiText(Res.string.push_member_left)
        isCurrentUser -> UiText(Res.string.push_removed_you)
        else -> UiText(Res.string.push_member_removed, memberName)
    }
    is PushMessageContentChatJoinByLink -> UiText(Res.string.push_joined_by_link)
    is PushMessageContentChatJoinByRequest -> UiText(Res.string.push_joined_by_request)
    is PushMessageContentChatSetBackground -> UiText(Res.string.service_background_changed)
    is PushMessageContentChatSetTheme -> UiText(if (name.isBlank()) Res.string.service_theme_reset else Res.string.service_theme_changed)
    is PushMessageContentChecklistTasksAdded -> UiText(Res.string.service_checklist_tasks_added)
    is PushMessageContentChecklistTasksDone -> UiText(Res.string.service_checklist_tasks_done)
    is PushMessageContentContactRegistered -> UiText(Res.string.push_contact_joined)
    is PushMessageContentInviteVideoChatParticipants ->
        UiText(if (isCurrentUser) Res.string.push_video_chat_invited_you else Res.string.service_video_chat_invite)
    is PushMessageContentMessageForwards -> UiText(Res.plurals.push_forwarded_messages, totalCount, totalCount)
    is PushMessageContentPollOptionAdded ->
        text.ifBlank { null }?.let { UiText(Res.string.service_poll_option_added_named, quotedTask(it)) }
            ?: UiText(Res.string.service_poll_option_added)
    is PushMessageContentProximityAlertTriggered -> UiText(Res.string.service_nearby, distanceUiText(distance))
    // Částku posílá push už naformátovanou („$5"), přeložit ji není co.
    is PushMessageContentRecurringPayment -> UiText(Res.string.push_recurring_payment, amount)
    is PushMessageContentScreenshotTaken -> UiText(Res.string.push_screenshot)
    is PushMessageContentSuggestProfilePhoto -> UiText(Res.string.content_suggested_photo)
    is PushMessageContentSuggestBirthdate -> UiText(Res.string.content_suggested_birthdate)
    is PushMessageContentVideoChatStarted -> UiText(Res.string.service_video_chat_started)
    is PushMessageContentVideoChatEnded -> UiText(Res.string.service_video_chat_ended)
    is PushMessageContentGameScore -> UiText(Res.string.push_game_score, score.grouped(), title)
    else -> null
}

/**
 * Jednořádkový popis obsahu, který nemá vlastní text.
 *
 * Poslední záchrana pro typy, které neumíme vykreslit. Dřív tu bylo pro všechny jedno „Zpráva",
 * takže se anketa, poloha i systémové oznámení tvářily stejně — a hlavně to vypadalo jako chyba
 * načítání, ne jako „tohle zatím neumíme".
 */
private fun MessageContent.describe(isChannelPost: Boolean): UiText? = when (this) {
    is MessageVideoNote -> UiText(Res.string.content_video_note)
    is MessagePoll -> UiText(Res.string.content_poll, poll.question.text)
    is MessageChecklist -> UiText(Res.string.content_checklist, list.title.text)
    is MessageLocation -> UiText(Res.string.content_location)
    is MessageLiveLocation -> UiText(Res.string.content_live_location)
    is MessageVenue -> UiText(Res.string.content_venue, venue.title)
    is MessageContact -> UiText(Res.string.content_contact, "${contact.firstName} ${contact.lastName}".trim())
    is MessageGame -> UiText(Res.string.content_game, game.title)
    // Sázková kostka (TDLib 15): jako `MessageDice`, ale s vkladem v TON. Hod se sázkou kreslí
    // příloha (`toDiceMedia`); tenhle popis je pro náhled v seznamu a pro hod bez animace.
    is MessageStakeDice -> UiText(Res.string.content_stake_dice)
    // Převod z peněženky TON (TDLib 1.8.68). Peněženku Plume nemá, převod jen popíše; záporná
    // částka je odchozí. Zašifrovaný komentář je nečitelný bez klíče peněženky, takže se vynechá.
    is MessageTonWalletTransfer -> tonTransferText(
        amount = UiText(Res.string.ton_amount, tonAmount(abs(amount))),
        isOutgoing = amount < 0,
        comment = comment.takeUnless { isCommentEncrypted },
    )
    is MessageTonConnectRequest -> tonConnectRequestText(dappName)
    is MessageInvoice -> UiText(Res.string.content_invoice, productInfo.title)
    is MessageStory -> UiText(Res.string.content_story)
    is MessagePaidMedia -> caption.text.orText(Res.string.content_paid)
    is MessageGiveaway -> UiText(Res.string.content_giveaway)
    is MessageGiveawayWinners -> UiText(Res.string.content_giveaway_winners)
    // Článek složený z bloků (TDLib 15). Kreslit ho neumíme, jeho text ano — prázdný je jen
    // článek ze samých obrázků.
    is MessageRichMessage -> message.blocks.plainText().orText(Res.string.content_rich_message)
    // Widget od bota: popisek nese smysl (Bot API to po botech chce), bez něj aspoň slovo.
    is MessageWidget -> caption.text.orText(Res.string.content_widget)

    // Klient je starší než server. Doslovný název typu by uživateli neřekl nic; v aplikaci
    // dostane „neumíme zobrazit", v notifikaci „Nová zpráva" — stejně jako neznámý typ.
    is MessageUnsupported -> {
        reportUnknownContent(this)
        null
    }

    // Systémová oznámení mají vlastní formulace i vykreslení. `null` = typ neumíme popsat
    // a jakou větou to říct, rozhodne volající (v aplikaci jinou než v notifikaci).
    else -> serviceText(isChannelPost) ?: run {
        reportUnknownContent(this)
        null
    }
}

private val logger = Logger.withTag("MessageContent")

// Neměnná množina místo zámku: volá se z více vláken a commonMain zámek nemá. Souběh znamená
// nanejvýš jeden řádek logu navíc, poškozenou kolekci ne.
@Volatile
private var reportedUnknownContent = emptySet<String>()

/**
 * Zapíše název typu, který neumíme popsat — jednou za typ a běh procesu, jinak by ho každé
 * překreslení seznamu logovalo znovu. Obsah zprávy do logu nejde, jen typ.
 *
 * **Název se bere z `toString()`, ne z `::class.simpleName`.** R8 třídy přejmenovává (viz „R8"
 * v docs/poznatky/release.md), `toString()` z TDLib ale název nese jako řetězcový literál — ten přejmenování
 * přežije. `w`, ne `i`: log jde do kontextu hlášení v Crashlytics a podle něj přibude popis.
 */
private fun reportUnknownContent(content: MessageContent) {
    val name = content.toString().substringBefore('(')
    if (name in reportedUnknownContent) return
    reportedUnknownContent = reportedUnknownContent + name
    logger.w { "Neznámý typ obsahu zprávy: $name" }
}

/**
 * Holý text článku: nadpisy a odstavce po řádcích. Obrázky, tabulky a vložený obsah se vynechají,
 * text je tu jen náhled.
 */
private fun Array<PageBlock>.plainText(): String = mapNotNull { block ->
    when (block) {
        is PageBlockTitle -> block.title
        is PageBlockSubtitle -> block.subtitle
        is PageBlockHeader -> block.header
        is PageBlockSubheader -> block.subheader
        is PageBlockSectionHeading -> block.text
        is PageBlockKicker -> block.kicker
        is PageBlockParagraph -> block.text
        else -> null
    }?.plainText()?.trim()?.takeIf { it.isNotEmpty() }
}.joinToString("\n")

/**
 * Formátování se zahazuje, text zůstává. **Spoiler se vynechá** — náhled by ho prozradil; stejně
 * tak co text nenese (ikona, tlačítko, vzorec).
 */
internal fun RichText.plainText(): String = when (this) {
    is RichTextPlain -> text
    is RichTexts -> texts.joinToString("") { it.plainText() }
    is RichTextBold -> text.plainText()
    is RichTextItalic -> text.plainText()
    is RichTextUnderline -> text.plainText()
    is RichTextStrikethrough -> text.plainText()
    is RichTextFixed -> text.plainText()
    is RichTextMarked -> text.plainText()
    is RichTextSubscript -> text.plainText()
    is RichTextSuperscript -> text.plainText()
    is RichTextUrl -> text.plainText()
    is RichTextEmailAddress -> text.plainText()
    is RichTextPhoneNumber -> text.plainText()
    is RichTextBankCardNumber -> text.plainText()
    is RichTextTonAddress -> text.plainText()
    is RichTextMention -> text.plainText()
    is RichTextMentionName -> text.plainText()
    is RichTextHashtag -> text.plainText()
    is RichTextCashtag -> text.plainText()
    is RichTextBotCommand -> text.plainText()
    is RichTextAnchorLink -> text.plainText()
    is RichTextReference -> text.plainText()
    is RichTextReferenceLink -> text.plainText()
    is RichTextDateTime -> text.plainText()
    is RichTextDiff -> text.plainText()
    is RichTextCustomEmoji -> alternativeText
    else -> ""
}
