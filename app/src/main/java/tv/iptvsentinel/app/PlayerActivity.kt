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

        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(30000)
            .setUserAgent("IPTVSentinel/1.0 (Linux;Android)")
        val dataSource: DefaultDataSource.Factory = DefaultDataSource.Factory(this, httpFactory)

        val url = playlist.streamUrl(id)
        val item = MediaItem.fromUri(url)
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(dataSource)
            )
            .setAudioAttributes(                AudioAttributes.Builder()
                    .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                    .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .build()
        findViewById<PlayerView>(R.id.playerView).player = player

        val mediaSource = DefaultMediaSourceFactory(dataSource).createMediaSource(item)
        player?.setMediaSource(mediaSource)
        player?.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                androidx.appcompat.app.AlertDialog.Builder(this@PlayerActivity)
                    .setTitle(R.string.playing).setMessage(error.message).show()
            }
        })
        player?.prepare()
        player?.playWhenReady = true
    }

    override fun onStop() {
        super.onStop()
        player?.release()
        player = null
    }
}
