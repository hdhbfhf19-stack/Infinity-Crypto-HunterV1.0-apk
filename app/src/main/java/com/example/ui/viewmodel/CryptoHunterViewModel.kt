package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.network.BlockchainInvestigatorService
import com.example.data.network.CoinMarketDataAccessor
import com.example.data.network.MarketDataService
import com.example.data.network.MiningPoolService
import com.example.data.repository.CryptoFirestoreRepository
import com.example.data.repository.SettingsRepository
import com.example.model.AppSettings
import com.example.model.AppThemeMode
import com.example.model.CoinMarketData
import com.example.model.CryptoCoin
import com.example.model.LiveScanResult
import com.example.model.MiningPoolConfig
import com.example.model.MiningTelemetry
import com.example.model.NetworkTelemetry
import com.example.model.PoolConnectionStatus
import com.example.model.PoolProvider
import com.example.model.ScanUiState
import com.example.model.UsdtNetwork
import com.example.model.WalletInvestigation
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class DashboardSummary(
    val trackedCoinsCount: Int = CryptoCoin.entries.size,
    val verifiedCoinsWithBalance: Int = 0,
    val totalNetWorthUsd: Double = 0.0,
    val totalVerifiedEarningsUsd: Double = 0.0,
    val netLossesUsd: Double = 0.0,
    val walletsCheckedCount: Int = 0,
    val totalObservedTxs: Long = 0L
)

