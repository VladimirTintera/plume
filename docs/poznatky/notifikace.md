# Notifikace

Poznatky k jedné oblasti aplikace. Obecná pravidla projektu a rejstřík ostatních souborů jsou
v [CLAUDE.md](../../CLAUDE.md); poučení z opravy v téhle oblasti patří sem.

## Notifikace

- **Logika notifikací o zprávách je modul `:client:notifications`**, společný pro telefon
  a hodinky (televize na něm nezávisí — notifikace nemá). `NotificationThreads` vede stav po
  chatech a pravidla: náhrada dočasné notifikace z pushe (tichá), odložené rušení prázdné
  (1 s), převzetí řádků z lišty po pádu procesu (`NotificationRestore`, androidMain modulu),
  řazení podle času, strop řádků (telefon 10, hodinky 6), ticho podle nejnovější zprávy a háčku
  platformy (tiché hodiny, odložený chat), vlastní odpověď a její selhání, odhrnutí, zamčený
  chat. Z řádků plyne `isGroup`, `replyQuoteId` (ve skupině cituje nejnovější), `newestMessageId`
  (po ni se čte) a `maxNotificationId` (odhrnutí). `NotificationActions` a `replyFromNotification`
  (odeslat, dočkat se potvrzení, pak přečíst) jsou tamtéž. Platforma implementuje jen
  `NotificationSink` (telefon: bubliny, zkratky, kanály se zvukem, obrázky; hodinky:
  `MessagingStyle` s rychlými odpověďmi). Hodinky měly do prosince 2026 vlastní kopii a zopakovaly
  chyby, které telefon už měl opravené: dvojí vibrace po náhradě, okamžité zrušení prázdné,
  ztracené řádky po pádu procesu, odhrnutí bez delete-intentu (zprávy se vracely), ticho podle
  všech zpráv, odpověď i v kanálu, bez citace a bez tématu. **Desktop** stojí na témž stavu
  (`DesktopSink` v `NotificationPresenter.jvm.kt`): oznámení je po jedné zprávě, takže z vlákna
  chatu ukáže jen NOVOU nejnovější zprávu a stáhne oznámení řádků, které z vlákna zmizely;
  odpověď z toastu jde společným postupem (skupinu najde `NotificationThreads.groupOf`).
  **iOS** stav nepoužívá — notifikace kreslí systém přímo z APNs a události TDLib se tam
  nevydávají —, ale odpověď z notifikace jde týmž postupem bez stavu
  (`replyFromNotification` s `onFailed`) a citaci určuje `notificationReplyQuote` jako všude. Ověřeno na emulátoru telefonu (testovací účet, Notifikátor):
  notifikace, převzetí řádků po `am kill` a probuzení pushem, odhrnutí, odpověď z notifikace;
  hodinky jen přeložené a spuštěné (na hlavním účtu TDLib pro Notifikátor notifikaci nevydá).

### Jak s notifikacemi zachází TDLib

Notifikace **nespravuje server, ale TDLib v telefonu**. Server posílá zprávy a pushe; co se
ukáže, kdy a kdy zase zmizí, rozhoduje knihovna lokálně a aplikace jen kreslí `UpdateNotificationGroup`.
Notifikace je proto živý objekt, který se může vyměnit, odložit nebo stáhnout — kdo ho vykreslí
doslova, dostane problikávání, dvojí upozornění i notifikace, které zmizí.

- **Tatáž zpráva přijde dvakrát, dvěma cestami.** Nejdřív push (FCM probudí proces, obsah je
  zašifrovaný výtah zprávy), pak — jakmile se TDLib připojí — plnohodnotná zpráva spojením.
  Rozestup bývá desítky až stovky ms. Když spojení ještě žije, přijde jen ta druhá.
- **Z pushe vznikne DOČASNÁ notifikace** (`NotificationTypeNewPushMessage`), protože zprávu
  samotnou TDLib ještě nemá. Jakmile ji má, dočasnou **odebere a přidá novou** (jiné id, typ
  `NewMessage`), navázanou na zprávu, u které jde sledovat přečtení a smazání. Dva updaty ~5 ms
  po sobě; pro systém by to byla nová zpráva.
- **Notifikace se ODKLÁDÁ, místo aby se ukázala a pak stahovala.** Obvykle o 1,5 s
  (`notification_default_delay_ms`): kdo zrovna píše na počítači, přečte si zprávu tam a telefon
  ani nepípne. Když byl účet do 5 min (`online_cloud_timeout_ms`) online na jiném zařízení,
  o 30 s (`notification_cloud_delay_ms`). Hodnoty posílá server. Stav čekání hlásí
  `UpdateHavePendingNotifications`.
- **Stáhnutí existuje taky** — přečtení na jiném zařízení pošle `removedNotificationIds`.
- **Server má vlastní odklad.** Když byl účet nedávno aktivní, push odešle až po ~30 s.
- **Oficiální Android klient TDLib nepoužívá** (vlastní síťová vrstva), notifikaci ukáže rovnou
  z pushe. Srovnávat s ním časování jde, mechanismus ne.

Z toho plyne všechno níž: celý JSON do `processPushNotification`, zobrazování
`NewPushMessage`, čekání na klid ve službě pushe, worker pro 30s odklad, tichá náhrada
a odložené rušení prázdné notifikace.

### Poučení

- **Notifikace nevznikne, když zprávu přečte jiný klient téhož účtu** — a vypadá to jako chyba
  aplikace. Při jiném aktivním sezení TDLib notifikaci odloží (výš) a když se zpráva mezitím
  přečte jinde, skupinu vůbec nepošle. 2026-10-24 tak „nechodily" notifikace od Notifikátora:
  zpráva dorazila (triáž ji zpracovala), ale `UpdateNotificationGroup` nepřišel, a to i s buildem
  z `main`. Účet měl přihlášenou spoustu klientů (emulátory, simulátor, desktop) a některý zprávy
  Notifikátora četl hned; po odhlášení všech sezení notifikace chodily. **Jak to poznat:** log
  „Skupina N (chat …)" z `TdlNotificationRepository` chybí (TDLib nic neposlal, presenter nemá co
  kreslit), „Nevydané notifikace: odložené=true" přejde na `false` bez skupiny a v seznamu chatů
  zpráva nemá odznak nepřečtených. **Na zkoušení notifikací:** jediný aktivní klient účtu, nebo
  si napřed ověřit, že zpráva zůstala nepřečtená.
- **Notifikační API TDLib je ve výchozím stavu VYPNUTÉ.** `notification_group_count_max` je 0,
  což znamená, že `UpdateNotificationGroup` vůbec nevzniká. Musí se zapnout přes `setOption`
  (rozsah 1–25) — viz `enableNotifications()`. Bez toho je celá notifikační vrstva mrtvá
  a **nedá se to poznat**: nepřijde chyba, prostě se nic neděje.
- **TDLib vydává `UpdateNotificationGroup` i bez push služby**, kdykoli proces běží a je připojený.
  Push je jen doprava pro případ, kdy aplikace neběží — zobrazení je v obou případech totéž.
- **Co se zobrazí, rozhoduje TDLib**, ne klient: ztlumené chaty i `showPreview` řeší on. Proto se
  v `TdlNotificationRepository` nic nefiltruje.
- **Konfigurace Firebase v repozitáři NENÍ** (`client/androidApp/google-services.json`,
  `client/wearApp/google-services.json`, `iosApp/iosApp/GoogleService-Info.plist`; všechny tři
  v `.gitignore`). Tajemství v nich nejsou — API klíč Firebase je identifikátor projektu, ne
  heslo, je v každém APK a push bez klíče na my.telegram.org stejně nikdo nepošle —, ale do
  veřejného repa nepatří: fork by s nimi posílal hlášení pádů do našeho projektu. Do zveřejnění
  zdrojáků byly v gitu, aby push fungoval hned po klonu.
  - **Lokálně se kopírují ručně**: Firebase Console → Project settings → Your apps → stáhnout
    `google-services.json` (Android) a `GoogleService-Info.plist` (iOS). Hodinky mají tentýž
    soubor jako telefon (viz `wear-os.md`).
  - **Release workflow ho píše ze secretu `GOOGLE_SERVICES_JSON`** (krok *Write Firebase
    config* v `android-release.yml`, do telefonu i hodinek) a bez secretu release zastaví:
    `google-services` plugin se aplikuje podmíněně, takže by se build bez souboru tiše přeložil
    bez pushe a hlášení pádů. iOS se z CI nevydává, plist secret zatím nemá.
  - **Přechod z verze, kde soubory v gitu byly**: `git pull` commitu, který je z gitu vyřadil,
    je z pracovního stromu SMAŽE (byly sledované). Kdo staví lokálně, vrátí si je z kopie.
- **Push payload je zašifrovaný.** Rozšifrovat ho umí jedině TDLib přes `processPushNotification`;
  služba nic nevykresluje, jen předává.
- **`processPushNotification` chce CELOU datovou část pushe jako JSON**, ne jen pole `p`, a k ní
  `google.sent_time` (a `google.notification.sound`, je-li). S holým `p` TDLib každý push odmítl
  chybou „Failed to parse payload as JSON object" — push tím nefungoval NIKDY, ani u zabité
  aplikace, a v logu to byla jediná stopa.
- **Push se testuje botem, ne druhým účtem.** @BotFather → `/newbot`, botovi poslat `/start`,
  pak `curl https://api.telegram.org/bot<token>/sendMessage -d chat_id=… -d text=…`
  (`chat_id` z `getUpdates`). Zpráva od bota přijde pushem jako od kohokoli jiného. Token patří
  do `local.properties` (`testBotToken`), ne do repozitáře.
- **Doručení pushe trvá různě, klidně 30 s.** Server Telegramu push odkládá, když je účet
  nedávno online — to není chyba aplikace.
- **Proces v pozadí systém ZMRAZÍ, i když ho nikdo nekillnul.** Aplikace odsunutá za jinou
  (oom adj 900, cache) je do ~10 s `isFrozen=true` (`adb shell dumpsys activity processes
  eu.tintera.plume | grep isFrozen`). Zmrazený proces nemá spojení, takže z pozadí chodí
  notifikace JEN pushem — cesta „TDLib je vydá sám, když běží" tam neplatí.
- **`onMessageReceived` proto blokuje, dokud notifikace není na liště** (`awaitDelivered`, strop
  8 s). Služba drží proces rozmrazený jen po dobu té metody; dokud se zpracování jen spustilo
  v korutině, proces zamrzl uprostřed skládání notifikace. „Hotovo" = TDLib nehlásí nevydané
  notifikace (`UpdateHavePendingNotifications`) a presenter zpracoval všechno, co repository
  vydala — počítá se to přes `transform { emit(); … }` za `merge`, kde se `emit` vrací až po
  zpracování odběratelem.
- **Klid musí vydržet souvisle 2 s, první okamžik bez práce nestačí.** Z pushe TDLib vydá
  dočasnou notifikaci hned, o pár set ms později se připojí, dočasnou zruší a skutečnou si
  odloží. Služba skončila přesně v té mezeře a na liště nezůstalo nic.
- **TDLib notifikace ODKLÁDÁ, i o 30 s.** `notification_default_delay_ms` = 1,5 s, a když byl
  účet do `online_cloud_timeout_ms` (5 min) online na jakémkoli zařízení (i v Plume),
  `notification_cloud_delay_ms` = 30 s — přečtení jinde notifikaci zruší. Hodnoty posílá server
  (přečteno `getOption`). Do okna služby pushe se to nevejde, proto se na odloženou notifikaci
  čeká v expedited úloze (`NotificationDeliveryWorker`, WorkManager, strop 60 s); dokud běží,
  proces zmrazený není. Expedited jen od Androidu 12 — starší WorkManager by pro ni chtěl
  foreground službu s vlastní notifikací. **Vyvolat se to dá** otevřením oficiálního Telegramu
  na chvíli (účet je online jinde), pak zmrazit Plume a poslat zprávu botem; když je naopak
  nedávno online Plume, odkládá už server a push dorazí až po ~30 s.
- **Z pushe TDLib vydává `NotificationTypeNewPushMessage`, ne `NewMessage`.** Obsah je
  rozšifrovaný přímo z pushe, protože zprávu samotnou TDLib bez spojení nemá. Dokud se
  zobrazoval jen `NewMessage`, push se zpracoval a notifikace se tiše zahodila — to byl hlavní
  důvod, proč z pozadí „prakticky nechodily". Text skládá `PushMessageContent.previewText()`.
- **Připnutí chodí v pushi jako TENTÝŽ typ obsahu s `isPinned`**, žádný vlastní typ to není:
  „Alice připnula fotku" je `PushMessageContentPhoto(isPinned = true)`. Dokud se příznak
  nečetl, ukázala notifikace připnutou zprávu jako novou, i se starým textem. Teď „Připnuto:
  Fotka"; u obsahu, který popsat neumíme (skrytý), holé „Připnuta zpráva". Příznak nese
  dvacet typů a společného předka nemají, proto výčet v `isPinned()` — **při bumpu TDLib ho
  projít** spolu s typy obsahu (testy `PushPreviewTextTest`).
