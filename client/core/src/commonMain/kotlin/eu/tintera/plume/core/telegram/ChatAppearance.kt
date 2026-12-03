package eu.tintera.plume.core.telegram

/**
 * Jak se chat představuje: název, fotka a druh. Mění se za běhu — přejmenování, nová fotka.
 *
 * Živě ho dává [ChatRepository.appearance], hned a jednou [ChatRepository.appearanceNow] — pro
 * hlavičku konverzace v PRVNÍM snímku. Avatar a název do ní letí ze seznamu a let se páruje, až
 * se cíl objeví; kdyby hlavička čekala na `chatInfo` (řada dotazů do TDLib), spárovala by se
 * pozdě a avatar vyletěl z místa, kam ho mezitím odnesl rostoucí řádek — z levého horního rohu.
 * Flow z [ChatRepository.appearance] vydá první hodnotu až po kompozici, tedy taky pozdě.
 */
data class ChatAppearance(
    val title: String,
    /** `fileId` malé varianty fotky, nebo `null` bez fotky. */
    val avatarFileId: Int?,
    /** Druh chatu — tvar avataru v hlavičce. */
    val kind: ChatKind,
    /** Barva avataru bez fotky, viz [ChatSummary.avatarColorId]. */
    val avatarColorId: Long,
)

internal fun ChatSummary.toAppearance() = ChatAppearance(title, avatarFileId, kind, avatarColorId)
