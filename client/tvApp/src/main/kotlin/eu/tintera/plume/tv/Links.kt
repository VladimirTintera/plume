package eu.tintera.plume.tv

import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.ui.model.isTelegramLink
import eu.tintera.plume.core.telegram.MessageEntityType

/**
 * První odkaz na Telegram v textu zprávy ([entities]): `t.me/…`, `telegram.me/…`, `tg://…`
 * nebo zmínka `@jméno` (jako `https://t.me/jméno`). `null`, když žádný není.
 *
 * Odkazy na web se vynechávají schválně: televize je otevřít neumí (prohlížeč na ní obvykle
 * není), a kdyby OK na zprávě s webovým odkazem jen ohlásilo „neotevřu", vzalo by zprávě
 * skok na citovanou zprávu, který OK dělalo dřív.
 */
fun telegramLinkOf(entities: List<MessageEntity>): String? = entities.firstNotNullOfOrNull { entity ->
    when (val type = entity.type) {
        is MessageEntityType.Link -> type.url.takeIf(::isTelegramLink)
        is MessageEntityType.Mention -> "https://t.me/${type.username}"
        else -> null
    }
}

