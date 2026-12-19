# Sdílené UI (`ui-tokens`, `ui-model`, `ui-components`)

Komponenty, které vypadají a chovají se stejně na telefonu, desktopu, iOS, televizi i hodinkách.
Plán a výchozí stav: `docs/navrh-sdilene-ui.md`.

## Skladba

- **Tři malé moduly místo jednoho**, aby si každá aplikace vzala jen, co potřebuje:
  `:client:ui-tokens` (barvy `PlumeColors`, písma `plumeReadingFamily` / `plumeDisplayFamily`),
  `:client:ui-model` (pravidla bez Compose: `avatarInitials`, `avatarTone`, `ChatInfo.kind`),
  `:client:ui-components` (komponenty nad Compose foundation: `ChatAvatar`, `avatarShape`,
  `FileImageLoader`; v `androidMain` `rememberFileBitmap`, `decodeSampledBitmap` a bitmapy
  avataru pro widget a dlaždici).
- **Žádná Material knihovna ani Coil v `ui-*`** — hranici hlídá kompilátor, závislost tam
  prostě není. Kdo potřebuje roli z tématu, přidá ji do `PlumeColors` a všem třem mapováním.
- **Co mají dvě platformy, patří sem**, ne do kopie s komentářem „při změně změnit obě".

## Barvy: `LocalPlumeColors`

- **Bez výchozí hodnoty** — zapomenuté poskytnutí spadne u první komponenty se srozumitelnou
  hláškou, místo aby se tiše kreslilo v barvách, které s tématem nesouvisí.
- **Telefon je poskytuje u KAŽDÉHO Material tématu**, ne jednou v kořeni (`PlumeMaterialTheme`
  v `core/ui`). Témata jsou vnořená — barva chatu (`ChatColorTheme`), stránka s bloky řádků
  (`PageTheme`), hlavička panelu, nabídka — a avatar v barevné konverzaci má brát barvy chatu.
  Holé `MaterialExpressiveTheme`/`MaterialTheme` hlídá `verifyThemeTokens`: chyba by nebyla
  vidět jinak než pohledem na avatar ve špatné barvě. Ověřeno sondou (soubor s holým
  `MaterialExpressiveTheme` kontrolu shodí).
- **Televize** v `TvTheme` z `TvColors.plume`, **hodinky** ve `WearTheme` z aktivního schématu
  (barvy z ciferníku, jinak `WearColors`).

## Paleta: `plumeDynamicScheme`

- **`ThemeColor`, seedy a styl palety (Vibrant) jsou v `ui-tokens`** (`PlumePalette.kt`), nad
  `material-color-utilities` — hodinky material3 nemají, takže `material-kolor` (stavěný nad
  ní) do tokenů nepatří. Telefon a televize z palety skládají `ColorScheme` přes `toColorScheme`
  z materialkoloru, hodinky a dlaždice berou role po jedné (`WearColors`).
- **Přesun nezměnil barvy telefonu**: `PlumePaletteTest` porovná `ColorScheme.toString()` (vypisuje
  všechny role) nové cesty se starou `dynamicColorScheme(style = Vibrant)` pro všech osm barev
  ve světlém i tmavém režimu. Obě cesty končí v `SchemeVibrant` se stejným spec a kontrastem 0.
- **`expressiveColorScheme` si instanci pamatuje** (`remember(isDark, seed)`): `ColorScheme` nemá
  `equals` a prolínání motivu porovnává referencí — dřív to dělal `rememberDynamicColorScheme`.
- **Televize a hodinky dál berou výchozí modrou**: nastavení telefonu nevidí (vlastní sezení).
  Převzít volbu z telefonu by chtělo synchronizaci nastavení mezi zařízeními; zatím neřešeno.

## Jak jsou udělané typy zpráv: sealed typy a úplné `when`, ne registr

Druh zprávy není enum ani polymorfní registr, do kterého by se komponenty registrovaly a za
běhu dohledávaly. Jsou to **uzavřené (sealed) typy a `when` bez `else`**, ve třech vrstvách:

1. **Doména (`core`)**: `ChatMessage` je jedna `data class`; druh obsahu nesou pole `media:
   MessageMedia?`, `poll`, `checklist`, `widget`, `article`, příznak `isService` a náš popis
   `description: UiText?`. `MessageMedia` je `sealed interface` s ~19 podtypy (`Photo`, `Video`,
   `Animation`, `Document`, `Audio`, `VoiceNote`, `VideoNote`, `Sticker`, `AnimatedEmoji`, `Dice`,
   `Location`, `Contact`, `Call`, `PaidMedia`, `Product`, `Giveaway`, `Gift`, `Story`,
   `Attachment`); `PaidPreview` a `DiceStake` jsou jen vnořené třídy, ne podtypy. Převod z TDLib
   (`messageMedia` v `MessageMediaMapping.kt`) je `when` nad typy TDLib, neznámý obsah spadne do `else` s naším popisem.
2. **Rozhodnutí (`ui-model`)**: `messageKind()` vrátí sealed `MessageKind` (fáze 7b) — JEDINÉ
   místo, kde se rozhoduje, jaký blok ze zprávy vznikne. Vedle něj sdílená pravidla nad ním:
   `messageCardParts` (fáze 8), `messageMeta` (7c), `conversationPlacements` (7a),
   `phoneOnlyText` (9).
3. **Kreslení (platforma)**: telefon v `messageItem()` udělá `when (kind)` a vybere blok
   (`BubbleMessageItem`, `MediaMessageItem`…); bloky implementují `ConversationItem` a kreslí se
   samy (`Content`), přílohy uvnitř bubliny jsou `when` nad `MessageMedia` (`Attachments.kt`).
   Televize a hodinky mapují `when (kind)` na vlastní rozložení (`TvLayout`, holé / v bublině)
   a `when (media)` rozhoduje, co kreslí a co dostane řádek „ukáže jen telefon"
   (`phoneOnlyOnTv`, `phoneOnlyOnWear`).

**Proč ne registr:**

- **Úplnost hlídá kompilátor.** Nový podtyp `MessageMedia` nebo nový `MessageKind` neprojde
  překladem, dokud každá platforma nerozhodne, jak ho ukáže. U registru by chybějící komponenta
  byla tichý záchyt za běhu — přesně chyba z fáze 9 (příloha zmizela beze stopy).
- **KMP nemá reflexi** na automatickou registraci a ruční registrace je jen další seznam, na
  který jde zapomenout.
- **Každá platforma kreslí stejný druh jinak** (fokus na televizi, malý displej na hodinkách),
  takže jedna komponenta na druh by stejně musela mít tři podoby; sdílí se pravidla a díly
  (`ui-model`, `ui-components`), ne celé komponenty.

**Proč sealed, ne enum:** enum by dal stejnou úplnost `when`, ale **neunese data**. `MessageMedia`
je nese celé (soubory, rozměry, délky) a `MessageKind.LargeEmoji` počet emoji; jiné případy jsou
`data object`, takže se `MessageKind` chová skoro jako enum.

