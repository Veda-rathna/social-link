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

    /** A token for the files shared with Lifora, without showing anything. Throws [NetError.signIn] when the person has to agree first. */
    suspend fun fileToken(email: String): String = throw NetError(NetError.NOT_SET_UP, "This is not ready on this $deviceWord yet.")
    /**
     * Shows Google's page for the files this app makes itself or the person picks. With [files] the person picks these there.
     * Returns the ids that were picked. Throws like [connect].
     */
    suspend fun allowFiles(email: String, files: List<String> = emptyList()): List<String> = throw NetError(NetError.NOT_SET_UP, "This is not ready on this $deviceWord yet.")

    companion object {
        /** Files this app made, or that the person picked for it. None of their other files. */
        const val FILES = "https://www.googleapis.com/auth/drive.file"

        /** Only the app's own hidden folder, none of the person's files. */
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    }
}
