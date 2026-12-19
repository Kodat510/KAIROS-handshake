package com.kairos.handshake.deal

import com.kairos.handshake.identity.Crypto
import com.kairos.handshake.link.Seal
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SealTest {
    private val secret = Crypto.randomBytes(16)
    private val key = Seal.pairKey(secret, "sid", "a", "b")

    @Test fun pairKeyIsTheSameFromBothSides() {
        assertArrayEquals(key, Seal.pairKey(secret, "sid", "b", "a"))
    }

    @Test fun opensOnlyForTheAddresseeWithTheRightKey() {
        val plain = Crypto.utf8("{\"type\":\"DRAFT\"}")
        val sealed = Seal.seal(key, "sid", "a", "b", plain)
        assertArrayEquals(plain, Seal.open(key, "sid", "b", sealed))
        assertNull(Seal.open(key, "sid", "c", sealed))
        assertNull(Seal.open(Seal.pairKey(secret, "sid", "a", "c"), "sid", "b", sealed))
        assertNull(Seal.open(key, "other", "b", sealed))
        assertNull(Seal.open(key, "sid", "b", sealed.copy(from = "c")))
    }
}
