package com.eyely.app.wake

// Explicit wake setup states. Wake detection is only ever reported as
// available from Ready, which requires the verified model, a validated
// reference, and a successful detector load.
sealed class WakeSetupState {
    object Checking : WakeSetupState()
    object ModelMissing : WakeSetupState()
    data class ModelInvalid(val reason: String) : WakeSetupState()
    object ReferenceMissing : WakeSetupState()
    data class ReferenceInvalid(val reason: String) : WakeSetupState()
    object ImportingModel : WakeSetupState()
    object ImportingReference : WakeSetupState()
    data class Enrolling(val accepted: Int, val total: Int) : WakeSetupState()
    object Verifying : WakeSetupState()
    object Ready : WakeSetupState()
    data class Failed(val reason: String) : WakeSetupState()

    val isReady: Boolean get() = this is Ready
    val isBusy: Boolean
        get() = this is Checking || this is ImportingModel || this is ImportingReference ||
            this is Enrolling || this is Verifying

    fun statusText(): String = when (this) {
        Checking -> "Wake word setup is being checked."
        ModelMissing -> "Wake word model missing. Import resnet_50_arc_qint8.onnx to enable wake listening."
        is ModelInvalid -> "Wake word model invalid. $reason"
        ReferenceMissing -> "Wake model installed. Voice enrolment is still needed before Eyely can listen for its name."
        is ReferenceInvalid -> "Voice reference invalid. $reason Please enrol again."
        ImportingModel -> "Importing and verifying wake word model."
        ImportingReference -> "Importing and verifying voice reference."
        is Enrolling -> "Enrolling your voice. $accepted of $total samples accepted."
        Verifying -> "Verifying wake word setup."
        Ready -> "Wake word ready and verified. Eyely can listen for its name."
        is Failed -> "Wake word setup failed. $reason"
    }

    fun spokenMessage(): String = when (this) {
        Checking -> "Checking wake word setup."
        ModelMissing -> "My wake word model is not installed yet, so I cannot listen for my name. Please import the wake word model in settings."
        is ModelInvalid -> "My wake word model failed verification, so I cannot listen for my name. Please import the verified wake word model again."
        ReferenceMissing -> "My wake word model is installed, but I still need to learn your voice. Please enrol your voice in settings."
        is ReferenceInvalid -> "Your saved voice reference is not valid, so I cannot listen for my name. Please enrol your voice again."
        ImportingModel -> "Importing and verifying the wake word model."
        ImportingReference -> "Importing and verifying your voice reference."
        is Enrolling -> "Enrolling your voice. $accepted of $total samples accepted."
        Verifying -> "Verifying wake word setup."
        Ready -> "Wake word ready and verified. I can now listen for my name."
        is Failed -> "Wake word setup failed. $reason"
    }
}
