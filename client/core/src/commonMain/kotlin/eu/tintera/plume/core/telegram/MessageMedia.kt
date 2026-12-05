package eu.tintera.plume.core.telegram

import eu.tintera.plume.core.ui.UiText

/**
 * Co článek nese mimo text.
 *
 * Text článku je JEDEN řetězec s entitami (kvůli hledání, výběru, citaci a kopírování), a média
 * v něm stojí jako slovo („[Fotka] popisek"). Bublina místo toho slova nakreslí médium —
 * [ArticleMedia] říká, kde přesně.
 *
 * @property isPartial TDLib poslal jen začátek článku; zbytek vydá `getFullRichMessage`.
 */
data class Article(
    val media: List<ArticleMedia> = emptyList(),
    val isPartial: Boolean = false,
)

/** `MediaRoute.articleMedia` bez média článku — prohlížeč ukazuje přílohu zprávy. */
const val NO_ARTICLE_MEDIA = -1

/**
 * Médium článku na jeho místě v textu.
 *
 * [start] až [end] je úsek textu se slovem „[Fotka]" (i s mezerou před popiskem), který bublina
 * nahradí médiem; popisek za ním zůstává textem. [index] je pořadí mezi médii článku — pod ním
 * ho najde prohlížeč. Začátek useknutého článku je začátek celého, takže index sedí v obou.
 */
data class ArticleMedia(
    val start: Int,
    val end: Int,
    val index: Int,
    val media: MessageMedia,
    /** Popisek pro prohlížeč; prázdný, když článek žádný nemá. */
    val caption: String,
    /**
     * Koláž nebo prezentace, do které médium patří (pořadí v článku); `null` = samostatné.
     * Média jedné koláže kreslí bublina jako mřížku.
     */
    val group: Int? = null,
)

/** Příloha zprávy. */
sealed interface MessageMedia {

    /**
     * Fotka vykreslovaná přímo v bublině.
     *
     * [thumbnailFileId] je nejmenší varianta (TDLib jich drží několik) — stáhne se v řádu
     * milisekund a poslouží jako okamžitý náhled, než dojde [fileId]. [width] a [height]
     * jsou rozměry zobrazované varianty; drží se kvůli poměru stran, aby bublina neposkočila,
     * až se obrázek načte.
     */
    data class Photo(
        val fileId: Int,
        val thumbnailFileId: Int?,
        /**
         * Největší varianta, kterou server nabízí. Patří do prohlížeče, ne do bubliny.
         *
         * V bublině by to byly desítky megabajtů kvůli obrázku širokému pár set bodů; stahuje se
         * proto až při otevření. Když je fotka malá, je to tentýž soubor jako [fileId] — pak
         * se nestahuje nic navíc.
         */
        val fullFileId: Int,
        val width: Int,
        val height: Int,
        val hasSpoiler: Boolean = false,
        /** Skryté kvůli citlivému obsahu, ne volbou odesílatele — viz [SensitiveContent]. */
        val isSensitive: Boolean = false,
        val isSecret: Boolean = false,
        val selfDestructType: SelfDestructType? = null,
        val minithumbnail: Minithumbnail? = null,
        /** Na fotce jsou samolepky (`Photo.hasStickers`); jejich sady vydá `getAttachedStickerSets`. */
        val hasStickers: Boolean = false,
    ) : MessageMedia

