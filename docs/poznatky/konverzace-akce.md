# Konverzace: akce nad zprávami

Poznatky k jedné oblasti aplikace. Obecná pravidla projektu a rejstřík ostatních souborů jsou
v [CLAUDE.md](../../CLAUDE.md); poučení z opravy v téhle oblasti patří sem.

## Nabídka nad zprávou

Dlouhý stisk otevře **nabídku u zprávy**, ne bottom sheet: rychlé reakce v pruhu nad bublinou
a nabídka akcí pod ní, zbytek obrazovky pod závojem. Sheet dole utrhl pozornost od zprávy,
které se týkal, a unesl jen pár položek — akcí bude postupně deset.

- **Vrstva v okně obrazovky, ne `Popup`** (`MessageMenuLayer`, nad Scaffoldem konverzace).
  `Popup` je na Androidu vlastní okno: kopii zprávy do něj šlo dostat jen jako snímek (samolepka
  stála, zpátky se skákalo), závoj potřeboval díru přes `BlendMode.Clear`, počátek okna se musel
  měřit a plný výběr reakcí byl vlastní napodobenina sheetu. Ve stejném okně nic z toho není třeba.
- **Zpět obsluhuje `NavigationBackHandler`** (`androidx.navigationevent`), ne `BackHandler` —
  ten by zabil predictive back. Při rozbaleném výběru reakcí je vypnutý, zpět si vezme sheet.
- **Zpráva se v nabídce složí znovu, živá** (`MenuCopy`: tentýž `MessageBox` a `MessageBodyScope`
  jako v seznamu, stejná šířka, bez gest).
- **Kopie dostává stejné OMEZENÍ šířky jako zpráva v seznamu, ne šířku zprávy napevno**
  (`MenuAnchor.maxWidth`, zapisuje ho rám v `layout`, a stejný `maxWidthFraction`). S šířkou
  zprávy jako stropem vyšlo jinak všechno, co se řídí dostupnou šířkou: fotka s popiskem využívá
  plnou dostupnou šířku, v kopii by se při pevném oříznutí chovala jinak. V seznamu se zprůhlední (`isInMenu`) a drží místo —
  po ní zůstane prázdno, jako v Google Zprávách.
- **Let tam i zpátky je ruční posun kopie (`Animatable`), NE sdílený prvek.** Sdílený prvek se během
  přechodu kreslí v překryvu nad celou aplikací, mimo ořezy rodičů, takže zpráva začínající pod
  hlavičkou chatu přeletěla PŘES hlavičku. `clipInOverlayDuringTransition` se volal, ale na
  výsledku nebylo nic vidět, a `renderInOverlayDuringTransition = false` kreslil stejně. Kopie je
  ve stejném okně jako seznam, takže sdílený prvek by tu dělal jen tentýž posun — ručně ho jde
  oříznout pod hlavičkou (`clipRect` na ploše kopie).
