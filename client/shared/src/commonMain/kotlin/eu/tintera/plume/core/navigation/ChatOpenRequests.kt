package eu.tintera.plume.core.navigation

import eu.tintera.plume.core.accounts.AccountSlot

/**
 * Požadavek na otevření konkrétního chatu zvenčí — dnes ťuknutí na notifikaci.
 *
 * Proč stav a ne událost: v okamžiku ťuknutí nemusí být komu doručit. Proces mohl být mrtvý a
 * skládá se teprve UI, nebo aplikace visí na přihlášení a [eu.tintera.plume.app.shell.AppShell]
 * vůbec neexistuje. Událost by se v obou případech zahodila a notifikace by jen otevřela seznam.
 * Takhle si požadavek počká, než bude mít kdo ho vyřídit.
 */
class ChatOpenRequests : GlobalRequests<ChatOpenRequest>() {
    fun request(slot: AccountSlot, chatId: Long, topicId: Int? = null) = post(ChatOpenRequest(slot, chatId, topicId))
}

/** Co se má otevřít: chat účtu [slot], u skupiny s tématy případně rovnou jedno téma. */
data class ChatOpenRequest(val slot: AccountSlot, val chatId: Long, val topicId: Int? = null)
