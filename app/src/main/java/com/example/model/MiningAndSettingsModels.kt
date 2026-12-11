package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PoolProvider(
    val displayName: String,
    val description: String,
    val defaultUrlTemplate: String,
    val requiresAuthToken: Boolean = false
) {
    TWOMINERS(
        displayName = "2Miners Pool API",
        description = "Public read-only pool stats by miner payout address (etc, rvn, ethw, kas, etc.)",
        defaultUrlTemplate = "https://etc.2miners.com/api/accounts/{address}",
        requiresAuthToken = false
    ),
    BRAIINS(
        displayName = "Braiins Pool (Slush)",
        description = "Authorized account profile API using your Braiins read-only API token",
        defaultUrlTemplate = "https://pool.braiins.com/accounts/profile/json/btc/",
        requiresAuthToken = true
    ),
    BITAXE_LOCAL(
        displayName = "Bitaxe / AxeOS Hardware",
        description = "Local network ASIC miner telemetry endpoint (/api/system/info)",
        defaultUrlTemplate = "http://192.168.1.100/api/system/info",
        requiresAuthToken = false
    ),
    CUSTOM_JSON(
        displayName = "Custom Pool / Miner JSON",
        description = "Any authorized HTTP(S) mining pool or hardware telemetry endpoint",
        defaultUrlTemplate = "https://",
        requiresAuthToken = false
    );

    companion object {
        fun fromName(raw: String): PoolProvider =
            entries.firstOrNull { it.name == raw } ?: TWOMINERS
    }
}

@Keep
@IgnoreExtraProperties
data class MiningPoolConfig(
    @DocumentId val id: String = "",
    val userId: String = "",
    val poolProvider: String = PoolProvider.TWOMINERS.name,
    val label: String = "",
    val endpointUrl: String = "",
    val workerOrAddress: String = "",
    val coinSymbol: String = CryptoCoin.BTC.symbol,
    val pollingIntervalSec: Long = 30L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class PoolConnectionStatus(val label: String) {
    DISCONNECTED("Disconnected"),
    CONNECTING("Connecting..."),
    CONNECTED("Connected"),
    ERROR("Connection Error"),
    STOPPED("Stopped")
}

data class MiningTelemetry(
    val connectionStatus: PoolConnectionStatus = PoolConnectionStatus.DISCONNECTED,
    val hashRateHs: Double = 0.0,
    val acceptedShares: Long = 0L,
    val rejectedShares: Long = 0L,
    val staleShares: Long = 0L,
    val verifiedRewardsCoin: Double = 0.0,
    val rewardCoinSymbol: String = "BTC",
    val blocksFound: Long = 0L,
    val workersOnline: Int = 0,
    val poolOrHardwareName: String = "Not configured",
    val lastUpdatedMs: Long? = null,
    val errorMessage: String? = null
)

enum class AppThemeMode(val label: String) {
    DARK_NAVY("Dark Navy"),
    LIGHT("Light"),
    SYSTEM("System Default");

    companion object {
        fun fromName(raw: String): AppThemeMode =
            entries.firstOrNull { it.name == raw } ?: DARK_NAVY
    }
}

data class AppSettings(
    val themeMode: AppThemeMode = AppThemeMode.DARK_NAVY,
    val autoSaveInvestigations: Boolean = true,
    val defaultPollingIntervalSec: Int = 30,
    val defaultUsdtNetwork: UsdtNetwork = UsdtNetwork.ERC20_ETH
)
