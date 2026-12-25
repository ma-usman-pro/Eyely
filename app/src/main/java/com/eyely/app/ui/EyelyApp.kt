package com.eyely.app.ui
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eyely.app.voice.ConversationState
import com.eyely.app.voice.VoiceCommand
import com.eyely.app.voice.VoiceConversationManager
import com.eyely.app.voice.CameraAction
import com.eyely.app.camera.EyelyCameraController
import com.eyely.app.camera.EyelyModelStore
import com.eyely.app.camera.ModelInstallState
import com.eyely.app.camera.ModelInstaller
import android.os.Handler
import android.os.Looper
import com.eyely.app.camera.RfDetrMobileDetector
import com.eyely.app.camera.VisionModelReadiness
import com.eyely.app.camera.VisionModelStatus
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.eyely.app.camera.VisualAnswer
import com.eyely.app.camera.PipelineCoordination
import com.eyely.app.camera.VisionReadinessCache
import com.eyely.app.camera.ColourNaming
import com.eyely.app.camera.MobileDetection
import com.eyely.app.wake.FewShotWakeDetector
import com.eyely.app.wake.FewShotWakeFiles
import com.eyely.app.wake.WakeEnrolmentRecorder
import com.eyely.app.wake.WakeEvents
import com.eyely.app.wake.WakeModelInstaller
import com.eyely.app.wake.WakeReference
import com.eyely.app.wake.WakeSetupState
import com.eyely.app.wake.WakeWordService
import com.eyely.app.models.DownloadResult
import com.eyely.app.models.EyelyModelCatalog
import com.eyely.app.models.FirstLaunchPlan
import com.eyely.app.models.ModelDownloader
import com.eyely.app.ocr.OcrEngine
import com.eyely.app.ocr.OcrModelStore
import com.eyely.app.evidence.ConversationContext
import com.eyely.app.evidence.EvidencePacket
import com.eyely.app.evidence.EvidenceSource
import com.eyely.app.evidence.ObjectEvidence
import com.eyely.app.evidence.TextEvidence
import com.eyely.app.evidence.SceneEvidenceManager
import com.eyely.app.evidence.SceneChangeDetector
import com.eyely.app.evidence.GroundingValidator
import com.eyely.app.reasoning.DeviceCapabilityProbe
import com.eyely.app.reasoning.EvidencePrompt
import com.eyely.app.reasoning.LiteRtLlmProvider
import com.eyely.app.reasoning.LlmEligibility
import com.eyely.app.reasoning.LlmModelStore
import com.eyely.app.reasoning.LlmInstallManager
import com.eyely.app.reasoning.LlmInstallState
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors

val DeepNavy = Color(0xFF131B2B)
val SlateBlue = Color(0xFF2F4A63)
val MutedTeal = Color(0xFF5B91A3)
val SoftMint = Color(0xFFCFEAE0)
enum class Screen { Home, Settings }

