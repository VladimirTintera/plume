package eu.tintera.plume.core.telegram

import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.conversation_send_failed_unknown
import eu.tintera.plume.core.ui.UiText

/**
 * Odkazy v rozepsaném textu a náhled jednoho z nich.
 *
 * [links] jsou v pořadí, v jakém stojí v textu, bez opakování — tak, jak je text píše (holé
 * `example.com` zůstane holé), protože přesně tahle podoba jde zpátky jako [LinkPreviewOptions.url].
 */
data class TextLinkPreview(
    val links: List<String>,
    val preview: LinkPreview?,
)

/**
 * Jak má vypadat náhled odkazu v odesílané zprávě. Výchozí hodnota = nic nevybráno, rozhoduje
 * server (`linkPreviewOptions = null`).
 */
data class LinkPreviewOptions(
    /** Odeslat bez náhledu. */
    val disabled: Boolean = false,
    /** Velký obrázek (`true`), malý (`false`), nebo podle serveru (`null`). */
    val largeMedia: Boolean? = null,
    /** Náhled nad textem zprávy místo pod ním. */
    val aboveText: Boolean = false,
    /**
     * Odkaz, ke kterému se náhled připojí; `null` = první v textu (rozhoduje server).
     *
     * Při psaní ho nastavuje jen VÝBĚR odkazu v sheetu a platí, dokud odkaz v textu stojí —
     * obrazovka ho zahodí, jakmile z textu zmizí ([TextLinkPreview.links]), jinak by se zpráva
     * odeslala s náhledem odkazu, který v ní už není. **Vynucená velikost bez adresy neplatí**
     * (TDLib `forceSmallMedia` i `forceLargeMedia` bez výslovné `url` ignoruje), takže ji při
     * odeslání doplní náhled, který uživatel právě vidí.
     */
    val url: String? = null,
) {
    val isDefault: Boolean get() = this == LinkPreviewOptions()
}

/** Kdy naplánovaná zpráva odejde. */
sealed interface MessageSchedule {
    /** V daný okamžik (sekundy od epochy). */
    data class At(val epochSeconds: Long) : MessageSchedule

    /** Jakmile bude protějšek online (jen soukromý chat, `MessageSchedulingStateSendWhenOnline`). */
    data object WhenOnline : MessageSchedule
}

/**
 * Jak zprávu odeslat: [silent] = protějšek nedostane zvuk ani vibraci (`disableNotification`),
 * [schedule] = neodejde hned, ale ve zvolený čas, [effectId] = efekt, který se nad zprávou
 * přehraje (0 = žádný; jen v soukromém chatu, viz [MessageEffect]).
 */
data class SendOptions(
    /**
     * Bez zvuku u příjemce. `false` neznamená „se zvukem": výchozí tichost chatu
     * ([ChatInfo.defaultSilent]) přidá TDLib sám a přebít ji nejde (viz [setDefaultSilent]).
     */
    val silent: Boolean = false,
    val schedule: MessageSchedule? = null,
    val effectId: Long = 0,
    /**
     * Zpráva do přímých zpráv kanálu odejde jako návrh příspěvku — zdarma a bez termínu
     * (`InputSuggestedPostInfo` bez ceny; placené návrhy aplikace neumí).
     */
    val suggestPost: Boolean = false,
)

/**
 * Navrhovaný příspěvek: odběratel ho pošle do přímých zpráv kanálu, správce ho schválí
 * (kanál ho zveřejní) nebo odmítne. Stav se mění updatem, zpráva zůstává.
 */
data class SuggestedPost(
    val state: SuggestedPostState,
    /** Cena v hvězdách; `null` = zdarma, nebo v TON ([tonCents]). */
    val stars: Long? = null,
    /** Cena v setinách TON; `null` = zdarma, nebo ve hvězdách. */
    val tonCents: Long? = null,
    /** Kdy se má zveřejnit (Unix); 0 = termín ještě není, zveřejní se po schválení. */
    val sendDate: Int = 0,
    /** Smí ho uživatel schválit (`canBeApproved`) — správce kanálu u čekajícího návrhu. */
    val canApprove: Boolean = false,
    val canDecline: Boolean = false,
)

enum class SuggestedPostState { Pending, Approved, Declined }

