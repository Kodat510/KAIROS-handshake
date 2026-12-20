package com.kairos.handshake.camera

import com.kairos.handshake.identity.Crypto
import java.io.File
import java.security.MessageDigest

/**
 * Photos attached to deal cards, in app-private storage as `photos/<sha256>.jpg`. The file name is the
 * SHA-256 that goes into the deal's canonical bytes, so a stored photo can be checked against its deal.
 */
class PhotoStore(filesDir: File) {
    private val dir = File(filesDir, DIR)

    /** Saves JPEG bytes and returns their SHA-256 (hex). */
    fun save(jpeg: ByteArray): String {
        val sha = sha256(jpeg)
        dir.mkdirs()
        val target = file(sha)
        if (!target.exists()) {
            val tmp = File(dir, "$sha.part")
            tmp.writeBytes(jpeg)
            check(tmp.renameTo(target)) { "could not store photo" }
        }
        return sha
    }

    /** The photo for [sha256], or null if this phone does not have it (it was taken on the other phone). */
    fun get(sha256: String): File? = file(sha256).takeIf { SHA.matches(sha256) && it.isFile }

    fun deleteAll() {
        dir.deleteRecursively()
    }

    private fun file(sha256: String) = File(dir, "$sha256.jpg")

    companion object {
        private const val DIR = "photos"
        val SHA = Regex("^[0-9a-f]{64}$")

        fun sha256(bytes: ByteArray): String = Crypto.hex(MessageDigest.getInstance("SHA-256").digest(bytes))
    }
}
