package io.github.vedarathna.sociallink.desktop

import java.io.File

enum class Os { WINDOWS, MAC, LINUX;
    companion object {
        val current: Os = System.getProperty("os.name").lowercase().let { if ("win" in it && "darwin" !in it) WINDOWS else if ("mac" in it || "darwin" in it) MAC else LINUX }
    }
}

/** Where the app keeps its files on this computer. */
object AppDirs {
    /** The folder for all data. SOCIALLINK_DATA_DIR replaces it, for tests of the installed program. */
    val data: File by lazy { folder(Os.current, System.getenv(), System.getProperty("user.home"), Edition.current).apply { mkdirs() } }

    internal fun folder(os: Os, env: Map<String, String>, home: String, edition: Edition = Edition(false)): File {
        env["SOCIALLINK_DATA_DIR"]?.ifBlank { null }?.let { return File(it) }
        return when (os) {
            Os.WINDOWS -> File(env["LOCALAPPDATA"]?.ifBlank { null } ?: "$home/AppData/Local", edition.name + "/data")
            Os.MAC -> File(home, "Library/Application Support/" + edition.name)
            Os.LINUX -> File(env["XDG_DATA_HOME"]?.ifBlank { null } ?: "$home/.local/share", edition.unix)
        }
    }
}
