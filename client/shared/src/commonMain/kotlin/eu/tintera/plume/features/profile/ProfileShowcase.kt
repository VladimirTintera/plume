package eu.tintera.plume.features.profile

import eu.tintera.plume.core.telegram.StoryRepository
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.ProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope

/**
 * Příběhy a dárky v profilu: stránkování, alba příběhů a sbírky dárků.
 *
 * Část [ChatProfileViewModel] — ten na ni deleguje.
 */
internal class ProfileShowcase(
    private val chatId: Long,
    private val state: MutableStateFlow<ChatProfileState>,
    private val scope: CoroutineScope,
    private val profiles: ProfileRepository,
    private val stories: StoryRepository?,
    private val logger: Logger,
) {
    /**
     * Další stránka příběhů v profilu (první, když ještě žádná není) — všech, nebo vybraného
     * alba ([ProfileStories.albumId]). Selhání se nehlásí — záložka se jen neukáže, jako
     * u dárků. Konec je, když stránka nepřinese nic nového nebo je načteno všechno.
     */
    fun loadMoreStories() {
        val repository = stories ?: return
        val current = state.value.profileStories
        if (current?.loading == true || (current != null && !current.hasMore)) return
        val albumId = current?.albumId
        state.update { it.copy(profileStories = (it.profileStories ?: ProfileStories()).copy(loading = true)) }
        scope.launch {
            val page = if (albumId == null) {
                repository.profileStories(chatId, fromStoryId = current?.items?.lastOrNull()?.storyId ?: 0)
            } else {
                repository.albumStories(chatId, albumId, offset = current.items.size)
            }
            page
                .onSuccess { loaded ->
                    state.update { snapshot ->
                        val stories = snapshot.profileStories ?: ProfileStories()
                        // Odpověď na album, které už uživatel přepnul, se zahodí.
                        if (stories.albumId != albumId) return@update snapshot
                        val items = (stories.items + loaded.stories).distinctBy { it.storyId }
                        snapshot.copy(
                            profileStories = stories.copy(
                                items = items,
                                total = loaded.totalCount,
                                pinnedIds = stories.pinnedIds + loaded.pinnedIds,
                                hasMore = items.size > stories.items.size && items.size < loaded.totalCount,
                                loading = false,
                                // Záložka se ukáže podle VŠECH příběhů; prázdné album ji neschová.
                                available = stories.available || items.isNotEmpty(),
                            ),
                        )
                    }
                    if (albumId == null && current == null) loadStoryAlbums()
                }
                .onFailure { failure ->
                    logger.w(failure) { "Příběhy v profilu se nepodařilo načíst." }
                    state.update { it.copy(profileStories = it.profileStories?.copy(loading = false, hasMore = false)) }
                }
        }
    }

    /** Alba autora — čipy nad mřížkou. Selhání nevadí, mřížka zůstane bez nich. */
    private fun loadStoryAlbums() {
        val repository = stories ?: return
        scope.launch {
            repository.albums(chatId)
                .onSuccess { albums ->
                    state.update { snapshot ->
                        val stories = snapshot.profileStories ?: ProfileStories()
                        snapshot.copy(profileStories = stories.copy(albums = albums, available = stories.available || albums.isNotEmpty()))
                    }
                }
                .onFailure { logger.w(it) { "Alba příběhů se nepodařilo načíst." } }
        }
    }

    /** Přepne mřížku na album [albumId], nebo (`null`) na všechny příběhy v profilu. */
    fun selectStoryAlbum(albumId: Int?) {
        val current = state.value.profileStories ?: return
        if (current.albumId == albumId) return
        state.update {
            it.copy(
                profileStories = current.copy(
                    albumId = albumId,
                    items = emptyList(),
                    total = 0,
                    pinnedIds = emptySet(),
                    hasMore = true,
                    loading = false,
                ),
            )
        }
        loadMoreStories()
    }

    /**
     * Další stránka dárků (první, když ještě žádná není). Selhání se nehlásí — záložka se jen
     * neukáže nebo neprodlouží, jako u společných skupin.
     */
    fun loadMoreGifts() {
        val current = state.value.gifts
        if (current?.loading == true || (current != null && current.nextOffset == null)) return
        val collectionId = current?.collectionId
        state.update { it.copy(gifts = (it.gifts ?: ProfileGifts()).copy(loading = true)) }
        scope.launch {
            profiles.receivedGifts(chatId, current?.nextOffset.orEmpty(), collectionId ?: 0)
                .onSuccess { page ->
                    state.update { snapshot ->
                        val gifts = snapshot.gifts ?: ProfileGifts()
                        // Odpověď ke sbírce, kterou uživatel mezitím přepnul, se zahodí.
                        if (gifts.collectionId != collectionId) return@update snapshot
                        snapshot.copy(
                            gifts = gifts.copy(
                                items = (gifts.items + page.gifts).distinctBy { it.key },
                                total = page.total,
                                nextOffset = page.nextOffset,
                                loading = false,
                            ),
                        )
                    }
                    if (current == null) loadGiftCollections()
                }
                .onFailure { failure ->
                    logger.w(failure) { "Dárky v profilu se nepodařilo načíst." }
                    state.update { it.copy(gifts = it.gifts?.copy(loading = false, nextOffset = null)) }
                }
        }
    }

    /** Sbírky dárků — čipy nad mřížkou, jako alba příběhů. Selhání nevadí, mřížka zůstane bez nich. */
    private fun loadGiftCollections() {
        scope.launch {
            profiles.giftCollections(chatId)
                .onSuccess { collections ->
                    state.update { snapshot ->
                        snapshot.copy(gifts = (snapshot.gifts ?: ProfileGifts()).copy(collections = collections.filter { it.giftCount > 0 }))
                    }
                }
                .onFailure { logger.w(it) { "Sbírky dárků se nepodařilo načíst." } }
        }
    }

    /** Přepne mřížku na sbírku [collectionId], nebo (`null`) na všechny dárky v profilu. */
    fun selectGiftCollection(collectionId: Int?) {
        val current = state.value.gifts ?: return
        if (current.collectionId == collectionId) return
        state.update {
            it.copy(gifts = current.copy(collectionId = collectionId, items = emptyList(), total = 0, nextOffset = "", loading = false))
        }
        loadMoreGifts()
    }
}
