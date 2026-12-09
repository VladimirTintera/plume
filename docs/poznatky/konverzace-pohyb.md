# Konverzace: pohyb v historii

Poznatky k jedné oblasti aplikace. Obecná pravidla projektu a rejstřík ostatních souborů jsou
v [CLAUDE.md](../../CLAUDE.md); poučení z opravy v téhle oblasti patří sem.

## Otevřený chat (`openChat` / `closeChat`)

Otevřená konverzace to hlásí TDLib (`ConversationRepository.openChat`, protějšek při odchodu).
Dokud se to nedělalo, vypadal každý chat jako zavřený — a notifikace k chatu, na který se
uživatel právě díval, na liště problikla, než ji stihlo zrušit hlášení přečtení.

- **U otevřeného chatu se notifikace ODKLÁDÁ, neruší.** V `add_new_message_notification` je
  `min_delay_ms = 1000`, když je klient online a chat otevřený. To je celý ten rozdíl: během té
  vteřiny dorazí `viewMessages` z konverzace a notifikace se zahodí dřív, než se ukáže.
  **Otevřený chat notifikace NEPOTLAČUJE** — kdyby potlačoval, byl by chat nechaný „otevřený"
  na pozadí tichou ztrátou zpráv.
- **Proto se při odchodu do pozadí nezavírá.** Odklad se váže na `online`, a ten aplikace
  v pozadí vypíná sama (`ConnectionController`), takže na notifikace to nemá vliv. Zavírat
  a otevírat chat při každém přepnutí do pozadí by byla složitost bez užitku.
- **Pár musí sedět, takže obě volání jdou z `appScope`, ne z `viewModelScope`.** Ten se při
  odchodu z chatu ruší, takže otevření by se nemuselo odeslat, zatímco zavření (v `onCleared`)
  ano — a TDLib si otevření počítá. Zavření navíc čeká na doběhnutí otevření (`join`), jinak by
  se pořadí mohlo obrátit a chat by zůstal otevřený napořád.
- **Zavření je PRVNÍ věc v `onCleared`.** Kus pod ním končí předčasným `return` (nemá-li se co
  uložit z konceptu); pod ním by se na zavření při odchodu z chatu bez rozepsané zprávy nedošlo.
- **Zavřít neotevřený chat nevadí.** `close_dialog` s nulovým počtem se jen vrátí, takže na
  vyměněném klientovi (po odhlášení se počty resetují) to nic nerozbije.
- **Je to víc než notifikace.** Otevřený chat si TDLib nechává načtený v paměti, zvedá prioritu
  stahování jeho souborů, kratčeji odkládá ukládání konceptu a u supergroup a kanálů podle toho
  řídí doručování updatů.
