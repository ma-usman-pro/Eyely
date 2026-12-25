package com.eyely.app.camera

import android.graphics.Bitmap
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import java.util.concurrent.Executors

class EyelyImageAnalyzer(
    private val gate: LatestFrameGate = LatestFrameGate(),
    private val onFrame: (FrameMetadata) -> Unit = {},
    private val shouldCapture: () -> Boolean = { false },
    private val onBitmap: (Bitmap, Long) -> Unit = { _, _ -> },
    private val onCaptureFailed: () -> Unit = {}
) : ImageAnalysis.Analyzer {
    override fun analyze(image: ImageProxy) {
        try {
            val now = System.currentTimeMillis()
            if (shouldCapture()) {
                val bitmap = ImageProxyConverter.toBitmap(image)
                if (bitmap != null) onBitmap(bitmap, now) else onCaptureFailed()
            } else if (gate.accept(now)) {
                onFrame(FrameMetadata(now, image.width, image.height, image.imageInfo.rotationDegrees))
            }
        } catch (e: Exception) {
            if (shouldCapture()) onCaptureFailed()
        } finally {
            image.close()
        }
    }
}

fun latestFrameAnalysis(analyzer: EyelyImageAnalyzer): ImageAnalysis =
    ImageAnalysis.Builder()
        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        .build()
        .also { it.setAnalyzer(Executors.newSingleThreadExecutor(), analyzer) }

data class MobileDetection(
    val label: String,
    val rawScore: Float,
    val xMin: Float,
    val yMin: Float,
    val xMax: Float,
    val yMax: Float,
    val frameTimestampMs: Long,
    val evidenceId: String,
)