    /**
     * Video: v bublině náhled s délkou, přehrává se v prohlížeči médií.
     *
     * [fileId] je samotné video (stahuje se až v prohlížeči; u odesílaného nese průběh nahrávání),
     * [thumbnailFileId] náhledový obrázek. Rozměry kvůli poměru stran bubliny.
     */
    data class Video(
        val fileId: Int,
        val thumbnailFileId: Int?,
        val width: Int,
        val height: Int,
        val durationSeconds: Int,
        val hasSpoiler: Boolean = false,
        /** Skryté kvůli citlivému obsahu, ne volbou odesílatele — viz [SensitiveContent]. */
        val isSensitive: Boolean = false,
        val isSecret: Boolean = false,
        val selfDestructType: SelfDestructType? = null,
        /**
         * Odesílatel tvrdí, že se video dá přehrávat během stahování (`Video.supportsStreaming`):
         * má mít **index na začátku souboru** (viz `streamable` u odesílané přílohy). Ověřené to
         * není a MP4 bez příznaku se streamuje taky — rozhoduje `streamOriginalVideo` podle
         * příznaku a [mimeType].
         */
        val supportsStreaming: Boolean = false,
        /** Typ souboru od odesílatele (`video/mp4`, `video/quicktime`…); prázdný, když ho nezná. */
        val mimeType: String = "",
        val minithumbnail: Minithumbnail? = null,
        /**
         * Trvalé id souboru na serveru (`RemoteFile.uniqueId`) — klíč pamatované pozice
         * přehrávání (`VideoPositions`). `null`, dokud soubor na serveru není (odesílané video).
         */
        val fileKey: String? = null,
        /**
         * Odkud video pustit (s), jak ho odesílatel poslal (`MessageVideo.startTimestamp`,
         * přeposlání „od 1:23"). Nula = od začátku.
         */
        val startSeconds: Int = 0,
        /** Náhledy snímků nad posuvníkem (`MessageVideo.storyboards`); jen u delších videí. */
        val storyboard: VideoStoryboard? = null,
        /** Velikost souboru na serveru (`expectedSize`); nula, když ji TDLib nezná. */
        val sizeBytes: Long = 0,
        /**
         * Kvality, které server z videa sám přepočítal (`MessageVideo.alternativeVideos`) — menší
         * soubory pro mobilní data. Prázdné u krátkých videí a u čerstvě poslaných, kde server
         * ještě nepřepočítal. Vybírá se v přehrávači (`pickVideoQuality` v `core/video`).
         */
        val alternatives: List<VideoQuality> = emptyList(),
        /** Ve videu jsou samolepky (`Video.hasStickers`), jako u [Photo.hasStickers]. */
        val hasStickers: Boolean = false,
        /**
         * Původní jméno souboru od odesílatele (`Video.fileName`, TDLib ho bere z cesty
         * nahrávaného souboru); `null`, když ho odesílatel neposlal. V bublině se neukazuje,
         * slouží jako jméno při uložení, sdílení a tažení ven (`savedFileName`).
         */
        val fileName: String? = null,
    ) : MessageMedia {
        /** Soubor od odesílatele jako jedna z kvalit, vedle [alternatives]. */
        val original: VideoQuality
            get() = VideoQuality(
                fileId = fileId,
                width = width,
                height = height,
                codec = null,
                sizeBytes = sizeBytes,
                isOriginal = true,
            )
    }

    /**
     * GIF — v Telegramu je to MP4 bez zvuku (`MessageAnimation`), ne skutečný GIF.
     *
     * Hraje v bublině ve smyčce, jakmile je vidět: GIF, který se nehýbe, není GIF. Stahuje se
     * proto sám, ale jen do [MAX_AUTOPLAY_ANIMATION_BYTES] — velký soubor by bez ptaní snědl
     * data, takže nad stropem se čeká na ťuknutí.
     *
     * [sizeBytes] je velikost na serveru (`expectedSize`), známá dřív, než soubor dorazí.
     * Rozměry kvůli poměru stran bubliny.
     */
    data class Animation(
        val fileId: Int,
        val thumbnailFileId: Int?,
        val width: Int,
        val height: Int,
        val sizeBytes: Long,
        val minithumbnail: Minithumbnail? = null,
        /** Skrytý do ťuknutí, stejně jako fotka se spoilerem — a do té doby NEHRAJE. */
        val hasSpoiler: Boolean = false,
        /** Skrytý kvůli citlivému obsahu, ne volbou odesílatele — viz [SensitiveContent]. */
        val isSensitive: Boolean = false,
    ) : MessageMedia {
        /** Pustí se samo, nebo až na ťuknutí — strop pro výběr GIFů, kde jde o náhled. */
        val autoPlays: Boolean get() = autoPlaysWithin(MAX_AUTOPLAY_ANIMATION_BYTES)

        /**
         * Pustí se samo při stropu [limit] (automatické stahování podle sítě)? Neznámá velikost
         * se nestahuje nikdy — nevíme, kolik by to stálo.
         */
        fun autoPlaysWithin(limit: Long): Boolean = sizeBytes in 1..limit
    }

