package com.example.data.network

import com.example.model.MiningPoolConfig
import com.example.model.MiningTelemetry
import com.example.model.PoolConnectionStatus
import com.example.model.PoolProvider
import org.json.JSONObject

class MiningPoolService {

    suspend fun fetchPoolTelemetry(
        config: MiningPoolConfig,
        optionalAuthToken: String?
    ): MiningTelemetry {
        val rawUrl = config.endpointUrl.trim()
        require(rawUrl.startsWith("https://") || rawUrl.startsWith("http://")) {
            "Pool or hardware endpoint must begin with https:// or http://"
        }

        val resolvedUrl = if (config.workerOrAddress.isNotBlank() && rawUrl.contains("{address}")) {
            rawUrl.replace("{address}", config.workerOrAddress.trim())
        } else {
            rawUrl
        }

        val headers = buildMap {
            if (!optionalAuthToken.isNullOrBlank()) {
                when (PoolProvider.fromName(config.poolProvider)) {
                    PoolProvider.BRAIINS -> put("SlushPool-Auth-Token", optionalAuthToken.trim())
                    else -> put("Authorization", "Bearer ${optionalAuthToken.trim()}")
                }
            }
        }

        val body = NetworkClient.getString(resolvedUrl, headers)
        val json = JSONObject(body)
        val provider = PoolProvider.fromName(config.poolProvider)

        return when (provider) {
            PoolProvider.TWOMINERS -> parseTwoMiners(json, config)
            PoolProvider.BRAIINS -> parseBraiins(json, config)
            PoolProvider.BITAXE_LOCAL -> parseBitaxe(json, config)
            PoolProvider.CUSTOM_JSON -> parseGenericJson(json, config)
        }
    }

    private fun parseTwoMiners(json: JSONObject, config: MiningPoolConfig): MiningTelemetry {
        val currentHr = json.optDouble("currentHashrate", Double.NaN)
            .takeIf { !it.isNaN() } ?: json.optDouble("hashrate", 0.0)
        val stats = json.optJSONObject("stats")
        val validShares = json.optLong("sharesValid", stats?.optLong("sharesValid", 0L) ?: 0L)
        val invalidShares = json.optLong("sharesInvalid", stats?.optLong("sharesInvalid", 0L) ?: 0L)
        val staleShares = json.optLong("sharesStale", stats?.optLong("sharesStale", 0L) ?: 0L)
        val workersOnline = json.optInt("workersOnline", 0)
        val blocksFound = stats?.optLong("blocksFound", 0L) ?: json.optLong("blocksFound", 0L)
        // 2Miners reports stats.paid in Gwei (1e9) for EVM pools (etc/ethw/eth) and satoshi/base units (1e8) for UTXO pools
        val rawPaid = stats?.optDouble("paid", Double.NaN)?.takeIf { !it.isNaN() }
            ?: json.optDouble("paymentsTotal", 0.0)
        val isEvmPool = config.endpointUrl.contains("etc.2miners", ignoreCase = true) ||
            config.endpointUrl.contains("ethw.2miners", ignoreCase = true) ||
            config.endpointUrl.contains("eth.2miners", ignoreCase = true)
        val divisor = if (isEvmPool) 1_000_000_000.0 else 100_000_000.0
        val rewardsCoin = if (stats?.has("paid") == true && rawPaid > 0.0) {
            rawPaid / divisor
        } else {
            rawPaid
        }

        val hostSubdomain = runCatching {
            java.net.URI(config.endpointUrl.trim()).host?.substringBefore(".2miners")?.uppercase()
        }.getOrNull()
        val resolvedSymbol = when (hostSubdomain) {
            "ETC", "ETHW", "RVN", "KAS", "ERG", "BTG", "ZEC", "ETH", "BTC", "LTC" -> hostSubdomain
            else -> config.coinSymbol
        }

        return MiningTelemetry(
            connectionStatus = PoolConnectionStatus.CONNECTED,
            hashRateHs = currentHr.coerceAtLeast(0.0),
            acceptedShares = validShares,
            rejectedShares = invalidShares,
            staleShares = staleShares,
            verifiedRewardsCoin = rewardsCoin.coerceAtLeast(0.0),
            rewardCoinSymbol = resolvedSymbol,
            blocksFound = blocksFound,
            workersOnline = workersOnline,
            poolOrHardwareName = config.label.ifBlank { "2Miners ($resolvedSymbol)" },
            lastUpdatedMs = System.currentTimeMillis()
        )
    }

