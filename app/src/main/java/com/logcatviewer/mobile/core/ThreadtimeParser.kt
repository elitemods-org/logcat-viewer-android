package com.logcatviewer.mobile.core

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Incremental parser for `logcat -v threadtime[,year]` lines.
 *
 * The reader feeds complete lines; continuation lines are appended to the
 * previous entry instead of creating a new one.
 */
class ThreadtimeParser(
    val hasYear: Boolean = true,
    yearHint: Int = LocalDate.now().year,
) {
    data class Result(val newEntry: LogEntry?, val modified: LogEntry?)

    private var year: Int = yearHint
    private var lastTs: ZonedDateTime? = null
    private var last: LogEntry? = null

    private val regex = if (hasYear) YEAR_REGEX else PLAIN_REGEX

    fun feedLine(raw: String): Result {
        val line = raw.trimEnd('\r')
        if (line.isEmpty()) return Result(null, null)
        if (line.startsWith("---------")) {
            // Buffer divider: do not attach the next buffer's first line to the
            // previous entry.
            last = null
            return Result(null, null)
        }

        val match = regex.matchEntire(line)
        if (match != null) {
            val entry = buildEntry(match)
            last = entry
            return Result(entry, null)
        }

        val previous = last ?: return Result(null, null)
        previous.appendLine(line)
        return Result(null, previous)
    }

    fun reset() {
        last = null
        lastTs = null
    }

    private fun buildEntry(match: MatchResult): LogEntry {
        val g = match.groupValues
        return if (hasYear) {
            val y = g[1].toInt()
            val month = g[2].toInt()
            val day = g[3].toInt()
            val hour = g[4].toInt()
            val minute = g[5].toInt()
            val second = g[6].toInt()
            val milli = g[7].toInt()
            val ts = ZonedDateTime.of(
                y, month, day, hour, minute, second, milli * 1_000_000,
                ZoneId.systemDefault(),
            )
            year = y
            lastTs = ts
            LogEntry(
                ts = ts.toInstant().toEpochMilli(),
                pid = g[8].toInt(),
                tid = g[9].toInt(),
                level = g[10].first(),
                tag = g[11].trim(),
                initialMessage = g[12],
            )
        } else {
            val month = g[1].toInt()
            val day = g[2].toInt()
            val hour = g[3].toInt()
            val minute = g[4].toInt()
            val second = g[5].toInt()
            val milli = g[6].toInt()
            LogEntry(
                ts = inferTimestamp(month, day, hour, minute, second, milli),
                pid = g[7].toInt(),
                tid = g[8].toInt(),
                level = g[9].first(),
                tag = g[10].trim(),
                initialMessage = g[11],
            )
        }
    }

    private fun inferTimestamp(
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int,
        milli: Int,
    ): Long {
        val now = ZonedDateTime.now()
        var ts = try {
            ZonedDateTime.of(
                year, month, day, hour, minute, second, milli * 1_000_000,
                ZoneId.systemDefault(),
            )
        } catch (_: Exception) {
            now
        }
        // A log that appears to be in the future is probably from last year.
        if (ts.isAfter(now.plusDays(1))) {
            ts = try {
                ts.withYear(year - 1)
            } catch (_: Exception) {
                ts
            }
        }
        // Handle a logcat buffer that rolls over into a new year.
        val previous = lastTs
        if (previous != null && ts.isBefore(previous.minusDays(180))) {
            ts = try {
                ts.plusYears(1)
            } catch (_: Exception) {
                ts
            }
        }
        year = ts.year
        lastTs = ts
        return ts.toInstant().toEpochMilli()
    }

    companion object {
        private val YEAR_REGEX = Regex(
            """^(\d{4})-(\d{2})-(\d{2})\s+""" +
                """(\d{2}):(\d{2}):(\d{2})\.(\d{3})\s+""" +
                """(\d+)\s+(\d+)\s+([VDIWEFAS])\s+(.*?):\s(.*)$""",
        )

        private val PLAIN_REGEX = Regex(
            """^(\d{2})-(\d{2})\s+""" +
                """(\d{2}):(\d{2}):(\d{2})\.(\d{3})\s+""" +
                """(\d+)\s+(\d+)\s+([VDIWEFAS])\s+(.*?):\s(.*)$""",
        )
    }
}
