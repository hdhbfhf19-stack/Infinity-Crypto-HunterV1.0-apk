package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.model.AppSettings
import com.example.model.AppThemeMode
import com.example.model.CoinMarketData
import com.example.model.CryptoCoin
import com.example.model.MiningPoolConfig
import com.example.model.MiningTelemetry
import com.example.model.NetworkTelemetry
import com.example.model.PoolConnectionStatus
import com.example.model.ScanUiState
import com.example.model.UsdtNetwork
import com.example.model.WalletInvestigation
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.InvestigateScreen
import com.example.ui.screens.MiningMonitorScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WalletHistoryScreen
import com.example.ui.theme.CryptoHunterTheme
import com.example.ui.viewmodel.DashboardSummary
import com.example.ui.viewmodel.UiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `verify app metadata and firestore database resource`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        val dbId = context.getString(R.string.firestore_database_id)
        assertEquals("Infinity Crypto Hunter V1.0", appName)
        assertTrue(dbId.isNotBlank())
    }

    @Test
    fun `auth screen renders Google sign in button`() {
        composeRule.setContent {
            CryptoHunterTheme(themeMode = AppThemeMode.DARK_NAVY) {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("google_sign_in_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsEnabled()
    }

    @Test
    fun `dashboard screen displays all required KPIs, coin cards, and action controls`() {
        var refreshed = false
        var exported = false
        var selectedCoin: CryptoCoin? = null

        val samplePrices = CryptoCoin.entries.associateWith { coin ->
            CoinMarketData(coin = coin, priceUsd = 100.0, change24hPercent = 2.5)
        }
        val sampleInv = listOf(
            WalletInvestigation(
                id = "inv_1",
                userId = "u1",
                address = "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh",
                blockchain = "BTC",
                networkLabel = "Bitcoin Mainnet",
                balanceCoin = 0.5,
                usdValue = 45000.0,
                txCount = 3,
                recentTxHashes = listOf("abc123def4567890abc123def4567890"),
                status = "VERIFIED"
            )
        )

        composeRule.setContent {
            CryptoHunterTheme {
                DashboardScreen(
                    summary = DashboardSummary(
                        trackedCoinsCount = 6,
                        verifiedCoinsWithBalance = 1,
                        totalNetWorthUsd = 45000.0,
                        totalVerifiedEarningsUsd = 50000.0,
                        netLossesUsd = 5000.0,
                        walletsCheckedCount = 1,
                        totalObservedTxs = 3
                    ),
                    marketPricesState = UiState.Success(samplePrices),
                    networkTelemetry = NetworkTelemetry(btcTipHeight = 875000L, btcHashrateEhPerSec = 710.0),
                    miningTelemetry = MiningTelemetry(connectionStatus = PoolConnectionStatus.DISCONNECTED),
                    onlineUsersCount = 2,
                    investigationsState = UiState.Success(sampleInv),
                    isRefreshing = false,
                    onRefresh = { refreshed = true },
                    onExportReport = { exported = true },
                    onCoinSelected = { selectedCoin = it },
                    onOpenInvestigate = {},
                    onOpenMiningMonitor = {},
                    onOpenHistory = {},
                    onInvestigationClicked = {}
                )
            }
        }
        composeRule.waitForIdle()

        listOf(
            "kpi_total_coins",
            "kpi_net_worth",
            "kpi_verified_earnings",
            "kpi_net_losses",
            "kpi_mining_rate",
            "kpi_blocks_found",
            "kpi_online_users",
            "kpi_wallet_checked"
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
        }

        composeRule.onNodeWithTag("dashboard_refresh_button").performClick()
        composeRule.onNodeWithTag("dashboard_export_button").performClick()
        assertTrue(refreshed)
        assertTrue(exported)

        composeRule.onNodeWithTag("dashboard_screen")
            .performScrollToNode(hasTestTag("coin_card_btc"))
        composeRule.onNodeWithTag("coin_card_btc").performClick()
        assertEquals(CryptoCoin.BTC, selectedCoin)
    }

    @Test
    fun `investigate screen toggles start and stop scan buttons accurately`() {
        var scanState by mutableStateOf<ScanUiState>(ScanUiState.Idle)
        var started = false
        var stopped = false

        composeRule.setContent {
            CryptoHunterTheme {
                InvestigateScreen(
                    selectedCoin = CryptoCoin.BTC,
                    selectedUsdtNetwork = UsdtNetwork.ERC20_ETH,
                    addressInput = "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh",
                    scanState = scanState,
                    autoSaveEnabled = true,
                    onSelectCoin = {},
                    onSelectUsdtNetwork = {},
                    onAddressChange = {},
                    onStartScan = {
                        started = true
                        scanState = ScanUiState.Scanning(
                            0.5f,
                            "Querying mempool.space...",
                            CryptoCoin.BTC,
                            "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh"
                        )
                    },
                    onStopScan = {
                        stopped = true
                        scanState = ScanUiState.Cancelled("Scan stopped by user.")
                    },
                    onSaveManually = {},
                    onExportLiveReport = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("start_scan_button").assertIsEnabled()
        composeRule.onNodeWithTag("stop_scan_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("start_scan_button").performClick()
        composeRule.waitForIdle()
        assertTrue(started)

        composeRule.onNodeWithTag("scan_progress_card").assertIsDisplayed()
        composeRule.onNodeWithTag("start_scan_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("stop_scan_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertTrue(stopped)
        composeRule.onNodeWithTag("scan_cancelled_banner").assertIsDisplayed()
    }

    @Test
    fun `mining monitor screen displays telemetry and start stop controls`() {
        var stoppedMonitor = false

        composeRule.setContent {
            CryptoHunterTheme {
                MiningMonitorScreen(
                    telemetry = MiningTelemetry(
                        connectionStatus = PoolConnectionStatus.CONNECTED,
                        hashRateHs = 540_000_000_000.0,
                        acceptedShares = 128,
                        rejectedShares = 2,
                        verifiedRewardsCoin = 0.015,
                        rewardCoinSymbol = "LTC",
                        blocksFound = 1,
                        workersOnline = 2,
                        poolOrHardwareName = "2Miners LTC"
                    ),
                    configsState = UiState.Success(emptyList<MiningPoolConfig>()),
                    activeConfigId = null,
                    defaultPollingSec = 30,
                    savedToken = "",
                    onSaveConfig = { _, _, _, _, _, _, _ -> },
                    onDeleteConfig = {},
                    onStartMonitor = { _, _ -> },
                    onStopMonitor = { stoppedMonitor = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mining_status_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("mining_hashrate_card").assertIsDisplayed()
        composeRule.onNodeWithTag("mining_accepted_card").assertIsDisplayed()
        composeRule.onNodeWithTag("mining_rejected_card").assertIsDisplayed()
        composeRule.onNodeWithTag("mining_rewards_card").assertIsDisplayed()
        composeRule.onNodeWithTag("mining_monitor_screen")
            .performScrollToNode(hasTestTag("stop_mining_button"))
        composeRule.onNodeWithTag("start_mining_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("stop_mining_button").assertIsEnabled().performClick()
        assertTrue(stoppedMonitor)
    }

    @Test
    fun `search screen detects pasted BTC address and triggers scan`() {
        var detectedScanTriggered = false
        composeRule.setContent {
            CryptoHunterTheme(themeMode = AppThemeMode.LIGHT) {
                SearchScreen(
                    marketPricesState = UiState.Success(emptyMap()),
                    investigationsState = UiState.Success(emptyList()),
                    onInvestigateAddress = { _, _ -> detectedScanTriggered = true },
                    onOpenCoin = {},
                    onOpenHistory = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("global_search_input")
            .performTextInput("bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_investigate_detected_button").performClick()
        assertTrue(detectedScanTriggered)
    }

    @Test
    fun `history screen displays empty state cleanly`() {
        composeRule.setContent {
            CryptoHunterTheme {
                WalletHistoryScreen(
                    investigationsState = UiState.Success(emptyList()),
                    onRescan = {},
                    onDelete = {},
                    onUpdateNotes = { _, _ -> },
                    onExportInvestigation = {},
                    onOpenInvestigate = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("No Saved Investigations").assertIsDisplayed()
    }

    @Test
    fun `history screen displays saved investigation and triggers rescan and export actions`() {
        var exportedId: String? = null
        var rescanId: String? = null
        val item = WalletInvestigation(
            id = "inv_btc_saved",
            userId = "u1",
            address = "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa",
            blockchain = "BTC",
            networkLabel = "Bitcoin Mainnet",
            balanceCoin = 50.0,
            usdValue = 4500000.0,
            txCount = 100L,
            recentTxHashes = listOf("4a5e1e4baab89f3a32518a88c31bc87f618f76673e2cc77ab2127b7afdeda33b"),
            status = "VERIFIED"
        )
        composeRule.setContent {
            CryptoHunterTheme {
                WalletHistoryScreen(
                    investigationsState = UiState.Success(listOf(item)),
                    onRescan = { rescanId = it.id },
                    onDelete = {},
                    onUpdateNotes = { _, _ -> },
                    onExportInvestigation = { exportedId = it.id },
                    onOpenInvestigate = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_item_inv_btc_saved").assertIsDisplayed()
        composeRule.onNodeWithText("Bitcoin Mainnet • 100 txs").assertIsDisplayed()
        composeRule.onNodeWithText("Re-Scan").performClick()
        assertEquals("inv_btc_saved", rescanId)
        composeRule.onNodeWithText("Export").performClick()
        assertEquals("inv_btc_saved", exportedId)
    }

    @Test
    fun `settings screen toggles theme and triggers sign out`() {
        var themeChanged = false
        var signedOut = false

        composeRule.setContent {
            CryptoHunterTheme {
                SettingsScreen(
                    settings = AppSettings(),
                    userEmail = "hunter@example.com",
                    onSetThemeMode = { themeChanged = true },
                    onSetAutoSave = {},
                    onSetDefaultPollingSec = {},
                    onSetDefaultUsdtNetwork = {},
                    onExportPortfolioReport = {},
                    onSignOut = { signedOut = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_chip_light").performClick()
        composeRule.onNodeWithTag("settings_screen")
            .performScrollToNode(hasTestTag("sign_out_button"))
        composeRule.onNodeWithTag("sign_out_button").performClick()
        assertTrue(themeChanged)
        assertTrue(signedOut)
    }
}
