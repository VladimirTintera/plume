package eu.tintera.plume.tv

import android.app.Activity
import android.app.SearchManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.BaseColumns
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.accounts.Accounts
import eu.tintera.plume.core.telegram.AuthStage
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.TelegramSession
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.saved_messages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getString
import org.koin.core.Koin
import org.koin.core.context.GlobalContext
import java.io.File
import java.security.SecureRandom

private val logger = Logger.withTag("TvSearch")

/**
 * Chaty v systémovém hledání televize (hledání Asistentem na Android TV): systém se ptá
 * poskytovatelů, které mají v `searchable.xml` `includeInGlobalSearch`, při každém písmenu
 * (dotaz v `selectionArgs[0]`, `searchSuggestSelection=" ?"`).
 *
 * - **Jen názvy chatů z místního hledání** (`ChatRepository.searchChats`, bez serveru), žádný
 *   obsah zpráv. Zamčené chaty filtruje `core` (viz `docs/poznatky/zamcene-chaty.md`).
 * - **Číst smí jen systémové hledání** (`android:readPermission="android.permission.GLOBAL_SEARCH"`
 *   v manifestu, oprávnění má jen systém). Poskytovatel musí být exportovaný, a bez toho by si
 *   názvy chatů mohla vyčíst kterákoli aplikace v televizi.
 * - **Výsledek otevře chat přes [TvSearchActivity]** s tajným klíčem v odkazu ([TvSearchToken]):
 *   aktivita je exportovaná (spouští ji systém), a bez klíče by kterákoli aplikace mohla otevřít
 *   chat a tím označit zprávy jako přečtené. Klíč zná jen tenhle poskytovatel.
 * - **Fotka chatu jen už stažená** (`openFile` nad souborem TDLib), nic se kvůli hledání nestahuje.
 */
class TvSearchProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val cursor = MatrixCursor(COLUMNS)
        if (uri.pathSegments.firstOrNull() != SearchManager.SUGGEST_URI_PATH_QUERY) return cursor
        // Dotaz je v selectionArgs (" ?"), bez výběru by byl posledním dílem cesty.
        val query = (selectionArgs?.firstOrNull() ?: uri.pathSegments.getOrNull(1)).orEmpty().trim()
        if (query.length < MIN_QUERY) return cursor
        val koin = accountKoin() ?: return cursor
        if (koin.get<TelegramSession>().authStage.value != AuthStage.Ready) return cursor
        val context = context ?: return cursor
        val chats = koin.get<ChatRepository>()
        val files = koin.get<FileRepository>()
        val token = TvSearchToken.of(context)
        runBlocking(Dispatchers.IO) {
            withTimeoutOrNull(QUERY_TIMEOUT_MS) {
                val found = chats.searchChats(query).getOrNull().orEmpty().take(MAX_RESULTS)
                val savedId = chats.savedMessagesChatId.value
                val savedTitle = getString(Res.string.saved_messages)
                found.forEach { chat ->
                    val title = if (chat.id == savedId) savedTitle else chat.title
                    // Fotka jen stažená (stav bez stahování); jinak karta bez obrázku.
                    val photo = chat.avatarFileId?.takeIf { id -> files.observe(id).first() is FileState.Ready }
                    cursor.addRow(
                        arrayOf<Any?>(
                            chat.id,
                            title,
                            context.getString(R.string.app_name),
                            chatUri(chat.id, token).toString(),
                            photo?.let { avatarUri(it).toString() },
                            null,
                            null,
                        ),
                    )
                }
            } ?: logger.w { "Hledání chatů pro systém nestihlo ${QUERY_TIMEOUT_MS} ms." }
        }
        return cursor
    }

    /** Už stažená fotka chatu pro kartu výsledku (`content://…/avatar/<fileId>`). */
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        if (uri.pathSegments.firstOrNull() != PATH_AVATAR || mode != "r") return null
        val fileId = uri.pathSegments.getOrNull(1)?.toIntOrNull() ?: return null
        val files = accountKoin()?.get<FileRepository>() ?: return null
        val path = runBlocking(Dispatchers.IO) {
            withTimeoutOrNull(QUERY_TIMEOUT_MS) { (files.observe(fileId).first() as? FileState.Ready)?.path }
        } ?: return null
        return ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String? = when (uri.pathSegments.firstOrNull()) {
        SearchManager.SUGGEST_URI_PATH_QUERY -> SearchManager.SUGGEST_MIME_TYPE
        PATH_AVATAR -> "image/*"
        // Vlastní typ: odkaz na chat pak vezme jen [TvSearchActivity] (filtr chce tenhle typ),
        // s holým `content://` nabízel systém i jiné aplikace (Zprávy, ověřeno na emulátoru).
        PATH_CHAT -> CHAT_MIME_TYPE
        else -> null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    /** Kontejner primárního účtu (televize má jeden, jako [PrimaryAccountScope]); `null`, dokud Koin neběží. */
    private fun accountKoin(): Koin? = GlobalContext.getOrNull()?.get<Accounts>()?.default?.value?.application?.koin

    private fun avatarUri(fileId: Int): Uri = Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(PATH_AVATAR).appendPath(fileId.toString()).build()

    companion object {
        const val AUTHORITY = "eu.tintera.plume.tv.search"
        private const val CHAT_MIME_TYPE = "vnd.android.cursor.item/vnd.eu.tintera.plume.tv.chat"
        private const val PATH_AVATAR = "avatar"
        private const val PATH_CHAT = "chat"
        private const val QUERY_PARAM_TOKEN = "k"
        private const val MIN_QUERY = 2
        private const val MAX_RESULTS = 10
        private const val QUERY_TIMEOUT_MS = 2_000L

        private val COLUMNS = arrayOf(
            BaseColumns._ID,
            SearchManager.SUGGEST_COLUMN_TEXT_1,
            SearchManager.SUGGEST_COLUMN_TEXT_2,
            SearchManager.SUGGEST_COLUMN_INTENT_DATA,
            SearchManager.SUGGEST_COLUMN_RESULT_CARD_IMAGE,
            // Dokumentace je u hledání televize vede jako povinné; chat rok ani délku nemá.
            SearchManager.SUGGEST_COLUMN_PRODUCTION_YEAR,
            SearchManager.SUGGEST_COLUMN_DURATION,
        )

        /** Odkaz výsledku na chat i s tajným klíčem; otevírá ho [TvSearchActivity]. */
        fun chatUri(chatId: Long, token: String): Uri = Uri.Builder()
            .scheme("content")
            .authority(AUTHORITY)
            .appendPath(PATH_CHAT)
            .appendPath(chatId.toString())
            .appendQueryParameter(QUERY_PARAM_TOKEN, token)
            .build()

        /** Id chatu z odkazu výsledku, jen když nese správný klíč; jinak `null`. */
        fun chatIdOf(uri: Uri?, token: String): Long? {
            if (uri == null || uri.authority != AUTHORITY || uri.pathSegments.firstOrNull() != PATH_CHAT) return null
            if (uri.getQueryParameter(QUERY_PARAM_TOKEN) != token) return null
            return uri.pathSegments.getOrNull(1)?.toLongOrNull()
        }
    }
}

/**
 * Tajný klíč odkazů z hledání: náhodný, jednou na instalaci, v soukromých předvolbách. Zná ho
 * jen [TvSearchProvider] (a z něj systémové hledání), takže otevřít chat přes exportovanou
 * [TvSearchActivity] nebo [MainActivity] jiná aplikace neumí.
 */
object TvSearchToken {
    private const val PREFS = "tv_search"
    private const val KEY = "token"

    @Synchronized
    fun of(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString(KEY, null)?.let { return it }
        val bytes = ByteArray(24).also { SecureRandom().nextBytes(it) }
        val token = bytes.joinToString("") { "%02x".format(it) }
        prefs.edit().putString(KEY, token).apply()
        return token
    }
}

/**
 * Cíl systémového hledání: výsledek (`ACTION_VIEW` s odkazem z [TvSearchProvider]) otevře chat
 * v [MainActivity], napsaný dotaz (`ACTION_SEARCH`) jen otevře aplikaci. Bez vlastního okna.
 */
class TvSearchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val token = TvSearchToken.of(this)
        val chatId = if (intent?.action == Intent.ACTION_VIEW) TvSearchProvider.chatIdOf(intent.data, token) else null
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                if (chatId != null) {
                    putExtra(MainActivity.EXTRA_CHAT_ID, chatId)
                    putExtra(MainActivity.EXTRA_SEARCH_TOKEN, token)
                }
            },
        )
        finish()
    }
}
