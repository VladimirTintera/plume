# Návrh: jeden přehrávač videa pro všechny klienty

Stav: **schválený návrh** (prosinec 2026), otevřené otázky rozhodnuté, srovnaný s kódem
11. 12. 2026 (po tlačítkách Předchozí / Další, společném odpočtu dalšího videa a klávesách
Shift+N / P v prohlížeči). Začíná se televizí (viz „Postup"); kroky 1 až 5 jsou hotové, krok 6 bez iOS (prosinec 2026).

Cíl: přehrávání videa má **jednu logiku** pro telefon (Android), iOS, desktop i televizi.
Platforma dodá jen dvě věci: **engine** (ExoPlayer, AVPlayer, FFmpeg), který umí hrát, a **UI**,
které rozkládá ovládání a převádí dotyk, myš nebo ovladač na povely. A hlavně: přidat funkci
jen na jednu platformu **nesmí jít bez povšimnutí** — překladač donutí rozhodnout ostatní.

## Proč: jak to vypadá dnes

`:client:video` už má první společné kusy (`VideoLoadController`, `VideoProgressRecorder`,
kvality, storyboard, kapitoly, Rozkoukaná videa, odpočet dalšího videa `UpNextCountdown`)
a `:client:ui-model` pravidlo „Předchozí do 3 s, potom od začátku" (`restartsInsteadOfPrevious`,
bere ho i hudba). Všechno ostatní si ale každý klient píše sám, a to v composable funkcích:

- **Telefon**: vnitřní `VideoPage` (`features/media/VideoPage.kt`, soubor 1 600 řádků, funkce
  ~700 řádků kódu; tlačítka, nápovědy a odpočet už jsou v `VideoCenterControls`, `VideoHints`
  a `VideoUpNext`) je ve skutečnosti řadič přehrávače. Drží čtení stavu každých 200 ms, pravidla pro pauzu
  a obnovení po pozadí, skrývání ovládání, skok dvojím ťuknutím, 2× podržením, nápovědu
  „Pokračuje od…", ukládání pozice, pád streamu, heuristiku zavřeného PiP i stavový automat
  gest jasu, hlasitosti a odtažení.
- **Televize**: totéž rozložené do `VideoItemState`, `VideoProgressTracker` (composable
  s posluchači a tikáním po 250 ms), `VideoSourceLoader` (composable), `TvVideoPlayback`
  a `handlePlayerKey`.
- **Další povrchy** (GIF, kolečka, příběhy, hudba u příběhu, ukázky mini aplikací, kolečka na
  televizi) mají každý svůj přehrávač a svůj rytmus čtení stavu (50 ms, každý snímek, 100 ms).

### Co už se rozjelo

| Oblast | Telefon / desktop / iOS | Televize |
|---|---|---|
| Kapitoly | parser je v `:client:video`, **nikdo ho nevolá** | značky na posuvníku, dialog |
| Další video | sousední video v prohlížeči (`adjacentVideoIndex`; video se spoilerem nepřeskočí), bez historie — od kroku 7 `VideoQueue` s historií | fronta `videoQueue` (50 videí, spoiler vynechá) s historií |
| Odpočet dalšího videa | společný `UpNextCountdown` (6 s), prstenec kolem Další | společný `UpNextCountdown`, karta |
| Předchozí do 3 s, potom od začátku | společné `restartsInsteadOfPrevious` (`VideoSkip`) | společné `restartsInsteadOfPrevious` (`TvVideoPlayback.previous`) |
| Klávesy | `videoKey()` → `VideoKey` / `VideoCommand` (i Shift+N / P a mediální Další / Předchozí) | `handlePlayerKey` |
| Reklamy ve videu | společné `VideoAdRotation` (`:client:video`), ⋮ s nahlášením | společné `VideoAdRotation`, akce v řadě, odkaz jako QR, bez nahlášení |
| Přetáčení | tah posuvníkem, šipky ±5 s, čísla skočí hned | krok s potvrzením OK, zrychlení po 8 opakováních, čísla jen nastaví cíl |
| Náhled při přetáčení bez storyboardu | živé přetáčení hlavního přehrávače (jen Android) | druhý ztlumený ExoPlayer |
| Načtení storyboardu | `rememberStoryboard` | `rememberTvStoryboard` (kopie) |
| Stažený úsek na posuvníku | `bufferedSpan` | `downloadedSpan` (kopie) |
| Skrývání ovládání | 3 s (`CONTROLS_HIDE_MS`), v galerii 2 s | 4 s (`CONTROLS_TIMEOUT_MS`) |
| Krok skoku 10 s | `SEEK_STEP_MS` i `JUMP_SEEK_MS` | `VIDEO_SEEK_STEP_MS` |
| Nápověda „Pokračuje od…" | `RESUME_HINT_MS` 6 s (`VideoHints`) | `RESUME_HINT_MS` 6 s (kopie) |
| Rychlost | `AppSettings.videoSpeed` | vlastní `SharedPreferences` „tv_playback" |
| Čas z odkazu (`t=1:23`) | ano | `linkStartMs = 0` natvrdo |
| Systémové ovládání (MediaSession) | **není** (od kroku 7 je na Androidu) | je |
| Zmenšení do rohu / PiP | PiP (Android, iOS, desktop okno) | zmenšení do rohu |

### Co je rozjeté uvnitř enginů (chyby, ne vkus)

- **`isPlaying` znamená na každé platformě něco jiného.** Android: obraz běží (`exo.isPlaying`,
  při čekání na data `false`). Desktop: `playWhenReady && !ended && !failed`, tedy `true`
  i při čekání. iOS: `rate != 0`, `true` hned po `play()`. Na desktopu a iOS proto
  `VideoProgressRecorder.hasPlayed` naskočí před prvním snímkem: zmizí indikátor načítání
  a `VideoLoadController.onPlaybackFailed(hasPlayed)` vezme stream, který se nikdy nerozběhl,
  za chybu místo přechodu na celý soubor.
