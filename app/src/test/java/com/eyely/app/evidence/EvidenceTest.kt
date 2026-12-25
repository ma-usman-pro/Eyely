package com.eyely.app.evidence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class EvidenceTest {
    private fun packet(now: Long = 1_000_000L) = EvidencePacket(
        objects = listOf(
            ObjectEvidence("bottle", 0.87f, 0.1f, 0.4f, 0.3f, 0.8f, colour = "blue"),
            ObjectEvidence("table", 0.65f, 0.4f, 0.5f, 0.9f, 0.95f)
        ),
        texts = listOf(TextEvidence("Exit", 0.95f, 0), TextEvidence("Room 204", 0.9f, 1)),
        capturedAtMs = now, source = EvidenceSource.RF_DETR
    )

    @Test fun packetPreservesConfidenceAndSource() {
        val p = packet()
        assertEquals(0.87f, p.objects[0].confidence)
        assertEquals(EvidenceSource.RF_DETR, p.objects[0].source)
        assertEquals("blue", p.objects[0].colour)
        assertEquals(0.95f, p.texts[0].confidence)
        assertEquals(1, p.texts[1].readingOrder)
    }

    @Test fun positionIsRelativeNotDistance() {
        assertEquals("middle left", packet().objects[0].position)
    }

    @Test fun freshnessWindow() {
        val p = packet(now = 1_000_000L)
        assertTrue(p.isFresh(1_010_000L))
        assertFalse(p.isFresh(1_060_000L))
    }

    @Test fun missingEvidenceAbstainsAndRequestsFreshCapture() {
        val a = TemplateReasoner().answer("What is here?", null, ConversationContext(), 0L)
        assertFalse(a.sufficientEvidence); assertTrue(a.needsFreshCapture)
    }

    @Test fun staleEvidenceRequestsFreshCapture() {
        val p = packet(now = 0L)
        val a = TemplateReasoner().answer("What did you see?", p, ConversationContext(), 120_000L)
        assertFalse(a.sufficientEvidence); assertTrue(a.needsFreshCapture)
    }

    @Test fun conflictingEvidenceIsSurfaced() {
        val p = EvidencePacket(
            objects = listOf(
                ObjectEvidence("cup", 0.95f, 0.1f, 0.1f, 0.2f, 0.2f),
                ObjectEvidence("cup", 0.3f, 0.7f, 0.7f, 0.8f, 0.8f)
            ), capturedAtMs = 0L, source = EvidenceSource.RF_DETR)
        assertTrue(p.conflicts().isNotEmpty())
    }

    @Test fun unsupportedObjectClaimRejected() {
        val v = GroundingValidator.validate("There is a dog next to the bottle.", packet())
        assertFalse(v.ok); assertTrue(v.violations.any { it.contains("dog") })
    }

    @Test fun supportedAndNegatedClaimsPass() {
        assertTrue(GroundingValidator.validate("I can see a bottle. I don't see a dog.", packet()).ok)
    }

    @Test fun inventedOcrQuoteRejected() {
        val v = GroundingValidator.validate("The sign says \"Welcome home\".", packet())
        assertFalse(v.ok)
        assertTrue(GroundingValidator.validate("The sign says \"Exit\".", packet()).ok)
    }

    @Test fun exactDistanceClaimRejected() {
        assertFalse(GroundingValidator.validate("The bottle is 2 metres away.", packet()).ok)
    }

    @Test fun fakeReasonerFallbackPath() {
        // A misbehaving future LLM: validator must catch it, caller falls back.
        val fake = object : Reasoner {
            override fun answer(q: String, p: EvidencePacket?, c: ConversationContext, now: Long) =
                ReasonedAnswer("A cat is sitting on the table.", sufficientEvidence = true)
        }
        val p = packet()
        val answer = fake.answer("What is here?", p, ConversationContext(), p.capturedAtMs)
        assertFalse(GroundingValidator.validate(answer.text, p).ok)
        val fallback = TemplateReasoner().answer("What is here?", p, ConversationContext(), p.capturedAtMs)
        assertTrue(fallback.sufficientEvidence)
        assertTrue(GroundingValidator.validate(fallback.text, p).ok)
    }

    @Test fun contextBoundedToThreeTurns() {
        var ctx = ConversationContext()
        repeat(6) { ctx = ctx.withTurn("q$it", "a$it") }
        assertEquals(3, ctx.turns.size)
        assertEquals("q5", ctx.turns.last().first)
    }
}

