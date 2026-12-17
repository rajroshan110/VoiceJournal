package dev.voicejournal.util

import android.content.Context
import android.text.format.DateFormat
import dev.voicejournal.domain.model.TimeFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TimeFormatter {

    fun formatTime(timestamp: Long, timeFormat: TimeFormat, context: Context): String {
        val date = Date(timestamp)
        return when (timeFormat) {
            TimeFormat.SYSTEM_DEFAULT -> DateFormat.getTimeFormat(context).format(date)
            TimeFormat.TWELVE_HOUR -> SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
            TimeFormat.TWENTY_FOUR_HOUR -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
        }
    }

    fun formatDateWithTime(timestamp: Long, timeFormat: TimeFormat, context: Context): String {
        val date = Date(timestamp)
        val mediumDate = DateFormat.getMediumDateFormat(context).format(date)
        val timeStr = formatTime(timestamp, timeFormat, context)
        return "$mediumDate · $timeStr"
    }

    fun formatHeaderDate(timestamp: Long): String {
        val date = Date(timestamp)
        return SimpleDateFormat("EEE, MMM dd", Locale.getDefault()).format(date)
    }

    fun formatHeaderDateTime(timestamp: Long, timeFormat: TimeFormat, context: Context): String {
        val date = Date(timestamp)
        val dateStr = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(date)
        val timeStr = formatTime(timestamp, timeFormat, context)
        return "$dateStr · $timeStr"
    }

    fun formatCompactRelativeAge(timestamp: Long, nowMs: Long = System.currentTimeMillis()): String {
        val diffMs = (nowMs - timestamp).coerceAtLeast(0L)
        val minutes = diffMs / 60_000L
        if (minutes < 1L) return "now"
        if (minutes < 60L) return "${minutes}m"
        val hours = minutes / 60L
        if (hours < 24L) return "${hours}h"
        val days = hours / 24L
        if (days < 7L) return "${days}d"
        if (days < 30L) return "${days / 7L}w"
        if (days < 365L) return "${days / 30L}mo"
        return "${days / 365L}yr"
    }
}
