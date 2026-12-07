package eu.tintera.plume.core.notifications

import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.share.shortcutChat
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.FileProvider
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import co.touchlab.kermit.Logger
import eu.tintera.plume.client.R
import eu.tintera.plume.core.calls.CallJournal
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.snooze.ChatSnoozes
import eu.tintera.plume.core.telegram.CallBack
import eu.tintera.plume.core.telegram.ChatNotification
import eu.tintera.plume.core.telegram.NotificationChannelKind
import eu.tintera.plume.core.telegram.NotificationRepository
import eu.tintera.plume.core.telegram.NotificationSoundChoice
import eu.tintera.plume.core.telegram.NotificationUpdate
import org.jetbrains.compose.resources.getString
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.notification_reply_failed
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Zobrazuje notifikace v Androidu.
 *
 * **Jeden chat = jedna notifikace.** Dřív měla každá zpráva vlastní notifikaci, seskupenou přes
 * `setGroup` a doplněnou hlavičkou skupiny — jenže seskupení znamená hromádku, kterou musí
 * uživatel rozbalit, ne jedno oznámení. Tři zprávy z jednoho chatu tak byly tři řádky v liště.
 * Teď se zprávy sbírají do `MessagingStyle` jedné notifikace, jak je na Androidu u chatů zvykem.
 *
 * **Id systémové notifikace je TDLib `notificationGroupId`**, protože ten je jeden na chat.
 * Jednotlivá `notificationId` se drží u řádků — TDLib podle nich ruší (`removedNotificationIds`)
 * a bez nich by se po přečtení jedné zprávy musela zahodit celá notifikace.
 */
