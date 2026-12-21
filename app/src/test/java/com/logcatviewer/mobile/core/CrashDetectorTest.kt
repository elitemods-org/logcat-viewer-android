package com.logcatviewer.mobile.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class CrashDetectorTest {
    private val start = ZonedDateTime.of(
        2026, 11, 21, 10, 0, 0, 0, ZoneId.systemDefault(),
    ).toInstant().toEpochMilli()

    private val detector = CrashDetector()

    private fun entry(
        offsetMs: Long,
        pid: Int,
        level: Char,
        tag: String,
        message: String,
    ) = LogEntry(
        ts = start + offsetMs,
        pid = pid,
        tid = pid,
        level = level,
        tag = tag,
        initialMessage = message,
    ).also { it.seq = offsetMs + 1 }

    private fun feedJava() {
        val lines = listOf(
            Triple('E', "AndroidRuntime", "FATAL EXCEPTION: main"),
            Triple('E', "AndroidRuntime", "Process: com.example.shop, PID: 4321"),
            Triple(
                'E',
                "AndroidRuntime",
                "java.lang.NullPointerException: Attempt to invoke virtual method on null",
            ),
            Triple(
                'E',
                "AndroidRuntime",
                "\tat com.example.shop.ui.DetailFragment.onViewCreated(DetailFragment.kt:87)",
            ),
            Triple(
                'E',
                "AndroidRuntime",
                "\tat androidx.fragment.app.Fragment.performViewCreated(Fragment.java:3128)",
            ),
        )
        lines.forEachIndexed { index, (level, tag, message) ->
            detector.feed(entry(index.toLong(), 4321, level, tag, message))
        }
    }

    @Test
    fun javaCrashBlock() {
        feedJava()
        assertEquals(1, detector.blocks.size)
        val block = detector.blocks[0]
        assertEquals("Java", block.kind)
        assertEquals("com.example.shop", block.packageName)
        assertTrue(block.title.contains("NullPointerException"))
        assertEquals(5, block.lineCount)
        assertFalse(block.closed)
    }

    @Test
    fun nativeCrashDoesNotSplitOnTombstoneHeader() {
        val lines = listOf(
            Triple(
                'F',
                "libc",
                "Fatal signal 11 (SIGSEGV), code 1 (SEGV_MAPERR), fault addr 0x10 in tid 4321",
            ),
            Triple('F', "DEBUG", "*** *** *** *** *** *** *** *** *** *** *** ***"),
            Triple('F', "DEBUG", "Build fingerprint: 'samsung/r0s/r0s:16/user'"),
            Triple('F', "DEBUG", "Cmdline: com.example.shop"),
            Triple('F', "DEBUG", "backtrace:"),
            Triple('F', "DEBUG", "      #00 pc 00000000000a41f0  /data/app/librender.so"),
        )
        lines.forEachIndexed { index, (level, tag, message) ->
            detector.feed(entry(index.toLong(), 4321, level, tag, message))
        }
        assertEquals(1, detector.blocks.size)
        val block = detector.blocks[0]
        assertEquals("Native", block.kind)
        assertEquals("com.example.shop", block.packageName)
        assertTrue(block.title.contains("Fatal signal"))
        assertEquals(6, block.lineCount)
    }

    @Test
    fun vendorCrashPreludeAndCrashDumpTombstone() {
        val data = listOf(
            Triple(7079, 'E' to "CRASH", "signal 11 (SIGSEGV), code 1 (SEGV_MAPERR), fault addr --------"),
            Triple(7079, 'E' to "CRASH", "    x0  b400007b1b97e010  x1  00000000ffffffff"),
            Triple(
                7079,
                'F' to "libc",
                "Fatal signal 11 (SIGSEGV), code 1 (SEGV_MAPERR), fault addr " +
                    "0x7cb2c06ffc in tid 7079 (.fategrandorder), pid 7079 " +
                    "(.fategrandorder)",
            ),
            Triple(718, 'I' to "tombstoned", "received crash request for pid 7079"),
            Triple(7388, 'I' to "crash_dump64", "performing dump of process 7079 (target tid = 7079)"),
            Triple(7388, 'F' to "DEBUG", "*** *** *** *** *** *** *** *** *** ***"),
            Triple(
                7388,
                'F' to "DEBUG",
                "pid: 7079, tid: 7079, name: .fategrandorder  >>> " +
                    "com.aniplex.fategrandorder <<<",
            ),
            Triple(7388, 'F' to "DEBUG", "backtrace:"),
            Triple(
                7388,
                'F' to "DEBUG",
                "      #00 pc 0000000000324430  /apex/com.android.art/lib64/libart.so",
            ),
        )
        data.forEachIndexed { index, (pid, levelTag, message) ->
            detector.feed(entry(index.toLong(), pid, levelTag.first, levelTag.second, message))
        }
        assertEquals(1, detector.blocks.size)
        val block = detector.blocks[0]
        assertEquals("Native", block.kind)
        assertEquals(7079, block.pid)
        assertEquals("com.aniplex.fategrandorder", block.packageName)
        assertEquals(9, block.lineCount)
        assertTrue(block.title.contains("signal 11"))
        assertTrue(block.entries.all { it.crashPid == 7079 })
        assertTrue(block.entries.any { it.pid == 7388 && it.tag == "DEBUG" })
    }

    @Test
    fun anrBlock() {
        detector.feed(
            entry(
                0, 900, 'E', "ActivityManager",
                "ANR in com.example.shop (com.example.shop/.MainActivity)",
            ),
        )
        detector.feed(
            entry(
                10, 900, 'E', "ActivityManager",
                "Reason: Input dispatching timed out",
            ),
        )
        assertEquals(1, detector.blocks.size)
        assertEquals("ANR", detector.blocks[0].kind)
        assertEquals("com.example.shop", detector.blocks[0].packageName)
    }

    @Test
    fun newCrashStartsNewBlock() {
        feedJava()
        detector.feed(entry(1000, 5000, 'E', "AndroidRuntime", "FATAL EXCEPTION: main"))
        assertEquals(2, detector.blocks.size)
        assertEquals("Java", detector.blocks[0].kind)
    }

    @Test
    fun lateLineDoesNotExtendBlock() {
        detector.feed(entry(0, 4321, 'E', "AndroidRuntime", "FATAL EXCEPTION: main"))
        detector.feed(
            entry(
                10_000, 4321, 'E', "AndroidRuntime",
                "    at com.example.shop.Late.call(Late.kt:10)",
            ),
        )
        assertEquals(1, detector.blocks.size)
        assertEquals(1, detector.blocks[0].lineCount)
    }

    @Test
    fun reportContainsDeviceAndFrames() {
        feedJava()
        val report = buildCrashReport(
            detector.blocks[0].toSnapshot(),
            mapOf(
                "model" to "SM-S901B",
                "manufacturer" to "samsung",
                "release" to "16",
                "sdk" to "36",
                "fingerprint" to "samsung/r0s/r0s:16/user",
            ),
            mapOf("versionName" to "1.4.2", "versionCode" to "231"),
        )
        assertTrue(report.contains("CRASH REPORT"))
        assertTrue(report.contains("com.example.shop"))
        assertTrue(report.contains("NullPointerException"))
        assertTrue(report.contains("DetailFragment.kt:87"))
        assertTrue(report.contains("Android 16"))
        assertTrue(report.contains("1.4.2"))
    }
}
