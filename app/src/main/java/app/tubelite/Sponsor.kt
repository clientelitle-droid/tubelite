package app.tubelite

import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Player
import org.json.JSONArray
import kotlin.concurrent.thread

fun skipSponsors(player: Player, pos: android.content.SharedPreferences) {
    val h = Handler(Looper.getMainLooper())
    var id: String? = null
    var cuts = listOf<Pair<Long, Long>>()
    h.post(object : Runnable {
        override fun run() {
            val now = player.currentMediaItem?.mediaId?.let { Uri.parse(it).getQueryParameter("v") }
            if (now != id) {
                id = now
                cuts = emptyList()
                now?.let { val t = pos.getLong(it, 0); if (t > 5000) player.seekTo(t) }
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
            id?.let { if (p > 0) pos.edit().putLong(it, if (player.duration > 0 && player.duration - p < 10000) 0 else p).apply() }
            cuts.firstOrNull { p >= it.first && p < it.second - 500 }?.let { player.seekTo(it.second) }
            h.postDelayed(this, 500)
        }
    })
}
