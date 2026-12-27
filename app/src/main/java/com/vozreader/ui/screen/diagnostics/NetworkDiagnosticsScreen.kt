package com.vozreader.ui.screen.diagnostics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vozreader.data.local.DohProvider

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkDiagnosticsScreen(
    viewModel: NetworkDiagnosticsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("VozReader • Phase 1 Network") },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DNS-over-HTTPS (DoH)",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "Đang dùng: ${state.dohSettings.effectiveProvider.displayName}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Switch(
                            checked = state.dohSettings.enabled,
                            onCheckedChange = viewModel::setDohEnabled,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(DohProvider.CLOUDFLARE, DohProvider.GOOGLE).forEach { provider ->
                            FilterChip(
                                selected = state.dohSettings.enabled && state.dohSettings.provider == provider,
                                onClick = { viewModel.selectDohProvider(provider) },
                                label = { Text(provider.displayName) },
                            )
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Kiểm tra kết nối voz.vn & Cloudflare",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Cookies đang lưu: " +
                            if (state.cookieNames.isEmpty()) "(trống)" else state.cookieNames.joinToString(", "),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    state.lastResultSummary?.let { summary ->
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = viewModel::testConnection,
                            enabled = !state.isTesting,
                        ) {
                            Text(if (state.isTesting) "Đang kiểm tra..." else "Ping voz.vn")
                        }
                        OutlinedButton(onClick = viewModel::clearAllCookies) {
                            Text("Xóa Cookie")
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "User-Agent đồng bộ (OkHttp & WebView)",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = state.userAgent,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}
