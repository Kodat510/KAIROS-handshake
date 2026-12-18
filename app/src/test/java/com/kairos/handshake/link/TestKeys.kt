package com.kairos.handshake.link

import com.kairos.handshake.identity.Crypto
import com.kairos.handshake.identity.LocalIdentity
import com.kairos.handshake.identity.Signer
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/** Software EC P-256 key standing in for the Keystore in JVM tests. */
class TestSigner : Signer {
    private val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    override val publicKeyB64: String = Crypto.b64(pair.public.encoded)
    override fun sign(data: ByteArray): String = Crypto.b64(
        Signature.getInstance(Crypto.SIGNATURE_ALGORITHM).run {
            initSign(pair.private)
            update(data)
            sign()
        },
    )
}

fun testIdentity(name: String, signer: Signer) =
    LocalIdentity(Crypto.hex(Crypto.randomBytes(16)), name, signer.publicKeyB64)
