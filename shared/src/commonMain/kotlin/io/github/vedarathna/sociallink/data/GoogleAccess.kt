package io.github.vedarathna.sociallink.data

/** Permission from Google to use Social Link's own hidden folder in the person's Drive. */
interface GoogleAccess {
    /**
     * Shows Google's own page, and returns a token when the person agreed. [email] = the account to use again, null = let the person pick one.
     * Throws [NetError]: [NetError.CANCELLED] when the person closed the page, [NetError.NOT_SET_UP] when this version of the app has no Google sign-in.
     * It runs in the app's own scope, so it may outlive the screen that started it.
     */
    suspend fun connect(email: String?): String
    /** A token for [email] without showing anything. Throws [NetError.signIn] when the person has to agree again. */
    suspend fun token(email: String): String
    /** Google refused [token], so the next one must be new. */
    suspend fun forget(token: String)
    /** The person disconnected Google Drive. Whatever is kept to get new tokens can go. */
    suspend fun disconnected() {}

    companion object {
        /** Only the app's own hidden folder, none of the person's files. */
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    }
}
