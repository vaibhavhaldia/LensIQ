package com.lensiq.app.feature.haptics

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun HapticsSettingRow(
    isEnabled: Boolean,
    onToggle: (Boolean) -> Unit,
    available: Boolean = true,
    busy: Boolean = false,
    modifier: Modifier = Modifier
) {

    Column(modifier = modifier) {

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Column(
                modifier = Modifier.weight(1f)
            ) {

                Text(
                    text = "Haptic AI feedback",
                    style = MaterialTheme.typography.titleMedium
                )

                Text(
                    text = "Feel object, text and photo " +
                            "capture confirmations.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!available) {

                    Text(
                        text = "Haptic feedback unavailable",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Switch(
                checked = isEnabled,
                enabled = available && !busy,
                onCheckedChange = onToggle,
                modifier = Modifier.semantics {
                    contentDescription = "Haptic AI feedback"
                }
            )
        }
    }
}