@Composable
fun EyelyApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("eyely_settings", Context.MODE_PRIVATE) }
    var screen by remember { mutableStateOf(Screen.Home) }
    var dark by remember { mutableStateOf(prefs.getBoolean("dark", true)) }
    var contrast by remember { mutableStateOf(prefs.getBoolean("contrast", false)) }
    var textScale by remember { mutableFloatStateOf(prefs.getFloat("textScale", 1f)) }
    var reduceMotion by remember { mutableStateOf(prefs.getBoolean("reduceMotion", false)) }
    var speechRate by remember { mutableFloatStateOf(prefs.getFloat("speechRate", 1f)) }
    var languageTag by remember { mutableStateOf(prefs.getString("languageTag", "en-US") ?: "en-US") }
    var conversationState by remember { mutableStateOf(ConversationState.Idle) }
    var permissionNote by remember { mutableStateOf("") }
    var cameraActive by remember { mutableStateOf(false) }
    var wakeListening by remember { mutableStateOf(prefs.getBoolean("wakeListening", false)) }
    // Vision readiness is never remembered as truth: null means "not checked
    // yet" and every display/answer refreshes it from disk off the main thread.
    var modelReadiness by remember { mutableStateOf<VisionModelReadiness?>(null) }
    var modelChecking by remember { mutableStateOf(false) }
    var modelImportState by remember { mutableStateOf<ModelInstallState?>(null) }
    var modelImportNote by remember { mutableStateOf("") }
    // First-launch automatic model installation state.
    var installPhase by remember { mutableStateOf("checking") } // checking|downloading|verifying|offline|consent|failed|ready
    var installMessage by remember { mutableStateOf("Initialising Eyely.") }
    var visionProgress by remember { mutableFloatStateOf(0f) }
    var wakeProgress by remember { mutableFloatStateOf(0f) }
    var wakeSetupState by remember { mutableStateOf<WakeSetupState>(WakeSetupState.Checking) }
    val wakeExecutor = remember { Executors.newSingleThreadExecutor() }
    val enrolmentRecorder = remember { WakeEnrolmentRecorder() }
    val enrolmentCancelled = remember { booleanArrayOf(false) }
    val wakeReadyHolder = remember { booleanArrayOf(false) }
    val lastSpokenWakeStatus = remember { arrayOfNulls<String>(1) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraController = remember { EyelyCameraController(context, lifecycleOwner) { active -> cameraActive = active } }
    val inferenceExecutor = remember { Executors.newSingleThreadExecutor() }
    val ocrExecutor = remember { Executors.newSingleThreadExecutor() }
    val detectorHolder = remember { arrayOfNulls<RfDetrMobileDetector>(1) }
    // Recent visual context for follow-up questions in this session.
    val lastDetections = remember { arrayOf<List<MobileDetection>>(emptyList()) }
    val ocrHolder = remember { arrayOfNulls<OcrEngine>(1) }
    val ocrSections = remember { arrayOf<List<String>>(emptyList()) }
    val ocrSectionIndex = remember { intArrayOf(0) }
    // Stage 2.9 evidence foundation: bounded context, latest packet only.
    val evidenceContext = remember { arrayOf(ConversationContext()) }
    val sceneEvidence = remember { SceneEvidenceManager() }
    val llmProvider = remember { arrayOfNulls<LiteRtLlmProvider>(1) }
    val llmInstall = remember { LlmInstallManager(
        LlmInstallManager.stateForExisting(
            LlmModelStore.modelFile(context).takeIf { it.isFile }?.length(),
            EyelyModelCatalog.llm.expectedSize)) }
    var llmInstallState by remember { mutableStateOf(llmInstall.state) }
    var llmProgress by remember { mutableStateOf(0) }
    fun refreshVisionModel(reason: String) {
        if (modelChecking) return
        modelChecking = true
        inferenceExecutor.execute {
            val readiness = EyelyModelStore.verify(context)
            android.util.Log.i("EyelyVoice", "vision readiness refresh reason=" + reason +
                " status=" + readiness.status + " path=" + readiness.file.absolutePath +
                " bytes=" + readiness.bytes + " detail=" + readiness.detail)
            Handler(Looper.getMainLooper()).post { modelReadiness = readiness; modelChecking = false }
        }
    }
    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) {
            // Cancellation imports nothing and must not change existing status.
            modelImportNote = "Model import cancelled. Existing vision model unchanged."
            android.util.Log.i("EyelyVoice", "vision model import cancelled by user; existing model untouched")
            refreshVisionModel("picker cancelled")
        } else {
            modelImportState = ModelInstallState.Importing; modelImportNote = "Importing vision model."
            inferenceExecutor.execute {
                val result = runCatching {
                    val stream = context.contentResolver.openInputStream(uri) ?: error("Cannot open selected file.")
                    ModelInstaller.install(context, stream) { state ->
                        Handler(Looper.getMainLooper()).post { modelImportState = state }
                    }.getOrThrow()
                }
                if (result.isSuccess) {
                    // Post-install verification: existence, size, SHA-256 and a
                    // real ONNX session, keeping the loaded detector for use.
                    val readiness = EyelyModelStore.verify(context) { file ->
                        val detector = RfDetrMobileDetector(file)
                        val loaded = detector.loadVerifiedSession()
                        if (loaded.isSuccess) {
                            detectorHolder[0]?.close(); detectorHolder[0] = detector
                        } else detector.close()
                        loaded
                    }
                    android.util.Log.i("EyelyVoice", "vision post-install verification status=" + readiness.status +
                        " path=" + readiness.file.absolutePath + " bytes=" + readiness.bytes)
                    Handler(Looper.getMainLooper()).post {
                        modelReadiness = readiness; modelImportState = null
                        modelImportNote = if (readiness.isReady) "Vision model installed and verified."
                            else "Vision model imported but not ready: " + readiness.detail
                    }
                } else {
                    android.util.Log.w("EyelyVoice", "vision model import failed: " + result.exceptionOrNull()?.message)
                    Handler(Looper.getMainLooper()).post {
                        modelImportState = ModelInstallState.Failed
                        modelImportNote = "Model import failed. " + (result.exceptionOrNull()?.message ?: "")
                    }
                    // Previous model (if any) was preserved; re-verify from disk.
                    val readiness = EyelyModelStore.verify(context)
                    Handler(Looper.getMainLooper()).post { modelReadiness = readiness }
                }
            }
        }
    }
    LaunchedEffect(Unit) { refreshVisionModel("app start") }
    LaunchedEffect(screen) { if (screen == Screen.Settings) refreshVisionModel("settings opened") }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshVisionModel("app resumed")
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val pendingCameraAction = remember { arrayOfNulls<() -> Unit>(1) }
    val pendingCameraReply = remember { arrayOfNulls<(String) -> Unit>(1) }
    DisposableEffect(cameraController) { onDispose { enrolmentCancelled[0] = true; enrolmentRecorder.cancel(); cameraController.release(); inferenceExecutor.shutdown(); ocrExecutor.shutdown(); wakeExecutor.shutdown(); detectorHolder[0]?.close() } }

    fun save() {
        prefs.edit().putBoolean("dark", dark).putBoolean("contrast", contrast)
            .putFloat("textScale", textScale).putBoolean("reduceMotion", reduceMotion)
            .putFloat("speechRate", speechRate).putString("languageTag", languageTag).putBoolean("wakeListening", wakeListening).apply()
    }

    val cameraPermissionLauncherHolder = remember { arrayOfNulls<() -> Unit>(1) }
    val manager = remember {
        VoiceConversationManager(
            context = context,
            speechRate = { prefs.getFloat("speechRate", 1f) },
            languageTag = { prefs.getString("languageTag", "en-US") ?: "en-US" },
            onState = { state ->
                conversationState = state
                if (state == ConversationState.Speaking || state == ConversationState.Listening) WakeWordService.stop(context)
                if (state == ConversationState.Sleeping) {
                    // Sleep keeps wake listening only if the user enabled it.
                    if (prefs.getBoolean("wakeListening", false) && wakeReadyHolder[0] &&
                        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        WakeWordService.start(context)
                    } else WakeWordService.stop(context)
                }
            },
            handleCommand = { command, _ ->
                when (command) {
                    VoiceCommand.Help -> "You can ask me to repeat, speak slower or faster, change volume, open settings, use dark or light mode, change text size, go to sleep, or close Eyely. You can also say start camera, switch camera, pause camera, or ask what is in front of you."
                    VoiceCommand.ExplainSimply -> "Simply put, talk to me and I will listen, answer, and keep listening while Eyely is open. Ask what is in front of you and I will use the camera."
                    VoiceCommand.Slower -> { speechRate = (speechRate - 0.15f).coerceAtLeast(0.5f); save(); "Speaking slower." }
                    VoiceCommand.Faster -> { speechRate = (speechRate + 0.15f).coerceAtMost(1.6f); save(); "Speaking faster." }
                    VoiceCommand.DarkMode -> { dark = true; save(); "Dark mode on." }
                    VoiceCommand.LightMode -> { dark = false; save(); "Light mode on." }
                    VoiceCommand.HighContrastOn -> { contrast = true; save(); "High contrast on." }
                    VoiceCommand.HighContrastOff -> { contrast = false; save(); "High contrast off." }
                    VoiceCommand.LargerText -> { textScale = (textScale + 0.1f).coerceAtMost(1.6f); save(); "Text is larger." }
                    VoiceCommand.SmallerText -> { textScale = (textScale - 0.1f).coerceAtLeast(0.9f); save(); "Text is smaller." }
                    VoiceCommand.ReduceAnimationsOn -> { reduceMotion = true; save(); "Animations reduced." }
                    VoiceCommand.ReduceAnimationsOff -> { reduceMotion = false; save(); "Animations allowed." }
                    VoiceCommand.OpenSettings -> { screen = Screen.Settings; "Settings open. You can keep talking to change them, or say go home." }
                    VoiceCommand.GoHome -> { screen = Screen.Home; "Home." }
                    VoiceCommand.LanguageUrdu -> { languageTag = "ur-PK"; save(); "Urdu preference saved. Recognition will request Urdu. If this phone has no Urdu voice pack, recognition may fail or fall back, and that needs device testing." }
                    VoiceCommand.LanguageEnglish -> { languageTag = "en-US"; save(); "English saved." }
                    is VoiceCommand.VisualQuestion -> "I could not use the camera just now, so I will not guess."
                    is VoiceCommand.ReadText -> "I could not use the camera just now, so I cannot read the text."
                    VoiceCommand.ContinueReading -> "There is no more text to read."
                    is VoiceCommand.CameraCommand -> "I could not change the camera just now."
                    VoiceCommand.Greeting -> "Hello. Ask me what is in front of you, or say help to hear what I can do."
                    VoiceCommand.Thanks -> "You are welcome. Ask me anything else about what is around you."
                    VoiceCommand.HowAreYou -> "I am doing well, thank you for asking. What would you like me to look at for you?"
                    is VoiceCommand.FindObject -> "I could not use the camera just now, so I cannot look for it yet."
                    VoiceCommand.HistoricalQuestion -> "I have not looked at anything earlier in this conversation."
                    VoiceCommand.AmbiguousReference -> "Which object do you mean? Tell me its name, or ask me to look again."
                    is VoiceCommand.Clarify -> "I want to help with that. You can ask what is in front of you, ask me to read text, find an object, or say help."
                    is VoiceCommand.UnsupportedGeneral -> "I cannot answer general knowledge questions yet, because I have no connected knowledge service. I can describe what is around you, find objects, and help with settings."
                    is VoiceCommand.ColourQuestion -> "I could not use the camera just now, so I will not guess the colour."
                    is VoiceCommand.FollowUp -> "I do not have a recent view to refer to yet."
                    is VoiceCommand.Unknown -> "I did not catch that. Ask me what is in front of you, or say help."
                    else -> "Done."
                }
            },
            handleAsyncCommand = { command, raw, reply ->
                fun withCameraPermission(action: () -> Unit) {
                    if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) { android.util.Log.i("EyelyVoice", "camera permission granted"); action() }
                    else {
                        android.util.Log.w("EyelyVoice", "camera permission missing, requesting")
                        pendingCameraAction[0] = action; pendingCameraReply[0] = reply
                        cameraPermissionLauncherHolder[0]?.invoke()
                        // reply is delivered after the permission result, or below if no launcher
                        if (cameraPermissionLauncherHolder[0] == null) reply("I need camera permission to see. Please allow it, then ask again.")
                    }
                }
                when (command) {
                    VoiceCommand.ContinueReading -> {
                        val sections = ocrSections[0]
                        val next = ocrSectionIndex[0] + 1
                        if (sections.isEmpty() || next >= sections.size) {
                            reply("There is no more text from the last reading. Ask me to read again for a fresh view.")
                        } else {
                            ocrSectionIndex[0] = next
                            reply(sections[next] + if (next < sections.size - 1) ". Say continue reading for the next part." else "")
                        }
                        true
                    }
                    is VoiceCommand.ReadText -> {
                        if (!OcrModelStore.isInstalled(context)) {
                            reply("The text reading models are not installed yet. Please connect to the internet and restart Eyely so they can download.")
                        } else {
                            withCameraPermission {
                                cameraController.captureFreshFrame { bitmap, frameTimestampMs, error ->
                                    if (bitmap == null) {
                                        reply(error ?: "I could not get a camera frame, so I cannot read the text.")
                                    } else inferenceExecutor.execute {
                                        val answer = try {
                                            val engine = ocrHolder[0] ?: OcrEngine(OcrModelStore.detFile(context), OcrModelStore.recFile(context)).also { ocrHolder[0] = it }
                                            val result = engine.recognise(bitmap)
                                            if (result.isFailure) {
                                                android.util.Log.w("EyelyVoice", "OCR failed " + result.exceptionOrNull()?.javaClass?.simpleName)
                                                "Text reading failed on this image, so I will not guess the words."
                                            } else {
                                                val ocr = result.getOrThrow()
                                                android.util.Log.i("EyelyVoice", "OCR ok lines=" + ocr.lines.size + " ms=" + ocr.processingMs)
                                                if (ocr.sections.isEmpty()) {
                                                    "I could not detect any readable text. Try moving closer, holding the phone steady, and ask again."
                                                } else {
                                                    ocrSections[0] = ocr.sections; ocrSectionIndex[0] = 0
                                                    evidenceContext[0] = evidenceContext[0].copy(
                                                        lastPacket = EvidencePacket(
                                                            texts = ocr.lines.mapIndexed { i, l -> TextEvidence(l.text, l.confidence, i) },
                                                            capturedAtMs = System.currentTimeMillis(), source = EvidenceSource.OCR),
                                                        ocrSections = ocr.sections, ocrSectionIndex = 0)
                                                    ocr.sections[0] + if (ocr.sections.size > 1) ". Say continue reading for the next part." else ""
                                                }
                                            }
                                        } catch (e: Exception) {
                                            android.util.Log.w("EyelyVoice", "OCR exception " + e.javaClass.simpleName)
                                            "Text reading failed on this image, so I will not guess the words."
                                        } finally { bitmap.recycle() }
                                        reply(answer)
                                    }
                                }
                            }
                        }
                        true
                    }
                    is VoiceCommand.CameraCommand -> {
                        when (command.action) {
                            CameraAction.Start, CameraAction.Resume -> {
                                if (!cameraController.isActive) sceneEvidence.onCameraSessionChanged()
                                withCameraPermission { cameraController.start { _, msg -> reply(msg) } }
                            }
                            CameraAction.Pause -> { sceneEvidence.onCameraSessionChanged(); cameraController.pause { reply(it) } }
                            CameraAction.Stop -> { sceneEvidence.onCameraSessionChanged(); cameraController.stop { reply(it) } }
                            CameraAction.Switch -> { sceneEvidence.onCameraSessionChanged(); withCameraPermission { cameraController.switchCamera { _, msg -> reply(msg) } } }
                        }
                        true
                    }
                    VoiceCommand.HistoricalQuestion -> {
                        val hist = sceneEvidence.historicalForReference()
                        reply(if (hist == null || hist.packet.objects.isEmpty())
                            "Earlier I did not detect any clear objects, and I have no earlier view to describe."
                        else "Earlier, in my previous view, I detected: " +
                            hist.packet.objects.joinToString(", ") { it.label } +
                            ". That was an earlier observation, not what the camera sees now.")
                        true
                    }
                    VoiceCommand.AmbiguousReference -> {
                        val current = sceneEvidence.currentForNewQuestion()
                        reply(if (current == null || current.packet.objects.isEmpty())
                            "Which object do you mean? I do not have a current view, so ask me to look, or tell me the object's name."
                        else "Do you mean the " + current.packet.objects.maxByOrNull { it.confidence }?.label +
                            " from my current view? Ask me where it is by name and I will check with a fresh look.")
                        true
                    }
                    is VoiceCommand.FollowUp -> {
                        // Follow-ups may use current evidence; historical only with disclosure.
                        when (sceneEvidence.followUpTrust(System.currentTimeMillis())) {
                            SceneEvidenceManager.FollowUpTrust.TRUSTED_CURRENT ->
                                reply(VisualAnswer.followUp(raw, lastDetections[0]))
                            SceneEvidenceManager.FollowUpTrust.UNCERTAIN ->
                                reply("I am not sure the scene is still the same, so I will not rely on my last view. " +
                                    "Ask me what is in front of you and I will take a fresh look.")
                            SceneEvidenceManager.FollowUpTrust.NONE -> {
                                if (sceneEvidence.historicalForReference() != null) {
                            reply("That was from my earlier view and the scene may have changed. " +
                                VisualAnswer.followUp(raw, lastDetections[0]) +
                                " Ask me what is in front of you for a fresh look.")
                        } else {
                                reply("I do not have a recent view to refer to yet. Ask me what is in front of you and I will look.")
                                }
                            }
                        }
                        true
                    }
                    is VoiceCommand.VisualQuestion, is VoiceCommand.ColourQuestion, is VoiceCommand.FindObject -> {
                        val requestToken = sceneEvidence.beginRequest()
                        // Authoritative readiness check off the main thread
                        // before every visual question; never trust cached UI state.
                        inferenceExecutor.execute {
                            val readiness = EyelyModelStore.verify(context)
                            android.util.Log.i("EyelyVoice", "visual question readiness status=" + readiness.status +
                                " path=" + readiness.file.absolutePath + " bytes=" + readiness.bytes)
                            Handler(Looper.getMainLooper()).post { modelReadiness = readiness }
                            if (!readiness.isReady) {
                                reply(when (readiness.status) {
                                    VisionModelStatus.Missing -> "My vision model is not installed on this phone yet, so I cannot see. Please install the verified model file in Settings, then ask again."
                                    VisionModelStatus.InvalidSize, VisionModelStatus.ChecksumMismatch -> "My vision model file failed verification, so I cannot see. Please re-import the verified model file in Settings, then ask again."
                                    VisionModelStatus.OnnxInitFailed -> "My vision model could not be started on this phone, so I cannot see. Please re-import the verified model file in Settings, then ask again."
                                    VisionModelStatus.Ready -> "I cannot see right now."
                                })
                            } else {
                                Handler(Looper.getMainLooper()).post {
                            withCameraPermission {
                                cameraController.captureFreshFrame { bitmap, frameTimestampMs, error ->
                                    if (bitmap == null) {
                                        sceneEvidence.onCaptureFailed()
                                        android.util.Log.w("EyelyVoice", "visual question no frame")
                                        reply(error ?: "I could not get a camera frame, so I will not guess.")
                                    } else inferenceExecutor.execute {
                                        val startedMs = System.currentTimeMillis()
                                        val answer = try {
                                            val detector = detectorHolder[0] ?: RfDetrMobileDetector(EyelyModelStore.modelFile(context)).also { detectorHolder[0] = it }
                                            val loaded = detector.load()
                                            if (loaded.isFailure) {
                                                sceneEvidence.onCaptureFailed()
                                                android.util.Log.w("EyelyVoice", "RF-DETR load failed " + loaded.exceptionOrNull()?.javaClass?.simpleName)
                                                "My vision model failed verification, so I cannot see. It may be missing or corrupted."
                                            } else {
                                                val capability = DeviceCapabilityProbe.probe(context)
                                            val pipeMode = PipelineCoordination.mode(raw, capability.cpuCores, capability.availableRamMb, capability.isLowRamDevice, OcrModelStore.isInstalled(context))
                                            val ocrFuture = if (pipeMode == PipelineCoordination.Mode.PARALLEL) {
                                                val copy = bitmap.copy(bitmap.config ?: android.graphics.Bitmap.Config.ARGB_8888, false)
                                                ocrExecutor.submit<List<String>> {
                                                    try {
                                                        val engine = ocrHolder[0] ?: OcrEngine(OcrModelStore.detFile(context), OcrModelStore.recFile(context)).also { ocrHolder[0] = it }
                                                        engine.recognise(copy).getOrNull()?.lines?.map { it.text } ?: emptyList()
                                                    } catch (e: Exception) { emptyList() } finally { copy.recycle() }
                                                }
                                            } else null
                                            val result = detector.detect(bitmap, System.currentTimeMillis())
                                            val ocrTexts: List<String> = when (pipeMode) {
                                                PipelineCoordination.Mode.PARALLEL -> try {
                                                    ocrFuture?.get(4, java.util.concurrent.TimeUnit.SECONDS) ?: emptyList()
                                                } catch (e: Exception) { ocrFuture?.cancel(true); emptyList() }
                                                PipelineCoordination.Mode.SEQUENTIAL -> try {
                                                    val engine = ocrHolder[0] ?: OcrEngine(OcrModelStore.detFile(context), OcrModelStore.recFile(context)).also { ocrHolder[0] = it }
                                                    engine.recognise(bitmap).getOrNull()?.lines?.map { it.text } ?: emptyList()
                                                } catch (e: Exception) { emptyList() }
                                                PipelineCoordination.Mode.DETECTION_ONLY -> emptyList()
                                            }
                                            if (ocrTexts.isNotEmpty()) android.util.Log.i("EyelyVoice", "pipeline mode=" + pipeMode + " ocrLines=" + ocrTexts.size)
                                                if (result.isFailure) {
                                                    sceneEvidence.onCaptureFailed()
                                                    android.util.Log.w("EyelyVoice", "RF-DETR inference failed " + result.exceptionOrNull()?.javaClass?.simpleName)
                                                    "Object detection failed on this frame, so I will not guess."
                                                } else {
                                                    val detections = result.getOrDefault(emptyList())
                                                    lastDetections[0] = detections
                                                    val freshPacket = EvidencePacket(
                                                        objects = detections.map { d -> ObjectEvidence(d.label, d.rawScore, d.xMin, d.yMin, d.xMax, d.yMax) },
                                                        texts = ocrTexts.mapIndexed { i, t -> TextEvidence(t, 1f, i) },
                                                        capturedAtMs = System.currentTimeMillis(), source = EvidenceSource.RF_DETR)
                                                    // Scene fingerprint from the fresh frame (8x8 luminance grid).
                                                    val grid = IntArray(64)
                                                    for (gy in 0 until 8) for (gx in 0 until 8) {
                                                        val px = bitmap.getPixel(
                                                            (gx * bitmap.width / 8).coerceIn(0, bitmap.width - 1),
                                                            (gy * bitmap.height / 8).coerceIn(0, bitmap.height - 1))
                                                        grid[gy * 8 + gx] = (android.graphics.Color.red(px) + android.graphics.Color.green(px) + android.graphics.Color.blue(px)) / 3
                                                    }
                                                    val fingerprint = SceneChangeDetector.fingerprint(grid)
                                                    val previousFingerprint = sceneEvidence.current?.sceneFingerprint
                                                    if (SceneChangeDetector.isSceneChanged(previousFingerprint, fingerprint)) {
                                                        android.util.Log.i("EyelyVoice", "scene change detected, previous evidence historical")
                                                    }
                                                    val recorded = sceneEvidence.recordFresh(freshPacket, frameTimestampMs, fingerprint, requestToken)
                                                    if (recorded == null) android.util.Log.w("EyelyVoice", "outdated inference result discarded, evidence unchanged")
                                                    evidenceContext[0] = evidenceContext[0].copy(lastPacket = freshPacket)
                                                    android.util.Log.i("EyelyVoice", "RF-DETR inference ok detections=" + detections.size + " ms=" + (System.currentTimeMillis() - startedMs))
                                                    if (command is VoiceCommand.ColourQuestion) {
                                                        val target = VisualAnswer.targetLabel(raw)
                                                        val match = (if (target != null) detections.filter { it.label == target } else detections)
                                                            .maxByOrNull { it.rawScore }
                                                        if (match == null) {
                                                            if (target != null) "I did not detect a $target, so I cannot tell its colour."
                                                            else "I did not detect a clear object, so I cannot tell the colour."
                                                        } else {
                                                            // Sample the centre of the detection box from the fresh frame.
                                                            var r = 0L; var g = 0L; var b = 0L; var n = 0
                                                            val x0 = (match.xMin * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
                                                            val x1 = (match.xMax * bitmap.width).toInt().coerceIn(x0 + 1, bitmap.width)
                                                            val y0 = (match.yMin * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
                                                            val y1 = (match.yMax * bitmap.height).toInt().coerceIn(y0 + 1, bitmap.height)
                                                            var y = y0 + (y1 - y0) / 4
                                                            while (y < y1 - (y1 - y0) / 4) {
                                                                var x = x0 + (x1 - x0) / 4
                                                                while (x < x1 - (x1 - x0) / 4) {
                                                                    val px = bitmap.getPixel(x, y)
                                                                    r += android.graphics.Color.red(px); g += android.graphics.Color.green(px); b += android.graphics.Color.blue(px); n++
                                                                    x += maxOf(1, (x1 - x0) / 16)
                                                                }
                                                                y += maxOf(1, (y1 - y0) / 16)
                                                            }
                                                            if (n == 0) "I could not sample the colour clearly."
                                                            else "The ${match.label} appears mostly " + ColourNaming.nameFor((r / n).toInt(), (g / n).toInt(), (b / n).toInt()) + " in the centre of the detected area."
                                                        }
                                                    } else {
                                                        val templateAnswer = VisualAnswer.format(raw, detections) + if (ocrTexts.isEmpty()) "" else " The text I can read is: " + ocrTexts.joinToString(". ") + "."
                                                        // Optional local LLM: only eligible device + installed model,
                                                        // evidence-grounded, validator-authoritative, template fallback.
                                                        try {
                                                            if (LlmModelStore.isInstalled(context) &&
                                                                LlmEligibility.isEligible(DeviceCapabilityProbe.probe(context))) {
                                                                val provider = llmProvider[0] ?: LiteRtLlmProvider(context).also { llmProvider[0] = it }
                                                                val llmText = provider.generate(
                                                                    EvidencePrompt.build(raw, freshPacket, evidenceContext[0]))
                                                                if (GroundingValidator.validate(llmText, freshPacket).ok) {
                                                                    android.util.Log.i("EyelyVoice", "LLM answer used loadMs=" + provider.lastLoadMs + " genMs=" + provider.lastGenerateMs)
                                                                    llmText
                                                                } else {
                                                                    android.util.Log.w("EyelyVoice", "LLM answer rejected by grounding validator")
                                                                    templateAnswer
                                                                }
                                                            } else templateAnswer
                                                        } catch (e: Exception) {
                                                            android.util.Log.w("EyelyVoice", "LLM unavailable, template fallback " + e.javaClass.simpleName)
                                                            templateAnswer
                                                        }
                                                    }
                                                }
                                            }
                                        } catch (e: Exception) {
                                            sceneEvidence.onCaptureFailed()
                                            android.util.Log.w("EyelyVoice", "visual pipeline exception " + e.javaClass.simpleName)
                                            "Object detection failed on this frame, so I will not guess."
                                        } finally { bitmap.recycle() }
                                        reply(answer)
                                    }
                                }
                            }
                                }
                            }
                        }
                        true
                    }
                    else -> false
                }
            },
            onStopCamera = { cameraController.stop { } },
            onCloseRequested = { WakeWordService.stop(context); cameraController.release(); (context as? Activity)?.finish() }
        )
    }
    DisposableEffect(manager) {
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        var handoffPending = false
        val releaseTimeout = Runnable {
            if (handoffPending) {
                handoffPending = false
                android.util.Log.w("EyelyVoice", "mic release timed out, recognition not started")
                WakeWordService.stop(context)
                manager.announceErrorAndSleep("I could not release the microphone safely, so I cannot listen right now. Tap the eye to try again.")
            }
        }
        WakeEvents.onWakeWord = { mainHandler.post {
            // Release has begun in the service. Do not start conversation
            // or recognition until onMicReleased confirms release.
            if (!handoffPending) {
                handoffPending = true
                mainHandler.postDelayed(releaseTimeout, com.eyely.app.wake.MicHandoff.RELEASE_TIMEOUT_MS)
            }
        } }
        WakeEvents.onMicReleased = { released -> mainHandler.post {
            mainHandler.removeCallbacks(releaseTimeout)
            if (handoffPending) {
                handoffPending = false
                WakeWordService.stop(context)
                if (released) manager.startConversation()
                else manager.announceErrorAndSleep("I could not release the microphone safely, so I cannot listen right now. Tap the eye to try again.")
            }
        } }
        WakeEvents.onStatus = { message ->
            permissionNote = message
            if (lastSpokenWakeStatus[0] != message) {
                lastSpokenWakeStatus[0] = message
                manager.announceSetup(message)
            }
        }
        onDispose {
            mainHandler.removeCallbacks(releaseTimeout)
            WakeEvents.onWakeWord = {}
            WakeEvents.onMicReleased = {}
            WakeEvents.onStatus = {}
            manager.dispose()
        }
    }

    fun applyWakeSetupState(state: WakeSetupState, speakResult: Boolean) {
        wakeSetupState = state
        wakeReadyHolder[0] = state.isReady
        if (state.isReady) lastSpokenWakeStatus[0] = null
        permissionNote = state.statusText()
        val startIfEnabled = {
            if (state.isReady && prefs.getBoolean("wakeListening", false) &&
                context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            ) {
                WakeWordService.start(context)
            }
        }
        if (speakResult) manager.announceSetup(state.spokenMessage()) { startIfEnabled() }
        else startIfEnabled()
    }
    fun refreshWakeSetup(speakResult: Boolean) {
        wakeSetupState = WakeSetupState.Checking
        wakeExecutor.execute {
            val state = FewShotWakeFiles.verifiedSetupState(context)
            Handler(Looper.getMainLooper()).post { applyWakeSetupState(state, speakResult) }
        }
    }
    // Blocking; call only from wakeExecutor. Confirms the wake service and
    // speech recognizer have released the microphone before setup uses it,
    // instead of relying on the spoken prompt delay.
    fun awaitMicrophoneFree(): Boolean {
        val latch = java.util.concurrent.CountDownLatch(1)
        Handler(Looper.getMainLooper()).post { manager.stopForSetup(); latch.countDown() }
        latch.await(2, java.util.concurrent.TimeUnit.SECONDS)
        var waitedMs = 0L
        while (WakeWordService.isActive && waitedMs < 3000L) {
            Thread.sleep(50)
            waitedMs += 50
        }
        return !WakeWordService.isActive
    }
    fun importWakeModel(uri: android.net.Uri) {
        WakeWordService.stop(context)
        manager.stopForSetup()
        wakeSetupState = WakeSetupState.ImportingModel
        manager.announceSetup(WakeSetupState.ImportingModel.spokenMessage())
        wakeExecutor.execute {
            awaitMicrophoneFree()
            val result = runCatching {
                val stream = context.contentResolver.openInputStream(uri) ?: error("Cannot open selected file.")
                WakeModelInstaller.installModel(stream, WakeModelInstaller.modelFile(context)).getOrThrow()
            }
            val state = if (result.isSuccess) FewShotWakeFiles.verifiedSetupState(context)
            else WakeSetupState.Failed(result.exceptionOrNull()?.message ?: "Wake word model import failed.")
            Handler(Looper.getMainLooper()).post { applyWakeSetupState(state, speakResult = true) }
        }
    }
    fun importWakeReference(uri: android.net.Uri) {
        WakeWordService.stop(context)
        manager.stopForSetup()
        wakeSetupState = WakeSetupState.ImportingReference
        manager.announceSetup(WakeSetupState.ImportingReference.spokenMessage())
        wakeExecutor.execute {
            awaitMicrophoneFree()
            val result = runCatching {
                val stream = context.contentResolver.openInputStream(uri) ?: error("Cannot open selected file.")
                WakeModelInstaller.installReference(stream, WakeModelInstaller.referenceFile(context)).getOrThrow()
            }
            val state = if (result.isSuccess) FewShotWakeFiles.verifiedSetupState(context)
            else WakeSetupState.Failed(result.exceptionOrNull()?.message ?: "Voice reference import failed.")
            Handler(Looper.getMainLooper()).post { applyWakeSetupState(state, speakResult = true) }
        }
    }
    fun speakAndWait(text: String) {
        val latch = java.util.concurrent.CountDownLatch(1)
        Handler(Looper.getMainLooper()).post { manager.announceSetup(text) { latch.countDown() } }
        var waitedMs = 0L
        while (!enrolmentCancelled[0] && waitedMs < 20000L) {
            if (latch.await(100, java.util.concurrent.TimeUnit.MILLISECONDS)) break
            waitedMs += 100
        }
    }
    fun startEnrolment() {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permissionNote = "Microphone permission is needed for voice enrolment."
            manager.announceSetup("I need microphone permission to enrol your voice. Please allow it, then try again.")
            return
        }
        WakeWordService.stop(context)
        manager.stopForSetup()
        enrolmentCancelled[0] = false
        wakeSetupState = WakeSetupState.Enrolling(0, WakeReference.REQUIRED_SAMPLES)
        wakeExecutor.execute {
            if (!awaitMicrophoneFree()) {
                Handler(Looper.getMainLooper()).post {
                    applyWakeSetupState(
                        WakeSetupState.Failed("The microphone is still in use, so enrolment cannot start yet. Please try again."),
                        speakResult = true
                    )
                }
                return@execute
            }
            val detector = FewShotWakeDetector(context, forEnrolment = true)
            try {
                if (detector.status !is com.eyely.app.wake.WakeModelStatus.Ready) {
                    val state = FewShotWakeFiles.verifiedSetupState(context)
                    Handler(Looper.getMainLooper()).post { applyWakeSetupState(state, speakResult = true) }
                    return@execute
                }
                val prompts = listOf(
                    "Say Eyely normally, close to the phone.",
                    "Say Eyely normally again.",
                    "Say Eyely a little quieter.",
                    "Say Eyely a little louder.",
                    "Hold the phone at arm's length and say Eyely normally.",
                    "Say Eyely normally again.",
                    "Say Eyely a little quieter.",
                    "Say Eyely a little louder.",
                    "Hold the phone close and say Eyely normally.",
                    "Say Eyely normally again.",
                    "Say Eyely as you would to wake me.",
                    "Say Eyely one last time."
                )
                val embeddings = mutableListOf<FloatArray>()
                var attempts = 0
                speakAndWait(
                    "Voice enrolment. I will ask you to say Eyely ${WakeReference.REQUIRED_SAMPLES} times. " +
                        "Wait for each prompt, then speak."
                )
                while (!enrolmentCancelled[0] && embeddings.size < WakeReference.REQUIRED_SAMPLES && attempts < 30) {
                    attempts++
                    val index = embeddings.size
                    speakAndWait("Sample ${index + 1} of ${WakeReference.REQUIRED_SAMPLES}. ${prompts[index % prompts.size]}")
                    if (enrolmentCancelled[0]) break
                    val recorded = enrolmentRecorder.record()
                    if (enrolmentCancelled[0]) break
                    val samples = recorded.getOrNull()
                    if (samples == null) {
                        speakAndWait(recorded.exceptionOrNull()?.message ?: "I did not hear that. Please try again.")
                        continue
                    }
                    val quality = WakeReference.quality(samples)
                    if (quality != WakeReference.SampleQuality.Accepted) {
                        speakAndWait(WakeReference.qualityMessage(quality))
                        continue
                    }
                    val embedding = detector.embedWindow(WakeReference.centroidWindow(samples))
                    if (embedding == null) {
                        speakAndWait("That sample could not be processed. Please say Eyely again.")
                        continue
                    }
                    embeddings.add(embedding)
                    val accepted = embeddings.size
                    Handler(Looper.getMainLooper()).post {
                        wakeSetupState = WakeSetupState.Enrolling(accepted, WakeReference.REQUIRED_SAMPLES)
                    }
                }
                if (enrolmentCancelled[0]) {
                    val state = FewShotWakeFiles.verifiedSetupState(context)
                    Handler(Looper.getMainLooper()).post {
                        applyWakeSetupState(state, speakResult = false)
                        manager.announceSetup("Voice enrolment cancelled. Your previous voice reference was kept.")
                    }
                    return@execute
                }
                if (embeddings.size < WakeReference.REQUIRED_SAMPLES) {
                    Handler(Looper.getMainLooper()).post {
                        applyWakeSetupState(
                            WakeSetupState.Failed("Enrolment did not collect enough good samples. Please try again in a quieter place."),
                            speakResult = true
                        )
                    }
                    return@execute
                }
                Handler(Looper.getMainLooper()).post { wakeSetupState = WakeSetupState.Verifying }
                val written = WakeReference.buildReference(embeddings).mapCatching { reference ->
                    WakeReference.writeAtomically(WakeModelInstaller.referenceFile(context), reference).getOrThrow()
                }
                val state = if (written.isSuccess) FewShotWakeFiles.verifiedSetupState(context)
                else WakeSetupState.Failed(written.exceptionOrNull()?.message ?: "Voice enrolment failed.")
                Handler(Looper.getMainLooper()).post { applyWakeSetupState(state, speakResult = true) }
            } finally {
                detector.close()
            }
        }
    }
    fun cancelEnrolment() {
        enrolmentCancelled[0] = true
        enrolmentRecorder.cancel()
        manager.stopForSetup()
    }
    LaunchedEffect(Unit) { refreshWakeSetup(speakResult = false) }
    val wakeModelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) {
            permissionNote = "Wake word model import cancelled."
            manager.announceSetup("Wake word model import cancelled.")
            refreshWakeSetup(speakResult = false)
        } else importWakeModel(uri)
    }
    val wakeReferencePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) {
            permissionNote = "Voice reference import cancelled."
            manager.announceSetup("Voice reference import cancelled.")
            refreshWakeSetup(speakResult = false)
        } else importWakeReference(uri)
    }
    val enrolmentPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startEnrolment()
        else {
            permissionNote = "Microphone permission is needed for voice enrolment."
            manager.announceSetup("I need microphone permission to enrol your voice.")
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { permissionNote = ""; manager.startConversation() }
        else permissionNote = "Microphone permission is needed for voice control. You can allow it in Android settings."
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = pendingCameraAction[0]; pendingCameraAction[0] = null
        val reply = pendingCameraReply[0]; pendingCameraReply[0] = null
        if (granted) action?.invoke()
        else { permissionNote = "Camera permission is needed for Eyely to see. You can allow it in Android settings, then ask again."; reply?.invoke("I need camera permission to see. Please allow it, then ask again.") }
    }
    cameraPermissionLauncherHolder[0] = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) }

    fun startModelInstall(allowMetered: Boolean) {
        inferenceExecutor.execute {
            fun post(phase: String, message: String) {
                Handler(Looper.getMainLooper()).post { installPhase = phase; installMessage = message }
            }
            post("checking", "Initialising Eyely. Checking models.")
            val visionValid = EyelyModelStore.verify(context).isReady
            val wakeState = WakeModelInstaller.inspectFiles(WakeModelInstaller.wakeDir(context))
            val wakeModelValid = wakeState is WakeSetupState.ReferenceMissing ||
                wakeState is WakeSetupState.ReferenceInvalid || wakeState is WakeSetupState.Verifying
            val plan = FirstLaunchPlan.plan(visionValid, wakeModelValid, OcrModelStore.isInstalled(context))
            android.util.Log.i("EyelyVoice", "model install plan visionValid=" + visionValid +
                " wakeModelValid=" + wakeModelValid + " downloadVision=" + plan.downloadVision +
                " downloadWake=" + plan.downloadWake)
            Handler(Looper.getMainLooper()).post {
                if (visionValid) visionProgress = 1f
                if (wakeModelValid) wakeProgress = 1f
            }
            if (!plan.needsDownload) { post("ready", "Ready to use."); return@execute }
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            if (caps == null) {
                post("offline", "Eyely needs internet once to download its models. Please connect and try again.")
                Handler(Looper.getMainLooper()).post { manager.announceSetup("Eyely needs internet once to download its models. Please connect, then tap retry.") }
                return@execute
            }
            val metered = !caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            if (metered && !allowMetered) {
                val mb = plan.totalBytes / (1024 * 1024)
                post("consent", "Downloading Eyely models needs about $mb MB. You are on mobile data. Download now, or wait for Wi-Fi?")
                Handler(Looper.getMainLooper()).post { manager.announceSetup("Downloading Eyely models needs about $mb megabytes on mobile data. Please choose download now, or wait for Wi-Fi.") }
                return@execute
            }
            val downloader = ModelDownloader()
            val downloadsDir = java.io.File(context.filesDir, "downloads")
            var failure: String? = null
            if (plan.downloadVision && failure == null) {
                post("downloading", "Downloading vision model.")
                val part = java.io.File(downloadsDir, "rfdetr-nano.onnx.part")
                when (val result = downloader.download(EyelyModelCatalog.vision, part) { done, total ->
                    Handler(Looper.getMainLooper()).post { visionProgress = done.toFloat() / total }
                }) {
                    is DownloadResult.Success -> {
                        post("verifying", "Verifying vision model.")
                        val installed = ModelInstaller.install(context, java.io.FileInputStream(result.file))
                        result.file.delete()
                        if (installed.isFailure || !EyelyModelStore.verify(context).isReady) {
                            failure = "The vision model could not be verified. Please try again."
                        } else Handler(Looper.getMainLooper()).post { visionProgress = 1f; refreshVisionModel("auto install") }
                    }
                    is DownloadResult.Failure -> failure = "Vision model download did not finish. Check your connection and try again."
                }
            }
            if (plan.downloadWake && failure == null) {
                post("downloading", "Downloading wake-word model.")
                val part = java.io.File(downloadsDir, "resnet_50_arc_qint8.onnx.part")
                when (val result = downloader.download(EyelyModelCatalog.wake, part) { done, total ->
                    Handler(Looper.getMainLooper()).post { wakeProgress = done.toFloat() / total }
                }) {
                    is DownloadResult.Success -> {
                        post("verifying", "Verifying wake-word model.")
                        val installed = WakeModelInstaller.installModel(
                            java.io.FileInputStream(result.file), WakeModelInstaller.modelFile(context))
                        result.file.delete()
                        val state = WakeModelInstaller.inspectFiles(WakeModelInstaller.wakeDir(context))
                        if (installed.isFailure || state is WakeSetupState.ModelMissing || state is WakeSetupState.ModelInvalid) {
                            failure = "The wake-word model could not be verified. Please try again."
                        } else Handler(Looper.getMainLooper()).post { wakeProgress = 1f }
                    }
                    is DownloadResult.Failure -> failure = "Wake-word model download did not finish. Check your connection and try again."
                }
            }
            if (plan.downloadOcr && failure == null) {
                post("downloading", "Downloading text reading models.")
                for ((spec, target) in listOf(
                    EyelyModelCatalog.ocrDet to OcrModelStore.detFile(context),
                    EyelyModelCatalog.ocrRec to OcrModelStore.recFile(context)
                )) {
                    if (failure != null) break
                    if (target.length() == spec.expectedSize) continue
                    val part = java.io.File(downloadsDir, target.name + ".part")
                    when (val result = downloader.download(spec, part) { _, _ -> }) {
                        is DownloadResult.Success -> {
                            post("verifying", "Verifying text reading models.")
                            if (!EyelyModelCatalog.installVerifiedPart(result.file, target)) {
                                failure = "The text reading model could not be installed. Please try again."
                            }
                        }
                        is DownloadResult.Failure -> failure = "Text reading model download did not finish. Check your connection and try again."
                    }
                }
            }
            if (failure != null) {
                android.util.Log.w("EyelyVoice", "model install failed: " + failure)
                post("failed", failure!!)
                Handler(Looper.getMainLooper()).post { manager.announceSetup(failure!!) }
            } else {
                post("ready", "Ready to use.")
                Handler(Looper.getMainLooper()).post {
                    refreshWakeSetup(false)
                    manager.announceSetup("Eyely models are installed and verified. Ready to use.")
                }
            }
        }
    }
    LaunchedEffect(Unit) { startModelInstall(allowMetered = false) }

    fun talkTapped() {
        val granted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) manager.tapCentralVisual() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    val colors = when {
        contrast -> darkColorScheme(background = Color.Black, surface = Color.Black, onBackground = Color.White, onSurface = Color.White, primary = Color.Yellow)
        dark -> darkColorScheme(background = DeepNavy, surface = SlateBlue, primary = SoftMint, onBackground = Color.White, onSurface = Color.White)
        else -> lightColorScheme(background = Color(0xFFF4F8F7), surface = SoftMint, primary = SlateBlue, onBackground = DeepNavy, onSurface = DeepNavy)
    }
    MaterialTheme(colorScheme = colors) {
        Surface(Modifier.fillMaxSize()) {
            if (screen == Screen.Settings) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text("Settings", fontSize = (30 * textScale).sp, fontWeight = FontWeight.SemiBold)
                    Text("Say a setting out loud, or use these controls.", fontSize = (17 * textScale).sp)
                    SettingSwitch("Dark mode", dark) { dark = it; save() }
                    SettingSwitch("High contrast", contrast) { contrast = it; save() }
                    SettingSwitch("Reduce animations", reduceMotion) { reduceMotion = it; save() }
                    SettingSwitch("Wake word listening", wakeListening) { enabled ->
                        if (!enabled) {
                            wakeListening = false; save(); WakeWordService.stop(context)
                        } else if (!wakeSetupState.isReady) {
                            wakeListening = false; save()
                            permissionNote = wakeSetupState.statusText()
                            manager.announceSetup(wakeSetupState.spokenMessage())
                            refreshWakeSetup(speakResult = false)
                        } else if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            if (android.os.Build.VERSION.SDK_INT >= 33 &&
                                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            wakeListening = true; save(); WakeWordService.start(context)
                            manager.announceSetup("Wake word listening on. Say Eyely to wake me.")
                        } else {
                            wakeListening = false; save()
                            permissionNote = "Allow microphone permission first, then turn wake word listening on again."
                            manager.announceSetup("I need microphone permission before I can listen for my name.")
                        }
                    }
                    val micGranted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    val wakeStatus = "Wake listening " + (if (wakeListening) "enabled" else "disabled") +
                        ". Microphone permission " + (if (micGranted) "granted" else "not granted") +
                        ". Listening service " + (if (WakeWordService.isRunning) "running" else "not running") + "."
                    Text(wakeStatus, fontSize = (16 * textScale).sp, modifier = Modifier.semantics { contentDescription = wakeStatus })
                    WakeSetupSection(
                        state = wakeSetupState,
                        textScale = textScale,
                        onImportModel = { wakeModelPicker.launch(arrayOf("*/*")) },
                        onEnrolVoice = {
                            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                startEnrolment()
                            } else {
                                enrolmentPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onImportReference = { wakeReferencePicker.launch(arrayOf("*/*")) },
                        onCancelEnrolment = { cancelEnrolment() }
                    )
                    val visionStatus = when {
                        modelImportState == ModelInstallState.Importing -> "Importing vision model."
                        modelImportState == ModelInstallState.Verifying -> "Verifying vision model."
                        modelChecking || modelReadiness == null -> "Checking vision model."
                        else -> when (modelReadiness!!.status) {
                            VisionModelStatus.Ready -> "Vision model ready and verified."
                            VisionModelStatus.Missing -> "Vision model missing. Import rfdetr-nano.onnx to enable object detection."
                            VisionModelStatus.InvalidSize -> "Vision model file is incomplete or the wrong size. Please re-import rfdetr-nano.onnx."
                            VisionModelStatus.ChecksumMismatch -> "Vision model failed checksum verification. Please re-import the verified rfdetr-nano.onnx."
                            VisionModelStatus.OnnxInitFailed -> "Vision model could not be started by ONNX Runtime. Please re-import rfdetr-nano.onnx."
                        }
                    }
                    Text(visionStatus, fontSize = (16 * textScale).sp, modifier = Modifier.semantics { contentDescription = visionStatus })
                    if (modelImportNote.isNotEmpty()) {
                        Text(modelImportNote, fontSize = (16 * textScale).sp, modifier = Modifier.semantics { contentDescription = modelImportNote })
                    }
                    if (modelImportState != ModelInstallState.Importing && modelImportState != ModelInstallState.Verifying) {
                        BigButton(if (modelReadiness?.isReady == true) "Replace vision model" else "Import vision model") { modelPicker.launch(arrayOf("*/*")) }
                    }
                    val llmStatus = when (llmInstallState) {
                        LlmInstallState.INSTALLED, LlmInstallState.READY -> "Optional language model installed. It runs locally on this phone."
                        LlmInstallState.DOWNLOADING -> "Downloading language model: " + llmProgress + " percent."
                        LlmInstallState.VERIFYING -> "Verifying language model checksum."
                        LlmInstallState.WAITING_FOR_CONSENT -> {
                            val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
                            val metered = cm.isActiveNetworkMetered
                            "Download the optional Qwen3 language model (about 343 MB)? It runs locally after installation and improves natural answers. Eyely works without it." +
                                if (metered) " You are on a metered connection, so this download may use mobile data charges. Wi-Fi is recommended." else ""
                        }
                        LlmInstallState.ERROR -> "Language model is damaged or the download failed. Eyely continues with standard answers."
                        else -> "Optional language model not installed. Eyely works without it using standard answers."
                    }
                    Text(llmStatus, fontSize = (16 * textScale).sp, modifier = Modifier.semantics { contentDescription = llmStatus })
                    when (llmInstallState) {
                        LlmInstallState.WAITING_FOR_CONSENT -> {
                            BigButton("Download language model (343 MB)") {
                                if (llmInstall.grantConsent()) {
                                    llmInstallState = llmInstall.state
                                    inferenceExecutor.execute {
                                        val spec = EyelyModelCatalog.llm
                                        val part = java.io.File(context.filesDir, "downloads/" + LlmModelStore.modelFile(context).name + ".part")
                                        val result = ModelDownloader().download(spec, part) { downloaded, total ->
                                            llmInstall.onProgress(downloaded, total)
                                            Handler(Looper.getMainLooper()).post { llmProgress = llmInstall.progressPercent }
                                            if (llmInstall.cancelRequested) throw java.util.concurrent.CancellationException("cancelled by user")
                                        }
                                        Handler(Looper.getMainLooper()).post {
                                            when (result) {
                                                is com.eyely.app.models.DownloadResult.Success -> {
                                                    llmInstall.onVerifying(); llmInstallState = llmInstall.state
                                                    if (EyelyModelCatalog.installVerifiedPart(result.file, LlmModelStore.modelFile(context))) {
                                                        llmInstall.onInstalled()
                                                    } else llmInstall.onError()
                                                }
                                                is com.eyely.app.models.DownloadResult.Failure ->
                                                    if (llmInstall.cancelRequested) llmInstall.onCancelled() else llmInstall.onError()
                                            }
                                            llmInstallState = llmInstall.state
                                        }
                                    }
                                }
                            }
                            BigButton("Not now") { llmInstall.declineConsent(); llmInstallState = llmInstall.state }
                        }
                        LlmInstallState.DOWNLOADING, LlmInstallState.VERIFYING ->
                            BigButton("Cancel language model download") { llmInstall.requestCancel() }
                        LlmInstallState.INSTALLED, LlmInstallState.READY ->
                            BigButton("Remove language model") {
                                llmProvider[0]?.close(); llmProvider[0] = null
                                LlmModelStore.modelFile(context).delete()
                                llmInstall.onRemoved(); llmInstallState = llmInstall.state
                            }
                        else -> BigButton("Install optional language model") {
                            llmInstall.requestConsent(); llmInstallState = llmInstall.state
                        }
                    }
                    Text("Text size", fontSize = (18 * textScale).sp)
                    Slider(textScale, { textScale = it; save() }, valueRange = 0.9f..1.6f, modifier = Modifier.semantics { contentDescription = "Text size slider" })
                    Text("Speaking speed", fontSize = (18 * textScale).sp)
                    Slider(speechRate, { speechRate = it; save() }, valueRange = 0.5f..1.6f, modifier = Modifier.semantics { contentDescription = "Speaking speed slider" })
                    Text("Language preference: " + if (languageTag.startsWith("ur")) "Urdu" else "English", fontSize = (18 * textScale).sp)
                    BigButton("Back to home") { screen = Screen.Home }
                }
            } else {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))))) {
                    Column(Modifier.fillMaxSize().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("◉ Eyely", fontSize = (24 * textScale).sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { contentDescription = "Eyely logo" })
                            TextButton(onClick = { screen = Screen.Settings }, modifier = Modifier.heightIn(min = 56.dp).semantics { contentDescription = "Open accessibility settings" }) {
                                Text("Settings", fontSize = (18 * textScale).sp)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        CentralEyeVisual(state = conversationState, reduceMotion = reduceMotion, cameraActive = cameraActive, onTap = { talkTapped() })
                        Spacer(Modifier.height(28.dp))
                        Text("Your world, through sound.", fontSize = (24 * textScale).sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(10.dp))
                        Text("Welcome. Tap the eye, then just talk to me.", fontSize = (18 * textScale).sp, textAlign = TextAlign.Center)
                        if (installPhase != "ready") {
                            Spacer(Modifier.height(16.dp))
                            Text(installMessage, fontSize = (18 * textScale).sp, textAlign = TextAlign.Center,
                                modifier = Modifier.semantics { contentDescription = installMessage })
                            Spacer(Modifier.height(12.dp))
                            Text("Vision model", fontSize = (16 * textScale).sp)
                            LinearProgressIndicator(progress = { visionProgress }, modifier = Modifier.fillMaxWidth().height(10.dp),
                                color = MutedTeal, trackColor = SlateBlue)
                            Spacer(Modifier.height(8.dp))
                            Text("Wake-word model", fontSize = (16 * textScale).sp)
                            LinearProgressIndicator(progress = { wakeProgress }, modifier = Modifier.fillMaxWidth().height(10.dp),
                                color = SoftMint, trackColor = SlateBlue)
                            Spacer(Modifier.height(8.dp))
                            val overall = (visionProgress + wakeProgress) / 2f
                            Text("Overall " + (overall * 100).toInt() + "%", fontSize = (16 * textScale).sp)
                            if (installPhase == "consent") {
                                BigButton("Download now on mobile data") { startModelInstall(allowMetered = true) }
                                BigButton("Wait for Wi-Fi") { installPhase = "offline"; installMessage = "Waiting for Wi-Fi. Connect to Wi-Fi, then tap retry." }
                            }
                            if (installPhase == "offline" || installPhase == "failed") {
                                BigButton("Retry model download") { startModelInstall(allowMetered = false) }
                            }
                        }
                        if (permissionNote.isNotBlank()) {
                            Spacer(Modifier.height(12.dp))
                            Text(permissionNote, fontSize = (16 * textScale).sp, textAlign = TextAlign.Center)
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

// CameraActive is shown only when EyelyCameraController reports a bound
// CameraX use case, never from intent or a button press alone.
enum class CircleVisualState { Idle, Listening, Processing, Speaking, Sleeping, Error, CameraActive }

fun circleVisualState(state: ConversationState, cameraActuallyActive: Boolean = false): CircleVisualState =
    if (cameraActuallyActive && state != ConversationState.Speaking && state != ConversationState.Sleeping && state != ConversationState.Error && state != ConversationState.Processing && state != ConversationState.Recognising) CircleVisualState.CameraActive else when (state) {
        ConversationState.Idle, ConversationState.Interrupted -> CircleVisualState.Idle
        ConversationState.Listening -> CircleVisualState.Listening
        ConversationState.Recognising, ConversationState.Processing -> CircleVisualState.Processing
        ConversationState.Speaking -> CircleVisualState.Speaking
        ConversationState.Sleeping -> CircleVisualState.Sleeping
        ConversationState.Error -> CircleVisualState.Error
    }

@Composable
fun CentralEyeVisual(state: ConversationState, reduceMotion: Boolean, cameraActive: Boolean = false, onTap: () -> Unit) {
    val visual = circleVisualState(state, cameraActive)
    val label = when (state) {
        ConversationState.Listening -> "Eyely is listening. Tap to stop listening."
        ConversationState.Speaking -> "Eyely is speaking. Tap to interrupt and talk."
        ConversationState.Sleeping -> "Eyely is sleeping. Tap to wake and talk."
        ConversationState.Processing, ConversationState.Recognising -> "Eyely is processing. Tap to interrupt."
        ConversationState.Error -> "Eyely had a problem. Tap to try again."
        else -> "Talk to Eyely. Tap the eye to start a voice conversation."
    }
    val animate = !reduceMotion && visual != CircleVisualState.Sleeping && visual != CircleVisualState.Error
    val rawPhase = run {
        val transition = rememberInfiniteTransition(label = "eyelyCircle")
        val duration = when (visual) {
            CircleVisualState.Processing -> 1400
            CircleVisualState.Listening -> 1800
            CircleVisualState.Speaking -> 900
            else -> 2600
        }
        transition.animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(
                tween(duration, easing = LinearEasing),
                if (visual == CircleVisualState.Processing) RepeatMode.Restart else RepeatMode.Reverse
            ), label = "eyelyPhase"
        ).value
    }
    val phase = if (animate) rawPhase else 0f
    val pulse = when (visual) {
        CircleVisualState.Idle -> 1f + phase * 0.03f
        CircleVisualState.Speaking -> 1f + phase * 0.06f
        CircleVisualState.Listening -> 1f + phase * 0.02f
        else -> 1f
    }
    val dim = if (visual == CircleVisualState.Sleeping) 0.45f else if (visual == CircleVisualState.Error) 0.7f else 1f
    Box(
        Modifier.size(240.dp).graphicsLayer { scaleX = pulse; scaleY = pulse; alpha = dim }.clip(CircleShape)
            .background(Brush.radialGradient(listOf(SoftMint.copy(alpha = 0.9f), MutedTeal.copy(alpha = 0.65f), SlateBlue)))
            .clickable { onTap() }
            .semantics { contentDescription = label; role = Role.Button },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(220.dp)) {
            val centre = Offset(size.width / 2, size.height / 2)
            val unit = size.minDimension
            // Ambient glow, strongest while idle.
            drawCircle(Color.White.copy(alpha = if (visual == CircleVisualState.Idle) 0.10f + phase * 0.10f else 0.08f),
                radius = unit * (0.42f + if (visual == CircleVisualState.Idle) phase * 0.04f else 0f), center = centre)
            when (visual) {
                CircleVisualState.Listening, CircleVisualState.CameraActive -> {
                    for (i in 0..2) {
                        val ringPhase = (phase + i / 3f) % 1f
                        drawCircle(MutedTeal.copy(alpha = (1f - ringPhase) * 0.55f),
                            radius = unit * (0.30f + ringPhase * 0.18f), center = centre, style = Stroke(width = 5f))
                    }
                }
                CircleVisualState.Processing -> {
                    drawArc(Color.White.copy(alpha = 0.9f), startAngle = phase * 360f, sweepAngle = 110f, useCenter = false,
                        topLeft = Offset(centre.x - unit * 0.40f, centre.y - unit * 0.40f),
                        size = androidx.compose.ui.geometry.Size(unit * 0.80f, unit * 0.80f), style = Stroke(width = 8f))
                    drawArc(SoftMint.copy(alpha = 0.65f), startAngle = phase * 360f + 180f, sweepAngle = 70f, useCenter = false,
                        topLeft = Offset(centre.x - unit * 0.34f, centre.y - unit * 0.34f),
                        size = androidx.compose.ui.geometry.Size(unit * 0.68f, unit * 0.68f), style = Stroke(width = 6f))
                }
                CircleVisualState.Speaking -> {
                    for (i in 1..3) {
                        drawArc(Color.White.copy(alpha = 0.35f + phase * 0.4f - i * 0.08f), startAngle = -55f, sweepAngle = 110f, useCenter = false,
                            topLeft = Offset(centre.x - unit * (0.28f + i * 0.08f), centre.y - unit * (0.28f + i * 0.08f)),
                            size = androidx.compose.ui.geometry.Size(unit * (0.56f + i * 0.16f), unit * (0.56f + i * 0.16f)), style = Stroke(width = 7f))
                    }
                }
                else -> {
                    for (i in 1..2) {
                        drawArc(Color.White.copy(alpha = 0.55f - i * 0.15f), startAngle = -55f, sweepAngle = 110f, useCenter = false,
                            topLeft = Offset(centre.x - unit * (0.30f + i * 0.09f), centre.y - unit * (0.30f + i * 0.09f)),
                            size = androidx.compose.ui.geometry.Size(unit * (0.60f + i * 0.18f), unit * (0.60f + i * 0.18f)), style = Stroke(width = 7f))
                    }
                }
            }
            drawCircle(color = Color.White.copy(alpha = 0.92f), radius = unit * 0.27f, center = centre)
            drawCircle(color = DeepNavy, radius = unit * 0.145f, center = centre)
            drawCircle(color = SoftMint, radius = unit * 0.05f, center = Offset(centre.x + 13f, centre.y - 13f))
        }
    }
}

@Composable
fun BigButton(label: String, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 64.dp).semantics { contentDescription = label }) { Text(label, fontSize = 20.sp) }
}
@Composable
fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).semantics { contentDescription = label }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 20.sp); Switch(checked, onChange)
    }
}
