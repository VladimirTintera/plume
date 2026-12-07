package eu.tintera.plume.features.profile

import eu.tintera.plume.core.telegram.CollectibleInfo
import eu.tintera.plume.core.telegram.CollectibleItem
import eu.tintera.plume.core.telegram.StoryAlbum
import eu.tintera.plume.core.telegram.ActiveStories
import eu.tintera.plume.core.telegram.ProfileGift
import eu.tintera.plume.core.telegram.GiftCollection
import eu.tintera.plume.core.navigation.ContactOffers
import eu.tintera.plume.core.telegram.SharedMediaPositions
import eu.tintera.plume.core.telegram.mergeCalendarDays
import eu.tintera.plume.core.telegram.MediaCalendarPage
import eu.tintera.plume.core.telegram.CalendarDayMedia
import eu.tintera.plume.core.telegram.RelatedChat
import eu.tintera.plume.core.telegram.NO_ARTICLE_MEDIA
import eu.tintera.plume.core.telegram.ChatProfile
import eu.tintera.plume.core.telegram.MemberDetail
import eu.tintera.plume.core.telegram.Presence
import eu.tintera.plume.core.telegram.ProfileKind
import eu.tintera.plume.core.telegram.MEMBERS_PAGE_SIZE
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.SharedMediaCounts
import eu.tintera.plume.core.telegram.SharedMediaKind
import eu.tintera.plume.core.telegram.ChatNotificationPrefs

/** Kalendář médií: načtené dny od nejnovějšího a kde pokračovat ke starším. */
data class MediaCalendarState(
    val days: List<CalendarDayMedia> = emptyList(),
    val loading: Boolean = false,
    val reachedEnd: Boolean = false,
    val nextFromMessageId: Long = 0,
) {
    /**
     * Stránka od serveru přidaná k načteným dnům ([mergeCalendarDays]). Konec je prázdná
     * stránka — a pro jistotu i stránka, po které by se pokračovalo od téže zprávy znovu.
     */
    fun withPage(page: MediaCalendarPage): MediaCalendarState = copy(
        days = mergeCalendarDays(days, page.days),
        loading = false,
        reachedEnd = page.reachedEnd || page.nextFromMessageId == nextFromMessageId,
        nextFromMessageId = page.nextFromMessageId,
    )
}

/** Id skladby z hudby v profilu ve frontě hudby: záporné, ať se nepotká s id zpráv chatu. */
fun profileAudioKey(fileId: Int): Long = -fileId.toLong()

/** Položky v sheetu „z Fragmentu" a co o nich server řekl; chybějící = ještě se načítá. */
data class CollectibleSheet(
    val items: List<CollectibleItem>,
    val infos: Map<CollectibleItem, CollectibleInfo> = emptyMap(),
    val failed: Set<CollectibleItem> = emptySet(),
)

