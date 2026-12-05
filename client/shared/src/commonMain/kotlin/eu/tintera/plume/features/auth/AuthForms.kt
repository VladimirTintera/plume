package eu.tintera.plume.features.auth

import eu.tintera.plume.core.ui.ConfirmDialog
import eu.tintera.plume.core.ui.BlockTextField
import eu.tintera.plume.core.ui.MediumButton
import eu.tintera.plume.core.ui.MediumButtonHeight
import eu.tintera.plume.core.ui.PasswordField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.ui.PhoneEntry
import eu.tintera.plume.core.ui.PhoneField
import eu.tintera.plume.core.telegram.AuthCode
import eu.tintera.plume.core.telegram.AuthStage
import eu.tintera.plume.core.telegram.CodeDelivery
import eu.tintera.plume.core.telegram.EmailReset
import eu.tintera.plume.core.ui.QrCode
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.core.ui.waitUiText
import eu.tintera.plume.ui.model.formatDuration
import androidx.compose.material3.LocalTextStyle
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.auth_back_to_password
import eu.tintera.plume.resources.auth_change_number
import eu.tintera.plume.resources.auth_email_back_to_code
import eu.tintera.plume.resources.auth_email_change
import eu.tintera.plume.resources.auth_email_reset
import eu.tintera.plume.resources.auth_email_reset_confirm
import eu.tintera.plume.resources.auth_email_reset_finish
import eu.tintera.plume.resources.auth_email_reset_pending
import eu.tintera.plume.resources.auth_email_reset_ready
import eu.tintera.plume.resources.auth_email_reset_text_now
import eu.tintera.plume.resources.auth_email_reset_text_wait
import eu.tintera.plume.resources.auth_email_reset_title
import eu.tintera.plume.resources.auth_input_email
import eu.tintera.plume.resources.auth_code_app_only_hint
import eu.tintera.plume.resources.auth_continue
import eu.tintera.plume.resources.auth_forgot_password
import eu.tintera.plume.resources.auth_input_new_password
import eu.tintera.plume.resources.auth_input_password_hint
import eu.tintera.plume.resources.auth_input_recovery_code
import eu.tintera.plume.resources.auth_recovery_resend
import eu.tintera.plume.resources.auth_resend_wait
import eu.tintera.plume.resources.auth_recovery_unavailable_ok
import eu.tintera.plume.resources.auth_recovery_unavailable_text
import eu.tintera.plume.resources.auth_recovery_unavailable_title
import eu.tintera.plume.resources.auth_input_code
import eu.tintera.plume.resources.auth_qr_content_description
import eu.tintera.plume.resources.auth_sign_in_with_qr
import eu.tintera.plume.resources.auth_use_phone_number
import eu.tintera.plume.resources.mail_24dp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Tlačítko „dál" je ve všech fázích stejné, takže jen jedno místo, kde se mění stav. */
@Composable
internal fun ContinueButton(enabled: Boolean, busy: Boolean, onClick: () -> Unit) {
    MediumButton(
        onClick = onClick,
        enabled = enabled && !busy,
        // Pevná výška: indikátor místo popisku nesmí tlačítko natáhnout.
        modifier = Modifier.fillMaxWidth().height(MediumButtonHeight),
    ) {
        // M3 Expressive LoadingIndicator místo popisku — na rozdíl od CircularProgressIndicator
        // je to tvarově morfující indikátor z expressive sady.
        if (busy) {
            LoadingIndicator(Modifier.size(ButtonDefaults.iconSizeFor(MediumButtonHeight)))
        } else {
            Text(stringResource(Res.string.auth_continue))
        }
    }
}

