package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CryptoCoin(
    val symbol: String,
    val displayName: String,
    val defaultNetwork: String,
    val coingeckoId: String,
    val binanceSymbol: String,
    val addressHint: String,
) {
    BTC(
        symbol = "BTC",
        displayName = "Bitcoin",
        defaultNetwork = "Bitcoin Mainnet",
        coingeckoId = "bitcoin",
        binanceSymbol = "BTCUSDT",
        addressHint = "e.g. bc1q... or 1... or 3..."
    ),
    ETH(
        symbol = "ETH",
        displayName = "Ethereum",
        defaultNetwork = "Ethereum Mainnet",
        coingeckoId = "ethereum",
        binanceSymbol = "ETHUSDT",
        addressHint = "e.g. 0x742d35Cc..."
    ),
    LTC(
        symbol = "LTC",
        displayName = "Litecoin",
        defaultNetwork = "Litecoin Mainnet",
        coingeckoId = "litecoin",
        binanceSymbol = "LTCUSDT",
        addressHint = "e.g. ltc1q... or L... or M..."
    ),
    USDT(
        symbol = "USDT",
        displayName = "Tether",
        defaultNetwork = "ERC-20 / BEP-20 / SPL",
        coingeckoId = "tether",
        binanceSymbol = "",
        addressHint = "0x... (ERC-20/BEP-20) or Solana Base58"
    ),
    SOL(
        symbol = "SOL",
        displayName = "Solana",
        defaultNetwork = "Solana Mainnet-Beta",
        coingeckoId = "solana",
        binanceSymbol = "SOLUSDT",
        addressHint = "e.g. Base58 32-44 chars"
    ),
    BNB(
        symbol = "BNB",
        displayName = "BNB Smart Chain",
        defaultNetwork = "BNB Smart Chain (BEP-20)",
        coingeckoId = "binancecoin",
        binanceSymbol = "BNBUSDT",
        addressHint = "e.g. 0x..."
    );

    companion object {
        fun fromSymbol(raw: String): CryptoCoin =
            entries.firstOrNull { it.symbol.equals(raw, ignoreCase = true) } ?: BTC
    }
}

enum class UsdtNetwork(val label: String) {
    ERC20_ETH("ERC-20 (Ethereum)"),
    BEP20_BSC("BEP-20 (BNB Smart Chain)"),
    SPL_SOL("SPL (Solana)");

    companion object {
        fun fromName(raw: String): UsdtNetwork =
            entries.firstOrNull { it.name == raw } ?: ERC20_ETH
    }
}

data class CoinMarketData(
    val coin: CryptoCoin,
    val priceUsd: Double,
    val change24hPercent: Double,
    val volume24hUsd: Double = 0.0,
    val source: String = "CoinGecko"
)

data class NetworkTelemetry(
    val btcTipHeight: Long? = null,
    val btcHashrateEhPerSec: Double? = null,
    val ethBlockNumber: Long? = null,
    val solSlotHeight: Long? = null,
    val lastRefreshedMs: Long = 0L
)

enum class ScanStatus {
    VERIFIED,
    PARTIAL,
    ERROR;

    companion object {
        fun fromName(raw: String): ScanStatus =
            entries.firstOrNull { it.name == raw } ?: VERIFIED
    }
}

data class TransactionRecord(
    val txHash: String,
    val blockHeight: Long? = null,
    val timestampEpochSec: Long? = null,
    val amountCoin: Double? = null,
    val feeCoin: Double? = null,
    val direction: String = "Observed",
    val confirmed: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class WalletInvestigation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val address: String = "",
    val blockchain: String = CryptoCoin.BTC.symbol,
    val networkLabel: String = CryptoCoin.BTC.defaultNetwork,
    val balanceCoin: Double = 0.0,
    val usdValue: Double = 0.0,
    val receivedTotalCoin: Double = 0.0,
    val spentTotalCoin: Double = 0.0,
    val feesPaidCoin: Double = 0.0,
    val txCount: Long = 0L,
    val recentTxHashes: List<String> = emptyList(),
    val status: String = ScanStatus.VERIFIED.name,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class LiveScanResult(
    val address: String,
    val coin: CryptoCoin,
    val networkLabel: String,
    val balanceCoin: Double,
    val usdValue: Double,
    val receivedTotalCoin: Double,
    val spentTotalCoin: Double,
    val feesPaidCoin: Double,
    val txCount: Long,
    val transactions: List<TransactionRecord>,
    val status: ScanStatus,
    val apiSource: String,
    val notes: String? = null,
    val scannedAtEpochMs: Long = System.currentTimeMillis()
)

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data class Scanning(
        val progress: Float,
        val stageMessage: String,
        val coin: CryptoCoin,
        val address: String
    ) : ScanUiState

    data class Completed(val result: LiveScanResult) : ScanUiState
    data class Cancelled(val stageMessage: String) : ScanUiState
    data class Error(val message: String) : ScanUiState
}
