package com.logcatviewer.mobile.ui

import android.app.Application
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.logcatviewer.mobile.core.CrashSnapshot
import com.logcatviewer.mobile.core.CrashSummary
import com.logcatviewer.mobile.core.FilterSpec
import com.logcatviewer.mobile.core.LEVEL_ORDER
import com.logcatviewer.mobile.core.LogEntry
import com.logcatviewer.mobile.core.PidSet
import com.logcatviewer.mobile.core.buildCrashReport
import com.logcatviewer.mobile.core.extractPidTokens
import com.logcatviewer.mobile.core.formatEntry
import com.logcatviewer.mobile.core.formatEntryHeader
import com.logcatviewer.mobile.data.AppPackage
import com.logcatviewer.mobile.data.AppPrefs
import com.logcatviewer.mobile.data.BackendKind
import com.logcatviewer.mobile.data.BackendManager
import com.logcatviewer.mobile.data.BackendStatus
import com.logcatviewer.mobile.data.PackageRepository
import com.logcatviewer.mobile.data.SettingsState
import com.logcatviewer.mobile.service.LogSession
import com.logcatviewer.mobile.service.LogcatService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class LogLineRow(val entry: LogEntry, val lineIndex: Int) {
    /**
     * LazyColumn keys must be saveable in a Bundle when Compose saves the
     * activity state. A custom object crashes with "Type of the key ... is not
     * supported"; a Long is stable and cheap.
     */
    val key: Long = entry.seq * 1_000_000L + lineIndex
}

