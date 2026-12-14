package eu.tintera.plume.core.telegram

/**
 * Náhled odkazu pod textem zprávy.
 *
 * Skládá ho **server**, ne klient — Telegram stránku stáhne sám a klient dostane hotová data.
 * Nikam se proto nepřipojujeme a nic se nestahuje kromě obrázku, který k náhledu server přiložil.
 *
 * Prázdné řetězce se převádějí na `null`, aby UI nemuselo rozlišovat „chybí" a „je prázdné".
 */
data class LinkPreview(
    val url: String,
    val siteName: String?,
    val title: String?,
    val description: String?,
    val photo: MessageMedia.Photo?,
    /**
     * Obrázek přes celou šířku náhledu, ne malý čtverec vedle textu. Rozhoduje odesílatel
     * (Telegram mu to nabízí při psaní), takže se to jen respektuje.
     */
    val largePhoto: Boolean,
    /**
     * Náhled patří NAD text zprávy, ne pod něj. Rozhoduje odesílatel (Telegram mu to nabízí
     * při psaní), takže se to jen respektuje — stejně jako [largePhoto].
     */
    val showAboveText: Boolean,
    /**
     * Server má obrázek ve dvou velikostech, takže při psaní jde vybrat velký nebo malý
     * (`hasLargeMedia`). U přijaté zprávy nic neznamená.
     */
    val canChangeSize: Boolean = false,
    /**
     * Odkaz vede na video (YouTube, Vimeo…: `LinkPreviewTypeVideo` nebo vložený přehrávač).
     * Čas „1:23" v odpovědi na takovou zprávu ho otevře od toho místa — TDLib entitu času u něj
     * vyrobí stejně jako u videa poslaného přímo.
     */
    val isVideo: Boolean = false,
    /** Stránka má Instant View (`instantViewVersion > 0`) — jde přečíst v aplikaci, bez prohlížeče. */
    val instantView: Boolean = false,
    /**
     * Kam vede odkaz na Telegram (`t.me/…`): kanál, skupina, člověk, sada samolepek…; `null`
     * u běžné stránky. Odkaz na Telegram je v Telegramu nejčastější odkaz vůbec, a bez toho byl
     * jeho náhled jen text — bez profilovky i bez slova, co se po ťuknutí otevře.
     */
    val target: LinkPreviewTarget? = null,
    /** Ukázka sady samolepek (nejvýš [LINK_PREVIEW_STICKERS]), nebo odkazovaná samolepka. */
    val stickers: List<MessageMedia.Sticker> = emptyList(),
) {
    /** Obrázek je profilovka (kanál, skupina, člověk, bot): kreslí se v kruhu a nikdy přes celou šířku. */
    val roundPhoto: Boolean get() = target?.avatar == true
}

/**
 * Cíl odkazu na Telegram v náhledu (`LinkPreviewType*` od TDLib). Náhled podle něj řekne, co se
 * po ťuknutí otevře („Zobrazit kanál", „Napsat zprávu"), a profilovku nakreslí v kruhu ([avatar]).
 */
enum class LinkPreviewTarget(val avatar: Boolean) {
    Channel(avatar = true),
    Group(avatar = true),
    User(avatar = true),
    Bot(avatar = true),
    /** Odkaz na boost kanálu nebo skupiny. */
    Boost(avatar = true),
    Stickers(avatar = false),
    /** Mini aplikace bota (`t.me/bot/app`, `?startapp`). */
    App(avatar = false),
    Message(avatar = false),
    Story(avatar = false),
    /** Odkaz, kterým vlastník bota zve lidi do chatu s ním (`t.me/bot?botinvite`). */
    BotInvite(avatar = false),
}

/** Kolik samolepek ukáže náhled odkazu na sadu — víc se do řádku popisu nevejde. */
const val LINK_PREVIEW_STICKERS = 4

/**
 * Rozmazaný náhled obrázku, který přišel rovnou se zprávou (`minithumbnail` v TDLib).
 *
 * Malý JPEG, zhruba 40 px na delší straně, přímo v datech zprávy — nic se nestahuje, takže je
 * k dispozici v prvním snímku, dřív než jakýkoli soubor. Místo šedé plochy ukáže barvy a obrys
 * snímku, než dorazí náhled nebo ostrá verze.
 *
 * **Není to data class kvůli `equals`.** `ByteArray` se v data class porovnává podle
 * reference, takže by každé nové namapování téže zprávy vypadalo jako změna a seznam by
 * přestal přeskakovat nezměněné položky.
 *
 * **Pro Compose je stabilní z `client/shared/compose-stability.conf`**, ne z `@Immutable`:
 * `core/telegram` Compose neimportuje. `jpeg` se proto nikde nesmí měnit.
 */
class Minithumbnail(val jpeg: ByteArray, val width: Int, val height: Int) {
    override fun equals(other: Any?) = other is Minithumbnail &&
        width == other.width && height == other.height && jpeg.contentEquals(other.jpeg)

    override fun hashCode() = 31 * (31 * width + height) + jpeg.contentHashCode()
}
