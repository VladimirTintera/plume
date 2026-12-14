package eu.tintera.plume.features.conversation

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.AiTextRepository
import eu.tintera.plume.core.telegram.CompositionDefaults
import eu.tintera.plume.core.telegram.TextStyleOption
import eu.tintera.plume.core.telegram.localizedLanguageName
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.rewrite_defaults_chip
import eu.tintera.plume.resources.rewrite_defaults_clear
import eu.tintera.plume.resources.rewrite_defaults_emoji
import eu.tintera.plume.resources.rewrite_defaults_failed
import eu.tintera.plume.resources.rewrite_defaults_fix
import eu.tintera.plume.resources.rewrite_defaults_save
import eu.tintera.plume.resources.rewrite_defaults_translate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Výchozí úprava textu v chatu (`Chat.textCompositionParameters`, TDLib 1.8.71) pro sheet přepisu:
 * server si ji pamatuje pro účet, takže „jako obvykle" platí na všech zařízeních.
 *
 * **Nic se neposílá samo**: výchozí úprava se jen nabídne prvním čipem a přepíše až na ťuknutí,
 * a uloží se jen výslovným „Používat v tomto chatu" — text jde na server jen na pokyn uživatele.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatCompositionDefaults(private val aiText: AiTextRepository, private val scope: CoroutineScope) {
    private val logger = Logger.withTag("DraftRewrite")
    private val chatId = MutableStateFlow<Long?>(null)

    /** Výchozí úprava otevřeného chatu; `null` = žádná, nebo tajný chat (tam server nesmí). */
    val defaults: StateFlow<CompositionDefaults?> = chatId
        .flatMapLatest { id -> if (id == null) flowOf(null) else aiText.compositionDefaults(id) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    private val _notice = MutableStateFlow<UiText?>(null)

    /** Proč se uložení nepovedlo; `null` = nic. */
    val notice: StateFlow<UiText?> = _notice.asStateFlow()

    /** Chat, ve kterém se píše; `null` = server se nesmí použít (tajný chat). */
    fun bind(chatId: Long?) {
        this.chatId.value = chatId
    }

    /** Uloží volbu jako výchozí pro chat; [CompositionDefaults] `null` ji zruší. */
    fun save(defaults: CompositionDefaults?) {
        val id = chatId.value ?: return
        scope.launch {
            aiText.setCompositionDefaults(id, defaults)
                .onSuccess { _notice.value = null }
                .onFailure { failure ->
                    logger.w(failure) { "Výchozí úpravu textu chatu $id se nepodařilo uložit" }
                    _notice.value = failure.userMessage(Res.string.rewrite_defaults_failed)
                }
        }
    }
}

/** Volba přepisu jako výchozí úprava chatu; `null` u voleb v telefonu (ty server neuloží). */
internal fun RewriteChoice.asDefaults(): CompositionDefaults? = when (this) {
    RewriteChoice.ServerFix -> CompositionDefaults(fixText = true)
    is RewriteChoice.ServerStyle -> CompositionDefaults(styleName = style.name)
    is RewriteChoice.ServerTranslate -> CompositionDefaults(translateTo = languageCode)
    RewriteChoice.ServerEmoji -> CompositionDefaults(addEmojis = true)
    is RewriteChoice.ServerDefaults -> defaults
    is RewriteChoice.Local, is RewriteChoice.LocalTranslate -> null
}

/** Čip „Jako obvykle: …" — první v řadě Telegram AI, když chat výchozí úpravu má. */
@Composable
internal fun DefaultsChip(defaults: CompositionDefaults, styles: List<TextStyleOption>, selected: Boolean, onClick: () -> Unit) {
    val parts = buildList {
        if (defaults.fixText) add(stringResource(Res.string.rewrite_defaults_fix))
        defaults.translateTo.takeIf { it.isNotEmpty() }?.let { code ->
            add(stringResource(Res.string.rewrite_defaults_translate, localizedLanguageName(code) ?: code))
        }
        // Styl od jiného klienta, který tenhle účet nemá v nabídce, se ukáže aspoň jménem.
        defaults.styleName.takeIf { it.isNotEmpty() }?.let { name -> add(styles.firstOrNull { it.name == name }?.title ?: name) }
        if (defaults.addEmojis) add(stringResource(Res.string.rewrite_defaults_emoji))
    }
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(stringResource(Res.string.rewrite_defaults_chip, parts.joinToString(" · "))) },
        shapes = FilterChipDefaults.shapes(),
    )
}

/**
 * Pod výsledkem přepisu od serveru: „Používat v tomto chatu" uloží volbu jako výchozí, a když už
 * výchozí je, „Nepoužívat v tomto chatu" ji zruší. U přepisu v telefonu nic — server ho neuloží.
 */
@Composable
internal fun ChatDefaultsAction(choice: RewriteChoice?, chatDefaults: ChatCompositionDefaults) {
    val current by chatDefaults.defaults.collectAsStateWithLifecycle()
    val notice by chatDefaults.notice.collectAsStateWithLifecycle()
    val chosen = choice?.asDefaults() ?: return
    if (chosen == current) {
        TextButton(onClick = { chatDefaults.save(null) }, shapes = ButtonDefaults.shapes()) {
            Text(stringResource(Res.string.rewrite_defaults_clear))
        }
    } else {
        TextButton(onClick = { chatDefaults.save(chosen) }, shapes = ButtonDefaults.shapes()) {
            Text(stringResource(Res.string.rewrite_defaults_save))
        }
    }
    notice?.let { Text(it.resolve(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
}
