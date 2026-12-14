# Desktop (JVM)

Desktopová aplikace pro macOS, Windows a Linux: `jvm()` target v `:client:shared` (source set
`jvmMain`, pod `nonDynamicThemeMain` vedle iOS) a tenký vstupní bod `:client:desktopApp`
(Compose Desktop, `compose.desktop.application`). Stejné rozdělení jako u Androidu: platformní
`actual` zůstávají ve sdíleném modulu, vstupní bod jen spouští Koin a otevírá okno.

```bash
./gradlew :client:desktopApp:run                 # ladicí běh, data v .desktop-data/
./gradlew :client:desktopApp:createDistributable # Plume.app / složka s aplikací a runtime z jlinku
./gradlew :client:desktopApp:packageDmg          # balíček pro systém, na kterém se staví (Dmg/Msi/Deb)
./gradlew :client:desktopApp:packageReleaseDmg   # totéž s AOT cache (tréninkový běh), jako release
```

## TDLib na desktopu: wrapper ji veze v jaru

`tdl-coroutines` publikuje `tdl-coroutines-jvm` s nativní TDLib pro macOS, Linux i Windows
(x64 i arm64) v jednom jaru (115 MB). Wrapper si při prvním použití sám vybere knihovnu podle
`os.name`/`os.arch`, rozbalí ji do dočasného adresáře a nahraje. Vlastní build TDLib ani fork
wrapperu tedy potřeba nejsou.

- **Jar se při buildu přepisuje** (plugin `plume.tdlib-desktop`, `TdlibJarTransform`
  v `build-logic/…/Tdlib.kt`, Gradle artifact transform na `runtimeClasspath`):
  1. **jen nativní knihovna tohoto systému a architektury** (jar spadne na ~55 MB; jpackage
     stejně cizí systém zabalit neumí),
  2. **hook `TdlibJsonRepair`** (viz níž).
