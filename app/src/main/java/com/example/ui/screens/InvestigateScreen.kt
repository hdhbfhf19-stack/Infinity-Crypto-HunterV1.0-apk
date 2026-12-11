package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.network.AddressValidationResult
import com.example.data.network.AddressValidator
import com.example.data.repository.FormatUtils
import com.example.model.CryptoCoin
import com.example.model.LiveScanResult
import com.example.model.ScanUiState
import com.example.model.TransactionRecord
import com.example.model.UsdtNetwork
import com.example.ui.components.CoinBadgeIcon
import com.example.ui.components.SecurityGuaranteeBanner
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun InvestigateScreen(
    selectedCoin: CryptoCoin,
    selectedUsdtNetwork: UsdtNetwork,
    addressInput: String,
    scanState: ScanUiState,
    autoSaveEnabled: Boolean,
    onSelectCoin: (CryptoCoin) -> Unit,
    onSelectUsdtNetwork: (UsdtNetwork) -> Unit,
    onAddressChange: (String) -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onSaveManually: (LiveScanResult) -> Unit,
    onExportLiveReport: (LiveScanResult) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var copiedHash by remember { mutableStateOf<String?>(null) }
    val isScanning = scanState is ScanUiState.Scanning

    val validationPreview = remember(addressInput, selectedCoin, selectedUsdtNetwork) {
        if (addressInput.isBlank()) null
        else AddressValidator.validate(addressInput, selectedCoin, selectedUsdtNetwork)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("investigate_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Wallet Investigation",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Verify live public balances, on-chain totals, and transaction hashes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            SecurityGuaranteeBanner(
                text = "Public address inspection only. Never enter private keys, WIF keys, or 12/24-word recovery phrases."
            )
        }

        // Blockchain Selector
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Select Blockchain",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CryptoCoin.entries.forEach { coin ->
                        FilterChip(
                            selected = selectedCoin == coin,
                            onClick = { if (!isScanning) onSelectCoin(coin) },
                            enabled = !isScanning,
                            label = { Text("${coin.symbol} (${coin.displayName})") },
                            leadingIcon = { CoinBadgeIcon(coin = coin, size = 22.dp) },
                            modifier = Modifier.testTag("chain_chip_${coin.symbol.lowercase()}")
                        )
                    }
                }
            }
        }

        // Optional USDT Network Selector
        if (selectedCoin == CryptoCoin.USDT) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "USDT Token Standard",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UsdtNetwork.entries.forEach { network ->
                            FilterChip(
                                selected = selectedUsdtNetwork == network,
                                onClick = { if (!isScanning) onSelectUsdtNetwork(network) },
                                enabled = !isScanning,
                                label = { Text(network.label) },
                                modifier = Modifier.testTag("usdt_network_${network.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        // Address Input
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = addressInput,
                    onValueChange = { if (!isScanning) onAddressChange(it) },
                    label = { Text("Public ${selectedCoin.symbol} Wallet Address") },
                    placeholder = { Text(selectedCoin.addressHint) },
                    singleLine = true,
                    enabled = !isScanning,
                    isError = validationPreview is AddressValidationResult.Invalid,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    trailingIcon = {
                        Row {
                            IconButton(
                                onClick = {
                                    clipboard.getText()?.text?.let { onAddressChange(it.trim()) }
                                },
                                enabled = !isScanning,
                                modifier = Modifier.testTag("paste_address_button")
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = "Paste address")
                            }
                            if (addressInput.isNotEmpty()) {
                                IconButton(
                                    onClick = { onAddressChange("") },
                                    enabled = !isScanning,
                                    modifier = Modifier.testTag("clear_address_button")
                                ) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear address")
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wallet_address_input")
                )
                if (validationPreview is AddressValidationResult.Invalid) {
                    Text(
                        text = validationPreview.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        // START SCAN & STOP SCAN Controls
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onStartScan,
                    enabled = !isScanning && addressInput.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("start_scan_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("START SCAN")
                }

                Button(
                    onClick = onStopScan,
                    enabled = isScanning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonLoss,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("stop_scan_button")
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("STOP SCAN")
                }
            }
        }

        // Scan State Feedback
        when (scanState) {
            is ScanUiState.Idle -> {
                item {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Ready to Investigate",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Enter a public ${selectedCoin.displayName} address above and press START SCAN to query verified blockchain endpoints.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            is ScanUiState.Scanning -> {
                item {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scan_progress_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Scanning ${scanState.coin.symbol} Ledger",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${(scanState.progress * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { scanState.progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                            )
                            Text(
                                text = scanState.stageMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            is ScanUiState.Cancelled -> {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scan_cancelled_banner")
                    ) {
                        Text(
                            text = scanState.stageMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
            is ScanUiState.Error -> {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scan_error_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = "Scan error",
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = scanState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
            is ScanUiState.Completed -> {
                val result = scanState.result
                item {
                    ScanResultSummaryCard(
                        result = result,
                        autoSaveEnabled = autoSaveEnabled,
                        onSaveManually = { onSaveManually(result) },
                        onExportReport = { onExportLiveReport(result) }
                    )
                }
                item {
                    Text(
                        text = "Verified Transaction Hashes (${result.transactions.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                if (result.transactions.isEmpty()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No recent transactions returned by ${result.apiSource} for this address.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(result.transactions, key = { it.txHash + it.direction }) { tx ->
                        TransactionHashCard(
                            tx = tx,
                            coinSymbol = result.coin.symbol,
                            isCopied = copiedHash == tx.txHash,
                            onCopyHash = {
                                clipboard.setText(AnnotatedString(tx.txHash))
                                copiedHash = tx.txHash
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanResultSummaryCard(
    result: LiveScanResult,
    autoSaveEnabled: Boolean,
    onSaveManually: () -> Unit,
    onExportReport: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scan_result_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CoinBadgeIcon(coin = result.coin)
                    Column {
                        Text(
                            text = result.networkLabel,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Source: ${result.apiSource}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    color = EmeraldVerified.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldVerified,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = result.status.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldVerified
                        )
                    }
                }
            }

            Text(
                text = result.address,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Verified Balance",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = FormatUtils.formatCoinAmount(result.balanceCoin, result.coin.symbol),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Market Valuation",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = FormatUtils.formatUsd(result.usdValue),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatPill("Received", FormatUtils.formatCoinAmount(result.receivedTotalCoin, result.coin.symbol))
                StatPill("Spent", FormatUtils.formatCoinAmount(result.spentTotalCoin, result.coin.symbol))
                StatPill("Txs", result.txCount.toString())
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!autoSaveEnabled) {
                    OutlinedButton(
                        onClick = onSaveManually,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_scan_button")
                    ) {
                        Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Scan")
                    }
                }
                Button(
                    onClick = onExportReport,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_scan_report_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export Report")
                }
            }
        }
    }
}

@Composable
private fun StatPill(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun TransactionHashCard(
    tx: TransactionRecord,
    coinSymbol: String,
    isCopied: Boolean,
    onCopyHash: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.small,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCopyHash)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = tx.txHash,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = tx.direction,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    if (tx.amountCoin != null && tx.amountCoin > 0.0) {
                        Text(
                            text = FormatUtils.formatCoinAmount(tx.amountCoin, coinSymbol),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (tx.timestampEpochSec != null) {
                        Text(
                            text = FormatUtils.formatEpochSeconds(tx.timestampEpochSec),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            IconButton(onClick = onCopyHash) {
                Icon(
                    imageVector = if (isCopied) Icons.Default.CheckCircle else Icons.Default.ContentCopy,
                    contentDescription = "Copy transaction hash",
                    tint = if (isCopied) EmeraldVerified else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