    private fun parseBraiins(json: JSONObject, config: MiningPoolConfig): MiningTelemetry {
        val btc = json.optJSONObject("btc") ?: json
        // Braiins returns hash_rate_5m in GH/s
        val ghPerSec = btc.optDouble("hash_rate_5m", btc.optDouble("hash_rate_60m", 0.0))
        val confirmedReward = btc.optString("confirmed_reward").toDoubleOrNull()
            ?: btc.optDouble("confirmed_reward", 0.0)
        val okShares = btc.optLong("ok_shares", 0L)
        val lowDiff = btc.optLong("low_shares", 0L)
        val workersObj = btc.optJSONObject("workers")
        val workerCount = workersObj?.length() ?: btc.optInt("active_workers", 0)

        return MiningTelemetry(
            connectionStatus = PoolConnectionStatus.CONNECTED,
            hashRateHs = (ghPerSec * 1_000_000_000.0).coerceAtLeast(0.0),
            acceptedShares = okShares,
            rejectedShares = lowDiff,
            staleShares = 0L,
            verifiedRewardsCoin = confirmedReward.coerceAtLeast(0.0),
            rewardCoinSymbol = "BTC",
            blocksFound = btc.optLong("blocks_found", 0L),
            workersOnline = workerCount,
            poolOrHardwareName = config.label.ifBlank { "Braiins Pool" },
            lastUpdatedMs = System.currentTimeMillis()
        )
    }

    private fun parseBitaxe(json: JSONObject, config: MiningPoolConfig): MiningTelemetry {
        // AxeOS reports hashRate in GH/s
        val ghPerSec = json.optDouble("hashRate", 0.0)
        val accepted = json.optLong("sharesAccepted", 0L)
        val rejected = json.optLong("sharesRejected", 0L)
        val blocks = json.optLong("blockFound", 0L)
        val hostname = json.optString("hostname", "Bitaxe Hardware")

        return MiningTelemetry(
            connectionStatus = PoolConnectionStatus.CONNECTED,
            hashRateHs = (ghPerSec * 1_000_000_000.0).coerceAtLeast(0.0),
            acceptedShares = accepted,
            rejectedShares = rejected,
            staleShares = 0L,
            verifiedRewardsCoin = 0.0,
            rewardCoinSymbol = config.coinSymbol,
            blocksFound = blocks,
            workersOnline = 1,
            poolOrHardwareName = config.label.ifBlank { hostname },
            lastUpdatedMs = System.currentTimeMillis()
        )
    }

    private fun parseGenericJson(json: JSONObject, config: MiningPoolConfig): MiningTelemetry {
        val data = json.optJSONObject("data") ?: json.optJSONObject("result") ?: json
        val hr = listOf("hashrate", "hashRate", "hash_rate", "currentHashrate")
            .firstNotNullOfOrNull { key -> data.optDouble(key, Double.NaN).takeIf { !it.isNaN() } } ?: 0.0
        val accepted = listOf("sharesAccepted", "sharesValid", "accepted", "validShares", "ok_shares")
            .firstNotNullOfOrNull { key -> if (data.has(key)) data.optLong(key, 0L) else null } ?: 0L
        val rejected = listOf("sharesRejected", "sharesInvalid", "rejected", "invalidShares")
            .firstNotNullOfOrNull { key -> if (data.has(key)) data.optLong(key, 0L) else null } ?: 0L
        val rewards = listOf("verifiedRewards", "confirmed_reward", "rewards", "paid", "balance")
            .firstNotNullOfOrNull { key -> data.optDouble(key, Double.NaN).takeIf { !it.isNaN() } } ?: 0.0
        val blocks = listOf("blocksFound", "blocks", "blockFound")
            .firstNotNullOfOrNull { key -> if (data.has(key)) data.optLong(key, 0L) else null } ?: 0L
        val workers = listOf("workersOnline", "active_workers", "workers")
            .firstNotNullOfOrNull { key -> if (data.has(key) && data.optInt(key, -1) >= 0) data.optInt(key) else null } ?: 0

        return MiningTelemetry(
            connectionStatus = PoolConnectionStatus.CONNECTED,
            hashRateHs = hr.coerceAtLeast(0.0),
            acceptedShares = accepted,
            rejectedShares = rejected,
            staleShares = 0L,
            verifiedRewardsCoin = rewards.coerceAtLeast(0.0),
            rewardCoinSymbol = config.coinSymbol,
            blocksFound = blocks,
            workersOnline = workers,
            poolOrHardwareName = config.label.ifBlank { "Authorized Pool / Miner" },
            lastUpdatedMs = System.currentTimeMillis()
        )
    }
}
