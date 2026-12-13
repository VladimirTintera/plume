# Komunity

Komunita (TDLib 1.8.70, wrapper 18.0.0) spojuje několik supergroup a kanálů pod jedním názvem
a fotkou, s vlastními správci a nastavením notifikací. Sama chatem není: je to seznam chatů.
Oficiální aplikace ji v době psaní (11/2026) neukazovaly, takže vzhled nemá předlohu a stojí na
vzorech Plume (list panel jako Fotky a videa, bloky řádků, `ConfirmDialog`).

## Skladba

- **`CommunityRepository`** (`core/telegram`, implementace `TdlCommunityRepository`, eagerně
  v `accountModule`): seznam komunit, plné údaje, zakládání a správa. **Objekt komunity chodí
  jen updatem** (`updateCommunity`), funkce „dej komunitu podle id" není — repository drží mapu
  všeho, co TDLib ohlásil, a `joined` je výřez, kde je účet zakladatel, správce nebo člen.
  Ohlášené jsou i komunity cizích skupin (role `Left`). Po přihlášení `getJoinedCommunities`
  TDLib přiměje komunity ohlásit; vrácená id se nepoužijí, objekty dorazí updatem před odpovědí.
- **Seznam** (`CommunitiesScreen`, `CommunitiesRoute`): menu účtu → Komunity, položka jen
  tehdy, když je účet v nějaké komunitě (jako zamčené chaty). ViewModel nemá, `joined` stačí.
- **Detail** (`CommunityScreen`, `CommunityViewModel`, `CommunityRoute`): hlavička, chaty,
  ztlumení; správce navíc přidá a odebere chat, vyřídí žádosti, přejmenuje, zakladatel smaže.
  Sheety a dialogy jsou stav obrazovky (`remember`), data a akce ViewModel.
- **Profil skupiny a kanálu** (`ProfileCommunity`, vlastní `ProfileCommunityViewModel`, ať
  profil nenese další závislost): řádek „Komunita" (`SupergroupFullInfo.communityId`) a u
  vlastního chatu mimo komunitu „Založit komunitu".
- **Servisní zprávy** „Chat byl přidán do komunity" a „… se připojil(a) z komunity" jsou
  klikací (`ServiceOpen.Community` → `MessageAction.OpenCommunity` →
  `ConversationNavEvent.OpenCommunity` → `ConversationNavigation.onOpenCommunity`). „Odebrán
  z komunity" id komunity nenese, takže nikam nevede.

## Správa komunity

V detailu komunity (`CommunityScreen`, `CommunityViewModel`) a v profilu jejího chatu.

- **Fotka** (⋮ → Změnit fotku / Odebrat fotku, `setCommunityPhoto`; odebrání = `photo = null`):
  stejná cesta jako fotka skupiny — výběr příloh, ořez na čtverec (`ProfilePhotoCrop`,
  `PhotoCropOverlay`), `ProfilePhotoFile.toInputChatPhoto`. Komunitu s novou fotkou pošle
  `updateCommunity`, detail ji tedy nemusí číst znovu. Smí zakladatel a správce s `canChangeInfo`.
- **Člen chat jen navrhne.** `addCommunityChat` od toho, kdo seznam chatů měnit nesmí, pošle
  správcům žádost a TDLib to ohlásí CHYBOU `COMMUNITY_REQUEST_CREATED`. Repository z ní dělá
  úspěch (`CommunityAddChat.Requested`) a hláška řekne „Návrh poslán správcům". Proto má řádek
  „Přidat chat" / „Navrhnout chat" každý člen (`CommunityInfo.addsChatsDirectly`); vhodné chaty
  (`getSuitableCommunityChats`) jsou jeho vlastní.
- **„Členové přidávají chaty bez schválení"** (`setCommunityPermissions.can_edit_chat_list`) má
  v bloku Členové správce s `canBanMembers` (to dokumentace TDLib k té funkci chce). Na testovací
  komunitě byla volba po založení zapnutá.
- **Skrytý chat** (`addCommunityChat.is_hidden`): ve výběru chatu přepínač „Jen pro správce", jen
  pro toho, kdo chaty spravuje, a jen když je co přidat. Skryté chaty už detail značil.