class CryptoHunterViewModel(
    private val firestoreRepository: CryptoFirestoreRepository,
    private val settingsRepository: SettingsRepository,
    private val currentUserId: String,
    private val marketDataService: MarketDataService = MarketDataService(),
    private val investigatorService: BlockchainInvestigatorService = BlockchainInvestigatorService(),
    private val miningPoolService: MiningPoolService = MiningPoolService()
) : ViewModel() {

    private var scanJob: Job? = null
    private var miningJob: Job? = null

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = AppSettings()
        )

    val localMiningToken: StateFlow<String> = settingsRepository.localMiningTokenFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ""
        )

    val investigationsState: StateFlow<UiState<List<WalletInvestigation>>> =
        firestoreRepository.observeInvestigations(currentUserId)
            .map<List<WalletInvestigation>, UiState<List<WalletInvestigation>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing investigations", rootError)
                emit(UiState.Error(rootError.message ?: "Unable to load saved investigations"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val miningConfigsState: StateFlow<UiState<List<MiningPoolConfig>>> =
        firestoreRepository.observeMiningConfigs(currentUserId)
            .map<List<MiningPoolConfig>, UiState<List<MiningPoolConfig>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing mining configs", rootError)
                emit(UiState.Error(rootError.message ?: "Unable to load mining pool configs"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val onlineUsersCount: StateFlow<Int?> =
        firestoreRepository.observeOnlineUserCount()
            .map<Int, Int?> { it }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(null)
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = null
            )

    private val _marketPrices = MutableStateFlow<UiState<Map<CryptoCoin, CoinMarketData>>>(UiState.Loading)
    val marketPrices: StateFlow<UiState<Map<CryptoCoin, CoinMarketData>>> = _marketPrices.asStateFlow()

    private val _networkTelemetry = MutableStateFlow(NetworkTelemetry())
    val networkTelemetry: StateFlow<NetworkTelemetry> = _networkTelemetry.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _scanState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val scanState: StateFlow<ScanUiState> = _scanState.asStateFlow()

    private val _selectedCoin = MutableStateFlow(CryptoCoin.BTC)
    val selectedCoin: StateFlow<CryptoCoin> = _selectedCoin.asStateFlow()

    private val _selectedUsdtNetwork = MutableStateFlow(UsdtNetwork.ERC20_ETH)
    val selectedUsdtNetwork: StateFlow<UsdtNetwork> = _selectedUsdtNetwork.asStateFlow()

    private val _scanAddressInput = MutableStateFlow("")
    val scanAddressInput: StateFlow<String> = _scanAddressInput.asStateFlow()

    private val _miningTelemetry = MutableStateFlow(MiningTelemetry())
    val miningTelemetry: StateFlow<MiningTelemetry> = _miningTelemetry.asStateFlow()

    private val _activeMiningConfigId = MutableStateFlow<String?>(null)
    val activeMiningConfigId: StateFlow<String?> = _activeMiningConfigId.asStateFlow()

    private val _statusBannerMessage = MutableStateFlow<String?>(null)
    val statusBannerMessage: StateFlow<String?> = _statusBannerMessage.asStateFlow()

    init {
        refreshDashboard()
        startPresenceHeartbeat()
    }

    private fun startPresenceHeartbeat() {
        viewModelScope.launch {
            while (isActive) {
                firestoreRepository.updatePresence(currentUserId, active = true)
                delay(180_000L)
            }
        }
    }

    fun refreshDashboard() {
        viewModelScope.launch {
            _isRefreshing.value = true
            val pricesResult = marketDataService.fetchAllMarketPrices()
            _marketPrices.value = pricesResult.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.message ?: "Market price feed unavailable") }
            )
            _networkTelemetry.value = marketDataService.fetchNetworkTelemetry()
            firestoreRepository.updatePresence(currentUserId, active = true)
            _isRefreshing.value = false
        }
    }

    fun selectCoinForInvestigation(coin: CryptoCoin) {
        _selectedCoin.value = coin
    }

    fun selectUsdtNetwork(network: UsdtNetwork) {
        _selectedUsdtNetwork.value = network
    }

    fun updateScanAddressInput(address: String) {
        _scanAddressInput.value = address
    }

    fun prepareInvestigation(coin: CryptoCoin, address: String = "") {
        _selectedCoin.value = coin
        if (address.isNotBlank()) {
            _scanAddressInput.value = address
        }
    }

    fun startScan(
        address: String = _scanAddressInput.value,
        coin: CryptoCoin = _selectedCoin.value,
        usdtNetwork: UsdtNetwork = _selectedUsdtNetwork.value
    ) {
        scanJob?.cancel()
        _scanAddressInput.value = address
        _selectedCoin.value = coin
        _selectedUsdtNetwork.value = usdtNetwork

        scanJob = viewModelScope.launch {
            try {
                _scanState.value = ScanUiState.Scanning(
                    progress = 0.05f,
                    stageMessage = "Initializing ${coin.symbol} investigation...",
                    coin = coin,
                    address = address.trim()
                )
                val priceSuccess = (_marketPrices.value as? UiState.Success)?.data ?: emptyMap()
                val priceMap = priceSuccess.mapValues { CoinMarketDataAccessor(it.value.priceUsd) }

                val result = investigatorService.investigateWallet(
                    rawAddress = address,
                    coin = coin,
                    usdtNetwork = usdtNetwork,
                    marketPrices = priceMap
                ) { progress, stage ->
                    _scanState.value = ScanUiState.Scanning(
                        progress = progress,
                        stageMessage = stage,
                        coin = coin,
                        address = address.trim()
                    )
                }

                _scanState.value = ScanUiState.Completed(result)
                if (settings.value.autoSaveInvestigations) {
                    val saveResult = firestoreRepository.saveInvestigation(result)
                    if (saveResult.isFailure) {
                        _statusBannerMessage.value =
                            "Scan completed, but cloud save failed: ${saveResult.exceptionOrNull()?.message}"
                    }
                }
            } catch (e: CancellationException) {
                _scanState.value = ScanUiState.Cancelled("Scan stopped by user.")
                throw e
            } catch (e: Exception) {
                _scanState.value = ScanUiState.Error(
                    e.message ?: "Unable to verify wallet on ${coin.defaultNetwork}."
                )
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        _scanState.value = ScanUiState.Cancelled("Scan cancelled. No partial fake data saved.")
    }

    fun saveScanManually(result: LiveScanResult) {
        viewModelScope.launch {
            val res = firestoreRepository.saveInvestigation(result)
            _statusBannerMessage.value = res.fold(
                onSuccess = { "Investigation saved to history." },
                onFailure = { "Could not save investigation: ${it.message}" }
            )
        }
    }

    fun updateInvestigationNotes(investigationId: String, notes: String) {
        viewModelScope.launch {
            val res = firestoreRepository.updateInvestigationNotes(currentUserId, investigationId, notes)
            if (res.isFailure) {
                _statusBannerMessage.value = "Failed to update notes: ${res.exceptionOrNull()?.message}"
            } else {
                _statusBannerMessage.value = "Investigation notes updated."
            }
        }
    }

    fun deleteInvestigation(investigationId: String) {
        viewModelScope.launch {
            val res = firestoreRepository.deleteInvestigation(currentUserId, investigationId)
            _statusBannerMessage.value = res.fold(
                onSuccess = { "Investigation removed from history." },
                onFailure = { "Failed to delete: ${it.message}" }
            )
        }
    }

    fun saveMiningConfig(
        provider: PoolProvider,
        label: String,
        endpointUrl: String,
        workerOrAddress: String,
        coin: CryptoCoin,
        pollingIntervalSec: Int,
        optionalAuthToken: String,
        existingId: String = ""
    ) {
        viewModelScope.launch {
            settingsRepository.setLocalMiningToken(optionalAuthToken)
            val cfg = MiningPoolConfig(
                id = existingId,
                userId = currentUserId,
                poolProvider = provider.name,
                label = label,
                endpointUrl = endpointUrl,
                workerOrAddress = workerOrAddress,
                coinSymbol = coin.symbol,
                pollingIntervalSec = pollingIntervalSec.toLong().coerceIn(5L, 3600L)
            )
            val res = firestoreRepository.saveMiningConfig(cfg)
            _statusBannerMessage.value = res.fold(
                onSuccess = { "Mining configuration saved." },
                onFailure = { "Could not save mining configuration: ${it.message}" }
            )
        }
    }

    fun deleteMiningConfig(configId: String) {
        if (_activeMiningConfigId.value == configId) {
            stopMiningMonitor()
        }
        viewModelScope.launch {
            val res = firestoreRepository.deleteMiningConfig(currentUserId, configId)
            _statusBannerMessage.value = res.fold(
                onSuccess = { "Mining profile removed." },
                onFailure = { "Failed to delete mining profile: ${it.message}" }
            )
        }
    }

    fun startMiningMonitor(config: MiningPoolConfig, optionalToken: String) {
        miningJob?.cancel()
        _activeMiningConfigId.value = config.id.ifBlank { "transient" }
        miningJob = viewModelScope.launch {
            _miningTelemetry.value = _miningTelemetry.value.copy(
                connectionStatus = PoolConnectionStatus.CONNECTING,
                poolOrHardwareName = config.label.ifBlank { config.poolProvider },
                errorMessage = null
            )
            while (isActive) {
                val result = runCatching {
                    miningPoolService.fetchPoolTelemetry(config, optionalToken.ifBlank { null })
                }
                result.onSuccess { telemetry ->
                    _miningTelemetry.value = telemetry
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    _miningTelemetry.value = _miningTelemetry.value.copy(
                        connectionStatus = PoolConnectionStatus.ERROR,
                        poolOrHardwareName = config.label.ifBlank { config.poolProvider },
                        errorMessage = err.message ?: "Pool API unreachable",
                        lastUpdatedMs = System.currentTimeMillis()
                    )
                }
                delay(config.pollingIntervalSec.coerceIn(5L, 3600L) * 1000L)
            }
        }
    }

    fun stopMiningMonitor() {
        miningJob?.cancel()
        miningJob = null
        _activeMiningConfigId.value = null
        _miningTelemetry.value = _miningTelemetry.value.copy(
            connectionStatus = PoolConnectionStatus.STOPPED,
            hashRateHs = 0.0
        )
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setAutoSaveInvestigations(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoSaveInvestigations(enabled) }
    }

    fun setDefaultPollingIntervalSec(seconds: Int) {
        viewModelScope.launch { settingsRepository.setDefaultPollingIntervalSec(seconds) }
    }

    fun setDefaultUsdtNetwork(network: UsdtNetwork) {
        viewModelScope.launch { settingsRepository.setDefaultUsdtNetwork(network) }
    }

    fun clearStatusBanner() {
        _statusBannerMessage.value = null
    }

    fun computeDashboardSummary(
        investigations: List<WalletInvestigation>,
        prices: Map<CryptoCoin, CoinMarketData>,
        mining: MiningTelemetry
    ): DashboardSummary {
        var netWorth = 0.0
        var verifiedEarnings = 0.0
        var netLosses = 0.0
        var totalTxs = 0L
        val nonZeroCoins = mutableSetOf<CryptoCoin>()

        for (inv in investigations) {
            val coin = CryptoCoin.fromSymbol(inv.blockchain)
            val market = prices[coin]
            val unitPrice = market?.priceUsd ?: 0.0
            val holdingUsd = if (unitPrice > 0.0) inv.balanceCoin * unitPrice else inv.usdValue
            netWorth += holdingUsd
            if (inv.balanceCoin > 0.0) nonZeroCoins.add(coin)

            val receivedUsd = if (unitPrice > 0.0) inv.receivedTotalCoin * unitPrice else 0.0
            verifiedEarnings += receivedUsd

            val spentAndFeesUsd = if (unitPrice > 0.0) {
                (inv.spentTotalCoin + inv.feesPaidCoin) * unitPrice
            } else 0.0
            val marketDrawdownUsd = if (market != null && market.change24hPercent < 0.0) {
                holdingUsd * (-market.change24hPercent / 100.0)
            } else 0.0
            netLosses += spentAndFeesUsd + marketDrawdownUsd
            totalTxs += inv.txCount
        }

        val rewardCoin = CryptoCoin.entries.firstOrNull {
            it.symbol.equals(mining.rewardCoinSymbol, ignoreCase = true)
        }
        val rewardUsd = if (rewardCoin != null) {
            mining.verifiedRewardsCoin * (prices[rewardCoin]?.priceUsd ?: 0.0)
        } else {
            0.0
        }
        netWorth += rewardUsd
        verifiedEarnings += rewardUsd

        return DashboardSummary(
            trackedCoinsCount = CryptoCoin.entries.size,
            verifiedCoinsWithBalance = nonZeroCoins.size,
            totalNetWorthUsd = netWorth,
            totalVerifiedEarningsUsd = verifiedEarnings,
            netLossesUsd = netLosses,
            walletsCheckedCount = investigations.size,
            totalObservedTxs = totalTxs
        )
    }

    suspend fun prepareForSignOut() {
        withContext(NonCancellable) {
            scanJob?.cancel()
            miningJob?.cancel()
            firestoreRepository.updatePresence(currentUserId, active = false)
        }
    }

    override fun onCleared() {
        super.onCleared()
        scanJob?.cancel()
        miningJob?.cancel()
    }

    private companion object {
        const val TAG = "CryptoHunterVM"
    }
}
