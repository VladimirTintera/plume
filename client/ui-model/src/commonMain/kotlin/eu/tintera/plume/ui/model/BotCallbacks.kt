package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.BotAnswer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Tlačítko bota určené pozicí v klávesnici zprávy. */
data class BotButtonRef(val messageId: Long, val row: Int, val column: Int)

/**
 * Jak ukázat odpověď bota na zpětné volání — telefon i hodinky. Všechno může chybět: bot často
 * neodpoví nic a jen přepíše zprávu nad tlačítky.
 */
data class BotCallbackOutcome(
    /** Upozornění, které se musí potvrdit (`showAlert`). */
    val alert: String? = null,
    /** Krátká hláška (snackbar, poznámka pod konverzací). */
    val note: String? = null,
    /** Odkaz od bota (hra, start jiného bota) — otevírá se s potvrzením ([botLinkNeedsConfirmation]). */
    val url: String? = null,
)

/** Odpověď bota převedená na to, co se ukáže ([BotCallbackOutcome]); prázdný text = nic. */
fun BotAnswer.outcome(): BotCallbackOutcome = BotCallbackOutcome(
    alert = text.takeIf { alert && it.isNotBlank() },
    note = text.takeIf { !alert && it.isNotBlank() },
    url = url.takeIf { it.isNotBlank() },
)

/**
 * Potvrdit odkaz od bota (tlačítko s odkazem i odkaz v odpovědi), než se otevře? U odkazu v textu
 * uživatel adresu vidí, na tlačítku ne — popisek píše bot a „Ověřit účet" může vést kamkoli.
 * Odkaz do Telegramu ([isTelegramLink]) vede do aplikace a potvrzení nepotřebuje.
 *
 * Hodinky; telefon rozhoduje přesněji podle `resolveLink` (TDLib pozná i odkaz na mini aplikaci
 * nebo přihlášení na webu), na neznámé adrese ale potvrzuje stejně. Dřív hodinky odkaz od bota
 * poslaly rovnou do prohlížeče v telefonu.
 */
fun botLinkNeedsConfirmation(url: String): Boolean = !isTelegramLink(url)

/**
 * Stisk tlačítka se zpětným voláním — telefon i hodinky. **Na odpověď bota se čeká jen
 * u jednoho tlačítka v celé konverzaci**: druhé ťuknutí během čekání (i u jiné zprávy) by
 * poslalo další zpětné volání a u kontrolní otázky s jedním pokusem spálilo odpověď. Hodinky
 * dřív hlídaly jen tlačítka téže zprávy.
 *
 * [send] pošle zpětné volání (`ConversationRepository.pressBotButton`), [onPressing] hlásí
 * změnu čekání tomu, kdo ji drží ve vlastním stavu (ViewModel telefonu).
 */
class BotCallbacks(
    private val scope: CoroutineScope,
    private val send: suspend (button: BotButtonRef, text: String) -> Result<BotAnswer>,
    private val onPressing: (BotButtonRef?) -> Unit = {},
) {
    private val current = MutableStateFlow<BotButtonRef?>(null)

    /** Tlačítko, u kterého se čeká na odpověď; `null` = žádné. */
    val pressing: StateFlow<BotButtonRef?> = current.asStateFlow()

    /**
     * Pošle zpětné volání [button] a výsledek předá [onResult]. `false` = nic se neposlalo,
     * čeká se už u jiného tlačítka. Čekání se zabere HNED při ťuknutí, ne až v korutině — dvě
     * rychlá ťuknutí by jinak obě prošla.
     */
    fun press(button: BotButtonRef, text: String, onResult: (Result<BotCallbackOutcome>) -> Unit): Boolean {
        if (!current.compareAndSet(null, button)) return false
        onPressing(button)
        scope.launch {
            val result = try {
                send(button, text).map { it.outcome() }
            } finally {
                current.value = null
                onPressing(null)
            }
            onResult(result)
        }
        return true
    }
}
