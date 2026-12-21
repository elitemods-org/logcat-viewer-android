package com.logcatviewer.mobile.service

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import com.logcatviewer.mobile.core.CrashDetector
import com.logcatviewer.mobile.core.CrashSnapshot
import com.logcatviewer.mobile.core.CrashSummary
import com.logcatviewer.mobile.core.FilterSpec
import com.logcatviewer.mobile.core.LogEntry
import com.logcatviewer.mobile.core.LogStore
import com.logcatviewer.mobile.core.PidSet
import com.logcatviewer.mobile.core.ThreadtimeParser
import com.logcatviewer.mobile.data.AppPrefs
import com.logcatviewer.mobile.data.BackendKind
import com.logcatviewer.mobile.data.BackendManager
import com.logcatviewer.mobile.data.CloseableStream
import com.logcatviewer.mobile.data.DeviceInfo
import com.logcatviewer.mobile.data.RecordingSession
import com.logcatviewer.mobile.data.SettingsState
import com.logcatviewer.mobile.data.ShellBackend
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.BufferedReader
import java.io.InputStreamReader
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Process-wide logcat session. It owns the stream, buffer, crash detector,
 * PID tracking and recording, so all of that keeps working while the activity
 * is recreated or in the background (the foreground service keeps the process
 * alive).
 */
object LogSession {
    enum class State { IDLE, STARTING, LIVE, PAUSED, RECONNECTING, ERROR }

    data class Stats(
        val state: State,
        val total: Int,
        val firstSeq: Long,
        val lastSeq: Long,
        val rate: Int,
        val capacity: Int,
        val backend: BackendKind,
        val paused: Boolean,
        val recording: Boolean,
        val recordLines: Int,
        val recordName: String,
        val pidVersion: Int,
        val crashGeneration: Int,
        val crashCount: Int,
        val error: String?,
        val device: DeviceInfo,
        val noticeId: Long,
        val noticeText: String,
    )

    data class PollResult(
        val entries: List<LogEntry>,
        val stats: Stats,
        val mutated: LogEntry?,
        val reset: Boolean,
    )

    data class CrashNotice(val id: Int, val kind: String, val packageName: String)

    private data class PidSeen(val name: String, val at: Long)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initMutex = Mutex()
    private val lock = Any()
    private val store = LogStore(LogStore.DEFAULT_CAPACITY)
    private val detector = CrashDetector()

    private lateinit var appContext: Context
    private lateinit var prefs: AppPrefs
    private var initialized = false

    @Volatile
    private var state = State.IDLE

    @Volatile
    private var wantLive = false

    @Volatile
    private var viewPaused = false

    @Volatile
    private var streamGeneration = 0

    private var backend: ShellBackend? = null
    private var backendKind = BackendKind.APP_ONLY
    private var hasYear: Boolean? = null
    private var streamJob: Job? = null
    private var rateJob: Job? = null
    private var currentStream: CloseableStream? = null

    private var rateEntries = 0
    private var rate = 0
    private var pidVersion = 0
    private var crashGeneration = 0
    private var lastMutatedEntry: LogEntry? = null
    private var errorMessage: String? = null
    private var noticeId = 0L
    private var noticeText = ""
    private var pendingCrashNotice: CrashNotice? = null

    private val pidLastSeen = mutableMapOf<Int, PidSeen>()
    private var pidNames: Map<Int, String> = emptyMap()

    private var recording: RecordingSession? = null
    private var recordingSpec = FilterSpec()
    private var recordingPids = PidSet.EMPTY
    private var recordingFlushJob: Job? = null
    private var crashBufferLoaded = false
    private var retryCount = 0
    private var startedAtElapsed = 0L
    private var deviceInfo = DeviceInfo.current()

    suspend fun init(context: Context) {
        if (initialized) return
        initMutex.withLock {
            if (initialized) return
            appContext = context.applicationContext
            prefs = AppPrefs(appContext)
            deviceInfo = DeviceInfo.current()
            store.capacity = prefs.loadSettings().bufferSize
            initialized = true
        }
    }