    /**
     * Video kolečko (`MessageVideoNote`): čtvercové video bez okolí, kreslené v kruhu.
     *
     * Hraje samo ve smyčce a ztlumeně, jako GIF ([autoPlaysWithin] — stejný strop velikosti); zvuk až
     * na ťuknutí, jako hlasovka. [isViewed] je obdoba „poslechnuto" u hlasovky: příchozí kolečko
     * se po přehrání se zvukem hlásí jako zhlédnuté (`openMessageContent`).
     */
    data class VideoNote(
        val fileId: Int,
        val thumbnailFileId: Int?,
        val durationSeconds: Int,
        val sizeBytes: Long,
        val isViewed: Boolean,
        val minithumbnail: Minithumbnail? = null,
        /** Přepis řeči, když si o něj někdo řekl (`recognizeSpeech`); jinak `null`. */
        val transcript: SpeechTranscript? = null,
    ) : MessageMedia {
        /** Pustí se samo při stropu [limit] — jako GIF ([Animation.autoPlaysWithin]). */
        fun autoPlaysWithin(limit: Long): Boolean = sizeBytes in 1..limit
    }

    /**
     * Soubor: v bublině název a velikost, ťuknutí ho stáhne a otevře systémem.
     *
     * [mimeType] posílá odesílatel, takže se na něj nedá spoléhat — systém si typ často odvodí
     * sám z přípony. [sizeBytes] je velikost na serveru (`expectedSize`), aby šla ukázat dřív,
     * než se soubor stáhne.
     */
    data class Document(
        val fileId: Int,
        val fileName: String,
        val mimeType: String,
        val sizeBytes: Long,
        val thumbnailFileId: Int?,
        /**
         * Rozměry náhledu, nula bez něj. TDLib u dokumentu rozměry souboru nedává; poměr stran
         * náhledu je jediný, který známe, a prohlížeč podle něj staví kartu.
         */
        val thumbnailWidth: Int = 0,
        val thumbnailHeight: Int = 0,
        /** Náhled skrytý kvůli citlivému obsahu — viz [SensitiveContent]. */
        val isSensitive: Boolean = false,
    ) : MessageMedia

    /**
     * Hudba nebo jiný zvuk (`MessageAudio`): přehrává se v bublině, tímtéž přehrávačem jako
     * hlasovka — hraje tedy vždycky nejvýš jeden zvuk v aplikaci.
     *
     * [title] je název skladby, bez něj název souboru, bez obojího obecný popis; [performer]
     * `null`, když ho soubor nenese. [coverFileId] je obal alba (náhled od serveru).
     */
    data class Audio(
        val fileId: Int,
        val title: String,
        val performer: String?,
        val fileName: String,
        val mimeType: String,
        val durationSeconds: Int,
        val sizeBytes: Long,
        val coverFileId: Int? = null,
        val coverMinithumbnail: Minithumbnail? = null,
        /**
         * Trvalé id souboru na serveru (`RemoteFile.uniqueId`) — klíč pamatované pozice
         * v dlouhé nahrávce (`VideoPositions`, jako u videa). `null`, dokud soubor na serveru není.
         */
        val fileKey: String? = null,
    ) : MessageMedia {
        /** Jako soubor — sdílení a „Uložit jako…" jdou stejnou cestou jako u dokumentu. */
        fun asDocument(): Document = Document(
            fileId = fileId,
            fileName = fileName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            thumbnailFileId = null,
        )
    }

    /**
     * Placené médium (`MessagePaidMedia`), které ještě nikdo nezaplatil: server pošle jen
     * rozměry, délku videa a rozmazaný náhled, ne soubor. Kreslí se rozmazaně s cenou
     * v hvězdách; odemknout (koupit za hvězdy) Plume zatím neumí.
     *
     * Zaplacené médium — i vlastní příspěvek kanálu, který ho prodává — se převádí na obyčejnou
     * [Photo] nebo [Video], protože je z něj už prostě fotka nebo video.
     */
    data class PaidMedia(
        val starCount: Long,
        /**
         * Náhledy položek, které se prodávají naráz, v pořadí od serveru. Položka bez náhledu
         * (druh, který TDLib nezná) má nulové rozměry a žádný [PaidPreview.minithumbnail].
         */
        val previews: List<PaidPreview>,
    ) : MessageMedia {
        /** Rozmazaný náhled první položky — do citace a pruhu připnutých stačí jeden. */
        val minithumbnail: Minithumbnail? get() = previews.firstOrNull()?.minithumbnail
    }

