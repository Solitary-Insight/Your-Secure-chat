package com.example.prod.Utils

import android.os.Build
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object App {
    /**
     * Format epoch millis to a human readable string.
     * pattern default = "hh:mm a" (e.g. 10:24 PM)
     * zoneIdString default = null -> system default timezone
     */
    @JvmStatic
    fun formatTimestamp(millis: Long, pattern: String = "hh:mm a", zoneIdString: String? = null): String {
        val tz = if (zoneIdString.isNullOrBlank()) TimeZone.getDefault() else TimeZone.getTimeZone(zoneIdString)

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val zone = if (zoneIdString.isNullOrBlank()) ZoneId.systemDefault() else ZoneId.of(zoneIdString)
            val formatter = DateTimeFormatter.ofPattern(pattern, Locale.getDefault())
            Instant.ofEpochMilli(millis).atZone(zone).format(formatter)
        } else {
            val sdf = SimpleDateFormat(pattern, Locale.getDefault())
            sdf.timeZone = tz
            sdf.format(Date(millis))
        }
    }
}
