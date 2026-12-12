package eu.tintera.plume.video

/**
 * Funkce přehrávače videa — JEDEN seznam pro všechny platformy (krok 8 návrhu
 * `docs/navrh-video-prehravac.md`). Každá platforma o každé funkci rozhodne úplným `when` bez
 * `else` (prohlížeč `phoneVideoSupport` v `:client:shared`, televize `tvVideoSupport`), takže
 * nový řádek tady je chyba překladu všude, dokud ho někdo nerozhodne. Z těch `when` se generuje
 * matice `docs/video-funkce.md` (`./gradlew updateCodeHealth`, hlídá `verifyVideoFeatures`).
 *
 * Funkce jen pro jednu platformu sem patří taky: ostatní ji výslovně odmítnou
 * ([VideoSupport.NotApplicable]), takže rozdíl je vždycky rozhodnutý a zapsaný, nikdy náhodný.
 * Pravidla funkce patří do [VideoSession] (akce a stav), platforma jen kreslí.
 */
enum class VideoFeature {
    /** Skok vpřed a vzad: tlačítka, posuvník, klávesy. */
    Seek,

    /** Náhled místa při přetáčení: dlaždice ze storyboardu, nebo samo video za prstem. */
    ScrubPreview,

    /** Dvojí ťuknutí do strany obrazu skočí o krok. */
    DoubleTapSeek,

    /** Rychlost přehrávání; pamatuje se pro další videa. */
    Speed,

    /** Podržení zrychlí na 2×, puštění vrátí nastavenou rychlost. */
    Boost,

    /** Kvalita videa: automatika podle sítě a ruční výběr. */
    Quality,

    /** Kapitoly z popisu videa: značky na posuvníku, seznam, kapitola pod cílem přetáčení. */
    Chapters,

    /** Další a Předchozí video s historií (fronta sledování). */
    Queue,

    /** Odpočet do dalšího videa po dohrání. */
    UpNext,

    /** Pokračování od zapamatované pozice s nápovědou „Pokračuje od…“. */
    ResumeHint,

    /** Název videa v ovládání: popisek, bez něj jméno souboru, které o videu něco říká. */
    Title,

    /** Kdy video dohraje při nastavené rychlosti („Konec 21:34", [endsAtEpochSeconds]). */
    EndsAt,

    /** Stream se nerozběhl: hlášení, že se stahuje celé video, s průběhem. */
    WholeFileFallback,

    /** Čas z odkazu na zprávu (`t=1:23`). */
    LinkStart,

    /** Reklamy ve videu. */
    Ads,

    /** Ztlumení videa tlačítkem. */
    Mute,

    /** Ovládání klávesnicí nebo dálkovým ovladačem. */
    Keys,

    /** Zámek ovládání proti nechtěnému dotyku. */
    ControlsLock,

    /** Obraz v obraze: okénko nad jinými aplikacemi, na desktopu samostatné okno. */
    Pip,

    /** Zmenšení do rohu nad aplikací (sledování dál při procházení). */
    Minimize,

    /** Systémové ovládání přehrávání: MediaSession, Now Playing, mediální klávesy systému. */
    SystemControls,

    /** Celá obrazovka okna aplikace. */
    WindowFullscreen,

    /** Tlačítko otočení obrazovky. */
    Rotation,

    /** Jas obrazovky svislým tahem. */
    Brightness,

    /** Hlasitost svislým tahem. */
    Volume,
}

/**
 * Jak platforma funkci [VideoFeature] nese. U [NotYet] a [NotApplicable] patří na konec řádku
 * v `when` komentář s důvodem — matice ho vypíše a bez něj se nevygeneruje.
 */
enum class VideoSupport {
    /** Funkce na platformě je. */
    Yes,

    /** Funkce chybí a měla by být — dluh, doplňuje se jako běžný úkol. */
    NotYet,

    /** Funkce tu vědomě není a nebude (televize se neotáčí, telefon nemá okno). */
    NotApplicable,
}
