# Android TV

Samostatná aplikace pro televize (`client/tvApp`). Plán a co zbývá: `docs/roadmap.md`, „Android TV".

## Skladba

- **Stojí jen na `:client:core`** (a přes něj `:client:resources`), stejně jako hodinky
  (`docs/poznatky/wear-os.md`). Vrstvu kolem TDLib dostane celou z `coreModule()`
  (`TvApplication`), UI telefonu (`shared`, `appModule()`) ani jeho knihovny do APK nejdou.
  TDLib se startuje s procesem a `ConnectionController` obnovuje spojení po návratu z pozadí.
- **TDLib na televizi běží bez úprav**: Android TV je obyčejný Android a wrapper balí nativní
  knihovnu pro všechna potřebná ABI.
- **ABI `arm64-v8a`, `armeabi-v7a` a `x86_64`.** Velká část televizí a přehrávačů (Chromecast
  s Google TV, spousta televizorů) jede 32bitový systém i na 64bitovém procesoru — mají málo
  paměti. Bez `armeabi-v7a` by se na ně aplikace vůbec nenainstalovala. `x86_64` je kvůli
  emulátoru Android TV na Intelu; TDLib má na ABI přes 15 MB.
- **Hook `TdlibJsonRepair`** dává plugin `plume.tdlib-android` jako u telefonu a hodinek
  (CLAUDE.md: každý vstupní bod s TDLib).
- **`applicationId` je stejné jako telefon** (`eu.tintera.plume`), aby šla televize v Play do
  téhož záznamu. Třídy mají vlastní balíček `eu.tintera.plume.tv`. **`versionCode` je posunutý
  o 200 000 000** (hodinky 100 000 000): Play nevezme dva bundly se stejným číslem.
- **Telefon televizní bundl nedostane**: manifest chce `android.software.leanback`
  (`required="true"`) a dotyk má `required="false"`. Vyšší `versionCode` tedy telefonní
  aplikaci nezastíní — stejná úvaha jako `uses-feature watch` u hodinek.
- **Banner v launcheru** (`drawable-xhdpi/tv_banner.png`, 320 × 180 dp) se generuje
  z `play/tools/icon.py` (`python3 play/tools/icon.py tv`) z téže geometrie pírka jako ikona.
  Google chce v banneru jméno aplikace; vektor text neumí, proto PNG se jménem v Bricolage.
- **Chat se intentem (`eu.tintera.plume.tv.CHAT_ID`) otevře jen v ladicím buildu**
  (`FLAG_DEBUGGABLE`). Aktivita je exportovaná a extra by mohla poslat kterákoli aplikace
  v televizi; otevřením se zprávy označí jako přečtené. Až chat bude otevírat notifikace nebo
  karta Google TV, půjde to přes `PendingIntent` a neexportovanou cestu.
- **Složka obnovená z uloženého stavu se ověří**: když se do pěti vteřin neobjeví mezi složkami
  účtu (smazaná v telefonu, než se proces obnovil), vrátí se hlavní seznam. Jinak záložky
  zvýraznily „Všechny chaty" a seznam zůstal prázdný.
- **Aktivita má `LEANBACK_LAUNCHER` i `LAUNCHER`.** První dává banner v launcheru televize,
  druhý ji ukáže v „Aplikacích" Google TV a dá se spustit `am start` i na emulátoru bez
  televizního launcheru.

## Skladba obrazovky (podle návodů Google)

