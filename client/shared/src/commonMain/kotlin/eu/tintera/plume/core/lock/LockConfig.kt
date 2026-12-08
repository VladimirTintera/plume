package eu.tintera.plume.core.lock

import okio.ByteString.Companion.decodeHex
import okio.ByteString.Companion.toByteString

/**
 * Všechno, co zámek aplikace ví, v JEDNOM záznamu (`AppLockStore`).
 *
 * Nastavení zámku neleží v `AppSettings`, ale u otisku PINu: zapnutí, doba a počítadlo chybných
 * pokusů se mění spolu a jeden záznam se zapisuje naráz — nemůže vzniknout stav „zámek zapnutý,
 * ale PIN chybí". Počítadlo navíc musí přežít restart, jinak by brzdu pokusů obešlo zabití
 * aplikace.
 *
 * Záznam neexistuje = zámek je vypnutý. Zámek chrání obrazovku před někým, kdo drží odemčený
 * telefon; proti rootnutému zařízení, které umí soubor smazat, nechrání (stejná mez jako klíč
 * k databázi, viz `DatabaseKeyStore`).
 */
internal data class LockConfig(
    val iterations: Int,
    val salt: ByteArray,
    val hash: ByteArray,
    val timeoutSeconds: Int,
    val biometrics: Boolean,
    /** Chybné pokusy od posledního úspěšného odemčení. Přežívají restart, jinak by ho stačilo zabít. */
    val failures: Int = 0,
    /**
     * Kdy přišel poslední chybný pokus, v [LockClock.elapsedMillis] (čas od startu systému).
     * Brzda [blockFor] se počítá od něj; čas na zdi se pro ni nepoužívá, protože jde přestavit
     * dopředu a brzdu by tím zrušil.
     */
    val failedAt: Long = 0,
    /** Počet číslic PINu ([APP_LOCK_PIN_LENGTHS]). Otisk ho neprozradí, zámek ho potřebuje vědět. */
    val pinLength: Int = DEFAULT_APP_LOCK_PIN_LENGTH,
) {
    override fun equals(other: Any?): Boolean = other is LockConfig &&
        iterations == other.iterations && salt.contentEquals(other.salt) &&
        hash.contentEquals(other.hash) && timeoutSeconds == other.timeoutSeconds &&
        biometrics == other.biometrics && failures == other.failures &&
        failedAt == other.failedAt && pinLength == other.pinLength

    override fun hashCode(): Int = hash.contentHashCode()
}

private const val FORMAT = "v2"

/** Starší záznam: poslední pole byl konec brzdy v čase na zdi. Čte se, aby update zámek nevypnul. */
private const val FORMAT_V1 = "v1"

/**
 * Text, ne binární formát: čte se jednou za start a rozšířit ho o pole je otázka jedné položky.
 * Délka PINu je deváté pole a ve formátu `v2` je NEPOVINNÁ: záznam z doby, kdy byl PIN vždycky
 * čtyřmístný, ji nenese a čte se jako čtyři číslice. Nový formát kvůli ní nevznikl — neznámý
 * formát by starší verze aplikace zahodila jako vypnutý zámek.
 */
internal fun LockConfig.encode(): ByteArray = listOf(
    FORMAT,
    iterations.toString(),
    salt.toByteString().hex(),
    hash.toByteString().hex(),
    timeoutSeconds.toString(),
    if (biometrics) "1" else "0",
    failures.toString(),
    failedAt.toString(),
    pinLength.toString(),
).joinToString(";").encodeToByteArray()

/** `null` u poškozeného nebo neznámého záznamu; `AppLock` ho zahodí jako vypnutý zámek. */
internal fun decodeLockConfig(bytes: ByteArray): LockConfig? = runCatching {
    val parts = bytes.decodeToString().split(';')
    if (parts.size < 8 || (parts[0] != FORMAT && parts[0] != FORMAT_V1)) return null
    LockConfig(
        iterations = parts[1].toInt(),
        salt = parts[2].decodeHex().toByteArray(),
        hash = parts[3].decodeHex().toByteArray(),
        timeoutSeconds = parts[4].toInt(),
        biometrics = parts[5] == "1",
        failures = parts[6].toInt(),
        // Konec brzdy z v1 je v jiném čase; 0 = „chyba přišla před startem systému", tedy
        // nejopatrnější odhad (viz `blockRemaining`).
        failedAt = if (parts[0] == FORMAT) parts[7].toLong() else 0,
        pinLength = parts.getOrNull(8)?.toInt() ?: DEFAULT_APP_LOCK_PIN_LENGTH,
    ).takeIf {
        it.iterations > 0 && it.hash.isNotEmpty() && it.salt.isNotEmpty() && it.pinLength in APP_LOCK_PIN_LENGTHS
    }
}.getOrNull()
