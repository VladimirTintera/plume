# Wear OS

Samostatná aplikace pro hodinky (`client/wearApp`). Plán a co zbývá: `docs/roadmap.md`, „Wear OS".

## Skladba

- **Stojí jen na `:client:core`** (a přes něj `:client:resources`). Vrstvu kolem TDLib dostane
  celou z `coreModule()` (`WearApplication`); UI telefonu (`shared`, `appModule()`) ani jeho
  knihovny do APK nejdou. TDLib se startuje s procesem, stejně jako na telefonu.
- **UI je Compose for Wear OS 1.7** (`androidx.wear.compose:compose-material3`), ne M3
  z `shared`: kulatý displej má vlastní komponenty (`AppScaffold`, `ScreenScaffold`,
  `TransformingLazyColumn`, `TitleCard`). Texty jsou v `:client:resources` s prefixem `wear_`.
- **Hook `TdlibJsonRepair`** dává plugin `plume.tdlib-android` jako u telefonu (CLAUDE.md:
  každý vstupní bod s TDLib). Ověřeno `dexdump -d` nad APK hodinek.
- **`applicationId` je stejné jako telefon** (`eu.tintera.plume`): Wear OS aplikace jde v Play do
  téhož záznamu jen se stejným id. Třídy mají vlastní balíček `eu.tintera.plume.wear`.
- **ABI jen hodinek** (`arm64-v8a`, `armeabi-v7a`): TDLib má na ABI přes 15 MB a x86 hodinky
  nepotřebují. Debug APK má 83 MB.
- **`minSdk` 30** (Wear OS 3), `com.google.android.wearable.standalone = true`.

## Vzhled (M3 Expressive)

Podle [Apply M3 Expressive](https://developer.android.com/design/ui/wear/guides/get-started/apply);
dřív už bylo `EdgeButton`, `TimeText`, scaffoldy a číslice na dlaždici.

- **Položky seznamů se u okraje displeje zmenšují a morfují** (`rememberTransformationSpec`):
  komponenty s parametrem `transformation` (`TitleCard`, `Button`, `ListHeader`) dostanou
  `SurfaceTransformation(spec)` a `Modifier.transformedHeight(this, spec)`, vlastní obsah
  (bublina zprávy, poznámka, řádek s `CompactButton`) `Modifier.transformedItem` z
  `ListTransformations.kt` — dvě vrstvy `graphicsLayer`, kontejner a obsah, protože na jedné by
  průhlednost obsahu přepsala tu kontejneru. **Kontejner u okraje i ořízne bočními šikminami**:
  bublina, která sahá ke kraji položky (odchozí vpravo), má v horní a dolní třetině displeje
  zkosené rohy. Tak to knihovna dělá i kartám, chyba to není. **QR kód při přihlášení
  se netransformuje** — zmenšený by ho čtečka nemusela přečíst.
- **Barvy z ciferníku** (`dynamicColorScheme(context)`, Wear OS 6+, jinak vrací `null`). Vlastní
  výběr barvy jako na telefonu (`ThemeColor`) hodinky nemají — barvu tam volí ciferník. Dlaždice
  ji mají samy: `materialScope` v ProtoLayout bere dynamické barvy ve výchozím nastavení.
  **Neověřené**: emulátor `Plume_Wear` je Wear OS 5 (API 34), `dynamicColorScheme` tam vrací `null`.
- **Bez barev z ciferníku modrá Plume, ne výchozí paleta** (`WearColors`: aplikace
  `WearColors.compose`, dlaždice `materialScope(…, defaultColorScheme = WearColors.tile)`).
  Výchozí `ColorScheme()` Wear M3 i ProtoLayout je fialová, takže hodinky do Wear OS 5 neměly
  barvy aplikace. Paletu dává `plumeDynamicScheme(ThemeColor.BLUE.seed, isDark = true)`
  z `:client:ui-tokens` — táž jako telefon a televize, nad `material-color-utilities` (čisté
  Kotlin od materialkoloru, bez Compose material3 telefonu). Dřív tu byla kopie seedu a stylu. **Role se berou ze stejných tónů jako `dynamicColorScheme`**
  (z bajtkódu Wear M3 1.7.1, id prostředků přes `javap -constants android.R$color`): `primary`
  = `system_primary_fixed`, `primaryDim` = `…_fixed_dim`, `onPrimary` = `system_on_primary_fixed`,
  kontejnery a plochy `…_dark`. Pozadí (černé) a chybové barvy zůstávají výchozí; `onBackground`
  ne — je fialová a `primaryLayout` ji dává textům v okrajích.
- **Text v hlavní ploše dlaždice má barvu výslovně** (`color = colorScheme.onSurface`). Bez ní
  ji ProtoLayout Material3 1.4 bere natvrdo z výchozí palety (`TextElementStyle` čte statické
  `ColorTokens.PRIMARY`, ne schéma), takže „nepřečtené chaty" a věta dlaždice Poznámka zůstaly
  fialové (`#E9DDFF`) i pod modrým počtem — a byly by i s barvami z ciferníku. Ověřeno snímkem
  z emulátoru a v bajtkódu.
- **Animované tvary jen u ikonových tlačítek** (`shapes = IconButtonDefaults.animatedShapes()`:
  přehrát v bublině hlasovky, tlačítko nahrávání). `Button`, `CompactButton` ani karty ve Wear
  M3 1.7 tvarové páry nemají (jen `shape`), animované tvary má ještě `TextButton`, který hodinky
  nepoužívají.
- **Potvrzovací dialogy** (`SuccessConfirmation` / `FailureConfirmation` v `Confirmations.kt`,
  nad `SuccessConfirmationDialog` / `FailureConfirmationDialog`): velká ikona, pár slov po
  obvodu, samy zmizí. Po vyčištění mezipaměti („Vyčištěno", kolik se uvolnilo zůstává pod
  tlačítkem), po odeslání hlasovky („Odesláno" / „Neodesláno", po zmizení se obrazovka zavře —
  dřív se zavřela hned a nezdar šel jen do logu) a při chybě v konverzaci (neodeslaná odpověď,
  hlas v anketě, hlasovka, která nejde přehrát). **Chyba v konverzaci byla poznámka na konci
  seznamu** — při hlasování ve starší anketě nebo přehrávání starší hlasovky odrolovaná mimo
  displej, takže ji nikdo neviděl. **Text po obvodu musí být krátký** (vlastní řetězce
  `wear_confirm_*`), dlouhá věta se do oblouku nevejde.
- **Ověřeno na emulátoru 2026-10-24** (anglicky): zmenšování karet, tlačítek a bublin u horního
  i dolního okraje, „Cleared" po vyčištění mezipaměti, stisk tlačítka nahrávání (kruh → zaoblený
  čtverec, `input motionevent DOWN`), „Sent" po hlasovce do chatu Notifikátora. Dialog nezdaru
  vyvolaný není (chyba se na emulátoru neudělá), čeština v oblouku nekontrolovaná.

- **Prázdné a chybové stavy s ikonou** (`MessageScreen(text, icon, error)`): ikona 32 dp nad
  textem (prázdný seznam chatů, žádné reakce, chybějící mikrofon; chyba načtení a přihlášení
  v chybové barvě). Holý text uprostřed vypadal jako nedodělek. Na emulátoru nevyvolané.

## Přihlášení

- **Telefonní číslo se na hodinkách přeskočí:** na `WaitPhoneNumber` se rovnou volá
  `startQrLogin()`. Kód z SMS, e-mail a registrace obrazovka nepíše a nabídne návrat k QR kódu
  (`restartLogin()`).
- **QR kód má 0,62 kratší strany displeje a na začátku je svisle uprostřed.** Do kulatého
  displeje se vejde čtverec o straně 1/√2 průměru; první verze (150 dp pod nadpisem) měla spodní
  roh i s pozičním čtvercem uříznutý a čtečka ho nemusela najít. Bílý okraj kolem kódu, na
  černém pozadí hodinek by ho čtečka nenašla. Odkaz po vypršení vymění TDLib sám.
