package com.logcatviewer.mobile.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FiltersTest {
    private val now = 1_763_700_000_000L

    private fun entry(
        pid: Int = 100,
        level: Char = 'I',
        tag: String = "App",
        message: String = "hello",
        crashId: Int? = null,
        crashPid: Int? = null,
    ) = LogEntry(now, pid, pid, level, tag, message).apply {
        this.crashId = crashId
        crashStart = crashId != null
        this.crashPid = crashPid
    }

    private val app = entry(pid = 100, level = 'I', tag = "App", message = "loaded catalog")
    private val system = entry(
        pid = 500,
        level = 'I',
        tag = "ActivityManager",
        message = "Start proc 100:com.example.shop for activity",
    )
    private val error = entry(pid = 100, level = 'E', tag = "Network", message = "timeout")
    private val crash = entry(
        pid = 100,
        level = 'E',
        tag = "AndroidRuntime",
        message = "FATAL EXCEPTION",
        crashId = 1,
    )

    @Test
    fun levelFilter() {
        val spec = FilterSpec(levels = setOf('E'))
        assertFalse(spec.matches(app, PidSet.EMPTY))
        assertTrue(spec.matches(error, PidSet.EMPTY))
    }

    @Test
    fun textFilterIsCaseInsensitiveAndSearchesTag() {
        assertTrue(FilterSpec(text = "CATALOG").matches(app, PidSet.EMPTY))
        assertTrue(FilterSpec(text = "network").matches(error, PidSet.EMPTY))
    }

    @Test
    fun negatedText() {
        val spec = FilterSpec(text = "catalog", negateText = true)
        assertFalse(spec.matches(app, PidSet.EMPTY))
        assertTrue(spec.matches(error, PidSet.EMPTY))
    }

    @Test
    fun packageFilterByPid() {
        val spec = FilterSpec(packages = listOf("com.example.shop"), smartMatch = false)
        assertTrue(spec.matches(app, PidSet(setOf(100))))
        assertFalse(spec.matches(system, PidSet(setOf(100))))
    }

    @Test
    fun packageSmartMatch() {
        val spec = FilterSpec(packages = listOf("com.example.shop"), smartMatch = true)
        assertTrue(spec.matches(system, PidSet(setOf(100))))
    }

    @Test
    fun pidFilter() {
        val spec = FilterSpec(pid = 100)
        assertTrue(spec.matches(app, PidSet.EMPTY))
        assertFalse(spec.matches(system, PidSet(setOf(100))))
    }

    @Test
    fun pidSearchTokenParsing() {
        var (pids, text) = extractPidTokens("pid:5455 timeout")
        assertEquals(setOf(5455), pids)
        assertEquals("timeout", text)

        val parsed = extractPidTokens("PID = 42")
        assertEquals(setOf(42), parsed.first)
        assertEquals("", parsed.second)

        assertEquals(setOf(7, 9), extractPidTokens("pid 7 pid:9").first)
        assertEquals("", extractPidTokens("pid 7 pid:9").second)
        assertEquals(setOf(5455), extractPidTokens("5455").first)
    }

    @Test
    fun pidSearchMatchesEntryAndMessageMentions() {
        val spec = FilterSpec(searchPids = setOf(5455))
        assertTrue(spec.matches(entry(pid = 5455, message = "anything"), PidSet.EMPTY))
        assertTrue(
            spec.matches(
                entry(pid = 900, tag = "ActivityManager", message = "Process 5455 has died"),
                PidSet.EMPTY,
            ),
        )
        assertFalse(spec.matches(entry(pid = 900, message = "unrelated"), PidSet.EMPTY))
    }

    @Test
    fun pidSearchOverridesPackageFilter() {
        val spec = FilterSpec(
            searchPids = setOf(5455),
            packages = listOf("com.something.else"),
            smartMatch = false,
        )
        assertTrue(spec.matches(entry(pid = 5455, message = "hello"), PidSet.EMPTY))
    }

    @Test
    fun pidSearchWithText() {
        val spec = FilterSpec(searchPids = setOf(5455), text = "timeout")
        assertTrue(spec.matches(entry(pid = 5455, message = "network timeout"), PidSet.EMPTY))
        assertFalse(spec.matches(entry(pid = 5455, message = "all good"), PidSet.EMPTY))
    }

    @Test
    fun packageFilterMatchesDeathLineByKnownPid() {
        val spec = FilterSpec(packages = listOf("com.example.shop"), smartMatch = true)
        val item = entry(pid = 900, tag = "ActivityManager", message = "Process 5455 has died")
        assertTrue(spec.matches(item, PidSet(setOf(5455))))
    }

    @Test
    fun crashDumpEntriesFollowAppPid() {
        val debug = entry(
            pid = 7388,
            tag = "DEBUG",
            message = "      #00 pc 0000000000324430  libart.so",
            crashId = 1,
            crashPid = 7079,
        )
        assertTrue(FilterSpec(pid = 7079).matches(debug, PidSet.EMPTY))
        assertTrue(FilterSpec(pid = 7388).matches(debug, PidSet(setOf(7079))))
        assertTrue(FilterSpec(searchPids = setOf(7079)).matches(debug, PidSet.EMPTY))
        val pkgSpec = FilterSpec(
            packages = listOf("com.aniplex.fategrandorder"),
            smartMatch = false,
        )
        assertTrue(pkgSpec.matches(debug, PidSet(setOf(7079))))
        assertFalse(pkgSpec.matches(debug, PidSet.EMPTY))
    }

    @Test
    fun crashOnly() {
        val spec = FilterSpec(crashOnly = true)
        assertFalse(spec.matches(error, PidSet.EMPTY))
        assertTrue(spec.matches(crash, PidSet.EMPTY))
    }

    @Test
    fun tagIncludeAndExclude() {
        val include = FilterSpec(includeTags = listOf("net"))
        assertTrue(include.matches(error, PidSet.EMPTY))
        assertFalse(include.matches(app, PidSet.EMPTY))

        val exclude = FilterSpec(excludeTags = listOf("net"))
        assertTrue(exclude.matches(app, PidSet.EMPTY))
        assertFalse(exclude.matches(error, PidSet.EMPTY))
    }

    @Test
    fun emptyLevelsMatchNothing() {
        assertFalse(FilterSpec(levels = emptySet()).matches(app, PidSet.EMPTY))
    }
}
