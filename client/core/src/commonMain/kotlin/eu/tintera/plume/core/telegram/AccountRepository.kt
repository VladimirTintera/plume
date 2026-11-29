package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.Flow

/**
 * Vlastní účet: kdo je přihlášený (živě) a úprava profilu.
 *
 * Hranice kolem TDLib jako ostatní repository. [account] se mění s každou změnou vlastního
 * uživatele (`UpdateUser`) — i z jiného zařízení —, takže karta účtu v Nastavení a fotka ve
 * vyhledávací pilulce po úpravě nezůstanou staré.
 */
interface AccountRepository {

    /** Přihlášený účet; `null`, dokud se nenačte. */
    val account: Flow<AccountInfo?>

    /** Profil k úpravě — navíc bio a strop jeho délky, které [AccountInfo] nenese. */
    suspend fun editableProfile(): Result<EditableProfile>

    suspend fun setName(firstName: String, lastName: String): Result<Unit>

    /** Prázdné = uživatelské jméno odebrat. */
    suspend fun setUsername(username: String): Result<Unit>

    /** Dá se jméno použít? Dotaz na server — volá se až nad jménem, které projde [usernameFormatError]. */
    suspend fun checkUsername(username: String): Result<UsernameCheck>

    suspend fun setBio(bio: String): Result<Unit>

    /** Datum narození; `null` = odebrat. Kdo ho uvidí, řídí soukromí ([PrivacySetting.Birthdate]). */
    suspend fun setBirthdate(birthdate: Birthdate?): Result<Unit> = Result.failure(UnsupportedOperationException())

    /**
     * Zapne nebo vypne další uživatelské jméno (`toggleUsernameIsActive`). Upravitelné jméno vypnout
     * nejde; zapnutých může být jen omezeně (`USERNAMES_ACTIVE_TOO_MUCH`).
     */
    suspend fun setUsernameActive(username: String, active: Boolean): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Nové pořadí zapnutých jmen (`reorderActiveUsernames`) — musí obsahovat všechna; první je hlavní. */
    suspend fun reorderUsernames(active: List<String>): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Kanály, které jdou ukázat v profilu (`getSuitablePersonalChats`): veřejné kanály, které vlastním. */
    suspend fun suitablePersonalChannels(): Result<List<PersonalChannel>> = Result.failure(UnsupportedOperationException())

    /** Osobní kanál v profilu; `null` = odebrat. */
    suspend fun setPersonalChannel(chatId: Long?): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Nová profilová fotka z připraveného souboru (čtvercový JPEG, nebo krátké čtvercové video). */
    suspend fun setPhoto(photo: ProfilePhotoFile): Result<Unit>

    /** Hlavní záložka vlastního profilu (`setMainProfileTab`), jak ji uvidí ostatní. */
    suspend fun setMainProfileTab(tab: ProfileMainTab): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Odebere současnou fotku; ukáže se ta předchozí, pokud nějaká je. */
    suspend fun deletePhoto(): Result<Unit>

    /**
     * Pošle kód na NOVÉ číslo (`sendPhoneNumberCode` s `PhoneNumberCodeTypeChange`). Číslo se
     * změní až po [checkPhoneChangeCode]; účet i všechna data v cloudu zůstávají, mění se jen
     * číslo, na které se přihlašuje.
     */
    suspend fun sendPhoneChangeCode(phoneNumber: String): Result<PhoneChangeCode> =
        Result.failure(UnsupportedOperationException())

    /** Kód jinou cestou (SMS, hovor) — jen s [PhoneChangeCode.next] a po uplynutí lhůty. */
    suspend fun resendPhoneChangeCode(): Result<PhoneChangeCode> = Result.failure(UnsupportedOperationException())

    /** Kód z nového čísla — tím se číslo účtu změní. */
    suspend fun checkPhoneChangeCode(code: String): Result<Unit> = Result.failure(UnsupportedOperationException())

    /**
     * Odkaz, přes který si mě druhý najde a napíše mi (QR kód „Můj kontakt"). Server ho při
     * každém volání může vydat nový; viz [ContactLink].
     */
    suspend fun contactLink(): Result<ContactLink>

    /**
     * Kontaktní odkaz; s [withoutFee] takový, přes který se účtu píše ZDARMA, i když si jinak
     * za zprávy bere hvězdy (`getUserLink.remove_messages_fee`).
     */
    suspend fun contactLink(withoutFee: Boolean): Result<ContactLink> = contactLink()

    /**
     * Smaže účet natrvalo (`deleteAccount`). Účet s dvoufázovým ověřením musí poslat heslo:
     * bez něj by server smazání jen naplánoval na týden (`2FA_CONFIRM_WAIT_…`). Po úspěchu TDLib
     * zahodí klíče a klient se zavře stejně jako po odhlášení.
     *
     * @param reason proč odchází, smí být prázdné; jde Telegramu.
     * @param password heslo dvoufázového ověření, prázdné u účtu bez něj.
     */
    suspend fun deleteAccount(reason: String, password: String): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Přístupové klíče, kterými se jde do účtu přihlásit (`getLoginPasskeys`). Plume je jen
     * ukazuje a odebírá: vytvořit klíč ani se jím přihlásit neumí, viz `docs/poznatky/nastaveni.md`,
     * „Přístupové klíče".
     */
    suspend fun loginPasskeys(): Result<List<LoginPasskey>> = Result.failure(UnsupportedOperationException())

    /** Klíč už k přihlášení nepůjde použít. Ve správci hesel na zařízení ale zůstane. */
    suspend fun removeLoginPasskey(id: String): Result<Unit> = Result.failure(UnsupportedOperationException())
}