- **Připnutí bez pushe (`NotificationTypeNewMessage`) říká, co se připnulo**: „Připnuto: „Kupit
  chleba a mléko"" (`detailedNotificationText`, věta `pinServiceText` bez jména). Text připnuté
  zprávy se bere z lokální databáze (`localMessageText`); když tam není, zůstane „Připnuta zpráva".
- **Servisní události z pushe mají větu bez podmětu** (`pushServiceText`, testy
  `PushServiceTextTest`): „Změnil(a) název na „Výlet"", „Přidal(a) Boba", „Přidal(a) tě do
  skupiny", „5 přeposlaných zpráv". Jméno nese řádek notifikace (`MessagingStyle`, „Jana: …"),
  a u těchhle událostí je odesílatel právě ten, kdo je udělal — věta se jménem by ho zdvojila.
  Dřív dostaly všechny „Nová zpráva", i když push nese, co se stalo. Částku opakované platby
  posílá push hotovou („$5"), takže se nepřekládá.
- **Ověřeno na emulátoru Fold**: bot Notifikátor připnul zprávu, aplikace v pozadí ukázala
  v notifikaci „Připnuto: „Kupit chleba a mléko"". Notifikace přišla až po ~30 s: účet byl
  zároveň aktivní jinde a TDLib v tom případě upozornění zdržuje (`notification_cloud_delay_ms`).
  **Servisní typy z pushe ověřené na zařízení NEJSOU** — push chodí jen se zabitým procesem
  a skutečnou změnou ve skupině; jen testy.
- **Náhrada dočasné notifikace skutečnou se zobrazuje POTICHU.** TDLib dočasnou odebere a přidá
  novou k téže zprávě; pro systém je to nová zpráva a telefon upozornil dvakrát. Presenter
  si proto pamatuje nedávno odebrané řádky (minutu) a přidání téže zprávy je tiché. **Porovnává
  se id zprávy, ne text** — push u fotky předřazuje popisku `🖼`, takže texty dočasné
  a skutečné notifikace nesedí a náhrada se nepoznala. **Prázdná notifikace se proto ruší až po 1 s**: odebrání a přidání náhrady chodí
  ~5 ms po sobě a okamžité zrušení smazalo notifikaci dřív, než systém stihl upozornit — s tichou
  náhradou pak telefon neupozornil vůbec. Takhle náhrada stávající notifikaci jen přepíše.
  Upozornění se počítají v event logu, jde to i s vypnutým zvukem:
  `adb logcat -b events | grep notification_alert` (druhé číslo = vibrace, třetí = zvuk).
- **Po DOČASNÉ notifikaci z pushe čeká prázdná notifikace na náhradu, dokud ji TDLib drží
  odloženou** (`ChatNotification.isTemporary`, `NotificationRepository.hasPendingNotifications`,
  strop 45 s). Dočasnou notifikaci TDLib odebere hned, jak zprávu dostane, ale skutečnou
  (`NotificationTypeNewMessage`, `can_be_delayed`) pošle až po odkladu — když je účet online
  jinde, nebo tam byl do 5 min, až o 30 s (`get_notification_delay_ms` v `NotificationManager.cpp`;
  dočasná z pushe se neodkládá nikdy). S pevnou sekundou karta naskočila, do sekundy zmizela
  i s ikonkou a za půl minuty se notifikace vrátila bez karty a bez zvuku (tichá náhrada výš).
  Hlášeno 17. 12. 2026 z Pixel Foldu při běžícím emulátoru a minimalizovaném desktopu. Přečte-li
  se zpráva během odkladu jinde, TDLib odloženou zahodí, příznak nevydaných spadne a notifikace
  zmizí — jen později. Řádek, který není z pushe (přečtení skutečné notifikace jinde), se ruší
  po sekundě dál.
  **Příznak nevydaných je za celý účet**: drží-li TDLib odložené jiného chatu, nespadne. Po
  stropu se proto notifikace neruší naslepo, ale podle stavu zprávy (`NotificationRepository.isUnread`,
  jen lokální databáze: `lastReadInboxMessageId` a `getMessageLocally`): přečtená nebo smazaná
  (i nezjistitelná) se zruší, nepřečtená zůstane, okno tiché náhrady se jí prodlouží a kontroluje
  se znovu po dalším stropu. Úplně stálá (do přečtení, bez ohledu na TDLib) být nemá: pro
  dočasnou notifikaci po zahození odložené TDLib žádné „přečteno" nepošle, takže by to byla
  vlastní kopie jeho pravidel a každá díra v ní by nechala viset notifikaci navždy (smazaná
  zpráva, zpráva, kterou TDLib záměrně neukáže). **Ověřeno jen testy** (`NotificationThreadsTest`); na telefonu se to vyvolá
  účtem online jinde (emulátor s Plume v popředí bez otevřené konverzace), zmrazeným Plume
  a zprávou od bota.
- **Fotka ze zprávy se v notifikaci ukazuje** (`MessagingStyle.Message.setData`), varianta do
  800 px, stahuje se se stropem 3 s. Ne při vypnutém náhledu, u spoileru, tajné ani mizející
  fotky. Z pushe se většinou stáhnout nestihne (bez spojení) — obrázek pak přinese skutečná
  notifikace, která dočasnou potichu nahradí.
- **Notifikaci kreslí jiný proces, cesta k souboru mu nestačí.** Obrázek jde přes `FileProvider`
  (`${applicationId}.notificationimages`, `res/xml/notification_images.xml`) jako zmenšená kopie
  v `cache/notification_images`, ne soubor TDLib — provider tak nevydává adresář TDLib a kopie
  nezmizí s úklidem TDLib. System UI dostane čtení automaticky od `NotificationManager`;
  **čtečky notifikací ne** — Wear companion hlásil `Permission Denial` a hodinky obrázek
  vynechaly, proto `grantUriPermission` všem `getEnabledListenerPackages`.
- **Popisek fotky je samostatný řádek pod obrázkem.** U řádku s obrázkem Android text nezobrazí,
  takže bez toho se popisek z notifikace ztratil. Sbalená notifikace pak ukazuje popisek
  a obrázek jako náhled vpravo.
- **Profilovka v notifikaci má strop 2 s.** Stahování z pozadí čeká na spojení; notifikace bez
  fotky je lepší než notifikace, která nestihne okno pushe.
- **Snížená priorita pushe se loguje** (`priority != originalPriority`). FCM ji snižuje aplikacím,
  které po vysoké prioritě neukazují notifikaci; v dozu pak push čeká na údržbové okno.
- **Obecná záchranná notifikace („Nová zpráva") při neúspěchu NENÍ dobrý nápad.** Telegram
  pushem posílá i to, co se zobrazit nemá (přečtení jinde, smazání zprávy) a obsah je zašifrovaný,
  takže klient bez TDLib nepozná, který push je který.
- **Presenter se startuje v `startKoin`, ne definicí v modulu.** `single { get<NotificationPresenter>()… }`
  si odvodí vlastní typ a resolvuje sám sebe → `StackOverflowError`.
- **Presenter na Androidu drží stav, vzhled je v pomocných třídách** (`core/notifications`
  v `androidMain`). `NotificationPresenter.android.kt` skládá řádky rozepsaných konverzací, ruší,
  odhrnuje a uklízí, všechno na jednom dispečeru; `ConversationNotifications` z nich staví a vydává
  notifikaci chatu (`MessagingStyle`, zkratka, bublina, zamčený chat), `CallNotifications`
  notifikaci příchozího hovoru a její úklid po odpovědi, `ChatNotificationActions` akce a
  `NotificationImages` profilovky a kopie fotek. Pomocné třídy stav nemají (kromě mezipaměti
  profilovek), volá je presenter ze svého dispečeru.
- **Od Androidu 13 je `POST_NOTIFICATIONS` běhové oprávnění.** Bez něj `notify` tiše nic neudělá,
  takže se kontroluje před každým zobrazením.
- **Nejdřív vlastní vysvětlení, teprve pak systémový dialog.** Android dá na systémový dialog jen
  dva pokusy a pak ho zablokuje natrvalo; vlastní obrazovka (`NotificationPermissionPrompt`) žádný
  pokus nespotřebuje. Ptá se až v přihlášené části — nad přihlášením uživatel netuší, co appka dělá.
- **Musí existovat cesta zpět.** Po zablokování dialogu jde oprávnění zapnout jen v systému, takže
  Nastavení mají řádek, který ho otevře (`openSystemSettings`). Stav se čte znovu přes
  `LifecycleResumeEffect`, jinak by po návratu zůstala viset stará hodnota.
- **Na vynulování příznaku „už jsme se ptali" nepoužívej `pm clear`** — smaže i TDLib databázi
  a odhlásí účet. Stačí:
  `adb shell run-as eu.tintera.plume rm /data/data/eu.tintera.plume/shared_prefs/notification_permission.xml`
- **TDLib se startuje v `startKoin`, ne v `AuthViewModel`.** Když push probudí mrtvý proces, žádné
  UI se neskládá — poběží jen `Application.onCreate` a `FirebaseMessagingService`. Kdyby
  `setTdlibParameters` viselo na vzniku ViewModelu, zůstal by TDLib ve `WaitTdlibParameters`
  a `processPushNotification` by nemělo co rozšifrovat: push by dorazil a tiše nic neudělal.
- **Telegram chce service account JSON (FCM v1)**, ne legacy server key — ověřeno nahráním na
  my.telegram.org. Dokumentace na core.telegram.org pořád mluví o „application key (GCM)", což je
  zastaralé; legacy endpoint Google vypnul v červnu 2024.
- **U `Task` z Play služeb se `result` čte až po `isSuccessful`** (`PushRegistrar.currentToken`).
  `Task.getResult()` u neúspěšného tasku nevrací `null`, ale vyhodí `RuntimeExecutionException`;
  `task.result?.takeIf { task.isSuccessful }` proto padalo dřív, než se k podmínce dostalo.
  Listener běží na hlavním vlákně, takže `SERVICE_NOT_AVAILABLE` (Play služby bez sítě nebo
  nestíhající na přetíženém stroji) shodilo celý proces hned po přihlášení — reprodukováno
  2026-12-03 na emulátoru `Plume_Vyprsela`. Neúspěch je běžný stav: zaloguje se
  `task.exception` a registrace se zkusí při dalším startu.
- **Jeden chat = JEDNA notifikace, se zprávami jako řádky v `MessagingStyle`.** `setGroup` udělá
  z notifikací hromádku, kterou musí uživatel rozbalit — pořád jsou to dvě oznámení, ne jedno.
  Tudy vede i Android: u chatů je `MessagingStyle` očekávaný vzor.
- **Id systémové notifikace je `notificationGroupId`, ne `notificationId`.** Ten je od TDLib jeden
  na chat, takže nová zpráva stávající notifikaci PŘEPÍŠE. `notificationId` se drží u jednotlivých
  řádků, protože podle nich TDLib ruší (`removedNotificationIds`); bez nich by se po přečtení jedné
  zprávy musela zahodit celá notifikace.
- **Po restartu procesu se řádky přebírají z lišty** (`extractMessagingStyleFromNotification`).
  Není to okrajový případ: push probouzí MRTVÝ proces, takže bez toho by třetí zpráva nahradila
  notifikaci se dvěma předchozími. Převzaté řádky nemají `notificationId` — TDLib ho do notifikace
  nepředává — takže se jednotlivě zrušit nedají a odejdou až s celou notifikací.
  **Odesílatel se převezme jen ze SKUPINOVÉ notifikace** (`isGroupConversation`). V soukromém
  chatu nese osoba řádku název chatu (`setName(line.sender ?: conversation.title)`), a dokud se
  brala jako odesílatel, z převzatých řádků vyšla „skupina": systém pak psal „Pixel 5: Zmeškaný
  hovor" pod nadpisem „Pixel 5: Pixel 5". Projevilo se to jen po probuzení pushem nad notifikací,
  která v liště zůstala — tedy přesně v případě, kvůli kterému převzetí existuje. Zjištěno a
  ověřeno se dvěma účty na dvou telefonech (12. 10. 2026): zabitý proces (`am kill`), v liště
  „Mizející fotka", nová zpráva → dva řádky, `isGroupConversation=false`, nadpis „Pixel 5".
- **Profilovka se do notifikace předává jako CESTA, ne `fileId`.** Notifikace se skládá naráz
  a ikonu na ni nejde doplnit dodatečně, takže se soubor musí vyřídit dřív, než se hodnota dostane
  do `ChatNotification`. V repository se proto stahuje `synchronous = true` — vědomě naopak než
  u obrázků v UI, kde je asynchronní stahování žádoucí, aby bylo co ukázat mezitím. Profilovka má
  pár kilobajtů a většinou už na disku je, protože ji kreslí seznam chatů.
- **Ve skupině patří k řádku profilovka ODESÍLATELE**, ne fotka skupiny; fotka chatu je záloha pro
  kanály a boty, kde odesílatel vlastní profilovku nemá. Jméno i fotka se berou z jednoho dotazu
  na uživatele.
- **Velký kruh v notifikaci bere Android ze ZKRATKY, ne ze `setLargeIcon`.** U `MessagingStyle`
  se `setLargeIcon` ignoruje: bez `ShortcutInfo` + `setShortcutId` notifikaci nepovažuje za
  konverzaci a do kruhu dosadí ikonu aplikace. Takhle vznikly dvě ikony naráz — panáček nahoře
  a profilovka u řádku. Zkratka MUSÍ být dlouhověká (`setLongLived`), jinak ji systém po čase
  zahodí a kruh se vrátí k ikoně aplikace; její intent musí mít nastavenou akci, jinak
  `pushDynamicShortcut` vyhodí výjimku. Vedlejší efekt je nabídka po podržení ikony aplikace —
  to je záměr, přesně tak to dělá Telegram i Messages.
- **Profilovka u řádku patří jen do skupiny.** V soukromém chatu je to tatáž fotka, kterou nese
  ikona konverzace, takže by v notifikaci byla dvakrát nad sebou.
- **Velká ikona notifikace je fotka CHATU, ne odesílatele.** Je to ten kruh vlevo; bez něj tam
  Android dá ikonu aplikace, takže u všech chatů svítí totéž a nepoznají se od sebe. U řádku
  naopak patří profilovka toho, kdo psal — ve skupině to jsou dvě různé fotky.
- **`IconCompat.createWithAdaptiveBitmap`** kvůli kulatému ořezu — Android profilovky v notifikacích
  kreslí v kruhu a čtvercová fotka by z řady vyčnívala. Dekódované ikony se cachují podle cesty,
  protože se notifikace překresluje při každé nové zprávě.
- **Skupina se pozná podle jména odesílatele.** TDLib ho vyplňuje jen tam, kde není totožné
  s chatem. V soukromém chatu se proto název chatu nedává do hlavičky konverzace — byl by to
  tentýž řetězec jako jméno u každého řádku.
- **Neznámá skupina při rušení = notifikace z minulého běhu procesu.** Řádky nemáme s čím spárovat,
  takže jde pryč celá; TDLib stejně ruší po přečtení celý chat naráz.
- **Proklik do chatu jde přes `ChatOpenRequests`, a je to STAV, ne událost.** V okamžiku ťuknutí
  nemusí být komu doručit: proces mohl být mrtvý a UI se teprve skládá, nebo aplikace visí na
  přihlášení a `AppShell` vůbec neexistuje. Událost by se v obou případech zahodila a notifikace
  by otevřela jen seznam. Požadavek si proto počká, než ho má kdo vyřídit.
- **Z launcher intentu se bere JEN komponenta.** Hotový `getLaunchIntentForPackage` nese
  `ACTION_MAIN` + `CATEGORY_LAUNCHER` a systém ho vyhodnotí jako „spuštění z plochy": běžící úlohu
  vytáhne dopředu s PŮVODNÍM intentem a `onNewIntent` s chatId nikdy nedorazí.
- **Request code PendingIntentu musí být jedinečný, a bere se `notificationId`.** PendingIntenty
  se porovnávají podle request code a `filterEquals` — extras do rovnosti NEVSTUPUJÍ, takže se
  společným kódem by všechny notifikace otevřely ten chat, který se zaregistroval první.
  `chatId.hashCode()` by nestačil: Long se do Intu nevejde bez ztráty a kolize dvou chatů by
  tiše otevřela ten cizí.
- **`MainActivity` je `singleTask` a v `onNewIntent` volá `setIntent`.** Bez toho by se
  activity skládala znovu a ztratila stav obrazovek; bez `setIntent` by `getIntent()` dál vracelo
  ten intent, kterým se activity zakládala. (Dřív `singleTop` — ten ale nestačí na sdílení, viz
  „Sdílení do aplikace".)
- **Extra se po vyřízení z intentu maže.** Po otočení displeje se `onCreate` spustí znovu nad týmž
  intentem a chat by se otevřel podruhé, i kdyby se uživatel mezitím proklikal jinam.
- **`MessagingStyle` sám nestačí, notifikace potřebuje i kategorii a ticker.** Bez
  `CATEGORY_MESSAGE` na ni nedosáhne výjimka „zprávy" v režimu Nerušit a aplikace, které
  notifikace třídí (Light Flow, hodinky), ji nemusí poznat jako zprávu. Titulek a text si systém
  z `MessagingStyle` doplní sám, ticker ne — a starší čtenáři notifikací berou text odsud.
  Porovnání s oficiálním klientem: `adb shell dumpsys notification --noredact`.
- **Ikona notifikace je pírko** (`ic_notification`), vygenerované `play/tools/icon.py` jako
  ikona aplikace. Leží v `:client:shared` (`androidMain/res`, třída `eu.tintera.plume.client.R`),
  ne v `androidApp` — kód notifikací je v knihovně a na prostředky aplikace nedosáhne. Osten
  je silnější než u ikony aplikace: při 24 dp by původní šířka s vlajkou splynula.
- **Odznak v rohu avataru konverzační notifikace je IKONA APLIKACE, ne malá ikona**, a System
  UI si ji drží v paměti. Po změně ikony tam zůstala ta stará i po přeinstalování a se změněným
  `versionCode`; `am force-stop com.android.systemui` System UI nerestartuje (ověřit `ps`).
  Pomohl až restart emulátoru.
- **`adb shell am force-stop` znemožní doručení FCM.** Aplikace se dostane do „stopped state"
  a zprávy jí systém nedoručí, dokud ji uživatel ručně nespustí. Push se tak testovat nedá —
  aplikaci je potřeba jen odswipovat z přehledu úloh.
- **Běžící emulátor stahuje notifikace z telefonu.** Je to plnohodnotné druhé přihlášené
  zařízení: s otevřenou konverzací hlásí zprávy jako přečtené (`viewMessages(forceRead = true)`
  podle viditelných položek) a TDLib v telefonu notifikaci vzápětí stáhne
  (`removedNotificationIds`) — na liště blikne a zmizí. Vypadá to jako chyba notifikací, a není.
- **Emulátor NEVÍ, že se na něj nedíváš.** Ztrátu fokusu hostitelského okna nepředává: změřeno
  na emulátoru vloženém v Android Studiu, s frontmost aplikací na Macu mimo něj (Android Studio,
  Finder i jiná) hlásí `dumpsys window` pokaždé `mCurrentFocus=eu.tintera.plume/MainActivity`
  a Plume zůstává `ResumedActivity`. Podmínka na `isWindowFocused` u hlášení přečtení by tenhle
  případ tedy NEVYŘEŠILA. Zabere až zhasnutý displej (`adb shell input keyevent 26` →
  `mCurrentFocus=null`, `visibleRequested=false`); na skutečném telefonu to zhasne samo, proto
  je to past jen emulátorová. Před testováním notifikací na telefonu tedy emulátor zhasnout,
  odejít v něm z konverzace, nebo ho odhlásit.

### Ohlášení příchozího hovoru

Hovory Plume přijmout neumí (viz `docs/roadmap.md`, „Hovory"), ale příchozí hovor ohlásí
notifikací: kdo volá, s videem nebo bez, „Přijmout jde zatím jen v oficiální aplikaci Telegramu"
a akce „Odmítnout" (`NotificationUpdate.Call`, `IncomingCall`, `showCall`). Dřív hovor propadl
bez stopy a kdo měl jen Plume, dozvěděl se o něm až ze zmeškaného hovoru.

- **Jde přes notifikace TDLib, ne přes vlastní odběr `updateCall`.** TDLib k příchozímu hovoru
  vydá `NotificationTypeNewCall` ve skupině `NotificationGroupTypeCalls` a sám ji zruší, když
  hovor skončí (přijatý jinde, odmítnutý, zmeškaný) — `Removed` téže skupiny, kterou presenter
  zruší celou, protože ji v paměti nemá. Z pushe by to mělo jít toutéž cestou jako zprávy
  (ověřené NENÍ). `updateCall` se odebírá jen kvůli videu (notifikace nese jen id hovoru).
- **Vlastní notifikace v kanálu `calls`, ne řádek konverzace** — „Odpovědět" ani „Přečteno"
  k hovoru nepatří. Kanál zvlášť, aby si ho šlo vypnout samotný.
- **Když Plume hovory umí (Android s ntgcalls), je to `CallStyle` s Přijmout / Odmítnout**
  a celoobrazovkovou výzvou — viz `docs/poznatky/hovory.md`, „Obálka na Androidu". Odstavce
  níž platí pro platformy, kde přijmout nejde.
- **`CallStyle` ne.** Od Androidu 12 chce službu v popředí, nebo celoobrazovkový intent, a
  přijmout hovor stejně nejde. Kategorie je `CALL`, notifikace `ongoing` (dokud zvoní, nemá jít
  smáznout omylem) a po 90 s zmizí i sama (`setTimeoutAfter`), kdyby se zrušení ztratilo.
- **Odmítnutí je `discardCall`** (`NotificationActions.declineCall`), notifikaci pak stáhne
  TDLib. Volající pozná hned, že hovor nikdo nepřijme.
- **Ověřit to jde jen sondou**: bot volat neumí a na vlastní účet zavolat nejde. Sonda v
  `groupUpdate` vyrobí z notifikace zprávy `#hovor` od testovacího bota `NotificationUpdate.Call`
  se stejnou skupinou — přečtení zprávy pak ověří i rušení. Necommituje se. **Pozor:** aplikace
  na pozadí na emulátoru notifikaci nedostala (zmrazený proces, push nepřišel); ověřovat
  s aplikací v popředí v jiném chatu (Uložené zprávy). Ověřeno: vzhled, „Odmítnout" dojde
  k `discardCall`, přečtení notifikaci stáhne. **Skutečný hovor ověřený na dvou telefonech**
  (12. 10. 2026, z oficiálního Telegramu na Pixelu 5 na Plume na Pixelu 7 Pro): notifikace
  „Pixel 5 · Volá ti" v kanálu `calls` s „Odmítnout"; odmítnutí z Plume volající uvidí jako
  „Line busy". **Z pushe taky**: proces Plume zabitý (`am kill`, ne `force-stop` — zastavená
  aplikace push nedostane), notifikace hovoru do 2 s; když volající zavěsí, TDLib ji stáhne
  a přijde zpráva „Zmeškaný hovor". Oficiální Telegram na témže účtu zvoní vedle — to je
  v pořádku, hovor přijmout umí jen on.

#### Celoobrazovková výzva hovoru (Android 14+)

**Plume z Play na Foldu (Android 17) zamčený telefon při hovoru nerozsvítil, jen zvonil.**
Notifikace hovoru měla `FSI_REQUESTED_BUT_DENIED`, `appops get eu.tintera.plume
USE_FULL_SCREEN_INTENT` hlásilo `deny`. Od Androidu 14 dává Play `USE_FULL_SCREEN_INTENT` jen
aplikacím deklarovaným v Play Console jako hovory nebo budíky (Obsah aplikace → deklarace
celoobrazovkových notifikací — dělá uživatel); bez ní, nebo když to uživatel vypne, systém
místo výzvy ukáže jen plovoucí notifikaci a se zhasnutou obrazovkou nic.

- **Stav vidí aplikace** (`NotificationPermission.fullScreenCallsAllowed`:
  `NotificationManager.canUseFullScreenIntent`, `null` pod Androidem 14 a mimo Android)
  a **vede do nastavení** (`openFullScreenCallSettings`:
  `Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT` s `package:` URI, když chybí, nastavení
  notifikací aplikace).
- **Nastavení → Notifikace** má pod povolením řádek „Příchozí hovory přes celou obrazovku"
  (jen kde jsou hovory), nepovolený stav v chybové barvě; obnovuje se po návratu ze systému
  (`refresh` na resume).
- **Jednou se zeptá sama** (`NotificationPermissionPrompt`, `ConfirmDialog`): až jsou notifikace
  povolené, hovory jdou a výzva ne. Kdo do Nastavení nezajde — typicky uživatel z Play —, by
  se to jinak nedozvěděl. Odpověď se pamatuje (`asked_full_screen`), dál jen Nastavení.
- **Deník hovorů zapíše zvonění bez výzvy** („Ringing notification WITHOUT full-screen intent").
- **Simulace na debug buildu**: `adb shell appops set eu.tintera.plume USE_FULL_SCREEN_INTENT
  deny`; vrátit `… default` a `appops set --uid … default` (přepínač v systému mění režim uid,
  `appops set` bez `--uid` režim balíčku). Ověřeno na Pixelu 5 (Android 14, anglicky): dotaz po
  startu, „Otevřít nastavení" otevře systémovou obrazovku „Full screen notifications" pro Plume,
  řádek ukáže nepovoleno, po zapnutí v systému a návratu povoleno; dotaz se znovu neukáže.
  Česky a na Androidu 17 neověřené, build z Play taky ne.

#### Upozornění na zablokovaná data na pozadí

S vypnutými „Daty na pozadí" (nebo spořičem dat bez výjimky) hovor na mobilních datech nezazvoní
nikdy — viz odstavec o Foldu v „Push hovoru" níž. Plume to proto hlásí sám
(`BackgroundDataWarning`, androidMain).

- **Stav veřejné API neřekne** (`REJECT_METERED_BACKGROUND` je ve skrytém `NetworkPolicyManager`;
  `restrictBackgroundStatus` je jen spořič dat). Prozradí ho **každý push v pozadí**: na měřené
  síti hlásí `activeNetworkInfo.detailedState` `BLOCKED`. V popředí (i se službou v popředí) síť
  jde vždycky, tam se nic nezjišťuje; neměřená síť (Wi-Fi) taky ne.
- **`BLOCKED` ale neříká PROČ.** Na měřené síti ho systém hlásí z kteréhokoli důvodu blokování —
  Doze, App Standby, spořič baterie, omezená baterie, od Androidu 15 i síť v pozadí
  (`APP_BACKGROUND`) — a dokud se to bralo jako „vypnutá data", upozornění vyskakovalo s oběma
  přepínači zapnutými (listopad 2026). Ostatní důvody ruší dočasná výjimka z pushe s vysokou
  prioritou, jenže jen když ji push dostal a když se už propsala do síťových pravidel. Proto
  (`backgroundDataVerdict` v commonMain, testy `BackgroundDataVerdictTest`):
  - spořič dat bez výjimky (`RESTRICT_BACKGROUND_STATUS_ENABLED`) API řekne přímo a stačí;
  - jinak se `BLOCKED` počítá jen u pushe s vysokou prioritou (snížený výjimku nedostane), bez
    spořiče baterie, bez omezené baterie a mimo skupinu App Standby „omezená"; jinak „nejde
    poznat" a nic se nezapíše ani neukáže;
  - zablokovaná síť se **ověří znovu po 2 s** (výjimka se propisuje asynchronně a rozmrazený
    proces se na síť může podívat dřív). Kontrola proto běží vedle zpracování pushe, ne před ním;
  - deník hovorů u záznamu nese stav telefonu (`idle`, spořiče, síť), log (`Push`) i nejasné
    případy.
  Který důvod to u uživatele tehdy byl, se nezjistilo (telefon nebyl připojený a deník stav
  neukládal).
- **Ukáže se notifikace** v kanálu Hovory („Hovory na mobilních datech nezazvoní"), nejvýš jednou
  za týden, a **řádek v Nastavení → Notifikace** v chybové barvě. Obojí otevře
  `Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS` (`AppDataUsageActivity`:
  „Data na pozadí" a „Neomezený přístup k mobilním datům"). Zapíše se i do deníku hovorů.
- **Push, který na měřené síti projde, stav zruší** a staré upozornění z lišty stáhne. Ťuknutí na
  řádek ho schová hned (uživatel jde stav měnit), ověří ho další push.
- **Ověřeno na Pixelu 5** (Android 14) na hotspotu Foldu (měřená síť) s
  `adb shell cmd netpolicy add restrict-background-blacklist <uid>` (tentýž stav jako na Foldu:
  `blocked=METERED_USER_RESTRICTED`): zpráva z Pixelu 7 Pro → záznam v deníku a notifikace; po
  `… remove restrict-background-blacklist <uid>` další zpráva stav zrušila a notifikaci stáhla.
  Řádek v Nastavení česky a jeho cíl ověřené na Pixelu 7 Pro (Android 17), ťuknutí na notifikaci
  na Pixelu 5 (otevře „Využití dat" Plume s „Background data"). Pozor při ověřování: upozornění
  je ve skupině notifikací Plume a v liště hned pod zprávou — ťuknutí o kus vedle otevře zprávu.

#### Push hovoru: TDLib ho odmítne a hovor přijde až od serveru

**Na spící aplikaci hovor nezazvonil vůbec.** `processPushNotification` push hovoru vždycky
odmítne s „Phone call notification is not supported" (hláška přímo v knihovně, `strings`;
dokumentace: chyba 406 = push vyžaduje spojení se serverem). Služba pushe to brala jako chybu
a hned skončila — na nic nečekala a nespustila ani úlohu na odložené notifikace. Systém pak
proces za pár vteřin zase zmrazil (`freezing <pid> eu.tintera.plume` v logu ActivityManageru)
a TDLib se ke hovoru nedostal. Zachyceno na Foldu (Android 17, mobilní data): push v 17:40:18,
hovor v Plume až v 17:40:42, když uživatel aplikaci otevřel; dva hovory od kamaráda propadly
úplně (systém o jednom vůbec nevěděl, druhý dostal až 0,2 s po jeho konci). Ověření „ze
zabitého procesu" výš to nezachytilo: studený start na Wi-Fi se k serveru stihl připojit dřív,
než systém proces zmrazil.

- **Push hovoru je `PushKind.Call`, ne chyba** (`TdlNotificationRepository.processPush`).
  Služba po něm znovu otevře spojení (`ConnectionController.reconnect` — totéž
  `setNetworkType` jako návrat do popředí; po rozmrazení by TDLib čekal na timeout mrtvých
  soketů déle, než hovor zvoní) a čeká na `UpdateCall` (`awaitIncomingCall`). Jakmile hovor
  zvoní, drží proces naživu Telecom (`GAINED_FGS_DELEGATION`, služba `VOIP` v popředí).
  Nestihne-li se to do 8 s, čeká se v `NotificationDeliveryWorker` s vlastním jménem úlohy —
  push obyčejné zprávy hned po něm by čekání na hovor jinak zrušil.
- **Vypnutá „Data na pozadí" u Plume hovor na mobilních datech zabije úplně** (Fold,
  20. 10. 2026: dva zmeškané hovory, push došel, „Call not known yet, reconnecting" a minutu nic).
  `dumpsys netpolicy` ukázal `UID=… policy=1 (REJECT_METERED_BACKGROUND)` a `blocked_state=
  {blocked=APP_BACKGROUND|METERED_USER_RESTRICTED}`: systém aplikaci v pozadí na měřené síti
  síť zavře a dočasná výjimka z vysoké priority FCM to nepřebije (platí na Doze a standby, ne na
  uživatelské omezení). Push přijde přes Play služby, TDLib se ale k serveru nedostane. Na Wi-Fi
  se to neprojeví. Oficiální Telegram měl na témže telefonu `ALLOW_METERED_BACKGROUND`. Deník
  proto u pushe hovoru zapisuje stav (`idle`, `battery saver`, `data saver`, `background
  restricted`, síť a `BLOCKED`) a minutu po něm stav spojení TDLib.
- **Běžící aplikace má hovor dřív než push** (spojením) — pak se spojení neotevírá znovu
  a nečeká se.
- **Push chodí i po skončeném hovoru** (nejspíš ohlášení zmeškaného, rozlišit to bez
  rozšifrování nejde): spojení se otevře zbytečně a úloha minutu čeká na hovor, který nepřijde.
  Stojí to jen trochu baterie; odlišit by to šlo jen podle času od posledního hovoru, a to by
  zahodilo rychlé zavolání zpátky.
- **Push sám chodí se zpožděním 2–10 s** od vytočení (Pixel 5 na Wi-Fi, zhasnutý) — mimo
  Plume. Krátké prozvonění tak propadne vždycky.
- **Ověřeno na Pixelu 5** (debug, Plume zmrazený: `dumpsys activity processes` →
  `isFrozen=true`, napřed Domů a pak zhasnout — se zhasnutou obrazovkou nad Plume zůstane
  proces `top-sleeping` a zmrazit se nedá): hovor z Foldu, push rozmrazil proces, „Push
  hovoru, obnovuji spojení", hovor v Telecomu (`RINGING`) za 0,3–0,4 s po pushi. Build z Play
  na Foldu ověřený není (debug se přes něj nenainstaluje).

### Pruh videochatu

Probíhající nebo naplánovaný videochat skupiny (v kanálu živé vysílání) má nad konverzací pruh
(`VideoChatBar`, `ChatRepository.videoChat`, `VideoChatInfo`): „Probíhá videochat · název ·
12 účastníků", „Videochat začne zítra 18:00". Ťuknutí otevře videochat na poslech
(`docs/poznatky/hovory.md`, „Videochat na poslech"); naplánovaný ještě nezačal a na iOS
a desktopu přenos chybí — tam ťuknutí řekne větou proč ne.

- **Chat říká ŽE, hovor KOLIK.** `Chat.videoChat.groupCallId` (živě `UpdateChatVideoChat`,
  nula = žádný) přepíná odběr hovoru (`flatMapLatest`); počet účastníků, název a naplánovaný
  začátek nese `GroupCall` (`getGroupCall`, živě `UpdateGroupCall`).
- **Pruh naskočí hned, i bez načteného hovoru** (počet pak chybí) — `getGroupCall` jde na server
  a pruh, který by se objevil až po něm, by pod hlavičkou poskočil. Skončený hovor
  (`isActive = false` a nic naplánovaného) pruh schová, i kdyby update chatu ještě nedorazil.
- **Tvar a sklo jako pruh připnutých**, mezi pruhem proti spamu a připnutými; měří se s nimi,
  seznam se odsazuje o výšku všech. Odznak je kamera v TERCIÁRNÍM kruhu (terciární role nese
  v aplikaci „živé" věci), takže se od špendlíku připnutých liší i barvou. Ve vlákně komentářů
  pruh není — videochat patří diskusní skupině.
- **Ověřuje se ve vlastní testovací skupině sondou**: bot videochat založit neumí. Sonda v
  `videoChat` (necommituje se) zavolala `createVideoChat` se začátkem za den, po 20 s
  `startScheduledVideoChat` a po dalších 25 s `endGroupCall`. Ověřeno na emulátoru: naplánovaný
  pruh, přechod na probíhající živě (s počtem), zmizení po ukončení, hláška po ťuknutí. Ve
  skupině po tom zůstanou tři servisní zprávy. **Kanál s živým vysíláním a hovor s účastníky
  ověřené NEJSOU.**

### Kanály a nastavení notifikací

Kanály jsou čtyři (`NotificationChannelKind`, čistá funkce `notificationChannelFor`, testy
`NotificationChannelTest`): Soukromé chaty, Skupiny, Kanály — jedna k jedné s rozsahy nastavení
TDLib — a Zmínky a odpovědi. Sekce Notifikace v Nastavení (`NotificationSettings`,
`NotificationSettingsRepository`) drží u každého rozsahu volby TDLib a odkaz „Zvuk a vibrace" do
JEHO kanálu (`ACTION_CHANNEL_NOTIFICATION_SETTINGS`).

- **TDLib o kanálech neví nic**, rozhoduje jen, jestli se notifikace ukáže. Kanál vybírá aplikace
  podle druhu chatu z `notificationSettingsChatId` — tedy chatu, podle jehož nastavení se TDLib
  řídila —, zmínky podle `NotificationGroupTypeMentions`. Zmínky mají přednost: ve ztišené skupině
  jsou to jediné, co má zvonit.
- **Zmínky a běžné zprávy téhož chatu jsou v TDLib dvě skupiny notifikací**, tedy dvě systémové
  notifikace s různým `groupId`. Kanál proto patří konverzaci presenteru, ne chatu.
- **Kanál je po založení uživatelův.** `createNotificationChannel` u existujícího id přepíše jen
  název a popis — proto se volá při každém startu (překlad po změně jazyka) a nic tím nerozbije.
  **Id kanálu se nesmí měnit** (`channelId`): nové id je pro systém nový kanál a nastavení
  starého zůstane u něj. Zvuk z Telegramu proto výchozí kanál nemění — dostává kanál vlastní,
  viz „Zvuky z Telegramu".
- **Kanály telegramových kanálů mají `IMPORTANCE_DEFAULT`**, ostatní `HIGH` — příspěvků chodí
  hodně a málokdy se na ně reaguje hned. Rozhoduje se jen při založení.
- **Starý kanál `messages` se maže** (`deleteNotificationChannel`), jinak by v systému visel
  prázdný. Co si u něj uživatel nastavil, se nepřenese — kanál přenést nejde.
- **Rozsah se zapisuje celým objektem** (`setScopeNotificationSettings`), stejně jako ztlumení
  chatu: zvuk a stories se přenesou z aktuálního stavu, jinak by se přepsalo nastavení z jiného
  klienta. Hodnoty jsou živé přes `UpdateScopeNotificationSettings` (odběr před prvním čtením),
  takže přepínač čeká na potvrzení z TDLib — přijde lokálně hned.
- **„Upozornění vypnutá" = `muteFor` > 0**, zapnutá = 0. Dočasně ztlumený rozsah se tedy ukáže
  jako vypnutý; vypnutí zapisuje `Int.MAX_VALUE` jako ztlumení chatu navždy.
- **Náhled se bez upozornění nedá přepnout, zmínky a připnuté ano.** Zmínky projdou i ztlumeným
  chatem — přesně proto existují. Přepínač zmínek je jen u skupin: v soukromém chatu je každá
  zpráva „pro mě", v kanálu píše jen kanál.
- **Výjimky** (`getChatNotificationSettingsExceptions`, `compareSound = false`) jsou jediné místo,
  kde je vidět, co kde je ztlumené. „Obnovit" zapne všechna `useDefault*` a seznam se čte znovu —
  co zbylo, ví jen server. Chat s vlastní volbou jinou než ztlumení je „Vlastní nastavení".
- **„Kontakt se připojil" je volba s ZÁPORNÝM názvem** (`disable_contact_registered_notifications`);
  nenastavená přijde jako `OptionValueEmpty`, tedy „upozorňovat".
- **Oprávnění k notifikacím je v sekci Notifikace, ne v Obecných** — bez něj ostatní volby nic
  nezmění, proto nahoře.
- **Upozornění jednoho chatu jsou v profilu**: řádek „Upozornění" v bloku Informace se stavem
  („Ztlumeno do 14:30 · výchozí nastavení") otevře sheet s dobou ztlumení, náhledem, připnutými,
  zmínkami (jen skupina), zvukem konverzace a obnovením (`ChatNotificationSheet`). Dlaždice
  Ztlumit nad ním zůstává rychlým přepínačem. Hodnoty jsou ÚČINNÉ (`chatSettings`): kde chat jede
  podle rozsahu, ukazuje se hodnota rozsahu — a proto se čte znovu i na změnu rozsahu. Změna
  jedné volby zapíše `useDefault… = false` jen u ní, zbytek se přenese.
  - **Sheet má tři bloky zaoblených řádků** (`GroupedColumn`, říjen 2026): ztlumení s ikonami
    (akce, sheet zavřou), volby (přepínače, zvuk, systémový kanál) a návrat k výchozímu, který
    je vidět jen u změněného chatu. Dřív holé řádky s dělicí čárou — jediný sheet profilu, který
    vypadal jako M2 seznam. Řádky jsou průhledné `ListItem`y, tvar i odezvu na stisk dává sloupec.
- **`muteFor` je ZBÝVAJÍCÍ čas v sekundách**, ne okamžik konce; konec ztlumení se dopočítá při
  čtení (`muteState`, testy `MuteStateTest`). Nad rok = navždy — my zapisujeme `Int.MAX_VALUE`,
  jiní klienti roky. `asDayLabel` je dělaný na minulost a zítřek vydával za „Dnes"; budoucí čas
  má `asUpcomingTime`.
- **Zvuk jednoho chatu = kanál konverzace** (`ensureConversationChannel`, Android 11+). Systém si
  ho zakládá sám, až když uživatel u notifikace zvolí „Prioritní"; dřív `EXTRA_CONVERSATION_ID`
  otevře jen nadřazený kanál. Aplikace ho proto založí sama (`setConversationId(parent,
  shortcutId)`, nastavení zkopírované z nadřazeného) a notifikace se zkratkou konverzace do něj
  systém směruje sám — v `dumpsys notification` je vidět jako `effectiveNotificationChannel`,
  zatímco `channel=` dál ukazuje nadřazený. **Past: `getNotificationChannel(parent,
  conversationId)` bez kanálu konverzace vrátí NADŘAZENÝ kanál, ne `null`** — rozhoduje až
  `conversationId` výsledku. Kanály konverzací nesou názvy chatů, takže se po odhlášení mažou.
- **Systémové nastavení se otevírá ve vlastní úloze** (`FLAG_ACTIVITY_NEW_TASK`): zpět z něj
  nevede do Plume, ale dál po nastavení systému. Při ověřování se do aplikace vrací `am start`.
- **Ověření:** `adb shell dumpsys notification --noredact | grep "pkg=eu.tintera.plume"` ukáže
  `channel=` u notifikace; kanály aplikace jsou v `dumpsys notification` pod
  `AppSettings: eu.tintera.plume` (smazaný má `mDeleted=true`). Soukromá zpráva od bota přišla
  kanálem `private`, odkaz „Zvuk a vibrace" otevřel systémové nastavení správného kanálu, zápis
  rozsahu i obnovení výjimky se projevily hned (emulátor). **Skupiny, zmínky i kanály ověřené
  na emulátoru testovacím botem** v testovací skupině a kanálu (bot jako člen skupiny a správce
  kanálu): zpráva ve skupině kanálem `groups`, `text_mention` účtu kanálem `mentions` jako
  samostatná notifikace téhož chatu, příspěvek kanálu kanálem `channels`. Do skutečných skupin
  se testovací zprávy neposílají — test jde jen tam, kde je bot.
- **„Obnovit všechna upozornění" (Ostatní, poslední řádek) je `resetAllNotificationSettings`**:
  rozsahy i všechny chaty zpátky na výchozí, výjimky zmizí, ztlumené chaty se odtlumí — na všech
  zařízeních účtu, proto potvrzení s chybovou barvou. Kanály Androidu, tiché hodiny ani volba
  „Kontakt se připojil" (je to `OptionValue`, ne nastavení upozornění) se nemění a věta
  v potvrzení to říká. Rozsahy po obnovení dorazí updatem (`scopeSettings` je živý), výjimky si
  ViewModel přečte znovu. **Na emulátoru ověřené jen do potvrzovacího dialogu**: účet má šest
  skutečných výjimek a obnovení by je smazalo i v oficiálních aplikacích.

### Upozornění na příběhy

Nastavení ÚČTU (platí i v oficiálních klientech), ne aplikace:

- **Rozsah: Nastavení → Notifikace → Soukromé chaty → „Nové příběhy"** — od nejčastějších
  kontaktů (`useDefaultMuteStories`: Telegram upozorní jen na prvních pět z
  `topChatCategoryUsers`), od všech, vypnuto — a „Ukazovat autora" (`showStoryPoster`).
  U soukromých chatů, protože příběhy zveřejňují hlavně lidé (tak to mají i oficiální klienti).
- **Chat: sheet Upozornění v profilu → „Nové příběhy"** (`ChatNotificationOption.Stories`,
  jen u lidí a kanálů, ne u tématu). Bez vlastní volby platí rozsah; u „nejčastějších
  kontaktů" se neví, jestli chat mezi ně patří, přepínač to proto ukazuje jako zapnuté.
  Vlastní volba příběhů se počítá do „Obnovit" (`isDefault`).
- **TDLib změnu rozsahu, která se týká JEN příběhů, zahodí** — neuloží ji ani nepošle na
  server, bez chyby. `NotificationSettingsManager::update_scope_notification_settings`
  (zdroj TDLib, master 2026-10) porovnává jen ztlumení, zvuk, náhled, připnuté a zmínky; pole
  příběhů ne. U chatu (`need_update_dialog_notification_settings`) je porovnává, tam to jde.
  Našlo se na emulátoru: „Od všech" i „Vypnuto" se hned po zápisu četly zpátky jako
  „nejčastější kontakty". **Obcházka** (`onlyStoriesDiffer`, `nudgedMuteFor`
  v `TdlNotificationSettingsRepository`, testy `ScopeStoriesWorkaroundTest`): když se mění jen
  příběhy, zapíše se rozsah dvakrát — napřed se ztlumením posunutým o sekundu (TDLib změnu
  vezme a pošle na server celé nastavení i s příběhy), pak se ztlumení vrátí. Zapnutý rozsah
  se tak ztlumí na 1 s, takže kdyby druhý zápis selhal, samo to vyprší; ztlumený napořád jde
  na 10 let (pořád „navždy"). Ověřeno: hodnota vydrží restart aplikace a upozornění rozsahu
  zůstanou zapnutá. **Až TDLib opraví porovnání, obcházka může pryč** (neškodí ani pak —
  zapisuje se jen při změně samotných příběhů).
- **Jestli upozornění na nový příběh opravdu chodí, ověřené NENÍ** — free účet smí mít jeden
  aktivní příběh a testovací účty ho měly; jak je TDLib doručí (push), se zatím neví.

### Zvuky z Telegramu

Nastavení → Notifikace → u každého rozsahu „Zvuk" (`NotificationSoundSheet`,
`NotificationSoundsViewModel`): Výchozí, Bez zvuku a tóny účtu (`getSavedNotificationSounds`)
s ukázkou a smazáním; „Nahrát zvuk" (`addSavedNotificationSound`, strop ze serveru —
`notification_sound_size_max` / `_duration_max`, na emulátoru 300 kB a 5 s). Zvuk rozsahu
se zapisuje do jeho nastavení (`setScopeSound`), je to nastavení účtu — platí i v oficiálních
aplikacích, a tóny jsou na serveru.

- **Id zvuku: −1 = výchozí, 0 = bez zvuku, jinak tón účtu.** Tak to vrací TDLib
  (`get_notification_sound_ringtone_id`) a tak chodí i `notificationSoundId` v
  `updateNotificationGroup` — ověřeno v logu, výchozí zvuk přišel jako −1.
- **Zvuk vybírá kanál, ne aplikace při přehrání** (`soundChannelId`, čistá funkce
  `soundChannelKey`, testy `SoundChannelTest`): výchozí zvuk = výchozí kanál beze změny, bez zvuku
  `<kanál>_silent`, tón `<kanál>_tone_<id>`. Zvuk kanálu po založení nastavuje jen uživatel,
  takže jiný zvuk musí být jiný kanál — a výchozí kanál, do kterého si uživatel mohl nastavit
  cokoli, zůstává nedotčený. Nový kanál převezme z výchozího, co jde přečíst (důležitost,
  vibrace, světlo, odznak, zamykací obrazovka, Nerušit). Existující kanál se nechá být.
- **Kanál se volí podle `notificationSoundId` z TDLib**, který už je výsledkem chatu, tématu
  i rozsahu. Proto fungují i zvuky jednotlivých chatů nastavené v oficiální aplikaci.
- **Zvuk jednoho chatu se vybírá v profilu** (Upozornění → Zvuk, `ChatSoundHost`, týž
  `NotificationSoundSheet` i `NotificationSoundsViewModel` jako u rozsahu, `setChatSound`).
  - **Volby jsou o jednu víc než u rozsahu: „Podle výchozího nastavení"** (`useDefaultSound =
    true`, v sheetu značka `FOLLOW_DEFAULT_SOUND_ID`, do TDLib nejde) s popiskem, co v rozsahu
    zní („Soukromé chaty: Výchozí"). „Výchozí" je tu VLASTNÍ volba chatu (−1, systémový kanál)
    — chat se pak už nemění se zvukem rozsahu. Bez té volby by se ke „zvuku podle rozsahu"
    nedalo vrátit jinak než „Obnovit", které by vrátilo i ztlumení a náhled.
  - **`ChatNotificationPrefs` nese účinný zvuk** (`soundId`), jestli je převzatý
    (`soundIsDefault`) a co by chat měl bez vlastního (`defaultSoundId`). Vlastní zvuk chatu
    i tématu počítá do „Obnovit".
- **Zvuk tématu ve skupině se vybírá v sheetu upozornění tématu** (seznam témat → podržet →
  Upozornění → Zvuk; `setTopicSound`, `ChatSoundHost` s `topicId`). „Podle výchozího
  nastavení" tu znamená zvuk SKUPINY, ne rozsahu, a popisek to říká („Výchozí · jako ve
  skupině"); `defaultSoundId` tématu je zvuk skupiny, má-li vlastní, jinak rozsahu.
  - **Téma, kterému se zvuk vybírá, drží obrazovka** a stav čte živě z `topicSettings` — sheet
    upozornění se při výběru zavře (dva sheety přes sebe ne) a ViewModel s ním zapomene, o jaké
    téma šlo.
  - Do notifikace se zvuk tématu dostane sám: kanál se volí podle `notificationSoundId` od TDLib,
    který už je výsledkem tématu, chatu i rozsahu (viz výš).
  - **Ověřeno na emulátoru** (…527, „Plume test soukromi"): výběr „Bez zvuku" se zapsal, sheet
    upozornění pak ukázal „Bez zvuku" a „Vrátit nastavení skupiny", které zvuk vrátilo na
    „Výchozí · jako ve skupině". **Skutečná notifikace z tématu se zvukem tématu neověřená.**
  - **Sheety se nevrství**: ťuknutí na Zvuk zavře Upozornění a otevře výběr.
  - **Kanál konverzace visí pod kanálem, kterým chat OPRAVDU zní** (`openConversationSettings`
    dostává `soundId`, rodič = `existingSoundChannelId`). Dřív visel vždycky pod výchozím
    kanálem rozsahu, a chat s vlastním tónem ho obcházel — „Zvuk a vibrace" v profilu pak
    nastavoval kanál, kterým nic nechodí. Kanál tónu ale vzniká až první notifikací; do té
    doby nezbývá než výchozí. Smazání tónu (`deleteToneChannels`) bere i kanály konverzací
    pod ním (`parentChannelId`).
  - **Ověřeno na emulátoru** (anglicky, chat s botem): výběr „No sound" se zapsal (radio se
    přepnulo až po updatu z TDLib, řádek „No sound" bez „výchozí"), „Sound and vibration"
    otevřel systémové nastavení konverzace a vznikl kanál `private_silent_chat_8875105705`
    s rodičem `private_silent`; návrat na „Same as default settings". **Notifikaci tichým
    kanálem z TEHLE změny vidět nešlo**: zprávy od bota TDLib odložila a pak zrušila (přečtené
    jinde — účet běží i v jiných sessions); tichý kanál sám už ověřený je (výš, sonda). Výběr
    tónu účtu nevyzkoušen — účet žádný nemá. iOS vyzkoušené není (ani link frameworku se nespouštěl).
- **Tón jako `content://` z kopie, ne ze souboru TDLib** (`files/notification_sounds/<id>.<ext>`,
  tentýž `FileProvider` jako fotky v notifikacích, `notification_images.xml`) s právem čtení pro
  `com.android.systemui` a `android` — zvuk kanálu přehrává System UI a čte ho z URI při každé
  notifikaci, takže kopie musí zůstat. Tón se stahuje synchronně se stropem 4 s; nestihne-li se,
  notifikace jde výchozím kanálem — zazní, jen ne tím tónem.
- **Ukázku tónu přehrává `AudioEngine`** hlasovek; s výběrem se uvolní.
- **Smazání tónu chce potvrzení** (zmizí ze všech zařízení účtu) a smaže i jeho kanály a kopii
  (`forgetTone`). Po odhlášení mizí kanály se zvukem toho účtu (`deleteSoundChannels(slot)`,
  viz „Víc účtů").
- „Zvuk a vibrace" otevírá kanál, kterým rozsah opravdu zní — s tónem jeho kanál, když už vznikl
  (`existingSoundChannelId`).
- **Ověřeno**: `SoundChannelTest`, `NotificationSoundsViewModelTest`; na emulátoru výběr se
  skutečnými daty účtu (žádné tóny, strop 300 kB a 5 s, nic nevybráno) a **se sondou**: tóny
  v seznamu, a notifikace od testovacího bota s podstrčeným tónem (systémový zvuk emulátoru)
  šla kanálem `private_tone_999` („Soukromé chaty · Sonda", důležitost převzatá, zvuk
  `content://…/notification_sounds/999.ogg`) a `RingtonePlayer` ho přehrál. **Výběr zvuku rozsahu,
  nahrání a smazání skutečného tónu vyzkoušené NEJSOU** — mění nastavení a tóny účtu.
- **Notifikace reakcí TDLib neumí** (`NotificationManager.cpp`: push `REACT_*` odmítne
  „Reaction notifications are unsupported", kód v `MessagesManager` je zakomentovaný). Push je
  zašifrovaný a rozšifrovat ho umí jen TDLib, takže si ho Plume nepřečte samo.
  `setReactionNotificationSettings` by jen měnilo, co server posílá oficiálním aplikacím.

### Tiché hodiny

Nastavení → Notifikace → Tiché hodiny (`QuietHours`, `AppSettings.quietHours`, testy
`QuietHoursTest`): v nastaveném úseku zazvoní jen kanál **Zmínky a odpovědi**, ostatní notifikace
přijdou potichu (`setSilent`). Výchozí úsek je 22:00–7:00, vypnuto.

- **Potichu, ne vůbec.** Notifikace na liště zůstane, ráno je vidět, co přišlo. Zahodit ji by
  znamenalo ztratit zprávu, kterou TDLib už za doručenou považuje — znovu ji nevydá.
- **Rozhoduje KANÁL notifikace, ne druh chatu.** Zmínka ve skupině jde kanálem `mentions`
  (`NotificationGroupTypeMentions`: zmínky, odpovědi na mě, připnutá zpráva) a ta má zvonit;
  zpráva v soukromém chatu jde kanálem `private` a v tichých hodinách je tichá. Jestli TDLib
  dává do skupiny zmínek i odpověď v soukromém chatu, ověřené NENÍ — podle dokumentace skupiny
  spíš ne, takže v soukromém chatu je tichá i odpověď.
- **Hovory se neztišují** — ohlášení hovoru (`showCall`) jde mimo `add` a vlastním kanálem.
  Kdo volá v noci, nejspíš to myslí vážně, a přijmout hovor Plume stejně neumí.
- **Čas je místní čas zařízení** v okamžiku zobrazení, minuty od půlnoci. Úsek přes půlnoc je
  běžný; začátek == konec je prázdný úsek, ne celý den.
- **Android a desktop** (`NotificationPermission.supportsQuietHours`). Na iOS notifikace z APNs
  kreslí systém; obdobou je režim Soustředění. Skupina se tam v Nastavení neukazuje. Desktop
  (macOS `UNUserNotificationCenter`, jinde AWT) má vlastní oddíl v `docs/poznatky/desktop.md`,
  „Notifikace".
- **Jen v zařízení.** Ostatní zařízení o tichých hodinách nevědí — notifikace kreslí aplikace
  sama. Kandidát na synchronizaci přes CloudStorage (viz `docs/poznatky/nastaveni.md`).
- **Totéž ztišení platí pro odložený chat**, dokud spí (viz „Odložení chatu" v `seznam-chatu.md`).
- **Ověření:** `adb logcat -b events | grep notification_alert` — u tiché notifikace jsou vibrace
  i zvuk 0 a `dumpsys notification` ukáže `flags=…|SILENT`. Ověřeno na emulátoru (Fold, česky):
  úsek 14:00–7:00 ve 14:20, soukromá zpráva od testovacího bota přišla potichu, po vypnutí
  zazvonila. **Zmínka v tichých hodinách ověřená NENÍ**: v testovací skupině je téma General
  zavřené (`TOPIC_CLOSED`) a bot nemá právo spravovat témata (`CHAT_ADMIN_REQUIRED`).
  Rozhodování o kanálu zmínek je ale staré a ověřené (viz „Kanály a nastavení notifikací").

### Bubliny konverzací (Android 11+)

Notifikace konverzace nese `BubbleMetadata`, takže ji jde poslat do bubliny (tlačítko v rozbalené
notifikaci, nebo volba u aplikace / konverzace v systému). V bublině běží `BubbleActivity`
(`:client:androidApp`) s `BubbleShell`: jedna konverzace a nad ní prohlížeč médií.

- **Vlastní aktivita, ne `MainActivity`.** Ta je `singleTask` a otevřela by celou aplikaci.
  Bublina chce vložitelnou aktivitu (`allowEmbedded`, `resizeableActivity`) a dokument pro
  každý chat (`documentLaunchMode="always"`). Míří se na ni AKCÍ a balíčkem
  (`NotificationIntents.bubble`), stejně jako na příjemce odpovědi: `:client:shared` třídy
  vstupního bodu nezná.
- **`PendingIntent` bubliny musí být `FLAG_MUTABLE`** (Android 12+) a data nesou chatId
  (`plume-bubble://chat/<id>`): dva chaty musí mít různý intent podle `filterEquals`.
- **Vlastní malý zásobník, ne `AppShell`.** Konverzace má přes dvacet napojení na shell
  a navigační singletony (`ChatOpenRequests`, `KeyboardShortcuts`) jsou na proces — druhý shell
  by si s hlavní aktivitou přebíral požadavky. V bublině jsou zprávy, psaní, přílohy a média;
  profil, přeposlání, jiný chat, mini aplikace a další otevřou plnou aplikaci (`openInApp`).
  `NavDisplay` tam je kvůli sdíleným přechodům (`LocalNavAnimatedContentScope` mimo něj není).
- **Kořen aplikace je společný** (`AppRoot` v `App.kt`): motiv, přihlášení a **zámek aplikace
  platí i v bublině** — jinak by bublina PIN obešla.
- **Notifikaci, ze které je bublina, se NESMÍ zrušit** — se zrušenou notifikací systém zruší
  i bublinu (`BubbleData.doRemove … reason=NOTIF_CANCEL`). A rušila se hned: otevřená bublina
  zprávy přečte, TDLib notifikaci stáhne a prázdná skupina se ruší. Presenter proto u notifikace
  s `FLAG_BUBBLE` místo zrušení přepíše notifikaci s `setSuppressNotification(true)`
  (`keepBubble`, z aktivní notifikace přes `recoverBuilder`, takže i po restartu procesu):
  z lišty zmizí, bublina zůstane.
- **Šipka zpět bublinu SBALÍ** (`moveTaskToBack`), ne `finish()` — to ukončí úlohu a systém
  bublinu odebere (`reason=TASK_FINISHED`).
- **Výchozí stav aplikace je „bubliny nepovolené"** (`mAllowBubble=false` v `dumpsys
  notification`); povolí je uživatel. Aplikace nic nevynucuje a nerozbaluje se sama.
- **Ověřeno na emulátoru (Fold, Android 17)**: tlačítko bubliny v notifikaci od testovacího
  bota, rozbalení s konverzací, přečtení bez zmizení bubliny, sbalení šipkou a nové rozbalení,
  profil z hlavičky otevřel plnou aplikaci na téže konverzaci. Logy: `adb logcat | grep
  'Bubbles '`. Dál ověřeno: fotka od bota se v bublině otevřela v prohlížeči, „Odpovědět"
  z prohlížeče vrátil konverzaci s citací a odpověď odešla (bot ji dostal jako odpověď na
  fotku); se zapnutým zámkem aplikace (po minutě nečinnosti) se bublina otevřela na zadání PINu
  a obsah konverzace pod ním nebyl ani ve výpisu přístupnosti, po PINu se ukázal.
- **Se zapnutým zámkem jsou snímky obrazovky ČERNÉ** — `SecureScreen` zapne `FLAG_SECURE`
  i v bublině. Co je na obrazovce, se pak ověřuje výpisem `uiautomator dump`, ne snímkem.
  Testovací zámek po ověření vypnout (Nastavení → Obecné → Zámek aplikace → Vypnout zámek),
  jinak zůstane emulátor zamčený na PIN, který nikdo nezná.

### Akce z notifikace

Notifikace chatu má akce „Odpovědět" s polem na text (`RemoteInput`), „Označit jako přečtené"
a „Ztlumit na hodinu".
Odpověď odejde, aniž by se aplikace otevřela; po potvrzení se chat přečte a TDLib notifikaci
stáhne. Všechny akce jdou přes jednoho příjemce a jednu třídu (`NotificationActionReceiver`,
`NotificationActions`). **Víc než tři akce být nesmí** — Android víc neukáže.

- **„Označit jako přečtené" čte PO nejnovější zprávu NOTIFIKACE, ne chatu.** Co mezitím přišlo,
  uživatel neviděl. Id jde v extras akce; u notifikace z minulého běhu procesu (řádky bez id)
  se čte po nejnovější zprávu v chatu. Nabízí se i v kanálu — číst jde všude.
- **Po přečtení se notifikace neruší ručně**, stáhne ji TDLib (`removedNotificationIds`), i po
  probuzení mrtvého procesu. Na potvrzení se nečeká: přečtení drží TDLib v databázi a pošle ho,
  až bude spojení. Proto přečtení nemá obdobu `ReplyDeliveryWorker`.
- **Ztlumení je na HODINU, ne natrvalo** (`NotificationActions.MUTE_DURATION`, `muteFor`).
  Z notifikace se ztlumuje skupina, která se zrovna rozjela; natrvalo jde ztlumit v aplikaci
  a z notifikace by se na to snadno zapomnělo. Délku musí nést popisek akce.
- **„Ztlumit" jen u běžných zpráv** (`ChatNotification.canMute` =
  `NotificationGroupTypeMessages`). Zmínky a odpovědi chodí i ze ztlumeného chatu, a ztlumení
  na hodinu by mu po hodině zvuk VRÁTILO — i když ho měl uživatel ztlumený natrvalo.
- **Ztlumený chat TDLib z notifikací stáhne sám**, ve stejné milisekundě jako potvrzení
  `setChatNotificationSettings` (ověřeno logem, i po probuzení mrtvého procesu). Ruční zavírání
  notifikace po ztlumení (první verze) bylo zbytečné.
- **iOS: akce nese KATEGORIE, ne notifikace** (`IosNotificationCenter`, smlouva
  `NotificationCategories` v commonMain) — kombinace „smí odpovědět / smí ztlumit" jsou čtyři
  předem zaregistrované kategorie. Kategorii a klíče `plume_*` vyplní rozšíření notifikací, viz
  „Notifikace na iOS (APNs)".
- **iOS: delegát `UNUserNotificationCenter` se nastavuje v `initKoin`** (z `App.init`). Akce umí
  spustit ukončenou aplikaci a odpověď dostane jen delegát, který existuje dřív, než aplikace
  doběhne start. Drží se silnou referencí — centrum ho má jen slabě.
- **iOS: `suspend` v argumentech ObjC volání shodí aplikaci.** Kategorie měly popisky
  `title = getString(…)` přímo v `actionWithIdentifier(…)`: Kotlin/Native převedl už vyhodnocené
  argumenty na NSString, korutina se uspala, pokračovala jinde a autorelease pool je uvolnil —
  pád na `objc_retain` hned při startu. Test bez suspendu v argumentech prošel, takže se to
  pozná jen v aplikaci. **Hodnoty ze `suspend` funkcí se načtou do proměnných PŘED voláním ObjC.**
- **iOS: přečtení a ztlumení potřebují chvíli PO potvrzení** (`SYNC_GRACE`, 3 s). TDLib je
  potvrdí lokálně hned a na server pošle až potom; po completion handleru iOS proces uspí,
  a když ho pak ukončí, chat zůstane nepřečtený. Ověřeno: studený start, akce, iOS proces sám
  ukončil — bez pauzy nepřečteno, s ní přečteno. Stav spojení se na to použít nesmí (jen popisek).
- **iOS: `plume_message_id` 0 = id chybí.** Nula prošla jako id zprávy a TDLib odmítl
  `viewMessages` („Invalid message identifier").
- **Ověření na simulátoru bez APNs:** `xcrun simctl push <zařízení> eu.tintera.plume x.apns`
  s `aps.category` a klíči výš (aplikace potřebuje oprávnění k notifikacím — to se zatím
  nežádá, pro test ho dočasně vyžádat v `install`). Akce: centrum notifikací (tah od horní hrany),
  notifikace doleva → View. Podržení na simulátoru náhled NEotevře. Aplikace do unified logu
  nepíše; průběh akce se dá sledovat jen dočasným zápisem do souboru v `Documents`
  (`simctl get_app_container … data`). Ověřeno: všechny tři akce, přečtení i ze studeného startu.
- **Tři akce, jeden request code** (`groupId`) nevadí: akce intentu vstupuje do `filterEquals`,
  takže se `PendingIntent`y nepřepíšou.

- **Cesta:** akce → broadcast `NotificationActionReceiver` (vstupní bod, `goAsync`) →
  `NotificationActions` v `core/notifications` (odeslat, dočkat se, přečíst). Co se nevejde do
  okna příjemce (8 s z 10), dočká `ReplyDeliveryWorker`. Příjemce je ve vstupním bodu kvůli
  WorkManageru; `:client:shared` na něj míří akcí a balíčkem (`NotificationIntents.reply`), ne
  třídou — stejně jako na `MainActivity`.
- **`PendingIntent` akce musí být MUTABLE.** Systém do něj vkládá napsaný text; s IMMUTABLE by
  `RemoteInput.getResultsFromIntent` vrátil `null`.
- **Notifikace se po odpovědi MUSÍ překreslit**, jinak se v ní točí kolečko napořád. Překreslí se
  hned vlastním řádkem s odpovědí (`showReply`, osoba `null` = uživatel), ještě před odesláním.
- **Přečte se až PO potvrzení od serveru.** Přečtení notifikaci stáhne; kdyby přišlo hned
  a odeslání selhalo, nebylo by kde ukázat „Neodesláno: …" (`showReplyFailed`, i s textem, a se
  zvukem — selhání uživatel zaregistrovat musí). Přečte se zpráva nejnovější PŘED odesláním:
  po něm je nejnovější naše odpověď a její přečtení nic neoznačí.
- **Vlastní řádek notifikaci naživu nedrží.** TDLib ho nezná, takže ho neodebere; notifikace se
  ruší, když v ní zbydou jen vlastní řádky.
- **Potvrzení se zjišťuje dotazem na zprávu, ne updatem** (`NotificationActions.await`). Úloha
  začíná pozdě a `UpdateMessageSendSucceeded` mohl dávno proletět. Stav jde přečíst kdykoli:
  TDLib po potvrzení zprávu přečísluje, takže nenalezené dočasné id = odesláno.
- **Mrtvý proces:** akce ho probudí jako push, `startKoin` rozběhne TDLib a odpověď čeká na
  `AuthStage.Ready`. Notifikace z minulého běhu v paměti presenteru není — řádek se připíše
  přestavěním té z lišty (`NotificationCompat.Builder(context, notification)`).
- **Ve skupině odpověď cituje nejnovější zprávu z notifikace**, v soukromém chatu ne. Tak to
  dělá i oficiální klient (`WearReplyReceiver` posílá `max_id` jako `replyToMsg`): mezi více
  lidmi by jinak nebylo poznat, komu se odpovídá; ve dvou je citace šum. Id jde v extras akce
  a `FLAG_UPDATE_CURRENT` ho přepíše při každém překreslení.
- **Oficiální klient chat čte HNED, ne po potvrzení**, a ve vláknech (topics) vůbec — tam mu
  notifikace po odpovědi zůstane.
- **Kam se psát nesmí, akce není** (`ChatNotification.canReply`, totéž pravidlo `writeAccess` jako
  vstupní pole; `ownMemberStatus` je sdílené). Neznámý chat psaní neblokuje.
- **Bez sítě odeslání NESELŽE, TDLib čeká.** „Neodesláno" tedy znamená odmítnutí serverem,
  ne výpadek spojení; offline odpověď zůstane v notifikaci a úloha ji potvrdí, jakmile se síť
  vrátí (ověřeno letovým režimem: potvrzení v úloze za 16 s po zapnutí sítě).
- **Ověřit to jde jen s notifikací, kterou nepřečte jiné zařízení.** Telefon s otevřeným chatem
  s botem zprávu přečte hned a TDLib notifikaci stáhne dřív, než se ukáže. Tlačítko v liště
  najde `uiautomator dump` (text „Reply"), text se napíše `input text` a odešle Enterem.
- Ověřeno na emulátoru: živý proces (odesláno za 2 s), proces zabitý `am kill` (0,5 s),
  letový režim (úloha). Přečtení: živý proces i zabitý (proces spustil broadcast, TDLib `Ready`
  za 1 s, notifikace pryč).
- **`am kill` zabije jen proces v keši** — s rozbalenou lištou ho nezabil. Spolehlivě to jde
  u debug buildu přes `adb shell run-as eu.tintera.plume kill -9 <pid>`.
- **Druhé přihlášené zařízení dává na tlačítko jen pár vteřin**, pak notifikaci stáhne. Lištu
  proto rozbalit PŘEDEM, čekat na „Zobrazuji" v logu a tlačítko hledat `uiautomator dump`
  až potom — poloha tlačítek se mění s počtem řádků notifikace. Cesta „Neodesláno" ověřená není — server odpověď bota neodmítne.

#### Pečeť měnitelných akcí

Odpověď, odmítnutí hovoru se zprávou a bublina jsou `FLAG_MUTABLE` (`RemoteInput` a bublina to
vyžadují) a kdo PendingIntent drží (posluchač notifikací, Android Auto, hodinky), ho smí
odeslat s doplňujícím intentem. `Intent.fillIn` přepíše EXTRAS, data jen když chybí — bez
ochrany šla odpověď přesměrovat do jiného chatu nebo účtu.

- **Odpověď a odmítnutí se zprávou nesou pečeť v datech** (`NotificationIntents.sealed`,
  `plume-action://<akce>?…` z týchž extras); `NotificationActionReceiver` extras s pečetí
  porovná (`isSealed`) a nesedí-li, akci zahodí s varováním v logu.
- **Bublina bere účet a chat z dat** (`plume-bubble://chat/[<slot>/]<id>`,
  `NotificationIntents.bubbleTarget`), extras ignoruje.
- **Intent s daty potřebuje filtr s `<data>`.** Příjemce se hledá akcí a balíčkem a filtr bez
  `<data>` intent s datovou URI nepřijme — broadcast se tiše ztratil a v logu nebylo nic
  (ani od systému). Proto má `NotificationActionReceiver` druhý filtr se schématem
  `plume-action`. Ověří to `adb shell cmd package query-receivers --brief -a <akce> -d
  "plume-action://…" eu.tintera.plume`.
- **Ověřeno na emulátoru** (Plume_A11, Android 11): odpověď z notifikace odešla
  („Odpověď z notifikace odešla" v logu). Podvrženou výplň extras z adb poslat nejde (držitel
  PendingIntentu chybí), ta stojí na kódu. Bublina a odmítnutí se zprávou po změně neověřené.

#### Notifikace hovoru po přímé odpovědi (Android 15+)

Po „Odmítnout se zprávou" z notifikace hovoru zůstávala notifikace v liště s točícím se kolečkem
a nešla smáznout, i když hovor skončil a presenter ji zrušil. Od Androidu 15 dostane notifikace
po přímé odpovědi `FLAG_LIFETIME_EXTENDED_BY_DIRECT_REPLY` (`dumpsys notification`:
`LIFETIME_EXTENDED_BY_DIRECT_REPLY`) a **`cancel` z aplikace ji nezruší** — systém ji jen znovu
vyvěsí s `ONLY_ALERT_ONCE`. Příznak shodí až překreslení z aplikace. U zpráv to dělá řádek
s odpovědí (`showReply`), hovor nemá co ukázat; řeší to `NotificationPresenter.dismissRepliedCall` (`CallNotifications`):

- **Napřed počkat, až příznak System UI nastaví.** Přijímač akce je rychlejší a dřívější
  překreslení nic nezmění.
- **Překreslit kopií té původní (`NotificationCompat.Builder(context, existing)`, potichu)**,
  ne holou notifikací: holou bez `CallStyle` systém tiše zahodil a v liště zůstala původní.
- **`notify` i `cancel` jen zařadí do fronty.** Zrušení hned po `notify` vyřadí kopii dřív, než
  se zveřejní. Čeká se, až ji systém ukazuje bez příznaku, a pak ještě vteřinu (System UI do té
  doby drží rozepsanou odpověď a zrušení obejde stejně).
- **Opakovat, dokud příznak v liště je** (nejvýš třikrát). Konec hovoru od TDLib notifikaci
  zruší po svém (`remove`) a když to padne mezi kopii a zrušení, systém ji vyvěsí znovu.
- Konstanta `FLAG_LIFETIME_EXTENDED_BY_DIRECT_REPLY` je v SDK skrytá (`@TestApi`), v kódu je
  hodnota `1 shl 16`.
- Pod Androidem 15 se nic nedělá. U Androidu 11 (Plume_A11) se notifikace stáhla sama.

#### Odhrnutí notifikace

Odhrnutá notifikace chatu (tah do strany, „Vymazat vše") řekne TDLib, že je pryč
(`removeNotificationGroup`), a presenter zapomene její řádky (`NotificationPresenter.dismissed`).
Cesta: `setDeleteIntent` → `NotificationIntents.dismiss` → `NotificationActionReceiver`
(`ACTION_DISMISS`) → `NotificationActions.dismiss` → `NotificationRepository.dismissGroup`.

- **Bez toho se odhrnuté zprávy VRACELY.** Presenter drží řádky každé skupiny v paměti
  (`conversations`) a nová zpráva téhož chatu je připsala k nim, takže notifikace vyskočila
  znovu i s tím, co uživatel zavřel. TDLib je navíc měl za aktivní až do přečtení chatu;
  dokumentace `removeNotificationGroup` předepisuje volání právě pro zavření uživatelem.
- **Delete intent posílá systém JEN při zavření uživatelem**, ne při ťuknutí s auto-cancel
  ani při `cancel` z aplikace (zrušení po přečtení, prázdná skupina). Ověřeno: ťuknutí
  notifikaci zavřelo a otevřelo chat, broadcast nepřišel.
- **Id, po které se odebírá, jede v intentu, ne v paměti** (`EXTRA_MAX_NOTIFICATION_ID`,
  `dismissUpTo`, testy `DismissUpToTest`): notifikace přežije proces a odhrnout ji jde i po
  restartu. Bere se nejvyšší id mezi řádky, které uživatel viděl — novější notifikace, která
  mezitím přibyla, zůstane. Když žádný řádek id od TDLib nenese (jen vlastní odpověď, řádky
  převzaté po restartu), TDLib se nic neříká; hádané vysoké id by smazalo i to, co uživatel
  neviděl.
- **Po odebrání pošle TDLib `removedNotificationIds`** a presenter, který skupinu už nezná,
  ruší „celou notifikaci" — ta je ale pryč, takže se nic nestane (kromě bubliny, ta zůstává
  přes `keepBubble`).
- **Ověřeno na emulátoru**: dvě připomínky v jedné notifikaci, odhrnutí (log „Skupina 13
  odhrnuta po notifikaci 887", TDLib skupinu odebral), třetí připomínka přišla jako notifikace
  s JEDNÍM řádkem. Stav před opravou se na zařízení nereprodukoval, plyne z kódu presenteru.
- **Notifikace bez bota jdou vyvolat připomínkou**: naplánovaná zpráva do Uložených zpráv
  (`SendOptions(schedule = MessageSchedule.At(…))`, nejdřív za minutu) přijde v čase
  s notifikací jako od kohokoli jiného. Na víc řádků v jedné notifikaci stačí dvě pět vteřin
  po sobě; aplikace musí být v pozadí.
- **iOS a desktop odhrnutí TDLib nehlásí.** Na iOS notifikace skládá rozšíření bez TDLib
  (APNs) a zavření by chtělo kategorii s `customDismissAction`; desktop notifikace jen ukazuje.

### Android Auto

Zprávy v autě jdou přes notifikace, vlastní obrazovku v autě Plume nemá: Auto zprávu přečte
nahlas, odpověď se nadiktuje. Aplikace k tomu dává jen deklaraci
(`res/xml/automotive_app_desc.xml` s `<uses name="notification"/>` a meta-data
`com.google.android.gms.car.application` v manifestu vstupního bodu).

- **Bez deklarace Auto notifikace aplikace IGNORUJE**, i když jsou jinak v pořádku. Notifikace
  chatu přitom všechno potřebné měla dávno (kvůli hodinkám): `MessagingStyle` s osobou
  uživatele, akci Odpovědět s `RemoteInput`, `SEMANTIC_ACTION_REPLY` a
  `setShowsUserInterface(false)`, akci Přečteno s `SEMANTIC_ACTION_MARK_AS_READ`. Tlačítka Auto
  nekreslí, akce pozná podle sémantiky.
- **Odpověď nesmí otevírat aktivitu**: `PendingIntent` akce míří na broadcast
  (`NotificationActionReceiver`), takže odpověď z auta odejde bez telefonu v ruce. Kdo by akce
  přestavoval na aktivitu (třeba kvůli zámku aplikace), Auto tím rozbije.
- **Notifikace se po odpovědi překresluje** (`showReply`) — Auto podle toho pozná, že odpověď
  doběhla. Viz „Akce z notifikace".
- **Debug build Auto neukáže, dokud se nepovolí neznámé zdroje**: v Android Auto na telefonu
  (Nastavení → Android Auto) ťuknout desetkrát na verzi, v nabídce ⋮ → Nastavení pro vývojáře
  zapnout „Neznámé zdroje". Bez toho Auto bere jen aplikace z Play.
- **Ověření bez auta: Desktop Head Unit.** `sdkmanager "extras;google;auto"`, na telefonu
  v Android Auto ⋮ → „Spustit server řídicí jednotky", pak `adb forward tcp:5277 tcp:5277`
  a `~/Library/Android/sdk/extras/google/auto/desktop-head-unit` (bez přepínačů; `--usb=…`
  bere jako sériové číslo). **Emulátor nestačí**: Android Auto je v obrazech emulátoru jen jako
  zástupný balíček (`…-stub`), který se aktualizuje z Play, a ten potřebuje účet Google.
  - **DHU skončí s koncem stdin** — z neinteraktivního shellu proto přes FIFO
    (`tail -f fifo | desktop-head-unit`) a příkazy zapisovat do FIFO: `screenshot <soubor.png>`,
    `tap x y` (souřadnice displeje 800×480), `mic play <wav>` (16 kHz mono 16 bit; česky
    `say -v Zuzana -o x.aiff …` a `afconvert -f WAVE -d LEI16@16000 -c 1`).
  - **Server řídicí jednotky po prvním spojení visí**: port poslouchá, nová spojení nepřijme
    (DHU hlásí „connected", ale Auto nic neukáže, `screenshot` říká „Don't have video focus").
    Pomůže `am force-stop com.google.android.projection.gearhead` a server spustit znovu.
  - Projekci jde sledovat v logu `GH.ConnLoggerV2`, notifikace aplikace `GH.MsgNotifParser`
    a `GH.NotifMsgAppConn` („Processing notification from package: eu.tintera.plume"),
    přečtení `GH.MsgPiMgr` („#send called on mark-as-read PendingIntent").
- **Ověřeno na Pixelu 7 Pro (Android 17, Android Auto 18.0) v DHU**: zpráva od Notifikátoru se
  v autě ukázala jako upozornění s Přehrát nahlas / Odpovědět, „Přehrát nahlas" poslalo akci
  Přečteno (`NotificationAction: Chat … z notifikace přečten`) a notifikace z telefonu zmizela.
  **Odpověď hlasem ověřená NENÍ**: asistent v autě (Gemini) na testovacím telefonu končí chybou
  (`com.google.android.apps.bard was not found`, `bard_error_code`) a nahrávání ukončí dřív,
  než text dojde do aplikace. Cesta je tatáž akce s `RemoteInput` jako odpověď z notifikace
  na telefonu, ověřit ji jde až s funkčním asistentem (skutečné auto, jiný telefon).
- **Play:** aplikace v autě se v Play Console přihlašuje zvlášť (Nastavení → Pokročilá
  nastavení → Formáty zařízení → Android Auto) a prochází kontrolou kvality pro auta. Bez toho
  se aplikace z Play v autě neukáže, i když deklaraci má.

### Live Updates (Android 16)

Povýšené průběžné notifikace: nahoře v liště, rozbalené na zamykací obrazovce a jako čip ve
stavové liště. Povyšuje systém, aplikace jen žádá (`setRequestPromotedOngoing(true)`).

- **Povýšené jsou tři**: probíhající hovor (`CallService`) a videochat (`VideoChatService`),
  obojí `CallStyle` (čip ukáže čas hovoru z `setWhen` a chronometru), a sdílení živé polohy
  (`LiveLocationService`).
- **Systém povýší jen notifikaci, která splní podmínky**: průběžná (`setOngoing`), s titulkem,
  bez barevného pozadí (`setColorized`) a vlastního vzhledu, v kanálu s důležitostí aspoň
  výchozí, a styl jen žádný / `BigText` / `CallStyle` / `ProgressStyle` — **`MediaStyle` ne**,
  proto hudba na pozadí povýšená není. Splní-li je, dostane `FLAG_PROMOTED_ONGOING`; jinak
  zůstane obyčejná a nic se nehlásí (`NotificationCompat.hasPromotableCharacteristics` řekne
  proč ne).
- **Oprávnění `POST_PROMOTED_NOTIFICATIONS`** je běžné (bez dotazu) a v manifestu vstupního
  bodu. Uživatel povýšení vypne u aplikace v systému
  (`NotificationManagerCompat.canPostPromotedNotifications`); aplikace se pak nemusí chovat
  jinak, notifikace jen zůstane obyčejná.
- **Poloha: odpočet do konce sdílení a pruh průběhu** (`liveShareSpan`, testy
  `LiveShareSpanTest`). Odpočet je chronometr s `setChronometerCountDown(true)` a `setWhen`
  na konec — běží v systému (i v čipu) bez obnovování notifikace. Pruh (`ProgressStyle`
  s jedním segmentem) se posouvá jen obnovením, služba ho proto obnovuje po minutách. Konec
  je konec sdílení, které skončí POSLEDNÍ (notifikace i „Zastavit" mluví o všech); sdílení
  „dokud nevypnu" konec nemá, a tak ani odpočet a pruh — jen povýšení.
- **Model AI se stahuje přes knihovnu ai-engine** (`ModelDownloadWorker` dodává jen texty),
  takže jeho průběh jako Live Update je PR v ai-engine. Soubory z Telegramu vlastní
  notifikaci průběhu nemají.
- **Videochat zamčené skupiny** (`docs/poznatky/zamcene-chaty.md`) se v notifikaci jmenuje
  „Zamčený chat", jako zprávy a hovory z ní.
- **Neověřeno na zařízení.** Emulátor s Androidem 16 (API 36.0) nedal výběru polohy polohu
  (`adb emu geo fix` ani testovací poskytovatelé), takže sdílení nešlo spustit, a hovor na
  emulátoru není s kým. Ověřit na telefonu s Androidem 16: `adb shell dumpsys notification
  --noredact` ukáže u notifikace `flags=…PROMOTED_ONGOING…`, a čip ve stavové liště.

### Víc účtů

Celé rozhodnutí je v `docs/navrh-vice-uctu.md` („Notifikace", kroky 1 a 6 fáze 1). Co se tu dá
snadno rozbít:

- **`notificationGroupId` je jedinečné jen v rámci účtu.** Android notifikace účtu značí tagem
  (slot, primární účet bez tagu), desktop prefixem slotu v id a vlákně oznámení. Kdo přidává
  `notify`, `cancel` nebo hledání v `activeNotifications`, bere i tag.
- **Push jde účtu podle `getPushReceiverId`**, ne prvnímu účtu; registrace (`registerDevice`)
  je za každý účet zvlášť a id příjemce se ukládá ke slotu.
- **Jméno účtu v konverzační notifikaci je jméno zkratky**: Android 11+ bere jméno konverzace
  ze zkratky a podtext (`setSubText`) u konverzací nekreslí. Název zkratky skládá
  `shortcutLabel` a musí ho stejně skládat každý, kdo zkratku publikuje (notifikace, Sdílet,
  plocha).
- **Kanál se zvukem patří účtu** (`soundChannelKey(…, slot)`, `@<slot>` za zvukem, primární
  účet beze změny). Kdo zakládá nebo hledá kanál se zvukem, předá slot; výchozí kanály druhů
  chatů jsou společné. Kopie tónu je společná a maže se, až ji nepoužívá žádný kanál.
- **Desktop: `DesktopNotifier` je v procesu jeden**, aktivace se rozdělují podle slotu
  v argumentech oznámení (`NotificationActivations`). Presenter účtu si `onActivated` sám
  nastavovat nesmí.

### Notifikace na iOS (APNs)

Na iOS notifikace **zobrazuje systém přímo z APNs pushe od Telegramu**, ne aplikace. Zařízení se
registruje `registerDevice` s `deviceTokenApplePush` (`IosPush`); token vydá iOS do `AppDelegate`
(`iOSApp.swift`) a ten ho předá do Kotlinu.

- **Plain APNs od Telegramu NENÍ šifrovaný** — `deviceTokenApplePush` šifrování nemá (má ho jen
  FCM a APNs VoIP). Push nese `aps.alert.loc-key` + `loc-args` (typ zprávy, jména, text)
  a `custom` (`from_id` / `chat_id` / `channel_id`, `msg_id`, `mention`…). TDLib se v tom
  neúčastní: `processPushNotification` by potřebovalo TDLib v rozšíření, a to na databázi
  aplikace nedosáhne a limit paměti rozšíření by ji stejně nesnesl.
- **Větu skládá iOS z `Localizable.strings` aplikace.** Chybějící klíč ukáže doslova
  („MESSAGE_PHOTO"), takže tam musí být všechny. Soubory se generují
  (`python3 iosApp/tools/push_strings.py`): angličtina z `core.telegram.org/api/config.json`
  (`push`), čeština je ve skriptu; skript skončí chybou, když Telegram přidá klíč. Česky
  přítomným časem („Jana posílá fotku") — rod odesílatele push neprozradí.
- **Rozšíření notifikací (`iosApp/NotificationService`) text neskládá**, jen doplní kategorii
  s akcemi, vlákno podle chatu a klíče `plume_*`. Totéž pravidlo má Kotlin (`TelegramPush`),
  protože **jestli Telegram posílá `mutable-content`, nikde popsané není** — bez něj rozšíření
  neběží a aplikace čte holé `custom` (`pushInfo`). Ťuknutí otevře chat v obou případech; akce
  jsou jen s rozšířením.
- **Číslování:** chat uživatele = `from_id`, základní skupina = −`chat_id`, supergroup i kanál
  = −10¹² − `channel_id`; zpráva = `msg_id` posunuté o 20 bitů. Skupina se pozná podle
  `loc-key` s prefixem `CHAT_` (i supergroup — ta nese `channel_id`), kanál podle `CHANNEL_`.
- **`sandbox` musí sedět s prostředím tokenu** (`#if DEBUG` v `AppDelegate`): build z Xcode má
  token vývojového APNs, TestFlight a App Store produkčního. Při nesouladu APNs push tiše
  zahodí. Entitlement je `aps-environment = development`; při exportu pro App Store ho Xcode
  přepne sám.
- **Registrace u APNs se opakuje při každém startu** (když je oprávnění), token jde do TDLib až
  při `AuthStage.Ready` — jako `PushRegistrar` na Androidu.
- **Metody z kategorií ObjC jsou v Kotlinu rozšíření a potřebují vlastní import**:
  `UIApplication.registerForRemoteNotifications()` bez `import platform.UIKit.registerForRemoteNotifications`
  hlásí „Unresolved reference", přestože třída importovaná je.
- **Přečtení jinde push nezpracuje** (`READ_HISTORY` je servisní push, bez TDLib v rozšíření
  se nevyhodnotí). Proto `NotificationPresenter.ios` při běhu aplikace uklidí notifikace chatů,
  které TDLib hlásí jako přečtené, a srovná odznak (`setBadgeCount`, nepřečtené zprávy
  neztlumených chatů hlavního seznamu) — server ho nastavuje v pushi a po přečtení v aplikaci by
  zůstal starý. Servisní klíče se v popředí nezobrazují.
- **Číslo odznaku počítá TDLib** (`ChatRepository.unreadMessages`, `UpdateUnreadMessageCount`
  pro hlavní seznam, `unreadUnmutedCount`), ne součet `unreadCount` nad načtenými chaty. Hlavní
  seznam se načítá po stránkách, takže součet vynechal chaty, ke kterým se seznam ještě
  nedostal, a skákal, jak se seznam dočítal. Update chodí hned po startu (ověřeno na Androidu
  dočasným výpisem: `unread=3 unmuted=3`) a jen se zapnutou databází zpráv, jako
  `UpdateUnreadChatCount` u archivu. Totéž číslo má odznak na desktopu.
- **Vysvětlení před systémovým dotazem je společné** (`NotificationRationaleDialog`), i to, kdy se
  ukáže (`NotificationRationalePrompt`: jednou, když povolení chybí a ještě se neptalo; „Zapnout"
  i „Teď ne" si zapamatují, že se ptalo) — telefon, iOS i desktop, dřív třikrát týž kód. iOS dá
  systémový dotaz jen jednou napořád; „Teď ne" se pamatuje v `NSUserDefaults`.
- **`simctl push` rozšíření NESPUSTÍ** — vloží notifikaci přímo (v logu `mutableContent: YES`
  a žádná služba). Na simulátoru se tím ověří šablony, ťuknutí (otevře chat jen z `custom`)
  a úklid přečtených chatů; rozšíření jen skutečný push přes APNs.
- **Co poslal Telegram, se dá přečíst**: rozšíření v DEBUG buildu ukládá poslední push do
  kontejneru App Group (`push/last.json`). U prvního skutečného pushe je to jediný způsob, jak
  ověřit tvar pushe (`mutable-content`, `custom`), o kterém dokumentace mlčí.
- **Co je potřeba mimo repo:** v Apple Developer účtu zapnout Push Notifications pro App ID
  aplikace (automatické podepisování s vyplněným `TEAM_ID` založí i App ID rozšíření
  `….notifications`), vyrobit certifikát / klíč APNs a nahrát ho Telegramu v nastavení
  aplikace na my.telegram.org (tam, kde je service account pro FCM).
