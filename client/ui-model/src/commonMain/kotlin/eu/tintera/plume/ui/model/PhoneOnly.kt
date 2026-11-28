package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.content_phone_only

/**
 * Řádek o obsahu, který platforma nenakreslí: co to je a že to ukáže jen telefon — „GIF · ukáže
 * jen telefon", „Anketa: Kam na oběd? · ukáže jen telefon".
 *
 * Pravidlo pro všechny klienty: **každá zpráva se nějak ukáže**. Telefon kreslí všechny druhy;
 * televize a hodinky část ne, a dokud měla zpráva popisek, ukázaly jen ten — GIF, soubor, placené
 * médium nebo hudba zmizely beze stopy a zpráva vypadala jako obyčejný text. Řádek se proto
 * ukazuje i nad popiskem. Platforma ve `when` nad druhem přílohy výslovně říká, co kreslí a co
 * dostane tenhle řádek (kompilátor tak ohlídá i nový druh).
 *
 * Popis je [describeText] přílohy (jméno souboru, „interpret – název", „Poloha: …"), u zprávy
 * bez přílohy náš popis z `core` (anketa, seznam úkolů, widget).
 */
fun ChatMessage.phoneOnlyText(): UiText = UiText(Res.string.content_phone_only, contentLabel())

private fun ChatMessage.contentLabel(): UiText {
    val attachment = media
    return if (attachment != null) attachment.describeText() else description ?: UiText.Raw("")
}
