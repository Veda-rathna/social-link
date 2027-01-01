package io.github.vedarathna.sociallink.platform

internal actual fun onCrash(save: (Throwable) -> Unit) {
    val usual = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, e -> save(e); usual?.uncaughtException(thread, e) }
}
