package io.github.vedarathna.sociallink.desktop.google

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/** Answers like Google on this computer, and plays the browser with the person in front of it. */
class FakeGoogle : AutoCloseable {
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
    private val base = "http://127.0.0.1:${server.address.port}"
    val addresses = GoogleAddresses("$base/auth", "$base/token", "$base/revoke")

    val tokenCalls = CopyOnWriteArrayList<Map<String, String>>()
    val revoked = CopyOnWriteArrayList<String>()
    @Volatile var granted = "openid ${GoogleKind.COPY.scope}"
    @Volatile var life = 3600
    @Volatile var slow = 0L
    /** Status and body instead of a proper answer. */
    @Volatile var failure: Pair<Int, String>? = null
    @Volatile var challenge = ""

    init {
        server.executor = Executors.newVirtualThreadPerTaskExecutor()
        server.createContext("/token") { x ->
            val f = fields(x.requestBody.readBytes().decodeToString())
            tokenCalls += f
            Thread.sleep(slow)
            val (code, body) = failure ?: when {
                f["client_id"] != "id" || f["client_secret"] != "s&cret" -> 401 to """{"error":"invalid_client"}"""
                f["grant_type"] == "authorization_code" && f["code"] == "c+/=1" && DesktopGoogle.challenge(f["code_verifier"].orEmpty()) == challenge ->
                    200 to """{"access_token":"first","expires_in":$life,"refresh_token":"lasting","scope":"$granted","token_type":"Bearer"}"""
                f["grant_type"] == "refresh_token" && f["refresh_token"] == "lasting" && revoked.isEmpty() ->
                    200 to """{"access_token":"token${tokenCalls.size}","expires_in":$life,"scope":"$granted","token_type":"Bearer"}"""
                else -> 400 to """{"error":"invalid_grant","error_description":"Bad Request"}"""
            }
            answer(x, code, body)
        }
        server.createContext("/revoke") { x -> revoked += fields(x.requestBody.readBytes().decodeToString())["token"].orEmpty(); answer(x, 200, "{}") }
        server.start()
    }

    private fun answer(x: HttpExchange, code: Int, body: String) { x.sendResponseHeaders(code, body.length.toLong()); x.responseBody.use { it.write(body.toByteArray()) } }
    override fun close() = server.stop(0)

    companion object {
        val http: HttpClient = HttpClient.newHttpClient()
        fun fields(text: String) = text.split('&').filter { it.isNotEmpty() }.associate { URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        fun get(url: String): HttpResponse<String> = http.send(HttpRequest.newBuilder(URI(url)).build(), HttpResponse.BodyHandlers.ofString())
        fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
    }
}
