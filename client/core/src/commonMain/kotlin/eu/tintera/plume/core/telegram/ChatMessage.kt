package eu.tintera.plume.core.telegram

import eu.tintera.plume.core.ui.UiText

/**
 * Citace ČÁSTI zprávy v odpovědi: úryvek textu citované zprávy a kde v ní začíná.
 *
 * Nad odpovědí se pak ukáže jen úryvek, ne začátek celé zprávy. [text] musí být podřetězec
 * textu citované zprávy; [position] je podle TDLib jen PŘIBLIŽNÁ („approximate quote position"),
 * repository si přesné místo dohledá samo. Formátování úryvku (tučné, spoiler…) doplní
 * repository z původní zprávy — TDLib chce, aby v citaci zůstalo.
 */
data class ReplyQuote(val text: String, val position: Int)

/** Zpráva [messageId] z chatu [fromChatId], na kterou se odpovídá v jiném chatu. */
data class ExternalReplyTarget(val fromChatId: Long, val messageId: Long)

/**
 * Zpráva v konverzaci.
 *
 * [text] je text zprávy, u médií popisek — může být prázdný, když má zpráva jen obrázek.
 * [media] je vyplněné jen u zpráv s přílohou.
 */
data class ChatMessage(
    val id: Long,
    val isOutgoing: Boolean,
    /** `null` u odchozích zpráv a v soukromých chatech, kde jméno nedává smysl zobrazovat. */
    val senderName: String?,
    /**
     * Profilovka odesílatele; vyplněná za stejných podmínek jako [senderName]. Bez fotky `null`,
     * pak se kreslí iniciály.
     */
    val senderAvatarFileId: Int?,
    val senderId: Long,
    val text: String,
    /**
     * Rozsahy formátování v [text] — odkazy, tučné, kód.
     *
     * Telegram markup neposílá; text je holý řetězec a tohle jsou rozsahy nad ním. Bez nich
     * je z odkazu neklikatelný text. Prázdný seznam je běžný stav, ne chyba.
     */
    val entities: List<MessageEntity>,
    /**
     * Kolik emoji je v [text], když v něm **není nic jiného** (jen mezery a vlastní emoji); jinak 0.
     * Spočítá ho TDLib (`getTextEmojiRanges`, [emojiOnlyCount]), protože zná celý Unicode —
     * i klávesové emoji (1️⃣) a nová emoji, která by vlastní tabulka rozsahů minula. Podle něj
     * se zpráva kreslí velká a bez bubliny (`messageKind` v `:client:ui-model`).
     */
    val emojiOnlyCount: Int = 0,
    /**
     * Náš popis zprávy, která vlastní text nemá — servisní oznámení („Skupina X vytvořena"),
     * „Anketa: otázka", „Tenhle typ zprávy zatím neumíme zobrazit". [text] je pak prázdný.
     *
     * **Drží se jako [UiText], ne jako hotový řetězec**: převedená zpráva žije v paměti déle než
     * jazyk aplikace (proces změnu jazyka přežije) a řetězec by zůstal v tom starém. Kdo potřebuje
     * „co je to za zprávu" slovy, bere [text], a když je prázdný, tohle.
     */
    val description: UiText? = null,
    val media: MessageMedia?,
    /** Náhled prvního odkazu v textu, jak ho server připravil. `null` u zpráv bez něj. */
    val linkPreview: LinkPreview?,
    /**
     * Článek (`MessageRichMessage`): kde v textu stojí jeho média a jestli je celý. Text článku
     * je v [text] jako u každé zprávy; `null` u jiných zpráv.
     */
    val article: Article? = null,
    /**
     * S jakou volbou náhledu zpráva odešla (vypnutý, velikost, poloha, odkaz); `null` = výchozí.
     * Úprava ji přebírá — s výchozí volbou by se zprávě poslané bez náhledu náhled vrátil.
     */
    val linkPreviewOptions: LinkPreviewOptions? = null,
    val reactions: List<MessageReaction>,
    /**
     * Stav odeslání. `null` u příchozích zpráv — tam nedává smysl.
     *
     * Pozor, nezahrnuje „přečteno": to se odvozuje z [ChatInfo.lastReadOutboxMessageId], protože
     * se mění nezávisle na zprávě.
     */
    val sendState: SendState?,
    /** Proč zpráva neodešla a jestli jde poslat znovu; jen u [SendState.Failed], jinak `null`. */
    val sendFailure: SendFailure? = null,
    /**
     * Id zprávy, na kterou tahle odpovídá.
     *
     * Schválně jen id, ne celá citovaná zpráva: v konverzaci se odpovídá skoro vždy na něco,
     * co už je načtené, takže náhled si poskládá `ConversationViewModel` z vlastního seznamu
     * a ušetří jedno volání na každou odpověď.
     */
    val replyToMessageId: Long?,
    /**
     * Systémové oznámení o dění v chatu (někdo se připojil, změnil se název, připnutí zprávy).
     *
     * Nemá odesílatele, takže se nekreslí do bubliny, ale na střed. Reakce ani stav doručení
     * u něj nedávají smysl.
     */
    val isService: Boolean,
    /**
     * Oznámení o převodu základní skupiny na supergroupu vede do té druhé: dosavadní zprávy
     * zůstaly ve staré skupině a nová je neukazuje. `null` u všech ostatních zpráv.
     */
    val upgradeLink: GroupUpgradeLink? = null,
    /**
     * Zpráva v témže chatu, na kterou servisní oznámení ukazuje (připnutá zpráva, anketa,
     * soutěž, hra); ťuknutí na oznámení na ni skočí.
     */
    val serviceTargetMessageId: Long? = null,
    /** Kam servisní oznámení vede ťuknutím mimo tenhle chat (sdílený chat nebo člověk). */
    val serviceOpen: ServiceOpen? = null,
    /** Datum narození, které protějšek navrhuje (`MessageSuggestBirthdate`); u vlastního návrhu `null`. */
    val suggestedBirthdate: Birthdate? = null,
    /** Profilová fotka navržená zprávou (`MessageSuggestProfilePhoto`), oběma směry. */
    val suggestedPhoto: SuggestedPhoto? = null,
    /**
     * Protějšek žádá o vypnutí ochrany obsahu v soukromém chatu a žádost ještě platí
     * (`MessageChatHasProtectedContentDisableRequested`, příchozí, nevypršelá) — oznámení nese
     * „Povolit" a „Odmítnout".
     */
    val protectionDisableRequest: Boolean = false,
    /** Unixový čas v sekundách, jak ho dává TDLib. */
    val timestamp: Int,
    val isEdited: Boolean,
    /** Kdy se zpráva naposled upravila (unixové sekundy); `0` = neupravená. Pro export chatu. */
    val editDate: Int = 0,
    /**
     * Zprávu smí uživatel vynést ven (`Message.canBeSaved`): v chatu s ochranou obsahu a u
     * mizejících médií ne. Export chatu takové zprávy vynechá.
     */
    val canBeSaved: Boolean = true,
    /**
     * Album, do kterého zpráva patří; `0`, když do žádného.
     *
     * Telegram víc příloh v jedné zprávě nenese — album jsou samostatné zprávy (každá s vlastním id,
     * popiskem i reakcemi) spojené tímhle id. Do jedné bubliny je skládá až konverzace.
     */
    val mediaAlbumId: Long = 0L,
    /** Typ samozničení (view-once nebo časovač), nebo `null` u běžné zprávy. */
    val selfDestructType: SelfDestructType? = null,
    /**
     * Kolik vteřin zbývá do zničení, jak to hlásí TDLib v okamžiku čtení zprávy; `null`, dokud
     * odpočet neběží (zpráva ještě nebyla otevřena).
     *
     * **Tohle je autorita, ne délka časovače.** Odpočet běží od prvního otevření — i na jiném
     * zařízení nebo před restartem aplikace — a začít znovu od plné délky by obsah ukázalo déle,
     * než odesílatel dovolil.
     */
    val selfDestructIn: Int? = null,
    /** Odkud byla zpráva přeposlaná; `null` u zprávy, která přeposlaná není. */
    val forwardOrigin: ForwardOrigin? = null,
    /**
     * Kdy zprávu smaže automatické mazání chatu (epoch sekundy); `null` = nesmaže. TDLib posílá
     * zbývající čas, ten se při převodu přepočte na okamžik, aby se nepočítal od doby načtení.
     */
    val autoDeleteAt: Long? = null,
    /**
     * Jméno inline bota, přes kterého zpráva odešla (`@gif kočka` → „gif", bez zavináče); `null`
     * u zprávy napsané rovnou. U zprávy se ukazuje „přes @gif" a ťuknutí na něj dá bota do pole.
     */
    val viaBot: String? = null,
    /**
     * Efekt, se kterým zpráva odešla (konfety, srdce, oheň…); `null` = bez efektu. U zprávy je
     * vidět jako drobné emoji a animace se přehraje nad ní (viz [MessageEffect]).
     */
    val effect: MessageEffect? = null,
    /**
     * Podpis autora příspěvku kanálu (`authorSignature`, kanál si podpisy zapíná); `null` jinde.
     * Kreslí se v řádku pod příspěvkem, vedle počtů.
     */
    val authorSignature: String? = null,
    /**
     * Štítek odesílatele ve skupině za jménem: vlastní štítek člena (`senderTag`), u anonymního
     * správce jeho podpis. `null` mimo skupinu a u vlastních zpráv — tam se nekreslí ani jméno.
     */
    val senderTag: String? = null,
    /**
     * Kolikrát odesílatel boostuje skupinu (`senderBoostCount`); u jména se ukáže blesk s počtem.
     * 0 mimo skupinu, u vlastních zpráv a u toho, kdo neboostuje.
     */
    val senderBoostCount: Int = 0,
    /**
     * Ověření odesílatele ve skupině (`verificationStatus` uživatele, u kanálu jako odesílatele
     * supergroupy); vyplněné za stejných podmínek jako [senderName].
     */
    val senderVerification: Verification? = null,
    /** Kontrola faktů pod příspěvkem (`Message.factCheck`); `null` = žádná. */
    val factCheck: FactCheck? = null,
    /** Navrhovaný příspěvek v přímých zprávách kanálu (`Message.suggestedPostInfo`); `null` = běžná zpráva. */
    val suggestedPost: SuggestedPost? = null,
    /** Mizející zpráva, kterou vidí jen jeden člověk a bot ([Ephemeral]); `null` = vidí ji celý chat. */
    val ephemeral: Ephemeral? = null,
    /** Tlačítka bota pod zprávou; `null` = žádná. */
    val keyboard: BotKeyboard? = null,
    /** Anketa nebo kvíz; [text] pak nese jen „Anketa: otázka" pro místa, kde se kreslit nedá. */
    val poll: ChatPoll? = null,
    /** Seznam úkolů; popis „Seznam úkolů: název" nese [description] pro místa, kde se kreslit nedá. */
    val checklist: ChatChecklist? = null,
    /** HTML widget od bota ([ChatWidget]); popisek je v [text] jako u fotky. */
    val widget: ChatWidget? = null,
    /**
     * Obsah server tady nedovolí ukázat (omezení podle země nebo platformy); [text] pak nese
     * důvod od serveru a příloha ani náhled nejsou. Viz `restricted`.
     */
    val isRestricted: Boolean = false,
    /**
     * Citovaný úryvek, když odpověď necituje celou zprávu, ale jen její část; `null` jinak.
     * Nad odpovědí se pak ukáže úryvek místo začátku citované zprávy.
     */
    val replyQuote: String? = null,
    /**
     * Odpověď na zprávu z JINÉHO chatu; `null` u odpovědi v rámci chatu (tu nese
     * [replyToMessageId]) i u zprávy, která neodpovídá.
     *
     * Citovaná zpráva v načtené historii není a nebude, takže se citace nedá poskládat z ní.
     * TDLib ale posílá obsah i původ citované zprávy přímo v odpovědi, takže se zástupná citace
     * skládá tady, bez dotazu navíc.
     */
    val externalReply: ExternalReply? = null,
    /** Zhlédnutí, přeposlání a komentáře; `null`, když zpráva žádné počty nenese. */
    val postStats: PostStats? = null,
    /**
     * Vlastní zpráva nese reakce, které jsme ještě neviděli. Taková zpráva se hlásí jako
     * zhlédnutá (`viewMessages`), i když je odchozí — jinak by reakce na ni zůstaly nepřečtené
     * napořád a tlačítko „❤" by nezhaslo.
     */
    val hasUnreadReactions: Boolean = false,
    /**
     * Které reakce jsou nepřečtené a kdo je dal. Konverzace podle nich při zobrazení zvýrazní
     * čip a ve skupině ukáže, kdo reagoval — příznak [hasUnreadReactions] sám to neřekne.
     */
    val newReactions: List<NewReaction> = emptyList(),
    /** Vlastní anketa s hlasy, které uživatel ještě neviděl (`containsUnreadPollVotes`). */
    val hasUnreadPollVotes: Boolean = false,
    /**
     * Vlákno, do kterého zpráva patří (`MessageTopicThread`) — u komentáře v diskusní skupině
     * id kořenové zprávy; `null` mimo vlákno. Podle něj si vlákno komentářů bere nové zprávy.
     */
    val threadId: Long? = null,
    /**
     * Naplánovaná zpráva: kdy odejde. `null` u běžné zprávy. Naplánovaná zpráva do historie
     * NEPATŘÍ — je jen v seznamu naplánovaných ([ConversationRepository.scheduledMessages]).
     */
    val schedule: MessageSchedule? = null,
    /**
     * Čas v médiu ([MessageEntityType.MediaTimestamp]) míří na médium TÉHLE zprávy; `false` =
     * na médium zprávy, na kterou odpovídá (`Message.hasTimestampedMedia`).
     */
    val hasTimestampedMedia: Boolean = false,
    /**
     * Jazyk, ve kterém jde zprávu nechat shrnout serverem (`Message.summaryLanguageCode`);
     * `null` = shrnutí server pro tuhle zprávu nenabízí. Server ho dává jen delším textům.
     */
    val summaryLanguage: String? = null,
)

