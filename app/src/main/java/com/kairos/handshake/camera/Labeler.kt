package com.kairos.handshake.camera

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Names what is in a photo, on the phone. */
interface Labeler {
    /** Up to [MAX] labels above [MIN_CONFIDENCE], best first; empty if labeling fails. */
    suspend fun label(bitmap: Bitmap): List<String>

    companion object {
        const val MAX = 3
        const val MIN_CONFIDENCE = 0.6f
    }
}

/** ML Kit image labeling with the bundled base model (no download, no network). */
class MlKitLabeler : Labeler {
    private val client by lazy {
        ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(Labeler.MIN_CONFIDENCE).build())
    }

    override suspend fun label(bitmap: Bitmap): List<String> = suspendCancellableCoroutine { cont ->
        client.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { labels ->
                cont.resume(labels.sortedByDescending { it.confidence }.take(Labeler.MAX).map { it.text })
            }
            .addOnFailureListener { cont.resume(emptyList()) }
    }
}
