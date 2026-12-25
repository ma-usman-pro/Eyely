package com.eyely.app.wake

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class EmbeddingValidatorTest {
    private fun unit(): FloatArray =
        FloatArray(FewShotWakeDetector.EMBEDDING_DIM) { if (it == 0) 1f else 0f }

    @Test fun acceptsDocumentedShapes() {
        assertNull(EmbeddingValidator.problem(unit(), longArrayOf(2048)))
        assertNull(EmbeddingValidator.problem(unit(), longArrayOf(1, 2048)))
    }

    @Test fun rejectsUndocumentedShapes() {
        assertNotNull(EmbeddingValidator.problem(unit(), longArrayOf(32, 64)))
        assertNotNull(EmbeddingValidator.problem(unit(), longArrayOf(2, 2048)))
        assertNotNull(EmbeddingValidator.problem(unit(), longArrayOf()))
        assertNotNull(EmbeddingValidator.problem(unit(), longArrayOf(2047)))
    }

    @Test fun rejectsWrongDimension() {
        assertNotNull(EmbeddingValidator.problem(FloatArray(10) { 1f }, longArrayOf(1, 2048)))
    }

    @Test fun rejectsNonFiniteAndZeroNorm() {
        val nan = unit(); nan[1] = Float.NaN
        assertNotNull(EmbeddingValidator.problem(nan, longArrayOf(1, 2048)))
        val infinite = unit(); infinite[1] = Float.POSITIVE_INFINITY
        assertNotNull(EmbeddingValidator.problem(infinite, longArrayOf(2048)))
        assertNotNull(
            EmbeddingValidator.problem(
                FloatArray(FewShotWakeDetector.EMBEDDING_DIM), longArrayOf(1, 2048)
            )
        )
    }
}
