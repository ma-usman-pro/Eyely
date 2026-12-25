package com.eyely.app.camera

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

@Composable
fun DetectionSummary(detections: List<MobileDetection>) {
    val text = if (detections.isEmpty()) "No object detected in the current image." else detections.joinToString(". ") { "Detected ${it.label} in the image." }
    Text(text, modifier = Modifier.semantics { contentDescription = text })
}
