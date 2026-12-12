package eu.tintera.plume.video

/**
 * Smyčka bez ovládání: GIF, tiché kolečko, ukázka mini aplikace. Pravidla, která si dřív psal
 * každý povrch sám, jsou tady jednou:
 *
 * - **Vždycky tiše a dokola** (`LoadOptions(loop = true, silent = true)`): smyčka nesahá na zvuk
 *   systému, takže neztiší hudbu uživatele. Ukázka mini aplikace hrála dřív se zvukem.
 * - **Hraje jen aktivní** ([setActive]: je vidět, nezastavil ji uživatel ani nastavení), a po
 *   načtení souboru se rozběhne sama, byla-li aktivní už předtím.
 * - **Stejný soubor se nenačítá znovu** — rekompozice s toutéž cestou smyčku nepřetočí na začátek.
 *
 * Engine patří volajícímu (na telefonu `rememberVideoPlayer`, který ho s kompozicí uvolní);
 * session jen posílá povely, stav nečte a nic netiká. Kolečko se zvukem a příběhy potřebují
 * průběh a konec, to je jiná session.
 */
class LoopSession(private val engine: VideoEngine) {
    private var path: String? = null
    private var active = true

    /** Soubor ke smyčce; `null`, dokud se stahuje (přehrávač se vyprázdní). */
    fun show(path: String?) {
        if (path == this.path) return
        this.path = path
        if (path == null) {
            engine.unload()
            return
        }
        engine.load(EngineSource.File(path), LoadOptions(loop = true, silent = true))
        if (active) engine.play() else engine.pause()
    }

    /** Hrát (smyčka je vidět a nikdo ji nezastavil), nebo stát na místě. */
    fun setActive(active: Boolean) {
        if (active == this.active) return
        this.active = active
        if (path == null) return
        if (active) engine.play() else engine.pause()
    }
}