data class ChatProfileState(
    val profile: ChatProfile? = null,
    /** Hudba v profilu; `null` = žádná (nebo ji uživatel skrývá). */
    val profileAudios: List<MessageMedia.Audio>? = null,
    val loading: Boolean = true,
    /** Načtení členové; prázdné = nejsou, nenašli se, nebo je server nevydal. */
    val members: MemberList = MemberList(),
    /** Text v poli hledání členů — může předbíhat [MemberList.query], dokud server neodpoví. */
    val memberQuery: String = "",
    val presence: Presence? = null,
    /** `null`, dokud chat repository nezná — tlačítko se pak nekreslí. */
    val muted: Boolean? = null,
    /** Upozornění chatu i s tím, co přebírá z výchozího nastavení; `null` = řádek se nekreslí. */
    val notifications: ChatNotificationPrefs? = null,
    val notificationSheet: Boolean = false,
    /** Otevřený výběr doby automatického mazání. */
    val autoDeleteSheet: Boolean = false,
    /** `null`, dokud počty nedorazí; teprve podle nich se vykreslí záložky. */
    val counts: SharedMediaCounts? = null,
    /** Společné skupiny s uživatelem; `null` = nenačtené nebo se nehodí (záložka se nekreslí). */
    val commonGroups: List<RelatedChat>? = null,
    /** Podobné kanály; `null` = nenačtené nebo nejde o kanál. */
    val similarChannels: List<RelatedChat>? = null,
    /** Dárky v profilu; `null` = žádné nebo se ještě nenačetly (záložka se nekreslí). */
    val gifts: ProfileGifts? = null,
    /** Příběhy, které autor nechal v profilu; `null` = nenačtené (záložka se nekreslí). */
    val profileStories: ProfileStories? = null,
    /** Aktivní příběhy chatu — lem kolem avataru v hlavičce; `null` = žádné. */
    val activeStories: ActiveStories? = null,
    /** Dárek otevřený v sheetu. */
    val openGift: ProfileGift? = null,
    /** Ukázky mini aplikace bota (fotky a videa); prázdné = žádné. */
    val appPreviews: List<MessageMedia> = emptyList(),
    /** Sběratelská jména nebo číslo otevřené v sheetu „z Fragmentu". */
    val collectible: CollectibleSheet? = null,
    /** Načtený obsah záložek; chybějící klíč = záložka se ještě neukázala. */
    val shared: Map<SharedMediaKind, SharedMediaTab> = emptyMap(),
    /** Text v poli hledání záložky — může předbíhat [SharedMediaTab.query], dokud server neodpoví. */
    val sharedQueries: Map<SharedMediaKind, String> = emptyMap(),
    /** Průběh stahování souboru podle `fileId`, dokud se neotevře. */
    val documentDownloads: Map<Int, Float> = emptyMap(),
    val error: UiText? = null,
    /** Jednorázová událost: otevřít chat (člen skupiny). */
    val openChat: Long? = null,
    /**
     * Profil otevřený z kontaktního odkazu (`t.me/contact/…`, QR kód): „Přidat do kontaktů" je
     * hlavní akce nad dlaždicemi, dokud člověk v kontaktech není. Viz `ContactOffers`.
     */
    val offerContact: Boolean = false,
    /** Jednorázová událost: otevřít prohlížeč médií na této zprávě (u článku na jeho médiu). */
    val openMedia: MediaTarget? = null,
    /** Řídké pozice Médií pro rychlé rolování; `null` = nejsou (málo médií, nenačtené). */
    val mediaPositions: SharedMediaPositions? = null,
    /** Otevřený kalendář médií po dnech; `null` = zavřený. */
    val mediaCalendar: MediaCalendarState? = null,
    /** Člen s otevřenou nabídkou akcí; `null` = nabídka není. */
    val memberSheet: MemberDetail? = null,
    /** Člen, u kterého se potvrzuje vyhození. */
    val memberBan: MemberDetail? = null,
    /** Člen, kterému se mění štítek. */
    val memberTag: MemberDetail? = null,
    /** Člen, kterému se předává vlastnictví; dialog se ptá na heslo. */
    val memberTransfer: MemberDetail? = null,
    /** Převod běží — tlačítko v dialogu se nesmí dát zmáčknout podruhé. */
    val transferBusy: Boolean = false,
    /** Jednorázová událost: otevřít obrazovku práv správce nebo omezení. */
    val openMemberRights: MemberRightsTarget? = null,
) {
    /**
     * Které záložky mají být. Členové jsou první, pak jen ty druhy obsahu, které v chatu jsou —
     * prázdná záložka by byla slib, který chat nesplní. Dokud počty nedorazí, nejsou žádné:
     * záložka, která by po chvíli zmizela, vypadá jako chyba.
     */
    val tabs: List<ProfileTab>
        get() {
            val counts = counts ?: return emptyList()
            return buildList {
                if (profile?.canListMembers == true) add(ProfileTab.Members)
                SharedMediaKind.entries.forEach { kind ->
                    if (counts.of(kind) > 0) add(ProfileTab.Shared(kind))
                }
                // Na konci: dorazí samostatným dotazem a záložka přidaná doprostřed by posunula
                // tu, na které uživatel zrovna stojí.
                if (!commonGroups.isNullOrEmpty()) add(ProfileTab.CommonGroups)
                if (!similarChannels.isNullOrEmpty()) add(ProfileTab.Similar(bots = profile?.kind == ProfileKind.Bot))
                // Záložka zůstane i nad prázdnou nebo právě načítanou sbírkou — jinak by při
                // přepnutí sbírky zmizela a pager by uskočil jinam.
                // Ověřeno na emulátoru: s podmínkou jen na položky záložka při návratu na „Vše"
                // zmizela a pager uskočil na Příběhy. Se sbírkami je přepínání vždycky.
                if (gifts != null && (gifts.items.isNotEmpty() || gifts.collections.isNotEmpty() || gifts.collectionId != null)) add(ProfileTab.Gifts)
                if (profileStories?.available == true) add(ProfileTab.Stories)
            }
        }

    /**
     * Hledání členů se nabízí jen tam, kde se nevejdou na jednu stránku — u skupiny o pár lidech
     * by pole jen ubíralo místo. A ne ve skupině se skrytými členy: hledalo by jen mezi správci. Rozepsané hledání se ale neschová, ani kdyby se počet změnil.
     */
    val memberSearchAvailable: Boolean
        get() = profile?.membersHidden != true &&
            ((profile?.memberCount ?: 0) > MEMBERS_PAGE_SIZE || memberQuery.isNotEmpty())

    /** Nabídnout nad záložkou [kind] hledání? Viz [offersSharedSearch]. */
    fun sharedSearchAvailable(kind: SharedMediaKind): Boolean =
        offersSharedSearch(kind, counts?.of(kind) ?: 0, sharedQueries[kind].orEmpty())

    /** Zpráva z načtených záložek — pro otevření souboru nemusíme vědět, ze které je. */
    fun sharedMessage(messageId: Long): ChatMessage? =
        shared.values.firstNotNullOfOrNull { tab -> tab.messages.firstOrNull { it.id == messageId } }
}