class LogcatViewModel(application: Application) : AndroidViewModel(application) {
    // The application context is safe to keep; it never outlives the process.
    @SuppressLint("StaticFieldLeak")
    private val context = application.applicationContext
    private val prefs = AppPrefs(context)
    private val session = LogSession
    private val packagesRepo = PackageRepository(context)
    private val clipboard =
        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    val rows = mutableStateListOf<LogLineRow>()
    val crashSummaries = mutableStateListOf<CrashSummary>()
    val packages = mutableStateListOf<AppPackage>()
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 16)

    var stats by mutableStateOf(session.stats())
        private set
    var settings by mutableStateOf(prefs.loadSettings())
        private set
    var backendStatus by mutableStateOf(BackendManager.status.value)
        private set

    var searchText by mutableStateOf("")
        private set
    var levels by mutableStateOf(settings.levels.toSet())
        private set
    var includeTags by mutableStateOf(settings.includeTags)
        private set
    var excludeTags by mutableStateOf(settings.excludeTags)
        private set
    var crashOnly by mutableStateOf(false)
        private set
    var pidFilter by mutableStateOf<Int?>(null)
        private set
    var selectedPackages by mutableStateOf(prefs.selectedPackages.toList().sorted())
        private set

    var paused by mutableStateOf(false)
        private set
    var follow by mutableStateOf(true)
    var active by mutableStateOf(false)
        private set

    var showSettings by mutableStateOf(false)
        private set
    var showAbout by mutableStateOf(false)
        private set
    var showFilters by mutableStateOf(false)
        private set
    var showPackages by mutableStateOf(false)
        private set
    var showCrashes by mutableStateOf(false)
        private set
    var contextEntry by mutableStateOf<LogEntry?>(null)
        private set
    var crashDetailId by mutableStateOf<Int?>(null)
        private set
    var crashReport by mutableStateOf("")
        private set
    var pendingHiddenCrash by mutableStateOf<CrashSnapshot?>(null)
        private set
    var scrollTarget by mutableStateOf<Int?>(null)
        private set
    var highlightSeq by mutableStateOf<Long?>(null)
        private set
    var packagesLoading by mutableStateOf(false)
        private set
    var rebuilding by mutableStateOf(false)
        private set
    var scrollToBottomTick by mutableStateOf(0)
        private set
    var initializedRows by mutableStateOf(false)
        private set

    private var lastSeq = 0L
    private var lastPidVersion = stats.pidVersion
    private var lastCrashGeneration = stats.crashGeneration
    private var lastNoticeId = stats.noticeId
    private var lastCrashListRefresh = 0L
    private var lastCrashDetailRefresh = 0L
    private var crashDetailLoading = false
    private var pidsCache = PidSet(session.pidsForPackages(selectedPackages))
    private var rebuildGeneration = 0
    private var pendingJumpSeq: Long? = null
    private var filtersDirty = false
    private var searchJob: Job? = null
    private var tagJob: Job? = null
    private val appInfoCache = mutableMapOf<String, Map<String, String>>()

    init {
        viewModelScope.launch {
            BackendManager.status.collect { status ->
                val previous = backendStatus
                backendStatus = status
                if (previous.kind != status.kind && session.wantLive()) {
                    notifyUser(
                        "Log access is now ${status.kind.shortLabel}. " +
                            "Restart the stream to use it.",
                    )
                }
            }
        }
        viewModelScope.launch {
            while (isActive) {
                if (active) pollOnce()
                delay(120)
            }
        }
    }

    // ------------------------------------------------------------------ lifecycle
    fun onScreenActive(value: Boolean) {
        active = value
        if (!value) return
        if (!initializedRows) {
            initializedRows = true
            rebuild()
        } else if (!paused && !rebuilding) {
            val latest = session.lastSeq()
            if (latest - lastSeq > 5_000) {
                rebuild()
            }
        }
        refreshCrashSummaries()
        maybeAutoStart()
    }

    // ------------------------------------------------------------------ polling
    private fun pollOnce() {
        updateStats(session.stats())
        if (paused || rebuilding) return

        val result = session.poll(lastSeq)
        updateStats(result.stats)
        if (paused || rebuilding) return
        if (result.reset) {
            rebuild()
            return
        }

        val spec = currentSpec()
        val pids = pidsCache
        if (result.entries.isNotEmpty()) {
            val appended = ArrayList<LogLineRow>(result.entries.size + 16)
            for (entry in result.entries) {
                if (!spec.matches(entry, pids)) continue
                val count = entry.lineCount
                for (index in 0 until count) appended.add(LogLineRow(entry, index))
            }
            if (appended.isNotEmpty()) rows.addAll(appended)
        }
        result.mutated?.let { syncEntry(it) }
        lastSeq = maxOf(lastSeq, result.stats.lastSeq)
        trimRowsIfNeeded(result.stats.firstSeq)
        if (follow) scrollToBottomTick++
    }

    private fun updateStats(newStats: LogSession.Stats) {
        val previousState = stats.state
        if (stats != newStats) stats = newStats
        if (newStats.state == LogSession.State.ERROR &&
            previousState != LogSession.State.ERROR &&
            !newStats.error.isNullOrBlank()
        ) {
            notifyUser(newStats.error)
        }
        if (newStats.noticeId != lastNoticeId && newStats.noticeText.isNotEmpty()) {
            lastNoticeId = newStats.noticeId
            notifyUser(newStats.noticeText)
        }

        if (newStats.pidVersion != lastPidVersion) {
            lastPidVersion = newStats.pidVersion
            val newPids = session.pidsForPackages(selectedPackages)
            if (newPids != pidsCache.values) {
                pidsCache = PidSet(newPids)
                if (selectedPackages.isNotEmpty() && !paused) {
                    session.updateRecordingFilter(currentSpec(), pidsCache)
                    rebuild()
                }
            }
        }

        if (newStats.crashGeneration != lastCrashGeneration) {
            lastCrashGeneration = newStats.crashGeneration
            refreshCrashSummaries()
        }

        session.consumeCrashNotice()?.let { notice ->
            val suffix = if (notice.packageName.isNotEmpty()) " · ${notice.packageName}" else ""
            notifyUser("${notice.kind} crash detected$suffix — open the crash inspector")
            refreshCrashSummaries()
        }

        val now = SystemClock.elapsedRealtime()
        if (now - lastCrashListRefresh > 1_200) {
            refreshCrashSummaries()
        }
        if (crashDetailId != null && now - lastCrashDetailRefresh > 1_500) {
            refreshCrashDetail()
        }
    }

    private fun syncEntry(entry: LogEntry) {
        if (rebuilding || paused) return
        val start = lowerBoundRow(entry.seq)
        if (start < 0 || start >= rows.size || rows[start].entry.seq != entry.seq) return
        var existing = 0
        while (
            start + existing < rows.size &&
            rows[start + existing].entry.seq == entry.seq
        ) {
            existing++
        }
        val total = entry.lineCount
        if (total <= existing) return
        val newRows = ArrayList<LogLineRow>(total - existing)
        for (index in existing until total) newRows.add(LogLineRow(entry, index))
        rows.addAll(start + existing, newRows)
        if (follow) scrollToBottomTick++
    }

    private fun trimRowsIfNeeded(firstSeq: Long) {
        if (rows.isEmpty()) return
        val firstRowSeq = rows.first().entry.seq
        if (firstSeq <= firstRowSeq) return
        if (firstSeq - firstRowSeq < 2_000) return
        val keepFrom = lowerBoundRow(firstSeq)
        if (keepFrom <= 0) return
        val kept = rows.toList().subList(keepFrom, rows.size)
        val copy = ArrayList(kept)
        rows.clear()
        rows.addAll(copy)
    }

    private fun lowerBoundRow(seq: Long): Int {
        var low = 0
        var high = rows.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (rows[middle].entry.seq < seq) low = middle + 1 else high = middle
        }
        return low
    }

    // ------------------------------------------------------------------ filters
    private fun currentSpec(): FilterSpec {
        val (searchPids, text) = extractPidTokens(searchText)
        return FilterSpec(
            levels = levels,
            text = text,
            includeTags = listOf(includeTags),
            excludeTags = listOf(excludeTags),
            crashOnly = crashOnly,
            pid = pidFilter,
            searchPids = searchPids,
            packages = selectedPackages,
            smartMatch = settings.smartMatch,
        )
    }

    fun onSearchChanged(value: String) {
        searchText = value
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(280)
            applyFilters()
        }
    }

    fun toggleLevel(level: Char) {
        levels = if (level in levels) levels - level else levels + level
        applyFilters()
    }

    fun onIncludeTagsChanged(value: String) {
        includeTags = value
        scheduleTagApply()
    }

    fun onExcludeTagsChanged(value: String) {
        excludeTags = value
        scheduleTagApply()
    }

    private fun scheduleTagApply() {
        tagJob?.cancel()
        tagJob = viewModelScope.launch {
            delay(300)
            applyFilters()
        }
    }

    fun onCrashOnlyChanged(value: Boolean) {
        crashOnly = value
        if (value) {
            levels = levels + 'E' + 'F'
        }
        applyFilters()
    }

    fun clearPidFilter() {
        if (pidFilter == null) return
        pidFilter = null
        applyFilters()
    }

    fun filterByPid(pid: Int) {
        pidFilter = pid
        selectedPackages = emptyList()
        prefs.selectedPackages = emptySet()
        pidsCache = PidSet.EMPTY
        closeContextMenu()
        applyFilters()
    }

    fun filterByPackage(packageName: String) {
        if (packageName.isEmpty()) return
        val base = packageName.substringBefore(':')
        pidFilter = null
        selectedPackages = listOf(base)
        prefs.selectedPackages = setOf(base)
        pidsCache = PidSet(session.pidsForPackages(selectedPackages))
        closeContextMenu()
        applyFilters()
    }

    fun filterByTag(tag: String) {
        includeTags = tag
        closeContextMenu()
        searchJob?.cancel()
        tagJob?.cancel()
        applyFilters()
    }

    fun excludeTag(tag: String) {
        val values = excludeTags.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (tag !in values) {
            excludeTags = (values + tag).joinToString(", ")
        }
        closeContextMenu()
        searchJob?.cancel()
        tagJob?.cancel()
        applyFilters()
    }

    fun resetFilters() {
        searchText = ""
        levels = LEVEL_ORDER.toSet()
        includeTags = ""
        excludeTags = ""
        crashOnly = false
        pidFilter = null
        selectedPackages = emptyList()
        prefs.selectedPackages = emptySet()
        pidsCache = PidSet.EMPTY
        searchJob?.cancel()
        tagJob?.cancel()
        applyFilters()
    }

    private fun applyFilters(persist: Boolean = true) {
        if (persist) persistFilters()
        val spec = currentSpec()
        session.updateRecordingFilter(spec, pidsCache)
        filtersDirty = false
        if (paused) {
            filtersDirty = true
            return
        }
        rebuild()
    }

    private fun persistFilters() {
        val levelString = LEVEL_ORDER.filter { it in levels }
        settings = settings.copy(
            levels = levelString,
            includeTags = includeTags,
            excludeTags = excludeTags,
        )
        prefs.saveSettings(settings)
    }

    // ------------------------------------------------------------------ rebuild
    fun rebuild() {
        if (paused) {
            filtersDirty = true
            return
        }
        val generation = ++rebuildGeneration
        val spec = currentSpec()
        val pids = pidsCache
        rebuilding = true
        viewModelScope.launch(Dispatchers.Default) {
            val (entries, snapshotLast) = session.snapshotWithLastSeq()
            val expanded = ArrayList<LogLineRow>(entries.size + entries.size / 4)
            for (entry in entries) {
                if (!spec.matches(entry, pids)) continue
                val count = entry.lineCount
                for (index in 0 until count) expanded.add(LogLineRow(entry, index))
            }
            withContext(Dispatchers.Main) {
                if (generation != rebuildGeneration) return@withContext
                if (paused) {
                    rebuilding = false
                    return@withContext
                }
                rows.clear()
                rows.addAll(expanded)
                lastSeq = maxOf(lastSeq, snapshotLast)
                rebuilding = false
                handlePendingJump()
                if (follow) scrollToBottomTick++
            }
        }
    }

    private fun handlePendingJump() {
        val target = pendingJumpSeq ?: return
        pendingJumpSeq = null
        val index = lowerBoundRow(target)
        if (index < rows.size && rows[index].entry.seq == target) {
            scrollTarget = index
            setHighlight(target)
        } else {
            notifyUser("Crash is not visible in the current view")
        }
    }

    // ------------------------------------------------------------------ packages
    fun openPackagePicker() {
        showPackages = true
        if (packages.isEmpty() && !packagesLoading) loadPackages()
    }

    fun closePackagePicker() {
        showPackages = false
    }

    fun loadPackages() {
        if (packagesLoading) return
        packagesLoading = true
        viewModelScope.launch {
            val list = packagesRepo.listPackages(settings.includeSystemPackages)
            packages.clear()
            packages.addAll(list)
            packagesLoading = false
        }
    }

    fun applyPackageSelection(selection: List<String>) {
        selectedPackages = selection.distinct().sorted()
        prefs.selectedPackages = selectedPackages.toSet()
        pidFilter = null
        pidsCache = PidSet(session.pidsForPackages(selectedPackages))
        showPackages = false
        applyFilters()
    }

    // ------------------------------------------------------------------ pause/follow
    fun togglePause() {
        paused = !paused
        session.setViewPaused(paused)
        if (!paused) {
            stats = session.stats()
            rebuild()
        }
    }

    fun stopFollowing() {
        follow = false
    }

    fun startFollowing() {
        follow = true
        scrollToBottomTick++
    }

    fun jumpToLive() {
        follow = true
        scrollToBottomTick++
    }

    fun consumeScrollTarget() {
        scrollTarget = null
    }

    // ------------------------------------------------------------------ stream actions
    fun startStreaming() {
        session.updateRecordingFilter(currentSpec(), pidsCache)
        session.start(context)
        LogcatService.start(context)
    }

    fun stopStreaming() {
        LogcatService.stop(context)
        session.stop(userInitiated = true)
        stats = session.stats()
    }

    fun clearLogs() {
        rebuildGeneration++
        rebuilding = false
        session.clear()
        rows.clear()
        crashSummaries.clear()
        crashDetailId = null
        crashReport = ""
        lastSeq = 0
        pendingJumpSeq = null
        lastCrashGeneration = session.stats().crashGeneration
    }

    fun redetectBackend() {
        val wasLive = session.wantLive()
        if (wasLive) {
            LogcatService.stop(context)
            session.stop(userInitiated = true)
        }
        BackendManager.reset()
        viewModelScope.launch {
            val status = BackendManager.detect(context, forceRoot = true)
            notifyUser("Log access: ${status.kind.shortLabel} — ${status.detail}")
            if (wasLive) notifyUser("Press Start to stream with the new log access")
        }
    }

    fun requestShizukuPermission() {
        BackendManager.requestShizukuPermission()
    }

    fun openShizuku(): Boolean = BackendManager.openShizuku(context)

    fun shizukuInstalled(): Boolean = BackendManager.shizukuInstalled(context)

    // ------------------------------------------------------------------ settings
    fun updateSettings(transform: (SettingsState) -> SettingsState) {
        val old = settings
        val next = transform(old)
        if (next == old) return
        settings = next
        prefs.saveSettings(next)
        if (next.bufferSize != old.bufferSize) session.applySettings(next)
        if (next.includeSystemPackages != old.includeSystemPackages) {
            packages.clear()
            loadPackages()
        }
        if (next.smartMatch != old.smartMatch) applyFilters(persist = false)
        if (next.fontSize != old.fontSize) {
            // Font size is read directly from settings by the log list.
        }
    }

    fun openSettings() {
        showSettings = true
    }

    fun closeSettings() {
        showSettings = false
    }

    fun openAbout() {
        showAbout = true
    }

    fun closeAbout() {
        showAbout = false
    }

    fun openFilters() {
        showFilters = true
    }

    fun closeFilters() {
        showFilters = false
    }

    // ------------------------------------------------------------------ crashes
    fun openCrashPanel() {
        refreshCrashSummaries()
        showCrashes = true
    }

    fun closeCrashPanel() {
        showCrashes = false
    }

    private fun refreshCrashSummaries() {
        val list = session.crashSummaries()
        if (list != crashSummaries.toList()) {
            crashSummaries.clear()
            crashSummaries.addAll(list)
        }
        lastCrashListRefresh = SystemClock.elapsedRealtime()
        crashDetailId?.let { id ->
            val detail = session.crashDetail(id)
            if (detail == null) {
                crashDetailId = null
                crashReport = ""
            }
        }
    }

    fun openCrashDetail(summary: CrashSummary) {
        crashDetailId = summary.id
        showCrashes = false
        crashReport = ""
        refreshCrashDetail()
    }

    fun openCrashDetail(blockId: Int) {
        crashDetailId = blockId
        showCrashes = false
        crashReport = ""
        refreshCrashDetail()
    }

    fun closeCrashDetail() {
        crashDetailId = null
        crashReport = ""
    }

    private fun refreshCrashDetail() {
        val id = crashDetailId ?: return
        if (crashDetailLoading) return
        val snapshot = session.crashDetail(id) ?: return
        lastCrashDetailRefresh = SystemClock.elapsedRealtime()
        crashDetailLoading = true
        viewModelScope.launch {
            try {
                val basePackage = snapshot.packageName.substringBefore(':')
                val appInfo = if (basePackage.isNotEmpty()) {
                    appInfoCache[basePackage] ?: packagesRepo.appInfo(basePackage).also {
                        if (it.isNotEmpty()) appInfoCache[basePackage] = it
                    }
                } else {
                    emptyMap()
                }
                val report = withContext(Dispatchers.Default) {
                    buildCrashReport(snapshot, stats.device.toMap(), appInfo)
                }
                if (crashDetailId == id && report != crashReport) crashReport = report
            } finally {
                crashDetailLoading = false
            }
        }
    }

    fun jumpToCrash(blockId: Int) {
        val snapshot = session.crashDetail(blockId) ?: return
        showCrashes = false
        crashDetailId = null
        val current = session.stats()
        if (snapshot.seqEnd < current.firstSeq) {
            notifyUser("This crash has scrolled out of the buffer")
            return
        }
        val index = lowerBoundRow(snapshot.seqStart)
        if (index < rows.size && rows[index].entry.seq == snapshot.seqStart) {
            scrollTarget = index
            setHighlight(snapshot.seqStart)
        } else {
            pendingHiddenCrash = snapshot
        }
    }

    fun dismissHiddenCrashDialog() {
        pendingHiddenCrash = null
    }

    fun confirmJumpToHiddenCrash() {
        val snapshot = pendingHiddenCrash ?: return
        pendingHiddenCrash = null
        pendingJumpSeq = snapshot.seqStart
        paused = false
        session.setViewPaused(false)
        searchText = ""
        levels = LEVEL_ORDER.toSet()
        includeTags = ""
        excludeTags = ""
        crashOnly = false
        pidFilter = null
        selectedPackages = emptyList()
        prefs.selectedPackages = emptySet()
        pidsCache = PidSet.EMPTY
        persistFilters()
        session.updateRecordingFilter(currentSpec(), pidsCache)
        rebuild()
    }

    fun setHighlight(seq: Long) {
        highlightSeq = seq
        viewModelScope.launch {
            delay(2_500)
            if (highlightSeq == seq) highlightSeq = null
        }
    }

    // ------------------------------------------------------------------ row actions
    fun openContextMenu(entry: LogEntry) {
        contextEntry = entry
    }

    fun closeContextMenu() {
        contextEntry = null
    }

    fun packageForEntry(entry: LogEntry): String {
        val crashId = entry.crashId
        if (crashId != null) {
            val crashPackage = session.crashDetail(crashId)?.packageName.orEmpty()
            if (crashPackage.isNotEmpty()) return crashPackage.substringBefore(':')
        }
        val name = session.pidName(entry.pid)
        val base = name.substringBefore(':')
        if (base.contains('.')) return base
        for (pattern in PACKAGE_PATTERNS) {
            val match = pattern.find(entry.message) ?: continue
            val candidate = match.groupValues[1].substringBefore(':')
            if (candidate.contains('.')) return candidate
        }
        return ""
    }

    fun copyEntry(entry: LogEntry) {
        copyText(formatEntry(entry, fullDate = true))
        notifyUser("Entry copied")
        closeContextMenu()
    }

    fun copyVisibleLog() {
        val snapshot = rows.toList()
        viewModelScope.launch(Dispatchers.Default) {
            val text = buildVisibleText(snapshot)
            withContext(Dispatchers.Main) {
                copyText(text)
                notifyUser("Copied ${snapshot.size} line(s)")
            }
        }
    }

    fun copyCrashReport(blockId: Int) {
        val snapshot = session.crashDetail(blockId) ?: return
        viewModelScope.launch {
            val basePackage = snapshot.packageName.substringBefore(':')
            val appInfo = if (basePackage.isNotEmpty()) {
                appInfoCache[basePackage] ?: packagesRepo.appInfo(basePackage).also {
                    if (it.isNotEmpty()) appInfoCache[basePackage] = it
                }
            } else {
                emptyMap()
            }
            val report = withContext(Dispatchers.Default) {
                buildCrashReport(snapshot, stats.device.toMap(), appInfo)
            }
            copyText(report)
            notifyUser("Crash report copied to the clipboard")
            closeContextMenu()
        }
    }

    fun copyCurrentCrashReport() {
        if (crashReport.isEmpty()) {
            crashDetailId?.let { copyCrashReport(it) }
            return
        }
        copyText(crashReport)
        notifyUser("Crash report copied to the clipboard")
    }

    // ------------------------------------------------------------------ export
    fun exportTo(uri: Uri, fullBuffer: Boolean) {
        val spec = currentSpec()
        val device = stats.device
        val visibleRows = if (fullBuffer) null else rows.toList()
        val entryCount = if (fullBuffer) {
            session.stats().total
        } else {
            visibleRows.orEmpty().count { it.lineIndex == 0 }
        }
        val filterText = if (fullBuffer) "none (full buffer)" else spec.describe()
        viewModelScope.launch(Dispatchers.IO) {
            val body = if (fullBuffer) {
                session.snapshotAll().joinToString("\n") { formatEntry(it, fullDate = true) }
            } else {
                buildVisibleText(visibleRows.orEmpty())
            }
            val header = listOf(
                "# LogCat Viewer export",
                "# Device  : ${device.label}",
                "# Exported: ${LocalDateTime.now().format(STAMP_FORMAT)}",
                "# Entries : $entryCount",
                "# Filter  : $filterText",
            ).joinToString("\n")
            try {
                val output = context.contentResolver.openOutputStream(uri, "wt")
                    ?: throw IllegalStateException("Could not open the destination file")
                output.use {
                    it.write((header + "\n\n" + body + "\n").toByteArray(Charsets.UTF_8))
                    it.flush()
                }
                withContext(Dispatchers.Main) {
                    notifyUser("Exported $entryCount entries")
                }
            } catch (exception: Exception) {
                withContext(Dispatchers.Main) {
                    notifyUser("Export failed: ${exception.message}")
                }
            }
        }
    }

    fun startRecording(uri: Uri) {
        if (stats.recording) {
            notifyUser("A recording is already running")
            return
        }
        val spec = currentSpec()
        val pids = pidsCache
        val visibleRows = rows.toList()
        val lineCount = visibleRows.size
        viewModelScope.launch {
            val initial = withContext(Dispatchers.Default) { buildVisibleText(visibleRows) }
            val started = withContext(Dispatchers.IO) {
                session.startRecording(context, uri, initial, lineCount, spec, pids)
            }
            if (!started) notifyUser("Could not start recording")
            stats = session.stats()
        }
    }

    fun stopRecording() {
        session.stopRecording(notify = true)
        stats = session.stats()
    }

    fun requestJumpToLive() {
        follow = true
        scrollToBottomTick++
    }

    // ------------------------------------------------------------------ settings/backend helpers
    private fun maybeAutoStart() {
        if (autoStartAttempted) return
        autoStartAttempted = true
        if (!settings.autoStart) return
        startStreaming()
    }

    private fun notifyUser(text: String) {
        messages.tryEmit(text)
    }

    private fun copyText(text: String) {
        clipboard.setPrimaryClip(ClipData.newPlainText("LogCat Viewer", text))
    }

    private fun buildVisibleText(rows: List<LogLineRow>): String = buildString {
        for (row in rows) {
            if (row.lineIndex == 0) {
                append(formatEntryHeader(row.entry, 0, fullDate = true))
            } else {
                append(row.entry.lines[row.lineIndex])
            }
            append('\n')
        }
    }

    fun backendNeedsAttention(): Boolean = backendStatus.kind == BackendKind.APP_ONLY

    companion object {
        private var autoStartAttempted = false
        private val STAMP_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        private val PACKAGE_PATTERNS = listOf(
            Regex("""Process:\s*([A-Za-z0-9_.]+(?::[A-Za-z0-9_.]+)?)"""),
            Regex("""ANR in\s+([A-Za-z0-9_.]+)"""),
            Regex("""Start proc \d+:([A-Za-z0-9_.:]+)"""),
            Regex("""Cmdline:\s*([A-Za-z0-9_.:]+)"""),
            Regex("""(?:Force stopping|Killing)\s+([A-Za-z0-9_.]+)"""),
        )
    }
}
