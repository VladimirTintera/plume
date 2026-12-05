package eu.tintera.plume.features.conversation

import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.telegram.CustomEmojiItem
import eu.tintera.plume.core.telegram.CustomEmojiSet
import eu.tintera.plume.core.telegram.CustomEmojiSetSample
import eu.tintera.plume.core.telegram.EmojiRepository
import eu.tintera.plume.core.telegram.GroupStickerSet
import eu.tintera.plume.core.telegram.StickerCategory
import eu.tintera.plume.core.telegram.StickerItem
import eu.tintera.plume.core.telegram.StickerQuery
import eu.tintera.plume.core.telegram.StickerRepository
import eu.tintera.plume.core.telegram.StickerSearchResult
import eu.tintera.plume.core.telegram.StickerSetSummary
import eu.tintera.plume.core.telegram.StickerSetSample
import eu.tintera.plume.ui.model.emojiClusterCount
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Záložka výběru samolepek. */
sealed interface StickerTab {
    data object Recent : StickerTab
    data object Favorites : StickerTab
    /** Populární sady k přidání. Nemá mřížku samolepek, ale seznam sad. */
    data object Trending : StickerTab
    data class Set(val summary: StickerSetSummary) : StickerTab
    /**
     * Sada skupiny, ve které se píše. Jen v té skupině a i nenainstalovaná — správci ji
     * nastavili pro všechny členy.
     */
    data class Group(val group: GroupStickerSet) : StickerTab
}

data class StickerPickerState(
    val tabs: List<StickerTab> = FIXED_TABS,
    /** `null`, dokud se nenačetly. */
    val recent: List<StickerItem>? = null,
    val favorites: List<StickerItem>? = null,
    /** Obsah už otevřených sad podle id. Chybějící sada se teprve načítá. */
    val sets: Map<Long, List<StickerItem>> = emptyMap(),
    /** Seznam záložek je úplný — dorazily i nainstalované sady. */
    val loaded: Boolean = false,
    /**
     * Id nainstalovaných sad. Ze záložek se vyčíst nedá: sada skupiny, kterou má uživatel
     * i nainstalovanou, má jen záložku skupiny (viz [stickerTabs]).
     */
    val installedSetIds: Set<Long> = emptySet(),
) {
    /** Samolepky záložky; `null`, dokud se její obsah načítá. */
    fun stickersOf(tab: StickerTab): List<StickerItem>? = when (tab) {
        StickerTab.Recent -> recent
        StickerTab.Favorites -> favorites
        // Trendy mají vlastní stránku se seznamem sad, mřížku samolepek nemají.
        StickerTab.Trending -> null
        is StickerTab.Set -> sets[tab.summary.id]
        is StickerTab.Group -> sets[tab.group.set.id]
    }
}

/**
 * Záložky, které jsou vždycky, před nainstalovanými sadami. Trendy hned za oblíbenými: na konci
 * za desítkami sad by je nikdo nenašel.
 */
private val FIXED_TABS = stickerTabs(emptyList(), group = null)

/**
 * Stav výběru samolepek.
 *
 * Vlastní ViewModel, ne kus `ConversationViewModel`: výběr je pro všechny chaty stejný a konverzace
 * z něj potřebuje jen výsledek — ťuknutou samolepku.
 *
 * Drží obsah **všech** záložek, ne jen vybrané: při swipu mezi záložkami je vidět i sousední stránka.
 * Obsah sady se ale načítá **až když se její stránka poprvé ukáže** ([load]) a drží se po dobu
 * života ViewModelu. Sad bývá desítky a načíst je všechny kvůli otevření výběru by bylo zbytečné.
 */
