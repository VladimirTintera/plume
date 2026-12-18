package eu.tintera.plume.core.settings

import eu.tintera.plume.core.ai.AiModels
import eu.tintera.plume.core.ai.AiProvider
import eu.tintera.plume.core.ai.AiTask
import eu.tintera.plume.core.ai.LiteRtModel
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** AI v zařízení: zapnutí funkcí, vybrané modely a stahování modelů jen přes Wi-Fi. */
interface AiSettings {
    /**
     * Experimentální funkce s jazykovým modelem v zařízení (shrnutí konverzace, viz `core/ai`).
     *
     * Výchozí je `false`: model má gigabajty a funkce je jen pro toho, kdo o ni stojí.
     */
    val onDeviceAiEnabled: StateFlow<Boolean>

    /** Zapne/vypne funkce s modelem v zařízení. Neblokuje, jako [recordRecentEmoji]. */
    fun setOnDeviceAiEnabled(enabled: Boolean)

    /**
     * Nabízet návrhy odpovědi od modelu v zařízení.
     *
     * Vlastní volba vedle [onDeviceAiEnabled]: shrnutí se otevírá vědomě, kdežto návrhy vyskakují
     * samy pod rozhovorem, takže o ně nemusí stát ani ten, kdo shrnutí používá rád.
     * Výchozí `false`.
     */
    val replySuggestionsEnabled: StateFlow<Boolean>

    /** Zapne/vypne návrhy odpovědi. Neblokuje, jako [recordRecentEmoji]. */
    fun setReplySuggestionsEnabled(enabled: Boolean)

    /**
     * Popisovat fotky z chatů modelem v zařízení předem, na pozadí — jen na nabíječce (viz
     * `BackgroundPhotoDescriber`), aby šly najít podle toho, co na nich je. Výchozí `false`:
     * model běží sám bez ťuknutí a stahuje fotky.
     */
    val backgroundPhotoDescriptions: StateFlow<Boolean>

    fun setBackgroundPhotoDescriptions(enabled: Boolean)

    /**
     * Varovat u příchozí zprávy, která vypadá jako podvod (posouzení modelem v zařízení, viz
     * `ScamWarnings`). Vlastní volba ze stejného důvodu jako [replySuggestionsEnabled]: model
     * běží sám, bez ťuknutí, a stojí baterii. Výchozí `false`.
     */
    val scamWarningsEnabled: StateFlow<Boolean>

    /** Zapne/vypne varování před podvody. Neblokuje, jako [recordRecentEmoji]. */
    fun setScamWarningsEnabled(enabled: Boolean)

    /**
     * Odznak „čeká na odpověď" v seznamu chatů (posouzení modelem v zařízení, viz `ChatTriage`).
     * Vlastní volba ze stejného důvodu jako [scamWarningsEnabled]: model běží sám, bez ťuknutí.
     * Výchozí `false`.
     */
    val chatTriageEnabled: StateFlow<Boolean>

    /** Zapne/vypne odznak „čeká na odpověď". Neblokuje, jako [recordRecentEmoji]. */
    fun setChatTriageEnabled(enabled: Boolean)

    /**
     * Ikonka u zprávy, ve které je termín, číslo účtu nebo zásilky, a sheet s akcemi
     * (`findMessageContext`). Na rozdíl od [scamWarningsEnabled] výchozí `true`: rozpoznávají
     * pravidla v telefonu, nic se nestahuje ani neposílá a model se přidá, jen když si AI
     * v zařízení uživatel zapnul.
     */
    val messageContextEnabled: StateFlow<Boolean>

    /** Zapne/vypne akce u zpráv. Neblokuje, jako [recordRecentEmoji]. */
    fun setMessageContextEnabled(enabled: Boolean)

    /**
     * Přehled kanálů jen se ztlumenými kanály (čip „Ztlumené"), ne se všemi. Pamatuje se: kdo
     * chce přehled jen toho, co ztišil, nemá čip přepínat při každém otevření. Výchozí `false`.
     */
    val digestMutedOnly: StateFlow<Boolean>