/**
 * Popis bota pro prázdný chat. [description] smí být prázdný, [photo] i [animation] chybět —
 * profil bota se kreslí i tak (tvář a jméno), a tlačítko Start taky.
 */
data class BotIntro(
    val description: String,
    /** Odkazy, zmínky a příkazy v popisu — bot posílá holý text, dohledává je TDLib. */
    val descriptionEntities: List<MessageEntity> = emptyList(),
    val photo: MessageMedia.Photo? = null,
    val animation: MessageMedia.Animation? = null,
)

/**
 * Úvodní stránka firmy, kterou firemní účet ukazuje v prázdném chatu: nadpis, text a uvítací
 * samolepka. Každá část smí chybět.
 */
data class BusinessIntro(
    val title: String,
    val message: String,
    val sticker: MessageMedia.Sticker? = null,
)

/**
 * Vlákno komentářů k příspěvku kanálu. Komentáře NEJSOU v kanálu: jsou to zprávy v připojené
 * diskusní skupině ([chatId]), které odpovídají na kopii příspěvku ([rootMessageId]) — tu tam
 * server při zveřejnění sám přepošle.
 */
data class CommentThread(
    val chatId: Long,
    val rootMessageId: Long,
    /** Poslední přečtený komentář vlákna (`MessageReplyInfo.lastReadInboxMessageId`), 0 = žádný. */
    val lastReadMessageId: Long = 0,
    /** Nepřečtené komentáře; počet chatu je za celou diskusní skupinu, tenhle jen za vlákno. */
    val unreadCount: Int = 0,
    /** Rozepsaný komentář (`MessageThreadInfo.draftMessage`), `null` = žádný. */
    val draft: SavedDraft? = null,
)

