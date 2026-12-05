package eu.tintera.plume.features.auth

import eu.tintera.plume.core.ui.rememberRestoringScrollState
import eu.tintera.plume.core.adaptive.ContentWidth
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import eu.tintera.plume.resources.common_close
import eu.tintera.plume.resources.close_24dp
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import eu.tintera.plume.core.ui.CountryPickerSheet
import eu.tintera.plume.core.telegram.AuthStage
import eu.tintera.plume.core.telegram.EmailReset
import eu.tintera.plume.core.ui.INTRO_ICON_SIZE
import eu.tintera.plume.core.ui.INTRO_SHAPE_SIZE
import eu.tintera.plume.core.ui.IntroShape
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.auth_proxy
import eu.tintera.plume.resources.vpn_lock_24dp
import eu.tintera.plume.features.proxy.ProxySettingsScreen
import org.koin.compose.viewmodel.koinViewModel
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Přihlášení.
 *
 * **Uvítací tvar stojí NAD `AnimatedContent`, ne uvnitř.** Uvnitř by se jeho úvodní animace
 * pouštěla při každém kroku přihlášení a z uvítání by byl tik; takhle naběhne jednou a pak
 * jen mění ikonu podle fáze. Je to tentýž tvar jako u prázdného stavu — jeden význam, jeden
 * vzhled (viz [IntroShape]).
 *
 * Obsah se scrolluje a bere `safeDrawing` i `imePadding`: na nízkém okně naležato se
 * s otevřenou klávesnicí nevejde ani samotné pole s tlačítkem.
 *
 * Naležato a na širokém okně stojí uvítání vlevo a formulář vpravo (viz [AuthLayout]).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AuthScreen(
    viewModel: AuthViewModel,
    modifier: Modifier = Modifier,
    /**
     * Zavřít přihlášení: jen u přidávaného účtu, odkud je kam se vrátit. Přihlášení jediného
     * účtu ho nemá, za ním žádná aplikace není.
     */
    onClose: (() -> Unit)? = null,
) {
    val stage by viewModel.stage.collectAsStateWithLifecycle()
    // Text polí je Compose stav ve ViewModelu, ne StateFlow — viz `AuthViewModel.input`.
    val input = viewModel.input
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val phone = viewModel.phone
    val countries by viewModel.countries.collectAsStateWithLifecycle()
    val passwordStep by viewModel.passwordStep.collectAsStateWithLifecycle()
    val hint = viewModel.hint
    val recoveryUnavailable by viewModel.recoveryUnavailable.collectAsStateWithLifecycle()
    val resendIn by viewModel.resendIn.collectAsStateWithLifecycle()
    val changingEmail by viewModel.changingEmail.collectAsStateWithLifecycle()
    val emailResetIn by viewModel.emailResetIn.collectAsStateWithLifecycle()

    var pickingCountry by rememberSaveable { mutableStateOf(false) }
    var showingProxy by rememberSaveable { mutableStateOf(false) }
    var confirmingEmailReset by rememberSaveable { mutableStateOf(false) }

    // Krok hesla platí jen nad heslem; ViewModel ho při odchodu nuluje až z odběru, takže by
    // na jeden snímek mohl viset nad jiným stavem.
    val view = AuthView(
        stage = stage,
        step = if (stage is AuthStage.WaitPassword) passwordStep else PasswordStep.Password,
        changingEmail = stage is AuthStage.WaitEmailCode && changingEmail,
    )

    // Přihlášení není v `NavDisplay`, takže zpět bez tohohle aplikaci zavřelo — i z kódu poslaného
    // na špatné číslo. `NavigationBackHandler`, ne `BackHandler`: ten by zabil predictive back.
    //
    // **Zpět s klávesnicí vidět napřed schová klávesnici.** Handler se zapíná až s novým krokem,
    // tedy POZDĚJI, než si klávesnice zaregistrovala vlastní zpět, a callback zapnutý později
    // vyhrává — zpět z kódu tak klávesnici přeskočilo a rozepsané přihlášení zahodilo (ověřeno
    // na emulátoru gestem i klávesou). Rozhoduje se až při zpět:
    // vypínat handler podle klávesnice by bylo horší, protože inset klávesnice po gestu zpět
    // občas zůstane viset (systém klávesnici hlásí skrytou, Compose ne) a zpět by pak prošlo
    // do aktivity a aplikaci zavřelo. Takhle jen jednou nic neudělá. Výška klávesnice, ne
    // `isImeVisible`: ta funguje i na iOS.
    val imeVisible by rememberUpdatedState(WindowInsets.ime.getBottom(LocalDensity.current) > 0)
    val keyboard = LocalSoftwareKeyboardController.current
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = stage.canGoBack() && !busy && !showingProxy,
        onBackCompleted = { if (imeVisible) keyboard?.hide() else viewModel.back() },
    )

    // Proxy přes přihlášení: kde je Telegram blokovaný, se bez ní k přihlášení nikdo nedostane,
    // a Nastavení je až za ním. Tatáž obrazovka jako v Nastavení, přes celou plochu.
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = showingProxy,
        onBackCompleted = { showingProxy = false },
    )

    // Přidávaný účet: zpět z prvního kroku přidání zruší. Z dalších kroků se jde nejdřív zpátky
    // k číslu (handler výš), podmínky se proto vylučují.
    if (onClose != null) {
        NavigationBackHandler(
            state = rememberNavigationEventState(NavigationEventInfo.None),
            isBackEnabled = !stage.canGoBack() && !busy && !showingProxy,
            onBackCompleted = { if (imeVisible) keyboard?.hide() else onClose() },
        )
    }

    Box(modifier.fillMaxSize()) {
    // Plocha okna aplikace (`surfaceContainer`, na ní leží i seznam chatů), ne `surface`: na
    // desktopu má titulek okna barvu `surfaceContainer` a s přihlášením by jinak nesplynul.
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
        // Měří se PŘED `imePadding`: rozvržení se řídí oknem, ne klávesnicí. Kdyby se počítalo
        // až pod ní, přeskočila by otevřená klávesnice na tabletu naležato rozvržení do jednoho
        // sloupce a zavřená zpátky — formulář by pod prsty dvakrát změnil tvar.
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val layout = AuthLayout.of(maxWidth, maxHeight)
            // `transitionSpec` není @Composable, motionScheme se čte tady.
            val motion = MaterialTheme.motionScheme

            // Tvar se proanimuje při každé změně kroku — nad měnícím se obsahem by jinak
            // stál jako obrázek, a přitom je to jediné, co drží souvislost mezi kroky.
            val introShape: @Composable () -> Unit = {
                IntroShape(
                    replayKey = view.phase(),
                    shapeSize = if (layout.compactHeight) COMPACT_SHAPE_SIZE else INTRO_SHAPE_SIZE,
                ) {
                    // Ikona říká, v jaké fázi přihlášení uživatel je. Vyměňuje se prolnutím,
                    // aby se tvar pod ní nehýbal.
                    AnimatedContent(targetState = view.phase().icon, label = "auth-icon") { icon ->
                        Icon(
                            painterResource(icon),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(if (layout.compactHeight) COMPACT_ICON_SIZE else INTRO_ICON_SIZE),
                        )
                    }
                }
            }

            val form: @Composable (AuthView) -> Unit = { shown ->
                val current = shown.stage
                when (current) {
                    AuthStage.WaitPhoneNumber -> PhoneForm(
                        phone = phone,
                        error = error,
                        busy = busy,
                        onPhoneChange = viewModel::onPhoneChange,
                        onPickCountry = { pickingCountry = true },
                        onSubmit = viewModel::submit,
                        onQrLogin = viewModel::startQrLogin,
                    )

                    is AuthStage.WaitCode -> CodeForm(
                        code = current.code,
                        next = current.next,
                        resendIn = resendIn,
                        value = input,
                        error = error,
                        busy = busy,
                        onValueChange = viewModel::onInputChange,
                        onSubmit = viewModel::submit,
                        onResend = viewModel::resendCode,
                        onQrLogin = viewModel::startQrLogin,
                        onChangeNumber = viewModel::restartLogin,
                    )

                    AuthStage.WaitEmailAddress -> EmailAddressForm(
                        value = input,
                        error = error,
                        busy = busy,
                        onValueChange = viewModel::onInputChange,
                        onSubmit = viewModel::submit,
                        onBackToCode = null,
                        onChangeNumber = viewModel::restartLogin,
                    )

                    is AuthStage.WaitEmailCode -> if (shown.changingEmail) {
                        EmailAddressForm(
                            value = input,
                            error = error,
                            busy = busy,
                            onValueChange = viewModel::onInputChange,
                            onSubmit = viewModel::submit,
                            onBackToCode = viewModel::back,
                            onChangeNumber = viewModel::restartLogin,
                        )
                    } else {
                        EmailCodeForm(
                            stage = current,
                            resetIn = emailResetIn,
                            value = input,
                            error = error,
                            busy = busy,
                            onValueChange = viewModel::onInputChange,
                            onSubmit = viewModel::submit,
                            onResend = viewModel::resendEmailCode,
                            onChangeEmail = viewModel::changeEmail,
                            onReset = { confirmingEmailReset = true },
                            onFinishReset = viewModel::resetEmail,
                            onChangeNumber = viewModel::restartLogin,
                        )
                    }

                    is AuthStage.WaitPassword -> when (shown.step) {
                        PasswordStep.Password -> PasswordForm(
                            value = input,
                            error = error,
                            busy = busy,
                            onValueChange = viewModel::onInputChange,
                            onSubmit = viewModel::submit,
                            onForgot = viewModel::forgotPassword,
                            onChangeNumber = viewModel::restartLogin,
                        )

                        PasswordStep.RecoveryCode -> RecoveryCodeForm(
                            value = input,
                            error = error,
                            busy = busy,
                            onValueChange = viewModel::onInputChange,
                            onSubmit = viewModel::submit,
                            onResend = viewModel::forgotPassword,
                            onBack = viewModel::back,
                        )

                        PasswordStep.NewPassword -> NewPasswordForm(
                            password = input,
                            hint = hint,
                            error = error,
                            busy = busy,
                            onPasswordChange = viewModel::onInputChange,
                            onHintChange = viewModel::onHintChange,
                            onSubmit = viewModel::submit,
                        )
                    }

                    is AuthStage.WaitQrConfirmation -> QrForm(
                        link = current.link,
                        error = error,
                        busy = busy,
                        maxSize = layout.qrMaxSize,
                        onUsePhoneNumber = viewModel::restartLogin,
                    )

                    AuthStage.Connecting, AuthStage.LoggingOut -> LoadingIndicator()

                    else -> Unit
                }
            }

            val proxyButton: @Composable () -> Unit = {
                if (stage.offersProxy()) {
                    TextButton(onClick = { showingProxy = true }, shapes = ButtonDefaults.shapes()) {
                        Icon(
                            painterResource(Res.drawable.vpn_lock_24dp),
                            contentDescription = null,
                            modifier = Modifier.padding(end = 8.dp).size(18.dp),
                        )
                        Text(stringResource(Res.string.auth_proxy))
                    }
                }
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberRestoringScrollState())
                    .padding(horizontal = 24.dp, vertical = layout.verticalPadding),
                contentAlignment = Alignment.Center,
            ) {
                if (layout.twoPane && stage.hasForm()) {
                    /*
                     * Naležato a na širokém okně: uvítání vlevo, formulář vpravo. V jednom sloupci
                     * měla obrazovka přes 700 dp na výšku, takže telefon naležato ukázal jen tvar
                     * a nadpis a pole s tlačítkem bylo pod okrajem — přesně to, kvůli čemu tam
                     * uživatel je. Na ploše zase úzký sloupec uprostřed širokého okna působil
                     * jako telefon na monitoru. Obě poloviny jedou na tomtéž stavu a téže animaci,
                     * takže se krok vymění vlevo i vpravo naráz.
                     *
                     * Jen nad formulářem, viz [hasForm].
                     */
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(TWO_PANE_GAP),
                        modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH * 2 + TWO_PANE_GAP),
                    ) {
                        // Uvítání na střed svého sloupce, jako v jednom sloupci: zarovnané k levému
                        // okraji viselo v polovině okna u kraje a vpravo od něj zbylo prázdno,
                        // zatímco formulář vedle vyplňoval celý sloupec.
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(layout.shapeGap),
                            modifier = Modifier.weight(1f),
                        ) {
                            introShape()
                            AnimatedContent(
                                targetState = view,
                                transitionSpec = { phaseTransition(motion) },
                                contentKey = { it.key },
                                label = "auth-header",
                            ) { shown ->
                                StageHeader(shown, layout)
                            }
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            AnimatedContent(
                                targetState = view,
                                transitionSpec = { phaseTransition(motion) },
                                contentKey = { it.key },
                                label = "auth-form",
                            ) { shown ->
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { form(shown) }
                            }
                            proxyButton()
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(layout.shapeGap),
                        modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH),
                    ) {
                        introShape()
                        AnimatedContent(
                            targetState = view,
                            transitionSpec = { phaseTransition(motion) },
                            contentKey = { it.key },
                            label = "auth-stage",
                        ) { shown ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                StageHeader(shown, layout)
                                Spacer(Modifier.height(8.dp))
                                form(shown)
                            }
                        }
                        proxyButton()
                    }
                }
            }
        }
    }

    if (onClose != null && !showingProxy) {
        IconButton(
            onClick = onClose,
            enabled = !busy,
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.safeDrawingPadding().padding(8.dp),
        ) {
            Icon(painterResource(Res.drawable.close_24dp), contentDescription = stringResource(Res.string.common_close))
        }
    }

    if (showingProxy) {
        ProxySettingsScreen(viewModel = koinViewModel(key = "proxy-auth"), onBack = { showingProxy = false })
    }
    }

    // Žádost o reset se ptá předem: odpojí přihlašovací e-mail účtu, a kdo se jen přeťukl,
    // by o to po čekací době přišel.
    val resetOffer = ((stage as? AuthStage.WaitEmailCode)?.reset as? EmailReset.Available)
    if (confirmingEmailReset && resetOffer != null) {
        EmailResetDialog(
            waitSeconds = resetOffer.waitSeconds,
            onConfirm = {
                confirmingEmailReset = false
                viewModel.resetEmail()
            },
            onDismiss = { confirmingEmailReset = false },
        )
    }

    if (recoveryUnavailable) {
        RecoveryUnavailableDialog(onDismiss = viewModel::dismissRecoveryUnavailable)
    }

    if (pickingCountry) {
        CountryPickerSheet(
            countries = countries,
            selectedCodes = setOfNotNull(phone.country?.code),
            onPick = {
                viewModel.selectCountry(it)
                pickingCountry = false
            },
            onDismiss = { pickingCountry = false },
        )
    }
}

private val CONTENT_MAX_WIDTH = ContentWidth.Form
private val TWO_PANE_GAP = 48.dp
private val COMPACT_SHAPE_SIZE = 112.dp
private val COMPACT_ICON_SIZE = 40.dp
