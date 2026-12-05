package eu.tintera.plume.features.auth

import androidx.compose.material3.MotionScheme
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import eu.tintera.plume.core.telegram.AuthStage
import eu.tintera.plume.core.telegram.CodeDelivery
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.auth_headline_email
import eu.tintera.plume.resources.auth_headline_email_code
import eu.tintera.plume.resources.auth_support_email_address
import eu.tintera.plume.resources.auth_support_email_code
import eu.tintera.plume.resources.auth_support_email_code_unknown
import eu.tintera.plume.resources.auth_headline_new_password
import eu.tintera.plume.resources.auth_headline_recovery
import eu.tintera.plume.resources.auth_resend_app
import eu.tintera.plume.resources.auth_resend_call
import eu.tintera.plume.resources.auth_resend_other
import eu.tintera.plume.resources.auth_resend_sms
import eu.tintera.plume.resources.auth_support_new_password
import eu.tintera.plume.resources.auth_support_recovery_pending
import eu.tintera.plume.resources.auth_support_recovery_sent
import eu.tintera.plume.resources.auth_headline_code
import eu.tintera.plume.resources.auth_headline_connecting
import eu.tintera.plume.resources.auth_headline_failed
import eu.tintera.plume.resources.auth_headline_logging_out
import eu.tintera.plume.resources.auth_headline_password
import eu.tintera.plume.resources.auth_headline_phone
import eu.tintera.plume.resources.auth_headline_qr
import eu.tintera.plume.resources.auth_headline_ready
import eu.tintera.plume.resources.auth_headline_registration
import eu.tintera.plume.resources.auth_support_code_app
import eu.tintera.plume.resources.auth_support_code_call
import eu.tintera.plume.resources.auth_support_code_caller
import eu.tintera.plume.resources.auth_support_code_fragment
import eu.tintera.plume.resources.auth_support_code_phrase
import eu.tintera.plume.resources.auth_support_code_sms
import eu.tintera.plume.resources.auth_support_code_word
import eu.tintera.plume.resources.auth_support_logging_out
import eu.tintera.plume.resources.auth_support_password_hint
import eu.tintera.plume.resources.auth_support_phone
import eu.tintera.plume.resources.auth_support_qr
import eu.tintera.plume.resources.auth_support_registration
import eu.tintera.plume.resources.alternate_email_24dp
import eu.tintera.plume.resources.error_24dp
import eu.tintera.plume.resources.forum_24dp
import eu.tintera.plume.resources.mail_24dp
import eu.tintera.plume.resources.qr_code_scanner_24dp
import eu.tintera.plume.resources.schedule_24dp
import eu.tintera.plume.resources.smartphone_24dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Rozvržení podle místa, které přihlášení dostane, ne podle natočení zařízení — rozhoduje
 * tvar okna (telefon naležato, okno na ploše, rozložená skládačka, rozdělená obrazovka).
 *
 * **Dva sloupce, když je okno aspoň středně široké a širší než vysoké.** Šířka sama nestačí:
 * tablet nastojato je široký přes 600 dp, a jeden sloupec uprostřed mu sedí líp než dvě úzké
 * poloviny pod sebou nevyužité výšky. Hranice jsou třídy okna M3 (Medium od 600 dp na šířku,
 * nízké okno pod 480 dp na výšku), stejně jako je počítá `WindowSizeClass`.
 *
 * **Na nízkém okně se zmenší tvar, nadpis i okraje.** Telefon naležato má po odečtení lišt kolem
 * 350 dp výšky a uvítací tvar 176 dp s nadpisem `displaySmall` by vzal skoro všechno.
 */
internal data class AuthLayout(val twoPane: Boolean, val compactHeight: Boolean, val height: Dp) {
    val verticalPadding: Dp get() = if (compactHeight) 16.dp else 32.dp
    val shapeGap: Dp get() = if (compactHeight) 16.dp else 24.dp

    /**
     * QR kód ve dvou sloupcích nesmí přerůst výšku okna: je to celý pravý sloupec a kus kódu pod
     * okrajem by se nedal naskenovat. V jednom sloupci se roluje a strop zůstává.
     */
    val qrMaxSize: Dp
        get() = if (twoPane) {
            min(QR_MAX_WIDTH, height - verticalPadding * 2 - QR_ACTIONS_HEIGHT).coerceAtLeast(QR_MIN_WIDTH)
        } else {
            QR_MAX_WIDTH
        }

    companion object {
        fun of(width: Dp, height: Dp) = AuthLayout(
            twoPane = width >= TWO_PANE_MIN_WIDTH && width > height,
            compactHeight = height < COMPACT_HEIGHT,
            height = height,
        )
    }
}

