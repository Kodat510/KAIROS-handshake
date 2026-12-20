package com.kairos.handshake.identity

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.core.content.edit
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/**
 * This phone's identity: random 128-bit device id, display name, and an EC P-256 key pair in the
 * Android Keystore (StrongBox when available). The private key never leaves the Keystore.
 */
class IdentityStore(context: Context) : Signer {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val keyStore: KeyStore by lazy { KeyStore.getInstance(KEYSTORE).apply { load(null) } }

    val name: String? get() = prefs.getString(KEY_NAME, null)

    val strongBox: Boolean get() = prefs.getBoolean(KEY_STRONGBOX, false)

    val hasIdentity: Boolean get() = name != null && keyStore.containsAlias(ALIAS)

    val deviceId: String
        get() = prefs.getString(KEY_ID, null)
            ?: Crypto.hex(Crypto.randomBytes(16)).also { prefs.edit { putString(KEY_ID, it) } }

    /** Creates the key pair and device id if missing and saves the name. Slow with StrongBox: call off the main thread. */
    fun create(displayName: String) {
        if (!keyStore.containsAlias(ALIAS)) {
            val usedStrongBox = runCatching { generate(strongBox = true) }.isSuccess ||
                run { generate(strongBox = false); false }
            prefs.edit { putBoolean(KEY_STRONGBOX, usedStrongBox) }
        }
        deviceId
        prefs.edit { putString(KEY_NAME, displayName.trim()) }
    }

    fun local(): LocalIdentity = LocalIdentity(deviceId, name.orEmpty(), publicKeyB64)

    override val publicKeyB64: String
        get() = Crypto.b64(keyStore.getCertificate(ALIAS).publicKey.encoded)

    override fun sign(data: ByteArray): String {
        val key = keyStore.getKey(ALIAS, null) as PrivateKey
        return Crypto.b64(
            Signature.getInstance(Crypto.SIGNATURE_ALGORITHM).run {
                initSign(key)
                update(data)
                sign()
            },
        )
    }

    /** Delete all: removes the key pair from the Keystore and forgets the device id and name. */
    fun delete() {
        if (keyStore.containsAlias(ALIAS)) keyStore.deleteEntry(ALIAS)
        prefs.edit(commit = true) { clear() }
    }

    private fun generate(strongBox: Boolean) {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setIsStrongBoxBacked(strongBox)
            .build()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, KEYSTORE).apply { initialize(spec) }.generateKeyPair()
    }

    companion object {
        private const val KEYSTORE = "AndroidKeyStore"
        private const val ALIAS = "handshake_identity"
        private const val PREFS = "identity"
        private const val KEY_NAME = "name"
        private const val KEY_ID = "device_id"
        private const val KEY_STRONGBOX = "strongbox"

        fun isValidName(name: String): Boolean = name.trim().length in 1..LocalIdentity.MAX_NAME_LENGTH
    }
}
