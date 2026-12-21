package com.logcatviewer.mobile.data

import com.logcatviewer.mobile.core.FilterSpec
import com.logcatviewer.mobile.core.LogEntry
import com.logcatviewer.mobile.core.PidSet
import com.logcatviewer.mobile.core.formatEntry
import java.io.BufferedWriter
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Appends the filtered log to a SAF document. The file is flushed by
 * [LogSession] every second, so a partial recording survives a process kill.
 */
class RecordingSession(
    output: OutputStream,
    val name: String,
    initialSpec: FilterSpec,
    initialPids: PidSet,
) {
    private val lock = Any()
    private val writer = BufferedWriter(OutputStreamWriter(output, Charsets.UTF_8), 64 * 1024)
    private var lastFilterKey = initialSpec.recordingKey(initialPids)

    var lineCount: Int = 0
        private set

    var lastError: String? = null
        private set

    var isOpen: Boolean = true
        private set

    fun writeInitial(header: List<String>, text: String, textLineCount: Int) {
        synchronized(lock) {
            if (!isOpen) return
            try {
                for (line in header) {
                    writer.write(line)
                    writer.write("\n")
                }
                if (text.isNotEmpty()) {
                    writer.write(text)
                    if (!text.endsWith("\n")) writer.write("\n")
                    lineCount += textLineCount
                }
                writer.flush()
            } catch (exception: Exception) {
                fail(exception)
            }
        }
    }

    fun writeEntry(entry: LogEntry, spec: FilterSpec, pids: PidSet) {
        synchronized(lock) {
            if (!isOpen) return
            try {
                writeFilterCommentIfChanged(spec, pids)
                if (!spec.matches(entry, pids)) return
                writer.write(formatEntry(entry, fullDate = true))
                writer.write("\n")
                lineCount += entry.lineCount
            } catch (exception: Exception) {
                fail(exception)
            }
        }
    }

    fun updateFilter(spec: FilterSpec, pids: PidSet) {
        synchronized(lock) {
            if (!isOpen) return
            try {
                writeFilterCommentIfChanged(spec, pids)
            } catch (exception: Exception) {
                fail(exception)
            }
        }
    }

    fun flush() {
        synchronized(lock) {
            if (!isOpen) return
            try {
                writer.flush()
            } catch (exception: Exception) {
                fail(exception)
            }
        }
    }

    fun close() {
        synchronized(lock) {
            if (!isOpen) return
            isOpen = false
            runCatching { writer.flush() }
            runCatching { writer.close() }
        }
    }

    private fun writeFilterCommentIfChanged(spec: FilterSpec, pids: PidSet) {
        val key = spec.recordingKey(pids)
        if (key == lastFilterKey) return
        lastFilterKey = key
        val clock = LocalTime.now().format(COMMENT_TIME)
        writer.write("# [$clock] filter: ${spec.describe()}\n")
    }

    private fun fail(exception: Exception) {
        lastError = exception.message ?: exception.javaClass.simpleName
        isOpen = false
        runCatching { writer.close() }
    }

    companion object {
        private val COMMENT_TIME = DateTimeFormatter.ofPattern("HH:mm:ss")
    }
}