Podle [TV components](https://developer.android.com/design/ui/tv/guides/components) a
[Layouts](https://developer.android.com/design/ui/tv/guides/styles/layouts), procházeno
27. 11. 2026. Co z nich plyne pro Plume:

- **Seznam chatů je svislý dvouřádkový seznam s avatary** (`ListItem`). Přesně to
  Google doporučuje na kolekci, ze které se vybírá jedna položka (lidé a entity kulatě).
  **Immersive list** (řada karet a velký náhled na pozadí, který sleduje fokus) je podle návodu
  pro pár vybraných položek (novinky, populární), ne pro dlouhý seznam — na chaty se nehodí.
  Karty v řadách jsou pro vizuální katalog (objevování kanálů, feed příspěvků).
- **Avatar je sdílený s telefonem a hodinkami** (`ChatAvatar` a `avatarShape` z
  `:client:ui-components`, `docs/poznatky/sdilene-ui.md`): dvě iniciály na tónu z id chatu,
  Uložené zprávy na `primary`. Barvy mu dává `TvTheme` (`LocalPlumeColors` z `TvColors.plume`)
  a fotky `BitmapFileImageLoader`. Dřív tu byla kopie s jednou iniciálou na `primaryContainer`.
- **Tvar avataru nese druh chatu jako na telefonu**: člověk kruh, skupina čtyřlaločná sušenka,
  kanál zaoblený čtverec. Tvar dostane avatar
  všude, kde se ví druh chatu: seznam, náhled, hlavička konverzace a feedu kanálu, hledání,
  přeposlání, výběr chatu spořiče a řada a prohlížeč příběhů (i zaostřená plocha v řadě má tvar
  autora). Odesílatel (reakce) zůstává kulatý jako na telefonu. Avatar se NEmorfuje: tvar
  nese druh, ne stav — fokus má prstenec a zvětšení.
- **Lem příběhů jde po tvaru avataru**, ne po kruhu (`storyRing` z `:client:ui-components`,
  týž jako na telefonu; do 28. 11. 2026 port `storyRingSegments`). V řadě příběhů leží na kraji
  zaostřitelné plochy (záporná mezera `gap = -width`), v řádku a hlavičce kolem avataru. Příběh
  jen pro blízké přátele má nezhlédnuté dílky v `tertiary` jako na telefonu: obrys tvaru přes `PathMeasure`, horní střed se hledá vzorkováním (každý tvar
  začíná obrys jinde) a dílky jdou po směru hodinových ručiček. Ověřeno na emulátoru
  s podstrčenými příběhy u skupiny i soukromých chatů.
- **Čas u chatu je krátký sloupec jako na telefonu** (`asRelativeTime` z `core`: dnes hodina,
  pak „včera", zkratka dne a „26. 11."), i u zpráv ve výsledcích hledání. Dřív tam bylo celé
  datum („26. listopadu", `asDate`): seznam je úzký (kolem 360 dp) a datum bralo místo názvu,
  při písmu systému 1,3 z „Short Drama BL | AI Dramas" zbylo „Short Drama BL | …". S krátkým
  sloupcem „Short Drama BL | AI Dra…". Ověřeno 27. 11. 2026 na emulátoru při 1,3 i 1,0
  (dnešní, včerejší, „út", „so", „17. 11."); výsledky hledání jen přeložené (táž funkce).
- **Z immersive listu si seznam bere náhled**: vpravo zaostřený chat (`ChatPreview`), jeho
  poslední fotka nebo video přes pozadí celé obrazovky (prolíná se i pod záložky) a poslední
  zprávy (co z historie náhled ukáže, říká `chatPreviewOf` v `:client:ui-model`; televize
  jen načítá historii a kreslí). Obraz je zarovnaný doprava nahoru (Google: hlavní motiv vpravo nahoře) a zleva
  a zespodu ho kryje přechod do plochy, takže text zůstává čitelný. Načítá se se zpožděním
  300 ms (`getChatHistory`, 20 zpráv) — rychlé projíždění šipkou nemá číst historii každého
  řádku. `getChatHistory` chat neotevírá ani nehlásí přečtení. **Historie se dočítá po
  stránkách** (nejvýš tři čtení, `PREVIEW_PAGES`): TDLib vrací napoprvé jen to, co má v lokální
  databázi, po startu aplikace často jedinou zprávu, a náhled pak ukázal jen ji (ověřeno 28. 11.
  2026, po opravě čtyři zprávy u Notifikátora, Pixelu 7 Pro i skupiny). Mezivýsledek se ukáže
  hned, ale nepřebije bohatší náhled z mezipaměti se stejnou poslední zprávou — návrat na chat
  by jinak bliknul na jednu zprávu.
- **Složky jsou záložky nahoře** (`TabRow` s pilulkou), ne lišta: záložky jsou podle návodu
  pro rovnocenné sekce jedné obrazovky a smí jich být kolik je potřeba. `NavigationDrawer` je
  „páteř" aplikace jen pro hlavní cíle (pět až šest, s ikonami) — první verze ho měla na složky
  a s víc složkami by přetekl. Hledání a Nastavení jsou záložky jen s ikonou na začátku a na
  konci řady, jako v horní navigaci Google TV (viz „Hledání" a „Úklid mezipaměti").
  Záložka se vybírá už zaostřením (`onFocus`), jako všude na TV.
- **Všechny záložky mají stejnou výšku obsahu** (`TAB_HEIGHT`, 32 dp; text na střed přes
  `heightIn` + `wrapContentHeight`). `TabRow` kreslí záložky od HORNÍ hrany řádku, ale pilulku
  vybrané nebo zaostřené záložky (její výšky) zarovná ke SPODNÍ. Záložka s lupou (64 px)
  byla vyšší než textové (58 px: Figtree 14 sp s oříznutým prokladem a 6 dp odsazení), takže
  text seděl o 3 dp nad středem pilulky. Změřeno z `uiautomator dump`: řádek i záložka
  s lupou 104–168, textová 104–162, pilulka na snímku 110–168.
- **Text v poli s minimální výškou patří na střed** (`contentAlignment = CenterStart`
  v `decorationBox`). Pole psaní zprávy má `heightIn(min = 56.dp)`, což je víc než řádek
  s odsazením, a `Box` kreslí obsah od horní hrany: text seděl o 4,5 dp nad středem (pole
  494–606 px, text 522–560). Pole bez minimální výšky (heslo, hledání) to nemají.
- **Barvy uvnitř zaostřeného řádku a karty se počítají s plochou `inverseSurface`** (světlou).
  Co bere barvu obsahu (`LocalContentColor`), přepne se samo. Barva nastavená výslovně ne:
  odznak nepřečtených v `primary` (v tmavém schématu taky světlý tón) se zaostřeným řádkem
  skoro splýval, a tečka bez počtu by zmizela. Zaostřený řádek mu proto dává `primaryContainer`,
  jako má avatar vedle. Totéž řeší lem příběhů (`storyRing(onInverse)`).
- **Odznaky v řádku chatu mají tatáž pravidla jako telefon** (`unreadSignals` z `ui-model`,
  test `UnreadSignalsTest`; kreslí `UnreadBadges.kt`): před počtem kulaté značky hlasu
  v anketě, reakce a zmínky (`UnreadMark` s ikonou a popisem pro čtečku), ztlumený chat tlumí
  jen počet. Dřív televize ukazovala jen počet a zmínku ve skupině se stovkou nepřečtených
  nebylo poznat. Ručně označený chat bez počtu je dál tečka (`markedOnly`) — telefon ho nese
  tučným názvem, řádek na televizi tučné písmo nemá. Ověřeno 9. 12. 2026 na `Plume_TV`:
  reakce testovacího bota na vlastní zprávu ukázala srdíčko vedle „1", čitelné i na
  zaostřeném řádku.
- **Bezpečné okraje 58 dp po stranách a 28 dp nahoře a dole** (`SAFE_HORIZONTAL`,
  `SAFE_VERTICAL`; 5 % z 960 × 540 dp). Návod má na téže stránce i 48 / 27 dp; drží se
  přísnější varianta. Pozadí okraje nerespektuje (Google: „fill the full screen").
- **Návrh v 960 × 540 dp** (televize 1080p má hustotu 320), mřížka 12 sloupců po 52 dp
  s mezerou 20 dp; šířky karet pro N vedle sebe: 1 = 844, 2 = 412, 3 = 268, 4 = 196 dp.
- **Přehrávač návod nepopisuje** (stránka o médiích mezi komponentami není); ovládání je
  podle systémových přehrávačů, viz „Video".

## UI

- **Compose for TV (`androidx.tv:tv-material` 1.1)**, ne M3 z telefonu: televize se ovládá
  fokusem a šipkami ovladače, komponenty telefonu stojí na dotyku (tvar měnící se při stisku,
  tahy). Zaostřený prvek se v tv-material zvětší a změní plochu — fokus je na televizi jediný
  „kurzor", který uživatel vidí, takže každý ovládací prvek musí jít zaostřit a být vidět, kde
  fokus je.
- **Seznamy jsou z běžného `foundation`** (`LazyColumn`), ne `androidx.tv.foundation`: lazy
  seznamy pro TV jsou zastaralé, běžné od Compose 1.7 fokus a posun za ním umí samy.
- **Jediná závislost na M3 telefonu je `LoadingIndicator`** (`libs.compose.material3`):
  tv-material indikátor čekání nemá. Barvu dostává výslovně z tv schématu — výchozí by si vzal
  z `MaterialTheme` telefonu, který tu není nastavený.
- **„Připojování…“ jen ke skutečnému připojování** (stavy přihlášení v `TvApp`). Obyčejné
  čekání na data (seznam chatů, konverzace, feed kanálu, komentáře, hledání, Instant View) má
  „Načítání…“ (`tv_loading`) a přehrávač, prohlížeč a příběhy jen indikátor bez textu
  (`LoadingScreen()`). Dřív měly všechny `connection_connecting`, takže každé spuštění videa
  ukázalo přes celou obrazovku „Připojování…“ a vypadalo to jako výpadek spojení.
- **Téma je vždy tmavé**: světlá plocha v tmavém pokoji oslňuje a Google ji na TV
  nedoporučuje. Barvy z tapety televize nemá.
- **Paleta je z barvy Plume, ne výchozí tv-material** (`TvColors`). Holé `darkColorScheme()`
  je základní paleta M3: fialová primární barva a plochy s fialovým nádechem, takže televize
  jako jediná část Plume neměla barvy aplikace. Schéma je z palety Plume jako na telefonu
  a hodinkách (`plumeDynamicScheme(ThemeColor.BLUE.seed)` z `:client:ui-tokens`, přes
  `toColorScheme` z materialkoloru; dřív kopie seedu a stylu) a role se přepíšou do schématu tv-material jedna k jedné (`outline` → `border`).
  Volba barvy z telefonu sem nejde: televize má vlastní sezení a nastavení telefonu nevidí.
- **Schéma tv-material nemá stupně `surfaceContainer*`**, proto je nese `TvSurfaces` vedle
  něj. Dialog stojí na `surfaceContainerHigh` jako `AlertDialog` na telefonu. Dřív měl
  `surfaceVariant`, tedy stejnou barvu jako výchozí nezaostřené `Button` z tv-material
  (`surfaceVariant` s průhledností 0,8, ověřeno v bajtkódu `ButtonDefaults.colors`).
  Tlačítka s plochou splývala a jako tlačítko bylo vidět jen to zaostřené (bílé `onSurface`).
- **Navigace jsou dvě úrovně ve stavu** (`TvNavigation`): seznam a otevřená konverzace, zpět
  tlačítkem ovladače (`BackHandler`). Knihovna navigace by na dvě obrazovky jen přibyla.
- **Seznam po návratu z konverzace stojí, kde stál, a fokus je na chatu, ze kterého uživatel
  odešel.** `LazyListState` (zvlášť pro každou složku) a poslední otevřený chat proto drží
  navigace, ne obrazovka — seznam s konverzací z kompozice odchází. Bez vráceného fokusu nebyl
  fokus po návratu nikde a první šipka skočila do lišty složek.
- **Fokus se přenastavuje, dokud uživatel sám nepohne šipkou.** Složka se dočítá po dávkách
  a chaty s vyšším pořadím přibývají NAD zaostřeným řádkem; `LazyColumn` drží první viditelný
  řádek podle klíče, takže zaostřený odjel nad horní okraj a fokus nebyl vidět — první šipka
  dolů pak „naskočila" kdesi uprostřed seznamu (ověřeno na emulátoru při prvním otevření složky
  Kanály). Řešení: dokud fokus nedostane jiný řádek, každá změna seznamu znovu posune
  zaostřený řádek do obrazu a vyžádá fokus (`navigated` v `ChatList`).
- **Při procházení záložek si seznam fokus nebere** (`takeFocus`): přenastavování fokusu výš
  by ho při každém přepnutí složky (záložka se vybírá už zaostřením) vytáhlo ze záložek dolů.
- **Konverzace je stav v kompozici, ne ViewModel** (`ConversationState`): ViewModel by žil
  v úložišti aktivity i po zavření chatu a `closeChat` by TDLib nikdy nedostala. **Zprávy, odběry,
  dočítání starší i novější historie, okno kolem zprávy, klíče položek a citace jsou
  `LiveConversation` z `:client:core`** nad `MessageTimeline` (pravidla zápisu společná
  s telefonem), sdílená s hodinkami; televizní obal přidává jen žádosti o skok (`jump`), práva
  psát a akce nad zprávou. Okno a novější stránky dřív psal znovu sám (viz „Jedna časová osa
  zpráv" v `konverzace-zobrazeni.md`). Odeslání z okna vrátí seznam k přítomnosti (`withNew` odesílané
  zprávy), starší se dočtou — ověřeno na `Plume_TV_Play` odpovědí z nabídky nad zprávou. Zprávy jsou
  zaostřitelné jednotlivě (`focusable` s rámečkem), seznam je obrácený (nejnovější dole)
  a starší historie se dočítá, když se fokus blíží horní hraně. Předěl dne je nezaostřitelný
  — šipka ho přeskočí. **Zpráva vyšší než obrazovka** se šipkou napřed odroluje (viz „Dlouhé
  zprávy").
- **Písma jsou tatáž jako na telefonu** (`tvTypography`: Figtree a Bricolage z
  `:client:resources`, proložení podle `theme/Typography.kt`). Výchozí škála tv-material je
  Roboto a vedle zbytku Plume vypadala cize.
- **Heslo dvoufázového ověření je `BasicTextField`** v plošce s rámečkem fokusu: tv-material
  textové pole nemá. Píše se systémovou klávesnicí televize (na Google TV i hlasem z ovladače).
  Telefonní číslo a kód se na televizi nezadávají — přihlášení je jen QR kódem, jako na hodinkách.

## Formátovaný text a spoilery

- **Text zpráv se kreslí s entitami** (`rememberRichText` v `RichText.kt` nad `buildMessageText`
  z `:client:ui-components`, tatáž stavba jako na telefonu a hodinkách): tučné, kurzíva,
  podtržení, přeškrtnutí, kód (neproporcionální písmo na tónovaném podkladu), citace
  (navíc podklad a kurzíva, `quoteStyle`), odkazy, zmínky, tagy a příkazy v barvě motivu —
  zmínky jen označené (`markInertEntities`), klikat v textu ovladačem nejde. Od 28. 11. 2026
  spoiler jako na telefonu: zakrytý plnou plochou v barvě textu, odkrytý s jemným podkladem. Dřív byl všechno holý
  text. V bublině konverzace, v popisku média a v detailu příspěvku kanálu.
- **Odkaz na Telegram otevře OK na zprávě** (`telegramLinkOf` v `:client:ui-model`: první `t.me/…`, `telegram.me/…`,
  `tg://…` nebo `@zmínka` v textu — co je odkaz na Telegram, rozhoduje `isTelegramLink`
  z `:client:ui-model` jako na telefonu; `MediaActions.openLink`). Pořadí OK: médium, odkaz, skok na
  citovanou zprávu — v odpovědi s odkazem je odkaz to nové. Cíl rozhodne `resolveLink`: chat
  se otevře, odkaz na zprávu skočí na ni; co televize neumí (pozvánka, bot se startem,
  samolepky), ohlásí toast. **Odkazy na web se nechávají být**: prohlížeč televize obvykle
  nemá a OK by jen ohlásilo „neotevřu" a vzalo zprávě skok na citaci. V odchozí bublině jsou
  odkazy v barvě textu s podtržením — `primary` na `primaryContainer` nemá kontrast.
- **Zpět vrací do chatu, ze kterého se odkazem přišlo**, na zprávu s odkazem (zásobník
  `linkHistory` v `TvNavigation`); až když je prázdný, na seznam. Otevření chatu ze seznamu
  nebo z hledání zásobník zahodí. V detailu příspěvku kanálu otevírá odkaz OK, když příspěvek
  nemá médium. Ověřeno na emulátoru: odkaz `t.me/DurgerKingBot` z chatu s testovacím botem
  otevřel Durger King, Zpět vrátil na zprávu s odkazem.
- **Spoiler je nečitelný blok (průhledné písmo na podkladu), první OK na zprávě ho odkryje**;
  teprve další OK dělá, co zpráva umí (médium, skok na citaci). V detailu příspěvku stejně.
  Jiná barva písma místo průhledné by obsah vyzradila.
- **Kde se text kreslí holý, spoiler se zamaskuje znaky „▒"** (`maskSpoilers` z `:client:ui-model`,
  totéž dělá `summaryText` pro jeden řádek zprávy na všech platformách): řádek seznamu
  chatů, náhled zaostřeného chatu, výsledky hledání a karta příspěvku ve feedu. Bez toho by
  tam spoiler byl čitelný, přestože ho bublina skrývá.
- Vlastní emoji se kreslí jako obrázek (viz „Vlastní emoji"), datum a čas textem od pisatele.
- Ověřeno na emulátoru se zprávou od testovacího bota (`parse_mode=HTML`, všechny styly,
  `tg-spoiler`, `blockquote`): bublina, maska v náhledu chatu, odkrytí OK. Detail příspěvku
  kanálu se spoilerem ověřený není.

## Spoilery, citlivý obsah a mizející média

Fotky a videa se spoilerem, citlivým obsahem nebo s časovačem byly na televizi do 28. 11. 2026
vidět ostře — v konverzaci, ve feedu kanálu, v prohlížeči i na pozadí náhledu chatu. Filtroval je
jen spořič. Společné kousky jsou v `HiddenMedia.kt`.

- **Spoiler a citlivé médium se kreslí jako rozmazaná zmenšenina ze zprávy** (`minithumbnail`,
  kolem 40 px, přišla se zprávou, nic se nestahuje) pod tmavým závojem se štítkem „Spoiler" /
  „Citlivý obsah" a „Zobrazíš tlačítkem OK" (`MediaCoverBox`). Dlaždice alba, karta ve feedu
  a Rozkoukaná videa mají jen ikonu, štítek se tam nevejde. **Zakryté médium se ani nestahuje**
  (`rememberImage(null)`), odkrytí ho teprve načte.
- **Citlivý obsah vede `core` i jako spoiler** (`hasSpoiler = content.hasSpoiler || hideSensitive`),
  takže televize ho schová, kdykoli by ho schoval telefon; `isSensitive` mění jen štítek. Volba
  „Zobrazovat citlivý obsah" je v nastavení účtu na serveru, televize ji jen respektuje.
- **První OK na zprávě odkryje VŠECHNO skryté naráz**: spoiler v textu i zakrytá média, u alba
  všechny položky. Teprve další OK pustí video nebo otevře prohlížeč. Stejně v detailu příspěvku
  kanálu. Po jednom OK na každou položku alba by se šipky do strany (výběr položky) a odkrývání
  pletly.
- **Odkrytí platí pro celý běh aplikace a všude** — `RevealedSpoilers` z `core` (jako na telefonu),
  ne `remember` u řádku: odkrytá fotka zůstane odkrytá po odrolování, v prohlížeči i na kartě
  feedu. Po restartu aplikace je zase zakrytá.
- **Prohlížeč zakrývá taky** — šipkami se v něm dá dojít na neodkryté médium jinde v chatu. OK
  na zakrytém médiu ho odkryje (nepřiblíží ani nepustí).
- **Mizející a tajná média televize neukazuje vůbec** (`isSelfDestruct`: `isSecret` nebo
  `selfDestructType` v médiu, nebo `selfDestructType` na zprávě — jednorázová hlasovka a kolečko
  ho mají jen tam). Fotka a video mají plochu bez zmenšeniny se štítkem „Mizející fotka/video"
  a „Zobrazí se jen v telefonu", hlasovka a kolečko místo přehrávače oznámení
  (`SelfDestructNotice`). OK nic nedělá (`mediaOpenAction` vrátí `null`) a do prohlížeče ani
  fronty videí nejdou: otevření by zprávu spotřebovalo (odpočet běží od zobrazení) a na velké
  obrazovce v obýváku by ji viděl kdokoli.
- **Kde uživatel nic neodkrývá, skryté médium vůbec není** (`showsUncovered`): pozadí náhledu
  chatu vezme nejnovější médium, které skryté není, a fronta „kanál jako pořad" spoiler video
  přeskočí — po dohrání předchozího by se ukázalo bez odkrytí.
- **`Modifier.blur` rozostří až od Androidu 12**; na starší televizi zbude zvětšená zmenšenina,
  která je rozmazaná sama (stejná úvaha jako `BlurredPlaceholder` na telefonu).
- **Ověřeno 28. 11. 2026 na emulátoru `Plume_TV_Play`** s fotkou, videem a albem se spoilerem
  od testovacího bota (`has_spoiler` v Bot API): zakrytí v bublině, kartě i dlaždicích alba, OK
  odkryje a nepustí, druhé OK pustí; album odkryté jedním OK; v prohlížeči zakrytá neodkrytá
  fotka a OK ji odkryje i v konverzaci; pozadí náhledu chatu přeskočí nejnovější fotku se
  spoilerem; po restartu aplikace zase zakryté. **Mizející fotka ověřena týž den** (poslal ji
  uživatel z telefonu do Notifikátora): černá plocha bez zmenšeniny se štítkem a „Zobrazí se jen
  v telefonu", OK nic neotevře, v prohlížeči chybí (fotka před ní je poslední položka) a pozadí
  náhledu chatu ji přeskočí. Bot ji poslat neumí (Bot API časovač nemá). **Neověřené**: mizející
  hlasovka a kolečko, citlivý obsah (posílá ho jen server) a feed kanálu (testovací účet nemá
  kanál se spoilerem) — jdou stejnými funkcemi.

## Náhled odkazu a Instant View

- **Zpráva s náhledem odkazu je karta ze dvou částí jako na telefonu** (`LinkPreviewSplitCard`
  v `LinkCard.kt`, díly z `linkCardParts` v `ui-model`): text v barvě bubliny, velký obrázek se
  stropem 120 dp, popis webu v `tertiaryContainer`. Dřív tónovaný blok uvnitř bubliny (karta
  v kartě), viz „Karta odkazu" v `sdilene-ui.md`. Ověřeno 9. 12. 2026 na `Plume_TV_Play`.
- **Náhled odkazu pod textem zprávy s přílohou nebo citací** (`LinkPreviewCard`): web, nadpis
  a popis v tónovaném bloku, v konverzaci i v detailu příspěvku. Dřív televize náhled nekreslila vůbec a zpráva
  s článkem byla jen adresa. **Obrázek náhledu se vynechává** — bublina by s ním byla vyšší
  než obrazovka a na rozhodnutí, jestli článek otevřít, stačí nadpis.
- **Stránka s Instant View má na kartě výzvu „OK: číst v aplikaci"** a OK na zprávě otevře
  čtečku (`InstantViewScreen`, `MediaActions.openArticle`; pořadí OK: médium, článek, odkaz na
  Telegram, citace). Stránku dává `InstantViewRepository` z `core` jako text s entitami
  a médii (`MessageBody` + `Article.media`), tentýž převod jako u článku ve zprávě.
- **Čtečka**: sloupec na čtení (900 dp) uprostřed, nadpis, text s formátováním
  (`rememberRichText`) rozdělený v místech médií **sdíleným `articleSegments` z `ui-model`**
  (totéž jako bublina článku a čtečka na telefonu, viz „Články" v `typy-zprav.md`), fotky
  a náhledy videí. Média jedné koláže stojí vedle sebe po třech, nižší než samostatná fotka.
  Stránka psaná zprava doleva se tak i sází (`isRtl`, jako telefon). Dřív měla televize vlastní
  kopii rozdělení: koláž byla fotky pod sebou, kotva mimo text se neověřovala a RTL chybělo.
  Šipky nahoru a dolů rolují, Zpět zavře a fokus se vrátí na zprávu. Média se jen ukazují —
  ovladačem by se mezi nimi v textu nedalo vybírat. Neúplný článek končí větou, že zbytek je
  na webu; stránka bez Instant View hláškou.
- Ověřeno na emulátoru s `telegra.ph/api` od testovacího bota: karta s výzvou, čtečka
  s formátováním, rolování, návrat Zpět. **Článek s obrázky ověřen 9. 12. 2026** na
  `Plume_TV_Play` (`telegram.org/blog/700-million-and-premium` v Uložených): text s tučnými
  úseky a citací, obrázky v místech, kde v článku stojí. Koláž a RTL na zařízení neověřené
  (kryje je `ArticleSegmentsTest`).

## Video

- **Přehrávání za běhu stahování je v `:client:core`** (`core/video`: `StreamingSource`,
  `streamOriginalVideo`, `downloadHeadsTo` v `commonMain`, `PartialFileDataSource` v
  `androidMain`). Dřív bylo ve `shared` a televize by ho musela kopírovat. Balíček zůstal
  stejný, takže telefon se změnou importů nemusel měnit. `core` kvůli tomu táhne jen
  `media3-datasource` (`api`, typ je ve veřejném API zdroje), přehrávač si přidává, kdo přehrává.
- **Skladba přehrávače** (30. 11. 2026 rozdělený z jednoho souboru o 1 300 řádcích):
  - `TvVideoPlayback` (`VideoPlayback.kt`) v `TvNavigation`: JEDEN ExoPlayer a jedna
    `MediaSession` po celou dobu, kdy je přehrávač otevřený; videa z fronty se v nich střídají
    (`play` zvenčí, `next`, `previous`). Drží i to, co platí pro celé sledování: frontu
    s historií pro Předchozí a odpočtem dalšího videa (`queue`, `VideoQueue` z `:client:video`
    od kroku 4), ruční volbu kvality a fokus. Rychlost pamatuje `TvVideoSpeedStore` (`SharedPreferences`,
    nastavení aplikace ze `shared` televize nemá) a mění ji session.
  - **Služby televize jsou `TvVideoHost`** (krok 5): zmenšení do rohu (`minimized`, povely
    `Minimize` / `Restore` od session) a systémové ovládání. `MediaSession` zakládá
    `VideoMediaSession` z `:client:video` (androidMain) nad enginem při otevření přehrávače
    a uvolní ji při zavření; její obal `VideoSessionPlayer` nabízí další/předchozí a hlásí je
    jako `SystemControl`, které `TvVideoPlayback` pošle do fronty. Telefon má tentýž obal ve
    `VideoPlaybackService` (viz „MediaSession pro video" v `prohlizec-medii.md`). Název na
    kartě „Právě hraje" je `videoTitle` z ui-model jako v notifikaci telefonu (první řádek
    popisku, jinak smysluplné jméno souboru) a mění se s videem z fronty (`setTitle`), relace
    zůstává. Dřív karta název neměla vůbec: relace brala metadata ExoPlayeru a soubory
    z Telegramu je nemají.
  - **Pravidla JEDNOHO videa jsou `VideoSession` z `:client:video`** (od 11. 12. 2026, krok 2
    návrhu `docs/navrh-video-prehravac.md`): kvalita a soubor, načítání, pozice a Rozkoukaná
    videa, dohrání a chyba, přetáčení, skoky, „Pokračuje od…"; od kroku 3 i rychlost, kdy je
    vidět ovládání, kapitoly z popisku, mapa storyboardu a „končí v". `TvVideoPlayback.show` starou
    session zavře (zapíše pozici, zruší stahování opuštěného souboru), engine vyprázdní a založí
    novou — nic z předchozího videa do dalšího nepřeteče. Obrazovka čte `session.state`
    (mění se po povelu nebo události) a `session.progress` (pozice a soubor, jen lišta, náhled
    a proužek minipřehrávače) a mění je jen `dispatch`. Klávesy: `handlePlayerKey` převede kód
    klávesy na `VideoKey` (`videoKeyOf`) a vykoná povely, které vrátí společná tabulka
    `videoKeyCommands` z `:client:video` (krok 4; pořadí priorit a testy `VideoKeyMapTest` tam). Zmenšení a návrat jdou přes `VideoAction.Host` — session před zmenšením
    zruší přetáčení a nápovědu, `TvVideoPlayback` jako `VideoHost` jen přepne okno. Pozici při
    odchodu do pozadí zapíše `rememberTvVideoPlayback` (`ON_STOP` → `session.save()`). Do
    prosince 2026 to byly `VideoItemState`, `VideoSourceLoader` a `VideoProgressTracker`
    v composable funkcích. Viz „Modul :client:video" v `docs/poznatky/prohlizec-medii.md`.
  - **Krok 5 ověřen 12. 12. 2026** na témže emulátoru: po otevření videa je v `dumpsys
    media_session` relace `plume-tv-video` (PLAYING), `cmd media_session dispatch previous`
    vrátí video z 34:38 na začátek (přes `SystemControl` a frontu), Mini player zmenší do rohu
    a pauza přes relaci jde i tam, Zpět přehrávač zavře a relace zmizí, nové otevření ji
    založí znovu.
  - **Krok 4 ověřen 12. 12. 2026** (fronta a tabulka kláves) na témže emulátoru: první OK
    jen ukáže ovládání, druhé pozastaví, `MEDIA_PREVIOUS` po pár minutách vrátí video na 0:00,
    číslice nastaví cíl s náhledem a OK skočí, Zpět přehrávač zavře. Další video a odpočet na
    zařízení neověřené (na účtu nebyl chat s videi za sebou), drží je `VideoQueueTest`.
  - **Krok 3 ověřen 12. 12. 2026** na témže emulátoru s 53minutovým videem z Rozkoukaných:
    ovládání zmizí po 4 s, první OK ho jen ukáže (video hraje dál), s otevřenou řadou akcí
    zůstává a po jejím zavření zmizí; Rychlost 1× → 1,5× přepočítá „končí v" a znovu otevřené
    video ji má; náhled přetáčení ukáže cíl s posunem. Kapitoly a dlaždice storyboardu na
    zařízení neověřené (video je nemělo), drží je testy session.
  - **Ověřeno se session 11. 12. 2026** na emulátoru Google TV (API 36) s tříhodinovým videem
    v komentáři kanálu (stream za běhu stahování, jedna kvalita): navázání a „Pokračuje od…"
    i s Od začátku, přetáčení s náhledem a skok na OK (i během nápovědy, kterou přetáčení
    schová), zrušení Zpět a samo po nečinnosti, mediální klávesa přehrát/pauza, minipřehrávač
    z řady akcí, zápis pozice při odchodu do pozadí (po `force-stop` v Rozkoukaných),
    zavření a nové otevření videa. **Jednou OK po dvou krocích přetáčení video pozastavilo
    místo skoku** a ani na tři další pokusy (i během nápovědy) se to nezopakovalo — kdyby se
    vrátilo, hledat, jestli OK nedošlo dřív než kroky (`state.scrub` je v tu chvíli `null`).
    Odpočet dalšího videa a Další se neověřily (video bylo jediné ve vlákně), stejně jako
    výměna kvality.
  - `VideoPlayerScreen`: jen poskládání kolem jednoho boxu s fokusem; fokus
    (`VideoPlayerFocus.kt`), klávesy (`VideoPlayerKeys.kt`), lišta (`VideoPlayerControls.kt`),
    řada akcí (`VideoPlayerActions.kt`) a vrstvy přes video (`VideoPlayerOverlays.kt`) zvlášť.
  - **Proč ne nová instance pro každé video**: tak to bylo (`key(fileId)` kolem celé obrazovky)
    a s každým videem z fronty zanikl a vznikl ExoPlayer, relace i zaostřený box. Právě při té
    výměně se fokus nejsnáz ztratil (Shield, viz „Fokus přehrávače") a karta „Právě hraje" na
    Google TV pokaždé zanikla.
  - **Přehrávač je `ExoVideoEngine` z `:client:video`** (od 11. 12. 2026, krok 1 návrhu
    `docs/navrh-video-prehravac.md`): session sbírá `engine.state` a dohrání a chybu vyřizuje
    na přechodu fáze; `PlayerView` a `MediaSession` dostávají `engine.player`. Opožděné dohrání předchozího videa by jinak
    spustilo odpočet u nového; dřív to hlídala značka položky (`mediaId`), teď engine počítá
    stav z přehrávače, který je po výměně prázdný. Výměna videa starý zdroj hned odebere (`unload`)
    a zapne `playWhenReady` — Předchozí nebo Další z pauzy nové video pustí, jako dřív s novým
    přehrávačem (bez toho zůstalo pozastavené, ověřeno na emulátoru).
  - **Ověřeno s enginem 11. 12. 2026** na emulátoru Google TV (API 36) s kanálem hodinových
    videí: navázání na uloženou pozici, pauza a přehrání přes `MediaSession`, přetáčení
    s náhledem, dohrání s kartou odpočtu a samo puštěné další video, zrušení odpočtu Zpět
    (video stojí na konci), Předchozí (napřed na začátek, do 3 s předchozí video),
    minipřehrávač v rohu (hraje dál, průběh i živá pozice na kartě feedu). Video
    z Rozkoukaných fronty nemá, takže po dohrání jen stojí. Výměna kvality a přechod
    nerozběhnutého streamu na celý soubor jen v testech (videa měla po jedné kvalitě).
  - **Konec videa bývá o pár sekund dřív, než říká délka z metadat** (odpočet tak přišel
    dřív, než se čekalo). Při testu odpočtu se proto skáče aspoň 20 s před konec a karta se
    hlídá výpisem UI (`uiautomator dump`, text „Cancel"), ne snímky po vteřině.
  - **Stovky šipek v jednom `adb shell input keyevent 22 22 …`** (skok na konec hodinového
    videa, krok je 10 s a 30 s až při podržení) příkaz vrátí dřív, než aplikace všechny
    zpracuje: OK poslané hned potom se ztratilo a skok se neprovedl. Pár vteřin počkat.
- **Obraz** v `PlayerView` bez vlastního ovládání (jen povrch a poměr stran), ovládání v Compose. OK / Přehrát-Pozastavit přepíná, šipky vlevo a vpravo
  (i přetáčení na ovladači) přetáčejí po 10 s (viz „Přetáčení s náhledem snímku"), Zpět zavře. Ovládání se po 4 s přehrávání schová,
  vrátí se s každým stiskem; první OK při schovaném ovládání ho jen ukáže, jako u systémových
  přehrávačů. Rozhoduje o tom session (`VideoState.controlsVisible`, `TV_VIDEO_TIMINGS` mají
  4 s místo výchozích 3 s telefonu); klávesa přečte viditelnost PŘED stiskem a teprve pak pošle
  `ShowControls`, jinak by první OK ovládání ukázalo a zároveň video pozastavilo. Řada akcí
  a dialogy ovládání drží (`HoldControls` z efektu obrazovky). „Sluchátka vytažena" řeší ExoPlayer, fokus zvuku `VideoAudioFocus` z `:client:video`
  (viz „Fokus zvuku videa" níž).
- **Tlačítka médií na ovladači přepínají vždycky**, i se schovaným ovládáním: klávesa se
  v `onPreviewKeyEvent` spotřebuje a `MediaSession` ji už nedostane, takže pravidlo „první stisk
  jen ukáže ovládání" (správné pro OK) by pauzu z ovladače napoprvé spolklo.
- **Zavřené video se přestane stahovat** (`cancelDownload` při odchodu, když se ještě stahuje):
  odběr `files.file` stahování spustil a sám ho nezruší. Telefon to má stejně, ale televize
  mívají kolem 8 GB a náhled pár vteřin videa z kanálu by stáhl celé.
- **`MediaSession` (media3-session)** dává přehrávač systému: tlačítka médií na ovladači
  a karta „Právě hraje" na Google TV. Ověřeno `dumpsys media_session` (stav PAUSED s pozicí).
- **Přehrávač leží NAD konverzací**, ta zůstává v kompozici — po zavření videa se historie
  nenačítá znovu. Zpět zavře nejdřív video: jeho `BackHandler` je složený později.
- **Po zavření videa se fokus vrací na zprávu s videem** (`focusTarget` v `MessageList`).
  Přehrávač fokus odnesl a bez vrácení skončil na jiné zprávě (ověřeno na emulátoru).
- **Zpráva s videem je `clickable` s `indication = null`**: na televizi bere i DPAD_CENTER,
  ale výchozí vlnka zabarvila celou šířku řádku vedle bubliny. Fokus nese prstenec kolem
  bubliny (viz „Fokus zprávy“).

## Podržení OK v přehrávači (2×)

Podržené OK zrychlí hrající video na 2× (`VideoAction.Boost`), puštění vrátí nastavenou
rychlost; nahoře uprostřed je po tu dobu pilulka „Rychlost 2×" (`BoostHint`), ovládání se
neukazuje. Kdy podržení zrychlit smí, je ve společné tabulce kláves (`VideoKey.OkHold`
a `OkRelease` v `:client:video`, testy `VideoKeyMapTest`); televize jen pozná podržení.

- **Ťuknutí OK se pozná až při PUŠTĚNÍ.** Při stisku ještě není jasné, jestli nepřijde
  podržení; kdyby stisk přepnul přehrávání hned, podržení by video napřed pozastavilo. Podržení
  je první opakování stisku (`repeatCount` 1, systém ho pošle po `longPressTimeout`), další
  opakování se jen spotřebují (`okKey` ve `VideoPlayerKeys.kt`).
- **Puštění se počítá jen po stisku v přehrávači** (`PlayerUiState.okDown`). OK, kterým se video
  v seznamu otevřelo, má puštění až v přehrávači — bez toho by se nové video hned pozastavilo.
- **Podržení, které nezrychlilo** (pauza, přetáčení, odpočet, „Od začátku"), platí po puštění
  jako ťuknutí: v pauze tedy video pustí. OK tam čeká jako potvrzení, ne jako zrychlení.
- **Řada akcí a zmenšený přehrávač** OK nechávají svým tlačítkům jako dřív (stisk i puštění).
- **Na emulátoru se podržení zkouší `input keyevent --duration 4000 23`**; `--longpress` pošle
  stisk, opakování a puštění skoro naráz, takže zrychlení stihne jen bliknout. Rychlost ukáže
  `dumpsys media_session` (`speed=2.0` v `PlaybackState`).
- **Ověřeno na emulátoru** (Google TV 1080p, API 36, 12. 12. 2026): podržení 2× s pilulkou a zpět
  na 1×, ťuknutí dál ukáže ovládání a pak pozastaví, podržení v pauze nezrychlí a po puštění
  video pustí, otevření videa OK ho nepozastaví. Na skutečném ovladači neověřené.

## Fokus přehrávače

- **Na Shieldu video hrálo dál, ale na ovladač nereagovalo** — ani lištu ovládání neukázalo
  a po čase se to samo „rozjelo". Hlavní vlákno to nebylo: zaseklé by po 5 s s čekající
  klávesou vyvolalo ANR a zastavilo čas v liště. Klávesy bere jen zaostřený box přehrávače
  (`onPreviewKeyEvent`) a každý stisk lištu ukáže, takže stisk do přehrávače nedošel — fokus
  utekl. Obrazovka POD přehrávačem (konverzace, feed kanálu, prohlížeč) zůstává v kompozici
  a fokus brát smí; šipky a OK pak chodí do neviditelného seznamu. „Samo se rozjelo" sedělo na
  další video z fronty: tehdy nová instance přehrávače, která si fokus vyžádala znovu.
- **Kudy přesně fokus na Shieldu utekl, ověřené NENÍ.** Všechna `requestFocus` pod
  přehrávačem hlídají `playerOpen`; zbývá implicitní přesun, který z kódu nevyčteš.
- **Pojistka 1: box přehrávače je skupina fokusu s `onExit = { cancelFocusChange() }`.**
  `onExit` zruší i VÝSLOVNÉ `requestFocus` jinam, ne jen pohyb šipkou: `requestFocus` cizího
  uzlu projde přes `performCustomRequestFocus` ke společnému předkovi a ten volá
  `performCustomClearFocus` na aktivní větev, tedy `onExit` skupiny (zdroje Compose UI 1.12.1,
  `FocusTransactions.kt`). Zavření přehrávače to neblokuje — box zmizí z kompozice dřív, než
  si konverzace fokus vyžádá. `onExit` musí být na skupině (`focusGroup()`), ne na samotném
  `focusable()`: u aktivního uzlu se exit nevolá.
- **Pojistka 2: když fokus přesto odejde, přehrávač si ho vezme zpátky** a jednou nahlásí
  `logger.e` s výjimkou (v Crashlytics jako problém, „Přehrávač na televizi ztratil fokus"),
  ztrátu fokusu celého okna jen `logger.w`. Výjimka: otevřený výběr kvality (dialog je vlastní
  okno).
- **Pojistka hlídá i přehrávač, který fokus ještě nikdy neměl** (30. 11. 2026). Na Shieldu se
  ovládání znovu zaseklo hned po dohrání videa, když odpočet pustil další z fronty; pomohl až
  Zpět. Každé video z fronty je nová instance přehrávače (`key(fileId)`) a ta si o fokus řekla
  JEDNOU, kdežto pojistka se zapínala až po prvním fokusu (`everFocused`). Když ta jediná žádost
  nevyšla, fokus neměl nikdo, klávesy nešly nikam a nic to nehlídalo; Zpět pak (fokus nikde,
  Compose ho dá prvnímu zaostřitelnému prvku) vrátil fokus přehrávači a ovládání naskočilo.
  Teď si přehrávač fokus bere, dokud ho nemá: 10 pokusů po snímcích (box starého videa právě
  mizí), pak každou půlvteřinu; když nový přehrávač fokus nedostane ani po deseti, nahlásí to
  (`logger.e`, „Nový přehrávač na televizi nedostal fokus"). **Proč na Shieldu žádost nevyšla,
  ověřené NENÍ** — na emulátoru nová instance fokus dostala napoprvé (`requestFocus` → `true`).
- **Převzetí fokusu jiným View pojistka zachytí sama**: sonda přidala do okna zaostřitelný
  `View` a předala mu fokus Androidu — Compose ztrátu ohlásil (`hasFocus` false) a pojistka fokus
  vrátila. Klávesy do Compose posílá `AndroidComposeView` jen s fokusem na sobě, takže to bylo
  podezření; samostatná hlídka na úrovni View (`OnGlobalFocusChangeListener`) se proto nepřidala.
  `PlayerView` (má `FOCUS_AFTER_DESCENDANTS`) je přesto nezaostřitelný i s potomky
  (`FOCUS_BLOCK_DESCENDANTS`), fokus Androidu nemá k čemu.
- **Od přestavby (30. 11. 2026) je box s fokusem jeden po celé sledování** a videa z fronty se
  v něm jen střídají (viz „Skladba přehrávače"), takže výměna videa už fokus nebere vůbec.
  Pojistka zůstává: fokus může utéct i jinudy a stojí málo.
- **Ověřeno 30. 11. 2026** sondou (vráceno), která u každé instance přeskočila prvních pět pokusů:
  video spuštěné ručně i další video z fronty (kanál jako pořad, po odpočtu) fokus v šestém pokusu
  dostaly a OK video pozastavilo. **Na Shieldu neověřené.**
- **Přestavba ověřena 30. 11. 2026** na `Plume_TV_Play` (videa od testovacího bota v chatu
  s Notifikátorem): A po odpočtu pustí B a OK na B pozastaví (fokus na tomtéž boxu); Předchozí do
  3 s vrátí předchozí video, po 3 s začátek; Další z pauzy nové video pustí; rychlost 1,5× vydrží
  přes Další i Předchozí; zmenšení do rohu, tlačítka médií v okně, šipka na okno a OK zpátky;
  výběr kapitoly skočí a OK po dialogu pozastaví; Zpět zavře přehrávač, relace zanikne a fokus stojí
  na zprávě videa. **Pokračování od pamatované pozice ověřené nebylo** (pamatuje se až od 2 min,
  testovací videa jsou kratší); výběr kvality jen v logice.
- **Ověřeno 29. 11. 2026 sondou na `Plume_TV_Play`** (vráceno): konverzace osm vteřin po
  otevření přehrávače zavolala `requestFocus` na zprávu pod ním. Bez opravy `Success(true)`
  a OK na dohraném videu nic neudělalo (`dumpsys media_session` zůstal `STOPPED`) — tentýž
  příznak jako na Shieldu. S opravou `requestFocus` vrátil `false` a OK video pustilo znovu
  (`PLAYING`). Zpět dál vrací fokus na zprávu s videem. **Na Shieldu neověřené.**

## Fokus zvuku videa

Video ve zprávě i příběh drží audio focus jen po dobu přehrávání (`VideoAudioFocus`
z `:client:video`, tatáž třída jako na telefonu, viz „Audio focus videa je přechodný"
v `prohlizec-medii.md`). Po pauze, konci nebo zavření videa se hudba sama rozehraje.

- **Dřív to televize nedělala**: přehrávače nechávaly fokus ExoPlayeru (`handleAudioFocus = true`),
  který si u médií bere TRVALÝ fokus. Hudební aplikace dostala `AUDIOFOCUS_LOSS` a po videu už
  nenaskočila — a stejně dopadla i hudba v docku Plume (ExoPlayer po trvalé ztrátě nepokračuje).
- **Hudba v docku fokus dál řeší přes ExoPlayer** (`TvAudioPlayer`, trvalý `GAIN` — je to hudba).
  Po přechodné ztrátě kvůli videu se rozehraje sama; na telefonu ne (`AudioEngine` po ztrátě
  vědomě nepokračuje, viz `zvuk.md`). Rozdíl je záměrný: na televizi se video pouští uprostřed
  poslechu a návrat hudby je očekávaný, ovladač nemá po ruce dock jako telefon.
- **Fokus hlídá stav přehrávače, ne `play()`**: na televizi video pouští i `MediaSession`
  (tlačítka ovladače, karta „Právě hraje") a další video z fronty, žádné z nich přes metodu
  aplikace nejde.
- **Mezi dvěma videy z fronty se fokus na chvíli vrátí** (stav `IDLE`, než se načte další zdroj):
  hudba jiné aplikace může krátce naskočit. U souboru, který se teprve stahuje, to trvá déle.
  Vědomě: `IDLE` nejde odlišit od zastaveného přehrávače.
- **Ověřeno na emulátoru `Plume_TV_Play`** (`dumpsys audio`, „Audio Focus stack" a stav stop):
  skladba v docku `GAIN`; puštěné video → hudba `LOSS_TRANSIENT` a stojí, video `GAIN_TRANSIENT`;
  pauza videa tlačítkem médií → fokus videa pryč, hudba `GAIN` a její stopa `started`; znovu
  video → hudba zase stojí; zavření videa → hudba hraje dál (dock 0:27). **Neověřeno**: hudba jiné
  aplikace (na emulátoru žádná není; rozhoduje ta aplikace, Spotify a YT Music to dělají), příběh
  s videem (test účet příběhy mít nemůže).

## Stream, který se nerozběhne

- **Selže-li stream dřív, než video poprvé hrálo, čeká se na celý soubor** (jako telefon,
  `VideoPage`, „Video bez příznaku supportsStreaming" v `prohlizec-medii.md`). Dřív televize
  rovnou ukázala „Video nejde přehrát". Týká se hlavně MP4 bez příznaku streamování, které se
  streamuje taky (`streamOriginalVideo`), a souborů se špatně postaveným indexem.
- **Jak:** `onPlayerError` při `streamingLoaded && !hasPlayed` nastaví `streamFailedFor` na
  soubor; efekt načtení (klíč `chosenId, streamFailedFor`) pak u toho souboru nestreamuje,
  počká na `Ready` a pustí hotový soubor od místa, kde stream skončil. Jednou na soubor —
  selže-li i hotový, je to chyba. **Chyba po rozběhnutí zůstává chybou**: bývá to výpadek sítě
  a čekání na celé video by trvalo.
- **Čekání ukazuje procenta** („Video nejde přehrát během stahování. Stahuji ho celé… 84 %"),
  ne holé kolečko: u velkého souboru by vypadalo jako zamrzlé. Kdy to platí, říká
  `VideoState.downloadingWhole` z `:client:video` (funkce `WholeFileFallback`), text je
  společný `media_video_downloading_whole` — totéž ukazuje telefon pod kolečkem.
- **Listener přehrávače čte jen stav (`mutableStateOf`, `rememberUpdatedState`)**: je založený
  jednou s přehrávačem, takže obyčejná lokální proměnná by v něm zůstala z první kompozice
  (po výměně kvality by znal starý soubor).
- **Ověřeno 28. 11. 2026 sondou** (`PartialFileDataSource.open` vždy hodil `IOException`,
  vráceno): MP4 od testovacího bota bez `supports_streaming`, v logu jednou „stream se
  nerozběhl, čeká se na celý soubor", na obrazovce věta s procenty (5 % → 84 %), po stažení
  video hrálo z hotového souboru až do konce bez chyby.

## Přetáčení s náhledem snímku

- **Šipka posouvá CÍL, skočí se až na OK, Zpět přetáčení zruší** (`scrubMs`, `commitScrub`
  ve `VideoPlayerScreen`). Každý stisk zvlášť skákat nemůže: pět stisků k minutě dál by
  znamenalo pět skoků a video by se pětkrát začalo načítat (u streamu z rozestavěného souboru
  každý skok přesune stahování). Mezitím video hraje dál, průběh a čas vlevo ukazují cíl, pod
  časem nad průběhem je nápověda „OK přejít · Zpět zrušit".
- **U času cíle stojí posun** („0:09 −0:10", `seekDelta` v `SeekPreview.kt`): o kolik se skočí,
  ať je u hodinového videa vidět, že jde o pět minut zpátky, ne jen kam. Počítá se od pozice
  při PRVNÍM stisku (`scrubFromMs`), ne od té, kde video právě je: hraje dál, takže by posun
  každou vteřinu poskočil, i když člověk nic nemačká. Při skoku na začátek ukazuje skutečný posun
  (k nule), ne součet stisků. Nulový posun se neukazuje.
- **Dřív se skočilo samo 0,7 s po posledním stisku** — šipku zmáčknutou omylem pak nešlo
  vzít zpátky a člověk přišel o místo, kde se díval. Proto potvrzení (jako Netflix), ne kratší
  či delší prodleva.
- **Nepotvrzený cíl po 8 s bez stisku zmizí, nic se nestane** (`SCRUB_IDLE_CANCEL_MS`).
  Tiché potvrzení by byla přesně ta nechtěná změna, které se potvrzením předchází. Ovládání
  se během přetáčení neschovává (jinak by po 4 s zmizelo i s náhledem).
- **Zpět během přetáčení jen zruší cíl** (vlastní `BackHandler`, složený po zavření
  přehrávače, má přednost), video zavře až další Zpět — jako u odpočtu dalšího videa.
- **OK potvrdí cíl dřív, než se ptá na „Od začátku" a odpočet dalšího videa.** Dohraje-li
  video uprostřed přetáčení, odpočet se nespustí: OK by místo skoku na cíl pustilo další video.
- **Tlačítka přetáčení na ovladači (`MEDIA_REWIND` / `MEDIA_FAST_FORWARD`) skáčou o 10 s
  hned**, bez potvrzení: jsou vyhrazená, omylem se nemačkají. Uprostřed přetáčení skočí
  o 10 s od cíle.
- **Nad průběhem stojí náhled** (`SeekPreview.kt`): snímek ze storyboardu, který server
  vyrábí k delším videím (`MessageVideo.storyboards`), a pod ním čas, kam se skočí. Video bez
  storyboardu (krátké) má snímek z náhledového přehrávače (viz „Bez storyboardu snímek
  z druhého přehrávače"). Parser mapy (`parseStoryboardMap`, `frameAt`, testy
  `StoryboardTest`) se kvůli tomu přesunul ze `shared` do `core`, balíček zůstal.
- **Obrázek s dlaždicemi se dekóduje v původní velikosti** (`rememberImage(…, Int.MAX_VALUE)`):
  zmenšený by posunul souřadnice z mapy. Kreslí se výřez (`drawImage` se `srcOffset`
  a `srcSize`), obrázek je jeden pro celé video. **`rememberImage` s cílem 0 by se zacyklil**
  (`min / (sample · 2) >= 0` platí vždycky) — „bez zmenšení" je proto nekonečný cíl, ne nula.
- **Náhled místo v řádku nebere** (`seekPreviewAbove`: měří se bez omezení a klade nad pruh,
  sevřený do jeho šířky). Jinak by řádek s časy při přetáčení poskočil.
- **Podržená šipka po osmi opakováních posouvá cíl po 30 s** (`FAST_SCRUB_AFTER`), hodinové
  video by jinak šlo přetáčet minuty. **Neověřené** — `adb shell input` opakování klávesy neumí.
- **`MediaSession` přetáčí dál po 10 s okamžitě** (`setSeekBack/ForwardIncrementMs`): tlačítka
  z karty „Právě hraje" na Google TV jdou mimo klávesy aplikace.
- **Ověřeno 28. 11. 2026** na emulátoru v kanálu Pavla Durova: video 1:15 se storyboardem —
  tři stisky vpravo, náhled snímku z 0:30 nad průběhem s časem „0:30", po chvíli skok a video
  hraje od 0:30; šipka vlevo z 1:01 na 0:51 s náhledem. Video 0:21 bez storyboardu: jen čas
  „0:10" nad průběhem.

- **Potvrzení ověřeno 29. 11. 2026** na `Plume_TV_Play` na 46s videu od testovacího bota
  (záznam obrazovky emulátoru): dvě šipky vpravo — cíl 0:24 s nápovědou, po 2,5 s pořád cíl
  a video hraje dál, OK skočí na 0:24; tři šipky vlevo a Zpět — cíl zmizí, přehrávač zůstal
  otevřený na původním místě; šipka vlevo na 0:06 a 9 s nic — cíl zmizel a video hrálo dál
  na 0:26, bez skoku; `MEDIA_FAST_FORWARD` z 0:16 hned na 0:26 bez náhledu. **Na Shieldu
  neověřené.**

### Bez storyboardu snímek z druhého přehrávače

- **Video bez storyboardu (krátké) má v náhledu nad průběhem snímek v cíli** jako video se
  storyboardem — z druhého, NĚMÉHO ExoPlayeru nad týmž souborem (`ScrubThumbnail.kt`),
  v režimu přetáčení (`setScrubbingModeEnabled`, od media3 1.8: přeskočené skoky zahazuje,
  dekóduje jen potřebné snímky). Kreslí do `TextureView` (ořízne se do zaoblení, `SurfaceView`
  ne). Hlavní video mezitím hraje dál.
- **Dřív (VladimirTintera/plume#275, nevydané) ukazoval cíl hlavní obraz**: přehrávač šel do
  režimu přetáčení, video stálo a Zpět ho vracelo na původní místo. Malý náhled je lepší, protože
  video při přetáčení dál běží a skočí se až na OK (náhled přes celou obrazovku by tvrdil, že se
  už skočilo), a všechna videa se přetáčejí stejně, se storyboardem i bez. Tak to dělá i Leanback
  (náhledy nad průběhem) a YouTube na televizi. Zmizel s tím `playingIgnoringScrub` a návrat
  na původní místo: hlavní přehrávač do režimu přetáčení nechodí.
- **Náhledový přehrávač žije jen během přetáčení** (`rememberScrubThumbnail` se skládá jen
  s cílem): vznikne s prvním stiskem, s potvrzením, zrušením nebo zmizením cíle se uvolní
  (v logu `ExoPlayerImpl: Init` / `Release`). Druhý dekodér tak neběží zbytečně; první snímek
  je na emulátoru do půl vteřiny.
- **Bez zvuku a s malou vyrovnávací pamětí**: zvuková stopa vypnutá (`setTrackTypeDisabled`),
  fokus zvuku si nebere (výchozí ExoPlayer), `DefaultLoadControl` 0,5–1 s místo desítek vteřin.
- **Čte, co hraje hlavní přehrávač** (`VideoState.source`: session si poznamená soubor nebo
  stream, který `VideoLoadController` načetl). Rozestavěný soubor čte
  BEZ přesouvání stahování (`requestFrom` nedělá nic) a skáče jen do STAŽENÉHO úseku
  (`downloadedSpan`): kdyby náhled stahování přesunul, hlavnímu videu by uteklo místo, odkud
  hraje. Mimo úsek je okénko schované (starý snímek by tvrdil, že je to cíl) a zbude čas.
- **Okénko je v rozvržení pořád, jen průhledné, dokud snímek není** — plocha musí existovat,
  aby do ní přehrávač kreslil. Čas pod ním se nehne: náhled se klade od průběhu nahoru
  (`seekPreviewAbove`). Svislé video má strop výšky 180 dp.
- **Ne až na konec** (0,5 s): náhled by na samém konci dohrál a snímek by nebyl.
- **Ověřeno 2. 12. 2026** na `Plume_TV_Play` se 40s videem s počítadlem od testovacího bota
  (`testsrc` z FFmpeg, „236" = 23,6 s):
  - dvě šipky vpravo z 3,6 s: okénko ukázalo 23,6 s, štítek „0:23 +0:20", hlavní video hrálo
    dál (5,4 → 8,1 s);
  - šipka vlevo z 19,6 s: okénko 9,6 s, „0:09 −0:10", OK skočilo na cíl;
  - dvě šipky vlevo z 11 s: „0:00 −0:11", okénko 0 s; Zpět cíl zrušil, video hrálo dál;
  - nepotvrzený cíl po 8 s zmizel a náhledový přehrávač se uvolnil.
- **Neověřené:** rozestahované video (náhled jen ve staženém úseku), video se storyboardem po
  přidání posunu (kreslení dlaždice se jen přesunulo do vlastní funkce) a skutečná televize —
  slabší čip nemusí unést druhý dekodér vedle hraného videa; chyba náhledu se jen neukáže.

## Řada akcí přehrávače

- **Šipka dolů vysune pod průběhem řadu tlačítek** (`PlayerActions` ve `VideoPlayerScreen`):
  Předchozí, Další, Kapitoly (jen s osnovou v popisku), Rychlost, Kvalita (jen má-li video víc
  kvalit), Popisek (jen když se do lišty nevešel), Zmenšit do rohu, Zobrazit v chatu. Osm tlačítek se na šířku
  nemusí vejít, řada proto roluje (`horizontalScroll`, zaostřené si dosune samo). Šipkami
  do strany se mezi nimi chodí, OK je spustí, šipka nahoru nebo Zpět řadu zavře a fokus vrátí
  na přehrávač. Dřív přehrávač tlačítka neměl vůbec a šipka dolů nedělala nic; o kvalitě za
  šipkou nahoru se nikdo nedozvěděl. V liště vpravo je trvale nápověda „⌄ Další možnosti"
  (při otevřené řadě zešedne, nezmizí — průběh by se jinak roztáhl).
- **Je to jediné místo, kde má přehrávač cíle fokusu.** Jinak bere klávesy box přehrávače celý;
  při otevřené řadě `onPreviewKeyEvent` pouští šipky do strany a OK tlačítkům, tlačítka médií
  jdou dál jako vždycky. Ovládání se při otevřené řadě neschovává. Pojistka proti úniku fokusu
  (viz „Fokus přehrávače") hlídá `hasFocus`, ne `isFocused` — fokus na tlačítku je potomek
  boxu, s `isFocused` by si ho pojistka hned vzala zpátky.
- **Zpět s otevřenou řadou se chytá v `onPreviewKeyEvent`, ne v `BackHandler`.** S fokusem na
  tlačítku Compose převede nespotřebovaný Zpět na pohyb fokusu ven (`FocusDirection.Exit`):
  fokus skočil na box přehrávače, událost se spotřebovala a k aktivitě nedošla — řada zůstala
  otevřená bez fokusu (ověřeno na emulátoru). Když je fokus na samotném boxu, Exit zruší
  `onExit` skupiny a Zpět dojde k `BackHandler` jako dřív.
- **Předchozí: do 3 s přehrávání předchozí video, potom začátek toho, co hraje**
  (`RESTART_INSTEAD_OF_PREVIOUS_MS`), jako u hudebních přehrávačů. Fronta vede jen dopředu,
  takže si přehraná videa pamatuje historie `VideoQueue` (dřív `TvNavigation.playedBefore`,
  pak `TvVideoPlayback.history`): „Další" (tlačítko, karta, `MEDIA_NEXT`) přidá právě
  hrající, Předchozí ho vrátí. Nové spuštění videa i zavření přehrávače historii zahodí.
  **Předchozí, které video jen vrátí na začátek, zruší odpočet dalšího** (od kroku 4): po
  dohrání se dřív video pustilo od začátku a odpočet ho za pár vteřin stejně přeskočil. Totéž dělá tlačítko „předchozí" na ovladači (`MEDIA_PREVIOUS`),
  dřív ho přehrávač nebral a `MediaSession` jen vrátila video na začátek.
- **Krajní tlačítko bylo zaostřené useknuté** (na Shieldu nalezl uživatel: levé vlevo, pravé
  vpravo). Zaostřené tlačítko z tv-material se zvětší asi o 10 %, ale řada roluje
  (`horizontalScroll`) a rolovací kontejner ořezává na své hranice. Dvě části opravy, obě
  potřeba: řada je o `ACTION_ROW_BLEED` (24 dp) širší, než jí dává rozvržení (`layout`
  s posunutím vlevo), a okraj vrací jako odsazení obsahu — tlačítka zůstanou zarovnaná
  s průběhem a krajní se zvětšené vejde; a zaostřené tlačítko se do obrazu dosouvá i s tímhle
  okrajem (`BringIntoViewRequester` s rozšířeným obdélníkem). Bez druhé části zůstávalo useknuté
  poslední tlačítko: výchozí posun ho dorovná ke kraji podle nezvětšené velikosti. Ověřeno na
  emulátoru (první, prostřední a poslední tlačítko celé), na Shieldu po opravě ne.
- **Další zešedne, když ve frontě nic není, a fokus ho přeskočí** (`focusProperties { canFocus =
  enabled }`). Samotné `enabled = false` z tv-material tlačítko zaostřitelné nechá: šipka na něm
  uvízla a OK nic nedělalo (ověřeno na emulátoru).
- **Rychlost přepíná dokola 1× → 1,5× → 2×** — stupně společné s telefonem (`VoiceSpeed`
  z `core`, testy `PlayerSpeedTest`), bez dialogu — na televizi je to rychlejší než výběr. Číslo
  podle jazyka aplikace („1,5" / „1.5", `NumberFormat` s `LocalConfiguration`). **Pamatuje se
  i po zavření přehrávače**, jako na telefonu (`tv_playback`, klíč `video_speed`). Do prosince
  2026 měla televize vlastních pět stupňů (i 1,25× a 0,75×) a po zavření začínala od 1×; ověřeno
  na emulátoru: 1,5× vydrželo zavření a nové puštění videa. Výšku tónu ExoPlayer při zrychlení
  drží sám.
- **Zobrazit v chatu zavře přehrávač (i prohlížeč, článek a příběhy pod ním)** a je-li video
  z jiného chatu, než který je otevřený (Rozkoukaná videa na seznamu chatů), otevře ho na zprávě
  s videem. V otevřeném chatu stačí zavřít: fokus už stojí na zprávě naposled přehraného videa.
- **Ikona Předchozí je zrcadlo `skip_next`** (`skip_previous_24dp`, cesta přepočtená x → 960 − x,
  shodná s Material Symbols). Rychlost ikonu nemá, číslo na tlačítku ji zastoupí.
- **Ověřeno 29. 11. 2026** na `Plume_TV_Play` v chatu s Notifikátorem (videa od testovacího
  bota): šipka dolů — řada s fokusem na Předchozí; Další pustí další video, Předchozí do 3 s
  vrátí původní; Rychlost dvakrát → 1,5× (`dumpsys media_session` `speed=1.5`), platí i po Další,
  po zavření a novém spuštění 1×; šipka nahoru i Zpět řadu zavřou a přehrávač zůstane;
  u nejnovějšího videa Další zešedlé; Zobrazit v chatu zavře přehrávač s fokusem na zprávě
  posledního videa; `MEDIA_PREVIOUS` na dohraném videu ho pustí od začátku. Video s víc
  kvalitami (tlačítko Kvalita) a Zobrazit v chatu z Rozkoukaných videí jen v logice.
  **Na Shieldu neověřené.**

## Přehrávač zmenšený do rohu

- **„Zmenšit do rohu" v řadě akcí**: video hraje dál v okně 320 × 180 dp vpravo dole (v bezpečných
  okrajích) a aplikace pod ním se dá procházet — listovat konverzací, vrátit se na seznam, otevřít
  jiný chat. Je to okno uvnitř aplikace, ne obraz v obraze systému: ten zmenší celou aktivitu
  a v aplikaci by se procházet nedalo. Stav drží `TvVideoPlayback` (`minimized`), takže přežije i
  další video z fronty; nové spuštění videa jde zase přes celou obrazovku.
- **Tentýž přehrávač, jen jiný modifikátor boxu** (`wrapContentSize(BottomEnd)` + velikost), takže
  se nic nenačítá znovu. V okně je jen video, tenký průběh a u zaostřeného okna nápověda
  „OK: celá obrazovka". Okno je hranaté: `SurfaceView` z `PlayerView` zaoblení ořezem nedostane.
- **Fokus a klávesy:** zmenšený přehrávač fokus pouští — `onExit` skupiny ho nezruší a pojistka
  proti úniku fokusu (viz „Fokus přehrávače") si ho nebere zpátky; obrazovky pod ním dostávají
  `overlayOpen = false` a fokus si vezmou samy (u konverzace na zprávu hrajícího videa). Zaostřené
  okno bere jen OK (zpátky přes celou obrazovku) a tlačítka médií; šipky a Zpět patří aplikaci.
  Tlačítka médií fungují i s fokusem jinde — nespotřebovaná klávesa jde přes `MediaSession`
  (ověřeno: pauza a přehrání ze seznamu chatů).
- **Na okno vede šipka doprava z kraje obrazovky** (`onKeyEvent` kořene `TvNavigation`:
  nespotřebovaná šipka doprava, kam `moveFocus(Right)` nemůže, jde na `playerFocus`). Samotné
  hledání fokusu Compose okno ze seznamu zpráv nenašlo — šipka doprava na zprávě nedělala nic
  (ověřeno na emulátoru). Doleva z okna padne fokus na nejbližší prvek (v konverzaci „Napsat
  zprávu").
- **Zpět se zmenšeným přehrávačem** dělá, co dělá vždycky (zavře chat, prohlížeč…); okno zavře až
  Zpět, který nic jiného nechce — `BackHandler` složený jako první v `TvNavigation` má nejnižší
  přednost. **Zpět otevřeného chatu přehrávač rušil** (`playing = null`): dřív to nevadilo, protože
  přehrávač přes celou obrazovku měl Zpět s předností, se zmenšeným ale okno zmizelo s odchodem
  z chatu. Teď ho ruší jen přes celou obrazovku; totéž tlačítko hledání.
- **Seznamy pod oknem nechávají místo dole** (`audioDockInset` počítá i s `LocalMiniPlayerShown`):
  okno zakrývalo nejnovější odchozí zprávu, která je zarovnaná vpravo dole přesně pod ním.
- **Dock hudby je se zmenšeným přehrávačem vidět** (jen přes celou obrazovku se schovává).
- **Ověřeno 29. 11. 2026** na `Plume_TV_Play`: zmenšení z řady akcí, listování konverzací pod
  oknem (video hraje dál), šipka doprava na okno (prstenec a nápověda), OK zpátky přes celou
  obrazovku na tomtéž místě, Zpět z chatu s oknem nad seznamem chatů, otevření jiného chatu
  (Uložené) s oknem, pauza a přehrání z ovladače s fokusem v seznamu, Zpět na seznamu okno zavře
  a aplikace zůstane, nejnovější zpráva nad oknem. **Na Shieldu neověřené.**

## Kapitoly, číslice, konec a celý popisek

- **Kapitoly z časů v popisku** (`videoChapters`, `VideoChapters.kt`, testy `VideoChaptersTest`):
  časy hledá TDLib sám a dává je jako entity `MessageEntityType.MediaTimestamp` — i v popisku,
  který poslal bot, přestože Bot API v `caption_entities` nic nevrátí (ověřeno na emulátoru:
  „0:00 Úvod / 0:20 … / 1:05 Závěr" se rozpoznalo). Z textu se tedy nic neparsuje, k času se
  jen vezme zbytek jeho řádku jako název (oddělovače kolem, „0:00 – Úvod", „Úvod (0:00)", se
  odříznou). Kapitoly jsou až od dvou různých časů v délce videa: jeden čas v popisku osnova
  není, časy za koncem se zahodí. Popisek se čte ze zprávy, kterou si přehrávač dočítá pro
  hlavičku (`rememberVideoOrigin`).
- **Kde jsou vidět:** předěly v průběhu (3dp mezery přes přehranou část i podklad, jako
  YouTube), nad průběhem vlevo název kapitoly, ve které se stojí (při přetáčení ta, kam se
  míří), v náhledu přetáčení „0:38 · Seznam chatů" (`tv_time_chapter`) a tlačítko Kapitoly
  v řadě akcí: dialog s osnovou, hrající kapitola zaškrtnutá a zaostřená, OK na ni skočí.
  Kde leží předěly (`marks`) a jak se jmenuje kapitola bez názvu (`label`, její čas), je
  v `:client:video` společné s telefonem; text tlačítka i dialogu je `media_chapters`.
- **Číslice 0–9 míří na 0–90 % délky** (jako YouTube), ale stejně jako šipky jen posouvají cíl
  přetáčení s náhledem a skočí se až na OK — číslice se na ovladači mačkají omylem snadno.
- **„Konec 21:34" vpravo nad průběhem** (`media_video_ends_at`, `endsAtEpochSeconds` z `:client:video`, totéž co telefon): kdy video dohraje při právě
  nastavené rychlosti; jen u videí od minuty (u krátkého by zabíralo místo). Česky „Konec",
  ne „Skončí v/ve" — předložka by se musela řídit číslem hodiny.
- **Popisek**: v liště zůstává na dva řádky; když se nevešel (`hasVisualOverflow`), je v řadě
  akcí tlačítko Popisek (`media_caption`, společné s telefonem) a dialog s celým textem. Odstavce jsou cíle fokusu (zaostřený plně,
  ostatní tlumeně), jinak by holý text na televizi šipkami rolovat nešel.
- **Dialogy (kvalita, kapitoly, popisek) jsou vlastní okna**: pojistka proti úniku fokusu
  a záznam o ztrátě fokusu okna je po dobu dialogu vynechávají (`dialogOpen`), zavření dialogu
  zavře i řadu akcí a vrátí fokus na přehrávač.
- **Ověřeno 29. 11. 2026** na `Plume_TV_Play` na 75s videu od testovacího bota s osnovou
  v popisku: předěly v průběhu, „Úvod" a „Konec 19:22" nad průběhem, popisek oříznutý; dvě
  šipky vpravo — náhled „0:38 · Seznam chatů"; číslice 8 — cíl „0:59 · Procházení dolů", OK
  skočí; řada akcí s Kapitolami a Popiskem, dialog kapitol s „Závěr" zaškrtnutým, výběr
  „Seznam chatů" skočí na 0:20 („Konec" se přepočítal); dialog popisku s celým textem, Zpět ho
  zavře i s řadou a OK pak pozastaví video. **Na Shieldu neověřené.**

## Odkud video je (hlavička přehrávače)

- **Vlevo nahoře je hlavička: avatar a název chatu, pod ním odesílatel a den zprávy**
  (`PlayerHeader`, `rememberVideoOrigin` ve `VideoMetadata.kt`). Ukazuje a schovává se spolu
  s ovládáním dole, přes video tmavý přechod shora. Dřív přehrávač ukazoval jen popisek zprávy:
  u videa bez popisku a u dalšího videa z fronty nebylo poznat, odkud je.
- **Odesílatel jen ve skupině** (`ChatKind.Group`): v soukromém chatu i kanálu je jasný z názvu.
  Den je `asDayLabel` z `core/ui` („Dnes", „Včera", „12. listopadu"), „odesílatel · den" je
  formátovací řetězec (`tv_video_sender_day`), ne slepenec v kódu.
- **`VideoRequest` nese jen id**, takže si přehrávač chat a zprávu dočte
  (`ConversationRepository.chatInfo` a `message`), jako řada Rozkoukaná videa. Bez chatu se
  hlavička neukáže, bez zprávy je jen bez data.
- **Název souboru jen jako náhrada popisku** (`meaningfulFileName` v `:client:ui-model`, testy
  `MeaningfulFileNameTest`): u videa bez popisku stojí dole místo něj, ale jen když o videu něco
  říká. Telegram ho u videí většinou nenese, a když ano, bývá vygenerovaný (`video.mp4`,
  `VID_20261129_183512`, `WhatsApp Video … at 18.35.12`, `PXL_…TS.mp4`, hash) — takový se
  nezobrazí. Pravidlo: po odříznutí přípon (i dvojitých, krátkých s písmenem — čas „18.35.12"
  zůstane) a běžné předpony fotoaparátu nebo aplikace musí zbýt písmeno; dlouhý řetězec jen ze
  šestnáctkových znaků je hash. Totéž bere karta dalšího videa. Doménový
  `MessageMedia.Video.fileName` už existoval, `core` se neměnil.
- **Text hlavičky má stín** (`overVideo`): samotný přechod na rušném obraze nestačil a podtitulek
  splýval s textem ve videu (záznam obrazovky). Pilulka „Pokračuje od…" stojí pod úrovní
  hlavičky (`PLAYER_HEADER_HEIGHT`), hlavička má strop šířky, aby do ní nevjela.
- **Ověřeno 29. 11. 2026** na `Plume_TV_Play` videi od testovacího bota: v chatu s Notifikátorem
  „Notifikator / Dnes" a dole název souboru „Přednáška 3 Kotlin" místo chybějícího popisku;
  ve skupině „Plume test triaze" hlavička „Plume test triaze / Notifikator · Dnes" a dole popisek.
  Kanál (bez odesílatele) jen v logice. **Na Shieldu neověřené.**

## Stažená část v průběhu

- **Pruh průběhu ukazuje i staženou část**: světlejší úsek podkladu (`downloadedSpan`,
  `ProgressBar` ve `VideoPlayerScreen`), přehraná část se kreslí přes něj — jako u YouTube.
  S potvrzováním přetáčení přes OK je vidět, jestli cíl leží ve stažené části, nebo se bude čekat.
- **Zdroj je souvislý úsek od TDLib** (`FileState.Downloading.downloadOffset`
  + `downloadedPrefixSize`), tedy přesně to, z čeho jde hned hrát; hotový soubor celý. Úsek
  nemusí začínat od nuly: po skoku za stažené místo TDLib stahuje odtamtud a úsek se ukáže tam.
  Dřív stažený začátek pak vidět není, i když na disku zůstal — TDLib hlásí jen úsek od místa,
  odkud stahuje.
- **Bajty, ne čas**: převádí se poměrem k velikosti souboru, takže u proměnlivého datového toku
  a s indexem (`moov`) na konci se úsek proti času trochu posune. Vyrovnávací paměť ExoPlayeru
  (`bufferedPosition`) se nebere: drží jen kolem 50 s dopředu, kolik je staženo, neřekne.
- **Stav souboru se čte jen při vidět ovládání** (`collectAsState` uvnitř `AnimatedVisibility`):
  updaty stahování chodí často a jinde by přehrávač zbytečně překresloval.
- **Rozestažený stav se na emulátoru zachytit nepodařilo** (29. 11. 2026). Omezení rychlosti
  (`adb emu network speed`) platí jen pro mobilní data, s Wi-Fi zapnutou se nic nezpomalí; po
  `svc wifi disable` a omezení (7 až 190 kB/s) TDLib stahování vůbec nerozjel („Připojování…"
  přes minutu, žádný update souboru) a po vrácení plné rychlosti se 4MB soubor stáhl dřív, než
  se ukázal první snímek. Ověřeno tedy: hotový soubor má celý pruh světlejší (po stažení
  i během hraní) a sondou s pevným úsekem 20–60 % (vráceno), že se částečný úsek kreslí na
  správném místě pod přehranou částí. **Úsek během skutečného stahování ověřený NENÍ.**

## Kvalita videa

- **Tatáž pravidla jako v prohlížeči na telefonu** (`docs/poznatky/prohlizec-medii.md`,
  „Kvalita videa"): `videoQualities`, `pickVideoQuality` a dekodér `mediaCodecVideoDecoder` jsou
  v modulu `:client:video` (viz „Modul :client:video" tamtéž); telefonní `actual fun videoDecoder`
  ho jen volá, takže kopie pravidel nevznikla.
- **Dřív televize hrála vždycky původní soubor**, i když server nabízel přepočítané kvality.
  Původní soubor bývá, jak ho odesílatel nahrál (index na konci, vysoký datový tok); přepočítaný
  server dělá pro streamování a z AV1 a h264 téže velikosti se nabídne ten s hardwarovým
  dekodérem — na slabé televizi rozdíl mezi plynulým a trhaným obrazem.
- **Automatika** (`playedQuality` v session, strop sítě `maxVideoLines` skládá
  `rememberTvVideoPlayback` z `AutoDownloadPolicy`): televize nastavení
  automatického stahování nemá, platí výchozí úrovně (`AutoDownloadSettings()`): Wi-Fi a ethernet
  bez stropu (přepočítaná ve stejném rozlišení jako původní, jinak původní), mobilní data 720p,
  spořič dat 480p. Už stažený původní soubor vyhrává. Přepočítá se i za běhu: emulátor během
  testu sám přešel z Wi-Fi na mobilní data a video se přepnulo z 1080p na 720p.
- **Výpadek sítě (`NetworkKind.None`) automatiku nepřepíná** (`mediaNetworkKind` v `core`,
  platí poslední známá). V přehrávači by krátký výpadek zrušil rozstahovanou kvalitu a začal
  stahovat jinou, a bez sítě se stejně nic nestáhne. **Strop kvality počítá táž
  `AutoDownloadPolicy` z `core` jako na telefonu** (s výchozími úrovněmi, `TvApplication`);
  do prosince 2026 si to televize skládala sama a telefon výpadek bral jako mobilní data.
  Výpadek ověřen na emulátoru telefonu (`svc wifi disable` + `svc data disable`), viz
  „Automatické stahování" v `prohlizec-medii.md`.
- **Ruční volba: tlačítko Kvalita v řadě akcí** (šipka dolů, viz „Řada akcí přehrávače"),
  a dál i šipka nahoru při vidět ovládání. Obojí otevře dialog (Automaticky s tím, co by
  vybrala, pak kvality od nejlepší s velikostí — `fileSizeText` jako všude v aplikaci, desetinná
  čárka podle jazyka aplikace, ne systému jako u Android `Formatter`); tlačítko je jen u videa s víc kvalitami a nese
  hrající kvalitu. Dřívější pilulku s kvalitou v liště nahradila nápověda „Další možnosti".
  První stisk šipky nahoru při schovaném ovládání ho jen ukáže, jako OK.
- **Volbu drží `TvVideoPlayback`**, ne stav videa: má platit pro další videa z fronty, dokud je
  přehrávač otevřený (jako v prohlížeči na telefonu). Po zavření zase Automaticky.
- **Výměna za běhu**: tentýž `ExoPlayer` dostane nový zdroj a skočí na pozici, kde starý byl;
  `playWhenReady` se nemění, takže hrající video hraje dál. Do rozběhnutí se točí čekání
  (`switching`). Telefon nechává do první dávky dat hrát starý soubor; tady se čeká na černé
  ploše, na televizi to vadí míň a kód je o polovinu kratší. Opuštěná kvalita se přestane
  stahovat (`DisposableEffect(chosenId)`, totéž co zavření přehrávače).
- **Stav souboru (`MutableStateFlow`) je pro každou kvalitu nový** (`remember(chosenId)`):
  se sdíleným by zdroj nové kvality na okamžik viděl cestu a velikost starého souboru — past,
  na kterou narazil telefon (viz „Past: `produceState`…" níž a totéž v prohlížeči telefonu).
- **Ověřeno 28. 11. 2026** na emulátoru v kanálu Pavla Durova: video s původním 1920p hraje
  původní (přepočítané jsou nejvýš 1080p), další video z fronty 1080p h264 místo původního;
  dialog (Automaticky · Podle sítě: 1080p, Původní · 29 MB, 1080p 24 MB, 720p 11 MB, 480p
  5,7 MB), volba 480p na 0:16 hraje dál od 0:16, další video z fronty taky 480p, po zavření
  a novém spuštění zase Automaticky. Log `TvVideo` („hraje 480p h264, volba Lines(480)").
  **Na skutečné televizi neověřené** — hlavně přednost hardwarového dekodéru (emulátor dekóduje
  softwarově).

## Fokus zprávy

- **Zaostřená zpráva má světlý prstenec KOLEM sebe** (`focusRing` ve `FocusRing.kt`: 3 dp
  v `onSurface`, 3 dp od okraje, rohy soustředné přes `focusRingShape`). Platí pro bublinu,
  holé médium, kartu s médiem, servisní pilulku, kolečko a text příspěvku v detailu kanálu.
- **Dřív to byl 3dp rámeček v barvě `border` uvnitř tvaru zprávy** a ze tří metrů byl
  nevýrazný: středně šedá na šedé příchozí bublině skoro splývala a rámeček ukrajoval okraj
  fotky nebo citace. Návod Google chce „okamžitou a zřetelnou“ odezvu na ovladač a Google TV
  má fokus bílý. Prstenec stojí na ploše stránky, takže kontrast nezávisí na barvě bubliny.
- **Bez zvětšení**, které mají karty tv-material: široká bublina by přetekla do okraje a text
  ve zvětšené vrstvě by se rozmazal.
- **Prstenec se kreslí mimo hranice zprávy** (`drawWithContent`, modifikátor PŘED `clip`),
  takže seznam potřebuje aspoň `FOCUS_RING_OUTSET` (6 dp) mezi položkami i na krajích:
  konverzace má mezery 8 dp a okraje, seznam komentářů v kanálu dostal `contentPadding`.
  U zprávy vyšší než obrazovka ho seznam na kraji ořízne, boky zůstanou vidět.

## Metadata zprávy mimo bublinu

V bublině (kartě s médiem, holém snímku) je jen obsah; čas, „upraveno", reakce a stav doručení
leží na ploše vedle a pod ní (`MessageWithMeta` v `MessageRow.kt`), jako na telefonu
(`konverzace-zobrazeni.md`, „Čas a stav doručení"). Velké plnobarevné bubliny s časem a čipy
uvnitř byly na televizi těžké a metadata v nich rušila čtení. Co mají platformy společné, je
v `:client:ui-*` (`docs/poznatky/sdilene-ui.md`, „Metadata zprávy").

- **Čas jen u zaostřené zprávy, VEDLE bubliny** na vnější straně (odchozí vlevo, příchozí
  vpravo), u spodku bubliny, `onSurfaceVariant`. Telefon ho odkrývá tahem do strany; televize
  tah nemá a fokus říká totéž — „tahle zpráva mě zajímá".
- **Místo pro čas je vyhrazené pořád** (průhledný text, ne vynechaný), takže se při pohybu
  fokusu nic nepřeskládá: bublina se neposune do strany ani řádek nezmění výšku (ověřeno
  snímky po sobě — polohy bublin stejné). Čas vedle, ne pod bublinou: pod ní by řádek při
  každém kroku šipkou povyrostl a seznam by poskakoval.
- **Pod bublinou, zarovnané k její straně**: reakce (sdílený čip telefonu, `ReactionChips`),
  „upraveno" (trvale — že se zpráva změnila, se odjinud nedozvíme) a u odchozí `DeliveryIcon`.
  Mezera nad nimi 8 dp: prstenec fokusu přesahuje bublinu o 6 dp a odznak počtu na čipu by se
  ho dotýkal.
- **„Přečteno" jen u nejnovější zprávy, a jen když je moje** (`readBadgeItems`), hodiny
  a fajfka „odesláno" u každé, vykřičník vždycky — tatáž pravidla jako na telefonu. Ukazatel
  přečtení drží `ConversationState.lastReadOutboxMessageId`: napřed samotný
  (`lastReadOutboxMessageId(chatId)`, `chatInfo` by ho kvůli řadě dotazů předběhla historie),
  pak update a `chatInfo`, jen dopředu. Dokud ho neznáme, „odesláno" se nekreslí. U alba
  „nejhorší" stav (album je odeslané, až když jsou všechny jeho zprávy).
- **U holého snímku pilulka s časem zmizela.** Zakrývala roh fotky trvale a byla jediná výjimka
  z pravidla „metadata mimo obsah"; snímek je pevný obdélník, takže místo vedle něj funguje
  stejně jako u bubliny. Délka videa tím dostala zpátky pravý dolní roh (dřív musela nahoru).
- **Prstenec fokusu jen kolem bubliny**: kreslí ho bublina sama podle `focused`, zaostřitelný
  prvek (`combinedClickable`, přetáčení šipkami do strany, výběr položky alba) je dál celý řádek.
- **Kolečko zůstalo, jak bylo** (čas a reakce pod ním): bublinu nemá, takže nic neruší.
- **Bot svou úpravu „upraveno" nemá**: Telegram ji u zpráv botů skrývá (TDLib dá `edit_date`
  nulové), takže se na emulátoru upravená zpráva nedá vyrobit přes Bot API — upravit se musí
  vlastní zpráva (z telefonu téhož účtu).
- **Příchozí bublina je tlumená `surfaceContainerHigh`** (`TvColors.surfaces.containerHigh`,
  dřív `surfaceVariant`) — i karta s médiem, mizející zpráva a přepis pod kolečkem; odchozí
  zůstává `primaryContainer`. Vývojář po srovnání snímků: tlumená je „mnohem lepší". Bez
  metadat jde v bublině jen o čtení obsahu a světlá šedá plocha byla ze tří metrů nejtěžší
  věc na obrazovce. **Text zůstal `onSurfaceVariant` a kontrastu má víc**: změřeno ze snímku
  8,5 : 1 (dřív 5,5 : 1). Napoprvé zvolené „ponechat `surfaceVariant`" padlo dřív, než šly
  oba snímky vedle sebe.
- **Tlačítko „Napsat zprávu" je teď o stupeň SVĚTLEJŠÍ než příchozí bubliny** (tv-material
  `Button` má výchozí `surfaceVariant` s průhledností 0,8, změřeno #333E46 proti bublině
  #222B32). Dřív bylo o kus tmavší a vypadalo jako další zpráva; samo se nezměnilo, jen se od
  zpráv líp odliší jako ovládací prvek. Ladit ho na tón bubliny by ho mezi zprávy vrátilo.
  **Servisní pilulka** (`surfaceVariant`) je teď taky světlejší než bubliny — zatím nechané,
  ověřit na chatu se servisními zprávami.

## Dlouhé zprávy

- **Zpráva vyšší než seznam se šipkou napřed odroluje** (`TallItemScroll`, v konverzaci
  i v komentářích): dokud zaostřená zpráva přečnívá přes kraj seznamu ve směru šipky, šipka
  posune seznam o 60 % výšky (nejvýš o to, co zbývá do kraje zprávy), teprve pak pustí fokus
  dál. Dřív fokus skákal po celých zprávách a seznam ukázal jen kraj zaostřené — prostředek
  dlouhé zprávy nebo komentáře se nedal přečíst. Detail příspěvku kanálu to řeší vlastním
  rolováním textu (`PostBody`).
- **Při vstupu do vysoké zprávy** ukáže seznam (výchozí `bringIntoView`) její bližší kraj:
  zdola spodek, shora začátek. Šipka pak čte dál týmž směrem, takže se nic nepřeskočí.
- **Kraj se měří přes polohu v okně a výšku, ne `boundsInWindow`** — ta je oříznutá rodiči,
  takže přečnívající zpráva by vypadala, že se vejde. Seznam se měří bez odsazení obsahu.
- **Instance pomocníka se nesmí měnit se změnou odsazení.** Tlačítko psaní se ukáže až po
  načtení práv chatu, spodní odsazení se změní — a s `remember(…, odsazení)` vznikla nová
  instance, která nevěděla, která zpráva je zaostřená (změna fokusu, která to hlásí, už
  proběhla), takže šipka zprávu přeskočila (ověřeno logem na emulátoru). Odsazení se proto jen
  přepisuje do stávající instance.
- **Ověřeno 27. 11. 2026** v chatu s Notifikátorem na zprávě o 47 řádcích od testovacího bota:
  šipka nahoru roluje zprávou až k jejímu začátku, další nahoru jde na předchozí video, dolů
  zpátky na začátek dlouhé zprávy a rolováním až na její konec. **Komentáře** (týž pomocník)
  na zařízení ověřené nejsou.

## Úklid mezipaměti

- **Automatický úklid stažených médií** (`AutoStorageCleaner` v `core/storage`, androidMain):
  média, na která se nesáhlo 3 dny, a pak nejdéle nepoužitá nad **1 GB**. Levné televize mají
  kolem 8 GB a videa z kanálů (s přehráváním po sobě) a příběhy by je zaplnila. Strop je výš
  než na hodinkách (100 MB): video má desítky MB a mezipaměť se pak obnovuje pořád dokola.
  Rozkoukané video smazáním souboru nepřijde o pozici (ta je zvlášť) a právě přehrávané video
  úklid nesmaže (TDLib nechá soubory mladší než hodina).
- **Společný s hodinkami**: dřív `WearStorageCleaner` ve `wearApp`, teď tatáž třída v `core`
  s mezemi od aplikace (hodinky dál `wear_storage`, 3 dny a 100 MB; televize `tv_storage`).
  Dvě kopie téhož úklidu by se rozešly. Čistič je v kontejneru účtu jeden na proces
  (`accountModules` v `TvApplication`): souběžné `optimizeStorage` TDLib ruší.
- **Kontroluje se po přihlášení a pak každých 10 minut, dokud proces běží** (úklid podle času
  nejvýš jednou za 24 h; „je čas?" je `cleanupIntervalElapsed`, totéž co úklid podle voleb na
  telefonu — dřív se tu počítal holý rozdíl a po posunu hodin zpátky by úklid čekal, než je
  hodiny dorovnají). Televize nechává aplikaci v paměti celé dny — jen po startu procesu by
  úklid neproběhl nikdy. Kontrola je jen čtení času a volného místa (`StatFs`).
- **Úklid jednou denně úložiště neuhlídal** (Shield TV Pro, 5. 12. 2026: úložiště plné, video
  shazovalo aplikaci). Dvě příčiny ze zdroje TDLib (`FileGcWorker.cpp`):
  - strop platí jen v okamžiku úklidu, mezi úklidy nic; videa puštěná po sobě stáhnou za hodinu
    i gigabajty,
  - soubor mladší než `immunity_delay` (výchozí hodina) TDLib vyřadí z kandidátů DŘÍV, než sčítá
    velikost — do stropu se vůbec nepočítá, takže co se stáhlo za poslední hodinu, smí strop
    přesáhnout libovolně.
- **Proto při nedostatku místa úklid hned a přísněji**: pod 1,5 GB volného místa v televizi
  (`lowSpaceBytes`) bez ohledu na čas posledního úklidu, se čtvrtinovým stropem (256 MB)
  a nedotknutelností jen 10 minut (`cleanUp(immunitySeconds = …)`). Kontrolu si vyžádá
  i přehrávač před stahováním videa (`checkStorage` session, na televizi `requestCheck`). Hotové video, na
  které se někdo dívá déle než 10 minut, tak smazat jde — `optimizeStorage` neumí vyloučit
  otevřené soubory; je to menší zlo než plné úložiště.
- **Na úplně plném úložišti TDLib shodí proces** (`SIGABRT` ve vlákně `TDL-Sender-Thread`, bez
  výjimky v Kotlinu, `tombstoned` ani nezapíše tombstone), a to **hned po startu aplikace**:
  zapisuje do databáze dřív, než se kdo dostane k přihlášení. Úklid přes TDLib se tak ke slovu
  nedostane a aplikace padá dokola. Ověřeno na `Plume_TV_Play` se zaplněným `/data`: pád po
  spuštění videa a pak při každém startu.
- **Záchrana před startem TDLib** (`rescueLowStorage` v `core/storage`, volá ji
  `TvApplication.onCreate` před `startKoin`): pod 200 MB volného místa smaže z disku média
  (`videos`, `video_notes`, `temp`, `documents`, `music`, `voice`, `animations`, `photos`
  v `tdlib-files` všech účtů), nejdéle neměněná napřed, dokud nezbude 1 GB nebo co mazat.
  Samolepky, avatary a databáze zůstávají. TDLib chybějící soubor pozná až při použití
  (`getFile` hlásí nestažený) a stáhne ho znovu.
- **Místo, které dojde během stahování, TDLib neohlásí výjimkou — ukončí proces.** Zápis
  stahovaného souboru by chybu vrátil (`FileDownloader.cpp`: `pwrite` → `on_error`), jenže
  TDLib mezitím zapisuje svůj deník (průběh, updaty) a na tom při plném disku skončí:
  `LOG_IF(FATAL, …) << "Failed to flush binlog"` v `Binlog.cpp`. Ověřeno 5. 12. 2026 na
  `Plume_TV_Play`: 47MB video při 2 MB volného místa, `SIGABRT` necelou vteřinu po začátku
  stahování. Zachytit to nejde, stahování se musí zastavit, DOKUD místo je.
- **Brána na místo v `TdlFileRepository`** (`DownloadSpaceGate` v `core/storage`, platforma
  dodá `DownloadSpace`; televize `AndroidDownloadSpace` s rezervou 300 MB, bez něj — telefon,
  desktop — se stahuje jako dřív). Hlídá všechna stahování, nejen přehrávač: náhledy v kanálu,
  příběhy, hudba, fotky.
  - **Před stahováním**: vejde se zbytek souboru (`size − downloadedSize`) tak, aby zůstala
    rezerva? Když ne, `AutoStorageCleaner.freeUpNow` smaže média starší než minuta (nejvýš
    jednou za minutu) a zeptá se znovu. Pořád ne → soubor dostane `FileState.Failed`
    s „V zařízení dochází místo. Uvolněte ho v Nastavení → Úložiště."
  - **Během stahování**: při průběhu (nejvýš jednou za vteřinu) `StatFs`; pod rezervou se
    zastaví VŠECHNA běžící stahování a dostanou tutéž hlášku. Update „nestahuje se", který po
    zrušení přijde, ji nesmí přepsat na `Pending` (`outOfSpace`).
  - **Nový odběr hlášku zahodí** (`file()`): jinak dostal přehrávač puštěný znovu po vyčištění
    starý `Failed` jako první stav a skončil dřív, než se stahování rozjelo (ověřeno: soubor se
    stáhl celý, obrazovka ukazovala chybu). Stažená část zůstává, stahování naváže.
  - **Přehrávač videa** ukáže hlášku na černém pozadí a zastaví se (`VideoState.failure`
    se zprávou od stahování); bez pozadí ležel text přes poslední snímek a nešel přečíst. Hudba
    položku jen přeskočí (`skipUnplayable`), hlášku neukazuje.
  - **Ověřeno 5. 12. 2026 na `Plume_TV_Play`** (47MB video od testovacího bota): při 320 MB
    volného místa se nespustilo (úklid uvolnil 45 kB), hláška; při 400 MB se rozjelo,
    `dd` za běhu sebral 150 MB a stahování se zastavilo při 244 MB volných, bez pádu; po
    uvolnění místa video navázalo na stažený úsek a hrálo. **Na Shieldu neověřené.**
- **Ruční vyčištění a přehled: záložka Nastavení** (ozubené kolečko na konci záložek,
  `StoragePane` a `StorageBreakdown`). Vlevo souhrn: stažené soubory, volné místo v televizi,
  věta o automatickém úklidu a „Vyčistit N" (média bez samolepek a avatarů, tedy jejich součet,
  ne celé zabrané místo). Vpravo tentýž rozpis jako na telefonu: druhy s pruhem podílu,
  databáze zpráv a chaty od největšího s tím, co v nich zabírá nejvíc.
  - **Data a mazání jsou společné s telefonem** (`StorageOverview` v `core/storage`), jména,
    ikony druhů a ikona v tónovaném kruhu taky (`StorageCategories.kt` v `:client:ui-components`).
    Řádky a rozložení jsou po platformách: tv-material `ListItem` s fokusem, telefon M3
    `ListItem`; pruh podílu na televizi kreslí `ShareBar` barvou obsahu řádku (tv-material
    pruh nemá a M3 `LinearProgressIndicator` by na světlém zaostřeném řádku nebyl vidět).
  - **Každý řádek rozpisu bere fokus**, i databáze a „Ostatní chaty", které nic nesmažou: seznam
    na televizi roluje jen fokusem a nezaostřitelný řádek by šipkami nešel odkrýt.
  - **OK na druhu nebo chatu otevře potvrzení s velikostí** (`ClearStorageDialog`), fokus napřed
    na Zrušit — OK, které dialog otevřelo, nemá rovnou mazat. Druh se maže všude (i samolepky
    a „Ostatní", když o ně někdo výslovně stojí), chat jen jeho média. „Ostatní chaty a soubory"
    smazat nejde (`optimizeStorage` s chatem 0 maže soubory MIMO chaty, `nastaveni.md`).
  - **Mazání jde přes `AutoStorageCleaner.clearNow(categories, chatId)`**, ne rovnou přes
    repository — automatický úklid může zrovna běžet a souběžné `optimizeStorage` TDLib ruší.
  - **Zmizí-li zaostřený řádek** (vyčištěný druh), fokus po šipce přejde na další řádek seznamu.
- **Rozpis ověřen 5. 12. 2026 na `Plume_TV_Play`**: druhy s pruhy (i na zaostřeném řádku),
  databáze, chaty s avatary; „Smazat stažené Videa" a „Vyčistit soubory z chatu Notifikator"
  s fokusem na Zrušit, vyčištění chatu (5,7 MB, přehled se přepočítal, fokus zůstal na řádku),
  vyčištění druhu „Ostatní" (zaostřený řádek zmizel, šipka dolů zaostřila databázi).
- **Ověřeno 5. 12. 2026 na `Plume_TV_Play`** (testovací účet, `/data` plněné `dd` do
  `/data/local/tmp`): záložka Nastavení s čísly, „Vyčistit 5,8 MB" smazalo stažené video
  („Uvolněno 5,8 MB", `videos` prázdné); s 500 MB volného místa spuštění videa vyvolalo úklid
  „málo místa"; s 0 B volného místa start smazal stažené video (`Málo místa před startem
  TDLib`), aplikace nespadla a po uvolnění místa se video stáhlo znovu a přehrálo. Úklid „málo
  místa", který skutečně maže (soubory starší než 10 minut nad 256 MB), ověřený NENÍ — testovací
  videa jsou malá. **Na Shieldu neověřené.**
- **Ověřeno 27. 11. 2026**: po startu „Úklid úložiště (tv_storage) uvolnil 0 B" (vše mladší než
  3 dny a pod stropem, `files` 91 MB) a zapsaný čas v `tv_storage.xml`.
- **Úklid nad stropem ověřen 28. 11. 2026 sondou** (strop dočasně 40 MB místo 1 GB, smazaný
  `tv_storage.xml`, aby úklid nečekal 24 h; vráceno): `files/tdlib-files` 124 MB, v logu
  „Úklid úložiště (tv_storage) uvolnil 127791104 B", po úklidu 39 MB — zůstal dnešní testovací
  soubor (mladší než hodina) a jedno novější video, starší videa, skladby a fotky zmizely.
  Aplikace dál funguje: smazaná fotka karty se po otevření kanálu stáhla znovu, smazané video
  z karty se stáhlo a přehrálo a po něm navázalo další z fronty.
- **Ověřuje se snížením stropu, ne čekáním**: úklid podle času běží nejvýš jednou za 24 h podle
  `last_cleanup` v `shared_prefs/tv_storage.xml`. `run-as eu.tintera.plume rm
  shared_prefs/tv_storage.xml` a nový start procesu ho spustí hned po přihlášení. Nedostatek
  místa: `adb shell dd if=/dev/zero of=/data/local/tmp/fill bs=1048576 count=<MB>` (instalace
  APK potřebuje stovky MB rezervy — `fill` před `adb install` smazat).

## Skok na zprávu

- **Okno historie kolem zprávy** (`ConversationState.jumpTo`, `loadAround`): `getChatHistory`
  od zprávy se záporným posunem (polovina starších, polovina novějších). Je-li zpráva už
  načtená, jen se na ni přesune fokus. Obrazovka žádost spotřebuje (`JumpRequest` s pořadím —
  týž cíl dvakrát po sobě musí skočit znovu), posune se na bublinu, počká snímek a vezme fokus.
- **V okně uprostřed historie** (`hasNewer`) se novější zprávy dočítají, jak se fokus blíží
  spodku (`loadNewer`, prázdná stránka = konec), a **živé nové zprávy se do okna nepřidávají** —
  stály by za mezerou v historii; přijdou s dočtením. Odeslání zprávy z okna načte konec historie
  (`loadLatest`), jinak by nová zpráva visela za mezerou.
- **Odkud se skáče**: zpráva ve výsledcích hledání (chat se otevře rovnou na ní,
  `TvNavigation.openedAt`), „Zobrazit v chatu" u rozkoukaného videa (dřív jen „Otevřít chat"),
  OK na zprávě bez média, která na něco odpovídá, a „Zobrazit citovanou zprávu" v nabídce nad
  zprávou (podržení OK) — u zprávy s médiem OK dál otevírá médium.
- **Kanál skočí rovnou do detailu příspěvku**, ve kterém zpráva je; po Zpět je fokus ve feedu
  na tomtéž příspěvku. Feed dočítá novější příspěvky u horního okraje stejně jako konverzace.
- **Ověřeno 27. 11. 2026** v chatu s Notifikátorem: hledání „testovaci" → nejstarší výsledek
  (12:28) → konverzace otevřená na něm s fokusem, šipkou dolů dočtení až k nejnovější zprávě
  (17:36) a na „Napsat zprávu"; OK na odpovědi „Test odpovedi z TV" → fokus na citované zprávě.
  **Neověřené na zařízení**: „Zobrazit v chatu" z Rozkoukaných (táž cesta jako z hledání),
  skok v kanálu do detailu příspěvku a odeslání zprávy z okna.

## Kanál jako pořad (další video samo)

- **Žádost o přehrání nese frontu** (`VideoRequest.queue`, `next()`): po dohrání naskočí vpravo
  dole karta dalšího videa s náhledem, popiskem a šestivteřinovým odpočtem, pak se pustí samo.
  OK přehraje hned, Zpět odpočet zruší (video zůstane na konci, druhé Zpět zavře), jiná klávesa
  ho zruší a udělá, co dělá vždycky (šipka vlevo skočí zpět). Tlačítko „další" na ovladači pustí
  další video kdykoli. Ovládání během odpočtu ustoupí kartě — jinak ji překrývalo.
- **Odpočet je společný s telefonem, desktopem a iOS** (`UpNextCountdown` v `:client:video`,
  `TvVideoPlayback.upNext`, spouští ho háček `onEnded` session, výměna videa ho zruší): kdy začne,
  zrušení, pustit hned i délka jsou tam, televize
  dodá jen cíl z fronty a kreslí kartu. Do prosince 2026 měla vlastní (`delay` ve
  `VideoProgress.kt` a druhé počítadlo v `UpNextCard`); viz „Předchozí a Další video"
  v `docs/poznatky/prohlizec-medii.md`.
- **Směr v konverzaci podle toho, jak se čte**: novější zprávy (`mediaOpenAction` z `allMessages`).
  Ve frontě jsou jen videa, která přehrávač pustí (ne mizející a tajná), nejvýš 50 (`videoQueue`
  v `:client:ui-model`; televize z položek dělá jen své `VideoRequest`).
- **Směr v kanálu podle místa startu** (`channelShow` v `:client:ui-model`, testy `ChannelFeedTest`;
  `ChannelShow.kt` jen skládá `VideoRequest` a dočítá feed, testy `ChannelShowTest`).
  Feed jde od nejnovějšího, takže „další" znamená buď o kartu níž (starší), nebo dál v čase
  (novější), a dokud pořad jel vždy dolů, sledoval se seriál pozpátku: z dílu 1 naskočil díl 0.
  Teď: z nejnovějšího videa kanálu (nad příspěvkem žádné přehratelné video a feed dočtený
  nahoru, `hasNewer == false`) jde pořad do historie, jako „přehrát vše" u kanálu na YouTube;
  z kteréhokoli staršího k přítomnosti a u nejnovějšího skončí. Kdo sjel ke staršímu videu,
  dohání nebo sleduje díly popořadě — tak čte kanál i oficiální Telegram (od první nepřečtené
  k novějším). Zvažovaná alternativa „podle nepřečtených" by se po přečtení kanálu sama
  přepnula a těžko by se vysvětlovala; volba v nastavení by řešila něco, co se dá uhodnout.
- **Směr nese žádost o přehrání** (`VideoRequest.order`, `QueueOrder`) a `next()` ho předává
  dál, takže ho znají doplnění fronty (`more`), dočítání feedu i karta dalšího videa. Karta
  v kanálu směr říká („Novější příspěvek za 5 s" / „Starší příspěvek za 5 s"), v konverzaci
  zůstává „Další za 5 s" (`order == null`) — tam je směr samozřejmý. Omyl vrátí Předchozí
  do 3 s. Video puštěné odjinud než z feedu (Rozkoukaná) směr nemá a feed se dočítá dolů jako dřív.
- **Fronta se doplňuje z toho, co obrazovka dočetla během přehrávání** (`VideoRequest.more`,
  `MediaActions.withMoreVideos`). Skládá se při spuštění z načtené části historie a dřív tam
  končila: kanál s videem jen občas (Pavel Durov: tři videa ve 39 příspěvcích) skončil po
  druhém. Když fronta dojde, `next()` se zeptá obrazovky pod přehrávačem na videa za právě
  dohraným — podle AKTUÁLNÍCH zpráv, ne těch z doby ťuknutí. Fronta jako hodnota zůstala:
  karta „Další za 5 s" ji potřebuje znát dopředu a prohlížeč s ní pracuje dál beze změny.
- **Obrazovka ví, které video hraje** (`playing` z `TvNavigation`, jen v otevřeném chatu; kanál
  dostává celou žádost kvůli směru, konverzace jen id zprávy) a feed podle něj dočítá tím směrem,
  kudy pořad jede (`FollowChannelShow`): když je video u kraje načteného feedu nebo před ním
  nejsou aspoň dvě videa, dočte se stránka (`loadOlder`, nahoru `loadNewer`, jen dokud
  `hasNewer`) — a znovu, dokud dvě nejsou, nejvýš čtyři stránky na jedno video (kanál, kde další
  video už není, se nesmí dočíst celý). Konverzace dočítá novější zprávy, když hraje nejnovější
  načtená (okno uprostřed historie po skoku).
- **Dočítá se ve scope obrazovky, ne efektu.** Efekt (`LaunchedEffect` v `FollowChannelShow`)
  se s dalším videem ruší, a zrušené `loadOlder` uprostřed čtení by v `ConversationState`
  nechalo `loadingOlder = true` — feed by se už nikdy nedočetl, ani šipkami. (Od přesunu do
  `LiveConversation` vrací příznak `finally`, scope obrazovky zůstává jako pojistka.)
- **Zpět z přehrávače stojí na příspěvku (zprávě) POSLEDNÍHO přehraného videa**, ne tam, odkud
  se pouštělo. Během přehrávání se na něj přesouvá cíl fokusu (`focusTarget`), otevřený detail
  příspěvku se přepne na jeho příspěvek; po zavření se k němu mřížka (seznam) dosune, je-li mimo
  obrazovku, a teprve pak dostane fokus. Dřív Zpět vracelo na první video, i když se mezitím
  dívalo o deset příspěvků níž. Přehrávač je jedna vrstva nad obrazovkou a videa z fronty se
  v ní střídají (`TvVideoPlayback.current`).
- **Směr ověřen 5. 12. 2026** na `Plume_TV_Play` na kanálu Pavla Durova (dvě videa v načteném
  feedu, 1:16 starší a 0:25 nejnovější): z karty staršího videa karta „Novější příspěvek za 5 s"
  s videem 0:25, po něm konec bez karty; z karty nejnovějšího „Starší příspěvek za 5 s" s videem
  1:16. **Neověřené**: pořad z detailu příspěvku (podržení OK) a dočítání novějších příspěvků
  v okně uprostřed historie (po skoku z hledání) — jen v logice a testech.
- **Ověřeno 27. 11. 2026** v chatu s Notifikátorem na dvou patnáctivteřinových videích od
  testovacího bota: po dohrání karta „Další za 5 s" s náhledem a popiskem videa B, samo pustí B;
  Zpět během odpočtu zůstane na konci A; tlačítko „další" (`KEYCODE_MEDIA_NEXT`) pustí B hned;
  Zpět z B vrátí fokus na zprávu s A (to platilo do 28. 11., teď by stál na B).
- **Kanál ověřen 28. 11. 2026** na kanálu Pavla Durova: video z karty (21. 11.), dvakrát
  „další" a Zpět — fokus na kartě třetího videa (31. 8.), ne na první. Pak ještě pětkrát „další"
  až k videu ze 14. 5., které při spuštění načtené nebylo (feed byl načtený do konce srpna), po
  dohrání karta dalšího videa a Zpět s fokusem na kartě ze 14. 5. **Konverzace (novější zprávy,
  návrat na poslední video) jen přeložená** — chat s víc videi po sobě v testu nebyl.

## Rozkoukaná videa

- **Tatáž pravidla a tentýž seznam jako na telefonu** (`docs/poznatky/prohlizec-medii.md`,
  „Pozice přehrávání se pamatuje"): klíč je soubor na serveru (`MessageMedia.Video.fileKey`),
  jen videa od 2 min, ne prvních 10 s ani posledních 15 s, dohrané se zapomene. Data a čisté
  funkce (`VideoPosition`, `withPosition`) se kvůli tomu přesunuly do `:client:core`
  (`core/video/VideoPosition.kt`); `VideoPositions` nad `AppSettings` zůstal ve `shared`.
  Balíček je stejný, telefon importy neměnil.
- **Uložené v `SharedPreferences`** (`TvVideoPositions`), ne v DataStore — televize stojí jen
  na `core` a jeden seznam do sto kB DataStore nepotřebuje.
- **Synchronizace s telefonem a desktopem** (`CloudSyncEngine` z `core` se skupinou
  `VideoPositionsSync` z `:client:video`, zakládá ji `TvApplication`, log `TvPositionSync`):
  TENTÝŽ mechanismus jako `CloudSync` na telefonu (`docs/poznatky/nastaveni.md`, „Synchronizace
  nastavení"), skupina `plume_positions` v úložišti bota `@PlumeSyncBot`. Do prosince 2026 to
  byla vlastní kopie (`TvPositionSync`). Formát, sloučení
  a čtení i zápis skupin jsou proto v `core` (`core/settings/sync/CloudGroups.kt`, `CloudStore.kt`);
  ve `shared` zůstaly jen skupiny, které televize nemá (záložky, barvy chatů, štítky, zkratky,
  volby). Televize čte a píše JEN svou skupinu — každá skupina má v úložišti vlastní klíče,
  takže ostatní nepřepíše. Synchronizuje se po `Ready`, **po návratu do popředí** (televize
  nechává aplikaci v pozadí celé dny a telefon mezitím sledoval dál), po místní změně
  s prodlevou 15 s a každých 15 minut. Základ sloučení drží `TvVideoPositions.syncBase`.
- **Video se pustí od pamatované pozice** a nahoře na 6 s od rozběhnutí svítí „Pokračuje od
  12:34" s tlačítkem Od začátku. Tlačítko nebere fokus (ten drží přehrávač kvůli šipkám), OK
  dokud je nápis vidět vrátí na začátek — jako „Přeskočit úvod" u streamovacích služeb. Pauza
  jde i tehdy tlačítkem médií. Bez pamatované pozice se začíná od `startSeconds` (přeposlání
  „od 1:23").
- **Zápis**: každých 10 s hraní, při dohrání, zavření přehrávače a `ON_STOP` (tlačítko Domů).
  Jen u videa, které opravdu hrálo — otevření a zavření bez puštění by zapsalo začátek, a tím
  smazalo pozici z telefonu. Pozice z posledního tiknutí, přehrávač už může být uvolněný.
- **Proužek zhlédnutého a „0:23 / 1:02:08"** v bublině videa i na kartě příspěvku kanálu
  (`rememberWatched`, `WatchedBar`), jako na telefonu. Proužek sám je sdílený
  (`WatchedBar` v `:client:ui-components`), televize jen bere silnější `WatchedBarHeightTv`.
- **Záložka Rozkoukaná videa** hned za Všemi chaty, jen když nějaká jsou (vybraná zůstane
  i s prázdným seznamem, ať odebrání posledního videa neschová záložku pod fokusem). Mřížka karet
  po třech (`ContinueWatchingPane`): OK pustí video rovnou, podržení OK nabídne Otevřít chat
  a Odebrat ze seznamu. Pod kartou kanál, název videa (popisek, bez něj jméno souboru) a „Vy ·
  0:42 / 1:02:08" — tentýž obsah jako řádek na telefonu (`WatchingItem.title` a `details`).
  **Co v seznamu je a jak se dohledají zprávy, je společné s telefonem**
  (`ContinueWatching` v `:client:video`, viz „Rozkoukaná videa" v `prohlizec-medii.md`):
  zpráva se dočte jednou a pamatuje se, napřed `summaries` nad chaty — video rozkoukané na
  telefonu bývá z chatu, který televize ještě nenačetla, a `getMessage` by bez něj selhal.
  Smazaná zpráva nebo zpráva bez videa se tiše nevykreslí. Do prosince 2026 to byla doslovná
  kopie kódu telefonu v `tv/ContinueWatching.kt`. „Zobrazit v chatu"
  jako na telefonu to není: skok na zprávu konverzace na televizi zatím neumí.
- **Zamčené chaty televize nemá** (zamyká se v zařízení a `LockedChats` dodává jen aplikace
  telefonu), takže jí žádný chat nezmizí. Filtr ale prochází i tady: `ContinueWatching` dostane
  `LockedChats`, když ho Koin má, a se zamykáním na televizi by fungoval bez další změny.
- **Šipka nahoru ze seznamu jde na VYBRANOU záložku** (`focusRestorer` na `TabRow`). Dřív šla
  na záložku nejblíž nad zaostřeným řádkem, a protože se záložka vybírá už zaostřením, šipka
  nahoru tiše přepnula složku (s novou záložkou na druhém místě pokaždé na Rozkoukaná videa).
- **Na plochu Google TV (řada „Pokračovat ve sledování") to nejde**, prozkoumáno 27. 11. 2026:
  - **Engage SDK** (`com.google.android.engage:engage-tv`, cesta, kterou Google do té řady
    dokumentuje) chce přihlášku a schválení Googlem, aplikace na Play v podporované kategorii
    a velikost (Media Experience Program nebo 100 tisíc denních uživatelů). **Zasílání zpráv
    mezi podporovanými kategoriemi výslovně není.**
  - **Starší Watch Next** (`androidx.tvprovider`, řada „Play Next") schválení nechce, ale pravidla
    říkají přidávat jen klasické filmy a seriály, ne klipy a krátká videa — přesně to, co je
    v chatech. Jestli se na Google TV ještě ukazuje v řadě „Pokračovat ve sledování", dokumentace
    neříká. Riziko, že kontrola kvality pro Android TV v Play aplikaci kvůli tomu vrátí, je
    větší než užitek.

## Příběhy

- **Řada příběhů nad Všemi chaty** (`StoryRowContent`), ne hromádka v pilulce jako na telefonu:
  avatar v řádku chatu nejde ovladačem zaostřit zvlášť (OK otevře chat) a kontakt bez chatu by
  se jinak k příběhům nedostal. Je to PRVNÍ POLOŽKA seznamu, takže s pohybem dolů odjede
  a chatům místo nebere; jen v hlavním seznamu a jen když nějaké příběhy jsou. Pořadí TDLib
  (`storyListOrder`), lem z dílků po tvaru avataru (barevné nezhlédnuté, tenčí šedé zhlédnuté), vlastní
  příběh pod nadpisem „Moje příběhy" s fotkou účtu.
- **Řada přibude až s updaty od TDLib, kdy už seznam stojí.** Seznam drží první viditelnou
  položku podle klíče, takže řada zůstala nad horním okrajem a šipka nahoru ukázala jen avatar
  bez nadpisu (ověřeno na emulátoru). Dokud se uživatel nepohnul, seznam se vrátí na začátek.
  Indexy chatů jsou o řadu posunuté (`header` v `ChatList`).
- **Fokus v řadě znamená „uživatel se pohnul"** (`navigated`): bez toho by mu ho seznam při
  každé změně chatů (nová zpráva) vzal zpátky na chat. A **když nad seznamem leží prohlížeč nebo
  přehrávač, seznam si fokus nebere vůbec** (`overlayOpen`): změna chatů by ho prohlížeči
  ukradla a šipky by šly do seznamu pod ním. Po zavření jde fokus na avatar, ze kterého se
  příběhy otevřely.
- **Prohlížeč** (`StoriesViewerScreen`): příběh uprostřed na výšku (9 : 16, výška obrazovky bez
  bezpečných okrajů), nahoře dílky průběhu, autor a čas, dole popisek. Autoři i příběhy se při
  otevření zmrazí — `StoriesState` a pohyb (`next`, `previous`, `showPoster`) jsou tytéž čisté
  funkce jako na telefonu, kvůli tomu přesunuté do `:client:core` (`core/stories/StoryCursor.kt`).
  Šipky vlevo a vpravo předchozí a další příběh (za posledním autora na dalšího, za posledním
  autorem se zavře), nahoru a dolů rovnou jiný autor, OK pauza, Zpět zavře.
- **Otevírá se rovnou na vybraném autorovi** (index v počátečním stavu). Přes nastavení až po
  složení by se na okamžik otevřel první autor seznamu a TDLib by jeho příběh započítal jako
  zhlédnutý — autor by to viděl.
- **`openStory` / `closeStory`** při každém přechodu (`DisposableEffect` nad aktuálním příběhem,
  zavření přes aplikační scope). Načítá se obsah aktuálního a dalšího příběhu.
- **Fotka stojí 6 s od načtení, video hraje celé** — stáhne se napřed celé (příběhy mají do
  minuty a jednotky MB), pak ExoPlayer s `RESIZE_MODE_ZOOM` jako `Crop` u fotky. Fokus zvuku
  vezme přehrávači hudby (pozastaví se). Živé vysílání televize neumí: věta a po 6 s dál, stejně
  jako příběh, který už není.
- **Lem u avataru v řádku chatu a v hlavičce konverzace** (`Modifier.storyRing`, kreslení
  společné s řadou příběhů i s telefonem: `storyRing` z `:client:ui-components`). Kreslí se VEN z plochy
  avataru (`drawWithCache` před ořezem), takže řádek s lemem i bez něj má stejnou výšku. Jen ukazatel — OK na řádku
  otevře chat, příběhy se otevírají z řady nad seznamem. Uložené zprávy lem nemají (záložka
  místo fotky účtu, „Moje příběhy" jsou v řadě).
- **Skrytý autor (příběhy v archivu) se mimo archiv nehlásí** (`storyRingStateIn(folder)`
  z `:client:ui-components`, jako telefon): lem tenký a šedý. Dřív televize kreslila
  i u skrytého autora hlasitý lem nezhlédnutých. Na emulátoru neověřeno (skrytého autora
  s aktivním příběhem účet nemá), pokrývá `StoryRingStateTest`.
- **Na zaostřeném řádku (inverzní plocha, v tmavém motivu světlá) je lem `inversePrimary`**:
  `primary` tam skoro nebylo vidět. Fokus předává řádek (`onInverse`); odvodit ho
  z `LocalContentColor` uvnitř avataru na emulátoru nefungovalo — ani přesná shoda
  s `inverseOnSurface`, ani světlost barvy lem nepřebarvily.
- **Ověřeno na emulátoru s podstrčenými příběhy** (dočasná úprava, necommitnutá: Notifikátor
  se třemi příběhy, jeden zhlédnutý): lem v nezaostřeném i zaostřeném řádku a v hlavičce
  konverzace. Na skutečném účtu v době ověření nikdo aktivní příběh neměl.
- **Reakce a odpověď podržením OK** (`StoryActionsDialog` ve `Stories.kt`), jako nabídka nad
  zprávou: řada rychlých reakcí (`StoryRepository.availableReactions`, bez vlastních emoji, které
  rychlá řada kreslí jen jako znak), vybraná podbarvená a znovu ji sundá; pod ní Odpovědět, když
  autor odpovědi dovolí (`canBeReplied`). Odpověď je zpráva do chatu s autorem s citací příběhu
  (`StoryRepository.reply`). Jen u cizího příběhu, který je k dispozici; vpravo dole je pak
  nápověda „Podržením OK reagovat nebo odpovědět". Vlastní reakce se ukáže odznakem na kartě
  hned při volbě a při chybě se vrátí (`toggleReaction` z core, jako telefon; dřív až po odpovědi
  serveru, viz „Reakce a odpověď" v `pribehy.md`; ověřeno sondou, viz níž), „Odpověď odeslána" a chyby (reakce, odpověď) krátkým oznámením dole.
- **Okamžitá reakce ověřená 9. 12. 2026 dočasnou sondou** na `Plume_TV_Play` (necommituje se:
  obal `StoryRepository` podstrčil příběh od Notifikátora bez obsahu a `react` čekal 4 s, druhé
  volání selhalo): 👍 a ❤ na kartě hned po volbě v dialogu, ještě během čekání; po nezdaru
  odznak zmizel a dole „Reakci se nepodařilo uložit". Testovací účty skutečný příběh zveřejnit
  nesmějí (Premium, viz „Ověření" v `pribehy.md`). **Zavře-li se prohlížeč dřív, než server
  odpoví, čekání se zruší** (rozsah prohlížeče): požadavek už odešel, jen se po nezdaru reakce
  nevrátí — prohlížeč stejně není vidět. Tak to bylo i před sjednocením.
- **Krátké OK pozastavuje až při puštění (KeyUp)**, podržené (`repeatCount > 0`) otevře
  nabídku. Na KeyDown by podržení příběh napřed pozastavilo. Puštění podrženého OK dojde do okna
  dialogu, ne prohlížeči, proto se příznak „podrženo" (`longPressed`) nuluje se zavřením nabídky —
  jinak by první další krátké OK pauzu nepřepnulo. Nabídka i psaní odpovědi příběh pozastaví.
- **Pole odpovědi je `TextInputDialog`** z `MessageInteractions.kt`, vytažený z dialogu odpovědi
  v konverzaci (nadpis, citace, pole s mikrofonem, Odeslat, chyba) — žádná kopie.
- **Ověřeno 29. 11. 2026 jen sondou** (vráceno: obal `StoryRepository` podstrčil příběh od
  Notifikátora, reakci a odpověď jen zalogoval): na testovacím účtu žádný cizí příběh nebyl
  a vývojový telefon přes adb dostupný nebyl. Na emulátoru: nabídka podržením se skutečnými
  reakcemi ze serveru, 👍 → volání `react` a odznak na kartě, Odpovědět → dialog se systémovou
  klávesnicí, odeslání → volání `reply` a „Odpověď odeslána", krátké OK pozastaví. Dialog psaní
  v konverzaci po vytažení odeslal zprávu Notifikátorovi. **Skutečná reakce a odpověď na
  serveru ověřené NEJSOU.**
- **Zatím ne**: ztlumení (hlasitost má ovladač), skrytí autora, vlastní příběh (diváci, správa).

## Hledání

- **První záložka, jen s lupou** — jako horní navigace samotné Google TV (hledání vlevo ikonou,
  pak sekce). Lišta s hlavními cíli (`NavigationDrawer`), se kterou počítala roadmapa, by kvůli
  dvěma cílům vzala šířku seznamu. Co ukazuje obrazovka pod záložkami, nese `ListSection`
  (Chaty, Rozkoukaná videa, Hledání); složka zůstává zvlášť.
- **Hledání řídí sdílený `ChatSearch`** (`ui-model`, `everywhere = true`, bez reklam), totéž
  jako na telefonu: chaty lokálně a pak ze serveru, globální výsledky, zprávy napříč chaty
  s dalšími stránkami u konce seznamu (`LoadNearEdges`), `#tag` hledá jen zprávy. Bez dotazu
  návrhy: Lidé, Nedávno hledané (otevření chatu z výsledků se zapíše, `recordFound`) a doporučené
  kanály; hledané hashtagy televize nekreslí. Uložené zprávy podle `showsSavedMessages` (i bez
  diakritiky). Vpravo náhled zaostřeného výsledku jako v seznamu chatů. Dřív si televize dotazy
  skládala sama a skončila po první stránce zpráv (viz „Hledání chatů" v
  `hledani-a-zakladani-chatu.md`). **Dialog přeposlání** hledá přes `ChatSearch` jen chaty
  a seznam bere z `pickerChats`, jako výběr chatu na telefonu.
- **Ověřeno 9. 12. 2026** na `Plume_TV_Play` (testovací účet): návrhy (Lidé, po otevření
  Notifikátoru z výsledků i Nedávno hledané), „ulozene" → Uložené zprávy, „test" → chaty,
  globální výsledky a zprávy hluboko za první stránkou, „#test" → Nic nenalezeno (žádné zprávy
  se štítkem, chaty se slovem „test" už ne), návrat z chatu s dotazem, výsledky i fokusem,
  přeposlání s hledáním „ulo" a „plume" (bez odeslání). **Rychlá série šipek** (70 stisků
  naráz přes adb) nechala fokus na položce pod okrajem seznamu; po jednom stisku se seznam
  posouvá správně.
- **Části výsledků chodí, jak doběhnou dotazy, a chaty bývají až po globálních.** Seznam drží
  první viditelnou položku podle klíče, takže chaty i s nadpisem zůstaly nad horním okrajem a
  vypadalo to, že vlastní chat nenašel (ověřeno na emulátoru). Dokud v seznamu není fokus, drží
  se na začátku. Výsledky se ukazují jen k dotazu, na který se hledalo (`ChatSearchState.query`).
- **Stav hledání drží navigace** (`TvSearchState`, `rememberTvSearchState` i s `ChatSearch`
  v rozsahu navigace): z výsledku se otevírá chat, seznam i s hledáním odchází z kompozice a po
  návratu musí stát dotaz, výsledky i fokus na položce, ze které se odcházelo — bez nového
  dotazu. Návrhy se po návratu přečtou znovu (`refreshSuggestions`, jen bez dotazu).
- **Šipku vlevo si pole bere na posun kurzoru**, takže se z něj na mikrofon nedalo dostat. Na
  začátku textu šipka vlevo z pole odejde (`TextFieldValue` kvůli kurzoru); šipka dolů se posílá
  výslovně jako v okně odpovědi.
- **Pole hledání je jedno** (`SearchField.kt`): hledání chatů i výběr cíle přeposlání, dřív dvě
  kopie, které se rozešly i vzhledem (lupa jen v hledání, rámeček fokusu jen v dialogu). Teď mají
  obě lupu i rámeček v `primary` — na televizi je fokus jediný kurzor, který uživatel vidí —
  a liší se jen plochou (`containerColor`: na obrazovce `surfaceVariant`, v dialogu `surface`,
  protože panel dialogu je sám tónovaný).
- **Hlasové zadání je systémové** (`RecognizerIntent.ACTION_RECOGNIZE_SPEECH`): na Google TV ho
  obslouží aplikace Google vlastním okénkem a vrátí text. Od Androidu 11 je k tomu potřeba
  `<queries>` v manifestu, jinak `resolveActivity` vrátí `null` a tlačítko se nikdy neukáže.
  **Jazyk se předává z aplikace** (`EXTRA_LANGUAGE`): na emulátoru s anglickým systémem
  a českou aplikací poslouchalo rozpoznávání anglicky.
- **Tlačítko hledání na ovladači** (`KEYCODE_SEARCH`, má ho část ovladačů) odkudkoli zavře, co je
  otevřené, přepne na hledání a spustí hlasové zadání; fokus jde na mikrofon (jinak zůstal na
  záložce a šipka vpravo přepnula složku). **Mikrofon na ovladači Google TV si ale bere Asistent
  systému**, aplikace ho nedostane — globální hledání přes Asistenta („najdi … v Plume") by
  chtělo `searchable` a obsahového poskytovatele, zatím není.
- **Zpráva z výsledků otevře chat rovnou na sobě** (viz „Skok na zprávu").

## Hledání přes Asistenta (systémové hledání)

- **Chaty se ukazují v systémovém hledání televize** (`TvSearchProvider`, `res/xml/searchable.xml`):
  podle návodu Google pro Android TV („Make TV apps searchable") poskytovatel návrhů
  s `includeInGlobalSearch` a `searchSuggestSelection=" ?"`; systém ho volá při každém písmenu
  a dotaz je v `selectionArgs[0]`. **Jestli z něj čerpá i Google TV, dokumentace neříká** —
  ověřit na skutečném zařízení. Systém poskytovatele zaregistroval (`dumpsys search` ho vypíše).
- **Jen názvy chatů z místního hledání** (`ChatRepository.searchChats`, bez serveru, nejvýš
  10, od 2 znaků), žádný obsah zpráv. Zamčené chaty vynechá `summariesFor` v `core`. Fotka chatu
  jen už stažená (`openFile` nad souborem TDLib) — kvůli hledání se nic nestahuje. Sloupce rok
  a délka jsou `NULL`: návod je vede jako povinné, chat je nemá.
- **Číst smí jen systémové hledání**: poskytovatel musí být exportovaný, a proto má
  `android:readPermission="android.permission.GLOBAL_SEARCH"` (oprávnění má jen systém).
  Ověřeno: `adb shell content query` skončí `SecurityException … requires GLOBAL_SEARCH`.
  Na zkoušku dotazu se oprávnění musí dočasně vyndat (sonda, viz níž).
- **Výsledek otevře chat přes `TvSearchActivity`**: odkaz výsledku je celý v
  `SUGGEST_COLUMN_INTENT_DATA` (`content://eu.tintera.plume.tv.search/chat/<id>?k=<klíč>`).
  Aktivita je exportovaná (spouští ji systém) a otevření chatu označí zprávy jako přečtené, proto
  odkaz nese **tajný klíč** (`TvSearchToken`: náhodný, jednou na instalaci, soukromé předvolby),
  který zná jen poskytovatel; bez něj se otevře jen aplikace. Totéž platí pro `MainActivity`:
  chat zvenčí bere v release buildu jen s klíčem (`EXTRA_SEARCH_TOKEN`), ladicí extra bez klíče
  zůstává jen v ladicím buildu. Napsaný dotaz (`ACTION_SEARCH`) jen otevře aplikaci.
- **Odkaz na chat má vlastní typ** (`getType` → `vnd.android.cursor.item/vnd.eu.tintera.plume.tv.chat`,
  filtr aktivity ho chce): s holým `content://` nabízel systém k otevření i jiné aplikace
  (výběr „Plume / Zprávy", ověřeno na emulátoru).
- **`MainActivity` je `singleTask`.** Chat zvenčí do BĚŽÍCÍ aplikace nedorazil — ani dosavadní
  ladicí extra: se standardním režimem systém intent shodný se zakladatelským intentem úlohy
  (extras se do shody nepočítají, `filterEquals`) jen přenesl úlohu dopředu (`result code=3`)
  a `onNewIntent` nezavolal. Ze studeného startu to fungovalo, proto si toho nikdo nevšiml.
- **Ověřeno 29. 11. 2026** na `Plume_TV_Play` (s dočasně vyndaným `readPermission`, vráceno):
  dotaz „Noti" → Notifikator, „Plume test" → šest testovacích skupin a kanálů, „Ulo" nic
  (Uložené zprávy místní hledání podle „Uložené" nenajde — TDLib je hledá pod jménem účtu);
  odkaz se špatným klíčem otevře jen aplikaci, se správným chat (i do běžící aplikace); bez
  oprávnění `SecurityException`. **Samotné hledání Asistentem ověřené NENÍ** — emulátor
  z obrazu telefonu systémové hledání televize nemá; na Shieldu (Android TV) vyzkoušet.

## Spořič obrazovky s fotkami

- **Systémový spořič** (`PhotoDreamService`, `DreamService`): fotky z Uložených zpráv, nebo
  z chatu vybraného v nastavení spořiče (`DreamSettingsActivity`, otevírá ho systém přes
  `android:settingsActivity` v `res/xml/photo_dream.xml`; volba v `SharedPreferences`). Fotka
  po fotce po 10 s, prolnutí a pomalé přiblížení (efekt Kena Burnse), vpravo dole hodiny a datum
  na ztmavení zespodu. Bez přihlášení jen hodiny. Neinteraktivní: první stisk spořič ukončí.
- **Fotky přes `sharedMedia(Media)`** z `core`, nejvýš 200 (10 stránek), v náhodném pořadí.
  **Bez spoileru, citlivého obsahu a mizejících fotek** (`showsUncovered` z `ui-model`, totéž
  pravidlo jako náhledy; dřív ruční podmínka) — spořič běží v obýváku pro každého, kdo se dívá. Ze všech chatů naráz (`galleryMedia`) se vědomě nebere: na televizi by se ukazovalo
  cokoli, co kdo do kterého chatu poslal.
- **`DreamService` není `LifecycleOwner` ani `SavedStateRegistryOwner`**, které `ComposeView`
  hledá ve stromu oken (bez nich spadne při připojení). Spořič je proto dává sám a vede jejich
  stav podle snění (`onDreamingStarted` / `Stopped`, `onDetachedFromWindow`).
- **Proti vypálení**: obraz se pořád pomalu hýbe a hodiny se každou minutu posunou o pár bodů.
  Ztmavení pod hodinami jde přes celou šířku zespodu — s přechodem jen do strany mělo
  viditelnou vodorovnou hranu.
- **Kde jde spořič vybrat**: na Android TV v nastavení systému (Spořič obrazovky). **Google TV
  v nastavení nabízí jen svůj Ambientní režim** a spořič třetí strany se tam podle všeho vybrat
  nedá (na skutečném zařízení neověřeno); jde nastavit přes `adb`
  (`settings put secure screensaver_components eu.tintera.plume/eu.tintera.plume.tv.PhotoDreamService`).
- **Ověření na emulátoru**: `cmd dreams start-dreaming` chce root (obraz s Google Play ho nemá)
  a `Somnambulator` spořič nespustí. Funguje to přirozeně: `screensaver_enabled`,
  `screensaver_components`, `screensaver_activate_on_sleep` = 1, `dumpsys battery set ac 1`,
  `stay_on_while_plugged_in` = 0 a krátký `screen_off_timeout`. **Emulátor `Plume_TV` má po startu
  `screen_off_timeout` nastavený na „nikdy"** (`2147483647`), takže to po restartu znovu. Po testu
  vrátit (`settings delete`, `dumpsys battery reset`, timeout a `stay_on` zpátky).
- **Ověřeno 27. 11. 2026**: nastavení spořiče (Uložené zprávy zaškrtnuté, výběr Notifikátoru
  uložen), spořič s fotkami Notifikátoru (9 fotek, střídání po 10 s podle dočasného logu
  a snímků), přiblížení, hodiny s datem a jejich posun v nové minutě, ukončení stiskem OK.

## Fotky a alba

- **Prohlížeč přes celou obrazovku** (`MediaViewerScreen`): šipky vlevo a vpravo jdou po VŠECH
  fotkách a videích načtené konverzace (jako prohlížeč na telefonu), ne jen po albu; OK na
  videu ho pustí (přehrávač leží nad prohlížečem), Zpět zavře. Popisek a „3 / 12" se po 4 s
  schovají, u krajů šipky naznačují, že je kam jít. Fotka se ukáže hned ve variantě z bubliny
  (bývá stažená) a vymění se za plnou (`fullFileId`, dekódovaná na 1080 px), až dorazí.
- **Vrstvy v `TvNavigation`: chat → prohlížeč → přehrávač.** Zpět zavírá od horní (pozdější
  `BackHandler` má přednost). Fokus si po zavření bere vrstva, která zbyla: chat jen když je
  zavřené obojí (`overlayOpen`), jinak by po zavření přehrávače ukradl fokus prohlížeči.
- **Co udělá OK na zprávě, rozhoduje jedno místo** (`mediaOpenAction`): samotné video se rovnou
  přehraje (bez mezikroku přes prohlížeč), fotka nebo album otevře prohlížeč, zpráva bez média
  jen drží fokus. Platí v konverzaci, v komentářích i v detailu příspěvku.
- **Album je v konverzaci i v komentářích jedna bublina** (`albums` → `groupAlbums` z
  `:client:ui-model`, totéž seskupení jako telefon: po sobě jdoucí zprávy se stejným `mediaAlbumId`) s mřížkou 2 × 2 a „+N" na posledním náhledu. Popisek alba nese jen
  jedna zpráva, odesílatel a čas jsou z první. V detailu příspěvku je pod hlavním médiem pás
  dalších náhledů alba (jen na ukázku, prochází se v prohlížeči).
- **Šipky vlevo a vpravo na zaostřeném albu vyberou položku, OK otevře prohlížeč rovnou na
  ní** (`AlbumPick`, drží ho položka seznamu a dostává ho `mediaOpenAction` i bublina). Dřív se
  otevíral vždy na první a k desáté fotce se šlo šipkami v prohlížeči. Vybraný náhled má rámeček
  a nahoře počítadlo „5 / 6"; položka za posledním náhledem („+N") zvýrazní ten poslední.
  Na krajích šipka zůstává v albu (fokus neuteče stranou). V konverzaci i v komentářích;
  karta příspěvku ve feedu kanálu výběr nemá. Ověřeno na emulátoru s albem šesti barevných
  fotek od testovacího bota (`sendMediaGroup`): 5 / 6 a OK otevře pátou.
- **`MediaActions`** (přehrát video, otevřít prohlížeč) jde cestou od navigace ke zprávě jako
  jedna skupina, ne dva callbacky v každé funkci.
- **Přiblížení fotky v prohlížeči**: OK na fotce ji přiblíží na 2×, další OK na 3×, třetí zpátky.
  V přiblížení šipky fotku posouvají (místo přechodu na jinou), Zpět napřed přiblížení zruší
  (`BackHandler` složený po zavíracím má přednost). Vpravo nahoře „2×", šipky u krajů zmizí.
  Posun je podíl největšího možného posunu (-1..1) a **omezuje se na to, o kolik přiblížená
  fotka skutečně přesahuje plochu** (`ContentScale.Fit`: fotka 4 : 3 je užší než obrazovka) —
  s posunem počítaným z velikosti plochy fotka vyjela a odkryla černý pruh (ověřeno na emulátoru).
  Přiblížená fotka se dekóduje ve 2160 px, v 1080 px by při 3× byla rozmazaná.
- **Ověřeno 27. 11. 2026** na fotce 4 : 3 od testovacího bota: 2×, posun vpravo a dolů až na kraj
  fotky (bez černého pruhu), 3×, Zpět zpátky na celou fotku a druhé Zpět zavře prohlížeč.
- **Fotka, video a album bez bubliny, jako na telefonu** („Médium bez bubliny"
  v `konverzace-zobrazeni.md`). Bez popisku a citace leží snímek holý na ploše (`BareMedia`):
  tvar bubliny, rámeček fokusu po něm, čas na tmavé pilulce v pravém dolním rohu (délka videa
  proto jde nahoru vlevo), reakce pod snímkem na ploše, jméno odesílatele nad ním odsazené jako
  text v bublině. Dřív ležel snímek v bublině s odsazením 16 dp a vlastním zaoblením — rám, který
  nic neohraničoval.
- **S popiskem nebo citací je to JEDNA karta** (`MediaCard`): citace nahoře, snímek od kraje ke
  kraji (bez vlastního zaoblení, ořezává karta), pod ním popisek, reakce a čas. **Popisek má
  šířku snímku**: karta je `IntrinsicSize.Min` — snímek má pevnou šířku, text jen nejdelší slovo —
  jinak by se dlouhý popisek roztáhl vedle úzké fotky. Uvnitř karty není nic se
  `SubcomposeLayout`, intrinsické míry tedy jdou.
- **Ověřeno 27. 11. 2026** v chatu s Notifikátorem (fotka a video bez popisku poslané testovacím
  botem): holá fotka s časem v rohu, holé video s délkou nahoře a časem dole, rámeček fokusu po
  tvaru snímku; video a album s popiskem jako karta, popisek na šířku snímku. Citace nad snímkem
  a jméno odesílatele ve skupině na zařízení ověřené nejsou.

## Animované samolepky a emoji

- **Přehrávač je sdílený s telefonem** (`TgsSticker` v `:client:ui-components`, obal
  `TvSticker` / `TvAnimatedEmoji` v `Stickers.kt`): kreslení mimo hlavní vlákno na jednom
  vlákně, další snímek až po vykreslení předchozího, cache rozparsovaných animací. Dřív ležel
  v `shared`, na kterém televize nezávisí; přesunul se celý i s Compottie, telefonu zůstal obal
  `AnimatedSticker` podle id souboru. Poučení k přehrávači jsou v `emoji-samolepky-reakce.md`.
- **Hraje JEN zaostřená zpráva** (`isPlaying = focused`). Ostatní stojí na snímku, na kterém
  skončily (napoprvé na prvním, tedy jako náhled), a nepočítají nic: stojící smyčka po jednom
  snímku čeká. Kanál plný samolepek by na slabém procesoru drhnul a na velké obrazovce by deset
  smyček naráz jen rozptylovalo; zaostřením si člověk samolepku „pustí".
- **30 snímků za vteřinu, ne 60** (`TV_STICKER_FRAME_RATE`). Změřeno `top` na `Plume_TV`
  (debug build, 1080p @320): zaostřené animované srdce 128 dp bralo při 60 fps ~40 % jádra, při
  30 ~9 %, samolepka 180 dp ~12–16 %; bez zaostřené samolepky 0 %. Na skutečném boxu ani
  v ne-debuggable buildu změřené NENÍ.
- **Cesta k souboru přes `key(fileId) { produceState }`** (`rememberFilePath`), ze stejného
  důvodu jako `rememberFileBitmap` (past `produceState` bez vynulování).
- **Videosamolepky (WebM) a vlastní emoji v textu zůstávají statické.** WebM znamená softwarový
  dekodér VP9 a převod barev v Kotlinu na každou samolepku (na telefonu ~30 % aplikace pro pár
  samolepek), vlastních emoji bývá v textu hodně naráz (viz „Vlastní emoji").
- **Ověřeno 29. 11. 2026 na `Plume_TV`** v Notifikátorovi (samolepka HotCherry a ❤️ od
  testovacího bota): zaostřená třešeň hraje, po šipce dolů hraje srdce a třešeň stojí (série
  snímků, shodné snímky nezaostřené). Samolepka a animované emoji V BUBLINĚ (s citací nebo
  přeposláním) na zařízení ověřené nejsou.

## Vlastní emoji

- **Kreslí se statický obrázek** (`CustomEmoji.stillFileId` z `CustomEmojiRepository` v `core`:
  `.webp`, u animovaných náhled), ne animace: `.tgs` a `.webm` by na televizi chtěly přehrávač
  na každé emoji a kanál plný emoji by na slabém procesoru trhal rolování. Jednobarevné emoji
  (`tinted`) má barvu textu. Dokud se obrázek nestáhne, nebo když ho server nedá, zůstane
  náhradní emoji.
- **V textu je to vložený obsah nad PŮVODNÍM úsekem** (`rememberRichText` přidá značku
  `INLINE_CONTENT_TAG` — tutéž, jakou píše `appendInlineContent` — nad náhradní znak), obrázek
  dosadí `Text(inlineContent = rememberCustomEmojiContent(…))`. Text se nemění, takže offsety
  ostatních entit (tučné, odkazy) sedí; bez `inlineContent` zůstane náhrada. Ve skrytém spoileru
  se značka nepřidá — obrázek by ho prozradil. Platí pro bublinu, detail příspěvku a článek
  Instant View; karta ve feedu, náhledy a citace jsou holý text s náhradou.
- **Čipy reakcí a „Kdo reagoval" kreslí vlastní emoji taky** (`ReactionText`, `ReactionEmoji`),
  dřív se vynechávaly. Reakce nese jen id, ne emoji, za které stojí — náhrada je hvězdička.
- **Patička detailu příspěvku se zalomí** (`FlowRow`): s reakcemi z vlastních emoji přetekla
  řada (sloupec kolem 470 dp) a třetí reakce přišla o počet (ověřeno na emulátoru).
- **Ověřeno 28. 11. 2026** na emulátoru v kanálu Pavla Durova: reakce z vlastních emoji
  (postavička, kočka, srdce) v patičce detailu s počty, po opravě zalomené na dva řádky.
  **Vlastní emoji v textu zprávy na zařízení ověřené NENÍ** — na účtu se zpráva s nimi
  nenašla; čip reakce jde přes tentýž `rememberCustomEmojiContent` se značkou v textu.

## Reakce a odpovědi

- **Reakce jsou pod bublinou jako čipy telefonu** (sdílený `ReactionChip`: kolečko s emoji,
  počet jako odznak až od dvou, moje kroužkem a odznakem v `primary`; viz „Metadata zprávy mimo
  bublinu"). Citovaná zpráva se
  bere z načtené historie a co v ní není, dočte se jednou z TDLib (`ConversationState.quote`,
  jako na hodinkách). Vlastní emoji jsou v čipech obrázkem (viz „Vlastní emoji"); rychlé reakce
  v nabídce je dál vynechávají (dát je chce Premium a výběr na televizi neřešíme).
- **Odpověď je karta ze dvou částí, jako na telefonu**: nahoře citace v tónované ploše
  (`tertiaryContainer`; ikona uvozovek, jméno, první řádek), pod ní odpověď v barvě bubliny.
  První verze měla svislý proužek v barvě motivu — jazyk M2, který telefon dávno nahradil
  (`konverzace-zobrazeni.md`, „Odpověď je karta ze dvou částí"). Jméno odesílatele ve skupině
  je v horním dílu, ne nad kartou. Obě části mají šířku té širší (`IntrinsicSize.Max` — uvnitř
  bubliny nic se `SubcomposeLayout` není). Text citace je `onTertiaryContainer`, ne `tertiary`:
  to je jediná dvojice, kterou M3 na té ploše garantuje. V nabídce a v dialogu odpovědi je
  citace samostatná tónovaná kartička (`QuoteCard`).
- **Nabídka nad zprávou je PODRŽENÍ OK** (`combinedClickable` s `onLongClick` — dlouhý stisk
  klávesy pozná sám; v adb `input keyevent --longpress KEYCODE_DPAD_CENTER`). Krátké OK zůstává
  médiu (video, prohlížeč, zvuk). V nabídce rychlé reakce ze sady chatu (`availableReactions`,
  nejvýš 7 — víc se do řady nevejde) a „Odpovědět", jen když se smí psát (`writeAccess`).
- **Kdo reagoval: tlačítko „Reakce" v nabídce u zprávy s reakcemi** otevře `ReactorsDialog`
  (`reactionDetails` z `core`, jedna stránka od nejnovější): avatar, jméno („Vy" u vlastní)
  a emoji, vlastní emoji obrázkem jako v čipech. Řádky jsou zaostřitelné jen kvůli rolování.
  **V kanálu se tlačítko nenabízí** (`showsReactors` z `ui-model`, totéž pravidlo jako ťuknutí
  na čipy na telefonu): reakce jsou tam anonymní a server seznam nedá. Dřív se tlačítko
  neschovávalo a dialog pak řekl, že seznam není; prakticky se to ale ukázat nedalo, protože
  kanál televize otevírá jako feed (`ChatScreen` v `TvNavigation.kt`) a nabídka nad zprávou je
  jen v konverzaci a v komentářích (diskusní skupina). Konverzace s kanálem vznikne jen, když
  se nenačtou informace o chatu — pak se tlačítko nabídne (`null` = nabízí se) a dialog řekne
  obecnou větou, že seznam není. Ověřeno 9. 12. 2026: v Notifikátorovi se tlačítko ukáže až se
  zprávou s reakcí.
- **Citace zprávy bez textu říká, co to je** („Fotka", jméno souboru, „Hlasová zpráva"…,
  `summaryText` / `describeText` z `:client:ui-model`, stejný řádek jako telefon a hodinky; dřív
  vlastní `mediaLabel` se „Soubor" místo jména a „nepodporováno" u polohy, kontaktu a ankety). `description` mají jen popisné a servisní zprávy, takže citace fotky nebo alba
  v nabídce a v dialozích ukazovala „Tuhle zprávu zatím ukáže jen telefon", přestože ji
  televize ukáže (všimnuto při ověřování reakcí na albu).
- **Nabídka i odpověď jsou `Dialog`** (vlastní okno): fokus z nich šipkou neuteče na zprávy pod
  nimi, Zpět zavře dialog, ne konverzaci, a po zavření se fokus vrátí na zprávu v hlavním okně.
  **`usePlatformDefaultWidth = false`**: výchozí šířka dialogu je kolem 440 dp, takže strop
  panelu 640 dp se neuplatnil a sedmé emoji v řadě rychlých reakcí bylo uříznuté.
- **Reakce se přepne hned** (`toggleReaction`, optimisticky), potvrdí ji update interakcí;
  nepovedená se vrátí — jen u té zprávy (první verze vracela celý seznam z doby před reakcí
  a zahodila by, co mezitím přišlo). **Běží ve scope obrazovky, ne nabídky**: nabídka se po
  výběru hned zavře a s jejím `rememberCoroutineScope` by se zrušil i rozběhnutý požadavek.
- **Pole odpovědi je jednořádkové a šipka dolů ho výslovně posílá na Odeslat.** Víceřádkové
  pole si šipku dolů bralo na pohyb kurzoru a z pole se ovladačem nedalo odejít (ověřeno na
  emulátoru). Pole dostane fokus hned, takže naskočí systémová klávesnice; její „odeslat"
  zprávu rovnou pošle.
- **Zprávu jde nadiktovat**: vlevo od pole je mikrofon (`MicButton`, tentýž systémový
  `RecognizerIntent` jako v hledání, sdílený přes `rememberVoiceInput` ve `VoiceInput.kt`).
  Šipka vlevo na začátku textu z pole odejde na mikrofon. Nadiktovaný text se **připojí** za
  napsaný (u úpravy za text zprávy), ne že ho přepíše — diktuje se po větách a oprava jedné
  věty by smazala předchozí. Kurzor jde na konec a fokus zpátky do pole, takže systémová
  klávesnice rovnou odešle. Kde rozpoznávání nic neobslouží, mikrofon chybí. **Na emulátoru se
  otevřelo okénko Google v češtině s výzvou „Řekněte zprávu"; skutečné nadiktování (zvuk) se
  ověřit nedalo**, vrácení výsledku je týž kód jako v hledání.
- **Po odeslání jde fokus na novou vlastní zprávu** a seznam k ní odroluje; jinak zůstal na
  zprávě, na kterou se odpovídalo, a nová visela pod spodním okrajem. Jen po odeslání z televize
  (`ConversationState.sentCount`): zpráva poslaná z telefonu téhož účtu by jinak odrolovala
  čtení starší historie.
- **Nová zpráva je tlačítko „Napsat zprávu" POD seznamem** (`ComposeButton`), ne pole: šipka
  dolů z nejnovější zprávy na něj skočí a OK otevře tentýž dialog jako odpověď, jen bez citace.
  Pole přímo pod konverzací by na televizi otevíralo klávesnici při každém průchodu fokusu.
  Tlačítko je jen tam, kde se smí psát (kanál ho nemá); pod komentáři „Napsat komentář".
  Seznam má, když je tlačítko vidět, dole jen malou mezeru — bezpečný okraj a místo pro dock
  nese tlačítko.
- **V komentářích pod příspěvkem totéž** (vlastní `MessageInteractions`); odpověď bez citace
  jde kořeni vlákna (`ThreadConversationRepository.send`), citace kořene se v bublině nekreslí.

## Úprava a smazání vlastní zprávy

- **V nabídce nad zprávou (podržení OK) přibude „Upravit" a „Smazat"** podle toho, co dovolí
  server (`messageActions` → `canEdit`, `canDeleteForSelf` / `canDeleteForAll`). Práva se
  dočítají až při otevření nabídky (`produceState`), tlačítka proto naskočí o chvilku později
  než reakce — u cizí zprávy nenaskočí vůbec.
- **Pravidla úpravy jsou společná s telefonem** (`core/telegram/MessageEditing.kt`, test
  `MessageEditingTest`): co jde upravit (`composerEdit`: druh přílohy s popiskem, ne anketa ani
  samolepka, vlastní emoji jen tam, kde je smí poslat — `canUseCustomEmoji`), co úprava pošle
  (`editToSend`: beze změny nic, prázdný text zprávy ne, prázdný popisek ano — popisek tím
  zmizí) a kterým voláním (`saveEdit`). Televize dřív nabízela úpravu jen u neprázdného textu
  (médium bez popisku nešlo doplnit), popisek i u samolepky a vlastní emoji nepočítala.
  Odkazy se čistí od sledovacích parametrů (`UrlCleaner`) při úpravě i odeslání
  (`sendPlainText`, totéž hodinky), jako telefon ve výchozím nastavení.
- **„Odpovědět" řídí server** (`MessageActions.canReply`), jako na telefonu — ne právo psát do
  chatu.
- **Úprava je tentýž dialog jako odpověď** (`ReplyDialog(editing = …)`, `TextInputDialog`
  ve vlastním souboru), předvyplněný textem zprávy. U popisku se smí uložit prázdné pole
  (`allowEmpty`). Výsledek přijde updatem úprav, takže seznam se překreslí sám.
- **Ověřeno 9. 12. 2026 na `Plume_TV`** v chatu s testovacím botem: odeslaná zpráva
  s `?utm_source=tv&q=1` dorazila jako `?q=1`, dopsaný odkaz s `fbclid` se při úpravě uložil bez
  něj („upraveno"), uložení beze změny dialog zavřelo bez chyby; nabídka vlastní zprávy má
  Odpovědět i Upravit, zprávy od bota jen Odpovědět. Doplnění popisku k médiu ověřené není
  (v chatu není vlastní médium) — pokrývá ho test.
- **Formátování při úpravě zůstává**, přestože pole na televizi je holý text: formátování
  zprávy (`composedFormatsOf` z `core`) se jen posune podle rozdílu starého a nového textu
  (`afterEdit`, tentýž výpočet jako pole na telefonu). Tučné slovo zůstane tučné, i když se za
  něj dopíše věta. Zprávu, jejíž formátování z holého textu znovu poznat nejde (zmínka jménem,
  datum, vlastní emoji bez práva je poslat — `composedFormatsOf` vrátí `null`), televize
  upravit nenabídne (`composerEdit`): úprava by ho tiše smazala. Dřív se formátování úpravou ztrácelo.
  Ověřeno na emulátoru vlastní zprávou s tučným prvním slovem (poslanou dočasně upraveným
  buildem, televize formátování psát neumí): po dopsání „ok" zůstalo tučné.
- **Kurzor stojí na KONCI předvyplněného textu** (`TextFieldValue` s `TextRange(délka)`).
  S holým řetězcem byl na začátku a dopsat slovo znamenalo napřed dojet šipkami na konec —
  ovladačem po znaku (ověřeno na emulátoru).
- **Upravená zpráva má před časem „upraveno"**, jako na telefonu.
- **Smazání se potvrzuje dialogem** se Zrušit a tlačítky podle práv: „Smazat pro všechny"
  a „Smazat jen pro mě" (ve skupině a kanálu bývá jen jedno). **Výchozí fokus je na Zrušit**:
  dialog naskočí pod prstem hned po výběru „Smazat" v nabídce a s fokusem na smazání stačilo
  OK zmáčknuté o jednou víc — při ověřování na emulátoru tak zmizela pro všechny cizí zpráva. Album se maže celé (všechny zprávy se stejným
  `mediaAlbumId`), jinak by v bublině zůstal zbytek mřížky. Zpráva zmizí ze seznamu hned po
  úspěchu, update o smazání ji pak už nenajde.
- **Po smazání fokus nezmizí**: přejde na sousední prvek (tlačítko „Napsat zprávu" nebo
  předchozí zprávu), šipka nahoru dál vede do historie (ověřeno na emulátoru).

## Přeposlání

- **„Přeposlat" v nabídce nad zprávou** (jen s `MessageActions.canForward` — chráněný obsah ho
  zakazuje) otevře `ForwardDialog`: citace toho, co se posílá, a chaty ze seznamu, **Uložené
  zprávy první** jako na telefonu. OK na řádku zprávu rovnou přepošle; album celé
  (`ConversationState.albumIds`, společné se smazáním), id vzestupně, jak to chce TDLib.
- **Nad seznamem je hledání s mikrofonem** (`SearchField`): s dotazem se místo seznamu
  chatů ukážou nalezené (`searchChats` napřed lokálně, pak i ze serveru; 300 ms po posledním
  písmenu), Uložené zprávy jen když odpovídají. Šipka nahoru z prvního řádku jde do pole,
  šipka dolů z pole do výsledků, vlevo na začátku textu na mikrofon. Fokus při otevření zůstává
  na Uložených zprávách — pole by hned otevřelo klávesnici.
- **Víc cílů: podržení OK na řádku ho označí** a dialog přejde do výběru: OK pak řádky
  označuje a odznačuje (fajfka a plocha vybraného řádku) a pod polem hledání se objeví tlačítko
  „Přeposlat do N chatů". Rychlá cesta do jednoho chatu tak zůstala na jedno OK, výběr se
  zapíná gestem, které v dialogu jinak nic nedělalo, a věta pod nadpisem o něm říká. Výběr
  přežije hledání (chat z výsledků se přidá k vybraným ze seznamu). Posílá se po jednom;
  co se povedlo, z výběru zmizí, takže po chybě zůstanou označené jen chaty, kam zpráva
  neodešla, a tlačítko zkusí jen je. Uložené zprávy mají ve výběru vlastní klíč (`SAVED_KEY`),
  id TDLib nemusí znát.
- **Bez voleb (skrýt odesílatele, komentář).** Kam psát nejde (cizí kanál), se nefiltruje —
  telefon to dělá stejně a chyba se ukáže v dialogu.
- **Potvrzení je systémový toast** („Přeposláno do: …"): konverzace pod dialogem žádnou změnu
  neukáže, zpráva odešla jinam. Spouští se ze scope obrazovky — dialog se po úspěchu zavře.
- **Řádek během odesílání NEZAKAZOVAT** (`enabled = false`): zakázaný `ListItem` přestane být
  zaostřitelný a fokus by z dialogu utekl. Druhé OK hlídá příznak `sending`.
- **Výšku dialogu hlídá panel, ne seznam.** `DialogPanel` má strop výšky obrazovka minus
  bezpečné okraje (na TV 540 − 2 × 28 = 484 dp) a seznam v něm `weight(1f, fill = false)`:
  dostane, co zbude pod nadpisem, citací a polem hledání. Pevný strop seznamu nestačil.
  S 360 dp sahal dialog ke spodní hraně, a když přibylo pole hledání, měl panel se stropem
  280 dp 511 dp (52–1075 px v `uiautomator dump`). Snížení na 248 dp vydrželo jen
  s normálním písmem: při písmu systému 1,3 roste i nadpis, citace a pole a panel měl 493 dp.
  Totéž platí pro dialog „Kdo reagoval“.
- **Uložené zprávy TDLib nemusí znát**, dokud se neotevřou: bez id se nejdřív zavolá
  `openSavedMessages()`.
- **Přeposlaná zpráva má nad obsahem „Přeposláno od …"** (ikona a jméno z `forwardOrigin`, bez
  jména „Přeposlaná zpráva"). Přeposlaná fotka nebo video bez popisku jde do karty místo
  holého média — na holé fotce by štítek nebyl čitelný.
- Ověřeno na emulátoru: testovací zpráva z chatu s botem přeposlaná do Uložených zpráv, toast
  i štítek „Přeposláno od Notifikator" v cíli. **Víc cílů 28. 11. 2026**: podržení OK na
  Uložených zprávách (fajfka, „Přeposlat do 1 chatu"), hledání „Notifik", OK na výsledku
  přidá druhý („do 2 chatů"), tlačítko: toast „Přeposláno do 2 chatů", zpráva v obou chatech.
- **Přeposlání do otevřeného chatu se pod dialogem neukáže samo**: nová zpráva přibude pod
  zaostřenou a seznam ji drží pod okrajem, stejně jako příchozí zprávu při čtení (fokus se
  nepřesouvá). Po šipce dolů nebo novém otevření je vidět.

## Hlasovky a hudba

- **Hudba se chová jako na telefonu, logika je společná** (`TvAudioPlayer`): sousední skladby
  z CELÉHO chatu (`musicNeighbors`, dřív jen z načtené historie a fronta končila na jejím okraji),
  hlášení poslechu `listenToAudio` (`ListeningTracker` z `core`, dřív žádné) a pamatovaná pozice
  dlouhé nahrávky od 10 minut (`audioStart` z `core`, `recordAudio` z `:client:video` nad
  `TvVideoPositions`, dřív žádná). Seznam pozic je tentýž jako u videa a synchronizuje se
  s telefonem. Ověřeno na emulátoru 2026-12-08 (testovací účet, skladby a jedenáctiminutový
  „podcast" od bota): pozice 2:18 v `video_positions`, po přepnutí `Poslech skladby …: 18 s`
  v logu, `MEDIA_NEXT` ze skladby 3 pustil podcast od 2:18.
- **Po dohrání skladby, za kterou ve frontě nic není, se televize zeptá na další z chatu**
  (`musicAfter` z `core`, test `MusicNextTest`; `advanceAfterFinished` v `TvAudioPlayer`),
  jako telefon (`MusicQueue.skipToNext`). Sousedé se dohledávají až po spuštění skladby a dřív
  televize frontu po dohrání prostě ukončila — krátká skladba, která dohrála dřív, než sousedé
  dorazili, zastavila hudbu, i když v chatu další byla. Ověřeno 9. 12. 2026 na `Plume_TV` třemi
  17s skladbami od testovacího bota: hrály 1 → 2 → 3 a po poslední hudba skončila. Samotný
  případ „sousedé ještě nedorazili" na emulátoru vyvolat nejde (dotaz je rychlejší než
  skladba), pokrývá ho test.

- **Jeden přehrávač zvuku pro celou aplikaci** (`TvAudioPlayer`, žije v `TvNavigation` a dává se
  dál přes `LocalAudioPlayer`): hraje dál při přechodu mezi chaty a seznamem, dva zvuky se
  nepřou. OK na bublině hlasovky nebo skladby ji pustí, na právě hrající ji pozastaví. Po
  dohrání hraje další stejného druhu z konverzace (hlasovky a hudba se nemíchají).
- **Skladba hraje za běhu stahování** (`StreamingSource` + `PartialFileDataSource` z `core`,
  stejně jako video). Dřív se čekalo na celý soubor: hodinový mix nebo audiokniha mají desítky
  MB a na pomalejší síti to byly minuty ticha. Přetočení za stažený úsek přesune stahování tam
  (`requestFrom` → `downloadFrom`). **Hlasovka se stáhne celá**, pak hraje — má desítky kB
  a stáhne se dřív, než by se stream rozběhl. Dokud se čeká na první data, ukazuje tlačítko
  `LoadingIndicator`.
- **Opuštěná skladba se přestane stahovat** (`abandonDownload` při výběru jiné položky
  a `stop`): odběr `files.file` stahování spustil a sám ho nezruší. Se streamováním by se
  hodinová skladba přeskočená po minutě stahovala dál celá. Rozstahovaná část zůstane v `temp/`
  do úklidu mezipaměti.
- **Ověřeno 28. 11. 2026** na emulátoru se skladbami od testovacího bota (20 min / 19 MB
  a 25 min / 36 MB, MP3): druhá hrála po ~11 s se staženými 8,8 MB z 36 („Stahování souboru …
  se přesouvá na 0" v logu = čte zdroj streamu), šedesát šipek vpravo na 10:52 přesunulo
  stahování na 15,6 MB a skladba hrála dál, přepnutí na jinou skladbu „Ruším stahování"
  a soubor v `temp/` přestal růst. **První soubor čekal na začátek stahování přes minutu**
  — to je TDLib (nejspíš první spojení na datové centrum souboru), ne přehrávač: druhý soubor
  od téhož bota začal za 11 s.
- **`MediaSession` dostává `ForwardingPlayer`, ne ExoPlayer přímo.** Fronta je v aplikaci
  a ExoPlayer má vždy jen jednu položku, takže session „další" a „předchozí" nenabídla —
  pauza z ovladače šla, další ne (ověřeno na emulátoru). Obal příkazy nabízí a posílá do fronty.
  „Předchozí" po třech vteřinách přehrávání vrací na začátek položky, jako všude.
- **Položka, která nejde stáhnout ani přehrát, se přeskočí** (`skipUnplayable`), na konci fronty
  přehrávání skončí; jinak zůstala v docku s tlačítkem, které nic nedělalo.
- **Příchozí hlasovka se po spuštění nahlásí jako poslechnutá** (`openContent`), tečka
  „nepřehráno" v bublině zmizí.
- **Dock dole uprostřed** (`AudioDock`): co hraje, průběh, čas a že je ve frontě další. Není
  zaostřitelný — ovládá se tlačítky médií a OK na bublině; další cíl fokusu by na televizi
  jen překážel. Seznamy mají, dokud je dock vidět, spodní odsazení navíc (`audioDockInset`),
  jinak by zakryl poslední řádky. Při videu se dock schová a hudbu pozastaví fokus zvuku;
  po pauze nebo konci videa se rozehraje sama (viz „Fokus zvuku videa").
- **Přetáčení: šipky vlevo a vpravo na zaostřené hrající bublině** (`TvAudioPlayer.seekBy`),
  hlasovka o 5 s, skladba o 10 s; pod obsahem bubliny je pak nápověda „◀ ▶ přetáčení".
  Jinde šipka do strany v konverzaci nic nedělá (zprávy jsou pod sebou), takže ji nikomu
  nebere. Tlačítka přetáčení na ovladači (`MEDIA_REWIND` / `MEDIA_FAST_FORWARD`) jdou přes
  `MediaSession` o 10 s (`setSeekBack/ForwardIncrementMs`). **Dopředu nejvýš vteřinu před
  konec**: skok na samý konec položku dohrál a pustil další z fronty, opakované šipky vpravo
  by tak nečekaně přeskakovaly na další hlasovky. Ověřeno na emulátoru se skladbou poslanou
  testovacím botem (0:02 → 0:33 → 0:24, strop 0:59, `MEDIA_REWIND` −20 s).
- **Délku skladby nemusí odesílatel uvést** (bot bez `duration` → 0): bublina pak délku ukáže
  až z přehrávače a do té doby žádnou, ne „0:00".

## Přepis hlasovek a koleček

- **„Přepsat do textu" je v nabídce podržením OK** u hlasovky a kolečka (`TranscriptAction`
  v `MessageActionsDialog`), přepis se ukáže pod záznamem: v bublině hlasovky, u kolečka v kartě
  v barvě bubliny pod ním (jako na telefonu). Druhé podržení nabídne „Skrýt přepis".
- **Přepisuje server (`recognizeSpeech`), pravidla jsou z `core`** (`transcribeOffer`,
  `SpeechTranscript`): s Premium vždycky, bez něj podle zkušebních přepisů. Výsledek nepřijde
  z volání, ale úpravou obsahu zprávy (`editedMessages`, televize je už aplikuje): napřed
  rozpracovaný text kurzívou, pak hotový, nebo chyba. Kde server odmítne (došlé přepisy, moc
  dlouhý záznam, bez Premium), zůstane tlačítko a pod záznamem věta proč — telefon to dělá
  stejně. **Přepis v zařízení televize nemá** (Gemma ani systémový rozpoznávač na ní nejsou).
- **Co je vidět, je stav obrazovky** (`Transcripts` v `MessageInteractions`), výsledek stav
  zprávy. Hotový přepis, který ve zprávě už je (přepsal ho telefon), je vidět hned; schování
  si pamatuje i ten. Znovu se server ptá, jen když přepis ve zprávě není nebo minule selhal
  obecnou chybou.
- **Ověřeno 28. 11. 2026** na emulátoru s hlasovkou od testovacího bota (`say -v Zuzana`,
  Opus): tlačítko v nabídce, po něm pod hlasovkou „Přepis do textu je v Telegramu jen
  s Premium." (účet na emulátoru Premium nemá), „Skrýt přepis" ho schová. **Skutečný přepis
  a přepis kolečka ověřené NEJSOU** — chtějí účet s Premium.

## Kolečka (video zprávy)

- **Kulatý náhled bez bubliny** (`VideoNoteBubble`, 300 dp), délka dole v kruhu, čas pod ním.
  Dřív televize kolečka neznala a ukázala jen popis zprávy.
- **OK ho přehraje na místě, v kruhu, se zvukem**; OK na hrajícím ho zastaví. Kolem kruhu
  prstenec průběhu, místo délky uběhlý čas. Hraje nejvýš jedno v celé aplikaci
  (`VideoNotePlayback` přes `LocalVideoNotes`, akce `MediaActions.toggleVideoNote`).
- **Přehrávač žije v bublině**: odjede-li bublina ze seznamu nebo se odejde z chatu, kolečko
  skončí s ní (ExoPlayer se uvolní v `onDispose`). Přes celou obrazovku by se čtvercové video
  384 px jen roztáhlo.
- **Obraz jde do `TextureView`, ne `SurfaceView`** (to bere `PlayerView`): `SurfaceView` je
  samostatná vrstva okna a oříznutí do kruhu by ignoroval.
- **Náhled zůstává nad obrazem až do prvního snímku** (`onRenderedFirstFrame`), jinak kruh
  při spuštění probliknul prázdnou plochou.
- **Soubor se stáhne celý, pak hraje** (jednotky MB, nejvýš minuta), jako hlasovka. Fokus
  zvuku řeší ExoPlayer: hrající hlasovka nebo hudba se pozastaví. Příchozí nezhlédnuté kolečko
  se po spuštění nahlásí jako zhlédnuté (`openContent`).
- Ověřeno na emulátoru s kolečkem poslaným testovacím botem (`sendVideoNote`, 384×384, 10 s):
  náhled, přehrání v kruhu s prstencem, návrat na náhled po dohrání, zastavení OK.
- **Citace a „Přeposláno od …" stojí nad kruhem** (`NoteHeader`). Kolečko do bubliny nejde,
  takže je dřív ztratilo — přestože právě kvůli nim z něj telefon dělá kartu. Ověřeno
  4. 12. 2026 na přeposlaném kolečku od testovacího bota.

## Kanály: feed a komentáře

- **Kanál se otevírá jako feed příspěvků** (`ChannelFeedScreen`), ostatní chaty jako konverzace.
  O druhu rozhoduje `ChatInfo.isChannel` (`ChatScreen` v `TvNavigation.kt`), než se cokoli
  nakreslí. Karty jsou podle návodů Google obsah k vizuálnímu procházení — u kanálu, kde se
  čtou příspěvky, sedí líp než bubliny. Nejnovější nahoře, starší se dočítají ke konci.
- **Dočítání hlídá i počet načtených ZPRÁV, ne jen viditelný index** (`LoadNearEdges`
  z `:client:ui-components`, sdílené s telefonem a hodinkami; na televizi přes
  `LoadHistoryNearEdges` v `ConversationState.kt`, i pro konverzaci a komentáře). Feed nemá kartu za každou zprávu: servisní
  zprávy vynechá a album složí do jedné karty. Dočítání se dřív spouštělo jen změnou poslední
  viditelné karty, takže stránka (40 zpráv), ze které nevznikla jediná nová karta, feed natrvalo
  usekla — fokus stál na poslední kartě, dál šipkou nešel a nic dalšího se nepřečetlo. Hlásil to
  uživatel u jediného kanálu (na telefonu starší příspěvky viděl, telefon servisní zprávy kreslí).
  Nepovedené čtení počet zpráv nezmění, takže se neopakuje dokola.
- **Vlastní doručená zpráva má `sendState = Sent`, ne `null`** (`null` mají jen cizí). `LiveConversation.loadOlder`
  (televize i hodinky) dočítal od nejstarší zprávy s `null`, aby nečetl od dočasného id odesílané
  zprávy. Ve vlastním kanálu (i v Uložených) byla celá první stránka vlastní, zprávu nenašel
  a vrátil se bez jediného volání: feed skončil na čtyřicátém příspěvku, v logu nic. Hlásil to
  uživatel u vlastního kanálu s videi, reprodukováno na `Plume_TV` (konec
  na 7. prosinci). Testy to nechytily, protože `testMessage(outgoing = true)` měl `sendState = null`
  — dnes má `Sent` jako převodník.
- **Feed je mřížka karet podle návodu Google pro karty** ([Cards](https://developer.android.com/design/ui/tv/guides/components/cards),
  procházeno 27. 11. 2026): tři karty 16 : 9 vedle sebe (268 dp, mezera 20 dp — přesně šířka
  v bezpečných okrajích, 3 × 268 + 2 × 20 = 844 dp), zaostřená se zvětší o výchozích 10 %
  a dostane rámeček (`Card` z tv-material), stejně jako Rozkoukaná videa. Pod obrazem první řádek
  textu (nejvýš dva řádky) a datum, zhlédnutí („2,1 tis." — `compactCountText`, přesunuté kvůli
  tomu ze `shared` do `core`) a komentáře; reakce a zbytek textu jsou až v detailu. Dřív byl
  každý příspěvek karta přes celou šířku se 4–5 řádky textu: na obrazovku se vešly dva, a návod
  u karet pod sebou dlouhé popisy výslovně nedoporučuje. Teď je jich vidět šest.
- **Obraz karty**: fotka, náhled videa s délkou (nebo zhlédnutou částí), u alba „+N"; příspěvek
  bez média vezme obrázek náhledu odkazu (ne profilovku cíle odkazu na Telegram, `roundPhoto`).
  **Textový příspěvek má místo obrazu plošku s prvním řádkem** (`titleLarge`), který se zalomí,
  kolik se vejde; kanál jako Pavel Durov je skoro celý textový a prázdné šedé karty by se od
  sebe nedaly rozeznat. Zaostřená ploška zesvětlí na `inverseSurface` jako řádky jinde.
- **Karta nemá pevnou výšku.** Obraz je dán šířkou (dp), popisek pod ním roste s písmem systému
  a řada mřížky se natáhne podle nejvyšší karty. Dřív pevných 200 dp s textem v sp při větším
  písmu obsah ořízlo — návod k přístupnosti TV říká sp nepoužívat v nepružných komponentách.
  **Text v plošce 16 : 9 je omezený výškou a výpustku dostane sám**: Compose u
  `TextOverflow.Ellipsis` bez `maxLines` spočte řádky, které se do výšky vejdou. Ověřeno
  s `font_scale 1.3`: „…username on Teleg…" místo useknutého řádku.
- **Zaostřená karta musí do obrazu posunout celou BUŇKU, ne jen sebe** (`BringIntoViewRequester`
  na sloupci karty s popiskem, obdélník rozšířený o mezeru nahoře a bezpečný okraj dole).
  Fokus si řekne jen o zaostřitelnou kartu a mřížka bere oblast odsazení obsahu za viditelnou:
  karta ve druhé řadě stála u spodní hrany a popisek pod ní nebyl vidět vůbec.
- **Po zavření přehrávače se buňka dorovná, až se mřížka usadí** (`revealItem`). Fokus padne
  napřed na první kartu a mřížka se k ní rozjede; vrácený fokus pak kartu s videem zaostří, ale
  neodroluje (zaostřená plocha je v obraze aspoň zčásti) — karta zůstala napůl pod okrajem.
  Zjištěno logem `firstVisibleItemScrollOffset`: 115 → 0 hned po zavření.
- **Karta s videem: OK ho pustí rovnou, podržení OK otevře detail** s textem a komentáři
  (`playableVideo` v `ChannelFeedScreen`, `onLongClick` karty). Po videu hrají další videa
  pořadu jako z detailu (kanál jako pořad, směr podle místa startu) a po zavření přehrávače jde fokus na kartu
  posledního přehraného (viz „Kanál jako pořad").
  Zaostřená karta s videem to napoví v hlavičce vpravo („OK: přehrát · podržet: příspěvek
  a komentáře", `ChatHeader(trailing)`) — na kartu do třetiny šířky se věta nevejde a měnila by
  výšku řady. Jen u příspěvku, který je jedno video (album a fotka otevírají detail). Ověřeno
  27. 11. 2026 na videu v kanálu Pavla Durova: přehrání z karty, Zpět s fokusem na kartě.
- **Album je jeden příspěvek** (`ChannelPost` a `channelPosts` v `:client:ui-model` nad `groupAlbums`: po sobě
  jdoucí zprávy se stejným `mediaAlbumId`). Popisek nese jen jedna ze zpráv alba a počty (zhlédnutí, komentáře) jen ta,
  ke které server přivázal diskusi — hledají se proto napříč albem (`statsMessage`).
- **Detail příspěvku** (`PostDetail`): vlevo médium a celý text, vpravo komentáře. Text se roluje
  šipkami nahoru a dolů, dokud je kam (vlastní `onPreviewKeyEvent` nad `verticalScroll` —
  zaostřitelná je celá plocha, ne jednotlivé odstavce). U videa OK přehraje. Detail kartu
  NAHRADÍ, neleží nad ní: fokus by šipkou utekl na karty pod detailem. Pozice feedu a karta,
  na kterou se vrátí fokus, proto žijí nad oběma.
- **Komentáře jsou vlákno v diskusní skupině**: `commentThread` (`getMessageThread`) řekne
  skupinu a kořen, historii a živé zprávy dá `ThreadConversationRepository` z `core` (tentýž
  obal jako na telefonu; `rememberConversationState(threadRootId = …)`). Kořen vlákna (kopie
  příspěvku ve skupině) se mezi komentáři vynechává, je vlevo. Počet komentářů se živě
  aktualizuje (ověřeno: 64 → 67 během testu). Kanál bez diskuse (`postStats.comments == null`)
  ukáže větu, že komentáře nemá.
- **Příspěvek nese, co bublina konverzace** (`ChannelPostParts.kt` nad díly z `MessageParts.kt`).
  Feed měl vlastní kresbu a sdílená pravidla zpráv nebral: přeposlaný příspěvek vypadal jako
  vlastní kanálu a hlasovka, soubor, anketa nebo poloha s popiskem zmizely beze stopy (pravidlo
  fáze 9 „každá zpráva se nějak ukáže" platilo jen v konverzaci). Teď:
  - **karta**: pod obrazem „Přeposláno od …" / „přes @bot", u textu v plošce řádek s přílohou
    (sponka a popis přílohy); příspěvek bez textu dostane do plošky popis obsahu („Hlasová
    zpráva", „Video zpráva", „Anketa: …") — dřív zůstala karta souboru nebo kolečka prázdná,
  - **detail**: nahoře citace (příspěvek jako odpověď, `state.quote`) a značky původu, pod
    médiem přílohy stejnými díly jako bublina (`messageAttachment`: hlasovka, skladba, řádek
    polohy, kontaktu a hovoru, „… · ukáže jen telefon"), kolečko jako kruh. OK je pustí
    (`mediaOpenAction` nad první zprávou příspěvku); dřív OK na kolečku spustilo přehrávání,
    které nebylo kde vidět.
  - **Kolečko v detailu nese hlavičku i fokus detailu** (`VideoNoteBubble(header = false,
    focused = false)`): jinak byl „Přeposláno od …" dvakrát a kolem kruhu druhý prstenec.
  - Ověřeno 4. 12. 2026 na `Plume_TV_Play` dočasným háčkem, který otevřel chat s Notifikátorem
    jako feed (necommitovaný): přeposlaný text, hlasovka a kolečko, soubor s popiskem, anketa,
    poloha a odpověď od testovacího bota; detail s citací, přehrání hlasovky i kolečka z detailu.
    Skutečný kanál s přeposlanými příspěvky ověřený NENÍ (testovací kanál nemá zapsané id).
- **Vstup do komentářů padá na nejnovější** (`focusRestorer` s nejnovějším komentářem jako
  zálohou, příště naposledy zaostřený). Bez toho šipka z textu vybrala komentář podle polohy
  — kterýkoli, který zrovna ležel naproti.

## Reklamy v přehrávači

Video z kanálu má na televizi reklamy jako na telefonu (`VideoFeature.Ads`): pořadí, časy,
zhlédnutí a kliknutí jsou společné `VideoAdRotation` z `:client:video` (viz „Reklamy ve videu"
v `docs/poznatky/prohlizec-medii.md`), televize jen kreslí (`VideoAds.kt`).

- **Plán patří sledování, ne videu**: `TvVideoPlayback.ads` vzniká v `play()` (sledování
  zvenčí) a končí v `close()`; další video z fronty téhož kanálu reklamy nezačíná znovu.
- **Čas běží jen při přehrávání přes celou obrazovku** — ve zmenšeném okně, při pauze a během
  odpočtu dalšího videa stojí. Řada akcí a dialog reklamy ji drží, jinak by po maximu zmizela
  i s tlačítkem, na které uživatel míří.
- **Karta vpravo nahoře, akce v řadě akcí** (šipka dolů): Otevřít reklamu, Zavřít reklamu (až
  po minimu) a Informace o sponzorovi. Karta fokus nebere — přehrávač má jediný cíl fokusu.
  Když je reklama vidět, je v řadě první a fokus dostane „Otevřít reklamu".
- **Odkaz jako QR kód** (`QrCard` z `:client:ui-components`): televize odkazy otevírat neumí;
  „Otevřít" nahlásí kliknutí a ukáže kód s adresou pro telefon.
- **Nahlášení chybí**, televize nemá průvodce nahlášením nikde (roadmap).
- Ověřeno 12. 12. 2026 na `Google_TV_1080p_API_36` s dočasně podstrčenou reklamou
  (necommitovanou): karta po 3 s přehrávání, řada s fokusem na reklamě, QR kód, informace
  o sponzorovi, zavření po minimu. Skutečná reklama od serveru ani fotka inzerenta ověřené nejsou.

## Živé změny: kotva seznamu podle klíče

Nalezeno při focení snímků do Play 28. 11. 2026 a opravené: nové zprávy se v otevřené konverzaci
neukázaly a chaty s novou příchozí zprávou „zmizely" ze seznamu. **Chyba byla ve vrstvě TV, ne
v `core`** — repository updaty doručovala správně (řádek chatu měl novou zprávu, po znovuotevření
byla zpráva na místě), telefon tím netrpí.

- **`LazyColumn` drží první viditelnou položku PODLE KLÍČE.** Přibude-li položka před ní, seznam
  stojí a nová položka skončí mimo obraz. V seznamu chatů chat s novou zprávou přeskočil na první
  místo NAD horní okraj (šipka nahoru ho ukázala, takže nezmizel), v obrácené konverzaci (index 0
  dole) vznikla nová zpráva POD spodním okrajem. Vlastní odeslaná zpráva v seznamu chatů chybu
  neukázala, protože po návratu z konverzace se seznam posouvá na otevřený chat.
- **Oprava: byl-li vidět začátek, seznam k němu dojede** (`shownTopChat` v `ChatList`,
  `shownNewestKey` v `MessageList`). Kdo čte starší historii nebo je v seznamu níž, toho nová
  položka neodroluje — ověřeno, snímek před zprávou a po ní byl shodný.
- **Na „byl vidět začátek" se nehodí `visibleItemsInfo`**: počítá i položku, která zasahuje do
  odsazení seznamu (`contentPadding`), takže „první viditelná" byla už ta nová a podmínka
  nesepnula. Rozhoduje `firstVisibleItemIndex` po jednom snímku (`withFrameNanos`): dosavadní
  první položka drží místo, jen má o jedno vyšší index.
- **Konec byl vidět i s posunem do spodního odsazení.** Zprávu vyšší než seznam fokus dorovná ke
  hraně seznamu, ne k odsazení: nejnovější zpráva pak měla `firstVisibleItemScrollOffset` 16 px
  (právě `contentPadding` dole, `viewportStartOffset` −16) a podmínka „posun nula" nesepnula —
  nová zpráva pod vysokou (odkaz s náhledem, přeposlaná zpráva s hlavičkou) zůstala schovaná
  a šipka dolů k ní došla až po odrolování vysoké zprávy (nalezeno 9. 12. 2026, „znovu rozbité"
  v roadmapě). Podmínka proto pouští posun do `-viewportStartOffset`. Kdo čte horní část vysoké
  zprávy, má posun větší a nová zpráva ho neodroluje.
- **Zaostřený chat, který přeskládání odneslo z obrazu, se do něj vrátí** — fokus je na televizi
  jediný kurzor a jinak by zůstal mimo obrazovku.
- **TDLib po potvrzení odeslané zprávě ZMĚNÍ id.** S klíčem položky podle id zmizela položka
  s fokusem a vznikla nová: fokus odskočil na starší zprávu a zůstal jen předěl „Dnes". Klíč je
  proto dočasné id i po potvrzení (`ConversationState.itemKeys`, totéž jako na telefonu).
- **Dva posuny naráz se přeruší.** Posun po odeslání (`sentCount`) a dojetí na novou zprávu jedou
  ke stejnému konci; druhý přerušil první a fokus vyžádaný potom zprávu dorovnal jen k hraně
  seznamu, do odsazení — prstenec fokusu byl dole useknutý. Dojetí proto stojí, když seznam už
  roluje (`isScrollInProgress`).
- **Náhled vpravo má klíč i podle poslední zprávy** (`rememberChatPreview(chatId, lastMessageId)`)
  a u téhož chatu se čte bez prodlevy 300 ms. Dřív byl klíčem jen chat a náhled dostával chat
  z doby zaostření, takže zůstal u staré zprávy, zatímco řádek ukazoval novou.
- **„Šipka dolů po reakci nedojela na poslední zprávu"** se po opravě nevyvolala (reakce na
  předposlední i poslední zprávu, šipka dolů na poslední). Nejspíš šlo o tutéž zprávu schovanou
  pod okrajem.
- **Ověřeno 28. 11. 2026 na `Plume_TV_Play`** (testovací účet): zprávy od Notifikátora přes Bot
  API do jeho chatu a do skupiny triáže při fokusu níž v seznamu, náhled zaostřeného chatu,
  příchozí zpráva v otevřené konverzaci, dvě vlastní zprávy z dialogu psaní (fokus na nové
  i po potvrzení serverem), reakce a šipka dolů, nová zpráva při čtení starší historie.
  Zpráva pod zaostřenou vyšší, než je seznam, ověřena 9. 12. 2026 (dřív zůstala schovaná, po
  opravě se ukáže hned; čtení starší historie dál stojí, snímek před a po shodný).

## Past: `produceState` hodnotu při změně klíče nevynuluje

Stav uvnitř `produceState` je `remember` BEZ klíčů; klíče jen znovu spustí producenta. Kdo
čte obrázek podle `fileId` a hlídá `if (value == null)`, ukáže po změně klíče pořád ten první:
náhled chatu i pozadí tak měly fotku prvního zaostřeného chatu u všech dalších. Producent musí
hodnotu zahodit (dnes `rememberFileBitmap` z `:client:ui-components` přes `key(fileId)`,
společně s hodinkami — `docs/poznatky/sdilene-ui.md`).

## Lint

`./gradlew :client:tvApp:lintDebug` prochází bez chyb (od 28. 11. 2026; předtím 29 chyb, které
nikdo neviděl — lint televize CI na PR nespouští).

- **Media3 „UnstableApi“ chce `@OptIn(UnstableApi::class)`** (`androidx.annotation.OptIn`, jako
  telefon): `ForwardingPlayer`, `PlayerView` s `resizeMode` / barvou závěrky, vlastní
  `DataSource` a `ProgressiveMediaSource`. Bez anotace hlásí lint `UnsafeOptInUsageError` jako
  chybu. Při bumpu media3 se tahle API můžou změnit — to je smysl té značky.
- **`@OptIn` u vlastnosti nepokryje tělo anonymního objektu.** `private val x = object :
  ForwardingPlayer(...) { override … }` hlásil chybu u každého `override` dál; pomohla pojmenovaná
  `inner class` s anotací (`QueueSessionPlayer` v `AudioPlayer.kt`).
- **Konfigurace z `LocalConfiguration`, ne z `LocalContext.current.resources`** (jazyk hlasového
  zadání): čtení přes kontext se po změně konfigurace nesloží znovu.
- **`StateFlow.value` v kompozici je chyba** (`PrimaryAccountScope`): výchozí účet se čte
  `collectAsState()` a obsah má `key(account.slot)` jako `DefaultAccountScope` na telefonu.
  Hodinky měly totéž `.value` ve `WearApp.kt`, opravené spolu s jejich lintem
  (`docs/poznatky/wear-os.md`, „Lint").

## Vydání

Do Play z téhož tagu jako telefon a hodinky, track `tv:internal`, za repo proměnnou
`TV_RELEASE` — postup, banner do obchodu, snímky a ověření release buildu jsou v
`docs/poznatky/release.md`, „Televize (Android TV)".

## Ověření

- **Hledání ověřeno 27. 11. 2026**: záložka s lupou, pole se systémovou klávesnicí, dotaz
  „Notifikator" psaný po částech → Chaty (vlastní Notifikátor) a Globální výsledky, šipka dolů
  na výsledek a náhled vpravo, otevření chatu a Zpět s fokusem na výsledku; „TV" → Zprávy
  s časy; šipka vlevo z pole na mikrofon; mikrofon i `input keyevent KEYCODE_SEARCH` otevřou
  okénko Googlu s výzvou „Co hledáte?" česky. Skutečný hlas a text vrácený rozpoznáváním ověřené
  nejsou (emulátor mikrofon nemá připojený).
- **Příběhy ověřeny 27. 11. 2026 jen částečně**: účet v tu chvíli neměl žádné aktivní příběhy
  (řada se správně neukázala) a příběhy lidí se na skutečném účtu otevírat nesmí (autor vidí,
  kdo je zhlédl). Dočasným ladicím háčkem (odstraněným): řada s kanálem Pavla Durova a dvěma
  vymyšlenými autory — nadpis, lemy (částečně zhlédnutý, zhlédnutý, nezhlédnutý), fokus,
  návrat fokusu na avatar po zavření; prohlížeč nad pěti příběhy z profilu téhož kanálu —
  video i fotka, dílky průběhu, autor a datum, popisek, pauza, šipkou dál, Zpět. Přechod mezi
  autory (nahoru a dolů, dohrání posledního příběhu autora) na zařízení ověřený NENÍ.
- **Rozkoukaná videa ověřena 27. 11. 2026** s tříminutovým videem od Notifikátora: po startu
  synchronizace stáhla pozice z telefonu (záložka s videem rozkoukaným na Foldu, „0:26 /
  1:02:08"), přehrání 28 s → proužek a „0:27 / 3:00" v bublině, znovu otevřené „Pokračuje od
  0:27", OK → od začátku, posun a zavření → nahráno do úložiště (log `TvPositionSync`), karta
  v záložce, přehrání z karty od 1:23 a fokus zpátky na kartě, podržení → Odebrat (zmizí
  i z úložiště, videa z telefonu zůstala). Že se pozice z televize ukáže na telefonu, ověřené
  není (telefon v tu chvíli neběžel); formát i sloučení jsou tytéž funkce z `core`.
- **Nová zpráva ověřena 27. 11. 2026** v chatu s Notifikátorem: šipka dolů na tlačítko,
  dialog „Nová zpráva", odeslání, fokus na nové zprávě. Pod komentáři jen přeloženo.
- **Reakce a odpovědi ověřeny 27. 11. 2026** v chatu s Notifikátorem: podržení OK, reakce 👍
  (čip hned), odpověď přes systémovou klávesnici, citace v odeslané bublině, fokus na nové
  zprávě. V komentářích pod veřejným příspěvkem jen přeloženo (reakce i komentář by byly vidět
  všem odběratelům).
- **Hlasovky a hudba ověřeny 27. 11. 2026** (hlasovka a dvě skladby od Notifikátora): vlna
  s průběhem, dock, hraní dál po odchodu do seznamu, pauza a „další" z ovladače
  (`input keyevent KEYCODE_MEDIA_PLAY_PAUSE` / `KEYCODE_MEDIA_NEXT`), stav v `dumpsys media_session`.
- **Fotky a alba ověřeny 27. 11. 2026**: album (tři fotky a video, poslané Notifikátorem do jeho
  chatu) jako bublina s mřížkou, prohlížeč od první fotky alba, šipkami na video, přehrání, Zpět
  do prohlížeče a do konverzace s fokusem na albu. Pás alba v detailu příspěvku je jen přeložený
  (odebírané kanály s alby v testu nebyly).
- **Mřížka karet ověřena 27. 11. 2026 večer** (Pavel Durov, Short Drama): textové plošky,
  fotky s popisky a počty komentářů, šipky mezi řadami s celou buňkou v obraze, nápověda
  u videa, přehrání z karty a návrat, detail s komentáři a návrat, dočítání starších příspěvků,
  `font_scale 1.3` (a zpět 1.0).
- **Feed kanálu ověřen 27. 11. 2026** na veřejných kanálech, které účet odebírá a měl
  přečtené (Pavel Durov bez komentářů, Short Drama s komentáři a reakcemi): karty, detail,
  rolování textu, vstup do komentářů, zpět s fokusem na kartě. Kanál se otevře i intentem
  (`--el eu.tintera.plume.tv.CHAT_ID -1001006503122` je kanál Pavla Durova).

- **Emulátor `Plume_TV`**: obraz telefonu (`android-34`, `google_apis_playstore`) s displejem
  televize — 1920 × 1080, hustota 320 (tedy 960 × 540 dp jako televize 1080p), `hw.dPad=yes`,
  `hw.screen=no-touch`, naležato. Televizní obraz systému v SDK není (a `sdkmanager` taky ne);
  aplikaci to nevadí, `uses-feature` instalace přes `adb` nehlídá, filtruje jen Play. Televizní
  launcher a banner se na něm ověřit nedají. Šipky a Enter z klávesnice Macu jdou jako D-pad,
  z příkazové řádky `adb shell input keyevent KEYCODE_DPAD_DOWN` / `KEYCODE_DPAD_CENTER` / `KEYCODE_BACK`.
- **Ověřeno 27. 11. 2026** (česky): QR přihlášení, seznam chatů s avatary a časy, rozbalení
  lišty šipkou vlevo, přepnutí složky (fokus na první chat), ztlumený odznak, konverzace kanálu
  s předělem „Dnes", posun po zprávách šipkou, zpět s fokusem na otevřeném chatu. Heslo
  dvoufázového ověření a fotky v bublině na emulátoru vyvolané nejsou (účet heslo nemá, otevřený
  kanál fotky neměl); skutečná televize ověřená není.
- **Ověřeno 27. 11. 2026 odpoledne** (česky): záložky složek s počty, přepnutí složky
  zaostřením záložky (fokus zůstane v záložkách, náhled se vynuluje), náhled zaostřeného chatu
  s pozadím z posledního média a živým „píše…", přehrání 40s videa (poslané Notifikátorem do
  jeho chatu) za běhu stahování, skok o 10 s, pauza, schování ovládání, `MediaSession`, zpět
  s fokusem na zprávě s videem. Otevření chatu intentem:
  `am start -n eu.tintera.plume/eu.tintera.plume.tv.MainActivity --el eu.tintera.plume.tv.CHAT_ID 8875105705`
  (Notifikátor) — do testovacího chatu se neťuká přes seznam, ten se mezi snímkem a stiskem
  přeskládá.

## Samolepka, poloha, kontakt a hovor

- **Televize je kreslí sama**, dřív dostaly jen řádek „… · ukáže jen telefon" (fáze 9
  v `sdilene-ui.md`). Samolepka bez bubliny (`TvLayout.Sticker`, 180 dp, prstenec fokusu po
  zaobleném čtverci), v bublině menší (140 dp), když si bublinu vynutila citace nebo přeposlání.
  Poloha, kontakt a hovor jsou řádek s ikonou v bublině (`TvAttachmentRow`, `AttachmentRow`):
  poloha s názvem místa a adresou (bez adresy souřadnice s tečkou), kontakt s avatarem, jménem
  a číslem, hovor s ikonou podle výsledku (zmeškaný a odmítnutý v chybové barvě) a délkou.
  Ikona je `CallOutcome.icon` z core, totéž co bublina a historie hovorů na telefonu a hodinky:
  zrušený odchozí má zalomenou šipku ven, dřív ho televize i hodinky kreslily jako obyčejný
  odchozí. Ověřeno 9. 12. 2026 na `Plume_TV_Play` v chatu s Pixel 7 Pro (zrušený, příchozí,
  odchozí a odmítnutý hovor).
- **Samolepka TGS hraje, WebP je obrázek** (`fileId`), videosamolepka zatím náhledem
  (`thumbnailFileId`); do stažení emoji. Animace a kdy hraje viz „Animované samolepky a emoji".
  **Citlivou samolepku televize odkrýt neumí**, ta zůstává v bublině s řádkem „ukáže jen telefon".
- **Animované emoji** (zpráva z jednoho emoji s animací `.tgs`) se kreslí jako samolepka: bez
  bubliny (128 dp, telefon má 112 proti 160 u samolepky), v bublině 140 dp. Dřív byl v bublině
  jen znak.
- **Hod kostkou** (🎲 🎯 🏀 ⚽ 🎳 🎰) **je animace bez bubliny** (`TvDice` v `Stickers.kt`, 180 dp
  jako samolepka) nad sdíleným `DiceLayers` z `:client:ui-components` — tytéž vrstvy a přehrání
  jako na telefonu. Čerstvý hod (do 5 s od otevření konverzace) se přehraje jednou, hod
  z historie ukáže rovnou výsledek (`DiceThrows` z `ui-model`, jedna instance na otevřenou
  konverzaci přes `LocalDiceThrows`; komentáře kanálu ji nemají, tam jen výsledek). Na rozdíl
  od samolepek hraje i mimo fokus: je krátký a jednorázový a výsledek se má ukázat. Konfety po
  výhře televize nemá, kostka se sázkou (pilulka s vkladem) a v bublině s citací zůstává
  znakem („🎲 6"). Ověřeno 9. 12. 2026 na `Plume_TV_Play` hody 🎲 a 🏀 od Notifikátora
  (`sendDice`): z historie výsledek, po otevření do 5 s hod a pak stojí na výsledku.
- **Pod nakresleným řádkem se popis přílohy nepíše znovu** jako text (`drawnRow`), jinak by pod
  kontaktem stálo ještě „Kontakt: Jana".
- Ověřeno 28. 11. 2026 na `Plume_TV` v Notifikátorovi (samolepka WebP a kontakt od testovacího
  bota): samolepka bez bubliny, kontakt s avatarem „PT", jménem a číslem. Poloha jen zčásti
  (řádek s adresou na okraji snímku), hovor a citlivá samolepka neověřené (bot je poslat neumí).
- **Pozor při zkoušení na skutečném účtu**: seznam chatů se za běhu přeskládá, když komukoli
  přijde zpráva. Šipka „o řádek dolů na Notifikátor" pak zaostří cizí chat a OK ho otevře.
  Testovací chat otevírat intentem (`am start … --el eu.tintera.plume.tv.CHAT_ID <id>`); když už
  šipkami, ověřovat ZAOSTŘENÝ řádek (prvek s `focused="true"` ve výpisu `uiautomator`), ne jen
  to, že je text někde na obrazovce.
