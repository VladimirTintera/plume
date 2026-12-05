package eu.tintera.plume.core.telegram

/**
 * Zablokovaný odesílatel. [id] je id uživatele (kladné), nebo chatu (záporné) — stejná
 * konvence jako odesílatel zprávy v [SenderInfo].
 */
data class BlockedSender(
    val id: Long,
    /** Prázdné u smazaného účtu — jméno pak dosadí UI. */
    val title: String,
    val avatarFileId: Int?,
    val kind: ChatKind,
    val username: String?,
    val isBot: Boolean,
)

/** Stránka seznamu blokovaných; [totalCount] je počet v celém seznamu, ne na stránce. */
data class BlockedSendersPage(val senders: List<BlockedSender>, val totalCount: Int)

/**
 * Členové skupiny nebo kanálu pro podtitul hlavičky. [online] je u kanálu i u zavřeného chatu
 * nula — TDLib ho počítá jen pro otevřenou skupinu.
 */
data class GroupMembers(val count: Int, val online: Int, val isChannel: Boolean)

/** Chat (u člověka jeho soukromý chat, id = id uživatele) přibyl na hlavní seznam blokovaných, nebo z něj zmizel. */
data class BlockChange(val chatId: Long, val blocked: Boolean)

/**
 * Co jde s chatem udělat proti spamu. Zjišťuje se na dotaz, ne v seznamu — viz
 * [ChatRepository.spamActions].
 *
 * Výchozí hodnoty znamenají „nenabízet nic": když se stav zjistit nepodaří, nesmí se nabídnout
 * akce, která skončí chybou od serveru.
 */
data class SpamActions(
    /** Jen soukromý chat s někým jiným — u skupiny, kanálu ani Uložených zpráv není koho blokovat. */
    val canBlock: Boolean = false,
    /** Je protějšek právě zablokovaný? Podle toho nabídka nabídne zablokování, nebo odblokování. */
    val isBlocked: Boolean = false,
    /** Jde chat nahlásit moderátorům (`canBeReported`, nebo spamový action bar)? */
    val canReport: Boolean = false,
    /**
     * Nahlásí ho jako spam už úvodní požadavek, bez průvodce s volbou důvodu — chat má spamový
     * action bar. Jinak se nahlášení ptá na důvod, a popisek to musí říct.
     */
    val reportsSpamDirectly: Boolean = false,
    /**
     * Kdo se stane vlastníkem, když vlastník odejde (`getChatOwnerAfterLeaving`); `null` u
     * nevlastníka, soukromého chatu nebo když to zjistit nejde. Sheet odchodu to řekne předem.
     */
    val ownerAfterLeaving: OwnerAfterLeaving? = null,
)

/**
 * Na koho přejde vlastnictví po odchodu vlastníka. Základní skupina hned ([immediately]),
 * supergroupa a kanál až po sedmi dnech, když se vlastník nevrátí. [name] `null` = nemá kdo
 * (server vrátí `FUTURE_CREATOR_NONE`, třeba když je ve skupině kromě vlastníka jen bot).
 */
data class OwnerAfterLeaving(val name: String?, val immediately: Boolean)
