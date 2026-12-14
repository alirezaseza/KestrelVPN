package com.kestrel.vpn.util

import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * In-memory, privacy-safe event ring buffer for field debugging. Never uploaded; the user can copy
 * it from Settings. IPs, UUIDs and long secrets are redacted on write.
 *
 * The optional file mirror keeps the events right before a crash. It keeps one stream open (no
 * open/close per line), flushes every line so a native crash loses nothing, and is size-capped:
 * when it grows past [MAX_FILE_BYTES] it is rewritten with just the current ring buffer.
 */
object DiagnosticsLog {
    private const val MAX = 300
    private const val MAX_FILE_BYTES = 192L * 1024L
    private const val PREVIOUS_SESSION_LINES = 120

    private val lines = ArrayDeque<String>()
    private var file: File? = null
    private var out: OutputStream? = null
    private var fileBytes = 0L
    private var previousSession: String = ""
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val ipv4 = Regex("""\b\d{1,3}(\.\d{1,3}){3}\b""")
    // Full form (8 groups) or any compressed form containing "::". Plain "12:34:56" times and
    // MAC-like "aa:bb:cc" strings are deliberately NOT matched.
    private val ipv6 = Regex(
        """(?<![0-9a-fA-F:])(?:""" +
            """(?:[0-9a-fA-F]{1,4}:){7}[0-9a-fA-F]{1,4}""" +
            """|(?:[0-9a-fA-F]{1,4}:){1,7}:(?:[0-9a-fA-F]{1,4}(?::[0-9a-fA-F]{1,4}){0,6})?""" +
            """|::(?:[0-9a-fA-F]{1,4}(?::[0-9a-fA-F]{1,4}){0,6})?""" +
            """)(?![0-9a-fA-F:])"""
    )
    private val uuid = Regex("""[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}""")
    private val longToken = Regex("""[A-Za-z0-9+/_=-]{32,}""")

    fun redact(text: String): String = text
        .replace(uuid, "<uuid>")
        .replace(ipv4, "<ip>")
        .replace(ipv6, "<ip6>")
        .replace(longToken, "<secret>")

    /**
     * Mirrors the log to a small file so the events right before a crash (even a native one that kills the
     * process instantly) can be read after the next start. Local only, same redaction as the in-memory log.
     */
    @Synchronized
    fun attachFile(target: File) {
        closeStream()
        file = target
        previousSession = runCatching {
            target.readText().lines().takeLast(PREVIOUS_SESSION_LINES).joinToString("\n")
        }.getOrDefault("")
        fileBytes = 0L
        out = runCatching { FileOutputStream(target, false) }.getOrNull()
    }

    /** Stops mirroring to the file (the in-memory buffer keeps working). */
    @Synchronized
    fun detachFile() {
        closeStream()
        file = null
    }

    @Synchronized
    fun add(tag: String, message: String) {
        val ts = timeFormat.format(Date())
        val line = "$ts [$tag] ${redact(message)}"
        lines.addLast(line)
        while (lines.size > MAX) lines.removeFirst()
        appendToFile(line)
    }

    @Synchronized
    fun dump(): String {
        val cur = lines.joinToString("\n")
        return if (previousSession.isBlank()) cur else "--- previous session (last lines before it ended) ---\n$previousSession\n--- this session ---\n$cur"
    }

    @Synchronized
    fun clear() = lines.clear()

    private fun appendToFile(line: String) {
        val stream = out ?: return
        try {
            val bytes = (line + "\n").toByteArray(Charsets.UTF_8)
            stream.write(bytes)
            stream.flush()
            fileBytes += bytes.size
            if (fileBytes > MAX_FILE_BYTES) rewriteFromBuffer()
        } catch (t: Throwable) {
            // Disk full / removed: keep logging in memory only.
            closeStream()
        }
    }

    private fun rewriteFromBuffer() {
        val target = file ?: return
        closeStream()
        val bytes = (lines.joinToString("\n") + "\n").toByteArray(Charsets.UTF_8)
        val stream = FileOutputStream(target, false)
        stream.write(bytes)
        stream.flush()
        out = stream
        fileBytes = bytes.size.toLong()
    }

    private fun closeStream() {
        runCatching { out?.close() }
        out = null
    }
}
