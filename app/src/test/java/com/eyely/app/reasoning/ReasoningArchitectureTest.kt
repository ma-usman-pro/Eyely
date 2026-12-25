package com.eyely.app.reasoning

import com.eyely.app.evidence.ConversationContext
import com.eyely.app.evidence.EvidencePacket
import com.eyely.app.evidence.EvidenceSource
import com.eyely.app.evidence.ObjectEvidence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReasoningArchitectureTest {
    private fun cap(ram: Long, avail: Long, cores: Int = 8, abis: List<String> = listOf("arm64-v8a"),
                    storage: Long = 10_000, lowRam: Boolean = false) =
        DeviceCapability(ram, avail, cores, abis, storage, 34, lowRam)

    private fun packet() = EvidencePacket(
        objects = listOf(ObjectEvidence("bottle", 0.9f, 0.1f, 0.4f, 0.3f, 0.8f)),
        capturedAtMs = 1_000L, source = EvidenceSource.RF_DETR)

    @Test fun tierClassification() {
        assertEquals(DeviceTier.LOW, CapabilityClassifier.tier(cap(2_048, 600)))
        assertEquals(DeviceTier.LOW, CapabilityClassifier.tier(cap(8_192, 3_000, abis = listOf("armeabi-v7a"))))
        assertEquals(DeviceTier.LOW, CapabilityClassifier.tier(cap(8_192, 3_000, lowRam = true)))
        assertEquals(DeviceTier.MID, CapabilityClassifier.tier(cap(4_096, 1_600)))
        assertEquals(DeviceTier.HIGH, CapabilityClassifier.tier(cap(8_192, 3_000)))
    }

    @Test fun selectionAndInsufficientMemoryFallback() {
        assertNull(LlmCatalog.select(cap(2_048, 600)))                 // low → templates only
        assertEquals("qwen3-0.6b-q4", LlmCatalog.select(cap(4_096, 1_800))?.id)
        assertNull(LlmCatalog.select(cap(4_096, 1_800, storage = 300))) // no storage → none
    }

    private fun fake(text: String?, delayMs: Long = 0, available: Boolean = true) = object : LlmProvider {
        override val id = "fake"
        override fun isAvailable() = available
        override fun generate(prompt: String): String {
            if (delayMs > 0) Thread.sleep(delayMs)
            return text ?: throw RuntimeException("provider failure")
        }
    }

    @Test fun groundedProviderAnswerUsed() {
        val pipe = ReasoningPipeline(fake("There is a bottle on your left."))
        val a = pipe.answer("What is here?", packet(), ConversationContext(), 1_500L)
        assertTrue(a.text.contains("bottle")); assertTrue(a.sufficientEvidence)
    }

    @Test fun hallucinatingProviderRejectedToTemplate() {
        val pipe = ReasoningPipeline(fake("A dog is sitting beside the bottle."))
        val a = pipe.answer("What is here?", packet(), ConversationContext(), 1_500L)
        assertTrue(!a.text.contains("dog")); assertTrue(a.text.contains("bottle"))
    }

    @Test fun timeoutFailureAndUnavailableFallBack() {
        val p = packet()
        assertTrue(ReasoningPipeline(fake("slow", delayMs = 2_000), timeoutMs = 100)
            .answer("?", p, ConversationContext(), 1_500L).text.contains("bottle"))
        assertTrue(ReasoningPipeline(fake(null))
            .answer("?", p, ConversationContext(), 1_500L).text.contains("bottle"))
        assertTrue(ReasoningPipeline(fake("x", available = false))
            .answer("?", p, ConversationContext(), 1_500L).text.contains("bottle"))
        assertTrue(ReasoningPipeline(null)
            .answer("?", p, ConversationContext(), 1_500L).text.contains("bottle"))
    }

    @Test fun insufficientEvidenceAbstainsEvenWithProvider() {
        val pipe = ReasoningPipeline(fake("There is a bottle."))
        val a = pipe.answer("What is here?", null, ConversationContext(), 0L)
        assertTrue(!a.sufficientEvidence); assertTrue(a.needsFreshCapture)
    }

    @Test fun promptContainsEvidenceAndContextOnly() {
        val ctx = ConversationContext(turns = listOf("hi" to "hello"))
        val prompt = EvidencePrompt.build("What is here?", packet(), ctx)
        assertTrue(prompt.contains("bottle")); assertTrue(prompt.contains("Never invent"))
        assertTrue(prompt.contains("User: hi"))
    }

    @Test fun providerReplacementNeedsNoPipelineChange() {
        val p = packet()
        val a1 = ReasoningPipeline(fake("A bottle is visible.")).answer("?", p, ConversationContext(), 1_500L)
        val a2 = ReasoningPipeline(fake("I can see a bottle.")).answer("?", p, ConversationContext(), 1_500L)
        assertTrue(a1.text != a2.text)
    }
}