    fun start(context: Context) {
        scope.launch {
            init(context)
            val started = synchronized(lock) {
                if (wantLive) {
                    false
                } else {
                    wantLive = true
                    viewPaused = false
                    errorMessage = null
                    retryCount = 0
                    crashBufferLoaded = false
                    state = State.STARTING
                    prefs.wasLive = true
                    val generation = ++streamGeneration
                    streamJob = scope.launch { streamLoop(generation) }
                    true
                }
            }
            if (started) startRateTicker()
        }
    }

    /**
     * @param userInitiated true when the user pressed Stop; false when the
     * foreground service is being destroyed by the system and a sticky restart
     * should restore the stream later.
     */
    fun stop(userInitiated: Boolean = true) {
        synchronized(lock) {
            wantLive = false
            viewPaused = false
            state = State.IDLE
            errorMessage = null
            streamGeneration++
            rate = 0
            rateEntries = 0
            if (userInitiated && initialized) prefs.wasLive = false
        }
        runCatching { currentStream?.close() }
        synchronized(lock) { currentStream = null }
        rateJob?.cancel()
        rateJob = null
        streamJob?.cancel()
        streamJob = null
        // A Shizuku user service exists only for the stream; unbind it so the
        // next start uses a fresh service. Root/local backends are stateless.
        if (backend is com.logcatviewer.mobile.data.ShizukuBackend) {
            runCatching { backend?.close() }
            backend = null
        }
        if (userInitiated) stopRecording(notify = true)
    }

    fun shutdown() {
        stopRecording(notify = false)
        stop(userInitiated = false)
    }

    fun isStreaming(): Boolean = state != State.IDLE

    fun wantLive(): Boolean = wantLive

    fun setViewPaused(paused: Boolean) {
        synchronized(lock) {
            viewPaused = paused
            if (state == State.LIVE || state == State.PAUSED) {
                state = if (paused) State.PAUSED else State.LIVE
            }
        }
    }

    fun applySettings(settings: SettingsState) {
        store.capacity = settings.bufferSize
    }

    fun poll(lastSeq: Long): PollResult {
        synchronized(lock) {
            val first = store.firstSeq
            val reset = lastSeq > 0 && first > lastSeq + 1
            val entries = when {
                reset -> store.snapshot()
                else -> store.since(lastSeq)
            }
            val mutated = lastMutatedEntry
            lastMutatedEntry = null
            return PollResult(entries, statsLocked(), mutated, reset)
        }
    }

    fun snapshotAll(): List<LogEntry> = store.snapshot()

    fun snapshotWithLastSeq(): Pair<List<LogEntry>, Long> = store.withLastSeq()

    fun lastSeq(): Long = store.lastSeq

    fun pidsForPackages(packages: List<String>): Set<Int> {
        if (packages.isEmpty()) return emptySet()
        synchronized(lock) {
            return pidLastSeen.entries
                .asSequence()
                .filter { (_, seen) ->
                    packages.any { pkg ->
                        seen.name == pkg || seen.name.startsWith("$pkg:")
                    }
                }
                .map { it.key }
                .toSet()
        }
    }

    fun pidName(pid: Int): String = synchronized(lock) { pidNames[pid].orEmpty() }

    fun crashSummaries(): List<CrashSummary> = synchronized(lock) {
        detector.recent(60).map { it.summaryInfo() }.reversed()
    }

    fun crashDetail(id: Int): CrashSnapshot? = synchronized(lock) {
        detector.get(id)?.toSnapshot()
    }

    fun clear() {
        synchronized(lock) {
            store.clear()
            detector.reset()
            rate = 0
            rateEntries = 0
            crashGeneration++
            lastMutatedEntry = null
            errorMessage = null
        }
        addNotice("Local buffer cleared")
    }

    fun stats(): Stats = synchronized(lock) { statsLocked() }

    fun consumeCrashNotice(): CrashNotice? = synchronized(lock) {
        pendingCrashNotice.also { pendingCrashNotice = null }
    }

    fun consumeNotice(): Pair<Long, String>? = synchronized(lock) {
        if (noticeId == 0L || noticeText.isEmpty()) null else noticeId to noticeText
    }

    fun addNotice(text: String) {
        synchronized(lock) {
            noticeId++
            noticeText = text
        }
    }