/** Nadpis a věta pod ním, na střed — v jednom sloupci i v levém ze dvou. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StageHeader(shown: AuthView, layout: AuthLayout) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (layout.compactHeight) 8.dp else 16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(shown.headline()),
            style = if (layout.compactHeight) {
                MaterialTheme.typography.headlineLargeEmphasized
            } else {
                MaterialTheme.typography.displaySmallEmphasized
            },
            textAlign = TextAlign.Center,
        )

        shown.supportingText()?.let {
            Text(
                text = it.resolve(),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Fáze přijíždějí zdola a odjíždějí nahoru — přihlášení jde dopředu, takže i pohyb jde jedním
 * směrem. Prolnutí samo by nedalo najevo, že se postoupilo o krok dál.
 */
internal fun phaseTransition(motion: MotionScheme) =
    (slideInVertically(motion.defaultSpatialSpec()) { it / PHASE_SLIDE_FRACTION } + fadeIn(motion.defaultEffectsSpec()))
        .togetherWith(slideOutVertically(motion.fastSpatialSpec()) { -it / PHASE_SLIDE_FRACTION } + fadeOut(motion.fastEffectsSpec()))

/**
 * Krok přihlášení pro uvítací tvar: nese ikonu a zároveň rozhoduje, kdy se tvar proanimuje znovu.
 *
 * Je to hrubší dělení než [AuthStage] schválně. Startovní `Connecting` patří k zadání čísla,
 * protože k němu automat míří — jinak by se tvar hned po náběhu proanimoval podruhé a vypadalo
 * by to jako zadrhnutí.
 */
internal enum class AuthPhase(val icon: DrawableResource) {
    Number(Res.drawable.smartphone_24dp),
    Code(Res.drawable.schedule_24dp),
    Email(Res.drawable.alternate_email_24dp),
    Recovery(Res.drawable.mail_24dp),
    Qr(Res.drawable.qr_code_scanner_24dp),
    Error(Res.drawable.error_24dp),
    Done(Res.drawable.forum_24dp),
}

/**
 * Co obrazovka ukazuje: stav automatu a kroky, které TDLib nezná — obnova hesla a oprava
 * adresy nad čekáním na kód z e-mailu.
 *
 * [key] rozhoduje o animaci. U hesla je to jen krok: maska e-mailu, kterou TDLib pošle novým
 * stavem těsně po žádosti o kód, je pořád tentýž krok — s celým stavem jako klíčem by obsah
 * přijel podruhé ve chvíli, kdy ho uživatel začíná číst. Oprava adresy je krok sama o sobě.
 */
internal data class AuthView(val stage: AuthStage, val step: PasswordStep, val changingEmail: Boolean) {
    val key: Any get() = when {
        stage is AuthStage.WaitPassword -> step
        changingEmail -> EMAIL_CHANGE_KEY
        else -> stage
    }
}

private const val EMAIL_CHANGE_KEY = "email-change"

/**
 * Má krok vpravo formulář? Dva sloupce dávají smysl jen nad ním; bez něj zůstane uvítání
 * a nadpis v jednom sloupci uprostřed i na širokém okně.
 *
 * Při studeném startu na rozloženém Foldu stálo „Connecting" vlevo s uvítacím tvarem a vpravo
 * osamocený `LoadingIndicator` — dva tvary, které se přelévaly vedle sebe přes prázdnou plochu.
 * Stejně prázdný pravý sloupec měla chyba (`Failed`), registrace a `Ready`, které obrazovka
 * dostane ještě během prolnutí do aplikace: kdyby `Ready` přepnulo do dvou sloupců, rozvržení
 * by uprostřed odchodu poskočilo.
 */
internal fun AuthStage.hasForm(): Boolean = when (this) {
    AuthStage.WaitPhoneNumber,
    is AuthStage.WaitCode,
    AuthStage.WaitEmailAddress,
    is AuthStage.WaitEmailCode,
    is AuthStage.WaitPassword,
    is AuthStage.WaitQrConfirmation,
        -> true

    AuthStage.Connecting,
    AuthStage.LoggingOut,
    AuthStage.WaitRegistration,
    is AuthStage.Failed,
    AuthStage.Ready,
        -> false
}

internal fun AuthView.phase(): AuthPhase =
    if (stage is AuthStage.WaitPassword && step != PasswordStep.Password) AuthPhase.Recovery else stage.phase()

internal fun AuthStage.phase(): AuthPhase = when (this) {
    AuthStage.Connecting,
    AuthStage.LoggingOut,
    AuthStage.WaitPhoneNumber,
    AuthStage.WaitRegistration,
        -> AuthPhase.Number

    is AuthStage.WaitCode -> AuthPhase.Code
    AuthStage.WaitEmailAddress, is AuthStage.WaitEmailCode -> AuthPhase.Email
    is AuthStage.WaitPassword -> AuthPhase.Code
    is AuthStage.WaitQrConfirmation -> AuthPhase.Qr
    is AuthStage.Failed -> AuthPhase.Error
    AuthStage.Ready -> AuthPhase.Done
}

