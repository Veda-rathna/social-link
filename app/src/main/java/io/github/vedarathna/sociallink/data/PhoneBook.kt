package io.github.vedarathna.sociallink.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Phone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Someone in the phone's own contacts. [photo] is the address of their picture, or null. */
class PhoneContact(val id: String, val name: String, val phones: List<String>, val email: String = "", val birthday: String = "", val photo: Uri? = null,
    /** Finds the same contact again later, also after a sync. */
    val key: String = id)

/** The phone's contacts. They stay on the phone: only people the user chooses are added to the app. */
object PhoneBook {
    fun allowed(context: Context) = context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Everyone with a name and a number or email. Tests put their own list here. */
    var read: suspend (Context) -> List<PhoneContact> = { context -> withContext(Dispatchers.IO) { runCatching { readAll(context) }.getOrDefault(emptyList()) } }

    private class Row(val name: String, val photo: String?, val key: String) { val phones = LinkedHashSet<String>(); var email = ""; var birthday = "" }

    private fun readAll(context: Context): List<PhoneContact> {
        val d = ContactsContract.Data.CONTENT_URI
        val columns = arrayOf(ContactsContract.Data.CONTACT_ID, ContactsContract.Data.DISPLAY_NAME_PRIMARY, ContactsContract.Data.PHOTO_URI, ContactsContract.Data.MIMETYPE, ContactsContract.Data.DATA1, ContactsContract.Data.DATA2, ContactsContract.Data.LOOKUP_KEY)
        val rows = LinkedHashMap<String, Row>()
        context.contentResolver.query(d, columns, ContactsContract.Data.MIMETYPE + " IN (?,?,?)", arrayOf(Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE, Event.CONTENT_ITEM_TYPE), ContactsContract.Data.DISPLAY_NAME_PRIMARY + " COLLATE LOCALIZED")?.use { q ->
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
        return rows.filterValues { it.phones.isNotEmpty() || it.email.isNotEmpty() }.map { (id, r) -> PhoneContact(id, r.name, r.phones.toList(), r.email, r.birthday, r.photo?.let(Uri::parse), r.key) }
    }
}

/** A birthday as contacts store it, "1996-01-31" or "--01-31", in the app's form. Empty for anything else. */
fun contactDate(s: String): String {
    val m = Regex("""(-|\d{4})-?(\d{2})-?(\d{2})(T.*)?""").matchEntire(s) ?: return ""
    val (year, month, day) = m.destructured
    return parseDate((if (year == "-") "1900" else year) + "-$month-$day")?.let { if (year == "-" && month == "02" && day == "29") "1896-02-29" else it.toString() } ?: ""
}