    // ------------------------------------------------------------------ recording
    fun startRecording(
        context: Context,
        uri: Uri,
        initialText: String,
        initialLineCount: Int,
        spec: FilterSpec,
        pids: PidSet,
    ): Boolean {
        synchronized(lock) {
            if (recording != null) return false
        }
        val output = try {
            context.contentResolver.openOutputStream(uri, "wt")
        } catch (_: Exception) {
            null
        }
        if (output == null) {
            addNotice("Could not open the recording file")
            return false
        }

        val name = displayName(context, uri) ?: "record.log"
        val session = RecordingSession(output, name, spec, pids)
        val timestamp = LocalDateTime.now().format(STAMP_FORMAT)
        session.writeInitial(
            header = listOf(
                "# LogCat Viewer recording",
                "# Device  : ${deviceInfo.label}",
                "# Started : $timestamp",
                "# Filter  : ${spec.describe()}",
                "# Note    : the visible filtered log is written first, then every new",
                "#           matching line. Filter changes are appended as comments.",
                "# ------------------------------------------------------------------",
            ),
            text = initialText,
            textLineCount = initialLineCount,
        )
        if (session.lastError != null) {
            addNotice("Recording failed: ${session.lastError}")
            session.close()
            return false
        }
        synchronized(lock) {
            if (recording != null) {
                session.close()
                return false
            }
            recording = session
            recordingSpec = spec
            recordingPids = pids
        }
        startRecordingFlush()
        addNotice("Recording to $name — " + "%,d".format(session.lineCount) + " lines")
        return true
    }

    fun updateRecordingFilter(spec: FilterSpec, pids: PidSet) {
        val current = synchronized(lock) {
            recordingSpec = spec
            recordingPids = pids
            recording
        }
        current?.updateFilter(spec, pids)
    }

    fun stopRecording(notify: Boolean = true): Boolean {
        val current = synchronized(lock) {
            val value = recording
            recording = null
            value
        }
        recordingFlushJob?.cancel()
        recordingFlushJob = null
        if (current == null) return false
        current.close()
        if (notify) {
            val message = current.lastError?.let { "Recording stopped: $it" }
                ?: ("Recording saved: ${current.name} (" +
                    "%,d".format(current.lineCount) + " lines)")
            addNotice(message)
        }
        return true
    }

    private fun startRecordingFlush() {
        recordingFlushJob?.cancel()
        recordingFlushJob = scope.launch {
            while (isActive) {
                delay(1_000)
                val current = synchronized(lock) { recording } ?: break
                current.flush()
                if (!current.isOpen) {
                    synchronized(lock) {
                        if (recording === current) recording = null
                    }
                    addNotice("Recording stopped: ${current.lastError ?: "write error"}")
                    break
                }
            }
        }
    }

    // ------------------------------------------------------------------ stream
    private suspend fun streamLoop(generation: Int) {
        var firstAttempt = true
        while (isGenerationActive(generation)) {
            setState(if (firstAttempt) State.STARTING else State.RECONNECTING)
            val chosen = try {
                BackendManager.get(appContext)
            } catch (_: Exception) {
                null
            }
            if (chosen == null) {
                synchronized(lock) {
                    errorMessage = "Waiting for a usable log backend"
                    if (wantLive) state = State.RECONNECTING
                }
                if (!isGenerationActive(generation)) break
                val waitMs = RETRY_DELAYS[minOf(retryCount, RETRY_DELAYS.lastIndex)]
                retryCount++
                firstAttempt = false
                delay(waitMs)
                continue
            }
            synchronized(lock) {
                backend = chosen
                backendKind = chosen.kind
                errorMessage = null
            }

            var stream: CloseableStream? = null
            var poller: Job? = null
            try {
                val format = logcatFormat(chosen)
                val settings = prefs.loadSettings()
                if (firstAttempt && !crashBufferLoaded && settings.loadCrashBuffer && store.size == 0) {
                    crashBufferLoaded = true
                    preloadCrashBuffer(chosen, format, generation)
                }
                if (!isGenerationActive(generation)) break

                val command = buildString {
                    append("exec logcat -v ").append(format)
                    append(" -b main,system,crash")
                    if (settings.tailLines > 0) append(" -T ").append(settings.tailLines)
                }
                stream = chosen.openStream(command)
                val opened = stream
                synchronized(lock) {
                    if (streamGeneration == generation) currentStream = opened
                }
                startedAtElapsed = SystemClock.elapsedRealtime()
                retryCount = 0
                setState(if (viewPaused) State.PAUSED else State.LIVE)
                poller = startPidPoller(chosen, generation)
                readStream(opened, format, generation)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                synchronized(lock) {
                    errorMessage = exception.message ?: "logcat disconnected"
                }
            } finally {
                poller?.cancel()
                runCatching { stream?.close() }
                synchronized(lock) {
                    if (stream != null && currentStream === stream) currentStream = null
                }
            }

            if (!isGenerationActive(generation)) break
            synchronized(lock) { state = State.RECONNECTING }
            val lived = SystemClock.elapsedRealtime() - startedAtElapsed
            if (lived > 5_000) retryCount = 0
            val waitMs = RETRY_DELAYS[minOf(retryCount, RETRY_DELAYS.lastIndex)]
            retryCount++
            delay(waitMs)
            firstAttempt = false
        }
        synchronized(lock) {
            if (streamGeneration == generation && !wantLive) {
                state = State.IDLE
            }
        }
    }