internal fun AuthView.headline(): StringResource = when {
    changingEmail -> Res.string.auth_headline_email
    stage !is AuthStage.WaitPassword -> stage.headline()
    step == PasswordStep.RecoveryCode -> Res.string.auth_headline_recovery
    step == PasswordStep.NewPassword -> Res.string.auth_headline_new_password
    else -> stage.headline()
}

internal fun AuthView.supportingText(): UiText? = when {
    changingEmail -> UiText(Res.string.auth_support_email_address)
    stage !is AuthStage.WaitPassword -> stage.supportingText()
    step == PasswordStep.RecoveryCode -> stage.recoveryEmailPattern
        ?.let { UiText(Res.string.auth_support_recovery_sent, it) }
        // Maska dorazí novým stavem až po odeslání kódu; do té doby obecně.
        ?: UiText(Res.string.auth_support_recovery_pending)
    step == PasswordStep.NewPassword -> UiText(Res.string.auth_support_new_password)
    else -> stage.supportingText()
}

private fun AuthStage.headline(): StringResource = when (this) {
    AuthStage.Connecting -> Res.string.auth_headline_connecting
    AuthStage.WaitPhoneNumber -> Res.string.auth_headline_phone
    is AuthStage.WaitCode -> Res.string.auth_headline_code
    AuthStage.WaitEmailAddress -> Res.string.auth_headline_email
    is AuthStage.WaitEmailCode -> Res.string.auth_headline_email_code
    is AuthStage.WaitPassword -> Res.string.auth_headline_password
    is AuthStage.WaitQrConfirmation -> Res.string.auth_headline_qr
    AuthStage.WaitRegistration -> Res.string.auth_headline_registration
    AuthStage.Ready -> Res.string.auth_headline_ready
    AuthStage.LoggingOut -> Res.string.auth_headline_logging_out
    is AuthStage.Failed -> Res.string.auth_headline_failed
}

private fun AuthStage.supportingText(): UiText? = when (this) {
    AuthStage.WaitPhoneNumber -> UiText(Res.string.auth_support_phone)
    is AuthStage.WaitCode -> UiText(code.delivery.supportingText())
    AuthStage.WaitEmailAddress -> UiText(Res.string.auth_support_email_address)
    is AuthStage.WaitEmailCode -> emailPattern
        ?.let { UiText(Res.string.auth_support_email_code, it) }
        ?: UiText(Res.string.auth_support_email_code_unknown)
    is AuthStage.WaitPassword -> hint?.let { UiText(Res.string.auth_support_password_hint, it) }
    is AuthStage.WaitQrConfirmation -> UiText(Res.string.auth_support_qr)
    AuthStage.WaitRegistration -> UiText(Res.string.auth_support_registration)
    AuthStage.LoggingOut -> UiText(Res.string.auth_support_logging_out)
    is AuthStage.Failed -> message
    else -> null
}

/**
 * Věta nad polem podle toho, kudy kód doopravdy přišel. Dokud tu stála jedna věta pro všechno
 * („do jiného klienta nebo SMS"), byla polovinu času vedle — a přitom to TDLib pokaždé řekne.
 */
internal fun CodeDelivery.supportingText(): StringResource = when (this) {
    CodeDelivery.TelegramApp -> Res.string.auth_support_code_app
    CodeDelivery.Sms -> Res.string.auth_support_code_sms
    CodeDelivery.Call -> Res.string.auth_support_code_call
    CodeDelivery.CallerNumber -> Res.string.auth_support_code_caller
    CodeDelivery.Word -> Res.string.auth_support_code_word
    CodeDelivery.Phrase -> Res.string.auth_support_code_phrase
    CodeDelivery.Fragment -> Res.string.auth_support_code_fragment
}

/**
 * Popisek tlačítka „poslat kód jinak" podle cesty, kterou nabízí server. Slovo a fráze jsou
 * pořád SMS, prozvonění pořád hovor — rozdíl vysvětlí věta nad polem, až kód odejde.
 */
internal fun CodeDelivery.resendLabel(): StringResource = when (this) {
    CodeDelivery.Sms, CodeDelivery.Word, CodeDelivery.Phrase -> Res.string.auth_resend_sms
    CodeDelivery.Call, CodeDelivery.CallerNumber -> Res.string.auth_resend_call
    CodeDelivery.TelegramApp -> Res.string.auth_resend_app
    CodeDelivery.Fragment -> Res.string.auth_resend_other
}

private val QR_MAX_WIDTH = 280.dp
private val QR_MIN_WIDTH = 160.dp

/** Co je ve sloupci pod QR kódem: „Přihlásit se číslem" a proxy, každé 48 dp s mezerou. */
private val QR_ACTIONS_HEIGHT = 128.dp
private val TWO_PANE_MIN_WIDTH = 600.dp
private val COMPACT_HEIGHT = 480.dp
private const val PHASE_SLIDE_FRACTION = 4
