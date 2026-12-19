package com.kairos.handshake.packs

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** manifest.json inside a pack zip. Informational: the app trusts only the hashes compiled into [com.kairos.handshake.Pack]. */
@Serializable
data class PackManifest(
    val pack: String,
    val version: Int,
    val files: List<Entry>,
) {
    @Serializable
    data class Entry(val path: String, val size: Long, val sha256: String)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): PackManifest? = runCatching { json.decodeFromString(serializer(), text) }.getOrNull()
    }
}
