package eu.tintera.plume.ui.model

/**
 * Které hody kostkou se v otevřené konverzaci přehrají: jen ty, které přišly po jejím otevření
 * ([openedAt], vteřiny), a každý jen jednou. Hod z historie se ukáže rovnou výsledkem (poslední
 * snímek animace) a po odscrollování a návratu už se nehází znovu. Telefon i televize; jedna
 * instance na otevřenou konverzaci.
 */
class DiceThrows(private val openedAt: Long) {
    private val thrown = HashSet<Long>()

    /** Má se hod [key] s časem [timestamp] přehrát? Ano jen napoprvé a jen u čerstvého hodu. */
    fun claim(key: Long, timestamp: Int): Boolean =
        timestamp >= openedAt - DICE_THROW_TOLERANCE_SECONDS && thrown.add(key)
}

/** O kolik starší hod ještě platí za „právě hozený" — hodiny serveru a zařízení se liší. */
const val DICE_THROW_TOLERANCE_SECONDS = 5
