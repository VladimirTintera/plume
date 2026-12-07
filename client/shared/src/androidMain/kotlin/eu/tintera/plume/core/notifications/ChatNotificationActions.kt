package eu.tintera.plume.core.notifications

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.graphics.drawable.IconCompat
import eu.tintera.plume.client.R
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.calls.CallQuickReplies
import eu.tintera.plume.core.telegram.CallBack
import eu.tintera.plume.core.telegram.IncomingCall
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.call_back
import eu.tintera.plume.resources.call_decline_with_message
import eu.tintera.plume.resources.call_message
import eu.tintera.plume.resources.notification_mark_read
import eu.tintera.plume.resources.notification_mute_hour
import eu.tintera.plume.resources.notification_reply
import org.jetbrains.compose.resources.getString

/**
 * Akce v notifikacích chatu a hovoru (Odpovědět, Přečteno, Zavolat zpět, Ztlumit, Odmítnout se
 * zprávou) pro účet [slot].
 */
internal class ChatNotificationActions(private val context: Context, private val slot: AccountSlot) {

    /**
     * Akce „Odpovědět" s polem na text.
     *
     * `PendingIntent` musí být **MUTABLE** — systém do něj vkládá napsaný text; s IMMUTABLE by
     * příjemce dostal prázdné výsledky. Sémantika `REPLY` a `showsUserInterface = false` říkají
     * hodinkám a Android Auto, že jde o odpověď bez otevření aplikace.
     */
    suspend fun replyAction(groupId: Int, chatId: Long, replyToMessageId: Long?, topicId: Int?): NotificationCompat.Action? {
        val intent = NotificationIntents.reply(
            context,
            slot = slot,
            groupId = groupId,
            chatId = chatId,
            replyToMessageId = replyToMessageId,
            topicId = topicId,
        )
        val label = getString(Res.string.notification_reply)
        val input = RemoteInput.Builder(NotificationIntents.KEY_REPLY_TEXT)
            .setLabel(label)
            .build()
        return NotificationCompat.Action.Builder(
            IconCompat.createWithResource(context, R.drawable.ic_notification_reply),
            label,
            intent,
        )
            .addRemoteInput(input)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            // Chytré návrhy odpovědí od systému (Android 10+) a na hodinkách.
            .setAllowGeneratedReplies(true)
            .build()
    }

    /**
     * Akce „Označit jako přečtené". Nabízí se vždycky, i v kanálu — číst jde všude.
     *
     * Sémantika `MARK_AS_READ` a `showsUserInterface = false`: hodinky a Android Auto ji pak
     * nabídnou jako přečtení, ne jako obecné tlačítko, a systém kvůli ní neodemyká obrazovku.
     */
    suspend fun markReadAction(groupId: Int, chatId: Long, messageId: Long?): NotificationCompat.Action =
        NotificationCompat.Action.Builder(
            IconCompat.createWithResource(context, R.drawable.ic_notification_mark_read),
            getString(Res.string.notification_mark_read),
            NotificationIntents.markRead(context, slot = slot, groupId = groupId, chatId = chatId, messageId = messageId),
        )
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()

    /**
     * Akce „Zavolat zpět" u zmeškaného hovoru. Otevírá aplikaci (`showsUserInterface`): hovor
     * chce dotaz na mikrofon a aplikaci v popředí, viz [NotificationIntents.callBack]. Sémantika
     * `CALL` pro hodinky a Android Auto.
     */
    suspend fun callBackAction(groupId: Int, chatId: Long, callBack: CallBack): NotificationCompat.Action? {
        val intent = NotificationIntents.callBack(
            context,
            slot = slot,
            groupId = groupId,
            chatId = chatId,
            userId = callBack.userId,
            isVideo = callBack.isVideo,
        ) ?: return null
        return NotificationCompat.Action.Builder(
            IconCompat.createWithResource(context, R.drawable.ic_notification_call),
            getString(Res.string.call_back),
            intent,
        )
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_CALL)
            .setShowsUserInterface(true)
            .build()
    }

    /**
     * Akce „Ztlumit na hodinu". Sémantika `MUTE` pro hodinky a Android Auto.
     */
    suspend fun muteAction(groupId: Int, chatId: Long): NotificationCompat.Action =
        NotificationCompat.Action.Builder(
            IconCompat.createWithResource(context, R.drawable.ic_notification_mute),
            getString(Res.string.notification_mute_hour),
            NotificationIntents.mute(context, slot = slot, groupId = groupId, chatId = chatId),
        )
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MUTE)
            .setShowsUserInterface(false)
            .build()

    /**
     * Akce „Odmítnout se zprávou" u příchozího hovoru: pole na text a hotové odpovědi jako volby
     * (`setChoices`, systém je ukáže jako čipy nad klávesnicí). Hovor odmítne a větu pošle
     * volajícímu bez otevření aplikace; notifikaci pak stáhne TDLib s koncem hovoru.
     */
    suspend fun declineWithMessageAction(call: IncomingCall): NotificationCompat.Action {
        val choices = CallQuickReplies.map { getString(it) }.toTypedArray<CharSequence>()
        val input = RemoteInput.Builder(NotificationIntents.KEY_REPLY_TEXT)
            .setLabel(getString(Res.string.call_decline_with_message))
            .setChoices(choices)
            .build()
        return NotificationCompat.Action.Builder(
            IconCompat.createWithResource(context, R.drawable.ic_notification_reply),
            // Krátce, jako tlačítko na obrazovce hovoru: „Odmítnout se zprávou" se v řadě
            // tlačítek `CallStyle` vedle Odmítnout a Přijmout ořízlo na „Odmít…" (emulátor,
            // Android 16). Celá věta zůstává jako nápověda pole.
            getString(Res.string.call_message),
            NotificationIntents.declineCallWithMessage(context, slot, call.groupId, call.chatId, call.callId, call.isVideo),
        )
            .addRemoteInput(input)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            .build()
    }
}