- **Přihlášení telefonem** (smlouva `WatchLogin` v `:client:core`, hodinky `PhoneLogin`, telefon
  `WatchLoginService` v `androidApp`): pod nadpisem QR obrazovky „Přihlásit telefonem", jen když
  je v dosahu telefon s Plume — telefon ohlašuje schopnost `plume_phone` (`res/values/wear.xml`;
  Play služby ji čtou bez kódu, takže ji před zmenšením prostředků v release drží
  `res/raw/plume_keep.xml`, viz „Schopnost telefonu v release" níž).
  Hodinky pošlou odkaz z QR kódu (`MessageClient`, cesta `/plume/watch-login`), telefon ukáže
  notifikaci „Přihlásit hodinky?" s Přihlásit / Zamítnout a po potvrzení zavolá `confirmQrLogin`
  — jako by kód naskenoval. Výsledek jde zpátky (`/plume/watch-login/result`: potvrzeno,
  zamítnuto, telefon nepřihlášen, nezdar); `Ready` hodinkám přijde od TDLib samo.
  - **Čekání je přes celou obrazovku** (`PhoneLoginWaiting`): kruh po obvodu displeje
    (neurčitý `CircularProgressIndicator` s `FullScreenPadding` a silnou čarou), uprostřed ikona
    telefonu, co udělat, a Zrušit (i tahem zpět, `BackHandler`); po potvrzení v telefonu
    „Přihlašování…" bez Zrušit. Dřív se věta jen vyměnila za tlačítko uvnitř seznamu s QR kódem
    a se zmenšováním položek u okraje se překreslovala přes nápovědu pod sebou.
  - **Konec hlásí potvrzovací dialog.** Fajfku „Přihlášeno" ukazuje `WearApp`, ne QR obrazovka:
    ta s `Ready` zmizí i s dialogem. Ukáže se po průchodu `WaitQrConfirmation`/`WaitPassword`,
    takže i po naskenování kódu, a ne při startu už přihlášené aplikace. Nezdar je křížek
    („Zamítnuto", jinak „Nepovedlo se") a po něm zůstane pod nadpisem věta, proč, s tlačítkem
    znovu. Odpověď telefonu na zrušené čekání se zahodí.
  - Ověřeno na emulátoru 2026-10-26 dočasným buildem, který místo seznamu chatů prošel stavy
    (fajfka, čekání, Přihlašování…, Zamítnuto, věta pod nadpisem) s napodobeným telefonem;
    skutečný telefon na emulátoru spárovat nejde. Normální build fajfku při startu neukázal.
  - **Nikdy bez potvrzení na telefonu.** Data Layer doručí zprávu jen mezi aplikacemi se stejným
    id a podpisem, ale přihlášení zařízení k účtu je citlivé.
  - **Notifikace `setLocalOnly`:** nepřihlášené hodinky zrcadlí notifikace telefonu, takže by se
    žádost ukázala i na nich a „Přihlásit" by šlo ťuknout přímo z hodinek.
  - **Odkaz se obnovuje zhruba po půl minutě** — dokud hodinky čekají, posílají každý nový a
    telefon notifikaci tiše přepíše (stejné id, `setOnlyAlertOnce`, akce `FLAG_UPDATE_CURRENT`).
    Potvrzení tak míří na platný kód, ať uživatel ťukne kdykoli.
  - **Probuzený proces telefonu:** zpráva umí spustit mrtvou aplikaci a TDLib se teprve rozbíhá;
    služba i přijímač na stav přihlášení čekají (10 s). Odhrnutí notifikace = zamítnutí.
  - **Víc účtů na telefonu:** tlačítko za každý přihlášený účet (křestní jméno), hodinky se
    přihlásí tím, na který se ťukne; při třech účtech Zamítnout ustoupí, protože notifikace
    víc než tři akce neukáže. Akce každého účtu potřebuje vlastní request code — intenty, které
    se liší jen extra, systém pokládá za tutéž akci a `FLAG_UPDATE_CURRENT` by všem tlačítkům
    dal poslední slot. Přepis hlasovky z hodinek hledá účet podle user id z žádosti.
  - **Task API bez `coroutines-play-services`** (`awaitResult` = `Tasks.await` na `Dispatchers.IO`),
    stejná úvaha jako u Play In-App Updates.
  - **Neověřené na zařízení**: spárovat emulátor hodinek s emulátorem telefonu chce aplikaci
    Wear OS na telefonu s účtem Google, takže to čeká na Pixel Watch se spárovaným telefonem
    (oba z interního testu — Data Layer vyžaduje stejný podpis). Přeložené obě aplikace, test
    smlouvy (`WatchLoginTest`), hodinky se s novou závislostí spustí.
- **Schopnost telefonu v release** (`android_wear_capabilities` v telefonní aplikaci): bez ní
  hodinky telefon s Plume nenajdou — chybí „Přihlásit telefonem" a přepis hlasovky hlásí
  „telefon s Plume není v dosahu", i když leží vedle. Tak to bylo v 0.3.106–0.3.108 z Play:
  `tools:keep` stál na kořeni `res/values/wear.xml` a zmenšení prostředků (AGP 9, R8) ho tam
  nečte, takže pole z APK zmizelo (`aapt2 dump resources` nad `base.apk` z telefonu: žádný typ
  `array`). **`tools:keep` patří do souboru v `res/raw`** (`plume_keep.xml`, jako
  `firebase_common_keep.xml` od Firebase). Ověří se v `build/outputs/mapping/release/resources.txt`
  (u pole „reachable from keep xml file") nebo `aapt2 dump resources` nad APK.
  - **Debug build to neodhalí** — prostředky nezmenšuje. Na emulátorech se hodinky s telefonem
    spárovat nedají a obě aplikace z Play se poprvé potkaly až na skutečném páru.
- **Heslo dvoufázového ověření systémovou klávesnicí** (`RemoteInput` přes `androidx.wear:wear-input`):
  Compose for Wear OS textové pole nemá. Klávesnice heslo nemaskuje — jiná cesta na hodinkách není.
- **Ověřeno na emulátoru 2026-10-24:** sken telefonem (Nastavení → Zařízení → Připojit zařízení),
  `AuthorizationState -> Ready`, pak seznam chatů. Heslo nevyzkoušené (účet ho nechtěl).
- **Odhlášení je v Nastavení hodinek** (`SettingsScreen`, cesta `settings`): ikona
  ozubeného kola v řadě nad nadpisem seznamu chatů (viz „Začátek seznamu"), na obrazovce „Odhlásit" a `AlertDialog` z Compose
  for Wear OS s křížkem a fajfkou. **Menu v liště Wear OS nemá** — vedlejší akce patří na začátek
  nebo konec seznamu. Napřed bylo odhlášení na konci seznamu chatů, a ten je dlouhý: uživatele by
  nenapadlo tam rolovat. Bez toho by hodinky šly odhlásit jen z telefonu. Odhlásí
  jen sezení hodinek (`TelegramSession.logOut` v `APP_SCOPE` — obrazovka po odhlášení zmizí);
  automat pak sám přejde k QR kódu, notifikace smaže `NotificationUpdate.Cleared`, dlaždice
  a komplikace dostanou stav odhlášeno a zrcadlení z telefonu se zase zapne.
  **Ověřené jen po dialog a zrušení** — emulátor je na skutečném účtu a znovu ho přihlásí jen
  uživatel QR kódem; samotné odhlášení stojí na `logOut` z `core` jako na telefonu.

## Seznam chatů

- **Seznam chatů dočítá u konce** (sdílené `LoadNearEdges`, jako telefon a televize). Hodinky
  dřív volaly `loadMore` jen při otevření složky a hlavní seznam, archiv i složky končily na
  první stránce (30 chatů). Ověřeno na `Plume_Wear`: seznam dojel do roku 2019 a log hlásí
  „Složka Main je celá načtená". Mazání alba bere celé album (`albumMemberIds` z `ui-model`
  nad okolím zprávy z `HistoryPages.around`); na zařízení neověřené (testovací album poslal bot).
- `ChatRepository.chats()` jako na telefonu; repository seznam po přihlášení načte sama.
  Karta: fotka chatu a název, náhled poslední zprávy (`UiText.resolve()`), v rohu odznak
  nepřečtených, a když nic nečeká, čas poslední zprávy (`asRelativeTime` jako telefon a televize:
  dnes hodina, pak „včera", den v týdnu, datum). Dřív „dnes hodina, jinak datum" — chat ze
  včerejška měl datum, na telefonu „včera". Nepřečtený je podle `ChatSummary.hasUnread`.
  Ověřeno 9. 12. 2026 na emulátoru: dnešní chaty „17:27", starší „20/10".
- **Odznak nepřečtených** (`UnreadBadge`): vyplněná pilulka s počtem v `primary`, nad 99 „99+"
  (`unreadBadgeText` z `:client:ui-model`); počet se přetáčí jako na telefonu (`RollingNumber`
  z `:client:ui-components`).
  Holé číslo v rohu karty splývalo s časem u ostatních chatů a nepřečtený chat nebyl na první
  pohled vidět. Ztlumený chat má odznak tlumený (`surfaceContainerHigh`), ručně označený jako
  nepřečtený bez počtu jen tečku. Ověřeno na emulátoru 2026-10-24 (chat služby Telegram s 1).
- **„Píše…" a připnutí v kartě** (`ChatRepository.typing`, popisek `ChatActivity.label()`
  z `core`): místo náhledu v barvě motivu, ve skupině bez jména (do řádku se nevejde). Odebírá ho
  každá karta sama (`remember(chat.id)` + `collectAsState`) — lazy seznam drží jen viditelné
  položky, odběr skončí s kartou. Připnutý chat má před časem / odznakem špendlík. Ověřeno na
  emulátoru 2026-10-25: `sendChatAction typing` od Notifikátora → „typing…" v jeho kartě;
  připnutý chat účet na emulátoru nemá, špendlík neověřený.
- **Začátek seznamu: řada ikon, pak nadpis „Chaty"** (`IconActionRow`): Hledat, Archiv a složky
  a Nastavení jako kulaté tónové ikony v jedné řadě (popisek pro čtečku v `contentDescription`),
  pod nimi nadpis a hned chaty. Dřív byl nadpis nahoře a pod ním tři tlačítka s popisky pod
  sebou: zabrala celý první displej, první chat byl vidět až po odrolování a nadpis „Chaty"
  pojmenovával tlačítka (připomínka uživatele). Ve složce a archivu ikony nejsou, nadpis je
  nahoře. Ověřeno na emulátoru 2026-10-25: první chat vidět hned, ozubené kolo → Nastavení.
- **Hledání a nová konverzace** (`SearchScreen`, cesta `search`, lupa jako první ikona v řadě
  nad nadpisem hlavního seznamu): rovnou diktování (`rememberReplyInput` bez rychlých odpovědí),
  pak chaty podle názvu (sdílený `ChatSearch` z `ui-model` jako výběr chatu na telefonu: lokálně
  i na serveru — i archivované a chaty mimo složky) a kontakty, se kterými se ještě nepsalo (podtitul „Kontakt"; `contacts()` jim soukromý chat
  zajistí, takže jde psát komukoli z adresáře). Zavření diktování bez textu ukáže kontakty podle
  jména — cesta k nové konverzaci bez hledání. Hledat znovu `EdgeButton` dole.
  - **Uložené zprávy se hledají podle přeloženého názvu zvlášť** (`showsSavedMessages`, jako
    telefon a televize): TDLib je najde jen pod jménem účtu (`ChatRepository.searchChats`).
  - **Výsledky nečekají na server ani na kontakty.** Bez spojení neodpoví ani hledání na serveru,
    ani `contacts()` (ověřeno na emulátoru bez sítě: kontakty zůstaly `null`), a stará verze, která
    čekala na obojí, se točila donekonečna i nad Uloženými zprávami. Lokální chaty se ukážou hned,
    serverové a nové kontakty se připojí za ně; kolečko jen, dokud není co ukázat. Ověřeno
    9. 12. 2026 na `Plume_Wear` bez sítě: „saved" → Uložené zprávy, „mart" → tři chaty.
  - **Kontakty se porovnávají bez diakritiky a velikosti písmen** (`matchesQuery` z `core`, jako telefon; dřív vlastní `Normalizer` NFD): diktování
    i klávesnice hodinek háčky často vynechají.
  - **Výsledek nahradí hledání v zásobníku** (`popUpTo(SEARCH) { inclusive = true }`): zpět
    z konverzace vede do seznamu chatů. Výsledky nejsou `rememberSaveable`, návrat do hledání
    by je neměl.
  - Ověřeno na emulátoru 2026-10-25: „Notif" klávesnicí → Notifikátor → konverzace → zpět do
    seznamu chatů; zavření diktování → seznam kontaktů. Kontakt mimo seznam chatů neověřený.
- **Archiv a složky** (`FoldersScreen`, cesty `folders` a `folder/{id}` s `archive` pro archiv):
  ikona složky v řadě nad nadpisem hlavního seznamu, výběr ukáže složky Telegramu v pořadí účtu
  (`chatFolders`) a na konci Archiv, každou s počtem nepřečtených chatů (`folderUnread`,
  `archiveUnread` — počítá TDLib, i pro neotevřenou složku). Seznam složky je tentýž
  `ChatListScreen` s `ChatFolder`; archiv a složky se začnou načítat až otevřením (`loadMore`),
  do té doby `Loading`. Nastavení a vstup do složek má jen hlavní seznam.
  - **Konverzace bere název a fotku z `appearance(chatId)`**, ne z hlavního seznamu: chat
    otevřený z archivu nebo složky by v hlavičce neměl název ani fotku.
  - **Akce nad chatem hledají chat v hlavním seznamu i v archivu** — každý chat je v jednom
    z nich (složky Telegramu jsou jen výběr), takže podržení funguje i v archivu a ve složce.
  - Ověřeno na emulátoru 2026-10-25: složky účtu (Skupiny, Kanaly, Boti) a Archiv s počty
    nepřečtených, archiv se ztlumenými chaty, Notifikátor archivovaný z hlavního seznamu,
    v archivu „Přesunout do chatů" a zpátky v hlavním seznamu (a jen jeden krok zpět).
- **Akce nad chatem podržením karty** (`TitleCard.onLongClick`, `ChatActionsScreen`, cesta
  `chatActions/{chatId}`): přečteno / nepřečteno (`readChat`, `setMarkedAsUnread`), ztlumit /
  zrušit ztlumení (`setMuted`), archivovat / vrátit (`setArchived`) — bez otevírání chatu. Z dvojice
  se nabízí ta, která dává smysl teď (stav se bere živě ze seznamu). Uložené zprávy jen přečteno.
  Po akci zpět do seznamu, ten se změní sám; nezdar hlásí potvrzovací dialog.
  - **Zmizí-li chat ze seznamu, obrazovka nic nedělá** (ne `onDone()` v kompozici): po archivaci
    chat zmizí, zatímco `popBackStack` z akce už běží, a druhé couvnutí by zavřelo i seznam.
  - Ověřeno na emulátoru 2026-10-25 na Notifikátorovi: přečteno, nepřečteno (tečka), ztlumení
    (tlumená tečka), archivace a vrácení z archivu (viz Archiv a složky).
- **Avatar je sdílený s telefonem a televizí** (`ChatAvatar` a `avatarShape` z
  `:client:ui-components`, `docs/poznatky/sdilene-ui.md`): tvar podle druhu chatu (do 28. 11.
  2026 jen kruh), dvě iniciály na tónu z id chatu, Uložené zprávy na `primary`. Malá varianta
  fotky (`avatarFileId`) se dekóduje mimo hlavní vlákno rovnou zmenšená (`rememberFileBitmap`)
  — hodinky mají málo paměti. Barvy dává `WearTheme` (`LocalPlumeColors` z aktivního schématu,
  tedy i z ciferníku). Hlavička konverzace zná druh z `ChatAppearance.kind`.
- **Uložené zprávy svým jménem a se záložkou** (`LocalSavedMessagesChatId` z
  `ChatRepository.savedMessagesChatId`, poskytuje `WearTheme`; `chatTitle` a
  `ChatAvatar(savedMessages = true)` z `:client:ui-components`, jako na telefonu a televizi): v TDLib nesou jméno
  a fotku vlastního účtu a hodinky je tak ukazovaly — jako chat se sebou samým (nahlásil
  uživatel z Pixel Watch). Platí v seznamu, v hlavičce konverzace i na dlaždici s chaty, kde je
  záložka prostředek Androidu (`ic_saved_messages`) v `onTileResourcesRequest` a fotka účtu se
  pro ně nestahuje. Ověřeno na emulátoru.
- **Položky seznamu BEZ klíče.** S `key = id` seznam po přihlášení začínal uprostřed: chaty
  přibývají postupně a lazy seznam drží první viditelnou položku, takže nové nahoře odjely nad
  displej i s nadpisem. Na hodinkách se má začínat nahoře.
- **Obrázek podle souboru se drží přes `key(fileId) { produceState(null) { … } }`, ne přes
  klíče `produceState`** (`rememberFileBitmap` z `:client:ui-components`, přes něj
  `rememberPhotoBitmap` i avatar). `produceState(initial, klíče)`
  při změně klíče restartuje jen producenta; stav je `remember` bez klíče a hodnota zůstane
  z minulého souboru. Karta seznamu chatů (bez klíčů, viz výš) po přeskládání patří jinému
  chatu: s chatem bez fotky (`fileId == null`, producent hned skončí) by navždy ukazovala fotku
  chatu, který na jejím místě byl předtím, a s ještě nestaženou fotkou ji ukazovala do stažení.
  `rememberPhotoBitmap` přiřazoval jen při `value == null`, takže by starý obrázek nevyměnil
  nikdy. `value = null` na začátku producenta (jak to má televize) by stačilo taky, jenže
  producent běží až po kompozici, takže by starý obrázek problikl jeden snímek; `key` zahodí
  stav hned. Na televizi se totéž projevilo hned (náhled chatu měl fotku prvního chatu
  u každého), na hodinkách nahlášené nebylo.
  - **Ověřeno na emulátoru 2026-11-27.** Pod sebou Notifikátor (bez fotky) a Petr Kulhánek
    (s fotkou), pak bot Notifikátor napíše do „Plume test triaze": ta skočí nahoru a Notifikátor
    se posune na kartu, kde byl Petr. Build z `main` tam nechal Petrovu fotku vedle jména
    Notifikátor, s opravou je tam „N" (posun vyvolaný rychlou poznámkou do Uložených,
    `QuickNoteActivity` — aktivita seznamu zůstane živá i se složenými kartami). Petrova fotka
    na jeho nové kartě se načte.

## Konverzace

- **Stav konverzace je ve ViewModelu položky navigace** (`ConversationViewModel`: zprávy, odběry,
  dočítání historie, citace — to vše je `LiveConversation` z `:client:core`, sdílená s televizí;
  vlastní jsou jen přepisy hlasovek). Výběr reakce a nahrávání jsou samostatné
  cesty a obrazovka konverzace při nich opustí kompozici (fotka dřív taky, teď je vrstvou nad ní); se stavem v `remember` se po návratu
  načetla znovu a sjela na nejnovější zprávu — reakce na starší zprávu uživatele vždycky vrátila
  dolů (nahlášeno z Pixel Watch). Pozici drží `rememberTransformingLazyColumnState` (je
  `rememberSaveable`), dolů se sjíždí jen s opravdu novou zprávou (`scrolledToId` ve ViewModelu).
  `openChat` při vzniku ViewModelu, `closeChat` až v `onCleared` — chat zůstává otevřený i během
  výběru reakce. Přehrávání hlasovky patří obrazovce a s odchodem z ní skončí.
  Ověřeno na emulátoru: reakce na starší zprávu i zavření fotky vrátí na totéž místo, nová zpráva
  dolů sjede.
- **Jen pro čtení** (`ConversationScreen`): posledních 30 zpráv, nejnovější dole a seznam se na
  ni postaví při otevření i s každou novou. Nové, upravené a smazané zprávy se odebírají DŘÍV
  než historie, ať se mezi tím nic neztratí.
- **První `history(…, fromMessageId = 0)` vrací TDLib často jen kus z lokální databáze**
  (klidně jednu zprávu) — dočítá se od nejstarší, dokud stránka není plná nebo historie neskončí.
- **Starší historie se dočítá u začátku seznamu** (první viditelná položka do 2, `snapshotFlow`
  nad `layoutInfo.visibleItems`), po 30 zprávách od nejstarší načtené; prázdná stránka = začátek
  chatu. **Zprávy mají v seznamu klíče (`id`)** — vložené nahoře tak seznam neposunou a uživatel
  zůstane na zprávě, kterou četl. (Seznam CHATŮ je naopak bez klíčů, tam má začínat nahoře.)
  Mezitím nahoře malý indikátor.
- **Citace nad odpovědí** (`ReplyQuote`): jméno a první řádek citované zprávy s proužkem vlevo
  (`drawBehind`, ne prvek přes celou výšku — ta by se měřila intrinsicky). Zpráva nese jen
  `replyToMessageId`; bere se z načtené historie, chybějící se dočte jednou přes
  `message(chatId, id)`. V soukromém chatu zpráva odesílatele nenese, jméno je pak název chatu.
- **Ověřeno na emulátoru 2026-10-24** v chatu Notifikátora: odpověď bota s `reply_parameters`
  ukázala citaci „Notifikator / Plume test hodinek: d…", dvojí dojetí nahoru dočetlo starší
  zprávy (večerní z předchozích dnů).
- **Otevřený chat se TDLib ohlásí** (`openChat`, při odchodu `closeChat` v `APP_SCOPE`, scope
  obrazovky v `onDispose` už je zrušený) a **zobrazené zprávy se hlásí jako přečtené** (`markRead`),
  i ty, které přijdou, zatímco je konverzace otevřená. Kdo ji na hodinkách viděl, četl ji.
- Bublina: `text`, a když je prázdný, `description` (fotka bez popisku, anketa…) jako na telefonu;
  jméno odesílatele jen tam, kde se liší od názvu chatu (skupiny); servisní zprávy uprostřed.
- **Hlavička konverzace s fotkou chatu** (`ChatAvatar` 20 dp v `ListHeader`, u Uložených zpráv
  záložka): je hned jasné, kde jsi. Ověřeno na emulátoru (Notifikátor).
- **Nová zpráva přijede plynule** (`animateItem` u zpráv a předělů, specifikace z `MotionScheme`
  Wear M3; posun effects bez překmitu, pružina by rozhoupala celou konverzaci). **Pozor:
  `scrollToItem` ruší animace položek** — nová zpráva v otevřené konverzaci proto sjíždí
  `animateScrollToItem`, skokem jen při otevření. Ověřeno na emulátoru se zpomalenými animacemi
  (`animator_duration_scale 10` NASTAVIT PŘED startem aplikace, za běhu se neprojeví): obsah
  se během příjezdu posouvá.
- **Předěly dní a bloky** (`conversationEntries` v `ConversationEntries.kt`): nad první zprávou
  dne „Dnes", „Včera", jinak datum (`asDayLabel` z `core`) — bubliny ukazují jen hodinu a u
  starší historie nebylo poznat, ze kterého dne zpráva je. **Klíč předělu je číslo dne**, ne id
  první zprávy: dočtením starší historie téhož dne by se první zpráva změnila a seznam by ztratil
  kotvu. Den počítá `java.time` (hodinky jsou jen Android; `localDate()` z `core` vrací typ
  kotlinx-datetime, který `wearApp` na classpath nemá). Po sobě jdoucí zprávy téhož odesílatele
  a strany ve stejném dni bez pauzy na časový předěl tvoří blok (`continuesBlockOf` z
  `:client:ui-model`, hodina jako na telefonu; do 28. 11. 2026 deset minut, takže tatáž
  konverzace měla na hodinkách jiné bloky): odstup seznamu je 2 dp a začátek
  bloku si přidá 2 dp navíc, roh na straně odesílatele se tam, kde zprávy navazují, stáhne na
  4 dp a jméno ve skupině je jen u první. Ověřeno na emulátoru 2026-10-24 v chatu Notifikátora
  („Today", „Yesterday", bloky zpráv bota).
- **Stav doručení** pod bublinou na ploše (metadata mimo bublinu, fáze 7c v `sdilene-ui.md`):
  fajfka odesláno, dvojitá přečteno, obojí jen u nejnovější zprávy, když je moje
  (`readBadgeItems`, jako telefon a televize; viz „Pravidla zpráv" v `sdilene-ui.md`) (`DeliveryIcon`,
  popis pro čtečku z `conversation_delivery_*`). Přečtení je posuvný ukazatel na chatu
  (`ChatInfo.lastReadOutboxMessageId` při otevření, pak `readOutboxUpdates`), ne stav zprávy —
  drží ho `ConversationViewModel.lastReadOutboxId` a jen roste, protože počáteční čtení a update
  můžou přijít v libovolném pořadí. **Dokud ho neznáme, je `null` a fajfka žádná** (pravidlo
  `delivery` z `:client:ui-model`): s nulou na začátku ukázala každá odeslaná zpráva po otevření
  chatu jednu fajfku a po chvíli dvě. Odesílání a nezdar zůstávají slovy místo času. Fajfky
  rozlišuje tvar, ne barva (akcent na odchozí bublině kontrast nezaručuje). U samolepky a kolečka
  u spodního okraje fajfku ořízne kulatý displej — řádek končí u pravého kraje položky.
- **Navigace** `SwipeDismissableNavHost` (`compose-navigation`): zpět tahem doprava jako všude na
  hodinkách. Konverzace dostane id chatu v cestě (`chat/{chatId}`).
- **Ověřeno na emulátoru 2026-10-24** v chatu Notifikátora (skutečný účet — chaty lidí se
  neotevírají, otevření je označí přečtené): historie, živá zpráva během otevřené konverzace,
  tah zpět, v seznamu pak místo počtu nepřečtených čas.

## Odpověď a reakce

- **Odpověď tlačítkem dole** (`EdgeButton` ve `ScreenScaffold`, vzor M3 Expressive pro hodinky):
  systémové zadávání (`RemoteInput` přes `RemoteInputIntentHelper`) nabízí emoji, diktování
  a klávesnici, pod nimi naše **rychlé odpovědi jako volby** (`setChoices`, texty
  `wear_quick_reply_*`). Ťuknutí na volbu pošle zprávu rovnou, bez potvrzení.
- **Konec konverzace: řada ikon nad Odpovědět** (`IconActionRow`, sdílená se seznamem chatů):
  mikrofon (hlasovka), samolepka, poloha. Tři tlačítka s popisky přes celou šířku zabrala spodek
  displeje a nejnovější zpráva byla vidět jen kouskem. Odpovědět zůstává velkým `EdgeButton` —
  je to hlavní akce. Ověřeno na emulátoru 2026-10-25: nejnovější zpráva vidět celá, ikona
  samolepky → výběr.
- **Poloha** (ikona špendlíku v řadě nad Odpovědět, `SendLocationScreen`, cesta `location/{chatId}`):
  jednorázově, živá zůstává na telefonu (baterie). Oprávnění `ACCESS_FINE_LOCATION` /
  `ACCESS_COARSE_LOCATION` (stačí jedno), pak čerstvá poloha ze systému a **odejde až po
  „Poslat polohu"** s přesností („Přesnost asi 12 m") — kam ukázat, kde je, rozhoduje člověk.
  - **Systémový `LocationManager.getCurrentLocation`**, ne Play služby (kvůli jedné poloze netřeba
    knihovna, `minSdk` 30 ho má). **Poskytovatelé po řadě**, `fused` (Wear OS 4+), GPS, síť,
    dokud některý polohu nevrátí — `getCurrentLocation` vrací `null` hned, když poskytovatel
    polohu dát neumí; dohromady nejvýš 30 s, pak poslední známá. GPS není povinná
    (`uses-feature … required="false"`).
  - **Zpráva s polohou má v bublině řádek** (ikona, „Poloha" / název místa / „Živá poloha",
    adresa nebo souřadnice s tečkou v každém jazyce) a ťuknutí otevře mapu v telefonu. `core`
    dává poloze prázdné tělo i popis (telefon ji kreslí mapou), takže byla bublina prázdná.
  - **Totéž kontakt a záznam hovoru** (`MessageContact`, `MessageCall`): `core` jim dává prázdné
    tělo (telefon je kreslí kartou a řádkem), takže byly prázdnou bublinou. Kontakt: fotka nebo
    iniciála, jméno a číslo. Hovor: ikona podle směru (zmeškaný a odmítnutý chybovou barvou),
    popisek z `core` (`CallOutcome.title`, tentýž jako na telefonu) a délka, když se mluvilo.
    **Kdo přidává do `core` další typ s prázdným tělem, musí mu na hodinkách dát řádek** — jinak
    tam bude prázdná bublina. Kontakt ověřený na emulátoru (bot přes `sendContact`), záznam
    hovoru ne (bot ho vyrobit neumí, v testovacích chatech žádný není).
  - **Emulátor: `adb emu geo fix` do GPS hodinek nedojde** (`last location=null` v `dumpsys
    location`). Polohu dá testovací poskytovatel: `appops set com.android.shell
    android:mock_location allow`, `cmd location providers add-test-provider gps`,
    `set-test-provider-enabled gps true`, `set-test-provider-location gps --location 50.0875,14.4208
    --accuracy 12`; po testu `remove-test-provider gps` a appop zpět na `default`.
  - Ověřeno na emulátoru 2026-10-25: žádost o oprávnění, „Přesnost asi 12 m", poloha odešla do
    chatu Notifikátora a v bublině je „Poloha" se souřadnicemi.
