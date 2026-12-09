package eu.tintera.plume.video

import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/**
 * Audio focus videa: na dobu přehrávání, ne natrvalo. Jedno pravidlo pro telefon (`VideoPlayer`
 * ve `shared`) i televizi (video ve zprávě a příběh) — televize dřív nechávala fokus na ExoPlayeru
 * a hudba jiné aplikace se po videu už nerozehrála.
 *
 * - **`GAIN_TRANSIENT`, ne `GAIN`.** ExoPlayer (`handleAudioFocus`) si u médií bere trvalý fokus
 *   a drží ho i v pauze: hudební aplikace (Spotify, YouTube Music) dostala trvalou ztrátu, zastavila
 *   se a sama se už nerozjela. S přechodným fokusem hudbu jen pozastaví a po jeho vrácení ji pustí
 *   zpátky — jako přehrávač ve Files od Google. Totéž platí pro hudbu z Plume na televizi
 *   (`TvAudioPlayer` nechává fokus ExoPlayeru, a ten po přechodné ztrátě pokračuje sám).
 * - **Fokus řídí stav přehrávače** (`playWhenReady` a stav), ne jednotlivá místa, odkud se pouští
 *   nebo pauzuje: platí stejně pro dotyk, ovladač televize, `MediaSession` (karta „Právě hraje"),
 *   vytažená sluchátka i konec videa. Jakmile video nehraje (pauza, konec, chyba), fokus se
 *   vrátí a hudba se rozehraje.
 * - **Obsah bez zvuku o fokus nežádá** ([silent]: GIF, tichá smyčka): nemá co ztišit. Dokud fokus
 *   řešil ExoPlayer, řekl si o něj i při nulové hlasitosti — a když ho nedostal, přehrávání
 *   potlačil (GIF v bublině stál na nule). **Ztlumení za běhu fokus NEPUSTÍ**: video pořád běží
 *   a hudba se pod ním rozeznít nemá; proto rozhoduje příznak, ne hlasitost přehrávače.
 * - **O fokus přijdeme hovorem nebo jinou aplikací**: video se pozastaví, a byla-li ztráta jen
 *   přechodná (hovor), po vrácení fokusu pokračuje. Při tom se fokus NEVRACÍ — jinak by o něm
 *   systém zapomněl a po hovoru by nepřišel zpátky.
 * - **Ztišení pod navigací dělá systém sám** (od API 26, `setWillPauseWhenDucked(false)`).
 *
 * Přehrávač musí mít `handleAudioFocus = false` ([useVideoAudioFocus] to nastaví), jinak by si
 * o trvalý fokus řekl i on.
 */
class VideoAudioFocus(private val audio: AudioManager, private val player: Player) {
    /** Žádost je v systému (je co vracet), i když fokus zrovna drží někdo jiný. */
    private var held = false

    /** Fokus máme teď my. Po přechodné ztrátě je žádost dál v systému, ale fokus ne. */
    private var owning = false

    /** Video stojí kvůli přechodné ztrátě (hovor): po návratu fokusu se samo rozehraje. */
    private var pausedByLoss = false

    /** Obsah bez zvuku (GIF, tichá smyčka, nastaví se při načtení): o fokus nežádá. */
    var silent: Boolean = false
        set(value) {
            field = value
            sync()
        }

    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                .build(),
        )
        .setWillPauseWhenDucked(false)
        .setOnAudioFocusChangeListener { change ->
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS -> {
                    owning = false
                    pausedByLoss = false
                    player.pause()
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    owning = false
                    if (player.playWhenReady) {
                        pausedByLoss = true
                        player.pause()
                    }
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    owning = true
                    if (pausedByLoss) {
                        pausedByLoss = false
                        player.play()
                    }
                }
            }
        }
        .build()

    private val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = sync()

        override fun onPlaybackStateChanged(playbackState: Int) = sync()
    }

    init {
        player.addListener(listener)
    }

    /**
     * Požádá o fokus hned, ještě před `play()`; `false`, když ho systém nedal (hovor) — pak video
     * nepouštět, ozvalo by se přes telefonát. Bez volání si fokus řekne přehrávač sám, jakmile
     * začne hrát se zvukem.
     */
    fun request(): Boolean {
        pausedByLoss = false
        // Jen „žádost je v systému" nestačí: po přechodné ztrátě by video hrálo přes hudbu,
        // která fokus mezitím drží. Opakovaná žádost téhož `AudioFocusRequest` je v pořádku.
        if (owning) return true
        val granted = audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        held = held || granted
        owning = granted
        return granted
    }

    /** Odpojí se od přehrávače a vrátí fokus; volat před `release()` přehrávače. */
    fun release() {
        player.removeListener(listener)
        pausedByLoss = false
        abandon()
    }

    /** Hraje video se zvukem → fokus; stojí → fokus zpátky (hudba se rozehraje). */
    private fun sync() {
        if (wantsSound()) {
            if (!request()) player.pause()
        } else if (!pausedByLoss) {
            // Pauza kvůli přechodné ztrátě fokus drží, jinak by po hovoru nepřišel zpátky.
            abandon()
        }
    }

    private fun wantsSound(): Boolean {
        val state = player.playbackState
        return !silent && player.playWhenReady && state != Player.STATE_ENDED && state != Player.STATE_IDLE
    }

    private fun abandon() {
        owning = false
        if (!held) return
        held = false
        audio.abandonAudioFocusRequest(request)
    }
}

/**
 * Zvuk videa jako běžné médium a fokus přes [VideoAudioFocus] místo ExoPlayeru. Bez
 * [audioManager] (video bez zvuku, např. náhled) se o fokus nežádá vůbec.
 */
fun ExoPlayer.useVideoAudioFocus(audioManager: AudioManager?): VideoAudioFocus? {
    setAudioAttributes(VIDEO_AUDIO_ATTRIBUTES, /* handleAudioFocus = */ false)
    return audioManager?.let { VideoAudioFocus(it, this) }
}

private val VIDEO_AUDIO_ATTRIBUTES = androidx.media3.common.AudioAttributes.Builder()
    .setUsage(C.USAGE_MEDIA)
    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
    .build()