/** Chyba pod formulářem. Místo si nedrží — prázdný řádek pod polem by vypadal jako nedodělek. */
@Composable
internal fun FormError(error: UiText?) {
    if (error == null) return
    Text(
        text = error.resolve(),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun QrForm(
    link: String,
    error: UiText?,
    busy: Boolean,
    maxSize: Dp,
    onUsePhoneNumber: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        QrCode(
            content = link,
            contentDescription = stringResource(Res.string.auth_qr_content_description),
            modifier = Modifier.widthIn(max = maxSize).fillMaxWidth(),
        )

        FormError(error)

        /*
         * Cesta zpátky k číslu. Bez ní je QR slepá ulička: TDLib z
         * `authorizationStateWaitOtherDeviceConfirmation` nepustí ani `setAuthenticationPhoneNumber`,
         * ani `requestQrCodeAuthentication`, takže kdo nemá čím kód naskenovat, musel by aplikaci
         * odinstalovat. Uvnitř to znamená zavřít klienta a začít znovu — proto to chvíli trvá.
         */
        SecondaryAction(Res.string.auth_use_phone_number, busy = busy, onClick = onUsePhoneNumber)
    }
}

/**
 * Kód: políčko na číslici, kde délku známe, jinak obyčejné pole.
 *
 * **Hotový kód se odesílá sám.** Zadat ho je jediná věc, kterou na téhle obrazovce jde udělat,
 * a poslední číslice to říká líp než další ťuknutí. Tlačítko přesto zůstává — bez něj by se po
 * chybě, která s kódem nesouvisí (spadlé spojení), nedal tentýž kód poslat znovu: text se
 * nezměnil, takže by se odeslání samo už nespustilo.
 */
@Composable
internal fun CodeForm(
    code: AuthCode,
    next: CodeDelivery?,
    resendIn: Int,
    value: String,
    error: UiText?,
    busy: Boolean,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onResend: () -> Unit,
    onQrLogin: () -> Unit,
    onChangeNumber: () -> Unit,
) {
    val digits = code.digits
    val complete = digits == null || value.length == digits
    /*
     * Kód jen do Telegramu a jinou cestu server nedá — našemu `api_id` je to pravidlo, ne
     * výjimka (`docs/poznatky/prihlaseni.md`, „Kód jinou cestou"). Kdo nemá přihlášenou jinou
     * relaci (nové číslo, odhlášený všude), by na kód čekal donekonečna a nepoznal proč.
     */
    val appOnly = code.delivery == CodeDelivery.TelegramApp && next == null

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (digits == null) {
            // Slovo ani fráze se do políček na číslice nevejdou a chtějí písmenkovou klávesnici.
            AuthTextField(
                value = value,
                onValueChange = onValueChange,
                label = Res.string.auth_input_code,
                keyboardType = KeyboardType.Text,
                isPassword = false,
                isError = error != null,
                onSubmit = onSubmit,
            )
        } else {
            CodeField(
                value = value,
                digits = digits,
                isError = error != null,
                onValueChange = onValueChange,
                onSubmit = onSubmit,
            )
            LaunchedEffect(value) { if (value.length == digits) onSubmit() }
        }

        FormError(error)
        ContinueButton(enabled = value.isNotBlank() && complete, busy = busy, onClick = onSubmit)
        if (appOnly) {
            Text(
                text = stringResource(Res.string.auth_code_app_only_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // Kód poslaný na překlep v čísle nikdy nedorazí; bez tohohle se z kroku nedalo odejít.
        SecondaryActions {
            /*
             * Jiná cesta jen tehdy, když ji server nabízí — tlačítko, které by skončilo chybou
             * „kód nejde poslat znovu", by slibovalo cestu, která není. Během lhůty zůstává
             * vidět s odpočtem: uživatel bez přístupu k Telegramu se dozví, že za chvíli
             * přijde jiná možnost, a nemusí zkoušet zpět a znovu.
             */
            if (next != null) {
                val label = stringResource(next.resendLabel())
                TextButton(onClick = onResend, enabled = !busy && resendIn == 0, shapes = ButtonDefaults.shapes()) {
                    Text(
                        text = if (resendIn > 0) {
                            stringResource(Res.string.auth_resend_wait, label, formatDuration(resendIn))
                        } else {
                            label
                        },
                        // Odpočet se mění na místě; s proporcionálními číslicemi by tlačítko cukalo.
                        style = LocalTextStyle.current.tabularNumbers(),
                    )
                }
            }
            // TDLib QR pustí i z čekání na kód. Druhé zařízení je potřeba tak jako tak, a QR
            // je z něj rychlejší než opisovat kód ze zprávy.
            if (appOnly) {
                SecondaryAction(Res.string.auth_sign_in_with_qr, busy = busy, onClick = onQrLogin)
            }
            SecondaryAction(Res.string.auth_change_number, busy = busy, onClick = onChangeNumber)
        }
    }
}

/**
 * Adresa pro přihlašovací kódy — napoprvé i jako oprava překlepu nad čekáním na kód
 * ([onBackToCode] pak vede zpátky ke kódu, který na starou adresu už odešel).
 */
@Composable
internal fun EmailAddressForm(
    value: String,
    error: UiText?,
    busy: Boolean,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onBackToCode: (() -> Unit)?,
    onChangeNumber: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        BlockTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = Res.string.auth_input_email,
            isError = error != null,
            keyboardType = KeyboardType.Email,
            contentType = ContentType.EmailAddress,
            onSubmit = onSubmit,
        )
        FormError(error)
        ContinueButton(enabled = value.isNotBlank(), busy = busy, onClick = onSubmit)
        SecondaryActions {
            if (onBackToCode != null) {
                SecondaryAction(Res.string.auth_email_back_to_code, busy = busy, onClick = onBackToCode)
            }
            SecondaryAction(Res.string.auth_change_number, busy = busy, onClick = onChangeNumber)
        }
    }
}

/**
 * Kód z e-mailu. Políčka jako u kódu z SMS, když server řekne délku; jinak obyčejné pole.
 *
 * Pod tlačítkem je reset e-mailu pro toho, kdo k němu ztratil přístup — jinak by byl kód
 * na e-mail slepá ulička, ze které vede jen „Jiné číslo". Oprava adresy a nové poslání kódu
 * jsou jen u adresy zadané v tomhle přihlášení; adresu nastavenou dřív zná jen server.
 */
@Composable
internal fun EmailCodeForm(
    stage: AuthStage.WaitEmailCode,
    resetIn: Int,
    value: String,
    error: UiText?,
    busy: Boolean,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onResend: () -> Unit,
    onChangeEmail: () -> Unit,
    onReset: () -> Unit,
    onFinishReset: () -> Unit,
    onChangeNumber: () -> Unit,
) {
    val digits = stage.digits
    val complete = digits == null || value.length == digits

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (digits == null) {
            BlockTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = Res.string.auth_input_recovery_code,
                isError = error != null,
                keyboardType = KeyboardType.Number,
                // Bez `contentType`: `SmsOtpCode` by autofill nabídl kód z SMS, a ten sem nepatří.
                onSubmit = onSubmit,
            )
        } else {
            CodeField(
                value = value,
                digits = digits,
                isError = error != null,
                onValueChange = onValueChange,
                onSubmit = onSubmit,
            )
            LaunchedEffect(value) { if (value.length == digits) onSubmit() }
        }

        FormError(error)
        ContinueButton(enabled = value.isNotBlank() && complete, busy = busy, onClick = onSubmit)

        // Zažádaný reset: kolik zbývá, a po uplynutí cesta ke kódu na číslo.
        if (stage.reset is EmailReset.Pending) {
            Text(
                text = if (resetIn > 0) {
                    UiText(Res.string.auth_email_reset_pending, waitUiText(resetIn)).resolve()
                } else {
                    stringResource(Res.string.auth_email_reset_ready)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        SecondaryActions {
            when (stage.reset) {
                is EmailReset.Available -> SecondaryAction(Res.string.auth_email_reset, busy = busy, onClick = onReset)
                is EmailReset.Pending -> if (resetIn == 0) {
                    SecondaryAction(Res.string.auth_email_reset_finish, busy = busy, onClick = onFinishReset)
                }
                null -> Unit
            }
            if (stage.isSetup) {
                SecondaryAction(Res.string.auth_recovery_resend, busy = busy, onClick = onResend)
                SecondaryAction(Res.string.auth_email_change, busy = busy, onClick = onChangeEmail)
            }
            SecondaryAction(Res.string.auth_change_number, busy = busy, onClick = onChangeNumber)
        }
    }
}

/** Potvrzení žádosti o reset přihlašovacího e-mailu; říká, za jak dlouho proběhne. */
@Composable
internal fun EmailResetDialog(waitSeconds: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ConfirmDialog(
        title = stringResource(Res.string.auth_email_reset_title),
        text = if (waitSeconds > 0) {
            UiText(Res.string.auth_email_reset_text_wait, waitUiText(waitSeconds)).resolve()
        } else {
            stringResource(Res.string.auth_email_reset_text_now)
        },
        confirmLabel = stringResource(Res.string.auth_email_reset_confirm),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        icon = Res.drawable.mail_24dp,
    )
}

@Composable
internal fun PasswordForm(
    value: String,
    error: UiText?,
    busy: Boolean,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onForgot: () -> Unit,
    onChangeNumber: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        PasswordField(
            value = value,
            isError = error != null,
            onValueChange = onValueChange,
            onSubmit = onSubmit,
        )
        FormError(error)
        ContinueButton(enabled = value.isNotEmpty(), busy = busy, onClick = onSubmit)
        /*
         * Zapomenuté heslo bylo slepá ulička: zkoušet dál, nebo aplikaci odinstalovat. Nabízí se
         * vždycky, i bez obnovovacího e-mailu — tam vysvětlí, co zbývá. Tlačítko, které by se
         * u části účtů nekreslilo, by nechalo uživatele hledat cestu, která není.
         */
        SecondaryActions {
            SecondaryAction(Res.string.auth_forgot_password, busy = busy, onClick = onForgot)
            SecondaryAction(Res.string.auth_change_number, busy = busy, onClick = onChangeNumber)
        }
    }
}

/**
 * Kód z obnovovacího e-mailu. Obyčejné pole, ne políčka na číslice jako u kódu z SMS: délku
 * kódu z e-mailu TDLib neříká a hádat ji by znamenalo kreslit políčka, která nemusí sedět.
 */
@Composable
internal fun RecoveryCodeForm(
    value: String,
    error: UiText?,
    busy: Boolean,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onResend: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        BlockTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = Res.string.auth_input_recovery_code,
            isError = error != null,
            keyboardType = KeyboardType.Number,
            // Bez `contentType`: `SmsOtpCode` by autofill nabídl kód z SMS, a ten sem nepatří.
            onSubmit = onSubmit,
        )
        FormError(error)
        ContinueButton(enabled = value.isNotBlank(), busy = busy, onClick = onSubmit)
        SecondaryActions {
            SecondaryAction(Res.string.auth_recovery_resend, busy = busy, onClick = onResend)
            SecondaryAction(Res.string.auth_back_to_password, busy = busy, onClick = onBack)
        }
    }
}