- **Na blikání kvůli druhému zařízení to nemá vliv** — tam zprávu přečte ten druhý klient a ten
  o naší obrazovce nic neví (viz „Notifikace → Poučení", běžící emulátor).

## Skok na první nepřečtenou

Otevření chatu s nepřečtenými dotáhne historii až k hranici, skočí na první nepřečtenou zprávu
a nad ni nakreslí předěl „Nepřečtené zprávy".

- **Hranice se zachytí JEDNOU při otevření** (`lastReadInboxMessageId` z `getChat`) a už se nemění.
  Kdyby se posouvala podle toho, co se právě označilo za přečtené, předěl by uživateli utíkal pod
  rukama — a je to jediné místo, podle kterého pozná, kde přestal.
- **První nepřečtená je nejstarší PŘÍCHOZÍ zpráva za hranicí, ne nejstarší zpráva za ní**
  (`firstUnreadId`, testy `UnreadBoundaryTest`). Hranice je poslední přečtená PŘÍCHOZÍ, takže
  vlastní odpověď napsaná po ní má vyšší id. Předěl i skok to dřív braly jako „nad hranicí =
  nepřečtené": předěl chtěl staršího souseda s id ≤ hranici, a když jím byla vlastní odpověď,
  **neukázal se vůbec**; skok mířil na vlastní zprávu. Běžný případ — odepsal jsem, druhý
  odpověděl —, takže předěl chyběl právě tam, kde se čte nejčastěji.
- **V chatu s testovacím botem nepřečtený stav vyrobit NEJDE, když má účet otevřený Notifikátor
  jinde** (telefon): zprávu od bota přečte to druhé zařízení, v logu je notifikace „odložené=true"
  a pak zmizí bez „Zobrazuji", a chat v seznamu odznak nemá. Předěl i efekt nepřečtené se proto
  ověřují sondou, která v chatu s botem nastaví `unreadBoundaryId` na id zvolené zprávy (podle
  textu) a zavolá `loadUntilUnread()`. Necommituje se.
- **`unreadCount` je potřeba vedle ukazatele.** Z `lastReadInboxMessageId` samotného se nepřečtené
  odvodit nedají: v chatu, kde poslední zprávu napsal uživatel, je ukazatel starší než ta zpráva,
  a přesto není co číst.
- **Nejdřív pár stránek od nejnovější dozadu** (`MAX_UNREAD_PAGES`). Obvyklý případ tím pokryje
  a seznam zůstane souvislý až k přítomnosti. **Kdo má nepřečtených stovky, dostane okno kolem
  hranice** (`loadAround(requireTarget = false)`, viz „Okno v historii") — hranice je poslední
  přečtená zpráva a mohla být smazaná, takže okno se bere i bez ní.
- **Na zámek stránkování se čeká, nepřeskakuje se.** Dotažení kvůli skoku běží souběžně s prvním
  načtením při otevření chatu; kdyby se volání při probíhajícím načítání vzdalo, spotřebovalo by
  všechny pokusy naprázdno a skok by se nekonal.
- **`scrollToItem` v obráceném seznamu posadí položku ke SPODNÍ hraně**, protože tam je jeho
  začátek. U skoku na nepřečtené je to naopak, než je potřeba, takže se ještě dorovnává o výšku
  viewportu — a ta se **měří**, protože výška bubliny se zprávu od zprávy liší.
- **Viditelná plocha začíná NAD spodním odsazením seznamu** (`scrollToAnchor`). Dole je pod ním
  vstupní pole; dokud se horní hrana brala z celé výšky viewportu, zajela první nepřečtená
  o výšku pole pod horní okraj obrazovky.
- **Index v `LazyColumn` není index v `state.messages`.** Před zprávami stojí sponzorované
  bloky a mezi nimi předěly. Blok se proto hledá v seznamu bloků (`containsMessage`), ne
  v seznamu zpráv.
- **Předěl nepřečtených je akcentní, ne šedý jako datum.** Je to jediná věc, kterou uživatel po
  otevření chatu opravdu hledá.

## Připnuté zprávy

Pod hlavičkou visí **jeden řádek s jednou připnutou zprávou** (`PinnedMessagesBar`), ať je jich
kolik chce. Na začátku nejnovější; ťuknutí na ni skočí (stejně jako citace, i se zvýrazněním
a dotažením historie) a pruh posune o jednu starší, za nejstarší zase nejnovější. Všechny jsou
za ikonou seznamu v sheetu (`PinnedMessagesSheet`), s odepínáním.

- **Všechny připnuté přes `searchChatMessages` s `SearchMessagesFilterPinned`**, ne přes
  `getChatPinnedMessage` — ten vrací jen nejnovější. Stránkuje se po stovce, strop pět stránek.
  Vyhledávání potřebuje zapnutou databázi zpráv (`useMessageDatabase = true`).
- **Jedna, ne tři.** Kanály připnuté příspěvky neodepínají, jen přidávají další, takže tři
  řádky (dřívější podoba) visely nad konverzací jako trvalý blok, a s rozbalením „všech" to byla
  půl obrazovky. Že jich je víc a kde v řadě stojíme, říká titulek („Připnutá zpráva 3 z 5").
- **„Poslední připnutá" = nejnovější ZPRÁVA, ne poslední připnutí.** Čas připnutí Telegram
  neposílá vůbec; pořadí je podle id zprávy a `getChatPinnedMessage` vrací taky tu s nejvyšším
  id. U kanálu, který připíná čerstvé příspěvky, je to totéž; připne-li někdo starou zprávu,
  zařadí se podle svého stáří.
- **Která se ukáže, ROZHODUJE SCROLL** (`pinnedForScroll`, testy `PinnedMessagesBarTest`): ta,
  kterou uživatel právě míjí — nejnovější z připnutých nad viditelnou částí. Pruh tím slouží
  i jako orientace v historii, místo aby napořád visel na nejnovější. Nedrží se k tomu žádný
  stav; odvozuje se z klíče nejvyšší viditelné položky (ten už existoval kvůli plovoucímu datu),
  takže nová připnutá zpráva výběr nerozhodí.
- **„Nejvyšší viditelná" = nejvyšší POD pruhem, ne pod hlavičkou** (`topVisibleKey` bere jen
  položky pod horním odsazením seznamu). Seznam pod pruhem a hlavičkou pokračuje a pro
  `LazyColumn` jsou i tam položky viditelné. Skok z pruhu posadí připnutou těsně pod pruh
  a předchozí připnutá zůstala schovaná nad ní — pruh pak přeskočil o jednu (3 → 1 místo
  3 → 2). Ověřeno na složeném Foldu se čtyřmi připnutými.
- **Porovnává se STRIKTNĚ** (`it.id < top`). Připnutá, na kterou se právě skočilo, stojí nahoře
  viewportu; kdyby se počítala jako „nad", ukazoval by ji pruh dál a ťuknutí by vedlo pořád na
  ni — procházení by se zaseklo. Nad nejstarší připnutou se ukazuje ona sama, výš už žádná není.
- **Skok z pruhu kotví NAHORU, ne na střed** (`jumpToMessage(anchor = ScrollAnchor.Top)`). Se
  středem se nad cílem odkryje kus historie a pruh přeskočí rovnou k nejstarší připnuté — z 19
  → 16 → 14 se prostřední krok ztratí. Citace a hledání na středu zůstávají: tam je naopak
  potřeba vidět, na co zpráva navazuje.
- **Ukázaná zpráva se drží podle id, ne indexu** (`pinnedIndex`, testy `PinnedMessagesBarTest`).
  Nová připnutá by jinak posunula index a pruh by přeskočil na jinou. Odepnutá ukázaná spadne
  na nejnovější.
- **Křížek v pruhu je jen u jediné připnuté.** U víc zpráv je vpravo seznam a odepíná se v něm —
  křížek vedle jedné z mnoha svádí k domněnce, že zavře celý pruh.
- **Sheet se po odepnutí nezavírá** (odepíná se často víc zpráv po sobě), po ťuknutí na řádek
  ano — napřed se schová, pak se skáče.
- **„Odepnout vše" je v hlavičce sheetu**, od dvou připnutých a jen s právem odepínat
  (`unpinAllChatMessages`, v tématu skupiny `unpinAllForumTopicMessages` — repository zná
  téma z konstrukce). **Na rozdíl od jedné zprávy se ptá předem**: „Vrátit" by muselo připnout
  každou zprávu zvlášť. Pruh zmizí hned, při selhání se seznam přečte znovu. Ověřeno na
  emulátoru (dvě připnuté zprávy bota v „Plume test moderace"): dialog „Odepnout 2 zprávy?",
  po potvrzení pruh pryč i po restartu aplikace. Téma skupiny ověřené NENÍ.
  - **Ve vlákně přímých zpráv kanálu** `unpinAllDirectMessagesChatTopicMessages` (jen vlákno);
    na zařízení neověřené (chybí druhý účet s přímými zprávami).
  - **V tématu Uložených zpráv pruh připnutých ani „Připnout / Odepnout" NENÍ**
    (`TdlConversationRepository.pinnedMessages` vrátí prázdno, `canPin = false`). Připnuté
    v Uložených patří celému chatu: TDLib hledání s tématem pošle serveru (`messages.search`
    se `saved_peer_id`, zdroj `SearchMessagesQuery`) a výsledek nefiltruje — a server téma
    u filtru připnutých ignoruje. Zpráva připnutá v Mých poznámkách proto vyskočila v pruhu
    tématu Notifikator a „Odepnout vše" z tématu by odepnulo všechno v Uložených. Oficiální
    Android klient to řeší stejně: v tématu Uložených (`ChatActivity`, `chatMode == MODE_SAVED`)
    pruh nekreslí (`updatePinnedMessageView` hned skončí) a připnout nedovolí (`allowPin = false`).
    Připnuté jsou vidět a spravují se v Uložených jako celku („Zobrazit jako zprávy").
    Ověřeno na emulátoru: připnutá zpráva v celých Uložených má pruh, v Mých poznámkách
    i v Notifikatoru pruh není a v „Další" chybí „Připnout".
- **Pruh je plovoucí pilulka z mléčného skla** (`CircleShape`, stín, `glassStyle`), ne karta se
  svislým proužkem vlevo. Proužek (dílek na zprávu) byl jazyk M2 a v aplikaci už jednou ustoupil
  ploše (citace, náhled odkazu); pilulka mluví stejně jako plovoucí lišty konverzace. Fotka,
  video a soubor s náhledem mají v řádku čtvereček (nejmenší varianta, ostrou kvůli 36 dp
  nestahovat).
- **Vlevo je špendlík v sedmistranné sušence** (`PinnedBadge`, `primaryContainer`), soustředný
  se zaoblením pilulky (odsazení = (výška − odznak) / 2). Při přechodu na jinou připnutou se
  sušenka pootočí o jednu vlnku pružinou s přeskokem, špendlík stojí — změna je vidět koutkem
  oka. Úhel je přímo `index × 360/7`, žádné počítadlo; po dosednutí má sušenka tentýž obrys.
  `Cookie7Sided` jinde nic neznamená (viz `ShapeMorphs`).
- **Únik jasu skla je 0,18 v tmavém a 0,25 ve světlém motivu** (`PILL_GLASS_LEAK`,
  `PILL_GLASS_LEAK_LIGHT`). Pruh nese text, takže víc nejde: popisek „Připnutá zpráva" by nad
  úplně bílou (tmavý motiv) nebo černou (světlý) plochou klesl pod 3,5 — kontrast počítá
  `GlassTest`, viz mléčné sklo v `docs/poznatky/konverzace-zobrazeni.md`. Barvy pod sklem se
  přitom zesilují, takže fotka nebo sytá bublina je pod ním vidět.
- **Sheet všech připnutých je blok zaoblených řádků** (`groupItemShape`, `groupRow`,
  spára 2 dp), jako kontakty a odkazy v profilu; řádek je `ListItem` s náhledem, textem a dnem.
  Dřív holé řádky na ploše sheetu — jiný vzhled pro tentýž „seznam věcí".
- **Právo odepínat se zjišťuje jednou** (`canBePinned` první připnuté zprávy). Je v chatu jedno
  pro všechny zprávy; dotaz na každou by byl zbytečný. Bez práva křížek není.
- **Odepnutá zpráva z pruhu zmizí hned**, potvrzení dorazí updatem. Při selhání se seznam přečte
  znovu, takže se zpráva vrátí.
- **Místo potvrzovacího dialogu „Vrátit" ve snackbaru.** Odepnutí je vratné; dialog před vratnou
  akcí jen zdržuje. Vrácení připíná bez upozornění členům — je to oprava omylu, ne oznámení.
  Událost se ve stavu nuluje hned při zobrazení, jinak by se snackbar po otočení ukázal znovu.
- **Na změnu se seznam ČTE ZNOVU**, neodvozuje se z updatu. `UpdateMessageIsPinned` nese jednu
  zprávu a „odepnout vše" jich pošle dávku; `conflate` z ní udělá jedno čtení. Totéž po smazání
  připnuté zprávy. Úprava připnuté zprávy se do pruhu propisuje z `editedMessages`.
- **Odběr stojí PŘED prvním čtením díky `holder.changes`**: `pinnedMessageChanges` pošle první
  signál, až je přihlášený, a na něj se čte poprvé. Dřív to tu tvrdilo `onStart { emit(Unit) }`
  a neplatilo to — viz „Odběr před prvním čtením" v `seznam-chatu.md`.
- **Pruh plave nad seznamem, není v `topBar`.** Seznam se odsazuje o jeho změřenou výšku (dole
  o padding `bottomBar`) — jinak by při odjezdu pruhu obsah na konci animace poskočil.
  O stejnou výšku se posouvá i plovoucí datum.
- **Při odjezdu se kreslí poslední zpráva**, ne prázdný pruh (`AnimatedVisibility` dobíhá
  s obsahem, ale stav je už prázdný).
- **Připnout / Odepnout je i v nabídce nad zprávou**, podle `canBePinned` z `getMessageProperties`.
  Která z nich se nabídne, se bere ze seznamu připnutých ve stavu — `ChatMessage` příznak
  `isPinned` nenese a update o připnutí by ho stejně musel přemapovat v celé historii.
- **Připnutí má dialog s jednou volbou**, která mění, koho se dotkne: ve skupině a kanálu
  „upozornit členy/odběratele" (`disableNotification`), v soukromém chatu „uvidí i protějšek"
  (`onlyForSelf`). Upozornění už nikdo nevezme zpátky, proto se ptá dřív. V Uložených zprávách
  volba nemá smysl a připíná se rovnou. Soukromý chat připíná bez upozornění — protějšek uvidí
  servisní zprávu, oznámení navíc by byl šum.
- **Odepnutí z nabídky jde stejnou cestou jako křížek v pruhu**, včetně „Vrátit".
- **Totéž platí pro čtení textu hlášky.** Efekt u `notice` vynuloval událost a TEPRVE POTOM
  četl text (`getString` je `suspend`) — restart efektu po vynulování to čtení zrušil a hláška
  se ukázala, jen když byl text náhodou už načtený. Všechno, co se má po vynulování ještě
  udělat, patří do `snackbarScope.launch`.
- **Past: jednorázová událost ve stavu a `LaunchedEffect` klíčovaný tou událostí.** Když efekt
  událost hned vynuluje, změní tím vlastní klíč, restartuje se a zruší i to, co právě spustil.
  Snackbar „Vrátit" se tak neukázal nikdy. Snackbar proto běží v `rememberCoroutineScope`,
  mimo tělo efektu.

## Skok na citaci a tlačítko dolů

Ťuknutí na citaci v bublině odroluje na citovanou zprávu a krátce ji zvýrazní. Tlačítko „dolů"
se ukáže i bez nových zpráv, jakmile je uživatel o kus výš.

- **Načtená zpráva = okamžitý skok, jinak okno kolem ní** (`loadAround`, viz „Okno v historii").
  Skočit jde libovolně hluboko — citace na zprávu starou roky i výsledek hledání.
- **Na citaci a mezi výsledky hledání se DOJÍŽDÍ** (`animateToAnchor`), skok na první
  nepřečtenou a návrat dolů zůstávají okamžité. Okamžitý skok neukázal, kterým směrem a jak
  daleko zpráva je.
  - **Jede se JEDNÍM pohybem s cílem opravovaným po každém snímku** (`chase` v
    `ConversationScrolling.kt`). Položka mimo obrazovku nemá změřenou polohu, takže se míří na
    odhad z průměrné výšky viditelných položek; jakmile se rozvrhne, na skutečnou polohu.
    Pružina (`AnimationState`, `sequentialAnimation = true`) si při změně cíle nese rychlost.
    Dřív se dojelo na odhad, zastavilo a dorovnalo druhou animací — a když cíl po odhadu pořád
    nebyl vidět, skočilo se (`scrollToAnchor`): seznam na půl cesty stál a pak cukl.
  - **Pružina BEZ odskoku** (`StiffnessLow`). S jemným bouncem `slowSpatialSpec` a nesenou
    rychlostí seznam přejel citovanou zprávu o ~600 px a vracel se (záznam po snímcích).
  - **Okraj seznamu jízdu ukončí**: `scrollBy` spotřebuje míň, než se chtělo (zpráva u začátku
    historie nemůže až na střed).
- **Ke vzdálené nebo nenačtené zprávě se PŘEJEDE** (`JumpTransition`): seznam odjede směrem
  k ní a zprůhlední, neviditelně se přesune (u nenačtené mezitím doběhne `loadAround`), nalezená
  zpráva se objeví rovnou na místě a zvýrazněná a sousedé k ní sjedou shora i zdola (vzdálenější
  z dál). Rolovat přes desítky zpráv (`MAX_ANIMATED_JUMP_ITEMS`, 40) by trvalo a skládalo by
  všechno mezi; do nenačtené historie dojet nejde vůbec.
- **Odjezd začíná HNED, ne až po načtení** (`ConversationState.pendingJump`). `jumpToMessage`
  ho ohlásí před `loadAround`, takže čekání na TDLib schová odjezd. Když se zpráva nenajde,
  `pendingJump` zmizí bez `scrollTarget` a seznam se vrátí (`restore`). Druhé volání `leave`
  nad rozjetým odjezdem jen pokračuje ze současné hodnoty — `Animatable` předchozí animaci přeruší.
- **Směr zná u nenačtené zprávy jen ViewModel** (`ScrollTarget.older`: menší id než nejstarší
  načtená). Po výměně okna je nový seznam dole a pozice by vždycky tvrdila „starší".
- **Sjíždění sousedů je modifikátor na kořeni KAŽDÉHO bloku** (`Modifier.gathered`, za
  `animateItem`). Obalit položku v `LazyColumn` dalším `Box`em nejde: `animateItem` musí být na
  kořeni položky, jinak jeho animace přestanou fungovat.
- **Dojíždí se jen ke zprávě, která v seznamu UŽ BYLA** (`ScrollTarget.animate`, rozhoduje
  `jumpToMessage`). Po výměně okna začíná nový seznam u spodní hrany okna, a tam se hned
  dotahují novější zprávy — ty se vkládají na začátek a posunou všechny indexy. Dojíždění
  z tohohle místa skončilo u úplně jiné zprávy a nalezená nebyla vidět.
- **Cíl se po dojetí hledá znovu podle id, ne podle indexu ze začátku jízdy** (`currentIndex`
  nad `rememberUpdatedState(items)`). Během jízdy se můžou dotáhnout stránky; `items`
  zachycené při spuštění efektu jsou v tu chvíli staré.
- **Zpráva, kterou okno neobsahuje, byla smazaná** — hláška „už není k dispozici" (u citace
  i u výsledku hledání vlastní věta). „Moc hluboko" už nenastane.

### Návrat po skoku na citaci

Tlačítko dolů po skoku na citaci vrátí napřed ke zprávě, ze které se skákalo, a teprve další
ťuknutí jede na konec (`ConversationState.returnPoints`, `JumpReturns.kt`, testy
`JumpReturnsTest`). Čtečka ho v tu chvíli ohlásí jako „Zpět ke zprávě".

- **Bod návratu vzniká jen u `MessageAction.JumpTo`** — citace v bublině, oznámení o připnutí,
  výsledky soutěže: tam je zdrojová zpráva, ke které se dá vracet. Pruh připnutých, hledání
  a „@" / „❤" body nepřidávají, uživatel tam neodešel „ze zprávy".
- **Skoky se řetězí** (citace v citované zprávě) a vrací se od posledního; zpráva, ze které se
  skáče znovu, se v zásobníku přesune nahoru. Strop 20.
- **Bod zmizí, když je zdrojová zpráva (nebo cokoli novějšího) zase VIDĚT** — uživatel k ní
  dojel sám, vracet ho by bylo proti směru čtení. „Vidět" = aspoň kus mimo odsazení seznamu,
  jako u metrik zobrazení: pod vstupním polem je položka pro `LazyColumn` viditelná, ale ne pro
  člověka. Na konci chatu (`jumpToLatest`) mizí všechny.
- **Odebírá se jen MIMO skok** (`scrollTarget` i `pendingJump` prázdné). V okamžiku ťuknutí na
  citaci je zdrojová zpráva vidět vždycky a během jízdy jí seznam projíždí — bod by zmizel dřív,
  než by se kamkoli jelo. Proto se bod přidává ve STEJNÉ změně stavu jako `scrollTarget`
  a `consumeScrollTarget` přichází až po doskočení (i po dojetí `animateToAnchor`).
- **Tlačítko je při bodu návratu vidět i u spodní hrany** — skok na blízkou citaci nemusí
  odjet o `SCROLL_DOWN_THRESHOLD_ITEMS` a cesta zpátky by jinak nebyla.
- **Ověřeno na emulátoru** v testovací skupině: citace → skok na GIF, tlačítko „Zpět ke
  zprávě", ťuknutí vrátí na odpověď se zvýrazněním a tlačítko zmizí; po druhém skoku a ručním
  odrolování k odpovědi se tlačítko přepne na „Na konec konverzace". Řetěz víc skoků a návrat
  k nenačtené zprávě (okno v historii) ověřené nejsou, jen testy zásobníku.

## Vlákno odpovědí

Nabídka nad zprávou → „Zobrazit vlákno" otevře sheet jen s řetězem odpovědí kolem zprávy:
nahoru až ke zprávě, kterou to začalo, a dolů ke všem, kdo na ni (nebo na odpověď na ni)
odpověděl, i s odbočkami (`ConversationReplyThread`, `ReplyThreadSheet`, testy
`ConversationReplyThreadTest`). Je to pro skupiny bez témat, kde se rozhovor dvou lidí rozpadne
mezi stovky zpráv; oficiální klient nic takového nemá.

- **Nahoru po citacích, dolů procházením historie.** Server odpovědi na zprávu neindexuje
  (`getMessageThread` umí jen komentáře a témata), takže se historie čte OD KOŘENE směrem
  k přítomnosti (`history` se záporným offsetem, jako `loadNewer`) a ke vláknu se připojí
  každá zpráva, jejíž citace míří na zprávu vlákna (`extendThread`). Kořen je nejstarší zpráva
  řetězu citací, takže odbočky z dřívějších zpráv řetězu se chytí taky.
- **Nejvýš 1000 zpráv za kolo** (`SCAN_BUDGET`), pak „Prohledáno do 5. února" a „Hledat dál".
  Kořen ze starého měsíce v živé skupině by jinak znamenal desítky tisíc zpráv a dotazů.
  Chyba načítání skončí stejně (snackbar a „Hledat dál" jako zkusit znovu).
- **Sheet se plní po každé stránce**: otevře se hned s výchozí zprávou, pak přibude řetěz nad
  ní a odpovědi pod ní. Na výchozí zprávu se seznam posune JEDNOU, až dorazí řetěz citací;
  odbočky přibyté nad ní ji neposunou, `LazyColumn` drží první viditelnou položku podle klíče.
- **„Zobrazit vlákno" se nabízí, jen když vlákno je** (`MessageMenu.inReplyThread`): zpráva sama
  odpovídá, nebo na ni odpovídá některá NAČTENÁ. Odpověď mimo načtené okno tím unikne; nabídka
  kvůli tomu historii neprochází (otevírá se při každém podržení). Kanál odpovědi nemá, takže
  se tam položka neukáže sama od sebe.
- **Citace na smazanou zprávu vlákno uzavře** a sheet to řekne větou nahoře
  (`ReplyThreadSheet.rootMissing`). Odpověď do jiného chatu `replyToMessageId` nemá (nese ji
  `externalReply`), takže se do vlákna nepočítá.
- **Z alba jen první fotka** (`threadRows`): ostatní odpovídají na totéž a v seznamu by byly jen
  opakované „[Fotka]". Pro připojování odpovědí se drží všechny, odpověď může mířit na kteroukoli.
- **Odbočka má nad textem „Odpovídá: jméno – začátek zprávy"**, když zpráva neodpovídá na tu
  těsně nad sebou; větve by se jinak v časovém pořadí nedaly rozeznat. Samotné jméno nestačilo
  (ověřeno na emulátoru): ve vlákně často píšou pořád titíž lidé. Odsazení podle hloubky vědomě ne —
  v časovém pořadí by skákalo sem a tam.
- **Ťuknutí skočí na zprávu s bodem návratu na výchozí zprávu** (`jumpToMessage(returnTo = …)`,
  viz „Návrat po skoku na citaci"), takže tlačítko dolů vrátí tam, odkud se vlákno otevřelo.
- **Vlákno se nepřepočítává podle živých zpráv**: odpověď, která přijde při otevřeném sheetu,
  se ukáže až po novém otevření.

## Nepřečtené zmínky, reakce a hlasy v anketě

Nad tlačítkem dolů jsou tlačítka „@" (nepřečtené zmínky a odpovědi), „❤" (nepřečtené reakce na
vlastní zprávy) a anketa (nové hlasy ve vlastní anketě, TDLib 15) s počtem v odznaku
(`UnreadMarkButton`); v seznamu chatů je u chatu odznak s ikonou vedle počtu nepřečtených
(`UnreadBadges`). Počty drží TDLib (`Chat.unreadMentionCount`, `unreadReactionCount`,
`unreadPollVoteCount`), doména `UnreadMarks`, testy `UnreadMarksTest`.

- **Ťuknutí skočí na NEJSTARŠÍ** (`searchChatMessages` s `SearchMessagesFilterUnreadMention`
  / `UnreadReaction`, `oldestOf`), jako skok na nepřečtené. Výsledky jsou od nejnovější, bere se
  nejmenší id ze stránky po stovce.
- **Cíl se hlásí jako zhlédnutý hned po skoku** (`markRead`), nečeká se na obrazovku. Jinak by
  další ťuknutí během pár set milisekund našlo tutéž zprávu a tlačítko by nevedlo dál.
- **Reakce jsou na VLASTNÍCH zprávách, a ty se dřív jako zhlédnuté nehlásily vůbec** — hlášení
  přečtení filtruje odchozí zprávy. Reakce by tak zůstaly nepřečtené napořád a „❤" by
  nezhaslo, ani když na zprávu uživatel doskočil. Vlastní zpráva se proto hlásí, když nese
  nepřečtené reakce (`ChatMessage.hasUnreadReactions` z `Message.unreadReactions`, živě přes
  `UpdateMessageUnreadReactions`; pravidlo `messagesToView`). Zhlédnutí je přečte — ověřeno.
  **Totéž hlasy v anketě** (`ChatMessage.hasUnreadPollVotes` z `containsUnreadPollVotes`, živě
  přes `UpdateMessageContainsUnreadPollVotes`); obě změny nese jeden tok `unreadMarkChanges`.
  Že je zhlédnutí přečte, ověřené NENÍ — je to předpoklad podle reakcí.
- **Počty chodí ŠESTI updaty**: `UpdateChatUnreadMentionCount`, `UpdateMessageMentionRead`,
  `UpdateChatUnreadReactionCount`, `UpdateMessageUnreadReactions`,
  `UpdateChatUnreadPollVoteCount` a `UpdateMessageContainsUnreadPollVotes` (updaty zpráv nesou
  i počet).
  Konverzace si na každý z nich přečte chat znovu (`getChat` je lokální), seznam chatů bere
  počet přímo z updatu.
- **Podržení nabídne „Označit vše jako přečtené"** (`readAllChatMentions` /
  `readAllChatReactions` / `readAllChatPollVotes`), jako u oficiálních klientů.
- **Ve vlákně komentářů tlačítka nejsou** — počty patří celé diskusní skupině a vedly by do
  zpráv mimo vlákno.
- **Odznak v seznamu počet nenese** — jde o to, ŽE zmínka je; kolik, řekne konverzace.
- **Ověřuje se botem**: `setMessageReaction` na vlastní zprávu v chatu s botem vyrobí nepřečtenou
  reakci (změna emoji je nová nepřečtená). Ověřeno na emulátoru: odznak v seznamu, tlačítko
  s počtem, skok se zvýrazněním a zhasnutí, podržení a „Označit vše". **Skutečná zmínka ověřená
  v testovací skupině s botem** (`text_mention` účtu): tlačítko „@" s počtem, skok na zmínku
  a zhasnutí. Aby tlačítko vůbec naskočilo, musí zmínka přijít MIMO obrazovku (odrolovat nahoru,
  pak ji poslat) — viditelná se přečte hned.
- **Reakce na zprávu, která už JE vidět, se musí přečíst taky** (`unreadMarkedIds` ve
  `snapshotFlow` hlášení přečtení, test `zpravySNeprectenouReakciNeboHlasem`). Hlášení chodí jen
  na ZMĚNU viditelných položek a příchod reakce je nezmění — tlačítko „❤" pak viselo nad zprávou,
  na kterou se uživatel díval, dokud nezaroloval nebo na něj neťukl. Ověřeno pokusem: před
  opravou tlačítko po 10 s pořád, po ní se neukáže vůbec.
- **Hlas v anketě bot nevyrobí** (Bot API hlasovat neumí) a vlastní účet ve vlastní anketě
  nepočítá. Tlačítko s anketou i odznak v seznamu se proto ověřily podstrčeným počtem pro chat
  s testovacím botem; ťuknutí prošlo hledáním s `SearchMessagesFilterUnreadPollVote` bez chyby
  (prázdný výsledek). **Skutečný nový hlas ověřený se dvěma účty** (12. 10. 2026, neanonymní
  anketa ve skupině, hlasuje druhý účet): odznak „Nové hlasy v anketě" v seznamu chatů,
  v konverzaci tlačítko „1 nový hlas v anketě", ťuknutí skočí na anketu a tlačítko zmizí;
  zhlédnutá anketa odznak zhasne. **Aby tlačítko naskočilo, nesmí být z ankety vidět ani
  zápatí** — pod pruhem nahoře (třeba „Pozvi do nové skupiny lidi") vykukující kousek se počítá
  za zhlédnutí a hlas se přečte hned. Nový hlas vyrobí i změna hlasu (zrušit a hlasovat znovu).
- **Ťuk podle souřadnic ze STARÉHO dumpu otevřel cizí chat** — seznam se mezi dumpem a ťuknutím
  přeskládal. Dump se dělá TĚSNĚ před ťuknutím a po něm se ověřuje název v hlavičce
  (`uiautomator dump`), než se na obrazovce cokoli dalšího udělá.

## Hledání v konverzaci

Lupa v hlavičce chatu přepne hlavičku na **vyhledávací pilulku** a místo vstupního pole ukáže
**plovoucí toolbar** „N z M" se šipkami (`InChatSearchTopBar`, `InChatSearchNavigator`). Stav je
`ConversationState.search` (`InChatSearch`, čistá data a přechody, testy `InChatSearchTest`);
`null` = zavřené.

- **Režimy hlavičky i spodní lišty se PROLÍNAJÍ** (chat ↔ hledání ↔ výběr; `ConversationHeaderSwitch`,
  `AnimatedConversationBottomBar`). Dřív se vyměnily v jednom snímku: pole zmizelo, zatímco
  klávesnice teprve jela, a po zavření hledání naskočilo. Spodní lišta si režim volí sama
  předčasnými návraty, proto se prolínají dvě její kopie, každá se stavem svého režimu
  (`state.copy(search = …, selection = …)`); odcházející dobíhá s posledním hledáním
  (`rememberLastNonNull`). Mimo přechod jde stav beze změny.

- **Že se hledá, musí být poznat TVAREM, ne textem.** Hlavička i spodek byly dřív v rolích, které
  na ploše stránky nejsou vidět: pole bylo `TextField` s průhledným kontejnerem i indikátorem,
  tedy k nerozeznání od nadpisu chatu (jediná změna oproti klidovému stavu byl zmizelý avatar),
  a navigátor byl pruh v `surfaceContainer`, což je v tmavém tématu rozdíl na hranici
  rozlišitelnosti — z celého pruhu byly vidět jen dvě šipky zavěšené v prázdnu. S prázdným
  dotazem tak na obrazovce nebyl JEDINÝ signál, že je aplikace v jiném režimu.
- **Pilulka je tentýž prvek jako hledání v seznamu chatů.** Jeden jazyk pro hledání v celé
  aplikaci; na rozloženém Foldu vypadá hlavička konverzace při hledání stejně jako hlavička
  seznamu vedle ní.
- **Pilulka nejde postavit na `TopAppBar`.** Ten titulek MĚŘÍ na celou šířku, ale UMÍSŤUJE ho
  16 dp od kraje, takže by pilulka o ten kus přetekla za pravý okraj. Hlavička hledání je proto
  vlastní řádek s ručními insety (`TopAppBarDefaults.windowInsets`) a výškou 64 dp — ta musí
  lícovat s hlavičkou konverzace, se kterou se střídá.
- **Pole v pilulce je `BasicTextField` s `DecorationBox`**, ze stejného důvodu jako vstupní pole
  konverzace: `TextField` si bere minimální výšku 56 dp a odsazení 16 dp napevno, takže by se
  vedle ikony do pilulky nevešel.
- **Výběr člena stojí VEDLE pilulky, ne v ní.** Je to akce nad hledáním, ne součást dotazu —
  a tři ikony uvnitř by na úzkém telefonu nenechaly místo na text.
- **Toolbar se bez kritérií neukazuje.** Prázdný dotaz nemá co počítat a šipky by byly jen
  zašedlé. Plovoucí prvek smí naskočit, protože nemá v layoutu pevné místo: výšku drží `Box`
  kolem něj, takže se seznam zpráv pod ním nepřeskládá.
- **Obsah plovoucí lišty se MUSÍ vystředit sám** (`Modifier.align(Alignment.CenterVertically)`).
  `HorizontalFloatingToolbar` centruje na výšku jen Row, do kterého skládá svůj vlastní
  `leadingContent` / `trailingContent`; ten NÁŠ obsah dostane vnořený `Row` BEZ
  `verticalAlignment`, tedy s výchozím `Alignment.Top`. Výšku lišty určí 48dp `IconButton`y
  a cokoli nižšího se přilepí k horní hraně — změřeno `uiautomator dump`: text „1 z 52" měl
  střed o 14 dp výš než šipky vedle něj a celá lišta působila rozházeně. U výběru zpráv to
  nebylo vidět, protože tam jsou všechny položky stejně vysoké `IconButton`y.
- **`animateContentSize` patří na POPISEK, ne na celou lištu.** Na toolbaru ho vlastní
  `clipToBounds` ořízne i o stín a s výchozím `Alignment.TopStart` se obsah po dobu animace
  lepí doleva — tedy mimo střed, kvůli kterému je lišta v centrovaném `Box`u. Na popisku
  s `alignment = Alignment.Center` se šířka mění od středu a lišta kolem něj jen povyroste.
  Minimální šířka popisku (`STATUS_MIN_WIDTH`) pak zabrání poskočení mezi indikátorem
  načítání a první pozicí.
- **Lišta je jeden kus pro hledání i výběr zpráv** (`ConversationFloatingBar`). Dvě kopie
  téhož `Box` + `AnimatedVisibility` + toolbaru se rozešly hned při prvním ladění odsazení,
  a rozdílná výška slotu by znamenala, že se spodek obrazovky mezi režimy hýbe.
- **Plocha konverzace při hledání USTOUPÍ, neposune se k bublinám** (`surfaceContainerLowest`).
  Výraznější tónování by šlo jen směrem k `surfaceContainerHigh` příchozí bubliny, tedy proti
  čitelnosti zpráv; takhle se rozdíl naopak o kousek zvětší a nálezy vyskočí. Je to proto vědomě
  jemné — silnější posun v tomhle směru role nenabízejí.
- **`searchChatMessages`, stránkované `nextFromMessageId`** (po 50). Další stránka se dotahuje,
  až k ní uživatel došipkuje — u „google" má dlouhý chat přes 1 600 výsledků.
- **Každý výsledek je skok přes `jumpToMessage`**, tedy i okno v historii (viz „Okno
  v historii"). Výsledek starý roky se tím otevře stejně rychle jako včerejší.
- **Šipka nahoru = starší**, protože tak výsledky leží v konverzaci nad sebou; pozice 1 je
  nejnovější. Tak to dělá i oficiální klient.
- **Počet je odhad serveru, ale nikdy menší než načtené** (`count`). Server u hledání vrací
  `totalCount` přibližně; `-1` = neví.
- **Dotaz s pauzou 300 ms a rušením předchozího** (`searchJob`). Stránka pro starý dotaz se
  zahodí (`withNextPage` porovná `resultsQuery`).
- **„Nic nenalezeno" jen k dotazu, na který server odpověděl** (`nothingFound` porovnává
  `resultsQuery` s oříznutým `query`) — během psaní dalšího znaku by jinak problikávalo.
- **Text drží pole samo** (`rememberSaveable`), ne stav ViewModelu: hodnota vrácená přes
  `StateFlow` o dispatch později by poskakovala kurzorem.
- **Zpět zavírá hledání** (`NavigationBackHandler` povolený jen s otevřeným hledáním), teprve
  další zpět odchází z chatu. Konverzace zůstane na posledním výsledku.
- **Ukázaný výsledek zůstává zvýrazněný** (barva a obíhající vlnitý okraj, viz „Vzhled
  konverzace") — po jednorázovém pulzu by se v konverzaci ztratil.
- **Ve skupině jde hledat podle člena** (ikona `person_search` v hlavičce hledání →
  `MemberPickerSheet`, `searchChatMembers` podle jména; `searchChatMessages` se `senderId`).
  Vybraný člen je čip před polem, ťuknutím se filtr zruší. S členem stačí prázdný dotaz —
  výsledkem jsou všechny jeho zprávy (`InChatSearch.hasCriteria`), text k tomu hledání zúží.
  V soukromém chatu a v kanálu se nenabízí: odesílatelé jsou dva, respektive jeden.
- **Výsledky patří dvojici dotaz + odesílatel** (`resultsQuery`, `resultsSenderId`): stránka
  i „nic nenalezeno" pro jinou dvojici se zahodí. Výběr člena hledá hned, bez pauzy — je to
  hotové rozhodnutí, ne psaní.
- **Členové jen podle jména, ne seznamem.** Server u velké skupiny vrátí jen část; anonymní
  správce (odesílatel = chat) filtrovat nejde, `searchMembers` bere jen uživatele.
- **Hledané slovo je v textu zvýrazněné u KAŽDÉ zprávy**, ne jen u ukázaného výsledku
  (`MessageText` → `RichText(highlights)`). Je vidět, proč se zpráva našla. Zvýrazňuje se dotaz,
  ke kterému patří výsledky (`resultsQuery`), ne rozepsaný text.
- **Dotaz jde do bublin přes `derivedStateOf`** (`ConversationItemScope.searchHighlight`). Čte
  se v kompozici textu; s celým stavem by každá změna konverzace překreslila text všech bublin.
- **Zvýraznění je obrácená bublina**: podklad v barvě textu, písmo v barvě bubliny. Funguje na
  odchozí, příchozí i zvýrazněné bublině bez jediné pevné barvy.
- **Podklad je zaoblená pilulka kreslená za textem** (`drawHighlightPills` z `TextLayoutResult`,
  po řádcích), ne `SpanStyle.background` — ten zaoblit nejde a hranaté obdélníky v zaoblených
  a zvlněných bublinách působily jako cizí prvek.
- **Slovo v zakrytém spoileru se nezvýrazní** (`visibleHighlights`, testy
  `SearchHighlightTest`) — zvýraznění by ho prozradilo.
- **`highlightRanges` / `foldDiacritics` jsou v `core/ui`** (`SearchHighlight.kt`), sdílí je
  hledání napříč chaty i konverzace. Obojí hledá bez ohledu na diakritiku jako TDLib.

### Seznam výsledků

Na liště „N z M" je vlevo tlačítko seznamu (`InChatSearchResultsSheet` v `InChatSearchResults.kt`):
sheet s řádky jako u hledání napříč chaty — odesílatel, čas, úryvek kolem hledaného slova se
zvýrazněním (`snippetOf`, `highlightRanges`). Ukázaný výsledek je vybraný a seznam se otevře
na něm. Šipkami se stovky výsledků projít nedaly.

- **Úryvek nese stránka hledání** (`ChatSearchPage.hits`, `ChatSearchHit`: `previewText` jako
  náhled v seznamu chatů, čas, jméno odesílatele jen ve skupině). Výsledky dřív byly jen id
  a dočítat zprávu po zprávě by u stovek výsledků znamenalo stovky dotazů. `InChatSearch.hits`
  je mapa podle id, stránky se do ní slévají (`withNextPage`).
- **Ťuknutí = skok jako šipkami** (`searchGoTo` → `jumpToMessage(fromSearch = true)`), sheet se
  zavře a pozice na liště odpovídá („3 z 6").
- **Seznam stránkuje sám, bez posunu** (`loadMoreResults`): pět řádků před koncem načtených se
  dotáhne další stránka a ukázaný výsledek zůstane. Šipka nahoru na konci načtených naopak
  stránku dotáhne A posune se (`loadNextPage(moveToNext)`).
- **Odesílatel**: ve skupině jméno, u vlastní zprávy „Vy", jinak název chatu (soukromý chat,
  kanál) — `partnerName` z hlavičky.
- **Po výběru se klávesnice NEvrátí** (`clearFocus` + `hide`). Zavřený sheet vrátil fokus do
  pole hledání a vyjela klávesnice přes půl konverzace i se zprávou, na kterou se skočilo
  (viděno na emulátoru).
- Ověřeno na emulátoru (Fold) v Notifikátoru: „test" → 6 výsledků, ťuknutí na třetí → „3 z 6"
  a zvýrazněná zpráva. Skupina (jména odesílatelů) a dlouhé stránkování ověřené nejsou.

## Skok na datum

V hledání v konverzaci je vedle výběru člena ikona kalendáře (`InChatSearchTopBar`,
`JumpToDateDialog`): vybraný den → první zpráva od jeho začátku (`firstMessageFrom`) → skok
jako na citaci (`jumpToMessage`, okno v historii), hledání se zavře.

- **`getChatMessageByDate` vrací POSLEDNÍ zprávu NEJPOZDĚJI v daný okamžik, ne první po něm.**
  Cíl je proto zpráva za ní: poslední zpráva před půlnocí vybraného dne + `getChatHistory`
  o kus novější, nejstarší z novějších (`firstMessageAfter`, testy `JumpToDateTest`).
- **TDLib napřed vrací, co má lokálně.** S oknem jedné novější přišla u kanálu se starou
  historií zpráva samotná a jedna STARŠÍ — novější vůbec, takže skok tiše skončil jako „nic
  tam není". Okno je proto pět novějších a dotaz se zopakuje až třikrát (na emulátoru stačil
  první).
- **Den starší než chat** (404 od `getChatMessageByDate`): historie od nejmenšího id serveru
  (`1 << 20`) směrem k novějším dá nejstarší zprávu. **Den novější než poslední zpráva**: nic
  novějšího není → hláška „Od toho dne v chatu nic není", hledání zůstane otevřené.
- **Den je MÍSTNÍ**: kalendář počítá v milisekundách UTC, den se z něj přečte přes UTC a pak se
  vezme jeho místní půlnoc. Budoucí dny vybrat nejde.
- **Celý chat, téma Uložených zpráv a vlákno přímých zpráv kanálu** (`canJumpToDate`). Ta dvě
  mají vlastní „zprávu podle data" (`getSavedMessagesTopicMessageByDate`,
  `getDirectMessagesChatTopicMessageByDate`) a novější zprávy se berou z historie tématu
  (`history` repository), ne celého chatu. Ve vlákně komentářů a v tématu skupiny by
  `getChatMessageByDate` trefil zprávu mimo ně, tam se kalendář nenabízí. Ověřeno na emulátoru
  v Mých poznámkách: 1. 1. 2025 → první poznámka od toho dne (17. ledna 2025, nad ní prosinec
  2024). Vlákno přímých zpráv ověřené není.
- **Kde cíl skončí**: s kotvou nahoře stojí po výměně okna zhruba v půlce obrazovky s předělem
  dne a nad ním je poslední zpráva před vybraným dnem — je vidět, kde den začíná. Ověřeno na
  emulátoru v kanálu se starou historií: 1. 1. 2021 → příspěvek ze 17. února 2021 (nic mezi
  nimi), 1. 6. 2021 → 30. července 2021; v čerstvé skupině 1. 10. → „Skupina vytvořena".
- `ConversationScreen` dostal jen jeden argument (`onJumpToDate`) — je na hraně počtu registrů
  (viz CLAUDE.md), dialog i jeho stav žijí v `InChatSearchTopBar`.

### Kalendář z předělu dne a plovoucího data

Ťuknutí na předěl dne nebo na plovoucí datum otevře tentýž kalendář — rovnou na tom dni, ne na
dnešku: kdo z data skáče, chce většinou kousek vedle (`ConversationItemScope.datePicker`,
dialog kreslí `ConversationContent`, výchozí den `datePickerStart`, testy `DatePickerStartTest`).
Dřív vedl kalendář jen přes hledání a předěl, na který se člověk dívá, nic nedělal.

- **Kde skok na datum nejde, nic není ťukatelné** (`canJumpToDate`: vlákno komentářů, téma skupiny).
- **Ťukatelný je jen nápis**, ne celá šířka řádku (`CenteredNote` s `onClick`): vlnka přes celou
  konverzaci by vypadala jako ťuknutí na zprávu.
- **Plovoucí datum po zastavení rolování ještě 1,5 s zůstane** (`FLOATING_DAY_LINGER_MS`). Ťuknutí
  samo rolování zastaví — s odchodem hned po něm se na datum trefit nedalo.
- **Dvojice popisek + začátek dne** (`FloatingDay`) místo samotného textu, aby `ConversationScreen`
  nepřibral parametr (registry, viz CLAUDE.md).
- **Stav dialogu drží `ScreenItemScope`**, ne `ConversationState`: je to jedno ťuknutí a otočení
  obrazovky ho smí zavřít.
- **Ověřeno na emulátoru** v testovací skupině: „Dnes · 07:12" → kalendář na 27. 10., výběr
  23. 10. → skok na „Pátek · 11:16"; plovoucí „Pátek" ťuknuté hned po rolování → kalendář na
  23. 10. Vlákno komentářů (nic ťukatelného) ověřené není.

### Kalendář zpráv z nabídky

Položka **Přejít na datum** v ⋮ konverzace (`ConversationMenu`, jen kde `canJumpToDate`) otevře
„Kalendář zpráv" (`ChatCalendarRoute`, `ChatCalendarPane`): měsíce od nejnovějšího, u dne počet zpráv a kruh
tím sytější, čím víc zpráv proti nejrušnějšímu dni měsíce (`heatLevel`). Ťuknutí na den skočí
jako z výběru data (`jumpToDate`), u druhu obsahu přímo na jeho první zprávu toho dne. Ikona
v hlavičce otevře klasický `JumpToDateDialog` na vzdálené datum. Stav drží
`ConversationCalendar` ve vlastním `ChatCalendarViewModel` — kalendář je samostatná položka
navigace, viz „Kalendář je třetí panel, ne sheet".
Logika `core/telegram/ChatCalendar.kt`, testy `ChatCalendarTest`, `ConversationCalendarTest`.

- **Počty VŠECH zpráv po dnech TDLib nevydá.** `getChatMessageCalendar` umí jen druh obsahu;
  filtr prázdný odmítne („The filter is not supported", ověřeno ve `libtdjsonjava`). Druhy
  (Média, Soubory, Odkazy, Hlasovky, Hudba) proto jdou ze serveru přesně a celé, všechny zprávy
  ne.
- **Odhad z čísel zpráv je slepá ulička.** V supergroupě a kanálu roste číslo zprávy po jedné
  v chatu, takže rozdíl čísel na hranicích dnů (`getChatMessageByDate`) je počet zpráv. Na
  emulátoru ale (1) měsíc kanálu, který TDLib neměl lokálně, trval pokaždé ~28 s — z 32 dotazů
  jeden visel půl minuty, i postupně a i po pauze, ostatní za ~60 ms; a (2) kde TDLib zná jen kus
  historie, vrátil `getChatMessageByDate` pro rok 2026 zprávu číslo 1 z roku 2016 (Telegram Beta
  Blog) — kalendář by tiše ukazoval nuly. V soukromém chatu a malé skupině jsou čísla navíc
  společná pro celý účet.
- **Všechny zprávy se proto počítají z lokální databáze TDLib** (`messageCountsByDay`,
  `getChatHistory(onlyLocal = true)` po stránkách, jen id a čas). TDLib ukládá každou načtenou
  zprávu sám — vlastní zrcadlo by neslo totéž. Počet je PŘESNÝ, jen sahá tam, kam uživatel kdy
  dočetl: nejstarší spočtený den má „+", starší dny jsou tlumenější než prázdné (o nich se neví)
  a pod posledním měsícem je „Starší zprávy zatím v zařízení nejsou" s tlačítkem **Načíst
  starší** (1 000 zpráv ze serveru, na kanálu ~4 s). Až server nic staršího nemá, „Začátek chatu".
  Lokální průchod jde po úsecích 2 000 zpráv (kalendář se plní hned), strop 30 000.
- **Lokální konec není začátek chatu** — ten pozná až prázdná stránka ze serveru (zkouší se
  dvakrát, TDLib smí vrátit méně, než se chtělo).
- **Navazující úsek začíná zprávou, na které skončil předchozí** (`offset = 0`); proto se předem
  vloží mezi viděné, jinak by se počítala dvakrát.
- **Osa jde až k první zprávě chatu**, ne jen po souvislý úsek (`firstMonth`: `firstMessageFrom`
  od 1. 8. 2013 a čas té zprávy). Kdo skočil na staré datum, chce se tam v kalendáři dostat;
  **neznámé dny jdou ťuknout** — skok na datum se ptá serveru, takže funguje i bez počtů.
  „Načíst starší" visí pod měsícem, kde souvislý úsek končí, ne na konci osy.
- **Ostrůvky: po skoku na staré datum je okno zpráv v databázi, ale lokální průchod k němu
  nedojde.** `getChatHistory(onlyLocal = true)` vydá jen SOUVISLÝ úsek — od zprávy těsně nad
  dírou vrátí nic, i když starší zprávy v databázi jsou (ověřeno: okno kolem 10. 1. v kanálu
  Google, průchod od nejnovější skončil 7. 2.). Do ostrůvku se vstupuje **nejnovější zprávou,
  kterou konverzace drží načtenou** (`openCalendar` → kotva), od ní se počítá ke starším; kotvy
  se pamatují po dobu obrazovky. Dny mezi krajními dny ostrůvku jsou přesné, krajní mají „+".
- **Vstup přes „poslední zprávu do konce měsíce" (`getChatMessageByDate`) nefunguje** — zkoušeno
  a zahozeno: TDLib si tu zprávu stáhl ze serveru (31. 1.) a z ní žádná lokální historie nevede,
  takže každý měsíc dostal falešný ostrůvek „1+" a k oknu kolem 10. 1. se nedošlo. Navíc stál
  dotaz na server za každý ukázaný měsíc.
- **Ostrůvek může ležet ve STEJNÉM měsíci, kde souvislý úsek končí** (úsek do 25. 9., skok na
  4. 9.). Měsíc úseku kreslil dny před jeho koncem jako neznámé bez ohledu na ostrůvky, takže
  spočtený ostrůvek nebyl vidět a vypadalo to, že se kalendář nedopočítal — v kanálu Google to
  prošlo jen proto, že ostrůvek padl do jiného měsíce. `coveredDayStatus` proto dny před koncem
  úseku bere z ostrůvků a součet měsíce je zahrne.
- **Lokální průchod kalendáře rozbudí přednačítání TDLib: u každé díry se stáhne 50 starších
  zpráv.** `getChatHistory(onlyLocal = true)` sám na server nesáhne, ale když dojde ke konci
  souvislého úseku, TDLib na pozadí dočte dalších 50 starších zpráv. Změřeno v kanálu Google:
  opakované otevření kalendáře bez jediného načtení v konverzaci posunulo souvislý úsek pokaždé
  o přesně 50 zpráv (3 525 → 3 575 → 3 625…), ostrůvek rostl dolů o zhruba stejný kus. Proto při
  rolování v konverzaci roste i konec měsíce na druhé straně: každý přepočet panelu přidá 50 pod
  každou dírou. Počty to nekazí, ale každý průchod je dotaz na server — panel proto po otevření
  nepočítá znovu okno, které konverzace měla už při otevření (stav ho pošle hned a byl to
  druhý průchod do půl vteřiny). Ostrůvek je navíc větší než okno konverzace (148 zpráv proti 80):
  TDLib si ze serveru bere celou stránku, i když vrátí méně.
- **Ostrůvek, do kterého „Načíst starší" dorostlo, se zahodí** (`newestMessageId` < nejstarší id
  úseku), jinak by se jeho zprávy sečetly dvakrát.
- **Seznam měsíců jde až pod navigační lištu, spodní inset je v odsazení obsahu**
  (`monthListPadding`, `safeDrawing` zdola — i klávesnice u hledání). Dřív měl každý seznam
  `navigationBarsPadding()` na modifikátoru: končil nad lištou, pod ním zůstal prázdný pruh plochy
  a stránka vypadala o lištu useknutá. Stejně to dělá profil. Tlačítko „Dnes" se o inset odsadí
  samo. Ověřeno na emulátoru Fold (složený, navigace gesty) v chatu Notifikátor: měsíce projíždějí
  pod lištou, „Začátek chatu" se nad ni doroluje; roční přehled a „Dnes" nad klávesnicí naživo
  neověřené.
- **Seznam měsíců má pevnou výšku** (`weight(1f)` pod čipy), ne podle obsahu. Měsíce přibývají
  postupně a čip druhu s pár měsíci nebo čekání na stránku obsah zkrátí — v sheetu, kde kalendář
  dřív byl, pak poskakoval pod prstem. Pager (měsíc na stránku) by to vyřešil taky, ale vzal by přehled, kdy se psalo
  víc a kdy míň, a přesun o rok by byl dvanáct tahů; paměť by neušetřil (drží se jen počty
  po dnech, mřížky skládá `LazyColumn` jen viditelné).
- **Podržení dne nabídne Přejít / Shrnout den / Vymazat historii za den…** (`dayMenu`,
  `DayActions`; podržení přes `contextClickable`, pro čtečku vlastní akce „Další akce"). U dne
  se zprávami i u NEZNÁMÉHO (šedého): shrnutí si den stáhne ze serveru a mazání jde podle data,
  takže obojí funguje i bez zpráv v zařízení. Napřed byla nabídka jen u dnů se zprávami
  („u neznámého není co shrnout") — omyl, šedý den neznamená prázdný. Nabídku nemá jen den,
  o kterém se VÍ, že je prázdný. Kalendář zůstane otevřený, sheet shrnutí i mazání vyjede nad něj.
  - **Shrnutý šedý den se v kalendáři dopočítá** (`messagesOfDay` → `refresh`): TDLib o
    stažených zprávách nedá vědět, takže by den zůstal šedý. Kotvou ostrůvku je první zpráva
    DALŠÍHO dne — krajní den ostrůvku má „+", a mít ho má sousední den, ne ten přečtený celý.
  - **U čipu Média a Hledat vede šedý den (za načtenými stránkami) na datum**, ne na první
    nalezenou zprávu, kterou ještě nezná — ťuknutí i „Přejít" by jinak nedělaly nic.
  - **Shrnutí dne** jde přes `ChatSummaryViewModel` a sheet jako „Shrnout" z ⋮ (vlastní instance
    kalendáře, klíč `calendar-summary-<chat>`); zprávy dne čte `ConversationCalendar.messagesOfDay` —
    od první zprávy dalšího dne (`firstMessageFrom`) historií ke starším, bez servisních, nejvýš
    500. Čte se přes server, takže i den, který kalendář zná jen zčásti, se shrne celý. Nadpis
    „Shrnutí dne 27. října" (`SummarySource.day`), ne „posledních N zpráv".
  - **Vymazání za den** otevře tentýž `ClearHistorySheet` jako ⋮, předvyplněný na „Vybrané dny"
    s tím dnem (`initialDay`). Kde po dnech mazat nejde (`ClearHistoryRights.byDate`), položka
    v nabídce není. Pravidlo, co jde vyprázdnit, je jedno pro ⋮ i kalendář
    (`ConversationState.clearHistoryRights`).
- **Kalendář se plní plynule, neprobliká.** Kalendář se počítá po úsecích a panel se
  přepočítává při každém novém okně konverzace, takže se dny, součty i měsíce mění pod rukama.
  Barva dne a čísla se prolínají (`animateColorAsState`; kontrast popředí se rozhoduje z CÍLOVÉ
  barvy, prolíná se výsledek), počet pod číslem dne vyjede a další změny přetočí
  (`RollingNumber` — formát je obyčejná funkce, šablony „1,2k" a „+" se proto berou z prostředků
  se značkami místo čísel, `rememberCellCountFormat`), součet měsíce se přetočí uvnitř věty
  z `plurals` (`MonthTotalLabel`, `NUMBER_MARK` jako „N nových zpráv"). Měsíce mají
  `animateItem` a `animateContentSize`, souhrn měsíce a patička „Načíst starší" se prolnou,
  pole hledání vyjede. Tečky ročního přehledu se prolínají taky.
  - **Přepnutí čipu nebo ročního přehledu jen prolne NOVÝ obsah** (`FadeInOnChange`), starý
    zmizí hned. Při prolnutí obou by dva seznamy sdílely jeden `LazyListState` (patří k filtru)
    a odcházející obsah by se kreslil z NOVÉHO stavu (u druhu už bez dnů ze serveru). Klíčem je
    čip, druh, roční přehled a „první data dorazila" — ne hledaný výraz ani další stránka.
  - Ověřeno na emulátoru zpomalenými animacemi (`animator_duration_scale 10`) a sérií snímků:
    mezistavy sytosti dnů, vyjíždějící „68+", přetáčení součtu „2 001+" → „3 975+".
- **Neznámý den má přerušovaný kroužek, prázdný jen tlumené číslo** (`drawUnknownOutline`,
  `outlineVariant`). Dřív se lišily jen sytostí čísla (0,3 proti 0,6) a rozeznat nešly, přestože
  znamenají opak: o prázdném dni se ví, že nic nemá, neznámý v zařízení není — a jde na něj
  ťuknout (skok na datum) i ho podržet. Neznámý má proto číslo plně čitelné, prázdný tlumené.
- **Legenda pod čipy je klíč, ne věty** (`CalendarLegend`, `FlowRow`): kroužek „Zatím není
  v zařízení", „+" „Spočteno zčásti" (obojí jen u všech zpráv) a „Podržením dne další akce" (jen
  když nabídka něco nabízí). Dvě věty na tři řádky zůstávaly nad kalendářem napořád; klíč se
  vejde na řádek, v úzkém panelu na dva. Bez legendy se na „+" a podržení dalo přijít jen náhodou.
- **Pod hlavičkou je předěl, jen když je seznam odrolovaný** (`canScrollBackward`, prolnutí).
  Seznam zajížděl pod legendu bez předělu a text na jeho hraně vypadal useknutý přes ni. Roční
  přehled má vlastní `LazyListState` (`yearListState`), aby předěl věděl i o něm.
- **Čip Média kreslí den jako kruh s první fotkou** (jako `MediaCalendarSheet` v profilu, spoiler
  bez náhledu) a přes ni den a počet bíle; ztmavení 0,4 místo 0,3 z profilu — dva řádky na
  pestrých obálkách byly hůř čitelné.
- **Hledání a člen jsou jeden filtr** (`CalendarFilter.Search`: výraz, člen skupiny, nebo obojí).
  `searchChatMessages` umí výraz i odesílatele a s odesílatelem i prázdný výraz („všechny jeho
  zprávy"), takže je to přesné za celou historii, ne jen z databáze. Výsledky jsou zprávy, ne
  dny — po dnech je sčítá kalendář; den, který přijde na dvou stránkách, se sečte a vede na
  STARŠÍ zprávu (`mergeServerDays`). Druhy obsahu a hledání sdílejí stav „dny ze serveru"
  (`ServerDays`) i vykreslení (`ServerMonths`). Člen jen ve skupině; výběr člena je tentýž sheet
  jako v hledání v konverzaci (`MemberPickerSheet`), ale se stavem v kalendáři.
- **Opakované ťuknutí na čip Hledat nic nemaže** — přepnutí z hledání na hledání se ignoruje,
  jinak by znovu ťuknutý čip zahodil výraz i člena.
- **Souhrn nad měsícem** (`monthStats`): nejrušnější den (při shodě dřívější), průměr za den
  a nejdelší série dnů se zprávami (od dvou dnů). **Jen u měsíce spočteného celého** — u měsíce
  s „+" (souvislý úsek do něj sahá jen zčásti) i u nejstaršího načteného měsíce ze serveru, dokud
  nepřijde další stránka, by „nejrušnější den" lhal. Běžný měsíc se průměruje jen po dnešek.
- **Dnes** je v hlavičce, jen když je seznam odrolovaný; stav seznamu je jeden na filtr
  (`remember(filter)`), takže nový výraz nebo druh začíná nahoře.
- **Roční přehled** (přepínač v hlavičce, `YearOverview`): roky od nejnovějšího, v každém
  dvanáct malých měsíců s tečkou za den. Sytost je proti nejrušnějšímu dni ROKU, ne měsíce —
  v přehledu jde o srovnání měsíců. Stav dne bere z téže osy jako měsíce (`allAxis`,
  `serverAxis`), takže neznámé dny jsou i tady neznámé. Ťuknutí na měsíc přepne zpět na měsíce
  a posune na něj (`ScrollToTarget`; u druhu na nejbližší starší měsíc, který něco má).
- **Kalendář je třetí panel, ne sheet** (`ChatCalendarRoute`, i v archivu
  se scénou archivu; `Panes.extra()`, `ChatCalendarPaneHost`). Chová se jako profil: na telefonu
  stránka přes celou obrazovku nad konverzací (šipka zpět, predictive back), na Large třetí panel
  vedle seznamu a konverzace, na rozloženém Foldu konverzace a kalendář (seznam se schová), sdílí
  s profilem šířku i místo — otevřený kalendář profil zavře a naopak (`toggleCalendar`, druhé
  ťuknutí na „Přejít na datum" panel zavře). Ťuknutí na den konverzaci vedle posune a panel
  zůstane: kvůli tomu panel je; stojí-li sám, skok ho zavře. Celý chat, téma Uložených zpráv
  a vlákno přímých zpráv; vlákno komentářů a téma skupiny kalendář nemají (`canJumpToDate`).
  - **Dřív byl na telefonu (a v archivu i na široké ploše) sheet.** Dvě cesty ke stejnému obsahu
    se rozcházely: kanál z archivu na desktopu dostal sheet místo panelu, jen protože archiv
    neměl vlastní trasu. Sheet přes celou výšku s čipy, ročním přehledem a hledáním byl stejně
    stránka; jako trasa má predictive back a jeden kód pro telefon i plochu. Obětí je výchozí
    měsíc: sheet se otevíral na dni, který byl v konverzaci zrovna vidět, trasa na měsíci
    nejnovější načtené zprávy (`anchor`) — po skoku do historie je to totéž okno.
  - **Podklad je plocha karty (`surface`), jako u profilu**, ne barva sheetu. Napřed měl
    panel `BottomSheetDefaults.ContainerColor` (`surfaceContainerLow`), aby sytost dnů seděla se
    sheetem — jenže konverzace s třetím panelem je JEDNA karta (`PaneCard`) a kalendář v ní byl
    o tón tmavší než profil i konverzace vedle. Dny se míchají s touž plochou (`calendarBase`).
    Ověřeno na desktopu (světlý motiv).
  - **Konverzaci řídí přes `ConversationJumpRequests`**, ne přímo — panel je jiná položka
    navigace s vlastním úložištěm ViewModelů a na ViewModel konverzace nedosáhne. Kanál umí
    zprávu i den (`JumpTarget`); vyzvednutý požadavek se vynuluje, takže totéž ťuknutí podruhé
    je nová hodnota, kterou `StateFlow` nespolkne.
  - **Vlastní `ChatCalendarViewModel`** (nad `ConversationCalendar`) si o chatu
    řekne sám (`chatInfo`: název, práva mazat po dnech, skupina). Shrnutí dne a vymazání historie
    obslouží panel sám, i s hláškou o výsledku — sheety v konverzaci patří jiné položce.
  - **Jestli panel stojí vedle konverzace, říká `LocalPanesSideBySide`**, ne `wide`
    z poskytovatele vstupů — ten se po složení a rozložení Foldu nepřestavěl (viděno na
    emulátoru, když se podle něj ještě volilo mezi sheetem a panelem). Podle něj se skok panel
    zavře, hlavička má šipku zpět místo ✕ a insety bere panel z obou stran, ne jen zprava.
  - **Panel, který po složení zůstane sám, se po skoku zavře** — konverzace pod ním by jinak
    nebyla vidět. Jednou se skok po složení neprojevil (konverzace zůstala na „Včera"), dvakrát
    potom prošel (s logem: požadavek dorazil, skok i posun seznamu proběhly); příčinu prvního
    pokusu jsem nenašel.
  - **Panel se dopočítá z oken, která si konverzace vedle stáhne** (`LoadedHistory`).
    **TDLib uložení stažených zpráv neohlásí** — historie stažená skokem nebo rolováním jde
    do databáze bez updatu (updaty jsou jen na změny v chatu: nová zpráva, smazání, úprava),
    takže panel, který po ťuknutí na den zůstává otevřený, o nových dnech nevěděl (den, na
    který se skočilo, zůstal šedý). Ví o nich konverzace: hlásí nejnovější a nejstarší zprávu
    načteného okna, panel po 600 ms klidu přepočítá (`refresh`) s nejnovější jako kotvou.
    Přepočet běží BOKEM a výsledek se vymění naráz — kalendář nespadne do „počítám" a nepřeroluje;
    při prvním počítání a „Načíst starší" se neruší, kotva jen zůstane zapsaná.
  - **Úsek, který dosáhne první zprávy chatu, je u začátku** (`firstMessageId` z dotazu na osu),
    i když konec ohlásila lokální databáze, ne server. Jinak nejstarší den kanálu nesl „50+"
    a pod ním „Načíst starší", přestože víc zpráv není.
  - **„Dnes" je plovoucí tlačítko dole nad seznamem**, ne v hlavičce: v úzkém panelu se tam
    nevešel, nadpis se zalomil a hlavička poskočila, kdykoli se tlačítko ukázalo.
    **Seznamy měsíců mají dole místo na celé tlačítko** (`TODAY_BUTTON_CLEARANCE`): tlačítko je
    vidět právě v odrolovaném seznamu, tedy i na jeho konci, a se spodním odsazením 16 dp
    zakrylo „Začátek chatu" (viděno na desktopu).
  - **Jiný chat otevřený vedle** přepne panel na kalendář nového (`followProfile` s
    `calendarRoute`), téma skupiny a vlákno ho zavřou, jako profil u obrazovek bez profilu.
- **Měsíc nejvýš na šířku `ContentWidth.Form`**: na rozloženém Foldu natáhl sheet (640 dp) dny do
  kruhů přes 90 dp a měsíc se nevešel na obrazovku.
- **Ověřeno na emulátoru** (Fold, rozložený): Notifikátor (7 zpráv 27. 10.), testovací skupina,
  kanál Google — v zařízení jen 20. 2. (150+), po „Načíst starší" 15.–20. 2. po ~200 zprávách,
  ťuknutí na 17. 2. skočilo na „17. února · 00:01"; čip Odkazy ze serveru 10.–20. 2. a leden.
  Ostrůvky: v kalendáři ťuknutí na neznámý 10. 1. → skok na „10. ledna · 00:32", znovu otevřený
  kalendář stál rovnou na lednu s 9. 1. (104+) a 10. 1. (44+), zbytek ledna šedý.
  Podržení dne: v Notifikátoru 27. 10. → nabídka se třemi položkami; „Vymazat historii za
  den…" otevřelo sheet na „Vybrané dny — 27. října" (zavřeno bez mazání); „Shrnout den" →
  „Shrnutí dne 27. října" (Gemma 4 E2B, 7,4 s). Náhledy fotek u čipu Média na kanálu
  s obálkami. Další kroky: „Mafia" v kanálu Short Drama → 27 výsledků v říjnu, nejvíc 17. 10.;
  člen Notifikátor ve skupině „Plume test triaze" → 5 zpráv 18. 10.; souhrn u čipu Média
  (říjen 278 zpráv, 9,9 denně, 27 dní v řadě — sedí s mřížkou); roční přehled → ťuknutí na
  září přepnulo na měsíce se zářím nahoře, „Dnes" vrátil na říjen. Panel (Fold rozložený):
  konverzace + kalendář, ťuknutí na 16. a 11. 10. posunulo chat a panel zůstal; po složení
  kalendář sám, ťuknutí na 25. 10. ho zavřelo a chat stál na „Neděle"; po rozložení znovu
  panel, ✕ ho zavřel; složený telefon dostal sheet. Dopočítání: ťuknutí na šedý 1. 9. → za
  chvíli 1. 9. se 7 zprávami a září úplné (335, se souhrnem) bez přerolování; ťuknutí na 20. 8.
  → konverzace na první zprávě kanálu (25. 8.) a panel dopočítal 25.–31. 8.; po novém otevření
  „Začátek chatu" a srpen bez „+". Large (tři panely) neověřené — tablet
  emulátor v projektu není.
  iOS jen přeložené. **Celá obrazovka a archivní panel** (emulátor Pixel 7, desktop): na
  telefonu stránka se šipkou zpět, v Uložených zprávách (od roku 2020) stojí na konci „Začátek
  chatu" nad „Dnes", ťuknutí na 7. 11. stránku zavřelo a chat skočil. Desktop, archivovaný kanál:
  panel s ✕ vedle konverzace, 19. 11. → „Čtvrtek · 00:03" a panel zůstal, jiný archivní kanál
  přepnul panel na svůj kalendář, ✕ ho zavřel.

## Před rokem

Při otevření chatu se aplikace podívá, jestli se v něm psalo v tentýž den před rokem, a když
ne, před dvěma až pěti lety. Najde-li, ukáže pod ostatními pruhy pilulku „Před rokem" / „Před
3 lety" s počtem zpráv a ukázkou první z nich („3 zprávy · Jana: Sraz v sobotu…"). Ťuknutí
skočí na začátek toho dne (`ConversationOnThisDay`, `OnThisDayBar`, testy
`ConversationOnThisDayTest`). ⋮ na pruhu nabídne „Skrýt na dnešek", „Nezobrazovat v tomto chatu"
a „Vypnout ve všech chatech"; to poslední je totéž co Nastavení → Chaty → „Před rokem v chatech"
(`AppSettings.onThisDay`, synchronizuje se).

- **Den se čte stejně jako shrnutí dne v kalendáři** (`messagesBetween`, vytažené
  z `ConversationCalendar.messagesOfDay`): první zpráva po dni (`firstMessageFrom`) a od ní
  historie ke starším, přes server, takže funguje i u dne, který zařízení nemá. Nejvýš dvě
  stránky; nedočtený den má počet „N+" (`MessagesBetween.complete`). Porovnávat počet se
  stropem nešlo: první zpráva každé stránky je ta, od které se čte, takže ze dvou stránek po
  stu vyšlo 198, ne 200.
- **Chat, který začal po tom dni, se dál neprohledává** (`chatStartsAfter`): chat starý půl
  roku by jinak stál pět zbytečných dotazů na server.
- **S odstupem 1,5 s po otevření** (`START_DELAY_MS`) — dotaz jde přes server a nemá zdržet
  úvodní historii. Jen nad celým chatem (`canJumpToDate`), ne ve vlákně nebo tématu.
- **Výchozí ZAPNUTO, ale vypnout jde přímo z pruhu i pro jeden chat.** Vypnutá funkce, o které
  uživatel neví, je skoro jako žádná; připomínka ale umí bolet (zemřelý člověk, rozchod —
  Facebook na to u „On This Day" narazil). Dřív byl na pruhu jen křížek na dnešek, takže z chatu
  s bolestnou vzpomínkou vedla jediná cesta: vypnout funkci v Nastavení pro všechny chaty.
- **Skrytí v chatu je po účtech** (`AccountSettings.onThisDayHiddenChats`, jako překlad chatu)
  **a synchronizuje se** přes úložiště bota (skupina `plume_on_this_day_hidden`, položka na chat):
  skrytí je rozhodnutí o člověku, ne o zařízení — skrytá vzpomínka z telefonu nemá vyskočit na
  desktopu. Odebrání („Vrátit", „Znovu zobrazovat ve všech chatech") se propíše jako smazání
  položky. Přepínač celé funkce jde ve skupině přehrávání (`on_this_day`); „Skrýt na dnešek" se
  nepřenáší, platí jen do půlnoci. Čte se až po odstupu před dotazem (`first { it != null }`), kdy je soubor
  nastavení dávno načtený. Obě trvalé volby jdou hned vrátit snackbarem „Vrátit" (pruh se vrátí na
  místo); skryté chaty vrátí řádek „Znovu zobrazovat ve všech chatech" pod přepínačem v Nastavení
  → Chaty, který je vidět jen tehdy, když nějaký chat skrytý je.
- **Zpátky v JEDNOM chatu jde přes ⋮ v hlavičce → „Zobrazovat Před rokem"** (`hiddenHere`,
  `showAgain`, vedle „Skočit na datum"). Ve skrytém chatu pruh není, takže chybí i jeho nabídka;
  bez téhle položky šlo skrytí vrátit jen snackbarem, nebo v Nastavení naráz pro všechny chaty.
  Položka je vidět jen se zapnutou funkcí (jinak by nic neukázala). Ťuknutí hledá HNED, bez
  odstupu a i přes dnešní zavření — uživatel o pruh výslovně požádal; když se ten den nepsalo,
  řekne to hláška, jinak by ťuknutí vypadalo, že nic neudělalo.
- **⋮ místo křížku**, ne obojí vedle sebe: dvě tlačítka by z jednořádkové pilulky ukrojila
  ukázku a „Skrýt na dnešek" je v nabídce první.
- **Zavření i ťuknutí platí do konce dne** (`AppSettings.dismissOnThisDay`, „den:chat"
  v jednom řetězci; záznamy jiných dnů se při dalším zavření zahodí, takže seznam nenaroste).
- **Počet stojí PŘED ukázkou** („3 zprávy · …"). Za ní ho jeden řádek pilulky usekl
  (viděno na emulátoru u dlouhého příspěvku kanálu).
- **V kanálu bez jména autora** — příspěvky píše kanál sám a „Pavel Durov: …" pod hlavičkou
  „Pavel Durov" jen opakovalo.
- **Ověřeno na emulátoru** v kanálech: Pavel Durov (před rokem nic, před 2 lety jeden
  příspěvek — skok na 27. 11. 2024), GFN Catalog (před rokem 3 zprávy, pod pruhem připnutých);
  křížek pruh zavře a po novém otevření chatu se týž den neukáže. Soukromý chat a skupina
  (předpona „Vy:" / jméno člena) a čeština ověřené nejsou.

## Okno v historii

Skok na zprávu mimo načtené (hledání, citace, stovky nepřečtených) NENAČÍTÁ historii od
nejnovější až k ní. Načte **okno kolem ní** (`getChatHistory` se záporným `offset`: půl stránky
novějších, půl starších) a tím **nahradí** celý seznam. Ke starším se stránkuje jako vždy, k novějším
u spodní hrany (`loadNewer`, `offset = -PAGE_SIZE`), dokud stránka nepřinese nic nového.

- **`ConversationState.reachedEnd`** = okno sahá k nejnovější zprávě. Dokud ne, **cizí nové zprávy
  se zahazují** (`withMessage`) — za oknem by udělaly díru — a dorazí se stránkováním. Vlastní
  ODESÍLANÁ zpráva seznam srovná na ni (`reachedEnd = true`, `ScrollAnchor.Bottom`), starší
  se dotáhnou obvyklým stránkováním; poslat z historie tedy znamená skočit dolů.
- **Tlačítko „dolů" je v okně vidět vždy** a vede přes `jumpToLatest` (seznam znovu od nejnovější),
  ne rolováním — nejnovější zprávy v okně nejsou.
- **Stránka se použije, jen když okno mezitím nikdo nevyměnil** (`MessageTimeline.withNewerPage`
  / `withOlderPage` porovnají číslo okna z dotazu, `PageRequest`). Pomalá stránka ze starého
  okna by se jinak vmíchala do nového. **Dřív se porovnávalo id krajní zprávy a to nestačilo:**
  po odeslání z okna zbyla v seznamu jen odesílaná zpráva, starší stránka se četla od ní
  a potvrzení odeslání jí mezitím změnilo id. Stránka se zahodila a obrazovka, která dočítání
  spouští jen změnou „blízko konce", ho znovu nespustila: v seznamu zůstala jediná zpráva.
  Ověřeno na emulátoru v Uložených zprávách (i na `main` před sjednocením), test
  `olderPageSurvivesConfirmationOfTheMessageItStartedFrom`.
- **Dotažená stránka k přítomnosti není „nová zpráva"** (`NewestItem.live`): posune nejnovější
  klíč, ale nesmí ukotvit seznam dole (`requestScrollToItem(0)` by přeskočil všechno mezi) ani
  připsat odznak nových zpráv.
- **Stav seznamu patří jednomu oknu** (`ConversationState.window`, `rememberSaveable(window)` nad
  `LazyListState`). Při výměně celého seznamu odešly všechny položky naráz a `animateItem` je
  nechal doznít na místě: předěl „Dnes" visel přes zprávy z roku 2021 a jezdil se scrollem.
  **Past: `remember { derivedStateOf { listState… } }` BEZ klíče** si pak pamatuje původní stav
  seznamu — plovoucí datum hlásilo „Dnes" nad rokem 2021. Všechno, co z `listState` odvozuje,
  má `listState` v klíči.
- **Reklama se v okně nekreslí.** Stojí pod nejnovější zprávou a ta v okně není.
- **TDLib smí vrátit míň, než se chtělo**, takže konec se pozná jen podle toho, že stránka
  nepřinesla nic nového — stejně jako konec historie.
- **Citace míří na STŘED obrazovky, nepřečtené k horní hraně** (`ScrollAnchor`). U citace je
  potřeba vidět, na co zpráva navazuje; u nepřečtených se čte od první dolů.
- **Zvýraznění je nutné.** Po skoku doprostřed historie by jinak nebylo poznat, na kterou
  z bublin citace mířila. Je to pruh přes celou šířku, ne obarvení bubliny — odchozí `primary`
  by změnu nesla špatně a u příchozí by to vypadalo jako změna stavu zprávy.
- **Citace si opakuje dlouhý stisk.** Má vlastní klikání, takže by stisk k bublině nepustila
  a nad citací by nešla otevřít nabídka — stejná past jako u fotky.
- **Tlačítko dolů je uprostřed** (`FabPosition.Center`). Vpravo viselo přímo nad tlačítkem
  odeslání a mikrofonu a ťuknutí o kousek vedle spustilo místo skoku dolů nahrávání.
- **Tlačítko dolů je kruh, s počtem pilulka.** Mezera před počtem je v obsahu, ne ve `spacedBy`:
  skrytý `AnimatedVisibility` je pořád potomek a rozestup by kruh nafoukl.
- **Ukáže se až o pár položek výš** (`SCROLL_DOWN_THRESHOLD_ITEMS`), ne při prvním pixelu —
  u spodní hrany by blikalo pod prstem.
- **Dolů se jede rolováním (`chase`, viz skok na citaci), ne `animateScrollToItem(0)`**
  (`animateScrollToBottom`). Ten o pár zpráv nad spodkem skončil poskočením: seznam dojel dolů,
  zastavil, a pak všechny bubliny kromě nejnovější v jednom snímku vyskočily o ~330 px nahoru
  a sjely zpátky (`animateItem`). Přichází to z jeho závěrečného `snapToItem` — na pozici, kde
  seznam už stojí, Compose animátor položek záměrně neresetuje a seznam je v lookahead scope
  `SharedTransitionLayout`; poslední krok mechanismu ověřený není. Z dálky se to neukazovalo.
  - **Výšky položek pod obrazovkou** si seznam nepamatuje, i když přes ně uživatel právě
    vyroloval. Pamatuje si je `rememberMeasuredSizes` (klíč → výška z `visibleItemsInfo`);
    vzdálenost = jejich součet + `mainAxisItemSpacing` od nejspodnější viditelné; neznámá výška
    se odhadne průměrem. Vzdálenost se přepočítává po každém snímku: dřív se jelo o pevně
    spočítanou a co se mezitím změnilo (dotažený náhled, nová zpráva), dorovnal druhý pohyb,
    nebo skok, když nejnovější zpráva nebyla vidět — „dolů“ zastavilo kousek nad koncem
    a cuklo. Víc než `MAX_ANIMATED_JUMP_ITEMS` položek → původní `animateScrollToItem`.
  - **Pružina BEZ odskoku.** Za spodní hranou seznam nepokračuje: překmit by se o ni zarazil
    a pružina by se pak vracela nahoru.
  - **Ověřeno záznamem obrazovky rozloženým po snímcích** (`screenrecord`, posun mezi snímky
    korelací svislého profilu, Swift + AVFoundation — ffmpeg na Macu není). Stará verze: +331 px
    ve dvou jízdách ze dvou, nová: nic. **Log polohy z `withFrameNanos` tu klame**: čte
    `layoutInfo` z PŘEDCHOZÍHO rozvržení a emulátor má snímky po 14 i 46 ms, takže plynulá
    pružina vypadá trhaně — a skok, který dělá `animateItem` (ne rolování), v něm není vůbec.

## Stránkování v core

Smyčky nad TDLib jsou jednou v `core/telegram/Paging.kt` (testy `PagingTest`), repository je jen
volají. Dřív si je psalo každé samo a rozcházely se:

- **„Načti další kus" do 404** (`loadUntilExhausted`): `loadSavedMessagesTopics`,
  `loadDirectMessagesChatTopics`, `loadActiveStories` data nevracejí, jen řeknou TDLib, ať pošle
  další updaty; 404 = všechno načtené. Strop kol je pro všechny stejný (`MAX_LOAD_ROUNDS` 50),
  dřív 20, 20 a 50. `loadChats` seznamu chatů je jedno kolo na požádání, ne smyčka.
- **Hledání po `nextFromMessageId`** (`searchPages`): připnuté zprávy a historie fotek skupiny.
  Konec je nula, prázdná stránka i pokračování, které se nehnulo (`next == from`) — tu pojistku
  dřív měly jen fotky skupiny, připnuté by se na takové odpovědi točily do stropu stránek. Chyba
  stránky nechá, co se posbíralo.
- **Průchod historií ke starším** (`walkOlderHistory`): počty po dnech v kalendáři zpráv
  a procházení médií. Bez duplicit (stránka začíná zprávou `from`), prázdná stránka ze serveru
  se zkusí ještě jednou, z lokální databáze je konec hned.

## Hlášení přečtení a indexy

- **Jedno pravidlo pro telefon, televizi i hodinky** (`viewedMessageIds` a `unreadMarkedIds`
  v `core/telegram/ViewedMessages.kt`, načasování `ReportViewed` v `:client:ui-components`).
  Televize a hodinky (`LiveConversation`) dřív hlásily jako přečtenou CELOU načtenou stránku —
  při otevření, dočtení starší i novější historie a skoku na zprávu, a každou novou příchozí
  zprávu hned. Otevření chatu na televizi tak přečetlo až 40 zpráv, které uživatel neviděl,
  a vlastní zprávy nad hranicí v tématu a počty příspěvků se nehlásily vůbec. Teď
  `LiveConversation` sama nic nehlásí; obrazovka dá klíče viditelných položek
  (`HistoryListEffects` na televizi v konverzaci, feedu kanálu i komentářích, `ReportViewed`
  na hodinkách) a `markViewed` vybere zprávy stejně jako telefon. Hranice nepřečtených
  (`unreadBoundaryOf`) se zachytí jednou z hlavičky chatu, jako na telefonu.
  - **Klíč položky se liší podle klienta**: telefon a televize mají u odeslané zprávy dočasné
    id (`MessageTimeline.itemKeys`), hodinky id zprávy — proto `markViewed(keyOf)`.
  - **Diskrétní čtení televize a hodinky nemají** (nastavení je v `AppSettings` ve `shared`);
    hlásí tedy vždy, jen už ne víc, než je vidět.
  - **Ověřeno 9. 12. 2026 na emulátorech** `Plume_TV` (Google TV, API 36), `Plume_Wear`
    (Wear OS, API 36) a telefonu, počet nepřečtených čtený na třetím zařízení (Fold) v chatu
    s testovacím botem: otevření chatu přečte, co je vidět; na televizi zpráva, která přišla
    pod viditelnou část seznamu (televize při příchozí zprávě neodroluje), zůstala nepřečtená,
    dokud se k ní nedojelo šipkami. Hodinky při nové zprávě sjedou dolů samy, takže ji hned
    ukážou i přečtou.
  - **Při ověřování nesmí mít chat otevřený jiné zařízení téhož účtu** — přečte nové zprávy
    samo a počet na kontrolním zařízení lže (první pokus na hodinkách přečetla televize).

- **Z viditelných položek se bere KLÍČ, ne index.** Index do `state.messages` nesedí: před
  zprávami stojí sponzorované položky, takže v kanálu s reklamou byl výběr posunutý o jejich
  počet a za přečtené se hlásily zprávy, které uživatel neviděl. Klíč zpráv je rovnou jejich id.
  Platí to i do budoucna — jakmile do seznamu přibude cokoli dalšího (datové předěly, předěl
  nepřečtených), indexy se rozejdou znovu, klíče ne.
- **Efekt s odpočtem nesmí záviset na `state.messages`.** `LaunchedEffect(listState, state.messages)`
  se restartoval při každé nové zprávě a 400ms odpočet začínal od nuly, takže se v živém chatu
  nemusel dopočítat vůbec.
- **Po skoku na první nepřečtenou se hlášení zopakuje** (`ConversationState.readRecheck`).
  Při otevření se hlášení podrží, dokud se nerozhodne o skoku; po skoku se podržené (zprávy
  viditelné PŘED skokem, nejnovější dole) zahodí a čekalo se, že posun změní viditelné položky
  a hlášení odejde samo. Když je ale všechno na obrazovce (krátké téma), viditelné ZPRÁVY se
  nezmění — předěl nepřečtených má jiný klíč než zprávy a výběr ho vynechá — a neodešlo nic:
  téma otevřené z notifikace ukázalo předěl i zprávu pod ním a odznak 1 zůstal (nalezeno
  28. 11. 2026 v chatu s botem s tématy; ťuknutí v seznamu témat to náhodou obešlo, jen jiným
  načasováním). `releaseReads(jumped = true)` proto zvedne počítadlo, které efekt čte spolu
  s viditelnými položkami, a odpočet (400 ms) mezitím počká, až seznam dojede na první
  nepřečtenou. Ověřeno na emulátoru intentem s `EXTRA_TOPIC_ID`: odznak tématu i chatu zmizí.
  Dlouhý chat se skokem daleko nahoru po opravě ověřený NENÍ (hlásit se má jen to, co je vidět
  po skoku).
- **Vlastní zprávy filtruje ViewModel, ne obrazovka.** Ta zná jen id viditelných položek;
  dohledávat si k nim zprávy by znamenalo držet je kvůli tomu v kompozici.
- **V `LazyColumn` se nehledá průchodem seznamu.** `indexOf(message)` uvnitř `items` a hledání
  citované zprávy přes `firstOrNull` znamenaly kvadratické chování při scrollu dlouhou historií.
  Index dává `itemsIndexed`, citace se hledá v mapě složené jednou na změnu seznamu.

## Jeden prvek pro hledání: `SearchPill`

Hledání v seznamu chatů, v konverzaci, ve výběru člena i ve výběru chatu (přeposlání, sdílení)
kreslí tentýž prvek — pilulka `surfaceContainerHigh` s ikonou, polem a ✕ (`core/ui/SearchPill.kt`).

- **Tři různě vypadající pole = uživatel poznává hledání na každé obrazovce znovu.** Ve výběru
  cíle byl `TextField` s podtržením, ve výběru člena `TextField` se zaoblením 28 dp a v konverzaci
  ruční pilulka; rozešly se hned, jak se jedna z nich doladila.
- **Text drží pole samo** (`initialQuery` je jen výchozí hodnota). Hodnota vrácená přes `StateFlow`
  by přišla o dispatch později a kurzor by poskakoval — tentýž důvod jako u vstupního pole.
- **Uvnitř je `BasicTextField` s `DecorationBox`**, ne `TextField`: ten má minimální výšku 56 dp
  a odsazení 16 dp napevno, takže by vedle ikony v pilulce nezbylo místo na text.
- **Sloty `leading` a `prefix` si nesou odsazení samy** — tlačítko má kolem glyfu svoje, holá
  lupa ne. `leading` je v konverzaci zpět (zavírá hledání, ne obrazovku), jinde lupa; `prefix`
  nese čip vybraného člena.

## Odkrývání časů tahem

Tah doleva posune odchozí zprávy a vpravo odkryje čas u každé zprávy; příchozí stojí a čas se
vysune vedle nich. Po puštění se všechno vrátí — kdo ale časy chvíli podrží, zafixuje je (viz
„Zafixované časy" níž). V bublině čas není (viz „Čas a stav doručení"), takže tohle je vedle předělu dne a plovoucího
data jediné místo, kde se dá přečíst. S myší ukáže čas u zprávy i najetí (viz „Akce po najetí myší"
v `konverzace-akce.md`); na desktopu tah myší časy ani odpověď nedělá, patří výběru textu.

- **Je to gesto nad SEZNAMEM, ne nad položkou.** Čas u jedné zprávy neřekne, kdy přišly ty okolo,
  a u jediné bubliny by to vypadalo jako druhá polovina swipu na odpověď. Odkrývá se proto všechno
  najednou, včetně sponzorované karty — ta jen nemá co ukázat.
- **Bublina si proto nesmí vzít každý vodorovný tah.** `draggable` je po slopu směrově agnostický:
  vezme si i tah doleva, nikam ho nepromítne (posun je `coerceIn(0f, maxDrag)`) a rodiči už ho
  nepustí. Tah doleva se tím tiše zahazoval. Odpověď swipem proto bere jen tah DOPRAVA
  (`SwipeDirection.Right`), odkrývání jen doleva; opačný směr nespotřebují a propadne dál.
- **Svislý scroll má přednost a detektor se rozhoduje pomalu** (`detectHorizontalSwipe`, viz
  „Jeden detektor tahu do strany"). Seznam je potomek, dostane událost dřív
  a jeho spotřebování detektor rodiče zruší — jenže s `detectHorizontalDragGestures` stačilo, aby
  prst ujel doleva o jeden touch slop dřív než nahoru, a palec levé ruky jde na začátku tahu
  obloukem doleva: na telefonu se místo scrollu vysouvaly časy. Teď si tah odkrývání vezme až po
  **dvojnásobku touch slopu** (svislý scroll má práh kratší, takže šikmý tah si seznam vezme dřív)
  a jen když jde **aspoň 2× víc do strany než svisle** a doleva. Na emulátoru se to ověřuje
  `input swipe` se screencapem uprostřed tahu (`input swipe … 1500 & sleep 1; screencap`).
- **Příchozí zprávy stojí, jede jen to, co je u pravého okraje** (`RevealAnchor`). Posouvala se
  celá plocha, takže příchozím zprávám ujížděly začátky za levý okraj — přitom vpravo od nich je
  místa dost (bublina má nejvýš `MESSAGE_MAX_WIDTH_FRACTION`, tj. 82 % šířky) a čas se tam vejde
  bez posunu. Tak to dělají iMessage a WhatsApp. Příchozí zpráva se posune jen o to, o kolik by
  ji čas překryl: měří se SKUTEČNÝ pravý okraj zprávy (`onPlaced` na sloupci v `MessageFrame`,
  před posunem tahu na odpověď), ne podíl šířky — pod bublinou bývají tlačítka bota nebo
  „Neodesláno…" a ty mohou být širší. Souřadnice se čtou až při kreslení, žádný stav.
  „Píše…" a rozepsaná odpověď bota stojí taky (obojí je užší než 82 %); reklama jede dál
  (je přes celou šířku). Ověřeno na emulátoru Fold (složený displej) v chatu s botem.
- **Posun se čte až při kreslení** (`graphicsLayer { translationX = -reveal() }`, lambda, ne
  hodnota). Jinak by každý snímek gesta přeskládal celou konverzaci.
- **Čas čeká za pravým okrajem** a přijíždí s posunem. Sloupec má pevnou šířku a posun se o ni
  zastropuje — gumové tahání dál by jen mátlo.
- **Ořezává ho jeho VLASTNÍ pruh, ne seznam** (`RevealingTime`). Spoléhalo se na ořez seznamu,
  jenže na široké ploše je položka jen sloupec 840 dp uprostřed seznamu (okraj
  v `contentPadding`, `ConversationColumn`): čas „za okrajem" ležel v okraji vedle sloupce
  a byl vidět pořád, a když byl okraj užší než pruh časů, useknutý (konverzace vedle profilu,
  okno ~1700 px). Ověřeno na desktopu (Windows) při různých šířkách okna.
- **Zafixované časy** (`RevealTimesSwipe.kt`, `TimesPin`, pravidlo `holdAction`, testy
  `RevealTimesHoldTest`): podrží-li prst časy (skoro) celé odkryté 600 ms, ozve se
  `toggle(true)` a časy po puštění zůstanou, i při scrollu. Schová je tah
  doprava puštěný za polovinou dráhy (`toggle(false)`); kratší tah se vrátí na zafixované.
  - **Odpočet běží od chvíle, kdy jsou časy (skoro) venku**, ne od položení prstu: kdo jen
    nahlíží, zastaví se u nich na pár set milisekund, než je přečte.
  - **Chvění prstu odpočet nesmí rušit — dva prahy a prst bez stropu.** První verze spouštěla
    odpočet přesně na stropu (plná šířka sloupce) a rušila ho při prvním pixelu pod ním.
    Skutečný prst v klidu cuká o pixel dva oběma směry, takže na telefonu se fixace chytila
    jen tomu, kdo pořád táhl doleva; a přetažení za strop nepomohlo, protože se pamatoval jen
    zastropovaný posun, ne prst. Teď odpočet začne od 85 % šířky, zruší se až pod 60 %
    a `TimesPin.finger` drží polohu prstu bez stropu (rezerva za stropem se počítá).
  - **`input motionevent` na emulátoru chvění nemá a jeho časování neplatí.** Prst stojí
    na pixelu, takže první verze testem prošla. A osm `MOVE` za sebou trvá jednou 107 ms,
    jindy přes 2 s (podle zátěže emulátoru): podržení musí mít `sleep` mezi pohyby a pořadí
    událostí (ucuknutí před vypršením 600 ms) se musí hlídat podle času, ne podle počtu pohybů.
  - **Haptika jen u zafixování, ne u odkrytí.** Odkrytí je vidět hned; zafixování vidět
    není (obrazovka se nezmění), takže bez odezvy by nebylo poznat, že puštění časy nechá.
  - **Tah doprava nad bublinou si bere SEZNAM, ne odpověď swipem.** Bublina je potomek,
    dostane událost ve fázi `Main` dřív než seznam a obě gesta se rozhodují na stejném prahu —
    tah doprava by zakládal odpověď. Se zafixovanými časy se proto detektor seznamu rozhoduje
    ve fázi `Initial` (`detectHorizontalSwipe(beforeChildren = …)`), spotřebování scrollem
    kontroluje dál ve `Final`. Odpověď swipem je tím po dobu zafixování vypnutá; nabídka nad
    zprávou ji má dál.
  - **Směr a fáze se čtou na začátku KAŽDÉHO tahu (lambdy), ne klíčem `pointerInput`.**
    Zafixování přijde uprostřed tahu a restart `pointerInput` by rozjetý tah zrušil — `onEnd`
    by časy hned schoval.
  - Stav drží `remember` v obrazovce, s odchodem z chatu zanikne.
  - Ověřeno na emulátoru (Pixel 7, API 36) přes `input motionevent` s pauzou: nahlédnutí se
    schová, podržení zafixuje (`constant=21`), krátký tah doprava nechá, dlouhý přes odchozí
    bublinu schová bez odpovědi (`constant=22`). Chvění ±5–10 px na stropu, za ním i těsně
    pod ním (95 %) fixaci nechá chytit; držení na půl šířky ani ucuknutí pod 60 % ne. Jak
    sedí 600 ms pod prstem, je třeba ověřit rukou na telefonu.
- **Předěly dne se neposouvají.** Jsou to nadpisy nad blokem, ne zprávy, a čas u nich nedává smysl.
- **Čtečka obrazovky se tahem nikam nedostane**, takže čas je i v nabídce nad zprávou, prvním
  řádkem (den a hodina). Není to položka nabídky, nedá se na ni ťuknout. **Výška nabídky se
  počítá, ne měří**, takže se hlavička musí připočíst — jinak by nabídka seděla vedle.
- **`asTimeOfDay()` není `@Composable`** — hodiny a minuty žádné prostředky nepotřebují a ve
  24hodinovém zápisu se pořadí mezi jazyky nemění. Den vedle nich už prostředky potřebuje
  (`asDayLabel`), a proto je v nabídce, ne u zprávy.

## Odpověď swipem

Tažení zprávy doprava otevře odpověď. Je to nejčastější akce nad zprávou a přes nabídku by na ni
vedly dva kroky.

- **Při scrollu se zakládala odpověď** — bublina si tah brala přes
  `awaitHorizontalTouchSlopOrCancellation`, tedy po JEDNOM touch slopu a jen podle vodorovné
  složky. Bublina je potomek seznamu a dostane dotyk dřív než on, takže u šikmého tahu vyhrála
  ona. Teď jede na sdíleném `detectHorizontalSwipe` (viz „Jeden detektor tahu do strany").
- **Bublina jede s prstem od položení** (první `onDrag` nese celý posun z rozhodování), takže
  práh `REPLY_THRESHOLD` (64 dp) je celá dráha prstu. Dřív bublina začínala až za slopem
  a prst ušel slop + 56 dp — práh se zvedl, aby dráha zůstala stejná.
- **Táhne se doprava u OBOU stran konverzace.** Zrcadlit směr podle odesílatele by znamenalo,
  že uživatel musí před každým gestem přemýšlet, čí zpráva to je. Odchozí bublina se přitom kusem
  vysune za pravý okraj — tak to dělá Telegram i WhatsApp.
- **Odpověď odchází při PUŠTĚNÍ, ne při překročení prahu.** Kdo si to rozmyslí, vrátí prst zpátky
  a nic se nestane. Příznak `armed` hlídá, aby se haptika ozvala jednou za každé překročení
  prahu a odpověď odešla nejvýš jednou.
- **Za prahem klade tah odpor** (30 %). Bez toho by šla bublina odtáhnout přes půl obrazovky
  a nebylo by poznat, že se dál už nic nestane.
- **Posun i průhlednost šipky se čtou až v layoutu a při kreslení** (`offset { }`,
  `graphicsLayer`), ne v kompozici. Jinak by každý snímek gesta znamenal přeskládání bubliny
  i s obsahem.
- **Šipka je uvnitř `Box`u kolem bubliny, posazená `offset`em mimo něj.** Do layoutu tím
  nezasahuje, takže nic neodsouvá a neovlivňuje šířku zprávy — a jede s bublinou, takže je
  jasné, čeho se gesto týká.
- **Vlevo od bubliny u obou stran**: tam vzniká mezera, když se táhne doprava.
- **U kraje obrazovky vyhrává systémové gesto zpět.** Bublina má odsazení 12 dp, takže se
  s ním u příchozích zpráv kousek překrývá. Nedá se s tím nic dělat a stejné to je i v Telegramu.

## Nápovědy gest napoprvé

Tři gesta, která jinak nikdo neobjeví, mají jednou za instalaci `RichTooltip` se šipkou
(`GestureHints.kt`, pravidlo `nextGestureHint`, testy `GestureHintTest`): odkrývání časů tahem
(bublina u pravého okraje seznamu), podržení odesílacího tlačítka pro volby (efekt, bez zvuku,
naplánovat) a podržení mikrofonu / kamery pro nahrávání. Co už uživatel viděl, si pamatuje
`AppSettings.seenGestureHints` (názvy výčtu `GestureHint`, neznámý se zahodí).

- **Jedna za návštěvu chatu a až po 1,5 s klidu** (`HINT_DELAY_MS`). Kandidát se počítá
  pořád znovu a každá změna podmínek čekání začne od nuly; vyskočit hned po otevření by
  přerušilo první pohled do chatu. Návštěva se pamatuje `rememberSaveable` podle chatu, takže
  otočení displeje neukáže hned další.
- **Viděná je od chvíle, kdy se UKÁZALA**, ne až po „Rozumím". Kdo ji zavře ťuknutím vedle,
  znovu ji vidět nechce. A **použité gesto ji zavře a označí taky** (`GestureHints.used`):
  tah odkrývání, podržení pro volby, začátek nahrávání.
- **Jen nad obrazovkou, na které nic nečeká** (`conversationHintContext`): načtený chat, žádná
  nabídka nad zprávou, výběr, hledání, úprava, sheet ani nahrávání. Když podmínka přestane
  platit (začne psát, otevře nabídku), bublina zmizí, i když ji uživatel ještě nedočetl —
  visela by nad něčím jiným. První verze podmínku na načtený chat neměla a nápověda vyskočila
  nad prázdnou hlavičkou „Konverzace".
- **Pořadí: volby odeslání, nahrávání, časy.** Volby jdou vidět jen při psaní, tedy vzácně;
  časy se týkají čtení a počkají.
- **Obrazovka podmínky NEČTE v kompozici.** `ConversationScreen` je na hraně (viz „Gotchas")
  a skládat ji kvůli nápovědě by bylo plýtvání: podmínky jdou přes `snapshotFlow` nad lambdami
  (`rememberGestureHints`) a bublinu čtou jen kotvy ve vlastních funkcích
  (`RevealTimesHintAnchor`, `ButtonGestureHint`). Co dělá tlačítko odeslání, ví jen vstupní pole,
  a tak ho do `GestureHints` zapisuje samo (`SideEffect`) a při odchodu pole vynuluje — jinak
  by hlášení viselo, když pole nahradí lišta výběru.
- **`TooltipBox` NEPŘEDÁ rodiči zarovnání.** `Modifier.align(Alignment.CenterEnd)` předaný jako
  `modifier` neudělal nic a kotva skončila v levém horním rohu seznamu (změřeno sondou:
  bounds 0,310). Bublina se pak „vešla" vpravo od ní a šipka ukazovala ven z obrazovky.
  Zarovnání proto nese vlastní `Box` kolem `TooltipBox`. Kotva je 16 dp od kraje, jinak leží
  šipka za okrajem.
- **Nápověda propouští dotyky** (nefokusovatelný popup): tah doleva přes ni rovnou odkryje
  časy a ťuknutí vedle ji zavře (`onDismissRequest`).
- **Bublina je holý `TooltipBox`** se stavem řízeným programem. Do Compose 1.12 se kreslila
  z kořene kompozice (`RootTooltipBox`), protože kotva u tlačítka odeslání leží ve slotu
  `Scaffold`u a změna šířky okna ji na desktopu odebrala uprostřed měření — viz
  `docs/poznatky/desktop.md`, „Bubliny (tooltip)".
- **Ověřeno na emulátoru** (česky, chat s testovacím botem): nahrávání s kamerou, volby
  odeslání s efekty nad tlačítkem, časy u pravého okraje (sondou, která časy brala jako
  neviděné) a jejich zavření tahem. iOS jen přeložené.

## Jeden detektor tahu do strany

Odkrývání časů, odpověď tahem i archivace v seznamu chatů jsou tah do strany nad svislým
seznamem a mají JEDNO pravidlo (`detectHorizontalSwipe` a `horizontalSwipeDecision`
v `core/ui/HorizontalSwipe.kt`, testy `HorizontalSwipeTest`). Dřív to byly tři kopie a dvě
z nich se opravily, zatímco třetí (odpověď) zůstala citlivá — přesně to, čemu má jedno místo
bránit.

- **Rozhoduje se až po DVOJNÁSOBKU touch slopu a jen u tahu aspoň 2× víc do strany než svisle**
  (~27°), jen ve zvoleném směru (`SwipeDirection`). Svislý scroll má práh kratší, takže šikmý
  tah si seznam vezme dřív, než se tu o čemkoli rozhodne.
- **Spotřebování se hlídá i ve fázi `Final`.** Položka seznamu (bublina, řádek chatu) dostává
  události ve fázi `Main` DŘÍV než seznam, takže rozjetý scroll ve `Main` nevidí; ve `Final`
  už ano. Stejně to dělá `awaitTouchSlopOrCancellation` z Compose.
- **Práh ohlašuje i TVAR, ne jen haptika** (`SwipeThresholdBadge` v `core/ui`, archivace
  i odpověď tahem): ikona pod taženou položkou je do prahu kolečko, za prahem naroste,
  morfne do sušenky (`ShapeMorphs.Rest` — „připraveno, pusť a stane se") a vyplní se akcentem.
  Haptiku nemá každý zapnutou a v ruce se dá přehlédnout.
  - **Tvar sleduje AKTUÁLNÍ polohu prstu** (`derivedStateOf { |drag| >= práh }`). Kdo prst
    vrátí před práh, vidí kolečko a ví, že po puštění se nic nestane. `derivedStateOf`, aby se
    nic nerekomponovalo každý snímek tahu.
  - **Haptika se ozve při KAŽDÉM překročení prahu, ne jen při prvním v tahu.** Příznak `armed`
    se dřív shazoval až při puštění, takže po vrácení prstu před práh a novém překročení se
    ikona změnila, ale vibrace nepřišla. Teď `armed` sleduje polohu stejně jako ikona
    (`armed = past`) a haptika odchází jen při přechodu z „před prahem" za práh. Zavírání
    prohlížeče tahem (`dismissArmed`) to tak dělalo odjakživa. Hystereze tu není schválně:
    haptika má sedět s ikonou, a ta se překlápí přesně na prahu.
  - **Pružina je rychlá (`StiffnessMediumLow`, tlumení 0,5)**, ne `morphSpring`: odezva patří
    k tahu a musí přijít s vibrací, ne o půl vteřiny později.
  - **Výplň se měří proti ploše pod ikonou** (`accentOn`). Na `primaryContainer` podkladu
    archivace `primary` neprojde AA a výplň je `onPrimaryContainer` s ikonou v barvě podkladu
    — ve světlém i tmavém motivu čitelné. U odpovědi (plocha konverzace) je `primary`.
  - **Archivace potřebuje šířku řádku i mimo `pointerInput`** (práh je podíl šířky), proto
    `onSizeChanged`. Ověřeno na emulátoru tahem přes `input motionevent` zastaveným před
    prahem a za ním a vráceným zpátky (nic se nearchivovalo ani nezaložila odpověď).
- **Plynulost a to, jestli to pod palcem sedí, se posuzuje na telefonu** — emulátor s `input
  swipe` ověří jen směr a pořadí rozhodnutí.

## Rychlý přepínač chatů

Podržení šipky zpět v hlavičce konverzace nabídne chaty, mezi kterými uživatel přechází
(`ChatSwitcher`, `ChatSwitcherBackButton`); ťuknutí na chat ho otevře místo současné konverzace.

- **Šipka zpět, ne tah po vstupním poli.** Roadmapa navrhovala tah doleva/doprava po poli nebo
  stažení hlavičky. Tah po poli se pere s posunem kurzoru, výběrem textu a odpovědí tahem;
  stažení hlavičky s posouváním historie. Podržení „zpět" zná uživatel z prohlížečů (historie
  stránek) a na šipce jinou funkci nemá.
- **Podržení se pozná z interakcí tlačítka.** `IconButton` dlouhý stisk neumí a obalit ho
  detektorem gest by mu vzalo stisk, a s ním změnu tvaru (viz „Icon buttony mění tvar při
  stisku"). `LaunchedEffect` proto poslouchá `PressInteraction.Press` a po
  `longPressTimeoutMillis` otevře nabídku (`collectLatest` čekání přeruší puštěním). Puštění po
  podržení pak dorazí jako `onClick` a musí se přejít (`heldDown`), jinak by se konverzace
  zavřela pod otevřenou nabídkou. Haptiku volá aplikace sama (`longPress()`), protože gesto
  detekuje sama. Čtečce nese akci `semantics { onLongClick(label = "Přepnout chat") }`;
  v `uiautomator` je pak uzel tlačítka `long-clickable="true"`.
- **Co nabídnout: poslední otevřený, nepřečtené, zbytek historie, pak vršek hlavního seznamu**
  (`switcherChats`, testy `ChatSwitcherTest`), nejvýš šest položek bez otevřeného chatu.
  Nepřečtené (neztlumené) mají přednost před historií, protože je slibuje odznak na šipce:
  v pořadí seznamu se nepřečtený chat na osmém místě do nabídky nevešel a šipka hlásila „1"
  bez chatu, na který by ukazovala (zjištěno na emulátoru). Poslední chat před nimi zůstává
  kvůli přepínání sem a tam mezi dvěma chaty. Historie je jen v paměti:
  nese „s kým si teď píšu" a po restartu ji nahradí pořadí v seznamu, které říká skoro totéž.
  Archivovaný chat jen z historie, sponzorovaný nikdy, Uložené zprávy ze seznamu jen připnuté
  (stejně jako v seznamu chatů). Id, které v seznamech není (chat z odkazu, jiný účet), se
  přeskočí: bez souhrnu nemá jméno ani fotku.
- **„Otevřený" se zapisuje z obrazovky (`LaunchedEffect(chatId)`), ne z ViewModelu.**
  ViewModel konverzace přežívá pod jinou obrazovkou; po návratu zpět by se znovu nezapsal
  a chat, na který se uživatel právě vrátil, by v nabídce chyběl na prvním místě. Téma nebo
  vlákno se zapíše jako svůj chat.
- **Přepnutí srovná zásobník Chatů na seznam** (`AppNavigation.switchChat`), jako by se na chat
  ťuklo v seznamu: zpět pak vede na seznam, ne do chatu, odkud se přepnulo. Přepínání sem a tam
  by jinak vršilo zásobník donekonečna. Funguje stejně z archivu (konverzace se otevře
  v hlavní větvi). Skupina s tématy otevře seznam témat, Uložené zprávy po chatech seznam svých
  témat — podle téže volby jako ťuknutí v seznamu.
- **V bublině konverzace se přepínač nenabízí** (`onSwitchChat = null`): bublina je jeden chat
  a jiný do ní nepatří — ani položka v ⋮, ani odznak na šipce.
- **Podržení samo nikdo nenajde, proto má přepínač dvě trvalé stopy.** M3 učí, že podržení
  ikonového tlačítka ukáže popisek, takže pod ním nikdo nabídku nečeká. Jednorázovou bublinu
  s nápovědou lidé zavírají nečtenou, split button (M3E `SplitButtonLayout`) je na hlavní akci
  s variantami a ve slotu navigace by šipka dostala plochu nebo rámeček. Místo toho:
  - **„Přepnout chat" v ⋮** jako samostatná skupina nahoře, s nápovědou pod popiskem
    („Rychleji: podržte šipku zpět", `MenuAction.supporting` → `supportingText`). Položka
    otevře TUTÉŽ nabídku POD ŠIPKOU, ne podnabídku v ⋮ — kdo ji použije, vidí, kde přepínač
    bydlí. Stav nabídky proto drží `ChatSwitcherState` v hlavičce (`rememberChatSwitcherState`)
    a sdílí ho šipka i ⋮. Bez chatů, na které přepnout, položka chybí.
  - **Odznak na šipce s počtem nepřečtených chatů jinde** (`unreadElsewhere`, testy
    `ChatSwitcherTest`). Počet je od TDLib pro hlavní seznam (`UpdateUnreadChatCount` →
    `ChatRepository.mainUnread`), ne nad načtenými chaty: seznam se dotahuje po stránkách.
    Jen neztlumené, jako u složek. Otevřený chat se odečte podle téhož pravidla, jakým počítá
    TDLib (nepřečtené zprávy nebo ruční příznak, ne ztlumený), jinak by „1" mířila na chat na
    obrazovce, než se v něm zprávy označí přečtené. Archiv TDLib počítá zvlášť, archivovaný
    otevřený chat se tedy neodečítá. Když je seznam vidět vedle konverzace
    (`LocalPaneNeighbours.listBeside`), odznak se nekreslí — opakoval by odznaky seznamu.
    Čtečka dostane „Zpět, 3 nepřečtené chaty" (`conversation_back_unread`). Odznak je
    v `primary` jako odznaky v seznamu a v nabídce pod šipkou: výchozí `Badge` má chybovou
    barvu a vedle nich hlásil poruchu (vidět na emulátoru).
  - **Ověřeno na emulátoru** (Pixel 10 Pro XL, česky i anglicky): odznak „1", položka v ⋮
    s nápovědou otevře přepínač pod šipkou, nepřečtený chat z osmého místa je v nabídce první,
    podržení dál funguje, popisek pro čtečku. **iOS ani desktop neověřené.**
- **Ověřeno na emulátoru Fold** (rozložený i složený): nabídka s fotkami a odznakem (ztlumený chat
  neutrálně), jedna vibrace `constant=0`, puštění po podržení konverzaci nezavřelo, přepnutí
  z tématu do chatu a z chatu do skupiny s tématy (otevřel se seznam témat), zpět z přepnutého
  chatu vede na seznam. **iOS jen přeložené.**
