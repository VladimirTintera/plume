# Konverzace — co dodělat

Živý dokument. Nové nápady sem, hotové věci ven (a poučení do `docs/poznatky/`, obecná do `CLAUDE.md`).
Pořadí je doporučení, ne závazek.

## Stav

Co konverzace umí, shrnuje `CLAUDE.md` („Stav") a poznatky `docs/poznatky/konverzace-*.md`;
tady je jen to, co zbývá.

## Doporučené pořadí dalších kroků

~~Bloky seznamu~~, ~~přílohy a alba~~, ~~hlasovky a video~~, ~~přeposílání~~, ~~dokumenty~~
a ~~odlehčení vzhledu~~ jsou hotové (nové druhy zpráv se staví na blocích,
[architektura-konverzace.md](architektura-konverzace.md)). Zbývá:

1. **Video a GIFy na iOS**: GIFy ověřit na zařízení, kvalitu videa a HLS na zařízení (zatím
   simulátor nebo jen přeložené), ruční otočení (chce `supportedInterfaceOrientationsFor`
   v delegátu aplikace; `docs/poznatky/prohlizec-medii.md`, „Video").
2. Drobnosti ze sekcí níž (zásobník, nabídka, entity, média, emoji).

**Haptika se vede v [roadmap.md](roadmap.md#haptika)** — jeden slovník přes celou aplikaci,
na dvou seznamech by se rozešel.

---

## Odlehčení vzhledu: co nepatří do bubliny

Inspirace je Google Messages. Samostatné kusy, dají se dělat nezávisle.

Hotové je z tohohle seznamu **všechno**; zbytky jednotlivých bodů jsou u nich a poučení
v `docs/poznatky/`.

### 1. ~~Fotky a videa na plochu, mimo bublinu~~ — HOTOVO

Fotka, video i album se kreslí přímo na plochu konverzace (`showsBareMedia` v `MessageRows.kt`,
testy v `MessageRowsTest`); popisek pod nimi dostal vlastní kontejner v barvě bubliny a se snímkem
tvoří skupinu se staženým nárožím. Poučení v `docs/poznatky/konverzace-zobrazeni.md`, „Médium bez bubliny".

Co z toho zůstalo:

- ~~**Přeposlaná zpráva se zatím nepozná.**~~ — hotovo: „Přeposláno od …" nad obsahem, i nad
  holým snímkem, ťuknutí vede ke zdroji (`docs/poznatky/konverzace-zobrazeni.md`, „Přeposlaná zpráva"). Zbývá: oznámení
  veřejné služby (`publicServiceAnnouncementType`), značka přeposlání v náhledu seznamu chatů
  a v citaci a štítek „importováno" u zprávy z importu (jméno z exportu už bublina nese,
  `docs/poznatky/sdileni.md`).

### 2. ~~Fotky mají respektovat výšku~~ — HOTOVO

Fotka i video v bublině se **zužují, neořezávají**: výška se spočítá z poměru stran, zastropuje
se, a když se strop uplatní, dopočítá se šířka zpátky (`photoFrame` v `MediaFrame.kt`, testy
v `MediaFrameTest`). Svislý snímek obrazovky je tím vidět celý. Poučení v `docs/poznatky/konverzace-zobrazeni.md`,
„Rámeček fotky v bublině".

Co z toho zůstalo:

- ~~**Popisek táhne bublinu širší, než je fotka.**~~ Vyřešil to bod 1: popisek má vlastní
  kontejner, takže kolem zúžené fotky žádná prázdná plocha nezbývá. A od té doby, co je snímek
  s popiskem jedna karta, se popisek zalamuje na šířku snímku.
- **Album zůstává ve čtvercích.** Je to vědomé rozhodnutí (`docs/poznatky/konverzace-zobrazeni.md`, „Alba" — mřížka, ne
  mozaika podle poměrů stran), takže jeho změna je změna toho rozhodnutí, ne pokračování tohohle
  bodu. Řádek alba s jednou fotkou se ale ořezává pořád.

### 3. ~~Náhled odkazu: obrázek na plochu~~ — HOTOVO

Náhled s velkým obrázkem je skupina na ploše: text zprávy, snímek a pod ním web s titulkem
a popisem ve vlastním kontejneru. Šířku určuje obrázek, takže blok nemá roztřepený okraj.
Poučení v `docs/poznatky/konverzace-zobrazeni.md`, „Náhled odkazu jako karta".

Co z toho zůstalo:

- ~~**Malý náhled je pořád karta s proužkem uvnitř bubliny.**~~ — hotovo: každý náhled u zprávy
  bez přílohy a citace je karta ze dvou částí (`showsLinkPreviewCard`), malý obrázek je čtvereček
  v popisu. V bublině (citace, příloha) je náhled tónovaný kontejner jako citace.
- **Barva z obrázku se nedělá** a dělat nebude — kontejnery berou barvu bubliny. Důvody zůstávají
  platné: TDLib barvu neposílá, kvantizace by chtěla keš a vlákno navíc, a předloze by se stejně
  netrefila.
- ~~**`displayUrl` doménový `LinkPreview` pořád nenese.**~~ — **nemá cenu**: server náhled bez
  metadat stránky vůbec nevydá (`linkPreview = null` u `example.com`, `info.cern.ch`,
  `neverssl.com` aj.), a u stránky bez `og:site_name` doplní jako název webu doménu sám
  (`www.rfc-editor.org`). Náhled s titulkem a bez názvu webu se na jedenácti zkušebních
  odkazech nevyskytl; ověřeno sondou nad tím, co TDLib posílá.
- ~~**Náhled nad textem** (`showAboveText`)~~ — hotovo, náhled se kreslí nad textem, když
  si to odesílatel přál.

### 4. ~~Odkrývání časů tahem doleva~~ — HOTOVO

Tah doleva posune celou plochu a vpravo odkryje čas u každé zprávy; po puštění se vrátí. Odpověď
swipem kvůli tomu jede na vlastním detektoru, který rozhodne jednou za gesto: doprava spotřebuje,
doleva pustí gesto seznamu. Čas je i v nabídce nad zprávou, prvním řádkem — čtečka obrazovky se
tahem nikam nedostane. Poučení v `docs/poznatky/konverzace-pohyb.md`, „Odkrývání časů tahem".

### 5. ~~Reakce z bubliny ven~~ — HOTOVO

Čip je kolečko s emoji a počtem jako odznakem v rohu (od dvou výš) a leží PŘES dolní nároží
bubliny na straně odesílatele — dolní půlka visí ven, jako v Google Messages. Jeden řádek,
který se posouvá do strany. Ťuknutí otevře
**detail „kdo reagoval"** (`ReactionDetailsSheet` nad `getMessageAddedReactions`); přidat a odebrat
jde jen z nabídky nad zprávou. Poučení v `docs/poznatky/emoji-samolepky-reakce.md`, „Reakce".

Co z toho zůstalo:

- **V kanálu detail není** (`BROADCAST_FORBIDDEN`), takže tam čip nereaguje na ťuknutí. Kdyby
  přibyla práva admina, dá se to pustit podle nich — dnes se rozhoduje jen podle
  `ChatInfo.isChannel`.
- **Detail je jedna stránka po padesáti řádcích.** Stránkování by znamenalo držet offset ve stavu
  sheetu; u příspěvku s tisíci reakcemi to stejně nikdo neprojde.
- ~~**Detail nejde filtrovat podle emoji.**~~ — hotovo (tlačítka nad seznamem, filtruje server).

### 6. ~~Ťuknutí na vlastní zprávu ukáže odznak přečtení~~ — HOTOVO

Ťuknutí na vlastní zprávu ukáže odznak přečtení i u starší zprávy, druhé ho schová. Automatický
odznak u nejnovější zprávy zůstává — `rowPlacements` vrací obojí. Poučení v `docs/poznatky/konverzace-zobrazeni.md`,
„Čas a stav doručení".

Co z toho zůstalo:

- **U zprávy složené z fotky není kam ťuknout.** Potomci s vlastním klikáním (fotka, odkaz,
  citace, náhled odkazu, samolepka) si ťuknutí berou sami; přidat jim ho by znamenalo vzít ťuknutí
  těm akcím. Komu to vadí, má stav doručení i čas přečtení v „Informace" v nabídce nad zprávou.

---

## A) Odpověď swipem — HOTOVO

Tažení zprávy doprava otevře odpověď; vlevo od bubliny se přitom odkrývá šipka. Poučení je
v `docs/poznatky/konverzace-pohyb.md`, sekce „Odpověď swipem". Kód je v `MessageFrame` (`items/MessageFrame.kt`).

Co zůstalo otevřené:

- **Na úrovni zprávy se `canBeReplied` nekontroluje.** Známe ho teprve z `getMessageProperties`,
  a to se ptáme až při otevření nabídky — dotazovat se na každou zprávu v historii kvůli gestu,
  které se použije jednou za čas, nedává smysl. Kde se do chatu psát nesmí vůbec (kanál bez
  práva publikovat, omezená skupina), swipe nic neudělá (`ConversationState.canWrite`).

## B) Popup nad zprávou místo bottom sheetu — HOTOVO

Dlouhý stisk otevře pruh rychlých reakcí nad bublinou a nabídku akcí pod ní, zbytek obrazovky
je pod závojem s dírou na vybrané zprávě. „+" v pruhu rozbalí mřížku se všemi nabídnutými emoji —
**v témže popupu**, ne v bottom sheetu, aby vybraná zpráva zůstala vidět. Poučení je
v `docs/poznatky/konverzace-akce.md`, sekce „Nabídka nad zprávou".
Kód: `MessageMenu.kt`, `MessageMenu`/`PendingDelete` v `ConversationMenuState.kt`,
`messageActions`/`deleteMessages` v repository, `core/ui/TextClipboard.kt`.

Co nabídka nabízí a jak je rozdělená, je v `docs/poznatky/konverzace-akce.md`, „Skupiny
a „Další"". Mrtvé položky se tam nedávají. Zbývá:

- ~~**Přeposlat**~~ — hotovo (výběr cílového chatu `ForwardRoute`).
- ~~**Upravit popisek média**~~ — hotovo (`editMessageCaption`; popisek jde přidat, změnit
  i odebrat, viz `docs/poznatky/konverzace-psani.md`, „Úprava zprávy"). ~~Zprávu s ručním formátováním~~ — hotovo
  (pole formátování i odkaz s popiskem nese); dál ne zprávu se zmínkou jménem nebo datem.
  Zbývá ověřit popisek ALBA (nabídka míří na zprávu s popiskem) a u hlasovky.
- ~~**Vybrat víc zpráv**~~ — hotovo: „Vybrat" v nabídce přepne konverzaci do režimu výběru,
  vybrané jde zkopírovat, přeposlat i smazat naráz (`docs/poznatky/konverzace-akce.md`, „Výběr víc zpráv").
- ~~**Informace / odkaz na zprávu**~~ — hotovo: sheet s časem odeslání a úpravy, časem přečtení,
  seznamem zhlédnutí a odkazem ke zkopírování. Poučení v `docs/poznatky/konverzace-akce.md`, „Informace o zprávě".
  ~~Statistika příspěvku~~ — hotovo (`docs/poznatky/profil-chatu.md`, „Statistiky").

~~**Rozostřený závoj** i pod dalšími plochami~~ — hotovo: pruh pod vstupním polem, pruh
připnutých zpráv i plovoucí datum jsou mléčné sklo (`Glass.kt`, poučení v `docs/poznatky/konverzace-zobrazeni.md`, „Vzhled
konverzace"). Zbývá:

- ~~**Ověřit vzhled bez rozostření**~~ — ověřeno na emulátoru s Androidem 9 (API 28): pás pod
  polem kryje jako dřív, plovoucí datum je úplně krycí a čitelné, závoj nabídky jen ztmavuje.
- **Změřit plynulost na zařízení**, hlavně na slabším s Androidem 12. Na emulátoru to nejde:
  `dumpsys gfxinfo` hlásí 98 % zadrhnutých snímků i v seznamu chatů BEZ skla, takže se tím měří
  hostitel, ne naše změna.
- ~~**Respektovat systémové „omezit rozostření"**~~ — hotovo (`WindowManager.isCrossWindowBlurEnabled`,
  na iOS „Omezit průhlednost"; `CLAUDE.md`, „Omezené rozostření").
- **Sklo i v hlavičce seznamu chatů** (hlavička konverzace ho má). Nejdřív ale změřit cenu
  toho, co je hotové.

## C) Entity v textu (odkazy) — HOTOVO

Odkazy, tučné, kurzíva, podtržení, přeškrtnutí, kód a spoiler se vykreslují a odkaz se dá
otevřít. Poučení je v `docs/poznatky/konverzace-zobrazeni.md`, „Vzhled konverzace". Kód: `MessageEntity.kt`,
`captionBody()` v `MessageBodyMapping.kt`, `core/ui/RichText.kt`.

Co z toho zůstalo nedodělané:

- ~~**Zmínky a hashtagy**~~ — hotovo (poučení v `docs/poznatky/konverzace-zobrazeni.md`, „Vzhled konverzace"). Příkazy
  botů taky (viz „Příkaz bota" níž); nemapují se jen cashtagy.
- ~~**Citace v textu**~~ (`BlockQuote`, `ExpandableBlockQuote`) — hotovo: tónovaný blok kreslený
  za textem z `TextLayoutResult` (`drawQuoteBlocks`), takže rozpad textu na víc `Text`ů nebyl
  potřeba. ~~Sbalení dlouhé `ExpandableBlockQuote`~~ — hotovo, jen u citace přes celý text
  zprávy (`collapsesQuote`); citace uprostřed delší zprávy se nesbaluje, na to by rozpad textu
  potřeba byl.
- ~~**Náhled odkazu nad textem** (`showAboveText`)~~ — hotovo (`docs/poznatky/konverzace-zobrazeni.md`, „Náhled odkazu
  jako karta"); značka přeposlání zůstává nahoře i tak.
- ~~**Vlastní emoji** (`TextEntityTypeCustomEmoji`)~~ — hotovo v textu zprávy (`docs/poznatky/emoji-samolepky-reakce.md`,
  „Vlastní emoji v textu“).

## D) Otevření média — HOTOVO pro fotky, video a dokumenty

Ťuknutí na fotku nebo video je otevře přes celou obrazovku; štípnutí a dvojité ťuknutí přibližují,
tah dolů zavírá, do stran se listuje fotkami a videi chatu. Dokumenty se stáhnou a předají systému
(`docs/poznatky/konverzace-zobrazeni.md`, „Soubory v chatu"). Poučení je v `docs/poznatky/prohlizec-medii.md`, sekce „Prohlížeč médií". Kód: `features/media/`,
`MediaRoute` v `Routes.kt`, `fullFileId` v `MessageMedia.Photo`.

Co zbývá:

- **Obrázky a videa poslané jako soubor.** ~~Náhled místo ikony v řádku souboru~~ a
  ~~rozpoznání obrázku a videa~~ a ~~otevření v prohlížeči médií~~ — hotovo (`documentKind`,
  `DocumentThumbnail`, `opensInViewer`, `asViewerMedia`). Zbývá:
  - **Ověřit na iOS**, že HEIC, WebM a MKV opravdu jdou systému a ostatní do prohlížeče.
    Seznam nepodporovaných formátů (`viewerUnsupportedFormats`) je zatím z dokumentace, ne
    z pokusu.
  - ~~**Velký náhled v bublině**~~ — hotovo (`docs/poznatky/konverzace-zobrazeni.md`, „Soubory v chatu"). Zbývá:
    obrázek nad 5 MB zůstává u rozmazaného náhledu (originál až na ťuknutí), a **velký obrázek
    bez náhledu od serveru** (u 13 i 22 MB ho server nevyrobil) je dál řádek.
  - **HEIC náhled nemá**, takže je v řádku jen ikona obrázku. Vlastní náhled by znamenal
    stáhnout celý soubor (fotka z iPhonu má jednotky MB); rámeček by pak chtěl rozměry, které
    TDLib u dokumentu nedává.
- ~~**Uložení do galerie, sdílení a „Uložit jako…"** z prohlížeče~~ — hotovo (`MediaSaver`,
  `MediaSharer`, `rememberSaveAs`). Zbývá:
  - **Ověřit na iOS** (`PHPhotoLibrary` s dotazem na oprávnění, `UIActivityViewController`
    i jako popover na iPadu). ~~Android 9 a starší~~ — ověřeno na emulátoru s API 28: přijde
    dotaz na `WRITE_EXTERNAL_STORAGE`, soubor skončí v `/sdcard/Pictures/Plume/` pod jménem
    `Plume_<datum>_<čas>.jpg` a zaregistruje se i v MediaStore (`bucket_display_name=Plume`).
  - ~~**Sdílet a Uložit jako… u souborů v konverzaci**~~ — hotovo (položky nabídky nad
    zprávou `ShareFile` a `SaveFileAs`). Ověřit na iOS, kde je jen Sdílet.
- ~~**Odpověď z prohlížeče**~~ — hotovo (šipka vlevo v dolní liště, `ConversationReplyRequests`).
- ~~**Samolepky `.webm`**~~ — na Androidu hrají i s průhledností (`WebmSticker`,
  `docs/poznatky/emoji-samolepky-reakce.md`). Zbývá: **iOS** (WebM tam neumí systém; VP9 přes
  VideoToolbox jen na novějších zařízeních, kontejner by četl náš `WebmDemuxer`) a **vlastní
  emoji a efekty zpráv ve `.webm`**.
- ~~**Průběh stahování originálu.**~~ — hotovo (lesk přes zmenšeninu, dokud se ostrá verze
  stahuje; `docs/poznatky/prohlizec-medii.md`, „Soubory a média").

## E) Skryté fotky a časovaná média — HOTOVO

Spoiler (`hasSpoiler`) i mizející média (jednorázové zhlédnutí a časovač) se zobrazují
i odesílají. Mizení se nabízí jen jedné příloze v soukromém chatu, zbývající čas se bere
od TDLib (`selfDestructIn`) a prohlížeč s mizejícím médiem má na Androidu `FLAG_SECURE`.
Poučení v `docs/poznatky/prohlizec-medii.md`, „Spoilery a mizející média".

Co zbývá:

- ~~**Odeslání i příjem**~~ — ověřené (emulátor a dva účty; `docs/poznatky/prohlizec-medii.md`,
  „Spoilery a mizející média", „Jak to ověřit").
- **Odpočet je jen v paměti a podle `messageId`.** Po restartu ho zachrání `selfDestructIn` od
  TDLib; spotřebované jednorázové médium ale ukáže vypršení až ve chvíli, kdy TDLib vymění obsah
  za `MessageExpiredPhoto`.
- **iOS snímky obrazovky nezakáže** (API na to nemá). Umí jen zpětně zjistit, že snímek vznikl
  (`UIApplication.userDidTakeScreenshotNotification`); co s tím, je otevřené.

## Zásobník: co jsem našel při čtení kódu

Seřazeno podle toho, jak moc to bolí.

**Chyby** — opraveno, poučení v `docs/poznatky/konverzace-pohyb.md` („Hlášení přečtení a indexy" a „Odesílání
a scrollování" u duplicitního klíče po potvrzení odeslání).

- **Prohlížeč médií ukazuje a posílá reakce po fotkách, i u alba** (`MediaViewerViewModel.toggleReaction`,
  `ViewerItem.reactions`). Server reakci alba drží na nejstarší zprávě (`albumReactionMessage`,
  „Reakce na album" v `docs/poznatky/emoji-samolepky-reakce.md`), takže reakce dané v prohlížeči
  na druhou a další fotku po potvrzení serverem u té fotky zmizí a objeví se u první. `ViewerItem`
  nenese `mediaAlbumId`; přidat ho a reagovat přes `reactionTargetId` jako konverzace.

- ~~**Po přepnutí jazyka aplikace zůstanou servisní zprávy (a další „náš" text) ve starém
  jazyce.**~~ — opraveno: převedené zprávy nesou `UiText` a překládají se až v UI (`CLAUDE.md`,
  „Jazyky"); náhradní název souboru a štítky médií v článku jsou vědomá výjimka (tamtéž).
- ~~**Téma otevřené z notifikace nehlásí přečtení.**~~ — opraveno (`readRecheck`,
  `docs/poznatky/konverzace-pohyb.md`, „Hlášení přečtení a indexy"). Zbývá ověřit dlouhý chat
  se skokem daleko nahoru.
- **Vstupní pole při otevření chatu ze seznamu naskočí až na konci letu.** Obsah je v rostoucí
  ploše (`ChatContainer`, `ScaleToBounds` s `TopCenter`) zarovnaný nahoru a spodek ořízne
  `ContainerClip`, takže pole celý let leží pod ořezem. Nepovedlo se (prosinec 2026, viz
  VladimirTintera/plume#399): dopočítat hranu z průběhu přechodu (sdílená plocha se rozjede
  o několik snímků později než animace přechodu) ani ji podat pravítkem (`HorizontalRuler`
  před `sharedBounds` se do zmenšeného obsahu nedostal). Zbývá zkusit `RemeasureToBounds`
  jen pro spodní lištu, nebo vlastní `Alignment`, který při umístění obsahu hranu zná.

**Chybějící základ**

- ~~**Práva po druzích obsahu.**~~ — hotovo (`ContentAccess` ve `WriteAccess.kt`: sponka,
  výběr samolepek, mikrofon i vložení z klávesnice se řídí právy chatu; `docs/poznatky/konverzace-psani.md`, „Práva psát").
- ~~**Pruh připnutých podle scrollu.**~~ — hotovo (`pinnedForScroll`; `docs/poznatky/konverzace-pohyb.md`, „Připnuté
  zprávy"). Skok z pruhu kotví nahoru, takže procházení jde krok za krokem.
- ~~**Označení části textu.**~~ — hotovo („Vybrat text" v nabídce otevře sheet s textem;
  `docs/poznatky/konverzace-akce.md`, „Nabídka nad zprávou").

---

## ~~Volby náhledu odkazu při psaní~~ — HOTOVO

Náhled nad polem, volby velikosti a polohy, vypnutí; volba se ukládá s konceptem. Poučení
v `docs/poznatky/konverzace-psani.md`, „Náhled odkazu při psaní". Co zbývá:

- ~~**Který odkaz**, když je jich v textu víc.~~ — hotovo: sekce „Odkaz" v sheetu voleb
  (`docs/poznatky/konverzace-psani.md`, „Náhled odkazu při psaní").
- ~~**Volba při úpravě zprávy**~~ — hotovo: úprava volbu z původní zprávy přebírá a jde ji
  i měnit (hlavička náhledu a sheet jako při psaní). Zapnout náhled zpět u zprávy poslané
  bez něj při úpravě nejde — stejně jako při psaní ho ✕ vypne do vyprázdnění pole.
- **Náhled na iOS** ověřený není (kód je společný, sheet i hlavička jsou v commonMain).

---

## ~~Odesílání formátovaného textu~~ — HOTOVO

Tučné, kurzíva, podtržení, přeškrtnutí, odkaz s popiskem, spoiler, kód a citace z lišty s ikonami, která
vyjede pod polem s označeným textem; formátování jde se zprávou, s konceptem i s úpravou (formátované zprávy se tím dají
upravovat). Poučení v `docs/poznatky/konverzace-psani.md`, „Formátování při psaní". Zbývá:

- **Ověřit iOS** (jen přeložené) — hlavně jestli lištu pod polem nepřekryje systémová nabídka
  výběru nebo návrhy klávesnice.
- ~~**Psaní s formátem bez výběru**~~ — hotovo: ikona „Aa" v poli otevře lištu, formát platí pro další psaní (`docs/poznatky/konverzace-psani.md`, „Formátování při psaní").
- ~~**Sbalitelná citace** z lišty a **jazyk bloku kódu**~~ — hotovo (`docs/poznatky/konverzace-psani.md`, „Formátování při psaní").
- **`Modifier.contentReceiver`** místo obchvatu přes `InterceptPlatformTextInput` u GIFů
  z klávesnice — pole už stojí na `TextFieldState` (`docs/poznatky/konverzace-psani.md`), takže
  přechodu nic nebrání; zbývá ho udělat a ověřit s Gboardem.

---

## ~~Odpověď s citací části zprávy~~ — HOTOVO

Text kopie zprávy v nabídce jde označit a „Odpovědět" se změní na „Citovat"; přijaté citace se
kreslí s úryvkem (`docs/poznatky/konverzace-akce.md`, „Citace z nabídky"). Zbývá:

- **Označení v kopii vysoké zprávy** zmenšené a oříznuté v nabídce (`placeMenuMessage`) ověřené
  není — jde vybírat jen z viditelné části a úchyty na zmenšené vrstvě nikdo neviděl.
- **Sheet „Vybrat text"** zůstal jen pod „Další" (pro dotyk a zmenšené nebo oříznuté zprávy;
  kopírovat úryvek jde přímo v nabídce). Rozhodnout, jestli ho nechat, nebo vyhodit.
- **iOS** — kód je společný, na simulátoru ověřené není (lišta výběru tam kreslí systém jinak).

---

## ~~Vzhled podle M3 Expressive (audit říjen 2026)~~ — HOTOVO

Poučení v `docs/poznatky/konverzace-zobrazeni.md`, „Pruhy a přepínače M3 Expressive". Záměrně
ponechán neurčitý kruh v docku přehrávače (čeká na stažení a plynule přejde v průběh) a stín
1 dp u čipů reakcí (bez něj čip mimo bublinu splývá s pozadím).

## Tlačítka botů

~~**Tlačítka pod zprávou**~~ — hotovo: zpětné volání s odpovědí bota, odkaz s potvrzením,
kopírování textu, uživatel, zašedlé tlačítko a barvy od bota (`docs/poznatky/boti.md`, „Tlačítka botů pod
zprávou"). Zbývá:

- **Druhy, které Plume zatím jen vysvětlí**: ~~mini aplikace~~ (hotovo, `docs/poznatky/boti.md`, „Mini
  aplikace botů"; ~~tlačítko nabídky bota `BotMenuButton`~~ hotovo; ~~hlavní mini aplikace bota
  `getMainWebApp`~~ hotovo (profil bota, `t.me/bot?startapp`); ~~odkazy `t.me/bot/app`~~ hotovo; ~~druhé tlačítko `web_app_setup_secondary_button`~~ hotovo),
  ~~přihlášení na web~~ (hotovo; se skutečnou doménou bota ověřit — chce `/setdomain`
  v BotFatheru), ~~inline dotaz do jiného chatu~~ (hotovo; s botem v inline režimu ověřit
  výsledky pod polem, cíl daný odkazem `TargetChatInternalLink` se jen vysvětlí), platba, hra
  a zpětné volání s heslem dvoufázového ověření.
- ~~**Vlastní klávesnice** a **vynucená odpověď**~~ — hotovo, klávesnice nad polem
  (`docs/poznatky/boti.md`, „Vlastní klávesnice bota"). ~~Tlačítka polohy, ankety, výběru lidí
  a chatů~~ a ~~mini aplikace~~ — hotovo (`docs/poznatky/boti.md`, „Vlastní klávesnice bota"). Zbývá zakládání botů (`RequestManagedBot`); ověřit
  odeslání čísla. ~~Jednorázová klávesnice se po znovuotevření chatu ukáže rozbalená~~ —
  hotovo, použití si pamatuje aplikace.
- ~~**Vlastní emoji v popisku tlačítka** (`iconCustomEmojiId`)~~ — hotovo.
- **Ověřit na iOS** — kód je společný, na simulátoru to nikdo neviděl.

## Výběr samolepek a emoji

Hotové: záložky Nedávné, Oblíbené, Trendy a sady se swipem; hledání samolepek i emoji; oblíbené;
sada ze samolepky v chatu; emoji vkládané do textu včetně nedávných; mřížka jedné sady hraje;
samolepky k emoji v poli; velký náhled po podržení; hledání sad podle názvu; kategorie pod polem
hledání; výběr se otevře na naposledy otevřené záložce; odebrání z Nedávných a jejich vymazání;
sada skupiny jako záložka; správa sad v Nastavení (pořadí, archiv); sdílení sady; náhled podrženého GIFu i samolepek a GIFů nad polem
(výsledky inline bota, návrhy k emoji); nastavení sady skupiny v úpravě skupiny; videosamolepky `.webm` na Androidu; vlastní emoji ve výběru emoji; správa sad emoji v Nastavení. Zbývá:

- **Vlastní emoji: zbytky** — ~~hledání vlastních emoji ve výběru, nedávná vlastní emoji~~
  (hotovo, `feat/vlastni-emoji-hledani-nedavne`), ~~úprava odeslané zprávy s vlastním emoji~~
  (hotovo, `feat/uprava-vlastnich-emoji`). Obrázky v rolujícím poli (víc než 6 řádků).
- ~~**Náhled bez puštění prstu**~~ — hotovo: přejetím po mřížce se náhled vymění, po puštění
  zůstane otevřený s tlačítky (`docs/poznatky/emoji-samolepky-reakce.md`, „Výběr samolepek").
- **Samolepky `.webm` na iOS a vlastní emoji ve `.webm`** — viz „D) Otevření média" výš.

- ~~**Dvě různé pleti u emoji s více osobami**~~ — hotovo (mřížka 5 × 5 u 13 emoji se dvěma
  osobami; `docs/poznatky/emoji-samolepky-reakce.md`, „Výběr emoji"). Rodiny se třemi a víc osobami odstíny v Unicode nemají.
- **Emoji novější než Unicode 15.0** — až je budou znát systémová písma podporovaných verzí.

- ~~**Servisní zprávy o členech jsou bez jmen**~~ — hotovo (`docs/poznatky/typy-zprav.md`,
  „Zprávy o členech mají jména").

## ~~Servisní zprávy, obsah zpráv a nápady z průchodu (říjen–listopad 2026)~~ — HOTOVO

Audity popisů typů zpráv (říjen), průchod bloky seznamu (listopad) a konverzační část průchodu
aplikací (27. 10.) jsou hotové (`docs/poznatky/typy-zprav.md`; `docs/poznatky/konverzace-zobrazeni.md`,
„Bloky seznamu", „Médium bez bubliny"; jednotlivé body v historii tohoto souboru). Neověřené
zůstává: servisní typy v pushi (jen testy), kostka se skutečnou sázkou a čtečka obrazovky se
skutečným TalkBackem.

---

## Co TDLib umí a Plume zatím ne (audit září 2026)

Prošlo se všech 105 podtypů `MessageContent` v `tdl-coroutines 15.0.0` (dnes 18.0.0), pole `Message`,
entity textu a klávesnice botů proti tomu, co čte `core/telegram`. **Každý typ má aspoň
pravdivý popis** (`describe()` / `serviceText()`), nic tedy nekončí jako „neumíme zobrazit" —
ale řada věcí je jen řádek textu, a pole níž se zahazují úplně. Seřazeno podle toho, jak
snadno na to uživatel narazí.

**Obsah, který se dnes ukazuje jen jako řádek textu nebo nehybný náhled**

- ~~**Ankety a kvízy**~~ — hotovo (hlasování, výsledky, kvíz s vysvětlením, zrušení hlasu,
  ukončení, kdo hlasoval; `docs/poznatky/ankety.md`, „Ankety a kvízy"). Zbývá:
  - ~~**Zakládání anket**~~ — hotovo (sponka → Anketa, i tlačítko bota, jako odpověď, s dobou
    trvání nebo přesným časem konce, popisem, „výsledky až po skončení" a v kanálu omezením na
    členy a země). Ověřené ve skupině i v kanálu (s „jen členové"; že omezení platí, ověřit nejde).
  - ~~**Média v anketě a v odpovědích**~~ — hotovo (zobrazení všech druhů, otevření
    v prohlížeči; formulář nabízí fotku, video, GIF, samolepku, odkaz a místo). ~~Média ve
    vysvětlení kvízu (`explanationMedia`)~~ — hotovo (zobrazení i formulář).
  - ~~**Přidání odpovědi**~~ — hotovo (`canAddOption`, `addPollOption`, dialog pod odpověďmi).
    ~~Přidání odpovědi s médiem~~ — hotovo (tatáž nabídka příloh jako ve formuláři). Ve skupině
    ověřené.
  - ~~**Tváře posledních hlasujících**~~ — hotovo (`recentVoterIds`, až tři přes sebe v zápatí).
    Ověřené se dvěma účty (`docs/poznatky/ankety.md`).
- ~~**Video kolečka** (`MessageVideoNote`)~~ — hotovo: kulatě bez bubliny, samy potichu ve
  smyčce, zvuk s průběhem po ťuknutí, zhlédnutí (`docs/poznatky/prohlizec-medii.md`, „Video kolečka"). ~~**Nahrávání
  kolečka**~~ — hotovo (přepnutí ťuknutím, nahrávání podržením s tahem na zrušení a zámek;
  `docs/poznatky/prohlizec-medii.md`, „Nahrávání koleček"). ~~Přepis řeči~~ — hotovo u hlasovky i kolečka
  (`docs/poznatky/prohlizec-medii.md`, „Přepis řeči"); zbývá ho ověřit s účtem, který přepisovat smí (Premium nebo
  zkušební přepisy), přepis ve skupině s boosty (`group_transcribe_level_min`) a hodnocení
  přepisu (`rateSpeechRecognition`). Dál zbývá ověřit
  ~~zhlédnutí u odesílatele~~ (ověřeno se dvěma účty), **nahrávání na iOS ověřit na telefonu** (simulátor kameru nemá),
  **přepnutí kamery během nahrávání na iOS** (chce `AVAssetWriter` místo
  `AVCaptureMovieFileOutput`) a na Androidu ověřit přepnutí na zadní kameru. ~~Náhled před odesláním~~ — hotovo (■ u zamčeného kolečka; `docs/poznatky/prohlizec-medii.md`, „Nahrávání koleček").
- ~~**Hudba** (`MessageAudio`)~~ — hotovo: přehrávání v bublině s obalem, interpretem, posunem
  a rychlostí, navazování další skladby, sdílení a uložení (`docs/poznatky/zvuk.md`, „Hudba"). ~~Hudba
  v profilu (záložka Hudba)~~ — hotovo. ~~Ovládání z notifikace / zamykací obrazovky, přehrávání
  na pozadí~~ — hotovo (`MusicQueue`, Media3 MediaSession, na iOS Now Playing). Zbývá ověřit
  iOS a zamykací obrazovku na telefonu. Hlasovky se na pozadí nepřehrávají, s odchodem
  z konverzace dál končí. ~~**Přeskakování ticha**~~ — hotovo na Androidu (`docs/poznatky/zvuk.md`,
  „Přeskakování ticha"; iOS `AVAudioPlayer` to neumí). ~~**Paměť pozice pro dlouhé nahrávky
  a podcasty**~~ — hotovo (tamtéž, „Paměť pozice v dlouhé nahrávce").
- ~~**Poloha, živá poloha a místo**~~ — hotovo: statická mapa od Telegramu, ťuknutí do map
  platformy, u živé polohy do kdy se sdílí, odeslání polohy nebo místa ze sponky.
  ~~Sdílení živé polohy~~ — hotovo na Androidu (služba v popředí, zastavení z notifikace
  i z bubliny; `docs/poznatky/prohlizec-medii.md`, „Sdílení živé polohy"). Zbývá sdílení na iOS (běh na pozadí
  s `allowsBackgroundLocationUpdates`). ~~Upozornění na blízkost~~ — hotovo (`docs/poznatky/prohlizec-medii.md`, „Upozornění na blízkost"). ~~Směr pohybu (`heading`)~~ — hotovo (šipka místo špendlíku).
  ~~Dock živé polohy~~ — hotovo: zpráva s živou polohou, která odjede z obrazovky, se přestěhuje
  do řádku pod pruhy nad konverzací a jde rozbalit na mapu s ovládáním (`docs/poznatky/prohlizec-medii.md`, „Dock živé
  polohy").
- ~~**Mini přehrávač v docku**~~ — hotovo pro hudbu, hlasovky i kolečko se zvukem: hrající
  zvuk, jehož zpráva odjede z obrazovky, je řádek pod pruhy s průběhem, pauzou, „další" a ✕;
  skladba z jiného chatu je v něm pořád, kolečko v něm hraje i obrazem (`docs/poznatky/prohlizec-medii.md`, „Mini
  přehrávač v docku"). ~~**Přehrávač nad seznamem chatů**~~ — hotovo (`docs/poznatky/prohlizec-medii.md`, „Přehrávač nad
  seznamem chatů").
- ~~**Kontakt** (`MessageContact`)~~ — hotovo: karta s tváří, jménem a číslem, „Napsat
  zprávu" (`docs/poznatky/typy-zprav.md`, „Kontakt"). ~~**Přidat do kontaktů**~~ — hotovo (z karty se „Vrátit"
  a v ⋮ profilu přidat i odebrat; s člověkem ověřené jen sondou na testovacím botovi)
  a ~~**sdílet kontakt** ze sponky~~ (hotovo, s potvrzením čísla). ~~Sdílet vlastní
  kontakt~~ — hotovo (karta „Můj kontakt" nad kontakty).
- ~~**Hovory** (`MessageCall`)~~ — hotovo: řádek se směrem, zmeškáním a délkou
  (`docs/poznatky/typy-zprav.md`, „Zpráva o hovoru").
- ~~**Kostka** (`MessageDice`)~~ — hotovo: animace hodu od serveru, automat po vrstvách
  (`docs/poznatky/emoji-samolepky-reakce.md`, „Hod kostkou"). Samotné 🎲 (a ostatní emoji
  hodu) z pole odejde jako hod. ~~Efekt výhry~~ — hotovo (konfety na snímku výhry, jen u vlastního hodu).
- ~~**Placená média** (`MessagePaidMedia`) — rozmazaný náhled s cenou~~ — hotovo (`docs/poznatky/typy-zprav.md`,
  „Placená média"), i mřížka víc nezaplacených položek. Zbývá odemknutí za hvězdy (placení
  nemáme) a mřížka víc ZAPLACENÝCH položek (prohlížeč i reakce počítají s jednou fotkou na
  zprávu; bez možnosti zaplatit to nejde ověřit).
- ~~**Faktury a hry**~~ — hotovo jako karta s obrázkem, popisem a cenou (`docs/poznatky/typy-zprav.md`, „Faktura
  a hra"). Zbývá animace hry a placení (hvězdy ani platby nemáme).
- ~~**Soutěže**~~ — hotovo jako karta s výhrou, kanály, podmínkami a výsledky a sheet se stavem
  účasti (`docs/poznatky/typy-zprav.md`, „Soutěž"). Ověřené jen sondou.
- ~~**Dárky**~~ — hotovo jako karta uprostřed konverzace (`docs/poznatky/typy-zprav.md`, „Dárek"): běžný,
  sběratelský s pozadím, Premium, dárkový kód s kopírováním, hvězdy a TON. Ověřené jen sondou.
  Zbývá proměnit, vylepšit a předat dárek (hvězdy nemáme). ~~Pád wrapperu u dárku bez
  `background`~~ opravil wrapper 17.0.0 (CLAUDE.md, „Odpovědi TDLib, které wrapper nerozebere").
- ~~**Sdílený příběh** (`MessageStory`)~~ — hotovo jako snímek se značkou a kartou autora,
  otevření v prohlížeči (`docs/poznatky/typy-zprav.md`, „Sdílený příběh"). Ověřené jen sondou. Příběhy samotné
  (lem, odpovědi, reakce, sledování živých) jsou hotové (`docs/poznatky/pribehy.md`); zbývá živé
  vysílání na desktopu a iOS.
- ~~**Článek** (`MessageRichMessage`)~~ — hotovo jako text s formátováním (`docs/poznatky/typy-zprav.md`, „Článek"). ~~Média článku~~ — hotovo (fotka, video a GIF na svém místě, prohlížeč) a ~~useknutý článek~~ (`isFull`, „Číst celý článek"). ~~Koláž a prezentace jako mřížka~~ a ~~fotky a videa článku v záložce Média~~ — hotovo. ~~Zvuk, hlasovka a soubor k přehrání a otevření~~ — hotovo (skladba z článku hraje jako hlasovka, ne na pozadí). Zvuk a soubory článků v záložkách Soubory a Hudba nejsou, protože je tam TDLib nevrací (ověřeno). Zbývá: sbalitelné bloky a posílání článků (jen s Premium).

**Údaje o zprávě, které TDLib posílá a my zahazujeme**

- ~~**Zhlédnutí u příspěvků kanálu**~~ — hotovo: zhlédnutí, přeposlání a počet komentářů pod
  příspěvkem (`docs/poznatky/typy-zprav.md`, „Počty pod příspěvkem"). Počet komentářů ověřený v testovacím kanálu
  s diskusí.
- ~~**Komentáře u příspěvků kanálu**~~ — hotovo: čip „N komentářů" pod příspěvkem otevře
  vlákno v diskusní skupině (`docs/poznatky/typy-zprav.md`, „Komentáře"). ~~Odeslání komentáře ověřit~~ —
  ověřeno v testovacím kanálu (diskusi jde nově připojit v úpravě kanálu, `docs/poznatky/profil-chatu.md`, „Diskuse ke
  kanálu"; propojený chat je v Informacích profilu na obou stranách), ~~komentovat bez vstupu do skupiny (`joinToSendMessages`)~~ —
  hotovo, odeslání ověřené se dvěma účty (odběratel kanálu mimo diskusní skupinu
  okomentoval, ve skupině dál není), ~~tváře
  posledních komentujících (`recentReplierIds`)~~ — hotovo, ~~hledání a koncept ve vlákně
  (`topicId`)~~ — hotovo,
  ~~skok na první nepřečtený komentář~~ — hotovo (`docs/poznatky/typy-zprav.md`, „Komentáře").
- ~~**Odpověď na zprávu z jiného chatu**~~ — hotovo (citace z `origin` a `content`, ťuknutí
  otevře ten chat; `docs/poznatky/konverzace-psani.md`, „Odpovědi (reply)"). **Ověřené jen sondou**, skutečnou odpověď
  z jiného chatu zatím nikdo neviděl. ~~**Odpověď na příběh** (`MessageReplyToStory`)~~ —
  hotovo, i s odkazem `t.me/…/s/N` (`docs/poznatky/typy-zprav.md`, „Odpověď na příběh a odkaz na příběh");
  ověřené se dvěma účty. ~~Náhled obrázku v citaci~~ — hotovo (i u odpovědi z jiného chatu).
  Zbývá zvážit **„Vy" místo vlastního jména** v citaci odpovědi na vlastní příběh.
- ~~**Citlivý obsah**~~ — hotovo: fotka, video i GIF rozostřené se štítkem „Citlivý obsah",
  odkrytí ťuknutím (`docs/poznatky/prohlizec-medii.md`, „Citlivý obsah"). Zbývá:
  - ~~**přepínač „Zobrazovat citlivý obsah"** v Nastavení~~ — hotovo (Obecné → Soukromí);
    samotné přepnutí na účtu ověřené není, jen čtení volby,
  - ~~citlivý **chat** (`Supergroup.restrictionInfo`, `User.restrictionInfo`) — oficiální klient
    varuje už při otevření kanálu~~ — hotovo (varování s „Přesto zobrazit"),
  - ~~náhled odkazu, náhled souboru a samolepka v citlivé zprávě zůstávají ostré~~ — hotovo,
  - ~~**omezený obsah** (`restrictionReason` bez citlivosti): věta od serveru místo obsahu~~ — hotovo
    (`docs/poznatky/prohlizec-medii.md`, „Omezený obsah"). ~~Omezený CHAT~~ (`User` / `Supergroup.restrictionInfo`) — hotovo.
- ~~**„přes @bot"**~~ (`viaBotUserId`) — hotovo (`docs/poznatky/boti.md`, „Inline boti"). ~~**Podpis autora**
  v kanálu (`authorSignature`) a **štítek člena** (`senderTag`)~~ — hotovo (`docs/poznatky/konverzace-zobrazeni.md`, „Podpis
  autora a štítek člena", ověřené jen sondou). ~~**Boosty odesílatele**~~ (`senderBoostCount`)
  — hotovo, blesk s počtem u jména (ověřené jen sondou).
- ~~**Efekty zprávy**~~ (`effectId` → `getMessageEffect`) — hotovo: značka vedle zprávy,
  animace po příchodu a ťuknutím (`docs/poznatky/emoji-samolepky-reakce.md`, „Efekty zprávy"). Zbývá:
  - ~~**poslat zprávu s efektem**~~ — hotovo (podržení odesílacího tlačítka → „Odeslat
    s efektem…"). ~~Náhled animace ve výběru~~ — hotovo (podržením). Zbývá prémiové efekty s Premium,
  - ~~přehrát efekt i u NEPŘEČTENÉ zprávy~~ — hotovo,
  - ověřit u efektu prémiové samolepky (odchozí zpráva ověřená).
- ~~**Kontrola faktů** (`factCheck`)~~ — hotovo: karta pod příspěvkem (`docs/poznatky/konverzace-zobrazeni.md`, „Kontrola faktů"), ověřená jen sondou.
- ~~**Automatické mazání** (`autoDeleteIn`)~~ — hotovo: čas smazání v „Informace", odznak chatu v hlavičce.

**Entity v textu**

- ~~**Vlastní emoji v textu zprávy**~~ a ~~**mimo text**~~ (reakce, emoji status u jména, náhled
  v seznamu chatů, citace, ikona tlačítka bota) — hotovo (`docs/poznatky/emoji-samolepky-reakce.md`, „Vlastní emoji v textu“
  a „Vlastní emoji mimo text“). ~~Posílání v textu~~ — hotovo (výběr sad, s Premium nebo
  v Uložených zprávách; `docs/poznatky/emoji-samolepky-reakce.md`, „Vlastní emoji ve výběru
  emoji"). Zbývá reakce vlastním emoji mimo nabídnuté (Premium). ~~Vlastní emoji ve výsledcích hledání zpráv~~ — hotovo (`snippetOf`). V notifikaci zůstává náhradní znak záměrně. **Skutečná data od člověka
  ověřená nejsou** — bot nic z toho poslat nesmí (viz docs/poznatky/emoji-samolepky-reakce.md).
- ~~**Příkaz bota** (`BotCommand`)~~ — hotovo: ťuknutí příkaz pošle (`docs/poznatky/boti.md`, „Příkazy bota“).
- ~~**Čas v médiu**~~ — hotovo: „1:23" pustí video, hlasovku, skladbu i kolečko od toho místa,
  v téže zprávě i v odpovědi, video v náhledu odkazu otevře web od toho místa
  (`docs/poznatky/konverzace-zobrazeni.md`, „Čas v médiu").
- ~~**Datum a čas** (`DateTime`)~~ — hotovo: v místním pásmu a jazyce aplikace, jako inline
  obsah místo textu pisatele, takže se offsety neposouvají (`docs/poznatky/konverzace-zobrazeni.md`, „Datum a čas v textu").
  Karta a cashtag jsou okrajové.

**Konverzace jako celek**

- ~~**Témata ve skupinách (fóra)**~~ — hotovo: seznam témat místo konverzace, konverzace tématu,
  psaní do tématu, „Zobrazit jako zprávy", cesty do tématu z notifikace, odkazu, hledání a zmínky, „píše…" jen z tématu (`docs/poznatky/typy-zprav.md`, „Témata ve skupinách"). ~~Zakládání,
  přejmenování, uzavření, připnutí, ztlumení a smazání tématu, skrytí obecného tématu, hledání
  témat podle názvu a zapnutí témat ve skupině~~ — hotovo (`docs/poznatky/typy-zprav.md`, „Správa témat"). Zbývá:
  **ikona tématu z libovolného vlastního emoji** (jen s Premium; výchozí ikony hotové), ~~podrobná upozornění tématu~~
  (hotovo, `docs/poznatky/typy-zprav.md`, „Správa témat"), ~~pořadí připnutých~~ (hotovo), **téma
  v notifikaci na iOS**, ~~psaní do tématu ověřit~~ a ~~dvoupanel na širokém displeji~~ (ověřeno,
  při tom opravené zaseknuté nepřečtené v tématu; `docs/poznatky/typy-zprav.md`, „Témata ve skupinách").
- ~~**Nepřečtené zmínky a reakce**~~ — hotovo: tlačítka „@" a „❤" nad tlačítkem dolů, odznaky
  v seznamu chatů, „Označit vše" podržením (`docs/poznatky/konverzace-pohyb.md`, „Nepřečtené zmínky, reakce a hlasy v anketě"). Zbývá:
  ~~ověřit skutečnou zmínku ve skupině~~ (ověřeno, při tom opravené přečtení reakce na viditelné
  zprávě) a ~~skutečný nový hlas v anketě~~ (ověřeno se dvěma účty). ~~Zvýraznění, KDO reagoval~~ — hotovo (`docs/poznatky/emoji-samolepky-reakce.md`,
  „Reakce"); jména ve skupině ověřená v testovací skupině s botem.
- ~~**Prázdný chat s botem**~~ — hotovo: profil bota (tvář, jméno, popis), tlačítko Start
  i parametr ze startovacího odkazu (`docs/poznatky/boti.md`, „Spuštění bota"). ~~Klikatelné odkazy
  v popisu~~ — hotovo. ~~Startovací odkaz do skupiny (`t.me/bot?startgroup=…`)~~ — hotovo (výběr skupiny, potvrzení i samotné přidání ověřené v testovací skupině). Zbývá ověřit obrázek a GIF od bota.
- **Napovídání při psaní**: ~~`/` příkazy bota~~ — hotovo i s tlačítkem seznamu příkazů
  (`docs/poznatky/boti.md`, „Příkazy bota“; příponu `@bot` ve skupině ověřená). ~~`@` členové skupiny~~ —
  hotovo i se zmínkou jménem (`docs/poznatky/konverzace-psani.md`, „Napovídání zmínek"; ve skupině ověřené).
  ~~Tlačítko nabídky bota s mini aplikací (`BotMenuButton`)~~ — hotovo. ~~Emoji podle slov~~ — hotovo
  (`docs/poznatky/emoji-samolepky-reakce.md`, „Emoji podle slov"). ~~Inline boti
  (`@gif kočka` v poli)~~ — hotovo i s „přes @bot" u zprávy (`docs/poznatky/boti.md`, „Inline boti");
  ~~tlačítko „nastavit u bota" a bot s polohou~~ ověřené testovacím botem (ve skupině taky).
- ~~**Naplánované zprávy a odeslání bez zvuku**~~ — hotovo: podržení odesílacího tlačítka,
  seznam naplánovaných za hodinami u pole (`docs/poznatky/konverzace-psani.md`, „Naplánované zprávy"). ~~Plánování
  hlasovky a ankety~~ — hotovo. ~~Plánování samolepky~~ — hotovo (tlačítko u podržené
  samolepky i GIFu ve výběru), ~~anketa naplánovaná jako odpověď~~ (hotovo — formulář
  odpověď ohlásí jako spotřebovanou), opakované připomínky
  (`repeatPeriod`, jen s Premium). ~~Ověřit „až bude online" s člověkem~~ — ověřeno se dvěma účty.
- ~~**Ověření, podvod, falešný účet**~~ — hotovo: štítek u jména v seznamu chatů, v hlavičce
  konverzace a v profilu, u podvodu a falešného s vysvětlením (`docs/poznatky/seznam-chatu.md`, „Ověření a štítek
  podvodu"). ~~Značka ověření od bota (`botVerificationIconCustomEmojiId`, vlastní emoji)~~
  — hotovo i s důvodem v profilu (ověřené jen sondou) a ~~štítek u jména odesílatele ve skupině~~
  (hotovo, ověřené jen sondou).
- ~~**Emoji status** u jména~~ — hotovo. ~~**Časovač automatického mazání chatu**~~ — hotovo
  (odznak v hlavičce, nastavení v profilu, „Smaže se" v Informace; `docs/poznatky/konverzace-akce.md`, „Automatické
  mazání zpráv"). ~~Výchozí doba pro nové chaty~~ — hotovo (Nastavení → Obecné → Soukromí;
  samotný zápis ověřený není, mění účet). Ve skupině ověřené (vlastník).
- ~~**Překlad zprávy**~~ (`translateMessageText`) — hotovo, sheet z nabídky nad zprávou
  (`docs/poznatky/konverzace-akce.md`, „Překlad zprávy"). ~~Volba cílového jazyka~~ — hotovo. ~~Překlad celého chatu~~ — hotovo v telefonu
  bez Premium (`docs/poznatky/konverzace-akce.md`, „Překlad celého chatu v telefonu"); serverový
  (`UpdateChatIsTranslatable`, Premium) Plume nevolá. ~~Skrýt „Přeložit" u zprávy, která už je v jazyce
  překladu~~ — hotovo (rozpoznání jazyka v zařízení; na iOS jen přeložené). ~~**Shrnutí od serveru**~~ (`summarizeMessage`)
  — hotovo, „Shrnout" v nabídce nad zprávou (`docs/poznatky/konverzace-akce.md`, „Shrnutí od serveru"). Samotné shrnutí
  ověřené NENÍ: testovací účet bez Premium dostane hned `SUMMARY_FLOOD_PREMIUM`.
- ~~**Lokální záložky v konverzaci**~~ — hotovo („Přidat do záložek" v nabídce nad zprávou, seznam
  v profilu chatu se skokem na zprávu; `docs/poznatky/konverzace-akce.md`, „Záložky zpráv").
  ~~Souhrnný seznam přes všechny chaty~~ — hotovo (menu účtu → Záložky). ~~Záložky v hledání~~ —
  hotovo (blok výsledků v hledání v seznamu chatů).
- ~~**Kopírování výběru zpráv s časem a jménem a do Markdownu**~~ — hotovo (Kopírovat → „S časem
  a jménem" / „Markdown", `docs/poznatky/konverzace-akce.md`, „Výběr víc zpráv").
- ~~**Rychlá anotace a začernění fotek před odesláním**~~ — hotovo (pero, zvýrazňovač, začernění
  v náhledu přílohy; `docs/poznatky/konverzace-psani.md`, „Úprava fotky před odesláním"). Zbývá:
  iOS ověřit. ~~Ořez a otočení fotky~~ a ~~úprava na obrazovce „Komu: …"~~ — hotovo.
- **Vědomě NE**: tapeta a téma chatu od Telegramu (`Chat.background`, `theme`) a barvy jmen podle
  profilu (`accentColorId`) — aplikace má vlastní Material vzhled a `senderColor`; kdyby se
  přidávaly, je to rozhodnutí o vzhledu, ne chybějící funkce. Odlišit chat barvou jde vlastní
  cestou: barva konverzace jen v tomhle zařízení, paleta z ní místo obrázku
  (`docs/poznatky/konverzace-zobrazeni.md`, „Barva konverzace").
