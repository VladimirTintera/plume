package eu.tintera.plume.features.stories

import eu.tintera.plume.core.stories.StoriesState
import eu.tintera.plume.core.telegram.LiveMessage

/** Jestli příběh běží: průběh se počítá a video hraje jen u aktivního, nezastaveného. */
internal data class StoryPlayback(
    /** Autor je vybraný a pager dosedl. */
    val active: Boolean,
    /** Zastaveno: podržení, psaní odpovědi, otevřený sheet nad příběhem. */
    val paused: Boolean,
    /** Roste s každým „pusť znovu od začátku" ([StoriesState.restart]). */
    val restart: Int,
    /** Video bez zvuku; volba platí pro všechna videa do zavření prohlížeče. */
    val muted: Boolean = false,
    val onToggleMuted: () -> Unit = {},
)

/** Zvuk videa v hlavičce příběhu: ztlumit a zapnout. */
internal class StorySound(val muted: Boolean, val onToggle: () -> Unit)

/** Pohyb mezi příběhy (ťuknutí do stran, dohrání) a zavření prohlížeče. */
internal data class StoryNavigation(
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onClose: () -> Unit,
)

/**
 * Akce z lišty pod příběhem: reakce a odpověď u cizího, chat živého vysílání, diváci
 * a smazání u vlastního.
 */
internal data class StoryBarActions(
    val onReact: (String) -> Unit,
    val onReply: (String, (Boolean) -> Unit) -> Unit,
    val onLiveSend: (String, (Boolean) -> Unit) -> Unit,
    val onLiveDelete: (LiveMessage, Boolean) -> Unit,
    val onDelete: () -> Unit,
    val onViewers: () -> Unit,
)

/** Nabídka ⋮ v hlavičce příběhu; co u kterého příběhu nejde, vyřadí `StoryCard`. */
internal data class StoryMenu(
    val onToggleHidden: () -> Unit,
    val onReport: () -> Unit,
    val onAlbums: () -> Unit,
    /** Správa vlastního příběhu; `null` u cizího. */
    val own: OwnStoryMenu?,
    /** Poslat dál a odkaz; `null`, když příběh dál poslat nejde. */
    val share: StoryShare? = null,
)

/**
 * Poslat příběh dál do chatu a jeho odkaz. Odkaz (`null`) má jen příběh autora s veřejným
 * jménem — `t.me/jméno/s/N` bez jména neexistuje.
 */
internal class StoryShare(
    val onForward: () -> Unit,
    val onCopyLink: (() -> Unit)?,
    val onShareLink: (() -> Unit)?,
)

/**
 * Správa vlastního příběhu v nabídce ⋮. `null` u akce = TDLib ji u příběhu nedovolí
 * (`canBeEdited`, `canSetPrivacySettings`, `canToggleIsPostedToChatPage`).
 */
internal class OwnStoryMenu(
    val onEditCaption: (() -> Unit)?,
    val onEditCover: (() -> Unit)?,
    val onReplaceMedia: (() -> Unit)?,
    val onAudience: (() -> Unit)?,
    /** Přidat nebo změnit hudbu ([hasMusic] říká, co nabídka napíše). */
    val onEditMusic: (() -> Unit)?,
    val hasMusic: Boolean,
    val onRemoveMusic: (() -> Unit)?,
    val onToggleProfile: (() -> Unit)?,
    val onProfile: Boolean,
    val onTogglePin: (() -> Unit)?,
    val pinned: Boolean,
)
