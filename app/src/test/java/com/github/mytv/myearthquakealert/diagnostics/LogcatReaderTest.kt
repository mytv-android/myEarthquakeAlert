package com.github.mytv.myearthquakealert.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LogcatReaderTest {

    @Test
    fun parseLineReadsThreadtimeFields() {
        val line = LogcatReader.parseLine(
            "12-22 20:30:01.123  1234  5678 W EewMonitorService: retry: source=wolfx 2",
        )
        assertEquals(
            LogcatLine(
                time = "12-22 20:30:01.123",
                pid = 1234,
                tid = 5678,
                level = 'W',
                tag = "EewMonitorService",
                message = "retry: source=wolfx 2",
            ),
            line,
        )
        val crash = LogcatReader.parseLine(
            "12-22 20:30:02.000 1234 1234 E AndroidRuntime: FATAL EXCEPTION: main",
        )
        assertEquals('E', crash?.level)
        assertEquals("AndroidRuntime", crash?.tag)
        assertEquals("FATAL EXCEPTION: main", crash?.message)
        assertNull(LogcatReader.parseLine("--------- beginning of main"))
        assertNull(LogcatReader.parseLine("plain text"))
    }

    @Test
    fun filterRespectsPidLevelTagQueryAndLimit() {
        val lines = listOf(
            LogcatReader.parseLine("12-22 20:30:00.000 100 100 D Net: old net log")!!,
            LogcatReader.parseLine("12-22 20:30:01.000 100 100 I Eew: hello")!!,
            LogcatReader.parseLine("12-22 20:30:02.000 200 200 E Other: other app error")!!,
            LogcatReader.parseLine("12-22 20:30:03.000 100 100 W Eew: warn 1")!!,
            LogcatReader.parseLine("12-22 20:30:04.000 100 100 E Alert: error 2")!!,
        )

        val recentApp = LogcatReader.filter(lines, appPid = 100, minRank = 2, tag = "", query = "", limit = 2)
        assertEquals(listOf("warn 1", "error 2"), recentApp.map { it.message })

        val tagged = LogcatReader.filter(lines, appPid = 100, minRank = 1, tag = "eew", query = "", limit = 10)
        assertEquals(listOf("hello", "warn 1"), tagged.map { it.message })

        val allAppsError = LogcatReader.filter(lines, appPid = null, minRank = 4, tag = "", query = "error", limit = 10)
        assertEquals(listOf("other app error", "error 2"), allAppsError.map { it.message })

        val debugAndUp = LogcatReader.filter(lines, appPid = 100, minRank = 1, tag = "", query = "", limit = 10)
        assertEquals(listOf("old net log", "hello", "warn 1", "error 2"), debugAndUp.map { it.message })
    }

    @Test
    fun ranksAndCommandsAreStable() {
        assertEquals(0, LogcatReader.rankOf('V'))
        assertEquals(1, LogcatReader.rankOf('D'))
        assertEquals(2, LogcatReader.rankOf('I'))
        assertEquals(3, LogcatReader.rankOf('W'))
        assertEquals(4, LogcatReader.rankOf('E'))
        assertEquals(5, LogcatReader.rankOf('F'))
        assertEquals(5, LogcatReader.rankOf('A'))
        assertEquals(6, LogcatReader.rankOf('S'))

        assertEquals(
            listOf("logcat", "-d", "-v", "threadtime", "-t", "300"),
            LogcatReader.buildCommand(300),
        )
        assertEquals("4000", LogcatReader.buildCommand(99999).last())
    }
}
