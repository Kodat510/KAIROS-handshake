package com.kairos.handshake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ModelPathsTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun pathsAreUniqueAndRelative() {
        assertEquals(ModelPaths.all.size, ModelPaths.all.toSet().size)
        ModelPaths.all.forEach { assertFalse(it, it.startsWith("/") || it.contains("..")) }
    }

    @Test fun missingListsOnlyRequiredFilesNotPresent() {
        val files = tmp.root
        assertEquals(ModelPaths.required, ModelPaths.missing(files))

        val vad = ModelPaths.file(files, ModelPaths.VAD)
        vad.parentFile!!.mkdirs()
        vad.writeText("x")
        assertFalse(ModelPaths.VAD in ModelPaths.missing(files))
        assertEquals(File(files, "models/vad/silero_vad.onnx"), vad)
    }

    @Test fun assetPathIsUnderModels() {
        assertTrue(ModelPaths.asset(ModelPaths.LLM).startsWith("models/"))
    }
}
