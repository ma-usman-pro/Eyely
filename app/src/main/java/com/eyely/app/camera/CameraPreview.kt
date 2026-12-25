package com.eyely.app.camera

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
fun EyelyCameraPreview(onFrame: (FrameMetadata) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var status by remember { mutableStateOf(if (granted) "Camera permission granted." else "Camera permission needed.") }
    var useFront by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        status = if (ok) "Camera permission granted." else "Camera permission denied. Enable camera in Android settings to use Eyely camera."
    }
    Column {
        Text(status, modifier = Modifier.semantics { contentDescription = status })
        if (!granted) {
            Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Allow camera permission" }) { Text("Allow camera") }
        } else {
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(360.dp).semantics { contentDescription = "Live camera preview" },
                factory = { ctx ->
                    val previewView = PreviewView(ctx)
                    val future = ProcessCameraProvider.getInstance(ctx)
                    future.addListener({
                        val provider = future.get()
                        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                        val analysis = latestFrameAnalysis(EyelyImageAnalyzer(onFrame = onFrame))
                        val selector = if (useFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                        provider.unbindAll()
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                },
            )
            Button(onClick = { useFront = !useFront; status = if (useFront) "Front camera selected. Restart preview to apply." else "Rear camera selected. Restart preview to apply." }, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Switch front or rear camera" }) { Text("Switch camera") }
        }
    }
}
