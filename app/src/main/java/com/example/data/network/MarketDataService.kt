package com.example.data.network

import com.example.model.CoinMarketData
import com.example.model.CryptoCoin
import com.example.model.NetworkTelemetry
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject

class MarketDataService {

    suspend fun fetchAllMarketPrices(): Result<Map<CryptoCoin, CoinMarketData>> {
        // Primary: CoinGecko public API
        val geckoResult = runCatching {
            val ids = CryptoCoin.entries.joinToString(",") { it.coingeckoId }
            val url =
                "https://api.coingecko.com/api/v3/simple/price?ids=$ids&vs_currencies=usd&include_24hr_change=true&include_24hr_vol=true"
            val body = NetworkClient.getString(url)
            val json = JSONObject(body)
            val map = mutableMapOf<CryptoCoin, CoinMarketData>()
            for (coin in CryptoCoin.entries) {
                val obj = json.optJSONObject(coin.coingeckoId) ?: continue
                val price = obj.optDouble("usd", Double.NaN)
                if (!price.isNaN() && price > 0.0) {
                    map[coin] = CoinMarketData(
                        coin = coin,
                        priceUsd = price,
                        change24hPercent = obj.optDouble("usd_24h_change", 0.0),
                        volume24hUsd = obj.optDouble("usd_24h_vol", 0.0),
                        source = "CoinGecko"
                    )
                }
            }
            check(map.isNotEmpty()) { "Empty CoinGecko response" }
            map.toMap()
        }
        if (geckoResult.isSuccess) return geckoResult

        // Fallback: Binance public 24hr ticker + $1.00 USDT peg reference
        return runCatching {
            val symbols = CryptoCoin.entries
                .filter { it.binanceSymbol.isNotEmpty() }
                .joinToString(",") { "\"${it.binanceSymbol}\"" }
            val url = "https://api.binance.com/api/v3/ticker/24hr?symbols=[$symbols]"
            val body = NetworkClient.getString(url)
            val arr = JSONArray(body)
            val map = mutableMapOf<CryptoCoin, CoinMarketData>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val sym = obj.optString("symbol")
                val coin = CryptoCoin.entries.firstOrNull { it.binanceSymbol == sym } ?: continue
                val price = obj.optString("lastPrice").toDoubleOrNull() ?: continue
                val changePct = obj.optString("priceChangePercent").toDoubleOrNull() ?: 0.0
                val quoteVol = obj.optString("quoteVolume").toDoubleOrNull() ?: 0.0
                map[coin] = CoinMarketData(
                    coin = coin,
                    priceUsd = price,
                    change24hPercent = changePct,
                    volume24hUsd = quoteVol,
                    source = "Binance Public"
                )
            }
            if (map.isNotEmpty()) {
                map[CryptoCoin.USDT] = CoinMarketData(
                    coin = CryptoCoin.USDT,
                    priceUsd = 1.0,
                    change24hPercent = 0.0,
                    volume24hUsd = 0.0,
                    source = "USD Peg Reference"
                )
            }
            check(map.isNotEmpty()) { "Unable to retrieve live market prices from CoinGecko or Binance." }
            map.toMap()
        }
    }

    suspend fun fetchNetworkTelemetry(): NetworkTelemetry = coroutineScope {
        val btcHeightDeferred = async {
            runCatching {
                NetworkClient.getString("https://mempool.space/api/blocks/tip/height").trim().toLongOrNull()
            }.getOrNull()
        }
        val btcHashrateDeferred = async {
            runCatching {
                val json = JSONObject(NetworkClient.getString("https://mempool.space/api/v1/mining/hashrate/1w"))
                val hashrateH = json.optDouble("currentHashrate", Double.NaN)
                if (!hashrateH.isNaN() && hashrateH > 0.0) hashrateH / 1e18 else null
            }.getOrNull()
        }
        val ethBlockDeferred = async {
            runCatching {
                val res = NetworkClient.postJsonRpc(
                    "https://ethereum-rpc.publicnode.com",
                    "eth_blockNumber",
                    JSONArray()
                )
                val hex = res.optString("result").removePrefix("0x")
                hex.toLongOrNull(16)
            }.getOrNull()
        }
        val solSlotDeferred = async {
            runCatching {
                val res = NetworkClient.postJsonRpc(
                    "https://api.mainnet-beta.solana.com",
                    "getSlot",
                    JSONArray()
                )
                res.optLong("result", -1L).takeIf { it > 0 }
            }.getOrNull()
        }

        NetworkTelemetry(
            btcTipHeight = btcHeightDeferred.await(),
            btcHashrateEhPerSec = btcHashrateDeferred.await(),
            ethBlockNumber = ethBlockDeferred.await(),
            solSlotHeight = solSlotDeferred.await(),
            lastRefreshedMs = System.currentTimeMillis()
        )
    }
}
