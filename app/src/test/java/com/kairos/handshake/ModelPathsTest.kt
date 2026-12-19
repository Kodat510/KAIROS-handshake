package com.kairos.handshake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelPathsTest {
    @Test fun pathsAreUniqueAndRelative() {
        assertEquals(ModelPaths.all.size, ModelPaths.all.toSet().size)
        ModelPaths.all.forEach { assertFalse(it, it.startsWith("/") || it.contains("..")) }
    }

    @Test fun everyFileHasAFullSha256() {
        Pack.entries.flatMap { it.files }.forEach { assertTrue(it.path, it.sha256.matches(Regex("[0-9a-f]{64}"))) }
    }

    @Test fun packIdsMatchTheReleaseZipNames() {
        assertEquals(listOf("core", "en", "hi", "ta", "kn", "llm"), Pack.entries.map { it.id })
        assertEquals(Pack.TAMIL, Pack.byId("ta"))
    }

    @Test fun assetsLiveUnderModels() {
        assertTrue(ModelPaths.asset(ModelPaths.LLM).startsWith("models/"))
        assertEquals("asr-kn/model.int8.onnx", ModelPaths.asr("kn").model)
    }
}
