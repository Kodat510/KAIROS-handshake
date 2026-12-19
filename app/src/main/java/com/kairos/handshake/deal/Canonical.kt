package com.kairos.handshake.deal

import com.kairos.handshake.link.DealWire

/**
 * The exact bytes both phones sign: UTF-8 JSON of the deal's fields with keys in sorted order, no
 * whitespace, absent optional keys omitted, strings escaped by [escape]. Built by hand, never by a
 * serializer, so both phones produce identical bytes whatever library version they run.
 */
object Canonical {
    fun bytes(d: DealWire): ByteArray = json(d).toByteArray(Charsets.UTF_8)

    /** The receiver's Done signature covers the deal bytes followed by "DONE". */
    fun doneBytes(d: DealWire): ByteArray = bytes(d) + "DONE".toByteArray(Charsets.UTF_8)

    fun json(d: DealWire): String {
        // Sorted keys: createdAt, dueIso, id, item, ownerId, photoSha256, receiverId, sourceText.
        val fields = buildList {
            add("createdAt" to d.createdAt.toString())
            d.dueIso?.let { add("dueIso" to quote(it)) }
            add("id" to quote(d.id))
            add("item" to quote(d.item))
            add("ownerId" to quote(d.ownerId))
            d.photoSha256?.let { add("photoSha256" to quote(it)) }
            add("receiverId" to quote(d.receiverId))
            add("sourceText" to quote(d.sourceText))
        }
        check(fields.map { it.first } == fields.map { it.first }.sorted())
        return fields.joinToString(",", "{", "}") { (k, v) -> "${quote(k)}:$v" }
    }

    private fun quote(s: String) = "\"${escape(s)}\""

    /** JSON string escaping: quote, backslash and control characters; everything else as is (UTF-8). */
    fun escape(s: String): String = buildString(s.length) {
        s.forEach { c ->
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
            }
        }
    }
}
