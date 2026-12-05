package eu.tintera.plume.core.telegram

/**
 * Nastavení skupiny a kanálu: název, popis, fotka, uživatelské jméno, práva, pomalý režim, reakce,
 * přepínače, samolepky, diskuze, reklamy, hlavní záložka, převody a smazání pro všechny.
 */
interface GroupSettingsActions {
    suspend fun setTitle(chatId: Long, title: String): Result<Unit>

    suspend fun setDescription(chatId: Long, description: String): Result<Unit>

    /** Nová fotka chatu z lokálního souboru (fotka, nebo krátké čtvercové video). */
    suspend fun setPhoto(chatId: Long, photo: ProfilePhotoFile): Result<Unit>

    suspend fun deletePhoto(chatId: Long): Result<Unit>

    /**
     * Veřejné jméno supergroupy nebo kanálu (`t.me/…`); prázdné = chat bude soukromý. Smí jen
     * vlastník ([EditableChat.canChangeUsername]).
     */
    suspend fun setUsername(chatId: Long, username: String): Result<Unit>

    /** Dá se [username] použít pro chat [chatId]? Až nad jménem, které projde [usernameFormatError]. */
    suspend fun checkUsername(chatId: Long, username: String): Result<UsernameCheck>

    /**
     * Výchozí práva členů. Zapisuje se **celým objektem**, takže co aplikace nenabízí
     * (hudba, video kolečka, ankety, témata…), se přenese z aktuálního stavu — nastavit to
     * mohl jiný klient a přepsat mu to tiše by bylo horší než to nenabízet.
     */
    suspend fun setPermissions(chatId: Long, permissions: GroupPermissions): Result<Unit>

    /** Pomalý režim; jen hodnoty z [SLOW_MODE_DELAYS], 0 = vypnout. */
    suspend fun setSlowMode(chatId: Long, seconds: Int): Result<Unit>

    /**
     * Povolené reakce. Vlastní emoji reakce, které aplikace nenabízí, a strop počtu reakcí na
     * zprávu se přenesou z aktuálního stavu.
     */
    suspend fun setReactions(chatId: Long, reactions: ChatReactions): Result<Unit>

    /**
     * Jeden přepínač nastavení. Podpisy a profily autorů jsou v TDLib jedno volání — druhou
     * hodnotu repository dočte, a vypnuté podpisy vypnou i profily.
     */
    suspend fun setGroupToggle(chatId: Long, toggle: GroupToggle, value: Boolean): Result<Unit>

    /**
     * Sada samolepek skupiny [chatId] (`setSupergroupStickerSet`); `null` sadu zruší. Členové ji
     * mají ve výběru samolepek té skupiny, i když ji nainstalovanou nemají. Smí správce, kterému
     * to server dovolí (`EditableChat.canSetStickerSet`).
     */
    suspend fun setStickerSet(chatId: Long, setId: Long?): Result<Unit>

    /**
     * Připojí ke kanálu [channelId] diskusní skupinu [groupId] — pod příspěvky pak jdou komentáře.
     * `null` diskusi odpojí. Smí správce kanálu s právem měnit údaje (`EditableChat.canSetDiscussion`).
     */
    suspend fun setDiscussionGroup(channelId: Long, groupId: Long?): Result<Unit>

    /** Boosty, se kterými člen obejde pomalý režim a omezení; hodnoty z [UNRESTRICT_BOOST_COUNTS]. */
    suspend fun setUnrestrictBoostCount(chatId: Long, count: Int): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Reklamy v kanálu zapnout / vypnout (vypnout jen od úrovně z [SponsoredMessagesSetting]). */
    suspend fun setSponsoredMessages(chatId: Long, enabled: Boolean): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Hlavní záložka profilu kanálu. */
    suspend fun setMainProfileTab(chatId: Long, tab: ProfileMainTab): Result<Unit> = Result.failure(UnsupportedOperationException())

    /**
     * Převede základní skupinu na supergroupu (`upgradeBasicGroupChatToSupergroupChat`) a vrátí
     * id NOVÉHO chatu. Veřejný odkaz ani témata základní skupina nemá; převod je nevratný a stará
     * skupina zůstane jako neaktivní chat s dosavadními zprávami. Smí jen vlastník.
     */
    suspend fun upgradeToSupergroup(chatId: Long): Result<Long>

    /**
     * Převede supergroupu na gigaskupinu (`toggleSupergroupIsBroadcastGroup`): bez stropu členů,
     * psát smějí jen správci. **Nevratné.** Jen vlastník, viz [offersBroadcastGroup].
     */
    suspend fun convertToBroadcastGroup(supergroupId: Long): Result<Unit> = Result.failure(UnsupportedOperationException())

    /**
     * Smaže skupinu nebo kanál pro všechny (`deleteChat`): zmizí zprávy i členové a uvolní se
     * veřejné jméno. Nevratné; jen když [EditableChat.canDeleteForAll].
     */
    suspend fun deleteChatForAll(chatId: Long): Result<Unit>
}
