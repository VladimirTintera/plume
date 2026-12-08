package eu.tintera.plume.core.calls

import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.accounts.Accounts
import eu.tintera.plume.core.connectivity.AppForeground
import eu.tintera.plume.core.connectivity.NetworkMonitor
import eu.tintera.plume.core.di.APP_SCOPE
import eu.tintera.plume.core.telegram.CallRepository
import eu.tintera.plume.core.telegram.TdlCallRepository
import eu.tintera.plume.core.telegram.TelegramPaths
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.core.scope.Scope
import org.koin.dsl.module

/**
 * Hovory v globálním Koinu: požadavky z notifikace ([CallRequests]).
 *
 * Zahrne ho jen klient, který hovory má (telefon, desktop, iOS). Televize a hodinky na modulu
 * `:client:calls` nezávisí a hovory nemají ani v Koinu — viz „Modul :client:calls"
 * v `docs/poznatky/hovory.md`.
 */
fun callsModule(): Module = module {
    single { CallRequests() }
}

/**
 * Hovory v kontejneru účtu [slot]: [CallRepository] nad TDLib z `core`.
 *
 * - **`core` ho sám nezakládá**: TDLib část hovorů v něm zůstává (TDLib smí importovat jen
 *   `:client:core`), ale registrace je tady, aby klient bez hovorů neodebíral jejich updaty.
 * - **Eager**: příchozí hovor chodí updatem a nesmí se minout.
 * - **Mediální vrstva je volitelná** (`CallMedia`, `CallPointerDisplay`, `CallJournal` dodává
 *   platformní modul aplikace); bez ní `CallRepository.supported` říká, že ne (iOS).
 */
fun callsAccountModule(slot: AccountSlot): Module = module {
    single<CallRepository>(createdAtStart = true) { callRepository(slot) }
}

private fun Scope.callRepository(slot: AccountSlot): CallRepository {
    val koin = getKoin()
    return TdlCallRepository(
        holder = get(),
        media = getOrNull<CallMedia>(),
        scope = get(named(APP_SCOPE)),
        network = getOrNull<NetworkMonitor>()?.status,
        pointerDisplay = getOrNull<CallPointerDisplay>(),
        journal = getOrNull<CallJournal>(),
        foreground = getOrNull<AppForeground>()?.isForeground,
        applicationVersion = getOrNull<TelegramPaths>()?.applicationVersion.orEmpty(),
        // Až za běhu: `Accounts` kontejner účtu teprve staví.
        busyElsewhere = { koin.getOrNull<Accounts>()?.inCallElsewhere(slot) == true },
        callFromHere = { callerId -> koin.getOrNull<Accounts>()?.callingFromHere(slot, callerId) == true },
    )
}
