package com.kairos.handshake.deal

import com.kairos.handshake.extract.Text
import com.kairos.handshake.listen.PeerSpeech

/** A table member other than this phone's owner. */
data class Member(val id: String, val name: String)

/**
 * Who a promise is for (CLAUDE.md section 7, "Who is the receiver"). The speaker is always the owner.
 * 1. a roster name said in the sentence;
 * 2. the member whose owner-matched SPEAKING ended most recently before the sentence, within 20 s;
 * 3. otherwise null: the card asks "To whom?" and nothing is sent until the owner picks.
 */
object ReceiverResolver {
    const val WINDOW_MS = 20_000L

    fun resolve(sentence: String, sentenceStartMs: Long, others: List<Member>, peerSpeech: List<PeerSpeech>): Member? {
        val text = Text.normalize(sentence)
        val named = others.filter { it.name.isNotBlank() && Text.phraseRegex(Text.normalize(it.name)).containsMatchIn(text) }
        if (named.size == 1) return named.first()
        if (named.size > 1) return null
        val byId = others.associateBy { it.id }
        return peerSpeech
            .filter { it.ownerMatched && it.memberId in byId }
            .filter { it.endMs <= sentenceStartMs && sentenceStartMs - it.endMs <= WINDOW_MS }
            .maxByOrNull { it.endMs }
            ?.let { byId[it.memberId] }
    }
}
