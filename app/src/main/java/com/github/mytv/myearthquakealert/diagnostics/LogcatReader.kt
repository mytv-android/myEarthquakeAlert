package com.github.mytv.myearthquakealert.diagnostics

import java.util.concurrent.TimeUnit

data class LogcatLine(
    val time: String,
    val pid: Int,
    val tid: Int,
    val level: Char,
    val tag: String,
    val message: String,
)

data class LogcatReadResult(
    val lines: List<LogcatLine>,
    val exitCode: Int?,
    val output: String,
    val timedOut: Boolean,
    val error: String?,
)

object LogcatReader {

    private const val MAX_CAPTURE_LINES = 4000
    private val THREADTIME = Regex(
        """^(\d{2}-\d{2}\s+\d{2}:\d{2}:\d{2}\.\d+)\s+(\d+)\s+(\d+)\s+([VDIWEFAS])\s+(.*)$""",
    )

    fun buildCommand(fetchLines: Int): List<String> = listOf(
        "logcat", "-d", "-v", "threadtime", "-t", fetchLines.coerceIn(1, MAX_CAPTURE_LINES).toString(),
    )

    fun parseLine(line: String): LogcatLine? {
        val match = THREADTIME.matchEntire(line.trimEnd('\r')) ?: return null
        val rest = match.groupValues[5]
        val colon = rest.indexOf(':')
        val tag = (if (colon >= 0) rest.substring(0, colon) else rest).trim()
        val message = if (colon >= 0) rest.substring(colon + 1).trimStart(' ', '\t') else ""
        return LogcatLine(
            time = match.groupValues[1],
            pid = match.groupValues[2].toIntOrNull() ?: return null,
            tid = match.groupValues[3].toIntOrNull() ?: return null,
            level = match.groupValues[4][0],
            tag = tag,
            message = message,
        )
    }

    /** Severity ranks follow android.util.Log: V=0 … F/A=5; S is silent and excluded. */
    fun rankOf(level: Char): Int = when (level) {
        'V' -> 0
        'D' -> 1
        'I' -> 2
        'W' -> 3
        'E' -> 4
        'F', 'A' -> 5
        else -> 6
    }

    /** Newest [limit] matching lines, returned oldest first so a sequence reads chronologically. */
    fun filter(
        lines: List<LogcatLine>,
        appPid: Int?,
        minRank: Int,
        tag: String,
        query: String,
        limit: Int,
    ): List<LogcatLine> {
        val matched = ArrayList<LogcatLine>(minOf(limit, 32))
        for (line in lines.asReversed()) {
            if (appPid != null && line.pid != appPid) continue
            val rank = rankOf(line.level)
            if (rank < minRank || rank >= 6) continue
            if (tag.isNotBlank() && !line.tag.contains(tag, ignoreCase = true)) continue
            if (query.isNotBlank() &&
                !line.message.contains(query, ignoreCase = true) &&
                !line.tag.contains(query, ignoreCase = true)
            ) continue
            matched.add(line)
            if (matched.size >= limit) break
        }
        matched.reverse()
        return matched
    }

    fun read(fetchLines: Int, timeoutMs: Long = 5_000L): LogcatReadResult {
        val command = buildCommand(fetchLines)
        return try {
            val process = ProcessBuilder(command).redirectErrorStream(true).start()
            runCatching { process.outputStream.close() }
            val output = StringBuffer()
            val reader = Thread({
                runCatching {
                    process.inputStream.bufferedReader(Charsets.UTF_8).use { input ->
                        var count = 0
                        while (count < MAX_CAPTURE_LINES) {
                            val line = input.readLine() ?: break
                            output.append(line).append('\n')
                            count++
                        }
                    }
                }
            }, "harness-logcat-reader").apply {
                isDaemon = true
                start()
            }
            val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroyForcibly()
                runCatching { process.waitFor(500, TimeUnit.MILLISECONDS) }
            }
            reader.join(1_000)
            val text = output.toString()
            val lines = text.lineSequence().mapNotNull(::parseLine).toList()
            LogcatReadResult(
                lines = lines,
                exitCode = if (finished) runCatching { process.exitValue() }.getOrNull() else null,
                output = text,
                timedOut = !finished,
                error = null,
            )
        } catch (e: Exception) {
            LogcatReadResult(
                lines = emptyList(),
                exitCode = null,
                output = "",
                timedOut = false,
                error = e.message ?: e.javaClass.simpleName,
            )
        }
    }
}
