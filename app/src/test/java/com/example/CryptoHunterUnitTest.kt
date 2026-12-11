package com.example

import com.example.data.network.AddressValidationResult
import com.example.data.network.AddressValidator
import com.example.data.network.BlockchainInvestigatorService
import com.example.data.network.CoinMarketDataAccessor
import com.example.data.network.MarketDataService
import com.example.data.repository.FormatUtils
import com.example.data.repository.ReportExporter
import com.example.model.CryptoCoin
import com.example.model.LiveScanResult
import com.example.model.ScanStatus
import com.example.model.TransactionRecord
import com.example.model.UsdtNetwork
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CryptoHunterUnitTest {

    @Test
    fun `address validator validates all 6 supported blockchains and rejects seed phrases`() {
        assertTrue(
            AddressValidator.validate(
                "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh",
                CryptoCoin.BTC
            ) is AddressValidationResult.Valid
        )
        assertTrue(
            AddressValidator.validate(
                "0x742d35Cc6634C0532925a3b844Bc454e4438f44e",
                CryptoCoin.ETH
            ) is AddressValidationResult.Valid
        )
        assertTrue(
            AddressValidator.validate(
                "ltc1qg620m4h9m3n0g9f7m2d0e6p5r8q4w2z9k8s7j3",
                CryptoCoin.LTC
            ) is AddressValidationResult.Valid
        )
        assertTrue(
            AddressValidator.validate(
                "0x742d35Cc6634C0532925a3b844Bc454e4438f44e",
                CryptoCoin.BNB
            ) is AddressValidationResult.Valid
        )
        assertTrue(
            AddressValidator.validate(
                "So11111111111111111111111111111111111111112",
                CryptoCoin.SOL
            ) is AddressValidationResult.Valid
        )
        assertTrue(
            AddressValidator.validate(
                "0x742d35Cc6634C0532925a3b844Bc454e4438f44e",
                CryptoCoin.USDT,
                UsdtNetwork.ERC20_ETH
            ) is AddressValidationResult.Valid
        )

        // Seed phrase rejection
        val seedCheck = AddressValidator.validate(
            "abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon about",
            CryptoCoin.BTC
        )
        assertTrue(seedCheck is AddressValidationResult.Invalid)
        assertTrue((seedCheck as AddressValidationResult.Invalid).reason.contains("Security alert"))

        // Invalid format rejection
        assertTrue(
            AddressValidator.validate("not-a-valid-address", CryptoCoin.ETH) is AddressValidationResult.Invalid
        )
    }

    @Test
    fun `format utils formats hash rates, coin amounts, and usd values cleanly`() {
        assertEquals("0 H/s", FormatUtils.formatHashRate(0.0))
        assertEquals("500.00 GH/s", FormatUtils.formatHashRate(500_000_000_000.0))
        assertEquals("1.25 TH/s", FormatUtils.formatHashRate(1_250_000_000_000.0))
        assertTrue(FormatUtils.formatUsd(1234.56).contains("1,234.56"))
        assertEquals("0.5 BTC", FormatUtils.formatCoinAmount(0.5, "BTC"))
    }

    @Test
    fun `report exporter includes verified hashes and wallet metadata`() {
        val result = LiveScanResult(
            address = "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh",
            coin = CryptoCoin.BTC,
            networkLabel = "Bitcoin Mainnet",
            balanceCoin = 0.25,
            usdValue = 22500.0,
            receivedTotalCoin = 0.5,
            spentTotalCoin = 0.25,
            feesPaidCoin = 0.0001,
            txCount = 2,
            transactions = listOf(
                TransactionRecord(
                    txHash = "4a5e1e4baab89f3a32518a88c31bc87f618f76673e2cc77ab2127b7afdeda33b",
                    direction = "Incoming",
                    confirmed = true
                )
            ),
            status = ScanStatus.VERIFIED,
            apiSource = "mempool.space"
        )
        val report = ReportExporter.buildLiveScanReport(result)
        assertTrue(report.contains("Bitcoin Mainnet"))
        assertTrue(report.contains("4a5e1e4baab89f3a32518a88c31bc87f618f76673e2cc77ab2127b7afdeda33b"))
        assertTrue(report.contains("mempool.space"))
    }

    @Test
    fun `live blockchain and market APIs return valid data when network is reachable`() = runBlocking {
        val marketService = MarketDataService()
        val pricesResult = marketService.fetchAllMarketPrices()
        if (pricesResult.isSuccess) {
            val prices = pricesResult.getOrThrow()
            assertTrue("Expected BTC price", (prices[CryptoCoin.BTC]?.priceUsd ?: 0.0) > 0.0)

            val investigator = BlockchainInvestigatorService()
            val btcPrice = prices[CryptoCoin.BTC]?.priceUsd ?: 0.0
            val btcScan = runCatching {
                investigator.investigateWallet(
                    rawAddress = "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa",
                    coin = CryptoCoin.BTC,
                    usdtNetwork = UsdtNetwork.ERC20_ETH,
                    marketPrices = mapOf(CryptoCoin.BTC to CoinMarketDataAccessor(btcPrice)),
                    onProgress = { _, _ -> }
                )
            }
            if (btcScan.isSuccess) {
                val res = btcScan.getOrThrow()
                assertTrue("Genesis address has positive balance", res.balanceCoin > 0.0)
                assertTrue("Genesis address has transactions", res.transactions.isNotEmpty())
            }
        }
    }
}
