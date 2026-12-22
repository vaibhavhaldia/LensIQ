package com.lensiq.app.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

@Composable
fun PrivacyPolicyButton(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    TextButton(
        modifier = modifier,
        onClick = {
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse(
                    "https://vaibhavhaldia.github.io/" +
                            "LensIQ/privacy-policy.html"
                )
            )

            context.startActivity(intent)
        }
    ) {
        Text("Privacy Policy")
    }
}