package eu.tintera.plume.features.conversation

import androidx.compose.runtime.Immutable
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.settings.AccountSettings
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.settings.onThisDayKey
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.on_this_day_shown_again
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/**
 * Pruh „Před rokem" nad konverzací ([ConversationState.onThisDay]): v tentýž den před [yearsAgo]
 * lety se v chatu psalo — [count] zpráv, první s textem jako ukázka. Ťuknutí skočí na začátek
 * toho dne ([dayStart]).
 */
@Immutable
data class OnThisDay(
    val yearsAgo: Int,
    /** Začátek toho dne (sekundy epochy, místní půlnoc) — cíl skoku. */
    val dayStart: Int,
    val count: Int,
    /** Den se nedočetl (strop stránek) — zpráv je aspoň [count]. */
    val capped: Boolean,
    /** Ukázka: první zpráva dne s textem, jinak první vůbec. */
    val preview: ChatMessage,
)

/** Co uživatel z nabídky pruhu vypnul — snackbar s „Vrátit" ([ConversationState.onThisDayHidden]). */
enum class OnThisDayHidden {
    /** Nezobrazovat v tomto chatu ([AccountSettings.onThisDayHiddenChats]). */
    Chat,

    /** Vypnout ve všech chatech ([AppSettings.onThisDay]). */
    Everywhere,
}

/**
 * **„Před rokem"**: při otevření chatu se podívá, jestli se v něm psalo v tentýž den před
 * rokem, a když ne, před dvěma až [MAX_YEARS] lety; najde-li, ukáže pruh. Telegram nic takového
 * nemá a kalendář zpráv to nenabídne sám od sebe.
 *
 * - **Jednou za otevření, s odstupem** ([START_DELAY_MS]): dotaz jde přes server a nemá
 *   zdržet úvodní načtení historie, kvůli kterému uživatel chat otevřel.
 * - **Den čte [messagesBetween]** (tatáž cesta jako shrnutí dne v kalendáři), nejvýš [MAX_PAGES]
 *   stránek — na počet a ukázku stačí, u rušného dne je počet „N+".
 * - **Chat, který začal později, se dál neprohledává** ([MessagesBetween.chatStartsAfter]):
 *   chat starý půl roku by jinak stál pět zbytečných dotazů.
 * - **Zavření i ťuknutí platí do konce dne** (`AppSettings.dismissOnThisDay`).
 * - **Natrvalo vypnout jde z nabídky pruhu**: v jednom chatu ([AccountSettings.onThisDayHiddenChats]
 *   — chat s bolestnými vzpomínkami nemá kvůli tomu přijít o funkci jinde), nebo všude
 *   ([AppSettings.onThisDay], totéž co přepínač v Nastavení → Chaty). Obojí se dá hned vrátit
 *   ze snackbaru; skrytí v chatech ruší Nastavení → Chaty.
 * - **Zpátky v jednom chatu** přes ⋮ v hlavičce → Zobrazovat Před rokem ([hiddenHere], [showAgain]):
 *   ve skrytém chatu pruh není, takže chybí i jeho nabídka.
 *
 * Část [ConversationViewModel] — ten na ni deleguje.
 */
