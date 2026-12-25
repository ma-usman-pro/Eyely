package com.eyely.app.reasoning

enum class LlmInstallState {
    NOT_INSTALLED, WAITING_FOR_CONSENT, DOWNLOADING, VERIFYING,
    INSTALLED, LOADING, READY, UNAVAILABLE, ERROR
}

/**
 * Pure install state machine. Template reasoning is available in every
 * state; a missing/damaged LLM never blocks app startup.
 */
class LlmInstallManager(initial: LlmInstallState = LlmInstallState.NOT_INSTALLED) {
    var state: LlmInstallState = initial
        private set
    var progressPercent: Int = 0
        private set
    @Volatile var cancelRequested: Boolean = false
        private set

    fun requestConsent() {
        if (state == LlmInstallState.NOT_INSTALLED || state == LlmInstallState.ERROR) {
            state = LlmInstallState.WAITING_FOR_CONSENT
        }
    }

    /** Returns true only if consent was explicitly granted from WAITING state. */
    fun grantConsent(): Boolean {
        if (state != LlmInstallState.WAITING_FOR_CONSENT) return false
        state = LlmInstallState.DOWNLOADING; progressPercent = 0; cancelRequested = false
        return true
    }

    fun declineConsent() {
        if (state == LlmInstallState.WAITING_FOR_CONSENT) state = LlmInstallState.NOT_INSTALLED
    }

    fun onProgress(downloaded: Long, total: Long) {
        if (state == LlmInstallState.DOWNLOADING && total > 0) {
            progressPercent = ((downloaded * 100) / total).toInt().coerceIn(0, 100)
        }
    }

    fun requestCancel() { cancelRequested = true }

    fun onCancelled() {
        // Partial .part file may remain for resume; never installed/used.
        state = LlmInstallState.NOT_INSTALLED; progressPercent = 0; cancelRequested = false
    }

    fun onVerifying() { if (state == LlmInstallState.DOWNLOADING) state = LlmInstallState.VERIFYING }
    fun onInstalled() { state = LlmInstallState.INSTALLED; progressPercent = 100 }
    fun onError() { state = LlmInstallState.ERROR }
    fun onRemoved() { state = LlmInstallState.NOT_INSTALLED; progressPercent = 0 }
    fun onLoading() { if (state == LlmInstallState.INSTALLED) state = LlmInstallState.LOADING }
    fun onReady() { state = LlmInstallState.READY }
    fun onUnavailable() { state = LlmInstallState.UNAVAILABLE }

    companion object {
        /** Classify an existing file: exact size = installed candidate, else damaged/absent. */
        fun stateForExisting(fileSize: Long?, expectedSize: Long): LlmInstallState = when {
            fileSize == null -> LlmInstallState.NOT_INSTALLED
            fileSize == expectedSize -> LlmInstallState.INSTALLED
            else -> LlmInstallState.ERROR // damaged/incomplete: never used
        }

        fun hasSufficientStorage(freeMb: Long, downloadMb: Long): Boolean = freeMb >= downloadMb + 200
    }
}
