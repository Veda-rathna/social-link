package io.github.vedarathna.sociallink.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Up to 0.10 the data was also in a Social Link account on a server. This reads it one last time after the update, for changes
 * that had not reached the phone yet. Nothing is ever sent there. Can be deleted once nobody updates from 0.10 any more.
 */
open class OldAccount(private val base: String, private val http: OkHttpClient = Drive.HTTP) {
    open suspend fun records(key: String): Records = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("$base/api/items").header("Accept", "application/json").header("Cookie", "sl_session=$key").build()
        try {
            http.newCall(request).execute().use { r ->
                if (!r.isSuccessful) throw NetError(r.code, "The old account did not answer (${r.code})")
                val o = runCatching { AppJson.parseToJsonElement(r.body.string()).jsonObject }.getOrNull()
                if (o?.get("items") !is JsonArray) throw NetError(502, "The old account sent no data")
                recordsOf(o)
            }
        } catch (e: NetError) { throw e } catch (_: IOException) { throw NetError.offline() }
    }
}
