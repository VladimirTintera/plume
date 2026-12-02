package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.navigation.ChatTarget
import androidx.compose.foundation.layout.Box
import eu.tintera.plume.resources.clear_history_all_topic_text
import eu.tintera.plume.resources.clear_history_all_text
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.core.ui.ConfirmDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import eu.tintera.plume.core.telegram.ClearHistoryRights
import eu.tintera.plume.core.telegram.WriteAccess
import eu.tintera.plume.core.ui.ExpressiveMenu
import eu.tintera.plume.core.ui.MenuAction
import eu.tintera.plume.core.ui.submenuAction
import eu.tintera.plume.features.chats.MUTE_OPTIONS
import eu.tintera.plume.resources.menu_more
import eu.tintera.plume.resources.more_horiz_24dp
import eu.tintera.plume.resources.snooze_24dp
import eu.tintera.plume.features.chats.ChatDeleteSheet
import eu.tintera.plume.features.profile.ChatActionGroups
import eu.tintera.plume.features.profile.ChatActions
import eu.tintera.plume.features.profile.ChatActionsHost
import eu.tintera.plume.features.profile.ChatActionsViewModel
import eu.tintera.plume.features.profile.chatActionsViewModel
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.chat_24dp
import eu.tintera.plume.resources.chats_action_delete
import eu.tintera.plume.resources.conversation_switch_chat
import eu.tintera.plume.resources.conversation_switch_chat_hint
import eu.tintera.plume.resources.clear_history
import eu.tintera.plume.resources.delete_sweep_24dp
import eu.tintera.plume.resources.chats_action_report
import eu.tintera.plume.resources.chats_delete_report
import eu.tintera.plume.resources.conversation_jump_to_date
import eu.tintera.plume.resources.chat_insights_title
import eu.tintera.plume.resources.chat_places_title
import eu.tintera.plume.resources.chat_export_title
import eu.tintera.plume.features.chatexport.ChatExportIcon
import eu.tintera.plume.resources.location_on_24dp
import eu.tintera.plume.resources.bar_chart_24dp
import eu.tintera.plume.resources.conversation_search
import eu.tintera.plume.resources.delete_24dp
import eu.tintera.plume.resources.event_24dp
import eu.tintera.plume.resources.flag_24dp
import eu.tintera.plume.resources.forum_24dp
import eu.tintera.plume.resources.lock_open_24dp
import eu.tintera.plume.resources.logout_24dp
import eu.tintera.plume.resources.more_vert_24dp
import eu.tintera.plume.resources.notifications_24dp
import eu.tintera.plume.resources.notifications_off_24dp
import eu.tintera.plume.resources.profile_leave_channel
import eu.tintera.plume.resources.profile_leave_group
import eu.tintera.plume.resources.profile_more
import eu.tintera.plume.resources.profile_mute
import eu.tintera.plume.resources.profile_unmute
import eu.tintera.plume.resources.saved_view_as_chats
import eu.tintera.plume.resources.forum_view_as_topics
import eu.tintera.plume.resources.search_24dp
import eu.tintera.plume.resources.secret_chat_close
import eu.tintera.plume.resources.secret_chat_close_text
import eu.tintera.plume.resources.secret_chat_close_title
import eu.tintera.plume.resources.summarize_24dp
import eu.tintera.plume.resources.summary_action
import eu.tintera.plume.resources.translate_24dp
import eu.tintera.plume.resources.history_24dp
import eu.tintera.plume.resources.on_this_day_show_again
import eu.tintera.plume.resources.chat_translate
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * ⋮ v hlavičce konverzace: všechno kromě hovoru (ten je v liště, `ConversationCallButtons`).
 *
 * Dvě úrovně, jako nabídka nad zprávou. **Nahoře** je, kvůli čemu se ⋮ v chatu otevírá:
 * přepnutí na jiný chat (otevře přepínač pod šipkou zpět), práce s obsahem (hledat, přejít na
 * datum, shrnout, Uložené po chatech), ztlumení s výběrem doby a běžné akce nad chatem (úprava,
 * přidat členy), pak řádek „Další" a nakonec nevratné akce v chybové barvě — vymazat historii,
 * ukončit tajný chat, smazat chat / opustit skupinu nebo kanál. Mazání se nehledá, zůstává nahoře.
 * **Pod „Další"** jsou akce, které se dělají jednou za čas ([ChatActionGroups.secondary]: odkaz,
 * QR kód, sdílet kontakt, tajný chat, plocha, návrhy, kontakt) a nahlášení se zablokováním.
 * Nahlášení a smazání sem přešly z ⋮ profilu: týkají se konverzace, ne člověka, a v profilu
 * otevřeném z cizí zprávy ve skupině nedávaly smysl.
 *
 * [showsContent] je `false` u prázdného chatu s botem (je to jeho profil) a u skrytého obsahu —
 * pak není co hledat ani shrnout. Ve vlákně a tématu zůstávají jen akce nad obsahem; ztlumení
 * i smazání by se týkaly celého chatu, ne toho, co hlavička ukazuje.
 *
 * Ve vlastní funkci a souboru, ne v `ConversationScreen`: ta je v dexu na hraně (CLAUDE.md, Gotchas).
 */