/** Kam vede „Upravit práva": [admin] `true` = práva správce, `false` = omezení člena. */
data class MemberRightsTarget(val userId: Long, val admin: Boolean)

/** Záložka profilu. Členové jsou vlastní druh, ne sdílený obsah. */
sealed interface ProfileTab {
    data object Members : ProfileTab
    data class Shared(val kind: SharedMediaKind) : ProfileTab

    /** Skupiny, ve kterých je člověk i účet. Jen profil uživatele a bota. */
    data object CommonGroups : ProfileTab

    /** Kanály podobné kanálu, nebo boti podobní botovi ([bots]). */
    data class Similar(val bots: Boolean) : ProfileTab

    /** Dárky vystavené v profilu člověka nebo kanálu. */
    data object Gifts : ProfileTab

    /** Příběhy, které autor nechal v profilu (i vypršelé). */
    data object Stories : ProfileTab
}

/**
 * Načtené příběhy profilu — všechny, nebo jednoho alba ([albumId]); připnuté jdou první (tak je
 * vrací server, jen u všech).
 */
data class ProfileStories(
    val items: List<MessageMedia.Story> = emptyList(),
    val total: Int = 0,
    val pinnedIds: Set<Int> = emptySet(),
    val hasMore: Boolean = true,
    val loading: Boolean = false,
    /** Alba autora; prázdné = čipy se nekreslí. */
    val albums: List<StoryAlbum> = emptyList(),
    /** Vybrané album; `null` = všechny příběhy. */
    val albumId: Int? = null,
    /** Autor má v profilu nějaké příběhy nebo alba — záložka se ukáže a už nezmizí. */
    val available: Boolean = false,
)

/** Načtené dárky profilu; [nextOffset] `null` = všechny. */
data class ProfileGifts(
    val items: List<ProfileGift> = emptyList(),
    val total: Int = 0,
    val nextOffset: String? = null,
    val loading: Boolean = false,
    /** Sbírky majitele; prázdné = čipy se nekreslí. Bez prázdných sbírek. */
    val collections: List<GiftCollection> = emptyList(),
    /** Vybraná sbírka; `null` = všechny dárky v profilu. */
    val collectionId: Int? = null,
)

/** Co otevřít v prohlížeči: zpráva, u článku i pořadí média (`NO_ARTICLE_MEDIA` = příloha zprávy). */
data class MediaTarget(val messageId: Long, val articleMedia: Int = NO_ARTICLE_MEDIA)
