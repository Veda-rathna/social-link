package io.github.vedarathna.sociallink.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject

/**
 * Up to 0.10 the data was also in a Social Link account on a server. This reads it one last time after the update, for changes
 * that had not reached the phone yet. Nothing is ever sent there. Can be deleted once nobody updates from 0.10 any more.
 */
open class OldAccount(private val base: String, private val http: Http) {
    open suspend fun records(key: String): Records {
        val r = http.send("GET", "$base/api/items", mapOf("Accept" to "application/json", "Cookie" to "sl_session=$key"))
        if (r.code !in 200..299) throw NetError(r.code, "The old account did not answer (${r.code})")
        val o = runCatching { AppJson.parseToJsonElement(r.body.decodeToString()).jsonObject }.getOrNull()
        if (o?.get("items") !is JsonArray) throw NetError(502, "The old account sent no data")
        return recordsOf(o)
    }
}
