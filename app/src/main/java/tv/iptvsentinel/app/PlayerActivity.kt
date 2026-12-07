package tv.iptvsentinel.app

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

/** Plays a single live stream. Receives the stream id and builds the panel URL. */
class PlayerActivity : AppCompatActivity() {
    private var player: ExoPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
        val playlist = Playlist.load(this) ?: return
        val id = intent.getStringExtra("id") ?: return
        val title = intent.getStringExtra("title")
        supportActionBar?.title = title
        supportActionBar?.hide()
        findViewById<android.widget.TextView>(R.id.title).text = title.orEmpty()

        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(120000)
            .setUserAgent("IPTVSentinel/1.0 (Linux;Android)")
        val dataSource: DefaultDataSource.Factory = DefaultDataSource.Factory(this, httpFactory)

        val rawUrl = when (intent.getStringExtra("kind")) {
            "movie" -> playlist.vodUrl(id, intent.getStringExtra("ext") ?: "")
            "series" -> playlist.seriesUrl(id, intent.getStringExtra("ext") ?: "")
            "catchup" -> playlist.catchUpUrl(
                id,
                intent.getIntExtra("minutes", 60),
                intent.getStringExtra("start") ?: ""
            )
            else -> playlist.streamUrl(id)
        }
        val item = MediaItem.fromUri(rawUrl)
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(dataSource)
            )
            .setAudioAttributes(                AudioAttributes.Builder()
                    .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                    .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .build()
        findViewById<PlayerView>(R.id.playerView).player = player

        var retried = false
        player?.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                // one retry on the panel URL, then surface the error
                if (!retried) {
                    retried = true
                    player?.setMediaSource(
                        DefaultMediaSourceFactory(dataSource)
                            .createMediaSource(MediaItem.fromUri(rawUrl))
                    )
                    player?.prepare()
                    player?.playWhenReady = true
                    return
                }
                val detail = chain(error).mapNotNull { it.message }.lastOrNull() ?: error.message
                val msg = when {
                    // 407 is this panel's "channel not in your subscription" code
                    chain(error).any { it.message?.contains("407") == true } ->
                        getString(R.string.channel_unavailable)
                    // empty/HTML body: panels advertise tv_archive but serve no recording
                    detail?.contains("UnrecognizedInputFormat") == true ->
                        getString(R.string.archive_empty)
                    else -> detail
                }
                androidx.appcompat.app.AlertDialog.Builder(this@PlayerActivity)
                    .setTitle(title ?: getString(R.string.playing))
                    .setMessage(msg)
                    .show()
            }
        })

        // blocking HTTP: resolve the panel's 302 to the edge URL off the main thread
        Thread {
            val url = Xc.resolve(rawUrl)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                player?.setMediaSource(
                    DefaultMediaSourceFactory(dataSource).createMediaSource(MediaItem.fromUri(url))
                )
                player?.prepare()
                player?.playWhenReady = true
            }
        }.start()
    }

    override fun onStop() {
        super.onStop()
        player?.release()
        player = null
    }

    private fun chain(t: Throwable): Sequence<Throwable> = generateSequence(t) { it.cause }
}