- **Samolepka** (ikona samolepky v řadě nad Odpovědět na konci konverzace,
  `StickerPickerScreen`, cesta `stickers/{chatId}`): oblíbené a nedávné (`favoriteStickers`,
  `recentStickers` — jsou na účtu, takže i ty poslané z telefonu), každý seznam nejvýš 18,
  oblíbená se mezi nedávnými neopakuje. Po třech v řádku, každý řádek vlastní položka (u okraje
  displeje se zmenšuje zvlášť). Ťuknutí pošle (`sendSticker`) a vrátí do konverzace, která ji
  uvidí z `newMessages`. Náhledy (`thumbnailFileId`) i u animovaných, jako v konverzaci. Celé
  sady na hodinkách nejsou. Ověřeno na emulátoru 2026-10-25: samolepka do chatu Notifikátora.
- **Odeslaná zpráva se ukáže hned** (dočasné id ze `send`), stav „Odesílání…" / „Neodesláno"
  místo času; po potvrzení ji `sentMessageUpdates` vymění za tu se skutečným id — nahradit, ne
  aktualizovat, TDLib id změní.
- **Samotné emoji (i z rychlé odpovědi „👍") nemá text ani popis:** Telegram ho pošle jako
  `MessageAnimatedEmoji`, `core` z něj udělá přílohu `MessageMedia.AnimatedEmoji` a text nechá
  prázdný, aby se pod animací nekreslil dvakrát. Hodinky animace nekreslí, takže znak berou
  z přílohy (i u `Dice`) a kreslí ho velkým písmem — bez toho byla odpověď prázdná bublina.
- **Nabídka nad zprávou** (`MessageMenuScreen`, cesta `message/{chatId}/{messageId}`, zpět
  tahem): ťuknutí na bublinu ukáže začátek zprávy, mřížku reakcí, „Odpovědět na zprávu"
  a „Smazat", kde to server dovolí (`MessageActions.canDelete`, jako telefon a televize — správce
  skupiny smaže i cizí zprávu; dřív hodinky mazaly jen vlastní, `isOutgoing`; na zařízení
  s cizí zprávou neověřené). Dřív otevíralo rovnou výběr reakce a odpovědět konkrétní zprávě (ve
  skupině konkrétnímu člověku) nešlo. Co nabídnout, říká server (`messageActions`: `canReply`,
  `canDeleteForAll` / `canDeleteForSelf`; bez příznaků `MessageActions.Fallback`, mazání pak
  není). Po akci se nabídka zavře, nezdar hlásí potvrzovací dialog.
  - **Odpověď s citací** otevře totéž systémové zadávání jako tlačítko pod konverzací
    (`rememberReplyInput` v `ReplyInput.kt`) a pošle se s `replyToMessageId`; konverzace ji
    uvidí z `newMessages` (obsahují i vlastní odeslané), ručně se nevkládá.
  - **Smazání** po potvrzení (`AlertDialog`): pro všechny, když to jde (ve skupině vždycky),
    jinak jen u sebe — dialog říká, které platí.
  - **Reakce jako mřížka kulatých tlačítek po čtyřech** (`ReactionRow`), daná plná, ťuknutí ji
    odebere (`setReaction(add = false)`). **Po řádcích, ne jedna položka:** mřížka jako jedna
    položka seznamu se u okraje displeje transformovala celá a seřezávala rohová tlačítka.
  - Ověřeno na emulátoru 2026-10-25 v chatu Notifikátora: odpověď s citací (rychlá odpověď 👍),
    smazání vlastní odpovědi, reakce přidaná a odebraná.
