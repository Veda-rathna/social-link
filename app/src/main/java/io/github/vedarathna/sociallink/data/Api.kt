package io.github.vedarathna.sociallink.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** [status] 0 = no connection. */
class ApiError(val status: Int, message: String) : IOException(message)

class User(val id: String, val email: String, val name: String)
class SignIn(val user: User, val token: String)

/** The existing Social Link server API. The sign-in key is the same session cookie the website uses. */
open class Api(private val base: String, private val token: suspend () -> String?) {
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(40, TimeUnit.SECONDS).build()

    private class Reply(val json: JsonObject, val cookie: String?)

    private suspend fun call(method: String, path: List<String>, body: JsonObject? = null, auth: Boolean = true): Reply {
        val key = if (auth) token() ?: throw ApiError(401, "Not signed in") else null
        return withContext(Dispatchers.IO) {
            val url = base.toHttpUrl().newBuilder().apply { path.forEach { addPathSegment(it) } }.build()
            val rb = Request.Builder().url(url).header("Accept", "application/json")
            if (key != null) rb.header("Cookie", "sl_session=$key")
            rb.method(method, if (method == "GET" || method == "DELETE") null else (body ?: JsonObject(emptyMap())).toString().toRequestBody("application/json".toMediaType()))
            try {
                http.newCall(rb.build()).execute().use { r ->
                    val json = runCatching { AppJson.parseToJsonElement(r.body.string()).jsonObject }.getOrNull()
                    if (!r.isSuccessful) throw ApiError(r.code, json?.str("error")?.ifEmpty { null } ?: "The server answered with an error (${r.code})")
                    if (json == null) throw ApiError(502, "The server sent an answer the app could not read")
                    val cookie = r.headers("Set-Cookie").firstOrNull { it.startsWith("sl_session=") }?.substringAfter('=')?.substringBefore(';')
                    Reply(json, cookie)
                }
            } catch (e: ApiError) { throw e } catch (e: IOException) { throw ApiError(0, "No connection to the server") }
        }
    }

    private fun signIn(r: Reply): SignIn {
        val u = r.json["user"]!!.jsonObject
        return SignIn(User(u.str("id"), u.str("email"), u.str("name")), r.cookie ?: throw ApiError(502, "The server did not start a session"))
    }

    open suspend fun login(email: String, password: String): SignIn = signIn(call("POST", listOf("api", "auth", "login"), JsonObject(emptyMap()).edit("email" to email, "password" to password), auth = false))
    open suspend fun register(name: String, email: String, password: String): SignIn = signIn(call("POST", listOf("api", "auth", "register"), JsonObject(emptyMap()).edit("name" to name, "email" to email, "password" to password), auth = false))
    /** Returns the new key. Other devices are signed out. */
    open suspend fun changePassword(current: String, next: String): String? = call("POST", listOf("api", "auth", "password"), JsonObject(emptyMap()).edit("current" to current, "next" to next)).cookie

    open suspend fun items(): List<JsonObject> = (call("GET", listOf("api", "items")).json["items"] as? JsonArray ?: throw ApiError(502, "The server sent no data")).map { it.jsonObject }
    open suspend fun put(item: JsonObject) { call("PUT", listOf("api", "items", item.str("id")), item) }
    open suspend fun putAll(items: List<JsonObject>) { call("POST", listOf("api", "items", "bulk"), JsonObject(emptyMap()).edit("items" to items)) }
    open suspend fun delete(id: String) { call("DELETE", listOf("api", "items", id)) }

    open suspend fun shares(): JsonObject = call("GET", listOf("api", "shares")).json
    open suspend fun share(circleId: String, email: String) { call("POST", listOf("api", "shares"), JsonObject(emptyMap()).edit("groupId" to circleId, "email" to email)) }
    open suspend fun unshare(circleId: String, userId: String) { call("DELETE", listOf("api", "shares", circleId, userId)) }
    open suspend fun leaveShared(ownerId: String, circleId: String) { call("DELETE", listOf("api", "shared", ownerId, circleId)) }
    open suspend fun putSharedEvent(ownerId: String, circleId: String, event: JsonObject) { call("PUT", listOf("api", "shared", ownerId, circleId, "events", event.str("id")), event) }
    open suspend fun deleteSharedEvent(ownerId: String, circleId: String, id: String) { call("DELETE", listOf("api", "shared", ownerId, circleId, "events", id)) }
}

fun parseSharesIn(j: JsonObject): List<SharedCircle> = (j["in"] as? JsonArray).orEmpty().map { it.jsonObject }.mapNotNull { s ->
    val g = s["group"] as? JsonObject ?: return@mapNotNull null
    SharedCircle(s.str("ownerId"), s.str("ownerName"), Circle(g), (s["contacts"] as? JsonArray).orEmpty().map { it.jsonObject }, (s["events"]?.jsonArray).orEmpty().map { it.jsonObject })
}
fun parseSharesOut(j: JsonObject): List<ShareOut> = (j["out"] as? JsonArray).orEmpty().map { it.jsonObject }.map { ShareOut(it.str("groupId"), it.str("userId"), it.str("name"), it.str("email")) }