**Výkon:** `when` nad enumem se na JVM přeloží na `tableswitch` podle pořadí (nejrychlejší
možné větvení), `when` nad sealed typem na řadu kontrol `instanceof` — pro tucet případů jsou to
jednotky nanosekund. Rozdíl je proti ceně kompozice a měření řádku (mikrosekundy až
milisekundy) neměřitelný; registr by byl o hledání v mapě a virtuální volání pomalejší, taky
zanedbatelně. Na výkonu tu záleží jinde: druh se počítá jednou v builderu seznamu (`remember`
nad zprávami), ne v každém snímku, a `data object` / `data class` mají `equals`, takže je
Compose vede jako stabilní a nezměněné položky přeskočí. Enum by se vyplatil jen tam, kde by se
větvilo milionkrát za snímek — v konverzaci takové místo není.

**Cena:** nový druh zprávy znamená projít několik `when` (nový případ v `MessageKind`, třída
bloku a větev v `messageItem()` na telefonu, větve na televizi a hodinkách) — kompilátor je ale
všechny vyjmenuje.

## Pravidla zpráv (`ui-model`)

Fáze 3: pravidla, která měl každý klient po svém, jsou jednou v `ui-model` a mají testy na JVM.

- **`delivery`** (stav doručení z ukazatele přečtení na chatu): dokud ukazatel neznáme, odeslaná
  zpráva stav nemá. Hodinky začínaly s nulou a fajfky po otevření chatu přeskakovaly z jedné na
  dvě. `previewDelivery` pro seznam chatů (Uložené bez stavu, kanál bez „přečteno").
- **`continuesBlockOf` a `TIME_DIVIDER_GAP_SECONDS`** (blok bublin končí po hodině, předělem
  dne a u servisního oznámení z obou stran). Hodinky končily blok po deseti minutách.
- **`formatDuration`**: hodiny („1:02:03"), záporná délka je nula, bez `String.format` (jen JVM,
  číslice podle jazyka). Hodinky hodiny neuměly („62:03"), televize měla dvě vlastní kopie
  (ty dnes jen volají sdílenou).
- **`summaryText` / `describeText` / `maskSpoilers`**: zpráva jedním řádkem (citace, nadpis
  nabídky, pruh připnutých, náhled chatu na TV) — vlastní text se zamaskovaným spoilerem
  a bílými znaky jako jednou mezerou, jinak `description`, jinak popis přílohy. Hodinky u fotky
  bez popisku nechaly prázdno, televize u souboru psala „Soubor" a u polohy „nepodporováno",
  telefon v pruhu připnutých ukazoval spoiler čitelně.
- **`toggled`** (optimistické přepnutí reakce): telefon a televize měly totéž dvakrát.
- **`chatTitle`, `isSavedMessages`, `LocalSavedMessagesChatId`** jsou v `ui-components`
  (potřebují Compose): telefon je poskytuje ve shellu po účtech, televize a hodinky v kořeni
  z `ChatRepository.savedMessagesChatId`.
- **Jak se pravidlo kreslí, zůstává na platformě** (hodinky dál píšou „Odesílá se" slovem místo
  času, fajfku kreslí jen u odeslané a přečtené).
- **Ještě v kopiích:** alba (`groupAlbums` vs. `albums`, vázané na typy řádků telefonu; feed
  kanálu `channelPosts` už stojí na `groupAlbums` v `ui-model`), odkazy Telegramu (`isTelegramLink` vs. `isTelegramUrl`, liší se schématem)
  a texty ankety — patří k jejich komponentám (fáze 4).

## Kreslené komponenty (fáze 4)

- **Lem příběhů** (`storyRing`, `StoryRingState`, `ActiveStories.storyRingState(quiet)`):
  telefon a televize měly týž algoritmus dvakrát (dílky od horního středu, mezera 0,08 dílku,
  nejvýš 0,45). Barvy dává platforma: telefon `outlineVariant` pro zhlédnuté, televize tlumené
  popředí (tv-material `outlineVariant` nemá). **Záporná mezera `gap = -width` položí lem
  dovnitř** okraje plochy — tak ho kreslí řada příběhů na televizi.
- **Vlnovka** (`Waveform`): jedna kresba (sloupec 60 % dílku, nejnižší stejně vysoký jako široký,
  nezahraná část `alpha 0.35`). Hodinky si počet sloupců spočítají ze šířky (`BoxWithConstraints`)
  a převzorkují `resampleWaveform`. Dřív: hodinky pevné 2dp sloupce s prahem ticha, televize
  pevná 3dp mezera, 15% nejnižší výška a nezahraná část 0.5.
- **Samolepka `.tgs`** (`TgsSticker`, `RenderedSticker`, `StickerPlayback`): přehrávač
  z telefonu i se smyčkou mimo hlavní vlákno a cache animací, bere ho i televize. Stažení si
  řeší volající (bere cestu, ne id): telefon přes `rememberFileState` v obalu `AnimatedSticker`,
  televize přes `FileRepository` z Koinu účtu. Compottie stojí jen na foundation, hranici bez
  Material neporuší. Videosamolepky (`WebmSticker`, jen Android) zůstaly v `shared`.
- **Ikona stavu doručení** (`DeliveryIcon`, popisek `Delivery.label` v `ui-model`): telefon ji
  obaluje animací pod bublinou, hodinky dávají fajfku za čas. Popis pro čtečku jde vypnout
  (`described = false`), kde stav říká už bublina.

## Fáze 4b: odznak, pohyb a zbylá pravidla

- **`RollingNumber` v `ui-components`** (písmo předává volající, barva z písma, když není zadaná;
  telefon má obal s `LocalTextStyle` a `LocalContentColor`). Odznaky nepřečtených na TV
  a hodinkách se přetáčejí jako na telefonu. **Strop je parametr formátu** (`unreadBadgeText`,
  hodinky 99, televize a widget 999, telefon bez stropu) — místo tří kopií konstanty.
- **Pružiny jsou v `PlumeMotion` (`ui-tokens`)**: `AppMotion` telefonu z nich skládá
  `MotionScheme`, sdílené komponenty je berou přímo (tv-material `MotionScheme` nemá), takže se
  přetáčí stejně rychle všude.
- **`isTelegramLink`** (z telefonu, s jeho testy): televize měla vlastní kontrolu přes
  `java.net.URI`, která pouštěla jakékoli schéma i prázdné `tg:` a odmítala adresy
  s nezakódovanými znaky.
- **`groupAlbums`** vrací skupiny zpráv; telefon z nich dělá `MessageRow`, televize bubliny
  a karty feedu (dřív dvě kopie na TV).
- **Texty ankety** (`subtitleText`, `votesText`, `restrictionText`): hodinky teď píšou „víc
  odpovědí", termín konce a u kvízu „odpovědi" s oddělovači tisíců jako telefon.
- **Citace zůstává po platformě** — rozložení je vědomě jiné (fokus na TV, malý displej na
  hodinkách); její pravidla (jeden řádek, popis přílohy, spoiler) už sdílená jsou.

## Text s entitami (fáze 5)

- **`buildMessageText` v `ui-components`** (stavba `AnnotatedString` z entit, z telefonu):
  telefon kolem ní dál kreslí pás citace a zvýraznění (`RichText`), televize ji volá
  z `rememberRichText`, hodinky v bublině zprávy.
- **Obsluhy kliknutí jsou volitelné** (`TextLinkHandlers`): bez `onLink` se odkaz jen obarví
  a podtrhne, bez `onEntity` zůstane zmínka obyčejným textem (pravidlo telefonu „modrý text bez
  akce je horší") — kromě televize, kde OK na zprávě otevře první odkaz nebo zmínku
  (`markInertEntities`). Bez `onSpoiler` je spoiler dál zakrytý, jen nejde odkrýt ťuknutím.
- **Sjednocené vzhledy**: podklad kódu a odkrytého spoileru 0,15 barvy textu (TV měla 0,12),
  zakrytý spoiler plná plocha v barvě textu (TV 0,35), citace 0,94 em (TV k tomu podklad
  a kurzívu přes `quoteStyle`). **Hodinky poprvé mají formátování a skrytý spoiler.**
- **Vlastní emoji**: `INLINE_CONTENT_TAG`, `customEmojiKey`, `customEmojiIdFromKey`
  a `customEmojiRanges` jsou jednou; obrázky dosazuje každá platforma po svém (telefon
  animované, televize statické, hodinky náhradní emoji).

## Metadata zprávy (fáze 6)

- **Odznak „přečteno"** (`readBadgeItems` v `ui-model`, testy v `MessageRulesTest`): nejnovější
  neservisní zpráva, jen když je moje, plus vyžádaná (telefon ťuknutím). **Generické nad
  položkou se selektorem zpráv** — telefon má řádky konverzace (`MessageRow`), televize skupiny
  z `groupAlbums`, hodinky jednotlivé zprávy; společný typ položky neexistuje a vyrábět
  ho kvůli jednomu pravidlu by bylo víc než to pravidlo. O straně a servisnosti rozhoduje první
  zpráva položky (album je od jednoho odesílatele). Od fáze 7a ho volá `conversationPlacements`
  (viz níž); telefon má obal `rowPlacements` a testy, že se odznak váže na klíč alba (nejstarší zpráva).
- **Hodinky pravidlo převzaly** (28. 11. 2026, napřed vědomě ne: fajfka je u nich v řádku
  s časem, takže místo nestojí). Uživatel chtěl jedno chování všude: dvojitá fajfka jen
  u nejnovější zprávy, když je moje (`readBadgeItems` nad `messages.asReversed()`, seznam hodinek
  jde od nejstarší), u ostatních přečtených nic; jednoduchá fajfka „odesláno" zůstává u každé.
  Ověřeno na emulátoru `Plume_Wear` v Notifikátorovi: odchozí zpráva, po které přišla hlasovka
  od bota, fajfky ztratila. Dvojitá fajfka u nejnovější vlastní zprávy na zařízení neověřená
  (na povoleném chatu nebyla), pokrývá ji `MessageRulesTest`.
- **`messageTimeLabel`** („upraveno 14:05") pro televizi a hodinky. Telefon ho nevolá: čas
  u zprávy nemá a „upraveno" kreslí samostatně. **Televize ho v konverzaci taky už nevolá** —
  „upraveno" je pod bublinou trvale a čas vedle ní jen při fokusu, takže je rozdělila; zbývá
  u koleček (čas pod kolečkem) a na hodinkách.
- **Čip reakce** (`ReactionChip`, `ReactionChipMetrics`): kresba telefonu beze změny (oblast
  čipu na emulátoru pixel po pixelu shodná před a po). Bez material3 znamenalo:
  - `Surface` nahradil modifikátor `chipSurface` (stín, lem, výplň, ořez a prázdný
    `pointerInput`, kterým `Surface` pohlcuje dotyky — odznak přes roh kolečka ťuknutí k čipu
    nepustí) a `propagateMinConstraints = true`, jinak by klikání a kroužek nevyplnily kolečko.
  - Barvy přes `LocalPlumeColors`: přibyly `surface`, `onSurface` a `surfaceContainerLowest`.
    Televize bere `surfaceContainerLowest` rovnou z palety (tv-material stupně
    `surfaceContainer*` nemá), hodinky ji nemají vůbec a dávají `background` (černá OLED).
  - Pružiny z `PlumeMotion` (tytéž, ze kterých telefon skládá `MotionScheme`).
  - **Emoji je slot**: vlastní emoji kreslí každá platforma jinak (telefon animované
    `CustomEmojiIcon`, televize statický obrázek v textu). Slot dostane `LocalContentColor`
    platformy (`onSurface`), jinak by jednobarevné vlastní emoji bralo barvu bubliny okolo.
  - **`decoration`** se kreslí uvnitř kolečka za emoji a pod kroužkem — tam telefon dává
    výbuch při nově přidané vlastní reakci. Povyskočení dává telefon přes `modifier` (vrstva
    nad zvětšením vlastní reakce; obě škálují kolem téhož středu, takže se násobí jako dřív).
  - Animace řádku, zvýraznění nepřečtených reakcí, popisek s tím, kdo reagoval, a detail po
    ťuknutí zůstaly telefonu.
  - **Rozměry jsou parametr**: televize 40 dp kolečko a emoji 20 sp (čte se ze tří metrů),
    telefon výchozí 30 dp.
- **Jméno sdíleného čipu se srazí s telefonním obalem** (`ReactionChip` v `features`): telefon
  ho importuje s aliasem `SharedReactionChip`. Bez aliasu to přeložit jde (explicitní import má
  přednost před balíčkem a přetížení se rozliší podle parametrů), jen se to nedá číst.

## Skladba konverzace (fáze 7a)

Plán celé fáze 7 (skladba konverzace, druh a díly zprávy, metadata jako jeden objekt)
v `docs/navrh-sdilene-ui.md`.

- **`conversationPlacements` (`ui-model`) říká o každé položce, kde stojí mezi sousedy**:
  začíná den, začíná časový předěl, navazuje na starší / novější v bloku, hlásí „přečteno".
  Dřív to telefon počítal v `conversationItems()`, televize v `Entry` a hodinky
  v `ConversationEntry`, každá jinak (hodinky začínaly předěl dne podle `java.time`, televize
  porovnávala dny nejstarších zpráv alb, telefon den nejstarší zprávy řádku s nejnovější zprávou
  staršího řádku).
- **Výsledek je seznam míst, ne seznam položek s předěly.** Předěly si platformy skládají samy,
  protože se liší pořadím (telefon a televize obrácený seznam, předěl ZA zprávou; hodinky od
  nejstarší) i klíči (telefon `DayDividerItem.keyFor`, televize a hodinky číslo dne). Společný
  typ položky s předěly by musel nést klíče a pořadí všech tří.
- **Generické nad položkou se selektorem zpráv** jako `readBadgeItems`: telefon `MessageRow`,
  televize skupina alba (od nejstarší, proto `asReversed()`), hodinky jedna zpráva. Seznam jde
  od nejnovější; hodinky a televize drží zprávy od nejstarší a předají `asReversed()` (pohled,
  ne kopie).
- **Telefon beze změny chování**: vzorce jsou ty jeho (den a pauza od nejstarší zprávy řádku
  k nejnovější zprávě staršího, blok `continuesBlockOf` nad nejnovějšími, za předělem nový blok).
  Kryje to `ConversationItemsTest` beze změny a `ConversationLayoutTest` v `ui-model`.
- **Televize a hodinky časový předěl zatím NEKRESLÍ**, jen ho mají v datech: televize ukazuje čas
  u zaostřené zprávy a bloky nekreslí (pevný tvar bubliny), hodinky mají čas v bublině. Kreslit
  ho mají hodinky v 7c, až čas z bubliny vyjde.

## Druh zprávy (fáze 7b)

- **`messageKind` (`ui-model`) rozhoduje, jaký blok ze zprávy vznikne** — servisní oznámení,
  dárek, widget, anketa, seznam úkolů, velká emoji, holé médium, karta odkazu, kolečko, samolepka,
  nebo bublina. Pravidla jsou telefonu (dřív `messageItem()`), i s tím, že údaj navíc (citace,
  přeposlání, `needsCard`) z holého obsahu dělá kartu nebo bublinu. Přestěhovala se s nimi
  i pravidla, na kterých stojí: `showsBareMedia`, `showsLinkPreviewCard`, `showsQuote`,
  `hasOriginLabel`, velký náhled souboru (`showsLargePreview`, `documentKind` a `DocumentFormat`)
  a počítání emoji (`emojiClusterCount`, `previousClusterStart`).
- **Platforma dělá `when` nad druhem a kompilátor hlídá, že na žádný nezapomněla.** Co neumí jako
  telefon, kreslí VÝSLOVNĚ jinak, s komentářem u větve: televize samolepku, velká emoji, anketu
  a widget jako bublinu (kartu odkazu kreslí od prosince 2026 rozdělenou, viz „Karta odkazu"), holé médium jen u fotky, videa a alba; hodinky nechávají
  samolepku a kolečko holé i s citací (do bubliny je vložit neumí). Nový druh v `MessageKind`
  tak na TV a hodinkách neprojde překladem, dokud se nerozhodne, jak ho nakreslit.
- **Chování se nezměnilo nikde**: telefon kryjí `ConversationItemsTest` beze změny a nový
  `MessageKindTest`, televize a hodinky mapují druhy přesně na to, co kreslily dřív (i kolečko
  a snímek, kterým telefon kvůli citaci vynutí bublinu).
- **Otevření souboru v prohlížeči zůstalo v `shared`** (`opensInViewer`): záleží na platformě
  (`expect viewerUnsupportedFormats`), takže do `ui-model` nepatří; bere si odtud jen
  `documentFormat`.

## Metadata zprávy jako jeden objekt a hodinky mimo bublinu (fáze 7c)

- **Obecné pravidlo pro všechny klienty: bublina nese obsah, metadata leží mimo ni na ploše**
  (čas, „upraveno", stav doručení, reakce). Telefon to měl první, televize od fáze 6, hodinky od
  7c. CO se ukáže, říká `messageMeta` (`ui-model`, `MessageMeta`); JAK, rozhoduje platforma podle
  ovládání: telefon čas odkrývá tahem, televize ho ukazuje u zaostřené zprávy, hodinky v předělech.
- **`messageMeta` nad zprávami položky** (samostatná zpráva, nebo album v libovolném pořadí): čas
  nejnovější zprávy, „upraveno" u kterékoli, „nejhorší" stav doručení alba (dřív `albumDelivery`
  jen na televizi), odznak s pravidlem „přečteno jen s `readBadge`" a reakce zprávy, na kterou se
  reagovalo. Telefon si ho zatím nebere: jeho `MessageRow.display` skládá stav alba i s důvodem
  nezdaru (`sendFailure`) a rám drží `delivery` a `badge` zvlášť — výměna by nic nezjednodušila.
- **Hodinky: čas v bublině není.** Nesou ho předěly: předěl dne s časem první zprávy dne („Dnes ·
  11:15", `wear_day_time`) a časový předěl po hodinové pauze (`startsTimeGap` z 7a). Odkrýt čas
  tahem jako telefon hodinky nemůžou (tah do strany je systémové zpět), fokus jako televize nemají.
  Přesný čas jedné zprávy je v nabídce po ťuknutí, pod náhledem.
- **Hodinky: pod bublinou jen to, co něco říká** (`MessageMetaRow`): reakce sdíleným čipem
  (`ReactionChip`, 24 dp bez stínu), „upraveno", „Odesílání…" / „Neodesláno" a fajfka. **Fajfka
  i „odesláno" jen u nejnovější vlastní zprávy** — telefon dává „odesláno" pod každou, ale ukazatel
  přečtení jen roste, takže jedna fajfka dole říká o starších zprávách totéž a na malém displeji by
  každá stála řádek. U většiny zpráv tak pod bublinou není nic a bublina ztratila řádek s časem.
- **Prázdná bublina na hodinkách**: zpráva bez textu, jejíž obsah TDLib vrací jako `MessageBody.Empty`
  (fotka se spoilerem, citlivá nebo mizející, GIF, hra, faktura…), neměla popis, a když přílohu
  hodinky nenakreslily, zůstala bublina jen s časem (dvě testovací fotky bota v Notifikátorovi).
  Teď spadne na popis přílohy (`describeText`), jako náhled chatu.
- **Tvar bubliny v bloku zůstal po platformě**, přestože to plán fáze 7 navrhoval do
  `ui-components`: telefon má vlastní měnící se tvar (`MessageFrame`), televize bloky nekreslí
  (pevný tvar), takže by sdílený tvar bral jen jeden klient.

## Anatomie karty zprávy (fáze 8)

- **Karta má tři díly, na všech třech klientech**: hlavička (citace v tónovém dílu, jméno
  odesílatele, značky původu), kotva (fotka nebo video od kraje ke kraji, bez vlastního
  zaoblení — ořezává celá karta) a tělo (popisek, text, řádky souboru, polohy, hlasovky).
  Hlavička a tělo leží přesně v šířce snímku (`SameWidthStack`, teď v `ui-components`), takže
  zpráva působí jako jedna karta, ne fotka v rámečku. Telefon to měl první (`CardHeader`,
  `QuotePart`, `MediaMessageItem`), televize ve vlastní kopii, hodinky vůbec.
- **Sdílí se díly a text, ne kresba**: `messageCardParts` / `MessageCardParts` (`ui-model`,
  citace a značky, `hasHeader` — má-li karta hlavičku, patří do ní i jméno), `origins()`
  (přeposlání a „přes @bot" v pořadí kreslení) a `originText` (`ui-components`, jméno tučně
  přes zástupný znak v šabloně, aby pořadí slov zůstalo na překladu; dřív na telefonu, televize
  a hodinky skládaly větu bez řezu). Ikony, barvy tónového dílu a odsazení jsou platformy.
- **Karta se rozhoduje z dílů, ne ručně** (`messageCardParts(message, quoted)`, `isCard`,
  `hasMediaCaption`, `hasDetails` v `ui-model/MessageCard.kt`): hlavička je citace, která se
  opravdu kreslí, nebo značka původu; karta je hlavička nebo popisek. Telefon (`MediaMessageItem`,
  `WidgetMessageItem`), televize (`MessageRow`) i hodinky (`MessageBubble`) je volají — do
  prosince 2026 `MessageCardParts` nevolal nikdo a každý klient skládal tentýž výraz sám.
  Adresa mapy (`mapsUrl`) je kvůli hodinkám v `core`.
- **Televize** bere `SameWidthStack` místo `IntrinsicSize.Min` (to stálo na tom, že snímek má
  pevnou šířku) a nově ukazuje i „přes @bot" — snímek s ní je karta, jako na telefonu.
- **Hodinky**: citace je tónový díl karty (`tertiaryContainer`, jméno odesílatele nad ní), ne
  řádek s proužkem; značky původu s ikonou a tučným jménem místo kurzívy; fotka a video od kraje
  ke kraji (`MessagePhoto(shape = RectangleShape)`), hlavička a tělo v šířce snímku. Bez snímku
  je karta obyčejný sloupec hlavička + tělo. Tělo bez obsahu (fotka bez popisku) nemá ani okraj,
  aby snímek dosedl na spodní hranu karty.
- **Telefon se nezměnil**: `ForwardLabel` a `ViaBotLabel` jen berou text z `originText`.

## Karta odkazu

- **Zpráva s náhledem odkazu je na všech třech klientech karta ze dvou částí** (`MessageKind.LinkPreviewCard`):
  text zprávy v barvě bubliny, velký obrázek přes celou šířku, popis webu v ploše
  `tertiaryContainer`, bez spár. **Díly a pořadí** (`linkCardParts`, `LinkCardPart`; i obrácené
  pořadí `showAboveText`), pravidlo velkého obrázku (`showsLargePhoto`) a počty řádků titulku
  a popisu jsou v `ui-model/LinkCard.kt`, testy `LinkCardTest`; kreslí každá platforma po svém
  (jiná Material knihovna), stejně jako u anatomie karty zprávy.
- **Do prosince 2026 to platilo jen na telefonu.** Televize kartu odkazu převáděla na bublinu
  a hodinky ji kreslily jako bublinu — obě vkládaly popis webu jako tónovaný blok DOVNITŘ bubliny,
  takže vznikla karta v kartě (všiml si uživatel). Rozhodnutí o druhu bylo sdílené
  (`messageKind`), kresba ne.
- **Televize** (`LinkCard.kt`): velký obrázek se stropem výšky 120 dp a karta s ním má pevnou
  šířku (560 dp) — s 300 i 160 dp se karta s třířádkovým popisem nevešla mezi hlavičku konverzace
  a tlačítko psaní a text zprávy nad obrázkem byl uříznutý (emulátor 1080p). Malý obrázek je
  čtvereček vpravo v popisu. Barvy popisu jsou `onTertiaryContainer` na `tertiaryContainer`.
- **Hodinky**: kompaktní karta (rozhodnutí uživatele 9. 12. 2026) — `linkCardParts(largePhoto =
  false, thumbnail = false)`: text a pod ním web s titulkem, bez obrázku.
- **Telefon se nezměnil**: jen bere pořadí dílů a `showsLargePhoto` z `ui-model`.
- **U zprávy s přílohou nebo citací zůstává náhled v bublině** jako tónovaný blok na všech
  klientech — tam by se karta s přílohou přela o to, co je hlavní obsah (`showsLinkPreviewCard`).

## Karta z dílů: `SectionedCard`

Karta rozdělená na díly pod sebou je **jedna komponenta pro všechny klienty**
(`SectionedCard` v `:client:ui-components`, prosinec 2026): citace nad odpovědí, karta odkazu
a snímek s hlavičkou a popiskem na telefonu, televizi i hodinkách, karta widgetu od bota
a kanál se shrnutím v přehledu kanálů. Dřív to bylo sedm kopií na
třech platformách a každá kreslila jinak (`drawBehind` s ručním dělením u citace na telefonu,
`Surface` po dílech u karty odkazu, `background` na sloupci na televizi a hodinkách) — pravidlo
„tvar nese karta, díly jsou rovné" se pak opravovalo kus po kusu (citace, náhled odkazu, digest).

- **Styl spoje je na jednom místě**: `LocalCardJoin` (výchozí `CardJoin.Seamless`, jedna karta
  rozříznutá bez spáry). `CardJoin.Seam` dá díly jako řádky bloku — spára a malá vnitřní nároží;
  parametr `join` je na výjimku na jednom místě. Spára jde jen s tvarem z rohů
  (`CornerBasedShape`), jinak karta zůstane bez spáry.
- **Plochy dílů a ořez kreslí karta, obsah dílu jen barvu popředí.** Barvu popředí si díl dává
  sám: material3, tv-material a wear mají každý vlastní `LocalContentColor` a sdílená komponenta
  žádný nezná. Díl bez plochy je `Color.Transparent` (fotka), `Color.Unspecified` = plocha karty.
  Díl s nulovou výškou (prázdný text) se nepočítá — nemá plochu ani spáru.
- **Snímek je kotva** (`section(anchor = true)`): změří se první, v přirozené šířce, a ostatní
  díly dostanou jeho šířku napevno — popisek se zalomí do šířky fotky, místo aby se roztáhl
  vedle ní. Je to pravidlo dřívějšího `SameWidthStack` (karty s fotkou ho používaly a zůstává
  jen pro přepis pod kolečkem a hlasovkou, které nejsou karta z dílů), včetně toho, že kotva
  se měří bez minimální šířky: v kartě s pevnou šířkou (hodinky) dává šířku dílům snímek.
  Kotva je v kartě nejvýš jedna.
- **Bez kotvy se šířka měří postupně shora**: díl dostane jako minimum šířku nejširšího dílu nad sebou a
  plochy se kreslí přes celou šířku karty. Intrinsicky měřit nejde (v dílech bývá
  `BoxWithConstraints`), takže **díl nad širším dílem se sám neroztáhne** — u dílu s vlastní
  plochou to nevadí (plochu kreslí karta), u fotky ano: fotka má být díl, který šířku určuje
  (karta odkazu s velkým obrázkem má pevnou šířku podle obrázku). Kde intrinsické míry jdou,
  srovná všechny díly `Modifier.width(IntrinsicSize.Max)` na kartě (karta odkazu bez obrázku,
  odpověď na televizi) — karta je implementuje sama.
- **`modifier` je vně ořezu** (velikost, okraj, prstenec fokusu na televizi), **`inner` uvnitř**
  (klikání: vlnka nepřeteče přes tvar ani přes spáry). Stisk a fokus si dává volající — digest
  přes `animatedGroupItemShape` + `groupPress`, televize prstencem.
- **`backgroundAlpha` ztlumí plochy, ne obsah** — bublina poslední zprávy se tak za letu ze
  seznamu chatů dobarvuje. Karta odkazu na telefonu se dřív za letu dobarvovala jen v dílu
  s textem, popis webu ne; teď obojí.
- **Ověřeno snímky na stejném stroji před převodem a po něm**: karta odkazu na telefonu (čtyři
  varianty, i náhled nad textem) pixel po pixelu shodná, bubliny s citací se liší v 0,03 %
  pixelů jen na hranách nároží (karta ořezává uvnitř ořezu bubliny, vyhlazení hrany dvakrát).
  Snímek obou stylů spoje je `sectioned-card` ve `SharedComponentsScreenshotTest`.
- **Ověřeno převodem karet s fotkou**: fotka s dlouhým popiskem na emulátoru telefonu pixel po
  pixelu shodná s dřívějším snímkem téže obrazovky; snímkový test fotky v kartě v jvmTest
  nejde (načítání obrázku chce Koin, který scéna nemá).
- **Díly už vlastní plochu nekreslí** (`QuotePart`, `CardHeader` na telefonu, `ReplyQuoteHeader`
  na televizi, citace na hodinkách): všichni volající jsou díly karty. Kdo by je chtěl použít
  mimo kartu, dá jim plochu sám.

## Každá zpráva se nějak ukáže (fáze 9)

- **Pravidlo pro všechny klienty: zpráva se nikdy neztratí.** Telefon kreslí všechny druhy;
  co televize nebo hodinky nenakreslí, ohlásí řádkem s ikonou telefonu „GIF · ukáže jen
  telefon", „Anketa: Kam na oběd? · ukáže jen telefon" (`phoneOnlyText` v `ui-model`, popis je
  `describeText` přílohy, u zprávy bez přílohy náš popis z `core`).
- **Platí i pro feed kanálu na televizi**, který si příspěvek kreslí sám: do 4. 12. 2026 ho
  nebral a přílohy i značky původu tam mizely (viz „Kanály: feed a komentáře" v `android-tv.md`).
  Kdo přidá další vlastní kresbu zprávy, sáhne po dílech z `MessageParts.kt`.
- **Řádek stojí i nad popiskem.** Dřív televize i hodinky u zprávy s popiskem ukázaly jen ten,
  takže GIF, soubor, placené médium nebo hudba zmizely beze stopy a zpráva vypadala jako text.
- **Platforma ve `when` nad druhem přílohy výslovně říká, co kreslí** (`phoneOnlyOnTv`,
  `phoneOnlyOnWear`, bez `else`): nový druh přílohy na televizi a hodinkách neprojde překladem,
  dokud se nerozhodne. `PaidPreview` a `DiceStake` podtypy `MessageMedia` nejsou (jen vnořené
  třídy), do `when` nepatří — překladač to hlásí jako „Check for instance is always false".
- **Televize** dřív u řady druhů psala obecné „Tuhle zprávu zatím ukáže jen telefon"; teď
  konkrétně. Samolepku, polohu, kontakt a hovor od té doby kreslí sama (viz „Samolepka, poloha,
  kontakt a hovor" v `android-tv.md`), řádek zůstal u citlivé samolepky. Animované
  emoji a kostka jsou znakem (`describeText`), řádek nepotřebují. Obecná věta zůstala jen jako
  poslední záloha pro obsah bez textu i popisu. Anketa, seznam úkolů a widget mají řádek
  (hlasovat a odškrtávat jde jen na telefonu).
- **Hodinky**: řádek pro GIF, hudbu, placené médium, hru, fakturu, soutěž, dárek, příběh,
  seznam úkolů, widget a pro fotku, video a samolepku, které nejdou ukázat (spoiler, citlivé,
  mizející). Anketu, soubor, polohu, kontakt, hovor, hlasovku a kolečko kreslí.
- **GIF poslaný botem jako `.gif` z Pillow dorazil jako soubor** (`plume.gif`, 2 kB), ne jako
  animace; na zkoušku animace je potřeba MP4 (`ffmpeg -i plume.gif -pix_fmt yuv420p plume.mp4`
  a `sendAnimation`).
- **Ověřeno 28. 11. 2026** v Notifikátorovi skutečného účtu (zprávy od testovacího bota):
  hodinky „GIF · phone only" a „Plume – Plume test skladba · phone only" nad popiskem, poloha
  a anketa nakreslené; televize (`Plume_TV`, jen Notifikátor) poloha, anketa a GIF s řádkem,
  hudba nakreslená. Telefon se nemění.

## Jméno odesílatele a bloky na televizi

- **Kdy se ukáže jméno odesílatele, říká jedno pravidlo** (`showsSenderName` v `ui-model`):
  jen tam, kde ho `core` vyplní (cizí zpráva ve skupině — `TdlConversationRepository` dává
  `senderName` jen při `group && !isOutgoing`), a jen u první zprávy bloku (`joinsOlder`
  z `conversationPlacements`). Telefon to tak měl (`MessageBodyScope.showsSenderName` ho teď jen
  volá); televize jméno opakovala nad každou bublinou a hodinky i televize navíc skrývaly jméno
  rovné názvu chatu. To byl anonymní správce, který píše pod jménem skupiny — telefon i oficiální
  klienti ho ukazují, teď všechny tři.
- **Televize kreslí bloky jako telefon a hodinky**: na straně odesílatele stažený roh (6 dp místo
  20 dp) nahoře, když navazuje starší zpráva, a dole, když navazuje novější (`bubbleShapes`,
  `MessageBlock` z `Entry.Message.joinsOlder/joinsNewer`). Platí pro bublinu, kartu se snímkem,
  holý snímek i oznámení mizející zprávy; kolečko ne (je kulaté).
- **Prstenec fokusu má rohy soustředné s každým zvlášť** (`focusRingShape(topStart, topEnd,
  bottomEnd, bottomStart)`), jinak by kolem staženého rohu stál oblouk.
- **Mezera mezi bublinami zůstala 8 dp**: prstenec sahá 6 dp za okraj zprávy (mezera + šířka)
  a musí se vejít mezi položky. Blok proto nese tvar, ne těsnější řazení jako na telefonu (2 dp).
- **Komentáře kanálu bloky nemají** (`MessageBlock()` ve výchozím stavu, jméno u každého
  komentáře jako dřív).
- **Ověřeno 28. 11. 2026** na `Plume_TV_Play` ve skupině „Plume test dvou uctu": blok druhého
  účtu začíná jménem „Pixel 7 Pro" u první zprávy, další jdou bez jména se staženými rohy vlevo,
  vlastní „Archiv test 1/2" se staženými rohy vpravo, prstenec je sleduje.

## Text počtu v čipu reakce

- **`ReactionChip(countText = …)`**: telefon nechává celé číslo (výchozí), televize a hodinky
  posílají zkrácený zápis (`compactCountText`, „4,7 tis."). Televize ho měla ve vlastní pilulce
  před sdílením čipu (fáze 6) a se sdíleným čipem o něj přišla; u kanálů s tisíci reakcemi
  odznak přerůstal čip.

## Popisek webu v náhledu odkazu

- **`siteLabel` (`ui-model`)**: název webu od serveru (`siteName`), a když chybí, doména z adresy
  bez „www." (`hostOf`, čtená z textu adresy — `commonMain` nemá `java.net.URI`). Dřív doménu
  jako zálohu měla jen televize (vlastní `hostOf` přes `URI`), telefon nad nadpisem nechal
  prázdno a hodinky náhled neměly vůbec. Teď ji berou všechny tři; adresa bez tečky v doméně
  (`tg://…`) popisek nemá.

## Autor a řádek citace

- **`quoteAuthor` (`ui-model`)**: u vlastní zprávy „Vy" (`sender_you`), ve skupině jméno, které
  nese zpráva, v soukromém chatu protějšek (název chatu — zpráva tam jméno nenese), jinak
  „Odpověď". Dřív televize psala „Ty" (vlastní `tv_message_you`, i v náhledu chatu), hodinky měly
  vlastní `wear_message_you` a obě bez zálohy „Odpověď" (prázdný název dal prázdné jméno). Oba
  vlastní texty zmizely, televize píše „Vy" i v náhledu chatu.
- **`quoteLine` (`ui-model`)**: úryvek, který odpovídající vybral (`replyQuote` ODPOVĚDI, ne
  citované zprávy), jinak citovaná zpráva jedním řádkem (`summaryText`). Úryvek dřív bral jen
  telefon; televize a hodinky ukázaly začátek celé zprávy, i když se citovala věta z jejího konce.
- **Telefon si nechal vlastní text citace** (celý text s vlastními emoji místo jednoho řádku
  `summaryText`) a zástupnou „Smazanou zprávu"; ze sdíleného bere autora.

## Testy převodu na platformu (televize a hodinky)

- **Pravidla testuje `ui-model`, převod na platformu testy vstupních bodů**: `WearMappingTest`
  (`wearApp/src/test`: položky konverzace od nejstarší s předěly dne a času, alba jen u fotek
  a videí, bloky, „přečteno", `phoneOnlyOnWear`) a `TvMappingTest` (`tvApp/src/test`: obrácený
  seznam s předělem dne ZA první zprávou dne, album jako jedna položka, bloky, `phoneOnlyOnTv`,
  tvar bubliny v bloku). Testované funkce jsou kvůli tomu `internal`, ne `private`.
- **Běží v `check`** (`testDebugUnitTest`), takže v CI bez dalšího nastavení (`check -x lint`
  v `build.yml`).
- **`kotlin-test` u unit testů aplikace potřebuje `kotlin-test-junit`**: AGP si variantu sám
  nevybere (na rozdíl od KMP `jvmTest`) a `kotlin.test.Test` pak nejde přeložit („Unresolved
  reference 'Test'").
- **Časy v testech kolem poledne UTC** (`86_400 * 20_000 + 43_200`): předěl dne počítá
  s časovým pásmem systému, poledne je od půlnoci daleko v každém rozumném pásmu.
- Snímky komponent hlídá pilot níž („Snímkové testy"); televize a hodinky zatím ne.

## Snímkové testy

Sdílené komponenty (čip reakce, ikona doručení, avatar bez fotky, karta se stejnou šířkou,
vlna hlasovky) a bubliny telefonu v tématu a písmu telefonu, světlý a tmavý motiv vedle sebe v jednom snímku.
`SharedComponentsScreenshotTest` a pomocník `Screenshots.kt` v jvmTest `:client:shared`,
reference v `client/shared/src/jvmTest/screenshots/`. **Bez nové knihovny**: headless scéna
Compose Desktop (`runDesktopComposeUiTest`), `captureToImage()` → PNG přes Skia, porovnání po
pixelech přes `ImageIO`.

- **Reference jsou z LINUXU (CI).** Skia kreslí text na macOS jinak (vyhlazování, hinting), takže
  snímek z Macu by na CI neprošel. Na Linuxu se porovnává, jinde se snímky jen kreslí do
  `client/shared/build/screenshots/` k prohlédnutí (porovnání vynutí `-Pscreenshots.verify`).
  Na tomtéž stroji je vykreslení deterministické — dvě JVM po sobě daly shodné bajty.
- **Nová nebo změněná reference = kolo přes CI.** Test bez reference nebo s rozdílem spadne a CI
  nahraje artefakt `screenshots` (skutečné snímky a mapy rozdílů `*.diff.png`, rozdíl červeně).
  `.github/scripts/screenshots-from-ci.sh` je z posledního neúspěšného běhu větve zkopíruje mezi
  reference; **před commitem se prohlédnou**, skript přijme cokoli. Na Linuxu jde zapsat rovnou
  `./gradlew :client:shared:jvmTest -Pscreenshots.record`. Docker by šel taky, ale build chce
  Android SDK i s NDK (konfigurace `:ai-llamacpp-android`), takže kolo přes CI je levnější.
- **PR s novým snímkovým testem se slučuje až S referencemi**, ne s tím, že dorazí v dalším PR.
  Build na `pull_request` staví sloučení s `main`, takže test bez reference po sloučení shodí
  Build na `main` i v každém cizím PR, dokud reference nedorazí. Tak dopadl
  VladimirTintera/plume#214 (bubliny), reference přinesl až #215.
- **Tolerance**: pixel se liší, když se některý kanál liší o víc než 8, snímek, když takových je
  přes 0,1 %. Kryje vyhlazování hran mezi stroji; ověřeno, že zvětšení vybrané reakce z 1,06 na
  1,2 dá 5 % odlišných pixelů a mapa rozdílů ukáže právě ten čip.
- **Bez emoji a fotek.** Emoji bere Skia ze systémového písma (na každém stroji jiné), v čipu je
  proto barevné kolečko; fotka by chtěla `FileImageLoader`. Text jen v písmech aplikace
  (`appTypography`), jazyk angličtina (`Locale.ENGLISH`, Compose Resources na JVM ho berou
  z `Locale.getDefault()`).
- **Scéna 2048 × 2048 px při hustotě 2.** Výchozí `runComposeUiTest` má 1024 px a obsah, který se
  nevejde, se SMÁČKNE, ne ořízne — avatar Uložených v tmavé půlce vyšel jako svislá pilulka.
  Snímá se jen obsah (`testTag`), ne celé okno.
- **Referenční snímky jsou vstup `jvmTest`** (`inputs.files(… .asFileTree)` v build skriptu),
  jinak by po jejich výměně Gradle test považoval za aktuální. `inputs.dir` ne: na větvi bez
  jediné reference adresář neexistuje a Gradle by úlohu shodil.
- **Bubliny telefonu** (`BubbleScreenshotTest` v `features/conversation/items` jvmTestu): zprávy
  jdou SKUTEČNÝM builderem (`conversationItems`) a kreslí je bloky konverzace
  (`ConversationItemContent`) v obráceném `LazyColumn` jako na obrazovce — tvar bubliny v bloku,
  barvy stran, jméno a tvář ve skupině, citace a přeposlání v hlavičce karty, formátování,
  „upraveno" a odznaky doručení. Snímek tak hlídá i builder, nejen kresbu.
  - **`StillItemScope`** je `ConversationItemScope` konverzace v klidu: nic nehraje, nepřilétá,
    neodkrývá časy, akce se zahodí. Obrazovka ani ViewModel ve hře nejsou.
  - **Předěly dne a času se vyhazují**: datum se píše vůči dnešku („Dnes") a čas v pásmu systému,
    snímek by se měnil s datem a strojem. Hlídá je `ConversationItemsTest`.
  - **Odznaky doručení chtějí `ConversationState.lastReadOutboxMessageId`**, ne pole v `ChatInfo`;
    dokud je `null`, „odesláno" ani „přečteno" se nekreslí. „Přečteno" u starší zprávy je
    `readReceiptFor` (na telefonu ťuknutí na ni).
  - **Rozestup uvnitř bloku (`MESSAGE_SPACING`, 4 dp) dává seznam, ne bublina**
    (`verticalArrangement` v `ConversationContent`), takže ho testovací `LazyColumn` musí mít
    taky. Bez něj na sebe bubliny jednoho bloku na snímku dosedly a vypadalo to jako chyba
    kresby; mezeru mezi bloky (12 dp) si bublina přidává sama, ta na snímku byla.
  - **Výšku seznamu volí test**: obrácený `LazyColumn` drží zprávy dole a co se nevejde, uřízne
    NAHOŘE (bez chyby). Po přidání zprávy nebo řádku se horní bublina snímku musí prohlédnout.
  - **Kód (`Code`) je v systémovém neproporcionálním písmu**, na Linuxu CI jiném než na Macu;
    porovnává se jen na CI, takže to nevadí, jen snímek z Macu vypadá jinak.
- **Dál (roadmapa):** zprávy s médii (fotka, video, hlasovka chtějí `FileImageLoader`
  s pevnými obrázky) a televize s hodinkami přes Robolectric + Roborazzi — mají jiné Material
  knihovny a rozměry a JVM desktop je nevykreslí.

## Obrázky: `FileImageLoader`

- **Telefon, desktop, iOS: `CoilFileImageLoader`** (poskytuje `AppTheme`). Zná poslední cestu
  (`KnownImagePaths`) jako `RemoteImage`, takže avatar letící ze seznamu do hlavičky má fotku
  v prvním snímku. **Velikost se zadává předem** (`ImageRequest.size(sizePx)`): painter se kreslí
  až s hotovým obrázkem, takže by Coil na velikost z kreslení čekal napořád; se známou
  velikostí navíc vezme obrázek z paměťové keše hned v kompozici.
- **Televize a hodinky: `BitmapFileImageLoader { koinInject() }`** — `FileRepository` se bere
  v kompozici (podle účtu), modul Koin nepotřebuje. Coil by do jejich APK přibyl jen kvůli tomu.
- **`rememberFileBitmap` drží hodnotu přes `key(fileId)`, ne přes klíče `produceState`**:
  klíče restartují jen producenta a hodnota zůstane z minulého souboru (TV ukazovala fotku
  prvního zaostřeného chatu u všech dalších, karta hodinek po přeskládání fotku jiného chatu).
  Dřív to televize a hodinky opravovaly každá po svém.

## Avatar

- **Jedno chování všude**: fotka, a dokud není (nebo chybí), až dvě iniciály (`avatarInitials`,
  emoji a interpunkce se přeskakují, bez písmene „?") na tónu z id chatu (`avatarTone`, výpočet
  zachovaný z telefonu, takže avatary barvu nezměnily). Uložené zprávy záložka na `primary`.
  Iniciály v Bricolage, velikost 0,38 strany.
- **Fotka se prolne do iniciál** (i na telefonu — dřív šedá plocha s leskem, pak fotka).
  **Jen fotka, která dorazí až po prvních snímcích** (`rememberJustComposed`, tři snímky).
  Coil dá fotku z paměťové keše až po zapamatování painteru a `collectAsState` ji ukáže
  o snímek později, takže se po návratu do seznamu chatů všechny fotky prolínaly z iniciál
  znovu, jako by se stahovaly (záznam emulátoru, „Já" a Telegram). Co přijde z paměti, se
  ukáže hned; stažená fotka se prolíná dál.
- **Telefonní `Avatar` je tenký obal** kvůli jediné věci, kterou zná jen telefon: barvě záložky
  podle plochy pod avatarem (`backdrop`, `accentOn`).
- **Tvary jsou kopie `MaterialShapes`** (`AvatarPolygons`: `Cookie4Sided`, `Square`, `Circle`)
  přes `graphics-shapes`, protože hodinky material3 nemají. Že sedí na originál (kubiky na
  1e-5), hlídá `AvatarShapesTest` ve `shared`. `avatarShape()` už není `@Composable` — jedna
  instance na druh, jde volat i mimo kompozici.
- **Widget a dlaždice tvar oříznout neumí** (Glance jen zaoblení, ProtoLayout jen `Corner`):
  fotka se ořízne do tvaru už v miniatuře (`avatarPhotoBitmap`, druh je ve jménu souboru) a pod
  iniciály jde bílý tvar, který si plocha obarví z motivu (`icon(tintColor)` / `ColorFilter.tint`)
  — barva tak dál jde z tapety nebo ciferníku.
- **Podklad je vektorový PROSTŘEDEK Androidu** (`avatarMaskDrawable`, `avatar_mask_<druh>.xml`
  v `androidMain/res` komponent), ne bitmapa: ProtoLayout vložené obrázky netónuje (dokumentace
  `ColorFilter.setTint`: jen prostředky Androidu) a podklad z PNG i ze surových pixelů ARGB_8888
  zůstal na emulátoru bílý. `pathData` je vygenerované z polygonu (`avatarMaskPathData`) a
  `AvatarMaskVectorsTest` hlídá, že sedí — po změně tvaru vypíše nové. `avatarImage` na dlaždici
  dostane prázdný `LayoutModifier`: výchozí ořez do kruhu by sušenci skupiny uřízl laloky.

## Ověření

- **28. 11. 2026 na emulátorech**: telefon (`Plume_Galerie_Fold`, seznam chatů a hlavička
  konverzace), televize (`Plume_TV_Play`, seznam a náhled chatu) a hodinky (`Plume_Wear`,
  seznam chatů a dlaždice s chaty). Tentýž chat má na všech třech stejné iniciály, tón i tvar
  (kanál zaoblený čtverec, skupina sušenka, člověk kruh), Uložené zprávy záložku na `primary`.
- **Widget na ploše jen přeložený**, na zařízení neověřený.
- **iOS a desktop jen přeložené.**
- **28. 11. 2026, fáze 3 na emulátorech**: hodinky (dvojitá fajfka u přečtené odchozí zprávy,
  bloky v Notifikátorovi), televize (náhled chatu jedním řádkem, Uložené zprávy svým jménem
  z `LocalSavedMessagesChatId`). Bliknutí fajfek po otevření chatu kryje test
  (`MessageRulesTest`), na zařízení ho vyvolat nešlo (chat bez čerstvé odchozí zprávy).
- **28. 11. 2026, fáze 4 na emulátorech**: hodinky (vlna hlasovky ze sdíleného `Waveform`,
  fajfka u přečtené odchozí zprávy). Na televizi testovací účet neměl aktivní příběhy ani
  hlasovku — lem příběhů a vlna na TV jsou jen přeložené.
- **28. 11. 2026, fáze 4b na emulátorech**: televize (odznak „1" z `RollingNumber`, bez pádu),
  hodinky (seznam chatů bez pádu; nepřečtený chat tam zrovna nebyl, odznak vidět nebyl).
  Přetočení při změně počtu a anketa na hodinkách na zařízení neověřené.
- **28. 11. 2026, fáze 5 na emulátorech** se zprávou od testovacího bota (`parse_mode=HTML`:
  tučné, kurzíva, přeškrtnuté, kód, zmínka, odkaz, spoiler): hodinky (formátování, podtržený
  odkaz, zakrytý spoiler a jeho odkrytí ťuknutím), televize (totéž, zmínka označená, spoiler
  zakrytý). Telefon jen přeložený — stavba textu se přesunula beze změny.
- **28. 11. 2026, fáze 6 na emulátorech** (testovací účet …527: telefon `Plume_Barvy`, televize
  `Plume_TV_Play`): telefon před a po (čip vlastní reakce s odznakem „2", odznak „přečteno" jen
  u nejnovější zprávy) — výřezy bit po bitu shodné. Televize: odchozí i příchozí zprávy, čas jen
  u zaostřené vedle bubliny bez přeskládání, upravená odchozí zpráva („upraveno" a fajfky pod ní),
  reakce sdíleným čipem pod bublinou, fotka s popiskem i bez, „přečteno" jen u nejnovější
  zprávy v soukromém chatu, nabídka podržením OK. Hodinky jen přeložené (`messageTimeLabel`,
  nové role v `PlumeColors`). Mizející hlasovka a kolečko na televizi na zařízení neověřené.
