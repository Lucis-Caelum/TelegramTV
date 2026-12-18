package dev.teletv

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

fun tvSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f ГБ", bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> String.format(Locale.US, "%.0f МБ", bytes / (1024.0 * 1024))
    else -> String.format(Locale.US, "%.0f КБ", bytes / 1024.0)
}

fun tvDuration(seconds: Int): String {
    val total = seconds.coerceAtLeast(0)
    val hours = total / 3600
    val minutes = total % 3600 / 60
    val secs = total % 60
    return if (hours > 0) String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
    else String.format(Locale.US, "%d:%02d", minutes, secs)
}

/** Время воспроизведения в миллисекундах: 1:05 или 1:02:03. */
fun tvClockMs(milliseconds: Long): String = tvDuration((milliseconds.coerceAtLeast(0L) / 1000L).toInt())

fun tvCount(value: Int): String = when {
    value >= 1_000_000 -> String.format(Locale("ru"), "%.1f млн", value / 1_000_000.0)
    value >= 10_000 -> String.format(Locale("ru"), "%.0f тыс.", value / 1000.0)
    value >= 1_000 -> String.format(Locale("ru"), "%.1f тыс.", value / 1000.0)
    else -> value.toString()
}

fun tvDayNumber(timestamp: Int): Long {
    val millis = timestamp * 1000L
    return (millis + TimeZone.getDefault().getOffset(millis)) / 86_400_000L
}

fun tvTime(timestamp: Int): String {
    if (timestamp <= 0) return ""
    return runCatching {
        SimpleDateFormat("HH:mm", Locale("ru")).format(Date(timestamp * 1000L))
    }.getOrDefault("")
}

/** Время для списка чатов: сегодня — часы и минуты, раньше — день и месяц. */
fun tvClock(timestamp: Int): String {
    if (timestamp <= 0) return ""
    val today = tvDayNumber((System.currentTimeMillis() / 1000L).toInt())
    if (tvDayNumber(timestamp) == today) return tvTime(timestamp)
    return runCatching {
        SimpleDateFormat("d MMM", Locale("ru")).format(Date(timestamp * 1000L))
    }.getOrDefault("")
}

fun tvDateTime(timestamp: Int): String {
    if (timestamp <= 0) return ""
    return runCatching {
        SimpleDateFormat("d MMM yyyy · HH:mm", Locale("ru")).format(Date(timestamp * 1000L))
    }.getOrDefault("")
}

fun tvDayLabel(timestamp: Int): String {
    val now = (System.currentTimeMillis() / 1000L).toInt()
    val day = tvDayNumber(timestamp)
    val today = tvDayNumber(now)
    if (day == today) return "Сегодня"
    if (day == today - 1) return "Вчера"
    val sameYear = runCatching {
        val format = SimpleDateFormat("yyyy", Locale.US)
        format.format(Date(timestamp * 1000L)) == format.format(Date(now * 1000L))
    }.getOrDefault(true)
    val pattern = if (sameYear) "d MMMM" else "d MMMM yyyy"
    return runCatching {
        SimpleDateFormat(pattern, Locale("ru")).format(Date(timestamp * 1000L))
    }.getOrDefault("")
}

/** Дата рождения из профиля: 0 в поле года означает, что год не указан. */
fun tvBirthdate(day: Int, month: Int, year: Int): String {
    if (day <= 0 || month <= 0) return ""
    val months = listOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря"
    )
    val name = months.getOrNull(month - 1) ?: return ""
    return if (year > 0) "$day $name $year" else "$day $name"
}
