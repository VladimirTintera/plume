# Boti a mini aplikace

Poznatky k jedné oblasti aplikace. Obecná pravidla projektu a rejstřík ostatních souborů jsou
v [CLAUDE.md](../../CLAUDE.md); poučení z opravy v téhle oblasti patří sem.

## Tlačítka botů pod zprávou

Inline klávesnice bota (`ReplyMarkupInlineKeyboard`) se kreslí pod zprávou jako blok zaoblených
tlačítek (`BotKeyboardView`, `WithBelowMessage` v `items/BotKeyboard.kt`; doména `BotKeyboard`
v `ChatMessage.keyboard`). Dokud nebyla, nešlo projít kontrolou proti botům, kterou si velké
skupiny dávají před vstup — odpověď napsaná textem se nepočítá, bot čeká na ťuknutí.

- **Data zpětného volání do domény NEJDOU.** Jsou to bajty od bota a klávesnice se mezi
  vykreslením a ťuknutím může změnit. Tlačítko se určuje POZICÍ (`MessageAction.PressBotButton`)
  a repository si data dočte ze zprávy (`pressBotButton`), včetně kontroly, že na tom místě je
  pořád tlačítko s tímtéž textem.
- **Bot klávesnici přepisuje bez změny obsahu** (odpočet pokusů, další krok menu) — přijde jen
  `UpdateMessageEdited`, ne `UpdateMessageContent`. `editedMessages` proto odebírá obojí.
- **Na odpověď se čeká u jednoho tlačítka naráz v celé konverzaci** (`BotCallbacks` z `ui-model`,
  telefon i hodinky, testy `BotCallbacksTest`; na tlačítku se točí indikátor). Druhé ťuknutí by
  zpětné volání poslalo podruhé a u kontrolní otázky s jediným pokusem by spálilo odpověď.
  Čekání se zabere HNED při ťuknutí, ne až v korutině — dvě rychlá ťuknutí by jinak obě prošla.
  Hodinky dřív hlídaly jen tlačítka téže zprávy, tlačítko u jiné zprávy šlo stisknout.
  Výklad odpovědi je tamtéž (`BotAnswer.outcome`).
- **Odpověď bota má tři podoby** (`BotAnswer`): krátký text jako snackbar, upozornění
  (`showAlert`) jako dialog, který se musí potvrdit, a odkaz. Prázdná odpověď je běžná — bot
  jen přepíše zprávu.
- **Odkaz mimo Telegram se napřed potvrzuje** (`OpenLinkDialog` s celou adresou). U odkazu
  v textu uživatel adresu vidí, na tlačítku ne. Odkaz na Telegram (`resolveLink`) se otevře
  rovnou, jako odkaz v textu.