- **Vyloučení z komunity** (`toggleCommunityMemberIsBanned`) je v nabídce člena v profilu chatu,
  který do komunity patří (`MemberActionsSheet.onBanFromCommunity`, `ProfileCommunityViewModel`).
  Vyloučený zmizí ze VŠECH chatů komunity; potvrzení proto nejdřív načte chaty, které člen
  vlastní (`getCommunityMemberChats`) — ty se s vyloučením z komunity odeberou — a do té doby
  nejde potvrdit. Hláška jde do snackbaru profilu.
  - **Nabídka člena se otevře, jen když správce SKUPINY smí něco udělat** (`MemberActions.any`);
    správce komunity, který ve skupině práva nemá, k vyloučení z komunity tudy nedojde.
- **Hledání zpráv v komunitě** (⋮ → Hledat zprávy, `SearchMessagesChatTypeFilterCommunity`):
  `ChatSearchRoute` nese komunitu a hledání ji má jako filtr (`MessageSearchFilter.community`)
  se štítkem „Komunita: …" v řádku filtrů. Druh chatu ji zruší — TDLib bere jeden filtr druhu
  chatu. Komunita patří jednomu účtu, takže hledání z ní běží jen v něm, i v režimu Všechny
  účty, a po zavření se filtr komunity z hledání účtu zase smaže (jinak by příští běžné hledání
  zůstalo omezené). Hledání stojí nad detailem komunity, zpět vede do ní.
- **Správce povýšit ani vypsat členy TDLib neumí** (funkce na to není) — počet správců je
  v plných údajích, nic víc.
- **Ověřeno na emulátoru** (Pixel 10 Pro Fold, testovací účet VT jako vlastník „Plume test
  komunita"): ⋮ s Hledat zprávy, Přejmenovat, Změnit fotku a Smazat; blok Členové s přepínačem;
  hledání se štítkem komunity vrátilo zprávy jen z „Plume test moderace"; zpět z hledání do
  komunity; v profilu skupiny u Notifikátora „Vyloučit z komunity" a potvrzení (zrušené —
  vyloučení by bot opustil testovací skupinu). **Neověřeno:** skutečné vyloučení a chaty, které
  člen vlastní, změna fotky (výběr z galerie), návrh chatu od člena a skrytý chat (testovací účet
  nemá další vhodný chat), desktop, iOS.

## Sbalení v seznamu chatů

