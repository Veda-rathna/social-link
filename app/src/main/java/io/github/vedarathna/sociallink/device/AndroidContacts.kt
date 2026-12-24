package io.github.vedarathna.sociallink.device

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Phone
import io.github.vedarathna.sociallink.data.PhoneBook
import io.github.vedarathna.sociallink.data.PhoneContact
import io.github.vedarathna.sociallink.data.contactDate
import io.github.vedarathna.sociallink.platform.Permission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The phone's contacts. */
class AndroidContacts(private val context: Context) : PhoneBook {
    override fun allowed() = context.has(Permission.CONTACTS)
    override suspend fun read(): List<PhoneContact> = withContext(Dispatchers.IO) { runCatching { readAll() }.getOrDefault(emptyList()) }
    override suspend fun photo(address: String): ByteArray? = withContext(Dispatchers.IO) { readUri(context, Uri.parse(address)) }

    private class Row(val name: String, val photo: String?, val key: String) { val phones = LinkedHashSet<String>(); var email = ""; var birthday = "" }

    private fun readAll(): List<PhoneContact> {
        val columns = arrayOf(Data.CONTACT_ID, Data.DISPLAY_NAME_PRIMARY, Data.PHOTO_URI, Data.MIMETYPE, Data.DATA1, Data.DATA2, Data.LOOKUP_KEY)
        val rows = LinkedHashMap<String, Row>()
        context.contentResolver.query(Data.CONTENT_URI, columns, Data.MIMETYPE + " IN (?,?,?)", arrayOf(Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE, Event.CONTENT_ITEM_TYPE), Data.DISPLAY_NAME_PRIMARY + " COLLATE LOCALIZED")?.use { q ->
            while (q.moveToNext()) {
                val name = q.getString(1)?.trim().orEmpty()
                val value = q.getString(4)?.trim().orEmpty()
                if (name.isEmpty() || value.isEmpty()) continue
                val r = rows.getOrPut(q.getString(0)) { Row(name, q.getString(2), q.getString(6) ?: q.getString(0)) }
                when (q.getString(3)) {
                    Phone.CONTENT_ITEM_TYPE -> r.phones += value
                    Email.CONTENT_ITEM_TYPE -> if (r.email.isEmpty()) r.email = value
                    else -> if (q.getInt(5) == Event.TYPE_BIRTHDAY) r.birthday = contactDate(value)
                }
            }
        }
        return rows.filterValues { it.phones.isNotEmpty() || it.email.isNotEmpty() }.map { (id, r) -> PhoneContact(id, r.name, r.phones.toList(), r.email, r.birthday, r.photo, r.key) }
    }
}
