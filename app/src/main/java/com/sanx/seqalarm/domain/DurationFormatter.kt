package com.sanx.seqalarm.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DurationFormatter {

    fun formatMinutes(minutes: Int): String {
        val safeMinutes = minutes.coerceAtLeast(1)
        val hours = safeMinutes / 60
        val mins = safeMinutes % 60
        return when {
            hours == 0 -> "$mins 分钟"
            mins == 0 -> "$hours 小时"
            mins == 30 -> "$hours.5 小时"
            else -> "$hours 小时 $mins 分"
        }
    }

    fun formatShortChip(minutes: Int): String {
        val safeMinutes = minutes.coerceAtLeast(1)
        val hours = safeMinutes / 60
        val mins = safeMinutes % 60
        return when {
            hours == 0 -> "${mins}m"
            mins == 0 -> "${hours}h"
            mins == 30 -> "${hours}.5h"
            else -> "${hours}h${mins}m"
        }
    }

    fun formatCountdown(remainingMs: Long): String {
        val totalSeconds = ((remainingMs.coerceAtLeast(0L)) + 999L) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatClockTime(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMs))
    }
}
