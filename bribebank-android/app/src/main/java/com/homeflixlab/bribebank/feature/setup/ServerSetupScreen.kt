package com.homeflixlab.bribebank.feature.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homeflixlab.bribebank.core.designsystem.component.BrandGradientBackground
import com.homeflixlab.bribebank.core.designsystem.component.BrandMark
import com.homeflixlab.bribebank.core.designsystem.component.openAppSettings
import com.homeflixlab.bribebank.core.designsystem.component.rememberLocalNetworkPermissionRequest
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme

@Composable
fun ServerSetupRoute(
    initialSetup: Boolean,
    onConnected: () -> Unit,
    onBack: () -> Unit,
    viewModel: ServerSetupViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.connected.collect { onConnected() } }

    // Android 17+: a LAN server needs the local network permission before we can probe it.
    val requestLocalNetwork = rememberLocalNetworkPermissionRequest(viewModel::onLocalNetworkPermissionResult)
    LaunchedEffect(uiState.status) {
        if (uiState.status == ConnectionStatus.NeedsLocalNetworkPermission) requestLocalNetwork()
    }

    ServerSetupScreen(
        uiState = uiState,
        showBack = !initialSetup,
        onInputChange = viewModel::onInputChange,
        onConnect = viewModel::connect,
        onSaveAnyway = viewModel::saveAnyway,
        onBack = onBack,
    )
}

@Composable
fun ServerSetupScreen(
    uiState: ServerSetupUiState,
    showBack: Boolean,
    onInputChange: (String) -> Unit,
    onConnect: () -> Unit,
    onSaveAnyway: () -> Unit,
    onBack: () -> Unit,
) {
    val checking = uiState.status is ConnectionStatus.Checking ||
        uiState.status is ConnectionStatus.NeedsLocalNetworkPermission
    val context = LocalContext.current
    val failure = uiState.status as? ConnectionStatus.Failed

    BrandGradientBackground {
        Column(
            modifier = Modifier
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
                .align(Alignment.Center)
                .widthIn(max = 480.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (showBack) {
                Box(Modifier.fillMaxWidth()) {
                    FilledTonalIconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            }
            BrandMark(subtitle = "Family rewards wallet")
            Spacer(Modifier.height(32.dp))

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text("Connect to your server", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Enter the address of your family's BribeBank server.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = uiState.input,
                        onValueChange = onInputChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Server address") },
                        placeholder = { Text("bribebank.example.com") },
                        leadingIcon = { Icon(Icons.Filled.Dns, contentDescription = null) },
                        singleLine = true,
                        enabled = !checking,
                        isError = failure != null,
                        supportingText = {
                            Text(failure?.reason?.message() ?: "e.g. https://bribebank.example.com or 192.168.1.20:3040")
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go,
                            autoCorrectEnabled = false,
                        ),
                        keyboardActions = KeyboardActions(onGo = { onConnect() }),
                    )
                    Button(
                        onClick = onConnect,
                        enabled = !checking,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) {
                        if (checking) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Connect")
                        }
                    }
                    if (failure?.reason == FailureReason.LOCAL_NETWORK_DENIED) {
                        TextButton(
                            onClick = { openAppSettings(context) },
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) { Text("Open app settings") }
                    }
                    if (failure?.canSaveAnyway == true) {
                        TextButton(onClick = onSaveAnyway, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                            Text("Use this address anyway")
                        }
                    }
                }
            }
        }
    }
}

private fun FailureReason.message(): String = when (this) {
    FailureReason.EMPTY -> "Enter a server address."
    FailureReason.INVALID_URL -> "That doesn't look like a valid address."
    FailureReason.UNREACHABLE -> "Couldn't reach the server. Check the address and your network."
    FailureReason.NOT_BRIBEBANK -> "A server answered, but it isn't a BribeBank API."
    FailureReason.CLEARTEXT_BLOCKED -> "This build requires HTTPS. Use an https:// address."
    FailureReason.TLS_ERROR -> "Secure connection failed (certificate problem)."
    FailureReason.LOCAL_NETWORK_DENIED ->
        "This server is on your local network. Allow BribeBank to access nearby devices / local network in app settings."
}

@Preview
@Composable
private fun ServerSetupScreenPreview() {
    BribeBankTheme {
        ServerSetupScreen(
            uiState = ServerSetupUiState(
                input = "192.168.1.20:3040",
                status = ConnectionStatus.Failed(FailureReason.UNREACHABLE, canSaveAnyway = true),
            ),
            showBack = false,
            onInputChange = {},
            onConnect = {},
            onSaveAnyway = {},
            onBack = {},
        )
    }
}
