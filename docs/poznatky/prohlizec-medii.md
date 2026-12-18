# Prohlížeč médií a média

Poznatky k jedné oblasti aplikace. Obecná pravidla projektu a rejstřík ostatních souborů jsou
v [CLAUDE.md](../../CLAUDE.md); poučení z opravy v téhle oblasti patří sem.

## Modul :client:video

Přehrávání videa společné pro všechny klienty (telefon, desktop, iOS, televize). **Rozhraní
a logika, která platí vždycky, jsou v modulu; platformy přidávají jen UI a vlastní přehrávač.**
Dřív měl telefon (`VideoPage`) i televize (tehdy `VideoSource.kt`) vlastní kopii načítání a ukládání
pozice a oba narazili na tytéž pasti (stav starého souboru u nové kvality) každý zvlášť.

- **`VideoLoadController`**: co a jak načíst do přehrávače — hotový soubor má přednost, stream až
  se začátkem souboru na disku, výměna kvality na téže pozici (hrálo-li video, hraje dál),
  stream, který se nerozběhne, přejde jednou na čekání na celý soubor. Zdroj streamu čte cestu
  a stažený úsek ze SVÝCH hodnot (`track` s každou změnou souboru), takže po výměně kvality
  dohrává starý zdroj se svými a přežije i dokončení stahování. Testy `VideoLoadControllerTest`.
- **`VideoSink`**: co logika potřebuje od přehrávače (načíst soubor, načíst stream, skočit,
  pustit). Všichni ho dostávají přes engine (`EngineVideoSink`); telefonní obal
  `PlayerVideoSink` zmizel s krokem 7.
- **`VideoEngine`** (krok 1 návrhu `docs/navrh-video-prehravac.md`): přehrávač platformy, který
  jen hraje a hlásí `StateFlow<EngineState>` s fází (`Buffering` není `Playing`, na každé
  platformě stejně). `ExoVideoEngine` v `androidMain` (ExoPlayer a `VideoAudioFocus`) bere
  televize i telefon s Androidem (od kroku 6), na desktopu je `FfmpegVideoEngine` (`shared`
  jvmMain, FFmpeg a `AudioEngine`), iOS zatím hraje přes vlastní `VideoPlayer` (engine v
  samostatném PR, ověří se na Macu). Stav počítá z celého přehrávače po každé
  události a tiká po 250 ms, dokud hraje nebo čeká, takže opožděná událost předchozího videa
  po `unload` nic nespustí. Testy logiky nad ním s `FakeVideoEngine` (`EngineVideoSinkTest`).
  - **Co povely znamenají, je smlouva enginu** (KDoc `VideoEngine`, test `VideoEngineContract`
    ve jvmTest `shared` nad desktopovým enginem — ExoPlayer a AVPlayer potřebují zařízení):
    `Playing` je až běžící obraz, `play()` po dohrání hraje od začátku a po chybě zdroj otevře
    znovu a pokračuje z místa chyby, rychlost platí i v pauze. Volby načtení jsou
    `LoadOptions` (`loop` pro GIF, `silent` = obsah bez zvuku, který nesahá na fokus, zvukovou
    relaci ani sluchátka).
  - **`VideoPlayer` telefonu je na Androidu a desktopu jen obal nad enginem** (`videoEngine`
    pro prohlížeč, zbytek API pro GIFy, kolečka a příběhy, než přejdou na engine v kroku 9). Obaly mají totéž delegování, vědomě zapsané v
    `config/code-health/clones.txt`: sloučí se do jedné společné třídy nad `VideoEngine`, až
    bude mít engine i iOS.
  - **Desktop hlásil „hraje" hned po `play()`**, před prvním snímkem; zmizel tak indikátor
    načítání a stream, který se nerozběhl, se vzal za chybu přehrávání místo přechodu na celý
    soubor. `FfmpegVideoEngine` je v `Buffering`, dokud se po načtení, skoku nebo `play()`
    neukáže snímek, a taky když dekodér čeká na data přes 400 ms. Snímek, za kterým čeká skok,
    se za „připravený" nepočítá — jinak „hraje" bliklo na staré pozici (odhalil test smyčky).
    Po chybě desktop pokračoval od začátku, teď z místa chyby.
  - **Pauza na desktopu nesmí pustit snímek, který je zrovna na cestě na plochu.** Smyčka
    rozhodne v `due()`, že snímek přišel na řadu, a `show()` ho pak převádí (`toImage`, na
    pomalém stroji desítky ms) a teprve potom zapíše pozici. Pauza během převodu ohlásila
    `Paused` na staré pozici a snímek ji pak bez dalšího ohlášení posunul o 40 ms — obraz
    i `position()` utekly za ohlášený stav. Lokálně test prošel, na CI `pauseStopsPosition`
    padal skoro pokaždé (od VladimirTintera/plume#472 shodil i `main`). Snímek z přehrávání
    se proto pod zámkem `publish()` porovná s `playWhenReady` a v pauze se zahodí (počká
    v `pending` na `play()`). Skok a první snímek se ukazují i v pauze, ty pod podmínku nespadají.
- **`VideoSession`** (kroky 2 a 3 návrhu, zatím jen televize): všechna pravidla jednoho
  přehrávaného videa nad enginem — kvalita (`playedQuality`) a odběr jejího souboru, načítání
  (`VideoLoadController`), pozice (`VideoProgressRecorder`), dohrání a chyba na přechodu fáze,
  přetáčení s potvrzením i živé (`ScrubEvent`), skoky, 2× (`Boost`), „Pokračuje od…",
  rychlost (`VideoSpeedStore`), kdy je vidět ovládání (`ControlsVisibility`), kapitoly
  z popisku, storyboard, „končí v" a služby platformy (`VideoHost`, `HostCommand`). UI čte `state` (`VideoState`, mění se po
  povelu nebo události) a `progress` (`VideoProgress`, pozice a soubor ~4× za vteřinu) a mění
  jen `dispatch(VideoAction)`. Čísla časovačů jsou ve `VideoTimings`, závislosti
  (`FileRepository`, úložiště pozic, strop sítě, volba kvality, dekodér, scope) ve
  `VideoSessionDeps`. Testy ve virtuálním čase `VideoSessionTest` a `VideoSessionFeaturesTest`.
- **`VideoSessionPlayer`** (krok 5, androidMain): přehrávač, jak ho vidí systémové ovládání
  (`MediaSession` z media3). ExoPlayer má vždy jedno video, a tak obal (`ForwardingPlayer`) sám
  nabízí další a předchozí a hlásí je jako `SystemControl` platformě, která je pošle do fronty.
  Přehrát a pozastavit jdou přes engine (po chybě otevře zdroj znovu, za hovoru nepustí), posun
  obslouží přehrávač a session to pozná z jeho stavu. Televize ho má ve `VideoMediaSession` po
  celé sledování, telefon ve službě (viz „MediaSession pro video"). Testy
  `VideoSessionPlayerTest` (androidHostTest). Zmenšení do rohu je `HostCommand` a provádí ho
  `VideoHost` platformy (televize `TvVideoHost`).
- **`VideoQueue`** (krok 4, zatím jen televize): fronta pro celé sledování nad session
  jednotlivých videí — Další (cíl odpočtu, jinak další z fronty), Předchozí s historií
  a pravidlem „do 3 s předchozí, potom začátek" (`restartsInsteadOfPrevious` z ui-model),
  odpočet dalšího videa (`UpNextCountdown`). Položka je generická (televize `VideoRequest`),
  platforma dodá jen „co je další" a „pusť položku" (tam vzniká session). Testy `VideoQueueTest`.
- **`LoopSession`** (krok 9, první část): smyčka bez ovládání — GIF v bublině i v náhledu,
  tiché kolečko, ukázka mini aplikace. Vždycky `loop` a `silent` (na zvuk systému nesahá),
  hraje jen aktivní (pozastavený GIF stojí) a po stažení se rozběhne sama, stejný soubor
  nenačítá znovu. Na telefonu přes `LoopingVideo` (`core/video` ve `shared`): přehrávač
  s kompozicí, session a obraz; dřív to byly čtyři kopie `load` + `play`. Testy `LoopSessionTest`.
  - **Ukázka mini aplikace hrála se zvukem** (`load(path, loop = true)` bez `muted`): smyčka
    v profilu bota si řekla o fokus zvuku a zastavila hudbu. Teď hraje potichu jako GIF.
  - Ověřeno na emulátoru (Pixel 10, 12. 12. 2026): náhled GIFu podržením ve výběru GIFů
    i odeslaný GIF v bublině (Uložené zprávy) běží dokola a aplikace si o fokus zvuku neřekne
    ani nezaloží zvukovou stopu (`dumpsys audio`). Tiché kolečko a ukázka mini aplikace jen
    přeložené.
- **`ClipSession`** (krok 9, druhá část): krátké video se zvukem, které se pustí jednou —
  kolečko se zvukem na telefonu (`SoundingVideoNote`), náhled nahraného kolečka
  (`RecordControls`, potichu jde přes `LoopingVideo`) a kolečko na televizi (`VideoNotes.kt`,
  teď nad `ExoVideoEngine` místo vlastního ExoPlayeru). Průběh ze stavu enginu, dokud hraje
  tiká po 50 ms přesnou pozicí (prstenec by po tiknutích enginu po 250 ms poskakoval), konec
  i chyba zavolají `onEnded` jednou. Dřív tři smyčky (50, 50 a 100 ms), konec každý jinak
  a chybu znala jen televize: kolečko, které na telefonu nešlo přehrát, viselo jako hrající.
  Testy `ClipSessionTest`.
  - Ověřeno na emulátoru (Pixel 10, 12. 12. 2026), kolečko nahrané do Uložených zpráv: náhled
    po ■ hraje potichu dokola, ▶ ho pustí se zvukem (prstenec a čas jedou, po dohrání zpátky
    do smyčky a fokus zvuku se vrátí); v bublině se zvukem, dock po odscrollování (čas
    i obraz), pauza z docku drží pozici a pustí fokus, další ťuknutí pokračuje. Kolečko na
    televizi jen přeložené.
  - **Příběhy taky** (krok 9, třetí část): video příběhu na telefonu (`StoryVideo`) i televizi,
    hudba příběhu (`StoryMusic`: u fotky vede a hraje jednou, pod videem hraje dokola podle
    toho, jestli video hraje) a náhled úseku hudby v editoru (`endMs`, na konci úseku zastaví
    a skončí jako dohraný). **Ztlumený klip se načte `silent`** (o fokus zvuku si neřekne, jako
    dřív `load(muted = …)`), ztlumení za běhu jde přes `setMuted`. **Pauza a ztlumení se
    nastavují PŘED `play`** (pořadí `LaunchedEffect`): první načtení už musí vědět, jestli hrát.
    Video příběhu na televizi, které nejde přehrát, příběh přeskočí (dřív ExoPlayer skončil
    v chybě bez konce a příběh stál). Obal `rememberClipSession` (`core/video`) uzavře session
    s kompozicí. Na emulátoru neověřeno: účet nemá vlastní příběhy a zobrazení cizího příběhu
    by autor viděl.
  - **První snímek náhledu na emulátoru je prázdný kruh**: virtuální scéna kamery začíná
    bílá, takže to vypadá jako nehrající přehrávač. Po vteřině se obraz objeví.
- **Klávesy přehrávače jsou jedna tabulka** (`videoKeyCommands`, `VideoKeyMap.kt`, krok 4):
  logická klávesa (`VideoKey`) a stav před stiskem (`VideoKeyContext`) → povely
  (`PlayerCommand`: session, fronta, rozhraní) a jestli se klávesa spotřebovala. Pořadí
  pravidel je pořadí priorit (zmenšený přehrávač, řada akcí, fronta, OK potvrzuje cíl
  přetáčení, odpočet, „Od začátku"). Televize jen převádí kódy kláves; telefon a desktop
  (`videoKey()` ve `shared`) přejdou v kroku 7. Testy `VideoKeyMapTest`.
  - **Co se odvozuje z cíle přetáčení, počítá session** (`VideoScrub.chapter`, `.frame`,
    `.deltaMs`), ne každá platforma zvlášť; z pozice totéž `VideoProgress.chapter`
    a `.remainingMs`.
  - **Stav se skládá synchronně po každé změně** (`publish()`), ne `combine` toků: klávesa hned
    po povelu (OK po kroku přetáčení) musí vidět nový stav, ne ten před ním.
  - **Zavření (`close`) uklidí, co by přeteklo do dalšího videa**: zapíše pozici, zruší odběry
    a časovače, zastaví stahování souboru, který se ještě stahuje, a vrátí rychlost po 2×.
    Engine zůstává volajícímu — na televizi hraje celou frontu.
  - **Opuštěné stahování se ruší v `cleanupScope`** (na televizi `APP_SCOPE`): scope přehrávače
    je při zavření už zrušený a odběr `files.file` stahování spustil, sám ho nezruší.
- **`VideoProgressRecorder` + `VideoPositionStore`**: kdy zapisovat pozici — jen po přehrání,
  nejvýš jednou za 10 s hraní, při odchodu a dohrané se zapomene. Úložiště si drží platforma
  (telefon `VideoPositions` nad `AppSettings`, televize `TvVideoPositions` nad
  `SharedPreferences`), pravidla `withPosition` jsou v `core`. Začátek videa `videoStartMs`
  (odkaz s časem > pamatovaná pozice > čas od odesílatele). Testy `VideoProgressRecorderTest`.
- **Funkce přehrávače jsou jeden seznam `VideoFeature`** (krok 8): každá platforma o každé
  rozhodne úplným `when` bez `else` — prohlížeč ve `shared` (`phoneVideoSupport`, jedna
  tabulka pro Android, iOS a desktop, liší-li se, vnořené `when (platform)`) a televize
  (`tvVideoSupport`). Nová funkce tak neprojde překladem, dokud ji všichni nerozhodnou;
  `NotYet` je dluh, `NotApplicable` vědomé „tady ne". Matici `docs/video-funkce.md` generuje
  `./gradlew updateCodeHealth` a hlídá `verifyVideoFeatures`.
  - **Důvod je komentář na konci řádku**, ne řetězec: český literál by shodil
    `verifyNoHardcodedText` a matice se stejně čte ze zdrojáku. Řádek bez důvodu, `else` nebo
    jiný tvar kontrola odmítne — jinak by ho matice tiše vynechala.
  - **Tři `actual` telefonu shodily `verifyNoClones`** (týž výčet třikrát, liší se v pár
    řádcích), proto jedna tabulka s parametrem platformy. Tabulka nikde nerozhoduje za běhu,
    je tu pro překladač a matici.
- **Hranice enginu hlídá `verifyVideoLayering`** (`plume.code-health`, `VideoFeatures.kt`
  v build-logic): `androidx.media3`, AVFoundation / AVKit a FFmpeg jen v souborech ze
  seznamu (enginy a jiná média než přehrávač — zvuk, kamera, příběhy, kolečka), a UI
  přehrávače (`features/media` ve `shared`, `VideoPlayer*` na televizi) nevolá `play`,
  `pause`, `seekTo`, `setSpeed`, `setMuted`, `setScrubbing`, `load` ani `unload` enginu.
  Vlastník enginu (`VideoPlayback` na televizi, `rememberVideoPlayer` na telefonu) ho zakládá,
  vyprazdňuje a uvolňuje — to není UI.
  - **Ztlumení šlo dřív z `VideoPage` rovnou do enginu** a po každém načtení (výměna kvality)
    se muselo zapsat znovu efektem s klíčem `state.source`. Teď je to `VideoAction.SetMuted`
    a zopakování po načtení je pravidlo session (test `muteSurvivesTheNextLoad`).
- **Přesunuté sem**: výběr kvality (`videoQualities`, `pickVideoQuality`, `VideoDecoder`),
  storyboard (`parseStoryboardMap`, `frameAt`), kapitoly z časů v popisku (`videoChapters`)
  a na Androidu `mediaCodecVideoDecoder` a načtení souboru / streamu do ExoPlayeru
  (`setVideoFile`, `setVideoStream`, berou je telefon i televize).
- **V `core` zůstalo**, co potřebuje sám `core` nebo i zvuk: `StreamingSource`
  a `PartialFileDataSource` (streamují i skladby) a model `VideoPosition` (synchronizace).
- **Balíček `eu.tintera.plume.video`**, modul stojí na `core` (`api`) a **nemá Compose**
  (od 11. 12. 2026): stav načítání (`VideoLoadController.state`), pozice (`VideoProgressRecorder`:
  `hasPlayed` a `progress` zvlášť, pozice tiká, „už hrálo" se mění jednou) i odpočet jsou
  `StateFlow`, UI je sbírá `collectAsState`, logika mimo kompozici čte `value`. Časovače běží
  v korutinách a testují se ve virtuálním čase. Žádné UI.
- **Past: getter nad `StateFlow.value` v kompozici nepřekreslí.** Dokud byl stav snímkový,
  stačilo v composable číst `loader.loaded`; čtení `state.value` přímo v kompozici se při změně
  znovu neprovede. Proto třídy vlastnosti stavu nevystavují samostatně (žádné `loader.loaded`),
  jen tok — kdo čte stav, musí se rozhodnout, jestli sbírá, nebo čte jednou.
- **Neměnné třídy modulu stabilitu nemají z anotací**: `WatchingItem` a `UpNextCountdown` jsou
  v `compose-stability.conf` telefonu i televize, `VideoSession` a části jejího stavu
  (`VideoState`, `VideoScrub`, `PlayedQuality`) zatím jen televize.
- **Ověřeno 30. 11. 2026** na emulátorech s 141s videem od testovacího bota: na televizi stream
  z rozestavěného souboru (přesun stahování k indexu na konci), skok, zavření a znovuotevření
  od uložené pozice s „Pokračuje od 0:44"; na telefonu tatáž pozice (přes synchronizaci) s „Pokračuje
  od", stream a uložení po zavření (1:08). Výměna kvality za běhu jen v testech (bot video bez
  přepočítaných kvalit).

## Prohlížeč médií

Ťuknutí na fotku nebo video v bublině je otevře přes celou obrazovku: u fotky štípnutí a dvojité
ťuknutí přibližují, video se přehrává; tah dolů zavírá.

- **`MediaViewerViewModel` drží načítání a stránkování, ucelené skupiny akcí jsou části**
  (`features/media`, ViewModel na ně deleguje jednořádkovými funkcemi jako u konverzace):
  `ViewerDownloads` (stažení před akcí), `ViewerVideoAds` (reklamy ve videu: nahlášení
  nad společným `VideoAdRotation` z `:client:video`),
  `ViewerPhotoReading` (text z fotky a popis fotky), `ViewerStickers` (samolepka z fotky,
  samolepky na médiu), `ViewerProfilePhotos` (hlavní, nahlášení a smazání profilovky),
  `ViewerSources` (příloha ankety, médium článku, příběh, reklama a profilovky místo fotek chatu),
  `ViewerMediaActions` (uložení, „Uložit jako…", kopírování, sdílení) a `ViewerSelfDestruct`
  (mizející médium: odpočet po stažení, jednorázové zhlédnutí, spotřebování). Typy stavu jsou
  v `MediaViewerState.kt`. Pole částí, které se volají z `init`, musí stát před ním —
  `loadInitial` běží v `viewModelScope` (`Main.immediate`) a k části se dostane ještě v konstruktoru.
- **Vlastní routa `MediaRoute`, ne overlay v konverzaci.** Ven se tím chodí zpět včetně predictive
  back, přežije to otočení i zabití procesu a nepotřebuje to `BackHandler`, který by predictive
  back zabil. Serializer routy registruje vygenerovaný kód z `@ShellEntry`.
- **Zpět v prohlížeči nemá vlastní handler, obsluhuje ho `NavDisplay`.** Dřív tu byl
  `NavigationBackHandler(isBackEnabled = true, onBackCompleted = …)`. Zavíral správně, ale gesto
  si bral dřív než `NavDisplay` a průběh tahu zahodil, takže predictive back v prohlížeči nebyl
  vůbec: nic se nezmenšovalo a fotka neletěla zpátky do bubliny, dokud prst nepustil. Bez
  handleru jde gestem tentýž přechod jako jinde (fade through se zmenšením). Let fotky
  (`sharedNavElement`) visí na přechodu `NavDisplay`, takže by ho měl posouvat tah. **Na zařízení
  to zatím ověřené není.** Spotřebování mizejícího média (`viewModel.onDismiss()`) hlídá
  `onDispose`, ať se z prohlížeče odchází jakkoli.
- **Routa nese jen id**, ne obsah. Zprávu si prohlížeč načte znovu (`ConversationRepository.message`);
  celá zpráva i s reakcemi a citací do serializovaného zásobníku nepatří a dotaz navíc je vedle
  stahování fotky zanedbatelný.
- **Do prohlížeče jde jiná varianta souboru než do bubliny.** `MessageMedia.Photo.fullFileId` je
  největší, co server má; `fileId` (do 1280 px) slouží jako okamžitý náhled, protože ho konverzace
  už stáhla. V bublině by originál znamenal desítky megabajtů kvůli obrázku širokému pár set bodů.
- **Prohlížeč nemá metadata list-detail scény**, takže ho scéna nepřevezme a `NavDisplay` ho
  vykreslí přes celou plochu i na širokém rozvržení.
- **Pager, sousedé, strop šířky, přisouvání karty a jezdící pozadí jsou `core/ui/MediaCarousel`**,
  vepsání karty mezi lišty je `core/ui/MediaPageLayout` — obojí sdílí prohlížeč s potvrzením
  sdílení (Direct Share). Prohlížeč si do stránky dodává zoom, video a režim celé obrazovky
  (`immersion`), nad carousel kreslí lišty a reakce. Všechno níž o sousedech, šířce a pozadí
  platí pro obě obrazovky; **nová podoba „snímků vedle sebe" patří do carouselu, ne do obrazovky.**
- **Ořez pozadí je nutný** (`clipToBounds` v pozadí `MediaCarousel`). Pozadí sousedů leží posunuté
  mimo plochu prohlížeče; bez ořezu prosvítalo vlevo (tehdy přes rail) nerozostřené — rozostření pokrývá
  jen plochu prohlížeče.
- **Gesta patří FOTCE, ne bublině.** Kdyby ťuknutí odchytávala bublina, sebralo by ho i odkazům
  v popisku. Dlouhý stisk se na fotce musí zopakovat: potomek s vlastním klikáním ho nepustí
  k rodiči, takže by nad fotkou nešla otevřít nabídka.
- **Listuje se `HorizontalPager`em, starší vlevo, novější vpravo.** Fotky se hledají
  `searchChatMessages` s `SearchMessagesFilterPhoto`, ne procházením historie — fotek je
  v chatu zlomek zpráv. Jedno volání vrátí obě strany: záporný `offset` přidá novější.
  Výchozí zpráva je ve výsledku taky, takže se při dotahování odfiltruje.
- **Pager drží stránku podle klíče** (id zprávy). Když se vlevo dotáhnou starší fotky, pod
  prstem se nic nepohne, jen se posune index — proto se stránkuje z `snapshotFlow` nad
  `currentPage`, které se po dotažení samo ozve znovu.
- **Počet stránek a klíč pageru čtou TÝŽ stav** (`rememberUpdatedState(items)`), ne seznam
  zachycený v lambdě. `rememberPagerState { … }` zapíše počet do stavu hned v rekompozici,
  kdežto pager v `BoxWithConstraints` dostane nový `key` až v subkompozici při layoutu. Mezi
  tím Compose přepočítá klíče stránek (`NearestRangeKeyIndexMap`) s novým počtem nad starým
  seznamem — po dotažení fotek to v release padalo na „Index 22 out of bounds for length 22".
  Platí pro každý pager / lazy seznam uvnitř `SubcomposeLayout`, jehož počet je mimo něj.
- **Otevřená fotka se ukáže HNED, výřez pro listování se dotáhne pod ní** (`loadInitial`).
  Dokud se čekalo na `visualMedia` (`searchChatMessages`, v chatu se čtyřiceti fotkami stovky
  ms), byl stav prázdný a kreslilo se načítání — fotka letící z bubliny neměla kam dosednout,
  zmizela, bliklo kolečko a pak se objevila. Zpráva přitom byla načtená už na začátku (kvůli
  mizejícím médiím). Pager drží stránku podle klíče, takže rozšíření výřezu kolem ní s ním
  nepohne; okraje jsou do té doby „dosažené", aby se listování nerozjelo od jediné fotky
  souběžně s výřezem. Ověřeno sérií surových snímků: fotka je vidět v každém snímku.
- **Dotažení sousedé PŘIJEDOU, nenaskočí** (`MediaCarousel(animateArrivals = true)`,
  `PageArrivals`). Otevřená fotka se zanimuje letem z bubliny a sousedé u okrajů by vedle ní
  naskočili bleskem. Stránka, která přibyla v datech, vyjede od okraje obrazovky (posun přesně
  o to, o co soused vykukuje) a prolne se. **Posun o kus šířky stránky nefungoval** — soused
  startoval hluboko za okrajem a vidět byl jen konec pohybu, takže to vypadalo jako pouhé
  prolnutí. **Pozor, pager skládá stránky i při listování** (soused dopředu): „skládá se
  poprvé" proto nestačí, jinak by přijížděla každá další fotka při švihnutí. Přijede jen stránka,
  jejíž klíč v předchozím stavu dat nebyl a která se složila hned se změnou; po dvou snímcích se
  nový stav bere jako známý. Směr se čte až při kreslení — po rozšíření dat pager přesune
  `currentPage` na otevřenou fotku až v layoutu. Sdílení (Direct Share) to nemá zapnuté, má
  vlastní animace přidávání a odebírání. Ověřeno surovými snímky: soused se při otevření vysune
  a prolne, při listování je hned celý.
- **Počítadlo „N z M" se ptá jednou**, na otevřenou fotku (`getChatMessagePosition` +
  `getChatMessageCount`; TDLib počítá od nejnovější, tak se to obrací). Ostatní stránky se
  odvozují posunem indexu, protože načtený výřez je souvislý.
- **`detectTransformGestures` s pagerem nejde.** Konzumuje pohyb v každém směru, takže by fotka
  spolkla i vodorovný tah a pager by se nepohnul. Místo něj vlastní detektor, který po slopu
  rozhodne jednou za gesto: dva prsty nebo přiblížená fotka = štípnutí/posun (konzumuje),
  svislý tah = zavírání (konzumuje), vodorovný tah nepřiblížené fotky = listování (nekonzumuje,
  pustí ho pageru). Listovat se tedy dá jen se základní velikostí; posun po přiblížené fotce
  by se s listováním pral. Konec gesta zná detektor sám, takže odpadl samostatný pozorovatel
  puštění, který byl nutný kvůli `detectTransformGestures`.
- **Odlistovaná fotka se vrací do základní velikosti.** Soused zůstává složený
  (`beyondViewportPageCount`), a s ponechaným přiblížením by se z něj po návratu nedalo listovat.
- **Přiblížení se počítá kolem prstů, ne kolem středu.** Bod pod prsty musí zůstat na místě,
  jinak fotka při štípnutí ujíždí a uživatel ji pak dohání posunem.
- **Meze posunu se počítají z poměru stran v metadatech**, ne z načteného souboru — jinak by se
  měnily ve chvíli, kdy dorazí ostrá verze.
- **Posun i přiblížení se čtou až v `graphicsLayer`**, takže gesto nic nerekomponuje; překresluje
  se jen vrstva s obrázkem. Totéž u zavíracího tahu.
- **Vzhled je po vzoru Google Zpráv.** Pozadí je **rozostřený aktuální snímek** pod tmavým
  nádechem (Haze nad malým náhledem), snímek je **karta se zaoblením**
  a sousední stránky u okrajů vykukují (`contentPadding` pageru, 24 dp soused, 8 dp mezera —
  se 14 dp souseda nebylo moc poznat, že vedle další fotky jsou). **Popisek sousední stránky
  mizí** podle posunu pageru (`captionAlpha`), jinak u okraje trčel useknutý kus textu.
- **`HorizontalPager` šířku stránky podle obsahu NEŘEŠÍ.** Stránky mají jednu šířku a karta se
  v ní centruje, takže fotka na výšku na širokém displeji (rozložený Fold) ležela uprostřed široké
  stránky a sousední karty byly celé za okrajem. Proto dvě věci: stránka má strop
  (`MAX_PAGE_WIDTH` 640 dp, zbytek jde do `contentPadding`, mezera mezi kartami je tam 24 dp místo 8) a **sousední karta se přisouvá k okraji
  bližšímu aktuální stránce** (`cardBias` = −`getOffsetDistanceInPages`, čteno až při umístění
  v `MediaPageLayout`). Plynule s tahem — karta, která dojede doprostřed, stojí na středu.
  Šířka se bere z `BoxWithConstraints`, ne z okna.
- **Strop stránky roste s výškou plochy** (`TALL_PAGE_ASPECT`, 4 : 3 výšky, nejméně 640 dp).
  S pevnými 640 dp byla fotka na šířku ve velkém okně na monitoru vysoká kolem 360 dp a okno
  zůstalo prázdné. Telefon (na výšku i na šířku) vychází stejně jako dřív; rozložený Fold
  a tablet dostanou širší stránku a sousedé u okrajů vykukují méně. Širší poměr (16 : 9)
  odsunul sousedy k samému kraji i vedle fotky na výšku. Neověřeno na zařízení.
- **Pruh náhledů (filmstrip) pod kartou v galerii** (`Filmstrip`, testy `FilmstripFitsTest`),
  jen na okně aspoň 840 × 600 dp (`filmstripFits`): telefon na šířku je přes 840 dp široký,
  ale tak nízký, že by pruh ukrojil z fotky další kus. Leží nad lištou reakcí a karta pro něj
  má vyhrazené místo (`FILMSTRIP_HEIGHT` v `reservedBottom`) **i tehdy, když se pruh zrovna
  nekreslí** (jediná fotka, sousedé se teprve načítají) — jinak by se karta chvíli po otevření
  zmenšila. Na celé obrazovce, u mizejícího média a u reklamy pruh není; panely textu a popisu
  fotky ho překryjí.
  - **Aktuální náhled stojí uprostřed**: odsazení `LazyRow` je půl šířky minus půl náhledu,
    takže posun na položku ji vycentruje i na krajích. Pruh jede za pagerem, klik na náhled
    posune pager (`goToPage`, pager sám dlouhý skok zkrátí). Skok o víc než 12 náhledů se
    neanimuje: při otevření má výřez jen otevřenou fotku a sousedé přibudou až pod ní, takže by
    pruh při každém otevření projel celou délkou.
  - **Ukazuje načtený výřez a u jeho okraje řekne o další** (`onStripVisible`, totéž pravidlo
    jako `onPageChanged`), jinak by skončil po dvaceti fotkách. Prodloužení zleva pruhem nepohne,
    `LazyRow` drží položku podle klíče.
  - **Zakrytý náhled (spoiler, citlivý obsah) se nekreslí**, dokud se fotka neodkryje — jen
    plocha s ikonou. `Modifier.blur` rozostřuje až od Androidu 12, pod ním by obsah ukázal.
  - Kolečko myši pruhem posouvá do strany (`wheelScrollsHorizontally`), nad kartou dál listuje.
  - **Ověřené jen testy a překladem**; na desktopu a rozloženém Foldu se musí projít rukou.
- **Pozadí jezdí s pagerem**, neprolíná se. Kreslí se pozadí aktuální stránky i sousedů vedle
  sebe, posunutá o `currentPageOffsetFraction` (čteno až v `graphicsLayer`). Dokud se pozadí
  jen prolnulo podle `currentPage`, měnilo se skokem až po přeskočení na další stránku, zatímco
  karta jela pod prstem. Šev mezi dvěma pozadími změkčí rozostření samo — Haze rozmazává
  složený obraz, ne každý snímek zvlášť. Nahoře kdo a kdy fotku poslal
  a akce, dole reakce. Dřív byl snímek přes celou obrazovku na holé černé
  a ovládání leželo přes fotku s přechodem do tmava.
- **Dva režimy: galerie a celá obrazovka.** Galerie je to výš (rozostřené pozadí, karty,
  sousedé u okrajů, lišty). Ťuknutí, dvojité ťuknutí nebo štípnutí na snímku přepne na celou
  obrazovku: černé pozadí, bez lišt a popisku, snímek bez zaoblení a stránka přes celou šířku
  (mezi fotkami při listování jen černá mezera). Zpátky vede jen ťuknutí — přiblížení vrácené
  na základní velikost zůstává na celé obrazovce a návrat do galerie přiblížení srovná.
  Zpět (gesto i tlačítko) prohlížeč zavírá z obou režimů, stejně jako tah dolů.
- **Režim je jeden průběh 0 → 1** (`immersion`), ze kterého jde všechno: odsazení a mezera
  pageru, místo pro lišty a popisek (`pageCardFrame`, testy `MediaPageLayoutTest`), zaoblení,
  průhlednost pozadí. Pružina přestřelí, takže se ořezává do 0..1 — záporné odsazení nebo
  zaoblení layout odmítne. Místo pro lišty se čte až při měření stránky, odsazení pageru
  v kompozici (bere jen hodnotu), takže přechod rekomponuje, ale jen po dobu animace.
- **Systémové lišty na celé obrazovce u FOTKY zůstávají** (čas, notifikace), jen se pod nimi
  ztmaví přechodem do průhledna. Přes vysoký nebo přiblížený snímek by jinak světlé ikony
  nebyly vidět. **Video je schovává spolu s ovládáním** (viz „Video", „Celá obrazovka jako
  v přehrávači").
- **Lišty leží NAD kartou, ne přes ni.** Stránka jde přes celou výšku (přiblížená fotka má kam
  růst), ale karta se vepisuje do místa mezi lištami. Rozvržení stránky je vlastní `Layout`
  (`MediaPageLayout`): nejdřív se změří popisek, snímek se vepíše do zbytku (`fitInto`, testy
  `MediaPageLayoutTest`). S popiskem jako samostatnou lištou by fotka poskočila při listování
  mezi stránkou s popiskem a bez.
- **Gesta sedí na stránce, přiblížení na kartě.** Štípnout jde i vedle úzké fotky; střed
  přiblížení je střed KARTY (zapamatovaný v `onPlaced` do obyčejného pole, ne do stavu), protože
  karta s popiskem pod sebou nestojí uprostřed stránky. Zaoblení nese `graphicsLayer` karty
  (`clip` + `shape`), takže se s přiblížením zvětšuje spolu s fotkou.
- **Podklad je tmavý v obou motivech**, i s rozostřením. Barva ovládání je proto natvrdo bílá —
  role z `colorScheme` by ve světlém tématu dala tmavý text na tmavé ploše — a **ikony
  systémových lišt musí být světlé** (`DarkSystemBars`).
  Kde rozostření není (Android 11 a starší), kreslí Haze skoro neprůhledný závoj
  (`AMBIENT_FALLBACK_ALPHA`) — ostrá fotka za kartou by rušila.
- **`DarkSystemBars` jen přihlašuje požadavek, o liště rozhoduje `AppTheme`** (počítadlo
  `DarkSystemBarsRequests`, ikony světlé = tmavý motiv NEBO aspoň jeden požadavek). Dřív si
  obrazovka při vstupu zapamatovala stav lišt a při odchodu ho vrátila, a ikony pak občas zůstaly
  světlé nad světlým seznamem chatů. Stačilo zavřít fotku a hned ťuknout na další: nový prohlížeč
  vznikl, než starý dojel zavírací animací, zapamatoval si „světlé“ od něj a po zavření je vrátil.
  Totéž se stalo při změně motivu během prohlížení (aktivita má `configChanges="uiMode"`, takže se
  znovu nezakládá), protože se vrátil stav ze starého motivu. **Uložit a vrátit funguje jen
  tehdy, když se obrazovky překrývají v pořadí LIFO, a přechody v Navigation3 to nezaručují.**
- **Na iOS řídí `SystemBarsAppearance` ikony stavové lišty přes rodiče Compose controlleru**
  (`StatusBarHostViewController`, `preferredStatusBarStyle`). Do té doby se ikony řídily
  systémovým vzhledem: s tmavým motivem ve světlém systému byly tmavé ikony na tmavé ploše.
  **`overrideUserInterfaceStyle` NE**: Compose čte `isSystemInDarkTheme` z `traitCollection`
  controlleru, takže by motiv „podle systému" četl sám sebe a tmavý prohlížeč by přebarvil
  aplikaci pod sebou. Rodič místo `ComposeUIViewControllerDelegate`, který je zastaralý. Plocha
  pod lištou nic nepotřebuje — obsah je přes celou obrazovku a lišta průhledná. SwiftUI
  (`UIViewControllerRepresentable`) styl od controlleru převezme; ověřeno na simulátoru iOS 26.5
  v obou kombinacích (světlý systém + tmavý motiv a naopak).
- **Uložení do galerie je v horní liště prohlížeče** (`MediaSaver`, `expect`/`actual`). Ukládá
  se KOPIE ostré verze (`fullFileId`, u souboru soubor sám) — soubor TDLib je v soukromém
  adresáři a s odhlášením zmizí. Android od verze 10 přes `MediaStore` do `Pictures/Plume`
  a `Movies/Plume` bez oprávnění, položka je během zápisu `IS_PENDING`; do verze 9 veřejný
  adresář s `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="28"`) a ohlášení skeneru médií. iOS
  `PHAssetChangeRequest` s oprávněním jen k přidávání (`NSPhotoLibraryAddUsageDescription`).
  Nabízí se podle `canBeSaved` (`MessageActions.canSave`), stejná ochrana obsahu jako
  u kopírování.
- **Lišta prohlížeče má venku jen Sdílet a Do galerie, zbytek je v nabídce ⋮** (Přeposlat,
  Uložit jako…, Smazat). Se čtyřmi ikonami by se na užším telefonu nevešel titulek; smazání
  do nabídky patří i tak — nevratná akce nemá stát vedle častých — a Přeposlat je sdílení do
  Telegramu, takže vedle Sdílet by byly dvě podobné ikony. Co právě běží, ukazuje průběh na
  místě svého tlačítka (`MediaViewerState.busy`), u „Uložit jako…" na místě ⋮.
- **Akce nad médiem čekají na celý originál a ukazují proč** (`ViewerDownloads`, testy
  `ViewerDownloadsTest`). Uložit, Kopírovat, Sdílet, Uložit jako…, text z fotky, popis
  i samolepka jdou přes jedno `prepare`, které čeká na `FileState.Ready`. Dřív se po tu dobu
  točil `LoadingIndicator` bez čísla a u videa o stovkách MB nebylo poznat, proč kopírování
  trvá minutu:
  - **Na místě tlačítka je vlnitý kruh s ✕** (`TaskProgressOr`): neurčitý, dokud TDLib nezná
    velikost, pak s průběhem (`BusyMedia.progress`, do stavu jen po celých procentech — TDLib
    hlásí po každém kousku a každá změna stavu skládá prohlížeč). Kruh, ne tvar
    `LoadingIndicator`, protože čekání v průběh přechází (stejně jako stahování videa v prohlížeči).
  - **Ťuknutí na kruh akci zruší** (`cancelTask`). Stahování v TDLib se zastaví JEN tehdy, když
    ho spustila akce sama (`observe` před `file` nehlásil `Downloading` ani `Ready`): video,
    které zároveň streamuje přehrávač, se stahuje dál, jinak by se přehrávání zaseklo.
  - **Trvá-li čekání přes 1,5 s, snackbar řekne proč** („Video se nejdřív musí celé stáhnout
    (240 MB)", `DownloadHint`) a nabídne Zrušit. Nad polovinou staženého se neukáže, jen by
    problikl. Drží se ve stavu po celou dobu stahování a jeho snackbar běží v efektu klíčovaném
    tou hláškou: s koncem akce zmizí sám, i když akce skončila bez vlastní hlášky (sdílení).
  - **Zrušení zvenku po sobě uklidí** (`CancellationException` v `prepare`): zavřený popis fotky
    dřív nechal ⋮ točit a `closePhotoDescription` to sundával ručně.
- **Kopírování nepřepíše schránku, kterou uživatel mezitím změnil** (`MediaSharer.watchClipboard`).
  Hlídá se od ťuknutí do konce stahování; změnila-li se schránka, nic se nezapíše a hláška
  „Video je stažené, ale schránka se mezitím změnila" nabídne Kopírovat (`NoticeAction.CopyReady`,
  pak už bez hlídání). **Tahle hláška visí, dokud ji uživatel nezavře** (křížek): stahování
  trvalo třeba minuty a uživatel u toho být nemusel — s výchozí dlouhou délkou (10 s) při
  ověřování na desktopu zmizela dřív, než se na ni dalo kliknout. Počítadlo změn: Windows `GetClipboardSequenceNumber`, macOS a iOS
  `changeCount` (macOS přes JNA a runtime Objective-C), Android posluchač — ten se ale od
  Androidu 10 dozví jen o změnách, dokud je aplikace v popředí. **Linux počítadlo nemá** a AWT
  taky ne (`FlavorListener` pozná jen změnu typů, ne text za jiný text), tam se přepisuje
  jako dřív.
- **Ověřeno na ladicím desktopu (macOS, 2026-12-02)** na videu 45 MB od Notifikátoru: kruh
  s průběhem a bublinou „Stahuje se, 62 %", hláška s velikostí a Zrušit, zrušení kruhem (log
  „Ruším stahování souboru"), schránka změněná během stahování (hláška s Kopírovat, text ve
  schránce zůstal; Kopírovat z hlášky pak video zkopírovalo), soubor ve schránce jako pevný
  odkaz (stejný inode jako soubor TDLib). Windows, Android a iOS neověřené.
- **„Uložit jako…" je jen na Androidu** (`ACTION_CREATE_DOCUMENT`, bez oprávnění, uživatel
  si vybere Stažené i cokoli jiného; `rememberSaveAs` vrací na iOS `null`). Na iOS nabízí
  dialog sdílení sám „Uložit obrázek" i „Uložit do Souborů", takže tam sdílení pokrývá všechno.
  Vestavěný `CreateDocument` má typ napevno z konstruktoru, proto vlastní kontrakt s typem
  podle souboru.
