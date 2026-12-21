package com.logcatviewer.mobile.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val CRASH_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss")
private val CRASH_DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("MM-dd HH:mm")

data class CrashSummary(
    val id: Int,
    val kind: String,
    val pid: Int?,
    val packageName: String,
    val title: String,
    val time: Long?,
    val lineCount: Int,
    val seqStart: Long,
    val seqEnd: Long,
) {
    val summary: String get() = title.ifEmpty { kind }

    fun timeText(): String {
        if (time == null) return "--:--:--"
        val zoned = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
        val now = java.time.LocalDate.now()
        return if (zoned.toLocalDate() == now) {
            CRASH_TIME_FORMAT.format(zoned)
        } else {
            CRASH_DATE_TIME_FORMAT.format(zoned)
        }
    }
}

data class CrashSnapshot(
    val id: Int,
    val kind: String,
    val pid: Int?,
    val packageName: String,
    val title: String,
    val time: Long?,
    val entries: List<LogEntry>,
    val lineCount: Int,
    val seqStart: Long,
    val seqEnd: Long,
) {
    val summary: String get() = title.ifEmpty { kind }

    fun summaryInfo(): CrashSummary = CrashSummary(
        id = id,
        kind = kind,
        pid = pid,
        packageName = packageName,
        title = title,
        time = time,
        lineCount = lineCount,
        seqStart = seqStart,
        seqEnd = seqEnd,
    )
}

class CrashBlock(
    val id: Int,
    val kind: String,
    val pid: Int?,
    val time: Long?,
) {
    var packageName: String = ""
    var title: String = ""
    val entries: MutableList<LogEntry> = mutableListOf()
    var lineCount: Int = 0
    var seqStart: Long = 0
    var seqEnd: Long = 0
    var lastTs: Long? = time
    var closed: Boolean = false

    fun toSnapshot(): CrashSnapshot = CrashSnapshot(
        id = id,
        kind = kind,
        pid = pid,
        packageName = packageName,
        title = title,
        time = time,
        entries = entries.toList(),
        lineCount = lineCount,
        seqStart = seqStart,
        seqEnd = seqEnd,
    )

    fun summaryInfo(): CrashSummary = CrashSummary(
        id = id,
        kind = kind,
        pid = pid,
        packageName = packageName,
        title = title,
        time = time,
        lineCount = lineCount,
        seqStart = seqStart,
        seqEnd = seqEnd,
    )
}

class CrashDetector {
    val blocks: MutableList<CrashBlock> = mutableListOf()
    var active: CrashBlock? = null
        private set
    private var nextId = 1
    private var pidNames: Map<Int, String> = emptyMap()

    fun setPidNames(mapping: Map<Int, String>) {
        pidNames = mapping
    }

    fun reset() {
        blocks.clear()
        active = null
        nextId = 1
    }

    fun get(blockId: Int): CrashBlock? = blocks.firstOrNull { it.id == blockId }

    fun recent(count: Int = 50): List<CrashBlock> =
        if (blocks.size <= count) blocks.toList() else blocks.takeLast(count)

    fun feed(entry: LogEntry): CrashBlock? {
        val kind = detect(entry)
        if (kind != null) {
            closeActive()
            val block = CrashBlock(
                id = nextId++,
                kind = kind,
                pid = entry.pid,
                time = entry.ts,
            )
            block.seqStart = entry.seq
            block.seqEnd = entry.seq
            blocks.add(block)
            if (blocks.size > MAX_BLOCKS) blocks.removeAt(0)
            active = block
            attach(block, entry, start = true)
            return block
        }

        val block = active ?: return null
        if (gap(block, entry) > 2.5) {
            closeActive()
            return null
        }
        if (block.entries.size >= (CAPS[block.kind] ?: 800)) {
            closeActive()
            return null
        }
        if (continues(block, entry)) {
            attach(block, entry, start = false)
            return block
        }
        return null
    }

    private fun detect(entry: LogEntry): String? {
        val message = entry.message
        val tag = entry.tag
        if (tag == "AndroidRuntime" && message.contains("FATAL EXCEPTION")) {
            return "Java"
        }
        if (tag == "CRASH" && message.contains("signal ") && message.contains("SIG")) {
            return "Native"
        }
        if (message.contains("Fatal signal") && message.contains("SIG")) {
            val current = active
            if (
                current != null &&
                current.kind == "Native" &&
                current.pid == entry.pid &&
                gap(current, entry) <= 2.5
            ) {
                return null
            }
            return "Native"
        }
        if (tag == "ActivityManager" && message.trimStart().startsWith("ANR in ")) {
            return "ANR"
        }
        if (
            (tag == "DEBUG" || tag == "libc") &&
            message.trimStart().startsWith("*** *** ***")
        ) {
            val current = active
            if (
                current != null &&
                current.kind == "Native" &&
                gap(current, entry) <= 2.5
            ) {
                return null
            }
            return "Native"
        }
        return null
    }

