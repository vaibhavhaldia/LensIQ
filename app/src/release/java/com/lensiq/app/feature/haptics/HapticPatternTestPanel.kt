package com.lensiq.app.feature.haptics

import androidx.compose.runtime.Composable
import androidx.lifecycle.LifecycleOwner

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun HapticPatternTestPanel(
    controller: HapticFeedbackController,
    lifecycleOwner: LifecycleOwner,
    automaticEnabled: Boolean,
    onAutomaticEnabledChange: (Boolean) -> Unit
) {
    // Debug diagnostics intentionally excluded.
}