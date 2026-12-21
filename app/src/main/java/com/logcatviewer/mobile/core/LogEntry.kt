package com.logcatviewer.mobile.core

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

const val LEVEL_ORDER = "VDIWEFA"

val LEVEL_NAMES: Map<Char, String> = mapOf(
    'V' to "Verbose",
    'D' to "Debug",
    'I' to "Info",
    'W' to "Warning",
    'E' to "Error",
    'F' to "Fatal",
    'A' to "Assert",
)

private val TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
private val FULL_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")
private val DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd")
private val CLOCK_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss")

/**
 * One logcat record. Continuation lines (stack traces, tombstones) are kept
 * inside [message] and are exposed through [lines].
 */
class LogEntry(
    val ts: Long,
    val pid: Int,
    val tid: Int,
    val level: Char,
    val tag: String,
    initialMessage: String,
    var buffer: String = "main",
) {
    var seq: Long = 0
    var crashId: Int? = null
    var crashStart: Boolean = false
    var crashPid: Int? = null

    var message: String = initialMessage
        set(value) {
            field = value
            cachedLines = null
            cachedSearch = null
        }

    private var cachedLines: List<String>? = null
    private var cachedSearch: String? = null

    val zoned: ZonedDateTime
        get() = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault())

    val timeShort: String
        get() = TIME_FORMATTER.format(zoned)

    val timeFull: String
        get() = FULL_FORMATTER.format(zoned)

    val dateStr: String
        get() = DATE_FORMATTER.format(zoned)

    val clock: String
        get() = CLOCK_FORMATTER.format(zoned)

    val lines: List<String>
        get() = cachedLines ?: message.split('\n').also { cachedLines = it }

    val lineCount: Int
        get() = lines.size

    fun appendLine(line: String) {
        message = if (message.isEmpty()) line else "$message\n$line"
    }

    val searchText: String
        get() = cachedSearch ?: ("$tag\n$message").lowercase().also { cachedSearch = it }

    override fun toString(): String =
        "LogEntry(seq=$seq, pid=$pid, tid=$tid, level=$level, tag=$tag)"
}

fun formatEntry(entry: LogEntry, fullDate: Boolean = false): String {
    val stamp = if (fullDate) entry.timeFull else entry.timeShort
    return String.format(
        Locale.US,
        "%s  %6d  %6d  %c %s: %s",
        stamp,
        entry.pid,
        entry.tid,
        entry.level,
        entry.tag,
        entry.message,
    )
}

fun formatEntryHeader(entry: LogEntry, lineIndex: Int, fullDate: Boolean = false): String {
    if (lineIndex > 0) return entry.lines[lineIndex]
    val stamp = if (fullDate) entry.timeFull else entry.timeShort
    return String.format(
        Locale.US,
        "%s  %6d  %6d  %c %s: %s",
        stamp,
        entry.pid,
        entry.tid,
        entry.level,
        entry.tag,
        entry.lines.firstOrNull().orEmpty(),
    )
}