- **Opakování po chybě**: Android pokračuje z místa chyby, iOS a desktop od začátku.
- **Rychlost v pauze**: Android a desktop ji použijí hned, iOS až při `play()`.
- **Zvuk**: Android má `VideoAudioFocus`, iOS přepíná relaci uvnitř `play`/`pause` bez
  obsluhy přerušení, desktop nic. Parametr `audioFocus` iOS i desktop tiše ignorují.
- **PiP**: `onTogglePlay` používá jen Android, `onReturn` a `leavesViewer` jen desktop,
  desktop nemá automatický vstup a v okénku neukládá pozici.
- **Zapnutá obrazovka**: `KeepScreenOn` je na desktopu prázdné (komentář tvrdí, že desktop
  video nehraje), takže obrazovka při sledování usne.

Nic z toho není chyba jednoho člověka: **nic v kódu nenutí** funkci nebo opravu udělat jednou.
Logika leží v composable funkcích, které ostatní klienti nevidí, a engine vrací holé
vlastnosti, které si každý vykládá po svém.

## Vrstvy

```
            ┌─────────────────────────────────────────────────────────────┐
  UI        │ telefon (M3)      desktop (M3 + myš)   iOS      televize     │  rozložení, vzhled,
  (platforma│ gesta → VideoAction   klávesy → VideoKey → VideoAction       │  vstup → povel
            └──────────────▲──────────────────────────────┬───────────────┘
                 VideoState│ (jen čte)                     │ dispatch(VideoAction)
            ┌──────────────┴──────────────────────────────▼───────────────┐
  Session   │ VideoSession  (:client:video, commonMain, bez UI)           │  VEŠKERÁ pravidla:
  (společná)│  ├ načítání (VideoLoadController)  ├ pozice (Recorder)       │  časovače, skoky,
            │  ├ přetáčení  ├ rychlost  ├ kvalita  ├ storyboard  ├ kapitoly│  fronta, reklamy…
            │  ├ ovládání (skrývání)  ├ fronta  ├ reklamy  ├ chyby         │
            └──────────────▲──────────────────────────────┬───────────────┘
            EngineState    │ (engine hlásí sám)            │ load / play / seek / speed…
            ┌──────────────┴──────────────────────────────▼───────────────┐
  Engine    │ ExoVideoEngine (Android: telefon i TV)  AvVideoEngine (iOS)  │  jen přehrát,
  (platforma│ FfmpegVideoEngine (desktop)       + EngineCapabilities       │  žádné rozhodování
            └─────────────────────────────────────────────────────────────┘
  Host      PiP, zmenšení do rohu, MediaSession / Now Playing, zapnutá obrazovka, celá obrazovka
  (platforma okna, otočení, jas a hlasitost → HostCapabilities + volání ze session
```

### 1. Engine (`VideoEngine`, platforma)

Nahradí dnešní dvojici `VideoSink` (`:client:video`) a `expect class VideoPlayer` (`shared`).
**Jen hraje a hlásí, co se děje** — nerozhoduje nic.

```kotlin
interface VideoEngine {
    val state: StateFlow<EngineState>       // engine ho píše SÁM
    val capabilities: EngineCapabilities

    fun load(source: EngineSource)          // soubor, nebo stream nad souborem TDLib
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun setSpeed(rate: Float)               // platí HNED, i v pauze (kontrakt, ne vlastnost iOS)
    fun setMuted(muted: Boolean)
    fun setScrubbing(enabled: Boolean)      // jen s capabilities.liveScrub
    fun release()
}

data class EngineState(
    val positionMs: Long,
    val durationMs: Long,                   // 0 = neznámá
    val phase: EnginePhase,                 // Idle, Buffering, Playing, Paused, Ended, Failed
    val playWhenReady: Boolean,
    val aspectRatio: Float?,
    val error: EngineError?,
)

data class EngineCapabilities(
    val streaming: Boolean,                 // dnes videoStreamingSupported
    val fragmentedStreaming: Boolean,
    val fragmentedNeedsHls: Boolean,
    val liveScrub: Boolean,
    val decoder: (codec: String, width: Int, height: Int) -> VideoDecoder,
)
```

- **`phase` místo `isPlaying`.** „Hraje" = obraz běží; čekání na data je `Buffering`. Tím
  zmizí chyba s `hasPlayed` výš a session ji nemusí obcházet po platformách.
- **Stav hlásí engine, UI ho netahá.** Engine si tiká sám (ExoPlayer pozici nehlásí,
  takže tam zůstane smyčka, ale jedna a uvnitř enginu, a jen dokud video hraje nebo čeká)
  a ostatní vrstvy jen čtou. Dnes má každý povrch vlastní smyčku s jiným rytmem.
- **Kontrakt enginu je test** (`VideoEngineContract`): stejné scénáře (načíst, skočit, rychlost
  v pauze, chyba a opakování, konec) proti každému enginu. Desktopový FFmpeg běží v `jvmTest`,
  ExoPlayer a AVPlayer na zařízení / simulátoru. Rozdíly typu „opakování od začátku" pak shodí
  test, ne uživatele.
- **ExoPlayer je jeden pro telefon i televizi** (`androidMain` v `:client:video`). Dnes má
  telefon svůj obal v `shared/androidMain` (`TextureView`) a televize vlastní `ExoVideoSink`
  s `PlayerView`.

### 2. Session (`VideoSession`, společná logika)

