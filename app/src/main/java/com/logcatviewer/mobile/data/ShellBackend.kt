package com.logcatviewer.mobile.data

import android.os.SystemClock
import android.util.Log
import java.io.Closeable
import java.io.InputStream
import java.util.concurrent.TimeUnit

enum class BackendKind(val shortLabel: String) {
    ROOT("ROOT"),
    SHIZUKU("SHIZUKU"),
    READ_LOGS("ADB"),
    APP_ONLY("APP ONLY"),
}

class ShellException(message: String) : Exception(message)

data class ShellResult(val code: Int, val output: String)

/**
 * Read end of a long-running command. Closing it must stop the process.
 */
class CloseableStream(
    val input: InputStream,
    private val closeAction: () -> Unit,
) : Closeable {
    private var closed = false

    override fun close() {
        if (closed) return
        closed = true
        runCatching { input.close() }
        runCatching { closeAction() }
    }
}

interface ShellBackend {
    val kind: BackendKind
    fun exec(command: String, timeoutMs: Long = 20_000): ShellResult
    fun openStream(command: String): CloseableStream
    fun close()

    fun isHealthy(): Boolean = true
}

/**
 * Runs [command] through `su -c` with shell/root identity.
 */
class RootBackend : ShellBackend {
    override val kind: BackendKind = BackendKind.ROOT

    override fun exec(command: String, timeoutMs: Long): ShellResult =
        runProcess(listOf("su", "-c", command), timeoutMs)

    override fun openStream(command: String): CloseableStream {
        val process = ProcessBuilder("su", "-c", command)
            .redirectErrorStream(true)
            .start()
        return CloseableStream(process.inputStream) { process.destroy() }
    }

    override fun close() = Unit

    companion object {
        private const val TAG = "LogCatViewer"

        fun probe(timeoutMs: Long = 15_000): Boolean = try {
            val started = SystemClock.elapsedRealtime()
            val result = runProcess(listOf("su", "-c", "id"), timeoutMs)
            val ok = result.code == 0 &&
                Regex("""(^|\s)uid=0\(""").containsMatchIn(result.output)
            Log.i(
                TAG,
                "root probe ok=$ok code=${result.code} ms=${SystemClock.elapsedRealtime() - started} " +
                    "out=${result.output.trim().take(200)}",
            )
            ok
        } catch (exception: Exception) {
            Log.i(TAG, "root probe failed: ${exception.message}")
            false
        }
    }
}

/**
 * Runs commands as the app UID. With READ_LOGS this can read all buffers;
 * otherwise Android only exposes this app's own log records.
 */
class LocalBackend(override val kind: BackendKind) : ShellBackend {
    override fun exec(command: String, timeoutMs: Long): ShellResult =
        runProcess(listOf("sh", "-c", command), timeoutMs)

    override fun openStream(command: String): CloseableStream {
        val process = ProcessBuilder("sh", "-c", command)
            .redirectErrorStream(true)
            .start()
        return CloseableStream(process.inputStream) { process.destroy() }
    }

    override fun close() = Unit
}

internal fun runProcess(command: List<String>, timeoutMs: Long): ShellResult {
    val process = ProcessBuilder(command)
        .redirectErrorStream(true)
        .start()
    val output = StringBuilder()
    val lock = Any()
    val reader = Thread {
        try {
            process.inputStream.bufferedReader(Charsets.UTF_8).use { input ->
                val buffer = CharArray(8 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    synchronized(lock) { output.append(buffer, 0, count) }
                }
            }
        } catch (_: Exception) {
            // The process may have been destroyed after a timeout.
        }
    }.apply {
        isDaemon = true
        name = "shell-reader"
        start()
    }

    val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
    if (!finished) {
        runCatching { process.destroy() }
        reader.interrupt()
        throw ShellException("Command timed out: ${command.joinToString(" ")}")
    }
    reader.join(2_000)
    val text = synchronized(lock) { output.toString() }
    return ShellResult(process.exitValue(), text)
}
