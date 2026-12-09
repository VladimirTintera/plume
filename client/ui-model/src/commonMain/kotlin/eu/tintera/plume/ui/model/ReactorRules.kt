package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatInfo

/**
 * Nabízí se u zpráv chatu, KDO reagoval (`getMessageAddedReactions`)? V kanálu ne: reakce jsou
 * tam anonymní a server seznam nedá. Telefon (ťuknutí na čipy reakcí) i televize (tlačítko
 * „Reakce" v nabídce nad zprávou). Televize ho dřív nabízela i v kanálu a dialog pak jen řekl,
 * že seznam není. Dokud se informace o chatu nenačtou (`null`), nabízí se.
 */
val ChatInfo?.showsReactors: Boolean get() = this?.isChannel != true

/**
 * Píše se u reakcí, kdo reagoval („Jana, Petr a 2 další")? Jen ve skupině — v soukromém chatu
 * jsou jen dva lidé a v kanálu a přímých zprávách kanálu jsou reakce anonymní.
 */
val ChatInfo?.namesReactors: Boolean get() = this != null && isGroup && !isChannel && !isDirectMessages