    /** Náhled jedné položky nezaplaceného placeného média: rozměry, délka videa, rozmazání. */
    data class PaidPreview(
        val width: Int,
        val height: Int,
        /** Délka videa; `0` u fotky. */
        val durationSeconds: Int,
        val minithumbnail: Minithumbnail? = null,
    )

    /**
     * Faktura (`MessageInvoice`) nebo hra (`MessageGame`) od bota: obrázek, název, popis a u
     * faktury cena. Kreslí se jako karta, ne jako řádek „Platba: …" — z toho nebylo poznat, co
     * a za kolik se prodává. Zaplatit ani hrát Plume neumí; ťuknutí to vysvětlí.
     */
    data class Product(
        val kind: ProductKind,
        val title: String,
        val description: String,
        val photo: Photo?,
        /** Cena faktury; u hry `null`. */
        val price: Price?,
        /** Faktura z testovacího prostředí plateb — skutečné peníze se za ni neplatí. */
        val isTest: Boolean = false,
        /** Faktura je zaplacená (server k ní drží účtenku). */
        val isPaid: Boolean = false,
    ) : MessageMedia

    /**
     * Hlasovka: přehrává se přímo v bublině.
     *
     * [waveform] jsou hodnoty 0–31 rozbalené z Telegramu (viz `decodeWaveform`). [isListened]
     * u příchozí znamená, že jsme ji pustili; u odchozí, že si ji pustil protějšek.
     */
    data class VoiceNote(
        val fileId: Int,
        val durationSeconds: Int,
        val waveform: List<Int>,
        val isListened: Boolean,
        /** Přepis řeči, když si o něj někdo řekl (`recognizeSpeech`); jinak `null`. */
        val transcript: SpeechTranscript? = null,
        /** Klíč pamatované pozice v dlouhé hlasovce — viz [Audio.fileKey]. */
        val fileKey: String? = null,
    ) : MessageMedia

    /**
     * Ostatní přílohy — video, GIF, dokument.
     *
     * Zatím se nepřehrávají ani neotevírají; ukáže se náhledový obrázek (pokud ho zpráva má)
     * a popisek typu. Vykreslování a přehrávání je samostatná fáze.
     */
    data class Attachment(
        /** Název přílohy („Hra: …", „Faktura: …"); přeloží se až tam, kde se kreslí. */
        val label: UiText,
        val thumbnailFileId: Int?,
        /** Soubor samotný, pokud ho známe (dokument) — kvůli průběhu nahrávání odesílané zprávy. */
        val fileId: Int? = null,
    ) : MessageMedia

    /**
     * Samolepka.
     *
     * [fileId] je vyplněné jen u statického `.webp`, [animationFileId] jen u `.tgs` (gzipovaná
     * Lottie), kterou přehrává Compottie. Samolepky `.webm` jsou video s průhledností a přehrát
     * je zatím neumíme; zbývá u nich [thumbnailFileId] (statický náhled) a teprve když není ani
     * ten, [emoji]. Náhled slouží i u `.tgs`, než se animace načte.
     *
     * [width] a [height] jsou od odesílatele; drží se kvůli poměru stran, aby se samolepka
     * nevykreslila jako čtverec.
     */
    /**
     * Samotné emoji s animovanou podobou (`MessageAnimatedEmoji`).
     *
     * Jen když je animace `.tgs`, kterou umíme přehrát. Jinak zpráva zůstává textová a kreslí se
     * velkým unicode znakem. [emoji] je ten znak — slouží jako zástupce, než se animace načte,
     * a jako text všude, kde animace být nemůže (citace, kopírování, náhled v seznamu).
     */
    data class AnimatedEmoji(
        val animationFileId: Int,
        val emoji: String,
    ) : MessageMedia

