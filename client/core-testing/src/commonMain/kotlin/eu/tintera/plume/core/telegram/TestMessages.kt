package eu.tintera.plume.core.telegram

/** Zpráva pro testy; vyplněná jen pole, na kterých testy rozhodují (konverzace, kalendář médií…). */
fun testMessage(
    id: Long,
    text: String = "zpráva $id",
    outgoing: Boolean = false,
    album: Long = 0L,
    reactions: List<MessageReaction> = emptyList(),
    /** Kolik emoji tvoří celý text ([ChatMessage.emojiOnlyCount]); v aplikaci ho počítá TDLib. */
    emojiOnlyCount: Int = 0,
) = ChatMessage(
    id = id,
    isOutgoing = outgoing,
    senderName = null,
    senderAvatarFileId = null,
    senderId = 7L,
    text = text,
    entities = emptyList(),
    emojiOnlyCount = emojiOnlyCount,
    media = null,
    linkPreview = null,
    reactions = reactions,
    // Jako převodník: vlastní zpráva z historie je doručená, cizí stav odeslání nemá.
    sendState = if (outgoing) SendState.Sent else null,
    replyToMessageId = null,
    isService = false,
    timestamp = id.toInt(),
    isEdited = false,
    mediaAlbumId = album,
)