/**
 * Nové heslo a nápověda. Druhé pole na zopakování hesla tu není: kontrolou překlepu je oko
 * v poli (viz [PasswordField]), a jedno pole navíc na telefonu s klávesnicí vytlačí tlačítko
 * pod okraj.
 */
@Composable
internal fun NewPasswordForm(
    password: String,
    hint: String,
    error: UiText?,
    busy: Boolean,
    onPasswordChange: (String) -> Unit,
    onHintChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val hintFocus = remember { FocusRequester() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        PasswordField(
            value = password,
            isError = error != null,
            onValueChange = onPasswordChange,
            onSubmit = onSubmit,
            placeholder = Res.string.auth_input_new_password,
            contentType = ContentType.NewPassword,
            imeAction = ImeAction.Next,
            onNext = { hintFocus.requestFocus() },
        )
        BlockTextField(
            value = hint,
            onValueChange = onHintChange,
            placeholder = Res.string.auth_input_password_hint,
            isError = false,
            keyboardType = KeyboardType.Text,
            onSubmit = onSubmit,
            fieldModifier = Modifier.focusRequester(hintFocus),
        )
        FormError(error)
        ContinueButton(enabled = password.isNotEmpty(), busy = busy, onClick = onSubmit)
    }
}

/**
 * Účet bez obnovovacího e-mailu. Obnovit heslo odsud nejde a tvářit se jinak by bylo horší než
 * slepá ulička; dialog aspoň řekne nahlas, co zbývá — vzpomenout si, nebo účet resetovat.
 */
