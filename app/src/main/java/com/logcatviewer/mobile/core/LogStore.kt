package com.logcatviewer.mobile.core

/**
 * Fixed-capacity ring buffer of [LogEntry] objects, ordered by sequence
 * number. The buffer is shared by the stream reader and the UI thread.
 */
class LogStore(initialCapacity: Int = DEFAULT_CAPACITY) {
    private val lock = Any()
    private var buffer: Array<LogEntry?> =
        arrayOfNulls(normalizeCapacity(initialCapacity))
    private var start = 0
    private var count = 0
    private var nextSeq = 1L

    var capacity: Int
        get() = synchronized(lock) { buffer.size }
        set(value) {
            synchronized(lock) {
                val size = normalizeCapacity(value)
                if (size == buffer.size) return
                val kept = minOf(count, size)
                val replacement = arrayOfNulls<LogEntry>(size)
                for (index in 0 until kept) {
                    replacement[index] = buffer[(start + index) % buffer.size]
                }
                buffer = replacement
                start = 0
                count = kept
            }
        }

    val size: Int
        get() = synchronized(lock) { count }

    val firstSeq: Long
        get() = synchronized(lock) { nextSeq - count }

    val lastSeq: Long
        get() = synchronized(lock) { nextSeq - 1 }

    fun append(entry: LogEntry): Long {
        synchronized(lock) {
            entry.seq = nextSeq++
            if (count == buffer.size) {
                buffer[start] = null
                start = (start + 1) % buffer.size
                count--
            }
            buffer[(start + count) % buffer.size] = entry
            count++
            return entry.seq
        }
    }

    fun snapshot(): List<LogEntry> = synchronized(lock) { snapshotLocked() }

    /**
     * Entries newer than [lastSeqExclusive]. Returns the full buffer when the
     * caller fell behind the retained window.
     */
    fun since(lastSeqExclusive: Long): List<LogEntry> {
        synchronized(lock) {
            if (count == 0) return emptyList()
            val first = nextSeq - count
            if (lastSeqExclusive < first - 1) return snapshotLocked()
            val offset = (lastSeqExclusive - first + 1).coerceAtLeast(0).toInt()
            if (offset >= count) return emptyList()
            return List(count - offset) { index ->
                buffer[(start + offset + index) % buffer.size]!!
            }
        }
    }

    fun withLastSeq(): Pair<List<LogEntry>, Long> = synchronized(lock) {
        snapshotLocked() to (nextSeq - 1)
    }

    fun clear() {
        synchronized(lock) {
            buffer = arrayOfNulls(buffer.size)
            start = 0
            count = 0
            nextSeq = 1
        }
    }

    private fun snapshotLocked(): List<LogEntry> = List(count) { index ->
        buffer[(start + index) % buffer.size]!!
    }

    companion object {
        const val DEFAULT_CAPACITY = 120_000
        const val MIN_CAPACITY = 20_000
        const val MAX_CAPACITY = 500_000

        fun normalizeCapacity(value: Int): Int =
            value.coerceIn(MIN_CAPACITY, MAX_CAPACITY)
    }
}