@Composable
internal fun ConversationMenu(
    state: ConversationState,
    viewModel: ConversationViewModel,
    showsContent: Boolean,
    /** Shrnutí modelem v zařízení; `null`, když tu není. */
    onSummary: (() -> Unit)?,
    /** Uložené zprávy po zdrojových chatech; `null` mimo celé Uložené zprávy. */
    onViewAsChats: (() -> Unit)?,
    /** Skupina s tématy jako seznam témat; `null` mimo celou skupinu s tématy. */
    onViewAsTopics: (() -> Unit)?,
    /** Rychlý přepínač chatů pod šipkou zpět; `null`, když není na co přepnout. */
    onSwitchChat: (() -> Unit)?,
    /** „Přejít na datum": kalendář zpráv; `null` = konverzace bez kalendáře. */
    onOpenCalendar: (() -> Unit)?,
    /** „Statistika chatu"; `null` = vlákno nebo téma. */
    onOpenInsights: (() -> Unit)?,
    /** „Místa v chatu"; `null` = vlákno nebo téma. */
    onOpenPlaces: (() -> Unit)?,
    /** „Exportovat chat" v Další; `null` = vlákno nebo téma. */
    onOpenExport: (() -> Unit)?,
    /** Akce nad chatem → Sdílet kontakt: výběr chatů, do kterých ho poslat. */
    onShareContact: (userId: Long) -> Unit,
    /** Akce nad chatem → Přidat členy / odběratele. */
    onAddMembers: () -> Unit,
    /** Akce nad chatem → Upravit (úprava chatu). */
    onEditChat: () -> Unit,
    /**
     * Akce nad chatem. Hotový zvenku, ne `chatActionsViewModel` tady: nabídka se vedle bočního
     * panelu skládá v jeho kompozici (`PaneBand`) a dostala by jinou instanci.
     */
    chatActions: ChatActionsViewModel,
) {
    val info = state.info
    val wholeChat = info != null && !state.narrowed && !info.isSavedMessages
    // Akce nad chatem (odkaz, kontakt, blokování…) jen u celého chatu, jako ztlumení a smazání:
    // ve vlákně nebo tématu hlavička ukazuje jeho kus, ne chat.
    if (wholeChat) {
        ChatActions(
            viewModel = chatActions,
            onShareContact = onShareContact,
            onAddMembers = onAddMembers,
            // Vedle konverzace nemá profil vlastní lištu s tužkou — úprava je tady.
            onEdit = onEditChat,
            // Hovor je v liště vedle (`ConversationCallButtons`), v nabídce podruhé ne.
            onCall = null,
        ) { groups ->
            ConversationMenuContent(state, viewModel, showsContent, onSummary, onViewAsChats, onViewAsTopics, onSwitchChat, onOpenCalendar, onOpenInsights, onOpenPlaces, onOpenExport, groups)
        }
    } else {
        ConversationMenuContent(state, viewModel, showsContent, onSummary, onViewAsChats, onViewAsTopics, onSwitchChat, onOpenCalendar, onOpenInsights, onOpenPlaces, onOpenExport, ChatActionGroups.Empty)
    }
}