Jedna instance na přehrávané video. **Všechna pravidla jsou tady**: co se stane po ťuknutí,
po skoku, po konci, po chybě, kdy zmizí ovládání. Platforma ji nemůže obejít, protože engine
UI vůbec nedostane (viz „Co nás donutí").

```kotlin
class VideoSession(
    engine: VideoEngine,
    host: VideoHost,                        // PiP, MediaSession… (viz níž)
    request: VideoRequest,                  // zpráva, video, čas z odkazu, fronta
    deps: VideoSessionDeps,                 // soubory, pozice, nastavení, reklamy, hodiny, scope
    timings: VideoTimings = VideoTimings.Default,
) {
    val state: StateFlow<VideoState>        // co UI čte: mění se jen po akci nebo události
    val progress: StateFlow<VideoProgress>  // pozice, délka, stažený úsek: ~4× za vteřinu
    fun dispatch(action: VideoAction)       // jediné, čím UI něco mění
}

sealed interface VideoAction {
    data object TogglePlay : VideoAction
    data class SeekBy(val steps: Int) : VideoAction          // ±10 s × kroky (dvojí ťuknutí sčítá)
    data class SeekToFraction(val fraction: Float) : VideoAction
    data class Scrub(val event: ScrubEvent) : VideoAction    // Start, MoveTo, Step, Commit, Cancel
    data class Boost(val held: Boolean) : VideoAction        // podržení = 2×
    data class Speed(val change: SpeedChange) : VideoAction  // Cycle, Faster, Slower
    data class ChooseQuality(val choice: VideoQualityChoice) : VideoAction
    data object ToggleMute : VideoAction
    data object FromBeginning : VideoAction                  // „Od začátku" u nápovědy
    data class Chapter(val index: Int) : VideoAction
    data class Queue(val command: QueueCommand) : VideoAction // Next, Previous, PlayUpNextNow, CancelUpNext
    data object Interacted : VideoAction                     // ukázat ovládání, odložit skrytí
    data object Retry : VideoAction
    data class Host(val command: HostCommand) : VideoAction  // EnterPip, Minimize, Restore, Fullscreen…
}
```

`VideoState` je jeden neměnný snímek: přehrávání (fáze), načítání
(čeká se / výměna kvality / procenta), nápověda „Pokračuje od", viditelnost ovládání, přetáčení
(cíl, snímek ze storyboardu, kapitola pod cílem), rychlost a 2×, kvality, kapitoly, fronta
a odpočet dalšího, reklama, chyba a **`features: Map<VideoFeature, Availability>`** — co se na
téhle platformě a u tohohle videa dá použít.

- **Časovače jsou v session** (skrývání ovládání, nápověda „Pokračuje od", odpočet dalšího
  videa, zrušení nepotvrzeného přetáčení, sčítání dvojího ťuknutí), na vstříknutých hodinách.
  Testují se ve virtuálním čase jako `CloudSyncEngineTest`. Dnes je to šest `LaunchedEffect`
  na dvou platformách s rozdílnými čísly.
- **Hodnoty časovačů mají výchozí sadu, kterou si platforma může změnit** (`VideoTimings`):
  ```kotlin
  data class VideoTimings(
      val controlsHideMs: Long = 3_000,     // skrytí ovládání při hraní
      val resumeHintMs: Long = 6_000,       // „Pokračuje od…"
      val seekStepMs: Long = 10_000,        // skok ±, dvojí ťuknutí, J/L, převíjení na ovladači
      val upNextCountdownMs: Long = 6_000,  // odpočet dalšího videa (dnes `UP_NEXT_MS`)
      val scrubIdleCancelMs: Long = 8_000,  // nepotvrzené přetáčení se zruší
      // …
  ) {
      companion object { val Default = VideoTimings() }
  }
  ```
  Platforma, která má důvod k jiné hodnotě, ji změní na jednom místě, kde session skládá
  (televize: `VideoTimings.Default.copy(controlsHideMs = 4_000)` — ovládání se čte z gauče).
  Výchozí hodnoty jsou jedny a odchylka je vidět na jednom řádku, ne jako druhá konstanta ve
  druhém souboru. **Ve `VideoTimings` jsou jen čísla, ne pravidla**: co se po uplynutí stane,
  je v session pro všechny stejně.
- **Dnešní kusy `:client:video` se stanou částmi session**: `VideoLoadController` (načítání),
  `VideoProgressRecorder` (pozice), `videoQualities`/`pickVideoQuality` (kvalita),
  `parseStoryboardMap` (storyboard), `videoChapters` (kapitoly). Navíc se přesunou pravidla
  z composable funkcí: lepidlo kvality (dnes dvakrát), načtení storyboardu (dvakrát), skoky
  a přetáčení televize, fronta a historie, reklamy z `MediaViewerViewModel`.
- **Přetáčení má dva režimy, oba ve session**: `Live` (tah prstem nebo myší, náhled hned)
  a `Confirm` (ovladač: krokuje cíl, skočí po OK, Zpět zruší). Platforma si zvolí režim, pravidla
  (krok, zrychlení po opakování, desetiny čísly, zrušení po nečinnosti) jsou jedna.
- **Fronta (`VideoQueue`)** — „Další video" s odpočtem mají oba, ale každý nad jiným modelem:
  televize frontu (`videoQueue`, `VideoRequest.next`) a historii (`TvVideoPlayback.history`),
  prohlížeč na telefonu sousední stránku (`adjacentVideoIndex`) bez historie a s jiným pravidlem
  pro spoiler. Session z toho udělá jednu frontu; prohlížeč jí dodá své stránky jako zdroj.
- **Odpočet dalšího videa je společný už dnes** (`UpNextCountdown`). Do kroku 1 stál na Compose
  (`mutableStateOf`, `withFrameMillis`, `@Composable UpNextEffect`); teď má `StateFlow` a časovač
  v korutině, jako budou mít ostatní časovače session.

### Stav jako `StateFlow`, rozdělený podle rytmu

**`:client:video` nezávisí na Compose** (rozhodnutí z prosince 2026). Dnes ho tahá kvůli
`mutableStateOf` ve `VideoLoadController` a `VideoProgressRecorder` a anotacím `@Stable`
/ `@Immutable`; session i engine vystaví `StateFlow` a obě třídy přejdou na něj taky.
Session se pak testuje čistě v korutinách (`runTest` a virtuální čas) a stejně dobře ji
může použít i kód mimo Compose (služba přehrávání na pozadí, MediaSession).

- **Konzument si bere jen svůj kus**: `session.state.map { it.speed }.distinctUntilChanged()`
  (nebo pomocník `session.select { it.speed }`). Dál projde jen změna rychlosti; `StateFlow`
  sám pouští jen hodnotu, která se liší podle `equals`, a `data class` to dává zadarmo.
- **Proč dva toky, ne jeden**: pozice se mění ~4× za vteřinu. Kdyby byla ve `VideoState`,
  každé tiknutí by vyrobilo nový snímek celého stavu a KAŽDÝ odběratel (ovládání, dialog
  kvality, MediaSession, kapitoly) by ho musel aspoň projít svým `map`. Mapování je levné, ale
  zbytečné; hlavně v Compose by `collectAsState()` celého stavu vedlo k rekompozici všeho, co
  ho čte. Proto **`progress`** zvlášť (posuvník, čas, „končí v", proužek) a **`state`** s tím,
  co se mění jen po akci nebo události (fáze, ovládání, rychlost, kvalita, fronta, chyba).
- **V Compose**: `val speed by session.select { it.speed }.collectAsState(...)` v té části UI,
  která rychlost ukazuje; posuvník sbírá `progress`. Skupina parametrů z `state` pro composable
  bude `data class` — stabilitu jí bez anotací dá konfigurační soubor stability kompilátoru
  (`stabilityConfigurationFiles`), takže ani anotace z Compose v modulu nejsou potřeba.
- **Odvozené hodnoty počítá session**, ne každý konzument zvlášť (`features`, kapitola pod
  cílem přetáčení, „končí v"): kdyby si je skládal každý klient z toků sám, byla by to zase
  kopie logiky.

### 3. Host (`VideoHost`, služby platformy)

Co nepatří do přehrávání samotného, ale přehrávač to ovládá: **PiP**, **zmenšení do rohu**
(televize), **systémové ovládání** (MediaSession na Androidu, Now Playing na iOS), **zapnutá
obrazovka**, **celá obrazovka okna** (desktop), **otočení**, **jas a hlasitost tahem**.

```kotlin
interface VideoHost {
    val capabilities: HostCapabilities      // pip, minimize, systemControls, windowFullscreen…
    fun keepScreenOn(on: Boolean)
    fun publish(nowPlaying: NowPlaying?)    // MediaSession / Now Playing; null = skrýt
    fun execute(command: HostCommand)       // EnterPip, Minimize, Restore, ToggleWindowFullscreen…
    val events: Flow<HostEvent>             // PiP zavřen, tlačítko v PiP, systémové Play/Další…
}
```

KDY se do PiP vstoupí automaticky, co se stane s pozicí v okénku, kdy pustit MediaSession —
to rozhoduje session. Host jen provede. Tím zmizí dnešní nerovnost (`onReturn` jen desktop,
`onTogglePlay` jen Android) a telefon dostane MediaSession, kterou má zatím jen televize.

### 4. UI (platforma)

UI dostane `VideoState`, `dispatch` a **neprůhledný** `VideoSurface(session)` na obraz. Řeší:

- **rozložení a vzhled** (M3 na telefonu, tv-material, desktop s myší),
- **převod vstupu na povely**: gesta telefonu (dvojí ťuknutí → `SeekBy`, podržení → `Boost`),
  myš na desktopu, ovladač na televizi.

**Klávesy mají jednu tabulku.** `VideoKey` (logická klávesa: `Left`, `Right`, `Ok`, `Digit(n)`,
`Rewind`, `FastForward`, `PlayPause`, `Next`, `Previous`, `J`, `L`, `M`, `Faster`, `Slower`…) → `VideoAction` je
v `:client:video`; desktop a televize převádějí jen své kódy kláves na `VideoKey`. Dnes má
telefon čistou funkci `videoKey()` a televize vlastní `handlePlayerKey` s jiným pořadím priorit.

Co kreslí obě platformy stejně, ale bez Material (posuvník se staženým úsekem a značkami
kapitol, snímek storyboardu, odpočet dalšího videa jako kruh), patří do nového modulu
`:client:video-ui` nad Compose foundation (vzor `:client:ui-components`). Telefon i televize
ho obalí svými barvami.

## Capabilities: pevná sada, nebo proměnlivá?

**Doporučení: sada funkcí je pevná a společná; proměnlivé jsou jen schopnosti enginu a hostu,
a to jako data.**

- **`VideoFeature` je jeden seznam pro všechny platformy**: `Seek`, `ScrubPreview`, `Speed`,
  `Boost`, `Quality`, `Chapters`, `Queue`, `Ads`, `ResumeHint`, `Pip`, `Minimize`,
  `SystemControls`, `WindowFullscreen`, `Rotation`, `BrightnessVolume`… Logika každé funkce
  existuje jednou a běží všude, kde ji engine a host unesou.
- **Proměnlivé je to, co platforma UMÍ** (`EngineCapabilities`, `HostCapabilities`), ne co
  dělá. Session z nich (a z videa: storyboard, kapitoly, kvality, mizející médium) spočítá
  `state.features` a UI ukáže jen dostupné. Televize tak „funkci navíc" nemá v kódu — má hostu,
  který umí `Minimize`, a session ji nabídne. Kdyby zmenšení do rohu jednou chtěl tablet, nic
  se nepíše znovu.
- **Žádné funkce jen v jedné platformě mimo seznam.** Kdo potřebuje něco jen pro televizi,
  přidá řádek do `VideoFeature`; ostatní platformy ho musí výslovně odmítnout (viz níž). Tak je
  rozdíl vždycky rozhodnutý a zapsaný, nikdy náhodný.
- **Proč ne „pluginy" s proměnlivou sadou funkcí**: registr, do kterého se funkce přihlašují,
  by šel obejít stejně snadno jako dnešní composable — nová funkce by se zaregistrovala jen
  tam, kde ji někdo zrovna dělá. Pevný seznam a úplné `when` je tentýž princip, jakým projekt
  dělá typy zpráv (`docs/poznatky/sdilene-ui.md`, „sealed typy a úplné when, ne registr").

## Co nás donutí (vynucení)

Tohle je jádro návrhu — bez něj se to rozjede znovu.

1. **UI na engine nedosáhne.** `VideoEngine` je `internal` v `:client:video` (nebo za
   rozhraním, které UI moduly nevidí); UI dostane jen `VideoState`, `dispatch` a
   `VideoSurface(session)`. Kdo chce přidat skok, musí přidat `VideoAction` — a tím je ve
   společné vrstvě. Překladač to hlídá sám.
2. **Každá platforma rozhodne o každé funkci.** Každý klient má jednu funkci
   ```kotlin
   fun tvSupport(feature: VideoFeature): Support = when (feature) {
       VideoFeature.Seek -> Support.Yes
       VideoFeature.Ads -> Support.NotYet("reklamy na TV: roadmap")
       VideoFeature.Rotation -> Support.NotApplicable("televize se neotáčí")
       …                                    // úplné when, bez else
   }
   ```
   Nový řádek ve `VideoFeature` = chyba překladu na telefonu, iOS, desktopu i televizi, dokud
   ho někdo nerozhodne. `NotYet` je dluh, `NotApplicable` vědomé rozhodnutí.
3. **Tabulka funkcí se generuje** (`./gradlew updateCodeHealth`, jako katalog komponent):
   `docs/video-funkce.md` vypíše matici platforma × funkce z těch `when`. Rozjeté funkce jsou
   pak vidět v diffu PR, ne až u uživatele.
4. **Kontrola zdrojáků `verifyVideoLayering`** (podtřída `SourceCheckTask`, vzor
   `verifyCoreLayering`): `androidx.media3`, `AVPlayer`/`AVFoundation` a FFmpeg smí jen balíček
   enginů; mimo `:client:video` se nesmí volat metody enginu a v UI přehrávače se nesmí
   zakládat `LaunchedEffect` s `delay` (časovače patří do session).
5. **Testy session s falešným enginem** (`FakeVideoEngine`, virtuální čas) pokrývají každou
   funkci. Testy enginů (`VideoEngineContract`) hlídají, že `phase`, rychlost, opakování
   a konec znamenají na každé platformě totéž.
6. **Pravidlo v CLAUDE.md**: „Nová funkce videa = řádek ve `VideoFeature`, akce a stav ve
   `VideoSession`, test; UI jen kreslí a převádí vstup." Pravidlo samo nic nevynutí, ale řekne,
   proč body 1–4 padají.

## Kdo session drží

- **Televize**: jedna session v `TvVideoPlayback` (přežije zmenšení do rohu a další video
  z fronty), engine jeden na proces jako dnes.
- **Telefon, desktop, iOS**: session pro aktivní stránku prohlížeče. Engine drží prohlížeč
  (jeden, ať se při listování nevytváří nový dekodér), session se mění se stránkou. PiP na
  desktopu (okno) převezme session i s enginem — dnes si okénko tiká samo a pozici neukládá.
- **Další povrchy** (GIF, tichá kolečka, ukázky mini aplikací) dostanou jen engine a malou
  „smyčkovou" session bez ovládání (`LoopSession`: hraj, když je vidět, ztlum, smyčka). Kolečko
  se zvukem a příběhy použijí `VideoSession` s podmnožinou funkcí — stejné `phase`, stejný
  zvuk, žádné vlastní smyčky čtení stavu.

## Postup (každý krok samostatný PR, aplikace funguje po každém)

**Napřed televize, celá** (rozhodnuto v prosinci 2026): je menší, nemá gesta, už má třídu stavu
(`VideoItemState`) a jeden přehrávač na proces (`TvVideoPlayback`). Telefon přijde, až session
na televizi stojí — dostane hotové API a jen ho rozšíří o své funkce.

### Televize

1. ✅ **`VideoEngine`, `EngineState` (`StateFlow`, `phase`) a `ExoVideoEngine`** v `androidMain`
   modulu `:client:video` nad dnešními `setVideoFile` / `setVideoStream` a `VideoAudioFocus`.
   Televize přejde z `ExoVideoSink` na něj; telefon zůstává na svém `VideoPlayer`.
   `VideoLoadController`, `VideoProgressRecorder` a `UpNextCountdown` přejdou na `StateFlow`
   (telefon je bude sbírat přes `collectAsState`) a modul ztratí závislost na Compose.
   `FakeVideoEngine` pro testy. Odchylky od návrhu: engine má navíc `position()` (přesná pozice
   pro výměnu kvality a Předchozí do 3 s, stav je z posledního tiknutí) a `unload()` (výměna
   videa ve frontě televize); tiká, dokud hraje, bez ohledu na odběratele (kdo by se přihlásil
   uprostřed, čekal by na další událost); `EngineCapabilities` zatím bez `decoder` (přijde
   s enginy telefonu v kroku 6). Ke staré smyčce `VideoSink` vede most `EngineVideoSink`.
2. ✅ **Kostra `VideoSession` na televizi**: pohltí `VideoItemState`, `VideoProgressTracker`
   (posluchače a tikání) a `VideoSourceLoader` (odběr souboru, kvalita, zrušení opuštěného
   stahování). UI televize čte `state` a `progress`, mění jen `dispatch`.
   Odchylky od návrhu: session drží `TvVideoPlayback` a mění ji s každým videem (engine zůstává);
   konstruktor bere zprávu (`video`, `chatId`, `messageId`, čas z odkazu), ne `VideoRequest`
   televize, a místo fronty háček `onEnded` — fronta a odpočet zůstávají v `TvVideoPlayback` do
   kroku 4. Přetáčení s potvrzením, skoky ±10 s, „Pokračuje od…" a chyby jsou v session už teď
   (s testy, `VideoSessionTest`), protože bez nich by `VideoItemState` nešlo zrušit; krok 3 tak
   zbývá rychlost, storyboard, skrývání ovládání, kapitoly a čas z odkazu. Z povelů pro telefon
   jsou hotové `Scrub(MoveTo)` (živě, s návratem po `Cancel`), `SeekToFraction`, `Boost`
   a `Host(HostCommand)` s rozhraním `VideoHost` (jedna metoda `perform`); televize přes `Host`
   zmenšuje do rohu, takže zrušení přetáčení a nápovědy při zmenšení je pravidlo session.
   `VideoTimings` má zatím jen čísla, která session používá (bez skrývání ovládání a odpočtu),
   navíc zrychlené přetáčení (po 8 opakováních krok 30 s). `PlayedQuality` přešla z televize
   do `:client:video` (`playedQuality`), síť session dostává jako tok stropu
   (`maxVideoLines`, `null` = síť se ještě neozvala).
3. ✅ **Funkce televize do session, každá s testy**: přetáčení s potvrzením (krok, zrychlení,
   desetiny, zrušení po nečinnosti), skoky ±10 s, rychlost (jedno úložiště s telefonem),
   storyboard, „Pokračuje od", skrývání ovládání, kapitoly, chyby, čas z odkazu.
   Přetáčení, skoky, „Pokračuje od…" a chyby přinesl už krok 2; krok 3 přidal (testy
   `VideoSessionFeaturesTest`, společný harness `VideoSessionHarness`):
   - **rychlost**: rozhraní `VideoSpeedStore` (telefon ho v kroku 7 obalí kolem
     `PlaybackSettings.videoSpeed`, televize má `TvVideoSpeedStore` nad `SharedPreferences`),
     povely `SetSpeed`, `CycleSpeed`, `StepSpeed`; `VoiceSpeed.step` přešel z telefonu do modulu.
     Rychlost platí hned i při zápisu na pozadí a sleduje změnu odjinud (synchronizace);
     podržené 2× ji přebije až do puštění. `VideoSessionDeps.playbackRate` zmizel.
   - **ovládání** (`ControlsVisibility`, `VideoState.controlsVisible`): drží se, dokud video
     nehraje nebo se přetáčí, a s `HoldControls` (řada akcí, dialogy); jinak zmizí po
     `VideoTimings.controlsHideMs` od `ShowControls`. Konec držení spustí časovač, jako by se
     sáhlo na ovladač. Výchozí 3 s jako telefon, televize 4 s. `HideControls` pro ťuknutí
     na telefonu.
   - **kapitoly** z popisku zprávy (session si zprávu dočte, `VideoSessionDeps.conversations`):
     `VideoState.chapters`, právě hrající `VideoProgress.chapter` a kapitola pod cílem
     přetáčení `VideoScrub.chapter`.
   - **storyboard**: mapu čte session (`VideoSessionDeps.readText`), `VideoState.storyboard`
     (`StoryboardTiles`) a dlaždice pod cílem `VideoScrub.frame`; obrázek dekóduje UI.
   - **„končí v"**: `VideoProgress.remainingMs` při nastavené rychlosti, u videí pod minutu `null`.
   - **čas z odkazu** session uměla od kroku 2 (`linkStartMs`), krok 3 dal test. Televize odkaz
     s časem zatím nikde neotevírá, takže ho nepředává.
4. ✅ **Fronta a historie** (`VideoQueue`: další, předchozí do 3 s, odpočet dalšího videa)
   a **`VideoKey`** — tabulka kláves místo `handlePlayerKey`.
   - `VideoQueue<T>` je mimo session (session patří jednomu videu, fronta celému sledování);
     platforma dodá `nextOf` a `show`. Odpočet je v ní, `TvVideoPlayback.upNext` je jen odkaz.
   - Tabulka `videoKeyCommands(VideoKey, VideoKeyContext) → VideoKeyResult` vrací povely
     (`PlayerCommand`: `Session(VideoAction)`, fronta, řada akcí, výběr kvality) a příznak
     spotřebování — klávesa, kterou přehrávač nezná, ukáže ovládání a zruší odpočet, ale
     dojde dál (Zpět k `BackHandler`). Obsahuje i klávesy klávesnice telefonu a desktopu
     (J, L, `<`, `>`); šipky v režimu živého přetáčení (telefon: posun o 5 s, listování)
     doplní krok 7, kdy na tabulku přejde `videoKey()` ze `shared`.
   - Oprava navíc: Předchozí, které jen vrátí video na začátek, zruší odpočet dalšího.
5. ✅ **`VideoHost` televize**: zmenšení do rohu a MediaSession (`QueueSessionPlayer`) z
   `TvVideoPlayback`.
   - Zmenšení a relace jsou `TvVideoHost` (tvApp); `TvVideoPlayback` už nezná ani `MediaSession`,
     ani příznak zmenšení (čte ho z hostu).
   - `MediaSession` je ve sdíleném modulu (`VideoMediaSession` v androidMain `:client:video`,
     závislost `media3-session`), aby ji v kroku 7 vzal i telefon. Další a předchozí z relace
     hlásí `SystemControl` (enum v commonMain), ne vlastní volání do fronty.
   - Odchylka od rozhraní v návrhu (`capabilities`, `keepScreenOn`, `publish(NowPlaying)`,
     `events`): `VideoHost` zůstává jedna metoda `perform`. Televize zbytek nepotřebuje
     (obrazovku drží zapnutou přehrávač, „Právě hraje" plní media3 z přehrávače); rozhraní
     poroste v kroku 7 s PiP a Now Playing na telefonu a iOS, kde bude vidět, co opravdu chtějí.

### Telefon, desktop, iOS

6. ✅ (bez iOS) **Enginy telefonu**: Android vezme `ExoVideoEngine` z kroku 1 (jeden ExoPlayer
   pro telefon i televizi), iOS `AvVideoEngine`, desktop `FfmpegVideoEngine` (výstup zvuku jako
   rozhraní, dnes `AudioEngine` ve `shared`) a `VideoEngineContract` proti každému. **Tady
   spadne oprava `isPlaying` na desktopu a iOS** — kdyby čekat nešla, dá se opravit samostatně dřív.
   - `VideoPlayer` telefonu je na Androidu a desktopu obal nad enginem; obrazovky se nezměnily
     (přejdou na session v kroku 7). Engine dostal `LoadOptions` (`loop`, `silent`) a smlouvu
     pro `play()` po dohrání a po chybě; `ExoVideoEngine` převzal z telefonu smyčku, obsah bez
     zvuku (fokus, sluchátka), opakování po chybě a „hraje" v režimu přetáčení.
   - **iOS samostatně** (rozhodnuto 12. 12. 2026): CI iOS u PR nestaví a engine se musí ověřit
     na Macu. (Přeložit kód pro iOS jde i na Windows — `:client:shared:compileKotlinIosSimulatorArm64`
     — link a spuštění ne.) `isPlaying` na iOS (`rate != 0`) je do té doby rozjeté.
   - **Odchylka: desktopový engine je ve `shared` (jvmMain), ne v `:client:video`.** FFmpeg,
     `StreamingIo` a `AudioEngine` (sdílený s hlasovkami) jsou tam a snímky jsou obrázky Skii;
     přesun by táhl zvuk i obraz do modulu bez UI a televize ho nepotřebuje. Zvuk proto zatím
     není rozhraní. Vrátí se k tomu kontrola `verifyVideoLayering`.
   - **Kontrakt běží jen nad desktopem** (`VideoEngineContract` v jvmTest `shared`): ExoPlayer
     a AVPlayer potřebují zařízení a testy na zařízení projekt nemá.
   - **Telefon ověřený na emulátoru** (Pixel 10, Android 17, 12. 12. 2026): stream 400MB videa
     (indikátor načítání do prvního snímku, fokus `GAIN_TRANSIENT` za hraní a uvolněný v pauze),
     pauza drží pozici, skok v pauze zůstane v pauze, rychlost 1,5× nastavená v pauze platí po
     spuštění, tah posuvníkem v pauze ukazuje snímky; náhled GIFu (`loop`, `silent`) hraje dokola
     a fokus nebere. Desktopová aplikace a televize po změnách `ExoVideoEngine` ručně ověřené nejsou.
7. ✅ **`VideoPage` na session**: přetáčení tahem (`Live`), dvojí ťuknutí, 2×, kvalita, reklamy
   z `MediaViewerViewModel`, `VideoHost` s PiP, zapnutou obrazovkou a celou obrazovkou okna.
   Prohlížeč přejde z `adjacentVideoIndex` na `VideoQueue` (Další, Předchozí a odpočet už má,
   přibude historie a jedno pravidlo pro spoiler). Nově pro uživatele (samostatné PR):
   **MediaSession / Now Playing pro video** (rozhodnuto v prosinci 2026).
   - **Hotové** (12. 12. 2026): stránka prohlížeče, náhled přílohy i sdílení jedou přes
     `VideoSession` (`rememberVideoPageSession`, `VideoPageMedia`); přetáčení, dvojí ťuknutí,
     2×, kvalita, rychlost (`VideoSpeedStore` nad `AppSettings.videoSpeed`), pozice,
     „Pokračuje od…", chyby i šipky klávesnice (`SeekKeys.Jump` v `videoKeyCommands`) jsou
     pravidla session; `VideoHost` stránky dělá PiP a celou obrazovku okna. Session navíc umí
     soubor z disku (`localPath`), mizející médium bez streamování (`streaming = false`)
     a streamování podle `EngineCapabilities`. iOS jede přes `PolledVideoEngine` (adaptér nad
     `VideoPlayer`), dokud nebude `AvVideoEngine`.
   - **Odchylky**: engine je dál jeden na stránku (`rememberVideoPlayer`), ne jeden pro celý
     prohlížeč; zapnutý displej (`KeepScreenOn`) zůstal composable ve stránce, ne služba hosta;
     PiP na desktopu bere dál `VideoPlayer` (okénko ho drží déle než stránka).
   - **Fronta prohlížeče** (druhé PR kroku 7): prohlížeč jede na `VideoQueue` (`rememberViewerVideoQueue`,
     položkou je id zprávy, „pustit" je posun pageru). Fronta k tomu dostala `previousOf`
     (předchozí bez historie — prohlížeč zná video před hrajícím, televize ne), `playsAlone`
     (odpočet přeskočí zakryté video; Další na něj vede dál) a `follow` (přelistování tahem
     vezme stránku za hrající bez spuštění a historii zahodí). Prohlížeč tím získal historii;
     `videoSkip` a `rememberVideoUpNext` zmizely.
   - ✅ **MediaSession pro video na Androidu** (samostatné PR, 12. 12. 2026): notifikace
     přehrávání ve `VideoPlaybackService`, na pozadí video stojí a Přehrát z relace zmizí,
     viz „MediaSession pro video" v `docs/poznatky/prohlizec-medii.md`. Now Playing na iOS
     čeká na `AvVideoEngine`.
   - **Ověřeno na emulátoru** (Pixel 10, Android 17, 12. 12. 2026): stream 610MB videa,
     jedno načtení, samo se schovávající ovládání, pauza, dvojí ťuknutí (+10 s), cyklus
     rychlosti, tah posuvníkem v pauze, návrat do galerie (pauza, uvolněný fokus),
     „Pokračuje od…" a „Od začátku", PiP tlačítkem i Domů a návrat z něj bez nového načtení.
     Neověřené: náhled přílohy a sdílení (soubor z disku), 2× podržením, klávesnice,
     desktop a televize po změnách session.
8. ✅ **Vynucení**: `VideoFeature` + `when` na každé platformě + generovaná matice
   + `verifyVideoLayering`. Funkce jen z jedné strany (kapitoly, fronta, reklamy, MediaSession)
   se objeví jako `NotYet` a dál se doplňují jako běžné úkoly.
   - **Hotové** (12. 12. 2026): `VideoFeature` a `VideoSupport` (`Yes` / `NotYet` /
     `NotApplicable`) v `:client:video`; tabulky `phoneVideoSupport` (prohlížeč ve `shared`,
     jedna pro Android, iOS a desktop, liší-li se platformy, vnořené `when (platform)`)
     a `tvVideoSupport`. Matici `docs/video-funkce.md` píše `updateCodeHealth`, hlídá
     `verifyVideoFeatures` (i tvar řádku a důvod u `NotYet` / `NotApplicable`).
     `verifyVideoLayering` drží knihovny přehrávání v enginech (seznam s důvody) a nedovolí
     UI přehrávače ovládat engine mimo `VideoSession`; ztlumení proto přešlo na
     `VideoAction.SetMuted` (session ho zopakuje po každém načtení).
   - **Odchylky od návrhu**: důvod `NotYet` / `NotApplicable` je komentář na konci řádku, ne
     text v `Support.NotYet("…")` — český literál v kódu by shodil `verifyNoHardcodedText`
     a matice se stejně generuje ze zdrojáku. Telefon, iOS a desktop mají jednu tabulku místo
     tří `actual` (tři kopie téhož výčtu shodily `verifyNoClones`; prohlížeč je jeden). Kontrola
     je v `plume.code-health`, ne `SourceCheckTask`: dívá se přes víc modulů a seznam výjimek
     má celé cesty. `VideoEngine` není `internal` (bod 1 „Co nás donutí“): stránka i televize
     engine zakládají a předávají session, kontrola proto hlídá volání jeho metod v UI.
     Pravidlo „žádné `LaunchedEffect` s `delay` v UI“ se nevynucuje — zbylé prodlevy jen drží
     nápovědu (zámek, skok, hlasitost, jas), časování přehrávání je v `:client:video`.
9. **Ostatní povrchy** (GIF, kolečka, příběhy, hudba u příběhu, ukázky mini aplikací, kolečka
   na televizi) na engine a `LoopSession` / `VideoSession`.
   Ve třech PR:
   - ✅ **Smyčky** (12. 12. 2026): `LoopSession` v `:client:video` a `LoopingVideo` ve `shared`
     pro GIF v bublině i v náhledu, tiché kolečko a ukázku mini aplikace (ta teď hraje potichu).
   - ✅ **Kolečko se zvukem a náhled nahrávky** na telefonu i televizi (`ClipSession`): průběh
     a konec ze stavu enginu místo smyček po 50 a 100 ms; televize přešla z vlastního ExoPlayeru
     na `ExoVideoEngine`. Odchylka: náhled nahrávky má pro tichou smyčku a přehrání se zvukem
     dva přehrávače (`LoopingVideo` / `ClipSession`), ne jeden přenačítaný.
   - ✅ **Příběhy a hudba u příběhu** (video příběhu na telefonu i televizi, hudba spolu s ním,
     náhled úseku hudby v editoru): taky `ClipSession`, rozšířená o smyčku (hudba pod videem),
     konec úseku, ztlumení a pauzu zvenku; obal `rememberClipSession` ve `shared`. Krokem 9 už
     žádný povrch videa nečte stav přehrávače vlastní smyčkou. Odchylka: `StoryTimer` (fotka
     a video, které přehrát nejde) zůstává smyčkou po snímcích v UI — je to čas příběhu, ne
     přehrávače.

**Riziko pořadí**: API session se bude tvarovat podle televize. Proto `VideoAction`
a `VideoState` už v kroku 2 nesou i to, co potřebuje telefon (přetáčení `Live`, `Boost`,
`Host(EnterPip)`), jen je televize zatím nevolá; review kroku 2 se má podívat i očima
`VideoPage`.

## Otevřené otázky

1. ~~**Stav jako snímkový stav Compose, nebo `StateFlow`?**~~ Rozhodnuto: `StateFlow`, bez
   Compose v `:client:video`, rozdělený na `state` a `progress` (viz „Stav jako `StateFlow`").
2. ~~**Kde začít — televize, nebo telefon?**~~ Rozhodnuto: televize celá napřed (viz „Postup").
3. ~~**Sjednotit čísla?**~~ Rozhodnuto: `VideoTimings` s výchozími hodnotami, které si
   platforma smí změnit `copy` tam, kde session skládá (viz „Session"). Které hodnoty televize
   a desktop opravdu mění (skrývání 4 s, krok šipek 5 s na desktopu), se rozhodne při přesunu
   každé funkce.
4. ~~**Fronta a „Další video" i na telefonu?**~~ Rozhodnuto: ano (krok 7). Tlačítka a odpočet
   prohlížeč už má (11. 12. 2026); zbývá jedna fronta s historií místo sousední stránky. Je to nová funkce
   pro uživatele, takže vlastní poznámka k vydání.
5. ~~**MediaSession pro video na telefonu**~~ Rozhodnuto: ano (krok 7) — sluchátka, zamčená
   obrazovka a hodinky ovládají i video, ne jen hudbu. Mění chování (notifikace přehrávání),
   takže vlastní poznámka k vydání.
