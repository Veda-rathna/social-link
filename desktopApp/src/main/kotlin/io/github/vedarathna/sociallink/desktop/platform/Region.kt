package io.github.vedarathna.sociallink.desktop.platform

import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg
import io.github.vedarathna.sociallink.desktop.Os
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Whether the clock shows 15:00 and not 3 pm: the computer's own setting, else what is usual for [locale]. */
fun is24Hour(locale: Locale = Locale.getDefault(Locale.Category.FORMAT)): Boolean = is24Hour(locale, Os.current, ::windowsValue, ::macValue)

internal fun is24Hour(locale: Locale, os: Os, windows: (String) -> String?, mac: (String) -> String?): Boolean {
    val set = when (os) {
        Os.WINDOWS -> windows("sShortTime")?.let(::hours) ?: windows("sTimeFormat")?.let(::hours) ?: when (windows("iTime")?.trim()) { "1" -> true; "0" -> false; else -> null }
        Os.MAC -> if (mac("AppleICUForce24HourTime")?.trim() == "1") true else if (mac("AppleICUForce12HourTime")?.trim() == "1") false else null
        Os.LINUX -> null
    }
    return set ?: hours(DateTimeFormatterBuilder.getLocalizedDateTimePattern(null, FormatStyle.SHORT, IsoChronology.INSTANCE, locale)) ?: true
}

/** True for a pattern such as "HH:mm", false for "h:mm a", null when it shows no hour. Quoted words do not count. */
private fun hours(pattern: String): Boolean? {
    val p = pattern.replace(Regex("'[^']*'"), "")
    return if ('H' in p || 'k' in p) true else if ('h' in p || 'K' in p) false else null
}

private fun windowsValue(name: String): String? =
    runCatching { Advapi32Util.registryGetStringValue(WinReg.HKEY_CURRENT_USER, "Control Panel\\International", name) }.getOrNull()

private fun macValue(key: String): String? = runCatching {
    val p = ProcessBuilder("/usr/bin/defaults", "read", "-g", key).redirectError(ProcessBuilder.Redirect.DISCARD).start()
    if (!p.waitFor(2, TimeUnit.SECONDS)) { p.destroy(); return null }
    if (p.exitValue() != 0) null else p.inputStream.use { it.readBytes() }.decodeToString()
}.getOrNull()

private val CODES = mapOf("IN" to "91", "US" to "1", "CA" to "1", "GB" to "44", "AE" to "971", "SG" to "65", "MY" to "60", "LK" to "94", "AU" to "61", "SA" to "966", "QA" to "974", "OM" to "968", "KW" to "965", "BH" to "973", "DE" to "49", "FR" to "33", "NZ" to "64", "BD" to "880", "NP" to "977", "PK" to "92", "ZA" to "27", "KE" to "254", "NG" to "234", "ID" to "62", "PH" to "63")

/** The phone country code to start with, or "" when unknown. */
fun guessCountryCode(locale: Locale = Locale.getDefault()): String = CODES[locale.country.uppercase(Locale.ROOT)] ?: ""
