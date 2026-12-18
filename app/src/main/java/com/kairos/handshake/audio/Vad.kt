package com.kairos.handshake.audio

/**
 * Voice activity detection: cuts 16 kHz mono frames into speech segments
 * (min 0.5 s, max 8 s). Implemented with Silero VAD through sherpa-onnx in M2.
 */
interface Vad