@Composable
internal fun RecoveryUnavailableDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.auth_recovery_unavailable_title)) },
        text = { Text(stringResource(Res.string.auth_recovery_unavailable_text)) },
        confirmButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.auth_recovery_unavailable_ok)) }
        },
    )
}

/** Vedlejší cesty pod tlačítkem „dál" — na střed a zalomené, v češtině se dvě vedle sebe nevejdou vždycky. */
/** Vedlejší akce kroku pod Pokračovat (jiné číslo, zapomenuté heslo, poslat znovu…); během čekání zamčená. */
@Composable
private fun SecondaryAction(label: StringResource, busy: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = !busy, shapes = ButtonDefaults.shapes()) { Text(stringResource(label)) }
}

@Composable
private fun SecondaryActions(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth(),
    ) {
        content()
    }
}

@Composable
internal fun PhoneForm(
    phone: PhoneEntry,
    error: UiText?,
    busy: Boolean,
    onPhoneChange: (String) -> Unit,
    onPickCountry: () -> Unit,
    onSubmit: () -> Unit,
    onQrLogin: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        PhoneField(
            phone = phone,
            isError = error != null,
            onPhoneChange = onPhoneChange,
            onPickCountry = onPickCountry,
            onSubmit = onSubmit,
        )
        FormError(error)
        ContinueButton(enabled = phone.isComplete, busy = busy, onClick = onSubmit)

        Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
            SecondaryAction(Res.string.auth_sign_in_with_qr, busy = busy, onClick = onQrLogin)
        }
    }
}
