package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Hardware
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.repository.FormatUtils
import com.example.model.CryptoCoin
import com.example.model.MiningPoolConfig
import com.example.model.MiningTelemetry
import com.example.model.PoolConnectionStatus
import com.example.model.PoolProvider
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.SecurityGuaranteeBanner
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.UiState

@Composable
fun MiningMonitorScreen(
    telemetry: MiningTelemetry,
    configsState: UiState<List<MiningPoolConfig>>,
    activeConfigId: String?,
    defaultPollingSec: Int,
    savedToken: String,
    onSaveConfig: (
        provider: PoolProvider,
        label: String,
        endpointUrl: String,
        workerOrAddress: String,
        coin: CryptoCoin,
        pollingSec: Int,
        token: String
    ) -> Unit,
    onDeleteConfig: (String) -> Unit,
    onStartMonitor: (MiningPoolConfig, String) -> Unit,
    onStopMonitor: () -> Unit
) {
    var selectedProvider by remember { mutableStateOf(PoolProvider.TWOMINERS) }
    var labelInput by remember { mutableStateOf("") }
    var endpointInput by remember { mutableStateOf(PoolProvider.TWOMINERS.defaultUrlTemplate) }
    var workerInput by remember { mutableStateOf("") }
    var selectedCoin by remember { mutableStateOf(CryptoCoin.LTC) }
    var pollingSecText by remember(defaultPollingSec) { mutableStateOf(defaultPollingSec.toString()) }
    var tokenInput by remember(savedToken) { mutableStateOf(savedToken) }
    var formError by remember { mutableStateOf<String?>(null) }

    val isRunning = telemetry.connectionStatus == PoolConnectionStatus.CONNECTED ||
        telemetry.connectionStatus == PoolConnectionStatus.CONNECTING

    val statusColor = when (telemetry.connectionStatus) {
        PoolConnectionStatus.CONNECTED -> EmeraldVerified
        PoolConnectionStatus.CONNECTING -> AmberWarning
        PoolConnectionStatus.ERROR -> CrimsonLoss
        PoolConnectionStatus.DISCONNECTED, PoolConnectionStatus.STOPPED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("mining_monitor_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mining Hardware Monitor",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Authorized mining-pool & ASIC hardware API telemetry",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    color = statusColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("mining_status_badge")
                ) {
                    Text(
                        text = telemetry.connectionStatus.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        item {
            SecurityGuaranteeBanner(
                text = "External telemetry only: this Android phone does not mine cryptocurrency or simulate hash rates. Connect only to your own authorized pool or miner API."
            )
        }

        // Live Telemetry KPIs
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMetricCard(
                        title = "Actual Hash Rate",
                        value = FormatUtils.formatHashRate(telemetry.hashRateHs),
                        subtitle = telemetry.poolOrHardwareName,
                        icon = Icons.Default.Memory,
                        accentColor = CyberCyan,
                        testTag = "mining_hashrate_card",
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Verified Rewards",
                        value = FormatUtils.formatCoinAmount(telemetry.verifiedRewardsCoin, telemetry.rewardCoinSymbol),
                        subtitle = "Pool confirmed payout/reward",
                        icon = Icons.Default.Verified,
                        accentColor = EmeraldVerified,
                        testTag = "mining_rewards_card",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMetricCard(
                        title = "Accepted Shares",
                        value = telemetry.acceptedShares.toString(),
                        subtitle = "${telemetry.workersOnline} workers online",
                        icon = Icons.Default.CheckCircle,
                        accentColor = EmeraldVerified,
                        testTag = "mining_accepted_card",
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Rejected Shares",
                        value = telemetry.rejectedShares.toString(),
                        subtitle = "Stale: ${telemetry.staleShares} • Blocks: ${telemetry.blocksFound}",
                        icon = Icons.Default.Close,
                        accentColor = CrimsonLoss,
                        testTag = "mining_rejected_card",
                        modifier = Modifier.weight(1f)
                    )
                }
                KpiMetricCard(
                    title = "Blocks Found & Sync",
                    value = "${telemetry.blocksFound} Blocks",
                    subtitle = telemetry.lastUpdatedMs?.let {
                        "Updated ${FormatUtils.formatEpochMillis(it)}"
                    } ?: "Not polled yet",
                    icon = Icons.Default.ViewInAr,
                    accentColor = AmberWarning,
                    testTag = "mining_blocks_card",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (telemetry.errorMessage != null) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Telemetry error: ${telemetry.errorMessage}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // Start / Stop Monitoring Controls
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        formError = null
                        val interval = pollingSecText.toIntOrNull()?.coerceIn(5, 3600) ?: 30
                        if (endpointInput.isBlank() ||
                            (!endpointInput.startsWith("https://") && !endpointInput.startsWith("http://"))
                        ) {
                            formError = "Enter a valid HTTP(S) mining pool or local hardware API URL."
                            return@Button
                        }
                        if (endpointInput.contains("{address}") && workerInput.isBlank()) {
                            formError = "Enter your Authorized Payout Address below to replace {address}."
                            return@Button
                        }
                        val transientConfig = MiningPoolConfig(
                            id = activeConfigId.orEmpty(),
                            poolProvider = selectedProvider.name,
                            label = labelInput.ifBlank { selectedProvider.displayName },
                            endpointUrl = endpointInput.trim(),
                            workerOrAddress = workerInput.trim(),
                            coinSymbol = selectedCoin.symbol,
                            pollingIntervalSec = interval.toLong()
                        )
                        onStartMonitor(transientConfig, tokenInput)
                    },
                    enabled = !isRunning,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("start_mining_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Start Monitor")
                }
                Button(
                    onClick = onStopMonitor,
                    enabled = isRunning,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("stop_mining_button")
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Stop Monitor")
                }
            }
        }

        // Endpoint Configuration Card
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Configure Pool / Hardware Endpoint",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PoolProvider.entries.forEach { provider ->
                            FilterChip(
                                selected = selectedProvider == provider,
                                onClick = {
                                    selectedProvider = provider
                                    endpointInput = provider.defaultUrlTemplate
                                    if (provider == PoolProvider.BRAIINS || provider == PoolProvider.BITAXE_LOCAL) {
                                        selectedCoin = CryptoCoin.BTC
                                    }
                                },
                                label = { Text(provider.displayName) }
                            )
                        }
                    }
                    Text(
                        text = selectedProvider.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = labelInput,
                        onValueChange = { labelInput = it },
                        label = { Text("Profile Label") },
                        placeholder = { Text("e.g. Home Bitaxe Ultra / LTC Pool") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mining_label_input")
                    )

                    OutlinedTextField(
                        value = endpointInput,
                        onValueChange = { endpointInput = it },
                        label = { Text("API Endpoint URL") },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mining_endpoint_input")
                    )

                    OutlinedTextField(
                        value = workerInput,
                        onValueChange = { workerInput = it },
                        label = { Text("Authorized Payout Address / Worker") },
                        placeholder = { Text("Enter your pool wallet address (replaces {address})") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mining_worker_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = pollingSecText,
                            onValueChange = { pollingSecText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Poll Interval (s)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = { tokenInput = it },
                            label = { Text("Read-Only Auth Token") },
                            placeholder = { Text("Stored locally only") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.weight(1.4f)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(CryptoCoin.BTC, CryptoCoin.LTC, CryptoCoin.ETH).forEach { c ->
                            FilterChip(
                                selected = selectedCoin == c,
                                onClick = { selectedCoin = c },
                                label = { Text(c.symbol) }
                            )
                        }
                    }

                    if (formError != null) {
                        Text(
                            text = formError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            formError = null
                            val interval = pollingSecText.toIntOrNull()?.coerceIn(5, 3600) ?: 30
                            if (endpointInput.isBlank() || endpointInput.trim().length < 8) {
                                formError = "Please enter a valid pool or hardware API URL."
                                return@OutlinedButton
                            }
                            if (endpointInput.contains("{address}") && workerInput.isBlank()) {
                                formError = "Enter your Authorized Payout Address above before saving."
                                return@OutlinedButton
                            }
                            onSaveConfig(
                                selectedProvider,
                                labelInput.ifBlank { selectedProvider.displayName },
                                endpointInput.trim(),
                                workerInput.trim(),
                                selectedCoin,
                                interval,
                                tokenInput
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_mining_config_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Pool Profile")
                    }
                }
            }
        }

        // Saved Profiles
        item {
            Text(
                text = "Saved Mining Profiles",
                style = MaterialTheme.typography.titleMedium
            )
        }

        when (configsState) {
            is UiState.Loading -> {
                item {
                    Text(
                        text = "Loading saved mining profiles...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            is UiState.Error -> {
                item {
                    Text(
                        text = configsState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            is UiState.Success -> {
                if (configsState.data.isEmpty()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No saved pool profiles yet. Configure your pool or hardware endpoint above and tap Save Pool Profile.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(configsState.data, key = { it.id }) { cfg ->
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            border = BorderStroke(
                                1.dp,
                                if (activeConfigId == cfg.id) EmeraldVerified else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Hardware,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cfg.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${cfg.coinSymbol} • ${cfg.pollingIntervalSec}s poll • ${cfg.endpointUrl}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        selectedProvider = PoolProvider.fromName(cfg.poolProvider)
                                        labelInput = cfg.label
                                        endpointInput = cfg.endpointUrl
                                        workerInput = cfg.workerOrAddress
                                        selectedCoin = CryptoCoin.fromSymbol(cfg.coinSymbol)
                                        pollingSecText = cfg.pollingIntervalSec.toString()
                                        onStartMonitor(cfg, tokenInput)
                                    }
                                ) {
                                    Text("Run")
                                }
                                IconButton(onClick = { onDeleteConfig(cfg.id) }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Delete profile",
                                        tint = CrimsonLoss
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
