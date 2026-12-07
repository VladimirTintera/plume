package eu.tintera.plume.features.settings

import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import eu.tintera.plume.core.ai.variantFor
import eu.tintera.plume.core.ai.provider
import eu.tintera.plume.core.ai.chooseProvider
import eu.tintera.plume.core.ai.AiTask
import eu.tintera.plume.core.ai.AiModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.ai.AiProvider
import eu.tintera.ai.core.DownloadStoppedException
import eu.tintera.plume.core.ai.LiteRtModel
import eu.tintera.ai.core.MeteredNetwork
import eu.tintera.ai.core.ModelDownload
import eu.tintera.ai.core.ModelVariant
import eu.tintera.ai.core.NoMeteredNetwork
import eu.tintera.ai.core.NotEnoughSpaceException
import eu.tintera.ai.core.RuntimeInstallException
import eu.tintera.ai.core.OnDeviceAi
import eu.tintera.ai.core.OnDeviceAiStatus
import eu.tintera.plume.core.settings.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** Stav modelu, jak ho ukazuje Nastavení. */
sealed interface OnDeviceModelState {
    data object Checking : OnDeviceModelState
    data object Unsupported : OnDeviceModelState
    data object Downloadable : OnDeviceModelState
    /** [progress] je `null`, dokud stahování neohlásí první bajty. */
    data class Downloading(val progress: ModelDownload?) : OnDeviceModelState
    data object DownloadFailed : OnDeviceModelState
    /**
     * Model se ani nezačal stahovat: runtime, na kterém běží (na Androidu součást z Google Play),
     * se nepodařilo doinstalovat. [code] je kód od Google Play, když nějaký je.
     */
    data class RuntimeInstallFailed(val code: Int?) : OnDeviceModelState
    /** Model je stažený zčásti a stahování neběží (zastavené, nebo po selhání a restartu). */
    data object Paused : OnDeviceModelState
    data object NotEnoughSpace : OnDeviceModelState
    data class Ready(val name: String?, val tokenLimit: Int?) : OnDeviceModelState
}

/**
 * Volba „AI v zařízení", zapnuté modely, jejich stažení a co čím počítat.
 *
 * Sledování stahování běží v [appScope], ne ve `viewModelScope`: trvá minuty a odchod
 * z Nastavení ho nemá zrušit. Nová obrazovka se k běžícímu stahování připojí (`download()` ve
 * stavu `Downloading`), takže průběh ukáže znovu. Gemmu přitom stahuje úloha WorkManageru, ne
 * tahle korutina — přežije i zabití procesu (viz `ModelDownloadWorker`).
 *
 * **Stav se vede pro každý model zvlášť** ([states]): zapnuté můžou být Gemini Nano i Gemma
 * naráz a každá má vlastní stažení. Volba varianty (preview, rychlá, jiná Gemma) je jiný model,
 * takže se stav toho modelu čte znovu. Stav se čte i u vypnutého modelu: stažená Gemma zabírá
 * gigabajty, i když ji nic nepoužívá, a musí jít smazat.
 */