    private suspend fun logcatFormat(backend: ShellBackend): String {
        hasYear?.let { return if (it) "threadtime,year" else "threadtime" }
        val supported = try {
            val result = backend.exec("logcat -v threadtime,year -d -t 1", 15_000)
            result.code == 0 &&
                !result.output.contains("unknown", ignoreCase = true) &&
                !result.output.contains("invalid", ignoreCase = true)
        } catch (_: Exception) {
            false
        }
        hasYear = supported
        return if (supported) "threadtime,year" else "threadtime"
    }

    private suspend fun preloadCrashBuffer(
        backend: ShellBackend,
        format: String,
        generation: Int,
    ) {
        val result = try {
            backend.exec("logcat -b crash -v $format -d -t 800", 30_000)
        } catch (_: Exception) {
            return
        }
        if (result.code != 0 || result.output.isEmpty()) return
        val parser = ThreadtimeParser(hasYear = hasYear != false)
        for (line in result.output.lineSequence()) {
            val parsed = parser.feedLine(line).newEntry ?: continue
            parsed.buffer = "crash"
            ingest(parsed, generation, notifyCrash = false, allowRecording = false)
        }
    }

    private suspend fun readStream(
        stream: CloseableStream,
        format: String,
        generation: Int,
    ) {
        val reader = BufferedReader(InputStreamReader(stream.input, Charsets.UTF_8), 64 * 1024)
        val parser = ThreadtimeParser(hasYear = format.contains("year"))
        while (isGenerationActive(generation)) {
            val line = try {
                reader.readLine()
            } catch (_: Exception) {
                break
            } ?: break
            val result = parser.feedLine(line)
            result.newEntry?.let { ingest(it, generation, notifyCrash = true) }
            result.modified?.let { entry ->
                synchronized(lock) {
                    if (streamGeneration == generation) lastMutatedEntry = entry
                }
            }
        }
    }

    private fun ingest(
        entry: LogEntry,
        generation: Int,
        notifyCrash: Boolean,
        allowRecording: Boolean = true,
    ) {
        var recorder: RecordingSession? = null
        var spec: FilterSpec? = null
        var pids: PidSet? = null
        synchronized(lock) {
            if (streamGeneration != generation) return
            store.append(entry)
            rateEntries++
            val block = detector.feed(entry)
            if (block != null && block.seqStart == entry.seq) {
                crashGeneration++
                if (notifyCrash && entry.buffer != "crash" && pendingCrashNotice == null) {
                    pendingCrashNotice = CrashNotice(block.id, block.kind, block.packageName)
                }
            }
            if (allowRecording) {
                recorder = recording
                spec = recordingSpec
                pids = recordingPids
            }
        }
        if (recorder != null && spec != null && pids != null) {
            recorder.writeEntry(entry, spec, pids)
        }
    }

