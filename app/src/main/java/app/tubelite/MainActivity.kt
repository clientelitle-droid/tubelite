package app.tubelite

import android.app.Activity
import android.content.ComponentName
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.LruCache
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.*
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.PlayerView
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val io = Executors.newFixedThreadPool(3)
    private val thumbs = LruCache<String, android.graphics.Bitmap>(40)
    private val results = mutableListOf<StreamInfoItem>()
    private var player: MediaController? = null
    private var quality = 480
    private lateinit var view: PlayerView
    private lateinit var bar: LinearLayout
    private lateinit var list: ListView
    private fun download(url: String) = task({ StreamInfo.getInfo(ServiceList.YouTube, url) }) { info ->
        val s = info.videoStreams.firstOrNull { it.isUrl }
        if (s == null) Toast.makeText(this, "No se puede descargar este video", Toast.LENGTH_LONG).show()
        else {
            val name = info.name.replace(Regex("[^\\p{L}\\p{N} ._-]"), "_").take(80) + ".mp4"
            getSystemService(android.app.DownloadManager::class.java).enqueue(
                android.app.DownloadManager.Request(Uri.parse(s.content))
                    .addRequestHeader("User-Agent", UA)
                    .setTitle(name)
                    .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, name))
            Toast.makeText(this, "Descargando…", Toast.LENGTH_SHORT).show()
        }
    }

    private fun related(url: String) = task({ StreamInfo.getInfo(ServiceList.YouTube, url).relatedItems.filterIsInstance<StreamInfoItem>() }) {
        results.clear(); results.addAll(it); rows.notifyDataSetChanged()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (player?.isPlaying == true) enterPictureInPictureMode(android.app.PictureInPictureParams.Builder().build())
    }

    override fun onPictureInPictureModeChanged(pip: Boolean, c: Configuration) {
        super.onPictureInPictureModeChanged(pip, c)
        view.useController = !pip
        bar.visibility = if (pip) View.GONE else View.VISIBLE
        list.visibility = bar.visibility
        view.layoutParams = view.layoutParams.apply { height = if (pip) -1 else (220 * resources.displayMetrics.density).toInt() }
    }

    private fun menu(item: StreamInfoItem) {
        android.app.AlertDialog.Builder(this).setItems(arrayOf("Guardar en ★", "Suscribirse al canal", "Descargar 360p", "Relacionados")) { _, n ->
            val channel = item.uploaderUrl
            if (n == 3) related(item.url) else if (n == 2) download(item.url) else if (n == 0) remember("fav", item.url, item.name)
            else if (channel != null) remember("subs", channel, item.uploaderName ?: "Canal")
            else Toast.makeText(this, "Suscríbete desde la búsqueda", Toast.LENGTH_SHORT).show()
        }.show()
    }

    private fun channels() {
        val a = load("subs")
        val names = Array(a.length()) { a.getJSONArray(it).getString(1) }
        android.app.AlertDialog.Builder(this).setTitle("Suscripciones").setItems(names) { _, n ->
            val url = a.getJSONArray(n).getString(0)
            task({
                val tab = org.schabi.newpipe.extractor.channel.ChannelInfo.getInfo(ServiceList.YouTube, url)
                    .tabs.first { "videos" in it.contentFilters }
                org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo.getInfo(ServiceList.YouTube, tab)
                    .relatedItems.filterIsInstance<StreamInfoItem>()
            }) { results.clear(); results.addAll(it); rows.notifyDataSetChanged() }
        }.show()
    }

    private fun load(key: String) = org.json.JSONArray(getSharedPreferences("lib", 0).getString(key, "[]"))

    private fun remember(key: String, url: String, name: String) {
        val old = load(key)
        val new = org.json.JSONArray().put(org.json.JSONArray().put(url).put(name))
        for (i in 0 until old.length()) {
            if (new.length() < 50 && old.getJSONArray(i).getString(0) != url) new.put(old.getJSONArray(i))
        }
        getSharedPreferences("lib", 0).edit().putString(key, new.toString()).apply()
    }

    private fun saved(key: String) {
        val a = load(key)
        results.clear()
        for (i in 0 until a.length()) {
            val v = a.getJSONArray(i)
            val item = StreamInfoItem(0, v.getString(0), v.getString(1), org.schabi.newpipe.extractor.stream.StreamType.VIDEO_STREAM)
            item.setUploaderName("")
            results.add(item)
        }
        rows.notifyDataSetChanged()
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val log = getSharedPreferences("e", 0)
        log.getString("c", null)?.let {
            android.app.AlertDialog.Builder(this).setTitle("Error").setMessage(it).show()
            log.edit().remove("c").apply()
        }
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            log.edit().putString("c", e.stackTraceToString().take(1500)).commit()
            (getSystemService("clipboard") as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("error", e.stackTraceToString().take(3000)))
            old?.uncaughtException(t, e)
        }
        NewPipe.init(Net)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        val dp = resources.displayMetrics.density
        view = PlayerView(this)
        val search = EditText(this).apply {
            hint = "Buscar v2"; isSingleLine = true; imeOptions = EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { v, _, _ -> search(v.text.toString()); true }
        }
        val q = Button(this).apply {
            text = "480p"
            setOnClickListener {
                quality = when (quality) { 360 -> 480; 480 -> 720; else -> 360 }
                text = "${quality}p"
            }
        }
        bar = LinearLayout(this).apply {
            addView(search, LinearLayout.LayoutParams(0, -2, 1f)); addView(q)
        }
        for ((icon, key) in listOf("★" to "fav", "⏱" to "hist")) bar.addView(Button(this).apply { text = icon; minWidth = 0; minimumWidth = 0; setOnClickListener { saved(key) } })
        bar.addView(Button(this).apply { text = "📺"; minWidth = 0; minimumWidth = 0; setOnClickListener { channels() } })
        list = ListView(this).apply {
            adapter = rows
            setOnItemClickListener { _, _, i, _ -> play(results[i].url) }
            setOnItemLongClickListener { _, _, i, _ -> menu(results[i]); true }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(view, -1, (220 * dp).toInt())
            addView(bar)
            addView(list, -1, -1)
        })
    }

    private val rows = object : BaseAdapter() {
        override fun getCount() = results.size
        override fun getItem(i: Int) = results[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, old: View?, parent: ViewGroup): View {
            val dp = resources.displayMetrics.density
            val row = old as? LinearLayout ?: LinearLayout(this@MainActivity).apply {
                setPadding(16, 12, 16, 12)
                addView(ImageView(context), (128 * dp).toInt(), (72 * dp).toInt())
                addView(TextView(context).apply { maxLines = 3; setPadding(20, 0, 0, 0) })
            }
            val item = results[i]
            (row.getChildAt(1) as TextView).text = "${item.name}\n${item.uploaderName}"
            val img = row.getChildAt(0) as ImageView
            val url = item.thumbnails.firstOrNull()?.url ?: "https://i.ytimg.com/vi/${Uri.parse(item.url).getQueryParameter("v")}/mqdefault.jpg"
            img.tag = url
            img.setImageBitmap(url?.let { thumbs.get(it) })
            if (url != null && thumbs.get(url) == null) task({
                Net.http.newCall(okhttp3.Request.Builder().url(url).build()).execute().use {
                    BitmapFactory.decodeStream(it.body!!.byteStream())
                }
            }) { b -> if (b != null) { thumbs.put(url, b); if (img.tag == url) img.setImageBitmap(b) } }
            return row
        }
    }

    private fun <T> task(work: () -> T, done: (T) -> Unit) {
        io.execute {
            try {
                val r = work()
                runOnUiThread { if (!isDestroyed) done(r) }
            } catch (e: Throwable) {
                runOnUiThread { Toast.makeText(this, "Error: $e", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun search(text: String) = task({
        val s = ServiceList.YouTube.getSearchExtractor(text, listOf("videos"), "")
        s.fetchPage()
        s.initialPage.items.filterIsInstance<StreamInfoItem>()
    }) { results.clear(); results.addAll(it); rows.notifyDataSetChanged() }

    private fun play(url: String) = task({ StreamInfo.getInfo(ServiceList.YouTube, url) }) { info ->
        fun height(r: String) = r.substringBefore('p').toIntOrNull() ?: 0
        // H.264 primero: suele decodificarse por hardware
        val video = info.videoOnlyStreams
            .filter { it.isUrl && it.codec?.startsWith("avc") == true && height(it.getResolution()) <= quality }
            .maxByOrNull { height(it.getResolution()) }
        val audio = info.audioStreams
            .filter { it.isUrl && it.format?.mimeType == "audio/mp4" }
            .maxByOrNull { it.averageBitrate }
        val muxed = info.videoStreams.firstOrNull { it.isUrl }
        val extras = Bundle()
        val uri = if (video != null && audio != null) {
            extras.putString("audio", audio.content); video.content
        } else muxed?.content
        if (uri == null) {
            Toast.makeText(this, "Sin formato compatible", Toast.LENGTH_LONG).show()
        } else player?.run {
            setMediaItem(MediaItem.Builder().setMediaId(url)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(info.name).setArtist(info.uploaderName).build())
                .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(Uri.parse(uri)).setExtras(extras).build())
                .build())
            prepare(); play()
            remember("hist", url, info.name)
        }
    }

    override fun onStart() {
        super.onStart()
        val future = MediaController.Builder(this, SessionToken(this, ComponentName(this, PlayService::class.java))).buildAsync()
        future.addListener({ player = future.get(); view.player = player }, mainExecutor)
    }

    override fun onStop() {
        view.player = null; player?.release(); player = null
        super.onStop()
    }

    override fun onConfigurationChanged(c: Configuration) {
        super.onConfigurationChanged(c)
        val land = c.orientation == Configuration.ORIENTATION_LANDSCAPE
        bar.visibility = if (land) View.GONE else View.VISIBLE
        list.visibility = bar.visibility
        view.layoutParams = view.layoutParams.apply {
            height = if (land) -1 else (220 * resources.displayMetrics.density).toInt()
        }
    }
}