    /**
     * Hod kostkou, šipkami, míčem nebo automatem (`MessageDice`).
     *
     * Hod je animace, kterou posílá Telegram, ne naše kresba: [layers] jsou soubory `.tgs`
     * kreslené přes sebe. Kostka má jednu vrstvu, automat pět (pozadí, páka a tři válce),
     * a výsledek je v nich už nakreslený — koncový snímek ukazuje, co padlo.
     *
     * [value] `0` = výsledek od serveru ještě nedorazil ([rolling]); vrstvy jsou pak úvodní
     * animace, která se točí, dokud nepřijde výsledná.
     */
    data class Dice(
        val emoji: String,
        val value: Int,
        val layers: List<Int>,
        /**
         * Snímek animace, po kterém má vybuchnout oslava výhry (koš, gól, zásah středu, jackpot);
         * `0` = hod nic nevyhrál. Posílá ho server (`successAnimationFrameNumber`).
         */
        val successFrame: Int = 0,
        /** Sázka v TON u kostky se sázkou (`MessageStakeDice`); `null` u obyčejného hodu. */
        val stake: DiceStake? = null,
    ) : MessageMedia {
        val rolling: Boolean get() = value == 0

        /** Hod slovy („🎲 6“) — pro citaci, schránku a všude, kde animace být nemůže. */
        val label: String get() = if (rolling) emoji else "$emoji $value"
    }

    /**
     * Vklad a výhra kostky se sázkou, v nejmenších jednotkách TON (nanotonech). [prize] je `null`,
     * dokud hod nedopadl (TDLib posílá `-1`); `0` = sázka propadla.
     */
    data class DiceStake(val stake: Long, val prize: Long?)

    data class Sticker(
        /** Soubor samolepky v jakémkoli formátu. Podle něj se samolepka posílá i dává do oblíbených. */
        val stickerFileId: Int,
        /** Sada, do které samolepka patří; `0`, když do žádné nepatří. */
        val setId: Long,
        val fileId: Int?,
        val animationFileId: Int?,
        val thumbnailFileId: Int?,
        val width: Int,
        val height: Int,
        val emoji: String,
        /** Skrytá kvůli citlivému obsahu, odkryje se ťuknutím — viz [SensitiveContent]. */
        val isSensitive: Boolean = false,
        /**
         * Videosamolepka (`.webm`, VP9, případně s průhledností) — hraje přes `WebmSticker` tam,
         * kde to platforma umí (`webmStickersSupported`); jinde zůstává náhledem [thumbnailFileId].
         */
        val videoFileId: Int? = null,
    ) : MessageMedia

    /**
     * Poloha, místo (`MessageVenue`) nebo živá poloha. Kreslí se statickou mapou od Telegramu
     * (`FileRepository.mapThumbnail`), ťuknutí otevře systémové mapy.
     *
     * [title] a [address] má jen místo. Živá poloha nese [liveUntil]: konec sdílení v sekundách
     * od epochy, [Long.MAX_VALUE] u sdílení „navždy", `0` u obyčejné polohy. Počítá se z data
     * zprávy a `livePeriod` — `expiresIn` TDLib změnou neposílá, takže by zastaral.
     */
    data class Location(
        val latitude: Double,
        val longitude: Double,
        val title: String? = null,
        val address: String? = null,
        val liveUntil: Long = 0,
        /** Směr pohybu živé polohy ve stupních od severu po směru hodin (1–360), 0 = neznámý. */
        val heading: Int = 0,
        /**
         * Upozornění na blízkost u VLASTNÍ živé polohy: do kolika metrů se ozvat, když se někdo
         * z chatu přiblíží (0 = vypnuté). `null` = nastavit nejde — cizí poloha (poloměr vidí
         * jen odesílatel), kanál a Uložené zprávy (TDLib ho tam nepovolí).
         */
        val proximityAlertRadius: Int? = null,
    ) : MessageMedia {
        val isLive: Boolean get() = liveUntil != 0L
    }

