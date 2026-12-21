package com.logcatviewer.mobile.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadtimeParserTest {
    private val line1 =
        "2026-11-21 09:10:32.448  8666  8666 I ActivityManager: " +
            "Start proc 8666:com.example.shop/u0a231 for activity"
    private val line2 =
        "2026-11-21 09:10:33.001  8666  8670 D OkHttp: " +
            "<-- 200 OK https://api.example.shop/v1/catalog (118ms)"
    private val line3 =
        "2026-11-21 09:10:33.250  8666  8670 E AndroidRuntime: " +
            "java.lang.NullPointerException: boom"
    private val continuation = "\tat com.example.shop.Main.onCreate(Main.java:42)"

    private fun parse(text: String, hasYear: Boolean = true): List<LogEntry> {
        val parser = ThreadtimeParser(hasYear = hasYear)
        val entries = mutableListOf<LogEntry>()
        text.split('\n').forEach { line ->
            parser.feedLine(line).newEntry?.let(entries::add)
        }
        return entries
    }

    @Test
    fun parsesEntries() {
        val entries = parse("$line1\n$line2\n")
        assertEquals(2, entries.size)
        val first = entries[0]
        assertEquals(8666, first.pid)
        assertEquals(8666, first.tid)
        assertEquals('I', first.level)
        assertEquals("ActivityManager", first.tag)
        assertTrue(first.message.contains("Start proc"))
        assertEquals("09:10:32.448", first.timeShort)
        assertEquals("2026-11-21", first.dateStr)
        assertEquals("OkHttp", entries[1].tag)
    }

    @Test
    fun continuationLinesAreMerged() {
        val entries = parse("$line3\n$continuation\n")
        assertEquals(1, entries.size)
        assertEquals(2, entries[0].lineCount)
        assertTrue(entries[0].message.contains("at com.example.shop"))
    }

    @Test
    fun dividerIsIgnored() {
        val entries = parse(
            "--------- beginning of main\n$line1\n" +
                "--------- beginning of crash\n$line2\n",
        )
        assertEquals(2, entries.size)
    }

    @Test
    fun noYearFormatInfersYear() {
        val plain = "11-21 09:10:32.448  8666  8666 I ActivityManager: hello\n"
        val entries = parse(plain, hasYear = false)
        assertEquals(1, entries.size)
        assertEquals(2026, entries[0].zoned.year)
    }

    @Test
    fun tagWithSpacesIsTrimmed() {
        val line = "2026-11-21 09:10:32.448  1  1 W MyTag : hello"
        val entries = parse("$line\n")
        assertEquals(1, entries.size)
        assertEquals("MyTag", entries[0].tag)
        assertEquals("hello", entries[0].message)
    }
}