    private fun startPidPoller(backend: ShellBackend, generation: Int): Job {
        return scope.launch {
            while (isActive && isGenerationActive(generation)) {
                var mapping = emptyMap<Int, String>()
                try {
                    val result = backend.exec("ps -A -o PID,NAME", 15_000)
                    mapping = parsePs(result.output)
                    if (mapping.isEmpty()) {
                        val fallback = backend.exec("ps -A", 15_000)
                        mapping = parsePsFallback(fallback.output)
                    }
                } catch (_: Exception) {
                    // Keep the previous mapping; retry on the next tick.
                }
                if (mapping.isNotEmpty()) updatePids(mapping)
                delay(2_500)
            }
        }
    }

    private fun updatePids(mapping: Map<Int, String>) {
        val now = SystemClock.elapsedRealtime()
        synchronized(lock) {
            for ((pid, name) in mapping) {
                pidLastSeen[pid] = PidSeen(name, now)
            }
            val iterator = pidLastSeen.entries.iterator()
            while (iterator.hasNext()) {
                if (now - iterator.next().value.at > PID_RETENTION_MS) iterator.remove()
            }
            pidNames = mapping
            detector.setPidNames(mapping)
            for (block in detector.blocks) {
                if (block.packageName.isEmpty()) {
                    val name = mapping[block.pid].orEmpty()
                    if (name.isNotEmpty()) block.packageName = name.substringBefore(':')
                }
            }
            pidVersion++
        }
    }

    private fun parsePs(output: String): Map<Int, String> {
        val result = mutableMapOf<Int, String>()
        val lines = output.lineSequence().iterator()
        if (!lines.hasNext()) return result
        val header = lines.next()
        if (!header.contains("PID", ignoreCase = true)) return result
        while (lines.hasNext()) {
            val parts = lines.next().trim().split(Regex("""\s+"""), limit = 2)
            if (parts.size == 2) {
                val pid = parts[0].toIntOrNull() ?: continue
                result[pid] = parts[1].trim()
            }
        }
        return result
    }

    private fun parsePsFallback(output: String): Map<Int, String> {
        val result = mutableMapOf<Int, String>()
        val lines = output.lines()
        for (line in lines.drop(1)) {
            val parts = line.trim().split(Regex("""\s+"""))
            if (parts.size >= 9) {
                val pid = parts[1].toIntOrNull() ?: continue
                result[pid] = parts.last()
            }
        }
        return result
    }

    private fun startRateTicker() {
        rateJob?.cancel()
        rateJob = scope.launch {
            while (isActive && wantLive) {
                delay(1_000)
                synchronized(lock) {
                    rate = rateEntries
                    rateEntries = 0
                }
            }
        }
    }

    private fun setState(next: State) {
        synchronized(lock) {
            if (wantLive) state = next
        }
    }

    private fun isGenerationActive(generation: Int): Boolean = wantLive &&
        streamGeneration == generation &&
        state != State.IDLE

    private fun statsLocked(): Stats = Stats(
        state = if (viewPaused && (state == State.LIVE || state == State.PAUSED)) {
            State.PAUSED
        } else {
            state
        },
        total = store.size,
        firstSeq = store.firstSeq,
        lastSeq = store.lastSeq,
        rate = rate,
        capacity = store.capacity,
        backend = backendKind,
        paused = viewPaused,
        recording = recording?.isOpen == true,
        recordLines = recording?.lineCount ?: 0,
        recordName = recording?.name.orEmpty(),
        pidVersion = pidVersion,
        crashGeneration = crashGeneration,
        crashCount = detector.blocks.size,
        error = errorMessage,
        device = deviceInfo,
        noticeId = noticeId,
        noticeText = noticeText,
    )

    private fun displayName(context: Context, uri: Uri): String? {
        var cursor: Cursor? = null
        return try {
            cursor = context.contentResolver.query(uri, null, null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else {
                uri.lastPathSegment
            }
        } catch (_: Exception) {
            uri.lastPathSegment
        } finally {
            cursor?.close()
        }
    }

    private fun suppressUnused(@Suppress("UNUSED_PARAMETER") generation: Int) = Unit

    private val RETRY_DELAYS = longArrayOf(500, 1_000, 2_000, 4_000, 8_000, 10_000)
    private const val PID_RETENTION_MS = 10 * 60 * 1_000L
    private val STAMP_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
}
