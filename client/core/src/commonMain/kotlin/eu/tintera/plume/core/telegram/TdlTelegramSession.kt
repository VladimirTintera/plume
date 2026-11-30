package eu.tintera.plume.core.telegram

import co.touchlab.kermit.Logger
import eu.tintera.plume.BuildConfiguration
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.AuthorizationState
import dev.g000sha256.tdl.dto.CountryInfo
import dev.g000sha256.tdl.dto.AuthorizationStateClosed
import dev.g000sha256.tdl.dto.AuthorizationStateClosing
import dev.g000sha256.tdl.dto.AuthorizationStateLoggingOut
import dev.g000sha256.tdl.dto.AuthorizationStateReady
import dev.g000sha256.tdl.dto.AuthenticationCodeInfo
import dev.g000sha256.tdl.dto.AuthenticationCodeType
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeCall
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeFirebaseAndroid
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeFirebaseIos
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeFlashCall
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeFragment
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeMissedCall
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeSms
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeSmsPhrase
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeSmsWord
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeTelegramMessage
import dev.g000sha256.tdl.dto.AuthorizationStateWaitCode
import dev.g000sha256.tdl.dto.AuthorizationStateWaitEmailAddress
import dev.g000sha256.tdl.dto.AuthorizationStateWaitEmailCode
import dev.g000sha256.tdl.dto.AuthorizationStateWaitOtherDeviceConfirmation
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPassword
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPhoneNumber
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPremiumPurchase
import dev.g000sha256.tdl.dto.AuthorizationStateWaitRegistration
import dev.g000sha256.tdl.dto.AuthorizationStateWaitTdlibParameters
import dev.g000sha256.tdl.dto.EmailAddressAuthenticationCode
import dev.g000sha256.tdl.dto.EmailAddressResetState
import dev.g000sha256.tdl.dto.EmailAddressResetStateAvailable
import dev.g000sha256.tdl.dto.EmailAddressResetStatePending
import dev.g000sha256.tdl.dto.OptionValueInteger
import dev.g000sha256.tdl.dto.OptionValueString
import dev.g000sha256.tdl.dto.ResendCodeReasonUserRequest
import dev.g000sha256.tdl.TdlThrowable
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds
import okio.FileSystem
import okio.Path.Companion.toPath
import eu.tintera.plume.core.secrets.DatabaseKeyStore
import eu.tintera.plume.core.ui.foldDiacritics
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.auth_error_premium_required
import eu.tintera.plume.resources.auth_error_start_failed
import eu.tintera.plume.resources.auth_error_missing_api_credentials

/**
 * Implementace [TelegramSession] nad `dev.g000sha256:tdl-coroutines`.
 *
 * Řeší **jen přihlášení**. Seznam chatů je v [TdlChatRepository]; obě třídy sdílejí klienta přes
 * [TelegramClientHolder]. Import `dev.g000sha256.tdl.*` smí být jen v balíčku `core.telegram` —
 * když se změní upstream API (a mění se i v patch verzích TDLib), mění se jen tenhle balíček.
 */