- **Vrstva po zavření ještě chvíli žije** (`lingering`): kopie letí zpátky na místo zprávy a teprve
  po doběhnutí vrstva zmizí a zpráva v seznamu se znovu ukáže. Zmizet hned, neměla by kopie
  odkud letět.
  - **Zpátky bez odskoku** (`defaultEffectsSpec`): s prostorovou pružinou jel průběh pod nulu
    a kopie přejela místo zprávy v seznamu o ~46 px a vracela se (pravidlo „animace k nule bez
    překmitu" v CLAUDE.md).
  - **Práh dosednutí je ve specu** (`landingPrecisely`, `LIFT_THRESHOLD`). Spring z motion
    scheme nese výchozí práh 0,01 a ten přebije práh `Animatable`: let končil 1 % cesty před
    cílem, u cesty přes ~900 px 6–10 px, a kopie pak na místo zprávy skočila. Změřeno po
    snímcích ze záznamu (polohy bubliny ve sloupci pixelů) a logem `positionInWindow` kopie.
- **Odkud zpráva vyjíždí, hlásí zpráva sama při dlouhém stisku** (`onMenuAnchor`, souřadnice v okně).
  Rám drží `LayoutCoordinates` v obyčejném poli, ne ve stavu — zápis stavu při každém layoutu
  by položku rekomponoval.
- **Zpráva se do pohledu VYSUNE, nabídka je VŽDY POD NÍ** (`placeMenuMessage`, testy
  `MenuMessagePlacementTest`). Zpráva zasahující pod hlavičku nebo pod pole vyjede tak, aby nad
  ní byl pruh reakcí a pod ní nabídka. **Vysoká zpráva se zmenší** (nejvýš na `MIN_MESSAGE_SCALE`
  0,6, menší text nejde číst), a **když se nevejde ani tak, ořízne se** a dole vybledne — vidět je
  začátek, podle kterého se pozná; celý obsah je v seznamu. Dokud se vysoká zpráva jen vysunula,
  nabídka se nevešla pod ni ani nad ni a skončila PŘES její začátek i přes pruh reakcí.
- **Let, zmenšení i ořez jdou z jednoho průběhu 0 → 1** (`progress`), takže se zpráva zmenšuje
  a ořezává plynule a zpátky zase dorůstá. Zmenšuje se k té straně, u které stojí, a nahoře
  zarovnaná; ořez je rámeček s výškou viditelné části, uvnitř zpráva v plné výšce.
- **Plný výběr reakcí je STANDARDNÍ `ModalBottomSheet`** (`ReactionPickerSheet`) bez vlastního
  závoje (`scrimColor = Transparent`) — ztmavení už dělá nabídka pod ním a pruh reakcí i zpráva
  nad sheetem musí zůstat vidět. Bez napůl rozbaleného stavu a s mřížkou pevné výšky, jako výběr
  samolepek. Ve starém sheetu nešlo ťuknout na emoji (podezřelý byl `FlowRow` bez scrollování
  a napůl rozbalený stav); tady ťuknutí funguje, ověřeno na zařízení.
- **Závoj rozostřuje, neztmavuje** (Haze, `hazeSource` na Scaffoldu konverzace, `hazeEffect`
  na závoji). Compose sám umí rozostřit jen VLASTNÍ obsah (`Modifier.blur`, i s přechodem od
  1.13); rozostřit to, co leží POD vrstvou, umí Android až od 17 QPR2
  (`RenderNode.setBackdropRenderEffect`). Haze obsah pod vrstvou zaznamená do vlastní grafické
  vrstvy a vykreslí rozostřený, na Androidu 12+ i na iOS. **Jde to jen proto, že je nabídka
  ve stejném okně** — z `Popup` (vlastní okno) by Haze na Scaffold nedosáhl.
- **Poloměr 12 dp, ne výchozích 20–24.** Při 24 dp je z konverzace kaše a nepozná se ani
  hlavička, a ta má zůstat rozpoznatelná (viz horní mez nabídky). Rozostření odsouvá do pozadí
  samo, takže ztmavení kleslo ze 45 % na 20 %. **Kde rozostření není (Android 11 a starší),
  kreslí Haze `fallbackTint`**, a ten je nastavený na dřívější závoj — o nic se nepřijde.
- **Závoj se objevuje průhledností, poloměr se neanimuje.** Změna poloměru znamená nový
  `RenderEffect` v každém snímku; prolnutí ostrého a rozostřeného obrazu vypadá skoro stejně
  a nic nestojí. **Průhlednost jde přes `graphicsLayer`, ne přes `alpha(…)` ve stylu:** styl je
  v Haze 2 neměnný, takže by se v každém snímku animace musel skládat znovu — a čtení animované
  hodnoty v kompozici by rekomponovalo celou vrstvu nabídky.
- **Haze 2 (`haze` + `haze-blur`, vždy stejná verze), vstup `HazeInput.Sources`.** Dokumentace
  doporučuje `Backdrop`, ale ten bez experimentálního příznaku stejně spadne na `Sources`
  a s ním by se na Androidu 17 QPR2 tiše přepnul na nativní cestu, podle autora zatím dražší.
  Dvojka nezaznamenává zdroj, dokud ho žádný efekt nečte — `hazeSource` na Scaffoldu tedy se
  zavřenou nabídkou nic nestojí (v 1.x se konverzace kreslila do vrstvy pořád).
  **Kotlin projektu musí být ≥ tomu, ze kterého je Haze publikovaná** (2.0 → 2.4.20) — stejná
  podmínka jako u TDLib wrapperu. Neimportuje se `haze-blur-materials`: styl je pár řádků
  (`scrimStyle`) a modul by táhl material3 v jiné verzi.
- **Nabídka akcí před sheetem NEMIZÍ.** Sheet ji jen překryje a klikat se na ni nedá, protože je
  modální; je to pořád táž otevřená nabídka. Dřív se schovávala (`if (!expanded)`), zmizela
  natvrdo a po zasunutí sheetu bleskově naskočila.
- **Spodní mez je horní hrana vstupního pole, ne navigační lišta** (`contentBottom`, obrazovka ho
  měří na `bottomBar`). Pole leží přes seznam, takže zpráva vysunutá jen nad navigační lištu
  skončila pod polem. Kopie zprávy se ořezává mezi hlavičkou a polem, aby přes ně nepřeletěla.
- **Otevření nabídky schová klávesnici** (`LocalSoftwareKeyboardController.hide()`, fokus pole zůstává).
  S klávesnicí se na menším telefonu mezi hlavičku a pole nevešla ani samotná nabídka — a zpráva
  vyšla se zápornou výškou: `Size(804 x -2) is out of range`, pád aplikace. Tak to dělají i Telegram
  a Google Zprávy. **Na velkém emulátoru se to nereprodukuje**, místa je dost; ověřuje se na
  zmenšeném displeji (`adb shell wm size 1080x1700`, pak `wm size reset`).
- **Poloha zprávy je FUNKCE čtená každý snímek** (`onMenuAnchor(() -> Rect?)`), ne hodnota
  z okamžiku stisku. Když zmizí klávesnice, seznam se posune — nabídka musí vyjet i dosednout
  tam, kde zpráva je teď.
- **V těsném okně zůstane zpráva vidět** aspoň `MIN_MESSAGE_VISIBLE` (72 dp) a nabídka dostane
  strop výšky a posouvá se. Nabídka smí sahat až k navigační liště (vstupní pole je pod
  závojem), zpráva jen nad pole. Výšky se ve vrstvě navíc ořezávají na nulu — pružina přestřelí.
- **Horní mez je spodek hlavičky chatu, ne stavová lišta** (`contentTop` ze
  `ConversationItemScope`, obrazovka ho měří na seznamu). Vysunutá zpráva ani pruh reakcí nesmí
  hlavičku překrýt — ztratilo by se povědomí, s kým je chat otevřený. Google Zprávy to dělají stejně.
- **Rozvržení nabídky se počítá z CÍLOVÉ polohy zprávy, ne z té, kde právě je.** Dokud se
  počítalo z aktuální polohy, pruh reakcí se v prvních snímcích (než je snímek zprávy hotový)
  nevešel nad zprávu, šel pod ni a pak přeskočil nahoru. Teď se o umístění rozhodne jednou
  a pruh i nabídka dojedou se zprávou (`travel`).
- **Past: `Modifier.clip(shape)` musí být PŘED `combinedClickable`.** `Surface` si tvarem ořezává
  jen svoje pozadí, a to až za modifikátory, které dostane zvenku — vlnka dlouhého stisku se tedy
  kreslila do obdélníku a přetékala přes zaoblená nároží bubliny.
- **Bez pruhu reakcí se pruh nepřesouvá** (`placeMenu`). Podmínka „pruh se nevejde nad zprávu“
  platila i s nulovou výškou pruhu, když zpráva stála u horní meze — tedy u každé vysoké zprávy
  zmenšené k horní mezi v chatu bez reakcí. Nabídka se tím posunula o mezeru níž, pod zprávu se
  nevešla, odskočila nad ni a ořízla se k horní mezi: přes zprávu. Test
  `bezPruhuReakciJeNabidkaPodZmensenouZpravou` prochází zprávy výšku po výšce.
- **Výšky obou kusů jsou konstanty, ne měření.** Kreslíme si je sami, takže je známe předem —
  ušetří se tím snímek, ve kterém by nabídka poskočila na správné místo.
- **Výška nabídky se počítá z UKÁZANÝCH položek, ne z kandidátů.** Blok nabízí kandidáty a server
  z nich část zakáže; s počtem kandidátů visela nabídka nad zprávou o řádek výš za každého
  zakázaného. Položky se proto sestaví jednou a z nich se počítá výška i kreslí nabídka.
- **Nabídka se zarovnává k hraně BUBLINY, pruh reakcí ke kraji obrazovky.** Nabídka má pevnou
  šířku, takže může vyrůstat od zprávy; pruh se šesti emoji je tak široký, že by se k bublině
  stejně nevešel.
- **Příznaky „co se smí" se načítají až při otevření nabídky.** TDLib je ve zprávě neposílá,
  jsou za samostatným `getMessageProperties` — načítat je dopředu by znamenalo dotaz na každou
  zprávu v historii kvůli nabídce, kterou uživatel skoro nikdy neotevře. Načítají se **současně**
  s nabídkou emoji, ne sériově.
- **Co server nedovolí, se nenabízí.** Položka, která skončí chybou, je horší než položka, která
  tam není. Když se příznaky nepodaří zjistit, nabídne se odpověď a kopírování (neškodné),
  mazání ne.
- **Kopírování se řídí `canBeSaved`.** Kanál si může obsah chránit; pak se z něj nesmí vynášet
  ani text do schránky.
- **Výběr části textu je SHEET z nabídky, ne výběr v bublině** (`SelectTextSheet`).
  `SelectionContainer` zahajuje výběr dlouhým stiskem, a ten v konverzaci už patří nabídce nad
  zprávou; kdyby se o gesto dělily, jedna by přestala fungovat — a nabídka je ta častější.
  Text v sheetu je holý (`copyableText`), ne `RichText`: odkazy mají vlastní klikání a se
  `SelectionContainer` by se o gesta praly. Kopírování obstará systémová nabídka nad výběrem,
  vlastní tlačítko by jen zdvojovalo, co platforma umí sama.
- **Na desktopu se vybírá přímo v bublině** (viz „Výběr textu myší v bublině"); sheet a výběr
  v kopii v nabídce zůstávají pro dotyk.
- **„Vybrat text" stojí na stejném právu jako „Kopírovat"** (`canCopy`). Chráněný obsah nesmí
  ven ani po kouskách a bez textu není co vybírat; obojí hlídá test.

### Skupiny a „Další"

Nabídka byla jeden plochý seznam a u běžné cizí zprávy ve skupině měla i 17 řádků (přes 800 dp),
víc, než se pod zprávu vešlo. Teď jsou položky ve **skupinách M3 Expressive** (`DropdownMenuGroup`,
stejný vzhled jako `ExpressiveMenu`) ve **dvou úrovních**: nahoře, kvůli čemu se nabídka u zprávy
otevírá, zbytek pod „Další". Návrh i varianty prošly náčrtem s uživatelem.

- **Kam položka patří, říká `MessageMenuAction.slot`** (`MenuSlot`, exhaustivní `when`): nová akce
  bez místa se nepřeloží. Pořadí skupin dává pořadí `MenuSlot`, uvnitř skupiny pořadí kandidátů
  z `menuActions`. Rozdělení dělá čistá funkce `arrangeMenu` (testy `MessageMenuLevelsTest`).
- **Nahoře:** hlavička, hlavní akce (Upravit u vlastní, Odpovědět, Kopírovat, Přeposlat, Přeložit
  u cizojazyčné, Sdílet a Uložit jako… u souboru, Do oblíbených u samolepky), akce ankety, nálezy
  v textu (nejvýš tři řádky), „Další" a Smazat. **Pod „Další":** Vybrat text, Shrnout, Vysvětlit;
  Záložka, Připomenout, Připnout; Vybrat víc zpráv; Nahlásit.
- **Pevná pravidla, ne pořadí podle četnosti.** Přeskládávání podle používání by rozbilo svalovou
  paměť; co je nahoře, se řídí jen druhem zprávy a právy od serveru.
- **Informace jsou hlavička**, ne řádek: ikona Informací, čas a stav doručení, ťuknutím sheet
  Informace. Podrobnosti o doručení člověk hledá právě u času. Ušetří to řádek.
- **Ikona VPŘEDU, ne šipka vzadu.** Text v řádku `DropdownMenuItem` nemá váhu: dlouhé datum
  („9. října 2025, 8:53 · Přečteno") srazilo koncovou šipku na nulovou šířku a zmizela (viděno
  na snímku z `runComposeUiTest`). Ikona vpředu má místo vždycky.
- **Nevratné akce zůstávají nahoře** ve vlastní skupině, i Smazat odpověď ankety — mazání se nehledá.
- **Jediná položka pod „Další" jde nahoru.** „Další" a pak zpět kvůli jedné položce jsou dva kroky
  navíc a nahoře zabere tentýž řádek.
- **Telefon: „Další" vymění obsah na místě** (`AnimatedContent`, posun do strany a prolnutí),
  první řádek je šipka zpět. Systémové zpět vede z „Další" o úroveň výš, ne pryč. Kaskáda do
  strany na telefonu nejde: vedle nabídky široké 220 dp místo není a material3 by ji položil přes ni.
- **Desktop: „Další" se otevře do strany** po najetí myší nebo kliknutím (`submenusCascade`).
  Material3 1.12.0-alpha03 na to nemá komponentu, jen vzor (`MenuWithCascadingMenusSample`, KDoc
  `DropdownMenuPopup` na něj odkazuje): vnořený `DropdownMenuPopup` s `MenuAnchorPosition.End`
  v `Box` s položkou, `PopupProperties(focusable = false)` a TENTÝŽ `interactionSource` pro řádek
  i podnabídku, takže cesta myší k podnabídce ji nezavře. Hlavní nabídka zůstává ve vrstvě.
- **Najetí na podnabídku se hlídá na CELÉM jejím okně, ne na skupinách** (`hoverable` v modifikátoru
  vnořeného `DropdownMenuPopup`). Podle vzoru dostávaly sdílený `interactionSource` skupiny, jenže
  `DropdownMenuGroup` má `hoverable` jen na své ploše: přejetí mezery mezi skupinami vyslalo `Exit`,
  podnabídka otevřená najetím (ne kliknutím) dostala `expanded = false`, začala se zavírat a v další
  skupině se zas otevřela — probliknutí na každé mezeře. Hlavní nabídky se to netýká, její otevření
  na najetí nezávisí. Týkalo se obou míst se vzorem: `SubmenuItem` v `ExpressiveMenu` (⋮ v hlavičce)
  i „Další" nad zprávou (`MessageActionMenu`).
- **Nabídka dostane výšku VYŠŠÍ z obou úrovní**, ne té, která je vidět. Přepnutí úrovně by jinak
  nabídku natáhlo pod prstem a s ní by poskočila i zpráva, která jí uvolňuje místo. Obsah se drží
  strany u zprávy (nad zprávou dole, pod ní nahoře) a roste od ní pryč; prázdný zbytek rezervy
  dotyky nechytá, ťuknutí do něj zavře nabídku jako ťuknutí do závoje.
- **Výška položky je PEVNÁ (44 dp), svislé odsazení obsahu nulové.** `DropdownMenuItem` má jinak
  odsazení 12 dp nahoře i dole kolem textu, takže výška roste s velikostí písma — a nabídka se
  rozmisťuje z konstant (`menuLevelHeight`), ne z měření. Hodnoty skupin jsou z material3
  (odsazení 2 dp, mezera 2 dp); `DropdownMenuGroupVerticalPadding` je interní, proto vlastní konstanta.
- **Pozor při bumpu material3:** v alpha03 má `DropdownMenuItem` šipku v parametru `trailingIcon`,
  novější androidx ho přejmenoval na `trailingContent`.

### ⋮ v hlavičce konverzace a jeho „Další"

S akcemi nad chatem (`ChatActions`, přešly z ⋮ profilu) měla ⋮ v hlavičce konverzace v soukromém
chatu s kontaktem až 18 řádků v pěti skupinách. Teď má dvě úrovně jako nabídka nad zprávou
(`ConversationMenu`), v soukromém chatu nahoře osm řádků:

- **Nahoře:** Přepnout chat; Hledat, Přejít na datum, Shrnout, Zobrazit jako chaty / témata;
  Ztlumit ▸ s běžnými akcemi nad chatem (`ChatActionGroups.main`: Upravit, Přidat členy); „Další ▸";
  nevratné akce (Vymazat historii, Ukončit tajný chat, Smazat / Opustit). Mazání se nehledá,
  zůstává nahoře.
- **Pod „Další":** `ChatActionGroups.secondary` — odkaz, QR kód a sdílet kontakt; tajný chat
  a plocha; návrhy fotky a data narození; úprava a přidání / odebrání kontaktu — a nakonec
  Nahlásit se Zablokovat. Zablokovat není nevratné, pravidlo o mazání se ho netýká.
- **Ztlumit je podnabídka s dobami** (`MUTE_OPTIONS`, tytéž jako v seznamu chatů a v profilu),
  ztlumený chat má jen „Zapnout zvuk" jedním ťuknutím. Dřív to byl přepínač bez doby.
- **Přepnout chat zůstává nahoře** i se dvouřádkovou nápovědou: je tam hlavně proto, aby se člověk
  dozvěděl o podržení šipky zpět, a pod „Další" by ho nenašel.
- **Podnabídky umí `ExpressiveMenu` sama** (`MenuAction.submenu`, jedna úroveň), ne jen nabídka nad
  zprávou: telefon vymění obsah na místě se šipkou zpět, desktop otevře podnabídku do strany
  (`submenusCascade`, tentýž vzor jako výš). Řádek se skládá přes `submenuAction`, která prázdnou
  podnabídku zahodí a jedinou položku dá rovnou nahoru (testy `SubmenuActionTest`).
- **Zpět z podnabídky:** okno nabídky (`PopupLayout`) má vlastní dispečer navigačních událostí
  (`NavigationEventDispatcherOwner`, ověřeno `javap` nad ui-android 1.13.0-rc01) a jeho zavření je
  v něm zaregistrované jako handler. `NavigationBackHandler` uvnitř obsahu nabídky se registruje
  později, takže má přednost: zpět vede z podnabídky nahoru a nabídka zůstane otevřená (ověřeno
  na emulátoru). Ťuknutí mimo nabídku ji zavře celou.
  - **Pád „This input is not added to any dispatcher" při gestu zpět v podnabídce** (Crashlytics,
    0.4.17, Android 16; hlášeno uživatelem: ⋮ → podnabídka → gesto zpět). Vstup gesta okna nabídky
    (`OnBackInvokedOverlayInput`) se při zavření okna odpojí od dispečera (`PopupLayout`:
    `onDetachedFromWindow` → `removeInput`) a odregistruje systémový callback. Běží-li zrovna
    gesto, systém mu ho dojede jako zrušené — pružinou `BackProgressAnimator`, která dál volá
    `onBackProgressed` — a `NavigationEventInput` do 1.1.x na odpojeném vstupu hodil
    `IllegalStateException` přímo z `Choreographer`u. Upstream b/515890298, opraveno
    v navigationevent 1.2.0-alpha01 (událost na odpojeném vstupu zahodí). Activity 1.13 i Compose
    ui 1.13.0-rc01 tahají 1.0/1.1, proto je 1.2.0 v `:client:shared` výslovně; constraint knihovny
    zvedne i `navigationevent-compose`. **Až to dorovnají activity a Compose, řádek může pryč.**
    **Okno zavře dotyk, kterým gesto začíná.** Gesto zpět startuje u okraje obrazovky, tedy MIMO
    okno nabídky, a to dotyk mimo sebe bere jako ťuknutí vedle (`dismissOnClickOutside`) dřív, než
    systém pozná gesto. V logu je to `startBackNavigation`, hned za ním `Navigation window gone`
    (callback okna `null`) a `onBackNavigationDone … triggerBack=false`. Totéž od pravého okraje:
    nabídka u ⋮ k němu nedosahuje. Na emulátoru (`Plume_Barvy`, Android 16, navigace gesty,
    ⋮ → Další v Notifikátoru, `input swipe 1 1300 600 1300 600`) build s 1.1.1 spadl prvním gestem
    s trasou shodnou s Crashlytics; s 1.2.0 deset gest (dokončená, zrušená, rychle po sobě,
    z hlavní úrovně i od pravého okraje) bez pádu. Oprava pádu platí pro každé okno s vlastním
    dispečerem (`Popup`, `Dialog`, sheet). Že gesto zavřelo nabídku celou, řeší další odrážka.
    **Hodinky mají řádek taky** (`:client:wearApp` na `:client:shared` nezávisí a bral by 1.0
    z activity); televize ne, zpět je tam klávesa bez průběhu gesta.
- **Dotyk mimo nabídku s úrovněmi ji zavírá až PUŠTĚNÍM prstu** (`LeveledMenuPopupProperties`
  s `dismissOnClickOutside = false` a `CloseOnTapOutside` v obsahu okna, `core/ui/MenuPopup.kt`).
  Jinak by gesto zpět, které začíná mimo okno, zavřelo celou nabídku místo o úroveň výš (viz
  odrážka výš). Fokusovatelné okno bez `FLAG_NOT_TOUCH_MODAL` dostává všechny dotyky na
  obrazovce, i mimo svůj rámeček; ty, které obsah nevzal, dojdou na kořen okna (`PopupLayout`)
  a posluchač dotyku na něm je dřív než jeho `onTouchEvent`. Stisk mimo si podrží, zavře až
  při UP; vezme-li si dotyk systém (`pilferPointers` gesta zpět), přijde CANCEL a nabídka zůstane,
  takže gesto dojde k `NavigationBackHandler` podnabídky. Jen nabídky s podnabídkami na místě
  (telefon): ostatní gesto zavře tak jako tak a stisk mimo je zavírá dál při DOWN jako
  `PopupWindow`. Nabídka nad zprávou to nepotřebuje — je to vrstva v hlavním okně a závoj
  zavírá `detectTapGestures`, tedy až při puštění a ne po zrušeném dotyku.
  **Ověřeno na emulátoru** (`Plume_Barvy`, Android 16, navigace gesty, Notifikátor): gesto
  z ⋮ → Další od levého (`input swipe 1 1300 600 1300 600`) i od pravého okraje vede na hlavní
  úroveň, z hlavní úrovně nabídku zavře; gesto za práh a zpět k okraji (`input motionevent`,
  `triggerBack=false`, callback má „Vyskakovací okno") nechá podnabídku otevřenou; klávesa zpět
  vede o úroveň výš a pak zavře; ťuknutí mimo nabídku (i z podnabídky) ji zavře. Tah mimo
  nabídku kratší než práh gesta (40 px) ji zavře taky — systém ho nevzal, je to ťuknutí vedle.
  Nabídka nad zprávou (Další → gesto) šla o úroveň výš i předtím. Bez pádu, pid stejný.
- **Okno nabídky má velikost NEJVĚTŠÍ úrovně** (`LargestLevelSize`), ne té, která je vidět.
  Okno `Popup` na Androidu je `WRAP_CONTENT` a jeho poloha se po změně velikosti dopočítá až
  o snímek později. Dokud se šířka při přepnutí úrovně animovala (`SizeTransform`), měnilo okno
  velikost v každém snímku: obsah byl oříznutý a posunutý vůči ⋮ a při zvětšení probleskl na
  okraji okna tmavý pruh — uživatel to hlásil z telefonu jako „podivné probliknutí". Úrovně se
  proto složí ještě jednou jen kvůli změření (neumístěné: nekreslí se, dotyky ani čtečka je
  nevidí), viditelná se drží strany u kotvy (`transformOrigin` pozicovače, čte se až při
  umístění) a ťuknutí do prázdné rezervy nabídku zavře. Vedlejší efekt: podnabídka je stejně
  široká jako hlavní úroveň.
- **Příchozí úroveň naskočí rychle (`fastEffects`), odchozí pod ní mizí pomaleji
  (`defaultEffects`) a bez posunu** — obráceně než u běžných přechodů. Skupiny jsou neprůhledné
  plochy; se stejně rychlým prolnutím byly v půli obě napůl průhledné a skrz nabídku prosvitly
  tmavé bubliny konverzace (podle pružin `AppMotion` až ~24 % pozadí, takhle ~7 %). Posunutá
  odchozí úroveň navíc odkryla pruh pozadí na kraji okna.
- **Ověřeno záznamem obrazovky po snímcích** (Pixel_10_Pro_Fold, `animator_duration_scale 5`,
  `screenrecord` + `ffmpeg -fps_mode passthrough` a dlaždice ořezu nabídky): emulátor nahrává
  jen ~10 snímků/s, jemné prolnutí se tak posoudí jen na telefonu.
- **Úroveň při zavírání se drží** (`closingFrom`): nabídka dojede v podnabídce, ze které se
  zavírala, místo aby během mizení sjela zpátky nahoru. Nová nabídka začíná vždycky nahoře
  (`remember(expanded)`).
- **⋮ profilu, který stojí sám, zůstává jedna úroveň**, jen ve skupinách podle `ChatActionGroups`:
  do profilu se kvůli těmhle akcím chodí a je jich tam míň (bez hledání, ztlumení a mazání).

### Citace z nabídky

Text **kopie zprávy v nabídce jde označit** (dlouhým stiskem na slovo, pak úchyty). S označeným
úryvkem se „Odpovědět" přejmenuje na **„Citovat"** a odpověď pak míří jen na úryvek
(`InputMessageReplyToMessage.quote`); „Kopírovat" zkopíruje jen úryvek. Tak to dělá i Telegram
na iOS. Dlouhý stisk v SEZNAMU dál otevírá nabídku — o gesto se nedělí, výběr začíná až v kopii.

- **Sledovat výběr jde veřejným API**: Compose 1.12 má `SelectionContainer(state = SelectionState)`
  a `SelectionState.selectedTexts` je snapshot stav, takže nabídka se přejmenuje hned při tažení
  úchytu (`derivedStateOf`). Ověřeno `javap` nad `foundation-desktop-1.12.0`, bez opt-inu.
- **Položka se PŘEJMENUJE, nepřibývá** (`MessageMenuAction.presentation(menu, selection)`,
  `withSelection`). Výška nabídky se počítá z ukázaných položek, takže položka navíc by nabídku
  pod prstem natáhla; zašedlé položky jinde v nabídce nejsou.
- **Citovat jde jen text TÉHLE zprávy** (`quoteSelection`, testy `QuoteSelectionTest`). Kopie
  nese i jméno odesílatele, značku přeposlání a hlavičku citace nad odpovědí, a výběr přes ně
  vrací víc kusů; bere se nejdelší kus, který v textu zprávy je. Označený úryvek z hlavičky
  citace (text JINÉ zprávy) nechá „Odpovědět" být.
- **Kopie dostává scope, který akce zahazuje** (`InertItemScope`). S označitelným textem na ni
  jdou dotyky, a ťuknutí na fotku, odkaz nebo citaci by z nabídky otevřelo prohlížeč, web nebo skok.
- **Zavírání ťuknutím se NESMÍ ptát na spotřebování.** `SelectionContainer` si ťuknutí bere i bez
  výběru, takže s `waitForUpOrCancellation` nešla nabídka zavřít ťuknutím na zprávu (ověřeno na
  emulátoru). Rozhoduje jen: byl výběr při dotyku, jak dlouho prst ležel, jestli ujel.
- **Během označování pruh reakcí zmizí.** Systémová lišta výběru (Kopírovat, Vybrat vše, Přeložit)
  se kreslí nad označeným textem, tedy přesně přes pruh reakcí.
- **Označovat jde jen s `canCopy`** — chráněný obsah nesmí ven ani citací přes úryvek.
- **Barvy výběru podává plocha bubliny, ne `SelectionContainer`** (`BubbleSurface`,
  `MessageBodyScope.selectionColors`). Výchozí podklad výběru je `primary` s alfou 0,4 — na
  odchozí `primary` bublině tedy barva na barvě a označený úsek nebyl vidět vůbec. Podklad si
  `BasicText` čte z `LocalTextSelectionColors` SÁM, v místě textu, takže ho jde podat až na
  ploše, kde text leží. Pravidlo je tatáž `accentOn` jako u akcentu: `primary`, dokud je na
  bublině vidět, jinak barva popředí bubliny.
- **Úchyty výběru nastavuje nabídka, kolem `SelectionContainer`** — čte je kontejner, ne text.
  Visí přes spodní okraj bubliny, takže se musí odlišit od bubliny I od plochy konverzace
  (`distinctOnBoth`, testy `AccentColorTest`): `primary`, dokud má proti oběma aspoň 3 : 1
  (WCAG pro netextové prvky), jinak z `inversePrimary` / `onSurface` ta s lepším horším
  kontrastem. Pevná náhrada nevyjde v obou režimech: u odchozí zprávy vyhraje v tmavém
  `inversePrimary` (bublina světlá, plocha tmavá), ve světlém `onSurface`. Barvu bubliny
  sdílí nabídka s rámem přes `bubbleColorFor`. **Každá nová plocha v barvě bubliny jde přes
  `BubbleSurface`**, ne přes holý `Surface(color = bubbleColor)` — jinak na ní výběr zmizí znovu.
- **Formátování úryvku se MUSÍ přenést** (`quoteInput`, testy `ReplyQuoteTest`). TDLib: tučné,
  kurzíva, podtržení, přeškrtnutí, spoiler a vlastní emoji „must be kept in the quote". Repository
  si proto přečte původní zprávu (`getMessage`, lokální), entity ořízne na úryvek a posune.
  Odkazy, zmínky a kód do citace nepatří a odpadnou.
- **`position` je jen odhad** („approximate" v dokumentaci TDLib); repository si místo dohledá
  kolem něj, pak kdekoli. Úryvek, který v textu není, znamená odpověď na celou zprávu, ne chybu.
- **Strop 1024 znaků** (`MAX_QUOTE_LENGTH`, server `message_reply_quote_length_max`): delší výběr
  se zkrátí na začátek, i ten je platný úryvek.

#### Citace z článku

Z článku (`MessageRichMessage`) se cituje stejně — označením v kopii a „Citovat" — ale TDLib
chce úryvek jinak (`inputTextQuote.rich_texts`, TDLib 1.8.69; `articleQuoteInput`
v `core/telegram/ArticleQuote.kt`, testy `ArticleQuoteTest`). Dřív se `rich_texts` posílalo
prázdné, z článku nebylo co vzít (`quotableText` u něj vrací `null`) a odpověď mířila na celý
článek.

- **Citace je po kusech článku, ne jeden text.** Jeden `RichText` za každý citovaný text článku
  (odstavec, nadpis, položka, buňka, popisek, podpis citace), v pořadí; krajní smějí být
  useknuté, prostřední celé; nejvýš 32 kusů a 1024 znaků. `text` TDLib u neprázdných `rich_texts`
  ignoruje — nese úryvek, jak ho vidí uživatel (koncept citaci ukáže stejně).
- **Bublina kreslí článek jako JEDEN text** (odrážky, volné řádky, „[Fotka]"), takže se výběr
  převádí zpátky: průchod `RichWriter` u každého citovatelného textu zapíše jeho rozsah
  (`QuotableSpan`, `toRichQuoteSource`), repository článek převede znovu se STEJNÝMI slovy za média
  (`richMediaLabels`) a z dočteného celého článku, když ho bublina ukazuje (`cachedFullArticle`),
  a výběr rozřízne. Co leží mimo texty (odrážka, „[Fotka]", oddělovač buněk), odpadne.
- **`position` se u článku počítá jinak** než v textu bubliny: v textu ze VŠECH citovatelných
  textů spojených koncem řádku (dokumentace TDLib). Ověřeno serverem: úryvek za nadpisem „Test
  citace z článku" (20 znaků) a „První odstavec má " měl `position: 39`.
- **Formátování jen povolené**: tučné, kurzíva, podtržení, přeškrtnutí, spoiler, indexy, datum,
  vlastní emoji a vzorec (`quoteSlice`). Odkaz, kód, zmínka zůstanou jen jako text. Vlastní emoji
  a vzorec se citují celé, i když výběr zasáhne jen jejich kus.
- **Došlá citace z článku má `textQuote.text` prázdný** a úryvek nese v `rich_texts`; Plume ho
  spojí koncem řádku (`quoteText`). Bez toho se citace z článku kreslila jako odpověď na celou
  zprávu (prázdný text citace = „necitováno").
- **Citovatelné texty Plume zná, jak je kreslí bublina** — bloky, které bublina nekreslí (kotva,
  tlačítka, mapa, vložená stránka) ani blokový vzorec mezi ně nepočítá. Kdyby je TDLib počítal,
  posune se `position` u úryvku za nimi (server ji zatím přijal).
- **Ověřeno na emulátoru a serverem** (článek od testovacího bota `sendRichMessage`, odpověď
  z Plume): výběr přes tučné slovo, odkaz a první položku seznamu; Bot API u odpovědi vrátilo
  `quote.rich_texts` se dvěma kusy (tučné zachované, odkaz jako text, odrážka pryč)
  a `position: 39`; Plume citaci v odpovědi kreslí úryvkem. **Neověřeno:** citace přes médium
  s popiskem a tabulku, dočtený celý článek, iOS a desktop.
- **Ověřeno na emulátoru (Fold, složený) i na serveru**: Bot API u odeslané zprávy vrátilo
  `quote: {text, position: 24, is_manual: true}`; odpověď bota s `reply_parameters.quote` se
  nakreslila s úryvkem; koncept s citací přežil odchod z chatu.
- **Schránka je vlastní `expect`/`actual`, ne Compose API.** `LocalClipboardManager` je zastaralý
  a jeho náhrada pracuje s `ClipEntry`, což je `expect class` bez společné továrny na text —
  v commonMain se prostě nedá vyrobit.
- **Prázdná nabídka emoji není chyba.** V Uložených zprávách Telegram místo reakcí používá tagy;
  dřív se kvůli tomu nabídka neotevřela vůbec a nešlo ani odpovědět. Teď se jen nevykreslí pruh.
- **Rozhoduje HIERARCHIE, ne to, kolik se toho má vejít.** Položka nabídky je jednorázová akce:
  nabídku ukončí a co si otevře, je samostatná věc — „Informace" je modální sheet a funguje
  správně, včetně zkopírování odkazu. Plný výběr reakcí je proti tomu **podnabídka tlačítka „+"**
  v pruhu rychlých reakcí, takže patří DOVNITŘ plovoucí nabídky. Sheet nad ní z podnabídky dělal
  něco, co ukončí nabídku, ke které pořád patří.
- **Nad sheetem zůstává pruh rychlých reakcí i vybraná zpráva** (nabídka akcí pod sheetem viz výš).
  Z pruhu je pořád vidět, čeho se výběr týká a co je už použité. Pruh zůstane
  u zprávy, dokud se nad sheet vejde, jinak se posadí těsně nad něj — a posun se animuje, aby to
  nevypadalo jako přeskládání. Rozvržení počítá `reactionSheetLayout` (testy `ReactionSheetTest`),
  čistá funkce mimo composable jako `photoFrame`: samý hraniční případ (zpráva dole, nahoře,
  nízké i vysoké okno). Počítá se i se sbaleným sheetem — při odjezdu `expanded` už neplatí
  a výška by mu pod rukama skočila na podlahu.
- **Smazaná zpráva se ze seznamu neodstraňuje ručně.** TDLib pošle `UpdateDeleteMessages` a ten se
  už zpracovává; předběhnout server by znamenalo riskovat, že zpráva zmizí z obrazovky a na
  serveru zůstane.

## Akce po najetí myší

Na zprávě pod kurzorem se na volné straně bubliny ukáže pilulka s časem, Odpovědět a ⋮
(`MessageHoverActions`). ⋮ otevře tutéž nabídku jako podržení nebo pravé tlačítko. Na desktopu
se čas ani odpověď jinak nedaly najít: v bublině čas není a obojí je tah (časy doleva, odpověď
doprava), na který myší nikdo nepřijde. Vybraná varianta ze dvou (náčrt s uživatelem): jen
zpráva pod kurzorem, ne časy u všech — konverzace při přejíždění myší nebliká a nic se
neposouvá; časy u všech dál ukáže tah doleva.

- **Najetí se hlídá na ŘÁDKU, ne na bublině** (`hoverable` na `Row` v `MessageFrame`). Řádek jde
  přes celou šířku, takže pilulka na volné straně v něm leží a cesta kurzoru k ní ji neschová.
  Dotyk najetí nemá; pero ano (ukáže ji při vznášení, nevadí).
- **Do layoutu nezasahuje** (`outsideBubble`): v `Box` bubliny zabere šířku 0 u spodního rohu
  volné strany a obsah se položí ven, za značky efektu a kontextu. Jinak by se zpráva při
  najetí přeskládala.
- **Z řádku nevyjede.** Široká bublina na úzkém displeji nechá volné straně méně místa, než
  pilulka potřebuje — na emulátoru přetekla za okraj a z času zbylo „12". Při pokládání se
  proto posune dovnitř řádku a kus bubliny překryje; stín (`shadowElevation` 2 dp) ji od bubliny
  oddělí. Souřadnice řádku se čtou až při pokládání (pole, ne stav), takže nic nerekomponuje.
- **Odpovědět jen tam, kam se smí psát** (`ConversationItemScope.canReply`, tentýž `canWrite`
  jako příkazy); `replyTo` by jinde nic neudělal. Akce je `SwipeReply`, tatáž jako u tahu.
- **Ve výběru víc zpráv a u zprávy s otevřenou nabídkou se neukazuje.**
- **Plocha je `secondaryContainer`, ne `surfaceContainerHigh`.** Tu má příchozí bublina, takže
  pilulka vedle ní (a přes ni, když se posune dovnitř) splývala — uživatel ji na desktopu
  nerozeznal. Ikona doručení dostává barvu popředí pilulky a chyba jde přes `accentOn`
  (v paletě se zvýšeným kontrastem je container světlý, viz „Akcent na tónované ploše").
- **Bez minimální dotykové plochy** (`LocalMinimumInteractiveComponentSize` = `Unspecified`)
  a extra malá tlačítka M3 (32 dp): pilulka je jen pro myš a s plochou 48 dp by byla vyšší než
  jednořádková bublina.
- **Ověřeno na emulátoru virtuální myší přes `uinput`** (`EV_REL` + `BTN_LEFT`; `adb input`
  pohyb bez kliknutí neumí). Pozor na zrychlení ukazatele: velké skoky ujedou, kurzor se napřed
  zarazí do rohu (velké záporné posuny) a pak jde po malých krocích (zisk ~3,4 na krok 2–5).
  Snímek se musí udělat, DOKUD zařízení existuje (`uinput … & sleep N; screencap; wait`) —
  po konci skriptu kurzor zmizí a najetí skončí. Pilulka u odchozí ankety (posunutá dovnitř),
  klik na Odpovědět připravil odpověď.
- **Ověřeno na Windows 11** (ladicí běh, skutečná myš, uživatel). macOS neověřený.

## Výběr textu myší v bublině

Na desktopu (`bubbleTextSelectable`, jen JVM) je text zprávy v `SelectionContainer` přímo
v bublině (`MessageText`): tažení vybírá, dvojklik slovo, trojklik odstavec, Ctrl+C kopíruje
a pravé tlačítko nad textem ukáže běžnou textovou nabídku Compose (Kopírovat, Vybrat vše). Jako
v Telegram Desktop. Na dotyku to nejde: výběr tam začíná dlouhým stiskem a ten patří nabídce
nad zprávou (viz „Nabídka nad zprávou").

Aby se výběr nepral s ostatním, se na desktopu v konverzaci vzdalo několik věcí — všechno, co
dřív dělaly, má pilulka po najetí myší (viz „Akce po najetí myší"):

- **Tah myší nezakládá odpověď ani neodkrývá časy** (`detectHorizontalSwipe(mouse = false)`).
  Detektor sám končí, když událost spotřebuje výběr, jenže mimo text (okraj bubliny, prázdný
  řádek) by tah myší dál jel.
- **Ťuknutí na zprávu nic nedělá a stisk nemá vlnku.** Ťuknutí na vlastní zprávu jinak ukáže
  odznak „přečteno" POD bublinou, ten přidá řádek, zpráva poskočí a rozjetý výběr ujede
  (nahlásil uživatel). Stav doručení proto nese pilulka (`DeliveryStateIcon`, tytéž ikony jako
  odznak). Vlnka by blikla přes celou bublinu při každém začátku výběru.
- **Pravé tlačítko na bublině nabídku nad zprávou NEotvírá** (`contextClickable(rightClick =
  false)`) a odkaz v textu nemá vlastní podržení: nad textem patří pravé tlačítko běžné textové
  nabídce, ne naší (přání uživatele — do nabídky nad zprávou vede ⋮ v pilulce). Přílohy, fotky,
  samolepky, ankety a seznamy úkolů pravé tlačítko na nabídku nad zprávou mají dál — výběr
  v nich není.
- **Dvojklik na text vybere slovo**, ne rychlou reakci.
- **⋮ v pilulce dostane vybraný úryvek** (`BubbleTextSelection` → `ShowMenu(selection)` →
  `MessageMenu.bubbleSelection`): „Kopírovat" zkopíruje úryvek, „Odpovědět" je „Citovat",
  stejně jako výběr v kopii v nabídce. Klik na ⋮ výběr nezruší (tlačítko si fokus nebere).
  Stejné právo jako výběr v kopii (`canCopy`); v chatu s chráněným obsahem
  (`protectsContent`) výběr v bublině vůbec není.
  **`protectsContent` se odebírá živě** (`protectedContentUpdates`,
  `updateChatHasProtectedContent`), ne jen při otevření chatu: když správce ochranu zapnul
  s otevřenou konverzací, výběr v bublině zůstal a chráněný text šel zkopírovat, dokud se chat
  neotevřel znovu. Kopírování a přeposílání z nabídky nad zprávou to netrápilo — ta se ptá na
  `getMessageProperties` při každém otevření.
- **Jen text zprávy**, ne náš popis (anketa) a ne kopie v nabídce (`selectableText()` vrací
  `false` pro `InertItemScope`); výběr vždy v jedné zprávě. Text článku po kusech má víc
  `SelectionContainer` a platí první neprázdný.
- **Nabídka Compose pro výběr textu má na desktopu dvě cesty** (`ComposeFoundationFlags
  .isNewContextMenuEnabled`, v 1.12 na desktopu vypnutá → `LocalTextContextMenu.current.Area`).
  Kdyby ji bylo potřeba vypnout, stačí podat `TextContextMenu`, jehož `Area` jen vykreslí obsah.
- Na Androidu ověřeno, že se nic nezměnilo (výběr v bublině není, tah na odpověď funguje).

### Žádost o vypnutí ochrany obsahu

V soukromém chatu, kde protějšek (s Premium) zapnul ochranu obsahu, může druhá strana požádat
o vypnutí. Žádost je servisní zpráva (`MessageChatHasProtectedContentDisableRequested`) a pod
větou má „Odmítnout" a „Povolit" (`ChatMessage.protectionDisableRequest`, `ProtectionRequestNote`,
`processChatHasProtectedContentDisableRequest`).

- **Tlačítka jen u příchozí a nevypršelé žádosti.** Vypršelou Telegram v historii nechá s jinou
  větou, vlastní žádost odpovídat nedává smysl.
- **Povolit jde přes potvrzení** — oba pak smí zprávy z chatu ukládat a přeposílat. Odmítnutí
  je bez dialogu, nic se jím neotevírá.
- **Oznámení se po odpovědi přepne samo** updatem obsahu zprávy; hláška jen potvrdí, co se stalo.
- **TDLib žádost lokálně NEOVĚŘUJE**: `toggle_dialog_has_protected_content` jen zkontroluje,
  že id zprávy je serverové, a pošle `toggleNoForwards` s `request_msg_id` a hodnotou
  `!approve`. Odmítnutí je tedy „zapnout ochranu" — na zprávu, která žádost není, se proto
  tlačítka zkoušet nesmí (pokusný build ověřoval jen vzhled, dialog a Zrušit).
- **Ověřeno na emulátoru pokusným buildem** (příchozí zpráva testovacího bota vykreslená jako
  žádost, necommituje se): věta, Odmítnout / Povolit, potvrzovací dialog, Zrušit. Skutečná žádost
  od protějšku s Premium a odpověď serveru ověřené NEJSOU; logiku odpovědi hlídá
  `ConversationMessageActionsTest`.
- **Ověřeno na Windows 11** (ladicí běh, skutečná myš, uživatel): výběr tažením, Ctrl+C,
  textová nabídka na pravém tlačítku, ⋮ s úryvkem. macOS neověřený.

## Smazání cizích zpráv správcem

Správce supergroupy, který maže zprávy jednoho člena (z nabídky i z výběru), dostane
v potvrzení pod textem volby navíc jako u oficiálních klientů: **Nahlásit spam**, **Smazat všechny
zprávy autora ve skupině**, **Smazat nedávné reakce autora** a **Vyhodit autora ze skupiny**
(`PendingDelete.moderation`, `MessageDeleteDialog`). Kombinují se zaškrtnutím, potvrzuje se tlačítkem Smazat.

- **Co se nabídne, je čistá funkce** `senderModerationRights` (`MemberManagement.kt`, testy
  v `MemberManagementTest`): smazat vše chce právo mazat cizí zprávy (TDLib: „requires
  canDeleteMessages"), smazat reakce TOTÉŽ právo (`deleteAllRecentMessageReactionsFromSender`:
  „requires canDeleteMessages administrator right"), vyhodit totéž pravidlo jako „Vyhodit" nad
  členem (`memberActions`),
  spam rozhoduje server (`MessageProperties.canReportSupergroupSpam` u všech zpráv).
- **Jen u běžného člena a jen u zpráv JEDNOHO autora.** Na vlastníka a správce volby nemíří
  (spammer správcem nebývá a omyl by bolel víc); výběr zpráv od víc lidí je jen mazání.
- **Dočítá se až po otevření dialogu** (`loadSenderModeration`, repository `senderModeration`
  čte zprávy, člena a vlastnosti zpráv) a jen když jde mazat všem — jinak nejde o cizí zprávy
  ve skupině, kde je uživatel správce. Volby proto do dialogu přibudou se zpožděním
  (`animateContentSize`). Prohlížeč médií je nedočítá.
- **Pořadí kroků** (`deleteAsModerator`): nahlášení napřed (zprávy musí ještě existovat), pak
  smazání reakcí (ještě před vyhozením — dokumentace neříká, jestli server maže reakce i tomu,
  kdo už ve skupině není), vyhození (navždy, `revokeMessages = false`), nakonec smazání — všeho od autora
  (`deleteChatMessagesBySender`), nebo jen vybraných zpráv. Selhání jednoho kroku další nezastaví.
- **Ověřeno na emulátoru** (14. 10. 2026, „Plume test moderace", zprávy bota Notifikátor poslané
  přes Bot API): dialog ukázal všechny tři volby, „smazat vše" a „vyhodit" smazaly obě zprávy bota
  a bota vyhodily („Odebral(a) jsi Notifikator"). **Nahlášení spamu se nezkoušelo** — nahlásilo by
  testovacího bota doopravdy.
- **Smazání z výběru ověřené taky** (14. 10. 2026, build z `main` po sloučení): tři vybrané
  zprávy bota → „Smazat 3 zprávy?“ s „Autor zpráv: Notifikator“ a všemi třemi volbami; jen se
  zaškrtnutým „Vyhodit“ zmizely právě vybrané zprávy (`deleteMessages`, ne `…BySender`) a bot byl
  vyhozený. Volby dočte `deleteSelection` ve ViewModelu (`loadSenderModeration`), ne výběr sám.
- **Smazání reakcí ověřené** (15. 10. 2026, „Plume test moderace"): bot přes Bot API
  (`setMessageReaction`) dal 👍 na svou zprávu, pak se smazala jiná jeho zpráva jen se
  zaškrtnutým „Smazat nedávné reakce autora". **Reakce nezmizí hned, ale za pár vteřin**: update
  o reakcích přijde až s obnovou zobrazených zpráv, ne jako odpověď na volání. Kdo to bude ověřovat
  znovu, ať počká, než usoudí, že to nefunguje. Funguje jen v supergroupě — dialog volby navíc
  v základní skupině nenabízí vůbec, i když TDLib smazání reakcí umí i tam.

## Překlad zprávy

„Přeložit" v nabídce nad zprávou otevře sheet s překladem do jazyka aplikace
(`translateMessageText`, `TranslationSheet`, `MessageMenuAction.Translate`).

- **Sheet, ne náhrada textu v bublině**, jako u oficiálního Android klienta. Překlad je
  jednorázové nahlédnutí; v bublině by se musel pamatovat u každé zprávy a přežít úpravu.
- **Stojí na témže právu jako kopírování** (`canCopy`): bez textu není co překládat a chráněný
  obsah ven nesmí ani jinou řečí. Anketa ho nemá (její text je náš popis).
- **Výchozí cílový jazyk je `platformLanguageCode`** — tentýž zdroj jako jazyk pro TDLib, tedy
  i jazyk nastavený jen pro aplikaci. Název jazyka dává systém (`localizedLanguageName`, jako
  `localizedCountryName`).
- **Jiný jazyk jde vybrat ťuknutím na „Do jazyka: …"** (`TranslationLanguageSheet`, seznam
  a řazení `translationLanguageOptions`, testy `TranslationLanguagesTest`) a platí pro celou
  aplikaci (`AppSettings.translationLanguage`). **Jazyk aplikace se neukládá kódem, ale jako
  `null`**: po přepnutí jazyka aplikace se pak překládá do nového, ne do toho, který v ní byl
  kdysi. Nahoře seznamu je jazyk aplikace, pak ostatní abecedně; hledá se bez diakritiky.
- **Výběr je sheet NAD sheetem překladu**, jako detail sady nad výběrem samolepek: gesto zpět
  zavře jen výběr. Obsah vyměněný uvnitř jednoho sheetu by zpět zavřelo celé.
- **Seznam jazyků drží aplikace, TDLib ho lokálně nekontroluje** (v knihovně žádný není) —
  je z dokumentace `translateText`, bez aliasů (`iw`, `in`, `ji`); Java u hebrejštiny
  a indonéštiny vrací právě ty zastaralé kódy, proto `normalizedLanguageCode`.
- **Čínština podle regionu (`zh-CN`, `zh-TW`), ne podle písma.** `getDisplayName` pojmenuje
  `zh-Hant` „Čínština (han (tradiční))"; `zh-TW` je „Čínština (Tchaj-wan)" a server ho bere
  (ověřeno: přišla tradiční znaková sada). `localizedLanguageName` proto bere celý kód i s regionem
  (`getDisplayName`, na iOS `NSLocaleIdentifier`), ne jen jazyk.
- **`translateMessageText` má v TDLib 15 čtvrtý parametr `tone`**; prázdný = výchozí.
  Bez Premium přijde prostý text, s ním i formátování.
- **Odkazy, zmínky a hashtagy se v překladu nekreslí jako klikací** — sheet nemá konverzaci,
  kam by vedly. Zůstane jen formátování.
- **Kopírování sheet zavře a potvrdí snackbarem** — pod modálním sheetem by vidět nebyl.
- **Server překládá doslova i značky**: literální `**tučně**` v anglické zprávě vrátil jako
  `<b>tučně</b>`. Je to vlastnost překladu, ne chyba vykreslení.
- **Ověřeno na emulátoru** (aplikace přepnutá do češtiny, anglická zpráva od testovacího bota):
  položka v nabídce, načítání, překlad, kopírování se snackbarem; výběr jazyka s hledáním
  („cin"), překlad do čínštiny (Tchaj-wan), zapamatování po znovuotevření, zpět zavře jen výběr,
  a po volbě češtiny a přepnutí aplikace do angličtiny „To English". **iOS jen přeložené.**
- **Zpráva, která už JE v jazyce překladu, „Přeložit" nemá** (`MessageMenu.inTranslationLanguage`,
  pravidla `alreadyInLanguage` a `languageDetectionText`, testy `AlreadyInLanguageTest`). Jazyk
  rozpoznává zařízení (`LanguageDetector` v `core/language`: Android `TextClassifier.detectLanguage`
  od Androidu 10, iOS `NLLanguageRecognizer`); nic se neposílá a nic se nestahuje. Starší Android
  rozpoznávat neumí a položku nabízí vždycky.
  - **Rozpoznává se při otevření nabídky, souběžně s právy**, se stropem 300 ms — nabídka čeká na
    všechny úlohy a pomalý první start modelu ji nesmí zdržet. Nestihnuté = nabídnout.
  - **Chyba směrem „schovat" je horší než „nabídnout"**, proto: krátký text (pod deset písmen —
    „ok", „Zítra?") se nerozpoznává vůbec, a čínština se neschovává nikdy (cíl je písmo
    `zh-CN` / `zh-TW`, rozpoznání ho nerozliší).
  - **Práh jistoty je 0,7, ne 0,8** (`MIN_LANGUAGE_CONFIDENCE`). Změřeno na emulátoru: „Dneska je
    krásné počasí, pojďme se projít do parku." dostala češtinu jen 0,76 (zbytek slovenština),
    přitom slovenskou a polskou větu model pozná na 0,99 a češtinu u jiných vět na 0,998.
    Hypotézy se dají vypsat dočasným logem v `AndroidLanguageDetector` (`getLocale(i)`,
    `getConfidenceScore`); necommituje se.
  - **Ověřeno na emulátoru** (aplikace česky): dvě české věty bez „Přeložit", slovenská, polská,
    anglická a krátké „Zítra?" s ním. **iOS jen přeložené.**
  - **Pozor při ověřování přes `adb`**: zpět po zavřené nabídce odejde z konverzace a další dlouhé
    stisky trefí řádky seznamu chatů (se skutečnými lidmi). Před zpět ověřit dumpem, že je nabídka
    otevřená (text „Odpovědět").
- **Dlouhý stisk přes `adb` podle polohy z dumpu se může trefit do odkazu**, když se seznam mezi
  dumpem a stiskem posune — pak se místo nabídky otevře prohlížeč. Poloha se bere těsně před
  stiskem a mimo řádek s odkazem.

### Překlad v telefonu

Přepínač „Překládat v telefonu" v sheetu překladu (`AppSettings.translateOnDevice`) přeloží zprávu
ML Kit Translation přímo v telefonu (`core/translation`, `OnDeviceTranslator`, `MlKitTranslator`);
text neodchází na server. Volba se pamatuje pro další překlady, výchozí je server.

- **Jen Android.** iOS má Translation framework jen pro SwiftUI; v DI tam překladač není
  a přepínač se nekreslí (`TranslationSheet.onDevice == null`). Shrnutí od serveru ho nemá
  nikdy — shrnutí dělá jen server.
- **Týž překladač překládá i koncept** v sheetu „Zkontrolovat a přepsat…" (viz
  `docs/poznatky/ai-v-zarizeni.md`, „Překlad konceptu v telefonu").
- **Jazykové balíčky se stahují jen na výslovné „Stáhnout"** (~40 MB na jazyk, bez podmínky
  Wi-Fi, protože o stažení uživatel ví). Než je potvrdí, sheet nabízí i „Přeložit na serveru".
  Na emulátoru stažení čeština + angličtina trvalo pod 20 s.
- **ML Kit překládá přes angličtinu** a anglický model má vestavěný, proto ho `hasModels`
  nekontroluje. Pár „polština → čeština" chce dva stažené balíčky.
- **Jazyk zprávy rozpozná `LanguageDetector`** (tentýž jako u „Přeložit" v nabídce). Krátký nebo
  nejistý text nerozpozná — pak chyba s tlačítkem „Přeložit na serveru", ne tichý pád na server:
  uživatel si překlad v telefonu zapnul právě proto, aby text na server nešel.
- **Kódy jazyků jen bez regionu** (`deviceTranslationCode`, testy `DeviceTranslationCodeTest`):
  „pt-BR" → „pt". Tradiční čínštinu (`zh-TW`) ML Kit nemá a jeho „zh" je zjednodušená, takže
  `zh-TW` vrací `null` = „tyhle jazyky telefon neumí".
- **Kvalita je znát**: „…let's go for a walk in the park and grab a coffee" → v telefonu „pojďme
  na procházku v parku a chytit kávu", server „pojďme se projít parkem a dát si kávu". Proto
  je výchozí server a přepínač říká, co za soukromí dostaneš (text neodejde na server).
- **APK +10 MB** (`libtranslate_jni.so`, 16 MB nerozbalená na arm64) — ke stažení z Play ~6–7 MB
  na ABI. Vědomé rozhodnutí, viz roadmapa.
- **Odpověď serveru, která dorazí po přepnutí na telefon, se zahodí** (`onDevice != true`
  v kontrole otevřeného sheetu), jinak by serverový překlad přepsal ten z telefonu.
- **Ověřeno na emulátoru Fold** (Android 17, česky): anglická zpráva od testovacího bota,
  přepínač, výzva ke stažení, stažení, překlad v telefonu, zapamatování po znovuotevření (bez
  výzvy, hned), vypnutí zpět na server. **Neověřeno**: nerozpoznaný jazyk a nepodporovaný pár
  v praxi (logika je jen přeložená), iOS (přepínač tam není).

### Překlad celého chatu v telefonu

⋮ v konverzaci → „Přeložit chat" (vedle shrnutí): text zpráv v načteném okně se v bublinách vymění
za překlad z ML Kit a nad konverzací stojí pruh „Přeloženo v telefonu · ťuknutím zobrazíte
originál" (`ConversationChatTranslation`, `ChatTranslationBar`, testy `ConversationChatTranslationTest`).
Nic neodchází na server a nechce to Premium — překlad chatu od Telegramu (`toggleChatIsTranslatable`)
ho chce. Jen tam, kde je překladač v telefonu (Android); jinde se položka nekreslí.

- **Výměna jen v blocích seznamu** (`withTranslations` v `conversationItems`, vedle mizejících
  médií). `state.messages` zůstávají v originále, takže kopírování, úprava, odpověď i citace berou
  originál. Formátování se ztratí (překlad neví, kam ho dát); odkazy, zmínky, hashtagy a příkazy,
  které překlad nechal doslova, zůstanou klikací na novém místě (`carryLinks`).
- **Překládá se jen okno** (`state.messages`) a s každou dotaženou stránkou, novou nebo upravenou
  zprávou to, co přibylo (`collectLatest` nad zprávami; hotové si pamatuje id → text, ze kterého se
  překládalo, takže úprava přeloží znovu). Celá historie ne.
- **Jazyk každé zprávy zvlášť** (`LanguageDetector`): zpráva v cílovém jazyce zůstane, chat se
  smíšenými jazyky jde. Krátká PŘÍCHOZÍ zpráva, kterou rozpoznání nepozná („ok"), dostane jazyk,
  který v chatu převládá; odchozí ne — vlastní „Jo" by se „přeložilo" z cizího jazyka.
- **Cílový jazyk je tentýž jako u překladu jedné zprávy** (`translationTarget`); změní-li se
  v sheetu „Přeložit", chat se přeloží znovu do nového.
- **Chybějící balíček pruh nabídne a jmenuje ten, který opravdu chybí.** Napřed hlásil jazyk
  zprávy, takže u anglické zprávy bez českého balíčku tvrdil „chybí angličtina" (ta je v ML Kit
  vestavěná). Teď zdroj i cíl proti `downloadedPacks` + vestavěná angličtina. Stažení až ťuknutím
  (~40 MB na jazyk), během něj indikátor místo ikony.
- **Zapnutí se pamatuje pro chat** (`AccountSettings.translatedChats`, po účtech jako zamčené chaty,
  `null` dokud se čte); po otevření se obnoví, křížek ho vypne a zapomene.
- **Chat s ochranou obsahu přeložit jde** — na rozdíl od překladu jedné zprávy, který stojí na
  `canCopy`: tady nic neodchází z telefonu a nic přeloženého nejde zkopírovat (kopírování bere
  originál a ochrana ho dál blokuje).
- **Test s odběrem na pozadí: `runCurrent`, ne `advanceUntilIdle`.** Část odebírá zprávy napořád,
  proto v testu běží v `backgroundScope` — a `advanceUntilIdle` úlohy na pozadí nepouští, takže
  překlad v testu vůbec nezačal a vypadalo to jako chyba v kódu.
- **Ověřeno na emulátoru** (`Plume_Barvy`, česky, „Plume test moderace"): anglická zpráva v bublině
  česky, české zprávy beze změny; přepnutí na originál a zpět ťuknutím na pruh; obnova po vynuceném
  zastavení aplikace; vypnutí křížkem a „Přeložit chat" zpět v ⋮; po smazání českého balíčku
  (Nastavení → Úložiště) pruh „Chybí jazykové balíčky · Čeština", stažení ťuknutím a překlad.
  **Neověřené**: chat s víc cizími jazyky naráz, dlouhý chat (rychlost překladu při rolování),
  nepodporovaný cíl (`zh-TW`) na zařízení, ochrana obsahu na zařízení.

## Shrnutí od serveru

„Shrnout" v nabídce nad dlouhou zprávou otevře tentýž sheet jako překlad, jen s jinými texty
(`TranslationSheet.summary`, `MessageMenuAction.Summarize`, `summarizeMessage`). Je to jiná věc
než „Shrnout" v hlavičce konverzace (model v zařízení, viz „AI v zařízení") — tohle shrnuje
JEDNU zprávu a počítá to Telegram.

- **Kdy se nabídne, rozhoduje server** (`Message.summaryLanguageCode` → `ChatMessage.summaryLanguage`,
  prázdný = shrnout nejde). Aplikace délku zprávy neposuzuje; v kanálu s krátkými hlášeními ho
  měl jediný dlouhý příspěvek.
- **Nabízí se i u chráněného obsahu**, na rozdíl od překladu — dostupnost řídí server. Jen se
  tam výsledek nedá zkopírovat (`TranslationSheet.canCopy`): chráněný obsah ven nesmí ani
  převyprávěný. Testovací kanál GFN Catalog chráněný je, a „Shrnout" se tam napřed neukázalo,
  protože stálo na `canCopy` jako překlad.
- **Jazyk je tentýž jako u překladu** (`AppSettings.translationLanguage`, výběr ve sheetu ho
  mění pro obojí). Když se shoduje s jazykem zprávy, posílá se prázdný — server by jinak
  „překládal" sám do sebe.
- **Bez Premium je shrnutí omezené**: `SUMMARY_FLOOD_PREMIUM` má vlastní větu v `userMessage`.
  Sheet proto nese důvod (`TranslationSheet.error: UiText?`), ne jen příznak selhání — platí to
  i pro překlad. **Testovací účet Premium nemá a chybu dostal hned u prvního pokusu**, takže
  samotné shrnutí (text, změna jazyka, kopírování) ověřené NENÍ.
- **Pod shrnutím je věta, že ho psal Telegram a může něco vynechat** — text nepíše odesílatel.

## Automatické mazání zpráv

Chat může mít nastavené, že nové zprávy po době samy zmizí (`Chat.messageAutoDeleteTime`).
Hlavička konverzace to ukazuje odznakem s hodinami za názvem (`AutoDeleteBadge`, „⏱ 1 d"),
„Informace" u zprávy říkají, kdy se smaže (`ChatMessage.autoDeleteAt`), a v profilu chatu je
řádek s výběrem doby (`AutoDeleteSheet`, `setChatMessageAutoDeleteTime`).

- **Doba je živá** (`autoDeleteTime` nad `UpdateChatMessageAutoDeleteTime`, odběr před prvním
  čtením) — mění ji i protějšek nebo jiné zařízení.
- **`autoDeleteIn` je zbývající čas, převádí se na okamžik** při převodu zprávy. Zbývající
  sekundy by se počítaly od doby načtení a v „Informace" by lhaly.
- **Budoucí čas jde přes `asUpcomingTime`**, ne `asDayLabel` (ten je na minulost).
- **Kdo smí měnit**: soukromý chat (i s botem) ano, Uložené zprávy ne, tajný chat ano, dokud
  běží — tam je to časovač po přečtení v sekundách až týdnech (`docs/poznatky/tajne-chaty.md`), skupina a kanál jen s právem měnit údaje chatu (`canChangeInfo`),
  jak to vyžaduje TDLib. Kdo měnit nesmí, vidí řádek jen při zapnutém mazání, bez klikání.
- **Nabízí se vypnuto, den, týden a měsíc** — jako oficiální klienti. **Měsíc je 31 dní**
  (2 678 400 s), tak ho Telegram posílá; jiná doba nastavená jinde se do výběru zařadí
  (`autoDeleteOptions`, testy `AutoDeleteOptionsTest`).
- **Délka se píše jedním formátovačem** (`durationText` / `durationString` / `durationShortText`
  v `core/ui/Durations.kt`, testy `DurationUnitTest`), sdíleným s dobou ankety. Servisní zpráva
  proto říká i dobu („Automatické mazání zpráv: 1 den"), dřív jen „Zprávy se budou samy mazat".
- **Věta s „po" by v češtině chtěla 6. pád** („po 1 dni"), plurály jsou ale v 1. pádu — texty
  jsou proto s dvojtečkou („…: 1 den").
- **Výchozí doba pro NOVÉ chaty je v Nastavení → Obecné → Soukromí** (`DefaultAutoDeleteSettings`
  nad `get`/`setDefaultMessageAutoDeleteTime`, `DefaultAutoDeleteViewModel`, testy
  `DefaultAutoDeleteViewModelTest`). Tentýž `AutoDeleteSheet` jako v profilu, jen s větou, že se
  týká chatů založených odteď — existující chaty nemění, a bez té věty by se to dalo čekat. Je
  to nastavení ÚČTU jako citlivý obsah: volba se pohne hned, po selhání se vrátí s větou pod
  řádkem, a dokud doba nedorazí, řádek se nekreslí. Stejná volba se nezapisuje. **Zápis mění
  skutečný účet, takže se ověřuje jen čtení a otevření výběru** (zavřít gestem zpět).
- **Ověřeno na emulátoru** v chatu s testovacím botem (česky): řádek v profilu, sheet, nastavení
  1 dne (odznak v hlavičce, servisní zpráva s dobou), „Smaže se: zítra 20:54" u nové zprávy
  a vypnutí (odznak zmizel, servisní zpráva „vypnuto"). **Ve skupině ověřené** (testovací
  skupina, vlastník): nastavení i vypnutí s odznakem a servisními zprávami. Kanál a správce bez
  vlastnictví ověřené nejsou, **iOS jen přeložené**.

## Vymazání historie

⋮ v konverzaci → „Vymazat historii…" (`ClearHistorySheet`): chat se vyprázdní, ale v seznamu
zůstane — od „Smazat chat" se liší právě tím. Plume dřív uměl jen smazat celý chat. Práva
`ChatInfo.clearHistory` (`ClearHistoryRights`, `Chat.clearHistoryRights` v `TdlClearHistory.kt`).

- **Kdy se nabízí, rozhoduje TDLib** (`Chat.canBeDeletedOnlyForSelf` / `canBeDeletedForAllUsers`).
  V celém chatu (ne v Uložených zprávách jako celku), ne ve vlákně komentářů ani v tématu skupiny.
- **Téma Uložených zpráv a vlákno přímých zpráv kanálu** mají vlastní mazání, celé i po dnech
  (`deleteSavedMessagesTopicHistory` / `…MessagesByDate`, `deleteDirectMessagesChatTopicHistory`
  / `…MessagesByDate`): `ClearHistoryRights(forAll = false, byDate = true)` z repository tématu.
  Věta u celé historie je jiná („Smaže všechny zprávy, které tu jsou."): téma nezůstane
  „prázdné v seznamu" jako chat. Ověřeno na emulátoru v Mých poznámkách: smazaný jen včerejšek
  (tři testovací zprávy), starší poznámky zůstaly. Vlákno přímých zpráv ověřené není.
- **Celá historie**: `deleteChatHistory(removeFromChatList = false)`. Zaškrtávátko „Smazat i pro
  …" (ve skupině „i ostatním členům") je jen tam, kde `canBeDeletedForAllUsers`. Vlastník
  supergroupy ho dostal taky.
- **Vybrané dny**: `deleteChatMessagesByDate`. TDLib ho bere **jen v soukromém chatu a základní
  skupině** a smazat i ostatním jde jen v soukromém chatu (`forAllByDate`). Kde po dnech mazat
  nejde, sheet místo jediné předvybrané volby ukáže jen větu o tom, co se stane.
- **Dny jsou MÍSTNÍ, oba konce včetně**: kalendář počítá v UTC, takže se den čte přes UTC
  a vezme se jeho místní půlnoc. Konec je poslední vteřina posledního dne (`ClearHistoryRangeDialog`,
  stejná úvaha jako „Skok na datum"). Budoucí dny vybrat nejde. **Zprávy z posledních 30 sekund
  TDLib nesmaže.**
- **Výchozí hlavička rozsahového kalendáře se do dialogu nevejde**: „Datum zahájení – Datum
  ukončení" v `headlineLarge` se zalomila po písmenech. Hlavička má proto `titleLarge` a kalendář
  je bez přepínače na zadání textem. Výška kalendáře je `weight(1f)`, jinak by vytlačil tlačítka.
- **Zprávy z konverzace zmizí updaty o smazání**, jako když je smaže kdokoli jiný. Konverzace
  na to nic zvláštního nepotřebuje.
- **Ověřeno na emulátoru (…527, chat s …029)**:
  - Tři dnešní zprávy smazané „za dnešek i pro Pixel 7 Pro" zmizely u obou. U …029 je
    poslední zprávou zase ta včerejší, starší zprávy zůstaly.
  - Celá historie jen u sebe: konverzace prázdná, chat v seznamu zůstal.
  - V supergroupě (vlastník) jen celá historie se „Smazat i ostatním členům". Mazání tam
    neproběhlo.
  - **Neověřené:** základní skupina, tajný chat a iOS.

## Export chatu

⋮ v konverzaci → Další → „Exportovat chat" (v Uložených zprávách přímo v ⋮, Další tam nic
jiného nemá a podnabídka s jednou položkou se nekreslí): `ChatExportRoute`, třetí panel jako
statistika chatu. Celá historie do archivu ZIP: `chat.html` ke čtení v prohlížeči, `result.json`
ve tvaru exportu Telegram Desktopu (jeden chat) a fotky ve `photos/`. Videa, hlasovky a soubory
jsou jen popsané (`"file": "(File not included…)"` jako u Desktopu bez médií). Převody
`features/chatexport/ChatExportFormat.kt`, archiv `ZipWriter.kt`, průchod a soubory
`ChatExportViewModel`; testy `ChatExportFormatTest`, `ZipWriterTest`, `ChatExportViewModelTest`.

- **Co se vynášet nesmí, v exportu není.** Chat s ochranou obsahu (`ChatInfo.protectsContent`)
  nejde vůbec, stejně jako se z něj nesmí kopírovat; tajný chat taky ne (zprávy mají zůstat
  v zařízení). Ze zbytku vypadnou zprávy bez `Message.canBeSaved` (nově `ChatMessage.canBeSaved`)
  a mizející média (`selfDestructType`); kolik jich chybí, řekne obrazovka i hlavička HTML.
- **Id zpráv jsou serverová čísla** (`serverMessageId`: TDLib je u zpráv ze serveru posouvá
  o 20 bitů, `1048576` = zpráva 1). Bez převodu měl první export id jako `1048576` a odpovědi
  mířily na čísla, která Desktop ani žádný nástroj nad jeho exportem nezná. Totéž `from_id`:
  `user<id>`, `channel<id>` bez předpony -100, `chat<id>`; vlastní zprávy nesou id účtu —
  servisní zprávu od nás má TDLib s odesílatelem chat, ne uživatel.
- **Odchylky od Desktopu, vědomé:** servisní zprávy nemají `action` (strukturu akcí model
  nenese), jen přeložený text v `text`; čtení textu z nepodporované zprávy (anketa) je náš popis;
  typ chatu jen `personal_chat` / `private_group` / `private_channel` / `saved_messages` (veřejnost
  a supergroupa se z `ChatInfo` nepoznají). Datum je místní čas bez pásma jako u Desktopu.
- **Uložené zprávy mají v TDLib za název jméno účtu** — export (soubor i nadpis) je pojmenuje
  „Uložené zprávy" jako hlavička konverzace. Ověřeno: první pokus dal `VT 2026-11-29.zip`.
- **Historie se prochází od nejnovější** (`history` po stotinách, smí na server) až do prázdné
  stránky a drží se v paměti jako `ExportMessage` — oba soubory chtějí zprávy od nejstarší.
  U chatu se statisíci zpráv to bude znát; strop zatím není.
- **Období** (řádek „Období": celá historie, nebo „Vybrané dny…" v kalendáři; `ExportRange`,
  test `exportsOnlyTheChosenDays`). Průchod začne PRVNÍ ZPRÁVOU PO KONCI období
  (`firstMessageFrom`, jako skok na datum) — novější historie se vůbec neprochází, u starého
  měsíce v živém chatu by to byly tisíce zpráv navíc — a skončí stránkou, která sahá před jeho
  začátek; zprávy mimo období na krajních stránkách se přeskočí. Dny jsou místní (od půlnoci
  prvního do půlnoci po posledním), obrácený výběr se srovná. Archiv nese dny místo data
  exportu (`Notifikator 2026-12-08 - 2026-12-09.zip`, jediný den jedním datem), hlavička HTML
  období za počtem zpráv. **Kalendář je `DayRangeDialog`** (`core/ui`), týž jako u vymazání
  historie za vybrané dny — dřív byl jen tam a export by byl jeho druhou kopií (filtr období
  v hledání zpráv má třetí, staršího střihu). Ověřeno na emulátoru `Plume_Fold` (anglicky,
  chat s Notifikátorem): 9. 12. dalo 4 zprávy, 8.–9. 12. 16 zpráv a 2 fotky, `result.json`
  jen z těch dnů, `testzip` bez chyb; kalendář vymazání historie se otevírá a zruší jako dřív.
- **ZIP je vlastní a v common kódu** nad okio (`Deflater` okio funguje i na iOS, ověřeno
  překladem pro `iosSimulatorArm64`; `java.util.zip` tam není). Každá položka se čte dvakrát
  (CRC a velikost do hlavičky, pak data), takže archiv nemá datový popisovač, se kterým si
  nekomprimovanou položku neporadí třeba `ZipInputStream`. Text se komprimuje, JPEG ne. Bez
  ZIP64, nad 4 GB export selže.
- **HTML nevloží cizí `javascript:`**: odkaz z textu jde do `href` jen jako http(s), mailto, tel
  a tg, adresa bez schématu dostane `https://`. Text se escapuje, vzhled je inline CSS se světlým
  i tmavým motivem podle systému.
- **Pracovní složka je `SYSTEM_TEMPORARY_DIRECTORY/chat-export`** (na Androidu cache aplikace)
  a maže se při zrušení, novém exportu i zániku ViewModelu; „Uložit" ji zkopíruje přes
  „Uložit jako…" (`ACTION_CREATE_DOCUMENT` / dialog na desktopu), na iOS přes sdílení. Odchod
  z obrazovky běžící export zruší.
- **Texty do souborů jdou přes `resolve`** (výchozí `resolveNow`), ať jde ViewModel testovat —
  prostředky se v testech na JVM nečtou.
- **Ověřeno na emulátoru** (`Plume_Barvy`, účet …527, česky): „Plume test moderace" (85 zpráv,
  servisní zprávy, příkazy bota) a Uložené zprávy s fotkou, skladbou, souborem, videem
  a odkazem; uložení do Stažených přes systémový výběr, `unzip -t` bez chyb, `result.json`
  se načte, HTML se vykreslí. **Neověřené**: chat s ochranou obsahu a tajný chat na zařízení
  (jen testy), velký chat (tisíce zpráv a fotek, čas a paměť), iOS (sdílení) a desktop
  (dialog uložení), import `result.json` do nástrojů nad exportem Desktopu.

## Výběr víc zpráv

Položka „Vybrat" v nabídce nad zprávou přepne konverzaci do režimu výběru: hlavička ukazuje ✕
a počet, místo vstupního pole je plovoucí toolbar s akcemi (kopírovat, přeposlat, smazat) a každá
zpráva má na volné straně kolečko. Stav je `ConversationState.selection` (`MessageSelection`,
čistá data a odvozená práva, testy `MessageSelectionTest`); `null` = režim neběží.

- **Vybírají se BLOKY seznamu, ne zprávy** (`MessageSelection.keys` jsou klíče položek). Album je
  v konverzaci jedna věc a přeposlat nebo smazat půlku alba nedává smysl; na id zpráv se klíče
  rozbalí až při akci (`selectedMessageIds`), stejně jako u nabídky nad jednou zprávou.
- **Klíč bloku je klíč jeho NEJSTARŠÍ zprávy** (`blockKeyOf`), takže ťuknutí na kteroukoli fotku
  alba vybere celé album. Ťuknutá fotka sama klíč bloku nenese.
- **Vstupem je položka nabídky, ne rovnou dlouhý stisk.** Dlouhý stisk už patří nabídce a ta je
  ta častější; zároveň by z něj nešlo poznat, že se vybírá. „Vybrat" se přitom nabízí VŽDY,
  jako „Informace" — na právu od serveru nestojí a co výběr dovolí, se ukáže až na jeho liště.
- **Práva se načítají pro každý vybraný blok zvlášť** (`getMessageProperties` při přidání do
  výběru) a skládají se přes `all`, ne `any`: akce platí pro CELÝ výběr, takže přeposlat půlku
  vybraného a o druhé mlčet by znamenalo, že uživatel neví, co odešlo. Dokud nedorazí všechna,
  jsou akce zašedlé.
- **Tlačítka v toolbaru NEMIZÍ, jen zšednou.** Práva chodí po jednom, takže by se toolbar při
  každém ťuknutí přeskládal pod prstem — a zmizelá akce neřekne, že ji zrovna tenhle výběr
  nedovoluje. Výjimka z pravidla „co server nedovolí, se nenabízí": tam jde o nabídku, která se
  otevře hotová, tady o lištu, která žije s měnícím se výběrem.
- **Ťuknutí bere PŘEKRYV nad celým řádkem**, ne `onTap` bubliny. Potomci s vlastním klikáním
  (fotka, GIF, odkaz, citace, náhled odkazu, samolepka) si ťuknutí berou sami a k rámu ho
  nepustí — bez překryvu by ťuknutí na fotku v režimu výběru otevřelo prohlížeč. Překryv bere
  i dlouhý stisk (taky přepíná výběr) a **tah na odpověď se v režimu výběru vypíná úplně**:
  překryvu by propadl a založil odpověď uprostřed vybírání.
- **Vybraná zpráva má pruh přes celou šířku, ne obarvenou bublinu.** Odchozí bublina je sytá
  `primary` a barvu by nenesla, a zpráva bez bubliny (fotka, samolepka) nemá co obarvit.
  `secondaryContainer` je tatáž role jako vybraná položka v seznamu chatů — výběr je v M3
  selekční stav, ne zvýraznění obsahu. Průsvitný (`SELECTION_TINT_ALPHA`), aby text zůstal
  čitelný, a zahrnuje i mezeru nad zprávou, takže z vybraných sousedů vznikne souvislý blok.
- **Kolečko stojí na VOLNÉ straně zprávy** — u odchozí vlevo, u příchozí vpravo. Volný pruh tam
  je vždycky (zpráva zabere nejvýš `MESSAGE_MAX_WIDTH_FRACTION` řádku), takže se kvůli němu nic
  neposouvá; Telegram místo toho obsah odsouvá a kolečko vsouvá zleva. Samotné podbarvení
  nestačí: u jediné vybrané zprávy by z něj nebylo poznat, že jdou vybírat i další.
- **`state.selection` MUSÍ být v klíčích `remember` nad builderem bloků**, jinak se seznam
  nepřestaví a zaškrtnutí se neobjeví. Chytlo se to až na zařízení: první zpráva se označila
  (vstup do výběru zároveň zavřel nabídku, a `messageMenu` v klíčích je), další už ne. V klíčích
  jsou jen KLÍČE výběru — práva k němu chodí po jednom a seznam bloků se jimi nemění.
- **Odebrání poslední vybrané režim ukončí.** Zůstat v něm s nulou vybraných je stav, ve kterém
  nejde nic dělat a není jasné proč.
- **Zpět ukončí výběr**, teprve další odejde z chatu — `NavigationBackHandler`, jako u hledání.
- **Strop je sto zpráv** (`MAX_SELECTED_MESSAGES`). `deleteMessages` i `forwardMessages` berou
  v TDLib nejvýš sto naráz, takže vyšší výběr by skončil chybou až u akce.
- **Kopíruje se chronologicky, s prázdným řádkem mezi zprávami.** Zprávy bez textu se vynechají;
  popisek alba nemusí být na ťuknuté fotce, takže se text hledá v celém bloku.
- **Kopírovat nabídne tři podoby** (`ExpressiveMenu` nad tlačítkem): „Jen text" jako dřív, „S časem
  a jménem" (`selectionTranscript`, testy `SelectionTranscriptTest`) — řádek na zprávu,
  `[10. 10. 2026 14:22] Jana: text`, pro jazykový model — a „Markdown" pro poznámky
  (`selectionMarkdown`, převod `markdownOf`, testy `MessageMarkdownTest`).
  - **U každé zprávy celé datum**, ne jen čas: kus přepisu vytržený z kontextu musí říct, kdy se
    to stalo. Datum v pořadí jazyka (`date_numeric`), čas 24hodinově.
  - **Jména jako přepis pro AI shrnutí**: odchozí „Já" (`summary_me`), příchozí jméno
    odesílatele, a kde ho TDLib nevyplňuje (soukromý chat, bot), název chatu.
  - **Příloha v hranatých závorkách** („[Fotka] popisek", samotné „[Fotka]"). Popis přílohy je
    proto `MessageMedia.describeText()` jako `UiText` — dřív jen `@Composable describe()`, který
    ViewModel přeložit nemohl. U kostky, kontaktu a animovaného emoji popis závorky nemá, je
    zároveň textem.
  - **Markdown má hlavičku na vlastním řádku** (`**Jana** · 10. 10. 2026 14:22`, pod ní text,
    mezi zprávami prázdný řádek): blok kódu a citace musí v Markdownu začínat řádek, za
    „Jana: " by se nepoznaly. Ze stejného důvodu `markdownOf` před blok kódu nebo citaci
    uprostřed řádku vloží zalomení a citaci dá `> ` na každý řádek.
  - **Převádí se jen to, co Markdown umí**: tučné `**`, kurzíva `_`, přeškrtnuté `~~`, kód
    a blok kódu s jazykem, odkaz s popiskem, spoiler `||`, citace. Podtržení Markdown nemá,
    zmínky a hashtagy jsou čitelné samy. Odkaz psaný přímo v textu se nebalí (`[x](x)`).
  - **Značka v řádku obejde mezery na krajích úseku** — `** tučně**` Markdown za tučné nevezme,
    a Telegram mezeru do entity klidně zahrne.
  - **Značky se stejnými kraji se zavírají obráceně, než se otevřely** (pořadí otevření v klíči
    řazení zavírání). Bez toho vyšlo z tučné kurzívy přes celé slovo `_**ab_**`.
  - **Znaky Markdownu v textu se neescapují** — `\*` by poznámková aplikace ukázala doslova.
    Za cenu, že výjimečně něco omylem zformátuje.
  - Ověřeno na emulátoru (Fold): tři zprávy (vlastní a dvě od bota), vložené do pole a přečtené
    z `uiautomator`. Markdown na zprávě od bota s HTML formátováním (`parse_mode=HTML`): tučné,
    kurzíva, odkaz s popiskem a kód vyšly správně. Schránku `adb` na novém Androidu číst neumí, vložení do vstupního pole
    (Ctrl+V) ano — **pole po kontrole vyčistit**, jinak zůstane koncept, který se synchronizuje
    na ostatní zařízení. **Po kopírování pár vteřin počkat**: Android ukáže vlevo dole překryv
    schránky a ťuknutí do vstupního pole trefí jeho „Sdílet" (otevřelo nastavení Quick Share).
- **Výběr tahem** (`SelectionDrag.kt`, `ConversationSelection.startDragSelection` /
  `extendDragSelection` / `endDragSelection`, testy v `ConversationSelectionTest`): v režimu
  výběru podržet zprávu a táhnout — vybere se všechno mezi kotvou a zprávou pod prstem.
  - **Začátek na nevybrané PŘIDÁVÁ, na vybrané UBÍRÁ** (jako Google Fotky); jinak by vybraný
    úsek tahem zrušit nešlo. Ubrat všechno = konec výběru, jako odebrání poslední zprávy.
  - **Rozsah se počítá vždy od výběru na začátku tahu** (`dragBase`), takže návrat prstu úsek
    zase zúží a vybrané před tahem zůstane. Album je jeden blok, i když tah přejede jen jednu
    fotku (`ConversationState.blocksBetween`). Strop sto zpráv platí i tady.
  - **Na práva se ptá jen u nově přejetých bloků, každý jednou za tah** (`dragRequested`):
    úsek se tam a zpět mění po každém pohybu. Bloky vybrané před tahem se ptaly už
    v `toggleSelection` — dotaz na ně by sahal do úseku, kde nejsou (pád v testu).
  - **Gesto patří seznamu, v průchodu `Initial`**: dřív než překryv řádku i scroll. Do podržení
    nic nespotřebuje (ťuknutí i scroll fungují dál), po něm si bere všechny pohyby — seznam pod
    prstem nejede a puštění nic neťukne. Dlouhý stisk proto z překryvu řádku zmizel (dřív
    jen přepínal jednu zprávu); přepnutí zůstává ťuknutím.
  - **Kde je prst, hlásí řádky samy** (`SelectionDragTargets`, `reportSelectionTarget` na
    překryvu): pozice v obráceném seznamu se z `LazyListLayoutInfo` počítají nejistě. Prst
    v mezeře mezi bublinami patří nejbližší zprávě.
  - **U okraje se seznam posouvá sám**, rychleji blíž okraji. Pás leží až pod pruhy nad seznamem
    a nad vstupním polem (`topPadding` / `bottomPadding`) — plocha seznamu pod ně zajíždí
    a nejrychlejší část pásu by byla tam, kam prst nedosáhne. Hlavička do toho nepatří: plocha
    seznamu začíná až pod ní (padding ze `Scaffold`u).
  - Haptika: podržení `threshold()`, každá nově přejetá zpráva `tick()`.
  - Ověřeno na emulátoru (Fold) surovými `input motionevent` (DOWN, pauza 0,9 s, MOVE…, UP)
    v Notifikátoru: z „Čtvrtý" na „Druhý" → 4 vybrané, z vybrané „Druhý" na „Třetí" → 2,
    tah k hornímu okraji → seznam dojel na začátek historie, 8 vybraných. Rukou na telefonu
    a s myší na desktopu neověřené.
- **Tělo potvrzení mazání má vlastní věty pro víc zpráv** (`delete_messages_*`), ne plurál nad
  jednou větou: čeština i angličtina v nich mění víc než jedno slovo. Titulek plurál má
  (`conversation_delete_selected_title`), protože nese počet.
- **`PendingDelete.count` NENÍ `messageIds.size`.** Album je v bublině jedna věc, i když je to
  pět zpráv — titulek „Smazat 5 zpráv?" nad jedním albem by lhal.

## Informace o zprávě

Položka „Informace" v nabídce nad zprávou otevře bottom sheet: kdy zpráva odešla, kdy byla
upravená, kdy ji protějšek přečetl, kdo ji zhlédl a odkaz na ni (`MessageInfoSheet`,
`messageInfo` v `core/telegram`).

- **Sheet, ne popup ani řádky v nabídce.** Údajů je proměnlivý počet a zhlédnutí je celý seznam
  lidí, takže se v tom musí dát listovat. **Je to jednorázová akce, ne podnabídka** — proto
  nabídku ukončí a otevře samostatný sheet, na rozdíl od výběru reakcí, který zůstává uvnitř
  popupu (viz „Nabídka nad zprávou").
- **Jako jediná položka nabídky se nabízí VŽDY.** Nestojí na právu od serveru: čas odeslání má
  konverzace sama, takže sheet má co ukázat i u zprávy, u které server odkaz, zhlédnutí ani čas
  přečtení nevydá.
- **Tři doplňky, tři práva, jeden dotaz naráz.** `canGetReadDate`, `canGetViewers` a `canGetLink`
  se čtou z `getMessageProperties` a příslušná volání jdou **současně** se zprávou samotnou.
  Selhání jednoho ostatní nezahodí — server řekne ne u kdečeho a prázdný řádek je lepší než
  prázdný sheet.
- **Načítá se až při otevření.** Skoro žádná zpráva nemá všechna tři práva; ptát se dopředu by
  znamenalo tři dotazy na každou zprávu v historii kvůli sheetu, který se otevře jednou za čas.
- **Čas přečtení má PĚT podob, ne „čas nebo nic"** (`MessageReadState`): přečteno, nepřečteno,
  server už čas nedrží, protějšek má časy skryté, a „skrýváš je sám, takže je nevidíš ani ty".
  Každá je vlastní věta — „—" by uživateli neřeklo, jestli zprávu nikdo nepřečetl, nebo jestli je
  čas jen skrytý. Poslední dvě se od sebe liší tím, kdo to může změnit. Podoba „přečteno"
  ověřená se dvěma účty (12. 10. 2026): „Odesláno 17:54, Přečteno 17:56" sedělo na minutu
  s tím, kdy protějšek zprávu přečetl.
- **Ťuknutí na odkaz ho zkopíruje a sheet zavře.** Snackbar s potvrzením by pod modálním sheetem
  zůstal schovaný a nebylo by poznat, že se něco stalo. Na Androidu 13+ snackbar není vůbec —
  zkopírování tam potvrdí systémový náhled schránky (viz „Hláška „Zkopírováno"" v CLAUDE.md);
  iOS a starší Androidy ho mají. Otevírat odkaz na zprávu, u které uživatel právě stojí,
  nedává smysl.
- **`getMessageLink` má sedm parametrů** (`mediaTimestamp`, `checklistTaskId`, `pollOptionId`,
  `forAlbum`, `inMessageThread`) — pojmenované argumenty, jako u všeho generovaného.
- **Typ odesílatele se jmenuje `SenderInfo`, ne `ReactionSender`.** Používají ho i zhlédnutí
  a název podle reakcí by u nich lhal.

## Záložky zpráv

„Přidat do záložek" v nabídce nad zprávou označí zprávu jen pro uživatele, v tomhle zařízení
(`MessageBookmarks` v `core/bookmarks`, uložené v `AppSettings`). Seznam je v profilu chatu
(řádek „Záložky" s počtem, `BookmarksSheet`); ťuknutí profil zavře a konverzace skočí na zprávu.

- **Lokálně, ne přes server.** Telegram nic jako soukromou záložku na zprávu nemá — připnutí
  vidí všichni a chce práva, Uložené zprávy jsou kopie (přeposlání), ne odkaz na místo v chatu.
  Synchronizace přes CloudStorage mini aplikace by šla (viz „Synchronizace nastavení mezi zařízeními bez vlastního backendu"
  v `nastaveni.md`), ale za cenu bota navíc; záložky proto zůstávají v zařízení.
- **Záložka nese otisk zprávy** (text, odesílatel, čas) z doby uložení. Seznam se ukáže hned,
  bez načítání zpráv po jedné, a záložka smazané zprávy pořád říká, co to bylo. Úprava zprávy
  se do otisku nepropíše. Text je `transcriptBody` jako u kopírování výběru — u fotky bez
  popisku tedy „[Fotka]", ne prázdno.
- **Účet je id Uložených zpráv** (`ChatRepository.savedMessagesChatId`): je to chat s vlastním
  účtem a jeho id je id uživatele. Po odhlášení a přihlášení jiného účtu se záložky nepromíchají;
  dokud účet známý není, přidat nejde (snackbar nic neohlásí, položka se jen nepřepne).
- **Skok na zprávu jde přes `ConversationJumpRequests`, ne přes routu.** Konverzace z profilu
  je obvykle už otevřená pod ním (profil se otevírá z ní) a nová `ConversationRoute` s `messageId`
  by ji nezaložila znovu — ViewModel téhož chatu přežívá a parametr z routy by ignoroval (viz
  „ViewModel na detailu MUSÍ mít klíč obsahující id" v CLAUDE.md). Profil proto požadavek
  zapíše, sám se ze zásobníku odebere a otevřená konverzace si požadavek vezme (`consume`)
  a skočí; když otevřená není, přidá se routa a požadavek si vezme nově založený ViewModel.
- **Poslední odebraná záložka sheet zavře a řádek z profilu zmizí** — řádek se ukazuje jen při
  nenulovém počtu, jako záložky sdílených médií („Nabízejí se jen neprázdné záložky").
- **Ověřeno na emulátoru** (Fold rozložený, česky): přidání a odebrání z nabídky nad zprávou,
  řádek „1 zpráva / Záložky" v profilu, sheet, skok na zprávu se zvýrazněním, odebrání ze sheetu.
  Hledání záložek zatím není. **iOS jen přeložené.**
- **Přehled přes všechny chaty je v menu účtu** (Záložky s počtem, jen když nějaké jsou —
  jako Koncepty). Tentýž `BookmarksSheet`, jen s názvem chatu nad odesílatelem (`chatTitles`);
  u příspěvku kanálu, kde je odesílatel kanál sám, se název neopakuje. Názvy se dotahují zvlášť
  (`ChatRepository.summaries`, lokální), protože chat se záložkou nemusí být v načteném seznamu
  (archiv, opuštěný) — takový řádek název chatu prostě nemá. Ťuknutí jde touž cestou jako
  nalezená zpráva v hledání (`onMessageClick`): chat se otevře na zprávě. Ověřeno na emulátoru
  (…527): záložka v soukromém chatu a v kanálu, „Záložky 2" v menu, otevření obou, odebrání
  ze sheetu, po posledním sheet i položka zmizí.
- **Na široké ploše se Záložky vysunou zprava** (`AdaptiveModalSheet`, viz „Přehled konceptů"
  v `seznam-chatu.md`), z menu účtu i z profilu chatu.
- **V hledání v seznamu chatů mají záložky vlastní blok** („Záložky", mezi veřejnými chaty
  a zprávami; `foundBookmarks` v `ChatSearchBar`). Hledá se LOKÁLNĚ v textu uloženém se záložkou,
  bez diakritiky (`foldDiacritics`) a i uprostřed slova — „plumezust" najde záložku, kterou
  serverové hledání zpráv nenašlo vůbec (hledá celá slova). Filtry období a druhu obsahu
  i hashtag blok vypnou: míří na zprávy od serveru a záložka by pod nimi zmizela bez
  vysvětlení. Ikona záložky místo avataru říká, odkud výsledek je. Ověřeno na emulátoru
  (…527): záložka u zprávy ve skupině, hledání kusu slova, ťuknutí otevřelo chat na zprávě.

## Připomenutí zprávy

„Připomenout…" v nabídce nad zprávou (`MessageMenuAction.Remind`, `RemindSheet`) nabídne
časy jako odložení chatu (za hodinu, dnes večer, (zítra) ráno — `SnoozeOptionRows`) a „Vybrat
datum a čas" (tytéž dialogy jako plánování zprávy, s titulkem „Připomenout v"). Zpráva se pak
**naplánovaně přepošle do Uložených zpráv** (`ForwardOptions.schedule`, `forwardMessages`
s `schedulingState`).

- **Server, ne budík v telefonu.** Takhle dělají „Připomínky" oficiální klienti: naplánovaná
  zpráva v Uložených zprávách přijde v čase s upozorněním. Žádné oprávnění k přesným budíkům,
  žádná vlastní notifikace, připomínka přežije přeinstalaci a přijde i na jiném zařízení.
  Naplánovaná je vidět v Uložených zprávách pod hodinami u pole a jde zrušit nebo přeplánovat
  jako každá naplánovaná zpráva.
- **Přeposlání, ne odkaz.** Odkaz na zprávu (`getMessageLink`) mají jen skupiny a kanály;
  přeposlaná zpráva nese obsah i „Přeposláno od …", které vede zpátky do chatu. Proto se
  položka nabízí jen tam, kde server přeposlání dovolí (`canForward`) — u chráněného obsahu
  ne. Album jde celé (`albumMemberIds`).
- **Nejdřív za minutu** (`scheduleValid`): čas vybraný ve dialogu na minuty, který je blíž,
  se odmítne snackbarem „čas už minul" — při testu na emulátoru se na to snadno narazí.
- **Výsledná notifikace má příznak `SILENT`, a přesto upozornila.** Připomínka přijde pushem:
  TDLib napřed vydá dočasnou notifikaci z pushe (ta upozorní) a za pár vteřin ji odebere
  a přidá skutečnou k téže zprávě, kterou presenter pozná jako náhradu a pustí potichu
  (`recentlyRemoved`). `dumpsys notification` ukazuje jen poslední stav; jestli zvonilo, říká
  `logcat -b events | grep notification_alert` (třetí pole 1 = zvuk). Kvůli tomu je
  v presenteru ladicí řádek „Notifikace potichu: od TDLib=…, jen náhrady=…, ticho=…".
- **Termín ze zprávy je první volba** („Podle zprávy · zítra 15:00", `RemindRequest.suggestedAt`).
  Vytahují ho pravidla (`reminderTimeFromText`, testy `ReminderTimeTest`), ne model: je to
  okamžité, testovatelné a nic se kvůli tomu nestahuje. Česky i anglicky, bez diakritiky
  (`foldDiacritics`, takže v kódu nejsou české literály a „zitra" platí jako „zítra").
  - **Vztažná slova se počítají od ODESLÁNÍ zprávy**, ne od teď: „zítra v 10" napsané včera
    je dnes v 10. Termín, který už minul (nebo je blíž než minuta), se nenabídne.
  - **Čas bez dne** je den odeslání, a když tehdy už minul, další den („v 8" večer = ráno).
    **Den bez času** dostane ráno 8:00 nebo část dne ze zprávy („v pátek večer" → 19:00).
    **Týž den v týdnu** jen s časem, který ještě nebyl; bez času příští týden.
  - **Svátky s pevným datem** (`holidayDate`): Silvestr, Štědrý den, Boží hod, Nový rok,
    svatý Valentýn, Halloween a anglické Christmas Eve, New Year's Eve…, ve všech pádech,
    i s „den před / den po" („den před Silvestrem" → 30. 12.). Model to počítal špatně (24. 12.)
    a pravidla mají přednost, takže k modelu se to nedostane. Svátek je nejbližší výskyt od
    odeslání a platí až PO vztažném slovu a dni v týdnu — „Silvestr" i „Valentýn" jsou jména
    („Valentýn přijde zítra" = zítra), česky se proto Valentýn hledá jen se „svatého".
    Pohyblivé svátky (Velikonoce) a „o Vánocích" (víc dní) se nehledají. Ověřeno na emulátoru:
    „Připomeň mi to den před Silvestrem" → „Podle zprávy · 30. prosince 08:00".
  - **Radši nic než nesmysl**: čas chce dvojtečku, am/pm, nebo předložku („v 9.30", „v 15") —
    „Verze 5.10", „Skóre 3:1" ani „přijde 5 lidí" termín nejsou. Datum chce tečku i za měsícem
    („12. 10."), takže „5.10" je číslo. Samotná část dne („ráno super") termín není.
  - **Pořadí rozhoduje**: datum se z textu vyřízne dřív, než se hledá čas („12.10." by jinak
    bylo 12:10), a am/pm dřív než dvojtečka („3:30pm" by jinak bylo 3:30 ráno).
  - Ověřeno na emulátoru: „Sraz zítra v 15:00 u kina" → „Podle zprávy · zítra 15:00",
    u zprávy bez termínu řádek není.
- **Když pravidla nenajdou nic, zeptá se model v zařízení** (`ReminderTimeModel`, prompt
  `reminderPrompt` a čtení `parseReminderTime` v `core/ai/ReminderPrompt.kt`, testy
  `ReminderPromptTest`). Jen se zapnutou AI v zařízení a s modelem `Ready` — kvůli připomínce se
  nic nestahuje. Termín, který pravidla našla a který už minul, se modelu nedává (nespraví ho).
  - **Sheet se otevře hned** a nahoře se točí „Hledám termín ve zprávě…"; ostatní volby jdou
    vybrat mezitím. Návrh od modelu má ikonu AI místo kalendáře — je to odhad, ne pravidlo.
    Selhání nebo `NONE` = řádek zmizí, žádná chyba. Strop 60 s.
  - **Výstup je `YYYY-MM-DD HH:MM` nebo `NONE`** a čte se tolerantně (věta kolem, „T"), ale
    přísně k obsahu: termín musí být po odeslání zprávy a nejvýš rok po něm.
  - **Části dne musí prompt vyjmenovat i s časy.** Bez toho Gemma „za týden po obědě" vrátila
    týden dopředu v 08:00 (výchozí „jen den"); s výčtem 12:00 — „po obědě" bere jako oběd,
    13:00 by sedělo líp. Na E2B únosné, víc se z promptu vymáčknout nepovedlo bez rizika.
  - **Ověřeno na emulátoru s Gemmou 4 E2B** (Fold AVD s 8 GB RAM, CPU): „Sejdeme se za týden po
    obědě u fontány" (odesláno v sobotu 10. 10.) → „Podle zprávy · 17. října 12:00" za 8–9 s
    (první volání po startu 13 s i s načtením enginu); „Díky, to je super nápad" → `NONE`, řádek
    zmizel. **Gemini Nano a iOS neověřené** (iOS model nemá, `NoopOnDeviceAi`).
- **Ověřeno na emulátoru Fold**: nabídka nad zprávou v chatu s Notifikátorem, sheet s časy,
  vlastní čas za dvě minuty, snackbar, připomínka v čase v Uložených zprávách s upozorněním
  (zvuk podle `notification_alert`) a s tlačítky Odpovědět / Označit jako přečtené / Ztlumit.
  „Za hodinu" a „ráno" sdílí kód s odložením chatu, v čase neověřené. **iOS jen přeložené.**

## Přeposílání

„Přeposlat" v nabídce nad zprávou otevře výběr cílového chatu (`ForwardRoute`, vlastní obrazovka);
po odeslání se otevře cílový chat, takže je vidět, že zpráva dorazila.

- **Nabízí se podle `canBeForwarded`** z `getMessageProperties`, jako ostatní položky nabídky.
  Kanál s chráněným obsahem přeposílání zakazuje a nabídnout akci, která skončí chybou, je horší
  než ji nenabídnout.
- **Album se přeposílá celé** (`albumMemberIds`, stejně jako mazání) — v bublině je to jedna věc
  a v cíli má albem zůstat. **Id musí být vzestupně**, jinak TDLib volání odmítne.
- **Výběr je obrazovka, ne sheet.** Seznam chatů je dlouhý a listuje se v něm; sheet by navíc
  při hledání zápasil s klávesnicí. Kreslí ho `ChatPicker` z `core/ui`, společný se sdílením
  i novou konverzací (viz „Jeden výběr chatu").
- **Bez dotazu je ve výběru živý hlavní seznam, s dotazem výsledky `ChatSearch`** — ze všech
  chatů, i archivovaných (`pickerChats`, viz „Hledání chatů").
- **Výběr vypadá jako seznam chatů, ne jako systémový dialog**: hledá se v `SearchPill`
  a chaty jsou blok zaoblených řádků (`groupItemShape`, `groupRow`, spára 2 dp)
  s tváří podle druhu chatu. Vybraný cíl nese `secondaryContainer` a je zaoblený celý — výběr
  je v M3 selekční stav, tatáž role jako u vybraného chatu v dvoupanelu; samotné zaškrtávátko
  na konci řádku se v dlouhém seznamu hledá hůř než barva. Dřív to byl `TextField` s podtržením
  a holé `ListItem`y na pozadí, tedy dva vzhledy pro „seznam věcí" v jedné aplikaci.
- **Prázdný výsledek je `IntroEmptyState`**, jako u hledání v chatech a prázdného archivu.
- **Během odesílání se seznam nedá ťuknout podruhé** — dvě ťuknutí by poslala zprávu dvakrát.
- **Po částečném selhání zůstanou vybrané jen cíle, kam zpráva nedorazila** (`ForwardViewModel.send`,
  testy `ForwardRetryTest`). Dřív zůstal výběr celý a další „Odeslat" poslal zprávu podruhé i tam,
  kde už byla — tatáž past jako dvojí ťuknutí, jen přes chybu. Hláška jmenuje první nedoručený
  chat a ostatní počtem („Zpráva nedorazila do: Jana a 2 dalších chatů. Ostatním odešla, znovu se
  pošle jen tam."); víc jmen za sebou by se do snackbaru nevešlo. Uložené zprávy se jmenují
  přeloženě (v TDLib nesou jméno účtu). Když neodešlo nic, zůstává obecná věta a výběr se nemění;
  jako použité (Direct Share) se hlásí jen chaty, kam zpráva dorazila.
- **Výchozí je přeposlání, kopie je volba** — přepínací tlačítka pod hledáním: „Skrýt
  odesílatele" (`sendCopy`, v cíli není „Přeposláno od …") a s ním „Skrýt popisky"
  (`removeCaption`). Pravidlo je čistá funkce `ForwardOptions.allowedBy` (testy
  `ForwardOptionsTest`).
- **Popisky jdou skrýt JEN u kopie.** TDLib `removeCaption` bez `sendCopy` ignoruje, takže se
  druhé tlačítko ukáže až se zapnutým prvním — a jen když přeposílané zprávy nějaký popisek
  nesou (médium s textem; u typů bez přílohy je text naše věta, ne popisek).
- **Kopii nabízí jen `canBeCopied`** u VŠECH zpráv (`forwardCapabilities`, zjišťuje se jednou
  při otevření, zpráva a příznaky souběžně). Volba se ukáže až po odpovědi — zmizelá by
  vypadala jako chyba; když se zjistit nepodaří, nenabídne se.
- **„Bez zvuku" je volba vždycky**, i když zprávu nejde zkopírovat (`ForwardOptions.silent`,
  `disableNotification`) — první v řadě voleb, které se zalamují (`FlowRow`): se třemi
  přepínači by se řádek na úzkém telefonu nevešel. Platí pro komentář i zprávy.
- **Komentář je pole pod seznamem** (`ChatPicker.bottomBar`), ukáže se, až je vybraný cíl.
  Odejde do každého cíle PŘED přeposlanými zprávami, jako u oficiálního klienta: čte se jako
  úvod a zprávy pod ním. Je to obyčejná zpráva (`send`), takže odkazy v ní se dohledají samy.
  - **Neodeslaný komentář zastaví zprávy do téhož cíle** — bez úvodu by přišly jinak, než je
    uživatel poslal; cíl zůstane vybraný jako po selhání přeposlání.
  - **Kam komentář už odešel, tam ho opakování po selhání zpráv nepošle znovu** (`commented`)
    — tatáž past jako zpráva poslaná podruhé.
  - **Lišta si spodní insety dává sama** (`safeDrawing`: navigační lišta i klávesnice). Scaffold
    je slotu `bottomBar` nepředá a seznam i tlačítko se drží nad ní: spodní padding seznamu se
    bere ze Scaffoldu (bez lišty je to inset `safeDrawing`, s ní její výška), dřív se počítal
    zvlášť z insetů a lišta by poslední chat zakryla.
- **Časté cíle nahoře** (`ChatRepository.topForwardChats`, `getTopChats` s
  `TopChatCategoryForwardChats`, pět chatů), jen bez dotazu. Pak má výběr dva bloky s nadpisy,
  „Časté" a „Chaty"; častý chat je v obou, výběr platí podle id pro oba řádky
  (`forwardSections`). Uložené zprávy mezi nimi nejsou — mají vlastní kartu nahoře.
- **Ověřeno na emulátoru** (Fold, česky): z Notifikátoru do Uložených zpráv s komentářem
  a „Bez zvuku" — v Uložených komentář a pod ním přeposlaná zpráva. Pole komentáře sedí nad
  klávesnicí, tlačítko nad polem; bloky „Časté" a „Chaty". **Že „Bez zvuku" opravdu nezvoní,
  ověřené není** (Uložené nezvoní nikdy) — jen testem, že jde do komentáře i přeposlání.
  **Pozor při ověřování:** pod poslední zprávou bývají návrhy odpovědí a podržení podle
  starých souřadnic ťukne do návrhu — vloží text do pole a uloží se jako koncept.
- **Volby se nepamatují.** Přeposlání bez odesílatele je rozhodnutí o konkrétní zprávě; zapnuté
  napořád by příště tiše vydávalo cizí zprávu za vlastní.
- **`animateContentSize` na FAB mu UŘÍZNE stín a spodní nároží.** Modifikátor ořezává na svoje
  hranice, takže plovoucí tlačítko vyšlo dole hranaté, jako by bylo useknuté. Počet cílů se
  proto animuje na POPISKU, ne na tlačítku — tatáž past jako u plovoucí lišty konverzace.
- **Seznam má dole místo na tlačítko** (`FAB_CLEARANCE`), jinak zůstane zaškrtávátko posledního
  chatu schované pod ním. Přidává se, jen když se vybírá (u sdílení tlačítko není).
- **Spodní inset patří do `contentPadding` seznamu, ne na kontejner.** S paddingem ze Scaffoldu
  na sloupci skončil seznam nad navigační lištou ostrou hranou a poslední chat byl useknutý —
  tentýž vzor jako seznam chatů a výsledky hledání: chaty jedou pod lištu a poslední se nad ni
  doroluje. Ze Scaffoldu se na sloupec bere jen horní a boční padding.
- **Scaffold výběru má `contentWindowInsets = safeDrawing`, tedy i klávesnici.** Podle spodního
  insetu staví Scaffold tlačítko a snackbar, takže s výchozími systémovými lištami odesílací
  tlačítko při hledání zmizelo pod klávesnicí. Seznam bere týž inset (`safeDrawing`), aby se
  poslední chat dal doscrollovat i nad ni.
- **Cílový chat se do zásobníku přidá jen, když na něm zásobník už nestojí** — přeposlání do
  téhož chatu by jinak otevřelo druhou kopii konverzace.
- **Přeposílá se do VÍC cílů naráz**, takže ťuknutí na chat ho VYBERE (zaškrtávátko) a odesílá
  se až tlačítkem s počtem. Je to o ťuknutí víc než dřív, ale poslat totéž do víc chatů je běžný
  případ a výběr se dá opravit; stejně to dělá i oficiální klient.
- **Sdílení ze systému zůstává na jednom cíli** (`ChatPicker(selected = null)`). Obsah tam čeká
  nad vstupním polem, takže „vyber a potvrď" by byl krok navíc před dalším krokem.
- **Po odeslání se otevře PRVNÍ vybraný cíl.** Otevřít poslední nebo neotevřít nic by bylo
  svévolné; první vybraný je ten, na který uživatel myslel nejdřív. Množina cílů si proto drží
  pořadí výběru (`Set.plus` vrací `LinkedHashSet`).
- **Do cílů se posílá POSTUPNĚ, ne souběžně.** Pořadí zpráv v cílech tím zůstane dané a server
  nedostane deset přeposlání naráz. Selhání jednoho cíle ostatní nezastaví — co odešlo, odešlo,
  a chyba se ohlásí na konci.