internal class ConversationOnThisDay(
    private val chatId: Long,
    private val state: MutableStateFlow<ConversationState>,
    private val scope: CoroutineScope,
    private val repository: ConversationRepository,
    private val settings: AppSettings,
    private val account: AccountSettings,
    /** Skok na začátek dne (sekundy epochy) — jako výběr data v hledání. */
    private val jumpToDate: (Int) -> Unit,
    private val logger: Logger,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    private val today: () -> LocalDate = { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date },
) {
    /**
     * Pruh je v tomhle chatu skrytý a funkce jinak zapnutá — tehdy ⋮ v hlavičce nabídne
     * „Zobrazovat Před rokem". S vypnutou funkcí by položka nic neukázala; zapíná se v Nastavení.
     */
    val hiddenHere: Flow<Boolean>
        get() = combine(settings.onThisDay, account.onThisDayHiddenChats) { enabled, hidden ->
            enabled && hidden.orEmpty().contains(chatId)
        }

    /** Spustí hledání; volá ViewModel jednou při otevření chatu (jen celého chatu). */
    fun check() {
        if (!settings.onThisDay.value) return
        val day = today()
        if (onThisDayKey(day.toEpochDays(), chatId) in settings.onThisDayDismissed.value) return
        scope.launch {
            delay(START_DELAY_MS)
            // Čte se až tady: po odstupu je soubor nastavení dávno načtený, takže `first` nečeká.
            if (chatId in account.onThisDayHiddenChats.first { it != null }.orEmpty()) return@launch
            search(day)
        }
    }

    /**
     * ⋮ v hlavičce → Zobrazovat Před rokem: chat ze skrytých pryč a hledá se HNED — bez odstupu
     * i přes dnešní zavření, uživatel o pruh výslovně požádal. Když se ten den nepsalo, řekne to
     * hláška; jinak by ťuknutí vypadalo, že nic neudělalo.
     */
    fun showAgain() {
        account.setOnThisDayHidden(chatId, hidden = false)
        scope.launch {
            if (!search(today())) state.update { it.copy(notice = UiText(Res.string.on_this_day_shown_again)) }
        }
    }

    /** Hledá den v minulých letech a ukáže pruh; `false` = nic se nenašlo. */
    private suspend fun search(day: LocalDate): Boolean {
        for (years in 1..MAX_YEARS) {
            val date = day.minus(DatePeriod(years = years))
            val start = date.atStartOfDayIn(zone()).epochSeconds.toInt()
            val end = date.plus(DatePeriod(days = 1)).atStartOfDayIn(zone()).epochSeconds.toInt()
            val found = repository.messagesBetween(chatId, start, end, cap = MAX_PAGES * PAGE_SIZE, pages = MAX_PAGES, pageSize = PAGE_SIZE)
            val messages = found.messages
            if (messages.isNotEmpty()) {
                val preview = messages.firstOrNull { it.text.isNotBlank() || it.description != null } ?: messages.first()
                logger.d { "Před rokem: chat $chatId, před $years lety ${messages.size} zpráv." }
                state.update {
                    it.copy(
                        onThisDay = OnThisDay(
                            yearsAgo = years,
                            dayStart = start,
                            count = messages.size,
                            capped = !found.complete,
                            preview = preview,
                        ),
                    )
                }
                return true
            }
            if (found.chatStartsAfter) return false
        }
        return false
    }

    /** Ťuknutí na pruh: skočit na začátek toho dne. Pruh tím zmizí do konce dne. */
    fun open() {
        val shown = state.value.onThisDay ?: return
        dismiss()
        jumpToDate(shown.dayStart)
    }

    /** Skrýt na dnešek: pruh pryč do konce dne. */
    fun dismiss() {
        state.value.onThisDay ?: return
        settings.dismissOnThisDay(today().toEpochDays(), chatId)
        state.update { it.copy(onThisDay = null) }
    }

    /** Pruh, který zmizel skrytím z nabídky — „Vrátit" ho vrátí na místo. */
    private var hidden: OnThisDay? = null

    /** Nezobrazovat v tomto chatu (natrvalo, po účtech). */
    fun hideInChat() = hide(OnThisDayHidden.Chat) { account.setOnThisDayHidden(chatId, hidden = true) }

    /** Vypnout ve všech chatech — totéž co přepínač v Nastavení → Chaty. */
    fun turnOffEverywhere() = hide(OnThisDayHidden.Everywhere) { settings.setOnThisDay(false) }

    private inline fun hide(kind: OnThisDayHidden, store: () -> Unit) {
        val shown = state.value.onThisDay ?: return
        hidden = shown
        store()
        state.update { it.copy(onThisDay = null, onThisDayHidden = kind) }
    }

    /** Snackbar o skrytí se ukázal; vynulovat hned, ať se po otočení neukáže znovu. */
    fun consumeHidden() = state.update { it.copy(onThisDayHidden = null) }

    /** „Vrátit" ve snackbaru: nastavení zpátky a pruh na místo. */
    fun undoHide(kind: OnThisDayHidden) {
        when (kind) {
            OnThisDayHidden.Chat -> account.setOnThisDayHidden(chatId, hidden = false)
            OnThisDayHidden.Everywhere -> settings.setOnThisDay(true)
        }
        val restored = hidden ?: return
        hidden = null
        state.update { it.copy(onThisDay = restored) }
    }
}

/** Nejdál kolik let zpátky se hledá. */
private const val MAX_YEARS = 5

/** Odstup od otevření chatu — ať dotaz nezdrží úvodní historii. */
internal const val START_DELAY_MS = 1_500L

private const val PAGE_SIZE = 100
private const val MAX_PAGES = 2
