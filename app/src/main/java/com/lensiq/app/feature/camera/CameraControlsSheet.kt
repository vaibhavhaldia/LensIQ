package com.lensiq.app.feature.camera

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lensiq.app.feature.settings.PrivacyPolicyButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CameraControlsSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {



    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true
        )
    ) {

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),

            verticalArrangement =
                Arrangement.spacedBy(12.dp)
        ) {

            Text(
                text = "Camera controls",
                style = MaterialTheme.typography
                    .headlineSmall
            )

            HorizontalDivider()

            HorizontalDivider()
            content()
            PrivacyPolicyButton(
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}