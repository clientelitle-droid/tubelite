package app.tubelite

import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Player
import org.json.JSONArray
import kotlin.concurrent.thread

fun skipSponsors(player: Player) {
    val h = Handler(Looper.getMainLooper())
    var id: String? = null
    var cuts = listOf<Pair<Long, Long>>()
    h.post(object : Runnable {
        override fun run() {
            val now = player.currentMediaItem?.mediaId?.let { Uri.parse(it).getQueryParameter("v") }
            if (now != id) {
                id = now
                cuts = emptyList()
                if (now != null) thread {
                    try {
                        val url = "https://sponsor.ajay.app/api/skipSegments?videoID=$now&category=sponsor"
                        Net.http.newCall(okhttp3.Request.Builder().url(url).build()).execute().use {
                            if (!it.isSuccessful) return@use
                            val a = JSONArray(it.body!!.string())
                            val found = (0 until a.length()).map { i ->
                                val s = a.getJSONObject(i).getJSONArray("segment")
                                (s.getDouble(0) * 1000).toLong() to (s.getDouble(1) * 1000).toLong()
                            }
                            h.post { if (id == now) cuts = found }
                        }
                    } catch (e: Exception) {
                    }
                }
            }
            val p = player.currentPosition
            cuts.firstOrNull { p >= it.first && p < it.second - 500 }?.let { player.seekTo(it.second) }
            h.postDelayed(this, 500)
        }
    })
}
