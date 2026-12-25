package com.eyely.app.camera

/** Stage 3.1.3: pure coordination decisions for the visual pipeline. */
object PipelineCoordination {
    enum class Mode { DETECTION_ONLY, PARALLEL, SEQUENTIAL }

    private val textWords = setOf("read", "text", "sign", "signboard", "written", "writing", "label", "poster", "board", "words")

    fun needsText(question: String): Boolean =
        question.lowercase().replace(Regex("[^a-z0-9 ]"), " ").split(" ").any { it in textWords }

    /**
     * OCR runs only when the question needs text. Parallel execution needs
     * enough cores/RAM and a non-low-RAM device; otherwise sequential on the
     * same inference thread. Detection-only questions never wait for OCR.
     */
    fun mode(question: String, cpuCores: Int, availableRamMb: Long, isLowRamDevice: Boolean, ocrInstalled: Boolean): Mode {
        if (!needsText(question) || !ocrInstalled) return Mode.DETECTION_ONLY
        return if (!isLowRamDevice && cpuCores >= 4 && availableRamMb >= 900) Mode.PARALLEL else Mode.SEQUENTIAL
    }
}