- **Co Plume neumí, je vidět a ťuknutí to vysvětlí** (`BotButtonKind.Unsupported`: platba,
  hra, heslo, inline dotaz s cílem daným odkazem). Mini aplikace a přihlášení na web už umí
  (viz níž a „Mini aplikace botů"). Schované tlačítko by
  z klávesnice bota vykouslo řádek nebo jeho část a změnilo, co bot nabízí.
- **Inline dotaz tlačítkem** (`BotButtonKind.SwitchInline`, `SwitchInlineTarget`) dá do pole
  `@bot dotaz` — v tomhle chatu, nebo v chatu z výběru (`SwitchInlinePickerScreen`). Nic se
  neposílá, výsledek si uživatel vybere z napovídání nad polem (viz „Inline boti").
  - **Jméno bota tlačítko nenese**: je to bot, „přes" kterého zpráva přišla, jinak odesílatel.
    Dohledává se při převodu zprávy, a jen u klávesnice s takovým tlačítkem. **Past:**
    v `toChatMessage` je `senderId` už převedený na číslo (`plainId`), takže přetypování na
    `MessageSenderUser` tiše vrátilo `null` a tlačítko spadlo do „neumím" — kladné číslo je
    uživatel.
  - **Výběr nabízí jen druhy chatu, které bot dovolil, a jen chaty, kam se smí psát**
    (`inlineQueryTargets`, `SwitchInlineTarget.Chosen.allows`). Druh se bere z položky seznamu
    a TDLib se ptá jen tam, kde chat projít může: dotaz na každý chat v seznamu trval na
    emulátoru přes minutu. Bota od člověka rozliší `getUser`, jen když bot dovolil jedno bez
    druhého.
  - **Dotaz do vybraného chatu je STAV** (`InlineQueryRequests`), jako odpověď z prohlížeče:
    konverzace se teprve skládá, a i otevřená si ho vezme až po obnovení konceptu — koncept jde
    do prázdného pole a dotaz by jinak vytlačil. Rozepsanou zprávu dotaz nepřepíše (stejné
    pravidlo jako ťuknutí na „přes @bot").
  - **Ověřeno na emulátoru** zprávou od testovacího bota (`switch_inline_query_current_chat`,
    `switch_inline_query`, `switch_inline_query_chosen_chat` jen se skupinami): pole v témž
    chatu, výběr jen se skupinami, kam smí psát, výběr všeho s Uloženými zprávami. Testovací bot
    inline režim nemá, takže se pod polem výsledky neukážou — **napovídání po tlačítku ověřené
    není**, jde ale cestou napsaného `@bot dotaz`.
- **Přihlášení na web** (`BotButtonKind.LoginUrl`, `getLoginUrlInfo` → `LoginUrlPrompt`):
  server buď řekne „otevřít" (jako odkaz, s potvrzením adresy, pokud ho nevypne
  `skipConfirmation`), nebo „zeptat se" — pak `LoginUrlDialog` s doménou v nadpisu, větou,
  co web dostane (jméno, uživatelské jméno, fotku), a u `requestWriteAccess` zaškrtávátkem
  „dovolit botovi psát" (výchozí zapnuté, jako u oficiálních klientů). Potvrzení vezme adresu
  z `getLoginUrl` a otevře ji.
  - **Chyba = obyčejný odkaz**, tak to předepisuje TDLib. Chyba `getLoginUrl` až po potvrzení
    otevře web bez přihlášení a řekne to hláškou — uživatel web chtěl.
  - **Tlačítko s `login_url` bot pošle, jen když má v BotFatheru doménu** (`/setdomain`), jinak
    Bot API vrátí `BOT_DOMAIN_INVALID`. Testovací bot ji nemá, takže se ověřovalo sondou:
    obyčejné odkazové tlačítko vydávané za přihlašovací (TDLib pak vrátí „Button not found"
    a nabídne se odkaz) a podstrčené `LoginUrlPrompt.Confirm` pro vzhled dialogu.
- **Tlačítka jsou vysoká rovnou 48 dp.** S nižším je `Surface` dorovná na dotykovou velikost
  PRŮHLEDNÝM okrajem a svislé mezery mezi řádky vyšly o 8 dp větší než vodorovné.
- **Šířka klávesnice: aspoň jako zpráva, víc jen když potřebuje**, do stropu šířky zprávy —
  vlastní `Layout`, ne `IntrinsicSize` (zpráva bývá fotka v `BoxWithConstraints`).
- **Barvy od bota** (`ButtonStyle` v TDLib 15): výchozí tonální `secondaryContainer`, „primary"
  `primary`, „danger" `errorContainer`, „success" `tertiaryContainer` — vlastní roli pro úspěch
  M3 nemá.
- **Ověřuje se testovacím botem přes Bot API**: `sendMessage` s `reply_markup.inline_keyboard`
  (i `copy_text`, `style`), ťuknutí v aplikaci a `getUpdates` → `answerCallbackQuery` (s `text`,
  `show_alert`). **`getUpdates` si update potvrdí až dalším voláním s `offset`** — skript, který
  skončí hned po odpovědi, dostane příště TENTÝŽ callback znovu a `answerCallbackQuery` na něj
  vrátí 400. Přepsání klávesnice se zkouší `editMessageReplyMarkup`.
- **Ve skutečných skupinách na tlačítka neťukat** — antispamoví boti mají pod zprávami
  „Skrýt" / „Za co?" a ťuknutí jedná jménem účtu.

## Vlastní klávesnice bota

Klávesnice, kterou bot posílá místo systémové (`ReplyMarkupShowKeyboard`, třeba BotFather),
a vynucená odpověď (`ReplyMarkupForceReply`). Kreslí je `ReplyKeyboardPanel` NAD vstupním
polem; doména `ChatReplyMarkup`, zdroj `ConversationRepository.replyMarkup`.

- **Nad polem, ne místo systémové klávesnice** (rozhodnutí uživatele). Výměna systémové
  klávesnice za panel tak, aby pole neposkočilo, je nejkřehčí část Compose — tady se nic
  nepřepíná a jde psát i ťukat zároveň. Cena je výška: strop (`MAX_HEIGHT`) s rolováním
  a šipka, která panel sbalí. Sbalení se pamatuje pro jednu klávesnici (klíč je její zpráva).
- **Klávesnice patří CHATU, ne zprávě.** Ze které zprávy se bere, drží TDLib
  (`Chat.replyMarkupMessageId`) a mění ji `UpdateChatReplyMarkup` (nová zpráva bota, jiná
  klávesnice, vynucená odpověď). Odběr stojí před prvním čtením.
- **Jednorázová klávesnice se po použití SCHOVÁ, NEZMIZÍ.** Bot API: „the keyboard will still
  be available … the user can press a special button to see it again". `deleteChatReplyMarkup`,
  které TDLib po klientovi chce, update nepošle a klávesnice v chatu zůstává; panel se proto
  po použití jen sbalí. Kdo čeká, že klávesnice zmizí, hledá chybu, která tam není.
- **Že byla jednorázová klávesnice použitá, si pamatuje aplikace** (`AppSettings.usedOneTimeKeyboards`,
  chat → id zprávy s klávesnicí, nejvýš 200 chatů). TDLib to neví: klávesnice v chatu zůstává
  a po znovuotevření chatu se ukázala rozbalená, jako by ji nikdo nepoužil. Oficiální klient na
  Androidu to řeší stejně (`hidekeyboard_<dialog>` v preferencích). Pamatuje se ZPRÁVA, ne
  příznak: nová klávesnice od bota má jiné id a ukáže se rozbalená. Ověřeno na emulátoru
  i po `force-stop`.
- **Text z tlačítka nemaže rozepsaný koncept** (`sendKeyboardText` s `clearDraft = false`).
  Běžné odeslání (`send`) koncept maže, protože posílá obsah pole — tlačítko ne.
- **Ve skupině jde text tlačítka jako odpověď** na zprávu s klávesnicí, jako u oficiálního
  klienta; v soukromém chatu je citace šum.
- **Sdílení čísla je za potvrzením** (`SharePhoneDialog`) — údaj o uživateli nejde odeslat na
  jedno ťuknutí. Zakládání botů (`RequestManagedBot`) se jen vysvětlí, jako u tlačítek pod
  zprávou; anketa otevře formulář, mini aplikace se otevře (viz „Mini aplikace botů").
- **Poloha z tlačítka je PŘESNÁ a za potvrzením** (`ShareLocationDialog`,
  `rememberDeviceLocation(precise = true)`). Bot s ní volá taxi nebo kurýra; kilometrová
  přesnost, která stačí na místa v okolí, by tam nic neřekla. Android žádá přesnou spolu
  s přibližnou (uživatel smí zvolit přibližnou a pošle se ta), iOS `kCLLocationAccuracyBest`.
  Když čerstvá nepřijde (GPS v budově), pošle se poslední známá do deseti minut, jinak hláška.
  - **GPS emulátoru nové fixy samo nedává a `adb emu geo fix` ho nezmění.** Polohu podstrčí
    testovací poskytovatel: `adb shell appops set com.android.shell android:mock_location allow`,
    `cmd location providers add-test-provider fused`, `set-test-provider-enabled fused true`,
    `set-test-provider-location fused --location 50.0875,14.4208`. Po testu
    `remove-test-provider fused` a appop vrátit na `deny`.
- **Výběr lidí a chatu je obrazovka** (`BotShareRoute`, `BotShareScreen` nad `ChatPicker`,
  `shareUsersWithBot` / `shareChatWithBot`). Lidí se vybírá víc (nejvýš `max_quantity`) a sdílí
  tlačítkem, chat se po ťuknutí potvrzuje dialogem. Nabízí se jen to, co seznam ví
  (`botShareCandidates`, testy `BotShareCandidatesTest`): soukromé chaty, nebo skupiny / kanály
  s tématy či bez nich; zbytek omezení (bot, prémiový účet, vlastník, veřejné jméno) ověří
  server při výběru (`onlyCheck`) a nevyhovující řádek se ohlásí hned, ne po odeslání.
  - **Že se bot do chatu PŘIDÁ a dostane práva správce, říká karta i dialog výslovně**
    (`botIsMember`, `botAdministratorRights`) — z tlačítka „vyber skupinu" to nikdo nečeká.
  - **`request_name` / `request_title` / `request_photo` klient NEVIDÍ.** V TDLib jsou „bots
    only" a uživatelský klient je dostane vždycky `false` — ověřeno: bot o název žádal, TDLib
    hlásil `requestTitle=false` a bot název přesto dostal. Karta proto říká, co bot dostat MŮŽE
    (jméno / název, uživatelské jméno, fotku), ne co žádá.
  - **Bot API chce u `bot_administrator_rights` i `user_administrator_rights`** (podmnožinu),
    jinak `USER_RIGHTS_MISSING`.
  - **Ověřuje se tlačítkem, které chce BOTY** (`user_is_bot: true`): sdílení lidí by testovacímu
    botovi poslalo účty skutečných kontaktů. Ověřeno na emulátoru: odmítnutí bota u tlačítka
    pro lidi, sdílení dvou botů (`users_shared`), vlastní testovací skupiny (`chat_shared`)
    a dialog u skupiny s botem jako správcem (zrušený — bot se do skupiny nepřidal).
- **Vynucená odpověď přepne pole na odpověď sama, jednou na zprávu**, a jen když se zrovna
  neupravuje ani neodpovídá jinam. Zpráva bota do seznamu dorazí klidně až po updatu, proto se
  na ni chvíli čeká. Po odeslání odpovědi se odebere (`deleteChatReplyMarkup`).
- **Nápověda do pole od bota** (`inputFieldPlaceholder`, `ConversationState.inputPlaceholder`,
  testy `ReplyMarkupTest`) platí u vynucené odpovědi jen tehdy, když se odpovídá právě na ni.
- **Ověřeno testovacím botem** (`sendMessage` s `reply_markup.keyboard`, `one_time_keyboard`,
  `input_field_placeholder`, `request_contact`, `request_location`; pak `force_reply`).
  **Odeslání čísla ověřené není**, jen dialog.

## Příkazy bota

`/příkaz` v textu zprávy je klikatelný a ťuknutí ho pošle (`MessageEntityType.BotCommand`),
po napsání „/" nad polem napovídá seznam příkazů a v chatu s botem je u pole tlačítko s robotem,
které seznam otevře celý (`BotCommandsPanel`, doména `BotCommandItem`, pravidla
`commandSuggestions` a `botCommandText`, testy `BotCommandsTest`).

- **Příkazy se čtou z plných údajů** (`botCommands`): v soukromém chatu `UserFullInfo.botInfo
  .commands`, ve skupině `BotCommands` všech botů z `BasicGroupFullInfo` / `SupergroupFullInfo`.
  Kanál a chat s člověkem žádné — tlačítko se tam neukáže. Čtou se jednou při otevření chatu.
- **Ve skupině se posílá `/příkaz@jmeno_bota`.** Botů tam může být víc a holý příkaz by dostali
  všichni, nebo žádný (podle soukromí bota). Tak to dělají i oficiální klienti. Příkaz ťuknutý
  v textu jde tak, jak v textu stojí.
- **Příkaz v textu je klikatelný jen tam, kam se smí psát** (`ConversationItemScope
  .canSendCommands`, `RichText(commandsClickable)`). Jinde — kanál bez práva psát, profil,
  anketa — zůstane obyčejným textem: modrý text, po kterém se nic nestane, je horší.
- **Ťuknutí na příkaz v textu nemaže koncept** (`sendKeyboardText`, jako tlačítko vlastní
  klávesnice). Návrh z napovídání naopak pole vyprázdní i s konceptem — rozepsané „/st" byl ten
  příkaz.
- **Napovídání je jen pro text bez mezery** (`commandSuggestions`): po mezeře uživatel píše
  argument nebo větu, která náhodou začíná lomítkem. Část za `@` se ignoruje.
- **Nad polem, ne ve sheetu**, jako vlastní klávesnice bota: napovídání se mění s každým
  písmenem a sheet by se o klávesnici přetahoval. Seznam z tlačítka zavře psaní i gesto zpět.
- **Ikona je robot (`smart_toy`)** — oficiální klient má pilulku „Menu", jenže tři čárky se
  v Material čtou jako navigační zásuvka.
- **Ověřeno testovacím botem**: `setMyCommands` (tři příkazy), zpráva s příkazy v textu. Seznam
  z tlačítka, napovídání po „/n", ťuknutí na návrh (pole prázdné) i na příkaz v textu — všechny
  tři příkazy dorazily botovi (`getUpdates`). V Uložených zprávách tlačítko není. **Ve skupině
  ověřené** (testovací skupina s botem): seznam nabízí `/stav@NoTiBoBoBot` a odejde s příponou.
  **`getUpdates` testovacího bota si občas vybere jiný proces** (sdílený token), takže update
  zmizí dřív, než se na něj dojde — bublina v konverzaci je pak spolehlivější doklad.
- **Tlačítko nabídky bota (`BotMenuButton`) stojí na místě tlačítka příkazů** — viz „Mini
  aplikace botů". Příkazy pak napovídá jen „/", jako u oficiálních klientů.

## Mizející zprávy botů

Ve skupině může bot poslat zprávu, kterou vidí jen jeden člen (Bot API 10.2, TDLib
`Message.receiverId`), a člen botovi zpátky taky — jen mizející příkaz a odpověď na mizející
zprávu (`sendEphemeralMessage`). Ostatní členové ji nevidí vůbec. Doména `Ephemeral`
(`ChatMessage.ephemeral`), převod `TdlEphemeral.kt`, štítek `EphemeralFooter`, testy
`EphemeralCommandTest`.

- **Pod zprávou stojí, kdo ji vidí**: „Vidíš to jen ty" u zprávy od bota, „Vidí to jen
  Notifikator" u vlastní. Bez štítku by vypadala jako běžná zpráva skupiny a uživatel by čekal,
  že ji čtou všichni. Řádek pod zprávou, ne v bublině (jako počty pod příspěvkem).
- **Bot umí obsah běžné zprávy nahradit jen pro uživatele** (po ťuknutí na tlačítko,
  `replace_callback_query_message`). TDLib to pošle jako `Message.ephemeralContent` s pokynem
  „ukaž místo běžného obsahu" a mění updatem `messageEphemeralContentUpdates` (zapojený do
  `editedMessages`). Převod si proto napřed udělá kopii zprávy s náhradním obsahem, tlačítky
  a `canBeSaved` (`withEphemeralContent`) a zbytek převodu o mizejícím obsahu neví. Pod zprávou
  je čip **„Zobrazit původní"** (`deleteMessageEphemeralContent`).
- **Kopie zprávy je postavená pojmenovanými argumenty BEZ výchozích hodnot.** Pole, které
  novější TDLib do `Message` přidá, rozbije překlad tady, místo aby se v kopii tiše ztratilo.
- **Obal nad převodem, ne větev v něm** (`toChatMessage` volá `toChatMessageContent`): převod
  je obří suspend funkce a další větev se suspend voláním ji už jednou rozbila v ART (viz
  `externalReply`).
- **Mizející cestu volí repository, ne obrazovka** (`sendEphemeralText`): odpověď na zprávu
  s `receiverId` od cizího odesílatele jde zpátky tomu botovi, příkaz, který bot označil
  `isEphemeral`, jde tomu botovi (`ephemeralCommandBot`). Se jménem bota (`/cmd@bot`) rozhoduje
  ten bot. Bez jména jde příkaz mizející cestou, jen když ho zná jediný bot ve skupině, jinak
  jako běžná zpráva. Platí pro psaní do pole (`send`) i pro seznam příkazů a ťuknutí na příkaz
  v textu (`sendKeyboardText`). Na to druhé se napoprvé zapomnělo a příkaz ze seznamu odešel
  celé skupině.
- **Koncept se po mizejícím odeslání maže zvlášť, ne přes `clearDraft`.** S `clearDraft = true`
  ho TDLib smazal jen u sebe a na serveru zůstal. Seznam chatů koncept neukazoval, ale po
  restartu aplikace (i na jiném zařízení) se text vrátil do pole. Smazat ho potom ručně
  (`setChatDraftMessage(null)`) nepomohlo: TDLib už koncept neměl, změnu neviděl a server se
  nic nedozvěděl. Proto se posílá s `clearDraft = false` a koncept se maže až po úspěšném
  odeslání, dokud o něm TDLib ještě ví.
- **Bot pošle mizející zprávu jen jako správce skupiny** (Bot API `BOT_NOT_ADMIN`). Testovací
  bot je proto správcem „Plume test triaze".
- **Příkazy skupiny drží TDLib v plných údajích a změnu `setMyCommands` hned nezjistí.** Nový
  příkaz se v seznamu ukázal až po restartu aplikace, opětovné otevření chatu nestačilo.
- **Ověřeno na emulátoru (Fold, hlavní účet, „Plume test triaze")**:
  - Mizející zpráva od bota se štítkem.
  - Odpověď na ni: bot ji dostal jako mizející odpověď na svou zprávu (`getUpdates`:
    `ephemeral_message_id`, `receiver_user`).
  - Nahrazený obsah po ťuknutí na tlačítko i s novými tlačítky a „Zobrazit původní", které
    vrátí původní zprávu.
  - Mizející příkaz `/tajne` ze seznamu příkazů došel botovi jako mizející, příkaz bez
    `is_ephemeral` jako běžná zpráva.
  - Koncept po mizející odpovědi zmizel i po restartu.
  - **Neověřené:** iOS a desktop (jen přeložené), mizející zpráva s médii, odpověď v tématu
    skupiny.

## Streamované odpovědi botů

AI bot posílá odpověď průběžně jako rozepsanou zprávu (Bot API `sendMessageDraft`, TDLib
`updatePendingMessage`) a skutečnou zprávu pošle až na konci. Doména `PendingBotMessage`,
stav `ConversationState.pendingReply`, část `ConversationPendingReplies`, blok
`PendingReplyItem`, testy `ConversationPendingRepliesTest`.

- **Pravidla zobrazení předepisuje TDLib a drží se doslova**: nejdéle
  `pending_text_message_period` sekund od POSLEDNÍHO updatu (naměřeno ~30 s, Bot API to
  popisuje jako „30-second preview"), update se stejným `draftId` nahradí předchozí s animací,
  příchozí zpráva nebo odpověď s jiným `draftId` ji smaže. Ve vlákně je tedy nejvýš jedna.
- **Příchozí zpráva ji smaže VE STEJNÉ změně stavu, ve které se vkládá** (`afterNewMessage`
  v `newMessages`), ne v samostatném odběru: jinak by byla na snímek vidět rozepsaná i dopsaná
  odpověď pod sebou. Dopsaná zpráva pak nenaskakuje pružně jako nová (`pendingReplacedBy`
  v `claimArrival`) — na jejím místě už text stál.
- **Každý update nese CELÝ text**, ne přírůstek. Bublina dorůstá `animateContentSize`.
- **Prázdný text je „Přemýšlí…"**: Bot API to dovoluje výslovně („pass an empty text to show
  a Thinking… placeholder"). Napoprvé jsme prázdnou odpověď skrývali a nechali „píše…" — bot
  tím přišel o tlačítko Zastavit právě ve chvíli, kdy přemýšlí nejdéle.
- **Není to zpráva chatu, a proto vlastní blok, ne `MessageFrame`.** Rám nese nabídku, tah na
  odpověď, reakce a doručení a ty by mířily na id, které server nezná. Barvu, tvar a písmo má
  bublina stejné jako příchozí zpráva. Stojí na místě „píše…" (obojí říká totéž).
- **Zastavit** (`canStop`) volá `stopPendingMessage`; bez `keepOnStop` text hned zmizí, s ním
  zůstane bez tlačítka až do vypršení. Pozdní update zastavené odpovědi ji bez `keepOnStop`
  nevrátí (`stopped` v části). `updateStopMessageDraft` (zastaveno na jiném zařízení) dělá
  totéž bez volání serveru. Když zastavení selže, ukáže se chyba a další update odpověď vrátí.
- **Bot dostane `stopped_message_generation` jen s `allowed_updates`.** Výchozí `getUpdates`
  ho nevydá; s `allowed_updates=["message","stopped_message_generation"]` přišel s `draft_id`.
- **Ověřeno na emulátoru testovacím botem** (`@NoTiBoBoBot`, `sendMessageDraft` z curl —
  veřejného AI bota, který streamuje, jsme nehledali, Bot API je táž cesta, kterou používá
  každý): „Přemýšlí…" s tlačítkem, text po slovech dorůstá, dopsaná zpráva rozepsanou nahradí,
  Zastavit bez `keep_on_stop` text smaže a bot dostane `stopped_message_generation`, s ním text
  zůstane bez tlačítka, vypršení po ~30 s. **Neověřené:** iOS a desktop (jen přeložené),
  odpověď v tématu (bot s tématy v soukromém chatu, viz „Témata v chatu s botem"
  v `typy-zprav.md`), článek (`messageRichMessage`)
  a zastavení z jiného zařízení.

## Spuštění bota

Prázdný chat s botem je jeho **profil** (`BotIntroPage`): velká tvář nahoře uprostřed, jméno,
„Bot" a pod tím popis (`BotInfo`), obrázek nebo GIF od bota až pod textem. Místo vstupního pole
je tlačítko **Start** (`sendBotStartMessage`). Startovací odkaz `t.me/bot?start=…` pošle botovi
parametr (`InternalLink.BotStart`).

- **Profil, ne karta uprostřed.** První verze byla karta „Co tento bot umí?" uprostřed prázdné
  konverzace; uživatel chtěl, aby to vypadalo jako profil — tvář a jméno představí bota dřív
  než text. Kreslí se i u bota bez popisu (`showsBotIntro`): tvář a jméno řeknou, s kým chat je.
- **Hlavička nad profilem nenabízí hledání ani shrnutí** — v prázdném chatu není co hledat
  a lupa nad profilem působila jako ovládání stránky.
- **Tvář je nad profilem jediná**: hlavička avatar schová (`AnimatedVisibility`, po Startu se
  vrátí) a velká tvář převezme, co nesl — tečku „online". Výpadek spojení nenese ani ona, je
  v podtitulu hlavičky, která nad profilem zůstává (viz „Stav spojení a obnova po pozadí"
  v `databaze-spojeni-proxy.md`). Mezera mezi
  avatarem a jménem v hlavičce je proto odsazení AVATARU, ne `spacedBy` řádku — schovaný avatar
  by jinak nechal před jménem díru. Ověřeno letovým režimem.

- **Kdy Start, je čistá funkce** `showsBotStart` (testy `BotStartTest`): chat s botem
  (`botIntro != null`) a buď čekající parametr z odkazu, nebo PRÁZDNÁ historie. Prázdnou
  historii dokazuje až `reachedStart` — výchozí stav je taky prázdný a `loading` v něm ještě
  neplatí, takže by se u každého bota na okamžik ukázal Start.
- **Parametr z odkazu je STAV, ne událost** (`BotStartRequests`, jako `ChatOpenRequests`):
  odkaz se ťukne v jedné konverzaci a Start je v jiné, která ještě nemusí existovat. Přes routu
  se nepředává — změnila by se serializace zásobníku i parametry ViewModelu kvůli jedné hodnotě.
- **`autostart` rozhoduje TDLib**, ne my: u bota, se kterým chat už existuje, vrátí
  `InternalLinkTypeBotStart.autostart = true` a `/start` s parametrem odejde hned, bez
  tlačítka (tak to dělají i oficiální klienti). Tlačítko s čekajícím parametrem se tedy ukáže
  jen u bota, se kterým se ještě nepsalo.
- **V chatu je „/start" bez parametru**, parametr dostane jen bot — TDLib zprávu takhle vrací.
- **Odkazy, zmínky, hashtagy a příkazy v popisu jsou klikatelné** (`BotIntro.descriptionEntities`).
  Bot popis nastavuje jako holý text, entity dohledává TDLib lokálně (`getTextEntities`), jako
  u popisu skupiny v profilu. Ťuknutí jde TOUŽ cestou jako v textu zprávy (`MessageAction` přes
  scope obrazovky): `/help` z popisu odejde botovi, `@jméno` otevře chat nad konverzací. Ověřeno
  popisem nastaveným testovacímu botovi (`setMyDescription`) a sondou v `showsBotIntro`
  (necommituje se); popis se po ověření vrátil.
- **Ověřeno na emulátoru**: startovací odkaz na testovacího bota (autostart, bot dostal
  `/start hello`), prázdný chat s `@gif` (profil s popisem od serveru, bez lupy, a Start — **nestisknuté**,
  bot není náš) a tlačítko Start v chatu s testovacím botem přes sondu v `showsBotStart`
  (bot dostal `/start`; sonda se necommituje). **Neověřeno**: obrázek a GIF v profilu (testovací
  bot je nemá — Bot API je nastavit neumí, jen BotFather), čekající parametr u nespuštěného
  bota, iOS (jen přeložené).

### Přidání bota do skupiny

Odkaz `t.me/bot?startgroup=…` (`InternalLink.BotStartInGroup`) otevře výběr skupiny
(`AddBotToGroupRoute`, `AddBotToGroupScreen` nad `ChatPicker`) a po potvrzení bota přidá
a pošle mu `/start` s parametrem (`ChatRepository.addBotToGroup`). Pak se otevře skupina.

- **Nabízí se jen skupina, kam bota přidat JDE** (`canAddBot`, testy `BotInGroupTest`):
  vlastník vždy, správce s právem zvát (a s `&admin=…` s právem jmenovat správce), člen jen
  když skupina členům zvát dovolí, a nikdy jako správce. Seznam, ve kterém by většina skupin
  skončila chybou od serveru, je horší než kratší seznam — na emulátoru z něj zmizely velké
  skupiny, kde účet jen čte, a s `&admin=` i skupina, kde účet správce jmenovat nesmí.
- **Skupiny se berou z načtených seznamů** (hlavní a archiv). Archiv se načítá až při otevření,
  takže archivovaná skupina ve výběru chybí, dokud ho uživatel neotevřel.
- **Práva správce jsou přesně ta z odkazu** (`administratorRights`); potvrzení to říká vlastní
  větou. V ZÁKLADNÍ skupině jde jmenovat jen člena, takže se bot napřed přidá
  (`addChatMember`) a pak jmenuje; supergroupa ho přidá rovnou `setChatMemberStatus`.
- **Přidání se potvrzuje dialogem** — bot tím dostane přístup ke zprávám skupiny.
- **Ověřeno na emulátoru jen po potvrzovací dialog** (zprávou od testovacího bota s oběma
  odkazy, anglicky i česky, zrušení i zpět). **Samotné přidání a `/start` ověřené v testovací
  skupině** (bot z ní napřed odešel přes Bot API `leaveChat`): „Do skupiny přibyli členové",
  `/start@bot` a Bot API `getChatMember` → `member`. Do skutečných skupin se nic nepřidává.

### Pozvání k botovi

TDLib 1.8.71 dovolí vlastníkovi bota pozvat až deset lidí do soukromého chatu s botem
(`inviteUsersToBot`). Pozvaný tím dostane chat s cizím botem, a proto se s ním zachází jako
se spamem od neznámého.

- **U pozvaného**: v chatu je servisní zpráva `MessageBotInvite` („Alice tě pozval(a) k tomuto
  botovi", jméno přes `memberServiceUserIds` jako u zpráv o členech; bez jména „Někdo tě pozval…")
  a nad ním pruh `ChatActionBarBotInvite`. Ten jde do `SpamBar` s `botInvite`
  (`BotInviteNotice`): nadpis říká, kdo zval, pod ním vlastník bota, jen když je jiný. Tlačítka
  jsou ta spamová: **Nahlásit míří na toho, kdo zval** (`reportChat` s prázdnou volbou,
  dokumentace TDLib), **Zablokovat blokuje bota**, a když server chat sám archivoval
  (`canUnarchive`), místo nahlášení „Vrátit mezi chaty". Proto je pruh i v `reportsSpamDirectly`.
- **U vlastníka**: odkaz `InternalLinkTypeBotInvite` (`InternalLink.BotInvite`) otevře výběr lidí
  (`BotInviteRoute`, `BotInviteScreen` nad `ChatPicker`, kandidáti jako u přidání členů bez bota
  samotného). Vlastnictví se ověří při rozboru odkazu (`UserTypeBot.canBeEdited`); komu bot
  nepatří, dostane hlášku (`NotBotOwnerException`), ne chat — tak to chce dokumentace TDLib.
- **Strop deseti hlídá výběr** (`BOT_INVITE_LIMIT`): jedenácté zaškrtnutí se neprovede a řekne
  proč. Chyba od serveru po odeslání by zahodila celý výběr.
- **Náhled odkazu** (`LinkPreviewTypeBotInvite`) má značku „Pozvat k botovi"
  (`LinkPreviewTarget.BotInvite`).
- **Odkaz má tvar `t.me/botinvite/<bot>`** (`tg://botinvite?username=<bot>`; `LinkManager.cpp`).
  Server k němu dává náhled „Invite Users / Invite users to @bot".
- **Ověřeno na emulátoru** (14. 12. 2026, účet …527, odkaz na Notifikátor v Uložených):
  náhled se značkou a hláška pro nevlastníka. **Sondou** (necommituje se: kontrola vlastnictví
  vypnutá a chatu s Notifikátorem podstrčený pruh): pruh s tím, kdo zval, a s vlastníkem, výběr
  lidí a strop deseti (jedenácté zaškrtnutí neprojde a ukáže hlášku). Neodeslalo se nic.
- **Kdo už s botem píše, pozvat nejde**: server odmítne CELÝ požadavek s
  `BOT_INVITE_ALREADY_STARTED` (ověřeno 14. 12. 2026: skutečný účet, vlastník Notifikátora, zval
  účet …527, který s Notifikátorem dávno píše). Hláška to říká vlastní větou
  (`error_bot_invite_already_started`), ne obecným „nepodařilo se". Z výběru se takoví lidé
  nevyřazují — TDLib neříká, kdo bota spustil, dokud se nezeptá na každý chat zvlášť.
- **Výběr a odeslání vlastníkem ověřené** (týž pokus, emulátor `Plume_Prepinace`): odkaz
  z Uložených otevřel výběr, „Invite (1)" odeslalo a odmítnutí přišlo s hláškou.
- **Skutečná pozvánka u pozvaného** (14. 12. 2026, nový bot @PlumeInviteTestBot, kterého nikdo
  nespustil, pozvaný …527 na `Plume_Barvy`): chat s botem přibyl v hlavním seznamu (ne
  v archivu) a servisní zpráva „Já tě pozval(a) k tomuto botovi" je v něm i v náhledu seznamu.
  **Pruh server NENASTAVIL** (`actionBar` null, sonda ve `chatBar`): pozvaný má zvoucího
  v kontaktech, a pruhy proti spamu chodí jen od cizích. Pruh tedy ověřený jen podstrčeným
  stavem; nahlášení a vrácení z archivu se serverem ne.
- **Pozvaný vidí Start, ne pole zprávy** (`showsBotStart`, test `pozvankaKBotoviStartNeskryje`):
  Start se dřív ukazoval jen v prázdném chatu a servisní oznámení o pozvání ho schovalo — pozvaný
  pak mohl psát botovi, kterého nespustil. Teď stačí, že v chatu nejsou jiné než servisní zprávy.
  Profil bota přes celou plochu zůstává jen pro opravdu prázdný chat, jinak by oznámení
  o pozvání zakryl.

### Úprava vlastního bota

Vlastník bota (`UserTypeBot.canBeEdited`) má v profilu bota tužku „Upravit" (`ChatProfile.editsBot`)
a ta otevře `BotEditScreen` místo úpravy skupiny — `EditChatEntry` to pozná podle kladného id
chatu (soukromý chat má id uživatele; úpravu z něj profil nabízí jen u vlastního bota). Jádro je
`BotManagement` (`TdlBotManagement`, deleguje na ni `ProfileRepository`).

- **Texty tlačítkem Uložit**: jméno (`setBotName`), krátký popis (`setBotInfoShortDescription`,
  v profilu a při sdílení) a popis (`setBotInfoDescription`, v prázdném chatu). Posílají se jen
  změněné a jen výchozí jazyk (`""`); překlady pro jazyky Plume nenabízí.
- **Přepínače hned** (`setBotSettings`, TDLib 1.8.71, jedno nastavení na volání — ostatní zůstanou):
  skupiny (smí do skupin, čte všechny zprávy, strážní bot), inline režim (inline dotazy, poloha,
  dotazy z kteréhokoli chatu, nápověda v poli — ta jde s Uložit), témata (témata, zakládání
  uživateli, panel po straně), firemní účty a správa jiných botů. Přepnutí se ukáže hned
  (`OwnBotSettings.with`, testy `OwnBotSettingsTest`), server ho potvrdí `updateUser`; když selže,
  přepínač se vrátí s hláškou (testy `BotEditViewModelTest`).
- **Jen nastavení, která jde přečíst** (`UserTypeBot`). `BotSettingCanCommunicateWithBots`,
  `CallbackQueryMode` a `InlineFeedback` TDLib nikde nevrací, takže by obrazovka nemohla ukázat
  pravdivý stav — Plume je nenabízí.
- **Fotka bota** (`setBotProfilePhoto`, `BotManagement.setBotPhoto`): nahoře v úpravě, tytéž
  cesty jako fotka skupiny — výběr s ořezem na čtverec (`ProfilePhotoCrop`, `PhotoCropOverlay`),
  fotka z emoji (`EmojiPhotoSheet`) a odebrání s potvrzením. Ukládá se hned, ne s Uložit; novou
  fotku přinese `updateUser` sám (`ownBotPhoto`), obrazovka ji nečte znovu.
  Ověřeno na emulátoru (`Plume_Galerie_Fold`, @PlumeInviteTestBot): fotka z emoji se ukázala
  hned v úpravě i v profilu vedle, „Odebrat fotku" s potvrzením vrátil iniciály. Nahrání fotky
  z galerie s ořezem ověřené není (cesta je tatáž jako u skupiny).
- **Příkazy jen ke čtení, upravují se v BotFatherovi.** `setCommands` a `deleteCommands` jsou
  v TDLib „for bots only" — přihlášený bot si je mění sám, vlastník z uživatelského účtu ne.
  Server vlastníkovi dává odkaz (`BotInfo.editCommandsLink`, převod na adresu `getInternalLink`)
  a úprava ho nabízí jako „Upravit v BotFatherovi"; otevírá se jako odkaz zvenčí
  (`LinkOpenRequests`). Nad ním seznam současných příkazů (`BotInfo.commands`, výchozí rozsah
  a jazyk).
- **Odkaz od serveru u testovacích botů nepřišel** (`editCommandsLink` null u Notifikátora,
  14. 12. 2026). Tlačítko pak otevře jen chat s BotFatherem (`BOT_FATHER_URL`) a nápověda
  řekne „pošli mu /setcommands" (`OwnBot.editCommandsDirect`). Obyčejný odkaz na chat nic
  neposílá — ověřeno na emulátoru. Odkaz od serveru by byl start s parametrem a u existujícího
  chatu ho TDLib pošle rovnou (`autostart`), tedy zprávu z účtu; s tím ověřené není nic.
- **Ukázky mini aplikace** (`BotPreviewsEditor`, `addBotMediaPreview`, `deleteBotMediaPreviews`):
  tatáž řada jako v profilu (`AppPreviewTile`), vpředu dlaždice Přidat, u každé křížek se
  smazáním po potvrzení. **Jen u bota s hlavní mini aplikací** (`UserTypeBot.hasMainWebApp`,
  `OwnBot.hasMainWebApp`); jinak sekce chybí, protože server by volání odmítl.
- **Ukázka bere obsah příběhu** (`InputStoryContent`), takže se příloha převádí stejně jako
  v editoru příběhů: fotka na JPEG 1080 × 1920, video na MP4 720 × 1280 (`StoryPhoto`,
  `StoryVideo`, vždy vyplnit s ořezem krajů). Převod na `InputStoryContent` je jeden pro obojí
  (`StoryMedia.toInput()` v `StoryContentInput.kt`). Desktop video převést neumí
  (`StoryVideo.supported`), proto tam místo tichého nic přijde hláška.
- **Maže se podle id souboru** (`fileIds`): u fotky největší velikost, u videa samotné video
  (`toOwnPreview` v `TdlBotManagement`). Nová ukázka jde na začátek (tak ji řadí server), seznam
  se po každé změně načte znovu. Jen výchozí jazyk (`languageCode` prázdný); ukázky pro
  jednotlivé jazyky ani přeřazení (`reorderBotMediaPreviews`) úprava nemá.
- **Výběr víc fotek naráz se posílá odzadu.** Výběr příloh dovolí víc položek a první verze
  vzala jen první (zbytek tiše zahodila). Server dává každou novou ukázku na začátek, takže
  aby v řadě stály v pořadí výběru, poslední vybraná jde na server první.
- **Mini aplikace se zapíná jen v BotFatherovi** (Bot Settings → Configure Mini App → Enable,
  pak adresa https). Testovací PlumeInviteTestBot ji má od 14. 12. 2026 s `https://example.com`;
  vypne se zprávou `/empty` místo adresy. Pole v Plume zvětší první písmeno i při `adb shell
  input text` („Https://…“), adresu je pak potřeba opravit.
- **Ověřeno na emulátoru** (`Plume_Galerie_Fold`, skutečný účet, PlumeInviteTestBot): přidání
  jedné fotky a dvou naráz (v pořadí výběru), smazání po potvrzení. Bot bez mini aplikace
  (PlumeSyncBot) sekci nemá. Profil otevřený v panelu vedle úpravy ukázky po změně nenačte znovu.
- **Co úprava neumí:** token (ten TDLib nevydá vůbec, zůstává u BotFathera).
- **Moji boti** (menu účtu, `MyBotsScreen`, `MyBotsRoute`, list panel jako Komunity): seznam
  z `getOwnedBots`, ťuknutí otevře bota jako chat vedle — odtud profil a Upravit. Položka v menu
  jen tehdy, když účet nějakého bota vlastní (`rememberAccountMenuPresence`, jako zamčené chaty
  a komunity). Vlastnictví nemá v TDLib update; položka v menu se čte jednou při otevření seznamu chatů. Bota, se kterým vlastník nikdy nepsal, TDLib jako
  chat nezná — `ownedBots` mu chat založí lokálně (`createPrivateChat`), jinak by se neotevřel.
- **„Nový bot" (FAB) otevře BotFathera s `/newbot` v poli**, odeslat musí uživatel. Bota zakládá
  jen BotFather: `createBot` v TDLib umí jen bota spravovaného jiným botem (`managerBotUserId`),
  a start parametr `?start=newbot` nikde zdokumentovaný není (a start by se v existujícím chatu
  rovnou odeslal). Text se vkládá cestou odkazu `?text=` (`ShareRequests` s cílem, bez
  potvrzení) a chat se otevírá jako bot ze seznamu (`openConversation`): **odkaz zvenčí
  (`LinkOpenRequests`) by seznam botů vyměnil za seznam chatů** a zpět by vedlo tam.
  Odkaz `BOT_FATHER_NEW_BOT_URL` zůstává jen pro případ, že se chat s BotFatherem nenajde.
- **Seznam se po zprávě od BotFathera načte znovu** (`ownedBotsLive`). Na vlastnictví update
  není, založení ale BotFather vždy potvrdí zprávou, takže nový bot vedle chatu s ním přibude
  sám. Na skutečném založení neověřené (zakládat bota kvůli zkoušce nešlo).
- **Opakovaný sdílený text se do konceptu nepřidá** (`endsWithLine` v `ConversationAttachments`):
  koncept se doplňuje, ne přepisuje, takže druhé ťuknutí na FAB dalo `/newbot` dvakrát. Platí
  i pro dvakrát otevřený odkaz s `?text=`.
- **Ověřeno na emulátoru** (`Plume_Galerie_Fold`, skutečný účet): BotFather vedle seznamu
  s `/newbot` v poli, nic neodešlo, opakované ťuknutí text nezdvojí; koncept se po zkoušce smazal.
- **FAB se zvedá nad klávesnici** (`contentWindowInsets = ScaffoldDefaults.contentWindowInsets
  .union(WindowInsets.ime)`, jako FAB v seznamu chatů). Na rozloženém Foldu je vedle seznamu
  konverzace a její klávesnice FAB zakryla; ťuknutí na jeho místo pak trefilo klávesnici.
  Popis insetů, ne čísla — past s rozložením Foldu (CLAUDE.md, Gotchas); ověřeno třemi cykly
  `adb emu fold` / `unfold`.
- **Vedle seznamu vlastní zástupný text** (`detailPlaceholderFor` → „Žádný bot není otevřený /
  Vyber bota vlevo. Upravit ho jde v jeho profilu."): výchozí „Vyber chat vlevo" tu nesedělo,
  vlevo jsou boti (připomínka uživatele ze snímku).
- **Podmíněné položky menu účtu jsou jedna skupina** (`AccountMenuPlaces`: zamčené chaty,
  komunity, boti), ne parametr na každou: `AccountMenu` jich má kolem dvaceti a funkce
  `ChatListScreen` je na limitu délky.
- **Ověřeno na emulátoru** (`Plume_Galerie_Fold`, skutečný účet): menu účtu → Moji boti, tři
  boti (i @PlumeSyncBot, se kterým se z účtu nepsalo), ťuknutí otevře chat s botem vedle.
- **Profil vlastního bota bere krátký popis přímo** (`getBotInfoShortDescription`), ne
  z `UserFullInfo.botInfo`. Server po `setBotInfoShortDescription` v `users.getFullUser` ještě
  chvíli vrací starý text: TDLib (`SetBotInfoQuery`) plné údaje zneplatní a načte znovu, pošle
  `updateUserFullInfo`, profil se obnoví — a přečte prázdný popis; další update už nepřijde
  (dočasný log, 14. 12. 2026). `getBotInfo` vrací nový hned. Platí jen pro vlastníka, ostatní
  dostanou popis s plnými údaji jako dřív.
- **Uložit musí číst stav Compose** (`BotEditViewModel.original` je `mutableStateOf`): `canSave`
  ho čte první a dokud je `null`, vrátí `false` bez čtení čehokoli dalšího. S obyčejnou
  proměnnou si lišta nezapsala žádnou závislost a tlačítko zůstalo vypnuté i po načtení
  a úpravě textu — na emulátoru se Uložit nedalo zmáčknout.
- **Ověřeno na emulátoru** (`Plume_Galerie_Fold`, skutečný účet, vlastní testovací bot
  @PlumeInviteTestBot, 14. 12. 2026): tužka v profilu bota, načtení jména, popisů a přepínačů,
  inline dotazy zapnout (ukáže polohu a nápovědu) a po znovuotevření zůstanou zapnuté, krátký
  popis uložit a smazat (profil se obnoví hned). Bot je pak vrácený do původního stavu.
  **Neověřené:** ostatní přepínače se serverem, jméno a popis, nápověda inline dotazu, iOS.

## Inline boti

`@bot dotaz` na začátku pole (`@gif kočka`, `@wiki Praha`, `@pic cat`) ukáže nad polem výsledky
bota; ťuknutí výsledek pošle a u zprávy pak stojí „přes @bot" (`InlineResultsPanel`, doména
`InlineQuery.kt`, převod `InlineResultsMapping.kt`, pravidla `inlineQueryOf` a `InlineQueryState`,
testy `InlineQueryTest`).

- **Dotaz se pozná podle TVARU textu, ne podle bota**: zavináč na začátku, jméno a MEZERA. Do
  mezery může jít o zmínku; jestli `@jméno` je bot, se zjistí až dotazem (`inlineBot`,
  `searchPublicChat` + `getUser`, pamatuje se pro instanci klienta).
- **Jestli bot inline dotazy umí, TDLib 15 neřekne** — `userTypeBot` nemá `is_inline`
  (v knihovně ten řetězec je, ve wrapperu 15.0.0 pole ne). Pozná se to až odpovědí: chyba
  „Bot doesn't support inline queries" (ověřeno `strings libtdjsonjava.so`) panel schová a bot
  se do konce konverzace už neptá (`notInlineBots`). Ověřeno na `@BotFather`.
- **Dotaz jde po pauze 400 ms** a další písmeno ho zruší. Předchozí výsledky mezitím zůstávají
  vidět — stránka patří dotazu, na který se čeká, a stránka pro starý dotaz se zahodí
  (`InlineQueryState.withPage`), tentýž vzor jako výsledky GIFů.
- **Pole se čte v obrazovce, ne v `onDraftChanged`** (`LaunchedEffect(inlineQueryOf(draft.text))`).
  Text se do pole dostává i mimo psaní — vrácený koncept, sdílení, ťuknutí na „přes @bot" —
  a dotaz musí zareagovat na všechno z toho.
- **Posílá se `sendInlineQueryResultMessage` (queryId + id výsledku), ne obsah.** Zprávu
  si připravil bot a může se od náhledu lišit (článek odejde jako odkaz s náhledem webu).
  Proto i GIF z `@gif` odchází s „přes @gif" — na rozdíl od výběru GIFů, který stejného bota
  jen používá k hledání a posílá soubor.
- **Nad polem, ne ve sheetu**, jako napovídání příkazů: výsledky se mění s každým písmenem
  a klávesnice musí zůstat. Mřížka pro GIFy, fotky, obaly videí a samolepky; řádky přes celou
  šířku pro článek, soubor, hudbu, kontakt, místo a hru. Rozhoduje se po výsledcích — jeden bot
  vrací obojí. GIF buňka je tatáž jako ve výběru GIFů (`GifCell`), samolepka `StickerPreview`.
- **Tlačítko nad výsledky** (`InlineQueryResultsButton`): „nastavit u bota" otevře chat s botem
  a spustí ho s parametrem (`openBotStart` s `autostart`), mini aplikace jen vysvětlí, že ji
  Plume neumí (`@pic` má „Create image with Alice AI").
- **Bot s `needLocation` dostane přibližnou polohu** (`rememberDeviceLocation`); o oprávnění se
  žádá až u takového bota.
- **Dotaz na takového bota se pošle až s polohou** (`inlineLocationResolved`), nebo když je jasné,
  že nebude (nedovolená, nezjištěná do limitu — `request` pak vrátí `null`). Dřív odešel první
  dotaz hned bez polohy a s její příchodem druhý: bot odpověděl dvakrát a výsledky se pod prstem
  vyměnily (ověřeno v logu bota: `location None`, pak souřadnice). Že je bot „polohový", se
  pozná až z `getUser` (`InlineBotInfo.needLocation`), proto se čeká až po něm.
- **„přes @bot" je údaj o původu, stejně jako přeposlání** (`OriginLabel`, `OriginHeader`,
  `hasOriginLabel` v `ui-model`): holý obsah s ním je karta, GIF od `@gif` má značku
  v hlavičce téže karty. Jméno bota se dohledává `getUser` (lokální, pamatuje se). Ťuknutí na
  značku dá `@bot ` do pole (`MessageAction.UseInlineBot`) — ale **rozepsanou zprávu
  nepřepíše**, to jen ohlásí; přepíše prázdné pole nebo jiný dotaz na bota.
- **Nápověda bota** (`inlineQueryPlaceholder`, „Search GIFs") je první řádek panelu, dokud je
  dotaz prázdný — do pole ji dát nejde, nápověda pole se ukazuje jen v prázdném poli.
- **Ověřeno na emulátoru** (Uložené zprávy): `@gif kočka` (mřížka hrajících GIFů, odeslání,
  „via @gif"), ťuknutí na „via @gif" (`@gif ` v poli, nápověda a populární), `@wiki Prague`
  (řádky, odeslání jako karta odkazu s „via @wiki"), `@pic cat` (fotky a tlačítko mini
  aplikace), `@BotFather x` (bez panelu). **Neověřeno**: video a samolepky ve výsledcích a iOS
  (jen přeložené).
- **Tlačítko „nastavit u bota" a bot s polohou ověřené testovacím botem.** BotFather mu zapnul
  inline režim (`/setinline`) a polohu (`/setinlinegeo`), na dotazy odpovídal skript přes Bot API
  (`getUpdates` s `allowed_updates: ["inline_query"]`, `answerInlineQuery` s `button.start_parameter`).
  Ťuknutí na tlačítko poslalo botovi `/start nastaveni`; dotaz s polohou odešel jednou, rovnou se
  souřadnicemi; po odmítnutí oprávnění odešel bez nich. Poloha emulátoru z testovacího
  poskytovatele (viz „Vlastní klávesnice bota"). Inline režim zůstal botovi zapnutý. **Ve skupině ověřené** (`@gif cat` v testovací skupině, GIF odešel). Obraz GIFů
  ve výsledcích i ve zprávě zůstal na emulátoru prázdný — selhává dekodér
  (`queueInputBuffer() failed`), viz „GIFy".
- **`chat_<id>` v `EXTRA_SHORTCUT_ID` se sdíleným textem je nejrychlejší cesta, jak dostat dotaz
  do pole** (`am start -a android.intent.action.SEND … --es android.intent.extra.TEXT '@gif kočka'`),
  i s diakritikou. Pozor na id testovacího bota — viz „Na snímcích nesmí být skuteční lidé".

## Mini aplikace botů

Tlačítko pod zprávou (`web_app`), tlačítko vlastní klávesnice bota, tlačítko nad výsledky inline
bota, tlačítko nabídky bota, dlaždice „Otevřít" v profilu bota a odkazy `t.me/bot?startapp`
a `t.me/bot/app` otevřou mini aplikaci přes celou obrazovku (`WebAppRoute`, `WebAppScreen`, `WebAppViewModel`).
Adresu i podepsaná data uživatele skládá TDLib (`WebAppRepository`); aplikace stránku jen
zobrazí a zprostředkuje její události.

- **`core/webview` je hranice** jako `core/camera`: `android.webkit` a `platform.WebKit` jen tam.
  WebView stránce vystavuje JEDINOU věc, `window.TelegramWebviewProxy.postEvent(typ, data)` —
  Android posluchač zpráv (`WebViewCompat.addWebMessageListener`) se skriptem na začátku
  dokumentu, iOS stejně pojmenovaný objekt vložený skriptem, který posílá do
  `WKScriptMessageHandler`. Soubory zařízení vypnuté, jiná schémata než http(s) stránka sama
  neotevře (má na to `web_app_open_link`).
- **Most patří jen originu mini aplikace** (`WebAppOriginGuard`, testy `WebAppOriginTest`).
  Dokud WebView pouštělo každou navigaci a most bylo ve všech rámcích, dostal cizí web po
  obyčejném odkazu na stránce (nebo vložený rámec třetí strany) celé API: SecureStorage
  a DeviceStorage bota, polohu bez dialogu, `invoke_custom_method` jménem uživatele.
  - **Origin se určí při prvním dokončeném načtení**, ne z adresy od TDLib — mini aplikace
    se smí na začátku přesměrovat. Pak hlavní rámec na jiný origin nesmí: odkaz jde do
    prohlížeče (`WebAppViewModel.navigationLeftApp`). Totéž dělá oficiální klient.
  - **Události jen z originu mini aplikace**, z hlavního rámce i z vlastních vložených rámců
    (hry v `<iframe>`); odpovědi jen do stránky na tomtéž originu. `shouldOverrideUrlLoading`
    se nevolá pro POST, proto origin hlídá i příjem a doručení, ne jen navigace.
  - **Android: posluchač zná origin a rámec odesílatele, `addJavascriptInterface` ne.** Ten
    zůstává jen pro WebView bez `WEB_MESSAGE_LISTENER` a `DOCUMENT_START_SCRIPT` — a tam se
    hlídá jen adresa hlavního rámce, takže **cizí iframe most dál dostane** (ověřeno na
    WebView 91, emulátor Android 11). Spolehlivě to v takové WebView nejde: skript se tam
    nedá vložit dřív než skripty stránky, a `telegram-web-app.js` volá most hned po načtení.
  - **iOS: `WKScriptMessage.frameInfo`** (origin, hlavní rámec) a `WKNavigationDelegate`.
    Shim jde do všech rámců (`forMainFrameOnly = false`), handler cizí odmítne. Vložené rámce
    smí mít `about:`, `blob:` a `data:`. Na iOS jen přeložené, za běhu neověřené.
- **Data WebView po účtech** (cookies, `localStorage`, IndexedDB): společné úložiště dovolilo
  botovi propojit dva účty téhož člověka (náhodné id v `localStorage`) a session mini aplikace
  z jednoho účtu přihlásila druhý.
  - **Klíč je id uživatele** (`webAppProfileName`, `user-<id>`), jako u DeviceStorage — ne slot
    účtu. Kdo se do slotu přihlásí po odhlášení, začne s prázdným úložištěm; mazat při
    odhlášení tak není potřeba (data odhlášeného zůstanou na disku, nikomu jinému se ale
    neukážou). Id se bere z `savedMessagesChatId`; bez něj se mini aplikace nenačte.
  - **Android: profily WebView** (`ProfileStore`, `WebViewCompat.setProfile` hned po vytvoření
    WebView, před jakýmkoli jiným voláním; na disku `app_webview/Profile N`). WebView bez
    `MULTI_PROFILE` má jedno úložiště: při otevření pod jiným účtem než minule se smaže
    (`webapp_webview.xml`, `last_profile`).
  - **iOS: `WKWebsiteDataStore(forIdentifier:)`** s UUID odvozeným z profilu (`webAppProfileUuid`).
  - **Data z doby před oddělením zůstala ve výchozím profilu** a nic je nečte — mini aplikace
    se po aktualizaci jednou přihlásí znovu.
- **Ověřeno na emulátoru** (debug, testovací bot s tlačítkem `web_app` na `https://example.com/`,
  pokusy přes DevTools — `adb forward` na `webview_devtools_remote_<pid>` a `Runtime.evaluate`):
  - Plume_Barvy (Android 16, WebView 155, posluchač a profily): hlavní tlačítko z hlavního
    rámce se ukázalo, `web_app_open_link` otevřel prohlížeč; z cizího iframe (`example.org`)
    nic neprošlo ani přes `TelegramWebviewProxy`, ani přímým `postMessage` posluchače;
    `location.href` jinam otevřel prohlížeč a WebView zůstala na `example.com`; vznikl
    `app_webview/Profile 1`.
  - Plume_A11 (WebView 91, náhradní cesta): hlavní rámec a navigace stejně, cizí iframe most
    dostal (viz výš), `last_profile` zapsaný.
  - **Výpis `uiautomator` nad WebView je nespolehlivý**: hlavní tlačítko v něm jednou chybělo,
    i když na obrazovce bylo. Na výsledek pokusu se dívat snímkem.
- **Události překládá čistý most** (`WebAppBridge.kt`, testy `WebAppBridgeTest`), WebView data
  jen přenáší. Zpět se doručují `Telegram.WebView.receiveEvent(typ, data)`; typ i data jdou do
  skriptu jako JSON literály, nic se neescapuje ručně.
- **Na co stránka čeká odpověď, na to se odpoví, i když to Plume neumí** (telefon, faktura,
  celá obrazovka, plocha): „zrušeno" / „nepodporováno". Jinak by mini aplikace visela.
  Zápis, sdílení zprávy, výběr chatu a stažení souboru Plume umí — viz „Požadavky mini aplikace".
  Schránku mini aplikacím nedáváme (`data: null`).
- **Motiv jsou barvy aplikace** (`webAppTheme`: stránka `surface`, sekce `groupRow`
  jako bloky seznamů, tlačítka `primary`) — do adresy přes TDLib i do `theme_changed` po změně
  motivu. Hlavička a hlavní tlačítko jsou naše, přebarvit je smí stránka; popředí se pak volí
  podle světlosti.
- **`applicationName` je `android` / `ios`**, TDLib ho dá stránce jako `tgWebAppPlatform`. Vlastní
  jméno by mini aplikace nepoznaly.
- **Poprvé u každého bota souhlas** (`WebAppConsentDialog`, `AppSettings.confirmedWebAppBots`) —
  TDLib u `openWebApp` předepisuje jednou ukázat, že mini aplikace posílá data botovi.
  **Ptá se obrazovka mini aplikace, ne místo, odkud se otevírá** (`WebAppViewModel.start`, nic
  se nenačte, dokud se nepotvrdí; „Zrušit" obrazovku zavře). Dokud se ptala konverzace, musel by
  si souhlas hlídat každý nový vstup zvlášť — profil bota i odkaz by na něj zapomněly. Dialog
  čeká na jméno bota (lokální `getUser`), jinak by na okamžik jmenoval „Mini aplikaci".
- **Po odeslání zprávy se mini aplikace zavře sama** (`updateWebAppMessageSent` s `launchId`
  téhle obrazovky, `WebAppRepository.messagesSent`): bot odpověděl na její dotaz
  (`answerWebAppQuery`) a TDLib zavření přikazuje. Dřív zůstala otevřená nad odeslanou zprávou.
  Týká se jen spuštění přes `openWebApp` — jen to má `launchId` a jen tam má stránka `query_id`.
  - **Ověřuje se testovacím botem a laděním WebView**: zpráva s tlačítkem `web_app`
    (`https://example.com/` stačí), po otevření `adb forward tcp:9333
    localabstract:webview_devtools_remote_<pid>` (socket najde `cat /proc/net/unix`) a
    `curl localhost:9333/json` vydá adresu stránky i s `tgWebAppData`, v něm `query_id`. Pak
    `answerWebAppQuery` z curl. Debug build ladění WebView povolené má. Ověřeno na emulátoru:
    mini aplikace zmizela a v chatu přibyla zpráva „přes @NoTiBoBoBot".
- **Spuštění přes `openWebApp` se musí zavřít** (`closeWebApp` v `onCleared` přes `appScope`).
  Klávesnice a inline tlačítko jdou přes `getWebAppUrl` a spuštění nemají; **data botovi**
  (`web_app_data_send`) smí poslat jen mini aplikace z vlastní klávesnice (`keyboardButtonText`).
- **Zpět jde napřed do mini aplikace**, když má vlastní „zpět" (šipka v hlavičce místo ✕),
  jinak zavírá — s potvrzením, když si ho stránka vyžádala (`need_confirmation`).
  `NavigationBackHandler`, ne `BackHandler`.
- **Odkaz na Telegram z mini aplikace** (`web_app_open_tg_link`) ji zavře a otevře chat nad
  konverzací pod ní (`WebAppRoute.archive` říká, do které větve); jiné druhy odkazů jdou do
  prohlížeče.
  - **`path_full` musí začínat lomítkem**: `@zly.example/x` by z `https://t.me` + cesta udělalo
    adresu s hostem zly.example (`t.me` by zbylo jako přihlašovací jméno).
  - **Odkaz na Telegram přes `web_app_open_link` jde stejnou cestou** (`openExternal` →
    `openTelegramLink`): prohlížečem by se vrátil do Plume (odkazy v aplikaci) a jiná mini
    aplikace by se otevřela rovnou, ne přes chat bota.
- **Tlačítko nabídky bota** (`BotInfo.menuButton`, `BotMenuApp`, `BotMenuAppButton`) stojí
  u pole MÍSTO tlačítka příkazů a otevírá mini aplikaci přes `openWebApp`, jako tlačítko pod
  zprávou — TDLib adresu z `botMenuButton` bere právě tam. Jen v soukromém chatu s botem;
  čte se jednou při otevření chatu, jako příkazy.
  - **V prázdném poli plná pilulka s textem od bota, při psaní (a s přílohami) jen ikona** —
    text bývá dlouhý a na úzkém telefonu by poli ukousl místo, zrovna když se píše. Sbalená má
    barvu ostatních ikon v kartě, ne plnou plochu: vedle plného odesílacího tlačítka by se
    dvě sytá kolečka prala. Text se zkracuje na 120 dp.
  - **Adresa typu `t.me/bot/app` se otevírá jako odkaz** (`BotMenuApp.isLink`), ne přes
    `openWebApp` — tak to TDLib u tlačítka předepisuje.
  - **Adresa tlačítka NENÍ adresa stránky**, ale `menu://<adresa>` (ověřeno sondou). Server ji
    pošle takhle a `openWebApp` si ji přeloží sám. **Odkaz `t.me/bot/app` nastavený přes Bot API
    server zahodí** — přijde holé `menu://` a `openWebApp` skončí `URL_INVALID`. Cestu
    s `isLink` proto Bot API ověřit nejde (asi ji vyrobí jen BotFather); stojí na dokumentaci.
  - **Ověřuje se `setChatMenuButton` botem** s `chat_id` vlastního účtu (jen pro náš chat,
    ne globálně) a po ověření vrátit `{"type":"default"}`. Ověřeno na emulátoru (Fold, světlý
    i tmavý motiv): pilulka, sbalení s konceptem, souhlas a otevření ukázky `cafe`.
- **Hlavní mini aplikace bota** (`getMainWebApp`, `WebAppRoute.main`): dlaždice „Otevřít" v profilu
  bota (`ChatProfile.hasMainWebApp` z `UserTypeBot.hasMainWebApp`), první v řadě — u bota
  s aplikací je to to, kvůli čemu do profilu přišel. A odkaz `t.me/bot?startapp=…`
  (`InternalLink.MainWebApp`, parametr jde do `getMainWebApp`).
  - **Spuštění nemá, takže se nezavírá** — `getMainWebApp` vrací jen adresu.
  - **Bot bez hlavní mini aplikace se z odkazu otevře jako chat**, ne chybou; tak to dělají
    i oficiální klienti. Režim z odkazu (kompaktní / celá obrazovka) se neřeší, Plume kreslí
    vždy přes celou obrazovku. Panel s podmínkami botů v nabídce příloh (`getAttachmentMenuBot`)
    taky ne — nabídku příloh botů Plume nemá.
  - **Odkaz na jinou mini aplikaci z mini aplikace otevře chat jejího bota**, ne druhou mini
    aplikaci nad první — vrstvené by zpět mátlo.
  - **Ověřuje se na @BotFatherovi** — má hlavní mini aplikaci (správa vlastních botů), testovací
    bot ji mít nemůže (nastavuje se jen v BotFatheru). V ní nic neměnit, jen otevřít a zavřít.
    Ověřeno na emulátoru: odkaz se souhlasem i bez něj, „Zrušit" vrátí do konverzace, dlaždice
    v profilu.
- **Pojmenovaná mini aplikace z odkazu `t.me/bot/app?startapp=…`** (`InternalLink.WebApp`,
  `WebAppRoute.shortName`): napřed `searchWebApp` (jestli ji bot má — jinak věta „neexistuje",
  ne obecná chyba), pak `getWebAppLinkUrl`. Spuštění nemá, nezavírá se.
  - **Ptá se i u potvrzeného bota, když to server chce** (`needsWebAppConsent`, testy
    `WebAppConsentTest`): `skipConfirmation = false` znamená, že odkaz může poslat kdokoli, a
    `requestWriteAccess` se rozhoduje pokaždé zaškrtávátkem „Dovolit … posílat mi zprávy"
    (výchozí zapnuté, jako u přihlášení na web).
  - **Ověřeno na emulátoru** s `t.me/DurgerKingBot/menu` (ukázka Telegramu, žádá o psaní —
    zaškrtávátko se při ověřování VYPÍNÁ, jinak smí bot účtu psát) a s neexistující
    `t.me/BotFather/neexistuje`.
- **Druhé tlačítko** (`web_app_setup_secondary_button`, `WebAppBottomBar`) stojí vůči hlavnímu,
  kde si stránka řekne: vlevo a vpravo sdílí řádek napůl, nahoře a dole jsou pod sebou;
  viditelné jen jedno jde přes celou šířku. Bez barvy od stránky je hlavní plné (`primary`)
  a druhé tonální (`secondaryContainer`) — dvě plná vedle sebe by neřekla, které je hlavní.
  Barvu lišty smí stránka změnit (`web_app_set_bottom_bar_color`: hex, nebo klíč z motivu
  v TÉMŽE poli — rozliší se podle „#").
  - **Žádná dostupná mini aplikace druhé tlačítko neukazuje** (Durger King i BotFather ho
    posílají s `is_visible: false`), takže se ověřovalo sondou: po `web_app_ready` ViewModel
    sám podstrčí události, jaké by poslala stránka, a projde všechny polohy. Necommituje se.
    Že ťuknutí dorazí do stránky, se pozná z logu skriptu Telegramu v konzoli WebView
    (`adb logcat | grep receiveEvent` → `secondary_button_pressed`).
  - **Server po prvním otevření pojmenované mini aplikace vrací `skipConfirmation`** a o psaní
    už nežádá — souhlas se zaškrtávátkem se tak ukáže jen napoprvé. Kdo ověřuje souhlas,
    potřebuje aplikaci, kterou účet ještě neotevřel.
- **Tmavá hlavička od stránky přepne ikony stavové lišty na světlé** (`DarkSystemBars`).
  BotFather si nastaví tmavou hlavičku i ve světlém motivu aplikace a tmavé ikony na ní nebyly
  vidět. Rozhoduje táž světlost, podle které se volí popředí hlavičky.
- **Ověřeno na emulátoru** s ukázkou Telegramu `webappcontent.telegram.org/cafe` (bot ji pošle
  jako `web_app` tlačítko): souhlas jen poprvé, motiv, hlavní tlačítko v barvě od stránky a změna
  jeho textu, vlastní „zpět" v hlavičce i systémovým gestem, potvrzení zavření s plným košíkem,
  otevření z vlastní klávesnice (ukázka tam hlásí „zavřeno" — objednávat dovolí jen s `query_id`
  z `openWebApp`, to je vlastnost ukázky). **Neověřeno**: popup, vlastní metody, `web_app_data_send`,
  odkaz na Telegram z mini aplikace a iOS (jen přeložené).

### Požadavky mini aplikace: zápis, sdílení, výběr chatu, stažení

Čtyři volání, na která stránka čeká odpověď a která Plume dřív jen odmítal
(`WebAppViewModel`, most `WebAppBridge`, testy `WebAppRequestsTest`, `PreparedShareViewModelTest`,
`BotShareSourceTest`). Názvy událostí a tvar odpovědí jsou ze skriptu `telegram-web-app.js`
a z oficiálních klientů (Telegram Desktop `attach_bot_webview.cpp`) — dokumentace událostí
`requestChat` ještě nemá.

- **`requestWriteAccess`** (`write_access_requested`): bot, který psát už smí
  (`canBotSendMessages`), dostane „allowed" bez ptaní — mini aplikace se ptá při každém
  spuštění a uživatel by potvrzoval pořád dokola. Jinak `ConfirmDialog` „Dovolit … psát ti?"
  a `allowBotToSendMessages`. Dřív odpověď byla VŽDY „cancelled".
- **`shareMessage`** (`web_app_send_prepared_message` → `prepared_message_sent` / `_failed`):
  `getPreparedInlineMessage` vydá výsledek inline dotazu a povolené druhy chatů; výběr
  (`PreparedShareScreen`) nabídne jen ty a jen chaty, kam se smí psát
  (`inlineQueryTargets`, tentýž výběr jako tlačítko bota s inline dotazem), víc cílů naráz.
  Odešle se `sendInlineResult` („přes @bot"). Kódy chyb podle dokumentace: zpráva, kterou TDLib
  nevydá, `MESSAGE_EXPIRED`, zavřený výběr `USER_DECLINED`. **Povedlo se, když odešla aspoň do
  jednoho chatu** (jako Desktop); když nikam, výběr zůstane s hláškou.
  - **Náhled řádkového výsledku má vlastní kresbu** (`PreparedRow`), ne řádek z panelu inline
    bota: ten má barvy plovoucího panelu a na tónované kartě byl text skoro neviditelný
    (ověřeno snímkem). Obrázkové výsledky se kreslí jako v panelu.
- **`requestChat`** (`web_app_request_chat` → `requested_chat_sent` / `_failed`, obojí s `req_id`):
  `getPreparedKeyboardButton` vydá tlačítko „vyber chat / lidi" a dál jde tentýž výběr jako
  u tlačítka ve zprávě (`BotShareScreen`). Rozdíl je jen zdroj tlačítka: `BotShareSource`
  (`Message` / `WebApp` → `KeyboardButtonSourceWebApp`). Založení spravovaného bota Plume neumí
  ani u zprávy → `UNSUPPORTED`; nenačtené tlačítko `UNKNOWN_ERROR` (Desktop posílá kód od
  serveru, ten nám TDLib textem nevydá).
- **Chyba `invoke_custom_method` jde stránce jen jako konstanta od serveru** (`serverError`:
  `BOT_METHOD_INVALID` ano, anglická věta od TDLib ne → `UNKNOWN_ERROR`). Text od TDLib je
  prosakování hranice `core/telegram`, i když nejde na obrazovku, ale do cizí stránky.
- **`downloadFile`** (`web_app_request_file_download` → `file_download_requested`): napřed
  `checkWebAppFileDownload` (smí bot soubor nabízet?), pak `ConfirmDialog` s botem, jménem
  a doménou. Jméno projde `cleanFileName`.
  - **Doménu dialogu dává `downloadHost`** (testy `WebAppRequestsTest`) a nese ji
    `WebAppDownload.host`. Dřív ji dialog bral vlastním rozborem řetězce, který neznal `#`:
    `https://zly.example#@docs.google.com/x.apk` ukázal „docs.google.com" a stahovalo se ze
    `zly.example`. Adresa s přihlašovacími údaji, zpětným lomítkem, mezerou nebo bez https se
    nestahuje vůbec (`cancelled`) — co dialog neukáže přesně, se nestahuje.
  - Stahuje systém (`WebFileDownloader`): Android
  správcem stahování do Stažených s notifikací, pod Androidem 10 (zápis do Stažených by chtěl
  oprávnění za běhu) a na iOS / desktopu prohlížeč.
- **Výběry jsou přes celou mini aplikaci ve stejné obrazovce** (`WebAppOverlay`), ne nová
  routa: WebView pod nimi zůstane naživu a stránka po návratu dostane odpověď tam, kde čekala.
  Zpět zavře výběr (handler je složený později, má přednost), ne mini aplikaci.
- **Ověřeno na emulátoru laděním WebView** (`adb forward` na `webview_devtools_remote_<pid>`,
  `Runtime.evaluate` s voláním `Telegram.WebApp.…` a čekáním na callback; klient protokolu je
  v pythonu bez knihoven, websocket ručně):
  BotFather `requestWriteAccess` → `allowed=true` bez dialogu; Durger King → dialog, Zrušit
  → `allowed=false`; `downloadFile` s logem z telegram.org → dialog, Stáhnout → soubor ve
  Stažených, `downloading=true`; neexistující `shareMessage` → `MESSAGE_EXPIRED`, neexistující
  `requestChat` → `UNKNOWN_ERROR`. Výběry s podstrčeným obsahem (sonda, necommituje se): vzhled,
  zpět gestem i šipkou → `USER_DECLINED`, neodeslaná zpráva → hláška.
  **Skutečná připravená zpráva a tlačítko ověřené NEJSOU** — vyrobí je jen bot přes Bot API
  (`savePreparedInlineMessage`, `savePreparedKeyboardButton`) a na to je potřeba token.

### Gesto uživatele a brzda dialogů

Stránka dřív mohla posílat odkazy, popupy a žádosti kdykoli a v libovolném počtu: ve smyčce
otevírat prohlížeč, nebo podstrčit dialog polohy přesně pod opakované ťuknutí (souhlas, který
uživatel neviděl). Pravidla jsou převzatá z oficiálního klienta pro Android
(`BotWebViewContainer`: `lastClickMs`, `dialogSequentialOpenTimes`); `WebAppGuards.kt`, testy
`WebAppGuardsTest`.

- **Gesto = stisk ve WebView, hlavní nebo druhé tlačítko, tlačítko popupu** (`userGesture`).
  Stisk hlásí `pointerInput` s průchodem `Initial` na ploše kolem WebView — vidí ho dřív než
  `AndroidView` a nic nespotřebuje. Platformní posluchač dotyků ani změna `WebAppWebView`
  potřeba nebyla; ověřeno na Androidu, na iOS (`UIKitView`) jen přeložené.
- **Po gestu jen jednou a nejvýš 10 s** (`WebAppGestureGate.consume`): `web_app_open_link`,
  `web_app_open_tg_link`, odchod hlavního rámce na jiný web (`navigationLeftApp` — přesměrování
  ve smyčce by jinak otevíralo prohlížeč dokola), stažení, sdílení připravené zprávy, zástupce na
  ploše, nastavení polohy a **dialog polohy** (u bota, který polohu smí, se poloha vydá i bez
  gesta, jako u oficiálního klienta). Bez gesta odpověď „odmítnuto" tam, kde stránka čeká
  (`file_download_requested` cancelled, `prepared_message_failed` USER_DECLINED,
  `home_screen_failed`, `location_requested` bez polohy); odkazy odpověď nemají.
- **Popup a žádost o zápis gesto NECHTĚJÍ** (ani u oficiálního klienta): mini aplikace je
  běžně posílají hned po načtení. Hlídá je brzda: dokud visí jiný dialog, nový se odmítne;
  třetí znovuotevření do 150 ms od zavření předchozího spustí pauzu 3 s
  (`WebAppDialogThrottle`). Platí pro popup, zápis, polohu i stažení.
- **Odmítnutý dialog dostane odpověď vždycky, v pauze až po ní.** `telegram-web-app.js` drží
  příznak otevřeného popupu, dokud nepřijde `popup_closed` — bez odpovědi by poctivá stránka
  další popup už nikdy neotevřela. Okamžitá odpověď by ale smyčku roztočila naprázdno.
- **Tlačítka dialogu od stránky prvních 500 ms nereagují** (`rememberArmed` ve
  `WebAppScreen`; popup všechna, u ostatních potvrzení). Odmítnutí (vedle, zpět) platí hned.
  Tlačítko nezešedne, ťuknutí se jen zahodí — šedivění by dialog rozblikalo. Oficiální klient
  na Androidu tohle nemá; je to obrana proti „ťukej co nejrychleji".
- **Ověřeno na emulátoru** (Plume_Barvy, Notifikátor s `web_app` na `https://example.com/`,
  CDP a `TelegramWebviewProxy.postEvent`): odkaz bez dotyku nic, po `input tap` dva odkazy za
  sebou → otevřel se jen první; poloha bez dotyku → `available:false` bez dialogu, s dotykem
  dialog; `open_location_settings` otevřel profil s řádkem; popup, který se po zavření sám
  otevírá, se po třetím zavření 3 s neukázal a `popup_closed` přišlo po pauze. **Neověřeno**
  časování 500 ms rukou (`input tap` má na emulátoru nevyzpytatelnou prodlevu) a iOS.

### Úložiště, poloha, celá plocha a zástupce na ploše

- **`DeviceStorage`** (`web_app_device_storage_*`, `MiniAppStorage` v `core/webapp`): klíč → text
  v zařízení, vlastní DataStore soubor vedle nastavení (`mini_app_storage.preferences_pb`).
  **Klíče jsou oddělené po účtu a botovi** (účet = id Uložených zpráv) — po přihlášení jiným
  účtem by táž mini aplikace jinak viděla data předchozího. Strop 5 MB na bota jako u
  oficiálních klientů; přes strop `device_storage_failed` s `QUOTA_EXCEEDED`, stará data zůstanou.
  Každý požadavek dostane odpověď, i chybovou — stránka na ni jinak čeká navždy.
- **`SecureStorage`** (`web_app_secure_storage_*`, `MiniAppSecureStorage` v `core/webapp`, testy
  `MiniAppSecureStorageTest`): klíč → text jako `DeviceStorage`, jen zašifrovaně v trezoru
  platformy — třetí `SecretStore` vedle klíče databáze a zámku (`MiniAppSecretStore`: Android
  Keystore soubor `mini-app-secure-storage`, iOS Keychain a desktop služba
  `eu.tintera.plume.miniapps`).
  - **Všechno je JEDEN záznam** (JSON „účet:bot:klíč → hodnota"), ne záznam na klíč: trezor
    drží jedno tajemství na instanci a položek je málo. Změny jdou pod zámkem (čtení, úprava,
    zápis celku), prázdné úložiště záznam z trezoru smaže.
  - **Nejvýš 10 položek na bota** jako u oficiálních klientů; další klíč → `QUOTA_EXCEEDED`,
    přepsání existujícího projde.
  - **Klíč nejvýš 128 znaků, hodnota 32 Ki** (`SECURE_KEY_LIMIT`, `SECURE_VALUE_LIMIT`), přes
    strop `QUOTA_EXCEEDED`. Hlídal se jen počet: deset hodnot po desítkách MB šlo zapsat,
    a protože je to jeden záznam pro všechny boty, každé další čtení kteroukoli mini aplikací
    by ho celý dešifrovalo do paměti a aplikaci shodilo.
  - **Obnova ze zálohy jiného zařízení není**: `can_restore` je vždycky `false` (knihovna
    Telegramu z něj udělá `null`, `true` jen při pravdě) a `restoreItem` → `RESTORE_UNAVAILABLE`.
  - **Nečitelný záznam je prázdné úložiště** — Keystore klíč se ztrácí při obnově zařízení
    a data mini aplikací nejsou nenahraditelná.
- **Poloha** (`web_app_check_location` / `request_location`): bot ji dostane jen se souhlasem;
  poprvé (a po odmítnutí znovu) se ptá dialog a odpověď se pamatuje pro účet a bota. Poloha je
  přesná (`rememberDeviceLocation(precise = true)`), systémové oprávnění se žádá až teď.
  Výška, kurz a rychlost se nevedou (`null`).
  - **Souhlas jde odvolat** (`MiniAppLocation.kt`, `MiniAppStorage.locationPermissions`): přepínač
    „Poloha pro mini aplikaci" v Informacích profilu bota a blok „Poloha pro mini aplikace"
    v Nastavení → Soukromí se všemi boty, kteří se ptali. Dřív se souhlas uložil navždy.
    Řádek je jen u bota, který se už ptal — přepínač „nesmí" u bota, který polohu nikdy
    nechtěl, by mátl. Vypnutí = „nesmí", příští žádost se zeptá znovu (jako po odmítnutí).
  - **`web_app_open_location_settings` otevře profil bota** (po gestu), mini aplikace se zavře.
    Oficiální klient dělá totéž (profil srolovaný k řádku polohy).
- **Celá plocha** (`requestFullscreen` / `exitFullscreen`): hlavička aplikace zmizí, zpět /
  zavřít je tónové tlačítko přes stránku a `content_safe_area` hlásí nahoře 56 dp, ať ho
  stránka nechá volné. Pod stavovou lištu stránka nezajíždí (`statusBarsPadding`), proto
  `safe_area` zůstává nulová.
- **Zástupce na ploše** (`addToHomeScreen`, `checkHomeScreenStatus`; `HomeScreenShortcuts`,
  jen Android): připnutý zástupce s ikonou aplikace otevírá `t.me/<bot>?startapp` přímo
  v Plume — tudy vede i odkaz zvenčí (souhlas, hlavní mini aplikace). Stav `added` / `missing`
  podle připnutých zástupců; bot bez uživatelského jména a iOS / desktop → `unsupported`.
- **Ověřeno na emulátoru** v Durger Kingu přes CDP (`Telegram.WebApp.*` z konzole WebView):
  DeviceStorage zápis, čtení, smazání (pak `null`); SecureStorage (říjen 2026) zápis, čtení,
  chybějící klíč `null`, `restoreItem` → `RESTORE_UNAVAILABLE`, desátá položka projde a další
  `QUOTA_EXCEEDED`, přepsání i smazání, hodnoty přežijí zabití procesu, soubor v `files/`
  hodnoty ani klíče čitelně nenese a `clear` ho smaže; celá plocha
  `isFullscreen=true`, `contentSafeAreaInset.top=56`, hlavička pryč a zpět; poloha → dialog,
  po odmítnutí `null`; zástupce `missing` → dialog launcheru → `added`, a ťuknutí na zástupce
  otevřelo mini aplikaci i ze studeného startu. Sdílení polohy se schválením se nezkoušelo
  (cizímu botovi).

## Strážní bot u vstupu do chatu

Skupina nebo kanál může vstup svěřit botovi („guard bot"): `joinChatByInviteLink` i `joinChat`
pak místo přidání vrátí `chatJoinResultGuardBotApprovalRequired` (bot a id dotazu), případně
rovnou `chatJoinResultDeclined`. Doménově je to `JoinResult.GuardBot` / `JoinResult.Declined`,
převod jeden pro obě volání (`ChatJoinResult.toJoinResult` v `TdlChatRepository`).

- **Schvaluje mini aplikace bota** (`getGuardBotWebAppUrl` s id dotazu, `WebAppRoute.guardQueryId`,
  `WebAppRepository.guardUrl`). Spuštění nemá, souhlas napoprvé u bota se ukáže jako u každé
  jiné mini aplikace (stránka dostane údaje o účtu stejně). Odkaz zvenčí pod ni nevkládá chat
  s botem (`openExternal`): strážní bot jen schvaluje vstup jinam, zpět má vést tam, odkud
  uživatel přišel.
- **Rozhodnutí přijde updatem** (`updateChatJoinResult`: schváleno s id chatu, odmítnuto,
  odloženo) a TDLib přikazuje mini aplikaci zavřít, je-li ještě otevřená. Zavře se tedy sama
  (`WebAppViewModel`, `awaitGuardDecision` → `Close`), ale **co dál, řeší ten, kdo vstup začal**:
  konverzace otevře schválený chat nad sebou (`ConversationLinks.awaitGuardBot`), tlačítko
  „Přidat se" vrátí vstupní pole, odkaz zvenčí otevře chat nad srovnaným zásobníkem. Odmítnutí
  má vlastní větu („Bot, který chat hlídá, vstup nepovolil"), odložení je táž hláška jako
  žádost u pozvánky se schválením. Mini aplikace neví, odkud ji kdo otevřel, a navigaci by
  musela dělat dvakrát.
- **Rozhodnutí se nesmí minout**, ani kdyby přišlo dřív, než volající začne čekat:
  `TdlChatRepository` update odebírá od startu do `MutableSharedFlow` s posledními osmi
  rozhodnutími a `awaitGuardDecision` hledá i mezi nimi. Zavře-li uživatel mini aplikaci bez
  rozhodnutí, update nepřijde a čekání skončí se scope volajícího (konverzace, ViewModel odkazů).
- **Dřív to skončilo obecným „Přidat se nepodařilo"**: `joinByInvite` z obou výsledků dělal
  výjimku s českou větou (navíc proti pravidlu o hláškách) a `joinChat` výsledek zahazoval, takže
  tlačítko „Přidat se" tvářilo jako úspěch, i když se nestalo nic.
- **Ověřené jen testy** (`ConversationLinksTest`, `ConversationChatActionsTest`), na zařízení
  NE. Testovací účet nezná skupinu se strážním botem. Vlastní by šla založit
  (`toggleSupergroupJoinByRequest` s `guardBotUserId`), jenže bot musí mít
  `userTypeBot.isGuard` (nastavuje se mimo TDLib, u BotFathera), práva správce se zváním
  a vstupovat musí DRUHÝ účet — vlastník do své skupiny vstupovat nemůže.
