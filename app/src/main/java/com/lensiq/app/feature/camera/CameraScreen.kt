package com.lensiq.app.feature.camera

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

@Composable
fun CameraScreen(modifier: Modifier = Modifier) {

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "LensIQ",
            style = MaterialTheme.typography.headlineLarge
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Intelligence beyond sight",
            style = MaterialTheme.typography.bodyLarge
        )

        Spacer(modifier = Modifier.height(32.dp))

        Text(text = "Camera not initialized")

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = { },
            enabled = false
        ) {
            Text("Start camera")
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CameraScreenPreview() {
    MaterialTheme {
        CameraScreen()
    }
}