class StickerPickerViewModel(
    private val repository: StickerRepository,
    private val emojiRepository: EmojiRepository,
    private val settings: AppSettings,
) : ViewModel() {

    /**
     * Nedávno vybraná emoji, obyčejná i vlastní, v pořadí použití ([parseRecentEmoji]: obyčejná
     * jen z katalogu, uložené mohlo zůstat z jiné verze aplikace). Vlastní emoji ukazuje výběr
     * jen tam, kde je uživatel smí použít.
     */
    val recentEmojis: StateFlow<List<EmojiEntry>> = settings.recentEmojis
        .map { list -> list.mapNotNull(::parseRecentEmoji) }
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            settings.recentEmojis.value.mapNotNull(::parseRecentEmoji),
        )

    fun recordEmoji(emoji: String) = settings.recordRecentEmoji(emoji)

    /** Vlastní emoji do nedávných, mezi obyčejná (viz [recentKey]). */
    fun recordCustomEmoji(item: CustomEmojiItem) {
        if (item.emoji.isNotEmpty()) settings.recordRecentEmoji(item.recentKey())
    }

    /** Zvolené odstíny pleti: základ → varianta. */
    val skinTones: StateFlow<Map<String, String>> = settings.emojiSkinTones

    /** Zapamatuje odstín pro emoji; výchozí podoba (základ) zvolený odstín zruší. */
    fun setSkinTone(base: String, variant: String) = settings.setEmojiSkinTone(base, variant.takeIf { it != base })

    private val setContents = MutableStateFlow<Map<Long, List<StickerItem>>>(emptyMap())

    /** Sada skupiny, ve které se píše; `loaded` až po dotazu (i když žádná není). */
    private val group = MutableStateFlow(GroupSetLookup())

    /** Chat, pro který se sada skupiny zjišťuje — ať se při každém otevření výběru neptá znovu. */
    private var groupChatId: Long? = null

    /**
     * Zjistí sadu skupiny [chatId]. Dotaz bývá lokální (plné údaje skupiny už načetla
     * konverzace), ale může jít na server; výběr na něj čeká kvůli pořadí záložek (viz
     * [StickerPickerState.loaded]), proto má strop. Co nestihne, to se v tomhle otevření neukáže.
     */
    fun loadGroupSet(chatId: Long) {
        if (groupChatId == chatId) return
        groupChatId = chatId
        group.value = GroupSetLookup()
        viewModelScope.launch {
            val found = withTimeoutOrNull(GROUP_SET_TIMEOUT_MS) { repository.groupStickerSet(chatId) }
            if (groupChatId == chatId) group.value = GroupSetLookup(loaded = true, set = found)
        }
    }

    /** Sady, jejichž načítání už běží — aby dvě stránky nenačítaly totéž dvakrát. */
    private val loading = mutableSetOf<Long>()

    private val searchRequest = MutableStateFlow<StickerSearchRequest>(StickerSearchRequest.Typed("", emptyList()))

    /**
     * Výsledek hledání.
     *
     * Hledá se až po krátké pauze v psaní, ne na každý znak — veřejné hledání jde na server.
     * `transformLatest` rozepsané hledání zahodí, jakmile se text změní, takže pomalá odpověď na
     * „ko" nepřepíše výsledky pro „kočka". Kategorie se hledá hned: ťuknutí je hotový dotaz.
     */
    val search: StateFlow<StickerSearchState> = searchRequest
        .debounce { if (it is StickerSearchRequest.Typed && it.text.isNotBlank()) SEARCH_DEBOUNCE_MS else 0L }
        .distinctUntilChanged()
        .transformLatest { request ->
            val query = request.toQuery()
            if (query == null) {
                emit(StickerSearchState.Idle)
                return@transformLatest
            }
            emit(StickerSearchState.Searching)
            emit(StickerSearchState.Results(repository.search(query)))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), StickerSearchState.Idle)

    /**
     * Kategorie pod polem hledání. Jednou za život ViewModelu: TDLib je drží v lokální databázi
     * a mění se jen s novou sadou kategorií od Telegramu, ne během jednoho otevření výběru.
     */
    val categories: StateFlow<List<StickerCategory>> = flow { emit(repository.categories()) }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    /** Hledání podle kategorie. Text v poli tím zmizí — obojí naráz se hledat nedá. */
    fun searchCategory(category: StickerCategory) {
        searchRequest.value = StickerSearchRequest.Category(category.emojis)
    }

    private val emojiRequest = MutableStateFlow(SearchRequest("", emptyList()))

    /**
     * Hledání emoji podle slov. Stejný debounce a `transformLatest` jako u samolepek. Výsledky se
     * zúží na emoji z katalogu — TDLib zná i novější, které by systémové písmo neumělo nakreslit.
     */
    val emojiSearch: StateFlow<EmojiSearchState> = emojiRequest
        .debounce { if (it.text.isBlank()) 0L else SEARCH_DEBOUNCE_MS }
        .distinctUntilChanged()
        .transformLatest { request ->
            val text = request.text.trim()
            if (text.isEmpty()) {
                emit(EmojiSearchState.Idle)
                return@transformLatest
            }
            emit(EmojiSearchState.Searching)
            val found = emojiRepository.searchEmojis(text, request.languageCodes).mapNotNull(::catalogEmoji).distinct()
            // Vlastní emoji z nainstalovaných sad jen tam, kde je smí uživatel poslat.
            val chatId = customEmojiChatId
            val custom = if (_customEmojiAllowed.value && chatId != null) {
                repository.searchCustomEmoji(text, found, chatId)
            } else {
                emptyList()
            }
            emit(EmojiSearchState.Results(found, custom))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), EmojiSearchState.Idle)

    fun searchEmoji(text: String, languageCodes: List<String>) {
        emojiRequest.value = SearchRequest(text, languageCodes)
    }

    /** Text hledání. Jazyk zařízení určuje, jak se slova převedou na emoji. */
    fun search(text: String, languageCodes: List<String>) {
        searchRequest.value = StickerSearchRequest.Typed(text, languageCodes)
    }

    val state: StateFlow<StickerPickerState> = combine(
        repository.installedSets(),
        repository.recentStickers(),
        repository.favoriteStickers(),
        setContents,
        group,
    ) { sets, recent, favorites, contents, group ->
        val groupSet = group.set
        StickerPickerState(
            tabs = stickerTabs(sets, groupSet),
            recent = recent,
            favorites = favorites,
            sets = contents,
            loaded = group.loaded,
            installedSetIds = sets.mapTo(HashSet()) { it.id },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), StickerPickerState())

    /**
     * Přidá samolepku do oblíbených, nebo ji odebere. Stav se lokálně nepřepisuje — potvrzení
     * dorazí updatem a přepočítá záložku Oblíbené i hvězdičku.
     */
    fun toggleFavorite(sticker: StickerItem) {
        val favorite = state.value.favorites.orEmpty().any { it.sendFileId == sticker.sendFileId }
        viewModelScope.launch { repository.setFavorite(sticker.sendFileId, !favorite) }
    }

    /**
     * Trendy. Vlastní tok s `WhileSubscribed`, mimo [state]: jdou na server, takže se načtou,
     * až když si je někdo opravdu otevře — ne při každém otevření výběru.
     */
    val trending: StateFlow<List<StickerSetSample>?> = repository.trendingSets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    fun installSet(setId: Long) {
        viewModelScope.launch { repository.setInstalled(setId, installed = true) }
    }

    private val _customEmojiAllowed = MutableStateFlow(false)

    /** Výběr emoji nabízí vlastní emoji ([StickerRepository.canUseCustomEmoji]). */
    val customEmojiAllowed: StateFlow<Boolean> = _customEmojiAllowed

    private var customEmojiChatId: Long? = null

    /** Zjistí, jestli smí uživatel v chatu [chatId] posílat vlastní emoji. */
    fun checkCustomEmoji(chatId: Long) {
        if (customEmojiChatId == chatId) return
        customEmojiChatId = chatId
        viewModelScope.launch { _customEmojiAllowed.value = repository.canUseCustomEmoji(chatId) }
    }

    /** Nainstalované sady vlastních emoji — záložky ve výběru emoji (jen kde je smí uživatel použít). */
    val customEmojiSets: StateFlow<List<CustomEmojiSet>> = repository.customEmojiSets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val customEmojiContents = MutableStateFlow<Map<Long, List<CustomEmojiItem>>>(emptyMap())

    /** Obsah už otevřených sad vlastních emoji podle id. */
    val customEmoji: StateFlow<Map<Long, List<CustomEmojiItem>>> = customEmojiContents

    private val customEmojiLoading = mutableSetOf<Long>()

    /** Načte obsah sady vlastních emoji, až se její stránka ukáže. */
    fun loadCustomEmoji(setId: Long) {
        if (setId in customEmojiContents.value || !customEmojiLoading.add(setId)) return
        viewModelScope.launch {
            val items = repository.customEmojiSet(setId).getOrDefault(emptyList())
            customEmojiContents.update { it + (setId to items) }
            customEmojiLoading.remove(setId)
        }
    }

    /** Populární sady vlastních emoji; načtou se až s otevřením záložky „+". */
    val trendingCustomEmoji: StateFlow<List<CustomEmojiSetSample>?> = repository.trendingCustomEmojiSets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /** Trendy byly vidět — Telegram je přestane hlásit jako nové. */
    fun markTrendingViewed(sets: List<StickerSetSample>) {
        viewModelScope.launch { repository.markTrendingViewed(sets.map { it.id }) }
    }

    /**
     * Odebere samolepku z nedávných. Lokálně se nic nepřepisuje — potvrzení dorazí updatem
     * a samolepka z mřížky odejde animací, jako odebraná oblíbená.
     */
    fun removeRecent(sticker: StickerItem) {
        viewModelScope.launch { repository.removeRecent(sticker.sendFileId) }
    }

    fun clearRecent() {
        viewModelScope.launch { repository.clearRecent() }
    }

    /** Záložka, na které byl uživatel naposledy; čte se jednou, při otevření výběru. */
    val lastTabKey: String? get() = settings.lastStickerTab.value

    /** Uživatel dosedl na záložku — příště se výběr otevře na ní. */
    fun rememberTab(key: String) {
        if (key != settings.lastStickerTab.value) settings.setLastStickerTab(key)
    }

    /** Stránka záložky se ukázala. Nedávné a oblíbené jsou živé toky, načítá se jen sada. */
    fun load(tab: StickerTab) {
        val setId = when (tab) {
            is StickerTab.Set -> tab.summary.id
            is StickerTab.Group -> tab.group.set.id
            else -> return
        }
        if (setId in setContents.value || !loading.add(setId)) return

        viewModelScope.launch {
            // Neúspěch se ukáže jako prázdná sada — výběr kvůli jedné sadě nezavíráme chybou.
            val stickers = repository.stickerSet(setId).getOrDefault(emptyList())
            setContents.update { it + (setId to stickers) }
            loading.remove(setId)
        }
    }

    /*
     * Obsah sad se načítá jednou ([load], [loadCustomEmoji]) a výběr žije s konverzací. Když
     * autor do sady přidá samolepku nebo ji přejmenuje, TDLib pošle `UpdateStickerSet` —
     * načtená sada se přečte znovu, jinak by zůstala stará až do odchodu z chatu. Nenačtené
     * sady se nechají být, načtou se s první návštěvou.
     */
    init {
        viewModelScope.launch {
            repository.changedSets().collect { setId ->
                if (setId in setContents.value) {
                    repository.stickerSet(setId).onSuccess { stickers -> setContents.update { it + (setId to stickers) } }
                }
                if (setId in customEmojiContents.value) {
                    repository.customEmojiSet(setId).onSuccess { items -> customEmojiContents.update { it + (setId to items) } }
                }
            }
        }
    }

    private data class SearchRequest(val text: String, val languageCodes: List<String>)

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L

        /** Jak dlouho výběr čeká na sadu skupiny, než se otevře bez ní. */
        const val GROUP_SET_TIMEOUT_MS = 1_500L

        /** Pauza v psaní, po které se hledá. */
        const val SEARCH_DEBOUNCE_MS = 300L

    }
}