@Composable
private fun ConversationMenuContent(
    state: ConversationState,
    viewModel: ConversationViewModel,
    showsContent: Boolean,
    onSummary: (() -> Unit)?,
    onViewAsChats: (() -> Unit)?,
    onViewAsTopics: (() -> Unit)?,
    onSwitchChat: (() -> Unit)?,
    onOpenCalendar: (() -> Unit)?,
    onOpenInsights: (() -> Unit)?,
    onOpenPlaces: (() -> Unit)?,
    onOpenExport: (() -> Unit)?,
    chatActions: ChatActionGroups,
) {
    val info = state.info
    val wholeChat = info != null && !state.narrowed && !info.isSavedMessages
    val isPrivate = info != null && !info.isGroup && !info.isChannel
    // Odejít jde jen odtud, kde uživatel je — chat otevřený z hledání ho ještě nemá.
    val canDeleteOrLeave = wholeChat && (isPrivate || (!info.canJoin && info.writeAccess != WriteAccess.NotMember))
    val canCloseSecret = wholeChat && info.isSecret && info.writeAccess != WriteAccess.SecretClosed
    val muted = state.muted.takeIf { wholeChat }
    val spam = state.spam

    var expanded by remember { mutableStateOf(false) }
    var confirmCloseSecret by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var clearHistory by rememberSaveable { mutableStateOf(false) }
    val inOwnTopic = state.inOwnTopic
    val clearRights = state.clearHistoryRights()
    val onThisDayHidden by viewModel.onThisDayHiddenHere.collectAsStateWithLifecycle()

    val groups = listOf(
        // Přepnutí je pohyb mezi chaty, ne práce s tímhle, proto skupina sama. Je tu hlavně kvůli
        // tomu, že podržení šipky nikdo nenajde: nápověda pod položkou tu cestu prozradí
        // a nabídka se otevře pod šipkou, ne tady.
        listOfNotNull(
            onSwitchChat?.let {
                MenuAction(
                    stringResource(Res.string.conversation_switch_chat),
                    Res.drawable.chat_24dp,
                    supporting = stringResource(Res.string.conversation_switch_chat_hint),
                    onClick = it,
                )
            },
        ),
        listOfNotNull(
            if (showsContent) {
                MenuAction(stringResource(Res.string.conversation_search), Res.drawable.search_24dp, onClick = viewModel::openSearch)
            } else {
                null
            },
            // Skok na den i odtud, ne jen z hledání a předělu: kdo hledá „co bylo v březnu“,
            // nemá na co ťuknout, dokud k březnu nedoroluje. Otevře kalendář s počty zpráv po
            // dnech — vidět, kdy se psalo, je při hledání dne polovina práce.
            if (showsContent && viewModel.canJumpToDate && onOpenCalendar != null) {
                MenuAction(stringResource(Res.string.conversation_jump_to_date), Res.drawable.event_24dp, onClick = onOpenCalendar)
            } else {
                null
            },
            // Skrytý pruh „Před rokem" zpátky: ve skrytém chatu pruh není, takže ani jeho ⋮.
            // Vedle kalendáře — obojí je cesta do minulosti chatu.
            if (showsContent && viewModel.canJumpToDate && onThisDayHidden) {
                MenuAction(stringResource(Res.string.on_this_day_show_again), Res.drawable.history_24dp, onClick = viewModel::showOnThisDayAgain)
            } else {
                null
            },
            // Statistika vedle kalendáře: obojí je pohled na historii chatu jako celek.
            if (showsContent && onOpenInsights != null) {
                MenuAction(stringResource(Res.string.chat_insights_title), Res.drawable.bar_chart_24dp, onClick = onOpenInsights)
            } else {
                null
            },
            if (showsContent && onOpenPlaces != null) {
                MenuAction(stringResource(Res.string.chat_places_title), Res.drawable.location_on_24dp, onClick = onOpenPlaces)
            } else {
                null
            },
            if (showsContent && onSummary != null) {
                MenuAction(stringResource(Res.string.summary_action), Res.drawable.summarize_24dp, onClick = onSummary)
            } else {
                null
            },
            // Překlad celého chatu v telefonu; zapnutý se vypíná křížkem v pruhu nad konverzací.
            if (showsContent && viewModel.canTranslateChat && state.chatTranslation == null) {
                MenuAction(stringResource(Res.string.chat_translate), Res.drawable.translate_24dp, onClick = viewModel::translateChat)
            } else {
                null
            },
            onViewAsChats?.let { MenuAction(stringResource(Res.string.saved_view_as_chats), Res.drawable.forum_24dp, onClick = it) },
            onViewAsTopics?.let { MenuAction(stringResource(Res.string.forum_view_as_topics), Res.drawable.forum_24dp, onClick = { viewModel.viewAsTopics(it) }) },
        ),
        // Ztlumení s výběrem doby (jako v seznamu chatů a v profilu); zapnout zvuk jedním ťuknutím.
        listOfNotNull(muted?.let { muteAction(it, viewModel) }) + chatActions.main,
        // „Další": co se dělá jednou za čas. Nahlášení se ptá na důvod (průvodce); jen u spamového
        // action baru ho server vezme rovnou jako spam, a pak to popisek řekne. Zablokování
        // k němu patří: obojí je obrana před tím druhým, ne práce s chatem.
        listOfNotNull(
            submenuAction(
                stringResource(Res.string.menu_more),
                Res.drawable.more_horiz_24dp,
                chatActions.secondary + listOf(
                    // Export je práce s historií jako celkem, jen se dělá jednou za čas, proto tady.
                    listOfNotNull(
                        if (showsContent && onOpenExport != null) {
                            MenuAction(stringResource(Res.string.chat_export_title), ChatExportIcon, onClick = onOpenExport)
                        } else {
                            null
                        },
                    ),
                    listOfNotNull(
                        if (wholeChat && spam?.canReport == true) {
                            MenuAction(
                                stringResource(if (spam.reportsSpamDirectly) Res.string.chats_delete_report else Res.string.chats_action_report),
                                Res.drawable.flag_24dp,
                                onClick = viewModel::reportChat,
                            )
                        } else {
                            null
                        },
                    ) + chatActions.block,
                ),
            ),
        ),
        listOfNotNull(
            clearRights?.let {
                MenuAction(
                    stringResource(Res.string.clear_history),
                    Res.drawable.delete_sweep_24dp,
                    destructive = true,
                    onClick = { clearHistory = true },
                )
            },
            if (canCloseSecret) {
                MenuAction(
                    stringResource(Res.string.secret_chat_close),
                    Res.drawable.lock_open_24dp,
                    destructive = true,
                    onClick = { confirmCloseSecret = true },
                )
            } else {
                null
            },
            if (canDeleteOrLeave) {
                MenuAction(
                    stringResource(
                        when {
                            info.isChannel -> Res.string.profile_leave_channel
                            info.isGroup -> Res.string.profile_leave_group
                            else -> Res.string.chats_action_delete
                        },
                    ),
                    if (isPrivate) Res.drawable.delete_24dp else Res.drawable.logout_24dp,
                    destructive = true,
                    onClick = { confirmDelete = true },
                )
            } else {
                null
            },
        ),
    )
    if (groups.all { it.isEmpty() }) return

    Box {
        IconButton(onClick = { expanded = true }, shapes = IconButtonDefaults.shapes()) {
            Icon(painterResource(Res.drawable.more_vert_24dp), contentDescription = stringResource(Res.string.profile_more))
        }
        ExpressiveMenu(expanded = expanded, onDismiss = { expanded = false }, groups = groups)
    }

    if (confirmCloseSecret) {
        ConfirmDialog(
            title = stringResource(Res.string.secret_chat_close_title),
            text = stringResource(Res.string.secret_chat_close_text),
            confirmLabel = stringResource(Res.string.secret_chat_close),
            onConfirm = {
                confirmCloseSecret = false
                viewModel.closeSecretChat()
            },
            onDismiss = { confirmCloseSecret = false },
            icon = Res.drawable.close_24dp,
            destructive = true,
        )
    }
    if (clearHistory && clearRights != null && info != null) {
        ClearHistorySheet(
            rights = clearRights,
            peerName = info.title.takeIf { isPrivate },
            allText = if (inOwnTopic) Res.string.clear_history_all_topic_text else Res.string.clear_history_all_text,
            onConfirm = viewModel::clearHistory,
            onDismiss = { clearHistory = false },
        )
    }
    // Tentýž sheet s volbami proti spamu jako v seznamu chatů — dvě podoby téhož kroku by se rozešly.
    if (confirmDelete && info != null) {
        ChatDeleteSheet(
            isPrivate = isPrivate,
            title = info.title,
            spam = spam,
            onConfirm = { cleanup ->
                confirmDelete = false
                viewModel.deleteOrLeave(cleanup)
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/**
 * Ztlumit jako podnabídka s dobami ([MUTE_OPTIONS], tytéž jako v seznamu chatů a v profilu),
 * ztlumený chat jen „Zapnout zvuk" — vrátit zvuk je jedna volba, ne výběr.
 */
@Composable
private fun muteAction(muted: Boolean, viewModel: ConversationViewModel): MenuAction =
    if (muted) {
        MenuAction(stringResource(Res.string.profile_unmute), Res.drawable.notifications_24dp, onClick = viewModel::toggleMute)
    } else {
        MenuAction(
            stringResource(Res.string.profile_mute),
            Res.drawable.notifications_off_24dp,
            submenu = listOf(
                MUTE_OPTIONS.map { (label, duration) ->
                    MenuAction(
                        stringResource(label),
                        if (duration == null) Res.drawable.notifications_off_24dp else Res.drawable.snooze_24dp,
                        onClick = { viewModel.mute(duration) },
                    )
                },
            ),
            onClick = {},
        )
    }

/**
 * Ořez fotky a hlášky akcí nad chatem z ⋮ ([ChatActionsHost]). Ve vlastní funkci kvůli
 * `ConversationScreen`, která je v dexu na hraně (CLAUDE.md, Gotchas).
 */
@Composable
internal fun ConversationChatActionsHost(viewModel: ConversationViewModel, navigation: ConversationNavigation) {
    ChatActionsHost(
        viewModel = chatActionsViewModel(viewModel.chatId),
        onMessage = viewModel::reportError,
        onOpenChat = { chatId -> navigation.onOpenChat(ChatTarget(chatId)) },
    )
}

/** Téma Uložených zpráv nebo vlákno přímých zpráv kanálu — mají vlastní historii i mazání. */
internal val ConversationState.inOwnTopic: Boolean get() = savedTopicId != null || directTopicId != null

/**
 * Co jde v konverzaci vyprázdnit: celý chat (kde to TDLib dovolí), téma Uložených zpráv a vlákno
 * přímých zpráv kanálu — ty mají vlastní mazání. Vlákno komentářů a téma skupiny ne. Totéž
 * pravidlo pro ⋮ i pro podržení dne v kalendáři zpráv.
 */
internal fun ConversationState.clearHistoryRights(): ClearHistoryRights? {
    val info = info ?: return null
    val wholeChat = !narrowed && !info.isSavedMessages
    return info.clearHistory?.takeIf { wholeChat || inOwnTopic }
}
