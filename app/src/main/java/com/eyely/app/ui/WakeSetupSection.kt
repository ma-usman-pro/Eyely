package com.eyely.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eyely.app.wake.WakeSetupState

// Settings section for wake model import and guided voice enrolment.
// Buttons are large and labelled for TalkBack; status is only ever
// described as ready from the verified Ready state.
@Composable
fun WakeSetupSection(
    state: WakeSetupState,
    textScale: Float,
    onImportModel: () -> Unit,
    onEnrolVoice: () -> Unit,
    onImportReference: () -> Unit,
    onCancelEnrolment: () -> Unit
) {
    val status = state.statusText()
    Column {
        Text(
            status,
            fontSize = (16 * textScale).sp,
            modifier = Modifier.semantics { contentDescription = status }
        )
        if (state is WakeSetupState.Enrolling) {
            Button(
                onClick = onCancelEnrolment,
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                    .semantics { contentDescription = "Cancel voice enrolment" }
            ) { Text("Cancel enrolment", fontSize = 20.sp) }
        } else if (!state.isBusy) {
            Button(
                onClick = onImportModel,
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                    .semantics {
                        contentDescription =
                            if (state is WakeSetupState.Ready || state is WakeSetupState.ReferenceMissing ||
                                state is WakeSetupState.ReferenceInvalid
                            ) "Replace wake word model" else "Import wake word model"
                    }
            ) {
                Text(
                    if (state is WakeSetupState.Ready || state is WakeSetupState.ReferenceMissing ||
                        state is WakeSetupState.ReferenceInvalid
                    ) "Replace wake word model" else "Import wake word model",
                    fontSize = 20.sp
                )
            }
            if (state !is WakeSetupState.ModelMissing && state !is WakeSetupState.ModelInvalid) {
                Button(
                    onClick = onEnrolVoice,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                        .semantics {
                            contentDescription =
                                if (state is WakeSetupState.Ready) "Re-enrol my voice" else "Enrol my voice"
                        }
                ) {
                    Text(
                        if (state is WakeSetupState.Ready) "Re-enrol my voice" else "Enrol my voice",
                        fontSize = 20.sp
                    )
                }
                OutlinedButton(
                    onClick = onImportReference,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                        .semantics { contentDescription = "Import existing voice reference" }
                ) { Text("Import existing voice reference", fontSize = 20.sp) }
            }
        }
    }
}
