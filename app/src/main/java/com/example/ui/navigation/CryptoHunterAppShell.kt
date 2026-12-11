package com.example.ui.navigation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.repository.ReportExporter
import com.example.data.repository.signOutFromApp
import com.example.model.CryptoCoin
import com.example.model.PoolConnectionStatus
import com.example.ui.components.ReportPreviewDialog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.InvestigateScreen
import com.example.ui.screens.MiningMonitorScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WalletHistoryScreen
import com.example.ui.theme.CryptoHunterTheme
import com.example.ui.theme.EmeraldVerified
import com.example.ui.viewmodel.CryptoHunterViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.launch

enum class AppDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val showInBottomBar: Boolean
) {
    DASHBOARD("dashboard", "Dashboard", Icons.Default.Dashboard, true),
    INVESTIGATE("investigate", "Investigate", Icons.Default.Radar, true),
    MINING("mining", "Mining", Icons.Default.Memory, true),
    HISTORY("history", "History", Icons.Default.History, true),
    SEARCH("search", "Search", Icons.Default.Search, false),
    SETTINGS("settings", "Settings", Icons.Default.Settings, true)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CryptoHunterAppShell(
    viewModel: CryptoHunterViewModel,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val marketPricesState by viewModel.marketPrices.collectAsStateWithLifecycle()
    val networkTelemetry by viewModel.networkTelemetry.collectAsStateWithLifecycle()
    val investigationsState by viewModel.investigationsState.collectAsStateWithLifecycle()
    val miningConfigsState by viewModel.miningConfigsState.collectAsStateWithLifecycle()
    val miningTelemetry by viewModel.miningTelemetry.collectAsStateWithLifecycle()
    val activeMiningConfigId by viewModel.activeMiningConfigId.collectAsStateWithLifecycle()
    val localMiningToken by viewModel.localMiningToken.collectAsStateWithLifecycle()
    val onlineUsersCount by viewModel.onlineUsersCount.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val selectedCoin by viewModel.selectedCoin.collectAsStateWithLifecycle()
    val selectedUsdtNetwork by viewModel.selectedUsdtNetwork.collectAsStateWithLifecycle()
    val scanAddressInput by viewModel.scanAddressInput.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.statusBannerMessage.collectAsStateWithLifecycle()

    val investigations = (investigationsState as? UiState.Success)?.data ?: emptyList()
    val marketMap = (marketPricesState as? UiState.Success)?.data ?: emptyMap()
    val summary = remember(investigations, marketMap, miningTelemetry) {
        viewModel.computeDashboardSummary(investigations, marketMap, miningTelemetry)
    }

    var reportDialogTitle by remember { mutableStateOf<String?>(null) }
    var reportDialogBody by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AppDestination.DASHBOARD.route

    fun navigateTo(dest: AppDestination) {
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openPortfolioExport() {
        reportDialogTitle = "Portfolio Audit Report"
        reportDialogBody = ReportExporter.buildPortfolioSummaryReport(investigations, miningTelemetry)
    }

    CryptoHunterTheme(themeMode = settings.themeMode) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 700.dp
            val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

            val mainScaffold: @Composable (Boolean) -> Unit = { showMenuIcon ->
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (!isWideScreen) {
                                        Image(
                                            painter = painterResource(id = R.drawable.img_launcher_logo_1796846040993),
                                            contentDescription = "Infinity Crypto Hunter",
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                        )
                                    }
                                    Text(
                                        text = "Infinity Crypto Hunter",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            navigationIcon = {
                                if (showMenuIcon) {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        modifier = Modifier.testTag("nav_drawer_menu_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Menu,
                                            contentDescription = "Open navigation panel"
                                        )
                                    }
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { navigateTo(AppDestination.SEARCH) },
                                    modifier = Modifier.testTag("topbar_search_button")
                                ) {
                                    Icon(Icons.Default.Search, contentDescription = "Search")
                                }
                                IconButton(
                                    onClick = { viewModel.refreshDashboard() },
                                    modifier = Modifier.testTag("topbar_refresh_button")
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                                }
                                IconButton(
                                    onClick = { openPortfolioExport() },
                                    modifier = Modifier.testTag("topbar_export_button")
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = "Export Report")
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            )
                        )
                    },
                    bottomBar = {
                        if (!isWideScreen) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.navigationBarsPadding()
                            ) {
                                AppDestination.entries.filter { it.showInBottomBar }.forEach { dest ->
                                    NavigationBarItem(
                                        selected = currentRoute == dest.route,
                                        onClick = { navigateTo(dest) },
                                        icon = {
                                            Icon(
                                                imageVector = dest.icon,
                                                contentDescription = dest.label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = dest.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.testTag("bottom_nav_${dest.route}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = AppDestination.DASHBOARD.route
                        ) {
                            composable(AppDestination.DASHBOARD.route) {
                                DashboardScreen(
                                    summary = summary,
                                    marketPricesState = marketPricesState,
                                    networkTelemetry = networkTelemetry,
                                    miningTelemetry = miningTelemetry,
                                    onlineUsersCount = onlineUsersCount,
                                    investigationsState = investigationsState,
                                    isRefreshing = isRefreshing,
                                    onRefresh = { viewModel.refreshDashboard() },
                                    onExportReport = { openPortfolioExport() },
                                    onCoinSelected = { coin ->
                                        viewModel.selectCoinForInvestigation(coin)
                                        navigateTo(AppDestination.INVESTIGATE)
                                    },
                                    onOpenInvestigate = { navigateTo(AppDestination.INVESTIGATE) },
                                    onOpenMiningMonitor = { navigateTo(AppDestination.MINING) },
                                    onOpenHistory = { navigateTo(AppDestination.HISTORY) },
                                    onInvestigationClicked = { inv ->
                                        reportDialogTitle = "${inv.blockchain} Investigation Report"
                                        reportDialogBody = ReportExporter.buildInvestigationReport(inv)
                                    }
                                )
                            }
                            composable(AppDestination.INVESTIGATE.route) {
                                InvestigateScreen(
                                    selectedCoin = selectedCoin,
                                    selectedUsdtNetwork = selectedUsdtNetwork,
                                    addressInput = scanAddressInput,
                                    scanState = scanState,
                                    autoSaveEnabled = settings.autoSaveInvestigations,
                                    onSelectCoin = { viewModel.selectCoinForInvestigation(it) },
                                    onSelectUsdtNetwork = { viewModel.selectUsdtNetwork(it) },
                                    onAddressChange = { viewModel.updateScanAddressInput(it) },
                                    onStartScan = { viewModel.startScan() },
                                    onStopScan = { viewModel.stopScan() },
                                    onSaveManually = { viewModel.saveScanManually(it) },
                                    onExportLiveReport = { res ->
                                        reportDialogTitle = "${res.coin.symbol} Live Scan Report"
                                        reportDialogBody = ReportExporter.buildLiveScanReport(res)
                                    }
                                )
                            }
                            composable(AppDestination.MINING.route) {
                                MiningMonitorScreen(
                                    telemetry = miningTelemetry,
                                    configsState = miningConfigsState,
                                    activeConfigId = activeMiningConfigId,
                                    defaultPollingSec = settings.defaultPollingIntervalSec,
                                    savedToken = localMiningToken,
                                    onSaveConfig = { provider, label, url, worker, coin, interval, token ->
                                        viewModel.saveMiningConfig(
                                            provider, label, url, worker, coin, interval, token
                                        )
                                    },
                                    onDeleteConfig = { viewModel.deleteMiningConfig(it) },
                                    onStartMonitor = { cfg, token -> viewModel.startMiningMonitor(cfg, token) },
                                    onStopMonitor = { viewModel.stopMiningMonitor() }
                                )
                            }
                            composable(AppDestination.HISTORY.route) {
                                WalletHistoryScreen(
                                    investigationsState = investigationsState,
                                    onRescan = { inv ->
                                        val coin = CryptoCoin.fromSymbol(inv.blockchain)
                                        viewModel.prepareInvestigation(coin, inv.address)
                                        navigateTo(AppDestination.INVESTIGATE)
                                        viewModel.startScan(inv.address, coin)
                                    },
                                    onDelete = { viewModel.deleteInvestigation(it) },
                                    onUpdateNotes = { id, notes -> viewModel.updateInvestigationNotes(id, notes) },
                                    onExportInvestigation = { inv ->
                                        reportDialogTitle = "${inv.blockchain} Investigation Report"
                                        reportDialogBody = ReportExporter.buildInvestigationReport(inv)
                                    },
                                    onOpenInvestigate = { navigateTo(AppDestination.INVESTIGATE) }
                                )
                            }
                            composable(AppDestination.SEARCH.route) {
                                SearchScreen(
                                    marketPricesState = marketPricesState,
                                    investigationsState = investigationsState,
                                    onInvestigateAddress = { coin, addr ->
                                        viewModel.prepareInvestigation(coin, addr)
                                        navigateTo(AppDestination.INVESTIGATE)
                                        viewModel.startScan(addr, coin)
                                    },
                                    onOpenCoin = { coin ->
                                        viewModel.selectCoinForInvestigation(coin)
                                        navigateTo(AppDestination.INVESTIGATE)
                                    },
                                    onOpenHistory = { navigateTo(AppDestination.HISTORY) }
                                )
                            }
                            composable(AppDestination.SETTINGS.route) {
                                SettingsScreen(
                                    settings = settings,
                                    userEmail = userEmail,
                                    onSetThemeMode = { viewModel.setThemeMode(it) },
                                    onSetAutoSave = { viewModel.setAutoSaveInvestigations(it) },
                                    onSetDefaultPollingSec = { viewModel.setDefaultPollingIntervalSec(it) },
                                    onSetDefaultUsdtNetwork = { viewModel.setDefaultUsdtNetwork(it) },
                                    onExportPortfolioReport = { openPortfolioExport() },
                                    onSignOut = {
                                        signOutFromApp(
                                            credentialManager = credentialManager,
                                            scope = scope,
                                            onBeforeSignOut = { viewModel.prepareForSignOut() }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (isWideScreen) {
                Row(modifier = Modifier.fillMaxSize()) {
                    LeftNavigationPanel(
                        currentRoute = currentRoute,
                        miningConnected = miningTelemetry.connectionStatus == PoolConnectionStatus.CONNECTED,
                        onSelectDestination = { navigateTo(it) },
                        modifier = Modifier
                            .width(236.dp)
                            .fillMaxHeight()
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        mainScaffold(false)
                    }
                }
            } else {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet(
                            drawerContainerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.width(276.dp)
                        ) {
                            LeftNavigationPanel(
                                currentRoute = currentRoute,
                                miningConnected = miningTelemetry.connectionStatus == PoolConnectionStatus.CONNECTED,
                                onSelectDestination = { dest ->
                                    scope.launch { drawerState.close() }
                                    navigateTo(dest)
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                ) {
                    mainScaffold(true)
                }
            }
        }

        if (reportDialogTitle != null && reportDialogBody != null) {
            ReportPreviewDialog(
                title = reportDialogTitle!!,
                reportText = reportDialogBody!!,
                onDismiss = {
                    reportDialogTitle = null
                    reportDialogBody = null
                },
                onShare = {
                    val exportedFile = ReportExporter.shareTextReport(context, reportDialogTitle!!, reportDialogBody!!)
                    scope.launch {
                        snackbarHostState.showSnackbar("Report exported: ${exportedFile.name}")
                    }
                }
            )
        }
    }
}

@Composable
private fun LeftNavigationPanel(
    currentRoute: String,
    miningConnected: Boolean,
    onSelectDestination: (AppDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(14.dp)
            .testTag("left_navigation_panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_launcher_logo_1796846040993),
                contentDescription = "Infinity Crypto Hunter emblem",
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
            )
            Column {
                Text(
                    text = "Infinity Crypto",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Hunter V1.0",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

        AppDestination.entries.forEach { dest ->
            NavigationDrawerItem(
                selected = currentRoute == dest.route,
                onClick = { onSelectDestination(dest) },
                icon = { Icon(dest.icon, contentDescription = dest.label) },
                label = { Text(dest.label) },
                colors = NavigationDrawerItemDefaults.colors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.testTag("left_nav_${dest.route}")
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(
                            if (miningConnected) EmeraldVerified
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                )
                Column {
                    Text(
                        text = if (miningConnected) "Pool Telemetry Active" else "Pool Telemetry Idle",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        text = "Read-Only Audit Mode",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}
