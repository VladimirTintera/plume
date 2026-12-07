package eu.tintera.plume.core.notifications

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import co.touchlab.kermit.Logger
import eu.tintera.plume.client.R
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.notifications.NotificationPresenter.Conversation
import eu.tintera.plume.core.share.bookmarkIcon
import eu.tintera.plume.core.share.conversationShortcut
import eu.tintera.plume.core.share.pushConversationShortcut
import eu.tintera.plume.core.share.shortcutLabel
import eu.tintera.plume.core.telegram.dismissUpTo
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.notification_self_name
import org.jetbrains.compose.resources.getString

/**
 * Notifikace chatu: jak vypadá (`MessagingStyle`, zkratka konverzace, bublina, akce) a její
 * vydání. Řádky skládá [NotificationPresenter]; tady se z nich jen staví a ukazuje.
 */
internal class ConversationNotifications(
    private val context: Context,
    private val slot: AccountSlot,
    private val tag: String?,
    private val manager: NotificationManagerCompat,
    private val accountName: suspend () -> String?,
    private val callsSupported: Boolean,
    private val images: NotificationImages,
    private val actions: ChatNotificationActions,
) {

    private val logger = Logger.withTag("Notifications")

    suspend fun show(groupId: Int, conversation: Conversation, silent: Boolean) {
        // Od Androidu 13 je POST_NOTIFICATIONS běhové oprávnění. Bez kontroly by `notify`
        // tiše selhalo a nebylo by poznat proč.
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED

        if (!granted) {
            logger.d { "Notifikace se nezobrazí — chybí oprávnění POST_NOTIFICATIONS." }
            return
        }

        // Jméno odesílatele vyplňuje TDLib jen tam, kde není totožné s chatem — tedy ve
        // skupinách. Jeho přítomnost je proto spolehlivější příznak skupiny než cokoli,
        // co bychom dopočítávali z id chatu.
        val isGroup = conversation.lines.any { !it.isOwn && it.sender != null }

        // S víc účty nese jméno konverzace i účet („Notifikator · VT2"). Podtext (`setSubText`)
        // konverzační notifikace nekreslí, ve skupině ani rozbalená, a jméno konverzace bere
        // Android 11+ ze zkratky (`publishShortcut`), ne z `conversationTitle` — ověřeno na
        // Pixelu 5 (Android 14). Do `conversationTitle` jde účet pro starší Android bez zkratek.
        val account = accountName()
        if (conversation.isLocked) return showLocked(groupId, conversation, silent, account)
        val style = NotificationCompat.MessagingStyle(Person.Builder().setName(getString(Res.string.notification_self_name)).build())
            .setGroupConversation(isGroup)
            // V soukromém chatu je název chatu totéž co jméno odesílatele u každého řádku —
            // vypsat ho i do hlavičky by ho zdvojilo. Účet se tam ale vejít musí.
            .setConversationTitle(
                when {
                    account != null -> shortcutLabel(conversation.title, account)
                    isGroup -> conversation.title
                    else -> null
                },
            )

        conversation.lines.forEach { line ->
            val message = NotificationCompat.MessagingStyle.Message(
                line.text,
                line.timestampMs,
                // `null` = uživatel sám (`MessagingStyle` ho kreslí jako „Já").
                if (line.isOwn) null else Person.Builder()
                    .setName(line.sender ?: conversation.title)
                    // Profilovka u řádku jen ve SKUPINĚ. V soukromém chatu je to tatáž fotka,
                    // kterou nese ikona konverzace — dvě stejné fotky v jedné notifikaci nad
                    // sebou nic nepřidají, jen zabírají místo.
                    .setIcon(line.icon.takeIf { isGroup })
                    .build(),
            )
            // Fotka se ukáže přímo v řádku; text zůstává jako popisek a záloha pro čtenáře
            // notifikací, kteří obrázky nekreslí.
            line.image?.let { message.setData(IMAGE_MIME_TYPE, it) }
            style.addMessage(message)
            // Popisek jako řádek POD obrázkem, jako v bublině. Bez obrázku ho nese text řádku.
            if (line.image != null && line.imageCaption != null) {
                style.addMessage(line.imageCaption, line.timestampMs, message.person)
            }
        }

        val built = NotificationCompat.Builder(context, soundChannelId(context, slot, conversation.channel, conversation.sound, account))
            .setSmallIcon(R.drawable.ic_notification)
            // Velká ikona je záloha. U `MessagingStyle` si ji Android bere ze ZKRATKY (viz
            // `publishShortcut`) a tuhle ignoruje — uplatní se, jen když se zkratku nepodaří
            // publikovat.
            .setLargeIcon(images.avatarBitmap(conversation.avatarPath))
            // Bez zkratky není notifikace „konverzace": Android pak do velkého kruhu dosadí
            // ikonu aplikace a notifikace skončí mimo sekci konverzací.
            .setShortcutId(publishShortcut(conversation, account))
            .setStyle(style)
            // Bublina (Android 11+): konverzace v plovoucím okně (`BubbleShell`). Jestli se
            // nabídne, rozhoduje uživatel v systému (u aplikace / konverzace); aplikace ji jen
            // umožní. Sama se nerozbalí a notifikaci nepotlačí — bublina je volba, ne výchozí stav.
            .setBubbleMetadata(bubbleMetadata(groupId, conversation))
            // Podle kategorie se řídí výjimka „zprávy" v režimu Nerušit; čtou ji i aplikace,
            // které notifikace třídí (hodinky, LED).
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            // Systém si titulek a text doplní z `MessagingStyle`, ticker ne — a starší čtenáři
            // notifikací berou text právě odsud.
            .setTicker(conversation.lines.lastOrNull()?.let { "${it.sender ?: conversation.title}: ${it.text}" })
            .setSubText(account)
            .setSilent(silent)
            .setAutoCancel(true)
            .apply {
                // Zmeškaný hovor: zavolat zpátky je to, co uživatel nejspíš chce, proto první.
                // Řídí se nejnovějším zmeškaným hovorem v notifikaci, i když po něm přišla
                // zpráva („zavolej mi") — dokud ho TDLib neodebere, platí.
                val callBack = conversation.lines.lastOrNull { it.callBack != null }?.callBack?.takeIf { callsSupported }
                callBack?.let { actions.callBackAction(groupId, conversation.chatId, it)?.let(::addAction) }
                if (conversation.canReply) {
                    // Ve skupině odpověď cituje nejnovější zprávu z notifikace, jako oficiální
                    // klient: bez citace by nebylo poznat, komu z více lidí se odpovídá.
                    // V soukromém chatu je to jasné a citace by byla šum.
                    val quoted = if (isGroup) conversation.lines.lastOrNull { !it.isOwn && it.messageId != null }?.messageId else null
                    actions.replyAction(groupId, conversation.chatId, quoted, conversation.topicId)?.let(::addAction)
                }
                // Pořadí akcí: (zavolat zpět,) odpověď, přečtení, ztlumení — od nejčastější.
                // Android jich ukáže nejvýš tři, víc jich tedy být nesmí: se „Zavolat zpět"
                // ztlumení odpadne (zmeškaný hovor je soukromý chat, ztlumit jde v aplikaci).
                addAction(
                    actions.markReadAction(
                        groupId = groupId,
                        chatId = conversation.chatId,
                        messageId = conversation.lines.lastOrNull { !it.isOwn && it.messageId != null }?.messageId,
                    ),
                )
                if (conversation.canMute && callBack == null) addAction(actions.muteAction(groupId, conversation.chatId))
            }
            .setContentIntent(
                NotificationIntents.openChat(
                    context = context,
                    slot = slot,
                    notificationId = groupId,
                    chatId = conversation.chatId,
                    topicId = conversation.topicId,
                ),
            )
            // Odhrnutí řekne TDLib i presenteru, že notifikace je pryč ([dismissed]). Jinak se
            // odhrnuté zprávy s další zprávou téhož chatu vrátily do notifikace.
            .setDeleteIntent(
                NotificationIntents.dismiss(
                    context = context,
                    slot = slot,
                    groupId = groupId,
                    chatId = conversation.chatId,
                    maxNotificationId = dismissUpTo(conversation.lines.map { it.notificationId }),
                ),
            )
            .build()

        logger.d { "Zobrazuji $groupId: ${conversation.lines.size} zpráv z ${conversation.chatId}." }
        manager.notify(tag, groupId, built)
    }

    /**
     * Notifikace ze zamčeného chatu: jen „Zamčený chat — Nová zpráva" (texty začernil už `core`).
     * Bez `MessagingStyle` a zkratky — z nich systém skládá konverzaci se jménem a fotkou,
     * nabízí ji v Direct Share a Android Auto by ji přečetl nahlas. Bez bubliny a bez akcí
     * (Odpovědět i Přečteno by šlo bez PINu). Ťuknutí otevře chat přes bránu s PINem.
     */
    private suspend fun showLocked(groupId: Int, conversation: Conversation, silent: Boolean, account: String?) {
        val last = conversation.lines.lastOrNull() ?: return
        val built = NotificationCompat.Builder(context, soundChannelId(context, slot, conversation.channel, conversation.sound, account))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(conversation.title)
            .setContentText(last.text)
            .setNumber(conversation.lines.size)
            .setSubText(account)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            // Na zamykací obrazovce se neukáže nic víc než na liště; jméno chatu tam stejně není.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setSilent(silent)
            .setAutoCancel(true)
            .setContentIntent(
                NotificationIntents.openChat(
                    context = context,
                    slot = slot,
                    notificationId = groupId,
                    chatId = conversation.chatId,
                    topicId = null,
                ),
            )
            .setDeleteIntent(
                NotificationIntents.dismiss(
                    context = context,
                    slot = slot,
                    groupId = groupId,
                    chatId = conversation.chatId,
                    maxNotificationId = dismissUpTo(conversation.lines.map { it.notificationId }),
                ),
            )
            .build()
        manager.notify(tag, groupId, built)
    }

    /**
     * Bublina konverzace; `null` pod Androidem 11 a bez ikony. Ikona je fotka chatu, jako velký
     * kruh notifikace (`avatarBitmap`) — bez ní by všechny bubliny vypadaly stejně.
     */
    private fun bubbleMetadata(groupId: Int, conversation: Conversation): NotificationCompat.BubbleMetadata? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val icon = images.avatarBitmap(conversation.avatarPath)?.let(IconCompat::createWithAdaptiveBitmap)
            ?: IconCompat.createWithResource(context, R.drawable.ic_notification)
        return NotificationCompat.BubbleMetadata.Builder(
            NotificationIntents.bubble(context, slot, groupId, conversation.chatId),
            icon,
        )
            .setDesiredHeight(BUBBLE_HEIGHT_DP)
            .build()
    }

    /**
     * Zkratka konverzace. Vrací její id, nebo `null`, když se ji nepodařilo publikovat.
     *
     * **Tohle je to, odkud Android bere velký kruh v notifikaci.** `setLargeIcon` u `MessagingStyle`
     * ignoruje; bez zkratky notifikaci nepovažuje za konverzaci a do kruhu dosadí ikonu aplikace.
     * Tak vznikly dvě ikony naráz: panáček nahoře a profilovka u řádku.
     *
     * Zkratka musí být **dlouhověká** (`setLongLived`) — jinak ji systém po čase zahodí a velký
     * kruh se u starších notifikací vrátí k ikoně aplikace. Zároveň se objeví v nabídce po
     * podržení ikony aplikace, což je záměr: přesně takhle to dělá Telegram i Messages.
     *
     * `pushDynamicShortcut` sám hlídá systémový strop na počet zkratek a nejstarší odsouvá,
     * takže se tu nic nepočítá.
     */
    private fun publishShortcut(conversation: Conversation, account: String?): String? {
        // Tatáž zkratka slouží i sdílení (Direct Share), viz `conversationShortcut`. Z jejího
        // názvu bere Android jméno konverzace, takže v něm je i účet ([shortcutLabel]).
        val shortcut = conversationShortcut(
            context = context,
            slot = slot,
            chatId = conversation.chatId,
            title = shortcutLabel(conversation.title, account),
            photo = if (conversation.isSavedMessages) bookmarkIcon(context) else images.avatarIcon(conversation.avatarPath),
        ) ?: return null
        return shortcut.id.takeIf { pushConversationShortcut(context, shortcut) }
    }

    private companion object {
        const val IMAGE_MIME_TYPE = "image/jpeg"
    }
}


/** Výška bubliny konverzace; systém ji smí zmenšit, když se nevejde. */
private const val BUBBLE_HEIGHT_DP = 600
