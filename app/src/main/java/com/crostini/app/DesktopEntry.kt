package com.crostini.app

/**
 * Minimal parser for freedesktop .desktop files, which is all the "app
 * drawer" needs: Name, Icon, Exec. This is read from inside the chrooted
 * rootfs's /usr/share/applications (and ~/.local/share/applications),
 * exactly like ChromeOS's Crostini app list does.
 */
data class DesktopEntry(
    val name: String,
    val iconName: String?,
    val exec: String,
    val noDisplay: Boolean = false
) {
    companion object {
        fun parse(text: String): DesktopEntry? {
            var inDesktopEntrySection = false
            var name: String? = null
            var icon: String? = null
            var exec: String? = null
            var noDisplay = false

            for (rawLine in text.lineSequence()) {
                val line = rawLine.trim()
                if (line.startsWith("[")) {
                    inDesktopEntrySection = line == "[Desktop Entry]"
                    continue
                }
                if (!inDesktopEntrySection || line.isEmpty() || line.startsWith("#")) continue

                val eq = line.indexOf('=')
                if (eq <= 0) continue
                val key = line.substring(0, eq).trim()
                val value = line.substring(eq + 1).trim()
                when (key) {
                    "Name" -> if (name == null) name = value
                    "Icon" -> icon = value
                    "Exec" -> exec = value
                    "NoDisplay" -> noDisplay = value.equals("true", ignoreCase = true)
                }
            }

            val n = name ?: return null
            val e = exec ?: return null
            return DesktopEntry(n, icon, stripFieldCodes(e), noDisplay)
        }

        /** Strip %f %F %u %U etc. field codes we don't support yet. */
        private fun stripFieldCodes(exec: String): String =
            exec.replace(Regex("%[fFuUdDnNickvm]"), "").trim()
    }
}