class TdlTelegramSession(
    private val holder: TelegramClientHolder,
    private val paths: TelegramPaths,
    private val keys: DatabaseKeyStore,
    private val scope: CoroutineScope,
    /**
     * User id ostatních účtů v aplikaci. QR kód je posílá serveru (`other_user_ids`), aby se
     * nepřihlásil účet, který už v aplikaci je.
     */
    private val otherUserIds: () -> List<Long> = { emptyList() },
) : TelegramSession {

    private val logger = Logger.withTag("Telegram")

    private val client: TdlClient get() = holder.client

    private val _authStage = MutableStateFlow<AuthStage>(AuthStage.Connecting)
    override val authStage: StateFlow<AuthStage> = _authStage.asStateFlow()

    private var started = false

    /**
     * Běží restart přihlášení zpátky na číslo (`destroy`) — z QR, kódu nebo hesla. Zavřený klient se jinak hlásí
     * jako [AuthStage.LoggingOut] („Odhlašuji"), což by tady lhalo — uživatel se odhlásit nemohl,
     * protože přihlášený nikdy nebyl.
     */
    private var restartingLogin = false

    /**
     * Kód na e-mail jde z adresy zadané v tomhle přihlášení (po [AuthorizationStateWaitEmailAddress]),
     * ne z přihlašovacího e-mailu nastaveného dřív. Stav TDLib to nerozliší, a přitom na tom
     * visí oprava adresy i nové poslání kódu: `resendAuthenticationCode` obesílá adresu, kterou
     * zadal klient, a u dřívějšího e-mailu žádnou nemá. Drží se jen v paměti — po restartu
     * procesu uprostřed kroku se oprava adresy nenabídne, kód ani „Jiné číslo" tím nepřijdou.
     */
    private var emailSetup = false

    /** Klient se ukončuje natrvalo ([shutdown]): po zavření nevznikne nový. */
    private var shuttingDown = false
    private val shutDown = CompletableDeferred<Unit>()

    override suspend fun start() {
        if (started) return
        started = true

        attach(client)
    }

    /**
     * Rozjede přihlašovací automat nad [target].
     *
     * Odběr MUSÍ běžet dřív, než odejde náš první request: úvodní stav posílá TDLib updatem hned
     * po prvním požadavku a update bez odběratele se zahodí. `UNDISPATCHED` to zaručuje: korutina
     * se až k prvnímu uspání (tedy k registraci odběru) provede hned, ne až ji dispatcher naplánuje.
     *
     * **Na update se ale spolehnout nejde** — první požadavek klientovi může poslat i někdo jiný
     * dřív, než sem dojdeme (na desktopu nastavení logu TDLib). Proto se bere i stav z odpovědi
     * na `getAuthorizationState`; jak se ty dvě cesty slévají, je v [InitialStateGate].
     *
     * **Konec odběru = zavřený klient, a teprve podle něj se vyrábí nový.** Na samotný stav
     * `AuthorizationStateClosed` se spolehnout nejde: wrapper ukončuje update flows jedním
     * příznakem `stopped` SPOLEČNÝM pro všechny odběratele klienta. Kdo `Closed` zpracuje první,
     * příznak nastaví a ostatním odběrům flow skončí dřív, než k nim `Closed` dojde — odběratelů
     * jsou desítky (repositories přes `holder.updates`), takže tenhle o něj přicházel. Při
     * vzdáleném odhlášení (jiné zařízení ukončilo relaci) tak aplikace zůstala natrvalo na
     * „Odhlašování". Flow ale jinak než zavřením klienta neskončí, takže konec `collect` je
     * spolehlivý signál v obou případech.
     */
    private suspend fun attach(target: TdlClient) {
        val states = InitialStateGate<AuthorizationState>(
            isInitial = { it is AuthorizationStateWaitTdlibParameters },
            handle = ::handleAuthorizationState,
        )
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            target.authorizationStateUpdates.collect { update ->
                states.update(update.authorizationState)
            }
            onClientClosed(target)
        }
        // Taky před prvním requestem: update bez odběratele se zahodí (wrapper je drží
        // v `SharedFlow` bez paměti) a dotaz, který na ověření čeká, by visel navždy.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            target.applicationVerificationRequiredUpdates.collect { update ->
                declineVerification(target, update.verificationId, kind = "Play Integrity / APNs")
            }
        }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            target.applicationRecaptchaVerificationRequiredUpdates.collect { update ->
                declineVerification(target, update.verificationId, kind = "reCAPTCHA (${update.action})")
            }
        }

        target.getAuthorizationState()
            .toResult()
            .onSuccess { state ->
                // `w`, ať je v logu vidět, jak často update prohraje — když se úvodní stav ztratil,
                // bez tohohle by aplikace zůstala na „Připojuji se“.
                if (states.response(state)) {
                    logger.w { "Stav přihlášení (${state.stateName()}) převzat z odpovědi, update zatím nepřišel." }
                }
            }
            .onFailure { logger.e(it) { "Nepodařilo se přečíst authorization state." } }
    }

    /**
     * Ověření aplikace, které server chce před dokončením dotazu — Plume ho udělat neumí, takže
     * ho hned odmítne a dotaz skončí chybou `VERIFICATION_FAILED` (věta v [userMessage]).
     *
     * **Bez odpovědi by dotaz visel navždy.** Server odpoví na libovolný dotaz 403
     * `INTEGRITY_CHECK_CLASSIC_…` (Android), `APNS_VERIFY_CHECK_…` (iOS) nebo
     * `RECAPTCHA_CHECK_…`; TDLib ho odloží, pošle update a pustí ho dál až s tokenem, nebo
     * s prázdným tokenem jako chybu. Žádná lhůta tam není (`NetQueryDispatcher`,
     * `NetQueryVerifier` ve zdroji TDLib). Týká se to přihlášení (`auth.sendCode`) stejně
     * jako čehokoli po něm; desktopová TDLib tyhle chyby na ověření nepřevádí vůbec.
     *
     * **Token Plume získat nemůže**, dokumentace to říká „for official mobile applications
     * only": Play Integrity se ptá Google Cloud projektu Telegramu, kterému se ověří podpis
     * oficiální aplikace; tajemství pro iOS chodí pushem jen na její APNs registraci; klíč
     * reCAPTCHA je Telegramu, omezený na jeho balíčky. Pokus by jen protáhl čekání.
     *
     * `e` s výjimkou, ať je v Crashlytics vidět, jestli a jak často to server po Plume chce —
     * podle toho se dá rozhodnout, jestli to stojí za víc než větu.
     */
    private suspend fun declineVerification(target: TdlClient, verificationId: Long, kind: String) {
        logger.e(ApplicationVerificationRequired(kind)) { "Server chce ověření aplikace ($kind), odmítám." }
        target.setApplicationVerificationToken(verificationId = verificationId, token = "")
            .toResult()
            .onFailure { logger.w(it) { "Odmítnutí ověření aplikace TDLib nevzala." } }
    }

    /**
     * Do přihlášení prošly přijímací smyčkou desítky odpovědí, takže oprava JSON od TDLib musí
     * být zapojená. Když není, zůstala aplikace bez ochrany před pádem na dárku bez pozadí —
     * `e` s výjimkou, ať je to v Crashlytics vidět jako problém.
     */
    private fun checkJsonRepairWired() {
        if (tdlibJsonRepairWired && !TdlibJsonRepair.isHooked) {
            logger.e(IllegalStateException("TdlibReceiveHook not called")) {
                "Oprava odpovědí TDLib není zapojená, instrumentace wrapperu se rozpojila."
            }
        }
    }

    private suspend fun handleAuthorizationState(state: AuthorizationState) {
        logger.d { "AuthorizationState -> ${state.stateName()}" }
        // Co server nabídl k doručení kódu. Bez toho se nedá poznat, jestli chybějící „Poslat
        // kód SMS" je chyba aplikace, nebo server jinou cestu prostě nedal (`nextType` null).
        if (state is AuthorizationStateWaitCode && paths.isDebugBuild) {
            val info = state.codeInfo
            logger.d { "Kód: type=${info.type}, next=${info.nextType}, timeout=${info.timeout}" }
        }
        if (state is AuthorizationStateWaitEmailCode && paths.isDebugBuild) {
            logger.d { "Kód e-mailem: délka=${state.codeInfo.length}, reset=${state.emailAddressResetState}, nastavení=$emailSetup" }
        }

        when (state) {
            is AuthorizationStateWaitEmailAddress -> emailSetup = true
            is AuthorizationStateWaitEmailCode -> Unit
            else -> emailSetup = false
        }

        when (state) {
            is AuthorizationStateWaitTdlibParameters -> sendTdlibParameters()

            is AuthorizationStateWaitPhoneNumber -> _authStage.value = AuthStage.WaitPhoneNumber
            is AuthorizationStateWaitCode -> _authStage.value = AuthStage.WaitCode(
                code = state.codeInfo.type.toAuthCode(),
                next = state.codeInfo.nextType?.toAuthCode()?.delivery,
                resendTimeout = state.codeInfo.timeout.coerceAtLeast(0),
            )
            is AuthorizationStateWaitPassword -> _authStage.value = AuthStage.WaitPassword(
                hint = state.passwordHint.takeIf { it.isNotBlank() },
                canRecover = state.hasRecoveryEmailAddress,
                recoveryEmailPattern = state.recoveryEmailAddressPattern.takeIf { it.isNotBlank() },
            )

            is AuthorizationStateWaitOtherDeviceConfirmation ->
                _authStage.value = AuthStage.WaitQrConfirmation(state.link)

            is AuthorizationStateWaitRegistration -> _authStage.value = AuthStage.WaitRegistration
            is AuthorizationStateReady -> {
                _authStage.value = AuthStage.Ready
                checkJsonRepairWired()
            }

            // Při návratu z QR na číslo se klient taky zavírá, jenže odhlášení to není —
            // uživatel přihlášený nikdy nebyl. „Odhlašuji" by na ten okamžik lhalo.
            is AuthorizationStateLoggingOut,
            is AuthorizationStateClosing,
                -> _authStage.value = closingStage()

            // Novou instanci vyrábí až konec odběru (`onClientClosed`), ne tenhle stav — ten
            // sem dojít nemusí, viz `attach`.
            is AuthorizationStateClosed -> _authStage.value = closingStage()

            is AuthorizationStateWaitEmailAddress -> _authStage.value = AuthStage.WaitEmailAddress
            is AuthorizationStateWaitEmailCode -> _authStage.value = AuthStage.WaitEmailCode(
                emailPattern = state.codeInfo.emailAddressPattern.takeUnless { it.isBlank() || it == UNKNOWN_EMAIL_PATTERN },
                digits = digitsOrNull(state.codeInfo.length),
                isSetup = emailSetup,
                reset = state.emailAddressResetState?.toEmailReset(),
            )

            // Nákup Premium Plume neřeší. Padnout na něm ale nesmíme — uživatel by viděl zamrzlou
            // obrazovku bez vysvětlení. Text pojmenovává KONKRÉTNÍ fázi: dřív se do hlášky
            // vkládal název třídy, což uživateli neřeklo nic (a po zapnutí R8 to byl rovnou
            // obfuskovaný nesmysl — „… není podporovaná: mu").
            is AuthorizationStateWaitPremiumPurchase -> _authStage.value = AuthStage.Failed(UiText(Res.string.auth_error_premium_required))
        }
    }


    private fun EmailAddressResetState.toEmailReset(): EmailReset = when (this) {
        is EmailAddressResetStateAvailable -> EmailReset.Available(waitPeriod.coerceAtLeast(0))
        is EmailAddressResetStatePending -> EmailReset.Pending(resetIn.coerceAtLeast(0))
    }

    private fun closingStage(): AuthStage =
        if (restartingLogin) AuthStage.Connecting else AuthStage.LoggingOut

    /**
     * Zavřený klient už nic neudělá — ani nepřijme nové přihlášení. Bez nové instance by aplikace
     * zůstala natrvalo stát na odhlášení. Nový klient začne od `WaitTdlibParameters`, takže se
     * sám dostane až k zadání čísla.
     *
     * Kontrola [target] proti aktuálnímu klientovi je pojistka, aby jeden zavřený klient nevyrobil
     * náhradu dvakrát.
     */
    private suspend fun onClientClosed(target: TdlClient) {
        if (holder.client !== target) return
        if (shuttingDown) {
            logger.i { "Klient TDLib zavřený natrvalo." }
            shutDown.complete(Unit)
            return
        }
        logger.i { "Klient TDLib zavřený, zakládám nový." }
        _authStage.value = closingStage()
        restartingLogin = false
        attach(holder.recreate())
    }

    /**
     * Název stavu do logu. **Ručně psaný, ne `state::class.simpleName`** — R8 třídy přejmenovává,
     * takže v release buildu z `AuthorizationStateReady` zbylo „du" a log (a s ním i kontext
     * přiložený k hlášení pádu) přestal cokoli říkat. Literál přejmenovat nejde.
     *
     * `when` je schválně bez `else`: `AuthorizationState` je sealed, takže nový stav v novější
     * TDLib rozbije překlad a někdo ho tu musí pojmenovat. To je lepší než tiché „neznámý stav"
     * právě ve chvíli, kdy se přihlášení zaseklo na něčem novém.
     */
    private fun AuthorizationState.stateName(): String = when (this) {
        is AuthorizationStateWaitTdlibParameters -> "WaitTdlibParameters"
        is AuthorizationStateWaitPhoneNumber -> "WaitPhoneNumber"
        is AuthorizationStateWaitEmailAddress -> "WaitEmailAddress"
        is AuthorizationStateWaitEmailCode -> "WaitEmailCode"
        is AuthorizationStateWaitCode -> "WaitCode"
        is AuthorizationStateWaitOtherDeviceConfirmation -> "WaitOtherDeviceConfirmation"
        is AuthorizationStateWaitRegistration -> "WaitRegistration"
        is AuthorizationStateWaitPassword -> "WaitPassword"
        is AuthorizationStateWaitPremiumPurchase -> "WaitPremiumPurchase"
        is AuthorizationStateReady -> "Ready"
        is AuthorizationStateLoggingOut -> "LoggingOut"
        is AuthorizationStateClosing -> "Closing"
        is AuthorizationStateClosed -> "Closed"
    }

    private suspend fun sendTdlibParameters() {
        if (BuildConfiguration.TELEGRAM_API_ID == 0 || BuildConfiguration.TELEGRAM_API_HASH.isBlank()) {
            _authStage.value = AuthStage.Failed(UiText(Res.string.auth_error_missing_api_credentials))
            return
        }

        if (openEncryptedDatabase()) enableNotifications()
    }

    /**
     * Otevře databázi TDLib, ať už je v jakémkoli stavu. Pravidlo i s vysvětlením kroků je
     * v [unlockDatabase] — tady zůstala jen volání, která potřebují klienta.
     */
    private suspend fun openEncryptedDatabase(): Boolean {
        val failure = unlockDatabase(
            keys = keys,
            isWrongKey = { it.isWrongDatabaseKey() },
            open = { key -> openDatabase(key) },
            encrypt = { key -> encryptDatabase(key) },
            wipe = { cause ->
                logger.e(cause) { "Databázi TDLib nejde odemknout, mažu ji a začínám od přihlášení." }
                wipeLocalData()
            },
        )
        if (failure != null) return failStart(failure)
        return true
    }

    /**
     * Vrací chybu, ne výsledek — volajícího zajímá jen to, jestli (a proč) otevření selhalo.
     *
     * Pojmenované argumenty schválně: upstream do těchhle parametrů přidává a přejmenovává
     * i v patch verzích, poziční volání by se tiše rozsypalo.
     */
    private suspend fun openDatabase(databaseKey: ByteArray): Throwable? {
        paths.prepare()
        return client.setTdlibParameters(
            useTestDc = false,
            databaseDirectory = paths.databaseDirectory,
            filesDirectory = paths.filesDirectory,
            databaseEncryptionKey = databaseKey,
            useFileDatabase = true,
            useChatInfoDatabase = true,
            useMessageDatabase = true,
            // Tajné chaty: bez toho TDLib žádný nepřijme ani nezaloží (`docs/poznatky/tajne-chaty.md`).
            useSecretChats = true,
            apiId = BuildConfiguration.TELEGRAM_API_ID,
            apiHash = BuildConfiguration.TELEGRAM_API_HASH,
            systemLanguageCode = platformLanguageCode,
            deviceModel = platformDeviceModel,
            systemVersion = platformSystemVersion,
            applicationVersion = paths.applicationVersion,
        )
            .toResult()
            .exceptionOrNull()
    }

    /**
     * Přešifruje otevřenou databázi uloženým klíčem.
     *
     * Při selhání se klíč NEZAHAZUJE: databáze ho zatím nemá, ale příští start ji zase otevře
     * prázdným klíčem a zkusí to znovu (krok 2 v [openEncryptedDatabase]). Aplikace zatím běží
     * dál, jen s nešifrovanou databází — proto `e` s výjimkou, ať je to v hlášeních vidět.
     */
    private suspend fun encryptDatabase(key: ByteArray) {
        client.setDatabaseEncryptionKey(newEncryptionKey = key)
            .toResult()
            .onFailure {
                logger.e(it) { "Databázi TDLib se nepodařilo zašifrovat, zůstává nešifrovaná." }
                return
            }

        logger.i { "Databáze TDLib zašifrovaná." }
    }

    /**
     * Zahodí databázi i stažená média. **Soubory jdou pryč s databází, ne zvlášť**: `fileId` platí
     * jen v jedné databázi TDLib, takže bez ní jsou stažená média neadresovatelné bajty.
     */
    private fun wipeLocalData() {
        FileSystem.SYSTEM.deleteRecursively(paths.databaseDirectory.toPath(), mustExist = false)
        FileSystem.SYSTEM.deleteRecursively(paths.filesDirectory.toPath(), mustExist = false)
    }

    /**
     * Chyba, která znamená „tímhle klíčem se databáze otevřít nedá".
     *
     * Dokumentace `setTdlibParameters` slibuje kód 401, hlášku si píše sama TDLib (ověřeno
     * v knihovně: `strings libtdjsonjava.so | grep "encryption key"`). Bere se obojí, protože
     * na tomhle rozhodnutí visí smazání lokálních dat — a kdyby se nepoznalo, uživatel by místo
     * nového přihlášení dostal obrazovku s chybou, ze které nevede cesta ven.
     */
    private fun Throwable.isWrongDatabaseKey(): Boolean =
        this is TdlThrowable && (code == WRONG_KEY_CODE || message == WRONG_KEY_MESSAGE)

    /** Vrací `false`, aby šlo psát `return failStart(…)`. */
    private fun failStart(failure: Throwable): Boolean {
        logger.e(failure) { "setTdlibParameters selhalo." }
        _authStage.value = AuthStage.Failed(failure.userMessage(Res.string.auth_error_start_failed))
        return false
    }

    /**
     * Zapne notifikační API TDLib.
     *
     * **Ve výchozím stavu je vypnuté**: `notification_group_count_max` je 0, což znamená, že TDLib
     * `UpdateNotificationGroup` vůbec negeneruje. Bez tohohle volání je celá notifikační vrstva
     * mrtvá a nedá se to nijak poznat — nepřijde žádná chyba, prostě se nic neděje.
     *
     * Povolený rozsah obou voleb je 1–25.
     */
    private suspend fun enableNotifications() {
        client.setOption(
            name = "notification_group_count_max",
            value = OptionValueInteger(value = NOTIFICATION_GROUP_COUNT_MAX),
        )
            .toResult()
            .onFailure { logger.e(it) { "Nepodařilo se zapnout notifikace." } }

        client.setOption(
            name = "notification_group_size_max",
            value = OptionValueInteger(value = NOTIFICATION_GROUP_SIZE_MAX),
        )
            .toResult()
            .onFailure { logger.e(it) { "Nepodařilo se nastavit velikost skupiny notifikací." } }

        logger.d { "Notifikační API zapnuto." }
    }

    /**
     * Jazyk, ve kterém server posílá své texty, určuje dvojice voleb: `localization_target`
     * (která sada řetězců) a `language_pack_id` (který jazyk v ní). **Bez cíle je seznam balíčků
     * prázdný a server mluví anglicky** — proto Plume dřív dostával kategorie emoji jako „Love".
     * Cíl je „android" na všech platformách: z balíčku se nečte žádný řetězec, jde jen o jazyk.
     *
     * Ověřeno sondou: s „de" přišly kategorie emoji německy (Liebe, Zustimmung…). Čeština
     * oficiální balíček MÁ, ale zrovna kategorie a styly AI server česky nevrací — přijdou
     * anglicky i s ním. Volby si TDLib pamatuje; mění se jen, když se jazyk opravdu změnil.
     */
    override suspend fun syncLanguagePack(languageCode: String) {
        client.setOption(name = LOCALIZATION_TARGET_OPTION, value = OptionValueString(value = LOCALIZATION_TARGET))
            .toResult()
            .onFailure {
                logger.w(it) { "Cíl lokalizace se nepodařilo nastavit." }
                return
            }
        val packs = client.getLocalizationTargetInfo(onlyLocal = false).toResult()
            .onFailure { logger.w(it) { "Seznam jazykových balíčků se nepodařilo načíst." } }
            .getOrNull()?.languagePacks?.filter { it.isOfficial }?.map { it.id } ?: return
        val pack = languagePackFor(languageCode, packs)
        val current = (client.getOption(name = LANGUAGE_PACK_OPTION).toResult().getOrNull() as? OptionValueString)?.value.orEmpty()
        if (pack == current) return
        client.setOption(name = LANGUAGE_PACK_OPTION, value = OptionValueString(value = pack))
            .toResult()
            .onSuccess { logger.i { "Jazykový balíček Telegramu: „$pack“ (jazyk aplikace $languageCode)." } }
            .onFailure { logger.w(it) { "Jazykový balíček se nepodařilo nastavit." } }
    }

    override suspend fun tdlibVersion(): String? {
        suspend fun option(name: String) =
            (client.getOption(name = name).toResult().getOrNull() as? OptionValueString)?.value?.takeIf { it.isNotBlank() }
        val version = option(VERSION_OPTION) ?: return null
        val commit = option(COMMIT_HASH_OPTION)?.take(SHORT_COMMIT)
        return if (commit == null) version else "$version ($commit)"
    }

    override suspend fun submitPhoneNumber(phoneNumber: String): Result<Unit> =
        client.setAuthenticationPhoneNumber(phoneNumber = phoneNumber)
            .toResult()
            .map { }

    override suspend fun submitCode(code: String): Result<Unit> =
        client.checkAuthenticationCode(code = code)
            .toResult()
            .map { }

    /**
     * Důvod je „uživatel o to požádal" — TDLib jinak zná jen selhané ověření Firebase, které
     * tady nenastává. `null` („nevíme") by šlo taky, ale server pak nedostane, co víme.
     */
    override suspend fun resendCode(): Result<Unit> =
        client.resendAuthenticationCode(reason = ResendCodeReasonUserRequest())
            .toResult()
            .map { }

    override suspend fun submitEmailAddress(email: String): Result<Unit> =
        client.setAuthenticationEmailAddress(emailAddress = email)
            .toResult()
            .map { }

    override suspend fun submitEmailCode(code: String): Result<Unit> =
        client.checkAuthenticationEmailCode(code = EmailAddressAuthenticationCode(code = code))
            .toResult()
            .map { }

    /**
     * V `WaitEmailCode` posílá `resendAuthenticationCode` kód znovu na zadanou adresu
     * (`AuthManager::resend_authentication_code` v TDLib) — důvod tam nehraje roli.
     */
    override suspend fun resendEmailCode(): Result<Unit> =
        client.resendAuthenticationCode(reason = ResendCodeReasonUserRequest())
            .toResult()
            .map { }

    /**
     * **`TASK_ALREADY_EXISTS` po žádosti s čekáním je úspěch, ne chyba.** Server tak odpoví,
     * když reset rozjel a čeká se; TDLib to ví a sám pošle nový stav s
     * `EmailAddressResetStatePending` (`AuthManager::on_reset_email_address_result`), chybu
     * ale volajícímu vrátí taky. Hláška by stála vedle odpočtu, který říká opak. Při čekání,
     * které už běží, je to naopak opravdu „ještě ne" a projde jako chyba.
     */
    override suspend fun resetEmailAddress(): Result<Unit> {
        val startsWait = (_authStage.value as? AuthStage.WaitEmailCode)?.reset is EmailReset.Available
        return client.resetAuthenticationEmailAddress()
            .toResult()
            .map { }
            .recoverCatching { failure ->
                if (!(startsWait && failure.message == RESET_ALREADY_REQUESTED)) throw failure
            }
    }

    override suspend fun submitPassword(password: String): Result<Unit> =
        client.checkAuthenticationPassword(password = password)
            .toResult()
            .map { }

    override suspend fun requestPasswordRecovery(): Result<Unit> =
        client.requestAuthenticationPasswordRecovery()
            .toResult()
            .map { }

    override suspend fun checkPasswordRecoveryCode(code: String): Result<Unit> =
        client.checkAuthenticationPasswordRecoveryCode(recoveryCode = code)
            .toResult()
            .map { }

    override suspend fun recoverPassword(code: String, newPassword: String, newHint: String): Result<Unit> =
        client.recoverAuthenticationPassword(
            recoveryCode = code,
            newPassword = newPassword,
            newHint = newHint,
        )
            .toResult()
            .map { }

    override suspend fun startQrLogin(): Result<Unit> =
        client.requestQrCodeAuthentication(otherUserIds = otherUserIds().toLongArray())
            .toResult()
            .map { }

    /**
     * `destroy`, ne `logOut`: odhlašovat není co (účet ještě není) a `logOut` navíc chce funkční
     * připojení — právě to nemusí mít ten, kdo se z QR vrací kvůli tomu, že nemá čím kód
     * naskenovat. `destroy` funguje offline a smí se volat před autorizací.
     *
     * Totéž platí z kódu a z hesla: dokud heslo nesedí, server přihlášení nedokončil
     * (`SESSION_PASSWORD_NEEDED`), takže mezi aktivními relacemi po `destroy` nic nezůstane.
     *
     * Zavřený klient se nahradí novým v `onClientClosed`; ten začne od `WaitTdlibParameters`
     * a sám dojde k zadání čísla.
     */
    override suspend fun restartLogin(): Result<Unit> {
        restartingLogin = true
        return client.destroy()
            .toResult()
            .map { }
            .onFailure { restartingLogin = false }
    }

    /**
     * Převod a řazení běží na `Dispatchers.Default`, ne na vlákně volajícího. Je to dvě stě
     * zemí, každá s překladem názvu od systému (na Androidu první sáhnutí do dat CLDR) —
     * na hlavním vlákně to při studeném startu přetíženého emulátoru trvalo sekundy a skončilo
     * v ANR.
     */
    override suspend fun countries(): Result<List<Country>> =
        client.getCountries()
            .toResult()
            .map { countries ->
                withContext(Dispatchers.Default) {
                    countries.countries
                        .filterNot { it.isHidden }
                        .mapNotNull { info -> info.toCountry() }
                        .sortedByName()
                }
            }

    /**
     * Překlad názvu dává systém, ne TDLib — ten před autorizací vrací anglické názvy. Anglický
     * název se přesto nese dál, protože se podle něj taky hledá.
     */
    private fun CountryInfo.toCountry(fallbackCallingCode: String? = null): Country? {
        val calling = callingCodes.firstOrNull() ?: fallbackCallingCode ?: return null
        return Country(
            code = countryCode,
            name = localizedCountryName(countryCode) ?: name,
            englishName = englishName,
            flagEmoji = flagEmoji,
            callingCode = "+$calling",
        )
    }

    override suspend fun suggestedCountryCode(): Result<String> =
        client.getCountryCode()
            .toResult()
            .map { it.text }

    override suspend fun phoneNumberInfo(prefix: String): Result<PhoneNumberDetails> =
        client.getPhoneNumberInfoSync(languageCode = platformLanguageCode, phoneNumberPrefix = prefix)
            .toResult()
            .map { info ->
                PhoneNumberDetails(
                    country = info.country?.toCountry(fallbackCallingCode = info.countryCallingCode),
                    callingCode = info.countryCallingCode,
                    mask = info.formattedPhoneNumber,
                )
            }

    override suspend fun logOut(): Result<Unit> =
        client.logOut()
            .toResult()
            .map { }

    /**
     * Klient nemusí být přihlášený (zrušené přidání účtu) a po odhlášení už je to nový klient
     * u zadání čísla, takže `close` / `destroy`, ne `logOut`: obojí funguje v kterémkoli stavu
     * i bez připojení. Konec se pozná podle konce odběru stavu, jako u odhlášení
     * ([onClientClosed]); strop je pojistka, kdyby zavření nedoběhlo.
     *
     * Druhé volání po dokončeném zavření nedělá nic: na desktopu zavírá klienty hook při
     * ukončení (`DesktopShutdown`) i po tréninkovém běhu nebo před instalací aktualizace,
     * a požadavek na zavřený klient by jen čekal na odpověď, která nepřijde.
     */
    override suspend fun shutdown(destroy: Boolean) {
        if (shutDown.isCompleted) return
        shuttingDown = true
        val result = if (destroy) client.destroy() else client.close()
        result.toResult()
            .onFailure { logger.w(it) { "Klienta TDLib se nepodařilo ukončit." } }
            .onSuccess { withTimeoutOrNull(SHUTDOWN_TIMEOUT) { shutDown.await() } }
    }

    override suspend fun me(): Result<AccountInfo> =
        client.getMe()
            .toResult()
            .map { user ->
                AccountInfo(
                    id = user.id,
                    firstName = user.firstName,
                    lastName = user.lastName,
                    phoneNumber = user.phoneNumber,
                    username = user.usernames?.editableUsername?.takeIf { it.isNotBlank() },
                    photoFileId = user.profilePhoto?.small?.id,
                )
            }

    private companion object {
        const val LOCALIZATION_TARGET_OPTION = "localization_target"
        const val LOCALIZATION_TARGET = "android"
        const val LANGUAGE_PACK_OPTION = "language_pack_id"
        const val VERSION_OPTION = "version"
        const val COMMIT_HASH_OPTION = "commit_hash"
        const val SHORT_COMMIT = 7
        /** Kolik chatů naráz může mít aktivní notifikace. Povolený rozsah TDLib je 1–25. */
        const val NOTIFICATION_GROUP_COUNT_MAX = 5L

        /** Kolik notifikací se drží v jedné skupině (chatu). */
        const val NOTIFICATION_GROUP_SIZE_MAX = 10L


        /** Maska, kterou TDLib dosadí, když server žádnou neposlal (`AuthManager::on_sent_code`). */
        const val UNKNOWN_EMAIL_PATTERN = "<unknown>"

        /** Odpověď `auth.resetLoginEmail`, když reset už běží (dokumentace metody). */
        const val RESET_ALREADY_REQUESTED = "TASK_ALREADY_EXISTS"


        const val WRONG_KEY_CODE = 401
        const val WRONG_KEY_MESSAGE = "Wrong database encryption key"
    }
}

