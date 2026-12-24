package io.github.vedarathna.sociallink.data

/** Someone in the device's own contacts. [photo] is the address of their picture for [PhoneBook.photo], or null. */
class PhoneContact(val id: String, val name: String, val phones: List<String>, val email: String = "", val birthday: String = "", val photo: String? = null,
    /** Finds the same contact again later, also after a sync. */
    val key: String = id)

/** The device's contacts. They stay there: only people the user chooses are added to the app. */
interface PhoneBook {
    /** The app may read all contacts now, without asking. */
    fun allowed(): Boolean
    /** Everyone with a name and a number or email, by name. Empty when it cannot be read. */
    suspend fun read(): List<PhoneContact>
    /** The picture at an address from [PhoneContact.photo], as an image file, or null. */
    suspend fun photo(address: String): ByteArray?
}

/** A birthday as contacts store it, "1996-01-31" or "--01-31", in the app's form. Empty for anything else. */
fun contactDate(s: String): String {
    val m = Regex("""(-|\d{4})-?(\d{2})-?(\d{2})(T.*)?""").matchEntire(s) ?: return ""
    val (year, month, day) = m.destructured
    return parseDate((if (year == "-") "1900" else year) + "-$month-$day")?.let { if (year == "-" && month == "02" && day == "29") "1896-02-29" else it.toString() } ?: ""
}
