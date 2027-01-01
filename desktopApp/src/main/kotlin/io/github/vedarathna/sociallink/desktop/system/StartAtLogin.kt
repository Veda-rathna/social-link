package io.github.vedarathna.sociallink.desktop.system

import io.github.vedarathna.sociallink.desktop.Edition
import io.github.vedarathna.sociallink.desktop.Os
import java.io.File

/** Starts the program without its window when the user signs in to the computer. Only for an installed program. */
class StartAtLogin(
    private val os: Os = Os.current, private val program: String? = Installed.program,
    private val home: String = System.getProperty("user.home"), private val env: Map<String, String> = System.getenv(),
    registry: Registry? = null,
) {
    private val registry by lazy { registry ?: WindowsRegistry }
    val available get() = program != null

    private val file get() = when (os) {
        Os.MAC -> File(home, "Library/LaunchAgents/$LABEL.plist")
        else -> File(env["XDG_CONFIG_HOME"]?.ifBlank { null } ?: "$home/.config", "autostart/${Edition.current.unix}.desktop")
    }

    /** Also false when the user turned it off in the settings of the system. */
    fun get(): Boolean = program != null && runCatching {
        when (os) {
            // Task Manager keeps its own switch: an odd first byte means off.
            Os.WINDOWS -> registry.get(RUN, NAME) != null && ((registry.get(APPROVED, NAME) as? ByteArray)?.firstOrNull()?.toInt() ?: 0) and 1 == 0
            Os.MAC -> file.isFile
            Os.LINUX -> file.isFile && file.readLines().none { it.trim() in setOf("Hidden=true", "X-GNOME-Autostart-enabled=false") }
        }
    }.getOrDefault(false)

    /** Returns false when it did not work. Also right for writing the place of the program again after it moved. */
    fun set(on: Boolean): Boolean {
        val path = program ?: return false
        return runCatching {
            if (os == Os.WINDOWS) {
                registry.remove(APPROVED, NAME)
                if (on) registry.set(RUN, NAME, "\"$path\" $HIDDEN") else registry.remove(RUN, NAME)
            } else if (on) { file.parentFile.mkdirs(); file.writeText(if (os == Os.MAC) plist(path) else desktopFile(path)) }
            else if (file.exists()) check(file.delete())
        }.isSuccess
    }

    internal companion object {
        val NAME = Edition.current.name
        val LABEL = Edition.current.id
        const val RUN = "Software\\Microsoft\\Windows\\CurrentVersion\\Run"
        const val APPROVED = "Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\StartupApproved\\Run"

        fun desktopFile(path: String): String {
            // Escaped twice, first as an argument in quotes and then as a text in the file, as the standard asks.
            val quoted = path.replace(Regex("[\"`$\\\\]")) { "\\" + it.value }.replace("\\", "\\\\").replace("%", "%%")
            return "[Desktop Entry]\nType=Application\nName=$NAME\nExec=\"$quoted\" $HIDDEN\nTerminal=false\nX-GNOME-Autostart-enabled=true\n"
        }

        fun plist(path: String) = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
            <plist version="1.0">
            <dict>
                <key>Label</key><string>$LABEL</string>
                <key>AssociatedBundleIdentifiers</key><string>$LABEL</string>
                <key>ProgramArguments</key><array><string>${xml(path)}</string><string>$HIDDEN</string></array>
                <key>RunAtLoad</key><true/>
                <key>LimitLoadToSessionType</key><string>Aqua</string>
            </dict>
            </plist>
        """.trimIndent() + "\n"
    }
}
