package com.kairos.handshake.audio

/**
 * Speech to text for one kept segment. Text stays in memory only, for at most 30 s.
 * Implementations in M2: sherpa-onnx offline recognizer, and the Android on-device
 * SpeechRecognizer fallback behind a setting.
 */
interface Asr
