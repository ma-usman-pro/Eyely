package com.eyely.app.wake

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeSetupStateTest {
    @Test fun onlyReadyClaimsAvailability() {
        val states = listOf(
            WakeSetupState.Checking,
            WakeSetupState.ModelMissing,
            WakeSetupState.ModelInvalid("bad"),
            WakeSetupState.ReferenceMissing,
            WakeSetupState.ReferenceInvalid("bad"),
            WakeSetupState.ImportingModel,
            WakeSetupState.ImportingReference,
            WakeSetupState.Enrolling(3, 12),
            WakeSetupState.Verifying,
            WakeSetupState.Failed("bad")
        )
        for (state in states) {
            assertFalse(state.isReady)
            assertFalse(state.spokenMessage().contains("can now listen"))
            assertFalse(state.statusText().contains("ready and verified"))
        }
        assertTrue(WakeSetupState.Ready.isReady)
        assertTrue(WakeSetupState.Ready.spokenMessage().contains("ready and verified"))
    }

    @Test fun busyStatesAreReported() {
        assertTrue(WakeSetupState.ImportingModel.isBusy)
        assertTrue(WakeSetupState.Enrolling(1, 12).isBusy)
        assertTrue(WakeSetupState.Verifying.isBusy)
        assertFalse(WakeSetupState.Ready.isBusy)
        assertFalse(WakeSetupState.ModelMissing.isBusy)
    }

    @Test fun missingAndInvalidHaveDistinctSpokenMessages() {
        assertTrue(WakeSetupState.ModelMissing.spokenMessage().contains("not installed"))
        assertTrue(WakeSetupState.ReferenceMissing.spokenMessage().contains("learn your voice"))
        assertTrue(WakeSetupState.ModelInvalid("x").spokenMessage().contains("failed verification"))
        assertTrue(WakeSetupState.ReferenceInvalid("x").spokenMessage().contains("not valid"))
    }
}