class LlmEligibilityTest {
    private fun cap(ram: Long, avail: Long, cores: Int = 8, abis: List<String> = listOf("arm64-v8a"),
                    storage: Long = 5_000, lowRam: Boolean = false, sdk: Int = 34) =
        DeviceCapability(ram, avail, cores, abis, storage, sdk, lowRam)

    @org.junit.Test fun compatibleDeviceEligibleUnsupportedUsesTemplate() {
        assertTrue(LlmEligibility.isEligible(cap(6_144, 2_000)))
        assertTrue(!LlmEligibility.isEligible(cap(2_048, 600)))
        assertTrue(!LlmEligibility.isEligible(cap(6_144, 2_000, abis = listOf("armeabi-v7a"))))
        assertTrue(!LlmEligibility.isEligible(cap(6_144, 2_000, lowRam = true)))
        assertTrue(!LlmEligibility.isEligible(cap(6_144, 2_000, storage = 300)))
        assertTrue(!LlmEligibility.isEligible(cap(6_144, 2_000, sdk = 25)))
    }

    @org.junit.Test fun emptyAndInvalidProviderOutputFallsBack() {
        val p = EvidencePacket(
            objects = listOf(ObjectEvidence("bottle", 0.9f, 0.1f, 0.4f, 0.3f, 0.8f)),
            capturedAtMs = 1_000L, source = EvidenceSource.RF_DETR)
        val empty = object : LlmProvider {
            override val id = "empty"; override fun isAvailable() = true
            override fun generate(prompt: String) = "   "
        }
        val a = ReasoningPipeline(empty).answer("?", p, ConversationContext(), 1_500L)
        assertTrue(a.text.contains("bottle"))
    }
}

class LlmInstallTest {
    @org.junit.Test fun consentRequiredBeforeDownload() {
        val m = LlmInstallManager()
        assertTrue(!m.grantConsent()) // no consent flow started
        m.requestConsent()
        assertEquals(LlmInstallState.WAITING_FOR_CONSENT, m.state)
        m.declineConsent()
        assertEquals(LlmInstallState.NOT_INSTALLED, m.state)
        m.requestConsent(); assertTrue(m.grantConsent())
        assertEquals(LlmInstallState.DOWNLOADING, m.state)
    }

    @org.junit.Test fun progressCancelAndErrorStates() {
        val m = LlmInstallManager()
        m.requestConsent(); m.grantConsent()
        m.onProgress(50, 100); assertEquals(50, m.progressPercent)
        m.requestCancel(); assertTrue(m.cancelRequested)
        m.onCancelled(); assertEquals(LlmInstallState.NOT_INSTALLED, m.state)
        m.requestConsent(); m.grantConsent(); m.onVerifying()
        assertEquals(LlmInstallState.VERIFYING, m.state)
        m.onInstalled(); assertEquals(LlmInstallState.INSTALLED, m.state)
        m.onRemoved(); assertEquals(LlmInstallState.NOT_INSTALLED, m.state)
    }

    @org.junit.Test fun existingModelClassificationAndStorage() {
        assertEquals(LlmInstallState.NOT_INSTALLED, LlmInstallManager.stateForExisting(null, 100))
        assertEquals(LlmInstallState.INSTALLED, LlmInstallManager.stateForExisting(100, 100))
        assertEquals(LlmInstallState.ERROR, LlmInstallManager.stateForExisting(50, 100)) // damaged
        assertTrue(!LlmInstallManager.hasSufficientStorage(300, 343))
        assertTrue(LlmInstallManager.hasSufficientStorage(1_000, 343))
    }
}