Komunita může mít chaty v seznamu chatů **sbalené do jedné položky** („Sbalit chaty v seznamu
chatů" v detailu, `toggleCommunityAreChatsCollapsed`, `Community.areChatsCollapsed`). Volba
patří účtu a server ji rozešle i ostatním zařízením.

- **TDLib dává jen příznak, položku skládá klient.** Žádný „seznam s komunitou" není: chaty
  v `ChatPosition` zůstávají, jak jsou. `ChatsViewModel.shownState` je `state` prohnaný
  `collapseCommunities` (`features/chats/CommunityRows.kt`, testy `CommunityRowsTest`); kreslí
  ho všechny tři seznamy (jeden účet, víc účtů, sbalený panel). Výběr, triáž, karty a akce
  pracují dál se `state`, kde jsou chaty jednotlivě.
- **Položka je `ChatSummary` s `community`** a umělým id (`communityRowId`, u dna `Long`, kam
  žádné id chatu nesahá). Stojí na místě nejvýš položeného chatu komunity (je-li připnutý, je
  mezi připnutými), náhled je jeho poslední zpráva s názvem chatu místo odesílatele, nepřečtené
  a zmínky jsou součet, ztlumená je jen celá. Ťuknutí i podržení otevře detail komunity
  (`ChatListNavigation.onOpenCommunity`, `openRow`); tah, výběr ani nabídka chatu ji neberou
  (`chatSwipeEffect`, `isSelectable`). Je vybraná, když je vedle otevřený některý z jejích chatů.
- **Chaty komunity nesou jen plné údaje**, takže `TdlCommunityRepository.collapsed` je jednou
  přečte (`getCommunityFullInfo`) pro každou nově sbalenou komunitu a dál je bere z
  `updateCommunityFullInfo`. Dokud je nezná, chaty se ukazují jednotlivě.
- **Na iOS se komunita bez fotky nesbalí**: plné údaje bez fotky tam aplikaci shodí (viz „Pravidla
  a pasti"), takže se o ně repository neřekne (`tdlibJsonRepairWired`, `photoFileId == null`).
- **Jen hlavní seznam a jeho složky**, archiv zůstává po chatech. Podle TDLib rozbalená komunita
  zmizí ze všech složek — co to znamená pro sbalenou komunitu ve složce (je tam jako položka?),
  ověřené není; Plume ji ve složce sbalí z chatů, které v ní jsou.
- **Spojená společná skupina** (režim Všechny účty): když jeden účet komunitu sbalí a druhý ne,
  ukázal společný seznam jen položku komunity — chat se do ní u obou „schoval". Nevadí, ale ví
  se o tom.
- **Ověřeno na emulátoru** (Pixel 10 Pro Fold, testovací účet VT jako vlastník „Plume test
  komunita"): zapnutí sbalení, položka komunity místo „Plume test moderace" v režimu Všechny
  účty i v seznamu jednoho účtu, ťuknutí otevře detail, vypnutí vrátí chat zpátky (volba
  vrácená). **Neověřeno:** komunita s víc chaty a nepřečtenými, složky, sbalený panel, desktop
  a iOS.

## Navigace

- **Seznam i detail jsou `Panes.list()`.** Na široké ploše nahradí seznam chatů a chat
  z komunity se otevře vedle (`openConversation`); nad konverzací nebo profilem se detail
  otevře vlevo a konverzace zůstane. Na telefonu je to obyčejná historie.
- **Tatáž komunita je v zásobníku jen jednou** (`openCommunity` v `AppShell`): servisní zpráva
  v chatu otevřeném z komunity by jinak přidala druhou kopii a zpět by vedlo na stejnou
  obrazovku. Starší kopie se odebere a nová jde navrch — na telefonu se tak komunita ukáže
  i nad konverzací, na široké ploše zůstane vlevo.
- **Prázdný pravý panel vedle SEZNAMU komunit neradí „vyber chat vlevo"**, ale „vyber komunitu
  vlevo a v ní chat" (`detailPlaceholderFor` v `app/shell/DetailPlaceholders.kt`): chat se vybírá
  až v detailu komunity. Vedle detailu zůstává obyčejný placeholder, tam chaty vlevo jsou.

## Pravidla a pasti

- **Plné údaje bez fotky shazovaly wrapper** (`communityFullInfo.photo`, viz CLAUDE.md,
  „Odpovědi TDLib, které wrapper nerozebere"). Obchází to `TdlibJsonRepair` na Androidu
  a desktopu; **na iOS detail komunity bez fotky aplikaci shodí**, dokud to neopraví wrapper
  (g000sha256/tdl-coroutines#197).
- **„Založit komunitu" se nabízí jen chatu, který server vrátí z `getSuitableCommunityChats`.**
  Vlastnictví (`canCreateCommunity` v profilu) je jen předběžné síto, aby se seznam vhodných
  nečetl u každého profilu; odmítnutí až po vyplnění názvu by bylo horší než chybějící řádek.
  Na testovacím účtu byla vhodná jen supergroupa, kterou vlastní — co přesně server bere
  (kanály? základní skupiny?), ověřené není.
- **Práva**: přejmenovat a měnit fotku smí zakladatel a správce s `canChangeInfo`, přidávat
  a odebírat chaty a vyřizovat žádosti zakladatel a správce s `canEditChatList`, vylučovat členy
  a měnit jejich práva správce s `canBanMembers`, smazat jen zakladatel. Člen chat navrhuje
  (viz „Správa komunity").
- **Ztlumení se zapisuje celým objektem nastavení** (`withMuteFor`), stejně jako u chatů;
  poslední `notificationSettings` drží repository z plných údajů a z `updateCommunityFullInfo`.
- **Chat komunity, který TDLib nezná** (soukromý kanál, kde účet není), se v seznamu vynechá —
  `getChat` selže a název by nebylo odkud vzít.
- **Co zatím chybí**: počet členů komunity a vlastní návrhy člena (`getCommunityAddChatRequests`
  vrací členovi jeho žádosti, Plume je nevypisuje). Správce povýšit ani seznam členů vypsat TDLib
  neumí (funkce na to není).

## Ověření

- **Desktop, testovací účet VT (…527)**, komunita „Plume test komunita" se skupinou „Plume test
  moderace" (id 1093171477912): menu účtu → Komunity → detail (hlavička, chat, Přidat chat,
  ztlumení), otevření chatu vedle, ťuknutí na servisní zprávu, výběr chatu s prázdným stavem,
  ⋮ → Přejmenovat (naostro tam a zpět), ztlumení zapnout a vypnout (po odpovědi serveru drží),
  blok „Komunita" v profilu skupiny.
- **Neověřené**: založení komunity z profilu (testovací účet nemá další vhodnou skupinu),
  žádosti o přidání (chce druhý účet s vlastní skupinou), odebrání chatu a smazání komunity
  (testovací komunita zůstává), Android a iOS na zařízení.