/** Uložený koncept, jak ho vrátí TDLib: text s ručním formátováním, odpověď a volba náhledu. */
data class SavedDraft(
    val text: String,
    val formats: List<FormatSpan> = emptyList(),
    val replyToMessageId: Long? = null,
    val quote: ReplyQuote? = null,
    val linkPreview: LinkPreviewOptions? = null,
    /** [replyToMessageId] je zpráva z tohohle chatu, ne z chatu konceptu. */
    val replyFromChatId: Long? = null,
)

/**
 * Citace zprávy z jiného chatu. [quote] je zástupná zpráva jen pro kreslení citace (jméno,
 * text); [target] vede ťuknutím do chatu, kde citovaná zpráva je — `null`, když ho server
 * neprozradil (soukromá skupina, do které uživatel nemá přístup).
 */
data class ExternalReply(val quote: ChatMessage, val target: ForwardOrigin.Chat?)

/**
 * Původ přeposlané zprávy — co ukáže „Přeposláno od …" nad obsahem a kam vede ťuknutí na něj.
 *
 * [name] je `null`, když se jméno zjistit nepodařilo (smazaný účet, chat, který TDLib nezná);
 * značka pak řekne jen „Přeposlaná zpráva". Nepřeposlanou zprávu vydávat za nepřeposlanou by
 * bylo horší než neznat odesílatele.
 */
