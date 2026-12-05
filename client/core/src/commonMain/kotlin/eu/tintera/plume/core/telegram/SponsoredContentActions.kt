package eu.tintera.plume.core.telegram

/**
 * Zhlédnutí, kliknutí a nahlášení sponzorovaných zpráv a reklam ve videu, metriky zobrazení zpráv.
 */
interface SponsoredContentActions {
    /**
     * Nahlásí, že uživatel sponzorovanou zprávu viděl.
     *
     * Volá se teprve, když je na obrazovce **celý text** reklamy (bez tlačítka) — tak to
     * vyžaduje TDLib. Hlásit ji při prvním pixelu by znamenalo vykazovat zhlédnutí, která
     * se nestala.
     */
    suspend fun reportSponsoredView(chatId: Long, messageId: Long): Result<Unit>

    /**
     * Nahlásí kliknutí. Musí odejít dřív, než se otevře odkaz.
     *
     * [isMediaClick] = ťuknutí na médium reklamy, ne na tlačítko; [fromFullscreen] = kliknutí
     * z videa reklamy na celé obrazovce (tlačítko v prohlížeči médií).
     */
    suspend fun reportSponsoredClick(
        chatId: Long,
        messageId: Long,
        isMediaClick: Boolean = false,
        fromFullscreen: Boolean = false,
    ): Result<Unit>

    /**
     * Krok nahlášení sponzorované zprávy moderátorům (`reportChatSponsoredMessage`). Průvodce
     * jako u chatu: úvodní požadavek bez [optionId], server se zeptá na důvod ([ReportStep.ChooseOption]).
     * Mezi důvody bývá i „skrýt reklamy", které bez Premium skončí [ReportStep.Ended].
     */
    suspend fun reportSponsored(chatId: Long, messageId: Long, optionId: ReportOptionId?): Result<ReportStep> =
        Result.failure(UnsupportedOperationException())

    /**
     * Reklamy k videu zprávy na celé obrazovce (`getVideoMessageAdvertisements`); `null`, když je
     * zpráva mít nemůže (`canGetVideoAdvertisements`) nebo server žádnou nedal.
     */
    suspend fun videoAds(chatId: Long, messageId: Long): Result<VideoAds?> = Result.success(null)

    /** Reklama nad videem byla celá na obrazovce (`viewVideoMessageAdvertisement`); jednou. */
    suspend fun reportVideoAdView(uniqueId: Long): Result<Unit> = Result.success(Unit)

    /** Ťuknutí na reklamu nad videem (`clickVideoMessageAdvertisement`); hlásí se PŘED otevřením. */
    suspend fun reportVideoAdClick(uniqueId: Long): Result<Unit> = Result.success(Unit)

    /** Krok nahlášení reklamy nad videem (`reportVideoMessageAdvertisement`); `null` = první požadavek. */
    suspend fun reportVideoAd(uniqueId: Long, optionId: ReportOptionId?): Result<ReportStep> =
        Result.failure(UnsupportedOperationException())

    /**
     * Jak dlouho a jak celou uživatel zprávu viděl (TDLib `sendMessageViewMetrics`).
     *
     * TDLib to PŘIKAZUJE: volá se, když zpráva zmizí z obrazovky na víc než 300 ms, obrazovka
     * zanikne, nebo zobrazení přesáhne 5 minut. Kdy přesně, počítá `MessageViewMetricsTracker`.
     */
    suspend fun reportViewMetrics(chatId: Long, metrics: MessageViewMetrics): Result<Unit>
}
