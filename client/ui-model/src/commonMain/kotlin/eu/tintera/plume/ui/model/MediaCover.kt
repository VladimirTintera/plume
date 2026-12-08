package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.MessageMedia

/**
 * Proč fotka, video nebo GIF ve zprávě není vidět — telefon, televize i hodinky
 * (`docs/poznatky/prohlizec-medii.md`, „Spoilery, mizející a citlivý obsah").
 */
enum class MediaCover {
    /** Odesílatel médium skryl; odkrývá se ťuknutím (OK). */
    Spoiler,

    /** Citlivý obsah podle nastavení účtu; odkrývá se jako spoiler. */
    Sensitive,

    /** Mizející nebo tajné médium ([isSelfDestruct]): náhledy ho neukazují nikdy. */
    SelfDestruct,
}

/**
 * Spoiler od odesílatele nebo citlivý obsah — u fotky, videa i GIFu. `core` vede citlivé médium
 * (`hideSensitive`) i jako spoiler; [isSensitive] je tu kvůli placenému médiu a pro jistotu.
 */
val MessageMedia?.hasSpoilerCover: Boolean
    get() = when (this) {
        is MessageMedia.Photo -> hasSpoiler || isSensitive
        is MessageMedia.Video -> hasSpoiler || isSensitive
        is MessageMedia.Animation -> hasSpoiler || isSensitive
        else -> false
    }

/** Citlivý obsah (fotka, video, GIF) — štítek „Citlivý obsah" místo „Spoiler". */
val MessageMedia?.isSensitiveMedia: Boolean
    get() = when (this) {
        is MessageMedia.Photo -> isSensitive
        is MessageMedia.Video -> isSensitive
        is MessageMedia.Animation -> isSensitive
        else -> false
    }

/**
 * Smí se médium ukázat tam, kde ho uživatel neodkrývá — náhled v citaci, v pruhu připnutých,
 * v pásu prohlížeče, na pozadí náhledu chatu, v náhledu na hodinkách? Mizející nikdy, se spoilerem
 * ani citlivé taky ne: odkrytí je vědomá akce u zprávy. Dřív to každé místo skládalo samo a pruh
 * připnutých na telefonu citlivou fotku ukázal.
 */
val MessageMedia?.showsUncovered: Boolean
    get() = !isSelfDestruct && !hasSpoilerCover

/**
 * Čím je médium zakryté, `null` = je vidět: mizející vždycky ([selfDestruct] — jednorázová hlasovka
 * a kolečko nesou časovač jen na zprávě), spoiler a citlivé, dokud ho uživatel neodkryl ([revealed]).
 */
fun mediaCover(media: MessageMedia?, revealed: Boolean, selfDestruct: Boolean = media.isSelfDestruct): MediaCover? = when {
    selfDestruct -> MediaCover.SelfDestruct
    !media.hasSpoilerCover || revealed -> null
    media.isSensitiveMedia -> MediaCover.Sensitive
    else -> MediaCover.Spoiler
}
