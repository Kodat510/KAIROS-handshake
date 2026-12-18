package com.kairos.handshake.audio

/**
 * Owner voice check: speaker embedding of a segment, cosine similarity against the
 * enrolled average. Segments below threshold are dropped in memory. Implemented in M2.
 */
interface SpeakerCheck
