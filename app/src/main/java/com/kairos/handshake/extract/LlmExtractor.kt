package com.kairos.handshake.extract

/**
 * Field extraction with FunctionGemma 270M through LiteRT-LM, one tool `create_deal`.
 * Loaded lazily when a sentence passes PromiseRules, unloaded after 60 s idle. M3.
 */
interface LlmExtractor
