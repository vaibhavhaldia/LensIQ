package com.lensiq.app.feature.camera

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

@Composable
internal fun CameraActionBar(
    onCapture: () -> Unit,
    onGallery: () -> Unit,
    onControls: () -> Unit,
    captureEnabled: Boolean,
    modifier: Modifier = Modifier
) {

    Surface(
        modifier = modifier.fillMaxWidth(),
        tonalElevation = 3.dp
    ) {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(
                    horizontal = 12.dp,
                    vertical = 10.dp
                ),
            horizontalArrangement =
                Arrangement.SpaceBetween,
            verticalAlignment =
                Alignment.CenterVertically
        ) {

            TextButton(onClick = onGallery) {
                Text("Library")
            }

            FilledIconButton(
                onClick = onCapture,
                enabled = captureEnabled,
                modifier = Modifier
                    .size(68.dp)
                    .semantics {
                        contentDescription = "Capture photograph"
                    },
                shape = CircleShape
            ) {

                Surface(
                    modifier = Modifier.size(50.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.onPrimary
                ) {}
            }

            TextButton(onClick = onControls) {
                Text("Controls")
            }
        }
    }
}