    /** Přepne filtr přehledu kanálů. Neblokuje, jako [recordRecentEmoji]. */
    fun setDigestMutedOnly(mutedOnly: Boolean)

    /**
     * Zapnuté modely v zařízení (Gemini Nano, Gemma, i oba), jejich volby a ruční přiřazení
     * úloh. Funkce s modelem si z toho vybírá přes `variantFor(AiTask…)`, ne přímo. Výchozí
     * Gemini Nano, stabilní plná, všechno automaticky.
     */
    val onDeviceAiModels: StateFlow<AiModels>

    /** Uloží modely a přiřazení. Neblokuje, jako [recordRecentEmoji]. */
    fun setOnDeviceAiModels(models: AiModels)

    /**
     * Stahovat modely v zařízení jen přes Wi-Fi (neplacenou síť)? Mají stovky megabajtů až
     * gigabajty, takže výchozí `true`: mimo Wi-Fi se Nastavení před stažením zeptá a stahování
     * jinak počká. Jen kde platforma placenou síť pozná (`MeteredNetwork`).
     */
    val modelDownloadWifiOnly: StateFlow<Boolean>

    /** Zapne/vypne stahování modelů jen přes Wi-Fi. Neblokuje, jako [recordRecentEmoji]. */
    fun setModelDownloadWifiOnly(enabled: Boolean)
}

/** [AiSettings] nad společným [PreferencesStore]; [DataStoreAppSettings] na ni deleguje. */
internal class DataStoreAiSettings(store: PreferencesStore) : StoredSettings(store), AiSettings {
    override val onDeviceAiEnabled: StateFlow<Boolean> = value(false) { preferences ->
        preferences[ON_DEVICE_AI_ENABLED] ?: false
    }

