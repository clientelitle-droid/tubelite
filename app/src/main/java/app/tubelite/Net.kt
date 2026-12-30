package app.tubelite

import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response

const val UA = "Mozilla/5.0 (Windows NT 10.0; rv:140.0) Gecko/20100101 Firefox/140.0"

object Net : Downloader() {
    val http = OkHttpClient()
    override fun execute(request: Request): Response {
        val b = okhttp3.Request.Builder().url(request.url())
            .method(request.httpMethod(), request.dataToSend()?.toRequestBody())
            .header("User-Agent", UA)
        request.headers().forEach { (k, v) ->
            b.removeHeader(k); v.forEach { b.addHeader(k, it) }
        }
        http.newCall(b.build()).execute().use {
            return Response(it.code, it.message, it.headers.toMultimap(), it.body?.string(), it.request.url.toString())
        }
    }
}
