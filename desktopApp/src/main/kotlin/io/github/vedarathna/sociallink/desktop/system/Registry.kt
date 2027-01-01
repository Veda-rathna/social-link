package io.github.vedarathna.sociallink.desktop.system

import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg.HKEY_CURRENT_USER
import io.github.vedarathna.sociallink.desktop.Edition

/** The current user's part of the Windows registry. */
interface Registry {
    /** Text or bytes, or null when it is not there. */
    fun get(path: String, name: String): Any?
    fun set(path: String, name: String, value: String)
    fun remove(path: String, name: String)
    /** Removes a key with everything in it. */
    fun removeAll(path: String)
}

internal object WindowsRegistry : Registry {
    override fun get(path: String, name: String): Any? =
        if (Advapi32Util.registryValueExists(HKEY_CURRENT_USER, path, name)) Advapi32Util.registryGetValue(HKEY_CURRENT_USER, path, name) else null

    override fun set(path: String, name: String, value: String) {
        Advapi32Util.registryCreateKey(HKEY_CURRENT_USER, path)
        Advapi32Util.registrySetStringValue(HKEY_CURRENT_USER, path, name, value)
    }

    override fun remove(path: String, name: String) {
        if (Advapi32Util.registryValueExists(HKEY_CURRENT_USER, path, name)) Advapi32Util.registryDeleteValue(HKEY_CURRENT_USER, path, name)
    }

    override fun removeAll(path: String) {
        if (!Advapi32Util.registryKeyExists(HKEY_CURRENT_USER, path)) return
        Advapi32Util.registryGetKeys(HKEY_CURRENT_USER, path).forEach { removeAll("$path\\$it") }
        Advapi32Util.registryDeleteKey(HKEY_CURRENT_USER, path)
    }
}

/** Tells Windows about the notifications and links of the installed program, for this user only. */
class WindowsSetup(private val registry: Registry = WindowsRegistry) {
    /** Writes only what is missing or different, so it can run at every start. [icon] is a PNG file. */
    fun register(program: String, icon: String?) {
        put(APP, "DisplayName", Edition.current.name)
        if (icon != null) put(APP, "IconUri", icon)
        put(LINKS, "", "URL:" + Edition.current.name)
        put(LINKS, "URL Protocol", "")
        put("$LINKS\\shell\\open\\command", "", "\"$program\" \"%1\"")
    }

    /** For an uninstaller. */
    fun unregister() { registry.removeAll(APP); registry.removeAll(LINKS) }

    private fun put(path: String, name: String, value: String) { if (registry.get(path, name) != value) registry.set(path, name, value) }

    companion object {
        /** The name under which Windows knows the program. */
        val APP_ID = Edition.current.id
        internal val APP = "Software\\Classes\\AppUserModelId\\$APP_ID"
        internal val LINKS = "Software\\Classes\\$SCHEME"
    }
}
