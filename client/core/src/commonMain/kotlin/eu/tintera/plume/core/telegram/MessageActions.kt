package eu.tintera.plume.core.telegram

/**
 * Reakce u zprávy.
 *
 * Obyčejné i vlastní emoji; [emoji] je klíč reakce (viz [customEmojiReaction]), vlastní emoji
 * se kreslí jako obrázek. Placená reakce (hvězdičky) se přeskočí, aby zbytek reakcí u zprávy
 * nezmizel.
 */
/**
 * Reakce nabízené u zprávy. [emoji] jsou všechny v pořadí pro rychlý řádek (nejčastější,
 * nedávné, populární, bez duplicit). [hasRecent]: seznam nedávno použitých není prázdný a řadí
 * se podle něj — jen tehdy má smysl ho vymazat ([ConversationRepository.clearRecentReactions]).
 */
data class ReactionChoices(
    val emoji: List<String>,
    val hasRecent: Boolean = false,
) {
    companion object {
        val None = ReactionChoices(emptyList())
    }
}

data class MessageReaction(
    /** Klíč reakce — obyčejné emoji, nebo [customEmojiReaction]. */
    val emoji: String,
    val count: Int,
    /** `true`, když tuhle reakci dal přihlášený uživatel. */
    val isChosen: Boolean,
)

/**
 * Co všechno jde s jednou zprávou udělat.
 *
 * Rozhoduje o tom server, ne klient: smazat cizí zprávu jde jen s právy, editovat jen chvíli po
 * odeslání a v kanálu s chráněným obsahem se nesmí ani kopírovat text. Nabídka nad zprávou podle
 * toho **skrývá položky**, místo aby je nabídla a pak ohlásila chybu.
 */
data class MessageActions(
    val canReply: Boolean,
    /**
     * Zkopírování textu do schránky.
     *
     * Vychází z `canBeSaved`: kanál si může obsah chránit a pak se z něj nesmí nic vynášet.
     * Samotná přítomnost textu je věc navíc, kterou si řeší nabídka.
     */
    val canCopy: Boolean,
    val canDeleteForSelf: Boolean,
    /** Smazat i protějšku. U skupin a kanálů je to jediná možnost, jak mazat. */
    val canDeleteForAll: Boolean,
    /** Úprava textu. Server ji povolí jen u vlastních zpráv a jen po omezenou dobu od odeslání. */
    val canEdit: Boolean,
    /**
     * Připnutí i odepnutí (`canBePinned`). Ve skupině a kanálu je to právo, v soukromém chatu
     * ho má každý.
     */
    val canPin: Boolean,
    /** Přeposlání jinam. Kanál s chráněným obsahem ho zakazuje, stejně jako kopírování. */
    val canForward: Boolean,
    /** Uložení média do telefonu. Tatáž ochrana obsahu (`canBeSaved`) jako u kopírování. */
    val canSave: Boolean,
    /** Nahlášení zprávy moderátorům (`canReportChat`) — průvodce `reportChat` s touhle zprávou. */
    val canReport: Boolean = false,
    /**
     * Přílohu jde při úpravě vyměnit (`canEditMedia`). Server to nedovolí u mizející zprávy
     * a u zpráv, které média neunesou; v albu jen fotku za video a naopak.
     */
    val canEditMedia: Boolean = false,
    /** Na zprávu jde odpovědět v jiném chatu (`canBeRepliedInAnotherChat`); chráněný obsah ne. */
    val canReplyElsewhere: Boolean = false,
) {
    /**
     * Zprávu jde smazat aspoň u sebe. Jediné pravidlo pro nabídku nad zprávou na telefonu,
     * televizi i hodinkách a pro prohlížeč médií — vlastní, nebo cizí, rozhoduje server
     * (správce skupiny smaže i cizí). Hodinky dřív mazaly jen vlastní (`isOutgoing`).
     */
    val canDelete: Boolean get() = canDeleteForSelf || canDeleteForAll

    companion object {
        /**
         * Co se nabídne, když se příznaky nepodaří zjistit.
         *
         * Odpověď a kopírování jsou neškodné — nejhorší, co se stane, je chybová hláška.
         * Mazání se nenabídne: nabídnout nevratnou akci, o které nevíme, jestli je povolená,
         * je horší než ji nenabídnout vůbec.
         */
        val Fallback = MessageActions(
            canReply = true,
            canCopy = true,
            canDeleteForSelf = false,
            canDeleteForAll = false,
            // Úprava po lhůtě skončí chybou; bez příznaků se nenabízí, stejně jako mazání.
            canEdit = false,
            // Ve skupině bez práv by skončilo chybou; nevíme, tak se nenabízí.
            canPin = false,
            // Přeposlání chráněného obsahu server odmítne; bez příznaků se nenabízí.
            canForward = false,
            canSave = false,
        )
    }
}

/** Ten, kdo reagoval. Uživatel i kanál — u příspěvků v kanálech reaguje jménem kanálu. */
/**
 * Jeden řádek detailu reakcí: kdo a čím reagoval.
 *
 * Čipy u zprávy nesou jen emoji a počet, takže tohle je jediné místo, kde se dá zjistit KDO
 * reagoval. Načítá se až při otevření sheetu — u příspěvku se stovkou reakcí by to jinak byla
 * hromada dotazů na data, která nikdo neuvidí.
 */
