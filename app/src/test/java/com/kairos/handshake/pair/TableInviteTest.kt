package com.kairos.handshake.pair

import com.kairos.handshake.link.TestSigner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TableInviteTest {
    private val signer = TestSigner()

    @Test fun createdInviteRoundTripsThroughQrText() {
        val invite = TableInvite.create("Arun", signer.publicKeyB64)
        assertEquals(invite, TableInvite.parse(invite.encode()))
        assertEquals(16, invite.secretBytes.size)
    }

    @Test fun rejectsMalformedInvites() {
        val good = TableInvite.create("Arun", signer.publicKeyB64)
        assertNull(TableInvite.parse("hello"))
        assertNull(TableInvite.parse(good.copy(v = 2).encode()))
        assertNull(TableInvite.parse(good.copy(sessionSecret = "c2hvcnQ").encode()))
        assertNull(TableInvite.parse(good.copy(hostPub = "AAAA").encode()))
        assertNull(TableInvite.parse(good.copy(hostName = "").encode()))
    }
}