    override fun setOnDeviceAiEnabled(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[ON_DEVICE_AI_ENABLED] = enabled }
        }
    }

    override val replySuggestionsEnabled: StateFlow<Boolean> = value(false) { preferences ->
        preferences[REPLY_SUGGESTIONS_ENABLED] ?: false
    }

    override fun setReplySuggestionsEnabled(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[REPLY_SUGGESTIONS_ENABLED] = enabled }
        }
    }

    override val backgroundPhotoDescriptions: StateFlow<Boolean> = value(false) { preferences ->
        preferences[BACKGROUND_PHOTO_DESCRIPTIONS] ?: false
    }

    override fun setBackgroundPhotoDescriptions(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[BACKGROUND_PHOTO_DESCRIPTIONS] = enabled }
        }
    }

    override val scamWarningsEnabled: StateFlow<Boolean> = value(false) { preferences ->
        preferences[SCAM_WARNINGS_ENABLED] ?: false
    }

    override fun setScamWarningsEnabled(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[SCAM_WARNINGS_ENABLED] = enabled }
        }
    }

    override val chatTriageEnabled: StateFlow<Boolean> = value(false) { preferences ->
        preferences[CHAT_TRIAGE_ENABLED] ?: false
    }

    override fun setChatTriageEnabled(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[CHAT_TRIAGE_ENABLED] = enabled }
        }
    }

    override val digestMutedOnly: StateFlow<Boolean> = value(false) { preferences ->
        preferences[DIGEST_MUTED_ONLY] ?: false
    }

    override fun setDigestMutedOnly(mutedOnly: Boolean) {
        scope.launch {
            edit { preferences -> preferences[DIGEST_MUTED_ONLY] = mutedOnly }
        }
    }

    override val messageContextEnabled: StateFlow<Boolean> = value(true) { preferences ->
        preferences[MESSAGE_CONTEXT_ENABLED] ?: true
    }

    override fun setMessageContextEnabled(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[MESSAGE_CONTEXT_ENABLED] = enabled }
        }
    }

    /*
     * Modely a model Gemmy se ukládají NÁZVEM (výčty, viz „Nastavení aplikace"), seznam jako
     * jeden řetězec oddělený mezerou, přiřazení jako „Úloha=Model". Neznámý název z novější
     * verze se přeskočí.
     *
     * Bez uloženého seznamu platí poskytovatel z doby, kdy šel vybrat jen jeden
     * (`on_device_ai_provider`), a bez něj Gemini Nano: kdo si Nano zapnul, nemá po aktualizaci
     * najednou stahovat gigabajty, a kdo měl Gemmu, nemá o ni přijít.
     */
    override val onDeviceAiModels: StateFlow<AiModels> = value(AiModels()) { preferences ->
        val legacy = AiProvider.entries.firstOrNull { it.name == preferences[ON_DEVICE_AI_PROVIDER] }
            ?: AiProvider.GeminiNano
        val enabled = preferences[ON_DEVICE_AI_MODELS]
            ?.split(' ')
            ?.mapNotNullTo(LinkedHashSet()) { name -> AiProvider.entries.firstOrNull { it.name == name } }
            ?.takeIf { it.isNotEmpty() }
            ?: setOf(legacy)
        AiModels(
            enabled = enabled,
            preview = preferences[ON_DEVICE_AI_PREVIEW] ?: false,
            fast = preferences[ON_DEVICE_AI_FAST] ?: false,
            gemma = LiteRtModel.entries.firstOrNull { it.name == preferences[ON_DEVICE_AI_GEMMA] }
                ?: LiteRtModel.E2B,
            // Výchozí je největší; na co zařízení nestačí, opraví `supportedModels`.
            qwen = LiteRtModel.entries.firstOrNull { it.provider == AiProvider.Qwen && it.name == preferences[ON_DEVICE_AI_QWEN] }
                ?: LiteRtModel.Qwen3_4B,
            euroLlm = LiteRtModel.entries.firstOrNull { it.provider == AiProvider.EuroLlm && it.name == preferences[ON_DEVICE_AI_EUROLLM] }
                ?: LiteRtModel.EuroLlm9B,
            aya = LiteRtModel.entries.firstOrNull { it.provider == AiProvider.Aya && it.name == preferences[ON_DEVICE_AI_AYA] }
                ?: LiteRtModel.AyaExpanse8B,
            assigned = preferences[ON_DEVICE_AI_TASKS].orEmpty().split(' ').mapNotNull { entry ->
                val parts = entry.split('=', limit = 2)
                val task = AiTask.entries.firstOrNull { it.name == parts.getOrNull(0) }
                val provider = AiProvider.entries.firstOrNull { it.name == parts.getOrNull(1) }
                if (task != null && provider != null) task to provider else null
            }.toMap(),
        )
    }

    override fun setOnDeviceAiModels(models: AiModels) {
        scope.launch {
            edit { preferences ->
                preferences[ON_DEVICE_AI_MODELS] = models.enabled.joinToString(" ") { it.name }
                preferences[ON_DEVICE_AI_PREVIEW] = models.preview
                preferences[ON_DEVICE_AI_FAST] = models.fast
                preferences[ON_DEVICE_AI_GEMMA] = models.gemma.name
                preferences[ON_DEVICE_AI_QWEN] = models.qwen.name
                preferences[ON_DEVICE_AI_EUROLLM] = models.euroLlm.name
                preferences[ON_DEVICE_AI_AYA] = models.aya.name
                preferences[ON_DEVICE_AI_TASKS] =
                    models.assigned.entries.joinToString(" ") { (task, provider) -> "${task.name}=${provider.name}" }
            }
        }
    }

    override val modelDownloadWifiOnly: StateFlow<Boolean> = value(true) { preferences ->
        preferences[MODEL_DOWNLOAD_WIFI_ONLY] ?: true
    }

    override fun setModelDownloadWifiOnly(enabled: Boolean) {
        scope.launch {
            edit { preferences -> preferences[MODEL_DOWNLOAD_WIFI_ONLY] = enabled }
        }
    }
}
