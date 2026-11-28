# Návrh: sdílené UI pro všechny klienty

Telefon, desktop a iOS kreslí `:client:shared`; televize (`tvApp`) a hodinky (`wearApp`) stojí
jen na `:client:core` a UI si psaly samy. Komponenty se stejným účelem tak vznikaly v několika
kopiích a rozcházely se. Tenhle dokument je plán, jak je sjednotit; poučení z hotových kroků jsou
v `docs/poznatky/sdilene-ui.md`.

## Výchozí stav (průzkum 28. 11. 2026)

Avatar měl **pět implementací** a každá se chovala jinak:

| | Iniciály | Barva | Tvar podle druhu | Uložené zprávy |
|---|---|---|---|---|
| Telefon (`shared/core/ui/Avatar.kt`) | 2 | 4 tóny podle id | ano | `primary` |
| TV (`tvApp/ChatAvatar.kt`) | 1 | `primaryContainer` | ano (kopie) | `primaryContainer` |
| Hodinky (`wearApp/ChatAvatar.kt`) | 1 | `primaryContainer` | ne, kruh | `primaryContainer` |
| Dlaždice hodinek | 1 | `primaryContainer` | kruh | ikona |
| Widget na ploše | 1 (i emoji), „?" | `primaryContainer` | kruh | `primary` |

A dalších přes dvacet věcí napsaných znovu s jiným chováním, mimo jiné:

- **Doručení:** hodinky začínají s `lastReadOutboxId = 0`, takže odeslaná zpráva na chvíli ukáže
  jednu fajfku a pak přeskočí na dvě (telefon tomu brání); TV fajfky nemá.
- **Délka hlasovky/videa:** hodinky bez hodin („62:03"), TV dvě vlastní kopie formátování.
- **Bloky zpráv:** hodinky po 10 minutách, telefon po hodině.
- **Odznak nepřečtených:** strop 99+ (hodinky), 999+ (TV, widget), na telefonu bez stropu;
  ztlumený chat má na každé ploše jinou barvu.
- **Citace, anketa, vlnovka, lem příběhů, text s entitami, předěl dne, reakce** — každá platforma
  po svém, s chybami opravenými jen v jedné z kopií.
- **Načítání obrázků:** čtyři kopie zmenšeného dekódování přes `BitmapFactory`, dvě různé opravy
  téže pasti s `produceState`.
- **Paleta:** TV i hodinky mají natvrdo zkopírovaný seed modré z telefonu.

**Proč to nešlo sdílet:** `shared` táhne Coil, Compottie, Haze, Navigation3, adaptive, ai-core,
DataStore, Glance, WebKit… a každá platforma má jinou Material knihovnu (material3, tv-material,
wear-compose-material3) s vlastním `MaterialTheme`. Komponenta, která sáhne na
`MaterialTheme.colorScheme`, je přibitá k jedné platformě. Zato ~60 souborů `shared/core/ui`
nepotřebuje Material vůbec a ~45 jen kvůli barvám.

## Rozvržení: malé moduly, každá aplikace si vezme, co potřebuje

```
:client:resources ← :client:core
        ↑
:client:ui-tokens      barvy (PlumeColors) a písma bez Material knihovny
:client:ui-model       pravidla bez UI (jen Kotlin + core): iniciály, tón avataru, …
        ↑
:client:ui-components  komponenty jen nad Compose foundation (bez Material a Coilu)
        ↑
shared (telefon, desktop, iOS) · tvApp · wearApp · widget a dlaždice (pravidla a bitmapy)
```

- **Barvy přes `LocalPlumeColors`**, které každá platforma naplní ze svého tématu: telefon
  u každého `MaterialExpressiveTheme` (obal `PlumeMaterialTheme`, hlídá `verifyThemeTokens`),
  televize a hodinky v kořeni.
- **Obrázky přes rozhraní `FileImageLoader`**: telefon Coil, televize a hodinky společné
  dekódování bitmapy z `androidMain` komponent.
- **Platformní obal zůstává v aplikaci** (fokus a zvětšení na TV, zmenšování u okraje na
  hodinkách). Sdílejí se stavební kameny, ne obrazovky.
- **Měřítkem je telefon**, kromě míst, kde je jiná platforma lepší (maskování spoilerů v náhledu
  na TV, skládání diakritiky na hodinkách, záložní host u náhledu odkazu na TV).
- **Oprávněný rozdíl = parametr** (velikost, strop počtu), ne kopie.

## Fáze (každá jeden PR)

1. **Moduly a avatar** — hotovo: kostra tří modulů, `ChatAvatar` a `avatarShape` na telefonu,
   TV i hodinkách (hodinky mají poprvé tvary podle druhu), dlaždice a widget kreslí iniciály,
   tón a tvar do bitmapy. Viz `docs/poznatky/sdilene-ui.md`.
2. **Téma** — hotovo: `ThemeColor`, seedy a styl palety v `ui-tokens` (`plumeDynamicScheme`),
   telefon, `TvColors` i `WearColors` z nich; barvy telefonu beze změny (`PlumePaletteTest`).
3. **Pravidla do `ui-model`** — hotovo: doručení, délky, bloky zpráv, zpráva jedním řádkem
   (popis přílohy, maskování spoileru), přepnutí reakce; `chatTitle` a id Uložených zpráv do
   `ui-components`. Opraveno bliknutí fajfek, délky bez hodin a bloky po 10 minutách na
   hodinkách. Alba, odkazy Telegramu a texty ankety přešly do fáze 4 k jejich komponentám.
4. **Kreslené komponenty** — hotovo: lem příběhů, vlnovka, ikona stavu doručení.
   **4b** — hotovo: `RollingNumber` bez material3 (odznaky na TV a hodinkách se přetáčejí,
   strop jako parametr), pružiny v `PlumeMotion`, pravidla alb, odkazů Telegramu a textů ankety.
   Citace zůstává po platformě (rozložení), její pravidla sdílená jsou.
5. **Text s entitami** — hotovo: `buildMessageText` s volitelnými obsluhami kliknutí pro
   telefon, televizi i hodinky (hodinky poprvé s formátováním a skrytým spoilerem).
6. **Metadata zprávy** — hotovo: které zprávě patří odznak „přečteno" (`readBadgeItems`,
   generické nad položkou platformy), štítek času s „upraveno" a čip reakce bez material3
   (`ReactionChip`, rozměry jako parametr). Televize s nimi kreslí metadata mimo bublinu jako
   telefon; rozložení (čas vedle zaostřené zprávy) zůstává po platformě.