sealed interface ForwardOrigin {
    val name: String?

    /** Od uživatele; ťuknutí otevře soukromý chat s ním. */
    data class User(val userId: Long, override val name: String?) : ForwardOrigin

    /**
     * Od uživatele, který si v soukromí zakázal odkazovat na svůj účet při přeposílání. Server
     * pošle jen jméno, takže ťuknutí nikam nevede.
     */
    data class Hidden(override val name: String?) : ForwardOrigin

    /**
     * Z kanálu nebo za anonymního správce skupiny. [messageId] je původní příspěvek (jen
     * u kanálu), na který ťuknutí skočí; bez něj se otevře jen chat.
     */
    data class Chat(val chatId: Long, val messageId: Long?, override val name: String?) : ForwardOrigin
}

/**
 * Kontrola faktů u příspěvku: poznámka nezávislých ověřovatelů, kterou server přidává
 * k zavádějícím příspěvkům (`FactCheck`). [countryCode] je země, pro kterou poznámka platí
 * (ISO 3166-1 alpha-2); `null`, když ji server neuvedl.
 */
data class FactCheck(
    val text: String,
    val entities: List<MessageEntity>,
    val countryCode: String?,
)

/** Kam vede ťuknutí na servisní oznámení mimo konverzaci: do chatu, nebo k člověku. */
/**
 * Navržená profilová fotka: [fileId] menší velikosti na ukázku, [canSet] = návrh přišel od
 * protějšku, takže ji jde nastavit (vlastní návrh jen ukazuje, co odešlo).
 */
data class SuggestedPhoto(val fileId: Int, val canSet: Boolean)

sealed interface ServiceOpen {
    data class Chat(val chatId: Long) : ServiceOpen
    data class User(val userId: Long) : ServiceOpen

    /** Komunita, do které chat přidali nebo ze které se člověk připojil. */
    data class Community(val communityId: Long) : ServiceOpen
}
