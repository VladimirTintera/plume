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

## Navigace

- **Seznam i detail jsou `Panes.list()`.** Na široké ploše nahradí seznam chatů a chat
  z komunity se otevře vedle (`openConversation`); nad konverzací nebo profilem se detail
  otevře vlevo a konverzace zůstane. Na telefonu je to obyčejná historie.
- **Tatáž komunita je v zásobníku jen jednou** (`openCommunity` v `AppShell`): servisní zpráva
  v chatu otevřeném z komunity by jinak přidala druhou kopii a zpět by vedlo na stejnou
  obrazovku. Starší kopie se odebere a nová jde navrch — na telefonu se tak komunita ukáže
  i nad konverzací, na široké ploše zůstane vlevo.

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
- **Práva**: přejmenovat smí zakladatel a správce s `canChangeInfo`, přidávat a odebírat chaty
  a vyřizovat žádosti zakladatel a správce s `canEditChatList`, smazat jen zakladatel.
  `CommunityPermissions.canEditChatList` (členové smějí navrhovat chaty) Plume zatím nevyužívá:
  co přesně `addCommunityChat` od člena udělá (žádost?), ověřené není, a tak člen tlačítko nemá.
- **Ztlumení se zapisuje celým objektem nastavení** (`withMuteFor`), stejně jako u chatů;
  poslední `notificationSettings` drží repository z plných údajů a z `updateCommunityFullInfo`.
- **Chat komunity, který TDLib nezná** (soukromý kanál, kde účet není), se v seznamu vynechá —
  `getChat` selže a název by nebylo odkud vzít.
- **Co zatím chybí**: počet členů komunity, správa správců (`CommunityAdministratorRights`),
  vyhazování (`toggleCommunityMemberIsBanned`), fotka komunity (`setCommunityPhoto`), skryté
  chaty při přidání (`isHidden`), sbalení chatů komunity v seznamu (`areChatsCollapsed`)
  a hledání zpráv v komunitě (`SearchMessagesChatTypeFilterCommunity`) zatím nejsou.

## Ověření

- **Desktop, testovací účet VT (…527)**, komunita „Plume test komunita" se skupinou „Plume test
  moderace" (id 1093171477912): menu účtu → Komunity → detail (hlavička, chat, Přidat chat,
  ztlumení), otevření chatu vedle, ťuknutí na servisní zprávu, výběr chatu s prázdným stavem,
  ⋮ → Přejmenovat (naostro tam a zpět), ztlumení zapnout a vypnout (po odpovědi serveru drží),
  blok „Komunita" v profilu skupiny.
- **Neověřené**: založení komunity z profilu (testovací účet nemá další vhodnou skupinu),
  žádosti o přidání (chce druhý účet s vlastní skupinou), odebrání chatu a smazání komunity
  (testovací komunita zůstává), Android a iOS na zařízení.
