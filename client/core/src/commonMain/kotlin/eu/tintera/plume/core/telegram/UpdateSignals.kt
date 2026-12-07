package eu.tintera.plume.core.telegram

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Signál „přečti znovu": první `Unit` až po PŘIHLÁŠENÍ k tomuhle proudu, pak jeden s každou
 * hodnotou, na kterou [relevant] řekne ano. Signály, které přijdou během čtení, se sloučí
 * do jednoho (`conflate`): čtení je vždycky celé, stačí jedno další.
 *
 * **Proč ne `onStart { emit(Unit) }`.** `onStart` pošle `Unit` dolů a čtení v `map` doběhne
 * celé dřív, než se `onStart` vrátí — teprve potom se flow přihlásí k updatům. Změna během
 * prvního čtení se ztratila a obrazovka ukazovala starý stav až do další změny. A
 * `TelegramClientHolder.updates` se přihlašuje ještě později, v korutině `flatMapLatest`.
 *
 * Tady se odběr spustí v `UNDISPATCHED` korutině. `allUpdates` wrapperu je `SharedFlow`
 * (jen s filtry nad sebou), který si místo odběratele zabere hned při `collect`, ještě před
 * prvním uspáním — když `launch` vrátí, je odběr přihlášený. Teprve pak odejde první signál
 * a s ním dotaz do TDLib: co TDLib pošle po něm, přijde updatem; co poslal dřív, už je ve
 * stavu, který dotaz přečte. Platí, dokud wrapper mezi `SharedFlow` a `allUpdates` nevloží
 * přepnutí vlákna (bump wrapperu: `javap` nad `TdlRepository.createUpdates`).
 */
internal fun <T : Any> Flow<T>.changesFromSubscription(relevant: (T) -> Boolean): Flow<Unit> =
    fromSubscription(relevant).map { }.conflate()

/**
 * Totéž co [changesFromSubscription], ale nese hodnoty: první je `null` („odběr stojí, teď se
 * ptej"), pak každá hodnota, na kterou [relevant] řekne ano, v pořadí a bez slučování. Na
 * případy, kdy se data čtou z updatu samého — třeba seznam, který TDLib pošle až na žádost
 * (`loadChatWelcomeMessages`): o načtení se smí říct až na `null`.
 */
internal fun <T : Any> Flow<T>.fromSubscription(relevant: (T) -> Boolean): Flow<T?> = channelFlow {
    launch(start = CoroutineStart.UNDISPATCHED) {
        collect { if (relevant(it)) send(it) }
    }
    // Odběr se rozběhne až na dispečeru, takže `null` odejde vždycky první.
    send(null)
}
