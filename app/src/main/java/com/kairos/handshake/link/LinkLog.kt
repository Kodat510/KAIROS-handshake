package com.kairos.handshake.link

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Formats link log lines for the screen and for "Copy log". */
object LinkLog {
    fun line(entry: LogLine): String = "${time(entry.ts)}  ${entry.text}"

    /** Header lines first, then the log oldest first, ready to paste into a bug report. */
    fun export(header: List<String>, newestFirst: List<LogLine>): String =
        (header + "" + newestFirst.asReversed().map(::line)).joinToString("\n")

    private fun time(ts: Long): String = SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT).format(Date(ts))
}