7. **Skladba zprávy napříč platformami** — telefon, televize i hodinky řeší nad stejnou
   `ChatMessage` stejné otázky každá svým kódem. Telefon je má nejpromyšlenější
   (`conversationItems()`, `messageItem()` jako „jediné místo, kde se rozhoduje"), televize
   a hodinky chudší kopie. Rozdělení jako dosud: pravidla do `ui-model`, kresba do
   `ui-components`, rozložení zůstává po platformě. Telefon se nepřestavuje zevnitř, jen místo
   vlastních výpočtů volá sdílené (jako dřív `readBadgeRows` nad `readBadgeItems`). Každá část jeden PR:
   - **7a: skladba konverzace** — hotovo (`conversationPlacements`). Místo položky mezi sousedy: začátek dne, časový předěl po
     pauze, navazování na starší a novější zprávu v bloku, odznak přečtení. Generické nad
     položkou platformy (řádek telefonu, skupina alba na TV, zpráva na hodinkách). Dřív tři
     kopie (`conversationItems` na telefonu, `Entry` na TV, `ConversationEntry` na hodinkách).
   - **7b: druh a díly zprávy** — hotovo (`messageKind`, `needsCard`). Uzavřený typ (servisní, velká emoji, samolepka, kolečko, holé
     médium, karta s médiem, náhled odkazu, anketa, bublina…) a díly (jméno odesílatele, značka
     přeposlání, citace, vynucená karta). Platforma dělá `when` a kompilátor ukáže, který druh
     neumí; co nezvládne, kreslí vědomě jako bublinu. Dnes `messageItem()` na telefonu, řetěz
     `if` v `MessageRow` na TV, `MessageBubble` na hodinkách.
   - **7c: metadata jako jeden objekt a hodinky mimo bublinu** — hotovo (`messageMeta`; tvar bubliny zůstal po platformě, viz `sdilene-ui.md`). Čas, „upraveno", doručení
     a reakce; na hodinkách čas jako předěl po pauze a v nabídce zprávy, pod bublinou reakce
     sdíleným čipem, „upraveno" a doručení. Tvar bubliny v bloku (stažené rohy) do `ui-components`.
8. **Anatomie karty zprávy** — hotovo (`messageCardParts`, `originText`, `SameWidthStack` v `ui-components`). Telefon skládá vnitřek bubliny jako kartu: hlavička (jméno,
   značka původu, citace v tónovém dílu), kotva (médium od kraje ke kraji, ořezává celá karta)
   a tělo (popisek, text), díly přesně v šířce média (`SameWidthStack`). Televize má tutéž
   anatomii ve vlastní kopii (šířka popisku přes `IntrinsicSize`), hodinky ne (citace s proužkem,
   přeposlání kurzívou, fotka odsazená v rámečku). Sdílí se díly karty a text značky původu
   (`ui-model`, `ui-components`) a rozložení se stejnou šířkou (`SameWidthStack` do
   `ui-components`); kresba dílů (barvy, odsazení, písmo) zůstává po platformě. Viditelná změna
   jen na hodinkách.
9. **Každá zpráva se nějak ukáže** — hotovo (`phoneOnlyText`). Telefon kreslí všechny druhy; televize a hodinky část ne,
   a když měla zpráva popisek, ukázaly jen ten (GIF, soubor, placené médium, hudba zmizely beze
   stopy). Televize navíc u řady druhů psala obecné „ukáže jen telefon" místo konkrétního popisu.
   Sdílí se řádek o nenakreslené příloze (`ui-model`: popis přílohy a dovětek „ukáže jen
   telefon"); platforma ve `when` nad druhem přílohy výslovně říká, co kreslí a co dostane řádek.
