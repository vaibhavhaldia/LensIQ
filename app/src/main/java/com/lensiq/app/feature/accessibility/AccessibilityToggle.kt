package com.lensiq.app.feature.accessibility

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

@Composable
fun AccessibilityToggle(
    isEnabled: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .background(
                color = Color.Black.copy(alpha = 0.85f),
                shape = RoundedCornerShape(24.dp)
            )
            .heightIn(min = 48.dp)
            .toggleable(
                value = isEnabled,
                role = Role.Switch,
                onValueChange = onToggle
            )
            .semantics {
                stateDescription =
                    if (isEnabled) "On" else "Off"
            }
            .padding(
                horizontal = 16.dp,
                vertical = 8.dp
            ),

        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = "Audio descriptions",
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium
            )

            Text(
                text = if (isEnabled) "Audio on" else "Audio off",
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.clearAndSetSemantics {}
            )
        }

        Switch(
            checked = isEnabled,
            onCheckedChange = null
        )
    }
}