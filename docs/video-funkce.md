# Funkce přehrávače videa

<!-- Generuje ./gradlew updateCodeHealth z VideoFeature a tabulek platforem; ručně neupravovat. -->

Co z funkcí přehrávače má která platforma. Seznam funkcí je `VideoFeature` v `:client:video`,
každá platforma o každé rozhodne úplným `when` (prohlížeč `phoneVideoSupport`, televize
`tvVideoSupport`), takže nová funkce se bez rozhodnutí nepřeloží. Hlídá `verifyVideoFeatures`.

✅ je · ⏳ zatím chybí (dluh) · — vědomě není

| Funkce | Android | iOS | Desktop | TV |
|---|:-:|:-:|:-:|:-:|
| **Seek** — Skok vpřed a vzad: tlačítka, posuvník, klávesy. | ✅ | ✅ | ✅ | ✅ |
| **ScrubPreview** — Náhled místa při přetáčení: dlaždice ze storyboardu, nebo samo video za prstem. | ✅ | ✅ | ✅ | ✅ |
| **DoubleTapSeek** — Dvojí ťuknutí do strany obrazu skočí o krok. | ✅ | ✅ | — | — |
| **Speed** — Rychlost přehrávání; pamatuje se pro další videa. | ✅ | ✅ | ✅ | ✅ |
| **Boost** — Podržení zrychlí na 2×, puštění vrátí nastavenou rychlost. | ✅ | ✅ | ✅ | ✅ |
| **Quality** — Kvalita videa: automatika podle sítě a ruční výběr. | ✅ | ✅ | ✅ | ✅ |
| **Chapters** — Kapitoly z popisu videa: značky na posuvníku, seznam, kapitola pod cílem přetáčení. | ⏳ | ⏳ | ⏳ | ✅ |
| **Queue** — Další a Předchozí video s historií (fronta sledování). | ✅ | ✅ | ✅ | ✅ |
| **UpNext** — Odpočet do dalšího videa po dohrání. | ✅ | ✅ | ✅ | ✅ |
| **ResumeHint** — Pokračování od zapamatované pozice s nápovědou „Pokračuje od…“. | ✅ | ✅ | ✅ | ✅ |
| **Title** — Název videa v ovládání: popisek, bez něj jméno souboru, které o videu něco říká. | ✅ | ✅ | ✅ | ✅ |
| **EndsAt** — Kdy video dohraje při nastavené rychlosti („Konec 21:34", [endsAtEpochSeconds]). | ✅ | ✅ | ✅ | ✅ |
| **WholeFileFallback** — Stream se nerozběhl: hlášení, že se stahuje celé video, s průběhem. | ✅ | ✅ | ✅ | ✅ |
| **LinkStart** — Čas z odkazu na zprávu (`t=1:23`). | ✅ | ✅ | ✅ | — |
| **Ads** — Reklamy ve videu. | ✅ | ✅ | ✅ | ⏳ |
| **Mute** — Ztlumení videa tlačítkem. | ✅ | ✅ | ✅ | — |
| **Keys** — Ovládání klávesnicí nebo dálkovým ovladačem. | ✅ | ✅ | ✅ | ✅ |
| **ControlsLock** — Zámek ovládání proti nechtěnému dotyku. | ✅ | ✅ | ✅ | — |
| **Pip** — Obraz v obraze: okénko nad jinými aplikacemi, na desktopu samostatné okno. | ✅ | ✅ | ✅ | — |
| **Minimize** — Zmenšení do rohu nad aplikací (sledování dál při procházení). | — | — | — | ✅ |
| **SystemControls** — Systémové ovládání přehrávání: MediaSession, Now Playing, mediální klávesy systému. | ✅ | ⏳ | ⏳ | ✅ |
| **WindowFullscreen** — Celá obrazovka okna aplikace. | — | — | ✅ | — |
| **Rotation** — Tlačítko otočení obrazovky. | ✅ | ⏳ | — | — |
| **Brightness** — Jas obrazovky svislým tahem. | ✅ | ✅ | — | — |
| **Volume** — Hlasitost svislým tahem. | ✅ | ⏳ | — | — |

## Zatím chybí

- **Chapters**, Android: session kapitoly čte, prohlížeč je nekreslí
- **Chapters**, iOS: session kapitoly čte, prohlížeč je nekreslí
- **Chapters**, Desktop: session kapitoly čte, prohlížeč je nekreslí
- **Ads**, TV: reklamy ve videu jen v prohlížeči telefonu
- **SystemControls**, iOS: Now Playing pro video chybí
- **SystemControls**, Desktop: mediální klávesy a ovládání přehrávání v systému chybí
- **Rotation**, iOS: vynucení orientace chybí (screenOrientationLockSupported je false)
- **Volume**, iOS: hlasitost tahem chybí (rememberMediaVolume vrací null)

## Vědomě není

- **DoubleTapSeek**, Desktop: dvojklik přepíná celou obrazovku okna, skok mají šipky
- **DoubleTapSeek**, TV: ovladač nemá dotyk
- **LinkStart**, TV: na čas v textu se ovladačem neťuká, čas z popisu nesou kapitoly
- **Mute**, TV: hlasitost řídí televize ovladačem
- **ControlsLock**, TV: na ovladač se omylem nesahá
- **Pip**, TV: místo okénka zmenšení do rohu
- **Minimize**, Android: místo zmenšení do rohu má obraz v obraze
- **Minimize**, iOS: místo zmenšení do rohu má obraz v obraze
- **Minimize**, Desktop: místo zmenšení do rohu má obraz v obraze
- **WindowFullscreen**, Android: aplikace je přes celou obrazovku sama
- **WindowFullscreen**, iOS: aplikace je přes celou obrazovku sama
- **WindowFullscreen**, TV: aplikace je přes celou obrazovku sama
- **Rotation**, Desktop: monitor se z aplikace neotáčí
- **Rotation**, TV: televize se neotáčí
- **Brightness**, Desktop: jas monitoru aplikace neřídí
- **Brightness**, TV: jas řídí televize
- **Volume**, Desktop: myš nemá svislý tah po obrazu; hlasitost je v systému
- **Volume**, TV: hlasitost řídí televize ovladačem