- **Do 15.0.0 se macOS knihovna mimo stroj autora nenačetla.** Odkazovala absolutní cestou na
  Homebrew autora (`/opt/homebrew/opt/openjdk/…/libjvm.dylib`, `…/openssl@3/lib/libssl.3.dylib`)
  a padala na `UnsatisfiedLinkError` s jakýmkoli JDK mimo Homebrew `openjdk`. Transform proto
  přepisoval cesty (`install_name_tool` + nový ad-hoc podpis), přibaloval Homebrew OpenSSL
  a `main` ho nahrával dřív než TDLib. Nahlášeno jako
  [g000sha256/tdl-coroutines#163](https://github.com/g000sha256/tdl-coroutines/issues/163),
  **opravené v 16.0.0**: knihovna nemá jedinou závislost mimo `/usr/lib` (OpenSSL je slinkované
  staticky) a obcházka i požadavek na Homebrew `openssl@3` při buildu zmizely.
  **Při bumpu wrapperu ověřit `otool -L` nad knihovnou z jaru**: cokoli mimo `/usr/lib/`
  a `/System/` je návrat té chyby.

### Další omezení binárek wrapperu (stav 18.0.0)

- **macOS je `minos 11.0`** na arm64 i x64 (`vtool -show-build`; 16.0.0 a 17.0.0 měly 12.0,
  15.0.0 arm64 26.0 a x64 15.0). Závislosti dál jen `/usr/lib` (`libz`, `libc++`, `libSystem`).
  Nejnižší podporovaný systém teď určují jiné knihovny, viz „macOS (DMG)".
- **Linux potřebuje glibc 2.34+** (Ubuntu 22.04) a systémové `libssl.so.3`.
- **Windows** si OpenSSL a zlib veze vedle `tdjsonjava.dll` sám.

## Hook TdlibJsonRepair na JVM

Totéž co na Androidu (CLAUDE.md, „Odpovědi TDLib, které wrapper nerozebere"): za každé
`org.drinkless.tdlib.JsonClient.receive` uvnitř `dev/g000sha256/tdl/` se vloží
`TdlibReceiveHook.afterReceive`. Na Androidu to dělá AGP instrumentace, tady ASM přímo v transformu
jaru — JVM jar wrapperu na rozdíl od androidího **obfuskovaný není**. `ClassWriter(reader, 0)`
bez přepočtu rámců stačí ze stejného důvodu jako `COPY_FRAMES` na Androidu: vložené volání
bere `String?` a vrací `String?`. ASM je na classpath build skriptu díky AGP v kořenovém
`plugins {}`. Kontrola po přihlášení (`checkJsonRepairWired`) platí i tady,
`tdlibJsonRepairWired = true`.

## Data a tajemství

- **Data aplikace** jsou tam, kde je systém čeká: `~/Library/Application Support/Plume`,
  `%APPDATA%\Plume`, `$XDG_DATA_HOME/plume` (`desktopDataDirectory`). Ladicí běh z Gradle má
  vlastní `.desktop-data/` v kořeni repa (`-Dplume.dataDir`) a `isDebugBuild` (`-Dplume.debug`).
- **Klíč databáze a záznam zámku: na macOS Klíčenka přes `/usr/bin/security`**
  (`DesktopSecretStore`). Nativní `SecItem*` by chtělo JNA nebo JNI. Tajemství jde do nástroje
  **standardním vstupem** (`security -i`), ne argumentem — argumenty procesu vidí každý přes
  `ps`. Chybějící položka je návratový kód 44 (`errSecItemNotFound`).
- **Windows a Linux: soubor s právy jen pro vlastníka** — slabší než systémový trezor, klíč leží
  na tomtéž disku co databáze. DPAPI a Secret Service jsou v roadmapě.
- **Ladicí běh má vlastní položky v Klíčence** (služba s příponou `.debug`). Se společnou by
  odhlášení v jednom smazalo klíč i druhému a ten by databázi zahodil (`unlockDatabase` ji bez
  klíče nepřečte).

## Notifikace

TDLib notifikace vydává, dokud aplikace běží (push na desktopu není), a `NotificationPresenter`
je předává systému přes `DesktopNotifier`: na macOS `UNUserNotificationCenter`, na Windows
toasty WinRT (oddíl „Notifikace na Windows" níž), na Linuxu AWT `TrayIcon.displayMessage`.

```bash
./gradlew :client:desktopApp:runDistributable -PdesktopDebug   # na macOS se oznámení dají zkoušet jen takhle
```

- **`TrayIcon.displayMessage` na macOS 26 neukáže NIC.** AWT pod ním volá zastaralé
  `NSUserNotification`; volání projde bez chyby, banner ani záznam v Centru oznámení nevznikne
  (ověřeno). Na macOS proto vlastní JNI most v Objective-C (`jvmMain/objc/PlumeNotifications.m`,
  `MacNotificationCenter`), který překládá `compileMacNotifications` v `client/shared` jako
  univerzální binárku do resources `jvmMain`. Blocky i delegát jsou v Objective-C nativní,
  takže JNA ani Swift není potřeba.
- **`UNUserNotificationCenter` chce proces s vlastním `.app` balíčkem.** V holém `java`
  (`./gradlew :client:desktopApp:run`) vyhodí `NSInternalInconsistencyException:
  bundleProxyForCurrentProcess is nil` a SHODÍ CELÝ PROCES (výjimka z Objective-C se do JVM
  nepřeloží). Most se proto napřed ptá, jestli `mainBundle` končí na `.app`; v ladicím běhu
  oznámení prostě nejsou. Zkoušejí se v zabalené aplikaci: `-PdesktopDebug` zapeče do
  `Plume.cfg` ladicí vlastnosti (`plume.debug`, `plume.dataDir` = `.desktop-data/`), takže
  `runDistributable` jede nad stejnými daty a položkami v Klíčence jako `run`. Do balíčku
  k vydání to nepatří.
- **Ad-hoc podepsaná `Plume.app` povolení k oznámením dostane** — systémový dotaz se ukáže
  a po souhlasu oznámení chodí. Povolení se váže na bundle id (`eu.tintera.plume`), takže platí
  i pro ladicí balíček a přežije přestavění. Notifikace poslaná dřív, než uživatel na dotaz
  odpoví, se zahodí.
- **Aktivní okno oznámení nedostane** (`DesktopWindow.focused`, zapisuje vstupní bod). Po
  spuštění má okno fokus, takže první testovací zpráva „nepřijde" — to je správně.
- **Jiný přihlášený klient oznámení „ukradne".** Otevřený oficiální Telegram zprávu hned
  přečte, TDLib oznámení stáhne (`removedNotificationIds`) a presenter ho z Centra oznámení
  odebere dřív, než si ho člověk všimne. Před testem ostatní klienty zavřít.
- **Jedna zpráva = jedno oznámení**, seskupené po chatech (`threadIdentifier`), id
  `g<groupId>-n<notificationId>` — podle něj se ruší přesně to, co TDLib stáhne. Z dávky (start,
  návrat spojení) se ukáže jen nejnovější zpráva chatu.
- **Klik** vrátí v `userInfo` argumenty oznámení (`chat=…&topic=…`, viz „Tlačítka oznámení
  na macOS" níž), Kotlin dostane volání z vlákna `UserNotifications`
  (`AttachCurrentThreadAsDaemon`), požádá `ChatOpenRequests` a `DesktopWindow.activate()`
  vytáhne okno — i schované nebo minimalizované.
- **Příloha oznámení je KOPIE souboru**: systém soubor přílohy přesouvá do vlastního úložiště,
  takže by z TDLib zmizel. Bere se fotka ze zprávy, jinak profilovka chatu.
- **Zavření okna na macOS a Windows aplikaci neukončí**, jen okno schová (`visible = false`) —
  jinak by s posledním oknem skončily i oznámení. Na macOS ho vrací ikona v Docku
  (`AppReopenedListener`), na Windows ikona v oznamovací oblasti (oddíl „Oznamovací oblast
  a jediná instance" níž); všude klik na oznámení a další spuštění. Ukončuje Cmd+Q, resp.
  nabídka ikony. Na Linuxu zavření aplikaci ukončí.
- **Odznak** je počet nepřečtených v neztlumených chatech hlavního seznamu od TDLib
  (`ChatRepository.unreadMessages`, viz `docs/poznatky/notifikace.md`), jako na iOS: v Docku
  text (`Taskbar.setIconBadge`), na Windows overlay na tlačítku okna (oddíl „Hlavní panel
  Windows" níž). Obojí řídí `DesktopTaskbar`.
- **Tiché hodiny platí** (`supportsQuietHours = true`): oznámení přijde bez zvuku.
- **Ověřeno na macOS 26.6** (`runDistributable -PdesktopDebug`, zpráva od Notifikátora):
  banner se ukázal, klik vytáhl okno a otevřel chat. Potlačení při aktivním okně ověřené logem.
  **Neověřeno**: Windows a Linux (AWT), odznak v Docku, zavření okna a návrat z Docku,
  stažení oznámení po přečtení jinde (jen nepřímo — viz „ukradne").

### Tlačítka oznámení na macOS

Oznámení chatu má tatáž tlačítka jako toast na Windows (oddíl „Tlačítka toastu" níž): pole
„Odpovědět" s Odeslat, „Označit jako přečtené" a „Ztlumit na hodinu", podle
`ChatNotification.canReply` / `canMute`. Co se po stisku děje, je sdílené s Windows — presenter,
`NotificationActions` i rozbor `parseActivation`.

- **Tlačítka nese KATEGORIE, ne oznámení.** `UNNotificationCategory` se registruje předem
  a celá sada naráz (`setNotificationCategories` přepíše i kategorii hovoru), takže most
  registruje všechno jedním voláním `nativeSetActions`. Tlačítka zprávy se liší podle práv,
  proto čtyři kategorie (`message`, `message-reply`, `message-mute`, `message-reply-mute`)
  a oznámení si vybere tu svou. Popisky jdou do kategorie (`getString` v okamžiku registrace);
  presenter je posílá před každou dávkou a `MacNotifier` je přepíše, jen když se liší — tak se
  změna jazyka projeví u dalšího oznámení.
- **Tlačítko vrací jen svůj identifikátor**, kdežto tlačítko toastu nese vlastní argumenty.
  Oznámení proto v `userInfo` nese všechno, co by kterékoli tlačítko potřebovalo, jedním
  řetězcem ve formátu toastu (`notificationArguments`: `chat`, `topic`, `msg`, `quote`, `call`)
  a Kotlin před něj přidá `action=<identifikátor>` (`parseNotificationResponse`). Identifikátory
  tlačítek jsou proto TYTÉŽ jako hodnoty `action=` u toastu (`reply`, `read`, `mute`, `answer`,
  `decline`). Most argumentům nerozumí, jen je vrátí.
- **Oznámení ze starší verze** nesla `chatId`, `topicId` a `callId` zvlášť a v Centru oznámení
  přežijí aktualizaci; most z nich argumenty složí sám (testy `macLegacyNotificationStillOpens`).
- **Odpověď je `UNTextInputNotificationAction`**, text přichází v `UNTextInputNotificationResponse.userText`.
  Žádné tlačítko zprávy nemá volbu `Foreground`, takže okno se nevytahuje; prázdná odpověď
  se zahodí jako na Windows.
- **Kliknutí na oznámení je `UNNotificationDefaultActionIdentifier`**, ne prázdný řetězec — most
  ho převede na `null` (= otevřít chat). Zavření oznámení (`UNNotificationDismissActionIdentifier`)
  by přišlo jen s `CustomDismissAction`, kterou Plume nedává; most ho přesto zahodí.
- **Při testu zprávu „ukradne" i otevřený chat.** Kromě jiného klienta (viz výš) nevydá TDLib
  oznámení ani tehdy, když je chat otevřený v Plume samotném, nebo když ho má telefon otevřený
  na obrazovce — zpráva se rovnou přečte. Minimalizovat okno netřeba, stačí jiná aplikace
  v popředí a chat zavřený všude. Ztlumený chat (třeba po testu „Ztlumit") oznámení nedává taky.
- **Ověřeno na macOS 26.6** (`runDistributable -PdesktopDebug`, zprávy od Notifikátora):
  odpověď z pole odešla a server ji potvrdil, oznámení se stáhlo; Označit jako přečtené
  a Ztlumit na hodinu prošly (`přečten z toastu`, `ztlumen z toastu` v logu); klik na oznámení
  dál otevírá chat a vytahuje okno. **Neověřeno**: tlačítka hovoru po přestavbě mostu
  (Přijmout / Odmítnout), oznámení ze starší verze, „Neodesláno" a změna jazyka popisků.

### Notifikace na Windows

AWT `TrayIcon.displayMessage` umělo na Windows jen bublinu: nešla stáhnout po přečtení jinde,
klik otevřel poslední zobrazenou zprávu (ne tu, na kterou se kliklo), bez profilovky, bez
seskupení a bez tichého režimu (tiché hodiny tedy nefungovaly). Proto vlastní JNI most k toastům
WinRT v C++/WinRT (`jvmMain/cpp/PlumeToasts.cpp`, `WindowsToasts`, `WindowsNotifier`), stejný
přístup jako u macOS. XML toastu skládá Kotlin (`toastXml`, testy `ToastXmlTest`), most ho jen
předá systému — co se ladí, je čistá funkce.

- **Překládá ho `compileWindowsNotifications`** (MSVC z Visual Studia nebo Build Tools, najde ho
  `vswhere`; statické CRT `/MT`, takže DLL nepotřebuje VC++ Redistributable). Bez MSVC se
  lokálně přeskočí a oznámení půjdou přes AWT jako dřív; na CI (`CI`) je to chyba, ať release
  nevyjde potichu bez toastů. `windows-latest` MSVC má. DLL je pro architekturu JDK, které
  Gradle spouští (x64 / arm64), stejně jako TDLib.
- **Překládá se jako C++20.** S `/std:c++17` sáhne C++/WinRT po `<experimental/coroutine>`
  a MSVC z Visual Studia 2026 (14.51, na `windows-latest` od podzimu 2026) to odmítne chybou
  STL1011. Lokálně s VS 2022 C++17 procházelo, takže se to ukázalo až v release buildu
  `desktop-0.3.2`, který tím neprošel. Pojistka „bez MSVC na CI = chyba" přitom zafungovala:
  release nevyšel potichu bez toastů. **Pozor: CI na pull requestech nativní most nepřekládá**
  (překládá jen release z tagu), takže změna v `PlumeToasts.cpp` nebo v úloze se na CI poprvé
  přeloží až při vydání.
- **Hlavičky JNI se berou z JDK 17 toolchainu**, ne z JVM démona Gradle (`jniToolchainHome`):
  démona spuštěného z Android Studia pohání JBR, který `include/` nemá.
- **Bez zástupce ve Startu s AUMID Windows 11 toast NEVYKRESLÍ.** Aplikace z MSI není
  zabalená (MSIX) a identitu si zakládá sama. Napřed jen v registru
  (`HKCU\Software\Classes\AppUserModelId\<AUMID>` s `DisplayName`, `IconUri`,
  `CustomActivator`, jak to popisuje Community Toolkit): `Show` prošel bez chyby, toast byl
  v historii i v `wpndatabase.db` (`%LOCALAPPDATA%\Microsoft\Windows\Notifications`, tabulka
  `NotificationHandler` s typem `app:desktop` a nastavením jako Chrome), ale na obrazovce ani
  v Centru oznámení nebyl — **a nic to nehlásí**. Nepomohlo ani `SetCurrentProcessExplicitAppUserModelID`.
  Se zástupcem nesoucím `System.AppUserModel.ID` se ukázal (rozhodnuto snímky rohu obrazovky,
  kontrolou byl toast pod AUMID PowerShellu). Zástupce si Průzkumník indexuje pár sekund; toast
  hned po založení se ještě nemusí ukázat.
- **Zástupce: doplnit MSI, ne zakládat druhý.** Instalace z MSI zakládá
  `Start Menu\Programs\Plume\Plume.lnk`; `WindowsToasts.shortcut` ho najde a nativní část mu
  doplní `System.AppUserModel.ID` a `…ToastActivatorCLSID` (cíl nemění, zapisuje jen při rozdílu).
  Aktualizace MSI zástupce přepíše a aplikace ho při dalším startu doplní znovu. Bez MSI
  (rozbalená distribuce) vznikne `Programs\Plume.lnk`, ladicí běh má `Plume (debug).lnk` s cílem
  `java.exe` — spustit z něj aplikaci nejde, je jen nositel identity.
- **AUMID procesu se nastavuje stejný jako na zástupci, a to DŘÍV, než vznikne okno**
  (`nativeInit` běží ze `startKoin` přes presenter, okno až potom). Okno bez něj by neslo
  implicitní AUMID podle cesty k exe, jiný než zástupce, a na hlavním panelu by se rozešlo
  s připnutou ikonou. Ikona připnutá před touhle verzí AUMID nemá — může se ukázat dvakrát,
  než ji uživatel připne znovu. **Ladicí běh AUMID procesu NEnastavuje:** okno se zástupcovým
  AUMID dostane na hlavním panelu ikonu ZÁSTUPCE, ne svou — a ladicí zástupce míří na
  `java.exe`, takže tam byl Duke. Toastům AUMID procesu nechybí, stačí jim zástupce.
- **Registr zůstává taky** (`DisplayName`, `IconUri`, `CustomActivator`): nese název a ikonu
  v nastavení oznámení a CLSID aktivátoru.
- **Klik doručuje COM třída** (`INotificationActivationCallback`, CLSID z `CustomActivator`),
  zaregistrovaná `CoRegisterClassObject` ve vlastním vlákně, které drží MTA naživu. Windows ji
  zavolá na vlákně RPC s atributem `launch` z XML (`chat=…&topic=…`). Když aplikace neběží,
  spustí příkaz z `HKCU\Software\Classes\CLSID\{…}\LocalServer32` — `Plume.exe -ToastActivated`
  (jen zabalená aplikace; holý `java` z ladicího běhu se znovu spustit nedá). Kliknutí, které
  přijde dřív, než si ho presenter převezme, počká (`WindowsToasts.pending`).
- **CLSID se NESMÍ MĚNIT** — toasty v Centru oznámení z předchozí verze by po aktualizaci nešly
  otevřít. Ladicí běh má vlastní AUMID (`eu.tintera.plume.debug`, v nastavení „Plume (debug)")
  i CLSID, ať nepřepisuje registraci nainstalované aplikace.
- **`ToastNotifier.Setting` u nezabalené aplikace nevěřit** (bez zástupce vrátil
  `ERROR_NOT_FOUND`, ověřeno na Windows 11). Stav povolení se proto čte z registru, kam ho zapisuje Nastavení →
  Systém → Oznámení: `…\Notifications\Settings\<AUMID>\Enabled = 0` (vypnuto pro Plume)
  a `…\PushNotifications\ToastEnabled = 0` (vypnuto všechno). Windows se na povolení neptá,
  takže úvodní dialog s vysvětlením se tu neukazuje.
- **Řádek „Povolení v systému" otevírá Nastavení → Systém → Oznámení** (`ms-settings:notifications`;
  na řádek jedné nezabalené aplikace odkaz nevede). **Přes `explorer.exe`, ne `Desktop.browse`:**
  AWT `browse` otevřel `ms-settings:` v prohlížeči (u uživatele Chrome), ne v aplikaci
  Nastavení. Průzkumník předá schéma jeho handleru a je to okenní program, takže na rozdíl
  od `cmd /c start` nebliká konzole. Totéž platí pro každé další systémové schéma.
- **Historie toastů chce u nezabalené aplikace AUMID** (`History.Remove(tag, group, aumid)`,
  `Clear(aumid)`); přetížení bez něj platí jen pro MSIX. Skupina je jedna pro všechno (`plume`),
  protože presenter při rušení zná jen id; seskupení po chatech nese `<header>` v XML.
- **Tag smí mít nejvýš 64 znaků** — `g<groupId>-n<notificationId>` se vejde i s maximálními int.
- **Nevalidní XML odmítne `LoadXml` celé** (`0xC00CE553`) a toast se neukáže. Proto `toastXml`
  escapuje i apostrof a vyhazuje řídicí znaky, které XML 1.0 nepřipouští.
- **Obrázky jsou `file:///C:/…`** (`Path.toUri`; `File.toURI` dává jen jedno lomítko). Fotka ze
  zprávy jde pod text, profilovka chatu jako kulatá ikona (`appLogoOverride`, `hint-crop`).
  Kopie souboru jako na macOS potřeba není — Windows soubor nepřesouvá.
- **DLL a ikona se rozbalují do dat aplikace** (`native/plumenotifications.dll`,
  `notification-icon.png`), ne do TEMPu: nahranou DLL Windows smazat nedovolí, `deleteOnExit`
  by nezabralo a v TEMPu by s každým spuštěním přibyla kopie. Přepisují se jen, když se liší.
- **Odinstalace MSI klíče v registru nemaže** (zapisuje je aplikace, ne instalátor). Neškodí:
  bez aplikace je nikdo nečte.
- **Historie toastů NEDOKAZUJE, že se toast ukázal** (viz zástupce výš). Vypsat jde
  z PowerShellu (`[Windows.UI.Notifications.ToastNotificationManager, Windows.UI.Notifications, ContentType = WindowsRuntime] > $null`,
  pak `[Windows.UI.Notifications.ToastNotificationManager]::History.GetHistory('eu.tintera.plume.debug')`)
  a hodí se na tag, XML a stažení. Jestli toast opravdu vidět je, rozhodne až oko nebo snímek.
- **Testovací zprávy botem: diakritiku posílat ze souboru** (`--data-urlencode "text@soubor"`).
  Z příkazové řádky Git Bashe na Windows dorazí do `curl` v jiném kódování a Bot API odpoví
  „strings must be encoded in UTF-8".
- **Ověřeno na Windows 11** (ladicí běh, zprávy od testovacího bota): toast se zobrazí s názvem
  chatu a fotkou ze zprávy, tichá zpráva má `<audio silent="true"/>` (`potichu=true` v logu),
  klik otevře chat (`Klik na oznámení` v logu), přečtení na telefonu toast do 2 s stáhne. Zpráva
  v chatu otevřeném v Plume oznámení nevydá vůbec (TDLib ji odloží a zruší). Nevalidní XML
  vrátí HRESULT místo pádu. **Neověřeno**: spuštění zavřené aplikace kliknutím na toast (jen
  instalace z MSI, `LocalServer32`), doplnění AUMID do zástupce z MSI, zvuk (ověřen jen atribut
  v XML), vytažení okna dopředu, když je jiná aplikace v popředí.

### Tlačítka toastu (odpověď, přečtení, ztlumení)

Toast chatu má tytéž akce jako notifikace na Androidu: pole „Odpovědět" s Odeslat, „Označit
jako přečtené" a „Ztlumit na hodinu" (jen kde `ChatNotification.canMute`; odpověď jen kde
`canReply`). Co se děje v TDLib, je sdílené `NotificationActions` — desktop jen zapojuje.

- **Všechna tlačítka `activationType="background"`.** Nezabalená aplikace je dostane stejně
  jako klik — voláním COM aktivátoru — jen bez toho, aby Windows čekal, že vytáhne okno.
  Aktivátor rozliší akci podle `arguments` tlačítka (`action=reply|read|mute&chat=…`); klik na
  toast a hlavičku nese `launch` bez `action` a otevírá chat jako dřív, takže toasty ze starší
  verze v Centru oznámení fungují dál (`parseActivation`, testy `ToastXmlTest`).
- **Napsaný text přichází v `NOTIFICATION_USER_INPUT_DATA`** u `Activate` pod klíčem pole
  (`reply`); dřív ho most zahazoval. Most ho předá jako druhý argument `onActivated`.
- **Odeslat jde stisknout i s prázdným polem** — prázdná (i jen mezery) odpověď se zahodí.
- **Toast po stisku tlačítka zavře Windows sám**, ať akce dopadla jakkoli. Zmizení toastu tedy
  přečtení NEDOKAZUJE; pozná se na odznaku nepřečtených (`DesktopTaskbar` v logu) nebo v logu
  presenteru. Nepovedená odpověď se proto ohlásí NOVÝM toastem („Neodesláno: …"), na Androidu
  se překresluje původní notifikace.
- **Ve skupině odpověď cituje** nejnovější zprávu oznámení, v soukromém chatu nic — stejně jako
  Android (`quoteMessageId` = `messageId`, když je `senderName`).
- **Čeká se štědřeji než na Androidu** (30 s na přihlášení, minuta na potvrzení): proces se
  neuspí a nehlídá ho systémový limit příjemce. Nepotvrzenou zprávu TDLib došle sám, jen chat
  zůstane nepřečtený.
- **Popisky se překládají při zobrazení** (`getString`) — toast je hotový text v XML, po změně
  jazyka zůstanou staré toasty v původním jazyce.
- **Ověřeno na Windows 11** (ladicí běh, Plume schovaná v oznamovací oblasti): odpověď z toastu
  odešla s diakritikou, server ji potvrdil, okno zůstalo schované a chat se přečetl.
  „Označit jako přečtené" ověřil uživatel ručně (log přečtení přibyl až po tom testu).
  **Neověřeno**: Ztlumit na hodinu, toast „Neodesláno", studený start z tlačítka (MSI).

## Hlavní panel Windows

Počet nepřečtených a upozornění na novou zprávu na tlačítku okna (`DesktopTaskbar`). Stačí na
to AWT `Taskbar`: na Windows umí `ICON_BADGE_IMAGE_WINDOW` (`ITaskbarList3::SetOverlayIcon`)
a `USER_ATTENTION_WINDOW` (`FlashWindowEx`); `ICON_BADGE_TEXT` ani `ICON_BADGE_NUMBER` ne.

- **Overlay nastavený dřív, než vznikne tlačítko, Windows TIŠE ZAHODÍ.** Tlačítko vzniká chvíli
  po ukázání okna (zpráva `TaskbarButtonCreated`, kterou AWT ven nepustí). Hned po startu se
  odznak neukázal, za 1,5 s ano — ověřeno zkouškou na holém `JFrame` s AUMID procesu i bez
  něj. Po každém ukázání okna (start, návrat z oznamovací oblasti) se proto 1,5 s čeká;
  schované okno tlačítko nemá a overlay s ním zaniká.
- **Obrázek kreslíme sami, v pixelech podle měřítka obrazovky** (16 bodů × `scaleX`):
  zmenšený větší obrázek by měl rozmazané číslice. Nad 99 „99+". Písmo je Segoe UI (systém),
  ne písmo aplikace — odznak patří k hlavnímu panelu.
- **Barvy jsou `error` / `onError` motivu** (`AppIconBadgeColors`, prázdné `expect` na
  Androidu a iOS, kde odznak kreslí systém). Overlay se kreslí mimo Compose, takže barvy
  předává composable uvnitř `AppTheme`; do první kompozice motivu se overlay nekreslí.
- **Blikání jen u oznámení se zvukem a jen u viditelného okna bez fokusu.** Tiché hodiny, tichá
  zpráva i odložený chat neblikají — „potichu" znamená nerušit. Schované okno tlačítko nemá,
  upozorní toast. Bliká se jednou za dávku, ne za každý chat.
- **Ověřeno na Windows 11** (ladicí běh, snímky hlavního panelu): odznak „1" naskočil po
  startu, zpráva od bota ho zvedla na „2" a tlačítko se rozblikalo.

## Vlastní titulek okna (JBR)

Většina aplikací pro Mac pruh titulku vůbec nemá: semafory leží přímo na obsahu, v řádku
s hlavičkou (Zprávy, Mail, Finder). Plume to od přechodu na **JetBrains Runtime** dělá taky —
`DesktopTitleBar` v `jvmMain/core/platform`, zapojený ve vstupním bodu kolem `App()`.

- **Runtime je JBR 25** (`runtimeLauncher` v `desktopApp/build.gradle.kts`, `vendor =
  JETBRAINS`, foojay stáhne `jbrsdk_jcef`). Jlink z něj bere jen vyjmenované moduly, JCEF se do
  balíčku nedostane; implementace API JBR je v `java.base` / `java.desktop`, žádný modul navíc.
  Ověřeno nad `createDistributable`: zabalená aplikace hlásí „Vlastní titulek okna: true".
  JBR jde i pro `run`, takže ladicí běh vypadá stejně jako vydání.
- **API je `com.jetbrains.WindowDecorations.CustomTitleBar`** z `jbr-api` (táhne ho i
  `foundation-desktop`, v katalogu je výslovně se stejnou verzí). Okno zůstává systémové — stín,
  zaoblení, přichycení ke krajům, na Windows nabídka rozložení nad maximalizací. `undecorated`
  okno by o tohle všechno přišlo a tlačítka by se musela kreslit ručně.
- **Jen na macOS a Windows a jen na JBR** (`DesktopTitleBar.supported`). Jinde (Linux, jiné JDK
  z IDE) zůstává systémový titulek přebarvený motivem, viz další oddíl — ten na Macu a Windows
  s JBR dál běží, jen jeho titulek není vidět (vzhled okna na Macu se pořád hodí).

### Titulek jako inset, ne jako pruh

- **Výška titulku jde do UI jako horní inset** (`statusBars`, `captionBar`, `systemBars` přes
  `LocalPlatformWindowInsets`, `@InternalComposeUiApi`), stejně jako stavová lišta na telefonu.
  Obrazovky s ním počítají odjakživa, takže dialogy, prohlížeč i jeden panel na úzkém okně se mu
  vyhnou bez jediné změny.
- **Strana a šířka tlačítek je `LocalWindowControls`** (`commonMain/core/adaptive/WindowControls.kt`):
  vlevo na Macu, vpravo na Windows, šířka z `CustomTitleBar.leftInset` / `rightInset`.
  `PaneCard` podle ní pozná, jestli tlačítka leží nad jeho panelem. Panel, nad kterým nejsou,
  horní inset ZKONZUMUJE a hlavička vyjede k hornímu kraji okna.
- **Panely vedle sebe ho zkonzumují všechny** a panel pod tlačítky dá hlavičce místo vedle nich
  (`LocalWindowControlsClearance`, začátek a konec). Na Macu je to začátek seznamu: pilulka
  hledání, šipka zpět v Archivu i v Nastavení leží v jednom řádku se semafory a hlavičkou
  konverzace a karta vpravo začíná ve výšce prvního chatu. Na Windows je to konec nejpravějšího
  panelu: akce konverzace, profilu nebo podstránky Nastavení uhnou před minimalizací a zavřením.
  Úzké okno s jedním panelem taky: jediný panel je pod tlačítky a jeho hlavička jim dá místo
  (aplikace pro Mac mají semafory v řádku nástrojů i v úzkém okně). Pruh titulku zůstává jen
  obrazovkám přes celé okno mimo panely (editory) a dialogům.
- **Prohlížeč médií má lištu v řádku s tlačítky okna taky** (`FullWindowControls`
  a `Modifier.windowTitleBarPadding()` v `WindowControls.kt`): nad rozostřenou
  fotkou byl prázdný 64dp pruh se semafory a pod ním teprve křížek a název. Obrazovka
  mimo `PaneCard` si místo pro tlačítka (`LocalWindowControlsClearance`) dává sama a horní inset
  na liště nepoužije; o výšku pruhu se zmenší i místo vyhrazené nahoře pro fotku (`topInset`).
  `FullWindowControls` obaluje jen lištu: sheet otevřený z prohlížeče by zdědil místo pro
  tlačítka i do své lišty. Ztmavení pod lištami (`SystemBarShades`) s pruhem počítá dál,
  ať jsou semafory vidět i nad světlou fotkou.
- **Mini aplikace taky** (`WebAppScreen`): je přes celé okno mimo panely, takže lišta s křížkem
  a jménem bota stála pod prázdným pruhem se semafory. `TopAppBar` v `FullWindowControls`
  a s tlačítky okna přes obsah `windowInsets = WindowInsets(0)` (na telefonu dál
  `TopAppBarDefaults.windowInsets`); strana tlačítek se za běhu nemění, takže se inset lišty
  nevyměňuje. Kdo přidá další obrazovku přes celé okno s `TopAppBar`, udělá totéž.
- **Stránky z menu účtu přes celé okno taky** (Moje příběhy, Fotky a videa, Rozkoukaná videa,
  `@ShellEntry(pane = EntryPane.None)`): nejsou v `PaneCard`, takže jim inset titulku nikdo
  nezkonzumoval a nadpis stál pod prázdným pruhem, kdežto Přehled kanálů (seznamový panel) ho
  měl v řádku s tlačítky. `AccountTopAppBar(fullWindow = true)` udělá totéž co mini aplikace.
  Ověřeno na Windows ve všech třech.
- **Sbalený seznam chatů (jen avatary) je užší než semafory**, vedle nich se nic nevejde:
  `Modifier.belowWindowControls()` ho odsadí pod ně o výšku titulku
  (`WindowControlsClearance.height`). Bez toho ležely semafory přes avatar účtu.
- **Místo dávají sloty lišty, ne `windowInsets`**: `WindowControlsSpace` v `navigationIcon`
  a `WindowControlsEndSpace()` na konci `actions`. Inset by u `LargeFlexibleTopAppBar` odsunul
  i velký nadpis pod řádkem s tlačítky a vodorovný inset okna by dostal i obsah Scaffoldu
  (`contentWindowInsets`) — celý panel by uhnul. **Má je KAŽDÁ horní lišta z material3**
  (`verifyWindowControls`), i u obrazovek přes celé okno, kde nezaberou nic: na Windows by lišta
  bez místa schovala akce pod zavírací tlačítko, kde nejdou kliknout, a na Macu ani na telefonu
  by to nikdo nepoznal. Vlastní hlavičky bez `TopAppBar` (hledání v konverzaci, kalendář zpráv)
  si místo dávají ručně a kontrola je nevidí.
- **Rozvržení pro Windows jde vyzkoušet na Macu**: `./gradlew :client:desktopApp:run
  -PwindowControlsPreview=windows` počítá s tlačítky vpravo (3 × 46 dp jako Windows 11), i když
  systém kreslí semafory vlevo přes pilulku. Ověřeno tak, že ⋮ v hlavičce konverzace končí
  ~159 b od pravého kraje (138 tlačítka + okraj lišty).
- **Šířka na Macu je `leftInset` − 24 dp.** JBR v něm má i okraj ZA semafory (při výšce 64 vrací
  104) a lišty mají vlastní odsazení začátku. Cíl je ~20 b od zeleného semaforu k VIDITELNÉMU
  tvaru, jako ve Zprávách. Napřed se ubíralo 16 a měřilo se k pilulce hledání (plocha začíná na
  kraji, 22 b); holá ikona má ale v tlačítku 8 dp vzduchu, takže přepínač seznamu a šipky zpět
  stály 29 b od semaforu a uživateli to připadalo daleko. Teď ikona 21 b (glyf na 99 b, semafor
  končí na 78 b) a plocha si přidá `FilledShapeGap` (8 dp): `WindowControlsSpace(extra = …)`
  v hledání v konverzaci, okraj pilulky `HEADER_EDGE` v seznamu chatů. Pole rozbaleného hledání
  stojí 18 b za semaforem. Změřeno ze snímků okna (`app_screenshot`, body = dp). Pilulka v úzkém
  okně bez přepínače a hledání v konverzaci jen přeložené.
- **Popup přes pilulku potřebuje `overTitleBar()`** (`core/ui/MenuPopup.kt`): popup na desktopu
  respektuje insety okna (`usePlatformInsets`) a nesmí nad titulek, takže rozbalené hledání sjelo
  o 64 dp níž a pod pilulkou zůstalo druhé pole. Totéž `FullScreenDialog` (obsah si insety bere
  sám).
- **Nabídky insety okna nerespektují** (`MenuPopupProperties` na JVM má `usePlatformInsets =
  false`). S insety bral popup za horní kraj okna spodek titulku a M3 k tomu drží nabídku 48 dp
  od kraje (`verticalMargin` v `DropdownMenuPositionProvider`). Nabídka od kotvy v řádku
  titulku (menu účtu, ⋮ v hlavičce konverzace) proto začínala až 64 + 48 dp od horního kraje
  okna, asi o 60 b pod kotvou. Výpočet polohy v Compose (`positionWithInsets`) je přitom
  v pořádku: kotvu posune o inset a výsledek vrátí. Ze 48 dp nabídka nedosáhne ani na semafory,
  které končí v půlce titulku. Bubliny (`TooltipBox`) mají výchozí vlastnosti a insety
  respektují dál; okraj od kraje nemají, takže je to neposouvá.
- **Skupiny nabídky pod myší tvar nemění** (`menuGroupShape` v `core/ui/ExpressiveMenu.kt`).
  M3 Expressive dává skupině, nad kterou myš byla a odjela, „neaktivní" tvar (všechny rohy
  8 dp). Spodní skupina se tak při přejetí zaoblila a po odjetí zhranatěla, kdežto horní, kam
  myš od kotvy často nevjede, zůstala kulatá. Na dotyku hover není, takže se to ukázalo jen
  na desktopu.
- **Stín skupin potřebuje místo uvnitř rolování** (`menuScroll()` přidává svislé odsazení):
  `verticalScroll` ořezává ve směru rolování, takže stín horní skupiny nahoře a spodní dole
  končil rovnou hranou, kdežto po stranách byl.
- **Výška je 64 dp na Macu i na Windows**, tedy výška hlavičky: semafory i symboly tlačítek
  Windows (JBR obojí centruje na výšku titulku) leží uprostřed řádku s hlavičkou konverzace.
  Windows měly dřív 40 dp jako IDE od JetBrains, ať tlačítka nejsou „sloupy"; jenže pak seděla
  nad řádkem hlavičky o ~12 px výš než ikony hovoru a ⋮ a trčela z něj (hlášeno uživatelem).
- **Tlačítka Windows nejdou posunout, zmenšit ani zaoblit.** JBR (`CustomTitleBar.putProperty`,
  jbr-api 1.10.1) umí jen `controls.visible`, `controls.width` (šířka celého bloku),
  `controls.dark`, `controls.rtl` a barvy `controls.<foreground|background>.<normal|hovered|
  pressed|disabled|inactive>`. Tlačítka jsou vždy vysoká jako titulek, v pravém horním rohu.
  Vlastní tlačítka v Compose (`controls.visible = false`) by přišla o nabídku rozložení
  Windows 11 nad maximalizací — hit test JBR zná jen titulek / obsah, ne tlačítko maximalizace.
- **Barvy tlačítek Windows jdou z motivu** (`DesktopTitleBar.controlsColor` = `onSurface`, plní ho
  `WindowTitleBarAppearance`): symboly v barvě popředí, podklad po najetí 8 % a po stisku 12 %
  popředí (stavová vrstva M3), v klidu průhledný, ať prosvítá panel pod nimi. Podklad po najetí
  je kvůli výšce 46 × 64, ale vidět je jen pod myší.
- **Na celé obrazovce je inset nula** (`DesktopWindow.fullscreen`): titulek tam není, na Macu
  sjede jen s lištou nabídek přes obsah, jako u ostatních aplikací.

### Měřítko rozhraní a titulek

Měřítko rozhraní (`UiScaled`, viz `nastaveni.md`) mění `LocalDensity`, takže **dp obsahu
přestanou být body AWT**, ve kterých počítá JBR. `DesktopTitleBar.Content` proto leží UVNITŘ
`UiScaled` a čte `LocalUiScale`:

- **Výška titulku = 64 dp × měřítko v bodech** (`titleBar.height`). Hlavička je 64 dp obsahu;
  s titulkem pořád 64 bodů by při 80 % ležely semafory a tlačítka Windows pod středem řádku
  s hlavičkou. Výška v pixelech pro inset a hit test (`heightPx`) jde z přeškálované hustoty
  a s titulkem tak sedí sama.
- **Šířka tlačítek se dělí měřítkem** (`leftInset` / `rightInset` jsou body). Na Macu se ubírá
  `MAC_CONTROLS_TRIM` až po převodu — je to mezera v dp obsahu k ikoně, která se škáluje s ním.
- **Změna měřítka za běhu titulek nastaví znovu** (klíč `LaunchedEffect`), stejně jako změna
  motivu.

### Tah oknem a klik v pruhu titulku

**Na Macu tah oknem začíná jen náš kód, ne JBR** (`macTitleBarGestures` v `DesktopTitleBar`,
most `MacTitleBar.startDrag` → `nativeStartDrag` v `PlumeWindow.m`). JBR na každou událost
dostane „obsah" (`forceHitTest(true)`) a sám nikdy netáhne. Na Windows (a na Macu bez nativní
knihovny) rozhoduje JBR podle odpovědí na jednotlivé události (`jbrHitTest`).

- **Proč ne JBR na Macu — dvakrát to nevyšlo.** Tah začíná v `AWTWindowDragView`
  (`AWTWindow.m`, větev `jbr25`): při prvním `mouseDragged` přečte pole
  `Window.customTitleBarHitTest` na vlákně AppKitu. Stisk v tu chvíli často ještě čeká ve frontě
  AWT, takže pole drží odpověď na PŘEDCHOZÍ zpracovanou událost. Napřed se hlásil titulek / obsah
  po událostech (ladicí log ukázal stisk správně jako titulek, a okno se nehnulo); pak navíc
  „titulek" pod pruhem a záloha naším mostem, když okno po prahu stálo. Ve vydání 1.2.17 to
  hlásil uživatel: tah za prázdné místo chodil jen někdy (první ano, druhý ne) a za název chatu
  okno někdy uskočilo tak, že kurzor skončil uprostřed okna. Uskočení je dvojí začátek tahu:
  JBR tah začal a záloha (`window.location` se během tahu v AWT nemění, takže „okno stojí")
  zavolala `performWindowDragWithEvent` znovu s událostí v souřadnicích okna PŘED tahem.
- **Rozhodnutí v Compose zná stisk i to, kdo si ho vzal.** Stisk v pruhu (levým tlačítkem)
  a pohyb přes práh začne tah: prázdné místo po 2 dp (má působit jako systémový titulek), prvek
  (tlačítko, avatar, ikona hledání, název chatu) po 6 dp, jako tlačítka nástrojové lišty
  aplikací pro Mac — stisk bez pohybu je klik, s pohybem tah oknem a prvek o klik přijde (kořen
  mu spotřebuje pohyby i puštění v průchodu `Initial`, `clickable` se zruší).
  - **Okno posouvá náš nativní kód sám, ne systémový tah** (`PlumeMoveWindowWithMouse`
    v `PlumeWindow.m`): lokální hlídač `NSEvent` si u každého stisku zapamatuje polohu myši
    a okna, a jakmile Compose tah ohlásí, s každým `LeftMouseDragged` okno posune tak, aby
    místo stisku zůstalo pod kurzorem (titulek ne pod lištu nabídek). Puštění tah ukončí.
    Hlídač se instaluje předem (`MacTitleBar.prepareDrag` při nastavení titulku), jinak by
    prvnímu tahu chyběl stisk. Přichytávání ke krajům ani přetažení na jinou plochu to nemá.
    Okno se chytí v místě stisku, i když tah začne až po prahu.
  - **`performWindowDragWithEvent` z naší strany na trackpadu nefunguje — dvakrát to
    nevyšlo.** Vydání 1.2.18 bralo `NSApp.currentEvent` v bloku na hlavní frontě (jako
    `drag_window` v knihovně tao), vývojová verze pak volala tah přímo při zpracování
    nejbližšího `LeftMouseDragged` v okně. V obou se tah trackpadem chytil jen ob jeden
    a okno pokaždé poskočilo, kdežto myší z computer-use prošel vždycky. Log z tahů uživatele
    ukázal, že se systémový tah volal správně, se zpracovávaným tahem myši v našem okně —
    a okno se pak chytilo v místě PŘEDCHOZÍHO tahu (stisk na x 748, kurzor pak stál v okně na
    1080, kde byl minulý stisk na 1098). Systémový tah si kotvu bere ze stisku, kterým tah
    oknem začínal, a náš stisk pro něj byl obsah. Uživatel to popsal přesně: „jako by
    předchozí pozice byla ta, kterou to táhnu teď". Vlastní posun prošel na trackpadu
    každým tahem (devět po sobě, odchylka na konci tahu nejvýš ~3 b).
- **Textové pole si tah nechá a pozná se podle kurzoru**: pole si nastavuje textový kurzor
  (`pointerHoverIcon`) už při najetí, takže při stisku ho má komponenta okna (`SkiaLayer`)
  z události AWT. Výběr textu myší v poli hledání chatů (leží v pruhu) oknem nehne.
  **Podle toho, jestli pohyb spotřeboval prvek, to rozlišit nejde**: ikona hledání v seznamu
  chatů pak oknem nehnula, pohyby spotřebovala lišta s hledáním kolem ní (táhnout jde i za ni).
- **Tah oknem obsah nevidí.** Během tahu chodí pohyby myši dál i do Compose (okno jede za
  kurzorem, ale ne přesně) a lišta s hledáním v seznamu chatů (`enterAlways`) se tahem odsunula.
  Nad vyscrollovaným seznamem se pak už nevrátila: nad seznamem nebylo za co chytit a semafory
  ležely přes první chat. Po stisku na prázdném místě pruhu se proto pohyby spotřebují už od
  stisku, na prvku od začátku tahu.
- **Stav se nuluje při každém stisku a při pohybu bez stisknutého tlačítka.** Puštění po tahu
  oknem dorazit nemusí a zaseknutý tah by spotřebovával i najetí myší.
- **Dvojklik na pruh dělá taky most** (`nativeTitleBarDoubleClick`, podle
  `AppleActionOnDoubleClick` jako JBR): JBR ho dělal jen tam, kde o pruhu rozhodoval on.
  Pozná se z `clickCount` události AWT u puštění.
- **Na Windows** se JBR ptá na každou událost (`forceHitTest`) a odpověď dává kořen v průchodu
  `Main`: spotřebovaný stisk = obsah až do puštění, nespotřebovaný v pruhu = titulek. Funguje to,
  protože Compose zpracuje událost synchronně uvnitř posluchače AWT — stejně to dělal Jewel,
  než přešel na ručně hlášené oblasti (`clientRegion`). Prvky v pruhu tam táhnout nejde.
- **Myš z computer-use o trackpadu nic neříká.** Tah systémovým `performWindowDragWithEvent`
  s ní prošel pokaždé, uživateli na trackpadu jen ob jeden a s poskočením (1.2.18). Ověření
  tahu oknem patří i na trackpad; s ladicím logem (poloha myši a okna na začátku a konci
  tahu) se z pár uživatelových tahů pozná víc než z desítek syntetických.
- **Syntetický tah na pozadí okno neposune ani tam, kde to funguje** (computer-use `app_drag`,
  událost poslaná procesu): `performWindowDragWithEvent` chce skutečnou myš. Ověřuje se přes
  celou obrazovku (`left_mouse_down` / `mouse_move` s krátkými pauzami / `left_mouse_up`)
  a posun okna se měří z `app_list_windows`. Tah nahoru nad plochu computer-use zastaví
  s ještě stisknutým tlačítkem — táhnout po malých krocích, ať kurzor zůstává nad oknem.
  **Vždycky víc tahů po sobě**: chyba z 1.2.17 se ukázala až druhým tahem.
- **Popup a dialog jsou jiná vrstva** a přes kořen nejdou (nabídka u horního kraje okna jde
  normálně kliknout).
- Ověřeno na macOS 27.2 v ladicím běhu skutečnou myší, s měřením polohy okna: tři tahy po sobě
  za mezeru v hlavičce seznamu (okno jede s kurzorem, odchylka ~3 b), tah za prázdnou hlavičku
  konverzace, dva tahy po sobě za název chatu (bez profilu; klik profil otevře), tah za ikonu
  hledání (hledání se neotevře), výběr textu tahem v poli hledání (okno stojí), dvojklik na pruh
  zvětší okno na celou plochu. Dřív (macOS 26.6): ⋮ v pruhu otevře nabídku, zelený semafor
  přepne na celou obrazovku a zpět, zúžení a rozšíření okna přes práh dvou panelů.
  **Windows ověřené není** — tlačítka okna, jejich barvy podle motivu (`controls.dark`)
  a klik do pilulky hledání, která tam leží v pruhu titulku. Rozložení hlaviček vpravo je
  ověřené jen náhledem na Macu (`-PwindowControlsPreview=windows`).

## Titulek okna v barvách motivu

Na Macu a Windows s JBR ho nahrazuje vlastní titulek (předchozí oddíl); tohle je cesta pro Linux
a jiné JDK. Bílý systémový titulek nad tmavou aplikací byl nejrušivější prvek okna. `WindowTitleBarAppearance`
(expect v `Theme.kt`, reálně jen `jvmMain`) volá `AppTheme` se ZVOLENÝM motivem, ne se systémovým.

- **Tmavý režim titulku** (`DWMWA_USE_IMMERSIVE_DARK_MODE`) nastavuje knihovna platformtools
  (`setWindowsAdaptiveTitleBar`). Podle něj systém kreslí tlačítka okna.
- **Barvu titulku a textu** (`DWMWA_CAPTION_COLOR` 35, `DWMWA_TEXT_COLOR` 36) nastavujeme sami
  přes JNA na plochu okna (`surfaceContainer`, na ní leží seznam) a `onSurface`. Samotný tmavý
  titulek je neutrálně šedý (#202020) a vedle tónované palety působil jako cizí pruh. Atributy
  zná až Windows 11; na Windows 10 volání vrátí chybu a zůstane jen tmavý titulek.
- **Barva je z CÍLOVÉHO schématu**, ne z prolínaného — DWM se nevolá v každém snímku přechodu,
  titulek přeskočí na novou barvu hned.
- **Okno si bere z `DesktopWindow.window`** (zapisuje vstupní bod), protože `AppTheme` je
  v `commonMain` a k `ComposeWindow` nedosáhne.
- **macOS: vlastní most do AppKitu** (`MacTitleBar`, `jvmMain/objc/PlumeWindow.m`, v téže
  knihovně jako notifikace, nahrává ji `MacNative`). Oknu nastaví `appearance` (Aqua / DarkAqua
  podle ZVOLENÉHO motivu, za běhu), `titlebarAppearsTransparent` a `backgroundColor` = plocha
  okna; průhledný titulek pak ukáže barvu pozadí okna. Text titulku si barví systém podle
  vzhledu, `content` se na Macu nepoužije.
  - **Proč ne vlastnosti `apple.awt.*` na `JRootPane`**: vzhled jednoho okna
    (`apple.awt.windowAppearance`) má jen JetBrains Runtime, Adoptium 17 ani 25 ne (ověřeno ve
    zdrojích `CPlatformWindow`). Barvu titulku nenastaví žádná.
  - **Okno se hledá podle titulku** v `NSApp.windows`: ukazatel na `NSWindow` drží
    `sun.lwawt.macosx.CPlatformWindow` a bez `--add-opens` se k němu nedosáhne. Přejmenování
    okna za běhu by vazbu rozpojilo.
  - **`NSWindow` vzniká až při prvním zobrazení** (spuštění schované po přihlášení ho nemá),
    proto `MacTitleBar` čeká na `windowOpened`. Na okno se sahá jen z hlavního vlákna AppKitu
    (`dispatch_async`), fronta událostí AWT je jiné vlákno.
  - `setMacOsAdaptiveTitleBar()` ve vstupním bodu zůstává: drží titulek podle systému do
    chvíle, než ho přebarví motiv — jinak by při startu v tmavém systému krátce svítil bílý.
  - Ověřeno na macOS 26.6 v ladicím běhu, světlý i tmavý motiv (změřeno ze snímku: titulek
    #E7EFF8 = `surfaceContainer`).
- **Přihlašovací obrazovka leží na `surfaceContainer`**, ne na `surface`: titulek má barvu plochy
  okna (`surfaceContainer`, seznam chatů), a nad přihlášením na `surface` byl vidět jako pruh
  (#E7EFF8 nad #F6FAFF). Blok s telefonem je proto `groupRow` jako skupiny
  v Nastavení, stejně jako na změně čísla a u nového kontaktu.
- Ověřeno na Windows 11 v tmavém motivu: titulek splývá s plochou okna.

## Oznamovací oblast a jediná instance

Na Windows zavření okna schová aplikaci do oznamovací oblasti (`DesktopTrayIcon`,
`desktopClosesToTray`), jako Telegram Desktop. Bez toho by s oknem skončily i toasty.

- **Vlastní AWT `TrayIcon`, ne `Tray` z Compose.** `Tray` hlásí jen `ActionListener`, a ten na
  Windows znamená DVOJKLIK; ikona se tam ale otevírá jedním kliknutím. Popisky se mění
  s jazykem aplikace bez nové ikony (`setLabels`).
- **Nabídka je nativní menu Windows (`WindowsTrayMenu`, JNA nad user32), ne AWT `PopupMenu`.**
  AWT si položky kreslí sám (owner-draw), takže jeho nabídka vypadala jako z Windows 95 a motiv
  systému ji minul; `TrayIcon` jinou nabídku neumí, a ani `Tray` z Compose. Ikona proto nabídku
  nemá a po puštění pravého tlačítka se zavolá `TrackPopupMenuEx` (`TPM_RETURNCMD`) na vlastním
  vlákně se skrytým oknem: funkce blokuje ve vlastní smyčce a vlastník musí patřit témuž vláknu.
  Okno musí jít do popředí (`SetForegroundWindow`), jinak nabídka po kliknutí jinam nezmizí,
  a po zavření patří `WM_NULL` (oboje z dokumentace funkce). „Otevřít" je tučně
  (`SetMenuDefaultItem`) — tutéž akci dělá kliknutí na ikonu. AWT `PopupMenu` zůstává jako
  záloha, kdyby se user32 nenačetla. Ověřeno na Windows 11: nabídka vypadá jako systémová.
- **Tmavá nabídka podle motivu aplikace** jde jen přes nedokumentované exporty uxtheme podle
  pořadového čísla (135 `SetPreferredAppMode` s ForceDark / ForceLight, 136 `FlushMenuThemes`,
  133 `AllowDarkModeForWindow`), jako v Notepad++ nebo Windows Terminalu. Pod 135 je až od
  buildu 18362 (Windows 10 1903) tahle funkce, proto kontrola buildu přes `RtlGetVersion`
  (`os.version` hlásí i na Windows 11 jen „10.0"). Motiv hlásí `WindowTitleBarAppearance`
  (`DesktopTray.dark`); dokud okno nic neohlásilo (start do oznamovací oblasti), jde nabídka
  podle systému.
- **Jen Windows.** macOS má Dock a Linux oznamovací oblast mít nemusí (GNOME bez rozšíření)
  — schované okno by nešlo vrátit. Linux dál
  zavřením končí. AWT notifikace (`TrayNotifier`, Linux a Windows bez knihovny toastů) bere
  ikonu aplikace, je-li, ať v oblasti nevisí dvě.
- **Jediná instance** (`DesktopInstance`, volá se jako úplně první věc v `main`). S aplikací
  v oznamovací oblasti se ze Startu spouští znovu běžně a druhý proces by narazil na zamčenou
  databázi TDLib. Druhý proces požádá první o okno a skončí. Zámek je `FileLock`
  (`instance.lock` v datech aplikace) — ten po pádu uvolní systém, kdežto pouhá existence
  souboru by po pádu blokovala navždy. Žádost jde po loopbacku na port z `instance.port`
  s náhodným tokenem: port vidí každý místní proces, token jen uživatel s přístupem k datům.
  Ladicí běh má jiný adresář dat, takže vedle instalace běžet může.
- **Ladicí běh je označený** (`DesktopDevMark`): „Plume (dev)" v titulku okna a v popisku
  v oznamovací oblasti a oranžová tečka v rohu ikony na hlavním panelu i v oznamovací oblasti.
  Ladicí běh a nainstalovaná aplikace běží vedle sebe se stejným oknem a stejnou ikonou, takže
  se testovalo v té špatné. Rozhoduje `plume.debug` (nastavuje ho `run` a `-PdesktopDebug`),
  nainstalovaná aplikace se nemění. Toasty Windows nesou dál ikonu bez tečky.
- **Okno vytažené na žádost druhé instance dostane fokus** (ověřeno: `GetForegroundWindow` po
  druhém spuštění). Windows ho povolí, protože popředí právě drží spouštěný proces.
- **Schované nebo minimalizované okno = aplikace v pozadí** (`AppForeground` = `DesktopWindow.shown`;
  dřív desktop hlásil popředí pořád). Volba `online` se vypne — server nás přestane vidět online
  a telefon zase upozorňuje (TDLib oznámení odkládá, dokud je účet online jinde) — zámek
  aplikace se po zvolené době zamkne a návrat do popředí obnoví spojení jako na Androidu
  (v logu „Návrat do popředí, obnovuji spojení"). Fokus o popředí nerozhoduje, jen
  o oznámeních: okno vedle jiného je pořád vidět. Platí i pro macOS (schování do Docku).
- **Ověřeno na Windows 11** (ladicí běh): `WM_CLOSE` okno schová a proces běží dál, druhé
  spuštění skončí za pár sekund a okno první instance je vidět a v popředí, návrat do popředí
  v logu. **Neověřeno**: macOS (popředí podle schovaného okna), instalace z MSI.

## Poloha a velikost okna

Hlavní okno se otevře, kde a jak velké bylo naposledy (`DesktopWindowBounds`,
`window.properties` v datech aplikace vedle `instance.lock`; testy `DesktopWindowBoundsTest`).
Dřív to bylo pokaždé 1200 × 800 tam, kam ho dal systém.

- **Uložená poloha se ověří proti dnešním monitorům** (`fitted`): okno zůstane, když z něj
  je na některém monitoru vidět aspoň 100 × 100 bodů; jinak polohu vybere systém. Velikost se
  vejde do pracovní plochy monitoru (bez hlavního panelu a Docku) a přečnívající okno se posune
  dovnitř. Okno uložené na odpojeném druhém monitoru by se jinak otevřelo mimo dosah.
- **Maximalizované okno si pamatuje velikost PŘED maximalizací** a příznak; po spuštění se
  maximalizuje a zmenšení ho vrátí tam, kde bylo. Minimalizace se neukládá.
- **Ukládá se se zpožděním půl vteřiny** (`debounce`): tah oknem pošle desítky změn.
- **Souřadnice jsou logické body AWT**, tedy `dp` v Compose; na Retině se nepřepočítávají.
- **Ověřeno na macOS** (ladicí běh, `.desktop-data/window.properties`): poloha a velikost ze
  souboru se po startu skutečně použily (`CGWindowListCopyWindowInfo`, okno 900 × 888 na
  53 / 103 i po restartu), změna okna se uložila, poloha `x = 5000` (mimo monitor) skončila na
  místě od systému a `maximized = true` otevřelo okno přes celou plochu se zachovanou původní
  velikostí v souboru. **Neověřeno**: Windows, Linux a víc monitorů naživo (jen testy).

## Jazyk aplikace

Desktop systémový výběr jazyka pro jednu aplikaci nemá, a tak ho drží aplikace sama
(`DesktopAppLanguage`, řádek Jazyk v Nastavení jako na Androidu). Volba je v souboru `language`
v datech aplikace a v `main` se nastaví jako výchozí `Locale` JVM dřív, než se přečte první text
— z něj čtou Compose Resources v kompozici (`Locale.current`) i mimo ni (oznámení, ikona
v oznamovací oblasti, nabídka v liště macOS).

- **Po změně se obsah okna skládá znovu** (`key` nad `DesktopAppLanguage.changes` v `Main.kt`,
  kolem `App`, nabídky v liště a ikony v oznamovací oblasti). Jazyk se v kompozici čte jen při
  skládání a prostředí prostředků (`LocalComposeEnvironment`) je interní, zvenku nejde přepsat.
  Nová kompozice přijde o stav obrazovek — aplikace skončí na seznamu chatů, ne v Nastavení.
  U volby, která se mění jednou za čas, je to přijatelné; okno samo zůstává (poloha, velikost).
- **Jazyk systému se zachytí dřív, než ho volba přepíše** (`systemLocale`), aby „Podle systému"
  šlo vrátit bez restartu.
- **Ověřeno na macOS** (ladicí běh, systém česky): uložená angličtina platila od startu
  (seznam chatů, prázdný panel i nabídka „Chats" v liště), „Podle systému" v Nastavení přeložilo
  okno i lištu zpátky do češtiny hned a soubor s volbou smazalo. **Neověřeno**: Windows
  a Linux, oznámení v jiném jazyce, než má systém.
- **UI testy v `jvmTest` kreslí v jazyce STROJE**, protože výchozí `Locale` JVM bere systém.
  `DiceStakeLabelTest` čekal anglické „Stake 1.5 TON" a na Macu v češtině padal (kreslilo se
  „Vsazeno 1,5 TON") i na čistém `main`. Test, který porovnává vykreslený text, si jazyk
  nastaví sám (`Locale.setDefault` v `@BeforeTest`, v `@AfterTest` vrátit — testy běží v jednom
  JVM), nebo očekávaný text přečte přes `getString` (`ActionMenuTest` u „Další"; české
  popisky položek mu předává sám test, takže prochází v obou jazycích). Ověří se během celého
  testu v angličtině: `JAVA_TOOL_OPTIONS="-Duser.language=en -Duser.country=US"` před
  `./gradlew … --rerun`.

## Spouštění po přihlášení (Windows)

Push na desktopu není, oznámení chodí jen tehdy, když Plume běží — po restartu počítače by
nepřišlo nic, dokud ji člověk sám neotevře. Nastavení → Notifikace → Na pozadí → „Spouštět po
přihlášení" (`LaunchAtLogin`, na mobilech a zatím na macOS a Linuxu `supported = false`).

- **Záznam v `HKCU\Software\Microsoft\Windows\CurrentVersion\Run`**, hodnota `Plume` (ladicí
  balíček `Plume (debug)`, ať nepřepíše instalaci), příkaz `"…\Plume.exe" --autostart`. Totéž
  místo ukazuje Nastavení Windows → Aplikace → Po spuštění.
- **Vypnutí z Windows se nezapisuje do `Run`**, ale do `Explorer\StartupApproved\Run`: binární
  hodnota, lichý první bajt = vypnuto. `nativeCommand` takový záznam bere jako vypnutý;
  zapnutí v Plume příznak smaže, ať platí. Stav drží systém — čte se při každém návratu na
  obrazovku a po zápisu se čte zpátky, ukazuje se, co v registru opravdu je.
- **`--autostart` = okno rovnou schované** v oznamovací oblasti (`DesktopStartup.startsHidden`),
  po přihlášení nemá nic vyskakovat. Argument dojde i do procesu-potomka spouštěče jpackage.
- **Jen spouštěč z balíčku** (`WindowsNative.launcher`): holá `java` z `run` se znovu spustit
  nedá, v ladicím běhu z Gradle se přepínač neukazuje. Vyzkoušet jde přes
  `runDistributable -PdesktopDebug`. Cesta v záznamu se při každém startu opraví
  (`refreshCommand`), kdyby se aplikace přeinstalovala jinam.
- **Registr zapisuje nativní most** (`PlumeToasts.cpp`, `WindowsStartup`), ne `reg.exe`:
  konzolový proces spuštěný z okenní aplikace může bliknout oknem. Knihovnu nahrává
  `WindowsNative` odděleně od toastů — čtení stavu nesmí zakládat registraci toastů ani sahat
  na zástupce ve Startu.
- **Cesty k registru v C++ se zdvojenými lomítky, a hlídá to `/we4129`.** Kód zapsaný přes
  heredoc v Git Bashi přišel o zdvojení: `L"Software\Microsoft\…"` se přeložilo jako
  `SoftwareMicrosoft…` (neznámé escape sekvence = písmeno) a záznam skončil v nesmyslném klíči
  `HKCU\SoftwareMicrosoftWindowsCurrentVersionRun`. Přepínač se přitom tvářil zapnutě, protože
  čtení šlo do téhož špatného klíče. MSVC na to jen varoval (C4129); `/we4129` z toho dělá
  chybu. Zdrojáky s lomítky se proto píšou nástrojem pro soubory, ne heredocem.
- **`-PdesktopDebug` zapisoval do `Plume.cfg` cestu se zpětnými lomítky** a jpackage je v ní
  bere jako escape: z `C:\Develop\telegram\.desktop-data` bylo `C:Develop<tab>elegram…`.
  Teď `invariantSeparatorsPath`. A **`DesktopInstance` bral chybu zámku za „už běžím"** —
  s nesmyslnou cestou aplikace tiše skončila s kódem 0. Teď rozlišuje `null` (zámek drží jiný
  proces) od výjimky (zámek nejde založit — běží se bez něj).
- **Ověřeno na Windows 11** (`runDistributable -PdesktopDebug`): přepínač zapsal správný záznam,
  spuštění jeho příkazem otevřelo Plume se schovaným oknem (`IsWindowVisible = false`).
  **Neověřeno**: skutečné přihlášení do Windows, instalace z MSI.

## Záznamy o pádech (logy)

Desktop nemá Crashlytics (Firebase pro JVM neexistuje) a zabalená aplikace nemá konzoli, takže
pád dřív nezanechal žádnou stopu. `DesktopLogs` (`:client:core`, jvmMain) proto píše do složky
`logs` v datech aplikace (`~/Library/Application Support/Plume/logs`, `%APPDATA%\Plume\logs`,
`~/.local/share/plume/logs`; ladicí běh `.desktop-data/logs`). Nikam se neodesílá: uživatel
otevře složku z **O aplikaci → Záznamy aplikace** (otevře ji s nejnovějším záznamem o pádu
vybraným) a soubor pošle sám.

- **`plume.log`** — Kermit od `Info` výš přes TÝŽ `CrashlyticsLogWriter` jako na mobilech
  (`createCrashReporter` na JVM vrací `DesktopLogs.reporter`), u `logger.e` s výjimkou i stack
  trace. Nad 2 MB se přesune do `plume.1.log`. Každý řádek se hned `flush`uje — před nativním
  pádem by jinak poslední řádky zůstaly v bufferu.
- **`crash-<čas>.txt`** — nezachycená výjimka (`Thread.setDefaultUncaughtExceptionHandler`):
  verze, systém, vlákno, stack trace a posledních 300 řádků logu. Chybu z okna Compose to chytí
  taky: výchozí `WindowExceptionHandler` (1.13) ukáže dialog s chybou, okno zavře a výjimku hodí
  dál; na vlákně AWT ji pak dostane výchozí handler (ověřeno `javap` nad
  `DefaultWindowExceptionHandlerFactory` a pádem z `LaunchedEffect` v okně).
- **`tdlib.log`** — log TDLib (úroveň 2: varování a chyby), v zabalené aplikaci i celý `stderr`
  procesu (`redirect_stderr`): výpis JVM o nativním pádu, stack trace tištěné Javou, fatální
  hláška TDLib před `abort()`. Wrapper log TDLib vůbec nenastavuje, takže TDLib dřív psala na
  `stderr` výchozí úrovní 5. Ladicí běh `stderr` nepřesměrovává, vývojář ho čte v konzoli.
- **`hs_err_pid*.log`** — nativní pád JVM. Kam ho JVM zapíše, nastavit nejde (`-XX:ErrorFile`
  nerozbalí cestu k datům uživatele): pracovní adresář (u zabalené aplikace na macOS `/`, kam
  nesmí; na Windows složka instalace; u `run` `client/desktopApp`), pak dočasný adresář.
  `DesktopLogs.install` je při dalším startu odtud přestěhuje — jen ty, které o Plume mluví,
  v dočasném adresáři leží i pády jiných Java aplikací.
- **`Plume-*.ips` (macOS)** — `abort()` z nativní knihovny (`CHECK` v TDLib) `hs_err` nenechá,
  zapíše ho systém do `~/Library/Logs/DiagnosticReports`. Kopírují se (patří systému). Hned při
  prvním spuštění se tak našly dva pády nainstalované Plume 1.0.99 a 1.2.0 ze 22. 11.: výjimka
  `std::system_error` a `CHECK` v `PollableFdInfo::~PollableFdInfo` při zavírání spojení.
- Záznamů o pádu (všech tří druhů) se drží nejvýš 20, nejstarší se mažou.
- **Log TDLib se nastavuje požadavkem prvního klienta, NE statickým `JsonClient.execute`.**
  První verze volala `execute` (reflexí, `JsonClient` je ve wrapperu `internal`) dřív, než
  klient vznikl — a TDLib pak při vytvoření prvního klienta SPOLEHLIVĚ padala na SIGSEGV
  v `td::MultiTd::create` → `ActorInfo::set_context`, i se samotným `setLogVerbosityLevel`.
  Teď `configureTdlibLog` (expect v `core/telegram`, volá `TelegramClientHolder` s každým novým
  klientem, účinné jednou za proces) pošle `setLogVerbosityLevel` a `setLogStream` jako běžné
  požadavky; řádky z prvních milisekund jdou ještě na `stderr`.
  **Ten požadavek je PRVNÍ, který klient dostane** — rozjede TDLib a úvodní stav přihlášení
  přijde dřív, než ho session začne odebírat. Aplikace kvůli tomu zůstávala na „Připojuji se“,
  viz „Start klienta: zaseknutí na „Připojuji se““ v `docs/poznatky/databaze-spojeni-proxy.md`.
- **`install()` až po zámku jediné instance** (druhá by psala do týchž souborů) a před
  `startKoin` (zachytí pád při startu). Bez `install()` (testy) `tdlibLogFile` vrací `null`
  a TDLib zůstane na výchozím logu.
- **Ověřeno na macOS** dočasným `error()` v `LaunchedEffect` okna: v ladicím běhu i zabalené
  aplikaci (`createDistributable`, `JAVA_TOOL_OPTIONS=-Dplume.dataDir=…`) vznikl `crash-*.txt`
  se stack trace a v zabalené aplikaci skončil výpis z `stderr` v `tdlib.log`, ne v konzoli.
  Řádek v O aplikaci a Windows / Linux **neověřené**.
- **Oba pády ze 22. 11. byly pády při ukončení** — hlášení nainstalované 1.2.0 po Cmd+Q
  a 1.0.99 v tréninkovém běhu AOT (`td::CountryInfoManager::tear_down` → „mutex lock failed").
  Rozbor a oprava v „Ukončení aplikace a TDLib" níž.

## Ukončení aplikace a TDLib

Při ukončení (Cmd+Q, Ukončit z Docku nebo z ikony v oznamovací oblasti, odhlášení systému,
SIGTERM) zavře hook JVM `DesktopShutdown` (`core/platform`, eager v `platformModule`) klienty
TDLib všech účtů. Dřív je nezavíralo nic a proces při každém ukončení spadl v nativním kódu.

- **Mechanismus pádu** (hlášení `Plume-2026-11-22-181633.ips` z 1.2.0): Quit Apple Event →
  AWT `applicationShouldTerminate` → `System.exit` → shutdown hooky → `JVM_Halt` → `exit()`.
  Ten spustí statické destruktory knihovny TDLib (`LanguagePackManager`, `ClientManager`),
  zatímco její vlákno ještě běží: `~ConcurrentScheduler` → `~Session` → `CHECK`
  v `td::PollableFdInfo::~PollableFdInfo` → `abort()`. Ladicí běh po `pkill` padal na SIGSEGV
  a JVM stihla do konzole vypsat jen začátek „A fatal error has been detected" (`hs_err` se
  nezapsal vůbec). Po `close` všech klientů TDLib žádná vlákna nedrží a destruktory projdou.
- **Jeden hook, ne dva.** Zavěšení hovoru (`discardCall`) jde přes TDLib a hooky JVM běží
  souběžně v nedefinovaném pořadí — samostatný hook hovoru (dřív `DesktopCallShutdown`) by se
  se zavřením klientů předbíhal. Proto hook napřed zavěsí (a synchronně zastaví knihovnu
  hovoru, viz `docs/poznatky/hovory.md`) a teprve pak zavírá.
- **Účty se zavírají souběžně, s limitem 3 s na všechny** (`all` i přidávaný `adding`). Zavření
  je místní a trvá kolem 10 ms; limit je pojistka proti zaseknutému klientovi — odhlášení
  systému na aplikaci čeká jen pár vteřin. `shutdown` v session má vlastní strop 10 s, ten by
  ukončení zdržel zbytečně.
- **`shutdown` je idempotentní** (`TdlTelegramSession`: po dokončeném zavření se vrátí hned).
  Restart do nové verze (`AppUpdates.jvm.kt`) i tréninkový běh (`TrainingRun`) zavírají TDLib
  samy před `exitProcess` — tréninkový běh potřebuje zavřený klient, než smaže dočasná data —
  a hook pak přijde podruhé. Požadavek `close` na zavřený klient by jen čekal na odpověď,
  která nepřijde, a ukončení by viselo do limitu.
- **Kdo přidává další cestu k ukončení, nic dalšího dělat nemusí**: `exitProcess` i konec
  `application {}` (Compose ho ukončí přes `System.exit`) hook spustí. Neprojde jen `halt`
  a SIGKILL.
- **Ověřeno na macOS**: ladicí běh, počkat na první snímek, `pkill -f
  eu.tintera.plume.desktop.MainKt` — 4× ze 4 bez pádu (log: „Klienti TDLib zavření (1) za
  10 ms"), na `main` bez opravy týž postup spadl. Zabalená aplikace (`createDistributable`,
  `JAVA_TOOL_OPTIONS=-Dplume.dataDir=…`) ukončená Quit Apple Eventem skončila s kódem 0 a nové
  hlášení v `DiagnosticReports` nepřibylo. **Quit Apple Event se posílá konkrétnímu pid**
  (`osascript -l JavaScript -e "ObjC.import('AppKit');
  \$.NSRunningApplication.runningApplicationWithProcessIdentifier(<pid>).terminate"`), ne
  `tell application id "eu.tintera.plume"`: build má stejné bundle id jako nainstalovaná Plume
  a ukončila by se ta. Ukončení uprostřed hovoru, odhlášení systému, víc účtů a Windows /
  Linux s touhle změnou **neověřené**.

## Release

Actions → „Release — bump & tag" → target **desktop** (`create-release-tag.yml`) založí tag
`desktop-X.Y.Z` a spustí `.github/workflows/desktop-release.yml` nad ním: na `windows-latest` postaví
MSI (`packageReleaseMsi -PdesktopVersion=…`), na `macos-latest` DMG pro Apple Silicon
(`packageReleaseDmg`, příloha `Plume-X.Y.Z-macos-arm64.dmg`) a založí GitHub Release s obojím
v příloze. Runnery jsou hostované, viz „Runnery" v `release.md`. Secrets stejné jako Android (`TELEGRAM_API_ID`, `TELEGRAM_API_HASH`).

- **Tag je `desktop-X.Y.Z`, bez čísla buildu** (Android má `android-X.Y.Z-B`). MSI pozná
  aktualizaci jen podle X.Y.Z (X a Y do 255, Z do 65535) a podle `upgradeUuid`
  v `client/desktopApp/build.gradle.kts`, **který se nesmí měnit** — nové UUID by nainstalovalo
  druhou kopii vedle staré. Stejnou nebo nižší verzi MSI přes vyšší nenainstaluje, proto bump
  `build` u desktopu nejde a explicitní verze musí být vyšší než poslední tag (hlídá bump).
- **První desktop release** se spouští s vyplněnou Version — bez předchozího tagu není co
  bumpovat. Verze se bere z tagu, ne z commitu, takže build je z tagu reprodukovatelný.
- **macOS nepřijme verzi s MAJOR 0** („The first number in an app-version cannot be zero") —
  MSI ano. Do 0.3.7 se proto vydávalo jen MSI a s DMG se přešlo na 1.0.0 (bump major). Nulu
  odmítne už bump (`create-release-tag.yml`) i rozbor tagu ve vlastním jobu `version`
  release workflow — jinak by MSI prošlo a release skončil napůl.
- **Instalace jen pro uživatele** (`perUserInstall`, `%LOCALAPPDATA%`): bez správce, což
  u nepodepsaného instalátoru ušetří další dotaz. Data aplikace jsou dál v `%APPDATA%\Plume`.
- **Nepodepsané.** SmartScreen při prvním spuštění zastaví instalátor („Další informace" →
  „Přesto spustit"). Podpis chce certifikát pro podepisování kódu.
- **Build typ `release` kvůli AOT cache, ale bez ProGuardu** (`proguard { isEnabled = false }`)
  — pravidla pro wrapper TDLib, Koin a serializaci na desktopu nejsou. Viz „Rychlejší start
  (AOT cache)".
- **Jména příloh čte aplikace** (`assetMatches`, „Aktualizace z GitHub Release"): přejmenovat
  balíček ve workflow znamená, že ho už nainstalované verze nenajdou.
- **MSI jde do přílohy releasu**, artefakt běhu žije jen den: přílohy releasů se do kvóty
  Actions nepočítají.
- **Na Windows bývá jen `python`, ne `python3`** — `generateChangelog` zkouší obojí, jinak by
  „Co je nového" v aplikaci tiše zůstalo prázdné. **A konzole je v cp1252**: skript vypisuje
  češtinu a bez `PYTHONIOENCODING=utf-8` padal na `UnicodeEncodeError` — se stejným tichým
  následkem. **A job `windows` musí klonovat s `fetch-depth: 0`**: mělký klon nad
  tagem nemá ostatní tagy, skript nenajde žádné vydání a seznam je prázdný bez jediné hlášky.
  **Na CI proto `generateChangelog` při chybě shodí build** (proměnná `CI`), lokálně dál jen
  zapíše prázdný seznam; chyba gitu jde do hlášky i s jeho stderr. Desktop 1.0.0 vyšel bez
  novinek, protože git na Windows runneru odmítl checkout jiného vlastníka (`release.md`, „Nastavení
  runneru na Windows") — Python z Microsoft Store přitom pod službou běžel v pořádku.
  Desktop má vlastní kanál vydání (tagy `desktop-…`), viz „Co je nového" v `nastaveni.md`.
- **WiX bere jen znaky z cp1252.** „ě" ve jméně dodavatele shodilo `light.exe` kódem 311
  (LGHT0311) a jpackage z toho udělal holé „exit code 1"; Compose ukáže jen cestu k logu na
  runneru. Workflow proto při chybě logy jpackage vypisuje (krok „jpackage logs") a metadata
  balíčku jdou na Windows přes `msiSafe` (bez diakritiky, když se do cp1252 nevejde).
- **Ikony** (`client/desktopApp/icons/plume.{ico,icns,png}` a ikona okna) generuje
  `play/tools/icon.py desktop` z téže geometrie pírka jako ostatní platformy: zaoblený čtverec
  s průhlednými rohy podle mřížky ikon macOS (824/1024, poloměr 185). ICO nese velikosti
  16–256, Windows si vybírá podle místa (hlavní panel, Start, Průzkumník).

### macOS (DMG)

- **Jen Apple Silicon.** jpackage balí pro architekturu JDK, které staví, a Mac runneru
  (i záložní `macos-latest`) je arm64 (job to na začátku ověří `uname -m`).
- **`minimumSystemVersion` v `build.gradle.kts` je nejvyšší `minos` přibalených nativních
  knihoven** (`vtool -show-build`): arm64 14.0 kvůli ntgcalls (hovory; TDLib 12.0, most
  k notifikacím 11.0), x64 12.0 kvůli TDLib (ntgcalls pro macOS x64 nevychází). Bez něj je
  v `Info.plist` výchozí 10.13 a aplikace by na starším systému naběhla a spadla až při nahrání
  knihovny. S wrapperem 15.0.0 to bylo arm64 26.0 a x64 15.0. **Na macOS pod 26 spuštění
  ověřené NENÍ** — není na čem.
- **Podpis je jen ad hoc** (jpackage s hardened runtime, `entitlements.plist`), bez Developer ID
  a notarizace. Gatekeeper aplikaci staženou z internetu napoprvé neotevře; povolí se
  v Nastavení systému → Soukromí a zabezpečení → „Přesto otevřít" (od macOS 15 už nejde obejít
  přes Ctrl+klik → Otevřít). Návod je v textu releasu. Podpis Developer ID chce placený účet
  Apple Developer (roadmapa).
- **Lokálně** stačí `./gradlew :client:desktopApp:packageDmg`;
  balíček je v `client/desktopApp/build/compose/binaries/main/dmg/`.

## Rychlejší start (AOT cache)

Release (`packageReleaseMsi` / `packageReleaseDmg`) nese AOT cache JDK 25 (JEP 514/515) přes
`buildTypes.release.aot { mode = AotMode.AotPrebuild }` z Compose 1.13. Gradle zabalenou
aplikaci při balení jednou spustí, JVM si zapíše načtené a slinkované třídy i profil metod
a z toho vznikne `app.aot` vedle jarů; další starty ho berou. **Naměřeno na M-series (macOS 27,
čistá data, přihlašovací obrazovka): první snímek okna za ~1,0 s místo ~1,9 s.** Cache má
~100 MB, DMG naroste ze 190 na 227 MB (komprimovaná).

- **`aot` je jen na build typu `release`**, výchozí ho veřejně nenastaví (v 1.13.0-rc01
  `JvmApplicationBuildTypes.default` je `internal`, ačkoli „What's new" ukazuje
  `application { aot { … } }`). Release dřív stavěl výchozí build typ kvůli ProGuardu — ten je
  teď v `release` vypnutý.
- **Runtime je JDK 25** (`runtimeLauncher`; `AppCdsPrebuild` by stačil 21, ale nezrychlí
  linkování ani JIT). Toolchain ho stáhne přes foojay, i na CI. Kód dál `jvmToolchain(17)`.
  JDK 24+ hlásí na stderr každé JNI a `sun.misc.Unsafe`, proto
  `--enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow` v `jvmArgs`.
- **Tréninkový běh musí skončit SÁM a s kódem 0** — plugin (`AbstractCreateAotArchiveTask`)
  jen čeká na konec procesu a `assertNormalExitValue`, žádný limit ani pomocné API nemá; pozná
  se jen podle `-Dcompose.aot.training-run=true` (`desktopTrainingRun`). `TrainingRun` ve
  vstupním bodu skončí 15 s po prvním snímku (start TDLib, přihlašovací obrazovka, QR kód),
  pojistka po 3 minutách skončí kódem 1 — rozbitá aplikace nemá vyjít.
- **Před koncem se zavírá TDLib.** `exitProcess` s klientem uprostřed startu shodil proces
  v nativním kódu: statické objekty knihovny zanikaly, zatímco její vlákno uklízelo
  (`td::CountryInfoManager::tear_down` → „mutex lock failed", SIGABRT, kód 134). Cache už
  zapsaná byla, build přesto spadl. Totéž dělá restart do nové verze.
- **Tréninkový běh je izolovaný**: vlastní dočasný adresář dat (jinak by narazil na zámek
  jediné instance nainstalované aplikace a jen ji požádal o okno — cache skoro prázdná),
  tajemství v souboru místo Klíčenky, oznámení nikam (`SilentNotifier`, žádný dotaz na
  povolení ani registrace toastů s cestou do buildu) a bez zápisu spouštění po přihlášení.
  Pouští se i lokálně při `packageRelease*` — na vývojářském stroji nesmí sáhnout na instalaci.
- **Cache platí i po přesunutí aplikace** (ověřeno kopií `.app` jinam: ~1,1 s) — classpath
  je relativní k `$APPDIR`. Nesedí-li (jiný JDK), JVM ji tiše přeskočí: `exitAppOnAotFailure`
  zůstává vypnuté. Že se použila, ukáže `JAVA_TOOL_OPTIONS=-Xlog:aot` při spuštění launcheru.
- **Měří se z logu**: `Startup` hlásí „První snímek okna N ms od startu JVM". Bez cache
  stejný balíček s `JAVA_TOOL_OPTIONS=-XX:AOTMode=off`; data jinam přes
  `JAVA_TOOL_OPTIONS=-Dplume.dataDir=…` (jinak by spuštění jen vytáhlo okno nainstalované Plume).
- **Tréninkový běh projde i na hostovaných runnerech** (`windows-latest` i `macos-latest`,
  desktop 1.2.0): okno se tam otevře, cache má na Windows ~101 MB, na macOS ~98 MB a běh
  trval na Macu 27 s. MSI i DMG mají s cache ~227 MB. Start nainstalované aplikace na Windows
  změřený není. Kdyby tréninkový běh na runneru někdy selhal, release projde bez cache
  s proměnnou repa `DESKTOP_GRADLE_ARGS=-PdesktopAot=false`.

## Aktualizace z GitHub Release

Desktop nabízí novou verzi tou samou kartou v seznamu chatů jako Android z Play (`UpdateCard`,
stavy `AppUpdateState`): nabídka → stahování na pozadí → Restartovat. `AppUpdates.jvm.kt`
hledá v API GitHubu, `DesktopInstaller` instaluje.

- **`GET /repos/VladimirTintera/plume/releases`, ne `releases/latest`** — v repu jsou i vydání
  Androidu a „latest" je to, co vyšlo naposledy. Bere se nejvyšší `desktop-X.Y.Z` bez draftu
  a pre-release, které má balíček pro tenhle systém (`latestDesktopRelease`, testy
  `DesktopReleasesTest`): `*.msi` na Windows, `*-macos-arm64.dmg` jen na Apple Silicon.
  Linux a Intel Mac balíček nemají, nic se jim nenabídne.
- **Nejvýš jednou za 6 hodin**, i když `check` chodí s každým návratem na seznam chatů: API
  bez přihlášení pustí 60 dotazů za hodinu z jedné adresy. User-Agent je obecný
  (`Plume-Desktop/<verze>`), bez něj GitHub odpoví 403.
- **Jen zabalená aplikace** (`jpackage.app-version`); ladicí běh ani `-PdesktopDebug` se
  neptají. Verze jde do `versionCode` jako bity (X << 24 | Y << 16 | Z), porovnává se ale
  `DesktopVersion`.
- **Stažení do `updates/` v datech aplikace, ověřené SHA-256 z `digest` u přílohy.** Stažený
  balíček přežije restart — další `check` ho najde a karta rovnou nabídne Restartovat. Po
  úspěšné aktualizaci ho smaže první `check` nové verze.
  - **Příloha bez platného `digest` (64 šestnáctkových znaků) se nenabízí vůbec.** Dřív se
    pak stažený soubor neověřoval a u hotového stačila sedící velikost.
  - **Před spuštěním instalátoru se soubor ověří znovu** — mezi stažením a Restartovat můžou
    uběhnout dny.
  - **Jméno souboru je `Plume-<verze>.msi|dmg`**, ne jméno přílohy z API: to jde do cesty
    a pak do skriptu instalátoru.
  - **SHA-256 chrání jen proti poškození, ne proti podvržení**: přichází z téže odpovědi jako
    odkaz. Proti podvržení je podpis, viz „Podpis aktualizací" níž.
- **Instaluje samostatný proces, který počká na konec aplikace** (běžící aplikace se sama
  přepsat nemůže): na Windows PowerShell (`Wait-Process`, `msiexec /i … /passive /norestart`,
  znovu spustit launcher z `jpackage.app-path`; skript přes `-EncodedCommand` a cesty
  v proměnných prostředí `PLUME_*`, protože PowerShell za apostrof bere i ‘ ’ a Java na
  Windows neescapuje `"` uvnitř argumentu — viz KDoc `DesktopInstaller.WINDOWS_SCRIPT`), na macOS `/bin/sh` (`hdiutil attach`, `ditto`
  do `Plume.app.new`, výměna přes `.old`, `open`). Výstup jde do `updates/install.log`.
  Aplikace mezitím zavře klienty TDLib (viz „Rychlejší start") a skončí.
- **Na macOS se nesmí ptát Gatekeeper**: soubor stažený aplikací (ne prohlížečem) nemá atribut
  karantény, takže nová verze se otevře bez „Přesto otevřít". Kam se zapsat nedá (Programy bez
  práv správce, aplikace spuštěná z DMG nebo přemístěná systémem — App Translocation),
  Restartovat jen otevře DMG ve Finderu.
- **Ad hoc podpis = po každé aktualizaci nový dotaz na kameru a mikrofon** (TCC váže povolení
  na podpis). Klíčenky se to netýká, k té se chodí přes `/usr/bin/security`. Zmizí s podpisem
  Developer ID (roadmapa).
- **`hdiutil attach` je na macOS 27 „deprecated"** (varování v logu, odkazuje na `diskutil image
  attach`) — funguje dál a `diskutil image` macOS 14, na kterém aplikace jede, nemá.
- **Ověřeno na macOS** (balíček 1.0.99 ve scratch složce nad kopií ladicích dat, dočasně
  povolené v ladicím režimu a s automatickým potvrzením): nalezení 1.1.1, stažení 190 MB
  s kontrolou součtu, konec aplikace se zavřením TDLib, výměna bundlu za 1.1.1 a nové spuštění
  ze stejné cesty. **Neověřeno**: Windows (MSI přes PowerShell) a karta naživo — vzhled karty je
  společný s Androidem.

## Podpis aktualizací

Aplikace nabídne jen vydání, jehož balíček má platný podpis Ed25519 (`UpdateSignature`, testy
`UpdateSignatureTest` a `DesktopReleasesTest`). Kdo umí přepsat přílohu vydání, přepíše
i její SHA-256 v API — podpis klíčem, který v repu neleží, ne.

- **Podepisuje release workflow** (job `release`, krok „Sign update packages",
  `.github/scripts/sign-desktop-update.sh`) klíčem ze secretu `DESKTOP_UPDATE_SIGNING_KEY`
  v environmentu `release`: dostane se k němu jen job po schválení a z tagu `desktop-*`.
  Chrání to proti přepsané příloze a cizímu kódu v buildu (joby `windows` / `macos` klíč
  nevidí), **ne proti tomu, kdo ovládne účet nebo token s právem schvalovat** — rozhodnuto
  vědomě místo ručního podpisu u vývojáře, který by byl krok navíc u každého vydání.
- **Podepisuje se text, ne soubor**: `plume-desktop-update-v1\n<tag>\n<jméno přílohy>\n<sha256>\n`.
  Tag a jméno drží podpis u jednoho balíčku jedné verze — nejde ho přenést na starší vydání
  (návrat ke známé chybě) ani na balíček pro jiný systém. Soubor sám se proti SHA-256 ověřuje
  při stažení i před instalací jako dřív. Formát textu musí sedět bajt po bajtu mezi skriptem
  a `UpdateSignature.message`; první řádek nese verzi formátu.
- **Podpis je příloha `<balíček>.sig`** (base64 na jednom řádku). Vydání bez ní se nenabízí
  (`latestDesktopRelease`), neplatný podpis se zaloguje jako chyba a aktualizace se nenabídne.
  Ověřuje se v `refresh` dřív, než se vydání uloží — stažení i instalace vidí jen ověřené.
- **Veřejný klíč je `UPDATE_PUBLIC_KEY`** (SubjectPublicKeyInfo v base64). Skript ho čte
  z Kotlinu (`sed`) a klíčem, který na něj nesedí, podepsat odmítne: vydání podepsané jiným
  klíčem by aplikace tiše ignorovala. Bez secretu release spadne, místo aby vydal balíčky,
  které nikdo nedostane.
- **Ověřuje JDK** (`Signature.getInstance("Ed25519")`, od JDK 15), žádná knihovna. Že podpis
  z `openssl pkeyutl -sign -rawin` JDK přečte, hlídá testovací vektor v `UpdateSignatureTest`.
- **Soukromý klíč je ve správci hesel vývojáře** (záloha); GitHub hodnotu secretu nevydá.
  **Výměna klíče** = vydání s novým `UPDATE_PUBLIC_KEY`, podepsané ještě STARÝM klíčem (instalace
  znají jen ten), a teprve pak nový secret. **Ztracený klíč** = starší verze aktualizaci už
  nedostanou a musí se přeinstalovat ručně.
- **Přechod**: verze bez téhle kontroly (do desktop-1.2.12 včetně) podpis nečtou a aktualizují se
  postaru; první verze s kontrolou ho chce u všech dalších vydání.
- **Ověřeno**: skript lokálně (podpis s ostrým klíčem, odmítnutí cizího a chybějícího klíče,
  `openssl` 3 i 4), testy na JVM. V CI podepisuje od desktop-1.2.13 (vydání mají přílohy
  `.msi.sig` a `.dmg.sig`). **Neověřeno**: odmítnutí nepodepsaného nebo cizího balíčku
  v běžící aplikaci naživo.

## Cesty k souborům na Windows

- **Obrázek ze souboru jde do Coilu jako `localImage(path)` (`okio.Path`), nikdy jako
  `"file://$path"`.** Coil řetězec rozebírá jako URI: z `file://C:\Users\…\a.jpg` udělá autoritu
  `C:` a cestu `Users\…\a.jpg`, relativní k pracovnímu adresáři. Výsledek je
  `FileNotFoundException`, kterou Coil spolkne, a na Windows nebyl vidět jediný obrázek — fotky,
  avatary, náhledy příloh — zatímco na macOS, Androidu i iOS všechno fungovalo. `Path` Coil mapuje
  na URI z částí bez rozboru (`PathMapper`). Reprodukuje to `LocalImageTest` v `jvmTest`, ovšem
  jen na Windows; na ostatních systémech prošla i stará podoba.
- **Jméno souboru z cesty se bere `toPath().name`, ne `substringAfterLast('/')`**: TDLib na
  Windows vrací cesty se zpětnými lomítky a z lomítka by vyšla celá cesta.

## Kamera a mikrofon v podepsané aplikaci

`Plume.app` z jpackage je podepsaná (i ad hoc) s **hardened runtime**, a ten na kameru
a mikrofon chce entitlementy `com.apple.security.device.camera` a
`com.apple.security.device.audio-input` (`client/desktopApp/entitlements.plist`).

- **Bez nich TCC dotaz na povolení vůbec neukáže a nic nehlásí.** Relace AVFoundation se
  „rozběhne", zelená kamera v liště svítí, ale nepřijde jediný snímek. `tccd` v systémovém
  logu píše „Prompting policy for hardened runtime; service: kTCCServiceCamera requires
  entitlement … but it is missing" a „Policy disallows prompt". Najde se to přes
  `/usr/bin/log show --predicate 'process == "tccd"'` (v zsh je `log` vestavěný příkaz,
  proto plná cesta).
- **Z Gradlu (`runDistributable`) to vypadá, že mikrofon funguje.** Aplikace je potomek
  procesu `java` a TCC se ptá za „zodpovědný" proces nahoře (Terminál, Claude). Ten mikrofon
  povolený mít může, kameru taky ne. Ověřuje se proto spuštěním přes LaunchServices:
  `open --stdout <log> --stderr <err> client/desktopApp/build/compose/binaries/main/app/Plume.app`.
- **Vlastní `entitlementsFile` nahrazuje výchozí oprávnění Compose**
  (`allow-jit`, `allow-unsigned-executable-memory`, `disable-library-validation`), proto
  je soubor opakuje. Bez nich JVM v hardened runtime nenaběhne.
- **`NSCameraUsageDescription` a `NSMicrophoneUsageDescription` v `Info.plist`**
  (`infoPlist.extraKeysRawXml`): bez popisu macOS aplikaci při prvním sáhnutí na kameru
  ukončí. Text je anglicky, přeložit by šel jen přes `.lproj` v balíčku.

## Insety při změně scény

**Zúžení okna přes práh dvou panelů shazovalo okno**: tři okna „Error" — „visitSubtreeIf called
on an unattached node" a za ním „Unknown error" (NPE bez zprávy). Je to tentýž pád jako na Foldu
(Gotchas v CLAUDE.md), jen na desktopu ho nespouští hodnota z paddingu, ale **každé** čtení insetů.

- **Na skiko (desktop i iOS) je `WindowInsets.safeDrawing`, `systemBars` a spol. při každém
  čtení nový anonymní objekt bez `equals`** (`PlatformInsets.toWindowInsets()` v
  `WindowInsets.skiko.kt`, CMP 1.12.2 i 1.13.0-beta02). Každá rekompozice `windowInsetsPadding`
  proto zavolá `update` → `insetsInvalidated` → `traverseDescendants`, i když se nic nezměnilo.
  Nad připojeným uzlem je to jen práce navíc; nad uzlem, který NavDisplay zrovna přesouvá do jiné
  scény (`CopyNodesToNewAnchorLocation`, `LayoutNode.attach` → `applyModifier`), to spadne. Na
  Androidu jsou insety stabilní objekty, proto tam stejný kód drží.
- **Popis insetů místo čísel tu nepomůže** — vadí identita objektu, ne hodnota. A stejně čtou
  insety i komponenty M3 (`TopAppBarDefaults.windowInsets`), na které se zvenku nedosáhne.
- **Opravu má Compose Multiplatform od 1.13.0-alpha01**: `insetsInvalidated()` nad odpojeným
  uzlem nedělá nic (připojený si insety přepočítá v `onAttach`). `InsetsConsumingModifierNode`
  i `InsetsPaddingModifierNode` začínají `if (!isAttached) return` — ověřeno `javap -c` nad
  `foundation-layout-desktop-1.13.0-rc01`. Do 1.12 ji do jaru vkládal přepisem plugin
  `plume.compose-insets-desktop` v `build-logic`; s přechodem na 1.13 zmizel. Od 1.13 má
  opravu i iOS, kam se přepis dostat nemohl.
- **Reprodukce bez ruky na myši**: ladicí běh a `osascript -e 'tell application "System Events"
  to tell process "java" to set size of window "Plume (dev)" to {500, 1000}'` v cyklu přes šířky
  1400 → 400 a zpět (potřebuje oprávnění Zpřístupnění pro terminál). Bez opravy okna „Error"
  hned v prvním průchodu, stack trace jde na stderr ladicího běhu.

## Textové pole při změně scény

**Zúžení okna tahem za okraj s otevřenou konverzací shazovalo okno** (Compose 1.13.0-rc01):
„Cannot read CompositionLocal because the Modifier node is not currently attached" z
`TextFieldCoreModifierNode.startCursorJob` → `updateNode`, pod tím `LayoutNode.attach` →
`applyModifier` a `CopyNodesToNewAnchorLocation`. Tentýž mechanismus jako u insetů výš: NavDisplay
přesouvá konverzaci z list-detail do jednoho panelu a modifikátor pole zprávy dostane `update`
dřív, než je uzel připojený. `updateNode` při fokusu rovnou spouští blikání kurzoru
(`currentValueOf(LocalCursorBlinkEnabled)`, `coroutineScope.launch`) a obojí nad odpojeným uzlem
vyhodí. Nainstalovaná aplikace pak skončila a macOS zapsal jen následný `abort` z TDLib při
ukončení (`td::Session::~Session` v `DiagnosticReports`) — skutečná chyba je jen na stderr.

- **Opravu dělá přepis jaru `foundation-desktop`** (`plume.compose-text-field-desktop`,
  `build-logic/…/ComposeTextField.kt`, vzor bývalého přepisu insetů): `startCursorJob()` začíná
  `if (!isAttached) return`. Připojený uzel si kurzor spustí v `onAttach` (`isFocused && showCursor`),
  takže nic nechybí. Upstream to nemá opravené ani v androidx-main (listopad 2026); build spadne,
  když třídu nebo metodu v novější verzi nenajde. Že vložení zabralo: `javap -p -c` nad
  `foundation-desktop-*-plume.jar` z classpath běžícího procesu.
- **Reprodukuje se jen skutečným tahem za okraj**, ne `osascript … set size`: s otevřeným chatem
  a sérií šířek 1400 → 360 po 8 px pád nepřišel, první tah myší (`left_mouse_down` na pravém okraji
  a posun doleva) ano. Tah jde přes `drawFrameWhileLiveResizing` (synchronní překreslování při
  živé změně velikosti, viz další oddíl) a scéna se přepíná uvnitř snímku vykresleného během tahu.
- **Android a iOS mají tentýž kód** (`TextFieldCoreModifier.kt` je v `commonMain`). Na Foldu to
  padalo při složení i rozložení s fokusem v poli (ověřeno 26. 11. 2026); Android má od té doby
  tutéž stráž přes instrumentaci AGP (`plume.compose-text-field-android`, visitor je společný),
  iOS nic. Viz „Textové pole při rozložení Foldu" v `navigace.md`.
- **Ověřeno na Macu** ladicím během: bez opravy okno spadlo při prvním tahu, s opravou dva tahy
  (i s fokusem v poli) a přepínání 1400 ↔ 360 px bez výjimky.

## Ořez tvarem s různými rohy

**Zvýraznění pod myší u řádků na kraji bloku mělo ostré rohy** (Compose 1.13.0, Windows):
první chat skupiny (nahoře 20 dp, dole 4 dp) dostal při najetí šedý obdélník přes celé své
místo, takže v horních rozích trčel přes zaoblení. `ChatRow` přitom má `clip(shape)` před
`contextClickable(indication = ripple())` správně — a připnutý chat sám v bloku (všechny rohy
20 dp) se ořezával dobře.

- **Neořeže se zaoblený obdélník s RŮZNÝMI rohy.** Stejné rohy dostane vrstva jako zaoblený
  obdélník (`setRoundRectOutline`), různé jako cestu: `GraphicsLayer.setOutline` (top-level
  funkce v `ui-graphics`) předá `Outline.Rounded.roundRectPath`, tedy `Path().addRoundRect(…)`.
  Skia z takové cesty pozná zaoblený obdélník (`SkPath.isRRect`) a vrstva skiko v okně podle
  ní neořízne vůbec nic. Pozadí `Surface` se kreslí tvarem samo (`drawOutline`), proto řádek
  zaoblený vypadal a přetékalo jen to, co se uvnitř ořezu kreslí přes celou plochu (vlnka,
  zvýraznění pod myší). Týká se to každého `Modifier.clip` a `graphicsLayer { clip = true }`
  s různými rohy — řádky bloků v seznamu chatů i v Nastavení (`GroupedColumn`), bubliny.
- **Táž cesta poskládaná z oblouků ořezává správně.** Ověřeno pokusem v ladicím běhu: tvar,
  který vrací `Outline.Generic` z `addRoundRect`, přetékal stejně, z `lineTo` + `arcTo` ne;
  `CutCornerShape` (cesta z úseček) ořezával odjakživa.
- **Opravu dělá přepis jaru `ui-graphics-desktop`** (`plume.compose-clip-desktop`,
  `build-logic/…/ComposeClip.kt`, společný základ přepisů v `JarClassPatch.kt`): `setOutline`
  místo interního getteru volá `roundRectClipPath` z `:client:shared` (`core/ui/RoundRectClipPath.kt`),
  který vrátí cestu z oblouků (rohy zmenšené tak, aby se na stranu vešly, jako to dělá Skia),
  pro stejné rohy `null` jako dřív. Build spadne, když `setOutline` getter nevolá. Že vložení
  zabralo: `javap -c` nad `ui-graphics-desktop-*-plume.jar` z classpath běžícího procesu.
- **V testu na JVM se chyba neukáže.** `runComposeUiTest` se skutečným `ChatRow` (i se sdílenými
  prvky, Haze a `LazyColumn`) ořezával správně a oprava se proto ověřuje v ladicím běhu: úzké
  okno, najetí na první chat bloku, roh nahoře musí zůstat barvy stránky. Test hlídá jen tvar
  cesty (`RoundRectClipPathTest`, mimo jiné že ji Skia za zaoblený obdélník nepovažuje).
- **Jak se na to přišlo** (pro příště, kdyby se to vrátilo): `indication = null` zvýraznění
  zrušilo úplně, takže ho kreslil ripple řádku; `CutCornerShape` místo tvaru bloku ho oříznul;
  vypnutí container transformu, sdílených prvků, Haze i softwarové vykreslování
  (`-Dskiko.renderApi=SOFTWARE`) nezměnily nic.
- **iOS** je taky skiko a přepis tam nejde (klib). Jestli se tam chyba projevuje, ověřené není.

## Plynulá změna velikosti okna a fonty JRE

- **Tah za okraj okna překresluje synchronně** (Compose 1.13, Skiko):
  `skiko.rendering.macos.metalSynchronousLiveResize` a
  `skiko.rendering.windows.direct3DSynchronousLiveResize` nastavuje `main` na `true`, pokud je
  nikdo nezadal z příkazové řádky. Bez nich Metal a Direct3D obsah při tahu dokreslují opožděně
  a okno „plave" — u Plume, které při zúžení přepíná jeden a dva panely, je to vidět. Skiko je
  má časem udělat výchozími; pak řádek v `main` může pryč. Musí být nastavené před vznikem okna.
- **Změna velikosti přes `osascript` není tah za okraj**: `set size of window` nastaví velikost
  naráz, takže potvrdí jen, že přepínání panelů nepadá (ověřeno 1400 → 420 → 1400 px), ne plynulost.
  Tu je potřeba vyzkoušet rukou.
- **Fonty JRE se z balíčku vyhazují** (`stripJreFonts`, od Compose 1.13 výchozí): runtime v `.app`
  nemá `lib/fonts`. Aplikace všechno kreslí vlastními fonty (Figtree, Bricolage) a systémové
  dialogy jsou nativní; zabalená ladicí aplikace naběhla do `Ready` bez chyby. Kdyby něco v AWT
  font potřebovalo (okénko hovoru, oznámení na Windows/Linuxu), `stripJreFonts = false`
  v `nativeDistributions`.

## Okno mimo hlavní (okénko hovoru)

Druhé okno (`IncomingCallWindow`) se skládá přímo v `application {}` vedle hlavního `Window`.

- **V `application {}` není `LocalLifecycleOwner`**, ten dává až `Window`. Volání
  `collectAsStateWithLifecycle` mimo okno shodí celou aplikaci hned při startu
  (`IllegalStateException: CompositionLocal LocalLifecycleOwner not present`, „Failed to
  launch JVM"). Mimo okno se proto sbírá `collectAsState`; uvnitř okna zase funguje všechno.
- **Platí to i pro společný kód, který se do `application {}` dostane oklikou.** `CallAccountScope`
  a `AccountScope` (`core/accounts/AccountScope.kt`, víc účtů) sbíraly `…WithLifecycle` a desktop
  od 14. 11. 2026 padal při startu s touž hláškou — okénka hovoru a obrazu v obraze je v `main`
  obalují mimo `Window`. Na Androidu ani v testech se to neukáže, jen spuštěním desktopu
  (`createDistributable -PdesktopDebug` a binárka z `build/compose/binaries/main/app`). Obaly
  teď sbírají `collectAsState` — u StateFlow se tím nic neztratí.
- **Motiv si okno bere samo** (`SettingsTheme`, tentýž jako `AppRoot`) — kompozice
  `application {}` žádný motiv nemá.

## Chat v samostatném okně

Nabídka nad chatem v seznamu a ⋮ konverzace → Další → „Otevřít v novém okně" (jen desktop,
`chatWindowsSupported` / `openChatWindow` v `core/platform`). Okna drží `DesktopChatWindows`
(seznam, jeden chat = jedno okno, druhé otevření okno jen vytáhne), skládá je
`DesktopChatWindowHost` v `application {}` vedle hlavního okna. Testy `DesktopChatWindowsTest`.

- **V okně je `BubbleShell`**, tatáž jedna konverzace s prohlížečem médií jako v bublině na
  Androidu. Druhý `AppShell` by si s hlavním oknem přebíral navigační požadavky, které jsou na
  proces (`ChatOpenRequests`, zkratky). Přeposlání, jiný chat, úprava, mini aplikace a další
  otevře hlavní okno (`ChatOpenRequests` + `DesktopWindow.activate`).
- **Konverzaci a boční sloupec kreslí scéna panelů** (`PaneSceneStrategy`, scéna `ChatWindowScene`,
  `BubbleShell(sidePanel = true)`), tatáž jako zadokovaný chat v hlavním okně: jedna lišta nad
  konverzací i sloupcem (`SceneBar`), přepínač panelu a ⋮ na konci lišty (`PaneBandEnd`), karty
  `PaneCard` s místem pro tlačítka okna, odjezd sloupce a jeho zavření Esc / gestem zpět. Scéna má
  jen detail a sloupec (`PaneSceneSpec.withList = false`); seznam zůstává povinný pro Chaty,
  archiv i Nastavení. Sloupec jsou položky zásobníku okna: `ChatProfileRoute` a vlákno komentářů
  jako `ConversationRoute(beside = true)`; prohlížeč médií metadata panelu nemá a je přes celé okno.
  - **Napřed to byl ruční řádek** (konverzace | předěl | panel) a uživatel ho chtěl jako v hlavním
    okně: hlavička panelu stála vedle hlavičky konverzace zvlášť a akce konverzace se při
    otevření panelu nepřesouvaly. S hotovou scénou to nebylo potřeba skládat znovu.
  - **Nástroje nad historií jsou ve sloupci taky** (`ChatCalendarRoute`, `ChatInsightsRoute`,
    `ChatPlacesRoute`, `ChatExportRoute`): ⋮ nabízí „Přejít na datum", statistiku, místa i export
    (Další) jako v hlavním okně. Kalendář je přepínač (otevřený zavře, jako `toggleCalendar`)
    a skok na den nechá kalendář vedle. Ve vlákně ve sloupci nástroje nejsou — patří celému chatu.
  - **„Otevřít v novém okně" se v okně s chatem nenabízí** (`LocalInChatWindow`, nastavuje ho
    `DesktopChatWindowHost`): okno už samostatné je. Platí i pro profil ve sloupci.
  - Ťuknutí na hlavičku nebo přepínač otevře / zavře profil, „N komentářů" otevře vlákno.
    Z profilu jdou média a fotky do prohlížeče v okně, hledání a skok na zprávu do konverzace
    vedle, zbytek (úprava, členové, příběhy…) do hlavního okna.
  - **Esc na konverzaci bez sloupce okno zavře** (zpět z kořene je `onClose`), jako Esc
    v hlavním okně zavírá konverzaci.
- **Okno se o sloupec roztáhne** (`BUBBLE_SIDE_WIDTH`: výchozí šířka profilu s okraji karty)
  a po jeho zavření o tolik zúží; maximalizované okno se nemění. Táhlo šířky sloupce okno nemá.
- **Pod scénou je plocha okna `surfaceContainer`**, jako v hlavním okně (`AppShell` na široké
  ploše). Bez ní byla plocha `surface` z kořene aplikace a lišta stránky s bloky řádků
  (statistika chatu, kalendář) na ní svítila tónem stránky, kdežto hlavička konverzace vedle ne.
  Ověřeno v okně: lišta nad konverzací i statistikou má po opravě tutéž barvu.
- **Hlavičku do řádku se semafory dává karta** (`PaneCard`: detail bez seznamu leží pod tlačítky
  okna a nechá jim místo), ne obal okna. Bublina na telefonu panel nemá (`sidePanel` výchozí `false`) a předává dál.
- **Bez šipky zpět** (`ConversationNavigation.showBack = false`): okno se zavírá tlačítkem okna
  jako každé jiné a šipka by vedla „zpět" do ničeho. S ní zmizí i „Přepnout chat" v ⋮ — rychlý
  přepínač se otevírá pod šipkou.
- **Bez šipky stojí za semafory rovnou avatar**, tedy plocha, takže dostane i `FilledShapeGap`
  (jinak k zelenému semaforu přiléhal na ~12 b, teď ~17 b).
- **Vlastní `AppRoot(mainWindow = false)`**: motiv a zámek aplikace (zamčená aplikace zakryje
  i okno s chatem, každé okno má svůj dialog zámku), ale bez přihlašování dalšího účtu a dialogů
  od Telegramu — ty by se v každém okně ukázaly zvlášť.
- **Popředí a oznámení počítají se všemi okny** (`DesktopWindow.setExtraWindow`): aplikace je
  v popředí, když je vidět kterékoli okno, a oznámení nechodí, když má fokus kterékoli. Jinak by
  se se schovaným hlavním oknem v okně s chatem nehlásilo přečtení a chodila by oznámení na
  zprávy, které uživatel právě čte.
- **Název okna je název chatu** (`rememberChatTitle` v kontejneru účtu chatu), do načtení „Plume".
- **Klávesové zkratky má okno vlastní** (`KeyboardShortcuts(accepted = …)` v `DesktopChatWindowHost`,
  `LocalKeyboardShortcuts`): ⌘F hledání v konverzaci okna, ⌥⌘I panel profilu ve sloupci, ⌘K vytáhne
  hlavní okno s hledáním v chatech, ⌘W / Ctrl+W okno zavře (a tím zapomene), Esc jako dřív.
  Přepínání chatů a sbalení seznamu okno nebere — klávesa propadne dál (`trigger` vrací `false`).
  - **Společné zkratky z Koinu by se pletly**: přepínač panelu poslouchá zkratky okna, ve kterém
    stojí (`windowKeyboardShortcuts()`); se společnými by ⌥⌘I v okně s chatem přepnul panel
    i v hlavním okně.
  - **Nabídka „Chaty" v liště macOS patří oknu s fokusem**, takže ji okno s chatem kreslí taky
    (`DesktopMenuBar(windowShortcuts)`), jen s položkami, které bere — jinak by s oknem s chatem
    vpředu z lišty zmizela.
  - ⌘F otevírá hledání přes `ConversationSearchRequests` (podle id chatu): je-li tentýž chat
    otevřený i v hlavním okně, otevře se hledání v obou.
  - **Ověřeno na macOS** (ladicí běh, okno obnovené ze souboru, „Plume test moderace"): ⌘F
    hledání v okně, Esc ho zavřel, ⌥⌘I otevřel a zavřel profil ve sloupci, v liště „Chaty" tři
    položky, ⌘K vytáhl hlavní okno s hledáním, ⌥↓ v okně nic, ⌘W okno zavřel.
- **Co okno neumí**: celá obrazovka videa z prohlížeče v okně (`DesktopWindow.fullscreenRequests` vyřizuje hlavní
  okno).
- **Okna se pamatují mezi spuštěními** (`chat-windows.properties` v datech aplikace vedle
  `window.properties`, `DesktopChatWindows.restore`): které chaty a kde a jak velká okna byla.
  Okno zavřené uživatelem se zapomene, okna otevřená při ukončení se vrátí. Poloha jde přes tutéž
  kontrolu monitorů jako u hlavního okna (`DesktopWindowBounds.fitted`) a ukládá se se zpožděním
  půl vteřiny, BEZ rozšíření o boční sloupec (po startu je sloupec zavřený).
  - **Obnova až s prvním zobrazením hlavního okna**: po spuštění schovaně (`--autostart`) by okna
    s chatem vyskočila samotná. Tréninkový běh (AOT) je neobnovuje.
  - **Před obnovou se soubor nepřepisuje** — prázdný seznam by smazal okna z minula, kdyby aplikace
    skončila dřív, než je hlavní okno vidět.
  - Okno odhlášeného účtu se po obnově zavře samo (účet nenajde) a tím se i zapomene.
  - **Ověřeno na macOS** (ladicí běh): okno zapsané do souboru se po startu otevřelo na uložené
    poloze a velikosti s názvem chatu; přesun a změna velikosti (`osascript … set position / set
    size`) se uložily a po restartu okno stálo tam; zavření tlačítkem okna ho zapomnělo (`count=0`).
    Tah oknem přes computer-use na pozadí okno nepohne — přesun jen přes System Events.
- **Ověření přes computer-use: klik do hlavičky okna s chatem na pozadí (`app_click`) trefí obsah
  POD skleněnou hlavičkou** — přístupnost tam nejdřív najde fotku ve zprávě (`AXPress on 'Fotka'`)
  a otevře prohlížeč, i když se cílí na ⋮ nebo název chatu. Na hlavičku jde jen klik přes celou
  obrazovku (`computer_batch`).
- **Ověřeno na macOS 26** (ladicí běh, 29. 11. 2026): ⋮ → Další → „Otevřít v novém okně" otevřelo
  okno 480 × 760 s konverzací a názvem chatu v titulku; prohlížeč fotek v okně a jeho zavření;
  ⋮ v okně jen s položkami jedné konverzace a „Upravit" vytáhlo hlavní okno; druhé otevření
  téhož chatu z hlavního okna jen vytáhlo existující okno (pořád dvě okna); v logu žádná výjimka.
  Po úpravě: nabídka nad chatem v seznamu (pravé tlačítko) → „Otevřít v novém okně", hlavička
  bez šipky v řádku se semafory. Se scénou panelů: konverzace jako karta pod lištou, přepínač
  otevřel profil jako kartu vpravo (akce se přesunuly na konec lišty nad profil, okno se
  roztáhlo), Esc sloupec zavřel (okno se zúžilo), „1 komentář" otevřel vlákno s vlastním ⋮
  a akcemi kanálu za ním, přepínač ho zavřel; v hlavním okně profil vedle chatu beze změny.
  Nástroje (29. 11. 2026, „Plume test moderace"): ⋮ v okně s kalendářem, statistikou a místy,
  v Další export a bez „Otevřít v novém okně"; statistika ve sloupci, kalendář místo ní a skok na
  14. listopadu v konverzaci vedle s kalendářem pořád otevřeným. Místa a export ve sloupci
  ověřené nejsou (stejná cesta jako statistika). **Neověřeno**: psaní z okna, zámek aplikace nad oknem, popředí
  a oznámení se schovaným hlavním oknem, Windows (tlačítka vpravo) a Linux.

## Bubliny (tooltip)

**Do Compose Multiplatform 1.12 holý M3 `TooltipBox` na desktopu shodil vykreslování**, když
jeho kotva s viditelnou bublinou zmizela z kompozice BĚHEM MĚŘENÍ: větev `BoxWithConstraints`
podle šířky (dva panely ↔ jeden, sbalený seznam chatů ↔ plný), slot `Scaffold`u, položka lazy
seznamu. Skiko (`CanvasLayersComposeSceneImpl.doMeasureAndLayout`) si napřed zkopírovalo ownery
všech vrstev a pak je měřilo; popup bubliny se mezitím zlikvidoval —
`IllegalArgumentException: RootNodeOwner is already disposed`. Na Androidu je popup samostatné
okno a nepadal.

- **Opravuje to Compose Multiplatform 1.13.0-rc01** (compose-multiplatform-core#3566, „removing
  a popup or tooltip in a `BoxWithConstraints`"). Do té doby kreslil bubliny z kořene kompozice
  obal `RootTooltipBox` (kotva v M3 `TooltipBox` se stavem „neviditelný", bublina z `RootOverlay`
  nad náhradní kotvou na mezích té skutečné) a holý `TooltipBox` nepouštěla kontrola
  `verifyTooltipsThroughRoot`. Obal i kontrola s přechodem na 1.13 zmizely.
- **Dnes**: bublina s textem `WithTooltip`, ostatní rovnou `TooltipBox` (nápověda gest,
  nahrávání u tlačítka odeslání, avatar ve sbaleném seznamu, položky složek).
- **Esc nad zaostřenou kotvou s viditelnou bublinou spotřebuje M3** (zavře bublinu, na Zpět
  nedojde). `WithTooltip` ho proto propouští dál — viz „Vlastní scéna Chatů" v `navigace.md`
  a `TooltipTest.escapeOverTooltipGoesThrough`.
- **Pojistka v `jvmTest`** (`TooltipTest.tooltipRemovedDuringMeasureSurvives`, headless
  `runComposeUiTest` nad skiko scénou): holý `TooltipBox` s viditelnou bublinou přežije zúžení pod
  práh dvou panelů. **Když začne padat, oprava se v upstreamu ztratila.**
- **`RootOverlay` zůstává** pro snackbar sbaleného seznamu — tam kvůli poloze vůči rohu okna
  (`Popup` se jinak polohuje k rodiči, tedy ke sloupci 96 dp).

## Vložení ze schránky a přetažení souborů

Cmd+V (macOS), Ctrl+V a Shift+Insert ve vstupním poli vloží snímek obrazovky nebo zkopírované
soubory; soubory z Finderu či Průzkumníka jde pustit kamkoli do konverzace
(`KeyboardContent.jvm.kt`, testy `DroppedFilesTest`).

- **Přetažení přijímá celá konverzace, ne pole** (`ContentDropArea` kolem obrazovky). Myší přes
  velké okno se do jednoho řádku trefuje špatně a Telegram Desktop to má stejně; od opravy
  přetažení videa to tak má i Android na Foldu. Během tažení je přes konverzaci výzva
  (`ContentDropOverlay`). **O právech ale rozhoduje pole**: přihlásí se u plochy
  (`RegisterContentTarget`, společné s Androidem v `ContentTarget.kt`), dokud je složené, se
  svými `accept*`. Bez pole (kanál jen
  ke čtení, výběr zpráv, úprava zprávy nic nepřijímá) plocha tažení odmítne — podmínky, kdy se pole
  ukazuje, se tak nemusely opisovat do obrazovky.
- **Soubory jdou jedním kusem** (`KeyboardContent.Attachments`), ne po jednom jako na Androidu:
  `stageAttachments` druhy nemíchá a další příloha jiného druhu by předchozí nahradila. Jsou-li
  VŠECHNY fotky (přípona, kterou čte ImageIO), jde album fotek, jinak všechno jako soubory. Jeden
  GIF odchází hned jako animace (jako na Androidu). Adresáře se přeskočí.
- **Klávesa se zachytí `onPreviewKeyEvent` nad polem** a propustí dál, když ve schránce není
  soubor ani obrázek — text vkládá pole samo.
- **Kontextová nabídka pole má „Vložit obrázek", u souborů „Vložit jako přílohu"**, jen když
  schránka nese, co pole přijme (rozhoduje totéž `clipboardPaste` jako klávesa). Desktop kreslí
  STAROU nabídku Compose (`ContextMenuArea`; `ComposeFoundationFlags.isNewContextMenuEnabled` je
  tu ve výchozím stavu `false`), která `appendTextContextMenuComponents` z Androidu a iOS nečte.
  Položka proto jde přes její vlastní `ContextMenuDataProvider` nad polem — seznam si skládá až
  při otevření, takže se schránka čte v tu chvíli. Přepnout desktop na novou nabídku by změnilo
  vzhled všech kontextových nabídek v aplikaci; kvůli jedné položce to nestálo za to. Ověřeno
  dočasným UI testem (pravé tlačítko nad polem, klik na položku) nad skutečnou schránkou.
- **Pořadí ve schránce: soubory, pak obrázek, ale jen BEZ textu.** Finder ke zkopírovanému
  souboru přidá jméno jako text, takže soubory mají přednost. Excel a Word dávají k buňkám
  a odstavcům i obrázek a vložit se má text; snímek obrazovky (`«class PNGf»`, Java ho vidí jen
  jako `imageFlavor`) text nenese.
- **Obrázek ze schránky se zmenší na 2560 px a uloží jako JPEG** do dočasného adresáře, jako
  fotka z výběru na mobilu: výřez z Retiny má přes 5 000 px a TDLib bere fotku do 10 MB.
  Průhlednost se podloží bílou. Ze `MultiResolutionImage` se bere největší varianta.
- **Ověřeno** na macOS testem nad skutečnou systémovou schránkou (PNG nastavené přes
  `osascript … as «class PNGf»`, text, seznam souborů); test se do repa nedostal, protože
  přepisuje schránku. **Přetažení z Finderu ověřené rukou není** — tah z jiné aplikace se z testu
  vyvolat nedá.

## Kopírování příloh do schránky a cesta ven

Desktop systémový dialog sdílení z JVM nedostane (`MediaSharer.share` vrací `false`), takže
tlačítko Sdílet v prohlížeči jen hlásilo „Sdílení se nepodařilo" a soubory v nabídce nad zprávou
taky. Ven teď vede schránka a „Uložit jako…" (`MediaSharer.copy`, `fileShareSupported`,
`copiesAnyFile`):

- **V prohlížeči je místo Sdílet Kopírovat**, i Ctrl+C / ⌘C (`ViewerKey.Copy`). Nad textem
  z fotky a nad popisem fotky klávesu nechává jejich výběru. „Uložit do galerie" se na desktopu
  jmenuje **„Uložit do Stažených"** — tam ukládá odjakživa (`MediaSaver`) a starý popisek
  sliboval galerii, kterou desktop nemá (rozhoduje `autosavesToGallery`, tedy „má galerii").
- **Hláška „Uloženo do Stažených" má akci „Zobrazit ve složce"** (`revealInFolder`): Windows
  `explorer /select,<soubor>`, macOS `open -R`, Linux jen složka (`Desktop.browseFileDirectory`,
  jinak `xdg-open` na adresář). Cestu vrací `MediaSaver.save` jako `SavedMedia.file`; galerie
  telefonu ji nemá, takže tam hláška akci nedostane. Snackbar s akcí potřebuje výslovnou délku
  (`Long`) — bez ní je výchozí `Indefinite` a visel by napořád. U „Uložit jako…" akce není,
  složku si uživatel právě sám vybral.
- **V nabídce nad zprávou (pravé tlačítko)** fotka, video, soubor i skladba nabízí „Kopírovat …"
  a „Uložit jako…" — u fotky a videa jen tam, kde není dialog sdílení, na telefonu je cesta ven
  z prohlížeče. Sdílet souboru se na desktopu nenabízí, stejně jako QR platby.
- **Do schránky jde seznam s jedním souborem (`javaFileListFlavor`) a k obrázku i obrázek
  (`imageFlavor`).** Průzkumník a Finder vloží soubor, Malování a Word obrázek, webové aplikace
  si vyberou. Obrázek čte ImageIO; co nepřečte (HEIC, WebP), jde jen jako soubor.
- **Na macOS jde do schránky všechno pod vlastními typy** (`macClipboardEntries`), ne přes
  `imageFlavor` a `javaFileListFlavor`, jinak Chromium (web, Electron, aplikace Claude) nedostane
  nic. Závady jsou dvě a každá stačí sama:
  - **`imageFlavor`** zapíše do `public.png`, `public.jpeg` i `public.tiff` tatáž data TIFF
    (změřeno: stejná velikost a začátek `4d4d002a` u všech tří). `NSImage` si formát pozná
    z obsahu, takže v AppKitu to nevadí; kdo věří typu, dostane nečitelné PNG.
  - **`javaFileListFlavor`** zapíše `public.file-url` tak, že ho `readObjects` pro `NSURL` nepřečte
    (změřeno pětkrát po sobě: prázdno). Chromium pak v události `paste` ukáže jen prázdné
    `text/uri-list`, žádný soubor ani obrázek, přestože `public.png` je v pořádku. Mechanismus
    uvnitř AWT ověřený není. Sundat `text/uri-list` přes `setNativesForFlavor` nepomohlo: typ ze
    schránky zmizí, Chromium hlásí totéž. Tytéž typy přepsané přes `NSPasteboardItem` fungují.
  - **Oprava:** vlastní flavory (`class=java.io.InputStream`) napojené v `SystemFlavorMap` na
    `public.png`, `public.jpeg` a `public.file-url`. `NSURL` pak soubor vrátí a Chromium dá soubor
    s původním jménem i u jmen s diakritikou a mezerou (`image/jpeg`, `application/pdf`).
    Druhý proces Javy z téhle podoby dál čte `javaFileListFlavor` i `imageFlavor`. Tah ven
    (`FileSelection`) jde jinudy a oprava se ho netýká.
  - **Plume si vlastní kopii nečte ze schránky.** Dokud je AWT vlastníkem schránky, vrátí
    `getContents` obal (`TransferableProxy`) kolem uloženého `Transferable`, takže se typy
    nepřekládají a pole zprávy hledá `javaFileListFlavor` v něm. Jen s vlastními typy ⌘V v Plume
    nedělalo nic, přestože druhý proces Javy soubor přečetl a systémový snímek obrazovky šel vložit. `MacClipboardSelection` proto seznam souborů umí, ale v
    `getTransferDataFlavors` ho nenabízí: AWT zapisuje jen to, co vrací tahle metoda. **Vložení do
    Plume se tedy ověřuje ve STEJNÉM procesu, který kopíroval.**
  - **Vložení se měří v Chromu přes CDP, ne odhadem ze seznamu typů:** `Input.dispatchKeyEvent`
    s `commands: ["paste"]` na stránce s posluchačem `paste` vyvolá skutečnou událost i bez
    povolení ke čtení schránky; výpis `clipboardData.types`, `items` a `files` ukáže, co dostane
    webová aplikace. Holé syntetické ⌘V ani `navigator.clipboard.read` v panelu prohlížeče nejdou.
  - **Co ve schránce opravdu je, ukáže `NSPasteboard.general.data(forType:)`** a první bajty dat,
    seznam typů chybu neodhalí. `data(forType:)` na položce z `pasteboardItems` u zápisu přes AWT
    vrací `nil`. **Zápis se ověřuje na Javě 25 jako v aplikaci:** testy (`jvmTest`) běží na Javě 17
    a tam `javaFileListFlavor` `public.file-url` nezapíše vůbec.
- **Kopíruje se soubor pod čitelným jménem** (`savedFileName`: soubor svoje, fotka
  `Plume_20260918_233017.jpg`) v `%TEMP%/plume-clipboard` — vložený soubor by jinak nesl jméno
  z TDLib. Další kopírování adresář vyprázdní; dřív to nejde, schránka na soubor odkazuje.
  **Je to pevný odkaz na soubor TDLib** (`Files.createLink`), kopie jen tam, kde odkaz nejde
  (jiný svazek). Změřeno na Macu (Java 25, APFS, 1 GB): stream i `Files.copy` ~250 ms (`Files.copy`
  tedy APFS neklonuje), odkaz 0 ms. Víc než čas je znát místo: video by v dočasném adresáři
  leželo podruhé. Smazání odkazu soubor TDLib nechá být, úklid úložiště TDLib nechá data odkazu.
- **Fotka z nabídky se stahuje v ostré verzi** (`fullFileId`, ne zmenšenina z bubliny), video
  celé. Průběh bublina neukazuje (vede ho jen řádek souboru), stažení je vidět ve Stahování.
- **Telefon kopíruje jen fotku**: Android jako `content://` z `FileProvider` (vlastní adresář
  `cache/clipboard`, ať kopii ve schránce nesmaže další sdílení; čtení udělí systém tomu, kdo
  vkládá), iOS jako `UIImage` do `UIPasteboard`. Soubor ve schránce telefonu vložit skoro nic
  neumí. Na Androidu 13+ zkopírování potvrdí systém náhledem, vlastní hláška pak není.
- **Ověřit na Windows a macOS rukou**: vložení do Průzkumníka/Finderu, do Malování/Náhledu
  a do webové aplikace; Android vložení fotky do Zpráv. iOS je napsaný, ne přeložený.

### Přetažení přílohy z okna ven

Fotku, video, soubor i dlaždici alba v konverzaci jde myší vytáhnout do Průzkumníka, Finderu
nebo jiné aplikace (`fileDragSource` v `core/ui`, `mediaDragOut` a `LocalMediaDragOut`
v `features/conversation/items`, testy `DraggedFileTest`).

- **Tah startuje Compose `dragAndDropSource`**: na desktopu levé tlačítko po překročení slopu.
  Konzumuje pohyb, takže tah nad přílohou nezaloží výběr textu v bublině; nad textem dál vybírá.
  **V prohlížeči médií jde ven nepřiblížená fotka** (`ZoomableMediaPage(dragOut)`): myš nad ní
  táhne snímek ven místo zavíracího tahu (zavírá se Esc a ✕), přiblíženou dál posouvá — zdroj
  tahu je na kartě, jen když `scale == 1` (`derivedStateOf`, ať přiblížení nerekomponuje), a gesto
  stránky myš při nepřiblížené fotce pustí. Dotyk se nemění. **Video taky**, v galerii i na celé
  obrazovce: zdroj tahu je na kartě s obrazem (`VideoPage`), ovládání přehrávače (posuvník,
  tlačítka) leží nad ní a dál funguje; táhne se původní soubor (`video.fileId`, ne přepočítaná
  kvalita), a jen celý stažený. Svislý tah myší stránku nezavírá. **Tah ven nese
  `MediaPageGestures.dragOut`**, ne další parametr stránky — vnitřní `VideoPage` byla na 19
  z 20 parametrů (`verifyParameterCount`) a „jak stránka reaguje na tah" k gestům patří.
- **Táhne se jen soubor, který už je na disku.** Data tahu se skládají synchronně při jeho
  začátku, takže čekat na stažení nejde; stav se sleduje `FileRepository.observe`, ne `file`
  (to by kvůli bublině stáhlo každý soubor v chatu). Fotka bere ostrou verzi, a není-li
  stažená, tu z bubliny. Nestažený soubor tah nemá a pohyb propadne dál.
- **Pod čitelným jménem jako tvrdý odkaz** (`Files.createLink`) v `%TEMP%/plume-drag/<tah>/`.
  Kopírovat nejde — tah běží na hlavním vlákně a video má stovky MB. Odkaz je okamžitý, ale
  je to TENTÝŽ soubor: cíl, který ho otevře a uloží na místě (místo kopie), by změnil soubor
  v úložišti TDLib. Průzkumník i Finder kopírují. Kde odkaz nejde (jiný svazek), táhne se soubor
  z TDLib pod jeho jménem. Každý tah má vlastní adresář, starší se mažou při dalším — cíl může
  soubor kopírovat ještě po puštění.
- **Jen kopírování** (`DragAndDropTransferAction.Copy`), přesun by smazal zdroj.
- **Vlastní okno tah nepřijme** (`OutgoingFileDrag` v `ContentDropArea`): konverzace bere
  puštěné soubory jako přílohu, takže by se při každém tahu ven rozsvítila výzva k puštění
  a puštění zpátky by soubor přiložilo. Příznak shazuje `onTransferCompleted` (AWT
  `exportDone`, chodí i při zrušeném tahu).
- **Kdy ne**: chat s chráněným obsahem (`protectsContent`, tatáž podmínka jako výběr textu),
  mizející médium, ještě neodkrytý spoiler, nahrávaná zpráva. Ostatní (anketa, reklama, článek) tah
  nemá, protože `LocalMediaDragOut` poskytuje jen seznam zpráv.
- **Ověřené jen testy a překladem** — tah do Průzkumníka a Finderu rukou ověřený není.

## Pravé tlačítko myši = podržení

Podržení (`onLongClick`) otevírá v aplikaci nabídky — zpráva, chat, složka, téma, samolepka,
možnosti odeslání, přepínač chatů. Na desktopu je dlouhý stisk myši věc, na kterou nikdo
nepřijde, a pravé tlačítko dřív nedělalo NIC: `combinedClickable` i `awaitFirstDown` na myši
berou jen levé tlačítko. Teď pravé tlačítko udělá totéž co podržení.

- **Obal `contextClickable`** (`core/ui/ContextClickable.kt`) zrcadlí parametry i přetížení
  `combinedClickable` a přidá `onSecondaryClick(onLongClick)`. Výměna byla jen jméno a import
  (31 souborů). **Holé `combinedClickable` hlídá `verifyContextClickable` na `check`** —
  ověřeno sondou (import i volání chytí, zmínku v komentáři ne).
- **Vlastní gesta podržení mají `onSecondaryClick` zvlášť**: odkaz v textu (`RichText`, jen nad
  odkazem přes `accepts`, jinde patří bublině), odesílací tlačítko (`longPressInstead`)
  a šipka zpět s přepínačem chatů (`ChatSwitcherButton`).
- **Jen myš, spouští se puštěním** (jako ve Windows), stisk se spotřebuje; puštění mimo prvek
  nic nespustí. **Vnořený prvek má přednost**: hlavní průchod jde od listů, takže pravé tlačítko
  na příloze v bublině otevře nabídku přílohy a bublina už spotřebovanou událost nechá být.
- Nabídka se otevře tam, kde po podržení (u prvku), ne u kurzoru.
- **Ctrl+klik na macOS** (tamní pravé tlačítko z jednotlačítkové myši) se zatím nepřevádí —
  přijde jako levé tlačítko s Ctrl.
- Platí i pro Android s myší (Chromebook, DeX).
- **Výjimka: bublina s textem na desktopu** (`contextClickable(rightClick = false)`): nad textem
  patří pravé tlačítko běžné textové nabídce, protože text jde vybírat myší (viz „Výběr textu
  myší v bublině" v `konverzace-akce.md`). Nabídka nad zprávou je za ⋮ v pilulce po najetí.
- **Ověřeno na Windows 11** (ladicí běh, uživatel): pravé tlačítko otevírá nabídky jako
  podržení. macOS a Android s myší neověřené.

## Plocha prvků pro myš (40 dp místo 48)

Material3 dorovnává každý ovládací prvek na `LocalMinimumInteractiveComponentSize`, výchozích
48 dp — cíl pro prst. Ikonové tlačítko M3 má 40 dp, takže kolem každého zůstával neviditelný
okraj 4 dp a o něj byla vyšší každá lišta s akcemi, řada čipů a tlačítek. Na desktopu, kde se
ovládá myší, dává `AppTheme` 40 dp (`platformMinimumInteractiveSize`, `core/ui/InteractiveSize.kt`).

- **40 dp, ne vypnuto (`Dp.Unspecified`).** Bez minima by zaškrtávátko měřilo 24 dp a úchyt
  mezi panely (`PaneResize`, viditelně 4 dp) by se musel trefovat přesně. 40 dp je velikost
  ikonového tlačítka, takže se zmenší jen okraj, ne tlačítka samotná. Pilulka po najetí nad
  zprávou (`MessageHoverActions`) má minimum vypnuté vlastním `CompositionLocalProvider` dál.
- **V `AppTheme`, ne v `PlumeMaterialTheme`.** `MaterialTheme` hodnotu nepřepisuje, takže platí
  i ve vnořených tématech (barva chatu, nabídky). Snímkové testy komponent jedou přes
  `PlumeMaterialTheme` bez `AppTheme`, takže zůstávají na 48 dp jako telefon a reference se nemění.
- **material3 s menším minimem počítá sám**: `ListItem` dopočítává odsazení ikon, textové pole
  vzduch kolem ikon (`textFieldHorizontalIconPadding`), `AlertDialog` mezery mezi tlačítky.
- **Mezera za semafory na Macu se posune.** `MAC_CONTROLS_TRIM` (24) a `FilledShapeGap` (8) jsou
  naměřené se 48 dp: holá ikona ve 40dp tlačítku má teď v řádku o 4 dp méně, glyf by měl stát
  ~17 b od zeleného semaforu místo 21. Plochy (pilulka) se nehnou. **Neověřené** — přeladit až
  podle snímku okna, ne odhadem.
- **Odsazení spočítané ze 48 dp se posune.** Ikony vedle pole pro psaní měly napevno 4 dp
  pod sebou, tedy (56 − 48) / 2, aby seděly na střed jednořádkového pole; se 40 dp stály o 4 dp
  níž než text (hlášeno uživatelem). Odsazení se teď počítá z platného minima
  (`fieldIconBottomPadding` v `ComposerStartSlot.kt`: 4 dp telefon, 8 dp desktop). Kdo zarovnává
  tlačítko na střed něčeho jiného čísly, počítá z `LocalMinimumInteractiveComponentSize`, ne ze 48.
  Ověřeno na Windows 11 (ladicí běh) měřením pixelů ze snímku: střed karty, sponky, nápovědy
  i ikony GIF na stejném řádku.
- **Dotykový displej na Windows** dostane 40 dp taky; M3 pro prst chce 48, ale volba „podle
  vstupu" by v jednom okně měnila rozvržení podle toho, čím se zrovna ovládá.
- **Ověřeno testem** (`InteractiveSizeTest`: `IconButton` v `AppTheme` měří 40 × 40 dp)
  a překladem; v běžící aplikaci neověřené.

## Kolečko u vodorovných řad

Řada, která se posouvá do strany, myší bez Shiftu nešla posunout: Compose u vodorovného posunu
svislé kolečko zahodí (`toSingleAxisDeltaFromAngle`) a tah myší posun nebere (`CanDragCalculation`
vynechává myš). `wheelScrollsHorizontally` (`core/ui/WheelScroll.kt`) převede převážně svislé
kolečko na posun do strany, jen když je v tom směru kam; jinak událost propadne dál.
`horizontalScrollWithWheel()` je `horizontalScroll` i s ním.

- **Má ho:** lišta složek, filtry hledání zpráv, lišta formátování, návrhy odpovědí, filtr
  v detailu reakcí, návrhy emoji a samolepek nad polem, řada kategorií a záložky ve výběru
  samolepek a emoji (`PrimaryScrollableTabRow` bere vlastní `scrollState`).
- **NEMÁ ho řada uvnitř svislého seznamu**: čipy reakcí pod zprávou, řádek lidí v hledání chatů
  (`LazyRow` v `LazyColumn`), záložky profilu (ve `verticalScroll` profilu). Kolečko by si je
  bralo, kdykoli přes ně kurzor při posouvání seznamu přejede, a seznam by se zastavil.
- **Kam ho dát:** u `horizontalScroll` ZA posun (blíž obsahu), aby kolečko dostal dřív; u `LazyRow`
  a tab row zvenku — posun uvnitř svislé kolečko nespotřebuje, takže dojde i tam.
- Krok 64 dp na zub (`scrollDelta` je v zubech), animace `defaultEffectsSpec`, rychlé točení se
  sčítá. Platí i pro Android s myší.
- **Ověřeno na emulátoru** (`adb shell input mouse scroll X Y --axis VSCROLL,±N`): lišta složek
  a záložky kategorií ve výběru emoji se posouvají tam i zpět, kolečko nad mřížkou emoji ji dál
  posouvá svisle a řada zůstane. Desktop za běhu neověřený.

## Zubaté a rozmazané obrázky (Coil na Skie)

Zmenšené fotky byly na desktopu zubaté (písmo na letáku v prohlížeči, hrany), na Androidu ne.
**Výchozí `SkiaImageDecoder` Coilu zmenšuje nejbližším sousedem**: dekóduje celý obrázek
a na cílovou velikost ho překreslí se `SamplingMode.DEFAULT`, což je ve Skie
`FilterMipmap(NEAREST, NONE)` (`coil3.util.makeFromImage` v `nonAndroidMain`, Coil 3.5 i `main`
v 3.6). Z každých pár pixelů se vezme jeden a zbytek zahodí.

- **Oprava je vlastní dekodér** (`DesktopImageLoader`, `SmoothSkiaImageDecoder` v `jvmMain`
  `core/ui`): týž výpočet velikosti, zmenšení přes mipmapy `LINEAR` / `LINEAR`. Zapojuje ho
  `Main.kt` přes `SingletonImageLoader.setSafe`; Coil dává komponenty od uživatele PŘED výchozí,
  takže se výchozí dekodér k obrázku nedostane.
- **Při kreslení `filterQuality` NEPOMŮŽE, ani `Medium`.** Compose na Skie mapuje `Medium` na
  mipmapy, jenže bitmapu kreslí `drawImageRect` se `strict = true` (`SkiaBackedCanvas`) a Skia
  s přísným výřezem mipmapy nepoužije — změřeno, `Medium` zubatí stejně jako `Low`. Na tom by
  se zubatý zmenšený obrázek vrátil všude, kde je bitmapa větší než plocha: fotka v plném
  rozlišení v prohlížeči a fotka z paměti Coilu, kterou bublina převezme po prohlížeči (Coil
  větší obrázek z paměti přijme místo dekódování menšího).
- **Proto dekodér vrací `SmoothImage`, ne `BitmapImage`.** Coil kreslí obrázek, který není
  bitmapa, přes `ImagePainter`: zmenší canvas na plochu a zavolá `Image.draw`. Ten kreslí
  s mipmapami `LINEAR` / `LINEAR` bez přísného výřezu a úroveň mipmapy si Skia vybere z matice,
  do které se přičte i přiblížení z `graphicsLayer`. Skia obrázek drží `SmoothImage` po celý
  život, ať si GPU nechá texturu i s mipmapami (Compose dělá `Image.makeFromBitmap` při každém
  kreslení).
- **Přiblížení v prohlížeči bylo rozmazané**, i když zmenšení už zubaté nebylo: dekodér zmenší
  přesně na kartu (na desktopu kolem 360 px na šířku) a přiblížení až 5× ten malý obrázek jen
  roztahovalo. Android to nemá — `BitmapFactory` zmenšuje přes `inSampleSize` po mocninách
  dvou, nechá obrázek až dvakrát větší než kartu, a karta je široká jako displej. Prohlížeč
  proto na desktopu bere plné rozlišení (`RemoteImage(fullResolution = …)`, `Size.ORIGINAL`,
  přepínač `zoomLoadsFullResolution`); Android a iOS dál velikost karty.
- **Testy hlídají obojí i s pastmi** (`SmoothSkiaImageDecoderTest`, `SmoothImageTest`): proužky
  po pixelu zmenšené na 37 px musí z dekodéru i z `SmoothImage` vyjít šedé, výchozí dekodér
  Coilu a Compose s `Medium` je musí dál dávat zubaté. Spadne-li některý z kontrolních testů,
  knihovna to opravila a obcházka může pryč. **Zmenšení NE přesně na desetinu**: tam padá střed
  každého vzorku na hranici dvou proužků a šedá vyjde i z obyčejného bilineárního filtru —
  první verze testu tak „dokázala", že `Low` průměruje.
- **iOS jede přes týž kód Coilu** (`nonAndroidMain`), takže ho nejspíš potkává obojí. Tam to
  ověřené ani opravené není (`zoomLoadsFullResolution = false`, výchozí dekodér).

## Zvuk: hlasovky a hudba (FFmpeg + javax.sound)

### Nahrávání hlasovek

`AudioRecorder` na desktopu: `TargetDataLine` (48 kHz mono 16 bitů) do paměti, po skončení
`FfmpegOpusEncoder` (`libopus` z FFmpegu — LGPL build ho má staticky v libavcodec, ověřeno
`avcodec_find_encoder_by_name`) a zabalení do Oggu společným `oggOpusFile`, jako iOS. Gesto,
zámek, náhled, navázání (`joinOggOpus`) i waveform jsou společné.

- **Nastavení kodéru jako na mobilech**: 20ms rámce (`frame_duration`), režim `voip`,
  32 kbit/s; `preSkip` z `initial_padding` kodéru. Poslední neúplný rámec se doplní tichem.
- **Pozastavená linka (`stop()`) vrací z `read` nulu hned** — čtecí vlákno pak chvíli čeká,
  jinak by točilo naprázdno.
- **Úroveň = průměrný výkon v dB → 0..1** (−50 dB a níž ticho), stejně jako `averagePower` na
  iOS. Sinus s amplitudou 0,7 je −6 dB, tedy ~0,88 (ne 1).
- **Povolení k mikrofonu dává macOS při prvním otevření linky** (TCC); Java se předem zeptat
  neumí. Balíček má kvůli hovorům `audio-input` a popis v Info.plist (teď „calls and voice
  messages"); spuštěné přes Gradle dostane povolení aplikace, ze které běží.
- **Testy** `DesktopVoiceRecordingTest`: sinus → `libopus` → Ogg → zpátky `FfmpegAudioDecoder`
  (délka, signál), spojení dvou nahrávek, úroveň.
- **Ověřeno v ladicí aplikaci 25. 10. 2026** (macOS, Uložené, nic neodesláno): podržení, tah
  nahoru zamkne, úrovně kolísají podle mikrofonu, ■ zakóduje náhled (0:14 s vlnou), přehrání
  náhledu, koš. **Neověřené**: odeslání (soubor přijatý serverem), navázání po náhledu, pauza,
  Windows a Linux, zamítnuté povolení mikrofonu (linka pak nahrává ticho).

### Přehrávání

`AudioEngine` na desktopu: `FfmpegAudioDecoder` dekóduje cokoli, co umí FFmpeg (Ogg/Opus
hlasovky, MP3, AAC, FLAC…) a převede to na 48 kHz stereo 16 bitů, `SourceDataLine` z
`javax.sound` to hraje. Přehrávač, dock a fronta hudby jsou společné, desktop dodává jen tohle.

- **JVM sám Opus ani MP3 nedekóduje**; FFmpeg z JavaCPP už v projektu byl kvůli videu, takže
  nová závislost nepřibyla. LGPL build má nativní dekodéry Opusu, MP3 i AAC.
- **Rychlost (1,5×, 2×) dělá filtr `atempo`** v grafu `abuffer → atempo → aformat →
  abuffersink`, ne převzorkování — hlas se zrychlí, ale nezvýší. Mění se za běhu příkazem
  filtru (`avfilter_graph_send_command`), takže změna uprostřed nahrávky nic nezahodí.
- **Pozice z odehraných vzorků** (`longFramePosition`), ne ze zapsaných: v lince leží ~85 ms,
  které ještě nezazněly. Od posunu a změny rychlosti se počítá od kotvy (čas + pozice linky),
  vzorek výstupu je při 1,5× o půl vzorku delší kus nahrávky.
- **Do linky se píše jen tolik, kolik se vejde** (`available()`); zastavená linka by zápis
  zablokovala a vlákno přehrávače by nevzalo další povel (posun, uvolnění).
- **Posun je po rámcích** (Opus 20 ms, MP3 26 ms): FFmpeg skočí na paket před cílem, rámce
  končící před ním se zahodí, filtr se postaví načisto.
- **Dekodér i linku zavírá vlákno přehrávače**, ne `release()` z hlavního vlákna — to by mu je
  mohlo vzít uprostřed čtení. `release()` jen zastaví a vyprázdní linku, ať zvuk hned utichne.
- **Testy nad skutečnými soubory** (`FfmpegAudioDecoderTest`, `jvmTest/resources/audio`):
  Opus i MP3 vyrobené `ffmpeg -f lavfi -i sine=…` (amplituda 1/8, špička ~4000).
- **Ověřeno v ladicí aplikaci 25. 10. 2026** (macOS, hlasovka v Notifikátoru): přehrání do konce
  (konec se ohlásí, přehrávač se vrátí do klidu), průběh a vlna, rychlost za chodu, pauza drží
  pozici, pokračování. Rychlost se ukládá do nastavení — po zkoušce vrátit na 1×.
  **Neověřené**: hudba a dock na skutečné skladbě, posun na delší nahrávce (jen testem),
  Windows a Linux (`javax.sound` tam jde přes jiné ovladače), zvuk videa.

### Hudba odchází jako skladba (značky přes FFmpeg)

Vybraná, přetažená nebo vložená hudba (`AUDIO_EXTENSIONS`: MP3, M4A, FLAC, Ogg, Opus, WAV…)
odejde jako skladba s názvem, interpretem, délkou a obalem (`readAudioTags` v `core/audio/AudioTags.kt`,
volá ho `prepareAttachment`), jako na Androidu (`MediaMetadataRetriever`) a iOS. Dřív desktop
posílal hudbu jako soubor, protože JVM značky MP3 nečte.

- **Značky se hledají v kontejneru, pak u zvukového proudu**: MP3 (ID3), M4A a FLAC je nesou
  v kontejneru, Ogg u proudu. `av_dict_get` bez `AV_DICT_MATCH_CASE` hledá bez ohledu na velikost
  písmen (Vorbis píše `TITLE`). Interpret je `artist`, jinak `album_artist`.
- **Obal je proud s `AV_DISPOSITION_ATTACHED_PIC`** — FFmpeg z ID3 `APIC`, MP4 `covr` i FLAC
  `PICTURE` udělá proud s jediným paketem, hotovým JPEG nebo PNG (`attached_pic`). Zmenší se na
  320 px a uloží jako JPEG do dočasného souboru: desktop skladbu nekopíruje, vedle ní ukládat nejde.
- **Co FFmpeg neotevře nebo nemá zvukový proud, odejde jako soubor** (výjimka se zaloguje).
  Rozhoduje přípona: ostatní soubory FFmpeg ani neotevírá.
- **Testy** (`AudioTagsTest`) skládají ID3v2.3 (UTF-16 název s diakritikou, interpret, obal
  400 × 200) před dvousekundovou MP3 z `jvmTest/resources/audio`. **Neověřené v aplikaci**:
  skutečné odeslání skladby z desktopu se nezkoušelo; od `prepareAttachment` dál (pás příloh,
  `InputMessageAudio`) je to společný kód, který jede na Androidu.

## Video (FFmpeg)

GIF je v Telegramu MP4 (H.264) a JVM vlastní dekodér nemá. `VideoPlayer` na desktopu proto
dekóduje přes **FFmpeg z JavaCPP** (`org.bytedeco:ffmpeg`, LGPL build, dynamicky linkované
knihovny): `FfmpegVideoDecoder` čte snímky, swscale je převede rovnou do BGRA ve velikosti
plochy a `VideoSurface` je kreslí jako obrázky Skii. Hraje GIF, kolečko (tiché i se zvukem),
příběhy a video v prohlížeči médií; HEIC dál otevírá aplikace systému.

### Zvuk videa

- **Zvuk hraje `AudioEngine`**, tentýž přehrávač jako hlasovky (`FfmpegAudioDecoder`
  + `SourceDataLine`), nad druhým otevřením téhož souboru. Dvě čtení jednoho místního souboru
  nic nestojí a obraz i zvuk si tak drží vlastní posun bez společného demuxeru.
- **Obraz se řídí zvukem, ne naopak.** Snímek se ukáže, až pozice zvuku (odehrané vzorky linky)
  dojde k jeho PTS; ucho posun o pár desítek ms pozná, oko zahozený snímek ne. Nestíhá-li obraz
  o víc než 250 ms, snímky se zahazují bez převodu swscale (ten je dražší než dekódování),
  aspoň jeden za 250 ms se ale ukáže.
- **Bez zvuku se časuje podle hodin jako dřív**: ztlumené načtení (`load(muted = true)`, GIF),
  video bez zvukové stopy (`av_find_best_stream` ji nenajde) a systém bez zvukového výstupu.
  Když zvuk dohraje dřív než obraz, kotva se založí od snímku, na kterém skončil.
- **Ztlumení za běhu (`setMuted`) píše do linky ticho**, nezastavuje ji: hodiny obrazu jdou ze
  zvuku a zastavená linka by zastavila i obraz.
- **Rychlost dělá `atempo` ve zvuku** (hlas se nezvýší) a obraz dělí čekání toutéž rychlostí.
- **Pauza zastaví linku hned z hlavního vlákna**, ne až se probudí smyčka obrazu — dozvuk po
  stisku pauzy byl slyšet.
- **Kvality videa**: přepočítané od serveru jsou h264 a AV1; desktop nabízí h264 (FFmpeg ho
  dekóduje vždycky), AV1 jen s `libdav1d`, na který se z kompozice nedá zeptat bez nahrání
  nativních knihoven. Streamuje (viz „Streamování rozestavěného souboru").
- **Testy `DesktopVideoSoundTest`** ve skutečném čase nad `sound.mp4` / `silent.mp4`
  (`jvmTest/resources/video`, 2 s `testsrc` + sinus z `ffmpeg -f lavfi`): pozice po vteřině,
  konec, ztlumení, posun s rychlostí 2×, video bez zvukové stopy. Na stroji bez zvukového
  výstupu se testy se zvukem přeskočí.
- **Ověřeno v ladicí aplikaci 25. 10. 2026** (macOS, prohlížeč médií v Notifikátoru): MP4
  poslané jako soubor se otevře v prohlížeči místo systémové aplikace, hraje se zvukem, čas na
  obraze běží s pozicí, dohraje a jde pustit znovu, 2× zrychlí obraz i zvuk, ztlumení obraz
  nezastaví, pauza; pípnutí na poslech sedí na celé vteřiny počítadla. Video bez zvukové stopy
  hraje podle hodin. Kolečko (poslané testovacím botem přes `sendVideoNote`) se po ťuknutí
  přepne na zvuk (kruh průběhu, uplynulý čas) a po dohrání se vrátí do tiché smyčky.
  **Neověřené v aplikaci**: příběhy (tentýž přehrávač), dlouhé video a zahazování snímků,
  Windows a Linux.

### Streamování rozestavěného souboru

Video hraje, zatímco ho TDLib stahuje (`loadStreaming`): FFmpeg čte přes vlastní `AVIOContext`
(`StreamingIo` v `FfmpegInput.kt`) s čtením a posunem nad souborem v `temp/`, ne cestou.

- **Na data se čeká, mimo stažený úsek se stahování přesune k nim** (`requestFrom`). MP4
  s indexem (`moov`) na konci se tak rozběhne: FFmpeg si řekne o konec, pak o začátek.
- **Obraz a zvuk čtou každý svým vstupem**, takže si stahování přetahují — kdo čeká a stahování
  jde jinde, řekne si o ně znovu až po vteřině (jako `StreamingReader` na iOS). Na 40MB videu
  s indexem na konci se stahování přesunulo pětkrát (index a začátek pro obraz, pak pro zvuk).
- **Soubor se čte přes `FileChannel`** (NIO), ne `RandomAccessFile`: dostažený soubor TDLib
  přesune z `temp/` do `videos/` a otevřený soubor to přežije na macOS i Linuxu, na Windows jen
  otevřený se `FILE_SHARE_DELETE` — ten dává NIO, `RandomAccessFile` ne. Na Windows neověřené.
- **Čtení na data blokuje vlákno**, proto korutina rozestavěného souboru běží na `Dispatchers.IO`.
  Zrušení korutiny nativní čekání nepřeruší: načtení nese `AtomicBoolean` (`cancelled`), který
  přehrávač nastaví při odchodu (jiné video, uvolnění), a čekající čtení vrátí `AVERROR_EXIT`.
  Po 30 s bez dat čtení selže (jako na Androidu) a přehrávač ohlásí chybu.
- **FFmpeg krátké skoky vpřed nepřeskakuje, ale dočte** (`avio_seek`: velikost bufferu, tady
  64 kB, a k tomu `short_seek_threshold` 32 kB): o index
  kousek za koncem malého souboru ani o skok o pár kB dál si neřekne. Test proto stojí na 200kB
  souboru (`stream.mp4`, 4 s, index na konci, klíčový snímek každou vteřinu — x264 je jinak
  dává po 10 s a skok by se vrátil na začátek), na 15kB `sound.mp4` by nic neověřil.
- **Fragmentované MP4** (přepočítané kvality od serveru) FFmpeg čte bez HLS seznamu
  (`videoFragmentedStreamingSupported = true`, `…NeedsHls = false`).
- **Testy `DesktopVideoStreamingTest`** nad falešným stahováním, které se chová jako TDLib
  (řídký soubor plněný souvisle od místa, kam se stahování přesunulo): dekodér přečte všech 100
  snímků a řekne si o index na konci, přehrávač rozestavěný soubor přehraje i se zvukem, skok
  za stažený úsek přesune stahování k cíli, zrušené čekání skončí do vteřiny.
- **Ověřeno v ladicí aplikaci 25. 10. 2026** (macOS, 90s video 720p, 40 MB, index na konci,
  poslané testovacím botem s `supports_streaming`): video se rozběhlo do 3 s od puštění, hrálo
  dál, zatímco se soubor dostahoval a přesouval do `videos/`, dohrálo a jde přehrát znovu.
  **Neověřené v aplikaci**: skok za stažený úsek (tady se 40 MB stáhlo skoro hned; ověřuje ho
  jen test), pomalá síť, přepočítané kvality, Windows a Linux.

### Obraz

- **Proč FFmpeg, ne JCodec.** JCodec je čistá Java a ~1 MB, ale pomalý (GIFů hraje v chatu víc
  naráz), od roku 2020 se nevyvíjí a pro plné video a zvuk by se FFmpeg stejně přidával. Cena:
  nativní knihovny pro jeden systém mají 20–30 MB (Windows 30 MB).
- **Nativní jar jen pro systém, na kterém se staví** (`javacppPlatform` v `build.gradle.kts`
  sdíleného modulu), stejně jako Skia a TDLib. JavaCPP knihovny při prvním použití vybalí do
  `~/.javacpp/cache` — napoprvé to trvá kolem vteřiny, proto se dekodér otevírá jen v korutině
  přehrávače, nikdy na hlavním vlákně. Na systému bez knihoven `open` vyhodí
  `UnsatisfiedLinkError`, přehrávač nahlásí `isFailed` a zůstane náhled.
- **Cesta jde FFmpegu v UTF-8 jako `BytePointer`**, ne `String`: JavaCPP by řetězec převedl
  kódováním systému (JDK 17 na českých Windows cp1250) a soubor s diakritikou v cestě by nenašel.
- **Dekódování a převod snímků: GIF jedním vláknem, video podle jader.** Tichá smyčka (GIF,
  kolečko v bublině) má `thread_count = 1` — hraje jich víc naráz a výchozí sada vláken pro
  každý by jich vyrobila desítky. Ostatní video (prohlížeč, kolečko se zvukem, příběh) má `0`
  (podle jader) pro dekodér i převod. Naměřeno na M5 (10 jader), h264, 10 s se šumem, ms na
  snímek bez převodu / s převodem do BGRA v cílové velikosti:

  | | 1 vlákno | podle jader |
  |---|---|---|
  | 1080p, 8 Mbit/s | 3,2 / 4,1 | 0,6 / 0,9 |
  | 4K, 25 Mbit/s | 13,1 / 24,9 | 2,2 / 5,2 |

  Jedním vláknem by 4K při 60 snímcích (16,7 ms) nestíhalo ani tady a na slabším notebooku ani
  30. Převod byl po rozdělení dekodéru úzkým hrdlem (11 ms ze 13 u 4K), proto i on jde přes
  vlákna. V ladicí aplikaci 1080p30 drží proces na 15–20 % jednoho jádra.
- **Převod přes `sws_scale_frame` (FFmpeg 8), ne `sws_scale`.** Jen nové rozhraní dělí převod do
  vláken (`SwsContext.threads`) a barevný prostor i rozsah si bere ze snímku (BT.709 u HD, jinak
  BT.601) a při změně rozměrů se přenastaví samo. Starý `sws_scale` počítal vždycky BT.601
  v omezeném rozsahu, dokud se mu nenastavilo `sws_setColorspaceDetails` (HD bylo do zelena).
  Cílem je vlastní buffer (`data[0]` vyplněné, swscale ho nepřiděluje); před `av_frame_free`
  se ukazatel vynuluje, ať ho snímek neuvolní. Barvy hlídá `FfmpegVideoColorsTest` (pruhy
  v BT.709 a BT.601, `bars709.mp4` / `bars601.mp4`).
- **Hardwarové dekódování zatím ne.** FFmpeg v balíčku VideoToolbox (macOS) i Vulkan má
  (`av_hwdevice_iterate_types`), jenže po rozdělení do vláken je dekódování nejlevnější krok
  (2 ms u 4K) a snímek by se z GPU stejně stahoval kvůli převodu a Skii. Pomohlo by baterii,
  ne plynulosti — až bude na čem měřit spotřebu.
- **Snímek se zmenšuje už ve swscale na velikost plochy** (`fitSize`, testy `FitSizeTest`),
  nikdy nezvětšuje. GIF 1280 × 720 v bublině by jinak převáděl a nahrával devětkrát víc pixelů,
  než je vidět.
- **Skia obrázek snímku se zavírá ručně, na hlavním vlákně**, hned po výměně za další.
  `makeRaster` drží pixely v nativní paměti a halda o nich neví: spoléhat na GC by u GIFu
  znamenalo desítky MB za vteřinu, než se uklidí. Kreslí se na hlavním vlákně, takže v tu chvíli
  obrázek nikdo nekreslí, a co už je zaznamenané, drží si ve Skie vlastní referenci. Snímek
  z předchozího souboru nebo po uvolnění přehrávače se zahodí (`generation`).
- **Časování podle PTS od kotvy** (snímek a okamžik, kdy se pustil); pauza, skok a rychlost
  kotvu zahodí. Smyčka pokračuje na téže časové ose, aby první snímek nepřeskočil délku
  posledního. Zaostane-li dekodér o víc než 250 ms, čas se srovná od aktuálního snímku místo
  zrychleného dohánění.
- **Ověřeno na Windows** testovacími MP4 z FFmpegu v balíčku (`ffmpeg.exe` leží v nativním jaru,
  kodér `libopenh264`): 60 snímků po 33 ms, skok, smyčka, pauza, konec, cesta s diakritikou,
  barvy pruhů, vykreslení `VideoSurface` přes `ImageComposeScene`; GIFy v konverzaci
  ověřené v běžící aplikaci (23. 10. 2026). **Linux jen přeložený.**

## Obraz v obraze

Tlačítko obrazu v obraze v liště videa (prohlížeč médií) pošle video do okénka vždy navrchu
v pravém dolním rohu (`DesktopPictureInPicture.kt`) a prohlížeč zavře — v aplikaci se dá psát
dál, video hraje. Jako v Telegram Desktop.

- **Přehrávač se okénku PŘEDÁVÁ, nezakládá se nový** (`DesktopPip.show`): video jede dál bez
  škobrtnutí, i se zvukem. Stránka prohlížeče pak odejde z kompozice, `rememberVideoPlayer` ale
  přehrávač neuvolní (`heldByPip` → `orphaned`); uvolní ho až zavření okénka. Ověřeno
  `jstack`: po zavření okénka nezůstalo žádné vlákno `plume-audio`.
- **Pauzu dává jen okénko** (`pauseFromPip`). Zavírající se prohlížeč stránku pozastaví (přestane
  být vybraná, `LaunchedEffect(loaded, active)`) a okénko by stálo dřív, než se ukáže.
- **Okénko je jedno**: pustí-li prohlížeč jiné (nebo totéž) video, okénko se zavře — dva
  přehrávače by hrály přes sebe.
- **Okno se skládá v `application {}`** (`DesktopPictureInPictureWindow` v `Main.kt`, jako okénko
  hovoru), protože musí přežít zavření prohlížeče. Bez rámu, `alwaysOnTop`, **nebere fokus**
  (klávesy jdou dál do chatu), táhne se za obraz (`WindowDraggableArea`). Ovládání (pauza,
  zpět do prohlížeče, zavřít) při najetí myší.
- **Velikost tažením za roh** (`ResizeHandle`, výpočet `resizePip`): poměr stran zůstává, řídí
  osa, po které se táhlo víc, protilehlý roh stojí; delší strana 240–960 dp. Okno bez rámu se
  jinak zvětšit nedá. **Poloha myši se bere z obrazovky** (`MouseInfo`), ne z události: okno se
  při tahu za levý nebo horní roh samo posouvá a souřadnice v něm by s ním ujížděly. Velikost
  si `DesktopPip.longSide` pamatuje, dokud aplikace běží — další video se otevře stejně velké.
- **Zpět do prohlížeče** (`DesktopPip.returnToViewer`): okénko se zavře a prohlížeč se otevře
  znovu na téže zprávě v čase, kde video bylo (`MediaRoute.startSeconds`, jako čas v médiu
  z odkazu, `onReopenAt` z `AppShell`), hlavní okno jde dopředu. Hraje tedy NOVÝ přehrávač od
  celé vteřiny, ne ten z okénka — prohlížeč si přehrávač zakládá sám. U příběhu a reklamy
  tlačítko není (příběh má vlastní prohlížeč, reklamu otevírá jen konverzace).
- **Poloha z použitelné plochy obrazovky** (`getScreenInsets`), ne `WindowPosition.Aligned`:
  zarovnání bere celou obrazovku a okénko by leželo pod Dockem. Souřadnice AWT jsou logické
  body (dp okna). Pozor při ověřování: snímek obrazovky z nástroje pro ovládání počítače je
  zmenšený (obrazovka 1800 bodů, snímek 1372), poloha se tam odhaduje špatně.
- **Pozice se neukládá** (`saveProgress` proběhne při zavření prohlížeče, ne v okénku), příště
  video začne tam, kde se z prohlížeče odešlo.
- **Ověřeno v ladicí aplikaci 25. 10. 2026** (macOS): přechod do okénka s hrajícím videem
  (prohlížeč se zavře, video hraje dál), pauza a přehrání v okénku, přetažení, zavření křížkem,
  zavření okénka po novém puštění videa v prohlížeči. Testy `DesktopPictureInPictureTest`.
  Tamtéž 25. 10. později: zvětšení tahem za levý horní roh (pravý dolní stál, poměr stran
  zůstal), návrat do prohlížeče na 35 s (hrál dál od téhož místa, jedno vlákno `plume-audio`)
  a další okénko ve zvětšené velikosti.
  **Neověřené**: Windows a Linux, víc monitorů, okénko při minimalizovaném hlavním okně.

## Celá obrazovka okna

Video v prohlížeči umí okno přes celou obrazovku (tlačítko, F, dvojklik; viz
`docs/poznatky/prohlizec-medii.md`, „Myš a klávesnice"). Sdílený kód o okně neví:
`rememberWindowFullscreen()` (jen desktop, na mobilech `null`) posílá žádost přes
`DesktopWindow.requestFullscreen` a vstupní bod přepne `WindowState.placement`.

- **Compose celou obrazovku ruší JEN přechodem na Floating.** `ComposeWindow.placement = Maximized`
  jen nastaví maximalizaci a okno nechá přes celou obrazovku (zdroj `ui-desktop` 1.12). Návrat
  do maximalizovaného okna je proto Floating a po dojetí animace (na macOS vlastní plocha)
  Maximized. Napoprvé to vypadalo, že Esc nefunguje: tlačítko se přepnulo, okno zůstalo.
- **Stav se hlásí z okna** (`DesktopWindow.fullscreen`), takže i zelené tlačítko na macOS
  prohlížeč pozná. Okno, které přes celou obrazovku dal uživatel sám, prohlížeč nevrací.
- **Celá obrazovka se neukládá** jako maximalizované okno (`RememberWindowBounds` ji přeskočí):
  příští spuštění by se jinak otevřelo přes celou obrazovku.
- **Dvojklik nástroje pro ovládání počítače (computer-use) je pro Compose moc rychlý**:
  `detectTapGestures` bere druhé ťuknutí jako dvojité až po 40 ms (`doubleTapMinTimeMillis`),
  rychlejší vyhodnotí jako dvě jednoduchá. Zkouší se dvěma kliknutími po ~120 ms.
- **Ověřeno v ladicí aplikaci 25. 10. 2026** (macOS, maximalizované okno): F, dvojklik, tlačítko
  dovnitř i ven, Esc ukončí celou obrazovku a prohlížeč nechá otevřený, návrat do galerie okno
  vrátí do maximalizovaného, mezerník po kliknutí na přehrát, šipka +5 s, M. **Neověřené**:
  plovoucí okno, ukončení zeleným tlačítkem, Windows a Linux (Compose tam celou obrazovku dělá
  bez vlastní plochy).

## Úprava fotky

Ořez, otočení a kresba do fotky (`DesktopPhotoMarkupRenderer`) ve Skie — tentýž editor jako na
mobilech, stejné pořadí: tahy v souřadnicích originálu, pak otočení a ořez jednou transformací
plátna (jako iOS), JPEG s `PHOTO_JPEG_QUALITY`.

- **Skia otáčí podle EXIF sama, ImageIO ne.** `Image.makeFromEncoded` dekóduje JPEG 800 × 600
  s orientací 6 jako 600 × 800, `ImageIO.read` jako 800 × 600 (ověřeno pokusem). Editor (Coil
  na desktopu dekóduje přes `Image.makeFromEncoded`) tedy fotku ukazuje otočenou a tahy jsou
  podíly téhle podoby — renderer proto čte originál týmž voláním.
- **Rozměry přílohy se otáčejí podle EXIF** (`uprightSize` ve výběru příloh, `Codec` čte jen
  hlavičku). Dřív je dávalo ImageIO bez otočení, takže snímek z fotoaparátu na výšku měl
  prohozený poměr stran — v editoru i v bublině.
- **Skia v projektu staví cesty přes `PathBuilder`** (skiko 0.150): `Path` už `moveTo`/`lineTo`
  nemá a `Data.makeFromFileName` neexistuje (bajty přes `File.readBytes`).
- **Ověřeno v ladicí aplikaci 24. 10. 2026** (macOS): v tvorbě samolepky pero, otočení a ořez —
  vykreslená samolepka přesně odpovídá editoru. **Neověřené v aplikaci**: úprava přílohy
  v konverzaci a ve sdílení (stejný renderer, testy `DesktopPhotoMarkupRendererTest`), fotka
  s EXIF orientací (jen testem), zvýrazňovač a začernění, Windows a Linux.

## Model v zařízení (LiteRT-LM)

Gemma a Qwen běží na desktopu stejně jako na Androidu: `litertlm-jvm` má tutéž sadu tříd jako
`litertlm-android` (59, porovnáno výpisem jarů), takže runtime je jeden (`LiteRtOnDeviceAi`
v source setu `liteRtMain` modulu :ai-core, sdíleném androidMain a jvmMain) a platforma
dodá jen `LiteRtPlatform` (`DesktopLiteRtPlatform`; adresář modelů a dekodér zvuku jí předá
Plume, `core/ai/DesktopAiPlatform.kt`; moduly `:ai-*` jsou z knihovny ai-engine v `external/ai-engine`,
viz „Knihovna ai-engine" v `docs/poznatky/ai-v-zarizeni.md`). Samotnou knihovnu má modul :ai-litert, který
desktopApp přibaluje přímo (`runtimeOnly`); ai-core ho najde za běhu (`BundledModelRuntime`).
Na Androidu je týž modul součást z Google Play, viz „Runtime jako součást z Google Play"
v `docs/poznatky/ai-v-zarizeni.md`. Gemini Nano tu není; směrovač na jeho místo dostane
`NoopOnDeviceAi` a „Automaticky" ho přeskočí. Obecné poznatky k modelům jsou
v `docs/poznatky/ai-v-zarizeni.md`.

- **Kód nad LiteRT-LM je v `commonMain` modulu :ai-litert, knihovnu si bere každá
  platforma sama** (`litertlm-android` v androidMain, `litertlm-jvm` v jvmMain); závislost na
  společném setu by dala Androidu obě kopie týchž tříd. Překlad každé platformy vidí tu svou
  a stačí to.
- **`litertlm-jvm` je přeložený pro Javu 21** (class file 65). Na Javě 17 se nenačte
  (`UnsupportedClassVersionError`, je to `LinkageError`, takže skončí jako „nativní knihovna se
  nenačetla" a selhání modelu). **Compose balí s JDK, na kterém běží Gradle**, a release běží
  se `setup-java 17` — balíček by tedy dostal Javu 17. desktopApp proto bere pro jlink i `run`
  JDK 21 z toolchainu (`runtimeLauncher`); kód zůstává na `jvmToolchain(17)`. Na starší Javě
  se model vůbec nenabídne (`DesktopLiteRtPlatform.javaSupported`). Lokálně se balilo s JDK 25
  (tím běžel Gradle) a chyba se neukázala — přišlo se na ni až testem na `jvmToolchain(17)`.
- **Do balíčku jen nativní knihovna systému** (plugin `plume.litertlm-desktop`, `LiteRt.kt`
  v build-logic): jar nese JNI pro Windows x64, macOS arm64 a Linux x64/arm64 (134 MB zabalených,
  385 MB vybalených), po přepisu na Windows 19 MB (`litertlm_jni.dll` 53 MB vybalená). Vlastní
  atribut vedle přepisu TDLib; Gradle oba přepisy zřetězí. Knihovnu za běhu vybaluje
  `NativeLibraryLoader` z `com/google/ai/edge/litertlm/jni/<systém>-<arch>/` do `java.io.tmpdir`;
  co v jaru není, aplikace pozná předem (`nativeLibraryBundled`) a model nenabídne — Intel Mac
  knihovnu nemá vůbec.
- **Modely v `%LOCALAPPDATA%\Plume`, ne v `%APPDATA%`.** Data aplikace jsou v Roaming, který se
  v doménovém profilu synchronizuje mezi počítači; gigabajty modelu tam nepatří. Na macOS
  a Linuxu ve složce dat, s `-Dplume.dataDir` (ladicí běh) pod ní (`aiModelsDirectory`).
- **Stahování drží korutina procesu**, ne úloha jako WorkManager. Aplikace běží, dokud ji
  uživatel neukončí (zavřené okno ji schová do oznamovací oblasti); po ukončení zůstane `.part`
  a Nastavení nabídne „Pokračovat ve stahování".
- **Paměť počítače z `com.sun.management.OperatingSystemMXBean`** — potřebuje modul
  `jdk.management` v runtime z jlinku (přidaný do `modules(…)`).
- **Obraz přes ImageIO, zvuk přes FFmpeg.** Fotka se zmenší a zakóduje do PNG (WebP ImageIO
  nečte, popis se pak nenabídne). Zvuk dekóduje `FfmpegAudioDecoder` (`DesktopAudioClips`, 48 kHz stereo pro
  reproduktor) a na 16 kHz mono se dostane průměrem kanálů a tří vzorků — 48 000 je přesně
  trojnásobek 16 000.
- **Úsporný režim a přehřátí desktop nesleduje** (`NoDeviceLoad`), takže věta „v úsporném
  režimu model sám nic nepočítá" se v Nastavení neukáže (`OnDeviceAiSettingsViewModel.tracksLoad`).
  Texty AI mluví o „zařízení", ne o „telefonu".
- **GPU na Windows s Intel UHD 770 nejde** („Failed to create engine" v
  `llm_litert_compiled_model_executor_factory.cc`) a jede se na procesoru; jiné grafiky
  neověřené.
- **Na Macu s Apple Silicon jede GPU přes WebGPU nad Metalem**, ne přes vlastní Metal backend.
  Knihovna pro `darwin-aarch64` nese obojí (`ml_drift/metal` i Dawn), ale zaregistruje jen
  akcelerátor „GPU WebGPU" a log pak říká `Selected adapter: Apple M5, arch=metal-3, …,
  backend=Metal`. Hláška `Failed to create OpenCL context` vedle toho je neškodná, OpenCL na
  Macu není a GPU jede dál.
  - **Změřeno na M5 s Gemmou 4 E4B** (dočasná sonda nad `LiteRtEngineFactory`, JDK 21, tři
    věty česky): GPU načtení 7,9 s napoprvé a 1,4 s z mezipaměti, první token 0,7–1,4 s,
    ~34 tokenů/s. CPU načtení 2,4 s, první token 0,6 s, ~13 tokenů/s. GPU tedy generuje asi
    2,7× rychleji a obě odpovědi byly správně česky.
  - **Mezipaměť v `cacheDir` je zhruba velikost modelu ZA KAŽDÝ backend**: pro GPU
    `…_mldrift_weight_cache.bin` (2,2 GB) a `…_mldrift_program_cache.bin` (17 MB), pro CPU
    `….xnnpack_cache` (2,2 GB). Kdo vyzkouší oba backendy, má v `ai-cache` dvakrát víc než model.
  - V přihlášené aplikaci neověřené. Aplikace o GPU u LiteRT-LM žádá vždy
    (`DesktopLiteRtPlatform.gpu`), takže by měla jet tímtéž.
- **Emoji ve vstupu shodí celou JVM** (`EXCEPTION_UNCAUGHT_CXX_EXCEPTION` v `KERNELBASE.dll`,
  Java vlákno v `LiteRtLmJni.nativeSendMessageAsync`). HotSpot předává řetězec přes JNI
  v „modifikovaném UTF-8": znak mimo základní rovinu Unicode (😊, 👍, 🌧) jako dvojici
  náhradních znaků (CESU-8). Nativní strana LiteRT-LM na tom vyhodí výjimku C++, kterou nikdo
  nechytí, a proces skončí bez šance na `catch`. Stačí jeden smajlík: „Ahoj 😊" spadne,
  „Ahoj ☔" (základní rovina) projde. Shrnutí skutečného chatu tak zavřelo aplikaci hned
  napoprvé. `DesktopLiteRtPlatform.modelText` proto znaky mimo základní rovinu z textu pro
  model vypouští; odpověď modelu emoji obsahovat smí (opačný směr dorazí celý, ověřeno 😂 👍 ❤️).
  ART na Androidu posílá standardní UTF-8 a shrnutí s emoji tam na Foldu fungovalo.
  **Jak se na to přišlo:** v logu před pádem byl `mel_filterbank` a vypadalo to na přepis
  hlasovky — jenže zvukový kodér Gemmy se hlásí při každém načtení enginu; spuštěné bylo
  shrnutí. Rozhodla až sonda s krátkými prompty s emoji a bez nich.
- **JavaCPP počítá do limitu i model.** FFmpeg (zvuk, video) jde přes JavaCPP, které odmítne
  alokovat, když FYZICKÁ paměť celého procesu přesáhne `maxPhysicalBytes` (výchozí dvojnásobek
  haldy). Načtený model leží mimo haldu, ale v procesu: po Qwen3 4B spadl dekodér hlasovky na
  `OutOfMemoryError: Physical memory usage is too high: physicalBytes (2076M) > maxPhysicalBytes
  (2048M)`. Na počítači s 8 GB (halda ~2 GB, limit ~4 GB) by po prvním shrnutí s Gemmou
  přestaly hrát hlasovky i video. `main` proto limit vypíná
  (`org.bytedeco.javacpp.maxPhysicalBytes=0`, musí být před první třídou JavaCPP); se stejnou
  vlastností prošlo dekódování i po načtení modelu.
- **Ověřeno na Windows (i7-13700K, 64 GB, Intel UHD 770) dočasným testem na JVM**
  nad skutečnými soubory a nativní knihovnou (bez přihlášení — ladicí data drží jiná instance):
  stažení s kontrolou velikosti (Qwen3 0,6B 11 s, Gemma E2B 1:16, Qwen3 4B 1:48), načtení na
  CPU po selhání GPU, druhá odpověď bez načítání. **Gemma E2B**: česká odpověď správně (12,5 s
  s načtením, pak 3 s), popis obrázku skoro přesně („oficiální klient" místo neoficiálního),
  přepis české hlasovky (syntéza hlasem Microsoft Jakub, WAV přes FFmpeg) bez chyby za 11 s.
  **Qwen3 0,6B** česky nesmysly (10–13 s), **Qwen3 4B** taky („Protože zachrušíš auto před
  deštníkem.", 15–47 s). **V přihlášené aplikaci** (ladicí běh z balíčku na JDK 21): stažení
  Gemmy E4B z Nastavení, rada pod hlasovkou s výčtem modelů a shrnutí 30 zpráv česko-slovenského
  chatu plného emoji s Qwen3 4B na CPU za 82 s (vstup 1 137 z 2 560 tokenů podle odhadu).
  Qwen ve shrnutí nedodržel pokyn psát o čtenáři ve druhé osobě („Já řekl…") a ze slovenštiny
  si vymyslel podrobnosti; Gemma pokyn drží. macOS a Linux neověřené.

## EuroLLM na desktopu (llama.cpp)

Druhý runtime vedle LiteRT-LM (obecně „EuroLLM přes llama.cpp" v `docs/poznatky/ai-v-zarizeni.md`).
Kód je týž jako na Androidu (:ai-llamacpp, čistě JVM), knihovnu `libai_engine_llama.dylib` /
`ai_engine_llama.dll` / `libai_engine_llama.so` překládá :ai-llamacpp-desktop (úloha
`buildLlamaCppDesktop`) ze stejného CMakeLists a dává ji do jaru, který desktopApp přibaluje
(`runtimeOnly`). `shared` najde runtime jako LiteRT-LM (`BundledModelRuntime(LLAMACPP_ENGINE_FACTORY)`).

- **Jen pro systém a architekturu, na kterých se staví** (jako TDLib a LiteRT-LM), pod
  `eu/tintera/ai/llamacpp/native/<systém>-<arch>/` v jaru. `LlamaNative` ji vybalí do
  `ai-cache/llamacpp/<otisk obsahu>/` a načte cestou; bez knihovny v jaru (Android) ji načte
  jménem. **Složka podle otisku, ne přepis staré kopie**: nahranou DLL Windows nepřepíše ani
  nesmaže, takže nová verze vedle běžící staré by jinak neměla kam; starší složky se uklidí,
  když jdou smazat.
- **CMake z Android SDK** (`cmake;3.31.0`, s ním Ninja), stejný jako pro Android; jinak `cmake`
  z PATH. Překladač systémový: Xcode Command Line Tools, MSVC (`vswhere` + `vcvarsall`, statické
  CRT, jako toasty), GCC/Clang. Bez submodulu, CMake nebo překladače se úloha lokálně přeskočí
  s varováním (EuroLLM se pak nenabídne), **na CI je to chyba**. Release workflow proto dělá
  checkout se submoduly (`recursive`, llama.cpp je vnořený v ai-engine) a `setup-android` instaluje `cmake` — a taky `ndk`, protože AGP NDK
  chce už při KONFIGURACI :ai-llamacpp-android (`ndkVersion`), i když se staví jen
  desktop. **Bez NDK neprojde žádný Gradle build** („License for package NDK … not accepted",
  s `android.builder.sdkDownload=false` „NDK not configured"); NDK 29 chce licenci Android SDK
  Preview, kterou je třeba přijmout (`sdkmanager --licenses`).
- **Na Macu s Apple Silicon GPU přes Metal**, jinde jen CPU (`DesktopLiteRtPlatform.gpu`).
  Aplikace o GPU žádá stejně jako u Gemmy, a když Metal selže při načtení nebo před prvním
  tokenem, spadne na CPU a do konce procesu si to pamatuje — pro llama.cpp zvlášť, GPU Gemmy
  zůstává. Naměřeno na M5 s EuroMoE 2,6B a promptem kolem 2 000 tokenů (shrnutí 60 řádků chatu):
  **první token 7,7 s na CPU, 0,58 s na Metalu** (13×), **generování 95 a 192 tokenů/s** (2×).
  - **Shadery vložené v knihovně** (`GGML_METAL_EMBED_LIBRARY`), jinak by Metal hledal
    `default.metallib` vedle knihovny — ta leží vybalená v keši. Překládají se při prvním
    načtení (první odpověď o ~0,3 s delší). Knihovna tím narostla z 5,3 na 10,9 MB.
  - **CPU musí být CPU**: s Metalem v buildu nestačí `n_gpu_layers = 0`. llama.cpp dá modelu
    GPU sám (výchozí je „všechny vrstvy na GPU") a s `op_offload` tam posílá i velké dávky vah
    z paměti CPU, takže by při náhradě po selhání Metalu jel zase přes Metal. Na CPU proto
    prázdný seznam zařízení (`devices = {nullptr}`) a `op_offload` i `offload_kqv` vypnuté.
  - Accelerate (BLAS) zůstává zapnutý, je to systémový framework.
- **Instrukce procesoru jako na Androidu**: arm64 `armv8.2-a+dotprod+fp16` (všechna Apple
  Silicon), x86_64 výchozí sada ggml bez `GGML_NATIVE`, tedy AVX2, FMA, F16C a BMI2. Na starším
  procesoru by první shrnutí shodilo JVM na SIGILL, proto `DesktopLiteRtPlatform.llamaCppCpuSupported`:
  na x86_64 se ptá HotSpotu na `UseAVX` (JVM ho při startu nastaví podle CPUID i podle toho, jestli
  systém registry AVX ukládá; ≥ 2 = AVX2), na Linuxu arm64 na `asimddp` v `/proc/cpuinfo`.
  Windows na ARM knihovnu nemá (MSVC pro ARM chce `GGML_NATIVE`).
- **OpenMP vypnuté** i tady: na Windows by chtělo `vcomp140.dll` z VC++ Redistributable.
- **Vlákna: polovina logických jader, nejvýš 8** (na Androidu 4). Polovina je zhruba počet
  fyzických jader u procesorů se dvěma vlákny na jádro; strop drží výpočet pryč od úsporných
  jader velkých procesorů.
- **Emoji ve vstupu projdou** (JNI jede v bajtech UTF-8), na rozdíl od LiteRT-LM, které je
  z textu pro model vypouští — `modelText` se týká jen jeho.
- **Ověřeno na macOS (Apple M5, 32 GB)**: knihovna `minos 14.0`, závisí jen na systému,
  Accelerate a Metalu. Test `LlamaCppDesktopTest` (`-PllamaCppTestModel=<soubor.gguf>`) s EuroMoE 2,6B:
  načtení 1,8 s, odpověď na „Ahoj 😊 Napiš jednou větou česky, co je Praha." za 0,23 s, správně
  česky; od Metalu test pouští CPU i GPU. Dočasný test na classpath desktopApp: `canRun` pustí EuroMoE i EuroLLM 9B, runtime se
  najde reflexí a odpoví i na vstup s emoji. **Neověřené: Windows a Linux (ani překlad),
  zabalená aplikace (DMG, MSI) a stažení modelu z Nastavení v přihlášené aplikaci.**

## Co platforma (zatím) neumí

**Hovory** přes ntgcalls (`docs/poznatky/hovory.md`, „Desktop"), se zvukem i videem, bez
přepínání kamery; náhled kamery před spojením jen na macOS.

Prázdné `actual` volí chování, které sdílený kód už umí ohlásit, ne tiché nic: HEIC se otevírá
v aplikaci systému (`viewerUnsupportedFormats`), kamera pro kolečka je `null` (nenabídne se). Seznam chybějícího je v `docs/roadmap.md`, sekce Desktop.

- **Výběr příloh je AWT `FileDialog`** (na macOS nativní panel). Soubor se nekopíruje — na
  rozdíl od mobilů tu žádný dočasný adresář výběru není. Fotka (co přečte ImageIO) jde jako
  fotka, ostatní včetně videa jako soubor.
- **Modální `FileDialog` se otevírá přes `showLater`** (`core/ui/FileDialogs.kt`), nikdy
  `isVisible = true` přímo z kódu Compose. Volání blokuje a spustí vnořenou smyčku událostí,
  která dál kreslí snímky; běželo-li v korutině na `FlushCoroutineDispatcher` (tak „Uložit
  jako…" v prohlížeči: `scope.launch` → `prepareSaveAs` → dialog), vyprázdnil snímek tentýž
  dispatcher znovu uprostřed jeho běhu. Aplikace pak spadla řadou výjimek, žádná z nich
  v našem kódu: `CoroutinesInternalError` s `ClassCastException` (`CompletedContinuation` →
  `DispatchedContinuation`, `ChannelSegment` → `Boolean` v `GlobalSnapshotManager`, `Symbol`
  → `PreparedMedia`) a nakonec `ConcurrentModificationException` ve
  `FlushCoroutineDispatcher`. Poznat to jde podle `Dialog.setVisible` uprostřed zásobníku
  mezi dvěma `FlushCoroutineDispatcher.flush`. `EventQueue.invokeLater` dialog odloží za
  konec vyprázdnění. Totéž platí pro každý jiný modální dialog AWT/Swing.
- **Vložení ze schránky a přetažení souborů** mají vlastní oddíl výš.
- **`Desktop.browse`/`open` na Linuxu bez GNOME knihoven nefungují**, náhradou je `xdg-open`.
- **Titulek okna na Linuxu se motivem neřídí** (`WindowTitleBarAppearance` tam nedělá nic).
  Kreslí ho správce oken a AWT běží přes X11 (na Waylandu XWayland). Zvažované cesty, nic
  z toho neověřené, protože Linux na zkoušku není:
  - **Tmavý titulek podle motivu na GNOME**: vlastnost okna `_GTK_THEME_VARIANT = "dark"`
    přes JNA (`Native.getComponentID` + `XChangeProperty` z libX11), přepnutelná za běhu.
    Nejisté je, jestli ji respektuje i `mutter-x11-frames`, který od GNOME 44 kreslí titulky
    X11 oken. Barvu titulku tak nastavit nejde.
  - **Barva titulku jen na KDE**: KWin čte `_KDE_NET_WM_COLOR_SCHEME` (cesta k souboru
    barevného schématu, `.colors`) a Breeze podle něj barví titulek; soubor by se generoval
    z palety. Na GNOME nic nedělá.
  - **Vlastní titulek v Compose** (okno bez rámu) by šel všude, ale tahání, dvojklik,
    přichytávání a změnu velikosti by bylo nutné dodělat ručně — za tu cenu nestojí.
- **Mini aplikace se hlásí jako `tdesktop`** (`webAppPlatform`), WebView ale není.
- **Mini aplikace bez WebView řekne, že nejde** (`webAppWebViewAvailable = false`, `WebAppScreen`):
  dřív se točil `LoadingIndicator` donekonečna, protože `WebAppWebView` na JVM nic nekreslí
  a `onPageLoaded` nepřijde. Obrazovka se dál otevírá ze všech vstupů (tlačítko Open, tlačítka
  pod zprávou, odkazy) a ukáže `IntroEmptyState` pod hlavičkou s ✕. `WebAppViewModel.start` se
  nevolá: server by jinak mini aplikaci zaevidoval jako spuštěnou (`openWebApp`) a ptala by se
  i na souhlas, ač se nic nenačte. Ověřeno v ladicím desktopu na BotFatherovi (Open → hláška → ✕).
- **Test `DocumentKindTest` tvrdil, že MP4 otevře prohlížeč na každé platformě.** Na desktopu
  to neplatí; commonTest teď běží i na JVM (`jvmTest`), takže takové „všude" předpoklady
  vyplavou.

## Build

- **`compose.desktop.currentOs`** jen ve vstupním bodu: Skia pro systém, na kterém se staví.
- **`kotlinx-coroutines-swing` je povinné** — bez něj `Dispatchers.Main` na JVM neexistuje
  a `viewModelScope` spadne.
- **Moduly JDK pro jlink** podle `./gradlew :client:desktopApp:suggestRuntimeModules`; chybějící
  modul se ukáže až za běhu zabalené aplikace, ne při buildu.
- **`java` v `.gradle.kts` je accessor rozšíření Java pluginu**, ne balíček: `java.nio.file.Files`
  napsané plně se nepřeloží („Unresolved reference 'nio'"), musí být importované.