/**
 * Jak přeposlat.
 *
 * [hideSender] pošle zprávu jako KOPII: v cíli nebude „Přeposláno od …" a vypadá, jako by ji
 * napsal ten, kdo přeposílá. [hideCaptions] u kopie vynechá popisky médií; bez kopie ho TDLib
 * ignoruje, takže má smysl jen spolu s [hideSender].
 */
data class ForwardOptions(
    val hideSender: Boolean = false,
    val hideCaptions: Boolean = false,
    /** Přeposlat až ve zvolený čas — připomínka do Uložených zpráv; `null` = hned. */
    val schedule: MessageSchedule? = null,
    /** Bez zvuku u příjemce (jako [SendOptions.silent]). */
    val silent: Boolean = false,
)

/** Co jde u přeposlání nabídnout — viz [ConversationRepository.forwardCapabilities]. */
data class ForwardCapabilities(
    /** Všechny zprávy jdou zkopírovat (`canBeCopied`), takže jde skrýt odesílatele. */
    val canHideSender: Boolean = false,
    /** Aspoň jedna zpráva je médium s popiskem — jinak „skrýt popisky" nemá co skrýt. */
    val hasCaptions: Boolean = false,
)

/** Výsledek odeslání zprávy, jak ho oznámí TDLib. */
sealed interface SentMessageUpdate {

    /** [oldMessageId] je dočasné id, pod kterým zpráva vznikla; [message] má už skutečné. */
    data class Succeeded(val oldMessageId: Long, val message: ChatMessage) : SentMessageUpdate

    data class Failed(val oldMessageId: Long, val message: ChatMessage) : SentMessageUpdate
}

/**
 * Stav odeslání odchozí zprávy.
 *
 * Čtvrtý stav — „přečteno" — tu schválně není. Nepatří zprávě, ale chatu
 * ([ChatInfo.lastReadOutboxMessageId]); kdyby byl tady, musely by se při každém přečtení
 * přemapovat všechny zprávy v historii.
 */
/** Neodeslaná zpráva: jde poslat znovu, a proč neodešla. */
data class SendFailure(
    /**
     * Jde poslat znovu tak, jak je. Ne, když by to server odmítl zase: chce jinou citaci
     * (výběr citace při opakování Plume nemá) nebo zaplatit hvězdy (placené zprávy Plume neumí).
     */
    val canRetry: Boolean,
    /** Proč neodešla — věta pro uživatele, ne hláška od TDLib. */
    val reason: UiText,
    /** Zpráva s přibrzděným nahráváním — jestli se pošle znovu sama, říká [TransferMonitor.retrying]. */
    val upload: FailedUpload? = null,
) {
    /**
     * Důvod k zobrazení rovnou u výzvy „zkus to znovu". `null`, když ho neznáme (obecná věta by
     * nic neřekla) nebo když znovu poslat nejde — tam ho řekne ťuknutí.
     */
    val retryReason: UiText?
        get() = reason.takeIf { canRetry && it != UiText(Res.string.conversation_send_failed_unknown) }
}

enum class SendState {
    /** Odesílá se; server ještě nepotvrdil. */
    Sending,

    /** Doručeno na server. */
    Sent,

    Failed,
}

/** Typ samozničení zprávy (view-once nebo časovač). */
sealed interface SelfDestructType {
    /** Jednorázové zhlédnutí: po zavření zaniká. */
    data object Immediately : SelfDestructType

    /** Odpočet po zadaný počet sekund od otevření. */
    data class Timer(val seconds: Int) : SelfDestructType
}

/**
 * Efekt zprávy — animace, se kterou odesílatel zprávu poslal (`Message.effectId`).
 *
 * [emoji] je značka u zprávy; [animationFileId] je `.tgs`, který se přehraje nad ní. `null`, když
 * animace není v `.tgs` (Compottie jiný formát neumí) — pak zůstane jen značka.
 *
 * [premium] = efekt je prémiová samolepka (její „prémiová animace"), ne efekt reakce. Kreslí se
 * jinak velký: animace samolepky je navržená kolem samolepky, efekt reakce kolem malého emoji.
 */
data class MessageEffect(
    val id: Long,
    val emoji: String,
    val animationFileId: Int?,
    val premium: Boolean,
    /** Poslat ho smí jen účet s Premium (`MessageEffect.isPremium`); zobrazit ho vidí každý. */
    val needsPremium: Boolean = false,
)