/**
 * Odkaz na vlastní účet (`getUserLink`).
 *
 * - S veřejným uživatelským jménem je to `t.me/jméno` a platí napořád ([expiresInSeconds] `0`).
 * - Bez něj dočasný kontaktní odkaz `t.me/contact/…` s tokenem. Kdo ho otevře, najde účet
 *   (`searchUserByToken`), i když číslo skrývá — proto platí jen chvíli a pak se vyrábí nový.
 */
/**
 * Přístupový klíč k přihlášení (`passkey`).
 *
 * @property name název od správce hesel, který klíč vytvořil („Google Password Manager"); může být prázdný.
 * @property addedAt kdy byl přidán, v sekundách epochy.
 * @property lastUsedAt kdy se jím naposledy přihlásilo; `null` = ještě nikdy.
 * @property iconCustomEmojiId vlastní emoji s ikonou správce hesel; `null` = neznámá.
 */
data class LoginPasskey(
    val id: String,
    val name: String,
    val addedAt: Int,
    val lastUsedAt: Int?,
    val iconCustomEmojiId: Long?,
)

/**
 * Uživatelská jména účtu (`Usernames`).
 *
 * @property active zapnutá jména v pořadí, první je hlavní (ukazuje se jako `@jméno`).
 * @property disabled vypnutá jména — patří účtu, ale nikde se neukazují.
 * @property editable jméno, které jde změnit polem v úpravě profilu (`setUsername`); prázdné = není.
 *   Ostatní jsou sběratelská (Fragment) a změnit je nejde, jen zapnout, vypnout a seřadit.
 */
data class AccountUsernames(
    val active: List<String> = emptyList(),
    val disabled: List<String> = emptyList(),
    val editable: String = "",
) {
    /** Je co spravovat? S jediným (upravitelným) jménem stačí pole nad seznamem. */
    val hasMore: Boolean get() = (active + disabled).any { it != editable }
}

/**
 * Kanál, který uživatel ukazuje v profilu (`personalChatId`).
 *
 * @property subscribers počet odběratelů, `null` = neznámý.
 */
data class PersonalChannel(
    val chatId: Long,
    val title: String,
    val photoFileId: Int?,
    val subscribers: Int?,
)

/**
 * Odkaz na vlastní účet. [incomingPaidStars] je cena zprávy, kterou si účet bere od lidí mimo
 * kontakty (`NewChatPrivacySettings.incoming_paid_message_star_count`); nula = zprávy jsou zdarma a odkaz bez
 * poplatku nemá smysl nabízet.
 */
data class ContactLink(val url: String, val expiresInSeconds: Int, val incomingPaidStars: Long = 0)

data class EditableProfile(
    val id: Long,
    val firstName: String,
    val lastName: String,
    val username: String,
    val bio: String,
    /** Strop délky bia od serveru (`bio_length_max`); Premium ho zvedá. */
    val bioMaxLength: Int,
    /** `fileId` velké varianty fotky, nebo `null` bez fotky. */
    val photoFileId: Int?,
    val photoThumbnailFileId: Int?,
    /** Datum narození; `null` = neuvedené. */
    val birthdate: Birthdate? = null,
    /** Kanál ukázaný v profilu; `null` = žádný. */
    val personalChannel: PersonalChannel? = null,
    /** Všechna uživatelská jména účtu (víc jich mívá jen ten, kdo si je koupil na Fragmentu). */
    val usernames: AccountUsernames = AccountUsernames(),
    /** Hlavní záložka profilu; `null` = nevybraná, klienti volí sami. */
    val mainTab: ProfileMainTab? = null,
)

enum class UsernameCheck { Available, Invalid, Occupied, Purchasable, TooManyPublic }

/**
 * Proč jméno nejde, podle pravidel Telegramu — nebo `null`, když projde a dá se ověřit na
 * serveru. Prázdné jméno je v pořádku: znamená odebrat ho.
 *
 * Kontroluje se lokálně napřed, ať se na server neposílá dotaz za každý znak, který stejně
 * neprojde: 5–32 znaků, jen písmena bez diakritiky, číslice a podtržítko, na začátku písmeno,
 * na konci ne podtržítko.
 */
fun usernameFormatError(username: String): UsernameFormatError? = when {
    username.isEmpty() -> null
    username.any { !(it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_') } -> UsernameFormatError.Characters
    username.first() !in 'a'..'z' && username.first() !in 'A'..'Z' -> UsernameFormatError.Start
    username.length < USERNAME_MIN_LENGTH -> UsernameFormatError.TooShort
    username.length > USERNAME_MAX_LENGTH -> UsernameFormatError.TooLong
    username.last() == '_' -> UsernameFormatError.End
    else -> null
}

enum class UsernameFormatError { Characters, Start, TooShort, TooLong, End }

const val USERNAME_MIN_LENGTH = 5
const val USERNAME_MAX_LENGTH = 32

/** Strop délky jména i příjmení, jak ho vynucuje server. */
const val NAME_MAX_LENGTH = 64

/**
 * Kód odeslaný na telefonní číslo: jakou má podobu ([code]), kudy půjde, když si ho uživatel
 * nechá poslat znovu ([next], `null` = jinou cestou nejde), a za kolik sekund to smí
 * ([resendTimeout], počítáno od příchodu).
 */
data class PhoneChangeCode(
    val code: AuthCode,
    val next: CodeDelivery?,
    val resendTimeout: Int,
)

