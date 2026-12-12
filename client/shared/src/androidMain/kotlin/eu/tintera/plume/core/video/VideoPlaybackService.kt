package eu.tintera.plume.core.video

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import eu.tintera.plume.client.R
import eu.tintera.plume.video.ExoVideoEngine
import eu.tintera.plume.video.SystemControl
import eu.tintera.plume.video.VideoSessionPlayer
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Které video na telefonu má systémové ovládání: nejvýš jedno, to na vybrané stránce
 * prohlížeče ([VideoSystemControls]). Engine patří stránce; služba si ho jen půjčí.
 */
internal object VideoNowPlaying {
    class Entry(val engine: ExoVideoEngine, val title: String, val onControl: (SystemControl) -> Unit) {
        /** Aplikace je vidět (i v obrazu v obraze); jinak se video z relace pustit nedá. */
        val foreground = MutableStateFlow(true)
    }

    private val mutableCurrent = MutableStateFlow<Entry?>(null)
    val current: StateFlow<Entry?> = mutableCurrent.asStateFlow()

    fun show(entry: Entry) {
        mutableCurrent.value = entry
    }

    /** Odhlásí [entry]; novější přihlášení (další stránka) nechá být. */
    fun clear(entry: Entry) {
        mutableCurrent.compareAndSet(entry, null)
    }
}

/**
 * Notifikace přehrávání pro video na telefonu: `MediaSession` nad enginem stránky prohlížeče
 * (ovládání v liště, na zamčené obrazovce, na hodinkách a tlačítky sluchátek). Vzor je
 * `MusicPlaybackService`, rozdíly:
 *
 * - **Neexportovaná a bez `intent-filter`**: cizí ovladače se nepřipojují; systém, notifikace
 *   a sluchátka jdou přes platformní relaci. Dvě služby s akcí `MediaSessionService` by navíc
 *   rozbily hledání služby pro tlačítka médií.
 * - **Vlastní id relace a notifikace** ([SESSION_ID], [NOTIFICATION_ID]): hudba má výchozí
 *   a dvě relace s týmž id v procesu spadnou (`Session ID must be unique`), dvě notifikace
 *   s týmž id by se přepisovaly.
 * - **Relace patří enginu stránky**, ne službě: uvolní se, když stránka video odhlásí, a engine
 *   zůstane stránce. Bez videa služba skončí.
 * - **Ťuknutí na notifikaci otevře aplikaci** (prohlížeč je v ní pořád otevřený).
 */
@OptIn(UnstableApi::class)
class VideoPlaybackService : MediaSessionService() {
    private val scope = MainScope()
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).setNotificationId(NOTIFICATION_ID).build()
                .apply { setSmallIcon(R.drawable.ic_notification) },
        )
        scope.launch {
            VideoNowPlaying.current.collectLatest { entry ->
                closeSession()
                if (entry == null) {
                    stopSelf()
                    return@collectLatest
                }
                val player = VideoSessionPlayer(entry.engine.player, entry.engine, entry.onControl, entry.title)
                val created = MediaSession.Builder(this@VideoPlaybackService, player).setId(SESSION_ID).build()
                openApp()?.let(created::setSessionActivity)
                session = created
                addSession(created)
                entry.foreground.collect { player.setPlayAllowed(it) }
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        scope.cancel()
        closeSession()
        super.onDestroy()
    }

    /** Relace pryč i s notifikací; přehrávač patří stránce, ten se neuvolňuje. */
    private fun closeSession() {
        session?.let {
            removeSession(it)
            it.release()
        }
        session = null
    }

    private fun openApp(): PendingIntent? {
        val intent = packageManager.getLaunchIntentForPackage(packageName)?.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP) ?: return null
        return PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private companion object {
        const val SESSION_ID = "plume-phone-video"
        const val NOTIFICATION_ID = 1002
    }
}