- **Reakce:** emoji, která chat u zprávy dovoluje (`availableReactions`, nejvýš 12).
  V bublině „👍 2  ❤" vlevo v jednom řádku s časem vpravo (`ReactionsAndStatus`), živě
  z `interactionUpdates`. Dřív měly reakce i čas každý svůj řádek a bublina se zbytečně
  natahovala (připomínka uživatele z Pixel Watch); delší řada reakcí se zalomí ve své části
  řádku, čas zůstane vpravo dole. **Reakce je nedělitelná dvojice emoji + počet** (`FlowRow`
  po dvojicích, `ReactionCount`): jako jeden text s mezerami se u kanálu s mnoha reakcemi
  zalomila mezi emoji a počet a číslo viselo na začátku dalšího řádku u cizí reakce. Počet je
  menší (`labelSmall`, tabulkové číslice) a tlumený jako čas — stejně velký a barevný jako emoji
  s ním splýval; vlastní reakce má počet tučně (akcentní barva na tónové bublině kontrast
  nezaručuje). S reakcemi má řádek nahoře 4 dp mezeru — emoji jsou vyšší
  než čas a bez ní se lepily na obsah zprávy. U samolepky a kolečka (bez bubliny) totéž, jen podle obsahu,
  ne přes celou šířku — čas by jinak stál na opačném kraji displeje. Ověřeno na emulátoru
  2026-10-24 (hlasovka, textová bublina, kolečko). **Vlastní emoji se vynechávají**
  (`customEmojiIdOf`) — hodinky je nevykreslí a klíč reakce by se ukázal jako kód.
- Reagovat jde jen na zprávu se skutečným id (ne odesílanou), servisní ne.
- **Ověřeno na emulátoru 2026-10-24** v chatu Notifikátora: rychlá odpověď „👍" (odešla,
  potvrzená, velké emoji), reakce ❤ přidaná a znovu odebraná. Diktování a klávesnice na emulátoru
  nevyzkoušené (vracejí text stejnou cestou jako volba).

## Fotky

- **Fotka v bublině** (`MessagePhoto`): přes šířku bubliny v poměru stran fotky, popisek pod ní;
  slovo „Fotka" se pak nekreslí. Hned minináhled (`Minithumbnail`, malý JPEG přímo ve zprávě),
  po stažení varianta pro bublinu (`fileId`) dekódovaná zmenšená na šířku (`decodeScaled`,
  `inSampleSize` mocninou dvou). **Plná varianta (`fullFileId`) se na hodinkách nestahuje** —
  displej má pár set pixelů a šly by megabajty.
