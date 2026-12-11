package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.network.AddressValidator
import com.example.data.repository.FormatUtils
import com.example.model.CoinMarketData
import com.example.model.CryptoCoin
import com.example.model.WalletInvestigation
import com.example.ui.components.CoinBadgeIcon
import com.example.ui.components.CoinSelectionCard
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.UiState

@Composable
fun WalletHistoryScreen(
    investigationsState: UiState<List<WalletInvestigation>>,
    onRescan: (WalletInvestigation) -> Unit,
    onDelete: (String) -> Unit,
    onUpdateNotes: (String, String) -> Unit,
    onExportInvestigation: (WalletInvestigation) -> Unit,
    onOpenInvestigate: () -> Unit
) {
    var selectedFilterCoin by remember { mutableStateOf<CryptoCoin?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var activeDetail by remember { mutableStateOf<WalletInvestigation?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wallet_history_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Wallet Investigation History",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "Saved cloud-synced public ledger audits and verified tx hashes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Filter by address, chain, or tx hash...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear filter")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_search_input")
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedFilterCoin == null,
                    onClick = { selectedFilterCoin = null },
                    label = { Text("All Chains") }
                )
                CryptoCoin.entries.forEach { coin ->
                    FilterChip(
                        selected = selectedFilterCoin == coin,
                        onClick = { selectedFilterCoin = if (selectedFilterCoin == coin) null else coin },
                        label = { Text(coin.symbol) }
                    )
                }
            }
        }

        when (investigationsState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = investigationsState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
            is UiState.Success -> {
                val filtered = investigationsState.data.filter { item ->
                    val matchesCoin = selectedFilterCoin == null ||
                        item.blockchain.equals(selectedFilterCoin!!.symbol, ignoreCase = true)
                    val q = searchQuery.trim().lowercase()
                    val matchesQuery = q.isEmpty() ||
                        item.address.lowercase().contains(q) ||
                        item.blockchain.lowercase().contains(q) ||
                        item.networkLabel.lowercase().contains(q) ||
                        (item.notes?.lowercase()?.contains(q) == true) ||
                        item.recentTxHashes.any { it.lowercase().contains(q) }
                    matchesCoin && matchesQuery
                }

                if (filtered.isEmpty()) {
                    item {
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = if (investigationsState.data.isEmpty()) {
                                        "No Saved Investigations"
                                    } else {
                                        "No Matching Investigations"
                                    },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Button(onClick = onOpenInvestigate) {
                                    Text("Scan New Wallet")
                                }
                            }
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { inv ->
                        val coin = CryptoCoin.fromSymbol(inv.blockchain)
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { activeDetail = inv }
                                .testTag("history_item_${inv.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CoinBadgeIcon(coin = coin)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = FormatUtils.formatCompactAddress(inv.address),
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${inv.networkLabel} • ${inv.txCount} txs",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = FormatUtils.formatCoinAmount(inv.balanceCoin, inv.blockchain),
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = FormatUtils.formatUsd(inv.usdValue),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                                if (!inv.notes.isNullOrBlank()) {
                                    Text(
                                        text = "Note: ${inv.notes}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onRescan(inv) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Re-Scan")
                                    }
                                    OutlinedButton(
                                        onClick = { onExportInvestigation(inv) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Export")
                                    }
                                    IconButton(onClick = { onDelete(inv.id) }) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Delete investigation",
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

    activeDetail?.let { detail ->
        InvestigationDetailDialog(
            investigation = detail,
            onDismiss = { activeDetail = null },
            onSaveNotes = { notes ->
                onUpdateNotes(detail.id, notes)
                activeDetail = null
            },
            onExport = {
                onExportInvestigation(detail)
            }
        )
    }
}

@Composable
private fun InvestigationDetailDialog(
    investigation: WalletInvestigation,
    onDismiss: () -> Unit,
    onSaveNotes: (String) -> Unit,
    onExport: () -> Unit
) {
    var notesInput by remember(investigation.id) { mutableStateOf(investigation.notes.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("${investigation.blockchain} Investigation Details")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = investigation.address,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                )
                Text(
                    text = "Balance: ${FormatUtils.formatCoinAmount(investigation.balanceCoin, investigation.blockchain)} (${FormatUtils.formatUsd(investigation.usdValue)})",
                    style = MaterialTheme.typography.titleSmall,
                    color = EmeraldVerified
                )
                Text(
                    text = "Received: ${FormatUtils.formatCoinAmount(investigation.receivedTotalCoin, investigation.blockchain)} | Spent: ${FormatUtils.formatCoinAmount(investigation.spentTotalCoin, investigation.blockchain)}",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = notesInput,
                    onValueChange = { notesInput = it.take(500) },
                    label = { Text("Investigation Notes") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Verified Tx Hashes (${investigation.recentTxHashes.size}):",
                    style = MaterialTheme.typography.labelMedium
                )
                if (investigation.recentTxHashes.isEmpty()) {
                    Text("No hashes captured.", style = MaterialTheme.typography.bodySmall)
                } else {
                    investigation.recentTxHashes.forEach { hash ->
                        Text(
                            text = "• $hash",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSaveNotes(notesInput) }) {
                Text("Save Note")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onExport) {
                    Text("Export")
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    )
}

@Composable
fun SearchScreen(
    marketPricesState: UiState<Map<CryptoCoin, CoinMarketData>>,
    investigationsState: UiState<List<WalletInvestigation>>,
    onInvestigateAddress: (CryptoCoin, String) -> Unit,
    onOpenCoin: (CryptoCoin) -> Unit,
    onOpenHistory: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val marketMap = (marketPricesState as? UiState.Success)?.data ?: emptyMap()
    val investigations = (investigationsState as? UiState.Success)?.data ?: emptyList()

    val detectedCoin = remember(query) {
        if (query.trim().length >= 26) AddressValidator.detectProbableCoin(query) else null
    }

    val matchingCoins = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) CryptoCoin.entries
        else CryptoCoin.entries.filter {
            it.symbol.lowercase().contains(q) ||
                it.displayName.lowercase().contains(q) ||
                it.defaultNetwork.lowercase().contains(q)
        }
    }

    val matchingInvestigations = remember(query, investigations) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) investigations.take(5)
        else investigations.filter { inv ->
            inv.address.lowercase().contains(q) ||
                inv.blockchain.lowercase().contains(q) ||
                (inv.notes?.lowercase()?.contains(q) == true) ||
                inv.recentTxHashes.any { it.lowercase().contains(q) }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("search_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Global Search",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "Search cryptocurrencies, saved wallet audits, tx hashes, or paste a public address to scan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search BTC, ETH, address, or tx hash...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("global_search_input")
            )
        }

        if (detectedCoin != null) {
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Detected ${detectedCoin.displayName} Address",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = FormatUtils.formatCompactAddress(query.trim()),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                            )
                        }
                        Button(
                            onClick = { onInvestigateAddress(detectedCoin, query.trim()) },
                            modifier = Modifier.testTag("search_investigate_detected_button")
                        ) {
                            Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Scan Now")
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Coins (${matchingCoins.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        items(matchingCoins, key = { it.symbol }) { coin ->
            CoinSelectionCard(
                coin = coin,
                marketData = marketMap[coin],
                verifiedHoldingCoin = investigations
                    .filter { it.blockchain.equals(coin.symbol, ignoreCase = true) }
                    .sumOf { it.balanceCoin },
                onClick = { onOpenCoin(coin) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Matching Investigations (${matchingInvestigations.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(onClick = onOpenHistory) {
                    Text("Open History")
                }
            }
        }

        if (matchingInvestigations.isEmpty()) {
            item {
                Text(
                    text = "No matching saved wallet investigations.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(matchingInvestigations, key = { it.id }) { inv ->
                val coin = CryptoCoin.fromSymbol(inv.blockchain)
                Card(
                    shape = MaterialTheme.shapes.small,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onInvestigateAddress(coin, inv.address) }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CoinBadgeIcon(coin = coin, size = 34.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = FormatUtils.formatCompactAddress(inv.address),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily)
                            )
                            Text(
                                text = "${inv.networkLabel} • ${FormatUtils.formatUsd(inv.usdValue)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.Default.Radar,
                            contentDescription = "Re-scan wallet",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
