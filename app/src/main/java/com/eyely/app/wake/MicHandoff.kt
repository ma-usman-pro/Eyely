package com.eyely.app.wake

// Deterministic microphone ownership for the wake to conversation handoff.
// Exactly one owner at a time. Recognition may start only from the
// Conversation state, reached only after confirmed AudioRecord release.
enum class MicOwner { Wake, Releasing, Conversation, None }

class MicHandoff {
    @Volatile var owner: MicOwner = MicOwner.None
        private set

    @Synchronized fun wakeStarted(): Boolean {
        if (owner == MicOwner.Wake || owner == MicOwner.Releasing) return false
        // Conversation or None: a fresh start request means conversation ended
        owner = MicOwner.Wake; return true
    }
    // First wake event wins. Duplicates while releasing or in conversation
    // are rejected, so no second handoff can start.
    @Synchronized fun tryAcceptWake(): Boolean {
        if (owner != MicOwner.Wake) return false
        owner = MicOwner.Releasing; return true
    }
    @Synchronized fun confirmReleased(): Boolean {
        if (owner != MicOwner.Releasing) return false
        owner = MicOwner.Conversation; return true
    }
    @Synchronized fun releaseFailedOrTimedOut() {
        if (owner == MicOwner.Releasing) owner = MicOwner.None
    }
    @Synchronized fun conversationEndedToSleep() { owner = MicOwner.None }
    @Synchronized fun stopped() { owner = MicOwner.None }
    fun mayStartRecognition(): Boolean = owner == MicOwner.Conversation
    companion object { const val RELEASE_TIMEOUT_MS = 3000L }
}