    /**
     * Záznam o hovoru (`MessageCall`): jak dopadl, jestli to byl videohovor a jak dlouho se
     * mluvilo. Kreslí se jako řádek v bublině, ne jako holé „Hovor" — směr a zmeškání jsou
     * jediné, co na té zprávě uživatele zajímá. Hovory samotné Plume neumí, ťuknutí tedy nikam
     * nevede.
     */
    data class Call(
        val outcome: CallOutcome,
        val isVideo: Boolean,
        /** Nula u hovoru, ve kterém se nemluvilo (zmeškaný, zrušený), i u probíhajícího. */
        val durationSeconds: Int,
        /** Skupinový hovor (`MessageGroupCall`). Zpátky se z něj nevolá — skupinové hovory Plume neumí. */
        val isGroup: Boolean = false,
        /** Skupinový hovor ještě běží. */
        val isActive: Boolean = false,
    ) : MessageMedia

    /**
     * Sdílený kontakt (`MessageContact`): karta se jménem a číslem. [userId] je účet na
     * Telegramu, kterému číslo patří — `null`, když na Telegramu není (pak nejde napsat,
     * zbývá jen číslo). [photoFileId] je jeho profilovka, když ji TDLib zná.
     */
    data class Contact(
        val name: String,
        /** Číslo i s „+", jak se ukazuje. */
        val phone: String,
        val userId: Long?,
        val photoFileId: Int? = null,
        /**
         * Kontakt vede do chatu, ve kterém zpráva leží: vlastní kontakt v Uložených zprávách,
         * protějšek v chatu s ním. „Napsat zprávu" by otevřelo tentýž chat — tedy nic — a proto
         * se u něj nenabízí.
         */
        val isThisChat: Boolean = false,
        /**
         * Kontakt je na Telegramu a v adresáři účtu ještě není: karta nabídne „Přidat do kontaktů".
         * Vlastní účet ani bota přidat nejde, a co už v kontaktech je, se nenabízí.
         */
        val canAddToContacts: Boolean = false,
    ) : MessageMedia

    /**
     * Soutěž v kanálu (`MessageGiveaway`) a její výsledky (`MessageGiveawayWinners`, pak
     * [results] není `null`): karta s výhrou, kanály, podmínkami a datem losování. Dřív to byl
     * jen řádek „Soutěž", ze kterého nebylo poznat, co a kdy se losuje.
     */
    data class Giveaway(
        val prize: GiveawayPrize,
        val winnerCount: Int,
        /** Výhra navíc od pořadatele („a tričko"); prázdné, když ji nepřidal. */
        val prizeDescription: String,
        /**
         * Kanály, jejichž odběratelé soutěží: pořadatel první. U výsledků jen pořadatel —
         * ostatní kanály oznámení nese jen počtem ([GiveawayResults.additionalChatCount]).
         */
        val chats: List<GiveawayChat>,
        /** Kdy se losuje, u výsledků kdy se vylosovalo. */
        val selectionDate: Long,
        /** Soutěží jen ti, kdo kanál začnou odebírat po vyhlášení. */
        val onlyNewMembers: Boolean,
        /** Kódy zemí ISO 3166-1, odkud se smí soutěžit; prázdné = odkudkoli. */
        val countryCodes: List<String>,
        /** Samolepka, kterou Telegram k vyhlášení přikládá (dárek s počtem měsíců). */
        val sticker: Sticker? = null,
        val results: GiveawayResults? = null,
    ) : MessageMedia
    /**
     * Dárek: běžný za hvězdy, sběratelský, Premium, dárkový kód, hvězdy nebo TON (druh nese
     * [kind]). Je to servisní oznámení, ne zpráva od někoho, takže se kreslí jako karta uprostřed
     * konverzace — dřív z něj zbylo jen „Byl poslán dárek". Jména jsou prázdná, když je TDLib
     * nezná; u dárkového kódu a výhry nemá příjemce smysl uvádět (je to ten, kdo čte).
     */
    data class Gift(
        val kind: GiftKind,
        val sticker: Sticker?,
        /** Vzkaz od dárce; prázdný, když žádný nenapsal. */
        val text: String,
        val senderName: String?,
        val receiverName: String?,
        /**
         * Id přijatého dárku, když ho smí příjemce smazat (`MessageGift.canBeDeleted`, TDLib
         * 1.8.69: dárek, který nejde proměnit na hvězdy); `null` = smazat nejde.
         */
        val deletableGiftId: String? = null,
    ) : MessageMedia

