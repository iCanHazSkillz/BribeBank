package com.homeflixlab.bribebank.feature.welcome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homeflixlab.bribebank.core.designsystem.component.BrandGradientBackground
import com.homeflixlab.bribebank.core.designsystem.component.BrandMark
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme

@Composable
fun WelcomeRoute(
    onOpenSettings: () -> Unit,
    viewModel: WelcomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Re-check the server whenever the screen comes back to the foreground.
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    WelcomeScreen(uiState = uiState, onRetry = viewModel::refresh, onOpenSettings = onOpenSettings)
}

@Composable
fun WelcomeScreen(
    uiState: WelcomeUiState,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    BrandGradientBackground {
        Box(Modifier.safeDrawingPadding().padding(16.dp).align(Alignment.TopEnd)) {
            FilledTonalIconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "Settings")
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .safeDrawingPadding()
                .padding(24.dp)
                .widthIn(max = 480.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BrandMark(subtitle = "Family rewards wallet")
            Spacer(Modifier.height(32.dp))
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Server", style = MaterialTheme.typography.titleMedium)
                    Text(
                        uiState.serverUrl ?: "—",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ServerStatusRow(uiState.status)
                    if (uiState.status == ServerStatus.OFFLINE) {
                        OutlinedButton(onClick = onRetry) { Text("Retry") }
                    }
                    Text(
                        "Sign-in is coming in the next milestone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ServerStatusRow(status: ServerStatus) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (status) {
            ServerStatus.CHECKING -> {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text("Checking connection…", style = MaterialTheme.typography.labelLarge)
            }
            ServerStatus.ONLINE -> {
                Icon(Icons.Filled.CheckCircle, null, tint = BribeBankTheme.extendedColors.success)
                Text("Online", style = MaterialTheme.typography.labelLarge, color = BribeBankTheme.extendedColors.success)
            }
            ServerStatus.OFFLINE -> {
                Icon(Icons.Filled.CloudOff, null, tint = MaterialTheme.colorScheme.error)
                Text("Unreachable", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Preview
@Composable
private fun WelcomeScreenPreview() {
    BribeBankTheme {
        WelcomeScreen(
            uiState = WelcomeUiState("http://192.168.1.20:3040", ServerStatus.ONLINE),
            onRetry = {},
            onOpenSettings = {},
        )
    }
}
