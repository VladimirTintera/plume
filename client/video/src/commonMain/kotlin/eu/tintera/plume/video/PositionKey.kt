package eu.tintera.plume.video

import eu.tintera.plume.core.telegram.MessageMedia

/**
 * Klíč pamatované pozice videa ([VideoPositionStore]): trvalé id souboru na serveru, takže sedí
 * i na přeposlané video v jiném chatu. `null` = pozice se nepamatuje a video se nezobrazí mezi
 * rozkoukanými: odesílané video (na serveru ještě není) a mizející video — to po zhlédnutí
 * zmizí a stopa po něm v seznamu rozkoukaných by ho přežila. Telefon i televize; televize dřív
 * pamatovala pozici i mizejícího videa.
 */
val MessageMedia.Video.positionKey: String?
    get() = fileKey?.takeIf { !isSecret }