class OnDeviceAiSettingsViewModel(
    private val settings: AppSettings,
    private val ai: OnDeviceAi,
    private val appScope: CoroutineScope,
    /**
     * Hlídá platforma úsporný režim a přehřátí (`DeviceLoad`)? Jen pak má smysl věta, že pod nimi
     * stahovaný model sám nic nepočítá; desktop zátěž nesleduje a věta by slibovala něco, co
     * se tam neděje.
     */
    val tracksLoad: Boolean = true,
    /** Placená síť; [NoMeteredNetwork] = platforma ji nepozná a volba „jen přes Wi-Fi" se nenabízí. */
    private val meteredNetwork: MeteredNetwork = NoMeteredNetwork,
) : ViewModel() {

    private val logger = Logger.withTag("OnDeviceAi")

    val enabled: StateFlow<Boolean> = settings.onDeviceAiEnabled
    val models: StateFlow<AiModels> = settings.onDeviceAiModels

    private val _states = MutableStateFlow<Map<AiProvider, OnDeviceModelState>>(emptyMap())

    /** Stav každého modelu, který zařízení umí. Chybí-li model, ještě se zjišťuje. */
    val states: StateFlow<Map<AiProvider, OnDeviceModelState>> = _states.asStateFlow()

    /**
     * Co zařízení umí: kteří poskytovatelé a které modely Gemma. `null` = ještě nevíme.
     *
     * U Gemini Nano se ptá na VÝCHOZÍ variantu, ne na tu zvolenou: preview nebo rychlá může
     * chybět zvlášť, a kvůli tomu by celá sekce zmizela uživateli, který model má. Ze stejného
     * důvodu je to samostatný tok a ne odvozenina z [states] — ten se při každé změně varianty
     * vrací na `Checking` a sekce by problikávala.
     */
    val availability: StateFlow<AiAvailability?> = ai.availability()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * Komu by úlohu dalo „Automaticky" — pro popisek řádku („Automaticky (Gemini Nano)"). Bez
     * něj by volba nic neříkala: kdo nevidí, co automatika vybrala, nepozná, jestli ji měnit.
     */
    val automatic: StateFlow<Map<AiTask, AiProvider>> = combine(models, states) { models, states ->
        val automatic = models.copy(assigned = emptyMap())
        AiTask.entries.associateWith { task -> chooseProvider(task, automatic) { states[it].asStatus() } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val downloads = mutableMapOf<AiProvider, Job>()

    init {
        viewModelScope.launch {
            val providers = availability.filterNotNull().first().providers
            // Změna varianty = jiný model; rozběhnuté čtení stavu pro tu předchozí se zahodí.
            providers.forEach { provider ->
                launch {
                    models.map { it.variant(provider) }.distinctUntilChanged().collectLatest { refresh(it) }
                }
            }
        }
        // Zapnutý model (nebo model Gemmy), který tu není, se vymění za dostupný — jinak by
        // sekce ukazovala volbu, kterou zařízení nesplní, a funkce by se nenabídly.
        viewModelScope.launch {
            availability.filterNotNull().collect { available ->
                supportedModels(models.value, available)?.let(settings::setOnDeviceAiModels)
            }
        }
    }

    fun setEnabled(on: Boolean) {
        settings.setOnDeviceAiEnabled(on)
    }

    val replySuggestions: StateFlow<Boolean> = settings.replySuggestionsEnabled

    fun setReplySuggestions(on: Boolean) = settings.setReplySuggestionsEnabled(on)

    val scamWarnings: StateFlow<Boolean> = settings.scamWarningsEnabled

    fun setScamWarnings(on: Boolean) = settings.setScamWarningsEnabled(on)

    val chatTriage: StateFlow<Boolean> = settings.chatTriageEnabled

    val backgroundPhotos: StateFlow<Boolean> = settings.backgroundPhotoDescriptions

    fun setBackgroundPhotos(on: Boolean) = settings.setBackgroundPhotoDescriptions(on)

    /**
     * Umí připravený model popsat fotku (dnes Gemma)? Jen pak má smysl volba popisů na pozadí.
     * Počítá se znovu se změnou modelů i jejich stavu — dostažená Gemma ji zpřístupní.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val canDescribePhotos: StateFlow<Boolean> = combine(models, states) { models, _ -> models }
        .mapLatest { models ->
            runCatching { ai.canDescribeImage(ai.variantFor(AiTask.PhotoDescription, models)) }.getOrDefault(false)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setChatTriage(on: Boolean) = settings.setChatTriageEnabled(on)

    fun setPreview(on: Boolean) = settings.setOnDeviceAiModels(models.value.copy(preview = on))

    fun setFast(on: Boolean) = settings.setOnDeviceAiModels(models.value.copy(fast = on))

    /** Zvolí velikost modelu: soubor patří Gemmě, Qwenu, nebo EuroLLM ([LiteRtModel.provider]). */
    fun setSize(model: LiteRtModel) = settings.setOnDeviceAiModels(
        when (model.provider) {
            AiProvider.Qwen -> models.value.copy(qwen = model)
            AiProvider.EuroLlm -> models.value.copy(euroLlm = model)
            AiProvider.Aya -> models.value.copy(aya = model)
            else -> models.value.copy(gemma = model)
        },
    )

    /**
     * Zapne nebo vypne model. **Poslední zapnutý vypnout nejde** (přepínač je pak neaktivní):
     * vypnout AI celou je vypínač nahoře, tady se jen volí, čím počítat.
     *
     * Vypnutí rozběhnuté stahování zastaví (stažená část zůstane a jde zahodit) — jinak by úloha
     * WorkManageru stahovala gigabajty modelu, o který uživatel právě řekl, že nestojí. Stažený
     * model se NEMAŽE: zpátky zapnutý je hned připravený a smazat ho jde zvlášť.
     */
    fun setModelEnabled(provider: AiProvider, on: Boolean) {
        val current = models.value
        if (!on && current.enabled == setOf(provider)) return
        settings.setOnDeviceAiModels(current.copy(enabled = if (on) current.enabled + provider else current.enabled - provider))
        if (!on && states.value[provider] is OnDeviceModelState.Downloading) stopDownload(provider)
    }

    /** Přiřadí úlohu modelu; `null` = automaticky (výchozí, neukládá se). */
    fun assign(task: AiTask, provider: AiProvider?) {
        val current = models.value
        val assigned = if (provider == null) current.assigned - task else current.assigned + (task to provider)
        settings.setOnDeviceAiModels(current.copy(assigned = assigned))
    }

    /** Smaže stažený model (jen u modelu, který stahuje aplikace). Gigabajty zpátky. */
    fun delete(provider: AiProvider) {
        val target = models.value.variant(provider)
        appScope.launch {
            try {
                ai.delete(target)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.w(e) { "Model se nepodařilo smazat ($target)" }
            }
            if (isCurrent(target)) refresh(target)
        }
    }

    /** Zastaví stahování modelu, který stahuje aplikace. Stažená část zůstává. */
    fun stopDownload(provider: AiProvider) {
        val target = models.value.variant(provider)
        appScope.launch {
            try {
                ai.stopDownload(target)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.w(e) { "Stahování se nepodařilo zastavit ($target)" }
            }
        }
    }

    /**
     * Nabízí se volba „jen přes Wi-Fi"? Jen kde platforma placenou síť pozná (Android); na
     * desktopu by slibovala něco, co se nestane.
     */
    val wifiOnlyOffered: Boolean = meteredNetwork !== NoMeteredNetwork

    val wifiOnly: StateFlow<Boolean> = settings.modelDownloadWifiOnly

    private val _mobileDataPrompt = MutableStateFlow<AiProvider?>(null)

    /** Model, u kterého se mimo Wi-Fi ptáme, jestli stahovat přes data ([download]). */
    val mobileDataPrompt: StateFlow<AiProvider?> = _mobileDataPrompt.asStateFlow()

    /** Smí stahování podle Nastavení přes data? Bez volby (desktop) vždycky. */
    private fun mobileDataAllowed() = !wifiOnlyOffered || !wifiOnly.value

    /**
     * Zapne/vypne stahování jen přes Wi-Fi. Platí i pro stahování, které právě běží nebo čeká
     * na Wi-Fi: po povolení dat se čekající rozběhne, po zákazu na datech běžící počká.
     */
    fun setWifiOnly(on: Boolean) {
        settings.setModelDownloadWifiOnly(on)
        states.value.filterValues { it is OnDeviceModelState.Downloading }.keys.forEach { provider ->
            val target = models.value.variant(provider)
            if (!target.appManaged) return@forEach
            appScope.launch {
                try {
                    ai.setDownloadNetwork(target, mobileData = !on)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logger.w(e) { "Síť stahování se nepodařilo změnit ($target)" }
                }
            }
        }
    }

    /**
     * Ťuknutí na Stáhnout. S volbou „jen přes Wi-Fi" na placené síti se napřed zeptá
     * ([mobileDataPrompt]): gigabajty přes data jedním ťuknutím nikdo nechce omylem.
     */
    fun download(provider: AiProvider) {
        if (downloads[provider]?.isActive == true) return
        if (models.value.variant(provider).appManaged && !mobileDataAllowed() && meteredNetwork.isMetered()) {
            _mobileDataPrompt.value = provider
            return
        }
        startDownload(provider, mobileData = mobileDataAllowed())
    }

    /** Odpověď na [mobileDataPrompt]: stáhnout hned, přes data (jen tohle stažení). */
    fun downloadOverMobileData() {
        val provider = _mobileDataPrompt.value ?: return
        _mobileDataPrompt.value = null
        startDownload(provider, mobileData = true)
    }

    /**
     * Odpověď na [mobileDataPrompt]: stahování naplánovat a počkat na Wi-Fi. I při zavření
     * dialogu mimo tlačítka — uživatel o model řekl a čekání na Wi-Fi nic nestojí.
     */
    fun downloadOnWifi() {
        val provider = _mobileDataPrompt.value ?: return
        _mobileDataPrompt.value = null
        startDownload(provider, mobileData = false)
    }

    private fun startDownload(provider: AiProvider, mobileData: Boolean) {
        if (downloads[provider]?.isActive == true) return
        val target = models.value.variant(provider)
        setState(provider, OnDeviceModelState.Downloading(null))
        downloads[provider] = appScope.launch {
            try {
                ai.download(target, mobileData).collect { progress ->
                    if (isCurrent(target)) setState(provider, OnDeviceModelState.Downloading(progress))
                }
                if (isCurrent(target)) refresh(target)
            } catch (e: CancellationException) {
                throw e
            } catch (e: DownloadStoppedException) {
                if (isCurrent(target)) setState(provider, OnDeviceModelState.Paused)
            } catch (e: NotEnoughSpaceException) {
                logger.i(e) { "Na model není místo ($target)" }
                if (isCurrent(target)) setState(provider, OnDeviceModelState.NotEnoughSpace)
            } catch (e: RuntimeInstallException) {
                logger.w(e) { "Runtime modelu se nepodařilo doinstalovat ($target)" }
                if (isCurrent(target)) setState(provider, OnDeviceModelState.RuntimeInstallFailed(e.code))
            } catch (e: Exception) {
                logger.w(e) { "Model se nepodařilo stáhnout ($target)" }
                if (isCurrent(target)) setState(provider, OnDeviceModelState.DownloadFailed)
            }
        }
    }

    /** Je [variant] pořád to, co je u jejího modelu zvolené? Jinak se její výsledek zahodí. */
    private fun isCurrent(variant: ModelVariant) = models.value.variant(variant.provider) == variant

    private fun setState(provider: AiProvider, state: OnDeviceModelState) {
        _states.update { it + (provider to state) }
    }

    private suspend fun refresh(variant: ModelVariant) {
        val provider = variant.provider
        setState(provider, OnDeviceModelState.Checking)
        val state = when (runCatching { ai.status(variant) }.getOrDefault(OnDeviceAiStatus.Unsupported)) {
            OnDeviceAiStatus.Unsupported -> OnDeviceModelState.Unsupported
            OnDeviceAiStatus.Downloadable -> OnDeviceModelState.Downloadable
            OnDeviceAiStatus.Paused -> OnDeviceModelState.Paused
            // Připojení k běžícímu stahování, ne nové ťuknutí: bez dotazu na síť.
            OnDeviceAiStatus.Downloading -> {
                startDownload(provider, mobileData = mobileDataAllowed())
                return
            }
            OnDeviceAiStatus.Ready -> ai.info(variant).let { OnDeviceModelState.Ready(it?.name, it?.tokenLimit) }
        }
        setState(provider, state)
    }
}

/**
 * Stav z obrazovky pro výběr „Automaticky" ([chooseProvider]). Rozhoduje jen připravený model
 * a model, který zařízení neumí; ostatní stavy (stahuje se, dá se stáhnout, ještě nevíme) jsou
 * pro výběr totéž — model tu je, jen ještě ne připravený.
 */
private fun OnDeviceModelState?.asStatus(): OnDeviceAiStatus = when (this) {
    is OnDeviceModelState.Ready -> OnDeviceAiStatus.Ready
    OnDeviceModelState.Unsupported -> OnDeviceAiStatus.Unsupported
    else -> OnDeviceAiStatus.Downloadable
}

/**
 * Co zařízení umí: kteří poskytovatelé a které stahované modely. Ptá se ho ViewModel sekce
 * i seznam sekcí Nastavení, který sekci AI v zařízení bez modelu vůbec nenabízí.
 *
 * U Gemini Nano se ptá na VÝCHOZÍ variantu, ne na tu zvolenou: preview nebo rychlá může chybět
 * zvlášť, a kvůli tomu by celá sekce zmizela uživateli, který model má. **Stahovaný poskytovatel
 * je tu, když zařízení unese aspoň jednu jeho velikost** — telefon se 6 GB na Qwen3 4B nestačí,
 * na Qwen3 0,6B ano, a výchozí (největší) velikost by ho jinak schovala celý.
 */
fun OnDeviceAi.availability(): Flow<AiAvailability> = flow {
    val models = LiteRtModel.entries.filter { status(it.variant) != OnDeviceAiStatus.Unsupported }
    emit(
        AiAvailability(
            providers = AiProvider.entries.filter { provider ->
                if (LiteRtModel.entries.any { it.provider == provider }) {
                    models.any { it.provider == provider }
                } else {
                    status(AiModels().variant(provider)) != OnDeviceAiStatus.Unsupported
                }
            },
            models = models,
        ),
    )
}.catch { emit(AiAvailability(emptyList(), emptyList())) }

/** Co zařízení umí: dostupní poskytovatelé a stahované modely, které se tu dají pustit. */
data class AiAvailability(val providers: List<AiProvider>, val models: List<LiteRtModel>) {
    /** Velikosti modelu [provider], které zařízení unese, od největší. */
    fun sizes(provider: AiProvider): List<LiteRtModel> = models.filter { it.provider == provider }
}

/**
 * Modely opravené na to, co zařízení umí, nebo `null`, když jsou v pořádku.
 *
 * Zapnutý model, který tu není (telefon bez AICore, uložená volba z jiného zařízení, výchozí
 * Gemini Nano na iOS), se vypustí; když tím nezbude žádný, zapne se první dostupný. Velikost
 * Gemmy nebo Qwenu, na kterou nestačí paměť, se vymění za největší, na kterou ano. Ruční přiřazení se nechávají —
 * přiřazení k nezapnutému modelu se nepočítá ([AiModels.assignment]), a kdyby se model vrátil
 * (obnova zálohy), platí zase. Bez dostupného poskytovatele se nemění nic: sekce se pak vůbec
 * nenabízí a opravovat není co.
 */
fun supportedModels(current: AiModels, available: AiAvailability): AiModels? {
    val first = available.providers.firstOrNull() ?: return null
    val enabled = current.enabled.filterTo(LinkedHashSet()) { it in available.providers }.ifEmpty { setOf(first) }
    fun size(chosen: LiteRtModel) = chosen.takeIf { it in available.models }
        ?: available.sizes(chosen.provider).firstOrNull()
        ?: chosen
    val fixed = current.copy(
        enabled = enabled,
        gemma = size(current.gemma),
        qwen = size(current.qwen),
        euroLlm = size(current.euroLlm),
        aya = size(current.aya),
    )
    return fixed.takeIf { it != current }
}
