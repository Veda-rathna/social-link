package io.github.vedarathna.sociallink

import io.github.vedarathna.sociallink.data.*
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import java.io.IOException
import java.time.Instant

/** The hidden folder of a Google Drive, in memory: the calls that [Drive] makes, answered the way Google documents them. */
class FakeDrive : Interceptor {
    class Stored(val id: String, val created: Instant, val labels: Map<String, String>, val bytes: ByteArray)

    val files = LinkedHashMap<String, Stored>()
    var email = "asha@example.com"
    private var now: Instant = Instant.parse("2026-12-20T08:00:00Z")
    @Volatile var offline = false
    /** An error answer for every call while set. */
    @Volatile var refuse: Pair<Int, String>? = null
    /** The next file is stored, but the phone never hears back. */
    @Volatile var loseAnswer = false
    /** The list does not show this file yet. */
    @Volatile var hidden: String? = null
    /** Runs once, just before a file is stored: another phone being faster, or an edit during the sync. */
    @Volatile var before: (() -> Unit)? = null
    val badTokens = HashSet<String>()
    var uploads = 0; private set
    private var n = 0

    val http = OkHttpClient.Builder().addInterceptor(this).build()
    val newest: Records get() = files.values.maxByOrNull { it.labels["n"]!!.toInt() }?.let { recordsOf(DriveCopy.unpack(it.bytes)) }.orEmpty()
    fun later(seconds: Long) { now = now.plusSeconds(seconds) }

    private fun answer(chain: Interceptor.Chain, code: Int, body: ByteArray) =
        Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1).code(code).message("").body(body.toResponseBody("application/json".toMediaType())).build()
    private fun Interceptor.Chain.say(text: String, code: Int = 200) = answer(this, code, text.toByteArray())

    override fun intercept(chain: Interceptor.Chain): Response {
        val r = chain.request(); val u = r.url
        check(u.host == "www.googleapis.com")
        if (offline) throw IOException("offline")
        refuse?.let { (code, body) -> return chain.say(body, code) }
        if (r.header("Authorization")!!.removePrefix("Bearer ") in badTokens) return chain.say("""{"error":{"code":401,"errors":[{"reason":"authError"}]}}""", 401)
        if (u.encodedPath == "/upload/drive/v3/files") { before?.let { before = null; it() }; return synchronized(this) { create(chain) } }
        return synchronized(this) {
            val id = u.encodedPath.removePrefix("/drive/v3/files").removePrefix("/")
            when {
                u.encodedPath == "/drive/v3/about" -> chain.say("""{"user":{"displayName":"Asha Menon","emailAddress":"$email"}}""")
                id.isEmpty() -> {
                    check(u.queryParameter("spaces") == "appDataFolder")
                    // Small pages, so that paging is used too.
                    val all = files.values.filter { it.id != hidden }
                    val from = u.queryParameter("pageToken")?.toInt() ?: 0
                    val list = all.drop(from).take(7).joinToString(",") { f -> """{"id":"${f.id}","createdTime":"${f.created}","appProperties":{${f.labels.entries.joinToString(",") { (k, v) -> "\"$k\":\"$v\"" }}}}""" }
                    chain.say("""{${if (from + 7 < all.size) "\"nextPageToken\":\"${from + 7}\"," else ""}"files":[$list]}""")
                }
                r.method == "DELETE" -> if (files.remove(id) != null) chain.say("", 204) else chain.say("{}", 404)
                id !in files -> chain.say("""{"error":{"code":404,"errors":[{"reason":"notFound"}]}}""", 404)
                u.queryParameter("alt") == "media" -> answer(chain, 200, files[id]!!.bytes)
                else -> chain.say("""{"id":"$id"}""")
            }
        }
    }

    private fun create(chain: Interceptor.Chain): Response {
        val sent = chain.request().body!!
        check(sent.contentType()!!.let { it.type == "multipart" && it.subtype == "related" })
        val (about, bytes) = okhttp3.MultipartReader(Buffer().also { sent.writeTo(it) }, sent.contentType()!!.parameter("boundary")!!).use { r -> generateSequence { r.nextPart() }.map { it.body.readByteArray() }.toList() }
        val m = AppJson.parseToJsonElement(about.decodeToString()).jsonObject
        check(m["parents"].toString() == "[\"appDataFolder\"]")
        val labels = m["appProperties"]!!.jsonObject.mapValues { it.value.jsonPrimitive.content }
        // Google's limit for one label: 124 bytes, name and value together.
        check(labels.all { (k, v) -> (k + v).toByteArray().size <= 124 }) { "label too long" }
        now = now.plusSeconds(1); uploads++
        val f = Stored("file${++n}", now, labels, bytes)
        files[f.id] = f
        if (loseAnswer) { loseAnswer = false; throw IOException("answer lost") }
        return chain.say("""{"id":"${f.id}"}""")
    }
}

/** Google's sign-in without its page. [problem] makes it fail. */
class FakeGoogle : GoogleAccess {
    var problem: NetError? = null
    var token = "t"
    val forgotten = ArrayList<String>()
    var askedFor: String? = null
    override suspend fun connect(email: String?): String { askedFor = email; problem?.let { throw it }; return token }
    override suspend fun token(email: String): String { problem?.let { throw it }; return token }
    override suspend fun forget(token: String) { forgotten += token; if (this.token == token) this.token = token + "+" }
}

/** The server of the old account. */
class FakeOld(var records: Records = emptyMap()) : OldAccount("https://old.invalid", OkHttp()) {
    var problem: NetError? = null
    var asked = 0
    override suspend fun records(key: String): Records { asked++; check(key == "old-key"); problem?.let { throw it }; return records }
}