- **Vysoká fotka se zastropuje na 1,25 × šířky a zúží se s ní**, neořízne se (CLAUDE.md, „Výšku
  obrázku nepočítej `aspectRatio`").
- **Ťuknutí na fotku ji otevře přes celý displej** a fotka se ze zmenšeniny v bublině rozletí
  sdíleným prvkem (`PhotoViewerHost`, `SharedPhoto`), zbytek bubliny dál otevírá výběr reakce.
  Tatáž varianta jako v bublině, jen dekódovaná na velikost displeje; do té doby prohlížeč kreslí
  bitmapu z bubliny (`OpenedPhoto.preview`), jinak by letěl prázdný obdélník. Velikost v poměru
  stran fotky, ne `Fit` přes displej — let je mezi dvěma obdélníky téhož tvaru.
  - **Vrstva nad konverzací, ne cesta navigace.** `SwipeDismissableNavHost` sdílené prvky neumí:
    cíle nedostávají `AnimatedVisibilityScope`. Konverzace navíc zůstává pod fotkou celou dobu.
  - **Zavírá se tahem doprava** (`SwipeToDismissBox` uvnitř vrstvy) i tlačítkem zpět
    (`BackHandler`). **Zpáteční let jen po tlačítku:** sdílený prvek startuje z místa PŘED tahem,
    takže po tahu fotka odjela doprava, pak se objevila zpátky přes celý displej a teprve se
    smrskla. Po tahu proto prohlížeč sdílený prvek nemá a odchází bez animace
    (`ExitTransition.None` — `SwipeToDismissBox` po zavření vrátí obsah doprostřed a při
    doznívání by fotka probleskla), bublina fotku jen prolne.
  - **Ořez během přechodu zvlášť** (`clipInOverlayDuringTransition = OverlayClip(...)`): sdílený
    prvek se kreslí ve vrstvě nad vším, mimo ořez bubliny, a měl po dobu animace hranaté rohy.
  - Ověřeno na emulátoru 2026-10-25 se zpomalenými animacemi (fotka od Notifikátora): otevření,
    zavření tahem i tlačítkem zpět (`input keyevent 4`).
- **Spoiler, citlivý obsah, tajný chat a mizející fotka zůstávají slovem** (`shownPhoto()`):
  odkrývání ani časovač hodinky nemají a ukázat je rovnou by obešlo, co chtěl odesílatel nebo
  server.
- **Ověřeno na emulátoru 2026-10-24** v chatu Notifikátora (fotky poslané botem přes `sendPhoto`,
  vygenerované přechody bez lidí): široká s popiskem, vysoká zastropovaná a zúžená, náhled přes
  celý displej a zpět. GIFy zůstávají slovem.
- **Video jako náhled** (`MessageVideo`): `thumbnailFileId` (do 320 px) a minináhled stejnou cestou
  jako fotka (`MessageImage`), vlevo dole „▶ 0:04". **Přehrávání na hodinkách není** — dekodér,
  zvuk a stahování desítek megabajtů by vydaly za samostatnou funkci. Ťuknutí patří bublině
  (reakce). Skryté video (spoiler…) a video bez náhledu zůstávají slovem.
- **Video kolečka bez bubliny** (`MessageVideoNote`, kulatý náhled 120 dp, „▶ 0:04" dole, čas
  pod ním), minináhled hned a `thumbnailFileId` po stažení; pod ním hotový přepis řeči
  (`SpeechTranscript.Done`), pokud ho server udělal — o přepis se na hodinkách nežádá. Bez
  přehrávání, jako video. Ověřeno na emulátoru (čtvercové video ze `screenrecord` poslané
  `sendVideoNote`).
- **Samolepky bez bubliny** (`MessageSticker`, 96 dp, čas pod ní): statická (`fileId`, WebP)
  rovnou, animovaná (TGS) a videosamolepka (WebM) náhledem `thumbnailFileId` — animace by stála
  baterii. Bez staženého obrázku emoji samolepky. Citlivá samolepka zůstává slovem.
- **Ověřeno na emulátoru 2026-10-24** (Notifikátor): video natočené `adb shell screenrecord`
  a poslané `sendVideo` (náhled, „▶ 0:04", popisek), animovaná samolepka ze sady
  `AnimatedEmojies` a videosamolepka z `PandaVideo` (`sendSticker`) náhledem. Statická samolepka
  neověřená (dekóduje ji tentýž `BitmapFactory`, WebP umí).

## Alba

- **Album fotek a videí je jedna karta s mřížkou** (`AlbumGrid`, `AlbumTile`), ne bublina na
  každou fotku. Dřív hodinky alba neseskupovaly vůbec a album deseti fotek bylo deset bublin
  pod sebou. Seskupuje `groupAlbums` z `:client:ui-model` (jako telefon a televize)
  v `conversationEntries`; položka nese `album` (od nejstarší) a `message` — zprávu s popiskem,
  jinak první, ke které se vztahuje odpověď a nabídka. Klíč položky je nejstarší zpráva alba.
- **Album souborů nebo hudby hodinky neseskupují** — jejich řádky se v bublině kreslí po jedné
  zprávě, takže zůstávají samostatné bubliny.
- **Mřížka má nejvýš čtyři dlaždice po dvou**, u lichého počtu je poslední přes celou šířku
  (poměr 2 : 1), při víc fotkách nese čtvrtá „+N" na ztmavení z pozadí hodinek (Wear M3 roli
  `scrim` nemá). Na kulatém displeji víc dlaždic nedává smysl; dlaždice je čtverec ořezaný na
  střed (`ContentScale.Crop`), kdežto samostatná fotka drží poměr stran.
- **Dlaždice se načítá a otevírá jako fotka v bublině** (minináhled hned, zmenšená varianta po
  stažení, ťuknutí otevře prohlížeč sdíleným prvkem). Skrytá fotka nebo video (spoiler,
  citlivé, mizející) zůstane jen plochou.
- **Karta alba má anatomii jako ostatní** (fáze 8 v `sdilene-ui.md`): mřížka je kotva od kraje ke
  kraji, popisek tělo pod ní, metadata (`messageMeta` nad celým albem) pod kartou.
- Ověřeno 28. 11. 2026 na `Plume_Wear` v Notifikátorovi (album pěti fotek od testovacího bota):
  mřížka 2 × 2 s „+1", popisek v téže kartě, ťuknutí na dlaždici otevře fotku přes celý displej.

## Ankety a kvízy

- **Hlasování v bublině** (`MessagePoll`, `ChatMessage.poll`): druh ankety, otázka, odpovědi,
  počet hlasů. Jedna odpověď = ťuknutí rovnou hlasuje (`ConversationRepository.vote`), víc
  odpovědí = `CheckboxButton` a pod nimi „Hlasovat". Po hlasování nebo skončení výsledky: pruh
  s procenty za textem (`drawBehind`), vybraná s fajfkou, u kvízu správná `primary`, špatně
  vybraná `error` (`quizMark` z `core`). Texty jsou telefonní (`poll_*`).
- **Nový stav přijde jako upravená zpráva** (`editedMessages`), kterou konverzace už odebírá —
  hodinky nic nepřepočítávají a neukazují optimisticky; mezitím `isVoting` s indikátorem.
- **Odpovědi jsou obrysová tlačítka**, ne tónová: tónová výplň má barvu příchozí bubliny a na
  emulátoru tlačítka zmizela (zbyl jen text) — stejná past jako přehrát u hlasovky.
- Po hlasování se bublina zmenší (tlačítka → řádky výsledků) a seznam pod prstem poskočí; na
  hodinkách to nevadilo, kdyby ano, pomohlo by držet výšku.
- **Ověřeno na emulátoru 2026-10-24** v Notifikátoru (ankety přes `sendPoll`): jedna odpověď
  („✓ Možná"), víc odpovědí (dvě zaškrtnuté → obě 100 %), kvíz („✓ 4" 100 %). Omezení serveru
  (členství, země) a anketa s médii neověřené.

## Kontext zprávy

- **„Přeposláno od …"** nad textem (`ChatMessage.forwardOrigin`, kurzívou; bez jména
  „Přeposlaná zpráva"), **„upraveno"** před časem (`isEdited`) a u **souboru** ikona, jméno
  a velikost (`MessageMedia.Document`, `fileSizeText` z `core`) místo slova „Soubor". Texty jsou
  telefonní (`conversation_forwarded_from`, `conversation_edited`). Soubor se na hodinkách
  neotevírá — prohlížeče dokumentů tam nejsou.
- **Úpravu od bota „upraveno" neukáže**: Bot API vrátí `edit_date`, ale TDLib u zpráv, jejichž
  úpravu server skrývá (`edit_hide`, úpravy od botů), dá `editDate = 0` — telefon se chová stejně.
  Značku tedy na testovacím botovi ověřit nejde.
- **Ověřeno na emulátoru 2026-10-24** (Notifikátor): `forwardMessage` → „Forwarded from
  Notifikator", `sendDocument` → ikona, „plume-test-soubor.txt", „27 B". „Upraveno" neověřené
  (viz výš).

## Odkazy v textu

- **Odkaz ve zprávě se otevře v telefonu** (`buildMessageText` z `:client:ui-components`
  s `TextLinkHandlers(onLink)` — holá adresa, odkaz pod textem, e-mail i telefon). Stejná cesta jako
  tlačítko bota (`openOnPhone`, potvrzení jen po úspěchu, jinak „Telefon není dostupný").
  Ťuknutí na odkaz si vezme odkaz, ne bublinu (výběr reakce se neotevře).
- **Barva**: v příchozí bublině `primary`, v odchozí barva popředí bubliny
  (`onPrimaryContainer`) — `primary` na `primaryContainer` kontrast nezaručuje; odlišení nese
  podtržení v obou.
- **Zmínky, tagy a příkazy botů zůstávají obyčejným textem**: na hodinkách by neměly kam vést
  a modrý text bez akce je horší než černý (sdílená stavba: neklikatelná zmínka bez
  `markInertEntities` styl nedostane).
- **Formátování a spoiler jako na telefonu** (od 28. 11. 2026, sdílená stavba textu): tučné,
  kurzíva, přeškrtnutí, kód, menší citace. **Spoiler je zakrytý** plnou plochou v barvě textu
  a odkryje se ťuknutím, celá zpráva naráz — dřív byl v textu zprávy čitelný.
- **Ověřeno na emulátoru 2026-10-24**: zpráva od bota s holou adresou a `<a href>` (oba podtržené),
  ťuknutí na odkaz → „Telefon není dostupný" (emulátor bez telefonu). Otevření v telefonu
  neověřené.

## Reakce vlastními emoji

- **Čip reakce vlastním emoji kreslí obrázek** (`ReactionEmoji`): statický obrázek z TDLib
  (`CustomEmojiRepository` z `core`, `stillFileId` — `.webp` nebo náhled animace; animace hodinky
  nepřehrávají, jako televize), jednobarevné emoji tónované barvou popředí. Do stažení náhradní
  emoji, za které vlastní stojí (zná ho až repository, reakce nese jen id — do té doby „⭐").
  Dřív hodinky reakce vlastními emoji vynechávaly úplně a čip chyběl.
- **`produceState` je pod `key(id)`**: s klíči by restartoval jen producenta a recyklovaná
  položka by ukázala emoji z minulé zprávy (táž past jako `rememberFileBitmap`).
- **Odznak počtu menším písmem a zkráceně** (`countText = compactCountText(…)`, `labelSmall`
  9 sp, `badgeRoom` 8 dp): u kanálu se čtyřmístný počet nevešel, `labelSmall` hodinek byl na
  odznak velký a jeho černý podklad zakryl horní půlku emoji. Totéž by udělaly i obyčejné reakce
  s velkým počtem — chyba čipu od fáze 7c, ne jen vlastních emoji.
- Ověřeno 28. 11. 2026 na `Plume_Wear` v kanálu Total Glitch (otevřen intentem): reakce
  vlastními emoji jako obrázky (kočka, podání ruky), počty „5.2K", „2.2K", „1.4K" nad kolečkem.

## Náhled odkazu

- **Zpráva s náhledem odkazu je kompaktní karta ze dvou částí** (`LinkCardParts` v
  `MessageBubble.kt`, díly a pořadí z `linkCardParts` v `ui-model`, jako telefon a televize): text
  zprávy v barvě bubliny a pod ním popis webu v ploše `tertiaryContainer` (`LinkPreviewInfoPart`),
  bez spár — tvar nese celá karta. Do prosince 2026 byl popis webu tónovaný blok uvnitř bubliny
  (karta v kartě). U zprávy s přílohou nebo citací zůstává náhled v bublině (`LinkPreviewCard`),
  jako na telefonu. Ověřeno 9. 12. 2026 na `Plume_Wear` v Uložených (`telegram.org/blog/…`):
  odkaz v odchozí bublině, pod ním „Telegram · 700 Million Users…" v tónované ploše.
- **Obsah popisu** (dřív `LinkPreviewCard`, náhled dřív na hodinkách nebyl
  vůbec a zpráva s odkazem byla jen text). Web je `siteLabel` z `:client:ui-model` (název od
  serveru, jinak doména bez „www.", jako telefon a televize), pod ním nadpis, a když ho stránka
  nemá, popis; dva řádky.
- **Obrázek náhledu se nestahuje** — displej je malý a šla by data; ťuknutí na kartu otevře
  odkaz v telefonu, stejně jako odkaz v textu.
- **Akcent jen v příchozí bublině**, v odchozí barva popředí bubliny (kontrast `primary` na
  `primaryContainer` M3 nezaručuje, CLAUDE.md).
- Ověřeno 28. 11. 2026 na `Plume_Wear` v Notifikátorovi (zpráva s odkazem na telegra.ph): karta
  „Telegraph · Telegraph API" v odchozí bublině.

## Tlačítka botů

- **Klávesnice bota pod zprávou** (`MessageBotKeyboard`, `ChatMessage.keyboard`): všechna
  tlačítka pod sebou přes šířku bubliny (na kulatém displeji se vedle sebe nevejdou), v pořadí
  řádků; obrysová (`CompactButton`), ne tónová. **Žádné se neschovává** — i to, co hodinky
  neumí, je vidět a ťuknutí řekne „Tohle tlačítko otevři v telefonu" (mini aplikace,
  přihlášení na web, inline dotaz, kontakt, platba…).
- **Zpětné volání** přes `pressBotButton` podle pozice (data do domény nejdou, viz `boti.md`),
  **naráz čeká jen jedno tlačítko v celé konverzaci** (`BotCallbacks` z `ui-model`, jako telefon;
  `WearBotButtons` v `BotButtonActions.kt` je jen UI hodinek). Dřív hodinky hlídaly jen tlačítka
  téže zprávy. Odpověď bota: krátký text jako
  poznámka pod konverzací, upozornění (`alert`) jako `AlertDialog` s fajfkou — **nadpis je název
  chatu, text odpovědi v těle**: nadpis dialogu má málo řádků a delší upozornění uťal.
- **Odkaz od bota mimo Telegram se napřed potvrdí** (`botLinkNeedsConfirmation`, dialog s celou
  adresou, `bot_link_title` jako na telefonu): na tlačítku adresa vidět není a „Ověřit účet" může
  vést kamkoli. Dřív šel rovnou do prohlížeče v telefonu. Odkaz v textu zprávy se nepotvrzuje
  (adresa je vidět).
- **Odkaz (tlačítko i odkaz v odpovědi) se otevře v telefonu** (`openOnPhone`,
  `RemoteActivityHelper` z `wear-remote-interactions`). Potvrzení `OpenOnPhoneDialog`
  („Otevřeno v telefonu") **jen po úspěchu**: na emulátoru bez spárovaného telefonu budoucnost
  selže (`RemoteIntentException`) a dialog by lhal — místo něj „Telefon není dostupný".
  `OpenOnPhoneDialogDefaults.curvedTextStyle` je composable, čte se před voláním dialogu.
- **Zkoušení s testovacím botem**: bot neběží na serveru, stisk se mu musí doručit a odpovědět
  ručně — `getUpdates` (bez `offset`, nic nepotvrzuje) a `answerCallbackQuery` (`show_alert` pro
  upozornění). Notifikátor má v `allowed_updates` jen `message` a `stopped_message_generation`;
  `callback_query` se na test přidá parametrem `allowed_updates` u `getUpdates` a **pak vrátí**.
- **Ověřeno na emulátoru 2026-10-24**: tlačítka pod zprávou, „Odložit" → poznámka s odpovědí
  bota, „Potvrdit" s `show_alert` → dialog, odkaz → „Telefon není dostupný" (bez telefonu).
  Otevření odkazu v telefonu neověřené (emulátor nemá spárovaný telefon).
- **Ověřeno na emulátoru 2026-12-08** (sdílené `BotCallbacks`): „Druhe" a během čekání „Prvni"
  u jiné zprávy → bot dostal jediné zpětné volání (`t2`); odpověď textem → poznámka, „Prvni"
  potom s `show_alert` → dialog; tlačítko „Web" → potvrzení s adresou `https://example.com/overit`.

## Hlasovky

- **Přehrávání vlastním tenkým přehrávačem** (`VoicePlayback`, systémový `MediaPlayer`): Ogg/Opus
  přehraje Android sám od verze 10, Media3 z telefonu sem nejde. Nejvýš jedna naráz, poslech se
  ohlásí TDLib (`openContent`) jen u cizí neposlechnuté hlasovky (`awaitsListening` z `ui-model`,
  jako telefon a televize; do prosince 2026 při každém puštění, i u vlastní). Délka nahrané
  hlasovky se zaokrouhluje (`voiceDurationSeconds`, jako telefon), dřív se uřízla. Stažení spustí odběr `FileRepository.file()`.
- **Past: `stop()` uvnitř `MediaPlayer().apply { … }` je `MediaPlayer.stop()`**, ne metoda
  obalu — příjemce `apply` ho zastíní. Po dohrání se zastavil jen přehrávač a tlačítko zůstalo
  na „hraje" (`dumpsys audio` ukázal přehrávač `stopped`). Proto `this@VoicePlayback.stop()`.
- **Nahrávání** (`VoiceRecorder`, `MediaRecorder`): Ogg/Opus mono 48 kHz, 32 kbit/s jako telefon;
  úrovně pro waveform každých 50 ms ze `maxAmplitude` (odmocnina), zabalené `encodeWaveform`
  z `core`. Kratší než vteřina se zahodí (`stop()` po krátkém nahrávání navíc vyhodí výjimku).
  Ověřeno `file` nad nahrávkou z hodinek: „Ogg data, Opus audio, mono, 48000 Hz".
- **O mikrofon se žádá až na obrazovce nahrávání**, ne při startu. Ťuknutí spustí, druhé zastaví
  a pošle (`sendVoiceNote`); zahodit jde tahem zpět, nahrávka se při odchodu smaže.
- Nahrané soubory zůstávají v `cacheDir` (`voice-*.ogg`): TDLib je nahrává z cesty na pozadí,
  smazat je hned po odeslání by nahrávání utnulo. Úklid nechává na systému.
- Tlačítko přehrát v příchozí bublině má plnou barvu: tónová výplň je stejná jako příchozí
  bublina a tlačítko v ní zmizelo.
- **Přepis hlasovky** (ikona `speech_to_text` vpravo v řádku hlasovky, text pod ním;
  `ConversationViewModel.transcribe`) jde v pořadí **server → telefon → hodinky**, každý krok,
  který nejde nebo selže, předá dalšímu:
  1. **Server** (`recognizeSpeech`), jen když ho `transcribeOffer` z `core` nabídne (Premium,
     zbývající zkušební přepisy). Výsledek přijde úpravou zprávy, čeká se na hotový obsah
     (`VoiceNote.transcript`, nejvýš 60 s).
  2. **Telefon** (`PhoneTranscription`, smlouva `WatchTranscription` v `core`, telefon
     `WatchTranscriptionService`): hodinky pošlou účet, chat a zprávu, telefon zprávu sám stáhne
     a přepíše Gemmou nebo systémem — **tentýž `OnDeviceTranscription` jako v konverzaci telefonu**
     (vytažený z `ConversationPlayback`), takže si přepis nechá i v `LocalTranscripts`.
     **Účet se ověřuje**: id zprávy platí jen v rámci účtu, telefon přihlášený jinam odpoví
     `WrongAccount`. Bez potvrzení, přepis nic nemění. Hodinky čekají nejvýš 4 minuty.
  3. **Hodinky** (`SystemSpeechToText`, přesunutý z `shared` do `core` i s `AudioClips` —
     balíčky zůstaly, telefon importy neměnil): `createOnDeviceSpeechRecognizer` se zvukem
     z roury, jen nainstalovaný jazyk, průběh se rovnou ukazuje.
  Přepis z hodinek drží ViewModel v paměti a přebíjí ten ze zprávy. Nepovedený nechá ikonu, jde
  to zkusit znovu.
- **Nepovedený přepis říká PROČ** (`TranscribeFailure`, `PhoneResult` v `PhoneTranscription.kt`,
  text v `VoiceNoteRow`): telefon mimo dosah, telefon neodpověděl, telefon na jiném účtu, nebo
  co v telefonu zapnout (AI v zařízení, přepnout na Gemmu, stáhnout Gemmu). Dřív stálo jen
  „Nepodařilo se přepsat" a uživatel s Gemini Nano v telefonu nepoznal, že přepis umí jen Gemma
  — z hodinek se to zjistit nedá.
  - **Co zapnout, posílá telefon** v textu odpovědi `Unavailable` (`Response.unavailable`,
    `Response.fix`, názvy na drátě v `FIX_WIRE`, testy `WatchTranscriptionTest`). Starší telefon
    pošle prázdný text, novější neznámou hodnotu — obojí je `null`, tedy obecná věta „bez Premium
    přepíše jen telefon, a ten to neumí". Nový stav do výčtu `Status` by starší hodinky
    nerozebraly a zahodily celou odpověď, proto text, ne stav.
  - **Stáhnout jazyk pro rozpoznávač z hodinek nejde** — stahuje systém telefonu a může se ptát
    uživatele. Hodinky proto radí otevřít hlasovku v Plume na telefonu, kde je u ní tlačítko
    „Stáhnout češtinu".
  - **Důvod z telefonu má přednost, jen když se s ním dá něco udělat.** Když se rozběhl přepis
    na hodinkách a nepovedl se, „telefon není v dosahu" by mátlo — pak obecná hláška. Co zapnout
    v telefonu nebo jiný účet se ukáže vždycky: přepis na hodinkách je jen záloha.
  - Ověřeno na emulátoru 2026-10-25 bez spárovaného telefonu: „Couldn’t transcribe. Your phone
    with Plume isn’t nearby." Rady z telefonu (Gemma) jen testem protokolu — telefon
    s hodinkami spárovat na emulátorech nejde. **Ověřeno na emulátoru jen selhání celé řady** (2026-10-25, hlasovka od
  bota z `say -v Zuzana` převedená ffmpegem na Opus): server účet nenabídl (žádný zkušební přepis
  se nespotřeboval), telefon v dosahu nebyl, emulátor Wear OS 5 rozpoznávání v zařízení nemá
  („Rozpoznávání v zařízení systém nemá") → „Nepodařilo se přepsat" a ikona zůstala. **Úspěšné
  cesty neověřené** — server s Premium, telefon na Pixel Watch se spárovaným telefonem (oba
  z interního testu kvůli podpisu), rozpoznávač na skutečných hodinkách.
- **Vlna a průběh** (`VoiceNoteRow`): sloupce z `waveform` zprávy, kolik se jich do šířky vejde
  (dílek 3,5 dp), převzorkované `resampleWaveform` z `core` a kreslené sdíleným `Waveform`
  z `:client:ui-components` (jako telefon a televize: sloupec 60 % dílku, nejnižší stejně
  vysoký jako široký; bez dat řada teček). Během přehrávání se vlna zleva vybarvuje a místo délky běží uplynulý čas —
  dřív byla jen délka a nebylo poznat, kolik zbývá. **`MediaPlayer` průběh neohlašuje**, čte se
  po snímcích (`withFrameMillis`) jen u hrající hlasovky; `duration` a `currentPosition` až po
  přípravě (`prepared` ve `VoicePlayback`), před ní hlásí chybu stavu. Barvy z popředí bubliny
  (odchozí `onPrimaryContainer`, příchozí `primary`), nepřehraná část tatáž barva na 40 %.
  Ověřeno na emulátoru 2026-10-24 (vlastní hlasovka: vybarvení a „0:01" během přehrávání,
  po dohrání zpět délka); příchozí hlasovka s vlnou neověřená.
- **Ověřeno na emulátoru 2026-10-24** v chatu Notifikátora: žádost o mikrofon („Only this time"),
  nahrávka 0:03 odešla a potvrdila se, přehrání vlastní (z disku) i příchozí (soubor poslaný
  botem přes `sendVoice`, stažení) — „Pause" během přehrávání, po dohrání zpět „Play". Mikrofon
  emulátoru bez povolení hostitele nahrává ticho; skutečný zvuk a reproduktor hodinek neověřené.

## Push a notifikace

- **Vlastní push:** hodinky mají vlastní sezení, takže i vlastní FCM token (`WearPushRegistrar`
  ho po přihlášení zaregistruje u TDLib) a vlastní službu (`WearMessagingService`: celý JSON do
  `processPush`, počká na vydání). Hovory hodinky nemají.
- **`google-services.json` je kopie z `androidApp`:** plugin ho čte jen z adresáře modulu a
  hodinky mají stejné `applicationId`, takže platí tentýž soubor. Změní-li se projekt Firebase,
  mění se oba. Bez souboru se hodinky přeloží, jen bez pushe. V gitu není ani jeden; release
  workflow píše oba z jednoho secretu `GOOGLE_SERVICES_JSON`.
- **Notifikace kreslí `WearNotifications`** (telefonní presenter je ve `shared`): jedna na chat
  (`MessagingStyle`, id = `notificationGroupId`), stažená skupina (přečteno jinde) zmizí, ťuknutí
  (na hodinkách „Open on watch") otevře rovnou konverzaci: `MainActivity.EXTRA_CHAT_ID` jako
  u dlaždice s chaty, request code podle skupiny, aby se intenty chatů neslily. Ověřeno na
  emulátoru s aplikací na pozadí i po `am kill` (notifikace zůstala, aktivita se obnovila
  a konverzaci otevřela). Název konverzace jen ve skupině — v soukromém chatu je odesílatel totéž co
  název a titulek zněl „Notifikator: Notifikator".
- **Akce Odpovědět a Přečteno** (`WearNotificationReceiver`, broadcast, `goAsync`) podle poučení
  telefonu (sekce „Akce z notifikace" v `notifikace.md`): `PendingIntent` odpovědi MUTABLE
  (systém do něj vkládá text), vlastní řádek do notifikace hned, **přečtení až po potvrzení od
  serveru** a po nejnovější zprávu NOTIFIKACE (ne chatu), potvrzení dotazem na zprávu
  (přečíslovaná dočasná = odesláno), notifikaci stáhne TDLib, vlastní řádky ji naživu nedrží.
  Mrtvý proces probudí akce jako push a čeká se na `AuthStage.Ready`. Presenter je v Koinu jeden
  na proces, aby do něj přijímač mohl připsat odpověď. Telefon má na pomalé potvrzení úlohu
  WorkManageru, hodinky ne: co se nestihne do ~9 s (`goAsync`), zůstane odeslané, ale nepřečtené.
- **Wear OS akci odpovědi vykreslí přímo v notifikaci** jako emoji / hlas / klávesnici;
  **rychlé odpovědi (`setChoices`) se tam na emulátoru neukázaly** — v konverzaci (vlastní
  `RemoteInput` aktivita) ano. Zadání emoji vloží znak do pole a odesílá se šipkou.
- **O notifikace se Android 13+ ptá za běhu** — hodinky jednou, hned po přihlášení.
- **Zrcadlení z telefonu** (`PhoneBridging`, `BridgingManager`): vypnuté, dokud jsou hodinky
  přihlášené (jinak by každá zpráva přišla dvakrát), po odhlášení zase zapnuté.
- **Ověřeno na emulátoru 2026-10-24:** FCM token a registrace u TDLib, přepnutí zrcadlení po
  přihlášení, notifikace z TDLib s aplikací na pozadí (do 2 s); odpověď „👍" z notifikace
  (v chatu se objevila, notifikace po potvrzení zmizela) a Přečteno (v seznamu chatů místo
  počtu nepřečtených čas).
- **Neověřeno: doručení pushu s ukončeným procesem.** Po `am kill` (ne `force-stop`, ten FCM
  zakáže) a zprávě od Notifikátora se FCM na emulátoru o doručení dvakrát ani nepokusil (150 s,
  v logu žádné `c2dm`). Může to být emulátor (spojení Google Play služeb bez účtu a bez
  spárovaného telefonu) i server (odklad pushe, když je účet aktivní jinde) — ověří až skutečné
  hodinky. Zrcadlení z telefonu na emulátoru bez spárovaného telefonu ověřit nejde.

## Dlaždice a komplikace

- **Dlaždice** (`UnreadTileService`): název aplikace, uprostřed velký počet nepřečtených zpráv
  s popiskem z plurálu, dole `textEdgeButton` „Otevřít". Není to Compose: systém ji kreslí sám
  z popisu rozvržení (ProtoLayout, `protolayout-material3`), `TileService` vrací
  `ListenableFuture`, korutinu do ní převede `SuspendToFutureAdapter` (concurrent-futures).
- **Komplikace** (`UnreadComplicationService`, `SuspendingComplicationDataSourceService`): jen `SHORT_TEXT` — ikona
  „mark_chat_unread" (prostředek Androidu, ne composeResources: `Icon.createWithResource`) a číslo,
  ťuknutí otevře aplikaci. Bez přihlášení pomlčka, ikona zůstává.
- **Počet se drží v souboru** (`UnreadState`, SharedPreferences `wear_unread`): systém se na
  dlaždici i komplikaci ptá kdykoli, i když proces neběží, a TDLib se za tu chvíli zeptat nedá.
  Zapisuje ho `UnreadCountPublisher` (od startu procesu) a pak požádá o obnovu
  (`TileService.getUpdater`, `ComplicationDataSourceUpdateRequester`) — **pravidelná obnova
  žádná** (`UPDATE_PERIOD_SECONDS` 0, bez `freshnessInterval`).
- **Počítá TDLib a pravidlo je společné** (`totalUnread` z `ui-model` nad
  `ChatRepository.unreadMessages`): nepřečtené ZPRÁVY hlavního seznamu bez ztlumených chatů,
  stejně jako widget, ikona na iOS a desktop. Do prosince 2026 hodinky počítaly chaty
  (`mainUnread.unmutedChats`) a ukazovaly jiné číslo než telefon. Součet nad seznamem chatů by
  vynechal chaty, ke kterým se stránkování ještě nedostalo. Viz „Počty nepřečtených"
  v `seznam-chatu.md`.
- **Zapisuje se jen v jasných stavech** (přihlášeno a seznam načtený, nebo odhlášeno) a po vteřině
  klidu: při studeném startu by jinak dlaždice problikla nulou, než TDLib počet ohlásí.
- **Otevřená konverzace zprávy rovnou čte** (viz Konverzace), takže zpráva do chatu, který zůstal
  otevřený pod ciferníkem, počet nezvedne. Při zkoušení se proto vrací do seznamu chatů.
- **Na emulátoru se dlaždice přidá ladicím příkazem**: `am broadcast -a
  com.google.android.wearable.app.DEBUG_SURFACE --es operation add-tile --ecn component
  eu.tintera.plume/eu.tintera.plume.wear.UnreadTileService` (`remove-tile` ji odebere), pak tah
  doleva z ciferníku. Komplikace `--es operation set-complication … --ecn watchface <ciferník>
  --ei slot 0 --ei type 3`; výchozí ciferník Orbita má políčka vypnutá („Complication slot is not
  enabled"), jde to na AnalogClassic (`set-watchface`).
- **Jazyk aplikace potřebuje `localeConfig`** (`android:localeConfig` v manifestu, soubor
  vyrábí plugin `plume.locale-config` stejně jako u telefonu). Bez něj `set-app-locales` nezabral
  ani v aplikaci samotné, přestože ho systém uložil. **Projeví se až v novém procesu**: běžící
  aplikace zůstala ve starém jazyce i po novém vytvoření aktivity, po `am kill` mluvila česky.
  Dlaždice si texty čte při každém kreslení, po změně jazyka se ale překreslí až s další změnou
  počtu.
- Náhled dlaždice ve výběru (`androidx.wear.tiles.PREVIEW`) zatím není — obrázek by musel mít
  i českou variantu.
- **Čeština ověřená na emulátoru 2026-10-24** přes jazyk aplikace: seznam „Chaty", dlaždice
  „0 nepřečtených chatů" / „1 nepřečtený chat", „Otevřít".
- **Ověřeno na emulátoru 2026-10-24** (anglicky): dlaždice s počtem, zpráva od Notifikátora ho
  zvedla během pár vteřin (dlaždice i komplikace), přečtení v aplikaci snížilo, „Otevřít" i ťuknutí
  na komplikaci otevřely aplikaci, po `am kill` se dlaždice nakreslila z nově spuštěného procesu.
  Neověřené: stav bez přihlášení (vyžaduje odhlášení), skutečné hodinky.

## Dlaždice s chaty

- **`RecentChatsTileService`**: nadpis „Chaty", pod ním chaty ze začátku hlavního seznamu jako
  `avatarButton` (fotka, název, pod ním „N nových zpráv", a když nic nečeká, náhled poslední
  zprávy), dole `textEdgeButton` „Všechny chaty". Začátek seznamu = připnuté a pak podle poslední
  zprávy, tedy totéž co nahoře v aplikaci.
- **Dva řádky, tři až od výšky 260 dp.** Na emulátoru (227 dp) se třetí s tlačítkem dole nevešel.
- **Řádky si dělí výšku rovným dílem** (`height = weight(1f)`, sloupec `expand`). S výchozí
  `wrap` se na emulátoru (227 dp) nevešel ani druhý: první měl 64 dp, druhý renderer zmáčkl na
  52 dp a jeho avatar uřízl nahoře i dole. **Kolečko avataru je o 3 dp menší než slot**
  (`AVATAR_INSET_DP`): slot měří knihovna z ŠÍŘKY displeje (19,6 % v `AvatarButtonStyle`),
  kdežto výška řádku plyne z hlavního slotu, takže i stejně vysoké řádky kolečko trochu ořízly.
- **„Všechny" místo „Všechny chaty"** v češtině: do `textEdgeButton` se celé nevešlo
  („Všechny …"). Anglické „All chats" se vejde.
- **Podklady v souboru** (`RecentChatsState`, SharedPreferences `wear_recent_chats`, JSON), zapisuje
  `RecentChatsPublisher` jako u počtu nepřečtených: jen v jasných stavech, po vteřině klidu,
  a jen když se změní, co dlaždice ukazuje (id, název, počet, náhled, fotka) — seznam se mění
  s každou zprávou kdekoli. Náhled je přeložený při zápisu a bez zalomení řádků (jeden řádek).
- **Avatar jako v aplikaci** (`docs/poznatky/sdilene-ui.md`): fotky jsou miniatury 96 px
  připravené při zápisu, už oříznuté do tvaru podle druhu chatu (`avatarPhotoBitmap`,
  `filesDir/tile/avatars/<fileId>_<druh>.png`; `avatarImage` bez ořezu, výchozí kruh by
  sušenci uřízl laloky). Na stažení se čeká nejvýš 5 s, pak iniciály (`avatarInitials`) na
  tónu z id chatu — podklad je bílý vektorový tvar (`avatarMaskDrawable`, prostředek `avatar-mask-<druh>`)
  obarvený `icon(tintColor)` z motivu dlaždice. Druh je ve stavu dlaždice (`kind`, starší stav
  bez něj = kruh). Nepoužívané miniatury se po zápisu smažou.
- **Fotky dodává `onTileResourcesRequest`, ne automatická registrace** (`Material3TileService`,
  `avatarImage(ImageResource)` s `ProtoLayoutScope`). S rendererem **1.300** (emulátor Wear OS 5)
  prostředky ze scope do balíčku nedorazily: „Resource avatar-… is not defined in resources
  bundle" v logu systému, místo fotky prázdno a knihovna sama nezalogovala nic. Klasická cesta:
  verze prostředků = otisk jmen miniatur, obrázky jako `InlineImageResource` s komprimovaným PNG
  (formát neurčený). Verzi rendereru ukáže `requestParams.deviceConfiguration.rendererSchemaVersion`.
- **Sloupec tlačítek musí mít šířku `expand`.** `avatarButton` je `expand` a sloupec s výchozím
  `wrap` renderer zahodil celý („Column set to wrap but contents are unmeasurable") — dlaždice
  měla jen nadpis a tlačítko.
- **Ťuknutí na chat otevře konverzaci** (`LaunchAction` s `AndroidLongExtra`
  `MainActivity.EXTRA_CHAT_ID`), nad seznamem chatů, takže tah zpět vede do seznamu. **Aktivita je
  `singleTop`**: když aplikace běží, systém ji jen přivede dopředu a bez `onNewIntent` by extra
  zůstalo nepřečtené. Po obnově procesu (`savedInstanceState`) se nenaviguje podruhé.
- **Ověřeno na emulátoru 2026-10-24** (anglicky): dlaždice s Notifikátorem (iniciála, „1 new
  message") a kanálem s fotkou, obnova po zprávě od bota, ťuknutí otevřelo konverzaci Notifikátora
  ze studeného startu i s aplikací na pozadí (jedna instance aktivity), tah zpět do seznamu.
  Neověřené: stav bez přihlášení, chat s nestaženou fotkou, skutečné hodinky.

## Náhledy dlaždic

- **Výběr dlaždic (v hodinkách i v aplikaci Pixel Watch) ukazuje obrázek z manifestu**
  (`<meta-data android:name="androidx.wear.tiles.PREVIEW" android:resource="@drawable/…">`
  u služby). Bez něj tam byla jen ikona aplikace v černém kruhu.
- **Obrázky jsou snímky z emulátoru `Plume_Wear`** (454 px, `drawable-nodpi`, česky
  `drawable-cs-nodpi`), ne kresba: dlaždice se vykreslí přesně, jak vypadá. **S vymyšlenými daty**
  — emulátor je na skutečném účtu a náhled jde veřejně do Play. Postup: dočasně
  `RecentChatsState.read` a `UnreadState.read` vrátí ukázku (Anna Nováková 2 nové zprávy,
  Výlet na hory / Hiking trip, 3 nepřečtené chaty), `am broadcast -a
  com.google.android.wearable.app.DEBUG_SURFACE --es operation add-tile --ecn component
  eu.tintera.plume/eu.tintera.plume.wear.<Služba>`, zobrazit `DEBUG_SYSUI … show-tile --ei index N`,
  `screencap`; češtinu přepne `cmd locale set-app-locales eu.tintera.plume --locales cs-CZ`
  a `force-stop` (dlaždice běží v procesu aplikace). Nakonec `remove-tile` a data zpátky.
  **Změní-li se vzhled dlaždice, snímky se dělají znovu.**
- **Dlaždici si systém pamatuje i přes `remove-tile` / `add-tile`.** Po přepnutí jazyka aplikace
  a `force-stop` ukázala dlaždice Poznámka dál angličtinu (Nepřečtené už češtinu) a po změně barev
  starou barvu textu. Spolehlivě pomohla až reinstalace APK (`adb install -r`) po přepnutí jazyka
  a teprve pak `add-tile`. Že snímek není starý, se pozná podle jazyka všech tří dlaždic.
- **Ověřeno na emulátoru 2026-10-26** ve výběru dlaždic v hodinkách (podržet dlaždici → +):
  všechny tři s náhledem. Aplikace Pixel Watch na telefonu neověřená (emulátor nemá párování).

## Rychlá poznámka do Uložených

- **Dlaždice „Poznámka" a komplikace** (`QuickNoteTileService`, `QuickNoteComplicationService`,
  ikona `ic_quick_note`) otevřou `QuickNoteActivity`: rovnou systémové zadávání bez rychlých
  odpovědí (`rememberReplyInput(label, quickReplies = false, onCancel)`), text se pošle do
  Uložených zpráv (`LocalSavedMessagesChatId`), „Uloženo" a aktivita se zavře. Zavření zadávání bez
  textu ji zavře hned. Komplikace umí `MONOCHROMATIC_IMAGE` (jen ikona) i `SHORT_TEXT` („Pozn.").
- **Vlastní aktivita, ne cesta v aplikaci**, ve vlastní úloze a mimo nedávné (`taskAffinity`,
  `excludeFromRecents`): z dlaždice se nemá otevřít seznam chatů a po uložení se má uživatel
  vrátit tam, odkud přišel. **Exportovaná** — `LaunchAction` dlaždice spouští systém z procesu
  vykreslování dlaždic. Nic citlivého neumí, uloží jen to, co uživatel sám nadiktuje.
- **Diktování se otevře hned, na TDLib se čeká až s hotovým textem** (15 s): po studeném startu
  by čekání na spojení zdrželo právě chvíli, kdy si uživatel chce něco rychle zapsat. Odhlášené
  hodinky to poznají předem, pokud už stav znají, a ukážou „Nejdřív se přihlaste".
  **Odhlášení je `isSignedOut` z core**, jako u dlaždice a komplikace: chyba TDLib (`Failed`) ani
  nedočkané spojení odhlášení nejsou — dřív obojí ukázalo „Nejdřív se přihlaste", teď chybu.
- **Téma a kostra jsou sdílené s aplikací** (`WearTheme` ve `WearApp.kt`: barvy z ciferníku,
  `AppScaffold`).
- Ověřeno na emulátoru 2026-10-25: dlaždice přidaná ladicím příkazem (viz „Dlaždice
  a komplikace"), Nadiktovat → zadávání „Note to Saved Messages" → klávesnicí text → „Saved" →
  zpátky na dlaždici, zpráva v Uložených. **Komplikace na ciferníku neověřená.**

## Úložiště

- **Automatický úklid** (`AutoStorageCleaner` v `core/storage`, dřív `WearStorageCleaner`;
  sdílí ho televize, viz „Úklid mezipaměti" v `android-tv.md`): po přihlášení a pak každou
  hodinu kontrola, nejvýš jednou za 24 h smaže
  média, na která se nesáhlo 3 dny, a pak nejdéle nepoužitá nad 100 MB —
  `StorageRepository.cleanUp` z `core` (`optimizeStorage` s mezemi vypsanými výslovně, ne
  `use_storage_optimizer`; proč, viz `StorageCleaner` telefonu). Samolepky, avatary a náhledy
  nechá být. **Pevné meze, ne volby**: hodinky nastavení úložiště nemají.
- **Ruční vyčištění v Nastavení** („Vyčistit mezipaměť", pod ním „Uvolněno N") se stejným
  výběrem jako výchozí dialog telefonu (`DEFAULT_CLEAR_CATEGORIES`: média ano, samolepky
  a avatary ne). Bez potvrzení — soubory zůstávají na serveru a stáhnou se znovu. Úklid a ruční
  vyčištění hlídá jeden `Mutex` (souběžné `optimizeStorage` TDLib ruší), proto je čistič v Koinu
  jeden na proces.
- **Ověřeno na emulátoru 2026-10-24**: po startu „Úklid úložiště hodinek uvolnil 0 B" (vše
  mladší než 3 dny, pod stropem), ruční vyčištění „Freed 204 kB" (`files` 23 → 22 MB), fotka
  v konverzaci Notifikátora se pak stáhla znovu.

## Hlášení pádů

- **Crashlytics jako telefon** (`release.md`, „Hlášení pádů"): `configureLogging()` z `core`
  na začátku `WearApplication.onCreate`, před `startKoin`; plugin `crashlytics` za
  `google-services`, sběr jen v release (placeholder `crashlyticsCollectionEnabled`
  v manifestu). Release build nahrává R8 mapping soubor (`uploadCrashlyticsMappingFileRelease`).
- **Ověřeno na emulátoru 2026-10-24** release buildem přepodepsaným debug klíčem: `adb shell am
  crash eu.tintera.plume` → „Handling uncaught exception … shell-induced crash" a „Crashlytics
  report successfully enqueued to DataTransport". Podrobný log Crashlytics zapne `adb shell
  setprop log.tag.FirebaseCrashlytics DEBUG`. Testovací pád má `versionCode` 100000999 (9.9.9).

## Lint

`./gradlew :client:wearApp:lintDebug` prochází bez chyb (od 28. 11. 2026; předtím tři chyby —
lint hodinek CI na PR nespouští).

- **`StateFlow.value` v kompozici** (`PrimaryAccountScope` ve `WearApp.kt`): výchozí účet se čte
  `collectAsState()` a obsah má `key(account.slot)`, jako `DefaultAccountScope` na telefonu
  a totéž na televizi.
- **`Float.dp` z `androidx.wear.protolayout.types` je `RestrictedApi`** (jen pro knihovnu
  samotnou), dlaždice s chaty bere `DimensionBuilders.dp(…)`. Ověřeno vykreslením dlaždice na
  emulátoru (mezera mezi řádky beze změny).
- **`app_name` má `translatable="false"`**: je to značka, a hodinky mají `values-cs` kvůli
  jménům dlaždic, takže lint chtěl i český `app_name` (`MissingTranslation`).

## Vydání

Postup a pasti jsou v `release.md`, „Hodinky (Wear OS)": track `wear:internal` z tagu Androidu,
`versionCode` + 100 000 000, poznámky jen s `units: wear`, minifikovaný release; snímky do Play
v `play/graphics/<locale>/wearScreenshots/` (`release.md`, záznam v obchodě).

## Emulátor

- AVD **`Plume_Wear`** (`wearos_large_round`, obraz `system-images;android-34;android-wear;arm64-v8a`,
  Wear OS 5), port 5600, spouštět s oknem — QR kód se skenuje z obrazovky.
- První start ukazuje systémové „Starting…" ještě po `sys.boot_completed`; aplikace je pod ním.
- Varování `CompositionLocals: SecurityException … reduce_motion … targetSdkVersion lower than
  or equal to: 34` hlásí Compose for Wear OS na Wear OS 5 s vyšším `targetSdk`; knihovna ho ošetří
  a jede dál.
