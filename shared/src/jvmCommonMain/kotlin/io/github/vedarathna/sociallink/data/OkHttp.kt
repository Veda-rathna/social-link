package io.github.vedarathna.sociallink.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** [Http] for Android and desktop. */
class OkHttp(client: OkHttpClient = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS).build()) : Http {
    private val usual = client
    private val single = client.newBuilder().retryOnConnectionFailure(false).build()

    override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?, once: Boolean): HttpAnswer = withContext(Dispatchers.IO) {
        val type = headers.entries.firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value
        val request = Request.Builder().url(url).method(method, body?.toRequestBody(type?.toMediaType()))
        for ((k, v) in headers) if (body == null || !k.equals("Content-Type", ignoreCase = true)) request.header(k, v)
        try { (if (once) single else usual).newCall(request.build()).execute().use { HttpAnswer(it.code, it.body.bytes()) } } catch (_: IOException) { throw NetError.offline() }
    }
}
