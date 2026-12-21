package com.logcatviewer.mobile.core

/**
 * Immutable set of process ids plus a single regex used to find PID mentions
 * inside a message ("Process 5455 has died"). Built once per filter rebuild.
 */
class PidSet(pids: Collection<Int> = emptySet()) {
    val values: Set<Int> = pids.toSet()
    private val mentionRegex: Regex? =
        if (values.isEmpty()) {
            null
        } else {
            Regex("""\b(?:${values.sorted().joinToString("|")})\b""")
        }

    fun mentions(message: String): Boolean =
        mentionRegex?.containsMatchIn(message) == true

    operator fun contains(pid: Int?): Boolean = pid != null && pid in values

    override fun equals(other: Any?): Boolean =
        other is PidSet && other.values == values

    override fun hashCode(): Int = values.hashCode()

    companion object {
        val EMPTY = PidSet()
    }
}

private fun splitTags(values: List<String>): List<String> =
    values
        .flatMap { it.split(',') }
        .map { it.trim().lowercase() }
        .filter { it.isNotEmpty() }

private val PID_TOKEN_RE = Regex("""\bpid\s*[:=]?\s*(\d+)\b""", RegexOption.IGNORE_CASE)

/**
 * Pull `pid:1234` tokens out of the search box. Returns the PIDs and the
 * remaining text, which is used as the normal text filter.
 */
fun extractPidTokens(value: String): Pair<Set<Int>, String> {
    val pids = linkedSetOf<Int>()
    var cleaned = PID_TOKEN_RE.replace(value) { match ->
        pids.add(match.groupValues[1].toInt())
        " "
    }
    cleaned = cleaned.replace(Regex("""\s+"""), " ").trim(' ', ',', ';')
    if (pids.isEmpty() && cleaned.isNotEmpty() && cleaned.all { it.isDigit() }) {
        return setOf(cleaned.toInt()) to ""
    }
    return pids to cleaned
}

class FilterSpec(
    val levels: Set<Char> = LEVEL_ORDER.toSet(),
    val text: String = "",
    val negateText: Boolean = false,
    val includeTags: List<String> = emptyList(),
    val excludeTags: List<String> = emptyList(),
    val crashOnly: Boolean = false,
    val pid: Int? = null,
    val searchPids: Set<Int> = emptySet(),
    val packages: List<String> = emptyList(),
    val smartMatch: Boolean = true,
) {
    private val textLower: String = text.trim().lowercase()
    private val includeValues = splitTags(includeTags)
    private val excludeValues = splitTags(excludeTags)
    private val packageValues = packages.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
    private val searchPidRegex: Regex? =
        if (searchPids.isEmpty()) {
            null
        } else {
            Regex("""\b(?:${searchPids.sorted().joinToString("|")})\b""")
        }

    fun matches(entry: LogEntry, pids: PidSet): Boolean {
        if (entry.level !in levels) return false
        if (crashOnly && entry.crashId == null) return false
        if (pid != null && entry.pid != pid && entry.crashPid != pid) return false

        // An explicit pid:5455 search looks at both the record PID and PID
        // mentions inside the message. A PID hit bypasses the app filter, which
        // keeps death lines visible after the process exited.
        var pidSearchHit = false
        if (searchPids.isNotEmpty()) {
            pidSearchHit = entry.pid in searchPids ||
                (entry.crashPid != null && entry.crashPid in searchPids) ||
                (searchPidRegex != null && searchPidRegex.containsMatchIn(entry.message))
            if (!pidSearchHit) return false
        }

        if (includeValues.isNotEmpty()) {
            val tag = entry.tag.lowercase()
            if (includeValues.none { tag.contains(it) }) return false
        }
        if (excludeValues.isNotEmpty()) {
            val tag = entry.tag.lowercase()
            if (excludeValues.any { tag.contains(it) }) return false
        }

        if (packageValues.isNotEmpty() && !pidSearchHit) {
            if (entry.pid !in pids && entry.crashPid !in pids) {
                if (!smartMatch) return false
                if (packageValues.none { entry.searchText.contains(it) }) {
                    if (!pids.mentions(entry.message)) return false
                }
            }
        }

        if (textLower.isNotEmpty()) {
            var hit = entry.searchText.contains(textLower)
            if (negateText) hit = !hit
            if (!hit) return false
        }
        return true
    }

    /** Stable signature used to annotate filter changes while recording. */
    fun recordingKey(pids: PidSet): String = buildString {
        append(levels.sorted().joinToString(""))
        append('|').append(textLower)
        append('|').append(negateText)
        append('|').append(includeValues.joinToString(","))
        append('|').append(excludeValues.joinToString(","))
        append('|').append(crashOnly)
        append('|').append(pid ?: -1)
        append('|').append(searchPids.sorted().joinToString(","))
        append('|').append(packageValues.joinToString(","))
        append('|').append(smartMatch)
        append('|').append(pids.values.sorted().joinToString(","))
    }

    fun describe(): String {
        val parts = mutableListOf<String>()
        if (textLower.isNotEmpty()) {
            parts.add("${if (negateText) "not " else ""}text \"$textLower\"")
        }
        val levelText = LEVEL_ORDER.filter { it in levels }
        parts.add("levels ${levelText.ifEmpty { "none" }}")
        if (packageValues.isNotEmpty()) parts.add("apps ${packageValues.joinToString(", ")}")
        if (pid != null) parts.add("pid $pid")
        if (searchPids.isNotEmpty()) {
            parts.add("search " + searchPids.sorted().joinToString(", ") { "pid:$it" })
        }
        if (includeValues.isNotEmpty()) parts.add("tags +${includeValues.joinToString(", ")}")
        if (excludeValues.isNotEmpty()) parts.add("tags -${excludeValues.joinToString(", ")}")
        if (crashOnly) parts.add("crashes only")
        return parts.joinToString("; ")
    }
}

fun buildFilteredEntries(
    entries: List<LogEntry>,
    spec: FilterSpec,
    pids: PidSet,
): List<LogEntry> = entries.filter { spec.matches(it, pids) }