/** Jen kvůli místu a seskupení v Crashlytics, viz `declineVerification`. */
private class ApplicationVerificationRequired(kind: String) : IllegalStateException("Application verification required: $kind")

/**
 * Podoba kódu pro UI. `when` je schválně bez `else`: `AuthenticationCodeType` je sealed, takže
 * nový způsob doručení v novější TDLib rozbije překlad, místo aby tiše spadl na obyčejné pole.
 *
 * Délka se bere jen v rozumném rozsahu ([CODE_DIGITS]). Nesmyslná hodnota od serveru by
 * znamenala nula políček, tedy pole, do kterého se nedá psát; mimo rozsah se proto vrátí
 * `null` a zůstane obyčejné pole, které funguje vždycky.
 */
internal fun AuthenticationCodeType.toAuthCode(): AuthCode = when (this) {
    is AuthenticationCodeTypeTelegramMessage -> AuthCode(digitsOrNull(length), CodeDelivery.TelegramApp)
    is AuthenticationCodeTypeSms -> AuthCode(digitsOrNull(length), CodeDelivery.Sms)
    is AuthenticationCodeTypeFirebaseAndroid -> AuthCode(digitsOrNull(length), CodeDelivery.Sms)
    is AuthenticationCodeTypeFirebaseIos -> AuthCode(digitsOrNull(length), CodeDelivery.Sms)
    is AuthenticationCodeTypeCall -> AuthCode(digitsOrNull(length), CodeDelivery.Call)
    is AuthenticationCodeTypeMissedCall -> AuthCode(digitsOrNull(length), CodeDelivery.CallerNumber)
    // Prozvonění nese vzor čísla, ne počet číslic — kolik jich uživatel opíše, dopředu nevíme.
    is AuthenticationCodeTypeFlashCall -> AuthCode(digits = null, CodeDelivery.CallerNumber)
    is AuthenticationCodeTypeFragment -> AuthCode(digitsOrNull(length), CodeDelivery.Fragment)
    is AuthenticationCodeTypeSmsWord -> AuthCode(digits = null, CodeDelivery.Word)
    is AuthenticationCodeTypeSmsPhrase -> AuthCode(digits = null, CodeDelivery.Phrase)
}

