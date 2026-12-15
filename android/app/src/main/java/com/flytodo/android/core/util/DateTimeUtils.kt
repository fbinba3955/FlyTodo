package com.flytodo.android.core.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

object DateTimeUtils {
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val monthDayFormatter = DateTimeFormatter.ofPattern("MM-dd")
    private val monthDayTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")
    private val fullDateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    fun parseInstant(iso: String?): Instant? {
        if (iso.isNullOrBlank()) return null
        val trimmed = iso.trim()
        return runCatching { OffsetDateTime.parse(trimmed).toInstant() }
            .recoverCatching { Instant.parse(trimmed) }
            .recoverCatching { ZonedDateTime.parse(trimmed).toInstant() }
            .recoverCatching {
                LocalDateTime.parse(trimmed).atZone(ZoneId.systemDefault()).toInstant()
            }
            .getOrNull()
    }

    fun toIsoUtc(instant: Instant): String = instant.toString()

    fun toEpochMs(iso: String?): Long? = parseInstant(iso)?.toEpochMilli()

    fun formatRelative(iso: String?): String {
        val instant = parseInstant(iso) ?: return ""
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        val zdt = instant.atZone(zone)
        val nowZdt = now.atZone(zone)
        val diffMinutes = ChronoUnit.MINUTES.between(instant, now)

        return when {
            diffMinutes in 0..1 -> "刚刚"
            diffMinutes in 2..59 -> "${diffMinutes} 分钟前"
            zdt.toLocalDate() == nowZdt.toLocalDate() -> "今天 ${zdt.format(timeFormatter)}"
            zdt.toLocalDate() == nowZdt.toLocalDate().minusDays(1) -> "昨天 ${zdt.format(timeFormatter)}"
            zdt.year == nowZdt.year -> zdt.format(monthDayTimeFormatter)
            else -> zdt.format(fullDateTimeFormatter)
        }
    }

    fun formatDueDisplay(iso: String?): String {
        val instant = parseInstant(iso) ?: return ""
        val zone = ZoneId.systemDefault()
        val zdt = instant.atZone(zone)
        val today = LocalDate.now(zone)
        val targetDate = zdt.toLocalDate()
        val timePart = zdt.format(timeFormatter)
        return when (targetDate) {
            today -> "今天 $timePart"
            today.plusDays(1) -> "明天 $timePart"
            today.minusDays(1) -> "昨天 $timePart"
            else -> if (targetDate.year == today.year) {
                zdt.format(monthDayTimeFormatter)
            } else {
                zdt.format(fullDateTimeFormatter)
            }
        }
    }

    fun formatShortDate(iso: String?): String {
        val instant = parseInstant(iso) ?: return ""
        val zdt = instant.atZone(ZoneId.systemDefault())
        return zdt.format(monthDayFormatter)
    }

    fun isOverdue(iso: String?, isDone: Boolean): Boolean {
        if (isDone) return false
        val instant = parseInstant(iso) ?: return false
        return instant.isBefore(Instant.now())
    }

    fun todayAt(hour: Int, minute: Int): Instant {
        val zone = ZoneId.systemDefault()
        return LocalDate.now(zone).atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant()
    }

    fun tomorrowAt(hour: Int, minute: Int): Instant {
        val zone = ZoneId.systemDefault()
        return LocalDate.now(zone).plusDays(1).atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant()
    }

    fun formatDurationMs(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return "%02d:%02d".format(minutes, seconds)
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "%.1f KB".format(bytes / 1024.0)
            else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
        }
    }
}