    /**
     * Příběh: sdílený do zprávy (`MessageStory`), citovaný odpovědí, nebo stránka prohlížeče
     * příběhů (`StoryRepository.story`). Obsah je obyčejná fotka nebo video.
     */
    data class Story(
        val posterChatId: Long,
        val storyId: Int,
        /** Kdo příběh zveřejnil (člověk nebo kanál); `null`, když ho TDLib nezná. */
        val posterName: String?,
        /** Fotka nebo video příběhu; `null` u živého vysílání a u příběhu, který už není. */
        val content: MessageMedia?,
        val caption: String,
        val isLive: Boolean,
        /** Příběh šel načíst; `false` = vypršel, autor ho smazal, nebo ho nesmíme vidět. */
        val isAvailable: Boolean,
        /** Zpráva přišla proto, že autor uživatele v příběhu zmínil. */
        val viaMention: Boolean,
        /** Kdy autor příběh zveřejnil (unixové sekundy); 0 = neznámo. */
        val postedAt: Int = 0,
        /** Jde na příběh odpovědět zprávou autorovi (`Story.canBeReplied`) — u kanálu ne. */
        val canBeReplied: Boolean = false,
        /** Naše reakce na příběh (klíč, viz [customEmojiReaction]); `null` = žádná. */
        val chosenReaction: String? = null,
        /** Vlastní příběh (nebo kanálu, který spravujeme): reagovat ani odpovídat na něj nejde. */
        val isOwn: Boolean = false,
        /** Kolik lidí vlastní příběh vidělo; u cizího `null` (TDLib to neříká). */
        val viewCount: Int? = null,
        /** Seznam diváků už server nedá (příběh vypršel před víc než `story_viewers_expiration_delay`). */
        val viewersExpired: Boolean = false,
        /** Alba, ve kterých vlastní příběh je; u cizího prázdné (TDLib je dává jen spravovaným). */
        val albumIds: List<Int> = emptyList(),
        /** Jde vlastní příběh dát do alba (`canBeAddedToAlbum`). */
        val canBeAddedToAlbum: Boolean = false,
        /** Živé vysílání: skupinový hovor, ke kterému se divák připojí; jinak `null`. */
        val live: LiveStoryCall? = null,
        /** Vlastní příběh jde upravit (popisek; `canBeEdited`). */
        val canBeEdited: Boolean = false,
        /** Komu je vlastní příběh vidět; `null` u cizího nebo když ho nejde měnit (`canSetPrivacySettings`). */
        val audience: StoryAudience? = null,
        /** Jde přepnout, jestli příběh zůstane v profilu i po vypršení (`canToggleIsPostedToChatPage`). */
        val canToggleOnProfile: Boolean = false,
        /** Příběh zůstane v profilu i po vypršení (`isPostedToChatPage`). */
        val isOnProfile: Boolean = false,
        /** Příběh jde poslat dál do chatu (`canBeForwarded`); chráněný obsah ne. */
        val canBeForwarded: Boolean = false,
        /**
         * Veřejný odkaz `t.me/jméno/s/N`; `null`, když autor veřejné jméno nemá, nebo příběh
         * dál poslat nejde. Plní ho jen prohlížeč příběhů ([StoryRepository.story]).
         */
        val link: String? = null,
        /**
         * Hudba k příběhu (`Story.music`, TDLib 1.8.70): úsek skladby do 60 s, který hraje spolu
         * s příběhem; `null` = bez hudby.
         */
        val music: MessageMedia.Audio? = null,
    ) : MessageMedia
}

/** Hovor živého příběhu: [isRtmp] = vysílá server z RTMP, ne účastník z kamery. */
data class LiveStoryCall(val groupCallId: Int, val isRtmp: Boolean)

/** Největší soubor, který `recognizeSpeechInFile` přepíše („size up to 1 MB"). */
const val SPEECH_FILE_MAX_BYTES = 1024L * 1024L