/** Výsledek dotazu na sadu skupiny. */
private data class GroupSetLookup(val loaded: Boolean = false, val set: GroupStickerSet? = null)

/**
 * Záložky v pořadí: Nedávné, Oblíbené, sada skupiny, Trendy, nainstalované sady.
 *
 * Sada skupiny hned za Oblíbenými — TDLib ji chce „před sadami uživatele" a v té skupině je
 * nejčastější volbou. Když ji má uživatel i nainstalovanou, mezi sadami se znovu neukáže:
 * dvě záložky s týmž obsahem by jen mátly.
 */
internal fun stickerTabs(installed: List<StickerSetSummary>, group: GroupStickerSet?): List<StickerTab> =
    buildList {
        add(StickerTab.Recent)
        add(StickerTab.Favorites)
        group?.let { add(StickerTab.Group(it)) }
        add(StickerTab.Trending)
        installed.filter { it.id != group?.set?.id }.mapTo(this) { StickerTab.Set(it) }
    }

/** Co se v samolepkách hledá: napsaný text, nebo ťuknutá kategorie. */
internal sealed interface StickerSearchRequest {
    data class Typed(val text: String, val languageCodes: List<String>) : StickerSearchRequest
    data class Category(val emojis: String) : StickerSearchRequest
}

/**
 * Dotaz pro repository, nebo `null`, když se nehledá. Napsaná emoji se hledají jako emoji,
 * cokoli jiného jako slovo (a tím i jako název sady).
 */
internal fun StickerSearchRequest.toQuery(): StickerQuery? = when (this) {
    is StickerSearchRequest.Category -> StickerQuery.Emoji(emojis).takeIf { emojis.isNotBlank() }
    is StickerSearchRequest.Typed -> {
        val trimmed = text.trim()
        when {
            trimmed.isEmpty() -> null
            trimmed.emojiClusterCount(MAX_SEARCH_EMOJI) > 0 -> StickerQuery.Emoji(trimmed)
            else -> StickerQuery.Text(trimmed, languageCodes)
        }
    }
}

/** Kolik emoji v hledání se ještě bere jako hledání podle emoji. */
private const val MAX_SEARCH_EMOJI = 10

sealed interface EmojiSearchState {
    data object Idle : EmojiSearchState
    data object Searching : EmojiSearchState
    data class Results(val emojis: List<String>, val custom: List<CustomEmojiItem> = emptyList()) : EmojiSearchState
}

sealed interface StickerSearchState {
    /** Nehledá se — výběr ukazuje záložky. */
    data object Idle : StickerSearchState
    data object Searching : StickerSearchState
    data class Results(val result: StickerSearchResult) : StickerSearchState
}
