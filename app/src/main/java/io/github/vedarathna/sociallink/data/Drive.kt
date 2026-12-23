package io.github.vedarathna.sociallink.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** One file in the hidden folder. [labels] are what the app wrote on it (Drive's appProperties). */
class DriveFile(val id: String, val created: String, val labels: Map<String, String>)

/**
 * Google Drive (REST v3), only the hidden "app data" folder that belongs to Social Link in the person's own Drive.
 * The app cannot see any of their other files. [token] gives an access token, and [refused] is told when Google does not take one.
 */
class Drive(private val http: OkHttpClient, private val refused: suspend (String) -> Unit = {}, private val token: suspend () -> String) {
    /** Adding a file must not be repeated by itself: it could be there twice. */
    private val once = http.newBuilder().retryOnConnectionFailure(false).build()

    /** A token that is refused is thrown away, and the request is tried once more with a new one. */
    private suspend fun send(by: OkHttpClient = http, build: Request.Builder.() -> Unit): ByteArray {
        var again = true
        while (true) {
            val t = token()
            val (code, body) = withContext(Dispatchers.IO) {
                try { by.newCall(Request.Builder().apply(build).header("Authorization", "Bearer $t").build()).execute().use { it.code to it.body.bytes() } }
                catch (_: IOException) { throw NetError.offline() }
            }
            if (code in 200..299) return body
            val e = error(code, body.decodeToString())
            if (e.status != NetError.SIGN_IN || !again) throw e
            again = false
            refused(t)
        }
    }

    /** An answer that is not JSON does not come from Google, but from a Wi-Fi sign-in page or the like. */
    private fun json(b: ByteArray): JsonObject = runCatching { AppJson.parseToJsonElement(b.decodeToString()).jsonObject }.getOrNull() ?: throw NetError.offline()

    /** The name and email address of the person. */
    suspend fun about(): Pair<String, String> {
        val u = json(send { url("$API/about?fields=user(displayName,emailAddress)") })["user"] as? JsonObject ?: throw NetError.offline()
        return u.str("displayName") to u.str("emailAddress").ifEmpty { throw NetError(500, "Google did not say which account this is. Please try again.") }
    }

    /** Every file in the folder. */
    suspend fun list(): List<DriveFile> {
        val out = ArrayList<DriveFile>()
        var page = ""
        do {
            val u = "$API/files".toHttpUrl().newBuilder().addQueryParameter("spaces", "appDataFolder").addQueryParameter("pageSize", "1000")
                .addQueryParameter("q", "trashed = false").addQueryParameter("fields", "nextPageToken,files(id,createdTime,appProperties)")
            if (page.isNotEmpty()) u.addQueryParameter("pageToken", page)
            val o = json(send { url(u.build()) })
            for (f in o["files"] as? JsonArray ?: throw NetError.offline()) {
                f as JsonObject
                out += DriveFile(f.str("id"), f.str("createdTime"), (f["appProperties"] as? JsonObject).orEmpty().mapValues { (it.value as? JsonPrimitive)?.contentOrNull.orEmpty() })
            }
            page = o.str("nextPageToken")
        } while (page.isNotEmpty())
        return out
    }

    /** Adds a file and returns its id. */
    suspend fun create(name: String, bytes: ByteArray, labels: Map<String, String>): String {
        val about = buildJsonObject {
            put("name", name)
            putJsonArray("parents") { add(JsonPrimitive("appDataFolder")) }
            putJsonObject("appProperties") { for ((k, v) in labels) put(k, v) }
        }
        val body = MultipartBody.Builder().setType("multipart/related".toMediaType())
            .addPart(about.toString().toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .addPart(bytes.toRequestBody("application/gzip".toMediaType())).build()
        return json(send(once) { url("$UPLOAD?uploadType=multipart&fields=id").post(body) }).str("id").ifEmpty { throw NetError.offline() }
    }

    private fun file(id: String) = "$API/files".toHttpUrl().newBuilder().addPathSegment(id)
    suspend fun download(id: String): ByteArray = send { url(file(id).addQueryParameter("alt", "media").build()) }
    suspend fun exists(id: String): Boolean = try { send { url(file(id).addQueryParameter("fields", "id").build()) }; true } catch (e: NetError) { if (e.status == 404) false else throw e }
    /** Deletes a file for good. One that is already gone is fine. */
    suspend fun delete(id: String) { try { send { url(file(id).build()).delete() } } catch (e: NetError) { if (e.status != 404) throw e } }

    companion object {
        private const val API = "https://www.googleapis.com/drive/v3"
        private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
        val HTTP: OkHttpClient by lazy { OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS).build() }

        /** Google's error answers in the person's words. */
        internal fun error(code: Int, body: String): NetError {
            val err = runCatching { AppJson.parseToJsonElement(body).jsonObject["error"] as? JsonObject }.getOrNull()
            val reason = ((err?.get("errors") as? JsonArray)?.firstOrNull() as? JsonObject)?.str("reason").orEmpty()
            return when {
                code == 401 || reason == "insufficientPermissions" || reason == "authError" -> NetError.signIn()
                reason == "storageQuotaExceeded" -> NetError(507, "Your Google Drive is full. Free up some space there. Your changes are safe on this phone.")
                code == 429 || reason == "rateLimitExceeded" || reason == "userRateLimitExceeded" -> NetError(429, "Google Drive is busy. It will be tried again.")
                reason == "accessNotConfigured" || "SERVICE_DISABLED" in body -> NetError(NetError.NOT_SET_UP, "The Google Drive API is not switched on for this app yet.")
                code == 404 -> NetError(404, "The file is no longer in Google Drive.")
                else -> NetError(if (code >= 500) 500 else code, "Google Drive did not answer as expected ($code). It will be tried again.")
            }
        }
    }
}
