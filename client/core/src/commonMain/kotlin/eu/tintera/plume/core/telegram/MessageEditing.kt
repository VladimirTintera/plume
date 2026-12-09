package eu.tintera.plume.core.telegram

/*
 * Úprava zprávy — JEDNA sada pravidel pro telefon a televizi (hodinky zprávy neupravují).
 * Dřív ji měl jen telefon (`MessageRows`) a televize si psala vlastní: médium bez popisku nešlo
 * doplnit, popisek se nabízel i u samolepky a ankety, vlastní emoji úpravu shazovaly a uložení
 * nehlídalo prázdný ani nezměněný text.
 */

/** Co z té zprávy vstupní pole upravuje — a tím i které volání TDLib úpravu uloží. */
enum class ComposerEdit {
    /** Text zprávy (`editMessageText`). */
    Text,

    /** Popisek přílohy (`editMessageCaption`) — jiné volání, úprava textu by ho nezměnila. */
    Caption,
}

/**
 * Dá se zpráva upravit ve vstupním poli, aniž by přišla o formátování? A co se tím vlastně mění?
 *
 * Pole nese text a ruční formátování (tučné, kurzívu, spoiler, kód, citace — [composedFormatsOf]);
 * odkazy, zmínky a hashtagy se při odeslání úpravy dohledají znovu. Co z textu poznat nejde a pole
 * nést neumí (odkaz s vlastním popiskem, zmínka jménem, vlastní emoji, blok kódu s jazykem), by
 * úprava tiše smazala — takovou zprávu radši upravit nenabídneme. Položka, která rozbije obsah, je
 * horší než žádná.
 *
 * **U přílohy se nabízí i prázdný popisek** — tím se popisek přidá, a smazáním zase odebere.
 * Text zprávy prázdný být nesmí: prázdnou zprávu server odmítne.
 *
 * [customEmoji] = uživatel smí v chatu posílat vlastní emoji (viz [composedFormatsOf]).
 */
fun ChatMessage.composerEdit(customEmoji: Boolean = false): ComposerEdit? {
    if (composedFormatsOf(text, entities, customEmoji) == null) return null
    return editKind()
}

/**
 * Druh úpravy (text, nebo popisek) bez ohledu na formátování — pro místa, kde úprava už běží
 * a o tom, jestli ji nabídnout, se rozhodlo při jejím začátku ([composerEdit]).
 */
fun ChatMessage.editKind(): ComposerEdit? {
    // Text ankety je náš popis, ne obsah zprávy — a `canBeEdited` u ankety znamená „jde
    // ukončit" (viz `stopPoll`), takže by „Upravit" slibovalo úpravu, kterou server odmítne.
    // Seznam úkolů se upravuje celý (`editMessageChecklist`), ne textem v poli.
    if (isService || poll != null || checklist != null) return null

    val media = media ?: return ComposerEdit.Text.takeIf { text.isNotBlank() }
    return ComposerEdit.Caption.takeIf { media.carriesCaption }
}

/**
 * Nese ten druh přílohy popisek?
 *
 * Samolepka ani animované emoji ho v Telegramu mít nemůžou, takže by u nich „Upravit" slibovalo
 * něco, co server odmítne. `when` je bez `else`: nový druh přílohy se tím musí rozhodnout,
 * místo aby tiše spadl do jedné z větví.
 */
private val MessageMedia.carriesCaption: Boolean
    get() = when (this) {
        is MessageMedia.Photo,
        is MessageMedia.Video,
        is MessageMedia.Animation,
        is MessageMedia.Document,
        is MessageMedia.VoiceNote,
        is MessageMedia.Audio,
        is MessageMedia.Attachment,
        -> true

        is MessageMedia.Sticker,
        is MessageMedia.AnimatedEmoji,
        is MessageMedia.Dice,
        is MessageMedia.Location,
        is MessageMedia.Call,
        is MessageMedia.Contact,
        is MessageMedia.VideoNote,
        // Popisek placeného média jde upravit jen prodejci, a to ověřené není.
        is MessageMedia.PaidMedia,
        // Faktura ani hra popisek nemají; jejich text je popis zboží od bota.
        is MessageMedia.Product,
        // Soutěž popisek nemá; výhru navíc píše pořadatel při vyhlášení.
        is MessageMedia.Giveaway,
        // Dárek je servisní oznámení; vzkaz od dárce upravit nejde.
        is MessageMedia.Gift,
        // Sdílený příběh popisek nemá; jeho text napsal autor příběhu.
        is MessageMedia.Story,
        -> false
    }

/** Úprava mění popisek přílohy (prázdný ho odebere), ne text zprávy — viz [editKind]. */
val ChatMessage.editsCaption: Boolean get() = editKind() == ComposerEdit.Caption

/**
 * Co úprava pošle: druh volání ([ComposerEdit]), nebo `null`, když se posílat nemá nic —
 * zpráva textem upravit nejde ([editKind]), text zprávy je prázdný (prázdnou zprávu server
 * odmítne; prázdný POPISEK je platná úprava, popisek odebere), nebo se nic nezměnilo (server
 * by vrátil chybu „zpráva se nezměnila"). Změna jen formátování (tučné slovo) je změna;
 * [optionsChanged] = změnila se volba náhledu odkazu, i to je změna.
 *
 * [text] je text, jak ho uživatel odeslal — už vyčištěný od sledovacích parametrů
 * ([eu.tintera.plume.core.url.UrlCleaner]), pokud se čistí.
 */
fun editToSend(target: ChatMessage, text: ComposedText, optionsChanged: Boolean = false): ComposerEdit? {
    val kind = target.editKind() ?: return null
    if (kind == ComposerEdit.Text && text.text.isEmpty()) return null
    val original = ComposedText(target.text, composedFormatsOf(target.text, target.entities, customEmoji = true).orEmpty()).trimmed()
    return kind.takeUnless { text == original && !optionsChanged }
}

/**
 * Uloží úpravu zprávy [messageId] voláním podle [kind] ([editToSend]): text zprávy
 * (`editMessageText`, s volbou náhledu odkazu [linkPreview]), nebo popisek přílohy
 * (`editMessageCaption`) — úprava textu by popisek nezměnila. Výsledek dorazí updatem úprav.
 */
suspend fun ConversationRepository.saveEdit(
    chatId: Long,
    messageId: Long,
    kind: ComposerEdit,
    text: ComposedText,
    linkPreview: LinkPreviewOptions?,
): Result<Unit> = when (kind) {
    ComposerEdit.Text -> editText(chatId, messageId, text.text, linkPreview, text.formats)
    ComposerEdit.Caption -> editCaption(chatId, messageId, text.text, text.formats)
}