class SceneEvidenceTest {
    private fun pkt(label: String, at: Long) = EvidencePacket(
        objects = listOf(ObjectEvidence(label, 0.9f, 0.1f, 0.1f, 0.3f, 0.5f)),
        capturedAtMs = at, source = EvidenceSource.RF_DETR)

    @org.junit.Test fun newFrameReplacesOldEvidence() {
        val m = SceneEvidenceManager()
        m.recordFresh(pkt("bottle", 1000), 1000)
        m.recordFresh(pkt("chair", 2000), 2000)
        assertEquals("chair", m.currentForNewQuestion()!!.packet.objects[0].label)
        assertEquals("bottle", m.historicalForReference()!!.packet.objects[0].label)
        assertEquals(FreshnessStatus.HISTORICAL, m.historicalForReference()!!.status)
    }

    @org.junit.Test fun sceneChangeInvalidatesCurrentImmediately() {
        val m = SceneEvidenceManager()
        m.recordFresh(pkt("bottle", 1000), 1000)
        m.onSceneChanged()
        assertNull(m.currentForNewQuestion())
        assertEquals("bottle", m.historicalForReference()!!.packet.objects[0].label)
    }

    @org.junit.Test fun sessionChangeAndCaptureFailureInvalidate() {
        val m = SceneEvidenceManager()
        m.recordFresh(pkt("bottle", 1000), 1000)
        m.onCameraSessionChanged()
        assertNull(m.currentForNewQuestion())
        m.recordFresh(pkt("chair", 2000), 2000)
        m.onCaptureFailed()
        assertNull(m.currentForNewQuestion())
    }

    @org.junit.Test fun fingerprintSceneChangeDetection() {
        val dark = IntArray(64) { 10 }; val bright = IntArray(64) { if (it % 2 == 0) 240 else 5 }
        val a = SceneChangeDetector.fingerprint(dark)
        val b = SceneChangeDetector.fingerprint(bright)
        assertTrue(SceneChangeDetector.isSceneChanged(b, a) || SceneChangeDetector.hammingDistance(a, b) > 0)
        assertTrue(!SceneChangeDetector.isSceneChanged(a, a))
        assertTrue(!SceneChangeDetector.isSceneChanged(null, a)) // no sensor/baseline: camera still works
    }

    @org.junit.Test fun historicalAndAmbiguousRouting() {
        assertEquals(com.eyely.app.voice.VoiceCommand.HistoricalQuestion,
            com.eyely.app.voice.CommandRouter.route("What did you see earlier?"))
        assertEquals(com.eyely.app.voice.VoiceCommand.AmbiguousReference,
            com.eyely.app.voice.CommandRouter.route("Where is it?"))
        assertTrue(com.eyely.app.voice.CommandRouter.route("What is in front of me now?")
            is com.eyely.app.voice.VoiceCommand.VisualQuestion)
    }
}

class EvidenceInvalidationTest {
    private fun pkt(label: String, at: Long) = EvidencePacket(
        objects = listOf(ObjectEvidence(label, 0.9f, 0.1f, 0.1f, 0.3f, 0.5f)),
        capturedAtMs = at, source = EvidenceSource.RF_DETR)

    @org.junit.Test fun failedAnalysisInvalidatesCurrentHistoricalOnlyViaHistoricalPath() {
        // Inference failure, model-load failure and analysis exception all call
        // onCaptureFailed() in EyelyApp; verify the shared mechanism.
        repeat(3) {
            val m = SceneEvidenceManager()
            m.recordFresh(pkt("bottle", 1000), 1000)
            m.onCaptureFailed()
            assertNull(m.currentForNewQuestion())
            assertEquals("bottle", m.historicalForReference()!!.packet.objects[0].label)
            assertEquals(FreshnessStatus.HISTORICAL, m.historicalForReference()!!.status)
        }
    }

    @org.junit.Test fun pauseResumeNewSessionRejectsPreviousEvidence() {
        val m = SceneEvidenceManager()
        val sessionBefore = m.cameraSessionId()
        m.recordFresh(pkt("bottle", 1000), 1000)
        m.onCameraSessionChanged() // pause
        m.onCameraSessionChanged() // resume/start when inactive
        assertTrue(m.cameraSessionId() != sessionBefore)
        assertNull(m.currentForNewQuestion())
    }

