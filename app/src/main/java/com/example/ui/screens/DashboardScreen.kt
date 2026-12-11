package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CurrencyBitcoin
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.repository.FormatUtils
import com.example.model.CoinMarketData
import com.example.model.CryptoCoin
import com.example.model.MiningTelemetry
import com.example.model.NetworkTelemetry
import com.example.model.PoolConnectionStatus
import com.example.model.WalletInvestigation
import com.example.ui.components.CoinBadgeIcon
import com.example.ui.components.CoinSelectionCard
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.SecurityGuaranteeBanner
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.DashboardSummary
import com.example.ui.viewmodel.UiState

@Composable
fun DashboardScreen(
    summary: DashboardSummary,
    marketPricesState: UiState<Map<CryptoCoin, CoinMarketData>>,
    networkTelemetry: NetworkTelemetry,
    miningTelemetry: MiningTelemetry,
    onlineUsersCount: Int?,
    investigationsState: UiState<List<WalletInvestigation>>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onExportReport: () -> Unit,
    onCoinSelected: (CryptoCoin) -> Unit,
    onOpenInvestigate: () -> Unit,
    onOpenMiningMonitor: () -> Unit,
    onOpenHistory: () -> Unit,
    onInvestigationClicked: (WalletInvestigation) -> Unit
) {
    val marketMap = (marketPricesState as? UiState.Success)?.data ?: emptyMap()
    val investigations = (investigationsState as? UiState.Success)?.data ?: emptyList()

    val verifiedHoldingsByCoin = investigations.groupBy { CryptoCoin.fromSymbol(it.blockchain) }
        .mapValues { (_, list) -> list.sumOf { it.balanceCoin } }

    val blocksFoundValue = if (miningTelemetry.connectionStatus == PoolConnectionStatus.CONNECTED) {
        "${miningTelemetry.blocksFound} Pool"
    } else if (networkTelemetry.btcTipHeight != null) {
        "#${networkTelemetry.btcTipHeight}"
    } else {
        "0"
    }

    val blocksSubtitle = if (networkTelemetry.btcTipHeight != null) {
        "BTC Tip #${networkTelemetry.btcTipHeight}"
    } else {
        "Pool: ${miningTelemetry.blocksFound} found"
    }

    val miningRateValue = if (miningTelemetry.connectionStatus == PoolConnectionStatus.CONNECTED) {
        FormatUtils.formatHashRate(miningTelemetry.hashRateHs)
    } else {
        "0 H/s"
    }

    val miningSubtitle = when (miningTelemetry.connectionStatus) {
        PoolConnectionStatus.CONNECTED -> miningTelemetry.poolOrHardwareName
        else -> "Pool disconnected"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("dashboard_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Command Overview",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (networkTelemetry.btcHashrateEhPerSec != null) {
                            String.format(
                                "BTC Network: %.1f EH/s • Live Public APIs",
                                networkTelemetry.btcHashrateEhPerSec
                            )
                        } else {
                            "Live Public Blockchain & Pool Telemetry"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onRefresh,
                        enabled = !isRefreshing,
                        modifier = Modifier.testTag("dashboard_refresh_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh", modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Refresh")
                    }
                    Button(
                        onClick = onExportReport,
                        modifier = Modifier.testTag("dashboard_export_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Export Report", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export")
                    }
                }
            }
        }

        if (marketPricesState is UiState.Error) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Market price feed error: ${marketPricesState.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = onRefresh) {
                            Text("Retry")
                        }
                    }
                }
            }
        }

        // Primary KPI Grid (2 columns on phones, 4 columns on wide screens)
        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isWide = maxWidth >= 720.dp
                val kpis = listOf(
                    KpiSpec(
                        title = "Total All Coins",
                        value = "${summary.trackedCoinsCount} Assets",
                        subtitle = "${summary.verifiedCoinsWithBalance} with verified balance",
                        icon = Icons.Default.CurrencyBitcoin,
                        accent = ElectricPurple,
                        tag = "kpi_total_coins"
                    ),
                    KpiSpec(
                        title = "Total Net Worth",
                        value = FormatUtils.formatUsd(summary.totalNetWorthUsd),
                        subtitle = if (summary.walletsCheckedCount > 0) "From ${summary.walletsCheckedCount} audited wallets" else "Scan wallet to verify",
                        icon = Icons.Default.AttachMoney,
                        accent = CyberCyan,
                        tag = "kpi_net_worth"
                    ),
                    KpiSpec(
                        title = "Total Verified Earnings",
                        value = FormatUtils.formatUsd(summary.totalVerifiedEarningsUsd),
                        subtitle = "Verified incoming + rewards",
                        icon = Icons.Default.Verified,
                        accent = EmeraldVerified,
                        tag = "kpi_verified_earnings"
                    ),
                    KpiSpec(
                        title = "Net Losses",
                        value = FormatUtils.formatUsd(summary.netLossesUsd),
                        subtitle = "Spent, fees & 24h dip",
                        icon = Icons.AutoMirrored.Filled.TrendingDown,
                        accent = CrimsonLoss,
                        tag = "kpi_net_losses"
                    ),
                    KpiSpec(
                        title = "Mining Rate",
                        value = miningRateValue,
                        subtitle = miningSubtitle,
                        icon = Icons.Default.Memory,
                        accent = CyberCyan,
                        tag = "kpi_mining_rate"
                    ),
                    KpiSpec(
                        title = "Blocks Found",
                        value = blocksFoundValue,
                        subtitle = blocksSubtitle,
                        icon = Icons.Default.ViewInAr,
                        accent = AmberWarning,
                        tag = "kpi_blocks_found"
                    ),
                    KpiSpec(
                        title = "Online Users",
                        value = onlineUsersCount?.toString() ?: "Unavailable",
                        subtitle = if (onlineUsersCount != null) "Active authenticated sessions" else "Presence offline",
                        icon = Icons.Default.Group,
                        accent = EmeraldVerified,
                        tag = "kpi_online_users"
                    ),
                    KpiSpec(
                        title = "Wallet Checked",
                        value = summary.walletsCheckedCount.toString(),
                        subtitle = "${summary.totalObservedTxs} verified transactions",
                        icon = Icons.Default.AccountBalanceWallet,
                        accent = ElectricPurple,
                        tag = "kpi_wallet_checked"
                    )
                )

                val cols = if (isWide) 4 else 2
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    kpis.chunked(cols).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { kpi ->
                                KpiMetricCard(
                                    title = kpi.title,
                                    value = kpi.value,
                                    subtitle = kpi.subtitle,
                                    icon = kpi.icon,
                                    accentColor = kpi.accent,
                                    testTag = kpi.tag,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick Action Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenInvestigate,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("quick_start_scan_button")
                ) {
                    Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Investigate Wallet")
                }
                OutlinedButton(
                    onClick = onOpenMiningMonitor,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("quick_mining_monitor_button")
                ) {
                    Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Mining Monitor")
                }
            }
        }

        // Cryptocurrency Selection Cards
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Supported Cryptocurrencies",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Tap coin to scan",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val cols = if (maxWidth >= 720.dp) 3 else 2
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CryptoCoin.entries.chunked(cols).forEach { rowCoins ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowCoins.forEach { coin ->
                                CoinSelectionCard(
                                    coin = coin,
                                    marketData = marketMap[coin],
                                    verifiedHoldingCoin = verifiedHoldingsByCoin[coin] ?: 0.0,
                                    onClick = { onCoinSelected(coin) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(cols - rowCoins.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Latest Wallet Activity
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Latest Wallet Activity",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                OutlinedButton(
                    onClick = onOpenHistory,
                    modifier = Modifier.testTag("view_all_history_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("All History")
                }
            }
        }

        when (investigationsState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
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
                val recent = investigationsState.data.take(5)
                if (recent.isEmpty()) {
                    item {
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Radar,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = "No Wallet Activity Yet",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Enter any public BTC, ETH, LTC, USDT, SOL, or BNB address in Investigate to fetch real on-chain balances and transaction hashes.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = onOpenInvestigate,
                                    modifier = Modifier.testTag("empty_state_scan_button")
                                ) {
                                    Text("Start First Investigation")
                                }
                            }
                        }
                    }
                } else {
                    items(recent, key = { it.id }) { item ->
                        ActivityRowCard(
                            investigation = item,
                            onClick = { onInvestigationClicked(item) }
                        )
                    }
                }
            }
        }

        item {
            SecurityGuaranteeBanner(
                text = "All KPIs are calculated strictly from verified public blockchain lookups and authorized pool responses — zero simulated figures."
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ActivityRowCard(
    investigation: WalletInvestigation,
    onClick: () -> Unit
) {
    val coin = CryptoCoin.fromSymbol(investigation.blockchain)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("activity_item_${investigation.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CoinBadgeIcon(coin = coin, size = 40.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = FormatUtils.formatCompactAddress(investigation.address),
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        color = EmeraldVerified.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = investigation.status,
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldVerified,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                val latestHash = investigation.recentTxHashes.firstOrNull()
                Text(
                    text = if (latestHash != null) {
                        "${investigation.txCount} txs • Latest: ${FormatUtils.formatCompactHash(latestHash)}"
                    } else {
                        "${investigation.txCount} txs • ${investigation.networkLabel}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = FormatUtils.formatCoinAmount(investigation.balanceCoin, investigation.blockchain),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = FormatUtils.formatUsd(investigation.usdValue),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

private data class KpiSpec(
    val title: String,
    val value: String,
    val subtitle: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val accent: androidx.compose.ui.graphics.Color,
    val tag: String
)
