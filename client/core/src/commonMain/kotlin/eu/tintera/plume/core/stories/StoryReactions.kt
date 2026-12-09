package eu.tintera.plume.core.stories

import eu.tintera.plume.core.telegram.StoryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Stav s reakcí [reaction] na příběhu [key] (`null` = bez reakce); nenačtený příběh beze změny. */
fun StoriesState.withReaction(key: StoryKey, reaction: String?): StoriesState {
    val story = pages[key] ?: return this
    return copy(pages = pages + (key to story.copy(chosenReaction = reaction)))
}

/**
 * Přepne reakci na příběh — telefon i televize. Táž reakce podruhé ji sundá, jiná ji vymění.
 *
 * **Přepne se HNED (optimisticky, ještě v tomto volání) a při chybě serveru vrátí**, jako
 * reakce u zprávy: reakce je na příběhu vidět v okamžiku volby, ne až po odpovědi serveru.
 * Televize dřív čekala na server, takže po volbě v dialogu chvíli nebylo nic vidět a vypadalo
 * to, že volba nezabrala.
 *
 * Stav drží volající: [current] ho čte, [update] mění (telefon `MutableStateFlow.update`,
 * televize stav v kompozici). Mění se jen reakce, takže souběžný posun na další příběh nevadí.
 * Odeslání ([send]) běží v [scope]; při nezdaru se reakce vrátí a zavolá se [onFailure]
 * (hlášku ukáže volající). Nenačtený příběh nic nedělá.
 */
fun toggleStoryReaction(
    scope: CoroutineScope,
    key: StoryKey,
    reaction: String,
    current: () -> StoriesState,
    update: ((StoriesState) -> StoriesState) -> Unit,
    send: suspend (String?) -> Result<Unit>,
    onFailure: (Throwable) -> Unit,
) {
    val story = current().pages[key] ?: return
    val previous = story.chosenReaction
    val next = reaction.takeIf { it != previous }
    update { it.withReaction(key, next) }
    scope.launch {
        send(next).onFailure { failure ->
            update { it.withReaction(key, previous) }
            onFailure(failure)
        }
    }
}

/** [toggleStoryReaction] s odesláním přes [StoryRepository.react]. */
fun StoryRepository.toggleReaction(
    scope: CoroutineScope,
    key: StoryKey,
    reaction: String,
    current: () -> StoriesState,
    update: ((StoriesState) -> StoriesState) -> Unit,
    onFailure: (Throwable) -> Unit,
) = toggleStoryReaction(scope, key, reaction, current, update, { react(key.posterChatId, key.storyId, it) }, onFailure)
