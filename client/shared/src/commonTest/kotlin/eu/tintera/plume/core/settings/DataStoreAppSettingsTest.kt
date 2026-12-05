package eu.tintera.plume.core.settings

import eu.tintera.plume.core.ai.LiteRtModel
import eu.tintera.plume.ui.tokens.ThemeColor
import eu.tintera.plume.core.ai.AiTask
import eu.tintera.plume.core.ai.AiProvider
import eu.tintera.plume.core.ai.AiModels
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import eu.tintera.plume.core.accounts.AccountSlot
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.fail

/**
 * Testy nad skutečným souborem.
 *
 * Běží na SKUTEČNÉM čase (`runBlocking` + `Dispatchers.Default`), ne na virtuálním `runTest`:
 * DataStore čte a zapisuje na vlastních vláknech a s testovacím plánovačem se to občas minulo —
 * test visel do minutového limitu. Každé čekání má proto limit, aby ze zaseknutí bylo selhání.
 */
class DataStoreAppSettingsTest {

    /** Každý test vlastní soubor — DataStore nad jedním souborem smí existovat jen jednou. */
    private fun tempPath(): String =
        (FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "plume-test-${Random.nextLong()}.preferences_pb").toString()

    private fun settingsTest(block: suspend (DataStoreAppSettings, CoroutineScope) -> Unit) = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            block(DataStoreAppSettings(createSettingsDataStore(tempPath()), scope), scope)
        } finally {
            scope.cancel()
        }
    }

    /**
     * Počká, až hodnota vyhoví [predicate].
     *
     * Při vypršení limitu selže vlastní hláškou: řekne, NA CO se čekalo a co bylo naposledy vidět.
     * Holý `withTimeout` hlásí jen „Timed out waiting for N ms", a z toho se u zápisu, který se
     * neprojevil, nedá poznat vůbec nic — přesně kvůli tomu se jedno selhání tohohle testu
     * nepodařilo vysvětlit a muselo se hádat.
     */
    private suspend fun <T> StateFlow<T>.awaitValue(what: String, predicate: (T) -> Boolean): T =
        try {
            withTimeout(WAIT_MS) { first(predicate) }
        } catch (timeout: TimeoutCancellationException) {
            fail("Čekání na „$what\" nedoběhlo za $WAIT_MS ms. Poslední hodnota: $value", timeout)
        }

    @Test
    fun vychoziJeEmoji() = settingsTest { settings, _ ->
        assertEquals(ExpressionMode.Emoji, settings.expressionMode.value)
    }

    @Test
    fun ulozenaHodnotaSeNacte() = settingsTest { settings, _ ->
        withTimeout(WAIT_MS) { settings.setExpressionMode(ExpressionMode.Stickers) }

        assertEquals(
            ExpressionMode.Stickers,
            settings.expressionMode.awaitValue("uložené Stickers") { it == ExpressionMode.Stickers },
        )
    }

    @Test
    fun posledniZalozkaSamolepekSeUlozi() = settingsTest { settings, _ ->
        assertEquals(null, settings.lastStickerTab.value)

        settings.setLastStickerTab("set:42")
        settings.lastStickerTab.awaitValue("uložená sada 42") { it == "set:42" }

        settings.setLastStickerTab("favorites")
        settings.lastStickerTab.awaitValue("uložené Oblíbené") { it == "favorites" }
    }

    @Test
    fun nedavnaEmojiNejnovejsiPrvniBezDuplicit() = settingsTest { settings, _ ->
        /*
         * Čeká se na CELÝ očekávaný seznam, ne jen na první položku.
         *
         * Nedoběhlý zápis pak selže hlášením, které říká, co se čekalo a co je v úložišti —
         * ne až závěrečným `assertEquals` o krok dál, kde už není poznat, který ze zápisů
         * se neprojevil.
         */
        val steps = listOf(
            "😀" to listOf("😀"),
            "👍" to listOf("👍", "😀"),
            // Znovu použité emoji se přesune na začátek, nepřidá se podruhé.
            "😀" to listOf("😀", "👍"),
            "👨‍👩‍👧" to listOf("👨‍👩‍👧", "😀", "👍"),
        )

        steps.forEach { (emoji, expected) ->
            // Zápis běží v rozsahu nastavení (neblokuje); počká se, až se projeví.
            settings.recordRecentEmoji(emoji)
            settings.recentEmojis.awaitValue("nedávná po $emoji: $expected") { it == expected }
        }

        assertEquals(steps.last().second, settings.recentEmojis.value)
    }

    @Test
    fun nedavnychJeNejvysStrop() = settingsTest { settings, _ ->
        val emojis = (0..MAX_RECENT_EMOJIS).map { "e$it" }

        emojis.forEach { emoji ->
            settings.recordRecentEmoji(emoji)
            settings.recentEmojis.awaitValue("nedávná začínají $emoji") { it.firstOrNull() == emoji }
        }

        assertEquals(MAX_RECENT_EMOJIS, settings.recentEmojis.value.size)
        assertEquals(emojis.last(), settings.recentEmojis.value.first())
    }

    /**
     * Účet chatu, který má víc účtů (`SharedChats.preferred`): nejnovější volba první a znovu
     * zvolený chat se přesune na začátek s novým účtem, nepřidá se podruhé.
     */
    @Test
    fun uctyChatuNejnovejsiPrvni() = settingsTest { settings, _ ->
        val vt = AccountSlot("vt0001")
        settings.recordChatAccount(7, AccountSlot.Primary)
        settings.chatAccounts.awaitValue("chat 7") { it == mapOf(7L to AccountSlot.Primary) }
        settings.recordChatAccount(-1_001_234_567_890, vt)
        settings.chatAccounts.awaitValue("skupina první") { it.keys.firstOrNull() == -1_001_234_567_890L }
        settings.recordChatAccount(7, vt)
        val stored = settings.chatAccounts.awaitValue("chat 7 znovu, jiný účet") { it.keys.firstOrNull() == 7L }

        assertEquals(listOf(7L to vt, -1_001_234_567_890L to vt), stored.toList())
    }

    @Test
    fun uctuChatuJeNejvysStrop() = settingsTest { settings, _ ->
        (0..MAX_CHAT_ACCOUNTS.toLong()).forEach { chatId ->
            settings.recordChatAccount(chatId, AccountSlot.Primary)
            settings.chatAccounts.awaitValue("účty chatů začínají $chatId") { it.keys.firstOrNull() == chatId }
        }

        assertEquals(MAX_CHAT_ACCOUNTS, settings.chatAccounts.value.size)
        assertEquals(MAX_CHAT_ACCOUNTS.toLong(), settings.chatAccounts.value.keys.first())
    }

    @Test
    fun odstinPletiSeUloziAZrusi() = settingsTest { settings, _ ->
        settings.setEmojiSkinTone("👍", "👍🏽")
        assertEquals(
            mapOf("👍" to "👍🏽"),
            settings.emojiSkinTones.awaitValue("uložený odstín") { it.isNotEmpty() },
        )

        settings.setEmojiSkinTone("👍", null)
        assertEquals(
            emptyMap(),
            settings.emojiSkinTones.awaitValue("zrušený odstín") { it.isEmpty() },
        )
    }

    @Test
    fun akceTahuJsouVychoziArchivace() = settingsTest { settings, _ ->
        assertEquals(ChatSwipeActions(ChatSwipeAction.Archive, ChatSwipeAction.Archive), settings.chatSwipeActions.value)
    }

    @Test
    fun akceTahuSeUloziProKazdouStranuZvlast() = settingsTest { settings, _ ->
        settings.setChatSwipeActions(ChatSwipeActions(right = ChatSwipeAction.Read, left = ChatSwipeAction.None))
        assertEquals(
            ChatSwipeActions(right = ChatSwipeAction.Read, left = ChatSwipeAction.None),
            settings.chatSwipeActions.awaitValue("zvolené akce") { it.right == ChatSwipeAction.Read },
        )

        // Návrat k výchozí na jedné straně nesmí shodit volbu té druhé.
        settings.setChatSwipeActions(ChatSwipeActions(right = ChatSwipeAction.Archive, left = ChatSwipeAction.None))
        assertEquals(
            ChatSwipeActions(right = ChatSwipeAction.Archive, left = ChatSwipeAction.None),
            settings.chatSwipeActions.awaitValue("vrácená pravá strana") { it.right == ChatSwipeAction.Archive },
        )
    }

    @Test
    fun automatickeStahovaniMaVychoziUrovne() = settingsTest { settings, _ ->
        assertEquals(AutoDownloadSettings(), settings.autoDownload.value)
    }

    @Test
    fun automatickeStahovaniSeUloziProKazdouSit() = settingsTest { settings, _ ->
        val chosen = AutoDownloadSettings(
            wifi = AutoDownloadLevel.Medium,
            mobile = AutoDownloadLevel.Off,
            roaming = AutoDownloadLevel.Off,
        )
        settings.setAutoDownload(chosen)
        assertEquals(chosen, settings.autoDownload.awaitValue("zvolené úrovně") { it.mobile == AutoDownloadLevel.Off })

        // Návrat k výchozí na jedné síti nesmí shodit volbu ostatních.
        settings.setAutoDownload(chosen.copy(mobile = AutoDownloadSettings().mobile))
        assertEquals(
            chosen.copy(mobile = AutoDownloadSettings().mobile),
            settings.autoDownload.awaitValue("vrácená mobilní data") { it.mobile != AutoDownloadLevel.Off },
        )
    }

    @Test
    fun zavrenaAktualizaceSePamatujePodleVerze() = settingsTest { settings, _ ->
        assertEquals(null, settings.dismissedUpdateVersionCode.value)

        settings.dismissUpdate(41)
        assertEquals(41, settings.dismissedUpdateVersionCode.awaitValue("zavřená verze 41") { it == 41 })

        // Další vydaná verze přepíše tu předchozí — pamatuje se jen poslední zavřená.
        settings.dismissUpdate(42)
        assertEquals(42, settings.dismissedUpdateVersionCode.awaitValue("zavřená verze 42") { it == 42 })
    }

    /**
     * Volby účtu: primární účet čte klíče z doby před víc účty (synchronizace adresáře zapnutá
     * dřív zůstane zapnutá), další účet má vlastní a zapnutí u něj primární nezmění.
     */
    @Test
    fun volbyUctuJsouPoUctech() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val store = createSettingsDataStore(tempPath())
            withTimeout(WAIT_MS) { store.edit { it[booleanPreferencesKey("contact_sync_enabled")] = true } }
            val settings = DataStoreAppSettings(store, scope)
            val primary = settings.forAccount(AccountSlot.Primary)
            val second = settings.forAccount(AccountSlot("abc"))

            primary.contactSyncEnabled.awaitValue("staré zapnutí u primárního") { it }
            assertEquals(false, second.contactSyncEnabled.value)
            assertSame(primary, settings.forAccount(AccountSlot.Primary))

            second.confirmWebAppBot(7)
            second.markOneTimeKeyboardUsed(chatId = 5, messageId = 50)
            second.confirmedWebAppBots.awaitValue("bot 7 u druhého účtu") { 7L in it }
            second.usedOneTimeKeyboards.awaitValue("klávesnice u druhého účtu") { it[5L] == 50L }
            assertEquals(emptySet(), primary.confirmedWebAppBots.value)
            assertEquals(emptyMap(), primary.usedOneTimeKeyboards.value)
        } finally {
            scope.cancel()
        }
    }

    /**
     * Množiny chatů účtu (zamčené, skryté „Před rokem"): přidání, odebrání, po posledním
     * odebrání prázdná, a celá množina naráz.
     */
    @Test
    fun mnozinyChatuPridavajiAOdebiraji() = settingsTest { settings, _ ->
        val account = settings.forAccount(AccountSlot.Primary)
        account.setChatLocked(1, locked = true)
        account.setChatLocked(2, locked = true)
        account.lockedChats.awaitValue("zamčené 1 a 2") { it == setOf(1L, 2L) }
        account.setChatLocked(1, locked = false)
        account.lockedChats.awaitValue("zamčený jen 2") { it == setOf(2L) }
        account.setChatLocked(2, locked = false)
        account.lockedChats.awaitValue("nic zamčeného") { it == emptySet<Long>() }

        account.setOnThisDayHiddenChats(setOf(3, 4))
        account.onThisDayHiddenChats.awaitValue("skryté 3 a 4") { it == setOf(3L, 4L) }
        account.setOnThisDayHidden(3, hidden = false)
        account.onThisDayHiddenChats.awaitValue("skrytý jen 4") { it == setOf(4L) }
    }

    /** `null` znamená „uživatel si nevybral" — výchozí motiv se podle platformy dopočítá až v UI. */
    @Test
    fun motivJeVychoziNevybrany() = settingsTest { settings, _ ->
        assertEquals(null, settings.themeMode.value)
    }

    @Test
    fun motivSeUloziAZrusi() = settingsTest { settings, _ ->
        settings.setThemeMode(ThemeMode.DARK)
        assertEquals(
            ThemeMode.DARK,
            settings.themeMode.awaitValue("uložený tmavý motiv") { it == ThemeMode.DARK },
        )

        settings.setThemeMode(null)
        assertEquals(
            null,
            settings.themeMode.awaitValue("motiv zpátky na výchozí") { it == null },
        )
    }

    /** `null` znamená „uživatel si nevybral" — výchozí podle platformy se dopočítá až v UI. */
    @Test
    fun dynamickeBarvyJsouVychoziNevybrane() = settingsTest { settings, _ ->
        assertEquals(null, settings.dynamicColor.value)
    }

    @Test
    fun dynamickeBarvySeUlozi() = settingsTest { settings, _ ->
        settings.setDynamicColor(false)
        assertEquals(false, settings.dynamicColor.awaitValue("vypnuté barvy z tapety") { it == false })

        settings.setDynamicColor(true)
        assertEquals(true, settings.dynamicColor.awaitValue("zapnuté barvy z tapety") { it == true })
    }

    /**
     * Neznámý název motivu (hodnota z novější verze aplikace) se chová jako nevybraný.
     *
     * Testuje se PŘECHODEM z platné hodnoty, ne čtením na začátku: `first()` nad `StateFlow`
     * vrátí počáteční hodnotu (`null`) dřív, než se ze souboru cokoli načte, takže by test
     * prošel i tehdy, kdyby se neznámá hodnota do stavu propsala.
     */
    @Test
    fun neznamyMotivSpadneNaNevybrany() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val dataStore = createSettingsDataStore(tempPath())
            val settings = DataStoreAppSettings(dataStore, scope)

            settings.setThemeMode(ThemeMode.LIGHT)
            settings.themeMode.awaitValue("uložený světlý motiv") { it == ThemeMode.LIGHT }

            withTimeout(WAIT_MS) { dataStore.edit { it[stringPreferencesKey("theme_mode")] = "SEPIA" } }

            assertEquals(
                null,
                settings.themeMode.awaitValue("pád na nevybraný motiv") { it == null },
            )
        } finally {
            scope.cancel()
        }
    }

    /** `null` znamená modrou — výchozí barva se neukládá, aby šla změnit bez migrace. */
    @Test
    fun napovedyGestSeSkladajiANezapomenou() = settingsTest { settings, _ ->
        assertEquals(emptySet(), settings.seenGestureHints.value)
        settings.markGestureHintSeen(GestureHint.HoldToRecord)
        settings.seenGestureHints.awaitValue("viděné nahrávání") { GestureHint.HoldToRecord in it }
        // Další nápověda tu první nepřepíše — zápis čte uložený stav uvnitř `edit`.
        settings.markGestureHintSeen(GestureHint.RevealTimes)
        assertEquals(
            setOf(GestureHint.HoldToRecord, GestureHint.RevealTimes),
            settings.seenGestureHints.awaitValue("obě nápovědy") { it.size == 2 },
        )
    }

    /** Nápověda, kterou tahle verze nezná (z novější), se zahodí — ostatní zůstanou. */
    @Test
    fun neznamaNapovedaSeZahodi() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val dataStore = createSettingsDataStore(tempPath())
            val settings = DataStoreAppSettings(dataStore, scope)

            settings.markGestureHintSeen(GestureHint.SendOptions)
            settings.seenGestureHints.awaitValue("viděné volby odeslání") { it.isNotEmpty() }

            withTimeout(WAIT_MS) {
                dataStore.edit { it[stringPreferencesKey("seen_gesture_hints")] = "SendOptions SwipeToFly RevealTimes" }
            }

            assertEquals(
                setOf(GestureHint.SendOptions, GestureHint.RevealTimes),
                settings.seenGestureHints.awaitValue("bez neznámé") { it.size == 2 },
            )
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun barvaMotivuJeVychoziNevybrana() = settingsTest { settings, _ ->
        assertEquals(null, settings.themeColor.value)
    }

    @Test
    fun barvaMotivuSeUlozi() = settingsTest { settings, _ ->
        settings.setThemeColor(ThemeColor.GREEN)
        assertEquals(
            ThemeColor.GREEN,
            settings.themeColor.awaitValue("uložená zelená") { it == ThemeColor.GREEN },
        )
    }

    @Test
    fun uchovaniMediiJeVychoziNavzdy() = settingsTest { settings, _ ->
        assertEquals(KeepMedia.Forever, settings.keepMedia.value)
        assertEquals(null, settings.forAccount(AccountSlot.Primary).lastStorageCleanup.value)
    }

    @Test
    fun uchovaniMediiACasUklidSeUlozi() = settingsTest { settings, _ ->
        settings.setKeepMedia(KeepMedia.Week)
        val account = settings.forAccount(AccountSlot.Primary)
        account.setLastStorageCleanup(1_700_000_000)
        assertEquals(KeepMedia.Week, settings.keepMedia.awaitValue("uložený týden") { it == KeepMedia.Week })
        assertEquals(
            1_700_000_000L,
            account.lastStorageCleanup.awaitValue("čas úklidu") { it == 1_700_000_000L },
        )
    }

    @Test
    fun ticheHodinySeUlozi() = settingsTest { settings, _ ->
        assertEquals(QuietHours(), settings.quietHours.value)
        val mine = QuietHours(enabled = true, start = 23 * 60 + 30, end = 6 * 60)
        settings.setQuietHours(mine)
        assertEquals(mine, settings.quietHours.awaitValue("uložené tiché hodiny") { it == mine })
        settings.setQuietHours(QuietHours())
        assertEquals(QuietHours(), settings.quietHours.awaitValue("výchozí") { it == QuietHours() })
    }

    @Test
    fun velikostPismaZpravJeVychozi16() = settingsTest { settings, _ ->
        assertEquals(DEFAULT_MESSAGE_TEXT_SIZE, settings.messageTextSize.value)
    }

    @Test
    fun velikostPismaZpravSeUloziAOrizneDoRozsahu() = settingsTest { settings, _ ->
        settings.setMessageTextSize(18)
        assertEquals(18, settings.messageTextSize.awaitValue("uložených 18") { it == 18 })
        settings.setMessageTextSize(99)
        assertEquals(
            MESSAGE_TEXT_SIZES.last,
            settings.messageTextSize.awaitValue("oříznutá horní mez") { it == MESSAGE_TEXT_SIZES.last },
        )
        settings.setMessageTextSize(DEFAULT_MESSAGE_TEXT_SIZE)
        assertEquals(
            DEFAULT_MESSAGE_TEXT_SIZE,
            settings.messageTextSize.awaitValue("návrat na výchozí") { it == DEFAULT_MESSAGE_TEXT_SIZE },
        )
    }

    @Test
    fun meritkoRozhraniSeUloziAOrizneDoRozsahu() = settingsTest { settings, _ ->
        assertEquals(DEFAULT_UI_SCALE, settings.uiScale.value)
        settings.setUiScale(80)
        assertEquals(80, settings.uiScale.awaitValue("uložených 80 %") { it == 80 })
        settings.setUiScale(10)
        assertEquals(UI_SCALES.first, settings.uiScale.awaitValue("oříznutá dolní mez") { it == UI_SCALES.first })
        settings.setUiScale(DEFAULT_UI_SCALE)
        assertEquals(DEFAULT_UI_SCALE, settings.uiScale.awaitValue("návrat na výchozí") { it == DEFAULT_UI_SCALE })
    }

    @Test
    fun mezeryMeziChatySeUlozi() = settingsTest { settings, _ ->
        assertEquals(true, settings.chatRowGaps.value)
        settings.setChatRowGaps(false)
        assertEquals(false, settings.chatRowGaps.awaitValue("bez mezer") { !it })
        settings.setChatRowGaps(true)
        assertEquals(true, settings.chatRowGaps.awaitValue("návrat na výchozí") { it })
    }

    @Test
    fun radkyNahleduSeUloziAOriznouDoRozsahu() = settingsTest { settings, _ ->
        assertEquals(DEFAULT_CHAT_PREVIEW_LINES, settings.chatPreviewLines.value)
        settings.setChatPreviewLines(2)
        assertEquals(2, settings.chatPreviewLines.awaitValue("uložené 2") { it == 2 })
        settings.setChatPreviewLines(99)
        assertEquals(
            CHAT_PREVIEW_LINES.last,
            settings.chatPreviewLines.awaitValue("oříznutá horní mez") { it == CHAT_PREVIEW_LINES.last },
        )
        settings.setChatPreviewLines(DEFAULT_CHAT_PREVIEW_LINES)
        assertEquals(
            DEFAULT_CHAT_PREVIEW_LINES,
            settings.chatPreviewLines.awaitValue("návrat na výchozí") { it == DEFAULT_CHAT_PREVIEW_LINES },
        )
    }

    @Test
    fun velikostSamolepekSeUloziAOrizneDoRozsahu() = settingsTest { settings, _ ->
        assertEquals(DEFAULT_STICKER_SIZE, settings.stickerSize.value)
        settings.setStickerSize(120)
        assertEquals(120, settings.stickerSize.awaitValue("uložených 120") { it == 120 })
        settings.setStickerSize(1000)
        assertEquals(
            STICKER_SIZES.last,
            settings.stickerSize.awaitValue("oříznutá horní mez") { it == STICKER_SIZES.last },
        )
        settings.setStickerSize(DEFAULT_STICKER_SIZE)
        assertEquals(
            DEFAULT_STICKER_SIZE,
            settings.stickerSize.awaitValue("návrat na výchozí") { it == DEFAULT_STICKER_SIZE },
        )
    }

    /** Doba, kterou tahle verze nezná, nesmí znamenat mazání — spadne na „navždy". */
    @Test
    fun neznameUchovaniSpadneNaNavzdy() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val dataStore = createSettingsDataStore(tempPath())
            val settings = DataStoreAppSettings(dataStore, scope)

            settings.setKeepMedia(KeepMedia.ThreeDays)
            settings.keepMedia.awaitValue("uložené tři dny") { it == KeepMedia.ThreeDays }

            withTimeout(WAIT_MS) { dataStore.edit { it[stringPreferencesKey("keep_media")] = "Hour" } }

            assertEquals(
                KeepMedia.Forever,
                settings.keepMedia.awaitValue("pád na navždy") { it == KeepMedia.Forever },
            )
        } finally {
            scope.cancel()
        }
    }

    /** Barva, kterou tahle verze nezná (z novější), spadne na výchozí — přechodem, viz výš. */
    @Test
    fun neznamaBarvaMotivuSpadneNaVychozi() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val dataStore = createSettingsDataStore(tempPath())
            val settings = DataStoreAppSettings(dataStore, scope)

            settings.setThemeColor(ThemeColor.RED)
            settings.themeColor.awaitValue("uložená červená") { it == ThemeColor.RED }

            withTimeout(WAIT_MS) { dataStore.edit { it[stringPreferencesKey("theme_color")] = "MAGENTA" } }

            assertEquals(
                null,
                settings.themeColor.awaitValue("pád na výchozí barvu") { it == null },
            )
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun neznamaHodnotaSpadneNaVychozi() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val dataStore = createSettingsDataStore(tempPath())
            val settings = DataStoreAppSettings(dataStore, scope)

            /*
             * Nejdřív platná hodnota, teprve pak ta neznámá.
             *
             * Bez toho test NEOVĚŘOVAL NIC: `first()` nad `StateFlow` vrátí počáteční hodnotu
             * (`Emoji`) dřív, než se ze souboru cokoli načte, takže výsledek vyšel správně
             * i s platným „Stickers" v úložišti. Přechod Stickers → Emoji je naopak vidět.
             */
            withTimeout(WAIT_MS) { settings.setExpressionMode(ExpressionMode.Stickers) }
            settings.expressionMode.awaitValue("uložené Stickers") { it == ExpressionMode.Stickers }

            // Hodnota z budoucí verze aplikace, kterou tahle verze nezná.
            withTimeout(WAIT_MS) { dataStore.edit { it[stringPreferencesKey("expression_mode")] = "Gify" } }

            assertEquals(
                ExpressionMode.Emoji,
                settings.expressionMode.awaitValue("pád na výchozí Emoji") { it == ExpressionMode.Emoji },
            )
        } finally {
            scope.cancel()
        }
    }

    /**
     * Zápis hned po vzniku nastavení se musí projevit — i když se trefí do úvodního čtení souboru.
     *
     * Hlídá obchvat chyby DataStore 1.2.x (viz [DataStoreAppSettings]): odběr `data` spuštěný
     * souběžně se zápisem dostal stará data s novou verzí a zápis pak zahodil. Selhávalo to
     * náhodně a jen pod zátěží (dva emulátory, link Kotlin/Native), pokaždé u testu, který zapisuje
     * „odpal a zapomeň" hned po vzniku. Jedno kolo okno mine skoro vždycky, proto kol stovky:
     * s původním kódem a všemi jádry vytíženými (`yes > /dev/null` dvakrát na jádro) se zaseklo
     * 25 z 2 000, s obchvatem 0 z 6 000. Bez zátěže tenhle test chybu nepozná — je to pojistka,
     * ne důkaz.
     */
    @Test
    fun zapisHnedPoVznikuSeProjevi() = runBlocking {
        repeat(ROUNDS) { round ->
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            try {
                val settings = DataStoreAppSettings(createSettingsDataStore(tempPath()), scope)
                settings.setSavedMessagesAsChats(true)
                settings.savedMessagesAsChats.awaitValue("zápis v kole $round") { it }
            } finally {
                scope.cancel()
            }
        }
    }

    /**
     * Suspend čtení vidí zápis, který už doběhl („read your writes"). Dřív se četlo z odběru
     * [DataStoreAppSettings], a ten se o zápisu dozví až o kus později na jiném vlákně: hned po
     * `setAutoDownloadSync(Synced)` tak `autoDownloadSync()` vracelo předchozí stav (v prázdném
     * souboru `null`). Tím padal `AutoDownloadSyncTest.zmenaJdeNaServer`, viz
     * `docs/poznatky/nastaveni.md`. Okno je krátké, proto kol stovky.
     */
    @Test
    fun suspendCteniVidiDobehlyZapis() = settingsTest { settings, _ ->
        val account = settings.forAccount(AccountSlot.Primary)
        repeat(ROUNDS) { round ->
            val state = SettingsSync.entries[round % SettingsSync.entries.size]
            withTimeout(WAIT_MS) { account.setAutoDownloadSync(state) }
            assertEquals(state, account.autoDownloadSync(), "stav synchronizace v kole $round")

            val chosen = AutoDownloadSettings(wifi = AutoDownloadLevel.entries[round % AutoDownloadLevel.entries.size])
            withTimeout(WAIT_MS) { settings.updateAutoDownload { chosen } }
            assertEquals(chosen, settings.loadedAutoDownload(), "úrovně v kole $round")
        }
    }

    @Test
    fun modelyAPrirazeniUloh() = settingsTest { settings, _ ->
        assertEquals(AiModels(), settings.onDeviceAiModels.value)
        val models = AiModels(
            enabled = setOf(AiProvider.GeminiNano, AiProvider.Gemma),
            fast = true,
            gemma = LiteRtModel.E4B,
            assigned = mapOf(AiTask.Summary to AiProvider.Gemma, AiTask.Replies to AiProvider.GeminiNano),
        )
        settings.setOnDeviceAiModels(models)
        assertEquals(models, settings.onDeviceAiModels.awaitValue("uložené modely") { it == models })
    }

    /**
     * Kdo si dřív vybral Gemmu (jediný poskytovatel), má po aktualizaci zapnutou Gemmu — ne
     * výchozí Nano. Úloha nebo model z novější verze se přeskočí, zbytek platí.
     */
    @Test
    fun drivejsiPoskytovatelANeznameNazvy() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val dataStore = createSettingsDataStore(tempPath())
            withTimeout(WAIT_MS) { dataStore.edit { it[stringPreferencesKey("on_device_ai_provider")] = "Gemma" } }
            val settings = DataStoreAppSettings(dataStore, scope)
            settings.onDeviceAiModels.awaitValue("Gemma z dřívějška") { it.enabled == setOf(AiProvider.Gemma) }

            withTimeout(WAIT_MS) {
                dataStore.edit {
                    it[stringPreferencesKey("on_device_ai_models")] = "Phi GeminiNano"
                    it[stringPreferencesKey("on_device_ai_tasks")] = "Summary=Gemma Poetry=Gemma Search=Phi"
                }
            }
            val read = settings.onDeviceAiModels.awaitValue("seznam bez neznámých") { it.enabled == setOf(AiProvider.GeminiNano) }
            assertEquals(mapOf(AiTask.Summary to AiProvider.Gemma), read.assigned)
        } finally {
            scope.cancel()
        }
    }

    /**
     * Klíče a hodnoty uložené dřívější verzí (katalog tehdy nesla knihovna) se čtou beze změny
     * a stejně se i zapisují: změna by po aktualizaci vzala uživateli volbu modelu.
     */
    @Test
    fun ulozeneModelyZDrivejsiVerze() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val dataStore = createSettingsDataStore(tempPath())
            val stored = mapOf(
                "on_device_ai_models" to "Qwen Gemma EuroLlm Aya",
                "on_device_ai_gemma" to "E4B",
                "on_device_ai_qwen" to "Qwen3_0_6B",
                "on_device_ai_eurollm" to "EuroMoe2_6B",
                "on_device_ai_aya" to "AyaExpanse8B",
                "on_device_ai_tasks" to "Summary=Qwen Transcription=Gemma",
            )
            withTimeout(WAIT_MS) {
                dataStore.edit { preferences -> stored.forEach { (key, value) -> preferences[stringPreferencesKey(key)] = value } }
            }
            val settings = DataStoreAppSettings(dataStore, scope)
            val expected = AiModels(
                enabled = setOf(AiProvider.Qwen, AiProvider.Gemma, AiProvider.EuroLlm, AiProvider.Aya),
                gemma = LiteRtModel.E4B,
                qwen = LiteRtModel.Qwen3_0_6B,
                euroLlm = LiteRtModel.EuroMoe2_6B,
                aya = LiteRtModel.AyaExpanse8B,
                assigned = mapOf(AiTask.Summary to AiProvider.Qwen, AiTask.Transcription to AiProvider.Gemma),
            )
            assertEquals(expected, settings.onDeviceAiModels.awaitValue("uložené z dřívějška") { it == expected })

            settings.setOnDeviceAiModels(expected.copy(fast = true))
            settings.onDeviceAiModels.awaitValue("zápis") { it.fast }
            val written = withTimeout(WAIT_MS) { dataStore.data.first() }
            stored.forEach { (key, value) -> assertEquals(value, written[stringPreferencesKey(key)], key) }
        } finally {
            scope.cancel()
        }
    }

    private companion object {
        /** Kol v [zapisHnedPoVznikuSeProjevi]. Kolo trvá milisekundy, dokud se nic nezasekne. */
        const val ROUNDS = 300

        /**
         * Limit jednoho čekání.
         *
         * Není to měřítko rychlosti, jen pojistka proti zaseknutí — proto raději velkoryse.
         * Selhání pod zátěží, která se dřív přičítala pomalému stroji, byla ztracená data
         * (chyba DataStore, viz [zapisHnedPoVznikuSeProjevi]); delší limit by na ně nepomohl.
         */
        const val WAIT_MS = 15_000L
    }
}
