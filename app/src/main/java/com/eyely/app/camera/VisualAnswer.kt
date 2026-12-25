package com.eyely.app.camera

/** Pure logic: evidence-grounded spoken answers from real detections only. */
object VisualAnswer {
    private val synonyms = mapOf(
        "phone" to "mobile phone", "cellphone" to "mobile phone",
        "water bottle" to "bottle", "couch" to "sofa", "tv" to "tv",
        "television" to "tv", "remote" to "remote control"
    )
    private val unsupported = listOf("watch", "keys", "key", "wallet", "charger", "glasses", "spectacles")

    fun positionOf(d: MobileDetection): String {
        val cx = (d.xMin + d.xMax) / 2f
        val cy = (d.yMin + d.yMax) / 2f
        val horizontal = when { cx < 0.38f -> "on the left side of the image"; cx > 0.62f -> "on the right side of the image"; else -> "in the centre of the image" }
        val vertical = when { cy < 0.33f -> ", towards the top"; cy > 0.67f -> ", towards the bottom"; else -> "" }
        return horizontal + vertical
    }

    fun targetLabel(question: String): String? {
        val q = " " + question.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ") + " "
        for ((phrase, label) in synonyms) if (q.contains(" $phrase ")) return label
        val labels = CocoLabels.values.toSet().sortedByDescending { it.length }
        for (label in labels) if (q.contains(" $label ")) return label
        return null
    }

    fun unsupportedTarget(question: String): String? {
        val q = question.lowercase()
        return unsupported.firstOrNull { q.contains(it) }
    }

    /** Answer a follow-up from the most recent detections, honestly. */
    fun followUp(question: String, detections: List<MobileDetection>): String {
        if (detections.isEmpty()) {
            return "I do not have a recent view to refer to. Ask me what is in front of you, and then I can answer follow-up questions about it."
        }
        val q = question.lowercase()
        val sorted = detections.sortedByDescending { it.rawScore }
        return when {
            "left" in q -> {
                val left = detections.filter { (it.xMin + it.xMax) / 2f < 0.38f }.maxByOrNull { it.rawScore }
                if (left == null) "I did not detect anything clearly on the left in my last view."
                else "On the left I detected a ${left.label} ${positionOf(left)}."
            }
            "right" in q -> {
                val right = detections.filter { (it.xMin + it.xMax) / 2f > 0.62f }.maxByOrNull { it.rawScore }
                if (right == null) "I did not detect anything clearly on the right in my last view."
                else "On the right I detected a ${right.label} ${positionOf(right)}."
            }
            "closer" in q || "nearest" in q || "near" in q -> {
                val biggest = detections.maxByOrNull { (it.xMax - it.xMin) * (it.yMax - it.yMin) }!!
                "The ${biggest.label} appears largest in the image, so it is probably closest, but I cannot measure exact distance."
            }
            "more" in q || "else" in q -> "In my last view I could also see " +
                sorted.take(5).joinToString(", ") { "a ${it.label} ${positionOf(it)}" } + "."
            "beside" in q || "next to" in q || "paas" in q -> {
                if (sorted.size < 2) "I can only identify one object clearly in my last view, so I cannot tell what is beside it."
                else {
                    val main = sorted[0]; val other = sorted[1]
                    val side = if ((other.xMin + other.xMax) / 2f < (main.xMin + main.xMax) / 2f) "to the left of" else "to the right of"
                    "In my last view, a ${other.label} appears $side the ${main.label}. That is image position only, not exact distance."
                }
            }
            "other" in q || "dusra" in q || "doosra" in q -> {
                if (sorted.size < 2) "I can only identify one object clearly, so there is no other one I can describe."
                else "The other object I can identify is a ${sorted[1].label} ${positionOf(sorted[1])}."
            }
            else -> {
                val target = targetLabel(question)
                val match = if (target != null) detections.filter { it.label == target }.maxByOrNull { it.rawScore } else sorted.first()
                if (match == null) "I did not detect a $target in my last view."
                else "The ${match.label} is ${positionOf(match)} in my last view."
            }
        }
    }

    fun format(question: String, detections: List<MobileDetection>): String {
        unsupportedTarget(question)?.let {
            return "I cannot reliably recognise a $it with the current detection model, so I will not guess."
        }
        val target = targetLabel(question)
        if (target != null) {
            val matches = detections.filter { it.label == target }
            if (matches.isEmpty()) {
                return "I did not detect a $target in the current image. That does not prove it is absent. Try pointing the camera a little differently and ask again."
            }
            val best = matches.maxByOrNull { it.rawScore }!!
            val count = if (matches.size > 1) "I can see ${matches.size} ${target}s. The clearest one is " else "I can see a $target "
            return count + positionOf(best) + "."
        }
        if (detections.isEmpty()) {
            return "I did not detect any known objects in the current image. Try pointing the camera a little differently and ask again."
        }
        val top = detections.sortedByDescending { it.rawScore }.take(4)
        val parts = top.map { "a ${it.label} ${positionOf(it)}" }
        return "I can see " + parts.joinToString(", ") + " in front of you."
    }
}

/** Nearest basic colour name for an average RGB sample. Pure and testable. */
object ColourNaming {
    private val colours = listOf(
        Triple("black", 0, 0) to 0, Triple("white", 255, 255) to 255,
        Triple("red", 220, 30) to 30, Triple("green", 30, 160) to 60,
        Triple("blue", 30, 80) to 220, Triple("yellow", 240, 210) to 40,
        Triple("orange", 240, 130) to 30, Triple("purple", 130, 60) to 180,
        Triple("pink", 240, 150) to 180, Triple("brown", 130, 80) to 50,
        Triple("grey", 140, 140) to 140
    )
    fun nameFor(red: Int, green: Int, blue: Int): String {
        fun dist(c: Pair<Triple<String, Int, Int>, Int>): Int {
            val dr = red - c.first.second; val dg = green - c.first.third; val db = blue - c.second
            return dr * dr + dg * dg + db * db
        }
        return colours.minByOrNull { dist(it) }!!.first.first
    }
}
