package com.eyely.app.ocr

data class OcrLine(val text: String, val confidence: Float, val xMin: Float, val yMin: Float, val xMax: Float, val yMax: Float)

/** Pure OCR post-processing: ordering, dedupe, confidence, sectioning, CTC decode. */
object OcrTextProcessing {
    const val MIN_CONFIDENCE = 0.5f

    /** Reading order: group by vertical overlap into rows, left-to-right within a row. */
    fun readingOrder(lines: List<OcrLine>): List<OcrLine> {
        val sorted = lines.sortedBy { (it.yMin + it.yMax) / 2f }
        val rows = mutableListOf<MutableList<OcrLine>>()
        for (line in sorted) {
            val cy = (line.yMin + line.yMax) / 2f
            val row = rows.firstOrNull { r ->
                val rCy = r.map { (it.yMin + it.yMax) / 2f }.average().toFloat()
                val rH = r.map { it.yMax - it.yMin }.average().toFloat()
                kotlin.math.abs(cy - rCy) < maxOf(rH, line.yMax - line.yMin) * 0.6f
            }
            if (row == null) rows.add(mutableListOf(line)) else row.add(line)
        }
        return rows.flatMap { it.sortedBy { l -> l.xMin } }
    }

    fun clean(lines: List<OcrLine>, minConfidence: Float = MIN_CONFIDENCE): List<OcrLine> {
        val seen = mutableSetOf<String>()
        return readingOrder(lines.filter { it.confidence >= minConfidence && it.text.isNotBlank() })
            .filter { seen.add(it.text.trim().lowercase()) }
    }

    /** Split recognised text into speakable sections of at most [maxChars]. */
    fun sections(lines: List<OcrLine>, maxChars: Int = 280): List<String> {
        if (lines.isEmpty()) return emptyList()
        val out = mutableListOf<String>()
        var current = StringBuilder()
        for (line in lines) {
            val t = line.text.trim()
            if (current.isNotEmpty() && current.length + t.length + 2 > maxChars) {
                out.add(current.toString()); current = StringBuilder()
            }
            if (current.isNotEmpty()) current.append(". ")
            current.append(t)
        }
        if (current.isNotEmpty()) out.add(current.toString())
        return out
    }

    /** CTC greedy decode. Index 0 = blank, 1..dict.size = chars, dict.size+1 = space. */
    fun ctcDecode(indices: IntArray, confidences: FloatArray, dict: List<String>): Pair<String, Float> {
        val sb = StringBuilder(); var prev = -1; var sum = 0f; var count = 0
        for (i in indices.indices) {
            val idx = indices[i]
            if (idx != prev && idx != 0) {
                when {
                    idx == dict.size + 1 -> sb.append(' ')
                    idx in 1..dict.size -> sb.append(dict[idx - 1])
                }
                sum += confidences[i]; count++
            }
            prev = idx
        }
        return sb.toString().trim() to if (count == 0) 0f else sum / count
    }

    /**
     * Connected components over a probability map (DBNet output), returning
     * normalised boxes [xMin,yMin,xMax,yMax] for components above threshold.
     */
    fun boxesFromProbMap(prob: FloatArray, width: Int, height: Int, threshold: Float = 0.3f): List<FloatArray> {
        val visited = BooleanArray(width * height)
        val boxes = mutableListOf<FloatArray>()
        val stack = ArrayDeque<Int>()
        for (start in prob.indices) {
            if (visited[start] || prob[start] <= threshold) continue
            var minX = width; var maxX = 0; var minY = height; var maxY = 0; var pixels = 0
            stack.clear(); stack.add(start); visited[start] = true
            while (stack.isNotEmpty()) {
                val idx = stack.removeLast()
                val x = idx % width; val y = idx / width
                if (x < minX) minX = x; if (x > maxX) maxX = x
                if (y < minY) minY = y; if (y > maxY) maxY = y
                pixels++
                // 4-neighbours
                if (x > 0 && !visited[idx - 1] && prob[idx - 1] > threshold) { visited[idx - 1] = true; stack.add(idx - 1) }
                if (x < width - 1 && !visited[idx + 1] && prob[idx + 1] > threshold) { visited[idx + 1] = true; stack.add(idx + 1) }
                if (y > 0 && !visited[idx - width] && prob[idx - width] > threshold) { visited[idx - width] = true; stack.add(idx - width) }
                if (y < height - 1 && !visited[idx + width] && prob[idx + width] > threshold) { visited[idx + width] = true; stack.add(idx + width) }
            }
            val bw = maxX - minX + 1; val bh = maxY - minY + 1
            if (pixels >= 20 && bw >= 8 && bh >= 6) {
                // Pad: DBNet shrinks text regions; expand like unclip.
                val padX = bw * 0.12f; val padY = bh * 0.35f
                boxes.add(floatArrayOf(
                    ((minX - padX) / width).coerceIn(0f, 1f),
                    ((minY - padY) / height).coerceIn(0f, 1f),
                    ((maxX + padX) / width).coerceIn(0f, 1f),
                    ((maxY + padY) / height).coerceIn(0f, 1f)
                ))
            }
        }
        return boxes
    }
}
