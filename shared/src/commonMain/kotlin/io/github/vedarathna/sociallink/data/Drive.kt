package io.github.vedarathna.sociallink.data

import kotlin.uuid.Uuid
import okio.Buffer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** One file in the hidden folder. [labels] are what the app wrote on it (Drive's appProperties). */
class DriveFile(val id: String, val created: String, val labels: Map<String, String>)

/** [sum] changes whenever the content does. */
class FileInfo(val size: Long, val sum: String, val trashed: Boolean)

/**
 * Google Drive (REST v3), the hidden "app data" folder that belongs to Social Link in the person's own Drive,
 * and the two files shared with Lifora when they are connected. The app cannot see any other files. [token] gives an access token, and [refused] is told when Google does not take one.
 */
@OptIn(kotlin.uuid.ExperimentalUuidApi::class)
class Drive(private val http: Http, private val refused: suspend (String) -> Unit = {}, private val token: suspend () -> String) {
    /** A token that is refused is thrown away, and the request is tried once more with a new one. */
    private suspend fun send(url: String, method: String = "GET", type: String? = null, body: ByteArray? = null, once: Boolean = false): ByteArray {
        var again = true
        while (true) {
            val t = token()
            val r = http.send(method, url, buildMap { put("Authorization", "Bearer $t"); if (type != null) put("Content-Type", type) }, body, once)
            if (r.code in 200..299) return r.body
            val e = error(r.code, r.body.decodeToString())
            if (e.status != NetError.SIGN_IN || !again) throw e
            again = false
            refused(t)
        }
    }

    /** An answer that is not JSON does not come from Google, but from a Wi-Fi sign-in page or the like. */
    private fun json(b: ByteArray): JsonObject = runCatching { AppJson.parseToJsonElement(b.decodeToString()).jsonObject }.getOrNull() ?: throw NetError.offline()

    /** The name and email address of the person. */
    suspend fun about(): Pair<String, String> {
        val u = json(send("$API/about?fields=" + urlPart("user(displayName,emailAddress)")))["user"] as? JsonObject ?: throw NetError.offline()
        return u.str("displayName") to u.str("emailAddress").ifEmpty { throw NetError(500, "Google did not say which account this is. Please try again.") }
    }

    /** Every file in the folder. */
    suspend fun list(): List<DriveFile> {
        val out = ArrayList<DriveFile>()
        var page = ""
        do {
            val o = json(send("$API/files?spaces=appDataFolder&pageSize=1000&q=" + urlPart("trashed = false") + "&fields=" + urlPart("nextPageToken,files(id,createdTime,appProperties)") + if (page.isEmpty()) "" else "&pageToken=" + urlPart(page)))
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
        // Adding a file must not be repeated by itself: it could be there twice.
        val edge = "sociallink-" + Uuid.random().toHexString()
        val body = Buffer().writeUtf8("--$edge\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$about\r\n--$edge\r\nContent-Type: application/gzip\r\n\r\n").write(bytes).writeUtf8("\r\n--$edge--\r\n").readByteArray()
        return json(send("$UPLOAD?uploadType=multipart&fields=id", "POST", "multipart/related; boundary=$edge", body, once = true)).str("id").ifEmpty { throw NetError.offline() }
    }

    // ---- The visible folder shared with Lifora ----

    suspend fun makeFolder(name: String): String = json(send("$API/files?fields=id", "POST", "application/json", obj("name" to name, "mimeType" to "application/vnd.google-apps.folder"), once = true)).str("id").ifEmpty { throw NetError.offline() }
    suspend fun makeFile(name: String, folder: String, text: String): String {
        val id = json(send("$API/files?fields=id", "POST", "application/json", obj("name" to name, "mimeType" to "application/json", "parents" to listOf(folder)), once = true)).str("id").ifEmpty { throw NetError.offline() }
        replace(id, text)
        return id
    }
    /** Puts [text] into the file, which keeps its id. Returns its new mark, see [FileInfo.sum]. */
    suspend fun replace(id: String, text: String): String = json(send("$UPLOAD/" + urlPart(id) + "?uploadType=media&fields=md5Checksum", "PATCH", "application/json", text.encodeToByteArray())).str("md5Checksum")
    /** Throws 404 when the file is gone, or when this app may not open it. */
    suspend fun info(id: String): FileInfo = json(send(file(id) + "?fields=" + urlPart("size,md5Checksum,trashed"))).let { FileInfo(it.long("size") ?: 0, it.str("md5Checksum"), it.bool("trashed")) }
    private fun obj(vararg f: Pair<String, Any?>) = JsonObject(emptyMap()).edit(*f).toString().encodeToByteArray()

    private fun file(id: String) = "$API/files/" + urlPart(id)
    suspend fun download(id: String): ByteArray = send(file(id) + "?alt=media")
    suspend fun exists(id: String): Boolean = try { send(file(id) + "?fields=id"); true } catch (e: NetError) { if (e.status == 404) false else throw e }
    /** Deletes a file for good. One that is already gone is fine. */
    suspend fun delete(id: String) { try { send(file(id), "DELETE") } catch (e: NetError) { if (e.status != 404) throw e } }

    companion object {
        private const val API = "https://www.googleapis.com/drive/v3"
        private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"

        /** Google's error answers in the person's words. */
        internal fun error(code: Int, body: String): NetError {
            val err = runCatching { AppJson.parseToJsonElement(body).jsonObject["error"] as? JsonObject }.getOrNull()
            val reason = ((err?.get("errors") as? JsonArray)?.firstOrNull() as? JsonObject)?.str("reason").orEmpty()
            return when {
                code == 401 || reason == "insufficientPermissions" || reason == "authError" -> NetError.signIn()
                reason == "storageQuotaExceeded" -> NetError(507, "Your Google Drive is full. Free up some space there. Your changes are safe on this $deviceWord.")
                code == 429 || reason == "rateLimitExceeded" || reason == "userRateLimitExceeded" -> NetError(429, "Google Drive is busy. It will be tried again.")
                reason == "accessNotConfigured" || "SERVICE_DISABLED" in body -> NetError(NetError.NOT_SET_UP, "The Google Drive API is not switched on for this app yet.")
                code == 404 -> NetError(404, "The file is no longer in Google Drive.")
                else -> NetError(if (code >= 500) 500 else code, "Google Drive did not answer as expected ($code). It will be tried again.")
            }
        }
    }
}