actual class NotificationPresenter(
    private val slot: AccountSlot,
    private val context: Context,
    private val scope: CoroutineScope,
    private val settings: AppSettings,
    /** Odložené chaty: dokud spí, přijdou jejich notifikace potichu. */
    private val snoozes: ChatSnoozes? = null,
    /** Umí Plume hovor přijmout (mediální vrstva, `CallRepository.supported`)? */
    private val callsSupported: Boolean = false,
    private val now: () -> Instant = { Clock.System.now() },
    /** Deník hovorů: zvonění bez celoobrazovkové výzvy je stopa k „zamčený telefon jen zvonil". */
    private val journal: CallJournal? = null,
    /**
     * Jméno účtu, když je účtů víc; jinak `null`. Jde do podtextu notifikace (`setSubText`),
     * který systém ukáže v záhlaví vedle názvu aplikace — jinak není poznat, komu zpráva přišla.
     */
    private val accountName: suspend () -> String? = { null },
    /**
     * Má hovor jiný účet? Příchozí hovor pak repository účtu odmítne (hovor je přes účty jeden),
     * ale notifikaci hovoru vydá TDLib vlastní cestou, nezávisle na ní — bez tohohle se na
     * okamžik ukázala i s celoobrazovkovou výzvou (ověřeno na Pixelu 5).
     */
    private val callBusy: () -> Boolean = { false },
    /**
     * Smí se notifikace ukázat? Ve spojené společné skupině ji ohlásí každý účet, ukáže se jen
     * od prvního (`SharedChats.mayNotify`).
     */
    private val mayNotify: suspend (ChatNotification) -> Boolean = { true },
) {

    private val logger = Logger.withTag("Notifications")

    private val manager = NotificationManagerCompat.from(context)

    /**
     * Tag systémových notifikací účtu: `notificationGroupId` je jedinečné jen v rámci účtu, a se
     * dvěma účty by se notifikace přepisovaly. Primární účet tag nemá, takže jeho notifikace
     * z dřívějška (a z bublin) zůstávají tytéž.
     */
    private val tag: String? = slot.id.takeUnless { slot.isPrimary }

    /**
     * Rozepsané notifikace podle `groupId`.
     *
     * Čte i zapisuje se jen na [dispatcher] — zámek proto není potřeba.
     */
    private val conversations = mutableMapOf<Int, Conversation>()

    /**
     * Řádky, které TDLib nedávno odebral — kvůli rozpoznání NÁHRADY.
     *
     * Z pushe vydá TDLib dočasnou notifikaci a jakmile dostane skutečnou zprávu, dočasnou odebere
     * a přidá novou k téže zprávě. Pozná se podle id zprávy, ne podle textu — push u fotky
     * předřazuje popisku 🖼, takže se texty neshodují. Pro systém je to nová zpráva, takže bez tohohle telefon
     * upozornil dvakrát (ověřeno v `notification_alert` event logu). Sahá se sem ze stejné
     * korutiny jako na [conversations].
     */
    private val recentlyRemoved = mutableListOf<RemovedLine>()

    /**
     * Všechno, co sahá na stav presenteru, běží na jednom vlákně naráz — kolektor updatů
     * i odložené rušení prázdných notifikací.
     */
    private val dispatcher = Dispatchers.Default.limitedParallelism(1)

    private val images = NotificationImages(context)
    private val actions = ChatNotificationActions(context, slot)
    private val chats = ConversationNotifications(context, slot, tag, manager, accountName, callsSupported, images, actions)
    private val calls = CallNotifications(context, slot, tag, manager, dispatcher, journal, callBusy, callsSupported, accountName, images, actions)

    private suspend fun show(groupId: Int, conversation: Conversation, silent: Boolean) = chats.show(groupId, conversation, silent)

    /** Stáhne notifikaci hovoru po „Odmítnout se zprávou" ([CallNotifications.dismissRepliedCall]). */
    suspend fun dismissRepliedCall(groupId: Int) = calls.dismissRepliedCall(groupId)

    actual fun start(repository: NotificationRepository) {
        scope.launch(dispatcher) {
            // Názvy kanálů i jméno „Já" se čtou z prostředků (`suspend`), takže se zakládá až tady.
            createNotificationChannels(context)
            logger.d { "Kanály vytvořeny, odebírám notifikace." }

            repository.updates.collect { update ->
                when (update) {
                    is NotificationUpdate.Added -> add(update.notifications)
                    is NotificationUpdate.Removed -> remove(update)
                    is NotificationUpdate.Call -> calls.showCall(update.call)
                    NotificationUpdate.Cleared -> clear()
                    is NotificationUpdate.ChatLocked -> forgetChat(update.chatId)
                }
            }
        }
    }

    private suspend fun add(added: List<ChatNotification>) {
        val notifications = added.filter { mayNotify(it) }
        if (notifications.size < added.size) logger.d { "${added.size - notifications.size} notifikací ukazuje jiný účet." }
        // Jeden update může nést zprávy z několika chatů; každý z nich se překreslí jednou,
        // ne jednou za zprávu.
        notifications.groupBy { it.groupId }.forEach { (groupId, batch) ->
            val newest = batch.last()

            val conversation = conversations.getOrPut(groupId) {
                Conversation(
                    chatId = newest.chatId,
                    title = newest.chatTitle,
                    isSavedMessages = newest.isSavedMessages,
                    canReply = newest.canReply,
                    canMute = newest.canMute,
                    channel = newest.channel,
                    sound = newest.sound,
                    // Po restartu procesu je mapa prázdná, ale notifikace v liště zůstaly.
                    // Bez převzetí jejich řádků by nová zpráva přepsala předchozí.
                    lines = recoverLines(groupId),
                )
            }

            // Fotka chatu se doplňuje i u už rozepsané konverzace: na začátku nemusela být
            // stažená a nechat kvůli tomu notifikaci navždy bez ikony by byla škoda.
            conversation.avatarPath = newest.chatAvatarPath ?: conversation.avatarPath
            conversation.isLocked = newest.isLocked
            // Práva psát se můžou změnit; platí to, co TDLib řekl u nejnovější zprávy.
            conversation.canReply = newest.canReply
            conversation.canMute = newest.canMute
            conversation.channel = newest.channel
            conversation.sound = newest.sound
            // Téma nejnovější zprávy: ťuknutí i odpověď míří tam, kam se uživatel právě dívá.
            // Z pushe téma nepřijde (`null` = celá skupina), a staré téma se nedrží: zpráva
            // z jiného tématu by jinak otevřela to předchozí.
            conversation.topicId = newest.topicId

            val added = batch
                .filter { line -> conversation.lines.none { it.notificationId == line.notificationId } }
                .map {
                    Line(
                        notificationId = it.notificationId,
                        messageId = it.messageId,
                        sender = it.senderName,
                        text = it.text,
                        timestampMs = it.timestamp * 1000L,
                        icon = images.avatarIcon(it.avatarPath),
                        image = it.imagePath?.let(images::notificationImage),
                        imageCaption = it.imageCaption,
                        callBack = it.callBack,
                    )
                }

            conversation.lines = (conversation.lines + added)
                .sortedBy { it.timestampMs }
                .takeLast(MAX_LINES)

            // Potichu, když nic nového nepřibylo, nebo přibylo jen to, co TDLib právě nahradil.
            val onlyReplacements = added.all { line -> consumeRemoved(groupId, line.messageId) }
            // V tichých hodinách upozorní jen zmínky a odpovědi; zbytek přijde na lištu potichu.
            // Odložený chat se do konce odložení neozývá — potichu, ne vůbec, z téhož důvodu.
            val quiet = settings.quietHours.value.silences(conversation.channel, minuteOfDay()) ||
                snoozes?.isSleeping(conversation.chatId) == true
            if (newest.isSilent || onlyReplacements || quiet) {
                logger.d { "Notifikace potichu: od TDLib=${newest.isSilent}, jen náhrady=$onlyReplacements, ticho=$quiet" }
            }
            show(groupId, conversation, silent = newest.isSilent || onlyReplacements || quiet)
        }
    }

    /**
     * Notifikace, ze které je bublina, se NESMÍ zrušit: se zrušenou notifikací systém zruší
     * i bublinu (`reason=NOTIF_CANCEL`). A rušila by se hned — otevřená bublina zprávy přečte
     * a TDLib notifikaci stáhne. Místo zrušení se proto přepíše s potlačením v liště
     * (`setSuppressNotification`): z lišty zmizí, bublina zůstane. Další zpráva ji pošle znovu
     * normálně ([show]). Obnovuje se z AKTIVNÍ notifikace (`recoverBuilder`), takže to jde
     * i po restartu procesu, kdy presenter konverzaci v paměti nemá. Vrací, jestli tak udělal.
     */
    private fun keepBubble(groupId: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val platform = context.getSystemService(NotificationManager::class.java) ?: return false
        val active = platform.activeNotifications.firstOrNull {
            it.id == groupId && it.tag == tag && it.notification.flags and Notification.FLAG_BUBBLE != 0
        } ?: return false
        val bubble = active.notification.bubbleMetadata ?: return false
        if (bubble.isNotificationSuppressed) return true
        val intent = bubble.intent ?: return false
        val icon = bubble.icon ?: return false
        val suppressed = Notification.Builder.recoverBuilder(context, active.notification)
            .setBubbleMetadata(
                Notification.BubbleMetadata.Builder(intent, icon)
                    .setDesiredHeight(bubble.desiredHeight)
                    .setSuppressNotification(true)
                    .build(),
            )
            // Přepis existující notifikace nesmí znovu upozornit.
            .setOnlyAlertOnce(true)
            .build()
        platform.notify(tag, groupId, suppressed)
        return true
    }

    /** Minuta dne v místním čase zařízení — v něm si uživatel tiché hodiny nastavil. */
    private fun minuteOfDay(): Int {
        val time = now().toLocalDateTime(TimeZone.currentSystemDefault())
        return time.hour * 60 + time.minute
    }

    /** Najde a spotřebuje nedávno odebraný řádek téže zprávy. */
    private fun consumeRemoved(groupId: Int, messageId: Long?): Boolean {
        if (messageId == null) return false
        val now = SystemClock.elapsedRealtime()
        recentlyRemoved.removeAll { now - it.removedAtMs > REPLACEMENT_WINDOW_MS }
        val match = recentlyRemoved.firstOrNull { it.groupId == groupId && it.messageId == messageId } ?: return false
        recentlyRemoved.remove(match)
        return true
    }

    /**
     * Uživatel notifikaci odhrnul: zapomenout její řádky. [conversations] by je jinak držely
     * a další zpráva téhož chatu by notifikaci poskládala i s tím, co uživatel zavřel. TDLib
     * o odhrnutí řekne příjemce akce zvlášť (`NotificationActions.dismiss`).
     */
    suspend fun dismissed(groupId: Int) = withContext(dispatcher) {
        conversations.remove(groupId)
        recentlyRemoved.removeAll { it.groupId == groupId }
        logger.d { "Notifikace $groupId odhrnuta, řádky zapomenuty." }
    }

    /**
     * Úklid po odhlášení: notifikace i zkratky konverzací. Zkratky nesou názvy chatů a fotky
     * a visí v nabídce ikony aplikace — po odhlášení by tam zůstaly chaty cizího účtu.
     */
    private fun clear() {
        conversations.keys.forEach { manager.cancel(tag, it) }
        conversations.clear()
        // Profilovky v paměti a fotky z notifikací odhlášeného účtu, které nemají v cache co dělat.
        images.clear()
        recentlyRemoved.clear()
        // Notifikace z minulého běhu procesu v `conversations` nejsou. Jen tohoto účtu (podle
        // tagu): ostatní účty zůstávají přihlášené.
        manager.activeNotifications.filter { it.tag == tag }.forEach { manager.cancel(tag, it.id) }
        runCatching { deleteConversationChannels(context, slot) }
            .onFailure { logger.w(it) { "Kanály konverzací se nepodařilo smazat." } }
        // Zvukové kanály tohoto účtu (nesou slot v id, primární účet bez něj).
        runCatching { deleteSoundChannels(context, slot) }
            .onFailure { logger.w(it) { "Kanály se zvukem se nepodařilo smazat." } }
        // Dlouhověké zkratky si systém drží i mimo dynamické, `removeAllDynamicShortcuts` by
        // je v keši nechal.
        runCatching {
            val ids = ShortcutManagerCompat.getShortcuts(
                context,
                ShortcutManagerCompat.FLAG_MATCH_DYNAMIC or ShortcutManagerCompat.FLAG_MATCH_CACHED,
            ).map { it.id }.filter { shortcutChat(it)?.slot == slot }
            ShortcutManagerCompat.removeLongLivedShortcuts(context, ids)
        }
            .onFailure { logger.w(it) { "Zkratky konverzací se nepodařilo odebrat." } }
        logger.d { "Odhlášení: notifikace a zkratky uklizeny." }
    }

    /**
     * Chat se zamkl: pryč s jeho notifikacemi (nesou jméno a text) i se zkratkou konverzace, kterou
     * kvůli nim dostal systém (Direct Share, nabídka ikony, jméno v Android Auto). Notifikace
     * z minulého běhu procesu presenter v paměti nemá; pozná se podle zkratky, kterou nese.
     */
    private fun forgetChat(chatId: Long) {
        conversations.filterValues { it.chatId == chatId }.keys.toList().forEach { groupId ->
            manager.cancel(tag, groupId)
            conversations.remove(groupId)
        }
        manager.activeNotifications
            .filter { it.tag == tag && shortcutChat(it.notification.shortcutId)?.let { target -> target.slot == slot && target.chatId == chatId } == true }
            .forEach { manager.cancel(tag, it.id) }
        runCatching {
            val ids = ShortcutManagerCompat.getShortcuts(
                context,
                ShortcutManagerCompat.FLAG_MATCH_DYNAMIC or ShortcutManagerCompat.FLAG_MATCH_CACHED or ShortcutManagerCompat.FLAG_MATCH_PINNED,
            ).map { it.id }.filter { id -> shortcutChat(id)?.let { it.slot == slot && it.chatId == chatId } == true }
            ShortcutManagerCompat.removeLongLivedShortcuts(context, ids)
            // Zkratku připnutou na ploše aplikace odebrat nesmí, jen vypnout: ťuknutí pak nic neotevře.
            ShortcutManagerCompat.disableShortcuts(context, ids, null)
        }.onFailure { logger.w(it) { "Zkratku zamčeného chatu se nepodařilo odebrat." } }
        logger.d { "Chat $chatId zamčen: notifikace a zkratka uklizeny." }
    }

    private suspend fun remove(update: NotificationUpdate.Removed) {
        val conversation = conversations[update.groupId]

        // Neznámá skupina = notifikace z minulého běhu procesu. Její řádky nemáme s čím
        // spárovat, takže jde pryč celá; TDLib stejně ruší po přečtení celý chat naráz.
        if (conversation == null) {
            logger.d { "Skupina ${update.groupId} není v paměti, ruším celou notifikaci." }
            if (!keepBubble(update.groupId)) manager.cancel(tag, update.groupId)
            return
        }

        val removed = update.notificationIds.toSet()
        val now = SystemClock.elapsedRealtime()
        conversation.lines
            .filter { it.notificationId in removed }
            .forEach { line ->
                line.messageId?.let { recentlyRemoved += RemovedLine(update.groupId, it, now) }
            }
        conversation.lines = conversation.lines.filterNot { it.notificationId in removed }

        // Vlastní odpověď z notifikace TDLib nezná, takže ji nikdy neodebere. Přečtení chatu
        // (a to odpověď dělá) má notifikaci zavřít, i když v ní odpověď ještě visí.
        if (conversation.lines.all { it.isOwn }) {
            /*
             * Prázdná notifikace se ruší AŽ PO CHVILCE. TDLib dočasnou notifikaci z pushe
             * nahrazuje odebráním a hned přidáním skutečné — naměřeno 5 ms od sebe. Okamžité
             * zrušení smazalo notifikaci dřív, než systém stihl upozornit, a náhrada je tichá:
             * telefon pak nezavibroval vůbec. Když náhrada dorazí, jen stávající notifikaci
             * přepíše a původní upozornění zůstane. Stejný dispatcher jako kolektor, takže
             * se úloha s ním o stav nepřetahuje.
             */
            scope.launch(dispatcher) {
                delay(EMPTY_CANCEL_DELAY_MS)
                if (conversations[update.groupId] === conversation && conversation.lines.all { it.isOwn }) {
                    conversations.remove(update.groupId)
                    if (keepBubble(update.groupId)) {
                        logger.d { "Skupina ${update.groupId} zůstala prázdná, ale je z ní bublina — jen ji schovávám z lišty." }
                    } else {
                        manager.cancel(tag, update.groupId)
                        logger.d { "Skupina ${update.groupId} zůstala prázdná, ruším notifikaci." }
                    }
                }
            }
        } else {
            show(update.groupId, conversation, silent = true)
        }
    }

    /**
     * Připíše do notifikace odpověď, kterou uživatel právě odeslal z notifikace.
     *
     * **Android čeká, až aplikace notifikaci po odpovědi překreslí** — do té doby se v ní točí
     * kolečko. Překreslit ji je tedy povinnost, a vlastní řádek zároveň ukáže, co odešlo;
     * po potvrzení chat přečteme a TDLib notifikaci stáhne.
     */
    suspend fun showReply(groupId: Int, text: String) = withContext(dispatcher) {
        appendOwnLine(groupId, text, silent = true)
    }

    /**
     * Odpověď neodešla. Řádek s ní se nahradí hláškou i s textem — ten by se jinak ztratil —
     * a notifikace upozorní znovu: selhání je jediné, co uživatel zaregistrovat musí.
     */
    suspend fun showReplyFailed(groupId: Int, text: String) = withContext(dispatcher) {
        appendOwnLine(groupId, getString(Res.string.notification_reply_failed, text), silent = false, replacing = text)
    }

    private suspend fun appendOwnLine(groupId: Int, text: String, silent: Boolean, replacing: String? = null) {
        val now = System.currentTimeMillis()
        val conversation = conversations[groupId]
        if (conversation != null) {
            val kept = conversation.lines.filterNot { it.isOwn && it.text == replacing }
            conversation.lines = (kept + Line(notificationId = null, sender = null, text = text, timestampMs = now, icon = null, isOwn = true))
                .takeLast(MAX_LINES)
            show(groupId, conversation, silent)
            return
        }

        /*
         * Notifikaci z minulého běhu procesu v paměti nemáme — akce z notifikace umí proces
         * probudit, takže to je běžný případ. Poskládat ji znovu z `ChatNotification` nejde (fotku
         * chatu ani zkratku už nemáme), přestaví se tedy z té, která je v liště.
         */
        val existing = manager.activeNotifications.firstOrNull { it.id == groupId && it.tag == tag }?.notification ?: return
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(existing) ?: return
        if (replacing != null) style.messages.removeAll { it.person == null && it.text?.toString() == replacing }
        style.addMessage(text, now, null as Person?)
        val rebuilt = NotificationCompat.Builder(context, existing)
            .setStyle(style)
            .setSilent(silent)
            .build()
        manager.notify(tag, groupId, rebuilt)
    }

    /**
     * Řádky notifikace, která v liště zůstala po minulém běhu procesu.
     *
     * Push probouzí mrtvý proces, takže tohle není okrajový případ: bez převzetí by třetí zpráva
     * nahradila notifikaci se dvěma předchozími. Obnovené řádky nemají `notificationId` — TDLib ho
     * do notifikace nepředává — takže se jednotlivě zrušit nedají a odejdou až s celou notifikací.
     */
    private fun recoverLines(groupId: Int): List<Line> {
        val existing = manager.activeNotifications.firstOrNull { it.id == groupId && it.tag == tag } ?: return emptyList()

        val style = NotificationCompat.MessagingStyle
            .extractMessagingStyleFromNotification(existing.notification)
            ?: return emptyList()

        // Jméno u řádku je odesílatel jen ve skupině. V soukromém chatu nese osoba řádku název
        // chatu (viz `show`), a převzaté jako odesílatel by z konverzace udělalo skupinu:
        // „Pixel 5: Zmeškaný hovor" pod nadpisem „Pixel 5: Pixel 5".
        val isGroup = style.isGroupConversation
        return style.messages.map { message ->
            Line(
                notificationId = null,
                sender = message.person?.name?.toString()?.takeIf { isGroup },
                text = message.text?.toString().orEmpty(),
                timestampMs = message.timestamp,
                // Profilovka se převezme taky — znovu ji z cesty poskládat nejde, tu už nemáme.
                icon = message.person?.icon,
                // Bez osoby = uživatel sám, tedy odpověď odeslaná z notifikace.
                isOwn = message.person == null,
                image = message.dataUri?.takeIf { message.dataMimeType?.startsWith("image/") == true },
            )
        }
    }

    /** Rozepsaná notifikace jednoho chatu. */
    internal class Conversation(
        val chatId: Long,
        val title: String,
        var lines: List<Line>,
        /** Fotka chatu pro velkou ikonu notifikace. */
        var avatarPath: String? = null,
        /** Uložené zprávy: zkratka se záložkou, jako ve sdílení (`AndroidShareTargetPublisher`). */
        val isSavedMessages: Boolean = false,
        /** Nabídnout akci „Odpovědět". */
        var canReply: Boolean = true,
        /** Nabídnout akci „Ztlumit". */
        var canMute: Boolean = true,
        /** Systémový kanál; TDLib drží zmínky v jiné skupině než běžné zprávy téhož chatu. */
        var channel: NotificationChannelKind = NotificationChannelKind.Private,
        /** Zvuk podle Telegramu; spolu s [channel] vybírá systémový kanál (`soundChannelId`). */
        var sound: NotificationSoundChoice = NotificationSoundChoice.Default,
        /** Téma nejnovější zprávy ve skupině s tématy; `null` = celý chat. */
        var topicId: Int? = null,
        /** Zamčený chat: notifikace bez jména a textu ([showLocked]). */
        var isLocked: Boolean = false,
    )

    /** Jedna zpráva v notifikaci. [notificationId] je `null` u řádku převzatého po restartu. */
    internal class Line(
        val notificationId: Int?,
        /** `null` u řádku převzatého po restartu, stejně jako [notificationId]. */
        val messageId: Long? = null,
        val sender: String?,
        val text: String,
        val timestampMs: Long,
        val icon: IconCompat?,
        /** Fotka ze zprávy jako `content://` URI z [FileProvider]. */
        val image: Uri? = null,
        val imageCaption: String? = null,
        /** Odpověď odeslaná z notifikace. TDLib o ní neví, takže ji neodebere. */
        val isOwn: Boolean = false,
        /** Zmeškaný hovor, kterému jde zavolat zpátky; po restartu procesu se nepřevezme. */
        val callBack: CallBack? = null,
    )

    private class RemovedLine(val groupId: Int, val messageId: Long, val removedAtMs: Long)

    private companion object {
        /** Kolik zpráv se v notifikaci drží. Android jich stejně vykreslí jen posledních pár. */
        const val MAX_LINES = 10

        /** Jak dlouho po odebrání se nový řádek se stejným textem považuje za náhradu. */
        const val REPLACEMENT_WINDOW_MS = 60_000L

        /** Jak dlouho prázdná notifikace čeká na náhradu, než se zruší. */
        const val EMPTY_CANCEL_DELAY_MS = 1_000L

        /** Prefix id zkratky konverzace. Musí být stabilní, aby se zkratka přepisovala, ne množila. */
    }
}
