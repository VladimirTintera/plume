package eu.tintera.plume.core.settings.sync

/**
 * Synchronizace s ostatními zařízeními na žádost — pro obrazovku, které záleží na čerstvých
 * datech (otevřený seznam Rozkoukaná videa), protože úložiště bota změny neohlašuje. Na telefonu
 * je to `CloudSync` (všechny skupiny), na televizi její [CloudSyncEngine] (jen pozice videí);
 * kdo ji volá, nemusí vědět, která to je.
 */
interface OnDemandSync {
    /** Synchronizuje hned; `false`, když účet ještě není přihlášený nebo úložiště nešlo přečíst. */
    suspend fun syncNow(): Boolean
}