- **Sdílí se KOPIE pod čitelným jménem** (`cache/shared`, vydává ji provider `…documents`),
  ne soubor TDLib — příjemce jméno ukazuje. Mazat se může až při dalším sdílení, protože
  příjemce soubor čte až po odeslání. Oprávnění jde v `ClipData` (výběr aplikací ho předá dál)
  i výslovným `grantUriPermission` všem, kdo `ACTION_SEND` přijme — tatáž past jako
  u otevírání souborů. Na iPadu potřebuje `UIActivityViewController` kotvu popoveru, jinak
  aplikace spadne.
- **Fotka se ukládá pod jménem podle času zprávy** (`savedFileName`,
  `Plume_20260918_233025.jpg`). TDLib ji drží jako `5868681087951770588_121.jpg`, což v galerii
  nic neřekne. Soubor si nechává jméno, které mu dal odesílatel.
- **Stejné jméno ve složce dostane číslo od jedničky** (`uniqueFileName` v `core/files`):
  `foto.jpg`, `foto (1).jpg`… — Android do galerie (jako `MediaStore`) i desktop do Stažených
  (dřív od „(2)").
- **Jméno od odesílatele i od poskytovatele sdíleného souboru projde `safeFileName`** (`core/files`,
  testy `SafeFileNameTest`): lomítka, znaky zakázané ve Windows (`<>:"|?*`) a řídicí znaky na
  podtržítko, `.` a `..` dostanou náhradní jméno. Android, iOS i desktop — dřív Android čistil
  `/` i `\`, iOS jen `/` a desktop (Stažené) nic, takže `../` od odesílatele mohlo uložit soubor
  mimo Stažené. **TDLib `Document.file_name` nečistí** (jeho `clean_filename` je jen pro cesty
  v jeho složce). **Server čistí aspoň nahrání přes Bot API** (ověřeno 2026-12-08 testovacím
  botem: `../../plume_test:a.txt` → `plume_test a.txt`, `..\..\plume_test.txt` →
  `plume_test.txt`); co projde od běžného klienta (MTProto), ověřené není, proto pojistka.
- **Video si jméno od odesílatele nechává taky, když nějaké má** (`MessageMedia.Video.fileName`,
  společný výběr `originalFileName` v prohlížeči). Jméno nastavuje TDLib podle cesty
  nahrávaného souboru: Plume kopíruje vybrané video do `cache/outgoing/<uuid>/` pod jménem od
  poskytovatele (`DISPLAY_NAME`), a když je to jen číslo, pod datem natočení (viz „Jméno
  odesílaného videa" v `konverzace-psani.md`). Doménový model ho
  dřív nenesl, prohlížeč dával jméno jen souboru a video ze sdílení, „Uložit jako" i tahu ven
  vyšlo vždycky jako `Plume_…`, přestože ho server znal (automatické ukládání do galerie čte
  `video.fileName` přímo z TDLib a jméno mělo). Video bez jména (natočené v aplikaci,
  od klienta, který jméno neposílá) dostane `Plume_…` dál. **Fotka jméno nemá nikdy**: server
  ji překóduje do vlastních velikostí a název nikde neuchová; projde jen fotka poslaná jako soubor.
- **Ověřuje se dotazem na `MediaStore`**, ne pohledem do galerie: `adb shell "content query
  --uri content://media/external/images/media --projection _display_name:_size --where
  \"relative_path LIKE 'Pictures/Plume%'\""`. Velikost prozradí, jestli se uložila ostrá verze.
- **Odpovědět jde přímo z prohlížeče** — šipka na začátku dolní lišty, jako v Google Zprávách.
  Prohlížeč se zavře a v konverzaci pod ním je nad polem citace. Požadavek jde přes
  `ConversationReplyRequests` — STAV, ne událost, jako hledání z profilu: konverzace se po
  zavření prohlížeče teprve znovu skládá. **Nabízí se jen nad konverzací téhož chatu**
  (`conversationBelow` v `AppShell`): z mřížky médií v profilu nebo z ankety by nebylo kam se
  vrátit. Podle práva `canReply` stránky; lišta se kvůli odpovědi ukáže i bez reakcí
  (Uložené zprávy je nemají).
- **Fotka z prohlížeče nemusí být v načtené historii** — prohlížeč listuje médii celého chatu.
  Odpověď si ji proto dočte (`repository.message`, lokálně); citace ji v seznamu mít nemusí.
  Ověřeno na emulátoru odpovědí na fotku 31 ze 43: bot ji dostal s `reply_to_message` na ni.
- **„Zobrazit v chatu" (⋮ i nabídka u kurzoru) skočí na zprávu s médiem** (`showInChat`
  v `AppShell`, testy `ShowInChatTest`). Prohlížeč listuje médii celého chatu, takže fotka,
  na kterou se odlistovalo, bývá daleko od místa, odkud se otevřel. Skok jde přes
  `ConversationJumpRequests`, stejně jako záložka v profilu: prohlížeč se zavře, a otevřel-li
  se z mřížky médií v profilu téhož chatu, zavře se i profil — konverzace leží pod ním. Bez
  konverzace toho chatu nahoře se otevře nová rovnou na zprávě (v archivní větvi archivní).
  **Nabízí se jen u zpráv chatu** (`showsChatMessages`): profilovky, příběh a reklama zprávou
  nejsou a přílohy ankety a článku nesou id té jedné zprávy, ze které se otevřely. Na rozdíl
  od odpovědi se nabízí i z profilu, kde pod prohlížečem konverzace není — právě tam je
  nejužitečnější. **Na zařízení neověřené.**
- **„Všechna média" (⋮ i nabídka u kurzoru) ukáže mřížku médií chatu** (`showAllMedia`
  v `AppShell`, testy `ShowAllMediaTest`): prohlížeč se zavře a profil chatu se ukáže na
  záložce Média. Otevřel-li se prohlížeč z mřížky v profilu, profil pod ním už je a jen se na
  záložku přepne; jinak se nad konverzaci přidá (na široké ploše jako panel vedle ní), nad
  archivní konverzací archivní. Záložku nese požadavek `ProfileTabRequests`, ne routa — viz
  `docs/poznatky/profil-chatu.md`, „Záložka vyžádaná zvenčí". Nabízí se tam, kde „Zobrazit
  v chatu" (`showsChatMessages`). Je to položka nabídky, ne ťuknutí na počítadlo „N z M":
  ťukací text v liště by nikdo nehledal. **Na zařízení neověřené.**
- **Reakce, přeposlání a smazání jsou přímo v prohlížeči.** Nabízené reakce a práva
  (`messageActions`) se načítají **pro stránku, na které uživatel stojí**, jednou za zprávu —
  stejný důvod jako u nabídky v konverzaci. Dokud nedorazí, akce se nekreslí. Smaže se jen
  zobrazená fotka, i z alba; ze seznamu ji odebere až `deletedMessages` a po poslední fotce se
  prohlížeč zavře.
- **Let z bubliny jede přes sdílený prvek** (`photoKey`), stejně jako avatar a název chatu.
  Na širokém rozvržení taky (`inTwoPane`, viz „Navigace"): prohlížeč jde přes celou plochu,
  takže fotka z pravého panelu vyletí na celou obrazovku a při zavření se do bubliny vrátí.
  Ověřeno na rozloženém Foldu sérií surových snímků se zpomalenými animacemi, tam i zpět.
- **Sdílený prvek se během letu kreslí v PŘEKRYVU nad celou aplikací, mimo ořezy rodičů** — tedy
  i přes hlavičku obrazovky. Fotka, která v konverzaci zpola mizí pod hlavičkou, tak po návratu
  z prohlížeče dosedla na místo, ale kreslila se PŘES hlavičku, a teprve na konci přechodu
  (kdy kreslení převezme seznam) hlavička blikla přes ni — vypadalo to jako chyba vykreslení
  a trvalo to víc než vteřinu, protože přechod běží dál i po dosednutí. Obrazovka proto řekne,
  kde ji ořezává vlastní seznam (`SharedElementClip`, `sharedElementClipArea` na TÉŽE ploše,
  která má `clipToBounds`), a `sharedNavElement` ten ořez použije i v překryvu
  (`clipInOverlayDuringTransition`).
- **Tvar fotky se musí předat i SDÍLENÉMU PRVKU, ne jen rodiči** (`sharedNavElement(shape = …)`,
  `flightShape`, testy `FlightShapeTest`). Ze stejného důvodu jako ořez výš: v překryvu se
  neuplatní nic, co leží nad prvkem. Bublina, náhled videa, dlaždice alba, odpověď ankety i mřížka
  v profilu měly `.clip(tvar)` PŘED `sharedNavElement`, takže se fotka z prohlížeče vracela
  s hranatými rohy a zaoblila se až po dosednutí; prohlížeč má zaoblení uvnitř, a proto bylo
  otevírání v pořádku. Rohy se během letu přelévají z karty prohlížeče (`flightFromCorner`) do
  tvaru cíle — jen při spárovaném přechodu, jinak platí cílový tvar. Průběh se čte ve vrstvě,
  let nic nerekomponuje.
  - **Dlaždice alba zaobluje mřížka, ne dlaždice** — tvar pro let jí proto počítá
    `albumTileShape` (testy `AlbumTileShapeTest`): rohy mřížky jen tam, kam dlaždice sahá.
  - **Snímek v kartě s popiskem zaobluje karta, ne snímek** — fotka s popiskem, přeposlaná
    s hlavičkou a obrázek poslaný jako soubor (pod ním název a velikost). Snímek tam dostával
    `RectangleShape`, takže `sharedNavElement` přebíral hranatý tvar: z prohlížeče se vracel
    s ostrými rohy po celou dobu letu, i při predictive back (nahlášeno snímkem PNG souboru).
    Tvar mu proto počítá `cardMediaShape` (testy `CardMediaShapeTest`): nároží karty nahoře bez
    hlavičky a dole bez popisku. V klidu se nic nemění, ořez karty a snímku se kryje.
    **Kdo přidává do karty nové médium se sdíleným prvkem, předá mu `mediaShape`, ne vlastní
    hranatý tvar.**
  - Ověřeno sérií surových snímků se zpomalenými animacemi: samostatná fotka tam i zpátky
    a pravá dlaždice alba (zaoblená jen vpravo).
- **Ořezová plocha je VIDITELNÁ část seznamu, ne jeho hranice** (`SharedElementClip.obscuredTop`
  / `obscuredBottom`, `visibleArea`, testy `VisibleAreaTest`). Seznam zajíždí pod vstupní pole
  i pod pruh připnutých zpráv, takže jeho hranice sahají až ke spodku obrazovky: fotka ležící
  zpola pod polem se při návratu z prohlížeče kreslila PŘES pole a na konci přechodu skočila za
  něj — tatáž chyba jako u hlavičky, jen dole. Obrazovka proto po každé kompozici zapíše výšku
  obou pásů (výška pole se mění s klávesnicí). Pod polem je sklo, takže po dosednutí je dole
  vidět rozostřený kus fotky; to je nepatrný rozdíl proti skoku přes celé pole. Ověřeno pixelem
  uprostřed karty pole během zpomaleného návratu: před opravou ho fotka od půlky letu přebarvila
  až do konce přechodu, po opravě ani jednou.
- **Dole se ale neořezává rovnou čarou, fotka zajede POD kartu pole** (`SharedElementClip.band`,
  `occludesSharedElements`, `openBand`). Čára u horní hrany pásu useknula fotku v půlce letu nad
  kartou a vypadalo to, že do pole zalézá (hlášeno videem). Pás pod polem je průhledné sklo,
  takže se ořez rozšíří až na jeho spodek a vyřízne se z něj jen to, co fotku opravdu přikrývá:
  tvar karty, tvar tlačítka (i sušenka a vlnka při nahrávání — ořez si tvar čte při kreslení)
  a všechno pod nimi. Výřezy rostou s letem od spodku, jinak by na začátku, dokud fotka ještě
  stojí v prohlížeči, byla v ní vidět díra ve tvaru pole.
  - **Jen když pás leží hned pod seznamem.** Nad polem můžou být panely (návrhy odpovědí,
    klávesnice bota) a přes ty se letět nesmí; pak platí čára jako dřív. Totéž, když místo pole
    stojí jiná lišta (výběr, hledání, „Přidat se") — ta tvary nehlásí.
  - **Odscrollovat konverzaci, aby fotka dosedla celá, NENÍ řešení** (zkoušeno, uživatel
    odmítl): návrat z prohlížeče nemá měnit místo, kde uživatel čte.
  - V proužcích skla kolem karty letí fotka ostrá a po dosednutí ji převezme rozostřený seznam.
    Je to pár dp a pod kartou mizí tak jako tak, skok vidět není. Ověřeno sérií surových snímků
    se zpomalenými animacemi.
- **Ořez se ale nesmí zapnout skokem**, jinak hned v prvním snímku ukrojí kus celoobrazovkové
  fotky a odkryje pod ní hlavičku, která tam ještě nepatří. Otevřený ořez se proto nebere jako
  nějaké velké číslo, ale jako **obal plochy a samotného prvku** — ten prvek z definice obsahuje
  celý, takže na začátku neukrojí nic — a stahuje se na plochu toutéž pružinou jako let
  (`sharedElementClipRect`, testy `SharedElementClipTest`). Fotka tím pod hlavičku podjede.
- **Ořezává se jen strana, která PŘICHÁZÍ**, a to stačí: `sharedElement` kreslí v překryvu právě
  prvek, který se stává viditelným. Při otevírání prohlížeče je to fotka v prohlížeči, a ta
  žádnou plochu nedostává — skrytý proužek nad hlavičkou tam na okamžik probleskne, jenže fotka
  se v té chvíli tak jako tak zvětšuje přes celou obrazovku, takže to není vidět. Vadí to jen
  při návratu, kde prvek na svém místě ZŮSTANE stát.
- **Průběh ořezu jde z `AnimatedVisibilityScope.transition`** (`animateFloat` nad
  `EnterExitState`), ne z bounds prvku: `OverlayClip.getClipPath` dostane jen AKTUÁLNÍ hranice,
  ne cílové, takže z nich není jak poznat, jak daleko let došel.

### Telefon na `VideoSession` (krok 7)

Stránka prohlížeče (`VideoPage`) jede od kroku 7 návrhu `docs/navrh-video-prehravac.md` přes
`VideoSession` z `:client:video`, tutéž jako televize: načítání, kvalita, pozice a „Pokračuje
od…", přetáčení, dvojí ťuknutí (`SeekBy`), 2× podržením (`Boost`), rychlost, kdy je vidět
ovládání, chyby. Stránka jen kreslí a převádí gesta a klávesy na `VideoAction`; most je
`rememberVideoPageSession` (`VideoPageSession.kt`), co hrát, říká `VideoPageMedia` (zpráva,
nebo soubor na disku ze sdílení a náhledu přílohy — ten jde přes `localPath` bez TDLib).

- **Session se zakládá v `DisposableEffect`, NE ve výpočtu `remember`.** Hned při vzniku spouští
  korutiny a načítá do enginu, a výpočet `remember` běží i v kompozici, kterou Compose pak
  zahodí. Na emulátoru (Pixel 10, Android 17) tak u stránky pageru vznikalo několik session za
  vteřinu: video stálo na 0:00 a pořád se načítalo znovu („hraje 480p…" 81× za 22 s), zahozené
  session se nikdy nezavřely. Ladicí výpis klíčů `remember` změnu neukázal — klíče se neměnily,
  zahazovala se celá kompozice; přišlo se na to až podle identity session v logu. Objekt se
  side efekty patří do efektu (běží jen nad potvrzenou kompozicí), `remember` jen na čistý
  výpočet.
- **Šipky a číslice z klávesnice skáčou hned** (`SeekKeys.Jump` ve `VideoKeyContext`: šipka
  o 5 s, `fineSeekStepMs`, číslice na desetinu délky); televize je má jako přetáčení
  (`SeekKeys.Scrub`) s potvrzením OK. Co klávesa udělá, rozhoduje tatáž tabulka
  `videoKeyCommands`; stránka ji jen provede (`runVideoKey`).
- **Živé přetáčení tahem jde za prstem jen ve staženém úseku a bez storyboardu.** Mimo stažený
  úsek by přehrávač čekal na data a obraz by zamrzl; se storyboardem náhled nese dlaždice
  a přehrávač stojí, dokud se tah nepotvrdí (`scrubFollows`, `downloadedAt` v session).
- **O streamování rozhoduje, co engine umí**: `EngineCapabilities.fragmentedStreaming`
  (přepočítané kvality; desktop ne, automatika tam bere původní) a `fragmentedNeedsHls` (iOS
  dostane HLS seznam přes `readText`).
- **Chyba přehrávače zmizí, jakmile video zase hraje** (Přehrát po chybě otevře zdroj znovu).
- **iOS zatím přes `PolledVideoEngine`** (`shared`): adaptér nad `VideoPlayer`, který stav čte
  po 200 ms, dokud nebude `AvVideoEngine` (samostatné PR, Mac).
- **Engine je dál jeden na stránku** (`rememberVideoPlayer`), ne jeden pro celý prohlížeč.
  Fronta prohlížeče je `VideoQueue`, viz „Předchozí a Další video". Now Playing na iOS čeká
  na `AvVideoEngine`.

### Název a konec videa v liště

Na celé obrazovce je nad posuvníkem název videa a vpravo „Konec 21:34" (`VideoBarTitle`
ve `VideoBarParts.kt`), jako na televizi; funkce `Title` a `EndsAt` ve `VideoFeature`.

- **Pravidla jsou jednou pro všechny platformy.** Název je `videoCaption` z ui-model (celý
  popisek, bez něj jméno souboru přes `meaningfulFileName`), čas konce
  `VideoProgress.endsAtEpochSeconds(now)` z `:client:video` nad `remainingMs` (při nastavené
  rychlosti, u videí pod minutu `null`). Platforma dosadí hodiny a čas naformátuje
  (`asTimeOfDay`), text je společný `media_video_ends_at`.
- **Popisek pod kartou mimo celou obrazovku dostane jméno souboru taky**, když popisek chybí —
  `VideoPage` dává `MediaPageLayout` už `videoCaption`, ne holý popisek.
- **Řádek se v liště nekreslí, když nemá co ukázat** (krátké video bez popisku i bez
  smysluplného jména), aby nad posuvníkem nezůstala prázdná mezera.
- **Tlačítka za posuvníkem jsou `VideoBarExtras`** ve stejném souboru: `VideoPage` byl na hraně
  limitu velikosti a nový řádek se do něj vešel jen tak, že tlačítka odešla ven.
- Ověřeno na emulátoru telefonu (kanál s 40minutovým videem: název a „Ends at 17:22" nad
  posuvníkem). Desktop a iOS jen přeložené.

### Odpočet, celý popisek a stahování celého videa jako na televizi

Tři věci, které měla jen televize, má od prosince 2026 i prohlížeč na telefonu a desktopu.

- **Odpočet dalšího videa říká, co přijde** (`UpNextPill` ve `VideoHints.kt`): „Další video
  za 5 s", pod tím název dalšího videa (`VideoSkip.titleOf` → `videoTitle` z ui-model, totéž
  pravidlo jako karta na televizi) a Zrušit. Název drží i během mizení karty.
  - **Směr („Novější/Starší příspěvek") telefon neříká.** Pager prohlížeče je chronologický,
    další stránka je vždycky novější zpráva, takže směr by nic nepřidal; na televizi kanál
    jede oběma směry (`QueueOrder`).
- **Dlouhý popisek se ťuknutím otevře celý** (`ExpandableCaption` a `CaptionSheet` v `core/ui`):
  pod kartou (fotka i video, `MediaPageLayout`, 4 řádky) i v liště videa na celé obrazovce
  (2 řádky). Ťuknout jde jen na popisek, který se nevešel (`hasVisualOverflow`), a jen dokud
  je vidět — na celé obrazovce patří ťuknutí obrazu. Sheet má nadpis Popisek (`media_caption`,
  společný s tlačítkem na televizi) a text jde vybrat. Odkazy a formátování v něm nejsou:
  prohlížeč nese popisek jako holý text.
- **Stream, který se nerozběhl, se vysvětlí** (`VideoLoadingIndicator`): pod kolečkem
  „Video nejde přehrát během stahování. Stahuji ho celé… 42 %". Kdy, rozhoduje
  `VideoState.downloadingWhole` (`:client:video`, funkce `WholeFileFallback`); dřív tu
  podmínku měla jen televize v UI a telefon ukazoval samotné kolečko.
- Ověřeno na emulátoru telefonu: odpočet s názvem po dohrání videa v kanálu, sheet s celým
  popiskem fotky. Hláška o stahování celého videa jen testem session (vyvolat ji chce video,
  jehož stream selže); desktop a iOS jen přeložené.

### Kapitoly v prohlížeči

Kapitoly z časů v popisku (`videoChapters`, viz „Kapitoly, číslice, konec a celý popisek"
v `android-tv.md`) měla do prosince 2026 jen televize; session je četla i na telefonu, prohlížeč
je jen nekreslil. Teď je ukazuje i telefon, desktop a iOS (`VideoChapterParts.kt`):

- **Předěly v dráze posuvníku** (`VideoSeekTrack`, `chapterMarks` z `marks`): 3dp mezery jako
  na televizi, jenže **vymazané do průhledna** (`BlendMode.Clear` ve vlastní vrstvě
  `CompositingStrategy.Offscreen`), ne tmavé — dráha leží přes video a tmavá mezera by na
  tmavém záběru zmizela. Bez vlastní vrstvy by `Clear` vymazal i video pod posuvníkem.
- **Tlačítko s kapitolou pod názvem videa** (`VideoChapterButton` ve `VideoBarTitle`): název
  kapitoly, ve které video je (`VideoProgress.chapter`), během tahu po posuvníku té pod prstem
  (`VideoState.scrub.chapter`, dopočítává session) — telefon nemá náhled s časem jako televize,
  takže kapitola cíle jede tady. Před první kapitolou říká „Kapitoly". Kapitola bez názvu má
  jako název svůj čas (`label`).
- **Ťuknutí otevře seznam** (`ChaptersSheet`, `ChoiceListItem` s časem začátku, hrající
  vybraná): výběr skočí na začátek kapitoly. Po dobu otevřeného sheetu drží ovládání na očích
  (`HoldControls`), jako nabídka kvality.
- **Ověřeno jen překladem a testy** (`VideoChaptersTest`): na emulátoru telefonu nebylo video
  s osnovou v popisku.

### MediaSession pro video

Video v prohlížeči na Androidu má systémové ovládání jako hudba: notifikaci přehrávání
(v liště, na zamčené obrazovce, na hodinkách) a tlačítka sluchátek. Stránka ho přihlásí
(`PageOutsideApp` → `VideoSystemControls`), `VideoPlaybackService` nad ním drží `MediaSession`
s `VideoSessionPlayer`.

- **Název je první řádek popisku**, bez popisku jméno souboru (`videoTitle` z ui-model, totéž
  pravidlo jako karta „Právě hraje" na televizi: `meaningfulFileName`, bez přípony a jen když
  o videu něco říká, ne `VID_20261129_183512`), jinak „Video".
- **Jen vybrané načtené video, které smí z aplikace ven** — stejné pravidlo jako obraz
  v obraze (`pictureInPicture != null`): mizející médium notifikaci nedostane. Přihlášené video
  je vždy nejvýš jedno (`VideoNowPlaying`); odhlásí se zavřením prohlížeče i přelistováním
  a služba bez videa skončí i s notifikací.
- **Na pozadí video stojí a z relace ho pustit nejde.** Rozhodnutí z prosince 2026: video bez
  obrazu by bylo jen zvuk, a na ten je hudba. Proto `PauseInBackground` dál pozastavuje
  a `setPlayAllowed(false)` z relace vyjme Přehrát — z notifikace i zamčené obrazovky zmizí
  a tlačítko sluchátek nic nepustí (`actions` bez `PLAY` a `PLAY_PAUSE`). Vrátit uživatele do
  aplikace tlačítkem nejde (aktivitu z tlačítka notifikace Android nespustí), ťuknutí na
  kartu aplikaci otevře (`setSessionActivity`). „Pozadí" je aktivita pod `STARTED`; obraz
  v obraze je `STARTED`, takže v okénku notifikace pouští i pozastavuje.
- **Další a Předchozí jdou na frontu prohlížeče** jako tlačítka a klávesy: Předchozí po
  prvních třech sekundách začne video od začátku, potom přejde na předchozí. Na posledním
  videu Další nic neudělá.
- **Služba je neexportovaná a bez `intent-filter`.** Hudba (`MusicPlaybackService`) akci
  `MediaSessionService` má; dvě služby s ní by systému zamotaly, kam poslat tlačítko médií
  po restartu. Video po restartu procesu nehraje, tak tu cestu nepotřebuje.
- **Vlastní id relace a notifikace** (`plume-phone-video`, 1002). Dvě relace s týmž id v procesu
  media3 odmítne (`Session ID must be unique`) a hudba má výchozí `""` a notifikaci 1001.
- **Relace patří enginu stránky, ne službě**: služba ji při odhlášení uvolní, přehrávač nechá.
- **Ověřeno na emulátoru** (Pixel 10, Android 17, 12. 12. 2026): karta v liště s názvem
  z popisku, `KEYCODE_MEDIA_PLAY_PAUSE` přepíná, Předchozí dvakrát (začátek, pak předchozí
  video, karta s novým názvem), Domů → obraz v obraze s Přehrát, zhasnutí → pauza a Přehrát
  zmizí (`MEDIA_PLAY` nic nepustí), rozsvícení Přehrát vrátí, zavření prohlížeče notifikaci,
  relaci i službu ukončí (`dumpsys media_session`, `dumpsys notification`). Neověřené:
  zamčená obrazovka se zámkem (emulátor zámek nemá) a hodinky.
- **iOS: Now Playing** (zamčená obrazovka, Ovládací centrum, sluchátka). Stránka přihlásí
  video stejně (`VideoSystemControls` → `VideoNowPlaying` v `iosMain`), povely ze systému
  a hlášení ale obstarává `NowPlayingControls` hudby — **`MPRemoteCommandCenter` je v procesu
  jedno** a dva sady handlerů by na každý povel odpověděly obě (pauza by zastavila video
  i pustila hudbu). Přihlášené video má přednost, po odhlášení se Now Playing vrátí hudbě.
  - **Rychlost v hlášení je skutečná `AVPlayer.rate`** (i zrychlení podržením, při čekání na
    data nula): systém z ní pozici mezi hlášeními dopočítává.
  - **Na pozadí Přehrát odmítne** (`CommandFailed`), jako `setPlayAllowed(false)` na Androidu;
    pozastavit jde dál. „Pozadí" je stránka pod `STARTED`.
  - **Další a Předchozí jsou nabídnuté vždy**: frontu zná stránka a Předchozí bez předchozího
    videa skočí na začátek.
  - **Jen přeložené** (Mac k ověření nebyl), na zařízení neověřené: zamčená obrazovka,
    Ovládací centrum, sluchátka ani návrat Now Playing hudbě po zavření prohlížeče.

### Myš a klávesnice

Na desktopu (a na Androidu s myší či klávesnicí) se prohlížeč ovládal jen tím, co umí prst:
pager tah myší ani svislé kolečko nebere (`scrollable` myš vynechává) a přiblížení potřebovalo
dva prsty, takže myš měla jen dvojklik na 2,5×. Teď:

- **←/→ listují** (v RTL obráceně), **šipky po stranách** (`PageArrows`) taky. Šipky se ukážou
  pohybem myši a po 2 s klidu zmizí, nad šipkou zůstávají (`MouseActivity`, vzor ovládání
  hovoru); dotyk je nevidí. Na kraji galerie šipka do prázdna není a zamčené video se
  nelistuje ani klávesou.
- **Ctrl (⌘) + kolečko přibližuje kolem kurzoru**, krok 1,25× na zub (`scrollDelta` je v zubech,
  touchpad posílá zlomky, takže je to plynulé). **Štípnutí na touchpadu ve Windows chodí jako
  Ctrl + kolečko**, takže ho pokryje tatáž obsluha. Události štípnutí, které Compose zná
  (`ScaleStart/Change/End`, `Pan*`), desktopová vrstva NEPOSÍLÁ vůbec (ověřeno ve zdrojích
  `ui-desktop` 1.12); macOS AWT štípnutí nepředá vůbec, šlo by jen přes `com.apple.eawt.event`.
- **Kolečko bez Ctrl posouvá přiblíženou fotku** (Shift do strany); nepřiblíženou nechá být,
  takže pager dál dostane Shift + kolečko a touchpad do strany.
- **+/−/0 přibližují kolem středu** (×1,5, zpět na 1×), i s Ctrl jako ve webovém prohlížeči.
  Plus a minus se poznají i podle znaku: na české klávesnici je „+" na klávese anglické „1".
  Pravidlo je čistá funkce `viewerKey` (testy `ViewerKeyTest`).
- **Ctrl+C (⌘C) kopíruje médium do schránky** (`ViewerKey.Copy`), jen když ho jde uložit
  (`canSave`) a nestojí nad ním text z fotky ani popis — tam Ctrl+C patří jejich výběru.
  Klávesa se bere podle kódu, ne znaku (na azbuce je na ní „с"). Viz `docs/poznatky/desktop.md`,
  „Kopírování příloh do schránky a cesta ven".
- **Esc zavírá prohlížeč** jako Zpět (z celé obrazovky videa nejdřív vrátí do galerie, viz
  „Horní lišta jako u YouTube") — prohlížeč klávesu nespotřebuje a na desktopu ji převede
  Compose (`BackNavigationEventInput`), na Androidu `MainActivity`.
- **Fokus si prohlížeč bere hned** (`focusRequester` + `focusable` na kořeni): v Compose dostane
  klávesu jen zaostřený prvek a jeho předci; bez fokusu by šipky nedošly nikam. **A bere si ho
  zpátky, když ho ztratí** (`onFocusChanged`): kliknuté tlačítko přehrát uprostřed videa si
  fokus vzalo, schovalo se s ovládáním a fokus nezůstal nikde — klávesy pak nedošly nikam
  a nic to nehlásilo (ověřeno v ladicí aplikaci, Esc chodil dál, protože ho bere kořen okna).
- **Fokus se vrací AŽ V KORUTINĚ (`scope.launch`), nikdy přímo v `onFocusChanged`.** Fokus
  ztrácí prohlížeč i při zavření: Compose ho při odpojování uzlu vymaže a callback zavolá,
  dokud je uzel ještě `isAttached`. Okamžité `requestFocus()` ho tak vrátilo uzlu, který se
  vzápětí odpojil, a ten zůstal aktivním fokusem. Další ťuknutí do pole zprávy pak aplikaci
  shodilo uvnitř Compose (`IllegalStateException: visitAncestors called on an unattached node`
  v `AndroidComposeView.onFocusChanged`, z naší aplikace nic na zásobníku). Postup: otevřít
  fotku nebo video v chatu, zpět, ťuknout do pole; na Foldu padalo pokaždé. Korutinu zavření
  zruší (konec kompozice) dřív, než se rozběhne. **Platí obecně:** `onFocusChanged`, který si
  fokus bere zpátky, je past na každé obrazovce, která umí zmizet.
- **Kroky z klávesnice jdou do stránky jako `Flow<ZoomStep>`**, bere si je jen stránka, na
  které pager stojí. Štípnutí, dvojité ťuknutí, kolečko i klávesy počítají posun ze stejné
  `CardGeometry.zoomedOffset` (bod pod kurzorem/prsty zůstane na místě) a `clamp`.
- **Klávesy u videa jako na YouTube** (`ViewerKey`, testy `ViewerKeyTest`): mezerník pauza
  a přehrávání (v galerii video pustí jako ťuknutí), M ztlumení, F celá obrazovka okna. Písmena
  podle klávesy, ne znaku. **Šipky posouvají o 5 s** tam, kde by se ani tahem nelistovalo
  (hrající video na celé obrazovce, zamčené, okno přes celou obrazovku), doleva zpět i v RTL;
  jinak listují. Povely jdou stránce jako `Flow<VideoCommand>` a bere si je jen vybraná stránka
  na celé obrazovce, stejně jako kroky přiblížení.
- **J/L o 10 s, číslice 0–9 na desetiny délky, `<` / `>` rychlost** (`videoKey` a
  `rememberVideoKeys` ve `VideoKeys.kt`, testy `VideoKeyTest`). Ptá se napřed, před `viewerKey`,
  a s ním i posun šipkami. Číslice podle ZNAKU, když nějaký je: česká klávesnice má nad písmeny
  „+ěščřžýáíé" a číslice až se Shiftem, takže podle klávesy by „+" (klávesa 1) skočilo na 10 %
  místo přiblížení; podle klávesy jen bez znaku (numerická klávesnice). `<` a `>` jen podle znaku.
  Ctrl+0 dál vrací přiblížení. Skok na desetinu je `VideoCommand.Seek` s `toFraction` — posun se
  dopočítá na stránce, kde je délka i pozice. Rychlost jde rovnou do nastavení (`setVideoSpeed`),
  stránka ho sleduje jako po čipu; na krajích (1×, 2×) se netočí dokola.
  Krok po snímku (`,` / `.`) a hlasitost (↑/↓) chtějí nové schopnosti přehrávače na všech
  platformách a zatím nejsou. **Ověřeno na emulátoru** (klávesy přes `adb`, minutové video
  `testsrc` s počítadlem vteřin v obraze): 5 → 0:30, L +10 s, 2× J −20 s, 0 na začátek, 7 → 0:42,
  `>` 1,5× a 2× a dál nic, `<` zpět na 1×. Na desktopu neověřené (tentýž společný kód).
- **Shift+N / Shift+P další a předchozí video, mediální klávesy Další / Předchozí taky**
  (`VideoKey.Skip` → `VideoCommand.Skip`, viz „Předchozí a Další video"). Shift jako na YouTube;
  holé písmeno by se stisklo omylem. Stránka povel předá frontě (`runVideoKey` → `VideoSkip`) — TÉŽE
  frontě, kterou volají tlačítka, takže klávesa i tlačítko dělají totéž: Předchozí do 3 s předchozí video,
  potom začátek, Další jen tam, kde tlačítko svítí, a se zamčeným ovládáním nic. Skok během
  odpočtu po dohrání odpočet zruší jako ťuknutí. Fungují jen nad videem (fotka klávesy videa
  nedostane).
- **Celá obrazovka okna (desktop)**: tlačítko vlevo od zámku v pravém horním rohu videa, F a dvojklik
  (myší se dvojklikem neposouvá, skok o 10 s zůstává prstu na telefonu). Patří prohlížeči
  (`windowFullscreenOn`), platí i pro další video. **Esc ji ukončí dřív, než zavře prohlížeč**
  (`NavigationBackHandler`), návrat do galerie a zavření prohlížeče okno vrátí. Okno samo
  přepíná vstupní bod (`DesktopWindow.requestFullscreen`), viz `docs/poznatky/desktop.md`,
  „Celá obrazovka okna".
- **Ověřeno na Windows 11** (ladicí běh, uživatel): listování šipkami a tlačítky, Ctrl+kolečko,
  +/−/0 a Esc. macOS, Android s myší a štípnutí na touchpadu ve Windows neověřené.
- **Svislé kolečko listuje** (`viewerMouse`, `WheelPaging`, testy `WheelPagingTest`), jako ve
  Windows Fotkách. Bere jen událost, kterou nikdo nespotřeboval: Ctrl + kolečko a kolečko nad
  přiblíženou fotkou si bere stránka, Shift + kolečko pager. **Kolečko a touchpad se rozeznat
  nedají** (obojí je `PointerType.Mouse`), liší se jen krokem: zub je celé číslo, touchpad posílá
  zlomky. Proto pravidlo po gestech (události bez mezery delší než 200 ms): poprvé se listuje
  po nasčítání jednoho zubu, další stránka v témže gestu jen za CELÝ zub a nejdřív po 150 ms.
  Roztočené kolečko tak listuje dál, tah po touchpadu i se setrvačností přelistuje jednou —
  s prostým „zub = stránka" by delší tah přeskočil půl chatu. Dolů = další (novější), jako
  posun v konverzaci.
- **Boční tlačítka myši** (zpět / vpřed) listují. **Pravé tlačítko otevře nabídku u kurzoru**
  (`ViewerContextMenu`): kotva nulové velikosti v místě puštění, obsah z `viewerMenuGroups`,
  téže funkce jako ⋮ — jinak by se seznamy rozešly. Nabídka u kurzoru má napřed i akce, které
  jsou venku v liště (Kopírovat / Sdílet, Uložit), protože na celé obrazovce lišta vidět není.
  Mizející médium ji nemá. **Tlačítka se berou v průchodu `Initial` a spotřebují se celá,
  i pohyb mezi stiskem a puštěním**: stránka by jinak pravé tlačítko vzala jako ťuknutí
  (přepnutí celé obrazovky) a tah s ním jako posun přiblížené fotky. Kolečko naopak až v `Main`,
  po stránce, aby se poznalo, jestli si ho vzala.
- **Další klávesy** (`viewerKey`): PageUp/PageDown listují, Home/End skočí na kraj NAČTENÉHO
  výřezu (ViewModel pak dotáhne další, End jde zmáčknout znovu; skok na úplně první médium chatu
  by znamenal zahodit souvislý výřez), F celá obrazovka i u fotky (na desktopu okno, jinde režim
  prohlížeče), Ctrl/⌘+S uloží, Delete (na macOS ⌘⌫) smaže s potvrzením jako z nabídky —
  u vlastních profilovek smaže profilovku. Uložit a smazat se u mizejícího média nenabízí.
- **Nad přiblíženou fotkou je kurzor přesunu** (`PanPointerIcon`, `expect`): společné API
  Compose zná jen šipku, ruku na odkaz, text a kříž. Android `TYPE_GRAB`, desktop AWT
  `MOVE_CURSOR` (ruku „chytit" AWT nemá), iOS nic.
- **Nové myší ovládání, klávesy i kurzor jsou ověřené jen testy a překladem**, ne rukou: na
  Windows je potřeba vyzkoušet kolečko myši i touchpadu, boční tlačítka (že je Compose desktop
  hlásí jako `isBackPressed` / `isForwardPressed`), pravé tlačítko na fotce i videu a v celé
  obrazovce, Ctrl+S a Delete.
- **Štípnutí a dvojité ťuknutí prstem po sloučení výpočtu ověřené na emulátoru** (skutečná
  fotka, celá obrazovka) MĚŘENÍM ze snímků, ne okem: bod Q fotky musí po přiblížení k× kolem
  P ležet na P + k·(Q − P). Dvojité ťuknutí 2,5×: šest bodů, rozdíl barev 0–9 (ze 765), druhé
  dvojité ťuknutí vrátí snímek přesně do původního stavu. Štípnutí 200 → 600 px: střed na
  místě, odhadnutý faktor 3,04; tah jedním prstem pak posune o 200 px do strany, svisle nic
  (při 3× fotka výšku nevyplní, posun je záměrně nulový). Ťukat do svislého středu — jinde se
  svislý posun ořízne a bod pod prstem se legitimně pohne.
- **Štípnutí na emulátoru přes `uinput`** (`adb shell uinput <soubor>`, `input` umí jen jeden
  prst a dvojité ťuknutí nestihne, každé volání startuje proces): `register` s
  `UI_SET_EVBIT` [1, 3], `UI_SET_KEYBIT` [330] (BTN_TOUCH), `UI_SET_ABSBIT` [0, 1, 47, 53, 54, 57]
  (X, Y, MT_SLOT, MT_POSITION_X/Y, MT_TRACKING_ID), `UI_SET_PROPBIT` [1] (INPUT_PROP_DIRECT —
  bez něj to není dotyková obrazovka), `abs_info` s rozsahy v pixelech displeje; pak `delay`
  1500 ms (systém zařízení nastavuje) a `inject` po snímcích: pro každý prst `3,47,slot`,
  při položení `3,57,id`, `3,53,x, 3,54,y`, na začátku `1,330,1`, každý snímek `0,0,0`;
  zvednutí `3,57,-1` a `1,330,0`. Mezi snímky `delay` 16 ms.

### Poloha a mapy

Zpráva s polohou, místem (`MessageVenue`) a živou polohou je `MessageMedia.Location` a kreslí se
**statickou mapou** se špendlíkem uprostřed (`StaticMap` v `core/ui`, `LocationMap`); tentýž
kus kreslí místo v anketě i jeho náhled ve formuláři. Ťuknutí otevře mapy platformy.

- **Mapu kreslí Telegram** (`getMapThumbnailFile` → `FileRepository.mapThumbnail`): PNG soubor
  jako každý jiný, bez klíče k mapovému API a bez dotazu na cizí službu. Je to obrázek — neposouvá
  se ani nepřibližuje; interaktivní mapa by chtěla mapové SDK (a klíč), které aplikace nemá.
- **Mapa se žádá přesně na změřenou plochu** (`BoxWithConstraints`), v bodech zaokrouhlených na
  8 a v hustotě displeje (`scale` 1–3). Meze TDLib (zoom 13–20, strana 16–1024) se hlídají
  v `StaticMap` — mimo ně TDLib vrátí chybu, ne oříznutí. `fileId` výřezu si repository pamatuje
  (mapa se skládá při každém návratu položky do seznamu) a zahazuje s výměnou klienta.
- **Mapa jde na plochu bez bubliny jako fotka** (`showsBareMedia`), název a adresa místa pod ní
  jsou karta v barvě bubliny (`LocationDetails`), jako popisek fotky. Šířka je STÁLÁ (280 dp,
  poměr 0,6) — s názvem i bez něj, jinak by karta s popiskem vyšla širší než holá mapa vedle ní.
  Text zprávy je prázdný (`captionBody`): „Poloha" pod mapou by ji jen popisovalo podruhé;
  seznam chatů a citace dál píšou „Poloha" / název místa.
- **Mapa je vždycky světlá**, i v tmavém motivu (tmavé dlaždice Telegram nemá). Špendlík proto
  nebere `primary` natvrdo — v tmavém motivu je světlá — ale tmavší z `primary` / `inversePrimary`.
- **Živá poloha je taky jen obrázek.** Posun chodí jako úprava zprávy, takže se mapa přestaví
  sama; pod ní „Sdílí se do 14:21" / „Sdílení skončilo". Konec je `datum zprávy + livePeriod`
  (`liveLocationUntil`, testy `LiveLocationTest`), ne `expiresIn` — ten TDLib změnou neposílá,
  takže by zastaral. „Upraveno" se u živé polohy neukazuje, svítilo by pořád.
- **Známý směr pohybu (`LiveLocation.heading`, 1–360 po směru hodin od severu) je šipka místo
  špendlíku** (`StaticMap(heading)`, ikona `navigation`), na bílém kolečku — mapa je vždycky
  světlá, ale park nebo voda pod šipkou ne. Špendlík ukazuje místo hrotem, šipka středem, takže
  se neposouvá. Jen dokud se sdílí: u skončené polohy by směr tvrdil, že se někdo pořád hýbe.
- **Jestli se ještě sdílí, rozhoduje `rememberLiveSharing`, ne porovnání při složení.**
  Zastavené sdílení (`stopMessageLiveLocation`) přijde úpravou s `livePeriod` zkráceným na
  okamžik zastavení, takže konec padne do téže vteřiny jako složení a „už skončilo" vyšlo
  naprázdno — pod mapou zůstalo „Sdílí se do 14:08". Teď se jednou počká (`delay`) na konec
  a mapa i text se přepnou samy, i u polohy, která vyprší před očima. **Hodiny emulátoru jdou
  proti Macu klidně o 40 s pozadu** — na konec se čeká podle `adb shell date`.
- **Adresa map je platformní** (`mapsUrl` v `core/location`): Android Google Mapy přes https
  (app link do aplikace Map), iOS `maps.apple.com`. `geo:` iOS nezná a na Androidu by neprošel
  cestou odkazu z konverzace — ta umí jen adresy s `://`.
- **Mapa má vlastní klikání, takže opakuje dlouhý stisk** — jinak by nad ní nešla otevřít
  nabídka zprávy (tatáž past jako u fotky). Upravit polohu nejde (`carriesCaption` = false).
- **Ověřuje se botem**: `sendLocation`, `sendVenue`, `sendLocation` s `live_period`, a anketa
  s `media` typu `venue` / `location`. Ověřeno na emulátoru: všechny tři druhy zpráv, mapa
  u otázky i odpovědi ankety, náhled ve formuláři, ťuknutí do Google Map (i bez hlasu u
  odpovědi), dlouhý stisk s nabídkou. **Posun živé polohy ověřený není** (`editMessageLiveLocation`
  botem by šel) a **iOS jen přeložené** — Apple Mapy se na simulátoru neotevíraly. Odeslání ze
  sponky ověřené na emulátoru: místo i „Moje poloha" odešly a bot přes `getUpdates` dostal
  `venue` (s `foursquare_id`) a holou `location`.
- **Poslat polohu jde ze sponky** (`AttachButton` → „Poloha", `ConversationViewModel.sendLocation`).
  Je to tentýž sheet jako místo v anketě (`PlacePickerHost` nad `PlaceSearcher` — hledání
  kolem polohy zařízení, sdílí ho formulář ankety i konverzace): „Moje poloha" odejde jako
  `InputMessageLocation`, místo z hledání jako `InputMessageVenue` i s id a typem od
  poskytovatele (server ho pak vydá dál, Bot API ukázalo `foursquare_id`). Odchází hned, jako
  samolepka: citaci spotřebuje, rozepsaný text nechá. **V konverzaci si pole hledání fokus
  nebere** (`autoFocusSearch = false`) — hlavní akce je „Moje poloha" a klávesnice by schovala
  místa v okolí; v anketě se místo hledá podle názvu, tam ano.
- **Sdílení ŽIVÉ polohy** je „Sdílet živou polohu" pod „Moje poloha" ve výběru polohy
  (jen Android a ne v kanálu), pak doba (`LiveLocationPeriodDialog`: 15 min, 1 h, 8 h, „dokud ji
  nevypnu" = `LIVE_FOREVER`) a přesná poloha zařízení. Odchází `InputMessageLiveLocation`
  (`sendLiveLocation`), viz „Sdílení živé polohy" níž.

#### Místa v chatu

⋮ v konverzaci → **Místa v chatu** (`ChatPlacesRoute`, i v archivu, třetí
panel jako statistika chatu): polohy, místa i živé polohy z historie chatu, nahoře přehledová
mapa se špendlíkem za každé místo, pod ní seznam (malá mapa, název nebo adresa, kdo a kdy).
Ťuknutí na řádek otevře mapy telefonu (`mapsUrl`), ikona vedle skočí na zprávu v konverzaci
(`ConversationJumpRequests`, jako kalendář). `ChatPlacesViewModel`, `ChatPlacesScreen`,
výřez `MapFit.kt`, testy `MapFitTest`, `ChatPlacesViewModelTest`.

- **TDLib na polohy filtr hledání nemá** (`SearchMessagesFilter` je bez nich), takže se
  prochází historie jako u statistiky chatu: lokální databáze po úsecích a „Načíst starší"
  ze serveru (`ConversationRepository.chatLocations`). Smyčka průchodu je jedna
  (`walkHistory` v `TdlConversationRepository`) pro statistiku i místa.
- **Přehledová mapa je JEDEN obrázek od Telegramu se špendlíky promítnutými navrch.**
  Interaktivní mapa by chtěla mapové SDK s klíčem. Střed a přiblížení počítá `fitMap`
  (Web Mercator, 256 bodů na dlaždici při přiblížení 0): nejvyšší přiblížení 13–17, do kterého
  se všechny body vejdou s okrajem 32 bodů; `pointOnMap` pak dá polohu bodu v obrázku.
  **Obrázek se žádá přesně na velikost, ve které se kreslí, a kreslí se `FillBounds`** —
  `StaticMap` ořezává (`Crop`) a špendlíky by ujely.
- **Místa daleko od sebe na jednu mapu nejdou**: Telegram vzdálenější výřez než přiblížení 13
  nevydá (do 400 bodů se vejde zhruba město). Místo mapy pak stojí věta a zůstává seznam.
- **Skok na zprávu panel zavře, když stojí sám** (`LocalPanesSideBySide`, jako kalendář) —
  na telefonu by se konverzace posunula pod ním a nebylo by to vidět.
- **Vstup i z ⋮ profilu** vedle statistiky chatu; odtud skok zavře i profil (`fromProfile`,
  `jumpOverProfile`, viz „Statistika chatu" v `profil-chatu.md`). Ze sdílených médií ne —
  polohy mezi nimi nejsou (TDLib na ně filtr nemá). Ověřeno na emulátoru `Plume_Fold`: složený
  přes profil (místa i profil zmizely, konverzace na zprávě s místem, zpět do seznamu chatů),
  rozložený z ⋮ konverzace (panel zůstal vedle a konverzace skočila).
- **Ověřeno na emulátoru** se třemi místy v Praze od testovacího bota (`sendVenue`,
  `sendLocation`): špendlíky na přehledu sedí (Hrad, Staroměstské a Václavské náměstí), seznam
  s náhledy a adresami, skok do konverzace zavřel panel a najel na zprávu. Body daleko od sebe
  (věta místo mapy) jen test `MapFitTest`; iOS a desktop jen přeložené.

#### Sdílení živé polohy

Polohu do zpráv posílá služba v popředí `LiveLocationService` (`core/location`, typ `location`),
seznam zpráv drží `LiveLocationRepository` (`core/telegram/LiveLocation.kt`, testy
`LiveLocationSharingTest`). Zastavit jde z notifikace služby (všechno) a tlačítkem „Zastavit
sdílení" pod vlastní živou polohou (`MessageAction.StopLiveLocation`).

- **Které zprávy se mají posouvat, drží TDLib** (`UpdateActiveLiveLocationMessages`, s databází
  zpráv přežije restart). Dotaz na ten seznam v TDLib 15 NENÍ — jen update, proto je repository
  eager. Služba ho odebírá a s prázdným seznamem skončí sama (vypršelo, zastaveno v bublině nebo
  na jiném zařízení). Zastavení je `editMessageLiveLocation(location = null)`.
- **Při posunu se `livePeriod` posílá zpátky beze změny** — jinak by úprava dobu sdílení měnila.
- **Oprávnění k poloze na pozadí potřeba NENÍ.** Služba typu `location` spuštěná z popředí si
  nese přístup „při používání"; proto ji `LiveLocationControls` spouští, jen když je aplikace
  v popředí a je co sdílet (i po restartu aplikace — služba po `force-stop` naskočí s prvním
  otevřením). Z pozadí by ji Android 14 nepustil. Když spuštění selže (oprávnění vzaté zpátky),
  sdílení se zastaví — stojící „živá" poloha by klamala.
- **Posílá se jen to, co je znát** (`shouldSendLiveFix`): poloha se čte po 5 s, ale úprava zprávy
  odchází až při pohybu o 30 m (nejdřív po 10 s), bez pohybu jednou za 2 min, a hned po
  `UpdateMessageLiveLocationViewed` (TDLib to tak chce). Směr (`headingOf`) jen při pohybu nad
  0,5 m/s; sever je 360, nula je „neznámý".
- **Notifikace služby má kanál `live-location` s `IMPORTANCE_DEFAULT`** a je `setSilent`. S LOW
  skončila ve sbalené skupině „Tiché", a o sdílené poloze má uživatel vědět.
- **Úprava zprávy trvá i přes deset vteřin** (log: posláno 14:25:07, potvrzeno 14:25:21), takže
  se ověřuje se zpožděním — Bot API `getUpdates` hned po posunu nic neukáže.
- **iOS sdílení nenabízí** (`liveLocationSharingSupported = false`): bez
  `allowsBackgroundLocationUpdates` a režimu `location` v `UIBackgroundModes` by se poloha
  zastavila s odchodem z aplikace. Cizí živou polohu iOS kreslí dál.
- **Ověřeno na emulátoru** (Android 17) testovacím poskytovatelem polohy (viz „Vlastní klávesnice
  bota") v chatu s testovacím botem: 15 min i „dokud ji nevypnu", posuny s aplikací v popředí
  i na ploše (proces nezamrzl, bot dostal `edited_message` s novou polohou), obnova služby po
  `force-stop`, „Zastavit" z notifikace (konečná poloha bez `live_period`) a z bubliny.
  **Ťukat po spuštění aplikace podle
  souřadnic se nevyplatí:** notifikace služby otevřená z lišty vrátila seznam chatů a ťuknutí
  mířené na sponku otevřelo chat se skutečným člověkem. Nabídka sponky je popup, který
  `uiautomator dump` nevidí — ověřit snímkem, že je otevřený správný chat, a teprve pak ťukat.
- **Na přetíženém emulátoru se první dlouhý stisk ztratí** („spent 2442ms processing
  MotionEvent" v logu) a vypadá to jako chybějící nabídka. Zopakovat, než se hledá chyba.

#### Upozornění na blízkost

Pod vlastní živou polohou je vedle „Zastavit sdílení" „Upozornit na blízkost" (se zapnutým
„Upozorním do 500 m") a dialog se vzdálenostmi 100 m – 5 km a „Vypnout upozornění"
(`ProximityAlertDialog`, `MessageAction.SetProximityAlert`, `LiveLocationRepository
.setProximityAlert`). Servisní zpráva o spuštění říká vzdálenost („Upozornění na blízkost: 48 m",
`distanceUiText` v `core/ui/Distances.kt`, testy `DistanceTest`), jména dál ne.

- **Poloměr je součást živé polohy** (`LiveLocation.proximityAlertRadius`, 0 = vypnuto,
  nejvýš 100 km) a nastavuje se úpravou zprávy se STEJNOU polohou, dobou a směrem (bere se ze
  zprávy, ne ze zařízení). **Každý posun polohy ho musí poslat zpátky**, jinak ho vypne.
- **Server upozornění po spuštění SÁM VYPNE** (zpráva přijde s poloměrem 0)
  a `UpdateActiveLiveLocationMessages` kvůli tomu NEPŘIJDE. Dokud posun bral poloměr ze seznamu
  aktivních poloh, zapnul ho dalším posunem znovu — na emulátoru po prvním upozornění svítilo
  „Upozorním do 500 m" dál. Posun proto čte poloměr i dobu z aktuální zprávy (`getMessage`,
  lokální), seznam je jen záloha.
- **Kdy upozornění jde, ví zpráva** (`MessageMedia.Location.proximityAlertRadius`, `null` = nejde,
  `canSetProximityAlert`): jen vlastní poloha, ne v kanálu a ne v Uložených zprávách. „Direct
  messages chats" z dokumentace TDLib jsou přímé zprávy KANÁLU, ne soukromé chaty — chat
  s botem i s člověkem upozornění bere.
- **Spouští ho druhý účastník, který se PŘIBLÍŽÍ** (jeho posun do poloměru). Zapnutí poloměru
  ve chvíli, kdy je druhý už blízko, nespustí nic, a tatáž dvojice zpráv po vypnutí a novém
  zapnutí podruhé nespustila — zkouší se čerstvou dvojicí zpráv.
- **Ověřeno na emulátoru** testovacím poskytovatelem polohy a botem (`sendLocation`
  s `live_period` daleko, pak `editMessageLiveLocation` k nám): servisní zpráva „31 m",
  poloměr přežije posun vlastní polohy, po spuštění zůstane vypnutý, „Vypnout upozornění".
  Notifikace o spuštění jde cestou běžných zpráv (TDLib), zvlášť ověřená není. **iOS jen
  přeložené.** Bot v chatu s ním smaže i NAŠE zprávy (`deleteMessage` vrátil `true`),
  servisní zprávy o blízkosti ne — v chatu s testovacím botem zůstaly.
- **Ťuknutí na vzdálenost v dialogu podle souřadnic se může trefit do mapy pod ním**, když se
  dialog ještě neotevřel — otevřely se Google Mapy. Před ťuknutím ověřit dumpem text dialogu.

#### Dock živé polohy

Zpráva se živou polohou, která odjede z viditelné části konverzace, se plynule přemění v řádek
pod pruhy nad konverzací (pod připnutými): špendlík, kdo polohu sdílí a do kdy
(`LiveLocationDockBar`, pravidla v `LiveLocationDock.kt`, testy `LiveLocationDockTest`). Řádek
se rozbalí na mapu s „Přejít na zprávu" a u vlastní polohy „Zastavit sdílení" a „Upozornit na
blízkost". Když se zpráva scrollem vrátí do pohledu, řádek plynule zmizí.

- **Které polohy, drží ViewModel, ne načtená historie** (`ConversationState.liveLocations`).
  Zpráva s polohou bývá dávno odscrollovaná nebo mimo okno. Při otevření je dá
  `searchChatRecentLocationMessages` (`recentLiveLocations`, vrací i SKONČENÉ — filtruje
  `withLiveLocation` podle `liveUntil`), pak nové a upravené zprávy a vlastní sdílení
  z `LiveLocationRepository.active`. Zastavená poloha přijde úpravou se zkrácenou dobou a odejde
  sama, prošlou odebere odpočet na nejbližší konec (`nextLiveEnd`). Ve vlákně komentářů dock
  není, v tématu jen polohy tématu.
- **Kolik ze zprávy je schované, je průběh docku** (`dockProgress`): podíl zprávy za horní
  hranou (spodek pruhů) nebo za spodní (pole). Seznam je obrácený, offset roste odspodu.
- **Horní hrana se měří BEZ řádku docku** (`barsHeight` je vnitřní sloupec pruhů). Řádek se
  vysouvá s průběhem a s ním i odsazení seznamu; kdyby hrana šla s ním, zakryl by další kus
  zprávy, ta by se schovala víc… a z plynulého přechodu by byl skok.
- **Kompozice čte jen MNOŽINU id v docku** (`derivedStateOf` se `structuralEqualityPolicy`),
  průběh čte až layout (`reveal` jako lambda, `placeRelativeWithLayer`). Jinak by každý snímek
  scrollu rekomponoval sloupec pruhů. Velký skok průběhu (otevření chatu, skok na zprávu,
  `DOCK_JUMP`) se dojede pružinou, scroll jde s prstem.
- **Žádný závoj přes konverzaci.** První verze rozbalený dock podložila scrimem jako sheet;
  uživatel ho odmítl — kouzlo je v tom, že mapa je vidět a chatuje se dál. Rozbalený dock
  zavře šipka, zpět, „Přejít na zprávu" a návrat zprávy do pohledu (`dockedIds` prázdné).
- **Stín pod průsvitným sklem prosvítá DOVNITŘ plochy.** Rozbalená vysoká karta se 3dp stínem
  měla vpravo a dole ztmavlý pruh, posunutý vůči kartě — vypadalo to jako špatně umístěná
  vrstva (`placeRelativeWithLayer`), a nebyla to ona. Stín má proto jen sbalený řádek.
- **Ověřeno na emulátoru** (anglicky) živou polohou od testovacího bota (`sendLocation`
  s `live_period`) a šestnácti zprávami za ní: vysunutí při scrollu i po znovuotevření chatu,
  rozbalení s mapou, scroll pod rozbaleným dockem, sbalení a zmizení při návratu zprávy,
  „Přejít na zprávu" se zvýrazněním. **Vlastní poloha v docku (zastavit, upozornit) ověřená
  není** — tlačítka jsou tatáž cesta jako pod zprávou (`StopLiveLocation`,
  `SetProximityAlert`). iOS jen přeložené.

#### Mini přehrávač v docku

Hrající hudba nebo hlasovka, jejíž zpráva odjede z obrazovky, je ve sloupci pruhů pod dockem
polohy jako řádek se stejným sklem (`PlayerDockBar`): tlačítko s průběhem po obvodu (u skladby
přes obal), název a „interpret · 0:04 / 0:16", u skladby „další" a vždycky ✕. Ťuknutí na text
skočí na zprávu. Kdo do docku patří, je `VoicePlayback.docksIn` (testy `PlayerDockTest`).

- **Vysouvání a odsazení jsou společné s dockem polohy** (`Modifier.dockReveal`, rozměry
  `DOCK_*` v `DockRow.kt`). Průběh je `dockProgress` nad položkou s klíčem BLOKU
  (`blockKeyOf`) — skladba z alba je položka nejstarší zprávy alba.
- **Skladba z jiného chatu je v docku celá** (průběh 1), protože hudba hraje dál i po odchodu
  z konverzace a jinde než tady (a v notifikaci) by nešla zastavit. Ťuknutí na ni otevře její
  chat se skokem na zprávu. Hlasovka z jiného chatu ne — odchodem z chatu dohraje.
- **Náhled nahrávky (zpráva −1) do docku nepatří**, má vlastní pruh nad polem.
- **Kompozice čte jen KLÍČ hrajícího zvuku** (`derivedStateOf` se `structuralEqualityPolicy`),
  průběh a čas čte až řádek přes lambdu — pozice se mění dvacetkrát za vteřinu.
- **Název skladby z jiného chatu bere `MusicQueue.nowPlaying`**, ne načtenou historii: zpráva
  z jiného chatu v ní není.
- **✕ u hudby jde přes `MusicQueue.stop`**, u hlasovky přes `VoicePlayer.stop` — fronta jinak
  po zastavení navázala další skladbou.
- **Kolečko se zvukem hraje v docku dál, i obrazem** (`SoundingVideoNote`,
  `rememberSoundingVideoNote` v `items/SoundingVideoNote.kt`): v kolečku na místě tlačítka běží
  živé video s průběhem po obvodu, „Notifikator · Video zpráva · 0:23 / 0:39".
  - **Přehrávač kolečka se zvukem patří OBRAZOVCE, ne položce.** Dokud ho držela položka,
    kolečko s odscrollováním zmlklo (přehrávač odešel s kompozicí) a dock neměl co ukázat.
    Bublina si ho bere přes `ConversationItemScope.soundingVideoNote`, tichou smyčku dál hraje
    vlastním přehrávačem. Kopie v nabídce nad zprávou dostává `null` — hraje potichu.
  - **Obraz kreslí VŽDYCKY JEN JEDNA plocha** (`SoundingVideoNote.docked`): video jde na Androidu
    do `TextureView` a přehrávač má jediný výstup — plocha, která by o něj přišla, zůstala viset
    na posledním snímku. Předává se v polovině vysunutí docku (`VIDEO_NOTE_HANDOFF`), takže
    v bublině odjíždějící z obrazovky i v kolečku docku je obraz vždycky jen tam, kde je víc vidět.
  - **Zvuk vrací jen odchod z obrazovky, dohrání a ✕** (`VideoNoteSoundEnded`), ne odscrollování.
    Pozastavené kolečko se v bublině i v docku pustí dál ťuknutím, nezačíná znovu.
  - **Ověřeno na emulátoru** čtyřicetivteřinovým kolečkem od testovacího bota: dock s živým
    obrazem a časem, pauza a pokračování z docku, ✕ (bublina se vrátí do tiché smyčky), dohrání
    (dock zmizí), návrat scrollem (bublina hraje dál, čas běží), skok na zprávu ťuknutím. iOS jen
    přeložené.
- **Ověřeno na emulátoru** (anglicky) dvěma skladbami a hlasovkou od testovacího bota: vysunutí
  při scrollu, pauza, „další" (u poslední skladby není), skok na zprávu ťuknutím (dock zmizí,
  zpráva zvýrazněná), ✕, skladba z Notifikátora v docku Uložených zpráv. iOS jen přeložené.

#### Přehrávač nad seznamem chatů

Hudba, která hraje dál po odchodu z konverzace, má nad seznamem chatů tentýž řádek
(`PlayerDockBar`, `NowPlayingViewModel`): dole pod FAB menu, sklo nad seznamem.
Ťuknutí na text otevře chat se skokem na skladbu.

- **Jen hudba.** Hlasovka odchodem z chatu dohraje (`stop(chatId, keepMusic = true)`), takže
  nad seznamem by nebylo co ukázat. Zdrojem je `MusicQueue.nowPlaying`, ne `VoicePlayer`.
- **Dole, ne v hlavičce.** Pilulka hledání při scrollu odjíždí a řádek by s ní zmizel; dole je
  navíc pod palcem. FAB se nad něj posune (je ve stejném sloupci), seznam má dole místo navíc
  o změřenou výšku řádku, aby poslední chat nezůstal schovaný.
- **S otevřenou konverzací vedle (dvoupanel) se neukazuje** (`conversationOpen` z `AppShell`):
  konverzace má vlastní dock a dva přehrávače vedle sebe by říkaly totéž dvakrát.
- **Sklo rozostřuje jen seznam chatů** (vlastní `HazeState`), stejně jako v konverzaci.
- **Obal skladby se předává jako soubor** (`TrackInfo.coverFileId`). Fronta měla jen bitmapu pro
  systémové ovládání; řádek si obal stáhne sám přes `RemoteImage`.
- **Řádek mizí i se svým místem**, takže FAB po dohrání sjede dolů na jeho místo. Ťuknutí na ✕
  ve chvíli, kdy skladba právě dohrála, proto trefí FAB a otevře menu „Vytvořit" — neškodné,
  jen se na to při ověřování přes `adb` nesmí zapomenout.
- **Ověřeno na emulátoru** (anglicky) skladbami od testovacího bota: řádek po odchodu z chatu,
  pauza, „další" (u poslední není), ✕ za hraní, zmizení po dohrání, ťuknutí na text otevře
  chat se skladbou. Dvoupanel a iOS ověřené nejsou (iOS jen přeložené).

### GIFy

GIF je v Telegramu **MP4 bez zvuku** (`MessageAnimation`), ne skutečný GIF — přehrává se proto
týmž přehrávačem jako video (`MessageMedia.Animation`, `AnimationBubble`). Na desktopu je to
FFmpeg (`docs/poznatky/desktop.md`, „Video (FFmpeg)").

- **Hraje sám, dokud je vidět, ve smyčce a ztlumeně.** GIF, který se nehýbe, není GIF. Přehrávač
  žije s kompozicí bloku, takže odscrollovaný GIF dekodér vrátí. `LazyColumn` skládá i kousek za
  viewportem, takže pár GIFů hraje mimo obrazovku — proti sledování skutečné viditelnosti je to
  levnější a rozdíl je neznatelný.
- **Ztlumený obsah NEŽÁDÁ o audio focus** (Android: `VideoAudioFocus.silent` při `muted`) a nepřepíná
  kategorii `AVAudioSession` (iOS). Ztlumený GIF nemá co ztišit hudbu, která uživateli hraje —
  a ExoPlayer si o fokus řekne i při nulové hlasitosti.
- **Smyčku `AVPlayer` neumí sám.** Řeší ji pozorovatel `AVPlayerItemDidPlayToEndTimeNotification`,
  který se drží silnou referencí a odhlašuje při uvolnění přehrávače — `NSNotificationCenter` si
  pozorovatele nedrží. `AVPlayerLooper` by znamenal `AVQueuePlayer`.
- **Velký GIF se sám nestahuje** (`autoPlaysWithin` se stropem podle sítě, viz „Automatické
  stahování"; testy `MessageRowsTest`). Autoplay by bez ptaní snědl data, takže nad stropem —
  a u neznámé velikosti — zůstane náhled a čeká na ťuknutí. GIF, který už na disku je, hraje
  i nad stropem. Výběr GIFů má pevný strop 5 MB (`autoPlays`), tam jde o náhled před odesláním. Ťuknutí na hrající GIF ho pozastaví, jinak by nešel zastavit vůbec.
- **GIF jde na plochu bez bubliny** jako fotka a video (`showsBareMedia`): je to obrázek sám
  o sobě. Od videa ho odliší značka „GIF" v rohu a to, že nemá délku.
- **Přehrávání se na emulátoru ověřit NEDÁ**, když je stroj zatížený: `c2.goldfish.h264.decoder`
  selže na `queueInputBuffer error: 14` a ExoPlayer uvízne ve `STATE_BUFFERING` (délka souboru
  je přitom známá). Pozná se to podle toho, že **stejně selže i video v prohlížeči médií** —
  tedy cesta, která s GIFy nesouvisí. Ověřit jde vzhled, značka a přepínání pauzy.
  **Obejít to jde emulátorem bez hardwarového dekodéru**: `emulator -avd … -feature
  -HardwareDecoder`. Systém pak nabídne softwarový `c2.android.avc.decoder` a video hraje
  (ověřeno 15. 10. 2026 na hodinovém videu 720p v prohlížeči).

### Video kolečka

`MessageVideoNote` je `MessageMedia.VideoNote` a kreslí se bez bubliny jako kolečko 200 dp
(`VideoNoteBubble`, cesta přes `StickerMessageItem` — s citací nebo přeposláním v bublině).

- **Samo hraje ve smyčce a potichu, jako GIF** — stejný přehrávač, stejný strop velikosti
  (`autoPlaysWithin` podle sítě), nad ním se nestahuje. Dole je délka s přeškrtnutým reproduktorem, jinak by
  nebylo poznat, že ťuknutí pustí zvuk.
- **Ťuknutí = zvuk od začátku, bez smyčky, s průběhem po obvodu**; další ťuknutí nebo dohrání
  vrátí tichou smyčku. Přepnutí je nové `load` nad týmž přehrávačem (Media3 i AVPlayer to
  snesou), takže video začne znovu od nuly.
- **Se zvukem hraje jedno kolečko na konverzaci a rozhoduje ViewModel**
  (`ConversationState.soundingVideoNote`), ne kolečko samo: ví i o hlasovkách. Kolečko se
  zvukem zastaví hlasovku, hlasovka a nahrávání umlčí kolečko.
- **Kolečko se zvukem hraje dál i odscrollované** — přehrávač má obrazovka a kolečko přejde do
  docku (viz „Mini přehrávač v docku"). Zvuk vrací (`VideoNoteSoundEnded`) až odchod
  z obrazovky, dohrání nebo ✕; jinak by ViewModel dál věřil, že hraje, a po návratu by se
  kolečko samo rozeznělo.
- **Audio focus drží jen kolečko se zvukem** — ztlumený přehrávač o něj nežádá (viz „GIFy"),
  takže tichá smyčka nezastaví hudbu. Ověřeno `dumpsys audio`: focus stack je prázdný při
  smyčce, `GAIN` od Plume jen se zvukem a po dohrání zase prázdný.
- **Zhlédnutí se hlásí jako poslech hlasovky** (`openMessageContent` při prvním puštění se
  zvukem, `isViewed`); potvrzení chodí týmž `contentOpenedUpdates`.
- **Ověřuje se botem**: `sendVideoNote` s MP4. Bez ffmpeg se dá vyrobit na Macu: `adb shell
  screenrecord --size 480x480` **při pohybu na obrazovce** (statickou obrazovku screenrecord
  nezapíše — vyšlo video o 0,4 s) a zvuk z `say -o x.aiff`, spojené přes `AVMutableComposition`
  + `AVAssetExportSession` v krátkém Swift skriptu. Nahrává se obrazovka emulátoru, takže jen
  plocha nebo chat s botem, nic s kontakty.
- **Ověřeno na emulátoru**: tichá smyčka, zvuk s průběhem a uplynulým časem, návrat po dohrání
  i druhým ťuknutím, nabídka dlouhým stiskem. **Zhlédnutí u odesílatele ověřené se dvěma
  účty** (12. 10. 2026): tichá smyčka u příjemce se nepočítá, puštění se zvukem tečku zhasne
  u příjemce i odesílatele. **Tečka „nezhlédnuto" je v odznaku délky** („0:04 • 🔇"), jako
  u hlasovky; dřív ji kolečko nemělo vůbec, takže odesílatel nepoznal, jestli ho protějšek
  pustil. **Neověřeno**: souhra s hrající hlasovkou, přepis řeči (`speechRecognitionResult`) a iOS
  (jen přeložené).

### Nahrávání koleček

Ťuknutí na mikrofon v prázdném poli přepne na kameru (a zpátky), podržení nahraje kolečko:
nad konverzací je náhled z kamery v kruhu s průběhem po obvodu, ovládá se stejně jako hlasovka
(puštění, tah doleva, tah nahoru — viz „Nahrávání"). Volba se pamatuje
(`AppSettings.recordMode`). Hranice je `core/camera` (`VideoNoteCamera`): CameraX na Androidu,
AVFoundation na iOS.

- **Hlasovka i kolečko jdou tímtéž `VoiceRecorder`** nad rozhraním `MediaCapture` (čas, pauzy,
  zahození krátkého). Kamera ale žije s KOMPOZICÍ (potřebuje vlastníka životního cyklu a plochu
  pro náhled), nahrávání s ViewModelem — proto `CaptureSlot`: obrazovka kameru připojí, a když se
  kompozice rozloží, rozpracované kolečko se zahodí. Otočení Foldu do dvoupanelu tak kolečko
  zahodí (hlasovka naopak běží dál zamčená).
- **Kamera se otevírá až se `start`**, ne s náhledem nebo konverzací — indikátor soukromí by
  jinak svítil pořád. `ProcessCameraProvider.getInstance` při otevření chatu kameru neotevírá,
  jen inicializuje CameraX, takže je do podržení hotová.
- **Čtverec dělá `ViewPort` 1 : 1** nad náhledem i `VideoCapture` — kolečko obsahuje přesně to,
  co bylo v kruhu vidět (ověřeno: výstup 720 × 720). Přední kamera se zrcadlí i ve videu
  (`MIRROR_MODE_ON_FRONT_ONLY`), nahrávání je persistent a přežije přepnutí kamery.
- **Náhled je `PreviewView` v režimu `COMPATIBLE` (`TextureView`)**, jinak by ho ořez do kruhu
  v Compose neořízl — `SurfaceView` je samostatné okno.
- **Telegram kolečko větší než 640 px PŘEVEDE NA OBYČEJNÉ VIDEO.** TDLib stranu od 640 výš
  odmítne rovnou („Wrong video note length"); a když se `length` zastropoval, ale soubor zůstal
  720 × 720, server zprávu přijal — jako `video`, ne `video_note` (ověřeno Bot API), takže
  u všech byla obdélníkem s tlačítkem přehrání. Soubor proto musí být opravdu malý.
- **CameraX výstup zmenšit neumí, jen oříznout.** Kvalita je SD (480p → 480 × 480), s fallbackem
  radši nižším. Kamera bez SD v `CamcorderProfile` (emulátor, část telefonů) bere kvality ze
  schopností kodéru (`VIDEO_CAPABILITIES_SOURCE_CODEC_CAPABILITIES`), kde SD bývá; až když není
  ani tam, natočí 720p a kolečko se po nahrání přepočítá na 480 × 480 přes Media3 Transformer
  (`shrinkIfNeeded`) — jen když je potřeba. Minuta na emulátoru: do deseti vteřin od konce nahrávání i s nahráním
  na server.
- **Po minutě kolečko odejde samo** (`VIDEO_NOTE_MAX_DURATION_MS`, víc Telegram nepřijme),
  pozastavený čas (nabídka, výběr času) se nepočítá. Ověřeno: 60 s, 480 px, 1,9 MB.
- **Délka, strana a náhled se čtou až z hotového souboru** (`prepareVideoNote`), ne z časovače.
- **Na Androidu je kolečko fragmentované MP4** (`FragmentedVideoNoteMuxer`), aby šlo nahrávat
  do Telegramu už během nahrávání; délku v hlavičce nemá a spojování s tím počítá. Viz
  `docs/poznatky/zvuk.md`, „Nahrávání do Telegramu už během nahrávání".
- **iOS: `AVCaptureMovieFileOutput` do `.mov` a export do čtvercového MP4** se středovým ořezem
  (`AVMutableVideoComposition` po `preferredTransform`, strana nejvýš 480). **Přepnout kameru
  během nahrávání tam nejde** — výstup do souboru při výměně vstupu nahrávání ukončí; umělo by
  to jen `AVAssetWriter`. **K/N interop:** vlastnosti `AVMutable…` jsou pro Kotlin `val` ze
  základní třídy a zapisují se settery (`setRenderSize`, `setInstructions`…), `videoComposition`
  u exportu je z kategorie (`setVideoComposition` s vlastním importem) a `kCMTimeZero` je
  struktura bez `readValue` — nahrazuje ho `CMTimeMake(0, 1)`.
- **iOS přidává vstupy (`AVCaptureDeviceInput`) až při prvním nahrávání**, ne s konverzací:
  bez uděleného oprávnění vstup selže, nebo si o oprávnění systém řekne sám — a chat se otevírá
  mnohem častěji, než se nahrává.
- **Simulátor kameru nemá**, takže se tam kolečko nenabízí vůbec (`rememberVideoNoteCamera`
  vrátí `null`) a iOS je jen přeložené a slinkované, **na zařízení neověřené**.
- **Oprávnění ke kameře musí být v manifestu i s `uses-feature … camera required=false`**,
  jinak by z kamery udělalo povinný hardware a aplikace by zmizela z Play pro zařízení bez ní.
  Pozor při ověřování: APK sestavené PŘED úpravou manifestu oprávnění nemá a systém se na kameru
  vůbec nezeptá — výsledek pak vypadá jako odmítnuté oprávnění.
- **Zamčené kolečko jde zastavit a přehrát před odesláním** (■ v pruhu, `stopRecordingForPreview`
  → `VideoNotePreview`, `VideoNotePreviewBar`, kruh v `VideoNoteRecordingOverlay`). Místo kamery
  hraje v kruhu nahrané kolečko, a to **jako v bublině**: potichu ve smyčce, ťuknutí na kruh nebo
  na ▶ v kartě ho pustí od začátku se zvukem a s průběhem po obvodu, po dohrání zase potichu.
  Uživatel tak vidí přesně to, co protějšek dostane.
  - **Připravuje se hned po ■** (`prepareVideoNote`), ne až při odeslání: náhled přehrává hotový
    soubor. Mezistav (`note == null`) točí indikátor v kruhu i v kartě a odeslat v něm nejde —
    zmenšení na Androidu i ořez na iOS trvá vteřiny. Koš během dokončování soubory smaže, když
    doběhnou (porovnání instance mezistavu, jako u hlasovky).
  - **Stav přehrávání drží obrazovka** (`VideoNotePreviewPlayback`), ne ViewModel: čtou ho dvě
    místa (kruh s přehrávačem a karta s tlačítkem a časem) a přehrávač žije v kompozici.
  - **Po ■ je `RecordingControls.kind` pořád kolečko** (i bez běžícího nahrávání), jinak se odesílací
    tlačítko čtečce hlásilo jako „odeslat hlasovou zprávu".
  - **Odeslání i nabídka podržení jdou přes `sendRecording`**, takže naplánovat nebo poslat bez
    zvuku jde i zastavené kolečko. Koš a odchod z chatu smažou video i náhledový snímek.
  - **Ověřeno na emulátoru** (Pixel_10_Pro_XL, emulovaná kamera) v chatu s botem: zamknout, ■,
    tichá smyčka, zvuk s průběhem a časem (audio focus drží jen po dobu zvuku), návrat po dohrání,
    odeslání (bot dostal `video_note`, 480 px, 19 s) a koš (soubory pryč). iOS jen přeložené.
  - **Po přehrání jde nahrávat dál** (kamera na konci pruhu náhledu, `continueVideoNotePreview`)
    — totéž co u hlasovky, jen spojuje kamera (`VideoNoteCamera.join`) do nového souboru vedle
    nového úseku a vstupy maže až po úspěchu. Náhledový snímek starého kolečka jde pryč hned,
    nový se přečte z výsledku. Kolečko pod minutovým stropem (méně než vteřina místa) tlačítko
    nemá — dovětek by po zlomku vteřiny odešel sám.
    - **Android: Transformer s JEDNOU sekvencí dvou položek**, obě přes `Presentation` na 480 px.
      **Zvuk se musí vynutit do AAC** (`setAudioMimeType`): sekvenci Transformer zvukem vždycky
      překódovává a kodér volí podle vstupu — emulátor nahrává AMR-NB (8 kHz) a s kodérem AMR
      se export zasekl, hlídač ho po 25 s ukončil („Abort: no output sample written in the last
      25000 milliseconds", nahoře „Muxer error"). Zmenšení jednoho úseku (`shrinkIfNeeded`)
      zvuk jen přenáší, proto tam to vidět nebylo.
    - **iOS: `AVMutableComposition`** se stopou obrazu a zvuku a export do MP4. Obě kolečka už
      prošla čtvercovým exportem, takže `AVMutableVideoComposition` netřeba. Jen přeložené —
      simulátor kameru nemá.
    - **Ověřeno na emulátoru** v chatu s botem: 4 s + 4 s, náhled ukázal 0:08, výsledek AAC
      mono 7,9 s, bot dostal `video_note` (8 s, 480 px); koš během navazování smazal původní
      kolečko i rozpracovaný úsek. Po prvním (zaseknutém) pokusu zůstalo původní kolečko
      k odeslání — záchrana funguje.
- **Ověřeno na emulátoru** (Plume_Galerie_Fold, emulovaná přední kamera) v chatu s botem:
  přepnutí ťuknutím s nápovědou, dotazy na mikrofon a kameru, podržení s náhledem v kruhu,
  průběhem a zámkem, puštění (bot dostal `video_note`, 480 px), zrušení tahem doleva, zamčení
  a odeslání ťuknutím, minutový strop, hlasovka podržením, příliš krátký stisk, otočení během
  kolečka i hlasovky, pauza v nabídce odeslání (kolečko mělo 6 s, pět vteřin s otevřenou
  nabídkou se nezapočítalo). **Release build (R8)** nahrál hlasovku i kolečko se zmenšením bez
  pádu — CameraX i Media3 si keep pravidla nesou samy, do `proguard-rules.pro` nic nepřibylo.
  **Neověřeno**: přepnutí na zadní kameru během nahrávání, akce pro
  čtečku obrazovky, skutečný telefon a iOS.

### Přepis řeči

Hlasovka i kolečko mají vedle sebe malé tlačítko „Přepsat do textu"; přepis se ukáže pod
záznamem (u kolečka v kartě v barvě bubliny) a ťuknutím se schová. Doména `SpeechTranscript`
a `TranscribeOffer` (`core/telegram/SpeechRecognition.kt`, testy `TranscribeOfferTest`), UI
`items/Transcript.kt`.

- **Přepisuje server (`recognizeSpeech`) a výsledek NEVRACÍ** — přijde úpravou obsahu zprávy
  (`speechRecognitionResult` u `VoiceNote` i `VideoNote`): napřed `Pending` s částečným textem,
  pak text, nebo chyba. Jde tedy existující cestou `editedMessages` a ViewModel nic nedrží.
  Přepis zůstane ve zprávě i po zavření chatu.
- **I chyba přijde ve zprávě, ne z volání.** Účet bez Premium dostane od `recognizeSpeech` `Ok`
  a pak `SpeechRecognitionResultError` s `403 PREMIUM_ACCOUNT_REQUIRED` — ověřeno na emulátoru.
  Text chyby se uživateli neukazuje; `MSG_VOICE_TOO_LONG` a `PREMIUM_ACCOUNT_REQUIRED` mají
  vlastní větu a znovu se nezkoušejí, cokoli jiného jde zkusit znovu ťuknutím.
- **Kdy nabídnout, rozhoduje Premium a zkušební přepisy** (`UpdateSpeechRecognitionTrial`,
  chodí po startu jednou, proto ho drží eager `ChatRepository` jako emoji kostek). Bez
  zkušebních přepisů (`weeklyCount` 0) se tlačítko nenabízí; došlé přepisy a záznam delší než
  `maxMediaDuration` tlačítko nechají a ťuknutí místo přepisu vysvětlí proč, přímo pod
  záznamem. **Testovací účet má 0 z 0** — bez Premium tedy tlačítko správně nevidí; Telegram
  bezplatné přepisy tomuhle účtu nedává.
- **Ve skupině s dost boosty smí přepisovat každý** (`group_transcribe_level_min`), to zatím
  nepoznáme — tlačítko se tam bez Premium nenabídne.
- **Viditelnost přepisu je stav obrazovky** (`rememberSaveable` podle zprávy), výsledek stav
  zprávy. Přepis, který už ve zprávě je, je vidět hned.
- **Přepis je pod záznamem zalomený na jeho šířku** (`SameWidthStack`, vlastní `Layout`):
  dlouhý text nemá bublinu rozšířit.
- **Hotový přepis jde kopírovat a vybrat** (`copyableText`), **přeložit ne** — server
  překládá text zprávy (`translateMessageText`) a přepis jím není.
- **Ověřeno na emulátoru sondou**: vynucené nabídnutí (server vrátil Premium-chybu a její věta
  se ukázala u hlasovky i kolečka) a podstrčený hotový a rozpracovaný přepis (vzhled, schování).
  **Skutečný přepis ověřený NENÍ** — chce účet s Premium. Hlasovku i kolečko posílá testovací
  bot (`sendVoice` s m4a z `say -v Zuzana`, `sendVideoNote` se záznamem obrazovky emulátoru).

### Oprava přepisu modelem Telegramu

Pod hotovým přepisem (od serveru i z telefonu) je „Opravit pomocí AI": model Telegramu
(`fixRecognizedTextWithAi`, TDLib 1.8.70; `AiTextRepository.fixTranscript`) doplní diakritiku,
interpunkci a opraví chyby rozpoznání. Logika `ConversationPlayback.fixTranscript`, tlačítko
a štítek `TranscriptFixRow` v `items/Transcript.kt`, testy v `ConversationPlaybackTest`
a `LocalTranscriptsTest`.

- **Opravený přepis jde do `LocalTranscripts`** s `SpeechTranscript.Done.fixedByAi` (uloží se
  i příznak, `StoredTranscript.fixedByAi`, starší záznamy ho nemají → `false`). Přepis od
  serveru ve zprávě zůstává — měnit ho nejde — a opravený ho při kreslení přebije
  (`rememberTranscript`). Přežije odchod z chatu i restart (ověřeno `am force-stop`).
- **Opravený nese štítek „Opravila AI Telegramu"**: text už není doslova to, co rozpoznávač
  slyšel, a čtenář to má vědět. Opravený se znovu neopravuje.
- **Ne v tajném chatu** (TDLib to zakazuje — text odchází na server) a ne v kopii zprávy
  v nabídce (`InertItemScope`, akce kopie nikam nevedou). Jen na ťuknutí.
- **Bez Premium funguje taky**, jen omezený počet krát: pak `AICOMPOSE_FLOOD_PREMIUM` a hláška
  o Premium (`userMessage`, tatáž jako u úprav textu). Ověřeno na testovacím účtu bez Premium
  (669883193): oprava prošla.
- **Ověřeno na emulátoru (Pixel 10 Pro Fold)** sondou: hlasovka od testovacího bota
  (`say -v Zuzana`, `sendVoice`), přepis podstrčený v `VoiceNote.toMedia` (server účtu bez Premium
  nepřepíše), ťuknutí → indikátor → „Ahoj, posílám ti hlasovku na zkoušku. Sejdeme se zítra
  v deset u hlavního nádraží a pak půjdeme na oběd." z textu bez diakritiky a interpunkce;
  po restartu zůstal. **Neověřeno**: kolečko (stejná cesta přes `rememberTranscript`), přepis
  z telefonu, vyčerpání bezplatných oprav, iOS.

### Přepis v telefonu

Bez Premium (a bez zkušebních přepisů) přepíše hlasovku nebo kolečko **model v telefonu** —
Gemma 4 se zvukovým vstupem (`OnDeviceAi.transcribe`, `LiteRtOnDeviceAi`). Tlačítko je totéž
„Přepsat do textu", nabídka `TranscribeOffer.OnDevice` (testy `TranscribeOfferTest`).

- **Server má přednost**: přepisuje líp a rychleji. Telefon jen tam, kde server odmítne
  (Premium chybí, zkušební přepisy došly nebo žádné nejsou), se zapnutou AI v zařízení
  a připraveným modelem, a jen do 5 minut záznamu (`MAX_ON_DEVICE_SECONDS`).
- **Gemma má přednost, systém je záloha.** Gemma 4 E2B/E4B zvuk umí (katalog Gallery
  `llmSupportAudio`, úloha `llm_ask_audio`) a přepisuje i interpunkci. Gemini Nano přes ML Kit
  zvuk nebere (`canTranscribe` = `false`), takže telefon bez Gemmy přepíše systémem
  (`SpeechToText`, Android `SystemSpeechToText`) — i bez zapnuté AI v zařízení: není to jazykový
  model, nic se nestahuje a zvuk telefon neopouští (stejně jako text z fotky).
- **Přepis v telefonu je samostatná třída `OnDeviceTranscription`** (Koin `single`), ne kód
  v `ConversationPlayback`: používá ji i přepis na žádost hodinek (`WatchTranscriptionService`,
  `docs/poznatky/wear-os.md`, „Přepis hlasovky"). Hotový přepis vrátí hned, rozpracovaný dočká.
  `SpeechToText`, `SystemSpeechToText` a `AudioClips` jsou kvůli hodinkám v `:client:core`.
- **Systémový přepis: `SpeechRecognizer.createOnDeviceSpeechRecognizer`** se zvukem z roury
  (`EXTRA_AUDIO_SOURCE`, PCM 16 kHz mono z `AudioClips.pcm16k`) a segmentovanou relací
  (`EXTRA_SEGMENTED_SESSION` = zdroj zvuku), aby nepřestal u první pauzy. Obojí i dotaz na
  jazyky (`checkRecognitionSupport` → `installedOnDeviceLanguages`) je až od **Androidu 13**;
  nabízí se jen NAINSTALOVANÝ jazyk aplikace — kvůli přepisu se nic nestahuje. Rozpoznávač se
  smí volat jen z hlavního vlákna (`flowOn(Main)`).
- **Na emulátoru systémový přepis NEJDE**: obraz API 37 má službu
  `AiAiSpeechRecognitionService` (Android System Intelligence), ale
  `isOnDeviceRecognitionAvailable` vrací `false`. Ověřeno jen, že se bez podpory přepis
  nenabídne a nic nespadne, a že přepis Gemmou po změně běží dál. **Na skutečném telefonu
  bez Gemmy neověřené** (roura, segmenty, čeština).
- **Jazyk řeči podle chatu** (`getSpeechRecognitionLanguages`, TDLib 1.8.70;
  `ConversationRepository.speechLanguages`, testy v `OnDeviceTranscriptionTest`): server vrací
  1–3 IETF tagy („en-US") nejpravděpodobnějších jazyků hlasovek v chatu. Gemma dostane do
  promptu první z nich (celý tag), systémový rozpoznávač první, který má telefon NAINSTALOVANÝ
  (primární subtag, „en-US" → „en"), jinak jazyk aplikace. Česká aplikace s anglicky mluvícím
  kamarádem tak nepřepisuje angličtinu jako češtinu. Hodinky jazyky nezjišťují (přepis na jejich
  žádost jde jazykem aplikace).
  - **Účtu bez Premium server metodu odmítá — a pomalu.** Sondou na emulátoru (Notifikátor,
    chat Pixel 7 Pro i `chat_id = 0`) vrátilo každé volání „Too Many Requests: retry after 32",
    pokaždé stejné číslo (i po 100 s) a pokaždé až po **~31,6 s**. Nejde tedy o skutečný limit,
    na který by stačilo počkat. Proto se na jazyky čeká nejvýš 3 s (`LANGUAGES_TIMEOUT`), dotaz
    běží souběžně se stažením souboru a po první chybě nebo vypršení se v procesu už neptá
    (`languagesUnavailable`) — jinak by každý přepis stál půl minuty. Úspěšná odpověď se pamatuje
    po chatech.
  - **Skutečnou odpověď (jazyky) jsme neviděli** — chce nejspíš účet s Premium. Formát tagů je
    z dokumentace (`td_api.tl`), převod na primární subtag snese i „pt_BR" a velká písmena.
- **Zvuk modelu jako v Gallery**: WAV 16 kHz mono 16 bit, kusy po 30 s (`AudioClips`), každý kus
  vlastní konverzací, text se skládá za sebe. Dekóduje systém (`MediaExtractor` + `MediaCodec`):
  hlasovka OGG/Opus, kolečko MP4/AAC; převzorkování lineárně, kanály průměrem.
- **Engine musí mít zvukový backend** (`audioBackend = Backend.CPU()`, „must be CPU" i v Gallery).
  Načítá se se zvukem až při prvním přepisu; pak poslouží i textovým funkcím, aby se engine
  nepřenačítal. Při načtení si LiteRT-LM zapíše vlastní keš zvukové části do `cacheDir`.
- **Přepis nejde do zprávy** (na serveru ho měnit nejde), ale do `LocalTranscripts` — jeden na
  proces, takže odchod z chatu přežije. **Hotový se ukládá** (`AppSettings.storedTranscripts`,
  po účtech jako záložky, nejvýš 300 nejnovějších, testy `LocalTranscriptsTest`) a přežije
  i restart; rozpracovaný a nepovedený zůstávají jen v paměti. Hotový jde do paměti i do
  úložiště zároveň — zápis do DataStore je asynchronní a jinak by přepis na okamžik zmizel.
  Ověřeno na emulátoru: přepis, `am force-stop`, nový start → přepis u hlasovky hned vidět.
  Pro obrazovku jde spolu s Premium
  a zkušebními přepisy v jednom toku (`transcribeContext`) — `ConversationScreen` je v dexu na
  hraně a dvě `collectAsState` se tak změnila v jedno.
- **Běží v `appScope`**, ne ve `viewModelScope`: odchod z chatu přepis nezruší.
- **Kde přepis nejde, tlačítko zůstane a řekne proč** (`TranscribeOffer.Unavailable(fix)`,
  `TooLongOnDevice`; `OnDeviceTranscription.check`). Dřív bez Premium, bez zkušebních přepisů
  a bez přepisu v telefonu tlačítko zmizelo — a uživatel se zapnutou **Gemini Nano** (pro
  shrnutí a návrhy odpovědí funguje) nepoznal, že zvuk přepíše jen Gemma: ML Kit zvuk nebere
  a systémový rozpoznávač neumí offline češtinu. Rada (`OnDeviceFix`) jde po pořadí: napřed
  **jazyk pro systémový rozpoznávač** (desítky MB), pak Gemma (gigabajty) — AI vypnutá →
  zapnout, zvolená Gemini Nano → přepnout na Gemmu, Gemma nestažená → stáhnout. Kde nejde ani
  jedno (iOS, desktop, slabý telefon bez offline jazyka), zbývá věta o Premium.
  - **Jazyk pro rozpoznávač stáhne tlačítko přímo v bublině** („Stáhnout češtinu",
    `MessageAction.DownloadSpeechLanguage` → `ConversationPlayback.downloadSpeechLanguage`).
    Stav jazyka bere `SpeechToText.language` z `checkRecognitionSupport`: nainstalovaný /
    podporovaný (`supportedOnDeviceLanguages`) / stahuje se (`pendingOnDeviceLanguages`) /
    žádný. Stahuje systém (`SpeechRecognizer.triggerModelDownload`, Android 13+) a může se
    zeptat uživatele. **Od Androidu 14 se ozve, jak to dopadlo** (`ModelDownloadListener`:
    hotovo → zpráva se rovnou přepíše; naplánováno → bublina říká „stahuje se, ťukni znovu");
    na 13 jen stažení spustí. Rozpoznávač se drží, dokud systém neodpoví, se zničeným by
    odpověď nepřišla. Než systém stažení ohlásí v `pendingOnDeviceLanguages`, ukazuje bublina
    „stahuje se" podle vlastní žádosti (`speechDownloading`), ať tlačítko nejde ťuknout dvakrát.
    **Neověřené na zařízení**: emulátor rozpoznávání v zařízení nemá (API 37 Fold;
    Android 14 s Play má `com.google.android.as`, ale je odhlášený) a telefony nebyly připojené.
    Testy výběru rady: `OnDeviceTranscriptionTest`.
  - **Ťuknutí na nedostupný přepis stav ověří znovu** (`onDeviceRecheck` v `ConversationPlayback`)
    a když už telefon přepíše, rovnou přepisuje. Stažení Gemmy nastavení nemění, takže by
    otevřená konverzace jinak dál radila „stáhni Gemmu". Ověřené jen vypnutí a zapnutí AI (to
    tok přepočítá sám); cesta přes stažení modelu neověřená.
  - Ověřeno na emulátoru (Fold s Gemmou 4 E2B, kolečko v Notifikátoru): s vypnutou AI rada
    „zapni ji v Nastavení → AI v zařízení", po zapnutí přepis Gemmou. Rady pro Gemini Nano
    a nestaženou Gemmu jen testem (`TranscribeOfferTest`) — emulátor Gemini Nano nemá.
- **Ověřeno na emulátoru s Gemmou 4 E2B na CPU** (Fold s 8 GB RAM): hlasovka od testovacího bota
  (`say -v Zuzana`, m4a, 7,5 s) přepsaná za 11 s včetně načtení zvukové části —
  „Ahoj, posílám ti hlasovku na zkoušku. Seideme se zítra v 10. hlavního nádraží a pak pujdeme
  na Obchod." (originál „…Sejdeme se zítra v deset u hlavního nádraží a pak půjdeme na oběd.").
  Smysl sedí, drobnosti ne — syntetický hlas a nejmenší model. Přepis zůstal po odchodu
  z chatu a návratu. **Neověřeno**: kolečko, skutečný lidský hlas, OGG/Opus z Telegramu (bot
  poslal m4a), Gemma na GPU telefonu.

### GIFy a samolepky z klávesnice

GIF vybraný v Gboardu **odchází hned** jako animace (`InputMessageAnimation`), jako samolepka
z výběru; statický obrázek a samolepka z klávesnice čekají nad polem jako fotka z výběru
(`KeyboardContentReceiver` v `core/ui`, `ConversationViewModel.sendAnimation`).

- **Klávesnice nabízí GIFy jen poli, které řekne, že je přijme** (`EditorInfo.contentMimeTypes`).
  Bez toho Gboard hlásí „animované GIFy nejsou podporované" — a nic z toho není chyba, jen
  chybějící deklarace.
- **`Modifier.contentReceiver` z Compose tu NEŠEL.** Funguje jen s `BasicTextField` nad
  `TextFieldState` a pole tehdy stálo na `TextFieldValue`. Od listopadu 2026 je pole na
  `TextFieldState` (`docs/poznatky/konverzace-psani.md`), přechod na `contentReceiver` ale
  udělaný není (`docs/roadmap-konverzace.md`). Android proto dodnes obaluje
  vstupní spojení přes `InterceptPlatformTextInput`: typy se do `EditorInfo` doplní až PO
  původním `createInputConnection` (ten ho vyplňuje a přepsal by je), `commitContent` převezme
  `InputConnectionCompat.createWrapper`.
- **Obal stojí kolem pole vždycky**, i když chat nic nepřijme (pak jen propouští). Větev
  „bez obalu" by pole při přepnutí do úpravy složila znovu a vzala mu fokus.
- **Nabízí se jen to, co chat přijme**: GIF podle práva na samolepky (`canSendOtherMessages`),
  obrázek podle práva na fotky; při úpravě zprávy nic, jako u sponky. Pojistka je i ve ViewModelu.
- **Obsah se kopíruje HNED a oprávnění se pak vrací** (`requestPermission` /
  `releasePermission`). Oprávnění k URI od klávesnice je dočasné, stejně jako u sdílení.
- **Přípona souboru se doplňuje podle typu** (`prepareAnimation`) — jméno od klávesnice bývá
  bez ní a TDLib podle ní pozná, co nahrává. GIF se nepřevádí, na MP4 ho převede server.
- **Průhledný obrázek se před JPEG skládá na bílou** (`opaque()` v `preparePhoto`). JPEG alfu
  nemá a průhledné pixely z něj vyšly černé — samolepka z Gboardu odcházela na černém čtverci.
  Týkalo se to i PNG z výběru příloh.
- **iOS klávesnice GIFy do pole nevkládají** (`commitContent` tam nemá obdobu) — GIF klávesnice
  i samolepky jdou přes SCHRÁNKU. Na iOS proto `KeyboardContentReceiver` dělá jen vložení ze
  schránky (viz níž).
- **Obrázek a GIF ze schránky vkládá vlastní položka kontextové nabídky pole** („Vložit GIF" /
  „Vložit obrázek", `appendTextContextMenuComponents`). Systémové „Vložit" v poli umí jen text
  a s obrázkem ve schránce se ani neukáže. Položka je jen tehdy, když schránka nese typ, který chat
  přijme; rozhoduje `primaryClipDescription`, který se čte při otevření nabídky — popis systém
  jako čtení schránky nehlásí, obsah (`primaryClip`) se bere až po ťuknutí. Dál stejná cesta
  jako obsah z klávesnice (`prepare`): GIF odchází hned, obrázek čeká nad polem.
- **Funguje to jen s NOVOU kontextovou nabídkou** (`ComposeFoundationFlags.isNewContextMenuEnabled`).
  Staré `TextToolbar` vlastní položky nebere. **Na Androidu je v 1.12 výchozí, na iOS NE**
  (`isNewContextMenuInitiallyEnabled = false` ve skiko) — zapíná se v `MainViewController`,
  dřív než se cokoli složí. Nabídku na iOS kreslí dál systém (`UIEditMenuInteraction`), vlastní
  položky jdou do ní jako nativní akce (`CMPEditMenuCustomAction`); systémové „Vložit" textu
  funguje dál (ověřeno na poli s číslem při přihlášení).
- **iOS: typ ve schránce se zjišťuje `containsPasteboardTypes`**, které systém nehlásí jako
  čtení. Data (`dataForPasteboardType`) až po ťuknutí — a protože to není systémové „Vložit",
  iOS se zeptá „Povolit vložení?". Obejít to jde jen `UIPasteControl` (tlačítko kreslí systém).
  Typy jsou UTI: `com.compuserve.gif`, `public.mpeg-4`, `public.png`/`jpeg`/`heic`,
  `org.webmproject.webp`. GIF má přednost — z téže položky by obrázek byl jen první snímek.
- **Na simulátoru se to ověří bez podstrkávání**: GIF do schránky Macu (`osascript -e 'set the
  clipboard to (read (POSIX file "…/x.gif") as «class GIFf»)'`), pak `xcrun simctl pbsync host
  <zařízení>`. Dotaz „Povolit vložení?" se ukáže s původem „CoreSimulatorBridge". Ověřeno:
  „Paste GIF" v nabídce, po povolení GIF odešel a hraje.
- **Bez dotazu „Povolit vložení?" vkládá jen `UIPasteControl`** — systémové tlačítko
  (`ClipboardPasteSuggestion`). Když má pole fokus a schránka nese GIF / obrázek, nad polem se
  ukáže pruh „GIF ve schránce" s tímto tlačítkem. Položka v kontextové nabídce zůstává, ale ptá se.
  - **Interop view musí být `placedAsOverlay = true`.** Výchozí interop leží POD plátnem Metalu
    a prosvítá průhledným otvorem; iOS pak tlačítko považuje za zakryté, ťuknutí neprojde
    ověřením a dotaz na povolení přijde stejně. Nic se nehlásí — pozná se to jen podle dotazu.
    Průhledné pozadí (`clearColor`) k tomu, jinak má kapsle bílé rohy.
  - **`intrinsicContentSize` u `UIPasteControl` rozměr NEHLÁSÍ** (−1), Compose mu dal nulovou
    plochu a tlačítko nebylo vidět. Měří se `systemLayoutSizeFittingSize`, s minimem.
  - **Cíl je `UIResponder` s `pasteConfiguration`** (přijímané UTI) a `pasteItemProviders`;
    data z `NSItemProvider.loadDataRepresentation` chodí na vlákně na pozadí.
  - **Vložený obsah se podruhé nenabízí**, pamatuje se `changeCount` schránky pro celý proces.
    Při vložení se čte ŽIVÝ `changeCount` — mění se i bez notifikace (jiná aplikace, na
    simulátoru synchronizace se schránkou Macu), a s číslem z doby zobrazení pruh zůstal viset.
  - Android návrh nekreslí — tam se na vložení nikdo neptá.
- **`preparePhotoData` na iOS skládá na bílou** (`opaque = true` + `UIRectFill`), ze stejného
  důvodu jako `opaque()` na Androidu.
- **Obrázek do schránky emulátoru z `adb` nedostaneš** — `cmd clipboard` neexistuje a Chrome
  i Fotky chtějí nejdřív projít úvodním souhlasem. Ověřuje se podstrčením: dočasně v debug buildu
  `setPrimaryClip(ClipData.newUri(…))` s GIFem v `cache/shared` (vydává ho provider `…documents`;
  soubor se tam dostane `adb push` do `/data/local/tmp` a `run-as … cp`). Pozor: po zápisu ukáže
  Android vlevo dole náhled schránky a dlouhý stisk v tom místě otevře systémové sdílení, ne pole.

### Video

Video je vlastní typ přílohy (`MessageMedia.Video`: soubor, náhled, rozměry, délka). V bublině
a v albu je náhled s tlačítkem přehrávání a délkou; přehrává se v prohlížeči, listuje se fotkami
i videi spolu (`SearchMessagesFilterPhotoAndVideo`).

- **Přehrává se až v prohlížeči na celé obrazovce, ne v bublině ani v galerii.** Video v seznamu
  by se pralo se scrollem a swipem na odpověď a každá viditelná bublina by držela dekodér.
  V galerii je náhled s tlačítkem přehrání; ťuknutí přepne na celou obrazovku a teprve tam se
  video stahuje a hraje. Návrat do galerie ho pozastaví.
- **Skládačka na stole (napůl otevřená, pant vodorovně): video nad pantem, ovládání pod ním**
  (`rememberTabletopHinge` v `core/adaptive/Tabletop.kt`, `MediaPageLayout.tabletopSplit`,
  `tabletopCardFrame`). Jen na celé obrazovce; galerie a obraz v obraze zůstávají, jak byly.
  - **Pant se bere z `windowPosture` material3 adaptive** (`isTabletop`, `allHorizontalHingeBounds`),
    ne z `mediaQuery`: ten řekne jen „je napůl otevřená", ne kde pant je. Desktop a iOS polohu nemají,
    takže tam se nic nemění.
  - **Meze pantu jsou v souřadnicích okna**, stránka si svou polohu v okně zapisuje v `onPlaced`
    PŘED posunem tahem (`offset` při zavírání) — jinak by se karta při tahu dolů posouvala s pantem.
  - **Ovládání leží uprostřed spodní půlky bez přechodu do tmava** — přechod tam byl kvůli
    bílému posuvníku přes světlý záběr, pod pantem je černo.
  - **Na vnitřním displeji Pixel Foldu na výšku je pant SVISLE** — napůl otevřený je pak „kniha",
    ne stůl, a rozvržení se správně nemění. Na stole je až po otočení o 90° (na emulátoru
    `settings put system accelerometer_rotation 0` a `user_rotation 1`; po testu vrátit `1` a `0`).
  - **Ověřeno na emulátoru `Plume_Galerie_Fold`** (Android 17, video od Notifikátoru):
    `adb emu posture 2` + otočení → video v horní půlce, posuvník a tlačítka uprostřed spodní;
    `posture 3` → zpět přes celou obrazovku s ovládáním dole. Snímek vnitřního displeje chce
    `screencap -d <id>` z `dumpsys SurfaceFlinger --display-id`. K tomu testy `MediaPageLayoutTest`.
- **Ťuknutí na celé obrazovce u videa napřed ukáže schované ovládání**, teprve ťuknutí
  s ovládáním na očích vede do galerie. Jinak by se u hrajícího videa k posuvníku nedalo dostat.
- **Video se streamuje z rozestavěného souboru** (Android; `StreamingSource`,
  `PartialFileDataSource` — od 27. 11. 2026 v `:client:core` (`core/video`), aby je mohla
  použít i televize, viz `docs/poznatky/android-tv.md`, „Video"). ExoPlayer dostane vlastní `DataSource`, který čte soubor TDLib
  a místo konce vstupu POČKÁ, až data dorazí — `FileDataSource` by na konci rozestavěného
  souboru ohlásil konec a přehrávání by po pár vteřinách skončilo. Stahovat začne až vybraná
  stránka; soused složený dopředu ne.
- **Bez přesouvání stahování by to nefungovalo.** Přehrávač si hned na začátku řekne o `moov`
  atom, a ten u většiny videí leží na KONCI souboru; TDLib přitom stahuje od začátku, takže by
  se na něj čekalo marně. `StreamingSource.requestFrom` proto volá `downloadFile` s offsetem.
- **Přesouvat jen tam, kam se nestahuje** (`downloadHeadsTo` v `core/video/VideoStreaming.kt`,
  na všech třech platformách). Přehrávač čte rychleji, než data chodí, takže čtení pořád dohání
  konec staženého úseku. Android tam pokaždé zavolal `downloadFile` s offsetem, kam TDLib stejně
  stahoval: v logu desítky řádků „Stahování souboru … se přesouvá na …" za vteřinu, po krocích
  stovek KB (změřeno na 348MB MP4). Konec úseku a místo těsně za ním proto žádost nespustí;
  desktop a iOS tu podmínku měly odjakživa, jen každý vlastní kopií.
  Ověřeno na emulátoru `Plume_Galerie_Fold` na téže 348MB MP4 (index na konci, smazaná
  lokální kopie): přesun na index, na pamatovanou pozici a po „přehrát znovu" jednou na
  začátek — tři řádky za celé přehrání místo desítek za vteřinu; video dohrálo do konce.
- **`downloadedPrefixSize` se počítá od `downloadOffset`, ne od začátku souboru.** Po skoku na
  konec je dostupný úsek `downloadOffset ..< downloadOffset + prefix` — prvních N bajtů
  dostupných NENÍ, i když se předtím stáhly (testy `FileStateTest`). Kdo to plete, čte díry.
- **`supportsStreaming` od serveru říká, co tvrdí odesílatel, ne kde index doopravdy je.**
  Ověřeno: video poslané botem s `supports_streaming=true` mělo `moov` na konci. Nedá se z něj
  tedy usuzovat, že skok nebude potřeba — a ani to, že bez něj streamovat nejde (viz další bod).
- **Video bez příznaku `supportsStreaming` se streamuje taky, je-li to MP4 / MOV**
  (`streamOriginalVideo` v `core/video/VideoStreaming.kt`, podle `MessageMedia.Video.mimeType`).
  Dřív se původní soubor bez příznaku stahoval celý a teprve pak hrál — na Androidu, iOS
  i desktopu; 62minutové video (384 MB) poslané z Plume na Androidu (tehdy vždy bez příznaku)
  tak čekalo na stažení celé. Přehrávače přitom MP4 z rozestavěného souboru umí i s indexem
  na konci (`requestFrom`, viz výš), takže příznak o tom, JESTLI streamovat jde, nerozhoduje.
  - **Návrat k čekání na celý soubor**: ohlásí-li přehrávač chybu u streamu dřív, než video
    poprvé hrálo (`VideoLoadController`, `streamFailedKey`), stránka se vrátí do stavu „stahuje se"
    (náhled a průběh stahování uprostřed) a načte hotový soubor, jakmile je; hraje od místa,
    kde stream skončil. Jednou na zdroj — selže-li i hotový soubor, je to chyba jako dřív.
    **Chyba po rozběhnutí zůstává chybou** s tlačítkem přehrát: bývá to výpadek sítě (čtení se
    po 30 s bez dat vzdá) a přehrát zkusí stream znovu, kdežto čekání na celé hodinové video
    by trvalo.
  - **Rizika, která zůstávají:** (1) špatně prokládané MP4 (zvuk daleko od obrazu, viz „Některé
    původní soubory se streamují špatně") se rozbíhá dlouho, protože TDLib přeskakuje mezi
    dvěma místy — totéž se dřív stávalo s příznakem a čekání na celý soubor by trvalo ještě
    déle. (2) Stream, který se jen vleče (data chodí, ale pomalu), chybou nekončí, takže se
    k čekání na celý soubor nevrátí; točí se průběh bez procent. (3) Jiné kontejnery (WebM,
    MKV, AVI) se bez příznaku dál stahují celé — rozestavěný soubor se na nich neověřoval.
    (4) Mime typ určuje odesílatel (TDLib podle přípony); MP4 s jinou příponou nebo jiný
    formát s příponou `.mp4` dopadne podle návratu výš.
  - **Video poslané jako soubor** (desktop tak posílá každé video) se v prohlížeči otevírá přes
    `asViewerMedia` a nese mime typ dokumentu, takže MP4 se streamuje taky.
  - **Příběhy a animovaná profilovka mime typ nenesou** (prázdný) a nestreamují se — jsou krátké.
  - **Ověřeno** na testovacím MP4 (4 min, 348 MB, `ffmpeg` bez `+faststart`, tedy `moov` na
    konci, a s ním varianta s `+faststart`; každá s připojeným boxem `free` s náhodnými bajty).
    Emulátor `Plume_Galerie_Fold` (Android 17): zpráva bez příznaku, lokální kopie smazaná →
    stahování skočilo na `moov` (offset 364 919 757), pak na začátek a video hrálo za ~3 s se
    staženými jednotkami MB. Návrat k celému souboru sondou (`PartialFileDataSource.open` vždy
    hodil `IOException`): v logu jednou „stream se nerozběhl", náhled s průběhem stahování místo
    chyby, po stažení hraje z hotového souboru. Ladicí desktop: totéž MP4 poslané jako soubor,
    stahování skočilo na `moov` a hrálo do 3 s. **iOS ověřený NENÍ** (jen přeložený kód je
    společný).
- **Odesílání z Androidu posílá `supportsStreaming` podle stavby souboru**
  (`indexBeforeData` v `AttachmentPicker.android.kt`, `mp4IndexBeforeData` v `core/video`,
  testy `VideoStreamingTest`): projdou se hlavičky boxů nejvyšší úrovně (8 nebo 16 bajtů na
  box, i u gigabajtového videa pár čtení) a příznak jde jen s `moov` před `mdat`. Dřív vždy
  `false`. Video z foťáku má `moov` na konci (data se píšou za záznamu, index až po něm), takže
  příznak nedostane — a stejně se streamuje díky bodu výš. Soubor se nepřebaluje: přesunout
  index na začátek znamená přepsat celý soubor (na iOS to dělá `AVAssetExportSession`).
  Ověřeno na emulátoru: z `moov` na konci odešlo `supportsStreaming=false`, z `+faststart`
  `true` (přečteno ze zprávy, kterou vrátil server).
- **Čekání na data blokuje vlákno ExoPlayeru, a tak to má být** — je to jeho vlastní vlákno pro
  načítání. Po 30 s bez nových dat se čtení vzdá: stahování mohlo spadnout a věčné čekání by
  vypadalo jako zamrzlý přehrávač.
- **Dostažený soubor TDLib PŘESUNE** z `files/tdlib-files/temp/<n>` na konečnou cestu
  (`videos/…`) a `FileState.Downloading` vystřídá `Ready` — bez `downloaded`. Zdroj streamu proto
  bere cestu jako FUNKCI (`StreamingSource.path`) a načítání mu po dokončení podá konečnou
  cestu a celý soubor jako stažený; přehrávač se nepřenačítá. Dokud si zdroj držel dočasnou
  cestu, šlo video přehrát jen jednou: přehrání od začátku (i skok) soubor OTEVÍRÁ ZNOVU
  a skončilo `ExoPlaybackException: Source error` / `FileNotFoundException … temp/70: ENOENT`.
  Hrající video přesun nepozná — už otevřený soubor přejmenování přežije. Ověřeno dočasným
  logem v `PartialFileDataSource.open`: první přehrání čte `temp/175`, opakované
  `videos/out2.mp4`.
- **Chyba přehrávače se čte jako stav** (`VideoPlayer.isFailed`: `playerError`, na iOS
  `AVPlayerItemStatusFailed`). Bez ní zůstalo optimistické `playing = true` z tlačítka a UI
  tvrdilo, že hraje. Po chybě je vidět tlačítko přehrát s hláškou a `play()` přehrávač
  připraví znovu (`prepare()` pokračuje z místa chyby). Ověřeno sondou s neexistující cestou.
- **Streamovací cestu ověří jen video, které TDLib ještě NEMÁ**: stažené jde přes `load(path)`
  a chyba se neukáže. Každý pokus proto chce nový soubor — k MP4 stačí připojit box `free`
  s náhodnými bajty (jinak TDLib soubory se stejným obsahem sloučí).
- **iOS streamuje přes `AVAssetResourceLoaderDelegate`** (`StreamingResourceLoader`, nad týmž
  `StreamingSource`): AVPlayer dostane URL s vlastním schématem (`plume-stream://`), které sám
  neotevře, a o data si říká po rozsazích bajtů. **Přepočítané kvality jako HLS přes místní HTTP
  server** (`HlsServer`). Viz „Streamování na iOS" a „HLS na iOS".
- **Streamování na iOS** (`StreamingResourceLoader` v `iosMain/core/video`):
  - **Každý požadavek se obslouží na vlastním vlákně** (globální fronta GCD), čekání na data
    blokuje. Na frontě delegáta by zablokovalo i rušení ostatních požadavků — AVPlayer jich
    posílá víc najednou: hned po startu dva bajty s `contentInformationRequest`, pak „od 0 do
    konce" a zároveň konec souboru.
  - **Přesun stahování nestačí jednou** jako na Androidu: souběžné požadavky (začátek a konec)
    si TDLib přetahují, protože stahuje jen od jednoho místa. Kdo čeká a stahování jde jinam, řekne
    si o něj znovu po vteřině; kdo leží těsně za staženým úsekem, jen čeká.
  - **Data po kusech po 256 kB**: požadavek bývá „až do konce" a AVPlayer ho zruší, jakmile má
    dost; mezi kusy se kontroluje `isCancelled`. Opuštěný zdroj (jiná kvalita, jiné video)
    pustí čekající vlákna (`released`).
  - **`AVAssetResourceLoader` drží delegáta SLABĚ** — silnou referenci má `VideoPlayer`.
  - **Delegát nesmí nic chtít po hlavním vlákně a hlavní vlákno nesmí sahat na blokující API
    AVFoundation.** Stažený úsek se do zdroje zapisuje z kompozice (hlavní vlákno). Dočasný
    ladicí log četl `AVAsset.duration` — to je BLOKUJÍCÍ (synchronně načte klíč „duration", tedy
    čeká na data od delegáta) — a hlavní vlákno viselo 18 s: delegát čekal na úsek, který se
    zapisuje z hlavního vlákna, a to čekalo na delegáta. TDLib přitom měl staženo 169 MB.
    Na `AVPlayerItem.duration`, `currentTime` a `rate` blokující nejsou.
  - **Vlastní schéma jen pro progresivní MP4 (původní soubory)**, přepočítané kvality jdou přes
    HLS (viz „HLS na iOS"). Přepočítané kvality Telegramu jsou
    fragmentované MP4 (`moov` s `mvex`/`mehd`, `mvhd`/`tkhd`/`mdhd` s délkou 0, `sidx`, stovky
    dvojic `moof`/`mdat`) a AVPlayer přes vlastní zdroj `mehd` nečte: délku skládá z přečtených
    fragmentů (hodinové video hlásilo 0:45 a rostla, jak hrálo) a skok posuvníkem za ně skončil
    `AVPlayerItemDidPlayToEndTime` v 0:35. Hotový soubor přes `file://` hlásí správně (1:00:27).
    **Zkoušeno a NEPOUŽITO:** při čtení přepsat nulové délky v hlavičce hodnotou z `mehd`. Jen
    `mvhd` nepomohlo vůbec (pořád 25 s); s `tkhd` a `mdhd` hlásil AVPlayer 1:24:12 místo
    1:22:12 — vypadá to, že k délce z hlavičky PŘIČÍTÁ přečtené fragmenty — a skok se ověřit
    nepodařilo. Pořádná cesta je HLS (`AlternativeVideo.hlsFile`) — segmenty HLS ale AVPlayer
    přes vlastní schéma nebere, proto místní HTTP server.
  - **Dohrání se na iOS pozná z `AVPlayerItemDidPlayToEndTime`**, ne z pozice u délky: délku
    AVPlayer u streamu zná až z indexu, který dorazí později, a pozastavení u dočasného „konce"
    by vypadalo jako dohrání — `play()` by pak skočil na začátek.
  - **Ověřeno v simulátoru** (iPhone 17, iOS 26.5, kanál s hodinovými videi): nestažený původní
    soubor (387 MB, `moov` na konci) se rozběhl do pár vteřin; jiný původní (248 MB) hrál
    z rozestavěného souboru a AVPlayer si bral data po ~2 MB podle potřeby; 891MB video, které
    má i přepočítanou 720p, na Wi-Fi zůstalo u původního souboru a hrálo do 4 s (tehdy ještě
    bez HLS). **Skok posuvníkem do nestažené části původního souboru ověřený NENÍ** (tah po
    posuvníku přes `touch_path` simulátor nepředal — **ťuknutí na posuvník ale skočí**, tak se
    ověřoval skok u HLS) a na skutečném iPhonu se to nezkoušelo.
  - **Kermit na iOS jde do systémového logu až od Info**; `logger.d` v `log show` není vidět.
    Ladí se `xcrun simctl spawn <udid> log show --last 1m --info --style json --predicate
    'process == "Plume"'` a výběrem záznamů bez `subsystem`.
  - **Síť simulátoru stáhne 400 MB za minutu**, takže streamovací okno je krátké a každý pokus
    chce video, které aplikace ještě nemá (nová instalace nebo jiné video). **Stažené video jde
    „odstáhnout" smazáním souboru** z kontejneru aplikace (`xcrun simctl get_app_container
    booted eu.tintera.plume data`, pak `Library/Application Support/tdlib-files/videos/…`
    a seznam v `documents/mtproto <id>`) při ukončené aplikaci: TDLib chybějící soubor pozná
    a stáhne ho znovu, přihlášení zůstane.
- **HLS na iOS** (`HlsServer` v `iosMain/core/video`, přepis seznamu `rewriteHlsPlaylist`
  v `commonMain`, testy `HlsPlaylistTest`): přepočítanou kvalitu (fragmentované MP4) AVPlayer
  přehraje se správnou délkou a skokem jen jako HLS.
  - **Seznam (`alternativeVideo.hlsFile`) je HLS v6 s rozsahy bajtů do souboru kvality**:
    `#EXT-X-MAP:URI="mtproto:<id>",BYTERANGE="1280@0"` (init) a pak segmenty po ~5 s
    (`#EXTINF`, `#EXT-X-BYTERANGE:<délka>@<offset>`, řádek `mtproto:<id>`), na konci
    `#EXT-X-ENDLIST`. `<id>` je id dokumentu na serveru, ne `fileId` z TDLib; seznam jedné
    kvality odkazuje jen na svůj soubor. Hodinové video má seznam ~60 kB. Před servírováním se
    `mtproto:<id>` přepíše na `video.mp4` (relativně k adrese seznamu) — **seznam s víc soubory
    se nepoužije**.
  - **Oficiální klient pro iOS to dělá stejně** (`SharedHLSServer` v `TelegramVoip`
    `WrappedMediaStreamingContext.swift`: `NWListener` na localhostu, `mtproto:<id>` →
    `partfile<id>.mp4`), jen přehrává přes hls.js ve WebView. Nativní AVPlayer HLS z místního
    serveru přehraje taky (`FigStreamPlayer` v logu).
  - **Segmenty HLS přes vlastní schéma AVPlayer nebere**, proto skutečné HTTP na `127.0.0.1`
    (port od systému). **ATS výjimku nepotřebuje** — přehrávalo se bez `NSAppTransportSecurity`
    v `Info.plist` (ověřeno jen na simulátoru).
  - **Holé sokety POSIX**, ne Network.framework: z Kotlin/Native bez bloků a maker C API, a čekání
    na data stejně blokuje vlákno. Naslouchání na vlastním `NSThread`, každé spojení na vlákně
    GCD; AVPlayer drží spojení otevřené a posílá po něm požadavky po sobě (`Range` po ~1 MB, tedy
    po segmentech). `SO_NOSIGPIPE` na každém spojení — zápis do spojení, které AVPlayer zavřel,
    by jinak aplikaci shodil signálem. Nečinné spojení se zavře po 60 s (`SO_RCVTIMEO`).
  - **Data čte `StreamingReader`** (vytažený ze `StreamingResourceLoader`, sdílí ho obě cesty):
    stejné čekání a přesouvání stahování. **Opuštěný požadavek musí čekat přestat** — AVPlayer
    po skoku zavře spojení se starým segmentem, a kdyby jeho vlákno dál čekalo, táhlo by
    stahování každou vteřinu zpátky ke starému offsetu. Pozná se nahlédnutím do soketu
    (`recv` s `MSG_PEEK | MSG_DONTWAIT` vrátí 0).
  - **Hlavička odpovědi až s prvními daty**: když nedorazí do 30 s, dostane AVPlayer `504`, ne
    useknutou odpověď s `206`.
  - **Každé video má v cestě náhodný token** (`/<uuid>/index.m3u8`): na port na localhostu se
    může připojit jiná aplikace v zařízení, cizí video bez tokenu nedostane. Registrace se
    odhlásí s opuštěním streamu (`VideoPlayer.release`, výměna položky).
  - **Seznam se stahuje SOUBĚŽNĚ s videem** (`readPlaylist` vedle odběru souboru ve
    `VideoSession`): stream čeká na seznam i na začátek souboru, a za sebou to stálo ~5 s.
    Souběžně je seznam na disku za 0,8 s od ťuknutí. Nestáhne-li se, čeká se na celý soubor.
  - **Uspaná aplikace o naslouchající soket přijde** (iOS ho zruší). Server se pak založí znovu
    při dalším požadavku na adresu, napřed na TÉMŽ portu; přehrávač po chybě (`play()` při
    `isFailed`) si řekne o novou adresu. **Neověřené** — simulátor sokety při uspání neruší.
  - **Ověřeno v simulátoru** (iPhone 17, iOS 26.5, Wi-Fi): nestažená přepočítaná h264 478p
    (792 MB, 1:07:13) — automatika ji vybrala, posuvník ukázal 1:07:13 hned po startu, skok na
    33:10 i na 1:02:35 (offset 737 MB, staženo 666 MB: první segment za 1,4 s) a hraje dál.
    Studený start se skokem na pamatovanou pozici 1:05:45 (offset 774 MB): ťuknutí → obraz za
    ~3 s. **Na skutečném iPhonu ani přes mobilní data se to nezkoušelo**, PiP s HLS taky ne.
- **Velký průběh uprostřed jen do ROZBĚHNUTÍ videa** (`hasPlayed` = přehrávač poprvé hlásí
  `isPlaying`), ne dokud se stahuje. U streamovaného videa je soubor „načtený" hned, ale
  přehrávač ještě čeká na data — procento staženého souboru by tam lhalo (hraje se dávno před
  100 %), proto se po načtení točí neurčitě. Tlačítko play/pauza se do té doby neukazuje.
- **Stažený úsek je na dráze posuvníku** (`VideoSeekTrack`, `bufferedSpan`, testy
  `BufferedSpanTest`), světlejší barvou mezi přehranou částí a nestaženou dráhou, jako na YouTube.
  Dřív to byl zvláštní kroužek v rohu karty, který se ťuknutím rozvinul do čáry přes horní okraj —
  dvě čáry přes video, které říkaly skoro totéž; uživatel chtěl sloučit.
  - **Bere se SOUVISLÝ úsek, odkud TDLib zrovna stahuje** (`FileState.Downloading.downloaded`), ne
    celkový `progress`: po skoku dopředu je na disku i začátek, ale přehrávač teď čte jinde.
    Hotový soubor = celá dráha.
  - **Bajty nejsou čas.** U souboru s `moov` na konci je posledních pár procent index; na začátku
    streamu tak na okamžik svítí kousek u konce dráhy. Pro odhad „kam to dojede bez čekání" to
    stačí a přesněji to nedělají ani jiné přehrávače.
  - **Úsek se kreslí PŘES dráhu indikátoru** (`drawWithContent`): průhledná bílá přes průhlednou
    bílou zesvětlí a přes plnou bílou přehrané části nic nezmění. Začíná až za mezerou u přehrané
    části — geometrie je opsaná z `LinearWavyProgressModifiers` v material3 (dráha začíná
    `hlava + mezera + 2 × poloměr zakončení`), jinak by mezeru zalil. **Při bumpu material3 ověřit
    okem**, jestli mezera pořád sedí.
  - **Ověřeno na emulátoru podstrčeným úsekem** (`Ready` → 20–60 %, jako u karty aktualizace):
    světlejší úsek začíná za mezerou u palce a končí na 60 %. Skutečné stahování emulátor nezpomalí
    (viz níž), takže pozvolné prodlužování úseku vidět nebylo.
- **Na emulátoru se stahování zpomalit NEDÁ**: `adb emu network speed edge`/`gprs` odpoví OK,
  a 2,5MB video se přesto stáhne za vteřinu. Vzhled se proto ověřuje podstrčeným stavem.
  **Přechody jdou prohlédnout jen zpomaleně**: `adb shell settings put global
  animator_duration_scale 10` (Compose ho respektuje) a série `screencap` — v normální
  rychlosti ho snímky minou.
- **HRAJÍCÍ video na celé obrazovce se nelistuje** (`pagerScroll` v `MediaViewerScreen`);
  pozastavené a dohrané ano, zamčené nikdy, fotky vždycky. Vodorovný tah při sledování bývá
  nechtěný (sjetý tah jasu, palec vedle posuvníku) a odlistování by video uprostřed zastavilo.
  Šipky na klávesnici a po stranách se řídí týmž příznakem.
  - **První verze blokovala každé video na celé obrazovce** a uživatel ji odmítl: k dalšímu médiu
    se pak muselo napřed ťuknutím do galerie.
  - **Stav hlásí stránka (`onPlayingChange`), prohlížeč si drží ID ZPRÁVY, která hraje**, ne
    příznak. Hlášení stránky, která už vybraná není, tak listování nezablokuje; po odlistování na
    další video na celé obrazovce se to rozehraje samo a listování se zase zamkne.
  - Ověřeno na emulátoru: hrající video tah ignoruje, po pozastavení tlačítkem tentýž tah přejde
    na sousední fotku.
  - **Past: tah do strany se pak změnil v ťuknutí** a video přeskočilo do galerie.
    `detectTapGestures` ruší ťuknutí jen u SPOTŘEBOVANÉHO pohybu, ne podle vzdálenosti; dokud tah
    bral pager, platilo to samo. Stránka videa proto spotřebuje každý tah přes `touchSlop` ve fázi
    `Final` — pager (předek) i posuvník (potomek) ho mají za sebou ve fázi `Main`, a ťuknutí,
    které leží v řetězu modifikátorů pod tím, ho najde zrušené.
- **Jas tahem** (`rememberScreenBrightness` v `core/ui`): svislý tah v LEVÉ půlce videa na celé
  obrazovce mění jas (nahoru jasněji, celý rozsah na 60 % výšky stránky), u horního okraje karty
  se ukáže pilulka se sluncem a úrovní. Levá i v RTL — je to zvyk přehrávačů (MX Player, VLC),
  ne směr čtení. **V pravé půlce je hlasitost** (viz „Hlasitost tahem"); zavírací tah zůstal
  jen tam, kde gesto hlasitosti není (iOS, desktop). Jen tam, kde fungují gesta přehrávače (ne
  zamčené, ne v PiP, ne po chybě) a ne během zrychlení podržením.
  - **Jas platí jen na celé obrazovce**: návrat do galerie, odlistování, PiP i zavření ho vrátí
    (jako YouTube). Drží ho podmíněné složení v `VideoPage` — s odchodem z kompozice se vrací.
  - **Android: `WindowManager.LayoutParams.screenBrightness`**, jen pro okno, bez `WRITE_SETTINGS`.
    Výchozí úroveň se čte ze `SCREEN_BRIGHTNESS` (0–255); s adaptivním jasem je to poslední ruční
    hodnota, takže první pohyb může o kus skočit. Okno bere jas lineárně, proto se úroveň umocní
    (oko vnímá zhruba odmocninu) a nula se nepouští (`BRIGHTNESS_OVERRIDE_OFF` by displej zhasl).
  - **iOS: `UIScreen.brightness` je SYSTÉMOVÝ jas** a iOS ho po odchodu z aplikace sám nevrátí.
    Původní hodnota se proto vrací s odchodem z kompozice i na `ON_STOP` a po `ON_START` se jas
    z gesta nastaví znovu. Jen přeložené.
  - **Desktop nic** (video tam nehraje).
  - **Ověřeno na emulátoru** (Pixel 7, API 36): tah nahoru v levé půlce → pilulka a `sbrt=0.998`
    v `dumpsys window windows`, dolů → `sbrt=0.356`, krátký tah v pravé půlce jas nemění (zavírací
    tah pod prahem), ťuknutí do galerie → `sbrt` z okna zmizí (jas podle systému). Jak tah sedí pod
    prstem a jestli první pohyb s adaptivním jasem skáče, se pozná jen na telefonu.
- **Hlasitost tahem** (`rememberMediaVolume` v `core/ui`): svislý tah v PRAVÉ půlce videa na
  celé obrazovce mění systémovou hlasitost médií — tutéž jako tlačítka na boku (MX Player, VLC),
  ne hlasitost přehrávače, aby se tlačítka a gesto nepřetahovala o dvě čísla. Rozsah a směr jako
  u jasu, pilulka s reproduktorem na tomtéž místě. Ztlumené video (tlačítko v liště) se zesílením
  tahem ozve. Před každým tahem se hlasitost čte znovu (`sync`), mezi tahy ji mohla změnit tlačítka.
  - **Zavírání tahem tím na celé obrazovce zmizelo** (obě půlky mají svoje gesto) — ven vede
    šipka zpět v liště, systémové zpět a Esc. Zůstalo v galerii a tam, kde gesto hlasitosti není.
  - **Android: `AudioManager.STREAM_MUSIC`** bez `FLAG_SHOW_UI` (ukazatel kreslíme sami), bez
    oprávnění; u zařízení s pevnou hlasitostí (`isVolumeFixed`) gesto není. Do systému jde
    úroveň zaokrouhlená na jeho kroky (emulátor 15), tah sám běží plynule.
  - **iOS ne**: hlasitost systému z aplikace nastavit nejde (jen skrytým `MPVolumeView`), a hlasitost
    přehrávače by se s tlačítky násobila. **Desktop ne** (gesto prstem nemá).
  - **Ověřeno na emulátoru `Plume_Galerie_Fold`**: tah nahoru v pravé půlce → pilulka
    s reproduktorem a `cmd media_session volume --stream 3 --get` z 5 na 13.
- **Hrající video po návratu pokračuje samo** (`ON_START`): zhasnutý displej i odchod do jiné
  aplikace ho pozastaví (`ON_STOP`), a hrálo-li, po rozsvícení a odemčení (nebo návratu) se pustí
  znovu — jako Files od Google nebo YouTube. Pozastavené uživatelem zůstane stát. **Zavřené okénko
  obrazu v obraze se nebere jako odchod**: okénko zmizí těsně před `ON_STOP`, proto se hlídá
  i chvíle po něm (`PIP_DISMISS_WINDOW`, 2 s) — uživatel tím video zavřel. Ověřeno na Foldu:
  `input keyevent 26` → fokus vrácen (video stojí), `keyevent 224` + `wm dismiss-keyguard` →
  fokus zpátky a snímky jdou dál. **Zavření okénka PiP ověřené NENÍ.**
- **Audio focus videa je přechodný a v pauze se vrací** (`VideoAudioFocus` v `:client:video`,
  androidMain — společný pro telefon a televizi), aby se hudba jiné aplikace po pauze videa sama
  rozjela (Files od Google to tak dělá):
  - **ExoPlayer (`handleAudioFocus`) bral u médií TRVALÝ fokus (`GAIN`) a držel ho i v pauze.**
    Hudební aplikace dostala trvalou ztrátu, zastavila se a sama už nenavázala. Teď
    `GAIN_TRANSIENT`, vrací se, jakmile video nehraje (`playWhenReady` / stav přehrávače —
    pauzu po vytažení sluchátek dělá ExoPlayer uvnitř), a při uvolnění přehrávače. **O fokus si
    říká i sám, když přehrávač začne hrát** (posluchač `playWhenReady` a stavu), ne jen v `play()`
    telefonu: na televizi pouští video i `MediaSession` (tlačítka ovladače, karta „Právě hraje")
    a automatické spuštění dalšího videa z fronty, a žádné z nich přes `play()` nejde.
  - **Ztlumený obsah se pozná podle příznaku `silent`, ne podle hlasitosti přehrávače**: ztlumení
    za běhu (`setMuted`) fokus pustit nemá (viz „Rychlost a ztlumení"), kdežto GIF o něj nežádá
    vůbec. Hlasitost by ty dva případy nerozlišila.
  - **Ztráta fokusu**: trvalá video pozastaví; přechodná (hovor) pozastaví a po vrácení fokusu
    pokračuje — a žádost se přitom NEVRACÍ, jinak by o ní systém zapomněl. **„Žádost je v systému"
    a „fokus máme" jsou dva stavy** (`held`, `owning`): s jedním příznakem si video po přechodné
    ztrátě myslelo, že fokus má, a při dalším přehrání by hrálo přes hudbu (chytilo se na
    emulátoru, YouTube Music si fokus vzal a Plume v zásobníku zůstal).
  - **Fokus nedostaneme jen za hovoru** — `play()` pak video nepustí.
  - **iOS**: pauza, konec a uvolnění relaci deaktivují s `NotifyOthersOnDeactivation`; hraje-li
    v aplikaci jiný zvuk (hlasovka), systém deaktivaci odmítne. Jen přeložené.
  - **Hudba v Plume (dock přehrávače) se tím na telefonu NEŘÍDÍ**: video ji při spuštění dál
    zastaví (`voicePlayer.stop()`), po pauze se sama nevrátí. Na televizi ano (`TvAudioPlayer`
    nechává fokus ExoPlayeru), viz „Fokus zvuku videa" v `android-tv.md`.
  - **Ověřeno na Foldu** (`dumpsys audio`, „Audio Focus stack"): za přehrávání `GAIN_TRANSIENT`
    od Plume, po pauze i zhasnutí pryč, po přehrání zpátky; tón v YouTube Music se spuštěním
    videa zastavil. **Že se hudba po pauze rozjede, ověřené NENÍ**: YouTube Music místní soubor
    hraje v náhledu, který se ztrátou fokusu zavře úplně. Rozhoduje hudební aplikace; ověřit
    na telefonu se Spotify nebo YouTube Music.
- **Ověřování na emulátoru, který jsem si nespustil sám, je nespolehlivé**: 2026-10-15 na
  `emulator-5594` ťukala zároveň jiná session (`uiautomator dump`, vynucené zastavení aplikace,
  otevřený cizí chat) a tahy určené prohlížeči skončily v seznamu chatů jako archivace. Při
  nevysvětlitelné změně obrazovky se napřed podívat do logcatu po `AccessibilityNodeInfoDumper`
  a `Force stopping eu.tintera.plume`.
- **Obraz v obraze** (`rememberPictureInPicture` v `core/video`): tlačítko v liště videa
  a samočinný přechod při odchodu z aplikace, **jen dokud video hraje** — pozastavené okénko
  nepotřebuje. Jen v prohlížeči médií a jen pro stránku, která hraje na celé obrazovce;
  mizející video ne (okénko nad jinými aplikacemi by obešlo `FLAG_SECURE` i odpočet).
  - **Android posílá do okénka CELOU aktivitu** (`supportsPictureInPicture` na `MainActivity`),
    takže `VideoPage` během PiP schová ovládání a nechá jen obraz. Parametry
    (`setPictureInPictureParams`) platí pro aktivitu, ne pro obrazovku, a okénko chce
    i videohovor — **vede je jeden rozhodčí na aktivitu** (`PictureInPictureArbiter`, viz
    `docs/poznatky/hovory.md`, „Obraz v obraze"). Prohlížeč se při odchodu z kompozice
    odhlásí, jinak by aplikace šla do okénka i ze seznamu chatů (ověřeno: po zavření
    prohlížeče Home okénko neotevře — leda probíhá videohovor, pak jde do okénka on).
  - **`smallestScreenSize` musí být v `configChanges`.** Přechod do okénka mění velikost okna;
    bez něj by se aktivita vytvořila znovu a přehrávač s ní zanikl.
  - **Automatika:** od Androidu 12 `setAutoEnterEnabled(playing)`, starší přes
    `addOnUserLeaveHintListener`. Akce v okénku je `RemoteAction` (přehrát / pozastavit)
    s broadcastem jen pro vlastní balíček.
  - **Zavřené okénko i odchod na pozadí video pozastaví** (`LifecycleEventEffect(ON_STOP)`).
    Dřív video bez okénka po Home hrálo dál na pozadí, dokud proces žil.
  - **iOS** jde přes `AVPictureInPictureController` nad vrstvou přehrávače (`VideoPlayer.layer`,
    stav — povrch se skládá až po přehrávači) a `canStartPictureInPictureAutomaticallyFromInline`;
    na pozadí hraje díky `UIBackgroundModes: audio`. Jen přeložené.
  - **Desktop** předá přehrávač vlastnímu okénku vždy navrchu a prohlížeč zavře
    (`PictureInPicture.leavesViewer`), viz `docs/poznatky/desktop.md`, „Obraz v obraze".
  - **Při ověřování okénko odkryje aplikaci pod emulátorem** (v Androidu cokoli, co bylo v popředí
    předtím) — snímky obrazovky s PiP zachytí i cizí obsah. Stav se čte z `dumpsys activity
    activities` (`mode=pinned`), a na okénko se ťuká jen tam, kde okénko opravdu leží
    (`mBounds` úlohy), jinak ťuknutí dopadne do aplikace pod ním.
  - **Ověřeno na emulátoru:** tlačítko, automatický přechod při Home s hrajícím videem (bez hraní
    se nic neděje — správně), video v okénku dohraje, návrat z okénka bez nového vytvoření aktivity,
    zavření okénka tahem video pozastaví. **Akce přehrát / pozastavit v okénku ověřená NENÍ**
    (nabídka okénka se na emulátoru nedala spolehlivě trefit).
- **Přehrávač je v kompozici** (`rememberVideoPlayer`) a s ní se uvolní. Hraje jen vybraná
  stránka; stav (pozice, délka, dohráno) se čte po 200 ms, přehrávače ho samy nehlásí.
  Spuštění videa zastaví hrající hlasovku.
- **Android: Media3 ExoPlayer do `TextureView`**, ne `PlayerView`. Ten kreslí do `SurfaceView`,
  samostatného okna, které se s posunem vrstvy nehýbe — video by při tahu na zavření stálo.
  Jen `media3-exoplayer` + `media3-ui` (kvůli `AspectRatioFrameLayout`): `media3-ui-compose`
  táhne androidx Compose novější, než drží Compose Multiplatform. Audio focus drží přehrávač
  sám (`VideoAudioFocus`, viz „Audio focus videa je přechodný").
- **iOS: `AVPlayer` + `AVPlayerLayer` v UIKit view** (`UIKitView`, `interactionMode = null`, aby
  dotyky šly do Compose). Vrstva velikost s view nemění sama — nastavuje se v `layoutSubviews`
  bez implicitní animace. „Dohráno" AVPlayer stavem nehlásí, pozná se podle pozice u konce.
- **Poměr stran karty dodá přehrávač, rozměry ve zprávě jsou jen odhad** (`EngineState.aspectRatio`,
  v `VideoState.aspectRatio` session). Telegram uvádí, co poslal odesílatel, a u videa s NEČTVERCOVÝMI
  PIXELY (SAR) to jsou uložené rozměry: video 720 × 720 s SAR 9 : 16 (`ffprobe … sample_aspect_ratio`)
  má ve zprávě 720 × 720, ukázat se má 405 × 720. Karta byla čtverec, na telefonu s náhledem
  (`ContentScale.Crop`) po stranách a ne přes celou obrazovku, a bublina v konverzaci je čtverec
  dodnes (dřív, než se soubor stáhne, se skutečný poměr zjistit nedá). Jakmile ho přehrávač zná,
  karta se do něj přelije (effects spec, bez překmitu) a drží ho i po návratu do galerie.
  - **Android**: `VideoSize.width × pixelWidthHeightRatio / height` (ExoPlayer otočení aplikuje
    sám). **iOS**: `AVPlayerItem.presentationSize` — jen přeložené.
  - **Desktop FFmpeg poměr pixelu ani otočení sám neaplikuje.** Převod snímku (`toImage`) šířku
    roztáhne podle SAR (`av_guess_sample_aspect_ratio`), takže pixely obrázku jsou čtvercové;
    otočení z matice zobrazení (`coded_side_data`, `AV_PKT_DATA_DISPLAYMATRIX`,
    `av_display_rotation_get` vrací úhel PROTI směru hodinových ručiček) se aplikuje až při
    kreslení (`VideoSurface` otočí plátno). Bez toho bylo anamorfní video zmáčknuté do čtverce
    a video z telefonu na výšku, které Plume posílá bez překódování, leželo na boku. Testy
    `FfmpegVideoGeometryTest` nad vzorky z `ffmpeg -f lavfi -i testsrc` (`setsar` +
    `h264_metadata=sample_aspect_ratio`, `-display_rotation 90`).
  - **Rozměry ve zprávě posílá ODESÍLATEL, Telegram je neměří** (`InputVideo.width/height`).
    To video poslal Plume z Androidu: `MediaMetadataRetriever` (i MediaStore, který na něm stojí)
    hlásí uložených 720 × 720 a poměr pixelu pomíjí, přestože MP4 nese v `tkhd` zobrazovací
    405 × 720. Příprava videa (`videoMetadata` v `AttachmentPicker.android.kt`) proto šířku
    roztáhne podle `sar-width` / `sar-height` z `MediaExtractor` (veřejné klíče až od API 30,
    extraktor je plní i dřív). **Náhled z `getFrameAtTime` poměr pixelu aplikuje sám** (vyšel
    180 × 320), ten se nepřepočítává. Ověřeno na Foldu přiložením vzorku 720 × 720 se SAR 9 : 16
    (`ffmpeg -f lavfi -i testsrc=size=720x720 -vf setsar=9/16`), log `VideoMetadata`:
    „Uloženo 720×720, poměr pixelu 0.5625 → 405×720"; neodesláno. iOS bere `naturalSize`
    s `preferredTransform` — jestli u takového videa vrátí zobrazovací rozměry, ověřené NENÍ.
  - **Ověřeno na emulátoru `Plume_Galerie_Fold`** (složený, vnější displej) na skutečném videu
    v Uložených zprávách: před opravou čtverec s náhledem po stranách, po ní 9 : 16 přes celou
    šířku a karta na výšku i v galerii. Na ladicím desktopu (macOS) totéž video hraje 9 : 16
    s přirozenými proporcemi; dokud se rozestavěný soubor neotevře, je karta čtverec z metadat
    a pak se zúží. **Otočené video na skutečném souboru ověřené NENÍ**, jen testem dekodéru;
    iOS jen přeložené.
- **Tah na zavření posouvá video `offset`em, ne `graphicsLayer`** — nativní view (UIKit) dostane
  jen pozici z layoutu, transformaci vrstvy ne.
- **Náhled MPEG-4 se zahazuje** (`ThumbnailFormatMpeg4`) — není to obrázek a Coil ho neotevře.
- **Dráha posuvníku se vlní, dokud video hraje** (`LinearWavyProgressIndicator` ve slotu
  `track` u `Slider`), po pozastavení, dohrání i během tahu je rovná. Tentýž význam jako vlnka
  hrající hlasovky („teď zní") a jako systémový přehrávač médií. Přechod amplitudy animuje
  indikátor sám, stačí mu podat 0 nebo 1. Vlnky se posouvají jen s viditelným ovládáním —
  schované ovládání odchází z kompozice i s animací. Ověřeno na emulátoru (hraje / pozastaveno),
  iOS jen přeložené.
- **Rychlost a ztlumení jsou v liště pod videem**, za časem: čip rychlosti (tentýž `SpeedChip`
  a stupně 1× / 1,5× / 2× jako u hlasovky) a reproduktor. Na přehrávači `setSpeed` a `setMuted`.
  - **Rychlost si aplikace pamatuje zvlášť od hlasovek** (`AppSettings.videoSpeed`): kdo poslouchá
    hlasovky na 2×, nemusí se tak dívat na video. Platí i v náhledu při sdílení a nad polem.
  - **Ztlumení drží prohlížeč, ne stránka, a neukládá se.** Na stránce by se po odlistování další
    video zase rozeznělo; uložené by příště pouštělo video potichu bez vysvětlení.
  - **Obojí se zapisuje až PO načtení** (efekty klíčované `loaded`): `load` hlasitost přenastaví.
  - **Ztlumení za běhu audio focus NEPUSTÍ** — video pořád běží a hudba se pod ním rozeznít nemá.
    Jinak než `muted` v `load` (GIF), který o focus vůbec nežádá.
  - **iOS `play()` vrací rychlost na 1×**, takže se drží v přehrávači a zapisuje po každém
    spuštění; do pozastaveného `rate` nepsat, rozjelo by ho.
  - **Na emulátoru ověřené jen ovládání**: čip přepíná a rychlost vydrží zavření prohlížeče,
    ztlumení ne. Přehrávání samo emulátor nepustil (`queueInputBuffer error: 14` u všech videí,
    viz „GIFy") — **že video opravdu hraje rychleji a potichu, ověřené NENÍ**.

- **Displej při přehrávání nezhasíná** (`KeepScreenOn` v `core/ui`, jen dokud video hraje,
  i v okénku PiP). Dřív ho nedržel nikdo: `PlayerView` z Media3 to dělá sám, jenže ten kreslí do
  `SurfaceView` (viz výš) a my máme `TextureView`. Na samotný povrch to dát nejde — `VideoSurface`
  kreslí i GIFy v bublinách, které hrají pořád, a displej by nezhasl nad otevřeným chatem.
  Požadavky se sčítají (ne uložit a vrátit), stejně jako u `DarkSystemBars`. iOS:
  `idleTimerDisabled` (`AVPlayerLayer` ho na rozdíl od `AVPlayerViewController` nenastaví).
- **Vytažená sluchátka video pozastaví** (`setHandleAudioBecomingNoisy` v `load`, Android).
  Jen se zvukem: ztlumený GIF v bublině by se jinak po vytažení sluchátek zastavil. Na iOS to
  `AVPlayer` dělá sám.
- **Celá obrazovka jako v přehrávači** (`VideoFullscreen`, drží ho prohlížeč, ne stránka):
  - **Systémové lišty jdou pryč spolu s ovládáním** a vracejí se s ním (`HideSystemBars`), jako
    YouTube; pozastavené video má ovládání na očích, a tedy i lišty. Tah od okraje lištu ukáže
    jen na chvíli. Horní roh se odsazuje podle místa lišty i schované (`statusBarArea`): lišta
    se vrací spolu s ovládáním a tlačítka by během jejího vyjetí poskočila. iOS schová stavovou
    lištu přes hostitele controlleru (`prefersStatusBarHidden`); ukazatel plochy NE —
    `prefersHomeIndicatorAutoHidden` je v kategorii UIKit a Kotlin/Native ji přepsat nedovolí
    („overrides nothing").
  - **Zámek proti dotykům** (zámek vpravo nahoře, poslední z akcí): tah nezavírá, ťuknutí nepřepíná, ovládání
    se neukáže a listování je vypnuté i u pozastaveného videa. Ťuknutí kamkoli
    vytáhne vyplněný zámek, kterým se odemyká; po zamčení se na chvíli ukáže sám. **Zpět
    za zamčení nezavírá**, jen ukáže zámek — tah od okraje je ten nejčastější nechtěný dotyk.
    Jde to přes `NavigationBackHandler` zapnutý jen za zamčení; `BackHandler` by zabil predictive
    back i odemčenému prohlížeči. Handler stránky vyhrává nad handlerem prohlížeče (zpět do
    galerie), protože je zaregistrovaný později — ověřeno na Foldu: zamčené video zpět neopustí.
  - **Ruční otočení** (vedle zámku): do té druhé orientace, než v jaké okno právě je, i se
    systémovým automatickým otáčením vypnutým (`SENSOR_LANDSCAPE` / `PORTRAIT`). Platí jen na
    celé obrazovce a pro další videa taky; návrat do galerie orientaci pustí. Požadavky jsou
    zásobník (`LockScreenOrientation`), ne uložit a vrátit — past z `DarkSystemBars`.
    **Na velkém displeji (nejmenší šířka od 600 dp) se tlačítko neukazuje**: Android 16+
    s `targetSdk` 37 tam orientaci aplikace ignoruje. **iOS ho nemá**: kořen je SwiftUI
    `UIHostingController`, který podporuje všechny orientace z Info.plist, takže
    `requestGeometryUpdate` by telefon otočil jen do prvního pohybu; zamknout by to šlo jen
    přes `supportedInterfaceOrientationsFor` v delegátu aplikace.
  - **Dole místo není**, proto zámek a otočení leží nahoře: s dalšími dvěma tlačítky by
    posuvníku na telefonu na výšku zbyl palec.
  - **Horní lišta jako u YouTube nebo Fotek Google** (`VideoTopControls`): vlevo šipka zpět
    a titulek (odesílatel, čas, „N z M" — tentýž `ViewerTitle` jako v liště galerie), vpravo
    akce: otočení, celá obrazovka okna (desktop) a zámek. Dřív byl vlevo jen zámek a otočení
    a cesta ven nebyla vidět: lišta galerie se na celé obrazovce schová a ven vedlo jen ťuknutí
    na obraz, systémové zpět rovnou zavřelo celý prohlížeč. **Zamčené video ukáže jen zámek na
    TÉMŽE místě vpravo** (zpět ani titulek za zamčení nejsou). Lišta bere insety na obou
    stranách — naležato bývá výřez vlevo a navigační lišta vpravo. **Mizející médium** má vlastní
    lištu s odpočtem, horní ovládání videa tam není vůbec (`VideoFullscreen.header = null`).
  - **Zpět (i Esc) jde z celé obrazovky o krok zpátky**: okno přes celou obrazovku → okno, celá
    obrazovka → galerie, galerie → zavřít (jeden `NavigationBackHandler` v `MediaViewerScreen`).
    Šipka v liště dělá totéž. Mizející médium galerii nemá, tam zpět zavírá rovnou. Daň: z celé
    obrazovky už gesto zpět neukazuje náhled zavření prohlížeče (predictive back), jen krok
    do galerie.
  - **Ověřeno na emulátoru `Plume_Galerie_Fold`** (vnější displej, na výšku i naležato): šipka
    i systémové zpět do galerie, druhé zpět zavře, zámek vpravo a zpět za zamčení nic nezavře.
    **Na ladicím desktopu (macOS)**: rozložení pod semafory okna, Esc celá obrazovka → galerie
    → zavřít. Windows (tlačítka okna vpravo nahoře) a iOS neověřené.
  - **Ovládání leží u okrajů STRÁNKY, ne na kartě s videem** (slot `chrome` v `MediaPageLayout`):
    posuvník u spodního, zpět, titulek a akce u horního okraje obrazovky, jako VLC, YouTube nebo Fotky
    Google. Dokud bylo v kartě, viselo u videa na výšku nebo čtvercového přes obraz uprostřed
    displeje, zatímco černé pruhy nad a pod ním zůstaly prázdné. Na kartě zůstalo jen to, co patří
    k obrazu: tlačítko přehrát, průběh rozběhu, hlášky uprostřed a skok o 10 s. Pilulky zrychlení
    a jasu jsou nahoře na stránce pod místem stavové lišty (`statusBarArea`). Lišta dole bere
    i boční insety (navigační lišta a výřez na šířku), protože jde přes celou šířku stránky.
    Ověřeno na emulátoru na výšku (čtvercové video, ovládání v pruzích) i na šířku.
  - **Na úzké stránce má posuvník vlastní řádek** (pod 480 dp, `VIDEO_CONTROLS_ONE_LINE_WIDTH`),
    tlačítka jdou pod něj doprava; na telefonu na výšku by mu v jednom řádku s časy a tlačítky
    zbylo kolem 100 dp. Rozhoduje šířka stránky (`BoxWithConstraints`). Dřív to byla šířka karty
    a video na výšku otočené na šířku (karta asi 400 dp) stlačilo posuvník na nulu.
  - **Ověřeno na emulátoru** (Pixel 9, Android 17, software dekodér, viz „GIFy"): příznak
    `KEEP_SCREEN_ON` na okně jen během přehrávání (`dumpsys window windows`), lišty schované
    s ovládáním (`statusBars visible=false`), zámek vydrží tah dolů, do strany, klávesu i gesto
    zpět (první tah od okraje jen vytáhne systémové lišty, druhý ukáže zámek), haptika 21 / 22,
    otočení `SENSOR_LANDSCAPE` ↔ `PORTRAIT` a návrat do galerie vrátí `UNSPECIFIED`. **Pauza po
    vytažení sluchátek ověřená NENÍ** (emulátor sluchátka nemá), iOS jen přeložené.

- **Pozice přehrávání se pamatuje** (`VideoPositions` v `core/video`, uložené v `AppSettings`
  jako seznam, testy `VideoPositionsTest`). Klíč je `RemoteFile.uniqueId`, ne id zprávy:
  přeposlané video je týž soubor a pokračuje se v něm odkudkoli.
  - **Jen delší videa** (od 2 min), ne prvních 10 s a ne posledních 15 s; dohrané se zapomene.
    Nejvýš 200 záznamů, nejstarší odpadají.
  - **Tentýž seznam nese i dlouhé hlasovky a audio** (od 10 min, `minDurationMs`), viz
    „Paměť pozice v dlouhé nahrávce" v `zvuk.md`. Druhý mechanismus by byl táž věc podruhé.
  - **Zapisuje se při odlistování, odchodu z kompozice, `ON_STOP`, dohrání a každých 10 s**
    během hraní (zabitý proces). Jen u videa, které opravdu hrálo (`hasPlayed`): otevření
    a zavření bez puštění by zapsalo nulu, a tím pamatovanou pozici smazalo. Pozice se bere
    z posledního tiknutí, ne z přehrávače — při odchodu z kompozice už může být uvolněný.
  - **Odkud začít**: čas z odkazu ve zprávě > pamatovaná pozice > `MessageVideo.startTimestamp`
    (přeposlání „od 1:23", dřív se nečetl). Pamatovaná pozice se čte jednou, při složení
    stránky — během sledování se přepisuje.
  - **Po rozběhnutí z pamatované pozice** se na 6 s ukáže „Pokračuje od 12:34" s tlačítkem Od
    začátku. Bez toho by video hrálo uprostřed bez vysvětlení.
  - **Bublina má proužek zhlédnutého** přes spodek náhledu (`WatchedBar`), bílý na tmavé dráze
    jako posuvník — leží na libovolném obrázku.
  - **A totéž číslem v odznaku s délkou**: „0:23 / 1:02:08" místo samotné délky (u nestaženého
    dál „· 367 MB"). U hodinového videa je proužek po minutě sledování pár pixelů a z něj se
    nedá poznat, kde se skončilo. Pozici čte proužek i odznak z jednoho místa (`watchedPosition`
    v `VideoThumbnail.kt`), tajný chat ji nemá. Formát „%1$s / %2$s" je řetězec v prostředcích, ne
    literál, kdyby ho některý jazyk chtěl jinak. Ověřeno na Foldu: „✓ 0:23 / 1:02:08" po 23 s
    sledování a návratu do konverzace.
  - **Mizející médium a tajný chat se nepamatují**: první se podruhé neotevře, po druhém nemá
    v zařízení zůstat stopa. Klíč pozice videa i s tímhle pravidlem je jednou
    (`MessageMedia.Video.positionKey` v `:client:video`): televize brala holé `fileKey`
    a pamatovala si i mizející video, telefon měl podmínku vlastní.
  - **Televize má totéž** (data a pravidla z `core/video/VideoPosition.kt`, synchronizace
    s telefonem přes úložiště bota): `android-tv.md`, „Rozkoukaná videa".
  - **Rozkoukaná videa** (menu účtu, `ContinueWatchingRoute`, `features/watching`, třída účtu
    `ContinueWatching` v `:client:video`, společná s televizí): videa ze zpráv, která uživatel nedokoukal, nejnověji
    sledovaná první. Karta: náhled 16 : 9 s proužkem, pod ním chat, text příspěvku (nejvýš dva
    řádky), odesílatel a „0:42 / 1:02:08". Ťuknutí
    otevře `MediaRoute` — prohlížeč pokračuje sám z pamatované pozice. Odebrání (⋮ nebo podržení)
    jen zapomene pozici (`ContinueWatching.remove`, zmizí i proužek v bublině), s „Vrátit"
    (`restore` na původní místo; novější zápis téhož souboru vyhrává). ⋮ i podržení nabídnou
    i „Zobrazit v chatu".
    - **Mřížka karet přes celou plochu, ne seznamový panel** (`EntryPane.None`,
      `GridCells.Adaptive(280 dp)`): na telefonu jeden sloupec velkých karet, na rozloženém
      Foldu dva, na desktopu víc — jako mřížka na televizi. Do prosince 2026 to byl seznam
      (`EntryPane.List`) s náhledem 96 × 54 v 360dp sloupci, a vpravo nebylo co ukázat: ťuknutí
      nenaplní detail, video jde do prohlížeče přes celou plochu. Vedle seznamu tak zůstávala
      konverzace otevřená předtím, nebo placeholder „vyber chat vlevo", který radil něco, co
      na téhle obrazovce udělat nejde. List-detail patří obrazovkám, kde výběr vlevo ukáže
      detail vpravo; vlastní dvoupanel s přehrávačem vpravo by byla druhá cesta k videu vedle
      prohlížeče (pokračování, odpočet, Od začátku), proto ne.
    - **Video se spoilerem nebo citlivé zůstane na kartě zakryté** (rozostření a štítek jako
      v bublině, jako na televizi); ťuknutí ho pustí, výběr rozkoukaného videa je vědomá volba.
      Starý řádek ukazoval náhled ostře.
    - **Proužek zhlédnutého je jeden pro všechny** (`WatchedBar` v `:client:ui-components`:
      bublina, karta Rozkoukaných, na televizi karta i příspěvek kanálu, televize jen silnější
      `WatchedBarHeightTv`). Dřív tři kopie s jinou výškou i průhledností dráhy.
    - **Z id souboru zprávu dohledat nejde** (TDLib na to dotaz nemá), proto pozice nově nese
      zdroj (`VideoPosition.source`: účet, chat, zpráva). Zapisuje ho jen prohlížeč nad zprávou
      chatu (`MediaRoute.showsChatMessages`, stejná podmínka jako „Zobrazit v chatu") — příběh,
      reklama, anketa ani článek se zprávou otevřít znovu nedají. Zápis bez zdroje ten starý
      nechá (`withPosition`). **Záznamy z doby před seznamem zdroj nemají** a v seznamu nejsou,
      dokud se video nepustí znovu; proužek a čas v bublině jim zůstávají.
    - **Účet je id uživatele (Uložené zprávy), ne slot** — jako u záložek: slot se po odhlášení
      přidělí dalšímu účtu. Seznam je proto za účet (`ContinueWatchingRoute(slot)`), ne společný
      v režimu Všechny účty, a **zamčené chaty v něm nejsou** (`AccountSettings.lockedChats`).
    - **Položka v menu jen tehdy, když nějaká jsou** (jako koncepty a záložky); počet čte
      `ChatListScreen` přímo z `ContinueWatching`, ne přes `ChatsViewModel`.
    - **Uložené je jen to nejnutnější** (`VideoPosition`: klíč souboru, pozice, délka, zdroj
      účet/chat/zpráva, čas zápisu) — popisek ani název chatu se neukládají, čtou se při
      otevření seznamu ze zprávy. Pozice se tak synchronizuje s televizí malá a text je vždy
      aktuální (i po úpravě příspěvku).
    - **Bez textu příspěvku se ztratil kontext** (zbyl kanál a náhled). Řádek ho ukazuje
      (`WatchingItem.caption`, spoiler zamaskovaný `chatPreviewLine`). **U alba nese popisek
      jen jedna zpráva**, často jiná než ta s videem: `ContinueWatching` pak načte okno historie
      kolem videa (album má nejvýš 10 zpráv s id po sobě) a vezme `albumPrimary` — totéž
      pravidlo jako bublina. Televize dostává tentýž popisek do přehrávače.
    - **Co karta říká, je jedno pravidlo pro telefon i televizi** (`WatchingItem.title`
      a `details` v `:client:video`, testy `WatchingItemTest`): chat, pod ním název (text
      příspěvku jedním řádkem, `WATCHING_TITLE_MAX_LINES` = 2), a když popisek chybí, jméno
      souboru, které o videu něco říká (`meaningfulFileName`, totéž co název v přehrávači),
      a nakonec odesílatel („Vy" u vlastního, kanál jméno nenese) a průběh `progressText`.
      Délka se bere ze zprávy, a když ji nenese, z pamatované pozice. Do prosince 2026 kreslila
      televize jen náhled, kanál a čas — kontext, o čem video je, se ztratil právě tam, kde je
      karet nejvíc vedle sebe.
    - **Otevřený seznam se synchronizuje s ostatními zařízeními** (`ContinueWatching.sync`,
      `OnDemandSync`: telefon `CloudSync`, televize její `CloudSyncEngine`): hned a pak každých
      30 s, dokud je otevřený. Úložiště
      bota změny neohlašuje, viz „Synchronizace nastavení mezi zařízeními bez vlastního backendu" v `nastaveni.md`.
    - **Seznam pozorovatelný JE, i když synchronizace ne**: pozice jsou v DataStore
      (`AppSettings.videoPositions`, `StateFlow`) a `ContinueWatching.positions` je `combine`
      nad nimi, takže každý zápis z prohlížeče (pauza hned, za hraní po 10 s, zavření stránky)
      seznam hned přepočítá. Neohlašuje změny jen úložiště bota — proto `sync` při otevření.
    - **Nová karta nahoře se schovávala nad horní okraj** (prosinec 2026, nahlášeno: video
      puštěné po dohrání předchozího se v seznamu „neobjevilo", po restartu tam bylo). Mřížka je
      klíčovaná a drží pozici podle klíče první viditelné karty, nejnovější video jde nahoru —
      tedy NAD ni. Data byla v pořádku, jen mřížka zůstala o kartu níž. Mřížka, která byla úplně
      nahoře, proto při změně první karty požádá o začátek (`rememberTopStickyGridState`,
      `requestScrollToItem` v kompozici jako u nových zpráv v konverzaci); odscrollovaná se
      nehne. Neviditelná kotva jako první položka by šla taky, jen by za ní `spacedBy` nechal
      mezeru a potřebovala by `span` přes řádek.
    - **Zpráva se načte jednou a pamatuje se** (`ContinueWatching.items`, každý odběr zvlášť):
      pozice se za přehrávání zapisuje každých 10 s a seznam by jinak pokaždé četl všechny zprávy
      znovu.
    - **Filtr, dohledání zpráv, odebrání i „Vrátit" jsou jednou** (`ContinueWatching`
      v `:client:video`, testy `ContinueWatchingTest`) a telefon i televize je jen volají;
      platforma dodá úložiště pozic (`VideoPositionList`: telefon `VideoPositions` nad nastavením,
      televize `TvVideoPositions` nad `SharedPreferences`) a UI. Dřív měla televize vlastní
      doslovnou kopii dohledání zpráv a bez filtru zamčených chatů.
      Smazaná zpráva (nebo bez videa) se tiše nevykreslí, pozice zůstane, než ji vytlačí novější.
      Uložené zprávy mají název „Uložené zprávy", ne jméno účtu.
    - **Ověřeno na emulátoru `Plume_Galerie_Fold`**: po 20 s sledování položka v menu
      (`video_positions` nese `source`), řádek „Saved Messages · You · 0:42 / 1:02:08",
      ťuknutí → „Resuming from 0:42", ✕ → prázdný stav a snackbar, Undo → řádek zpátky
      (s novější pozicí). Víc účtů a iOS neověřené.
- **Dvojí ťuknutí do levé / pravé půlky skočí o 10 s** (víc ťuknutí rychle za sebou se sčítá,
  u okraje se ukáže „−20 s"), **podržení pustí video 2×**, dokud prst leží (pilulka „Rychlost 2×"
  nahoře, uložená rychlost se po puštění vrátí). Jen u hrajícího videa na celé obrazovce
  a ne zamčeného. Detektor s dvojím ťuknutím čeká s jednoduchým, jestli nepřijde druhé — proto
  se zapíná jen tam, v galerii by zdržel přepnutí na celou obrazovku.
- **Náhled snímku nad posuvníkem** při tahu (`StoryboardThumb`, testy `StoryboardTest`) ze
  storyboardu, který server sám vyrábí k delším videím (`MessageVideo.storyboards`: JPEG
  s dlaždicemi a mapa). **Formát mapy není nikde popsaný** — převzatý z oficiálního klienta pro
  Android (`VideoSeekPreviewImage.parseStoryBoardMap`): řádky `file=mtproto:…`,
  `frame_width=`, `frame_height=` a pak `čas,x,y` (čas v sekundách s desetinnou částí).
  Stahuje se, až video na celé obrazovce hraje. Kreslí se celý obrázek posunutý a ořezaný na
  dlaždici (Coil v původní velikosti — zmenšený by posunul souřadnice z mapy). Parser mapy
  (`parseStoryboardMap`, `frameAt`) leží v modulu `:client:core`, sdílí ho televize
  (`docs/poznatky/android-tv.md`, „Přetáčení s náhledem snímku").
- **Bez storyboardu jde za prstem samo video** (jen Android, `videoLiveScrubSupported`): během
  tahu je ExoPlayer v režimu přetáčení (`setScrubbingModeEnabled`, Media3 1.8+; zahazuje
  předběhnuté skoky, kodek nevyprazdňuje, zvuk vypne) a každý posun posuvníku je `seekTo`.
  Storyboard server dělá jen k delším videím, takže náhled chyběl právě u krátkých — a ta bývají
  stažená celá. Proč ne `FrameExtractor` (`media3-inspector-frame`) do dlaždice nad posuvníkem:
  potřebuje DRUHÝ dekodér vedle hrajícího videa (na části telefonů jich je málo) a data stejně
  jako přehrávač.
  - **Skáče se jen ve staženém úseku** (`bufferedSpan`, podíl bajtů ≈ podíl času). Skok mimo
    něj by `PartialFileDataSource` přesunul stahování na místo, přes které prst jen přejíždí;
    obraz tam zůstane na posledním snímku, náhled z nestaženého místa nemá z čeho být.
  - **Přehrávání je v režimu POTLAČENÉ** (`PLAYBACK_SUPPRESSION_REASON_SCRUBBING`) a holé
    `exo.isPlaying` by bylo `false`: ikona by po dobu tahu přeskočila na „přehrát" a ovládání by
    se přestalo schovávat. `VideoPlayer.isPlaying` proto v režimu hlásí `playWhenReady`; po
    vypnutí hrající video pokračuje z nového místa samo.
  - **Se storyboardem zůstává dlaždice** (i skok až po puštění): ukáže i nestažené místo.
  - **Během tahu se lišta neschovává** (`seeking` v klíči odpočtu `CONTROLS_HIDE_MS`). Dřív po
    3 s zmizela pod prstem i s posuvníkem, puštění se neohlásilo a režim přetáčení zůstal
    zapnutý — obraz stál, ikona tvrdila pauzu. Pro jistotu ho vypíná i `DisposableEffect`
    posuvníku (`VideoSeekBar`) a stav tahu i režimu (`VideoSeekState`) patří stránce, ne
    posuvníku.
  - **Ověřeno na emulátoru** (`Plume_Barvy`, API 36, 4s testovací video s časovým kódem
    v obraze): snímek odpovídá místu pod prstem tam i zpět, lišta vydrží držení přes 4 s, po
    puštění video hraje dál (i z dohraného stavu). **Neověřené**: rozestahované video (skok
    jen ve staženém úseku) a skutečný telefon.
- **Ověřeno na emulátoru** (Pixel 9, Android 17, software dekodér, hodinové video v kanálu):
  „Pokračuje od 1:38 · Od začátku" po znovuotevření, zápis každých 10 s i při zavření (pozice
  ~29 min po skoku posuvníkem, `app_settings.preferences_pb` přes `run-as`), proužek v bublině
  na polovině, náhled dlaždice nad posuvníkem jede s prstem, dvojí ťuknutí vpravo „+10 s"
  (haptika 26), podržení „Rychlost 2×" (haptika 0). Krátké video (89 s) se nezapsalo, jak má.
  **Jednou se ale pozice po skoku posuvníkem neuložila** (zůstala ta před skokem) a znovu se
  to vyvolat nepodařilo; byl to přetížený emulátor uprostřed sledu gest. Kdyby se to ukázalo
  na telefonu, začít logem v `saveProgress`.
  Že podržení opravdu zrychlí přehrávání, je vidět jen okem (ExoPlayer rychlost nehlásí).

#### Předchozí a Další video

Na televizi přehrávač skáče po videích z fronty (`docs/poznatky/android-tv.md`, „Řada akcí
přehrávače"); telefon, desktop a iOS mají totéž u tlačítka Přehrát/Pozastavit na celé
obrazovce (`VideoCenterControls.kt`).

- **Fronta je `VideoQueue` z `:client:video`, tatáž jako na televizi** (`rememberViewerVideoQueue`
  v `ViewerVideoQueue.kt`): Další, Předchozí do 3 s, historie a odpočet dalšího videa jsou
  jedno pravidlo pro obě. Položkou je id zprávy a prohlížeč frontě dodá své stránky jako zdroj:
  další / předchozí je nejbližší stránka s videem tím směrem, fotky mezi nimi se přeskočí
  (`adjacentVideoIndex` v `:client:ui-model`, testy `MediaQueueTest`), a „pustit" je posun
  pageru. Nová stránka na celé obrazovce se pustí sama jako po přelistování (`active` ve
  `VideoPage`), takže skok nepotřebuje vlastní spouštění. Do prosince 2026 měl prohlížeč vlastní
  model bez historie (`videoSkip`), a s ním i vlastní pravidlo pro spoiler.
- **Předchozí bere napřed historii, teprve pak video před hrajícím** (`VideoQueue.previousOf`;
  televize žádné „před" nemá, fronta jí jede jen dopředu). Po Další se tedy Předchozí vrátí,
  odkud se přišlo, i kdyby mezitím přibyly stránky.
- **Přelistování tahem je pro frontu spuštění zvenčí** (`VideoQueue.follow`, při usazení pageru
  na stránce s videem): fronta stránku vezme za hrající, nespouští ji a historii zahodí — jako
  když televize pustí video z karty. Stránka, na kterou fronta sama skočila, nic nemění.
- **Video se spoilerem se tlačítkem nepřeskakuje** — prohlížeč ho nechá zakryté do odkrytí;
  přeskakuje ho jen odpočet (`VideoQueue.playsAlone`, viz níž).
- **Skáče se i z hrajícího videa**, přestože listování tahem je u něj vypnuté (`pagerScroll`):
  tlačítko je vědomá volba, ne sjetý tah. Zamčené video ne (`controlsLocked`), ovládání je tam
  stejně schované.
- **Předchozí do 3 s přehrávání skočí na předchozí video, potom vrátí hrající na začátek**
  (`restartsInsteadOfPrevious` z `:client:ui-model`, totéž pravidlo jako televize a hudba).
  Proto je Předchozí aktivní vždycky; Další zešedne, když za videem v načtených stránkách
  žádné není (`skipFor`). Když v načtených stránkách jiné video není vůbec, zůstává samotné Přehrát.
  **Na emulátoru se okno tří vteřin těžko trefuje**: pozice je čas videa, takže na rychlosti
  1,5× uběhnou za dvě vteřiny a ťuknutí přes `adb` trvá skoro tolik. Ověřuje se v pauze
  (Předchozí vrátí na 0:00, druhé Předchozí skočí).
- **Klávesy Shift+N / Shift+P a mediální Další / Předchozí** jdou přes `VideoSkip`, tedy
  tutéž frontu jako tlačítka (viz „Myš a klávesnice"). Stránka si `VideoSkip` čte přes
  `rememberUpdatedState`: prohlížeč ho skládá znovu s každou kompozicí a sběr povelů se kvůli
  tomu nerestartuje (povel vyslaný mezi dvěma odběry by se ztratil).
- **Cíl se hledá až při dotazu, podle id zprávy** (`nextOf` / `previousOf` fronty nad
  aktuálním seznamem stránek): prohlížeč mezitím mohl dotáhnout starší stránky na začátek
  a index spočítaný při kompozici by mířil jinam.
- **Vzhled je M3 Expressive skupina tlačítek** (`ActionButtonGroup`): stisknuté tlačítko se
  roztáhne a sousedé uhnou, Předchozí a Další se při stisku z kruhu zaoblí do čtverce
  (`IconButtonDefaults.shapes()`, velikost „medium" 56 dp). Přehrát (96 dp) si nechává tvar,
  který nese stav — sušenka pozastaveno, kruh hraje (`ShapeMorphs.Rest`); ve skupině se při
  stisku jen roztáhne jako ostatní.
- **Po dohrání se další video pustí samo po šesti vteřinách odpočtu.** Odpočet je JEDNA logika
  pro všechny přehrávače (`UpNextCountdown` v `:client:video`, testy `UpNextCountdownTest`
  ve virtuálním čase): kdy začne (dohrání, je-li kam), zrušení (dohrané video pak stojí, znovu
  až s dalším dohráním), pustit hned, délka `UP_NEXT_MS`, plynulý průběh (stav po 16 ms).
  Časovač běží ve scope obrazovky, takže kdo odpočet zahazuje (jiná stránka, jiné video), volá
  `cancel` — jinak by cíl pustil i po odchodu. Prstenec čte stav až při kreslení. Televize
  z něj kreslí kartu dalšího videa, prohlížeč prstenec kolem Další a pilulku „Další video za 5 s
  · Zrušit" na místě „Pokračuje od…" (`VideoActionPill`, obě z jedné komponenty). Platforma
  dodává jen cíl (televize žádost z fronty, prohlížeč skok pageru) a kdy smí běžet. **Dřív měla
  televize vlastní odpočet** (`delay` a vlastní počítadlo v kartě); první verze telefonu ho
  napsala znovu podle ní, a to je přesně to rozjíždění logiky po platformách, kterému má sdílená
  vrstva bránit — proto se odpočet přesunul do modulu a televize ho bere taky.
- **V prohlížeči běží odpočet jen na vybrané stránce na celé obrazovce**, ne v okénku obrazu
  v obraze a ne se zamčeným ovládáním (pilulka by nebyla vidět a video by přeskočilo bez
  varování) — `rememberUpNextOnEnd` v `ViewerVideoQueue.kt`. Odpočet je fronty (`VideoQueue.upNext`,
  jeden pro celé sledování); stránka mu jen hlásí dohrání a kdy smí běžet. Nepatří ovládání:
  schované ovládání ho nesmí zastavit. Odlistování nebo Další/Předchozí odpočet zruší (výměna
  položky fronty), přehrát znovu taky (video už není dohrané).
- **Samo se pouští jen video bez zakrytí** (`VideoQueue.playsAlone`: `showsUncovered`
  z `:client:ui-model`, nebo spoiler už odkrytý v tomhle prohlížeči); zakryté video odpočet
  přeskočí a vezme další za ním. Tlačítko Další vede i na zakryté — to je volba uživatele,
  prohlížeč ho nechá zakryté do odkrytí. Televize zakrytá videa do fronty nedává vůbec
  (`videoQueue`), takže jí pravidlo nic nemění.
- **Ověřeno na emulátoru** (Pixel 10, Android 17, 12. 12. 2026, kanál s hodinovými videi):
  Předchozí v pauze na začátku skočí na video před hrajícím, pozdě ve videu vrátí na 0:00,
  Další z něj vrátí zpět, Předchozí potom vezme video z historie; po dohrání prstenec kolem
  Další a pilulka „Další video za 2 s · Zrušit“, pak samo další video. **Neověřené**: přeskočení
  zakrytého videa odpočtem (jen test `VideoQueueTest`), přelistování tahem (zahození historie),
  klávesy a desktop.

#### Kvalita videa

Server k delším videím sám vyrábí menší kvality (`MessageVideo.alternativeVideos`, TDLib
`alternativeVideo`: rozměry, kodek, soubor s videem a HLS seznam). Doména je nese jako
`MessageMedia.Video.alternatives` (`VideoQuality`), výběr je čistá funkce `pickVideoQuality`
v modulu `:client:video` (testy `VideoQualitiesTest`), čip a nabídka `VideoQualityChip`. Výběr
i dekodér pro Android (`mediaCodecVideoDecoder`) sdílí televize (viz „Modul :client:video"
a `docs/poznatky/android-tv.md`, „Kvalita videa").

- **Každá kvalita je samostatný soubor s vlastním `fileId`** a hraje se stejnou cestou jako
  původní: stahování + streamování z rozestavěného souboru. **HLS seznam se na Androidu nečte**
  (ExoPlayer fragmentované MP4 zvládne sám), **iOS ho potřebuje** — viz „HLS na iOS". Přehrává se
  ale vždycky jen zvolená kvalita: přepínání podle propustnosti by chtělo hlavní seznam se všemi
  kvalitami a stahování víc souborů naráz.
- **Server posílá každou velikost DVAKRÁT, v AV1 (`av01`) a v h264.** Změřeno na kanálu:
  720p AV1 720 MB, 720p h264 975 MB, původní 901 MB — **h264 bývá větší i než původní**.
  Nabídka nechá z každé velikosti jednu: napřed tu s HARDWAROVÝM dekodérem, pak menší soubor
  (`videoDecoder`: Android `MediaCodecList` + `isHardwareAccelerated`, starší systém podle jména
  `OMX.google.` / `c2.android.`; iOS pevná tabulka h264/h265; desktop nic). Softwarové AV1 by
  na telefonu bez podpory v čipu hodinu videa táhlo z baterie. Nedekódovatelná kvalita se
  nenabízí vůbec. Původní soubor se nefiltruje (kodek o něm TDLib neříká).
- **„720p" je kratší strana** (`VideoQuality.lines`): video na výšku 720 × 1280 je 720p.
- **Automatika = strop podle úrovně automatického stahování** (`AutoDownloadLimits.maxVideoLines`:
  Vypnuto 360p, Úsporně 480p, Běžně 720p, Naplno bez stropu). Výchozí tedy: Wi-Fi rozlišení
  původního souboru, mobilní data 720p, roaming a spořič dat 480p. Pod stropem nejlepší kvalita,
  při shodě rozměrů přepočítaná před původní; nevejde-li se nic, nejmenší. **Už stažený původní
  soubor vyhrává vždycky** — nic nestojí (`FileRepository.observe`, nic nestahuje).
- **Bez stropu (Wi-Fi) hraje přepočítaná ve stejném rozlišení jako původní**, a jen když taková
  není, původní soubor. Server přepočítané dělá pro streamování a rozbíhají se hned; původní
  soubor je, jak ho odesílatel nahrál, a některé se streamují špatně (viz níž, 655MB video
  přes minutu). Rozdíl v obraze je při stejném rozlišení nepostřehnutelný, oficiální klienti
  streamují přepočítané taky. **Nižší rozlišení se na Wi-Fi nebere** (původní 1080p a přepočítané
  nejvýš 720p = hraje původní) — to už by vidět bylo. Původní zůstává v nabídce na ruční volbu.
  Daň: přepočítaná h264 bývá větší než původní; na Wi-Fi to nevadí. Dřív (#740) hrála na Wi-Fi
  vždycky původní. **Než `observe` odpoví, jestli je původní stažený, vybere automatika na
  okamžik přepočítanou** i u staženého videa (v logu `VideoQuality` dva řádky po sobě). Stahovat
  se nezačne, dokud stránka nehraje na celé obrazovce, takže to nic nestojí; kdyby video hrálo
  dřív, než odpověď dorazí, přepne se na původní a rozstahovaná kvalita se zruší.
  Ověřeno na emulátoru (Wi-Fi): nestažená videa hrají 720p AV1 a 901MB video se rozběhlo do pár
  vteřin, stažená (40 MB, 438 MB, 655 MB) hrají původní. **Na iOS platí totéž až od HLS**
  (`videoFragmentedStreamingSupported`); do té doby tam automatika na Wi-Fi zůstávala u původního
  souboru, protože přepočítaná by se stahovala celá. AV1 iOS nenabízí, takže tam hraje h264.
- **Automatika se přepočítá i za běhu**: Wi-Fi → mobilní data uprostřed videa přepne na menší
  kvalitu a naopak. Opuštěná kvalita se PŘESTANE STAHOVAT (`cancelDownload`, jen je-li
  rozstahovaná) — jinak by přepnutí na mobilních datech nic neušetřilo, TDLib stahuje dál,
  i když odběr skončil.
- **Ruční volbu drží prohlížeč, ne stránka** (jako ztlumení, `rememberSaveable` se
  `VideoQualityChoiceSaver`): platí pro další videa, dokud je prohlížeč otevřený, a neukládá se.
  Je to POPIS kvality (Automaticky / Původní / „480p"), ne soubor — jiné video má jiné soubory;
  chybí-li 480p, bere se nejbližší nižší.
- **Výměna uprostřed přehrávání** (`VideoLoadController`, klíč souboru ve `VideoSourceInput`): dokud nový soubor nemá na disku
  nic, hraje dál starý; pak tentýž přehrávač dostane nový zdroj, skočí na pozici, kde starý
  zrovna byl, a hrál-li, hraje dál (pozastavené zůstane stát). Přehrávač ani povrch se
  nezakládají znovu, takže zůstane obraz v obraze, rychlost i ztlumení (zapisují se po každé
  výměně, klíč `loadedKey`). Do rozběhnutí se točí průběh uprostřed místo tlačítka.
- **Past: `produceState` si stav pamatuje BEZ klíče.** Klíč restartuje jen producenta, takže po
  výběru jiné kvality vracel ještě pár snímků stav STARÉHO souboru. Stránka tak založila zdroj
  streamu s cestou a velikostí starého souboru a stahováním nového: nová kvalita se žádala na
  offsetu za koncem svého souboru (653 MB u 452MB souboru = konec `mdat` původního) a po
  výměně opačným směrem procházel přehrávač fragmenty AV1 jako původní soubor. Zdroj je proto
  obalený `key(chosenId)`. Kdo stav souboru klíčuje, ať klíčuje celou skupinu, ne `produceState`.
  Totéž mělo `rememberStoryboard` (náhled snímků nad posuvníkem): s `value != null` by jiné video
  na témže místě ukazovalo snímky předchozího. Prohlížeč to nespustí (stránka pageru patří jedné
  zprávě), stav je přesto `remember(storyboard)`.
  Na to, který soubor se čte, přišla hlavička `run-as … dd if=files/tdlib-files/temp/<n>`
  (`ftyp … avc1` a délka `mdat`) proti logu `Files` („se přesouvá na …").
- **Otevřená nabídka drží ovládání na očích** — schovaná lišta by ji vzala s sebou.
- **Některé původní soubory se streamují špatně** a s kvalitou to nesouvisí: 655MB video mělo
  `mdat` napřed, `moov` na konci a zvuk daleko od obrazu, takže TDLib přeskakoval mezi začátkem
  a 560 MB a rozběhnutí trvalo přes minutu (i při čerstvém otevření, bez výměny). Přepočítané
  kvality server dělá pro streamování (fragmentované MP4) a rozbíhají se hned.
- **Ověřeno na emulátoru** (Pixel 9, Android 17, software dekodér, kanál s hodinovými videi):
  čip „720p" v liště, nabídka (Automaticky · Podle sítě: 720p, Původní · 418 MB, 720p 260 MB,
  480p 124 MB), přepnutí hrajícího videa na 480p a zpět bez ztráty pozice (31:51 → hraje dál),
  přepnutí pozastaveného (zůstane na 1:36), Wi-Fi vypnutá (`svc wifi disable`) → automatika
  vybrala 720p AV1 místo 655MB původního, Wi-Fi zapnutá za běhu → přepnutí na původní
  a „Ruším stahování" u 720p v logu `Files`. Emulátor bez hardwarového dekodéru má AV1 i h264
  softwarově, takže tam vyhrává menší AV1; **přednost hardwarového dekodéru je ověřená jen
  testy**. **Na iOS** se nabízí jen h264 (AV1 se tam nedekóduje) a přepočítaná kvalita se
  stahuje celá (viz „Streamování na iOS"). Emulátor při softwarovém dekódování 720p sypal systémová ANR („Process system isn't
  responding") — přetížený hostitel, ne aplikace.

#### Reklamy ve videu

Video z kanálu na celé obrazovce může mít reklamy (`getVideoMessageAdvertisements`, jen když
`messageProperties.canGetVideoAdvertisements`). [Specifikace
reklam](https://core.telegram.org/api/sponsored-messages) je chce ukázat jako malý rámeček nad
přehrávačem: postupně, první po `start_delay`, další `between_delay` po skrytí předchozí, každou
nejvýš `max_display_duration`; zavřít ji uživatel smí až po `min_display_duration`.

- **Čas je čas PŘEHRÁVÁNÍ.** Pozastavené video, galerie i zavřený prohlížeč časovače stojí —
  příklad ve specifikaci to počítá právě tak. Plán (`VideoAdSchedule`, testy
  `VideoAdScheduleTest`) proto dostává jen úseky, kdy video hrálo; tiká `VideoAdRotation` po
  250 ms, dokud platforma hlásí hrající video (`setPlaying`; telefon z `onVideoPlaying`).
- **Kdy se která reklama ukáže, je jedna logika pro telefon i televizi**: `VideoAdRotation`
  v `:client:video` (načtení, plán, zhlédnutí, kliknutí, zavření po minimu, držení). Telefon
  ho obaluje `ViewerVideoAds` jen kvůli nahlášení (`ReportFlow` je ve `shared`), televize ho
  drží v `TvVideoPlayback.ads` — viz „Reklamy v přehrávači" v `docs/poznatky/android-tv.md`.
- **Plán patří prohlížeči, ne videu.** Další video téhož kanálu se na reklamy neptá znovu a plán
  nezačíná od nuly (specifikace). Video bez reklam se zkusí jen jednou.
- **Zhlédnutí jde, jakmile se rámeček ukáže**, jednou za reklamu — rámeček ukazuje text celý,
  neořezaný. **Ťuknutí** nahlásí kliknutí (`clickVideoMessageAdvertisement`) a odkaz otevře
  konverzace pod prohlížečem, stejně jako tlačítko reklamy s videem (prohlížeč se zavře).
- **✕ má místo od začátku**, do minima je jen neviditelné. Dokud chybělo, stál na jeho místě ⋮
  a s příchodem ✕ uskočil; ťuknutí na ⋮ pak trefilo reklamu a otevřelo inzerenta.
- **Otevřená nabídka, informace o sponzorovi nebo průvodce nahlášením reklamu drží** — čas
  mezitím stojí. Bez toho se reklama po maximu skryla i s nabídkou, kterou uživatel právě četl.
- **„Informace o sponzorovi" jsou v ⋮** (kdo platí, na čem je reklama založená), ne v rámečku:
  nad videem by dlouhý text zakryl obraz. Nahlásit jen tam, kde to TDLib dovolí
  (`canBeReported`); průvodce je týž jako u reklamy v kanálu, nahlášená reklama zmizí hned.
- **Video na emulátoru hraje jen se softwarovým dekodérem** (`emulator … -feature
  -HardwareDecoder`); s hardwarovým padá `MediaCodec … error 14` a „Video se nepodařilo
  přehrát" — a reklamy se pak neukážou vůbec, protože čekají na přehrávání.
- **Ověřeno na emulátoru** v kanálu BBC Russian: server hlásí `canGetVideoAdvertisements = true`
  a dotaz projde, ale reklamu zatím nevrátil. Zbytek s dočasně podstrčenými dvěma reklamami:
  první po 3 s přehrávání, skrytá po maximu, druhá po mezeře (snímky s časem zařízení), ✕ až
  po minimu, zavření, ⋮ s informacemi o sponzorovi (reklama mezitím drží), ťuknutí otevřelo
  odkaz a server přijal zhlédnutí i kliknutí, nahlášení skončilo hláškou „Tahle reklama už není
  k dispozici" (podstrčenou reklamu server nezná). **Skutečná reklama od serveru, fotka
  inzerenta, iOS a desktop ověřené nejsou.**

### Samolepky na fotce

Fotka nebo video se samolepkami (`Photo.hasStickers`, `Video.hasStickers`) má v ⋮ prohlížeče
**Samolepky na fotce** (`getAttachedStickerSets`). Jediná sada se otevře rovnou
(`StickerSetSheet`), víc se nabídne sheetem se seznamem (`AttachedStickerSetsSheet`), žádná =
hláška.

- **Hledá se podle NEJLEPŠÍ varianty** fotky (`fullFileId`) — té, kterou ukazuje prohlížeč.
  Samolepky nalepil odesílatel v úpravě fotky, takže jsou ve všech velikostech stejné.
- **Položka jen u médií s příznakem**: bez něj by u každé fotky slibovala něco, co tam není.
- **Ověřeno na emulátoru pokusným buildem** (příznak vynucený u fotky v Uložených): skutečné
  `getAttachedStickerSets` na fotce bez samolepek vrátí prázdný seznam → hláška; s podstrčenými
  dvěma nainstalovanými sadami sheet se seznamem (název, počet, obálka) a ťuknutí otevřelo sadu.
  Fotka se skutečnými samolepkami od odesílatele ověřená NENÍ — testovací účet žádnou nemá.

### Text z fotky

⋮ → „Text z fotky" rozpozná text v otevřené fotce, celé v telefonu: ML Kit z Play služeb na
Androidu, Vision na iOS (`core/ocr`, `TextRecognizer`). Bloky se zvýrazní přímo na snímku
(`PhotoTextHighlights`) a na místě pruhu reakcí vyjede panel s textem (`PhotoTextPanel`) — úsek
jde vybrat, „Kopírovat vše" zkopíruje celý. Ťuknutím na řádky ve fotce jde vybrat jen některé:
panel pak ukazuje a „Kopírovat výběr" kopíruje jen je (`PhotoText.selected`).

- **Knihovna jen v `core/ocr`**, zbytek aplikace vidí `RecognizedText` — jako u `core/ai`.
- **ML Kit z Play služeb (`play-services-mlkit-text-recognition`), ne přibalený model.** Přibalený
  (`com.google.mlkit:text-recognition`) by APK zvětšil o ~4 MB na ABI. Model si Play služby
  stáhnou hned po instalaci, protože to manifest aplikace žádá (meta-data
  `com.google.mlkit.vision.DEPENDENCIES` = `ocr`); dokud stahování neskončí, rozpoznání selže
  a uživatel dostane „zkus to za chvíli" (`null` z `recognize`), ne „na fotce není text".
- **Latinka stačí na češtinu** — ověřeno na emulátoru: „Káva s mlékem 89 Kč", „Děkujeme za
  návštěvu!" i s háčky a čárkami.
- **Rozpoznává se OSTRÁ verze** (`fullFileId`), stažená tímtéž `prepare` jako uložení; po dobu
  stahování a rozpoznání točí ⋮ (`MediaTask.Text`). Ve zmenšenině z bubliny drobné písmo
  nepřečte ani model. Obrázek se dekóduje zmenšený na 2048 bodů — víc rozpoznání nepomůže.
- **Rozpoznává se po ŘÁDCÍCH, ne po blocích** (`RecognizedLine`). Blok z ML Kitu je odstavec —
  na účtence by jedno ťuknutí vybralo pět položek i s cenami; Vision vrací řádky sám, takže
  `block.lines` z ML Kitu dává obě platformy na stejnou úroveň. Daň: text ve dvou sloupcích
  se v celém textu prokládá řádek po řádku (řádky na stejné výšce spojí `readingRows`). Na
  účtence je to naopak správně („Káva 89 Kč"), a sloupec si uživatel teď vybere ťukáním.
- **Výběr řádku se pozná až při zvednutí prstu a spotřebuje se jen to zvednutí**, dotyk sám
  zůstává volný. Gesta stránky (`ZoomableMediaPage`, rodič) dostávají pohyb dál: štípnutí,
  posun přiblížené fotky, zavírací tah i listování začaté na řádku fungují a ťuknutí na řádek
  se tím zruší (pohyb spotřebují ony). Spotřebované zvednutí zruší ťuknutí stránky, takže
  výběr nepřepne celou obrazovku. Daň: dvojité ťuknutí NA ŘÁDKU nepřibližuje, jen řádek dvakrát
  přepne — vedle řádků přibližuje dál. Ťuknutí na řádek se trefuje s přesahem 12 dp a vyhrává
  nejbližší řádek, drobné písmo by jinak přesně trefit nešlo.
- **Barva vybraného řádku je barva výběru textu** (`LocalTextSelectionColors`), stejná jako při
  výběru úseku v panelu — oboje je „vybraný text".
- **Čtečka obrazovky** dostane každý řádek jako zaškrtávací prvek s jeho textem (neviditelné
  boxy na místě řádků nad `Canvas`). `uiautomator` je ukáže jako `checkable` s `checked`.
- **Souřadnice bloků jsou podíly rozměrů obrázku** (0–1, počátek vlevo nahoře). Zvýraznění leží
  UVNITŘ karty se snímkem, která má poměr stran fotky, takže se s ní přibližuje a posouvá bez
  přepočtu. Vision má počátek VLEVO DOLE — převrací se při převodu.
- **Výřezy do závoje kreslí `BlendMode.Clear` a ten potřebuje `CompositingStrategy.Offscreen`**,
  jinak by vymazal i fotku pod závojem.
- **Pořadí čtení si dělá aplikace** (`readingRows`, testy `RecognizedTextTest`): Vision vrací
  řádky v pořadí, jak je najde. Bloky na jednom řádku spojí mezera, řádky zalomení — napoprvé
  byl mezi každým blokem prázdný řádek a z účtenky „Káva s mlékem / 89 Kč" vyšly dva odstavce.
- **Panel, ne modální sheet**: sheet by fotku zakryl závojem a zvýraznění, podle kterého
  uživatel pozná, co se přečetlo, by nebylo vidět.
- **Jen když jde fotku uložit** (`canSave`): v chatu se zakázaným ukládáním by text z fotky
  obešel tutéž ochranu. Video ani mizející médium položku nemají.
- **Odlistování text zahodí** (`onPageChanged`): zvýraznění patří fotce, a po návratu by
  překvapilo.
- **Ověřeno na emulátoru Fold** (Android 17, Play služby): fotka od testovacího bota, zvýraznění,
  panel, kopírování (snackbar i systémový náhled schránky), zavření křížkem, odlistování.
  **iOS jen přeložené; release s R8 neověřený** (ML Kit nese vlastní keep pravidla).
- **Výběr řádků ověřený na emulátoru Pixel 7** (Android 16, Play služby) na účtence od
  Notifikátoru: řádky položek a cen zvlášť, výběr a zrušení ťuknutím (haptika 21 / 22),
  „Kopírovat výběr" (systémový náhled schránky „89 Kč"), Zrušit výběr, ťuknutí vedle řádku
  přepne celou obrazovku a výběr jde i v ní, vodorovný tah začatý na řádku odlistuje bez
  výběru, uzly pro čtečku. **Štípnutí začaté na řádku se přes adb ověřit nedá; iOS jen
  přeložené.** Rámeček řádku od ML Kitu občas ukrojí první znak („K", „4") — přepočet
  souřadnic to podle všeho není (obrázek se nezmenšoval), ale ověřené to není.

### Popis fotky

⋮ → „Popsat fotku" napíše model v telefonu (Gemma 4, `OnDeviceAi.describeImage`) dvě až čtyři
věty o tom, co je na fotce — pro toho, kdo ji nevidí. Panel (`PhotoDescriptionPanel`) vyjede na
místě pruhu reakcí stejně jako text z fotky; oba naráz nejsou, nový zavře starý. Jádro
(obrazový vstup, prompt) je v `ai-v-zarizeni.md`, „Popis fotky (obrazový vstup Gemmy)".

- **Nabízí se jen se zapnutou AI v zařízení a připravenou Gemmou** (`canDescribePhoto` ve stavu,
  sleduje se — model se může dostahovat, zatímco je prohlížeč otevřený). Gemini Nano přes ML Kit
  obraz nebere. Jen u fotky, a jen když jde uložit — stejné omezení jako text z fotky, popis by
  obešel zákaz ukládání.
- **Ostrá verze fotky** tímtéž `prepare` jako uložení; po dobu stahování točí ⋮
  (`MediaTask.Describe`), psaní modelu už ukazuje panel („Prohlížím fotku…" a pak přibývající
  text). Zavření panelu nebo odlistování popis ZRUŠÍ (`describeJob`); průběh na místě ⋮ po
  zrušeném stahování uklidí `prepare` samo.
- **Dopsaný popis čte čtečka sama** (`liveRegion` až po dopsání, ne během psaní — přírůstky by
  ji přerušovaly).
- **Ověřeno na emulátoru Fold** (Gemma 4 E2B, CPU): tapeta s krajinou popsaná za ~13 s i
  s přenačtením enginu s obrazem, snímek obrazovky s už načteným enginem rychleji; kopírování,
  zavření a zavření při přelistování. Čtečka obrazovky neověřená.
- **Hotový popis se ukládá** (`PhotoDescriptions`, `AppSettings.storedPhotoDescriptions`, nejvýš
  300, po účtech jako přepisy hlasovek) a má dvě použití:
  - **fotka v bublině ho dá čtečce obrazovky místo slova „Fotka"** (`LocalPhotoDescriptions`,
    poskytuje `ConversationContent`, čte jednotlivá fotka i dlaždice alba). Popis se dělá jen na
    vyžádání — model na každou fotku v seznamu by pálil baterii a AICore ho stejně pustí jen
    v popředí;
  - **prohlížeč ho příště ukáže hned**, bez modelu (u Gemmy na CPU desítky vteřin).
  - Jen u fotky ZPRÁVY — profilovky, příběhy a média ankety či článku id zprávy nemají.
  - **Ověřeno na Foldu**: popis snímku obrazovky v Uložených, po zavření prohlížeče má fotka
    v bublině v `uiautomator` `content-desc` celý popis, po restartu aplikace taky, a druhé
    „Popsat fotku" ukáže popis do 2 s. **TalkBack neověřený.**

### Popisy na pozadí a hledání fotek podle obsahu

Nastavení → AI v zařízení → „Popisovat fotky na pozadí" (`AppSettings.backgroundPhotoDescriptions`,
výchozí vypnuto): na nabíječce model popíše nové fotky z chatů (`BackgroundPhotoDescriber`)
a hledání v seznamu chatů je pak najde v bloku „Fotky podle obsahu" („pes na pláži", „muž
v kostýmu"). Popisy jdou do téhož úložiště jako „Popsat fotku" (`PhotoDescriptions`, strop
zvednutý na 500), takže je prohlížeč ukáže hned a čtečka je přečte u fotky v bublině.

- **Jen Android** (`backgroundPhotoDescriptionsSupported`): periodická úloha WorkManageru
  (`PhotoDescriptionWorker`, šest hodin, `requiresCharging` + `batteryNotLow`). Gemma běží
  v procesu aplikace, takže jí pozadí nevadí; Gemini Nano obraz nebere a AICore by inferenci
  na pozadí stejně nepustil. Volba se nabízí, jen když připravený model umí obraz
  (`canDescribeImage`).
- **Úlohu řídí `PhotoDescriptionSchedule`** (Koin `createdAtStart`), který sleduje volbu:
  zapnutí = `enqueueUniquePeriodicWork(KEEP)`, vypnutí = zrušení. **Rušit se smí jen po
  skutečném vypnutí** — `StateFlow` nastavení má do načtení DataStore výchozí `false` a každý
  start procesu by úlohu zrušil a posunul jí plán.
- **Dávka je malá** (10 fotek ze 100 nejnovějších, `ChatRepository.recentPhotos` =
  globální `searchMessages` s filtrem fotek; tajné chaty TDLib neprochází). Popsané se
  přeskočí. Na emulátoru (Gemma na CPU, GPU tam nejde) trvalo 10 popisů asi dvě minuty.
- **Hledání je lokální**, jako u záložek: bez diakritiky, i uprostřed slova; filtr druhu
  obsahu „Fotky" blok nechá (tam patří nejvíc), ostatní filtry a hashtag ho vypnou.
- **Ověřeno na emulátoru (Fold, Gemma, hlavní účet)**: zapnutí volby zařadilo úlohu
  (`dumpsys jobscheduler`: čeká na `CHARGING`), po `dumpsys battery set ac 1` se spustila
  sama a popsala 10 fotek, hledání „muz" našlo tři v bloku „Fotky podle obsahu", ťuknutí
  otevřelo kanál na příspěvku; vypnutí volby úlohu zrušilo. Emulátor se po
  `dumpsys battery reset` vrací ke skutečnému stavu. **Neověřené:** skutečný telefon
  na nabíječce (kdy přesně systém úlohu pustí) a delší provoz.

## Galerie přes všechny chaty

Menu účtu → **Fotky a videa** (`GalleryRoute`, přes celou plochu jako Rozkoukaná videa): fotky
a videa ze všech chatů v jedné mřížce od nejnovějších, rozdělené po měsících, u videa délka.
Ťuknutí otevře prohlížeč, podržení nabídne „Zobrazit v chatu" (`GalleryScreen`,
`GalleryViewModel`, testy `GalleryViewModelTest`).

- **Zdroj je `searchMessages` s filtrem fotek a videí a prázdným dotazem**
  (`ConversationRepository.galleryMedia`, stránka 60). Hlavní seznam i archiv dohromady;
  hledání napříč chaty `ChatRepository.searchMessages` se nehodí, vrací jen text bez médií.
  Zpráva se převádí jako ve sdílených médiích (`toChatMessage`) a **mizející média vypadnou**
  (`isLastingVisualMedia`). Tajné chaty `searchMessages` nepokrývá vůbec.
- **Stránka smí po filtru vyjít prázdná** (samá mizející média); konec je jen prázdný
  `nextOffset`. Prázdná stránka proto rovnou dotáhne další (nejvýš tři po sobě).
- **Klíč dlaždice obsahuje chat** (`chatId:messageId`): id zpráv se mezi chaty opakují a stejně
  i odhalení spoileru — proto vlastní sada odhalených v galerii, ne `RevealedSpoilers`, které
  znají jen id zprávy. Táž zpráva na hranici stránek se neopakuje.
- **Zamčené chaty galerie neukazuje** (`AccountSettings.lockedChats`, jako hledání fotek podle
  obsahu). Filtruje se při zobrazení, takže zamknutí se projeví hned; dokud se sada čte, galerie
  neukáže nic, aby zamčená fotka neprobleskla.
- **Přes celou plochu, ne seznamový panel** (`EntryPane.None`, od prosince 2026): ťuknutí
  nenaplní detail, médium jde do prohlížeče přes celou plochu, takže vedle 360dp mřížky zůstávala
  konverzace otevřená předtím nebo „vyber chat vlevo" (viz Rozkoukaná videa). Mřížka nemá strop
  šířky, dlaždic přibývá se šířkou okna; strop `ContentWidth.Reading` mají jen prázdný stav a chyba.
- **Prohlížeč listuje médii jednoho chatu** — toho, odkud fotka je (`MediaRoute` jako ze
  sdílených médií). Prohlížeč přes víc chatů by potřeboval vlastní zdroj položek s chatem
  u každé (`ViewerItem` chat nenese) — zatím ne.
- **Po chybě další stránky se nedotahuje samo**, jen tlačítkem v patičce: mřížka u konce už
  stojí a bez sítě by se zkoušelo dokola.
- **Kalendář ani rychlé rolování po měsících nemá.** Obojí (`getChatMessageCalendar`,
  `getChatSparseMessagePositions`) je jen pro jeden chat.
- **Ověřeno na emulátoru jen textovým výpisem** (`uiautomator`): emulátor `Plume_Galerie_Fold`
  je na skutečném účtu a snímky by ukázaly fotky z chatů lidí. Položka v menu, nadpis měsíce,
  dlaždice fotek a video s délkou, nabídka „Zobrazit v chatu" a otevření prohlížeče. Plynulost
  rolování ani dotahování dalších měsíců ověřit nešlo: emulátor kreslil i seznam chatů
  s mediánem 250 ms na snímek (GPU 4,9 s) a záplava 90 švihů skončila ANR (čekání na dotyk) —
  galerie byla s 300 ms na tom stejně. Vzhled a plynulost zbývá ověřit na telefonu.

## Spoilery a mizející média

- **Kdy je médium zakryté, je jedno pravidlo pro telefon, televizi i hodinky** (`MediaCover`,
  `mediaCover`, `hasSpoilerCover`, `showsUncovered` v `ui-model/MediaCover.kt`, testy
  `MediaCoverTest`): spoiler i citlivý obsah u fotky, videa a GIFu, mizející vždy. Náhledy, kde
  uživatel nic neodkrývá (citace, pruh připnutých, pás prohlížeče, galerie, kalendář, hodinky,
  pozadí na televizi), berou `showsUncovered`. Do prosince 2026 to skládalo každé místo samo
  a rozcházelo se: pruh připnutých citlivou fotku ukázal a bubliny na telefonu se spoléhaly na to,
  že `core` vede citlivé médium i jako spoiler (u placeného média to neplatí).

Dva různé mechanismy TDLib. **Spoiler** (`hasSpoiler`) je jen rozmazání, fotka v historii zůstává
a ťuknutí ji odkryje. **Mizející médium** (`selfDestructType`: jednorázové zhlédnutí nebo časovač)
se otevírá rovnou na celou obrazovku bez listování a po zhlédnutí nebo odpočtu ho TDLib vymění
za `MessageExpiredPhoto` / `MessageExpiredVideo`.

- **Mizení se nabízí jen jedné příloze v soukromém chatu** (`selfDestructAllowed`
  v `StagedAttachments.kt`, testy `StagedAttachmentsTest`). Jinde TDLib odpoví „Messages can
  self-destruct only in private chats" (ověřeno `libtdjsonjava.so`) — a to až po odeslání.
  Dokud to hlídané nebylo, výběr režimu nabízel časovač i ve skupině a v kanálu.
- **Z alba mizení VIDITELNĚ zmizí** (`dropForbiddenSelfDestruct`, snackbar). Kdo k mizející
  fotce přidá druhou, dostane album; tiché přepnutí až při odeslání by poslalo trvale fotku,
  o které si odesílatel myslel, že zmizí.
- **Zbývající čas je od TDLib, ne délka časovače** (`ChatMessage.selfDestructIn`, čte se po
  `openMessageContent`). Odpočet běží od prvního otevření — i na jiném zařízení nebo před
  restartem — a `SelfDestructTimers` drží jen paměť procesu. Začít znovu od plné délky by obsah
  ukázalo déle, než odesílatel dovolil; proto `startTimer` odpočet umí zkrátit, prodloužit ne.
- **Vlastní odeslané mizející médium se u odesílatele nespotřebovává.** Odpočet patří příjemci;
  dokud se spouštěl i odesílateli, viděl u své zprávy „vypršelo", i když ji příjemce ještě
  neotevřel — a po restartu zase fotku, protože se to pamatovalo jen v paměti.
- **Prohlížeč s mizejícím médiem má `FLAG_SECURE`** (`SecureScreen`): snímek obrazovky vyjde
  černý a obsah se neukáže ani v přehledu úloh. iOS snímky zakázat neumí, tam je `SecureScreen`
  prázdné.
- **Mizející média nejsou v listování prohlížeče** (`visualMedia` je vyřazuje), nemají v něm
  reakce, sdílení ani uložení, a notifikace k nim nepřikládá obrázek — stejně jako ke spoileru.
- **Časovač u videa NENÍ to, co nastavil odesílatel.** TDLib ho při přijetí prodlouží aspoň na
  délku videa + 1 s (`ttl.ensure_at_least(get_message_content_duration(…) + 1)`
  v `MessagesManager.cpp`), a `MessageSelfDestructTypeTimer` už nese prodlouženou hodnotu.
  Video délky 6 s se 3s časovačem má v odznaku 7 s — to je správně, chyba to není. Délku
  videa zapisuje do zprávy odesílatel.
- **A délku TDLib zaokrouhluje NAHORU** (`std::ceil(video->duration_)` v
  `DocumentsManager.cpp`; server ji posílá s desetinami). Oficiální klient ji ukazuje
  zaokrouhlenou dolů, takže u videa, které má u odesílatele „▶ 3s" (ve skutečnosti 3,x s),
  vyjde u příjemce časovač 5 s: 4 + 1. Obě „sekundy navíc" jsou tedy od TDLib, ne od nás.
- **Odpočet začíná `openMessageContent`, a proto se volá až nad STAŽENÝM médiem**
  (`awaitSelfDestructMedia`). Dřív se volal hned při otevření prohlížeče: stahování ukrojilo
  z časovače (video 11 s, v prohlížeči se objevilo 7 s) a prohlížeč se zavřel dřív, než
  video dohrálo — časovač má na délku videa rezervu jedné vteřiny. Mizející video se ze
  stejného důvodu nestreamuje (`VideoPage(streaming = false)`, v session `VideoSessionDeps.streaming`): přehrávání a odpočet začnou
  naráz a nic se neukáže dřív, než odpočet běží.
- **Vypršelé médium je OZNÁMENÍ na střed, ne bublina** (`MessageExpired*` v `serviceText()`,
  test `ServiceTextTest`). Dokud padalo do `describe()`, kreslila se „Fotka vypršela" jako
  obyčejný text v bublině protistrany — četlo se to, jako by to odesílatel napsal. Tak to mají
  i oficiální klienti.
- **Spotřebované médium je oznámením HNED, ne až po TDLib** (`withExpiredNotices`
  v `ConversationItems.kt`, obrazovka podává `SelfDestructTimers.consumedIds`, test
  `spotrebovaneMiziciMediumJeHnedOznameni`). Update obsahu (`MessageExpiredPhoto`) přijde až
  chvíli po zavření prohlížeče nebo po doběhnutí odpočtu a do té doby stála v seznamu bublina
  „vypršelo" (`ExpiredMediaRow`), která pak skočila na oznámení. Převod napodobí, co TDLib
  pošle: bez média a bez popisku. `ExpiredMediaRow` v `SelfDestructMedia.kt` zůstává jen jako
  pojistka pro bubliny kreslené mimo seznam konverzace.
- **Oznámení má vlastní nabídku jen se smazáním** (`MessageAction.ShowNoticeMenu`,
  `NoticeMenu`, `ServiceMessageItem`). Nabídka nad zprávou se nehodí — kreslí kopii BUBLINY
  a nabízí reakce a odpověď. Práva se zjistí napřed (`messageActions`) a bez práva smazat se
  nabídka neotevře vůbec. **Práva nese položka „Smazat" v akci** (`DeleteNotice`), ne stav:
  `ExpressiveMenu` volá `onDismiss` DŘÍV než položku, takže stav nabídky už je pryč. Nabídka
  je ukotvená k šířce textu (`IntrinsicSize.Max`), jinak vyjela u levého okraje seznamu.
- **Ověřeno na emulátoru sondou** (zpráva `#vyprselo` od testovacího bota převod dočasně
  vydával za vypršelou fotku; necommituje se): oznámení na střed, dlouhý stisk → „Smazat" →
  dialog → smazáno. Převod spotřebované sondou v prohlížeči (`ownSelfDestruct = false`, takže
  se spotřebovala i VLASTNÍ odeslaná fotka s 10s časovačem): první snímek chatu po zavření
  prohlížeče už nesl oznámení, bublina neprobleskla.
- **Příjem ověřený se dvěma účty na dvou telefonech** (12. 10. 2026, Plume → Plume): 10s
  časovač — rozmazaná bublina s odznakem „10s", v prohlížeči odpočet 8 s → 4 s, `SECURE`
  v `dumpsys window`, po doběhnutí se prohlížeč zavřel a obě strany ukázaly oznámení
  („Fotka vypršela" / „The photo expired"). Jednorázové zhlédnutí vydrželo otevřené 7 s
  a vypršelo až po zavření. Notifikace obrázek nepřiložila.
- **V náhledu a notifikaci je „Mizející fotka / video", ne „Fotka"** (`previewTextOrNull(selfDestructs)`,
  push `isSecret`). Dřív se mizející médium v seznamu ani na liště nedalo poznat — oficiální
  klient píše „Self-Destructing Photo". Popisek se do náhledu nedává (patří k mizejícímu
  obsahu) a s ním ani jeho entity (`previewEntities`). `selfDestructType` nese ZPRÁVA, ne obsah,
  proto příznak předává `Message.previewTextOrNull`; citace ho nezná.
- **Jednorázové zhlédnutí se hlásí až při ODCHODU z prohlížeče** (`onCleared`, `appScope`).
  U `MessageSelfDestructTypeImmediately` TDLib po `openMessageContent` obsah vyřídí okamžitě
  (`ttl_on_open` → `on_message_ttl_expired`): smaže soubory a pošle vypršelý obsah, na který
  se prohlížeč zavírá. Nahlášené při otevření by médium zmizelo dřív, než se stáhlo. Co se
  nestáhlo, uživatel neviděl — nespotřebuje se.

### Citlivý obsah

Médium, které server označil jako citlivé (`Message.restrictionInfo.hasSensitiveContent`), je
rozostřené se štítkem „Citlivý obsah" a odkryje se ťuknutím (`SensitiveContent`, testy
`SensitiveContentTest`).

- **Je to spoiler s jiným štítkem.** Převod nastaví `hasSpoiler` a navíc `isSensitive`, takže
  rozostření, odkrývání (`RevealedSpoilers`), prohlížeč i notifikace jdou toutéž cestou;
  `isSensitive` mění jen text štítku. Dvě samostatná skrývání by se rozešla při prvním doladění.
- **Volbu uživatele hlídá aplikace, TDLib ne.** Kdo si citlivý obsah v Telegramu povolil, má
  `ignore_sensitive_content_restrictions = true`, ale `hasSensitiveContent` přichází dál
  (`get_restriction_info_object` v `RestrictionReason.cpp` na volbu nesahá — přečteno ve zdroji
  TDLib). Na volbu se ptá jen zpráva, která příznak má (`TdlClient.hidesSensitive`), ne každá
  zpráva historie.
- **Do notifikace citlivá fotka nejde nikdy**, ani s povolenou volbou: zamykací obrazovku
  vidí i ostatní.
- **Přepínač „Zobrazovat citlivý obsah" je v Obecných → Soukromí** (`PrivacySettings`,
  `SensitiveContentSettings`, testy `SensitiveContentViewModelTest`). Je to nastavení ÚČTU —
  TDLib ho zapíše na server a platí na všech zařízeních, proto to podtitul říká. Nabízí se jen
  s `can_ignore_sensitive_content_restrictions` (jinak TDLib zápis odmítne), přepínač se pohne
  hned a po selhání se vrátí s větou pod sebou. Už převedené zprávy se nepřekreslí: příznak se
  čte při převodu zprávy, projeví se po návratu do chatu.
- **Přepínač se na testovacím účtu NEPŘEPÍNÁ bez souhlasu** — mění skutečný účet všude. Ověřeno
  jen čtení: na emulátoru se ukázal zapnutý, protože ho účet má povolený z jiného klienta.
- **GIF spoiler dřív NEUMĚL VŮBEC** (`MessageAnimation.hasSpoiler` se zahazoval) a hrál sám
  i schovaný. Skrytý GIF se teď nestahuje ani nepřehrává, dokud se neodkryje — pod rozostřením
  by se hýbal a prozradil, co skrývá.
- **Mřížka médií v profilu spoiler taky neznala** a ukazovala ho ostře. Skrytá dlaždice je
  rozostřená s přeškrtnutým okem a **první ťuknutí jen odkryje**, jako v konverzaci. Otevřít
  rovnou nejde: prohlížeč médium, na které se ťuklo, odkrývá sám (z konverzace je to druhé
  ťuknutí), takže by ho z mřížky ukázal bez varování.
- **Skrývá se VŠECHNO, co citlivá zpráva ukazuje jako obrázek**, ne jen fotka, video a GIF:
  samolepka, náhled souboru a obrázek náhledu odkazu. Jde to jednou cestou (`SensitiveBox`
  v `SpoilerOverlay.kt`): rozostření, štítek (u malých náhledů bez něj) a odkrytí prvním
  ťuknutím přes `RevealedSpoilers`, tedy pro celou zprávu naráz. Obrázek náhledu odkazu je
  `MessageMedia.Photo` se `hasSpoiler`/`isSensitive` (`linkPreview(hideSensitive)`),
  samolepka a soubor mají vlastní `isSensitive`.
- **Ťuknutí bere VRSTVA NAD obsahem, ne obal kolem něj.** Samolepka otevírá sadu, obrázek
  náhledu odkaz a potomek dostává dotyk dřív než rodič — skrytá samolepka by se místo odkrytí
  otevřela. Poslední potomek v `Box` je na řadě první, proto průhledná vrstva nad obsahem, jen
  dokud je skrytý. Dlouhý stisk se opakuje kvůli nabídce nad zprávou.
- **Rozostřená samolepka se ořezává do zaoblení** (`coveredShape`): je průhledná a závoj
  rozostření pokryl celý její obdélník — hranatý šedý čtverec. Odkrytá se neořezává.
- **Náhled v citaci i v pruhu připnutých respektuje skrytí taky** (`quoteThumbnail`,
  `PinnedMessagesBar.thumbnailFileId`). Pruh připnutých dřív ukazoval ostrý náhled i u fotky se
  spoilerem — visí nad konverzací pořád, takže to byl nejviditelnější únik.
- **Sonda „všechny zprávy od čísla N" v soukromém chatu s botem NEFUNGUJE podle čísel z Bot
  API.** Bot má v soukromém chatu vlastní číslování zpráv, jiné než náš účet, takže podmínka
  `id > (N shl 20)` chytila i staré zprávy. Spolehlivé je `date` (čas odeslání).
- **Citlivý může být i CELÝ chat** (`User` / `Supergroup.restrictionInfo.hasSensitiveContent`,
  `ChatInfo.sensitive`): konverzace napřed ukáže varování („Citlivý obsah" s tlačítkem „Přesto
  zobrazit") a obsah až po potvrzení, jako oficiální klient. Rozhoduje tatáž volba účtu jako
  u zpráv (`hidesSensitive(restriction)`) — kdo si citlivý obsah povolil, varování nedostane.
- **Potvrzení platí pro jedno otevření chatu** (`rememberSaveable` podle chatu, přežije otočení),
  ne napořád: „napořád" je volba účtu v Obecných → Soukromí, a druhá, místní verze téže volby by
  se s ní rozešla.
- **Varování a omezený chat se řídí JEDNOU podmínkou** (`chatHidden` v `ConversationScreen`):
  obsah, pole, lupa a shrnutí v hlavičce i pruh připnutých. Dokud to byly podmínky zvlášť,
  pruh připnutých u omezeného chatu zapomněl a obsah prozradil. Seznam se pod varováním
  neskládá, takže se nic nehlásí jako přečtené.
- **Testovací účet má citlivý obsah povolený**, takže skutečný citlivý kanál by varování
  neukázal — ověřuje se sondou, která `ChatInfo.sensitive` nastaví chatu s testovacím botem.
- **Ověřeno na emulátoru podstrčeným příznakem** (sonda: popisek `#citlive` od testovacího bota,
  necommituje se): fotka, video i GIF v konverzaci, odkrytí GIFu s přehráním, mřížka v profilu.
  Skutečná citlivá zpráva ověřená není. **Ruční GIF z Pythonu Telegram nepoznal** a poslal ho
  jako soubor; animaci vyrobí `sendAnimation` s němým MP4 (`screenrecord` z emulátoru). Ten ale
  nahrává obrazovku i se jmény kontaktů — testovací zprávy se proto po ověření mažou
  (`deleteMessage` botem).

### Omezený obsah

Zpráva, kterou server v téhle zemi nebo na téhle platformě nedovolí ukázat
(`Message.restrictionInfo.restrictionReason`), má v bublině místo obsahu důvod od serveru
s ikonou zákazu (`restrictionText`, `ChatMessage.restricted`, `RestrictedNote`, testy
`RestrictedContentTest`).

- **Je to jiná věc než citlivý obsah.** TDLib (`get_restriction_info_object`) plní
  `restrictionReason` JEN důvodem, který citlivý není; citlivost hlásí zvlášť
  `hasSensitiveContent` a ten se odkrývá ťuknutím. Omezený obsah odkrýt nejde — ani v prohlížeči,
  ani v náhledu, ani v citaci.
- **Důvod je věta od serveru a vypisuje se.** Pravidlo „text z TDLib se uživateli nevypisuje"
  platí pro chybové hlášky; tohle je obsah, který dokumentace popisuje jako „human-readable
  description", a oficiální klienti ho ukazují taky.
- **Zahazuje se všechno, co by obsah prozradilo nebo nabízelo akci nad ním**: příloha, entity,
  náhled odkazu, anketa, tlačítka bota, kontrola faktů. Odesílatel, čas a reakce zůstávají.
- **Náhled v seznamu chatů a notifikace nesou důvod taky** (`previewTextOrNull`,
  `Message.previewEntities`), jinak by obsah prosákl tam; fotka se do notifikace nepřikládá.
- **Ikona a ztlumená barva jsou nutné**: holý text v bublině by se četl jako zpráva odesílatele.
- **Omezený může být i CELÝ chat** (`ChatInfo.restriction`, `restrictionOf`): kanál nebo účet
  zablokovaný v zemi. `Chat` omezení nenese — je na `User` a `Supergroup`, stejně jako ověření;
  základní skupina ho nemá. Konverzace pak místo zpráv ukáže prázdný stav s ikonou zákazu
  a důvodem, bez vstupního pole, bez hledání a shrnutí v hlavičce.
- **Pruh připnutých zpráv se u omezeného chatu schovává taky** — první verze ho nechala a nad
  prázdným stavem visela připnutá zpráva i s obsahem, tedy přesně to, co omezení skrývá.
  Pruh proti spamu zůstává: zablokovat a nahlásit dává smysl i u omezeného účtu.
- **Prázdný stav stojí PŘED načítáním.** Historie se načte tak jako tak, jen se neukáže;
  točící se indikátor by sliboval, že zprávy přijdou.
- **Ověřeno na emulátoru sondou** (text `#omezeno` od testovacího bota převod dočasně vydával
  za omezený; necommituje se): fotka s popiskem i text s odkazem ukázaly jen důvod. Omezený
  chat sondou v `chatInfo` (chat s testovacím botem): prázdný stav s důvodem, bez pole
  a připnutých. Skutečně
  omezenou zprávu testovací účet nezná, náhled v seznamu a notifikace ověřené nejsou.

### Jak to ověřit

**Přes testovacího bota jde ověřit jen ODESÍLACÍ strana.** Bot API mizející média posílat neumí
— `sendPhoto` nemá `ttl_seconds` a `ephemeral_message_parameters` (Bot API 10.3) je něco jiného:
viditelnost zprávy ve skupině, ne mizení. Kdo čeká, že si mizející fotku pošle botem, hledá
parametr, který neexistuje.

- **Chat s botem je platný cíl a server ho přijme.** `selfDestructAllowed` se ptá na soukromý
  chat, a chat s botem jím je — ověřeno na emulátoru odesláním obou režimů. Testuje se tedy
  v něm, ne ve skupině.
- **Příjmová strana potřebuje druhý uživatelský účet.** Tikající odpočet ze `selfDestructIn`,
  spotřebování po zhlédnutí, výměna za `MessageExpiredPhoto` a vyřazení z listování prohlížeče
  se u vlastní odeslané zprávy z principu neprojeví — u odesílatele se nespotřebovává.
- **Že se vlastní zpráva nespotřebovává, se pozná podle STOJÍCÍHO odpočtu**: v prohlížeči zůstane
  „10s" i po patnácti vteřinách. U jednorázového zhlédnutí to samé přežije otevření i zavření.
- **`FLAG_SECURE` se ověřuje dvakrát, ne snímkem.** Černý `screencap` sám o sobě nic nedokazuje —
  stejně vyjde i obrazovka, která se nestihla vykreslit. Druhá půlka důkazu je
  `adb shell dumpsys window windows | grep -A3 plume`, kde musí být ve `fl=` příznak `SECURE`.
- **Se zapnutým `FLAG_SECURE` se prohlížeč nedá ověřovat snímky** a musí se číst strom
  zpřístupnění (`adb shell uiautomator dump`). Ten čte hierarchii, ne pixely, takže ho ochrana
  proti snímkům neomezuje.

## Soubory a média

TDLib **nedává URL**. Soubory drží ve vlastním adresáři a identifikuje je celočíselným `fileId`;
cesta je známá až po stažení a průběh chodí updaty. Překlad do jednoho reaktivního stavu je
[FileRepository] / `TdlFileRepository`.

- **Odběr `file(fileId)` sám spustí stahování.** UI nic neinicializuje — `RemoteImage` jen vykreslí,
  co dostane. Díky tomu nemůže vzniknout obrázek, který se nikdy nezačne stahovat.
- **Jeden stav na `fileId`.** Když tentýž obrázek visí v seznamu i v konverzaci, sdílí jedno
  stahování.
- **`downloadFile(synchronous = false)`** — s `true` by volání čekalo na dokončení a UI by mezitím
  nemělo co ukázat.
- **`local.path` je vyplněná i u rozestavěného souboru**, takže hotovost se pozná jen podle
  `isDownloadingCompleted`.
- **Coil potřebuje schéma** — `model = "file://$path"`; holá cesta se vyhodnotí jako relativní URI.
- **Progresivní načtení:** TDLib drží fotku v několika velikostech. Do bubliny jde největší varianta
  do 1280 px, nejmenší slouží jako okamžitý náhled (`thumbnailFileId`).
- **`RemoteImage` si pamatuje poslední známou cestu** (`knownPaths`). Odběr souboru startuje vždycky
  na `Pending` a odpovídá až z korutiny, takže každý nově složený `RemoteImage` proletí aspoň jedním
  snímkem bez obrázku. U sdíleného prvku ze seznamu do konverzace to bylo vidět: avatar odletěl jako
  prázdný kruh a obrázek naskočil až na místě. Mapa se čte i zapisuje jen z kompozice, takže
  nepotřebuje zámek.
- **Stahování obrázku ukazuje lesk přes náhled, ne indikátor** (`loadingShimmer` v `RemoteImage`):
  šikmý světlý pruh přejíždí přes rozmazaný náhled (nad fotkou bílý, na holé podložce v barvě
  popředí), jen dokud se stahuje — stojící rozmazání tedy znamená, že se nic neděje. Dřív to
  byl `ContainedLoadingIndicator` uprostřed: nad rozmazanou fotkou barevný disk, který k obrázku
  nepatřil a vypadal jako nálepka. Na průhledné podložce bez náhledu (samolepka) se nekreslí
  nic, pruh by přejížděl přes prázdno; pod 24 dp (malé avatary) taky ne.
- **Lesk běží i přes ZMENŠENINU, dokud se stahuje ostrá verze** (`sharpening` v `RemoteImage`).
  V prohlížeči médií stojí za ostrou fotkou zmenšenina z bubliny (`thumbnailFileId`) a dřív
  vypadala jako hotový obrázek — u velké fotky na pomalé síti nebylo poznat, že se něco děje.
  Náhled (`thumbnailFileId`) předávají jen fotky, takže pruh je vždycky ten nad fotkou.
  **Ověřuje se letovým režimem**: zmenšenina v konverzaci se načte, pak `adb shell cmd
  connectivity airplane-mode enable` a otevřít prohlížeč — ostrá verze zůstane ve stahování
  a lesk běží; po vypnutí letového režimu se dotáhne a obraz stojí. Zpomalení sítě na
  emulátoru nefunguje (viz „Video").
- **Lesk se ověřuje sondou a zpomalenými animacemi**: v `RemoteImage` dočasně `if (true)` místo
  `current == null` a `shimmer` bez podmínky na `Downloading`, pak `animator_duration_scale 5`
  a série `screencap`. V normální rychlosti snímek trefí pauzu mezi průjezdy a pruh „chybí".
  Při krytí 0,28 byl na snímku sotva znát — slabý lesk na telefonu splyne s rozmazáním.
- **Než dorazí jakýkoli soubor, kreslí se rozmazaný náhled ze zprávy** (`Minithumbnail`,
  parametr `placeholder` u `RemoteImage`). TDLib ho posílá přímo v datech fotky, videa, GIFu
  a dokumentu (JPEG kolem 40 px), takže je vidět v prvním snímku, bez stahování.
- **`Minithumbnail` není data class.** `ByteArray` se v data class porovnává podle reference;
  každé nové namapování téže zprávy by vypadalo jako změna a seznam by přestal přeskakovat
  nezměněné položky. `equals` proto porovnává obsah.
- **Rozmazává `Modifier.blur`, ne Haze.** Obojí umí vlastní obsah na Androidu 12+ i na iOS, ale
  na starším Androidu Haze kreslí místo rozostření tónovanou plochu, kdežto `blur` se jen vypne
  a zbude bilineárně zvětšený 40px náhled, který rozmazaně vypadá sám.
- **Poslední `updateFile` stahovaného souboru může lhát.** TDLib po stažení pozná, že tentýž
  soubor má už pod jinými id (bot poslal skladbu, která v chatu byla), a soubory SLOUČÍ: „hotovo"
  pošle jen pro ta starší id a stahované id dostane jako poslední update „stahuje, 73531 ze
  73531" — a dál nic. `getFile` o chvíli později hlásí hotovo. Přehrávač skladby na to čekal
  navždy (`loading`, MediaSession `BUFFERING`). Proto `confirmFinished`: soubor stažený celý,
  a přesto „stahující" (`looksFinished`, testy `LooksFinishedTest`), se ověří dotazem po 250 ms,
  1, 3 a 10 s. Ověřeno na emulátoru: `sendAudio` botem se souborem, který v chatu už byl,
  a ťuknutí do pár vteřin; v logu `Files` pak „Soubor N po stažení: hotovo=true" a skladba hraje.
  **Obecně: na stav souboru z updatů se nespoléhat, když na něm něco čeká bez časového limitu.**
- **`FileRepository` je eager** (`createdAtStart`) ze stejného důvodu jako seznam chatů — v
  konstruktoru se přihlašuje k `fileUpdates`.

### Stahování (seznam stažených souborů)

Menu účtu → **Stahování** (`DownloadsRoute`, `features/downloads`, doména `core/telegram/Downloads.kt`):
seznam souborů, které si uživatel stáhl z chatů, rozdělený na „Stahuje se" (s průběhem
a pozastavením) a „Nedávno staženo". Seznam vede TDLib (`addFileToDownloads`,
`searchFileDownloads`, `toggleDownloadIsPaused`, `removeFileFromDownloads`).

- **Zůstává seznamovým panelem** (`EntryPane.List`), na rozdíl od Rozkoukaných videí a Galerie:
  rozestahovaný soubor a „Zobrazit v chatu" otevřou zprávu se souborem v konverzaci vedle
  seznamu (stažený soubor jde do prohlížeče nebo jiné aplikace, a když to nejde, taky do
  konverzace). Prázdný pravý panel proto neříká „vyber chat vlevo" — chaty tu vybírat nejde —,
  ale kde se zpráva ukáže a jak ji otevřít (`detailPlaceholderFor` v `app/shell/DetailPlaceholders.kt`
  podle seznamu vlevo).
- **Do seznamu jde jen VÝSLOVNÉ stažení souboru ze zprávy** (`ConversationDocuments`:
  otevřít, sdílet, uložit jako, a tlačítko stažení u videa — viz „Stažení videa z náhledu"). Ten pak stahování spustí sám; když se přidat nepovede, stáhne
  se postaru přes `retryDownload`. Náhledy, fotky v konverzaci, streamované video ani soubor
  v článku do seznamu nepatří — nejsou to „stažené soubory" a zahltily by ho.
- **V režimu Všechny účty je seznam společný** (`rememberDownloadSources`, `mergeDownloads`,
  testy `MergedDownloadsTest`): každý účet má vlastní `DownloadsViewModel` a řádek odznak
  účtu (fotka pod ikonou); id souboru platí jen v účtu, proto klíč položky nese účet. Víc účtů
  se řadí podle data (stahované podle přidání, stažené podle dokončení), jeden zůstává
  v pořadí od TDLib. „Pozastavit vše" a „Vymazat stažené" jdou do všech účtů; vymazání ve víc
  účtech naráz ukáže JEDEN snackbar a „Vrátit" vrátí všechny — dva by se navzájem zahodily,
  protože se předchozí snackbar zavírá. Mimo režim Vše lišta nese jméno účtu (`AccountTopAppBar`).
  - **Při ověřování „Vrátit" nedělat `uiautomator dump` mezi vymazáním a ťuknutím**: výpis
    čeká, až se obrazovka uklidní, a odpočet v snackbaru ji drží v pohybu — ťuknutí pak
    přišlo po osmivteřinové lhůtě a vypadalo to, že „Vrátit" nefunguje.
- **Stahování ze seznamu drží proces naživu** (služba v popředí na Androidu, úloha na pozadí
  na iOS, s „Pozastavit stahování" v notifikaci) — společně s nahráváním, viz „Nahrávání
  a stahování na pozadí" v `docs/poznatky/konverzace-psani.md`.
- **Seznam se po každé změně čte znovu** (`fileAddedToDownloads` / `fileDownload` /
  `fileRemovedFromDownloads`, sloučené s 300ms debounce), průběh jednotlivých řádků si ale
  odebírá řádek sám (`FileRepository.observe`) — kvůli procentům se seznam číst nemusí.
- **Ťuknutí na STAŽENÝ soubor ho otevře, na rozestahovaný otevře zprávu v chatu**
  (`openFoundMessage`). Video ze zprávy jde do prohlížeče médií (`MediaRoute` přes celou plochu),
  dokument s obrázkem nebo videem taky, jen když ho prohlížeč na platformě umí (`opensInViewer`,
  jako sdílené soubory v profilu); skladba a ostatní dokumenty do systému (`FileOpener`). Na čem
  to stojí, nese položka sama: `FileDownloadItem.kind` (z druhu zprávy) a `mimeType`.
  - **Soubor, který na disku už není** (vymazaná mezipaměť), se nestahuje znovu potichu: stav se
    jen zjistí (`FileRepository.observe`, nic nespouští) a otevře se zpráva, odkud se stáhne.
  - Podržení nabídne „Zobrazit v chatu" — ťuknutí na stažený soubor tam už nevede.
- **Ikona podle druhu** (skladba, video, a u dokumentu podle přípony obrázek / video / dokument —
  `documentKind`, ne `mimeType` od odesílatele) a **u staženého čas dokončení** (`completeDate`,
  `asRelativeTime` jako v seznamu chatů: dnes hodina, pak „včera", den, datum).
- **Odebrání ze seznamu, odebrání se smazáním souboru i ⋮ → Vymazat stažené mají „Vrátit"**,
  proto se ODKLÁDAJÍ (`PendingDownloadRemovals`, týž mechanismus a lhůta jako smazání chatu,
  `docs/poznatky/seznam-chatu.md`, „Akce nad chatem"; snackbar s odpočtem `CountdownSnackbarHost`).
  TDLib odebrání vrátit neumí: znovu přidaný soubor (`addFileToDownloads`) dostane nové datum
  a smazaná kopie by se stahovala znovu. Soubor ze seznamu zmizí hned, TDLib se volá po 8 s.
  - **Odkládač je ve scope aplikace** — odebrání doběhne, i když se ze Stahování mezitím odejde.
    Zánik procesu ve lhůtě ho zruší (soubor zůstane, i se smazáním).
  - **Smazání souboru proto nemá potvrzovací dialog**: nic se nesmaže dřív, než „Vrátit" vyprší,
    a následek říká už název položky. Smaže se jen stažená kopie v úložišti aplikace
    (`deleteFromCache`), zpráva v chatu zůstává.
  - **Ověřeno na emulátoru** (Fold, česky, soubory od Notifikátoru): obrázek jako dokument se
    otevřel v prohlížeči, skladba v YouTube Music, PDF v prohlížeči PDF; „Vrátit" u odebrání,
    smazání i vymazání stažených soubor vrátil a po lhůtě zůstal; bez „Vrátit" vymazání doběhlo.
    **Pozor při ověřování:** odpočet je 7,5 s — snímek obrazovky a jeho prohlédnutí mezi akcí
    a ťuknutím na „Vrátit" to snadno přetáhne a vypadá to jako nefunkční „Vrátit".
    Neověřené: video ze zprávy (prohlížeč), soubor smazaný z mezipaměti (otevře zprávu; jen test),
    iOS a desktop.
  - **„Vymazat stažené" odebírá viditelná dokončená PO JEDNOM**, ne `removeAllFilesFromDownloads`:
    hromadné volání po lhůtě by vzalo i soubor, který se mezitím dostáhl, nebo ten, jehož
    odebrání uživatel právě vrátil. Soubory zůstanou na disku. Seznam se čte jen první stránkou
    (100), takže víc položek by se mazalo na dvakrát — u ručně stahovaných souborů nepravděpodobné.
- „Pozastavit vše" je v liště, jen když se něco stahuje.
- **Řádky bloku si okraj dávají samy** (`groupedItem`, 16 dp) — `contentPadding` seznamu
  vodorovný okraj mít nesmí, jinak je blok užší než ostatní obrazovky (ověřeno na emulátoru).
- **Ověřeno na emulátoru**: prázdný stav, stažení `dokument.pdf` z chatu s testovacím botem
  (otevřel se v prohlížeči PDF a v seznamu se objevil s chatem a velikostí), ťuknutí otevřelo
  zprávu, odebrání se smazáním souboru seznam hned vyprázdnilo. **Pozastavení ověřené NENÍ** —
  malý soubor se stáhne dřív, než se dá zmáčknout; hlídá ho `DownloadsViewModelTest`.

### Stažení videa z náhledu

Video se přehrává proudem a celé na disku není, dokud ho někdo nedokouká nebo výslovně nestáhne.
Náhled videa v konverzaci proto říká, jak na tom je (`VideoThumbnail`, `VideoDownloadButton`,
`LocalVideoDownload`; akce `MessageAction.DownloadVideo` / `CancelVideoDownload`):

- **Nestažené**: vpravo nahoře tmavé kolečko se šipkou a ve štítku za délkou velikost
  („0:42 · 12 MB", `video.sizeBytes`). Ťuknutí video stáhne celé přes seznam Stahování
  (`downloads.add`, jako soubor; když se přidat nepovede, `retryDownload`).
- **Stahuje se**: totéž kolečko s vlnitým průběhem a křížkem, jako nahrávání; ťuknutí stahování
  zruší a vyřadí ho ze seznamu (`removeFileFromDownloads` bez smazání) — rozestahované tam viset
  nemá. Průběh ukazuje i proud z prohlížeče (TDLib hlásí aktivní stahování), náhled je ale tou
  dobou pod prohlížečem.
- **Stažené**: tlačítko zmizí a štítek má před délkou fajfku („Staženo" pro čtečku). Takové video
  jde přehrát bez sítě a na desktopu vytáhnout z okna ven (`docs/poznatky/desktop.md`).
- **Stav se jen sleduje** (`rememberFileState(…, download = false)`), zjistit ho nesmí nic stáhnout.
- **Jen v seznamu zpráv** (`LocalVideoDownload` poskytuje `ConversationContent`); anketa, reklama
  a článek tlačítko nemají. Mizející, tajné, zakryté a nahrávané video taky ne.
- **Přehrát jde i nestažené** — tlačítko uprostřed dál otevírá prohlížeč s proudem.
- **Ověřené testy a překladem** (`ConversationDocumentsTest`), na zařízení zatím ne.

### Automatické stahování

Nastavení → Úložiště → Automatické stahování: pro Wi-Fi, mobilní data a roaming jedna úroveň
(`AutoDownloadLevel`: Vypnuto, Úsporně, Běžně, Naplno; `AppSettings.autoDownload`). Úroveň
říká, jestli se samy stahují fotky ve zprávách a do jaké velikosti GIFy, kolečka a obrázky
poslané jako soubor (`AutoDownloadLimits`, testy `AutoDownloadTest`). „Běžně" je to, co aplikace
dělala na všech sítích dřív (5 MB); výchozí je Wi-Fi Naplno, mobilní data Běžně, roaming Úsporně.

- **Úrovně, ne přepínače po druzích.** Plume samo stahuje jen tři věci, takže šest voleb na síť
  by nastavovalo rozdíly, které uživatel nepozná. Video samo se nepřednačítá vůbec (proud až
  v prohlížeči), hlasovky se stahují až přehráním — proto v nabídce nejsou. Úroveň ale určuje
  strop automatické KVALITY puštěného videa (`maxVideoLines`, viz „Kvalita videa").
- **Co platí teď, počítá `AutoDownloadPolicy`** (v `core`, nastavení + `NetworkMonitor.status` +
  `saveData`) a dává to UI přes `LocalAutoDownload` z kořene přihlášené části. Bubliny
  nesahají do Koinu ani nesledují síť samy. Televize bere tutéž třídu s výchozími úrovněmi
  (strop kvality videa).
- **Výpadek sítě úroveň nemění** (`mediaNetworkKind`, test `MediaNetworkKindTest`): platí
  poslední známá síť. Dřív telefon při výpadku (`NetworkKind.None`) přešel na úroveň mobilních
  dat — puštěné video na Wi-Fi tak při krátkém výpadku přepnulo na menší kvalitu a zahodilo
  rozstahovaný soubor, přestože se bez sítě nic nestáhne. Jen úplně první hlášení projde, jaké
  je (start bez sítě = mobilní data). Ověřeno na emulátoru: `svc wifi disable` a `svc data
  disable` → v logu „Síť ohlášena: None", úroveň `AutoDownload` zůstala High; `svc data enable`
  → Medium (síť Mobile).
- **Spořič dat srazí mobilní síť nejvýš na Úsporně** (Android `restrictBackgroundStatus`,
  iOS `NWPath.isConstrained`). Spořič se síťovým callbackem neohlásí, chodí jen vysílání
  `ACTION_RESTRICT_BACKGROUND_CHANGED`, a proto je to vlastní proud vedle `status` — v něm by
  změna znamenala nové hlášení sítě TDLib a znovuotevření všech spojení.
- **Co se samo stahovat nemá, se jen SLEDUJE** (`FileRepository.observe`, `rememberFileState(…,
  download = false)`): už stažená fotka i GIF se ukážou, stahuje-li soubor někdo jiný
  (prohlížeč), běží lesk. Dřív se stav souboru nedal zjistit bez spuštění stahování —
  `file()` ho spouští odběrem.
- **Fotka bez stažení = rozmazaný náhled ze zprávy a tlačítko stažení** (`RemoteImage(autoDownload
  = false)`). Ťuknutí stáhne fotku i zmenšeninu a otevře se až dalším ťuknutím; tlačítko je tmavý
  kruh jako „přehrát" u videa, protože leží přes fotku. Zmenšeniny videí a souborů se stahují
  dál — jsou malé a bez nich by nebylo poznat, co ve zprávě je.
- **Roaming nastavení nabízí jen tam, kde ho platforma pozná** (`detectsRoaming`): iOS ho
  nehlásí a volba, která se nikdy neuplatní, by lhala.
- **Emulátor jede pro aplikaci přes Wi-Fi, i když `dumpsys connectivity` hlásí jako výchozí
  síť mobilní data** (výchozí síť aplikace měla transport Wi-Fi). Která úroveň platí, říká log
  `AutoDownload` („Automatické stahování: High (síť WiFi…)"), píše se jen při změně úrovně.
- **Ověřeno na emulátoru (česky):** nastavení všech tří sítí, Wi-Fi na Vypnuto → fotka v kanálu
  rozmazaná s tlačítkem a v logu `Files` ani jedna žádost o soubor, ťuknutí stáhne fotku
  i zmenšeninu. **Neověřeno:** spořič dat a režim nízkých dat (logika jen testy), skutečný
  roaming a iOS (jen přeložené).


### Automatické ukládání do galerie

Úložiště → Ukládání do galerie: výchozí pravidla pro soukromé chaty, skupiny a kanály (fotky,
videa, největší video) a výjimky pro jednotlivé chaty (`AutosaveGroup`, `AutosaveViewModel`).
Ukládá `AutosaveWorker` (`core/files`) přes `MediaSaver` — tentýž, který ukládá ručně
z prohlížeče.

- **Nastavení drží Telegram na serveru** (`getAutosaveSettings` / `setAutosaveSettings`,
  `updateAutosaveSettings`) — je společné s oficiálními aplikacemi na všech zařízeních účtu.
  **Ukládat ale musí každá aplikace sama**, TDLib jen řekne co. Plume dřív nastavení
  ignorovalo: kdo si ukládání zapnul v oficiální aplikaci, v Plume ho neměl.
- **Ukládají se fotky a videa z NOVĚ příchozích zpráv** (`updateNewMessage`, i ty dohnané po
  startu). Nikdy: vlastní a naplánované zprávy, chráněný obsah (`canBeSaved`), mizející média,
  média „jen na ťuknutí" (`isSecret`) a tajné chaty — uložit je do galerie by obcházelo to, co
  odesílatel nebo chat výslovně nechce.
- **Ukládání nestahuje víc, než by stáhlo automatické stahování** (`autosaveAction`): fotka se
  stáhne, když se fotky stahují samy, video, když se vejde do limitu souborů dané sítě
  (Naplno 20 MB). Jinak se jen čeká (`FileRepository.observe`), až soubor stáhne otevřený chat
  nebo prohlížeč — nejvýš 6 hodin a jen v běžícím procesu. Kdo na mobilních datech stahování
  vypnul, nečeká, že mu je sní galerie. Najednou se kvůli ukládání stahují nejvýš dva soubory.
- **Repository vzniká eagerně** — nové zprávy chodí updatem a ten bez odběratele zmizí.
  Nastavení se čte až s první zprávou (a s obrazovkou) a drží se v paměti; update ho zneplatní.
- **Server u vypnutých videí vrací nejmenší limit (512 kB).** Zapnout videa s ním by ukládalo jen
  půlmegová videa, proto se při zapnutí předvybere 100 MB a 512 kB se v nabídce ukáže, jen když
  videa zapnutá byla (ověřeno na emulátoru, účet měl všude „Vypnuto").
- **Změna jde na server až „Hotovo"** v dialogu, ne po každém přepínači — tři volání za sebou
  by se předbíhala.
- **Zapnutí si řekne o oprávnění zápisu** (`rememberSavePermission`): iOS (přidávání do knihovny
  fotek) a Android do verze 9. Nastavení se změní i při odmítnutí — patří i jiným zařízením;
  ukládání pak v logu hlásí „NEULOŽENO".
- **Desktop automatické ukládání nemá** (`autosavesToGallery = false`): galerii nemá a ruční
  „Do galerie" tam ukládá do Stažených, které by automatika zahltila.
- **Výjimka se zakládá z profilu chatu** (řádek „Ukládání do galerie" mezi upozorněními a barvou
  konverzace; `ChatAutosaveViewModel`, dialog je tentýž `AutosaveScopeDialog` jako v Úložišti
  s větou, že jde o výjimku). V Úložišti se výjimky jen upravují a odebírají — výběr chatu tam
  není a profil je místo, kde člověk nastavení „pro tenhle chat" hledá (stejně jako upozornění).
  - **Řádek ukazuje, co v chatu PLATÍ**, i bez výjimky — s dovětkem „(výchozí)", aby bylo
    poznat, že jde o pravidlo druhu chatů.
  - **Výjimka vzniká, jen když se volba liší od výchozího pravidla** (`withChatException`).
    „Hotovo" nad nezměněným dialogem by jinak chat tiše odpojilo od výchozího nastavení a pozdější
    změna pravidla pro skupiny by se ho už netýkala. Existující výjimka se upraví i na hodnotu
    shodnou s výchozí — uživatel ji výslovně chtěl, odebírá se tlačítkem.
  - **Řádek není u tajného chatu, Uložených zpráv a na desktopu**: z tajného chatu se neukládá
    nikdy, v Uložených jsou samé vlastní zprávy (ty se neukládají) a desktop automatické ukládání
    nemá. Nenačtené nastavení řádek taky skryje — profil je k užitku i bez něj.
  - **Ověřeno na emulátoru**: chat s botem, výchozí „Vypnuto (výchozí)" → Fotky → výjimka na
    serveru, fotka poslaná botem se hned uložila do `Pictures/Plume` (log „Do galerie uloženo"),
    pak „Odebrat výjimku" vrátilo „Vypnuto (výchozí)". iOS vyzkoušené není (ani link
    frameworku se nespouštěl).
- **Ověřeno**: `AutosaveTest` (výjimka přebije druh, kdy stahovat fotku a video), `AutosaveWorkerTest`
  (stáhne a uloží, skupina se neukládá, bez automatického stahování se čeká na cizí stažení,
  nestažené se neuloží); na emulátoru skutečné nastavení účtu a dialog (zavřený přes Zrušit),
  a **se sondou** (v paměti podstrčené „fotky ze soukromých chatů", na server nic) uložení
  existující fotky do `Pictures/Plume` i skutečné nově příchozí fotky ze soukromého chatu.
  **Změna nastavení na serveru a iOS vyzkoušené NEJSOU** (iOS jen přeložené) — nastavení platí
  pro celý účet včetně oficiálních aplikací.
- **„Odebrat všechny výjimky" pod seznamem výjimek je `clearAutosaveSettingsExceptions`**
  (potvrzení, výchozí pravidla zůstanou; testy `AutosaveClearExceptionsTest`). Seznam zmizí až
  po odpovědi a novém čtení, ne předem — ViewModel mezipaměť repository po zápisu zahodí stejně
  jako u `set`. Ověřeno na emulátoru: výjimka „Fotky" založená v profilu kanálu se v Úložišti
  ukázala s řádkem „Odebrat všechny výjimky" a po potvrzení zmizela i se sekcí.