    private fun gap(block: CrashBlock, entry: LogEntry): Double {
        val last = block.lastTs ?: return 0.0
        return maxOf(0.0, (entry.ts - last) / 1000.0)
    }

    private fun continues(block: CrashBlock, entry: LogEntry): Boolean = when (block.kind) {
        "Java" -> entry.pid == block.pid && entry.tag in JAVA_TAGS
        "Native" -> entry.tag in NATIVE_DUMP_TAGS ||
            (entry.pid == block.pid && entry.tag in NATIVE_TAGS)
        "ANR" -> entry.pid == block.pid && entry.tag == ANR_TAG
        else -> false
    }

    private fun attach(block: CrashBlock, entry: LogEntry, start: Boolean) {
        entry.crashId = block.id
        entry.crashStart = start
        entry.crashPid = block.pid
        block.entries.add(entry)
        block.lineCount += entry.lineCount
        block.seqEnd = entry.seq
        block.lastTs = entry.ts
        if (start) block.seqStart = entry.seq
        if (block.packageName.isEmpty()) {
            extractPackage(entry)?.let { block.packageName = it }
        }
        val title = extractTitle(entry, block.kind)
        if (title.isNotEmpty() &&
            (block.title.isEmpty() || block.title in DEFAULT_TITLES)
        ) {
            block.title = title
        }
    }

    private fun closeActive() {
        active?.let {
            it.closed = true
            active = null
        }
    }

    private fun extractPackage(entry: LogEntry): String? {
        for (pattern in PACKAGE_PATTERNS) {
            val match = pattern.find(entry.message)
            if (match != null) return match.groupValues[1].trim()
        }
        val name = pidNames[entry.pid].orEmpty()
        if (name.isNotEmpty()) return name.substringBefore(':')
        return null
    }

    private fun extractTitle(entry: LogEntry, kind: String): String {
        val lines = entry.message.lines()
        if (kind == "Java") {
            for (line in lines) {
                val stripped = line.trim()
                if (stripped.startsWith("FATAL EXCEPTION")) continue
                if (EXCEPTION_RE.matches(stripped)) return short(stripped)
            }
            for (line in lines) {
                val stripped = line.trim()
                if (stripped.startsWith("FATAL EXCEPTION") || stripped.startsWith("at ")) {
                    continue
                }
                if (stripped.contains("Exception") || stripped.contains("Error")) {
                    return short(stripped)
                }
            }
            return "FATAL EXCEPTION"
        }
        if (kind == "Native") {
            for (line in lines) {
                if (line.contains("Fatal signal")) return short(line.trim())
            }
            for (line in lines) {
                if (Regex("""\bsignal\s+\d+\s+\(SIG""", RegexOption.IGNORE_CASE)
                        .containsMatchIn(line)
                ) {
                    return short(line.trim())
                }
            }
            for (line in lines) {
                if (line.contains("Abort message:")) return short(line.trim())
            }
            return "Native crash"
        }
        for (line in lines) {
            if (line.trimStart().startsWith("ANR in ")) return short(line.trim())
        }
        return "ANR"
    }

    private fun short(text: String, limit: Int = 180): String {
        val clean = text.replace(Regex("""\s+"""), " ").trim()
        return if (clean.length <= limit) clean else clean.take(limit - 1).trimEnd() + "…"
    }

    companion object {
        private const val MAX_BLOCKS = 100
        private const val ANR_TAG = "ActivityManager"
        private val DEFAULT_TITLES = setOf("FATAL EXCEPTION", "Native crash", "ANR")
        private val JAVA_TAGS = setOf(
            "AndroidRuntime", "System.err", "DEBUG", "libc", "tombstoned",
        )
        private val NATIVE_TAGS = setOf(
            "CRASH", "DEBUG", "libc", "tombstoned", "debuggerd", "DEBUGGERD",
            "crash_dump32", "crash_dump64",
        )
        private val NATIVE_DUMP_TAGS = setOf(
            "DEBUG", "tombstoned", "debuggerd", "DEBUGGERD",
            "crash_dump32", "crash_dump64",
        )
        private val CAPS = mapOf("Java" to 800, "Native" to 800, "ANR" to 180)
        private val EXCEPTION_RE = Regex(
            """^\s*(?:Caused by:\s*)?(?:[A-Za-z_$][\w$]*\.)+[A-Za-z_$][\w$]*(?:Exception|Error|Throwable)(?::.*)?$""",
        )
        private val PACKAGE_PATTERNS = listOf(
            Regex("""Process:\s*([A-Za-z0-9_.:]+)"""),
            Regex("""Cmdline:\s*([A-Za-z0-9_.:]+)"""),
            Regex("""ANR in\s+([A-Za-z0-9_.:]+)"""),
            Regex("""Process name:\s*([A-Za-z0-9_.:]+)"""),
            Regex(""">>>\s+([A-Za-z0-9_.:]+)\s+<<<"""),
        )
    }
}
