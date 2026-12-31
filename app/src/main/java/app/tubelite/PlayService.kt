package app.tubelite

import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures

// Une la pista de video y la de audio cuando vienen separadas
class Merger(private val base: DefaultMediaSourceFactory) : MediaSource.Factory by base {
    override fun createMediaSource(item: MediaItem): MediaSource {
        val video = base.createMediaSource(item)
        val audio = item.requestMetadata.extras?.getString("audio") ?: return video
        return MergingMediaSource(video, base.createMediaSource(MediaItem.fromUri(audio)))
    }
}

class PlayService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val source = DefaultHttpDataSource.Factory().setUserAgent(UA)
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(Merger(DefaultMediaSourceFactory(source)))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        skipSponsors(player, getSharedPreferences("pos", 0))
        session = MediaSession.Builder(this, player).setCallback(object : MediaSession.Callback {
            override fun onAddMediaItems(s: MediaSession, c: MediaSession.ControllerInfo, items: List<MediaItem>) =
                Futures.immediateFuture(items.map {
                    it.buildUpon().setUri(it.requestMetadata.mediaUri).build()
                }.toMutableList())
        }).build()
    }

    override fun onGetSession(info: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}