/** Práva nad cizími reakcemi u jedné zprávy (detail reakcí); výchozí = nic. */
data class ReactionModeration(val canDelete: Boolean = false, val canReport: Boolean = false) {
    val any: Boolean get() = canDelete || canReport
}

data class ReactionDetail(
    val sender: SenderInfo,
    val emoji: String,
    /** `true` u vlastní reakce; v seznamu se místo jména vypíše „Vy". */
    val isOwn: Boolean,
)

data class SenderInfo(
    val id: Long,
    val title: String,
    val avatarFileId: Int?,
    /** Ověření, podvod nebo falešný účet — značka u jména odesílatele ve skupině. */
    val verification: Verification? = null,
)

/**
 * Podrobnosti o zprávě pro sheet „Informace o zprávě".
 *
 * Skládá se z toho, co server o zprávě vydá **na vyžádání** — kdy ji protějšek přečetl, kdo ji
 * zhlédl a odkaz na ni. Každá z těch tří věcí má vlastní právo (`canGetReadDate`, `canGetViewers`,
 * `canGetLink`) a většina zpráv nemá ani jedno, takže se nic z toho nenačítá dopředu.
 */
data class MessageInfo(
    /** Kdy zpráva odešla. */
    val sentAt: Int,
    /** Kdy byla naposledy upravená; `null`, když upravená nebyla. */
    val editedAt: Int?,
    val readState: MessageReadState,
    /** Kdo zprávu zhlédl, od nejnovějšího. Prázdné, když to server nevydá. */
    val viewers: List<MessageViewer>,
    /** Odkaz na zprávu; `null`, když ho chat nemá (soukromé chaty a neveřejné skupiny). */
    val link: String?,
    /**
     * Který správce zprávu za kanál skutečně poslal (`getMessageAuthor`) — jen v přímých
     * zprávách kanálu, které uživatel spravuje (`canGetAuthor`), jinak `null`. Odběratel vidí
     * odpověď od kanálu a ostatní správci by jinak nepoznali, kdo z nich odpověděl.
     */
    val author: SenderInfo? = null,
    /** Příspěvek v kanálu má statistiku (`canGetStatistics`) — jen pro jeho správce. */
    val canGetStatistics: Boolean = false,
)

/** Kdo a kdy zprávu zhlédl. */
data class MessageViewer(
    val sender: SenderInfo,
    val viewedAt: Int,
)

/**
 * Kdy protějšek zprávu přečetl.
 *
 * Telegram to **záměrně nevydá vždycky**: čas čtení se schová podle nastavení soukromí (obou
 * stran) a u starých zpráv ho server nedrží. Každý ten případ je jiná věta pro uživatele, takže
 * je to pojmenovaný stav, ne `Int?`.
 */
sealed interface MessageReadState {
    data class Read(val date: Int) : MessageReadState
    data object Unread : MessageReadState
    /** Server už čas nedrží — u starších zpráv běžné. */
    data object TooOld : MessageReadState
    /** Protějšek má časy čtení skryté. */
    data object HiddenByOther : MessageReadState
    /** Skryté vlastní časy čtení znamenají, že je nevidím ani já. */
    data object HiddenByMe : MessageReadState
    /** Chat čas čtení nenabízí (skupina, kanál, vlastní zpráva bez práva). */
    data object Unavailable : MessageReadState
}

/** Kolik řádků detailu reakcí se načte. Víc než obrazovku a půl nikdo nepročítá. */
const val REACTION_DETAIL_LIMIT = 50

/** Kompletní sada reakcí jedné zprávy, jak dorazila updatem. */
/**
 * Protějšek ťukl na animované emoji ve zprávě [messageId]; kolem něj se přehraje velká animace
 * [animationFileId] (`.tgs`).
 */
data class EmojiInteraction(
    val messageId: Long,
    val animationFileId: Int,
)

/**
 * Co se u zprávy mění samo, bez úpravy obsahu: reakce a počty příspěvku. TDLib obojí posílá
 * jedním updatem (`UpdateMessageInteractionInfo`), proto jeden typ.
 */
data class MessageInteractions(
    val messageId: Long,
    val reactions: List<MessageReaction>,
    val postStats: PostStats?,
)

/**
 * Počty u příspěvku kanálu: zhlédnutí, přeposlání a komentáře.
 *
 * [comments] je `null`, když příspěvek diskusi nemá (kanál bez připojené skupiny); nula znamená
 * diskusi bez komentářů. Server komentáře počítá i u zpráv v diskusní skupině samotné, takže
 * o tom, jestli se ukážou, rozhoduje až konverzace podle druhu chatu.
 */
data class PostStats(
    val views: Int,
    val forwards: Int,
    val comments: Int?,
    /** Kdo komentoval naposledy (`MessageReplyInfo.recentReplierIds`), nejvýš [MAX_RECENT_COMMENTERS]. */
    val commenters: List<SenderInfo> = emptyList(),
) {
    val isEmpty: Boolean get() = views == 0 && forwards == 0 && comments == null
}

/** Kolik tváří posledních komentujících ukazuje čip komentářů. */
const val MAX_RECENT_COMMENTERS = 3
