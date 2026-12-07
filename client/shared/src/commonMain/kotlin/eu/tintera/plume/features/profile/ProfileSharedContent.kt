package eu.tintera.plume.features.profile

import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.NO_ARTICLE_MEDIA
import eu.tintera.plume.core.telegram.SharedMediaKind
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.profile_shared_failed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource

/**
 * Sdílený obsah v profilu: záložky (první a další stránka, hledání, skok rychlým rolováním
 * a novější zprávy nad oknem), kalendář médií a otevření média v prohlížeči.
 *
 * Část [ChatProfileViewModel] — ten na ni deleguje.
 */
internal class ProfileSharedContent(
    private val chatId: Long,
    private val state: MutableStateFlow<ChatProfileState>,
    private val scope: CoroutineScope,
    private val conversations: ConversationRepository,
    private val logger: Logger,
) {
    /** Rozběhnuté čtení první stránky po záložkách; nové hledání to předchozí zruší. */
    private val sharedJobs = mutableMapOf<SharedMediaKind, Job>()

    /** Rozběhnuté dotahování další stránky po záložkách; nové hledání ho zruší taky. */
    private val moreSharedJobs = mutableMapOf<SharedMediaKind, Job>()

    /**
     * První stránka záložky. Volá se, až když se stránka poprvé ukáže — záložek je několik
     * a dotazovat se dopředu na všechny by znamenalo tři dotazy za každé otevření profilu.
     */
    fun loadShared(kind: SharedMediaKind) {
        if (state.value.shared[kind] != null) return
        loadFirstShared(kind, query = "")
        if (kind == SharedMediaKind.Media && offersFastScroll(state.value.counts?.media ?: 0)) loadMediaPositions()
    }

    /**
     * Řídké pozice Médií pro rychlé rolování; čtou se jednou s první stránkou. Bez nich se úchyt
     * neukáže — mřížka se dál roluje prstem, nic se nerozbije.
     */
    fun loadMediaPositions() {
        scope.launch {
            conversations.sharedMediaPositions(chatId, SharedMediaKind.Media)
                .onSuccess { positions -> state.update { it.copy(mediaPositions = positions) } }
                .onFailure { failure -> logger.w(failure) { "Pozice médií pro rychlé rolování se nepodařilo načíst." } }
        }
    }

    /**
     * Skok rychlým rolováním na zprávu [messageId] na pozici [position] (od nejnovější).
     *
     * Blízko začátku se načte seznam od nejnovější jako vždy a mřížka na zprávu jen doroluje.
     * Dál se načte OKNO kolem ní ([SharedMediaTab.withWindow]) — pár novějších nad ní, zbytek
     * stránky starších pod ní — a nahradí celý seznam, jako skok na zprávu v konverzaci.
     * Načítat stovky stránek, než se k ní dojde, by trvalo a stálo data.
     */
    fun jumpShared(kind: SharedMediaKind, messageId: Long, position: Int) {
        val tab = state.value.shared[kind] ?: return
        if (tab.messages.any { it.id == messageId }) {
            state.update { it.copy(shared = it.shared + (kind to tab.copy(scrollTo = messageId))) }
            return
        }
        moreSharedJobs[kind]?.cancel()
        sharedJobs[kind]?.cancel()
        sharedJobs[kind] = scope.launch {
            val nearNewest = position < JUMP_WINDOW_NEWER
            val result = if (nearNewest) {
                conversations.sharedMedia(chatId, kind)
            } else {
                conversations.sharedMedia(chatId, kind, fromMessageId = messageId, offset = -JUMP_WINDOW_NEWER)
            }
            ensureActive()
            result
                .onSuccess { page ->
                    state.update { state ->
                        val current = state.shared[kind] ?: SharedMediaTab()
                        val next = if (nearNewest) {
                            current.withFirstPage(query = "", page).copy(scrollTo = messageId)
                        } else {
                            current.withWindow(messageId, page)
                        }
                        state.copy(shared = state.shared + (kind to next))
                    }
                }
                .onFailure { failure -> sharedFailed(kind, query = "", failure) }
        }
    }

    /** Novější zprávy nad oknem po skoku; spouští je mřížka, když se dorolovalo k jeho začátku. */
    fun loadNewerShared(kind: SharedMediaKind) {
        val tab = state.value.shared[kind] ?: return
        if (!tab.canLoadNewer) return
        val from = tab.messages.first().id
        state.update { it.copy(shared = it.shared + (kind to tab.copy(loadingNewer = true))) }
        scope.launch {
            conversations.sharedMedia(chatId, kind, fromMessageId = from, offset = -SHARED_NEWER_PAGE)
                .onSuccess { page ->
                    state.update { state ->
                        val current = state.shared[kind] ?: return@update state
                        state.copy(shared = state.shared + (kind to current.withNewerPage(from, page)))
                    }
                }
                .onFailure { failure ->
                    logger.w(failure) { "Novější média se nepodařilo načíst." }
                    // Jako by okno k nejnovější došlo: nezkoušet to s každým scrollem znovu.
                    state.update { state ->
                        val current = state.shared[kind] ?: return@update state
                        state.copy(shared = state.shared + (kind to current.copy(loadingNewer = false, reachedNewest = true)))
                    }
                }
        }
    }

    /** Mřížka na zprávu po skoku dorolovala. */
    fun consumeSharedScroll(kind: SharedMediaKind) {
        state.update { state ->
            val current = state.shared[kind] ?: return@update state
            state.copy(shared = state.shared + (kind to current.copy(scrollTo = null)))
        }
    }

    /**
     * Hledání v záložce. Text drží pole samo; sem jde kvůli dotazu na server, s pauzou, aby se
     * neptalo na každé písmeno. Do té doby zůstávají předchozí výsledky — seznam by jinak při
     * každém znaku problikl načítáním. Totéž co hledání členů.
     */
    fun searchShared(kind: SharedMediaKind, query: String) {
        state.update { it.copy(sharedQueries = it.sharedQueries + (kind to query)) }
        val search = query.trim()
        if (search == state.value.shared[kind]?.query && sharedJobs[kind]?.isActive != true) return
        loadFirstShared(kind, search, delayed = true)
    }

    /**
     * První stránka pro [query]. Zruší rozběhnuté čtení téže záložky — i dotahování další
     * stránky předchozího dotazu —, takže pomalá odpověď na „fak" nepřepíše „faktura".
     */
    fun loadFirstShared(kind: SharedMediaKind, query: String, delayed: Boolean = false) {
        moreSharedJobs[kind]?.cancel()
        sharedJobs[kind]?.cancel()
        if (state.value.shared[kind] == null) {
            state.update { it.copy(shared = it.shared + (kind to SharedMediaTab(loading = true))) }
        }
        sharedJobs[kind] = scope.launch {
            if (delayed) delay(SHARED_SEARCH_DELAY)
            val result = conversations.sharedMedia(chatId, kind, query = query)
            // Repository chytá výjimky do `Result`, i zrušení; zrušený dotaz stav měnit nesmí.
            ensureActive()
            result
                .onSuccess { page ->
                    state.update { state ->
                        val current = state.shared[kind] ?: SharedMediaTab()
                        state.copy(shared = state.shared + (kind to current.withFirstPage(query, page)))
                    }
                }
                .onFailure { failure -> sharedFailed(kind, query, failure) }
        }
    }

    /** Další stránka; spouští ji seznam, když se dorolovalo ke konci. */
    fun loadMoreShared(kind: SharedMediaKind) {
        val tab = state.value.shared[kind] ?: return
        if (!tab.canLoadMore) return
        val query = tab.query
        val from = tab.nextFromMessageId
        state.update { it.copy(shared = it.shared + (kind to tab.copy(loading = true))) }
        moreSharedJobs[kind] = scope.launch {
            val result = conversations.sharedMedia(chatId, kind, fromMessageId = from, query = query)
            ensureActive()
            result
                .onSuccess { page ->
                    state.update { state ->
                        val current = state.shared[kind] ?: return@update state
                        state.copy(shared = state.shared + (kind to current.withNextPage(query, from, page)))
                    }
                }
                .onFailure { failure -> sharedFailed(kind, query, failure) }
        }
    }

    fun sharedFailed(kind: SharedMediaKind, query: String, failure: Throwable) {
        logger.w(failure) { "Sdílený obsah se nepodařilo načíst." }
        state.update { state ->
            val current = state.shared[kind] ?: SharedMediaTab(query = query)
            state.copy(
                shared = state.shared + (kind to current.withFailedPage(query)),
                error = failure.reported(Res.string.profile_shared_failed),
            )
        }
    }

    /** Fotka nebo video: otevře se prohlížeč médií, stejně jako z konverzace. */
    fun openMedia(messageId: Long, articleMedia: Int = NO_ARTICLE_MEDIA) {
        state.update { it.copy(openMedia = MediaTarget(messageId, articleMedia)) }
    }

    fun consumeOpenMedia() {
        state.update { it.copy(openMedia = null) }
    }

    /** Běžící čtení stránky kalendáře médií; zavření kalendáře ho zruší. */
    private var calendarJob: Job? = null

    /**
     * Kalendář fotek a videí po dnech (`getChatMessageCalendar`). Otevírá se pokaždé od
     * nejnovějšího dne — co přibylo od minula, má v něm být.
     */
    fun openMediaCalendar() {
        calendarJob?.cancel()
        state.update { it.copy(mediaCalendar = MediaCalendarState(loading = true)) }
        loadCalendarPage(fromMessageId = 0)
    }

    /** Další (starší) stránka dnů; dotáhne ji kalendář, když dojede ke konci. */
    fun loadMoreCalendar() {
        val calendar = state.value.mediaCalendar ?: return
        if (calendar.loading || calendar.reachedEnd) return
        state.update { it.copy(mediaCalendar = calendar.copy(loading = true)) }
        loadCalendarPage(calendar.nextFromMessageId)
    }

    fun loadCalendarPage(fromMessageId: Long) {
        calendarJob = scope.launch {
            val result = conversations.mediaCalendar(chatId, fromMessageId)
            ensureActive()
            result
                .onSuccess { page ->
                    state.update { state ->
                        val calendar = state.mediaCalendar ?: return@update state
                        state.copy(mediaCalendar = calendar.withPage(page))
                    }
                }
                .onFailure { failure ->
                    logger.w(failure) { "Kalendář médií se nepodařilo načíst." }
                    state.update { state ->
                        val calendar = state.mediaCalendar ?: return@update state
                        // Konec, ať se neptá znovu s každým složením posledního měsíce.
                        state.copy(
                            mediaCalendar = calendar.copy(loading = false, reachedEnd = true),
                            error = failure.reported(Res.string.profile_shared_failed),
                        )
                    }
                }
        }
    }

    /** Den v kalendáři: kalendář se zavře a prohlížeč se otevře na první fotce dne. */
    fun pickCalendarDay(messageId: Long) {
        closeMediaCalendar()
        openMedia(messageId)
    }

    fun closeMediaCalendar() {
        calendarJob?.cancel()
        state.update { it.copy(mediaCalendar = null) }
    }

    private fun Throwable.reported(message: StringResource): UiText {
        logger.w(this) { message.key }
        return userMessage(message)
    }
}

/** Kolik novějších zpráv načte okno nad tou, na kterou se skočilo — kus nad ní je vidět. */
private const val JUMP_WINDOW_NEWER = 15

/** Kolik novějších zpráv dotáhne rolování nahoru v okně. */
private const val SHARED_NEWER_PAGE = 30

/** Pauza v psaní, po které se hledání v záložce sdíleného obsahu zeptá serveru. */
private const val SHARED_SEARCH_DELAY = 300L
