package eu.tintera.plume.core.telegram

import eu.tintera.plume.core.ui.UiText

/** Stránka výsledků hledání zpráv. [nextOffset] `null` = další už nejsou. */
data class FoundMessagesPage(
    val messages: List<FoundMessage>,
    val nextOffset: String?,
)

/**
 * Nalezená zpráva: kde je, kdy přišla a její text, jak by ho ukázal seznam chatů.
 * [chat] nese název a avatar chatu, ve kterém zpráva je.
 */
data class FoundMessage(
    val chat: ChatSummary,
    val messageId: Long,
    /** Text nalezené zprávy, nebo náš popis (Fotka); přeloží se až ve výsledcích. */
    val text: UiText,
    /**
     * Vlastní emoji a spoilery v [text], jako náhled v seznamu chatů (`previewEntities`).
     * Rozsahy platí pro text zprávy doslova; náš popis žádné nemá.
     */
    val entities: List<MessageEntity> = emptyList(),
    /** Unixový čas. */
    val date: Int,
    val isOutgoing: Boolean,
    /**
     * Kdo zprávu ve SKUPINĚ napsal — v soukromém chatu a kanálu je to jasné z chatu, takže `null`.
     * U vlastní zprávy taky `null`, tu pozná [isOutgoing]; u anonymního správce (odesílatel je
     * skupina sama) taky.
     */
    val senderName: String? = null,
    /** Téma skupiny s tématy, ve kterém zpráva je — otevře se v něm, ne v celé skupině. */
    val topicId: Int? = null,
)

/** Vlastní veřejný chat a jeho odkaz `t.me/[username]` (bez zavináče). */
data class PublicChat(val chat: ChatSummary, val username: String)

/** Fotka ze zprávy pro popis na pozadí: kde je a plná velikost, kterou model dostane. */
data class RecentPhoto(val chatId: Long, val messageId: Long, val fileId: Int, val date: Int)

/**
 * Sponzorovaný chat ve výsledcích hledání. [uniqueId] identifikuje TENHLE výsledek (ne chat)
 * a jde do hlášení zhlédnutí, otevření i nahlášení.
 */
data class SponsoredSearchChat(
    val uniqueId: Long,
    val chat: ChatSummary,
    /** Kdo reklamu platí, jak to dodá Telegram; prázdné = není. */
    val sponsorInfo: String,
    /** Doplňující informace k reklamě od Telegramu; prázdné = není. */
    val additionalInfo: String,
)