internal fun digitsOrNull(length: Int): Int? = length.takeIf { it in CODE_DIGITS }

/**
 * Délky kódu, ze kterých se dá nakreslit řada políček. Telegram posílá pětimístné a šestimístné;
 * horní mez je na to, aby se políčka vešla i na úzký telefon.
 */
private val CODE_DIGITS = 1..8

/** Jak dlouho se čeká na zavření klienta při [TdlTelegramSession.shutdown]. */
private val SHUTDOWN_TIMEOUT = 10.seconds

/** Kód poslaný na telefonní číslo: podoba, jiná cesta a lhůta — přihlášení i změna čísla. */
internal fun AuthenticationCodeInfo.toPhoneChangeCode(): PhoneChangeCode = PhoneChangeCode(
    code = type.toAuthCode(),
    next = nextType?.toAuthCode()?.delivery,
    resendTimeout = timeout.coerceAtLeast(0),
)

/**
 * Země podle názvu, bez ohledu na diakritiku a velikost písmen. TDLib řadí podle KÓDU země
 * (AD, AE, AF…), což pro čtenáře není pořadí. Výjimka z pravidla „pořadí necháváme od TDLib":
 * u chatů je to pořadí, na které je uživatel zvyklý z jiných klientů, tady je to náhodná řada.
 *
 * **Klíč se počítá jednou na zemi, ne při každém porovnání.** `sortedBy` ho volá
 * v komparátoru, tedy pro dvě stě zemí zhruba tři tisíce krát.
 */
internal fun List<Country>.sortedByName(): List<Country> =
    map { foldDiacritics(it.name).lowercase() to it }
        .sortedBy { it.first }
        .map { it.second }
