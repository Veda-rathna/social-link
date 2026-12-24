@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.vedarathna.sociallink.ios

import kotlin.coroutines.resume
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.autoreleasepool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Contacts.*
import platform.ContactsUI.CNContactPickerDelegateProtocol
import platform.ContactsUI.CNContactPickerViewController
import platform.Foundation.NSDateComponents
import platform.darwin.NSObject

/**
 * Someone in the phone's own contacts. [birthday] is "yyyy-MM-dd", with 1900 (1896 for 29 February) for an unknown year, or empty.
 * [photo] changes when the picture changes, and is empty without one. [id] stays the same on this phone, but a sync or
 * linking two cards can replace it, so keep the name and numbers to find the person again.
 */
class DeviceContact(val id: String, val name: String, val phones: List<String>, val email: String, val birthday: String, val photo: String)

enum class Access { NotAsked, Allowed, Denied }

/** A contact chosen in the system picker, perhaps without a number or email. [photo] is null when they have no picture. */
class PickedContact(val person: DeviceContact, val photo: ByteArray?)

/** The phone's contacts. They are only read. */
object DeviceContacts {
    private val store = CNContactStore()

    /** With limited access (iOS 18) the chosen contacts can be read, so that counts as allowed. After Denied only Settings can change it. */
    fun status(): Access = when (CNContactStore.authorizationStatusForEntityType(CNEntityType.CNEntityTypeContacts)) {
        CNAuthorizationStatusNotDetermined -> Access.NotAsked
        CNAuthorizationStatusDenied, CNAuthorizationStatusRestricted -> Access.Denied
        else -> Access.Allowed
    }

    /** Needs NSContactsUsageDescription. */
    suspend fun ask(): Boolean = suspendCancellableCoroutine { c ->
        store.requestAccessForEntityType(CNEntityType.CNEntityTypeContacts) { _, _ -> if (c.isActive) c.resume(status() == Access.Allowed) }
    }

    /** Everyone with a name and a number or email, by name. Empty when they cannot be read. */
    suspend fun read(): List<DeviceContact> = withContext(Dispatchers.IO) {
        if (status() != Access.Allowed) return@withContext emptyList()
        val keys = listOf(
            CNContactIdentifierKey, CNContactPhoneNumbersKey, CNContactEmailAddressesKey, CNContactBirthdayKey, CNContactOrganizationNameKey,
            CNContactThumbnailImageDataKey, CNContactFormatter.descriptorForRequiredKeysForStyle(CNContactFormatterStyle.CNContactFormatterStyleFullName),
        )
        val request = CNContactFetchRequest(keysToFetch = keys)
        request.sortOrder = CNContactSortOrder.CNContactSortOrderGivenName
        val list = ArrayList<DeviceContact>()
        val ok = store.enumerateContactsWithFetchRequest(request, error = null) { contact, _ ->
            if (contact != null) autoreleasepool { person(contact).takeIf { it.name.isNotEmpty() && (it.phones.isNotEmpty() || it.email.isNotEmpty()) }?.let(list::add) }
        }
        if (ok) list else emptyList()
    }

    private fun person(c: CNContact): DeviceContact {
        val name = (CNContactFormatter.stringFromContact(c, CNContactFormatterStyle.CNContactFormatterStyleFullName) ?: c.organizationName).trim()
        val phones = c.phoneNumbers.mapNotNull { ((it as CNLabeledValue).value as? CNPhoneNumber)?.stringValue?.trim()?.ifEmpty { null } }.distinct()
        val email = c.emailAddresses.firstNotNullOfOrNull { (((it as CNLabeledValue).value as Any?) as? String)?.trim()?.ifEmpty { null } }.orEmpty()
        val photo = c.thumbnailImageData?.toByteArray()?.let { it.size.toString(36) + "." + it.contentHashCode().toString(36) }.orEmpty()
        return DeviceContact(c.identifier, name, phones, email, c.birthday?.let(::birthdayText).orEmpty(), photo)
    }

    private fun birthdayText(d: NSDateComponents): String {
        // A part that is not set is a huge number.
        val month = d.month.toInt().takeIf { it in 1..12 } ?: return ""
        val known = d.year in 1L..9999L
        val year = if (known) d.year.toInt() else 1900
        val leap = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)
        val days = when (month) { 2 -> if (leap || !known) 29 else 28; 4, 6, 9, 11 -> 30; else -> 31 }
        val day = d.day.toInt().takeIf { it in 1..days } ?: return ""
        return date(if (!known && month == 2 && day == 29) 1896 else year, month, day)
    }

    /** The small picture of one contact, or null. */
    suspend fun thumbnail(id: String): ByteArray? = withContext(Dispatchers.IO) {
        if (status() != Access.Allowed) null
        else store.unifiedContactWithIdentifier(id, keysToFetch = listOf(CNContactThumbnailImageDataKey), error = null)?.thumbnailImageData?.toByteArray()
    }

    /** The system's own list of contacts, which needs no permission. Null when the user closes it. */
    suspend fun pick(): PickedContact? = present<PickedContact?>(null) { finish ->
        val picker = CNContactPickerViewController()
        val delegate = PickerDelegate(finish)
        picker.delegate = delegate
        Shown(picker, delegate)
    }

    private class PickerDelegate(val finish: (PickedContact?) -> Unit) : NSObject(), CNContactPickerDelegateProtocol {
        override fun contactPicker(picker: CNContactPickerViewController, didSelectContact: CNContact) {
            val c = didSelectContact
            val data = c.takeIf { it.isKeyAvailable(CNContactImageDataKey) }?.imageData
                ?: c.takeIf { it.isKeyAvailable(CNContactThumbnailImageDataKey) }?.thumbnailImageData
            finish(PickedContact(person(c), data?.toByteArray()))
        }

        override fun contactPickerDidCancel(picker: CNContactPickerViewController) = finish(null)
    }
}
