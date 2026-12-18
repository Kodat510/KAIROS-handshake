package com.kairos.handshake.identity

import java.security.KeyFactory
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Pure JVM crypto helpers. Private keys live in the Android Keystore; see [IdentityStore]. */
object Crypto {
    const val SIGNATURE_ALGORITHM = "SHA256withECDSA"
    private const val HMAC_ALGORITHM = "HmacSHA256"
    private val random = SecureRandom()

    fun randomBytes(size: Int): ByteArray = ByteArray(size).also(random::nextBytes)

    fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    fun unb64(text: String): ByteArray = Base64.getDecoder().decode(text)
    fun b64url(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    fun unb64url(text: String): ByteArray = Base64.getUrlDecoder().decode(text)

    fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    fun utf8(text: String): ByteArray = text.toByteArray(Charsets.UTF_8)

    fun publicKey(b64X509: String): PublicKey =
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(unb64(b64X509)))

    /** True only for a valid base64 DER ECDSA signature by [publicKeyB64] over [data]. Never throws. */
    fun verify(publicKeyB64: String, data: ByteArray, signatureB64: String): Boolean = runCatching {
        Signature.getInstance(SIGNATURE_ALGORITHM).run {
            initVerify(publicKey(publicKeyB64))
            update(data)
            verify(unb64(signatureB64))
        }
    }.getOrDefault(false)

    fun hmac(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance(HMAC_ALGORITHM).run {
            init(SecretKeySpec(key, HMAC_ALGORITHM))
            doFinal(data)
        }

    /** Constant-time comparison of a base64 MAC against the expected bytes. Never throws. */
    fun macMatches(expected: ByteArray, macB64: String): Boolean =
        runCatching { MessageDigest.isEqual(expected, unb64(macB64)) }.getOrDefault(false)
}

/** Something that can sign with this phone's identity key. */
interface Signer {
    val publicKeyB64: String
    /** Base64 DER signature over [data]. */
    fun sign(data: ByteArray): String
}

data class LocalIdentity(val id: String, val name: String, val publicKeyB64: String) {
    /** First 12 hex characters of the device id, used in Nearby endpoint names. */
    val shortId: String get() = id.take(SHORT_ID_LENGTH)

    companion object {
        const val SHORT_ID_LENGTH = 12
        const val MAX_NAME_LENGTH = 24
        private val ID_PATTERN = Regex("^[0-9a-f]{32}$")
        fun isValidId(id: String) = ID_PATTERN.matches(id)
    }
}
