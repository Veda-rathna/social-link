package io.github.vedarathna.sociallink.data

/** What people call the device this runs on: "phone" or "computer". Used in the messages of [NetError] and where a text has no other wording. */
var deviceWord: String = "phone"

/** Something on the internet did not work. [message] is written for the person using the app. */
class NetError(val status: Int, message: String) : Exception(message) {
    /** It may work when tried again later. */
    val later get() = status == OFFLINE || status == 429 || status >= 500 && status != NOT_SET_UP
    companion object {
        const val OFFLINE = 0
        const val SIGN_IN = 401
        const val CANCELLED = 499
        const val NOT_SET_UP = 501
        fun offline() = NetError(OFFLINE, "There is no connection to Google.")
        fun signIn() = NetError(SIGN_IN, "Google asks you to sign in again.")
    }
}
