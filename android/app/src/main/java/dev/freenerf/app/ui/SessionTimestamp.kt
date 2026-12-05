package dev.freenerf.app.ui

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal fun formatSessionTimestamp(raw: String): String {
    val date = parseSessionTimestamp(raw)
    if (date == null) return raw.take(10).ifBlank { "No activity yet" }
    return SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault()).format(date)
}

private fun parseSessionTimestamp(raw: String): Date? {
    val value = raw.trim()
    if (value.isBlank()) return null

    val iso = Regex(
        """^(\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2})(?:\.(\d+))?(Z|[+-]\d{2}:?\d{2})?$""",
    ).matchEntire(value)
    if (iso != null) {
        val fraction = iso.groupValues[2].take(3).padEnd(3, '0')
        var zone = iso.groupValues[3].ifBlank { "Z" }
        if (zone.length == 5 && zone[0] != 'Z') {
            zone = "${zone.substring(0, 3)}:${zone.substring(3)}"
        }
        return parseStrict("${iso.groupValues[1]}.$fraction$zone", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX")
    }

    return parseStrict(value, "yyyy-MM-dd HH:mm:ss")
}

private fun parseStrict(value: String, pattern: String): Date? {
    val parser = SimpleDateFormat(pattern, Locale.US).apply {
        isLenient = false
        timeZone = TimeZone.getTimeZone("UTC")
    }
    val position = ParsePosition(0)
    val parsed = parser.parse(value, position)
    return parsed?.takeIf { position.index == value.length }
}
