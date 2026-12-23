# Katalog sdílených komponent

<!-- Generuje ./gradlew updateCodeHealth z KDoc, ručně neupravovat (hlídá verifyComponentCatalog). -->

Než napíšeš vlastní řádek, odznak, dialog nebo pole, najdi ho tady. Popis je první
odstavec KDoc; komponenta bez popisu ho potřebuje doplnit. Pravidla, kdy co použít,
jsou v CLAUDE.md („Material 3 / vzhled") a v `docs/poznatky/sdilene-ui.md`.

## core/ui — telefon, desktop, iOS

Komponenty nad Material 3 pro `:client:shared`.

### AccountBadge.kt

- `AccountBadgeAction` — Fotka účtu, jehož obrazovka to je, na konci horní lišty — s víc účty u sekcí a podstránek Nastavení ([LocalShowAccountBadge]).

### ActionButtonGroup.kt

- `ActionButtonGroup` — **Tlačítka vedle sebe jako M3 Expressive `ButtonGroup`**: stisknuté se roztáhne a sousedé uhnou, takže dvojice „Teď ne / Aktualizovat" reaguje jako jeden prvek, ne jako dvě nezávislá tlačítka v `Row`. Co se nevejde, spadne do nabídky za…
- `GroupActionText` — Popisek tlačítka v [ActionButtonGroup]. Když se stiskne soused, tlačítko se smrskne o svoje odsazení a popisek by se zalomil na dva řádky — řada by poskočila (ověřeno v úpravě fotky, „Celá fotka" při stisku „Otočit"). Proto jeden řádek…

### AdaptiveSheet.kt

- `AdaptiveModalSheet` — **Modální sheet, který se na široké ploše vysune zprava** (M3 modal side sheet), jinak vyjede zdola jako `ModalBottomSheet`. Pro seznamy, ze kterých se vybírá to, co se pak otevře v panelu vedle seznamu (Koncepty, Záložky): na široké ploše…
- `rememberAdaptiveSheetState` — Stav [AdaptiveModalSheet]; spodní podoba se otevírá rovnou celá ([rememberExpandedSheetState]).

### AnimatedSticker.kt

- `AnimatedSticker` — Animovaná samolepka `.tgs` podle id souboru TDLib: stáhne ho ([rememberFileState]) a kreslí sdíleným [TgsSticker] z `:client:ui-components` (tam je i přehrávač a jeho poučení; televize ho bere taky). Parametry viz [TgsSticker].

### AppIconBadge.kt

- `AppIconBadgeColors` — Předá barvy motivu odznaku nepřečtených na ikoně aplikace, který se kreslí mimo Compose. Jen desktop: overlay na tlačítku okna ve Windows kreslíme sami (`DesktopTaskbar`), barvy `error` / `onError` jako odznak v aplikaci. Na Androidu, iOS a…

### AttachmentPicker.kt

- `rememberAttachmentPicker` — [onPicked] dostane přílohy připravené k odeslání **v pořadí výběru** (připravují se souběžně), [onError] hlášku, když se některý soubor nepodařilo připravit — ostatní se přesto předají. Zrušení výběru nevolá nic.

### AutoDeleteBadge.kt

- `AutoDeleteBadge` — Odznak automatického mazání za názvem chatu: hodiny a zkratka doby („1 d").

### Avatar.kt

- `Avatar` — Avatar chatu na telefonu, desktopu a iOS — sdílený [ChatAvatar] z `:client:ui-components` (fotka, iniciály na barvě z id chatu, záložka Uložených zpráv, tvar podle druhu chatu; táž komponenta je na televizi a hodinkách) a k tomu jediná věc…
- `OnlineDot` — Tečka „je online" v pravém dolním rohu avataru — v seznamu chatů i v hlavičce konverzace. Obroučka má barvu plochy, na které avatar leží ([rim]): bez ní tečka na tmavé fotce splyne a je z ní jen skvrna. Na avataru, ne vedle jména…

### BackButton.kt

- `BackButton` — Šipka zpět — v horní liště obrazovky, v hlavičce sheetu nebo nad médiem. Tvar se při stisku mění jako u ostatních ikonových tlačítek (`IconButtonDefaults.shapes()`), čtečka slyší „Zpět". Dřív byla jako kopie ve dvaceti osmi souborech.

### BackgroundBlur.kt

- `rememberBackgroundBlurAllowed` — Současná volba systému; mění se za běhu (posluchač na Androidu, oznámení na iOS).

### BlockField.kt

- `BlockTextField` — Tónovaný blok s jedním polem — tentýž jazyk jako číslo a heslo, pro kód z e-mailu a nápovědu k novému heslu. Obrysové obrysové pole by na obrazovce, kde se oba vstupy střídají s heslem, byl druhý vzhled pro totéž.
- `FormSecureTextField` — Heslo ve formuláři (přihlášení k proxy, heslo při přihlášení) — [FormTextField] se skrytým textem. Je to M3 `SecureTextField` nad stavem pole ([rememberSyncedTextFieldState]); dřív `FormTextField` s `PasswordVisualTransformation`, která je…
- `FormTextField` — **Pole formuláře** (jméno, uživatelské jméno, bio, název skupiny, proxy, kontakt…) — tentýž jazyk jako [BlockTextField]: tónový blok s velkým zaoblením, fokus a chybu nese rámeček kolem celého bloku. Navíc umí to, co formulář potřebuje…
- `GroupTextField` — **Pole jako řádek bloku** (otázka a odpovědi ankety, úkoly seznamu): tónovaná plocha řádku s tvarem podle pozice ([groupItemShape]), bez podtržení — podtržení `TextField`u je jazyk, kterého se aplikace vzdala (viz přihlášení a „Jeden prvek…
- `PasswordField` — Heslo dvoufázového ověření — to stávající i nové, při přihlášení i v Nastavení. Vytažené z přihlášení do `core/ui`, aby heslo všude vypadalo a chovalo se stejně.
- `blockOutlineColor` — Barva rámečku tónovaného vstupu (přihlášení, dvoufázové ověření v Nastavení). Jedno místo pro políčka kódu i pro heslo — dvě kopie téhož pravidla by se rozešly a z jedné obrazovky by byly dva jazyky.

### CaptionSheet.kt

- `CaptionSheet` — Celý popisek média v sheetu: nadpis Popisek, text roluje a jde z něj vybrat a zkopírovat.
- `ExpandableCaption` — Popisek média oříznutý na [maxLines]; když se nevešel, ťuknutí otevře celý text v sheetu ([CaptionSheet]) — pod kartou prohlížeče i v liště videa na celé obrazovce. Televize má k tomu tlačítko Popisek v řadě akcí a dialog. [enabled] `false`…

### ChatContainerTransform.kt

- `ChatContainer` — Obrazovka chatu, která vyrůstá z řádku seznamu ([rememberChatContainerSource]).
- `Modifier.chatContainerHeader` — Hlavička obrazovky, která vyrůstá z řádku seznamu ([ChatContainer]). Bublina poslední zprávy se za letu kreslí nad konverzací a přes hlavičku nesmí: v konverzaci pod ní zajíždí (vysoká fotka), takže by přes ni přeletěla a na konci se pod ni…
- `Modifier.chatContainerObstacle` — Plovoucí plocha nad obsahem obrazovky, která vyrůstá z řádku seznamu ([ChatContainer]), ve tvaru [shape]: pruh připnutých a další pruhy nad konverzací, dock polohy nebo přehrávače. Bublina poslední zprávy pod ně v konverzaci zajíždí, takže…
- `chatContainerGlassReveal` — Kolik smí sklo nad obsahem obrazovky, která roste z řádku seznamu ([ChatContainer]), propustit z obsahu pod sebou: za letu 0, po dosednutí plynule 1; mimo let ze seznamu vždy 1. Při návratu spadne na 0 hned: bublina v tu chvíli odlétá z…
- `chatContainerKey` — Klíč páru řádek seznamu ↔ obrazovka chatu, s účtem: ve společném seznamu víc účtů je tentýž chat dvakrát (chat s týmž člověkem, společná skupina), jako u [chatAvatarKey].
- `rememberChatContainerSource` — **Plocha řádku roste PŘEMĚŘOVÁNÍM** (`RemeasureToBounds`), aby vyplnila celý kontejner. Neprolíná se (`None`): leží POD obrazovkou chatu, která se na ní objeví, takže kontejner není v žádné chvíli průhledný a seznam jím neprosvítá.

### ChatPicker.kt

- `ChatPicker` — Výběr chatu: hledání a seznam chatů v blocích zaoblených řádků.

### ChatRowParts.kt

- `ChatNameRow` — Jméno chatu v řádku: zámek tajného chatu, obálka přímých zpráv kanálu, název (Uložené zprávy pod svým jménem), štítek ověření či podvodu a emoji status. Totéž v seznamu chatů, ve výběru cíle i ve výsledcích hledání — dřív si to každý…
- `ChatRowAvatar` — Avatar chatu v řádku (seznam chatů, výběr cíle, výsledky hledání): fotka, iniciály na barvě z id, tvar podle druhu chatu (člověk kruh, skupina sušenka, kanál čtverec) a záložka Uložených zpráv. Dřív si ho každý seznam skládal sám a výsledky…
- `ChatTime` — Čas u řádku chatu nebo výsledku (`asRelativeTime`: dnes hodina, letos den, jinak datum). Časy stojí pod sebou u pravého okraje, proto tabulkové číslice — drží je v zákrytu.

### ChatTypeSection.kt

- `ChatTypeSection` — Soukromý, nebo veřejný chat, při založení (`CreateChatScreen`) i v úpravě (`EditChatScreen`) — spojená přepínací tlačítka jako filtry hledání, pod nimi věta, co volba znamená, a u veřejného pole s odkazem. Jméno se kontroluje stejně jako…

### ChoiceListItem.kt

- `ChoiceListItem` — **Řádek výběru jedné hodnoty v bloku zaoblených řádků** (doba automatického mazání, zvuk upozornění, sada samolepek skupiny, diskuse kanálu). Vybraný se z bloku vyčlení plochou `secondaryContainer`, zaoblením skupiny a fajfkou na konci —…

### ChoiceMenu.kt

- `ChoiceMenu` — Nabídka s výběrem jedné hodnoty: nahoře volitelná věta ([note]), pod ní skupina voleb, vybraná zaškrtnutá. Ukotvuje se k rodiči — patří do `Box` s tím, co ji otevřelo.
- `ChoiceRow` — **Řádek s výběrem jedné hodnoty z nabídky** (tah v seznamu chatů, automatické stahování, uchovávání médií, časovač zámku…): název, pod ním platná hodnota, šipka a po ťuknutí [ChoiceMenu] ukotvená u řádku.

### CoilFileImageLoader.kt

- `rememberPainter`

### ColorSwatch.kt

- `ColorSwatch` — **Vzorek barvy k výběru**: kruh, který se po výběru morfne do dvanáctistranné sušenky ([ShapeMorphs.Highlight], „tohle je to vybrané") a dostane fajfku na ploše [checkBackdrop]. Výběr tak nese tvar i znak, ne jen obrys — žlutá a zelená se…

### ConfirmDialog.kt

- `ConfirmDialog` — **Potvrzení akce**: ikona, nadpis s otázkou, věta s následkem a dvě tlačítka.
- `DialogCheckRow` — Zaškrtávací volba v [ConfirmDialog] („připnout i pro ostatní", „povolit botovi psát"). Ťuká se na celý řádek, ne jen na čtvereček; [trailing] nese údaj k volbě (velikost kategorie při mazání mezipaměti).

### ConnectionStatus.kt

- `ConnectionStatusIcon` — Znak výpadku spojení, který stojí vždycky vedle jeho popisku ([label]): v pilulce hledání místo lupy, v hlavičce konverzace na začátku podtitulu. Jeden znak pro „nejsem připojený" napříč aplikací.
- `rememberShownConnection` — Stav spojení, jak se má ukázat: `null`, dokud je všechno v pořádku.

### ContentDropOverlay.kt

- `ContentDropOverlay` — Výzva přes celou [ContentDropArea], dokud se nad ní drží přetahované soubory. Závoj přes konverzaci a uprostřed karta `primaryContainer` s obrysem `primary` — plocha, do které se „pouští", ne jen tón přes obsah, aby bylo jasné, že pustit…

### ContentTarget.kt

- `RegisterContentTarget` — Přihlásí pole u plochy kolem ([ContentDropArea]), dokud je složené. O tom, co plocha přijme, tak rozhoduje pole se svými právy; bez pole (kanál jen ke čtení, výběr zpráv) plocha odmítne.

### ContextClickable.kt

- `Modifier.contextClickable` — `combinedClickable`, u kterého pravé tlačítko myši udělá totéž co podržení ([onLongClick]). **Holé `combinedClickable` se v aplikaci nepoužívá** — hlídá to `verifyContextClickable`.
- `Modifier.onSecondaryClick` — Pravé tlačítko myši spustí [onClick]; `null` = nic (a událost jde dál). Pro místa, kde se podržení detekuje vlastním gestem, ne přes [contextClickable] (odkaz v textu, odesílací tlačítko, přepínač chatů).

### CountdownSnackbar.kt

- `CountdownSnackbarHost` — Obsah `SnackbarHost`, který snackbar s odpočtem ([CountdownSnackbarVisuals]) kreslí s kroužkem a ostatní jako obyčejný M3 `Snackbar`. Patří do každého hostitele, který odpočet může dostat.

### CountryPickerSheet.kt

- `CountryPickerSheet` — Výběr země: předvolba při přihlášení a země, ze kterých se smí hlasovat v anketě kanálu. Sheet, ne vlastní obrazovka: přihlášení žádnou navigaci nemá a kvůli jednomu seznamu by se kolem něj musela stavět.

### CustomEmoji.kt

- `CustomEmojiIcon` — Vlastní emoji samo o sobě, ne v textu: reakce, ikona tlačítka bota. Obrázek ve čtverci [size], kde by jinak stál glyf obyčejného emoji.
- `CustomEmojiImage` — Vlastní emoji na místě náhradního znaku.
- `EmojiStatusBadge` — Emoji status za jménem (viz `statusEmojiId`).
- `Modifier.tinted` — Obarví obsah jednou barvou a zachová jeho průhlednost (`SrcIn` nad vlastní vrstvou).

### DarkSystemBars.kt

- `DarkSystemBars` — Světlé ikony systémových lišt po dobu, kdy je obrazovka na tmavém podkladu bez ohledu na motiv (prohlížeč médií, náhled přílohy, ořez fotky, tmavá hlavička mini aplikace).

### DayRangeDialog.kt

- `DayRangeDialog` — **Výběr rozsahu dnů v minulosti** (vymazání historie za vybrané dny, export chatu za období): kalendář M3 v dialogu, budoucí dny vybrat nejde, jediný den = začátek i konec stejný. [onPick] dostane první a poslední den včetně jako MÍSTNÍ…

### DirectMessagesMark.kt

- `DirectMessagesMark` — Obálka před názvem chatu přímých zpráv kanálu. Chat nese název kanálu, takže by bez ní v seznamu vypadal jako tentýž kanál podruhé. Stejné místo a velikost jako zámek tajného chatu.

### DragReorder.kt

- `Modifier.dragHandle` — Úchyt: tah začíná hned, bez podržení — podržení položky patří její nabídce.
- `Modifier.draggedItem` — Položka, která se dá táhnout: posun pod prstem a nad sousedy, dokud se táhne.
- `rememberDragReorderState`

### EditablePhoto.kt

- `EditablePhoto` — Fotka v úpravě profilu nebo skupiny a kanálu: [avatar] o velikosti [avatarSize], přes něj během nahrávání vlnité kolečko (jako průběh nahrávání přílohy), pod ním tlačítka Změnit fotku ([onPick]), Fotka z emoji ([onEmoji]) a s [onDelete]…

### EmbeddedMediaPicker.kt

- `EmbeddedMediaPicker` — Vykreslí vestavěný výběr na místo, které dostane. Potřebuje **pevnou velikost** od volajícího: na Androidu je to cizí okno (`SurfaceView`), které se s rodičem neposouvá a neumí prolínat.
- `embeddedMediaPickerAvailable` — Výběr fotek kreslený UVNITŘ aplikace, ne jako odchod do systémové obrazovky.
- `rememberEmbeddedMediaSelection`

### ExpandArrow.kt

- `ExpandArrow` — Šipka u rozbalovacího prvku (řádek s nabídkou, split button, rozbalovací řádek sheetu): při [expanded] se otočí o 180° pružinou z `MotionScheme`. Dřív si ji osm míst počítalo samo. [animationSpec] jen tam, kde překmit šipky ruší (pruh…

### ExpandedSheet.kt

- `rememberExpandedSheetState` — Stav modálního sheetu, který se otevírá **rovnou celý** — do výšky obsahu, u vyššího obsahu přes celou obrazovku. Žádný sheet v aplikaci se neotevírá napůl; hlídá to `verifyExpandedSheets` (každý `ModalBottomSheet` dostane stav odsud).

### ExpressiveChips.kt

- `ExpressiveAssistChip` — `AssistChip`, který mění tvar při stisku jako ostatní čipy a tlačítka (M3 Expressive).
- `ExpressiveSuggestionChip` — `SuggestionChip` s tvarem při stisku; proč obal, viz [ExpressiveAssistChip].
- `chipPressShape` — Tvar čipu podle stisku: 12 dp, stisknutý 8 dp — jako `FilterChipDefaults.shapes()`, ať čip bez výběru a s výběrem reagují stejně. Pružina je `fastSpatialSpec` jako v material3 (`SelectableChip`); překmit nevadí, roh nejede k nule.

### ExpressiveMenu.kt

- `ExpressiveMenu` — Nabídka v podobě M3 Expressive: položky ve skupinách (`DropdownMenuGroup`) se společným zaoblením krajních položek, mezi skupinami mezera.
- `MenuColors` — Barvy nabídky: plocha skupin i položek je `surfaceContainerHighest`, ne výchozí `surfaceContainerLow` z M3 Expressive (`StandardMenuTokens`).
- `Modifier.menuScroll` — Obsah nabídky roluje, když se nevejde do okna. `DropdownMenuPopup` z material3 Expressive to na rozdíl od starého `DropdownMenu` nedělá sám (1.12: `DropdownMenuPopupContent` je holý `Column`): okno nabídky je nejvýš tak vysoké jako…
- `menuGroupShape` — Tvar skupiny nabídky: [MenuDefaults.groupShape] BEZ přechodu do „neaktivního" tvaru.

### ExternalLinkRow.kt

- `ExternalLinkRow` — Řádek, který vede VEN z aplikace — do prohlížeče (zdrojáky, podmínky) nebo do systémového nastavení (povolení notifikací, zvuk kanálu). Ikona vpravo to říká předem, aby se nečekala další obrazovka Nastavení. Leží v bloku řádků, plochu mu…

### FaceStack.kt

- `FaceStack` — Hromádka tváří přes sebe — kdo naposledy hlasoval v anketě nebo komentoval příspěvek. Nejnovější (první) leží navrchu a každou obtáčí lem v barvě plochy [ringColor], aby se od sousední oddělila. Čtečce obrazovky nic neříká: jména jsou tam…

### FadingEdges.kt

- `Modifier.horizontalFadingEdges` — Vybledne okraj vodorovně posouvané řady tam, kde obsah pokračuje ([state]).
- `Modifier.topFadingEdge` — Vybledne horní okraj svislého seznamu, když je odscrollovaný ([state]).

### FileDragSource.kt

- `Modifier.fileDragSource` — Tah myší vytáhne soubor z okna ven — do Průzkumníka, Finderu, e-mailu. [file] se ptá až při začátku tahu; `null` = teď není co táhnout (soubor ještě není stažený) a tah propadne dál (výběr textu v bublině). Na telefonu nic nedělá — tah…

### FolderChatsSheet.kt

- `CheckableChatRows` — Zaškrtávací řádky chatů v bloku zaoblených řádků. Ťuknutí bere celý řádek, zaškrtávátko jen ukazuje stav. Sdílí ho náhled sdílené složky, nové chaty ve složce, úprava odkazu na složku a dotaz, které chaty opustit při smazání složky — tatáž…
- `FolderChatsSheet` — Sheet se složkou a chaty, ke kterým se uživatel připojí: ikona a název složky, věta, zaškrtávací řádky chatů (všechny zaškrtnuté, jdou odškrtnout) a tlačítko. Kreslí ho náhled sdílené složky z odkazu i nové chaty, které autor do přidané…

### FormRows.kt

- `GroupTitle` — **Nadpis nad blokem řádků.** Lícuje s okrajem bloku (16 dp od kraje obsahu). Svislé odsazení nedává: v [TitledGroup] mezeru drží sloupec, v lazy seznamu ji volající přidá modifikátorem. [action] stojí vpravo a lícuje s okrajem bloku, ne s…
- `SwitchListItem` — **Řádek s přepínačem.** Klikání nese celý řádek (`toggleable(role = Switch)`), [IconSwitch] je jen ukazatel stavu — čtečka obrazovky čte stav z řádku a ťuknutí kamkoli na něj přepne. Přepnutí hlásí haptika ([toggle]); volající ji už…
- `TitledGroup` — **Blok řádků s nadpisem** ([GroupTitle] nad [GroupedColumn]).
- `Modifier.groupRowBackground` — Podklad a ořez řádku bloku tam, kde ho nekreslí [GroupedColumn]: lazy seznam formuláře, ve kterém rozestupy dává seznam a tvar podle pozice volající ([groupItemShape]).

### FormScreen.kt

- `FormColumn` — Obsah formuláře pod lištou `Scaffold`u ([padding]): posouvá se, uhne klávesnici, pole jsou od sebe 16 dp. Fotka nahoře se zarovnává na střed ([horizontalAlignment]).
- `FormTopBar` — Lišta formuláře, který něco zakládá nebo posílá (nová skupina nebo kanál, nový kontakt, příběh): [title], šipka zpět a hlavní akce [saveLabel]. Během akce ([busy]) je šipka zamčená a místo tlačítka je indikátor čekání.

### FullScreenDialog.kt

- `FullScreenDialog` — Dialog přes celé okno i pod systémové lišty, na tmavém pozadí (prohlížeč ukázek mini aplikace). Obsah si insety bere sám (`safeDrawing`). Společné `DialogProperties` to neumí: Android na to má `decorFitsSystemWindows`, iOS…

### GroupListPage.kt

- `CircleRowIcon` — Ikona v tónovaném kolečku na začátku řádku bloku (složky, pozvánky, proxy): akce nebo platná položka v akcentu, ostatní tlumeně.
- `GroupAddRow` — Řádek bloku, který do něj přidává (Nová složka, Vytvořit odkaz, Přidat proxy, Přidat zkratku): plus v akcentovém kolečku a popisek v akcentu. Stojí jako první řádek bloku, [shape] je jeho tvar podle místa v bloku (`groupItemShape`).
- `GroupListPage` — Stránka z bloků řádků pod lištou `Scaffold`u (proxy, textové zkratky, složky chatů, sady samolepek, pozvánky, žádosti o vstup): odsazení od okrajů a od lišty podle [padding], rozestup řádků bloku a nahoře případně vysvětlující věta [help].

### GroupedList.kt

- `GroupBreak` — Zlom uvnitř [GroupedColumn]: blok se tu rozdělí na dva, každý se svými krajními zaobleními. Náhrada dělicí čáry — ta mezi zaoblenými řádky působí jako pozůstatek karty se seznamem.
- `GroupEmptyRow` — Prázdný blok: „tady zatím nic není" uprostřed obrazovky, kde by stál blok zaoblených řádků (žádné pozvánky, žádné vlastní sady samolepek, hledání bez výsledku). Jeden řádek v týchž barvách a tvaru jako blok, takže prázdný seznam vypadá jako…
- `GroupedColumn` — Sloupec, ze kterého je **blok zaoblených řádků sám**: každé dítě je jeden řádek, dostane tvar podle pozice ([groupItemShape]), podklad [containerColor] a ořez (vlnka po ťuknutí nepřeteče přes zaoblení). Řádky tak nemusí vědět, kolikátý jsou…
- `Modifier.groupPress` — Stisk řádku bloku pro tvar ([animatedGroupItemShape]) tam, kde řádek nekreslí [groupedItem] (plochu má jinou, třeba sklo pruhů nad konverzací): události jen poslouchá, se zpožděním a se zrušením posunem, jako [groupedItem].
- `Modifier.groupedItem` — Řádek bloku v lazy seznamu (výsledky hledání, koncepty, výběr země): okraj, spára nad ním, tvar podle pozice, podklad a ořez — vlnka po ťuknutí nepřeteče přes zaoblení. Klikání patří ZA tenhle modifikátor. V obyčejném sloupci je na to…
- `animatedGroupItemShape` — **Tvar řádku bloku s animací výběru a stisku.** Stisknutý řádek se z bloku vyčlení: všechna nároží [PRESSED_CORNER] (M3 Expressive `ListTokens.ItemPressedContainerExpressiveShape`, `CornerLarge`), stejně jako se stisknuté tlačítko zaoblí…

### HideSystemBars.kt

- `HideSystemBars` — Celá obrazovka bez systémových lišt, dokud je [hidden] (a dokud je v kompozici). Lišty jde dočasně vytáhnout tahem od okraje; s odchodem z kompozice se vrátí.

### HighlightTarget.kt

- `Modifier.highlightAnchor` — Kotva řádku s názvem [title]: je-li to právě hledaná volba ([LocalHighlightTarget]), řádek se po příjezdu obrazovky doscrolluje do pohledu a dvakrát se rozsvítí tónem `primary`.

### IconSwitch.kt

- `IconSwitch` — Přepínač s ikonou v jezdci: fajfka zapnutý, křížek vypnutý. Stav tak nese i tvar, ne jen barva — pozná ho i barvoslepý a v paletě se zvýšeným kontrastem, kde barvy stop splývají.

### IntroEmptyState.kt

- `IntroEmptyState` — Prázdný stav s úvodní animací: uvítací tvar ([IntroShape]) a pod ním text, který naskočí za ním. Běží při každém zobrazení a pak se nic nehýbe — prázdný stav, který pořád pulzuje, by táhl pozornost od toho, co se na obrazovce dá dělat.

### IntroShape.kt

- `IntroShape` — Uvítací tvar: naroste, protočí se a projde sledem tvarů M3 Expressive ([ShapeMorphs.Intro]), až se zastaví na zaoblené hvězdě; ikona uvnitř naskočí za ním. Běží při každém zobrazení a pak stojí.

### KeepScreenOn.kt

- `KeepScreenOn` — Displej nezhasne, dokud je tohle v kompozici — přehrávané video.

### KeyboardAway.kt

- `rememberAfterKeyboardHidden` — Schová klávesnici a akci pustí, až klávesnice sjede. Bez otevřené klávesnice hned.

### KeyboardContent.kt

- `ClipboardPasteSuggestion` — Návrh vložit obrázek nebo GIF ze schránky tlačítkem, které kreslí SYSTÉM — na iOS `UIPasteControl`. Jen tak se vložení obejde bez dotazu „Povolit vložení?": iOS ho neklade, když uživatel ťukne na jeho vlastní tlačítko, kdežto položka…
- `ContentDropArea` — Plocha, na kterou jde pustit soubory pro pole uvnitř ([KeyboardContentReceiver]) — celá konverzace, ne jen pole: myší přes velké okno i prstem přes rozložený Fold se do jednoho řádku trefuje špatně. Přijímá jen, dokud je pole složené, a…
- `KeyboardContentReceiver` — Řekne klávesnici, že pole v [content] přijme obrázky a GIFy, a vložený obsah připraví k odeslání. Totéž platí pro obrázek nebo GIF ve schránce: kontextová nabídka pole dostane položku „Vložit GIF / obrázek" (systémové „Vložit" umí jen…

### KeyboardShortcuts.kt

- `windowKeyboardShortcuts` — Zkratky okna, ve kterém se skládá ([LocalKeyboardShortcuts]), jinak ty z Koinu.

### LastMessageFlight.kt

- `Modifier.chatLastMessageSource` — Náhled poslední zprávy v řádku seznamu: odtud vyrůstá její bublina v konverzaci ([chatLastMessageTarget]), jako avatar a název letí do hlavičky. Patří na prázdnou plochu přes celý náhled; [textStart] je, kde v ní začíná text zprávy (za…
- `Modifier.chatLastMessageTarget` — Bublina poslední zprávy chatu, která za letu ze seznamu vyrůstá z náhledu v řádku ([chatLastMessageSource]) — container transform uvnitř container transformu, stejně jako let odeslané zprávy z pole (`sendFlightTarget`).
- `Modifier.chatLastMessageText` — Text bubliny poslední zprávy [newestInChat] písmem [style]: na něm přistává text náhledu v řádku, když se chat otevírá ze seznamu nebo se do něj vrací ([chatLastMessageTarget]). Bez něj (fotka bez popisku, hudba) letí bublina rohem na…
- `chatLastMessageSurfaceAlpha` — Průhlednost plochy bubliny [newestInChat] za letu ze seznamu, čtená při kreslení; `null` = bublina nikam neletí a plochu kreslí celou. Náhled v řádku žádnou plochu nemá — kdyby letěla celá, vynořil by se z holého textu barevný obdélník a…
- `chatPreviewTextStyle` — Písmo náhledu poslední zprávy v řádku seznamu chatů. Na jeho velikost se za letu zmenšuje text bubliny ([chatLastMessageText]), proto ho náhled nebere jinde.

### LinkQrSheet.kt

- `LinkQrSheet` — **QR kód odkazu** na veřejný chat, uživatele nebo pozvánku, se sdílením a kopírováním odkazu. Tentýž jazyk jako „Můj QR kód" (`MyQrCodeSheet`): kdo stojí vedle, naskenuje kód, komu se posílá, dostane odkaz.

### LoadMoreAtEnd.kt

- `LoadMoreAtEnd` — Dotáhne další stránku, jakmile se složí jedna z posledních [threshold] položek lazy seznamu nebo mřížky; volá se z obsahu položky s jejím [index] a počtem [count].

### MediaBackdrop.kt

- `ambientBlurStyle` — Rozostřené pozadí pod snímkem: prohlížeč médií i potvrzení sdílení do jednoho chatu.

### MediaCarousel.kt

- `MediaCarousel` — Snímky vedle sebe na rozostřeném pozadí: prohlížeč médií i potvrzení sdílení do chatu.

### MediaPageLayout.kt

- `MediaPageLayout` — Stránka prohlížeče: **karta se snímkem a pod ní popisek**, obojí svisle na středu.

### MediaTileBadge.kt

- `MediaTileBadge` — Štítek v rohu dlaždice média (galerie, sdílená média v profilu, přílohy před odesláním): ikona [icon], text [text], nebo obojí. Bílá na tmavé pilulce, ne barva z motivu — leží na libovolném obrázku a jen tak je čitelný na světlém i tmavém…
- `VideoDurationBadge` — Video na dlaždici: ikona přehrání a délka („1:24"); bez známé délky jen ikona.

### MediaVolume.kt

- `rememberMediaVolume` — `null`, kde to nejde: iOS hlasitost systému z aplikace nastavit nedovolí (jen přes `MPVolumeView`) a desktop gesto prstem nemá. Na Androidu taky u zařízení s pevnou hlasitostí.

### MediumButton.kt

- `MediumButton` — **Hlavní akce obrazovky přes celou šířku** ve velikosti M3 Expressive „medium": přihlásit, připojit se ke kanálu, zapnout zámek, přidat sadu samolepek, odhlásit.
- `MediumButtonIcon` — Ikona v [MediumButton]: velikost a mezera k popisku podle velikosti tlačítka.

### MenuPopup.kt

- `CloseOnTapOutside` — Zavře nabídku ([onClose]) ťuknutím mimo její okno, ale až po PUŠTĚNÍ prstu; dotyk, který si vezme systém (gesto zpět), nabídku nezavře. Patří do obsahu okna s [LeveledMenuPopupProperties].

### MessageTextSize.kt

- `messageTextStyle` — Písmo textu zpráv: `bodyLarge` zvětšený na [LocalMessageTextSize].

### MorphShape.kt

- `animateMorph` — Průběh přechodu kruh (false) ↔ tvar (true) pružinou z `MotionScheme`. Pružina přestřelí, [MorphShape] si průběh ořízne sám.

### NoticeCard.kt

- `NoticeCard` — **Oznamovací karta nad seznamem chatů** (aktualizace, rada od Telegramu, zmrazený účet, nové chaty ve složce, narozeniny, čeká na odpověď): plocha v tónové roli [tone], hlavička s ikonou v kruhu akcentu, názvem a případně [text] pod ním, a…
- `NoticeCardRow` — Dlaždice člověka nebo chatu na [NoticeCard]: avatar, název a řádek pod ním. Stojí na vlastní ploše `groupRow`, ne přímo na kartě — barvy avatarů jsou container role, takže avatar v barvě karty na ní zmizel (ověřeno na emulátoru: z „PS"…
- `noticeColors`

### OverflowMenuButton.kt

- `OverflowMenuButton` — Tlačítko ⋮ s nabídkou ([ExpressiveMenu]) — v horní liště, v řádku (sada samolepek, proxy), v pruhu nad konverzací. Stav otevření drží samo a nabídka se po výběru položky zavře sama, takže položky v [groups] nic zavírat nemusí. Dřív bylo ve…

### PeoplePicker.kt

- `contactsSection` — Oddíl „Kontakty" ve výběru lidí (nová konverzace, přidání členů, blokování).
- `foundChatsSection` — Oddíl „Chaty" s nalezenými chaty, které nejsou mezi kontakty.
- `peoplePickerEmpty` — Prázdný výběr lidí: bez dotazu „nemáš kontakty" ([text] je rada, jak někoho najít), s dotazem jen „nic nenalezeno" — dvě různé situace a rada dává smysl jen u té první.

### PhoneField.kt

- `PhoneField` — Země a číslo jako **jeden blok**, ne dvě nesouvisející pole: předvolba bez země nic neznamená a naopak. Stejný jazyk jako skupiny v Nastavení — nadpis a obsah drží pohromadě.

### PhotoCropOverlay.kt

- `PhotoCropOverlay` — Ořez profilové fotky: fotka pod kruhovým výřezem, posun a přiblížení prsty, „Hotovo" vrátí výřez ([CropRegion]). Ořezává až platforma ([SquarePhoto]) — tady se jen vybírá.

### PinPad.kt

- `PinDots` — Tečky znázorňující zadané číslice PINu v Material 3 Expressive stylu.
- `PinKeypad` — Numerická klávesnice 3 × 4 pro zadávání PINu v Material 3 Expressive stylu.
- `PinLayout` — Rozvržení obrazovky s PINem: [header] (nadpis, hláška, tečky) a pod ním klávesnice — na nízkém širokém okně vedle sebe. Sdílí ho zamykací obrazovka i zadávání PINu v Nastavení.
- `rememberBlockRemainingSeconds` — Kolik celých vteřin ještě běží brzda pokusů o PIN, která skončí v [blockedUntil] ([LockClock.elapsedMillis]); 0 = žádná. Dokud běží, přepočítává se dvakrát za vteřinu. Odpočet sdílí obrazovka zámku, ověření PINu v Nastavení a brána…

### PlumeMaterialTheme.kt

- `PlumeMaterialTheme` — `MaterialExpressiveTheme` a s ním barvy pro sdílené komponenty (`LocalPlumeColors`, `:client:ui-components`).

### Presence.kt

- `describe`

### PrivacyCover.kt

- `PrivacyCover` — Zakryje obsah aplikace v přepínači aplikací, dokud je [enabled] (zapnutý zámek aplikace).

### QrCode.kt

- `QrCode` — QR kód na kartě telefonu ([QrCard] z `:client:ui-components` s tvarem M3), ostrý v každé velikosti. Klidová zóna 16 dp — standard chce 4 moduly, u zaoblené karty stačí méně.

### QrScanner.kt

- `rememberQrScanner` — Čtečka QR kódů přes celou obrazovku. Vrací funkci, která ji spustí; přečtený obsah přijde do [onScanned], zrušení nic nevolá.

### ReactionGlyph.kt

- `ReactionGlyph` — Reakce jako znak: obyčejné emoji jako text, vlastní (klíč s id) jako obrázek velikosti [size]. Písmo emoji je mimo typografickou škálu schválně: u emoji je nosná celá kresba, ne výška písmen, takže by v roli působilo menší; 0,85 × [size] ho…

### ReadingListBody.kt

- `ReadingListBody` — Obsah obrazovky se seznamem řádků bloku uprostřed v šířce pro čtení ([ContentWidth.Reading]; přehled kanálů): do načtení ([items] `null`) čekání, prázdný seznam jako [IntroEmptyState], jinak seznam. Bez vodorovného okraje — řádky bloku…

### RememberLast.kt

- `rememberLastNonNull` — Poslední nenulová hodnota [value]. Pro obsah, který po zmizení hodnoty ze stavu ještě odchází animací (`AnimatedVisibility`, `AnimatedContent`): bez ní by se v posledních snímcích kreslil prázdný, nebo by spadl na `!!`.

### RemoteImage.kt

- `BlurredThumbnail` — Jen rozmazaný náhled ze zprávy, BEZ stahování — pro obsah, který má zůstat skrytý (spoiler v citaci). [RemoteImage] by si stáhl i ostrou verzi a po chvíli ji prolnul.
- `RemoteImage` — Obrázek ze souboru spravovaného TDLib.
- `rememberFileState` — Stav souboru, nebo [FileState.Pending] když id není. S [download] `false` se jen sleduje, stahování se nespustí ([FileRepository.observe]).

### ReorderList.kt

- `ReorderHint` — Věta nad seznamem v režimu uspořádání („Pořadí změníš tažením…").
- `ReorderSheetHeader` — Hlavička přeskládání v sheetu: [title] a „Hotovo" ([onDone], bez něj se nenabízí — třeba u prázdného alba). [navigation] je šipka zpět, když sheet vede z jiného panelu.
- `ReorderSheetList` — Seznam k přeskládání v sheetu nad [reorder] (hudba v profilu, alba, příběhy v albu): řádky s úchytem ([reorderItems] bez animace — seznam je krátký), nejvýš [ReorderSheetMaxHeight].
- `rememberLocalReorder` — [LocalReorder] nad [items]; nový seznam (jiný počet, načtený obsah) pořadí založí znovu.
- `rememberPinnedReorderDrag` — Uspořádání připnutých přímo v seznamu (chaty, témata): zpět režim zruší bez uložení ([onCancel]), teprve další zpět odejde. Táhnout jde jen položky [movableIds]; `null` = režim neběží. Pořadí drží ViewModel, [onMove] dostane klíče položek.

### ReorderRow.kt

- `ReorderRow` — Řádek v režimu uspořádání: [leading] (ikona, tvář), název a úchyt. Tah začíná na úchytu hned, bez podržení ([dragHandle]). Čtečka obrazovky tahat neumí, takže řádek nese akce „Posunout nahoru / dolů" ([onMoveUp], [onMoveDown]; `null` = na…
- `ReorderTopBar` — Hlavička režimu uspořádání (připnutá témata, připnuté chaty): ✕ zahodí změny, „Hotovo" je odešle. Sdílená, aby oba režimy vypadaly i ovládaly se stejně.

### ReportDrawn.kt

- `ReportDrawnWhen` — Ohlásí systému, že obrazovka po startu ukazuje skutečný obsah, jakmile [ready] vrátí `true` (Android `reportFullyDrawn` přes `ReportDrawnWhen`). První snímek bývá ještě bez dat; z tohohle hlášení počítá „Fully drawn" v logu, Play vitals i…

### RestoringScrollState.kt

- `rememberRestoringScrollState` — `rememberScrollState()` pro svislý obsah obrazovky, který po návratu z jiné obrazovky drží pozici, i když obsah doroste až po prvním snímku.

### RichText.kt

- `RichText` — Text zprávy i s formátováním, které k němu Telegram posílá.

### RollingNumber.kt

- `RollingNumber` — Přetáčené číslo (`RollingNumber` z `:client:ui-components`, sdílené s televizí a hodinkami) s výchozím písmem a barvou z M3 jako `Text`: [LocalTextStyle] a [LocalContentColor], když barvu neurčí ani [color], ani [style].

### RootOverlay.kt

- `RootOverlay` — Vykreslí [content] z kořene kompozice, s composition localy volajícího. Existuje kvůli chybě Compose Multiplatform na skiko (desktop): vrstva překryvu, jejíž hostitel zmizí z kompozice **během měření** (větev `BoxWithConstraints` podle…
- `RootOverlayHost` — Poskytne [RootOverlayHost] obsahu a za ním vykreslí zaregistrované překryvy. Musí ležet v **hlavní** kompozici (ne pod `SubcomposeLayout` – `BoxWithConstraints`, `Scaffold`, lazy seznam), jinak by se překryvy zase odebíraly během měření…

### SaveActionButton.kt

- `SaveActionButton` — Hlavní akce v hlavičce obrazovky — „Uložit", „Přidat", „Vytvořit", „Hotovo". Plné tlačítko, ne `TextButton`: je to hlavní akce obrazovky a holý text vedle ikon v liště se od nich neodlišil (M3 Expressive dává potvrzení plochu). Tvar se při…

### SavedTopicUi.kt

- `SavedTopicAvatar` — Tvář tématu: fotka zdrojového chatu v tvaru podle jeho druhu, u Mých poznámek záložka Uložených zpráv (jsou to ony), u skrytého autora iniciála z pojmenování.
- `savedTopicTitle` — Název tématu Uložených zpráv: zdrojový chat, nebo pojmenování od nás (Moje poznámky, skrytý autor). Chat, který TDLib nezná (smazaný, opuštěný), má obecný název.

### ScreenBrightness.kt

- `rememberScreenBrightness` — `null`, kde jas měnit nejde (desktop).

### ScreenOrientation.kt

- `LockScreenOrientation` — Vynutí [orientation], dokud je v kompozici; `null` = nic nežádá, platí senzor a systémová volba automatického otáčení.
- `screenOrientationLockSupported` — Dá se tu orientace vynutit?

### ScreenReader.kt

- `rememberScreenReaderEnabled` — Běží čtečka obrazovky, která čte to, čeho se prst dotkne (TalkBack s prozkoumáváním dotykem, VoiceOver)? Mění se za běhu.

### SearchPill.kt

- `ControlledSearchPill` — **Řízená** pilulka: text drží volající ([query]). Pro hledání, které se mění i zvenku — výběr kategorie samolepek pole vymaže. Hodnota musí být Compose stav na obrazovce, ne `StateFlow` z ViewModelu: ten by do pole dorazil o dispatch…
- `SearchPill` — Vyhledávací pilulka — **jeden prvek pro hledání v celé aplikaci**: hlavička seznamu chatů, hledání v konverzaci, výběr chatu (přeposlání, sdílení) i hledání emoji, samolepek a GIFů. Různě vypadající pole by znamenala, že uživatel u každé…

### SecretChatLock.kt

- `SecretChatLock` — Zámek před jménem tajného chatu — v seznamu i v hlavičce. Protějšek s tajným chatem má obvykle i obyčejný chat se stejným jménem a fotkou; bez zámku by je nešlo rozeznat.

### SectionLoading.kt

- `SectionLoadFailed` — Obsah sekce Nastavení (Zařízení, Úložiště) se nenačetl: [text] a „Zkusit znovu" ([onRetry]). Sekce zůstává na místě, chyba je jen v jejím těle — proto blok, ne prázdný stav obrazovky.
- `SectionLoading` — Obsah sekce Nastavení se načítá ([SectionLoadFailed], když se to nepovede).

### SecureScreen.kt

- `SecureScreen` — Zakáže snímky a nahrávání obrazovky, dokud je [enabled] a obrazovka složená — pro zapnutý zámek aplikace a mizející média v prohlížeči. Žádosti se počítají: zákaz zmizí, až odejde poslední, kdo o něj žádal (zavřený prohlížeč ho zámku…

### SecurityBadge.kt

- `SecurityBadge` — **Odznak zabezpečení** nad nadpisem obrazovky: zámek aplikace, obrazovka zámku, dvoufázové ověření. Tvar `Gem` (bez morfu) jako štít — dřív tu byl kruh, tedy tvar bez výrazu, a každá ze tří obrazovek měla jinou velikost i vlastní kopii.…

### SenderColor.kt

- `senderColor` — Stálá barva odesílatele ve skupině — jméno nad zprávou a proužek citace.
- `telegramAccentColor` — Barva z Telegramu (`accent_color_id`) — u reklamy (`sponsoredMessage.accent_color_id`).

### SharedTransition.kt

- `Modifier.occludesSharedElements` — Prvek v pásu, pod který letící fotka zajede — kreslí se jako by ležel nad ní.
- `Modifier.sharedElementClipArea` — Změří plochu, do které se ořezávají sdílené prvky pod ní (viz [SharedElementClip]).
- `Modifier.sharedElementOcclusionBand` — Pás, přes který letící fotka smí zajet (viz [SharedElementClip.band]).
- `Modifier.sharedFlight` — Sdílený prvek, jehož viditelnost řídí volající.
- `Modifier.sharedNavElement` — Sdílený prvek napříč obrazovkami `NavDisplay` (položka seznamu → detail).
- `Modifier.sharedNavText` — Totéž pro text.
- `chatAvatarKey` — Klíče letu avataru a názvu chatu. Nesou slot účtu: ve společném seznamu chatů je tentýž chat (společná skupina, soukromý chat s týmž člověkem) dvakrát, z každého účtu jednou, a dva prvky s jedním klíčem by letěly jako jeden.
- `chatOnlineDotKey` — Tečka „je online" na avataru letí VLASTNÍM sdíleným prvkem, ne s avatarem. Avatar se sdílí sám (profil a tvář odesílatele tečku nemají), takže tečka mimo něj zůstávala na obrazovce: avatar odletěl bez ní a tečka se k němu přilepila, až…
- `chatTitleKey`
- `photoKey` — Klíč páru bublina ↔ prohlížeč fotky.
- `rememberSharedElementClip`
- `sharedKey` — Klíč sdíleného prvku v instanci shellu ([LocalSharedElementGeneration]).

### SheetAction.kt

- `ExpandableSheetAction` — Řádek sheetu, který na místě rozbalí své varianty ([content]): doby ztlumení, časy odložení, seznam složek. Varianty patří k položce nad nimi, proto ne další sheet — nabídka pod prstem zůstane stejná. Šipka vpravo se při rozbalení otočí…
- `SheetActionRow` — Řádek nabídky v bottom sheetu — akce nad chatem v seznamu i nad členem skupiny.

### SheetEditorActions.kt

- `SheetEditorActions` — Tlačítka pod editorem v sheetu (textová zkratka, štítek chatu): vlevo Smazat v chybové barvě, jen když se upravuje existující položka ([onDelete] není `null`; potvrzení si řeší volající), vpravo Zrušit a Uložit, které zašedne, dokud…

### SheetTitle.kt

- `SheetIntro` — Začátek sheetu s výběrem (účet pro odkaz, rychlá reakce, výjimky notifikací, alba příběhů): [SheetTitle] a pod ním věta [text], co se vybírá. Odsazení od okrajů sheetu (24 dp) i mezera k obsahu pod ní jsou tu, ať je mají všechny sheety…
- `SheetTitle` — **Nadpis modálního sheetu.** Jedna role pro všechny: `titleLargeEmphasized`.

### SnackbarMessage.kt

- `SnackbarMessage` — Jednorázová hláška ze stavu ViewModelu (chyba, potvrzení) do snackbaru: jakmile [message] přijde, zavolá [onShown] (ViewModel ji ze stavu smaže) a ukáže ji.

### SponsorInfo.kt

- `SponsorInfoDialog` — Dialog s [sponsorInfoText] — společný pro reklamu v kanálu, u bota i ve videu.

### StaticMap.kt

- `StaticMap` — Statická mapa kolem polohy se špendlíkem uprostřed.

### StatusBarArea.kt

- `statusBarArea` — Místo stavového řádku, i když je zrovna schovaný (Android `statusBarsIgnoringVisibility`). Na to, co pod stavový řádek patřit nemá nikdy — ani když ho systém vynuceně drží vidět, ačkoli aplikace ho schovat chtěla (a hlásí jí, že schovaný…

### StrayTapGuard.kt

- `Modifier.strayTapGuard` — Pojistka nad řadou tlačítek, která mění stav jedním ťuknutím (pruh reakcí): nechtěný dotyk spotřebuje, takže `clickable` potomků ho vyhodnotí jako zrušený a nic se nestane.

### SwipeThresholdBadge.kt

- `SwipeThresholdBadge` — Ikona pod taženou položkou, která ukáže, že gesto překročilo práh (archivace chatu tahem, odpověď tahem na zprávu). Do prahu je to kolečko v [idleFill]; za prahem naroste, morfne do sušenky ([ShapeMorphs.Rest]) a vyplní se akcentem. Haptika…

### SyncedTextFieldState.kt

- `rememberSyncedTextFieldState` — Stav pole ([TextFieldState]) svázaný s hodnotou zvenku: psaní jde do [onValueChange], změna [value] zvenku (ViewModel pole vyčistí) se do stavu promítne. Pro pole, která od Compose 1.13 existují jen se stavem (`SecureTextField`…

### TelegramLinkHandling.kt

- `rememberTelegramLinkHandling` — Systémová volba „Otevírat podporované odkazy", nebo `null`, kde žádná není.

### TextFieldSlot.kt

- `TextFieldSlot` — Slot textového pole (`leadingIcon` / `trailingIcon`) s tlačítkem nebo jiným ovládacím prvkem, nad kterým má myš obyčejný kurzor, ne textový.

### TopicIcon.kt

- `ForumTopicIcon` — Ikona tématu: vlastní emoji, když ho téma má, jinak bublina v barvě tématu s počátečním písmenem. Obecné téma má `#` — tak ho znají lidé z oficiálních klientů.

### TopicListBody.kt

- `TopicListBody` — Obsah obrazovky se seznamem témat nebo vláken (Uložené zprávy, přímé zprávy kanálu) pod lištou `Scaffold`u s `contentWindowInsets = WindowInsets(0)`: do načtení ([topics] `null`) čekání, prázdný seznam jako [IntroEmptyState], jinak seznam…

### TopicListRow.kt

- `TopicListRow` — Řádek vlákna v seznamu uvnitř chatu: téma skupiny, téma Uložených zpráv, vlákno přímých zpráv kanálu. Kostra je společná (plocha bloku, podržení jako u chatu, ikona nebo avatar [leading], nad náhledem [preview] název a čas), liší se jen…
- `TopicListTitle` — Titul horní lišty seznamu vláken: avatar a název chatu, které přiletí ze seznamu chatů (sdílené klíče jako v hlavičce konverzace), a pod nimi [subtitle] („Témata", „Přímé zprávy"). S [onOpenProfile] se ťuknutím otevře profil; vlnka je v…
- `TopicPreviewText` — Náhled poslední zprávy v [TopicListRow]: jeden řádek, zalomení jako mezery, vlastní emoji v textu. [prefix] (koncept, odesílatel) stojí před textem ve vlastním stylu.
- `TopicRowIcon` — Malá ikona v řádku názvu [TopicListRow] (špendlík, zámek, ztlumení); popis čte čtečka.

### TopicMenuSheet.kt

- `TopicMenuSheet` — Nabídka nad vláknem v seznamu (podržení [TopicListRow]: téma skupiny, téma Uložených zpráv, vlákno přímých zpráv): nahoře ikona nebo avatar vlákna [icon] a jeho název, pod nimi blok akcí. Nevratná akce ([MenuAction.destructive]) je v…

### UnreadBadge.kt

- `UnreadBadge` — **Odznak nepřečtených** — počet, který se při změně přetočí ([RollingNumber], tabulkové číslice, nad [UNREAD_BADGE_MAX] „999+"), a s [count] 0 tečka (ručně označené jako nepřečtené, zmínka v úzkém pruhu, kam se ikonové odznaky nevejdou).…
- `UnreadBadgeRow` — Odznaky vpravo v řádku chatu nebo tématu: značky a počet nepřečtených ([UnreadSignals] — co ukázat, v jakém pořadí a co ztlumit, rozhoduje `unreadSignals` z ui-model, společné s televizí). Bez ničeho nekreslí nic: ručně označený chat bez…
- `UnreadMarkBadge` — Kulatý odznak s ikonou ([UnreadMark]), velký jako [UnreadBadge] s jednou číslicí. Číslo nenese (kolik jich je, řekne tlačítko v konverzaci) — jde o to, ŽE nějaké jsou. Čtečce popis.

### UploadProgress.kt

- `rememberUploadProgress` — Průběh nahrávání souboru 0f–1f, nebo `null`, když se nenahrává.

### UsernameMessage.kt

- `usernameMessage` — Věta pod polem uživatelského jména a jestli je to chyba; `null` = nápověda. Nejdřív místní pravidla (hned při psaní), pak odpověď serveru.

### VerificationBadge.kt

- `VerificationBadge` — Značka za jménem chatu: ověřený účet ikonou (a značkou ověřovacího bota, má-li ji), podvod a falešný účet štítkem se slovem.

### VideoSticker.kt

- `VideoSticker` — Videosamolepka (`.webm`) podle id souboru: stáhne ji a pustí přes [WebmSticker]. Do té doby, a na platformě, která WebM neumí ([webmStickersSupported]), stojí [placeholder] — statický náhled samolepky. Tam se soubor ani nestahuje.

### VideoTrimBar.kt

- `VideoTrimBar` — Pás snímků videa pod ořezem: bílý rámeček je úsek, který se stane animovanou profilovkou (posouvá se tahem), svislá čárka snímek pro statickou fotku (tahem za ni, nebo ťuknutím kamkoli do pásu). Co je mimo úsek, je ztmavené.

### WheelScroll.kt

- `Modifier.horizontalScrollWithWheel` — `horizontalScroll` s kolečkem myši ([wheelScrollsHorizontally]) — pro řady, které se posouvají do strany a NELEŽÍ ve svislém seznamu.
- `Modifier.wheelScrollsHorizontally` — Svislé kolečko myši nad vodorovně posouvanou řadou ji posouvá do strany ([state] je `ScrollState` z `horizontalScroll`, `LazyListState` z `LazyRow`…).

### WindowFullscreen.kt

- `rememberWindowFullscreen` — Celá obrazovka okna, nebo `null`, kde ji platforma nemá.

### WithTooltip.kt

- `WithTooltip` — Obalí [content] M3 **plain tooltipem** s textem [label]: na desktopu se ukáže při najetí myší, na dotyku při dlouhém stisku (chování `TooltipBox`). Bez textu se kreslí jen [content].

## core/adaptive — panely a rozvržení

Scény panelů, hlavičky, šířky a místo pro tlačítka okna.

### ContentWidth.kt

- `Modifier.centeredColumn` — Obsah nejvýš [maxWidth] široký, na ploše širší vycentrovaný. Sám zabere celou šířku, takže se dá dát rovnou na slot (`bottomBar`) bez obalu.

### ListPaneInsets.kt

- `Modifier.listPaneInsets` — Seznam vlevo v dvoupanelu nestojí u pravého okraje, takže tamní inset (výřez kamery, navigační lišta naležato) mu nepatří — patří panelu vpravo. Bez konzumace se o něj zúžila vyhledávací pilulka nad seznamem a přestala lícovat s chaty pod…

### NothingToPick.kt

- `ReportNothingToPick` — Seznamový panel ohlásí, jestli z něj teď není co vybrat ([nothing]: NAČTENÝ a prázdný seznam). Na široké ploše pak shell přejde na jeden panel a prázdný stav dostane celou plochu: vedle by stál placeholder „vyber chat vlevo" a dva prázdné…

### PaneBand.kt

- `PaneBandActions` — Místo pro akce konverzace na konci lišty bočního sloupce, který stojí v pásu vedle ní ([PaneBand]); akce samotné kreslí scéna ([PaneBandEnd]). Patří do slotu `actions` KAŽDÉ lišty, kterou může sloupec v Chatech mít (profil, kalendář…
- `PaneBandEnd` — Akce konverzace na konci lišty scény Chatů: na pevném místě u pravého okraje oblasti chatu, mimo boční sloupec, takže se při jeho otevření ani zavření nehnou. Dřív je nesla hlavička toho sloupce, který byl zrovna vpravo — z konverzace…
- `PaneBandRowBelow` — Hlavička konverzace má pod řádkem s názvem ještě [height] obsahu (záložky témat). Akce v pásu ([PaneBandEnd]) pak zůstanou v řádku s názvem — jinak sedí ve spodním řádku lišty, tedy vedle záložek. Mimo pás nedělá nic.
- `PaneBandSpace` — Místo pro akce konverzace na konci hlavičky, kterou ve scéně Chatů kreslí scéna sama ([PaneBandEnd]). Mimo scénu nic. Konverzace ho dává místo svých akcí, když je poslala do pásu a vedle ní žádný boční sloupec není — je pak sama u pravého…
- `inPaneBand` — Stojí obrazovka jako boční panel v pásu vedle konverzace? Pak **nemá šipku zpět ani ✕**: je to boční panel a zavírá ho přepínač panelu v pásu (`ProfilePaneButton`), ne vlastní navigace — ani podstránka (úprava kanálu, pozvánky) nad…
- `inSideColumn` — Stojí obrazovka v bočním sloupci vedle jiných panelů? Na rozdíl od [inPaneBand] platí i během odjezdu sloupce, kdy místo pro akce konverzace už nedrží: vlákno komentářů ve sloupci podle toho neposílá své akce do pásu ([publishToPaneBand])…
- `publishToPaneBand` — Pošle [actions] na konec lišty scény Chatů. `true` = kreslí je scéna a volající nechá ve své liště jen jejich místo ([PaneBandSpace]); `false` = kreslí je volající sám (telefon, mimo scénu).
- `rememberPaneBand`

### PaneCard.kt

- `PaneCard` — Panel podle toho, co v něm je, když panely stojí vedle sebe ([LocalPanesSideBySide]):
- `rememberPaneCardDecorator` — Obalí do [PaneCard] každou položku, která patří do panelu list-detail scény ([paneInfo]). Obrazovky přes celou plochu panelem nejsou a zůstávají bez rohů; i ony jsou ale stránkou s bloky řádků (výběr chatu, nová skupina), pokud nejde o…

### PaneDirective.kt

- `contentPaneScaffoldDirective` — [PaneScaffoldDirective] odvozený z rozměrů **content-oblasti**, ne celého okna.

### PaneHeader.kt

- `PaneBody` — Obsah Scaffoldu s hlavičkou nad kartou: začíná pod hlavičkou a má plochu stránky [color], takže pod průhlednou hlavičkou nic neroluje (kartu ořezává `PaneCard`). Bez hlavičky venku je to jen `Box` a [content] dostane [padding] beze změny —…
- `PaneHeader` — Obal hlavičky obrazovky s [Panes.headerOutside]. Vedle jiných panelů leží hlavička na ploše okna: průhledná ([paneHeaderContainerColor]), v barvách aplikace, a karta pod ní začíná.
- `paneHeaderContainerColor` — Plocha hlavičky: nad kartou a na skle průhledná (je vidět plocha okna, sklo), jinak `surface`.
- `paneHeaderOutside` — Obrazovka má hlavičku nad kartou — plochu pod obsahem si kreslí jen pod ní.
- `paneScaffoldColor` — Plocha Scaffoldu obrazovky, která je stránkou s bloky řádků (profil a jeho podstránky): s hlavičkou nad kartou průhledná, plochu dostane až obsah pod hlavičkou ([PaneBody]).

### PaneResize.kt

- `PaneHandleOverlay` — Vrstva přes celou scénu, která posadí táhla [resizes] na předěly jejich panelů, svisle doprostřed. Nic jiného nezachytává — mimo táhla jde dotyk do panelů pod ní.

### SceneBar.kt

- `PublishToSceneBar` — Pošle hlavičku [body] do lišty scény pod klíčem cíle. Kreslí ji [SceneBarSlot] v kontextu položky; na místě nezůstane nic.
- `SceneBarSlot` — Úsek lišty nad kartou položky [key]: hlavička, kterou sem poslala ([PaneHeader]), složená v jejím kontextu. Výška je výška celé řady ([SceneBar.rowHeight]), obsah sedí dole — u karty.
- `rememberSceneBar`

### Tabletop.kt

- `rememberBookHinge` — Pant skládačky napůl otevřené „jako kniha": svislý ohyb, který okno dělí na levou a pravou půlku (`isSeparating`). Meze jsou v souřadnicích OKNA v pixelech; `null`, když okno pantem rozdělené není (telefon, plně otevřená skládačka, pozice…
- `rememberTabletopHinge` — Pant skládačky napůl otevřené „na stole" (tabletop): vodorovný ohyb přes okno dělí displej na horní půlku, která stojí, a spodní, která leží. Meze pantu jsou v souřadnicích OKNA v pixelech; `null`, když okno pantem rozdělené není — telefon…

### WindowControls.kt

- `FullWindowControls` — Obrazovka přes celé okno mimo panely (prohlížeč médií): její horní lišta leží v řádku s tlačítky okna a nechá jim místo ([WindowControlsSpace], [WindowControlsEndSpace]), místo aby stála pod prázdným pruhem titulku. Shora se lišta odsazuje…
- `WindowControlsEndSpace` — Místo pro tlačítka okna na konci řádku akcí horní lišty (Windows: minimalizace, maximalizace, zavření nad nejpravějším panelem). Patří na KONEC slotu `actions` každé horní lišty (`verifyWindowControls`); mimo panel pod tlačítky nezabere…
- `WindowControlsSpace` — Navigační ikona horní lišty s místem pro tlačítka okna před sebou (semafory na Macu nad panelem seznamu): patří do slotu `navigationIcon` každé horní lišty, u vlastní hlavičky na začátek jejího řádku. Ve slotu, ne v `windowInsets` lišty: u…
- `Modifier.belowWindowControls` — Obsah příliš úzký na to, aby stál VEDLE tlačítek okna (sbalený seznam chatů jen s avatary): odsadí se POD ně, o výšku titulku. Mimo panel pod tlačítky nedělá nic.
- `Modifier.windowTitleBarPadding` — Horní odsazení lišty obrazovky přes celé okno ([FullWindowControls]): na telefonu pod stavovou lištu, na desktopu s tlačítky okna přes obsah žádné — lišta je v řádku s nimi. Podmínka se za běhu nemění (strana tlačítek zůstává i na celé…
- `windowControlsAbove` — Leží tlačítka okna nad panelem, jehož okraje jsou [atStart] (začátek řádku) a [atEnd] (konec)? Bez tlačítek přes obsah ([WindowControlsSide.None]) vždycky ano: horní inset (stavová lišta) jde přes celou šířku.

### WindowHeight.kt

- `isWindowHeightCompact` — Okno je nízké — pod 480 dp, třída výšky Compact: telefon naležato (kolem 360 dp po odečtení lišt), malé okno na ploše. Na takovém okně se nevejde to, s čím počítá obrazovka na výšku: velký nadpis, uvítací tvar, klávesnice PINu pod…

## ui-components — všechny klienty

Jen nad Compose foundation, bere je telefon, TV i hodinky (barvy z `LocalPlumeColors`).

### ChatAvatar.kt

- `ChatAvatar` — Avatar chatu — stejný na telefonu, desktopu, iOS, televizi i hodinkách.

### DeliveryIcon.kt

- `DeliveryIcon` — Ikona stavu doručení — hodiny, fajfka, dvojitá fajfka, vykřičník — na telefonu i hodinkách. Stavy rozlišuje TVAR, ne barva: akcent na tónované bublině kontrast nezaručuje (CLAUDE.md). Jen selhání, které uživatel musí zaregistrovat, má…

### DiceLayers.kt

- `DiceLayers` — Hod kostkou, šipkami, míčem nebo automatem: vrstvy animace `.tgs` přes sebe (automat jich má pět) přes sdílený [TgsSticker]. Telefon i televize; platforma dodá cestu ke staženému souboru vrstvy ([layerPath]), znak pod spodní vrstvou…

### FileImageLoader.kt

- `rememberPainter` — Obrázek souboru [fileId] zmenšený aspoň na [sizePx] (kratší strana), `null`, dokud není stažený a dekódovaný. Stažení spustí sám. Při změně [fileId] vrátí hned `null`, ne obrázek předchozího souboru (recyklované položky seznamu).

### LoadNearEdges.kt

- `LoadNearEdges` — Dočítání líného seznamu u okraje — JEDNO pravidlo pro konverzaci na telefonu, televizi i hodinkách (a feed kanálu a komentáře na televizi). Každý klient má jiný seznam (obrácený `LazyColumn`, mřížka karet, `TransformingLazyColumn`), takže…

### MessageTime.kt

- `messageTimeLabel` — Čas zprávy, u upravené s „upraveno" před ním („upraveno 14:05") — televize a hodinky.

### OriginText.kt

- `originText` — Text značky původu: „Přeposláno od **Jana**", „přes **@gif**" — telefon, televize i hodinky.

### QrModules.kt

- `QrCard` — QR kód na bílé kartě tvaru [shape], kreslený po modulech — ostrý v každé velikosti, i na televizi přes pokoj. [quietZone] je bílý okraj kolem modulů: na tmavé ploše by čtečka kód bez něj nenašla. Telefon ho bere přes `QrCode` (tvar z M3)…

### QrOnlyLogin.kt

- `QrOnlyLogin` — Rozcestník přihlášení pro zařízení bez klávesnice na číslo a kód (televize, hodinky): jen QR kód a heslo dvoufázového ověření, po přihlášení [ready]. Telefonní číslo se nezadává — místo něj se rovnou spustí QR přihlášení; kód, e-mail a…

### ReactionChip.kt

- `ReactionChip` — Čip reakce: kolečko s emoji a počtem jako malým odznakem v pravém horním rohu (telefon, televize). Kresba je stavěná pro plochu MIMO bublinu nebo přes její nároží.

### RenderedSticker.kt

- `RenderedSticker` — Samolepka `.tgs` kreslená MIMO hlavní vlákno.

### ReportViewed.kt

- `ReportViewed` — Hlášení zhlédnutých zpráv z líného seznamu — JEDNO načasování pro konverzaci na telefonu, televizi i hodinkách (feed kanálu a komentáře na televizi taky). Co z viditelného se hlásí, rozhoduje `viewedMessageIds` z `core`; tady je jen KDY.

### RollingNumber.kt

- `RollingNumber` — Číslo, které se při změně PŘETOČÍ jako počítadlo — telefon, televize i hodinky (odznak nepřečtených, počty v menu). Přetočí se jen číslice, které se změnily, a když číslo roste, přijíždějí zdola, když klesá, shora (CLAUDE.md, „Material 3 /…

### SameWidthStack.kt

- `SameWidthStack` — [anchor] a nad ním [above], pod ním [below] — oba v PŘESNĚ jeho šířce: hlavička a popisek holého snímku, přepis pod kolečkem — na telefonu, televizi i hodinkách (karta zprávy, `MessageCardParts`).

### SavedMessages.kt

- `chatTitle` — Název chatu, jak ho má vidět uživatel. Uložené zprávy nesou v TDLib jméno vlastního účtu; všichni klienti je ale ukazují jako „Uložené zprávy" — jméno uživatele by mátlo (hodinky je dřív ukazovaly jako chat se sebou samým).
- `isSavedMessages`

### SectionedCard.kt

- `SectionedCard` — **Karta rozdělená na díly pod sebou** — citace nad odpovědí, zpráva s náhledem odkazu (text, obrázek, popis webu), kanál se shrnutím v přehledu. Telefon, televize i hodinky ji skládají odsud, takže pravidla níž platí všude stejně a styl…

### StorageCategories.kt

- `CategoryIcon` — Ikona v tónovaném kruhu (`secondaryContainer`) na začátku řádku přehledu — druh souborů, databáze, „Ostatní chaty", na telefonu i Zařízení a přenesená data. Velikostí sedí s avatarem chatu, takže se řádky druhů a chatů pod sebou srovnají.

### StoryRing.kt

- `Modifier.storyRing` — Lem kolem avataru, který autor má příběhy. **Jde po tvaru avataru** (kruh, sušenka, čtverec), ne po kruhu — tvar nese druh chatu a lem ho nesmí přebít. S víc příběhy se rozdělí na dílky, od horního středu po směru hodinových ručiček…

### TgsSticker.kt

- `TgsSticker` — Animovaná samolepka ve formátu `.tgs` ze staženého souboru [path] (`null`, dokud se stahuje).

### WatchedBar.kt

- `WatchedBar` — Proužek zhlédnutého přes spodek náhledu videa ([fraction] 0–1, kam až uživatel dokoukal), jako na YouTube — na telefonu, desktopu, iOS i televizi (bublina, karta příspěvku, Rozkoukaná videa).

### WatchingVideo.kt

- `WatchingVideo` — Dokud je tohle v kompozici, uživatel se dívá na video a pro ostatní není online ([VideoWatching]). Skládá ho přehrávač telefonu i televize, jen když video hraje a je to hlavní věc na obrazovce — ne u zmenšeného okna, pod kterým se dá číst a…

### Waveform.kt

- `Waveform` — Sloupce vlny hlasovky — telefon, televize i hodinky. Přehraná část ([progress]) v [played], zbytek v [unplayed]. Sloupec je 60 % svého dílu, nejnižší sloupec je stejně vysoký jako široký, takže ticho je řada teček.