    @org.junit.Test fun followUpTrustWindow() {
        val m = SceneEvidenceManager()
        assertEquals(SceneEvidenceManager.FollowUpTrust.NONE, m.followUpTrust(0))
        m.recordFresh(pkt("bottle", 1000), frameTimestampMs = 1000)
        assertEquals(SceneEvidenceManager.FollowUpTrust.TRUSTED_CURRENT, m.followUpTrust(5_000))
        assertEquals(SceneEvidenceManager.FollowUpTrust.UNCERTAIN, m.followUpTrust(60_000))
        m.onSceneChanged()
        assertEquals(SceneEvidenceManager.FollowUpTrust.NONE, m.followUpTrust(5_000))
    }

    @org.junit.Test fun successfulFreshReplacesAndFrameTimePreserved() {
        val m = SceneEvidenceManager()
        m.recordFresh(pkt("bottle", 1000), frameTimestampMs = 900)
        val obs = m.recordFresh(pkt("chair", 5000), frameTimestampMs = 4800)
        assertEquals("chair", m.currentForNewQuestion()!!.packet.objects[0].label)
        assertEquals(4800L, obs!!.frameTimestampMs)
        assertEquals(5000L, obs!!.captureTimestampMs)
    }
}

class AsyncEvidenceSafetyTest {
    private fun pkt(label: String, at: Long) = EvidencePacket(
        objects = listOf(ObjectEvidence(label, 0.9f, 0.1f, 0.1f, 0.3f, 0.5f)),
        capturedAtMs = at, source = EvidenceSource.RF_DETR)

    @org.junit.Test fun oldInferenceCannotOverwriteNewerObservation() {
        val m = SceneEvidenceManager()
        val oldToken = m.beginRequest()
        val newToken = m.beginRequest()
        assertTrue(m.recordFresh(pkt("chair", 2000), 2000, token = newToken) != null)
        assertNull(m.recordFresh(pkt("bottle", 1000), 1000, token = oldToken))
        assertEquals("chair", m.currentForNewQuestion()!!.packet.objects[0].label)
    }

    @org.junit.Test fun sessionChangeDuringInferenceRejectsLateResult() {
        val m = SceneEvidenceManager()
        val token = m.beginRequest()
        m.onCameraSessionChanged() // pause/stop/switch while inference running
        assertNull(m.recordFresh(pkt("bottle", 1000), 1000, token = token))
        assertNull(m.currentForNewQuestion())
    }

    @org.junit.Test fun failureInvalidationCannotBeUndoneByLateCallback() {
        val m = SceneEvidenceManager()
        m.recordFresh(pkt("bottle", 1000), 1000)
        val token = m.beginRequest()
        m.onCaptureFailed()
        assertNull(m.recordFresh(pkt("chair", 2000), 2000, token = token))
        assertNull(m.currentForNewQuestion())
        assertEquals("bottle", m.historicalForReference()!!.packet.objects[0].label)
    }

    @org.junit.Test fun historicalNeverSilentlyBecomesCurrent() {
        val m = SceneEvidenceManager()
        m.recordFresh(pkt("bottle", 1000), 1000)
        m.onSceneChanged()
        assertNull(m.currentForNewQuestion())
        assertEquals(SceneEvidenceManager.FollowUpTrust.NONE, m.followUpTrust(1500))
        // Only a new successful fresh analysis restores current evidence.
        val token = m.beginRequest()
        assertTrue(m.recordFresh(pkt("chair", 3000), 3000, token = token) != null)
        assertEquals("chair", m.currentForNewQuestion()!!.packet.objects[0].label)
    }

    @org.junit.Test fun cancellationLeavesManagerValid() {
        val m = SceneEvidenceManager()
        val t1 = m.beginRequest(); m.onCaptureFailed()
        val t2 = m.beginRequest()
        assertTrue(!m.isCurrentGeneration(t1)); assertTrue(m.isCurrentGeneration(t2))
        assertTrue(m.recordFresh(pkt("cup", 4000), 4000, token = t2) != null)
    }
}
