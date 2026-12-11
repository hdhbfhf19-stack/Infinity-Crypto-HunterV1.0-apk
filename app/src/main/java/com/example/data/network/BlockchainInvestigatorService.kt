package com.example.data.network

import com.example.model.CryptoCoin
import com.example.model.LiveScanResult
import com.example.model.ScanStatus
import com.example.model.TransactionRecord
import com.example.model.UsdtNetwork
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.time.Instant

class BlockchainInvestigatorService {

    suspend fun investigateWallet(
        rawAddress: String,
        coin: CryptoCoin,
        usdtNetwork: UsdtNetwork,
        marketPrices: Map<CryptoCoin, CoinMarketDataAccessor>,
        onProgress: suspend (progress: Float, stage: String) -> Unit
    ): LiveScanResult {
        onProgress(0.12f, "Validating ${coin.symbol} address format...")
        val validation = AddressValidator.validate(rawAddress, coin, usdtNetwork)
        val validAddress = when (validation) {
            is AddressValidationResult.Invalid -> throw IllegalArgumentException(validation.reason)
            is AddressValidationResult.Valid -> validation.normalizedAddress
        }
        currentCoroutineContext().ensureActive()

        onProgress(0.28f, "Resolving live ${coin.symbol} USD valuation...")
        val usdPrice = marketPrices[coin]?.priceUsd ?: if (coin == CryptoCoin.USDT) 1.0 else 0.0
        currentCoroutineContext().ensureActive()

        return when (coin) {
            CryptoCoin.BTC -> scanUtxoChain(
                address = validAddress,
                coin = CryptoCoin.BTC,
                primaryBaseUrl = "https://mempool.space/api",
                fallbackBlockcypherChain = "btc",
                networkLabel = "Bitcoin Mainnet",
                usdPrice = usdPrice,
                onProgress = onProgress
            )
            CryptoCoin.LTC -> scanUtxoChain(
                address = validAddress,
                coin = CryptoCoin.LTC,
                primaryBaseUrl = "https://litecoinspace.org/api",
                fallbackBlockcypherChain = "ltc",
                networkLabel = "Litecoin Mainnet",
                usdPrice = usdPrice,
                onProgress = onProgress
            )
            CryptoCoin.ETH -> scanEthereum(validAddress, usdPrice, onProgress)
            CryptoCoin.BNB -> scanBnbSmartChain(validAddress, usdPrice, onProgress)
            CryptoCoin.SOL -> scanSolana(validAddress, usdPrice, onProgress)
            CryptoCoin.USDT -> when (usdtNetwork) {
                UsdtNetwork.ERC20_ETH -> scanEvmUsdt(
                    address = validAddress,
                    rpcUrl = "https://ethereum-rpc.publicnode.com",
                    contractAddress = "0xdAC17F958D2ee523a2206206994597C13D831ec7",
                    decimals = 6,
                    networkLabel = "USDT (ERC-20 Ethereum)",
                    blockscoutBaseUrl = "https://eth.blockscout.com/api/v2",
                    usdPrice = usdPrice,
                    onProgress = onProgress
                )
                UsdtNetwork.BEP20_BSC -> scanEvmUsdt(
                    address = validAddress,
                    rpcUrl = "https://bsc-rpc.publicnode.com",
                    contractAddress = "0x55d398326f99059fF775485246999027B3197955",
                    decimals = 18,
                    networkLabel = "USDT (BEP-20 BSC)",
                    blockscoutBaseUrl = null,
                    usdPrice = usdPrice,
                    onProgress = onProgress
                )
                UsdtNetwork.SPL_SOL -> scanSolanaUsdt(validAddress, usdPrice, onProgress)
            }
        }
    }

    private suspend fun scanUtxoChain(
        address: String,
        coin: CryptoCoin,
        primaryBaseUrl: String,
        fallbackBlockcypherChain: String,
        networkLabel: String,
        usdPrice: Double,
        onProgress: suspend (Float, String) -> Unit
    ): LiveScanResult {
        onProgress(0.45f, "Querying $networkLabel node...")
        val primaryResult = runCatching {
            val addrBody = NetworkClient.getString("$primaryBaseUrl/address/$address")
            val addrJson = JSONObject(addrBody)
            val chainStats = addrJson.optJSONObject("chain_stats") ?: JSONObject()
            val mempoolStats = addrJson.optJSONObject("mempool_stats") ?: JSONObject()

            val fundedSats = chainStats.optLong("funded_txo_sum", 0L) + mempoolStats.optLong("funded_txo_sum", 0L)
            val spentSats = chainStats.optLong("spent_txo_sum", 0L) + mempoolStats.optLong("spent_txo_sum", 0L)
            val balanceSats = (fundedSats - spentSats).coerceAtLeast(0L)
            val txCount = chainStats.optLong("tx_count", 0L) + mempoolStats.optLong("tx_count", 0L)

            currentCoroutineContext().ensureActive()
            onProgress(0.75f, "Fetching verified ${coin.symbol} transaction hashes...")
            val txsBody = NetworkClient.getString("$primaryBaseUrl/address/$address/txs")
            val txsArr = JSONArray(txsBody)
            val records = mutableListOf<TransactionRecord>()
            var sampledFeesSats = 0L

            for (i in 0 until minOf(txsArr.length(), 15)) {
                val tx = txsArr.getJSONObject(i)
                val txid = tx.optString("txid")
                val statusObj = tx.optJSONObject("status")
                val confirmed = statusObj?.optBoolean("confirmed", false) ?: false
                val blockHeight = statusObj?.optLong("block_height", 0L)?.takeIf { it > 0L }
                val blockTime = statusObj?.optLong("block_time", 0L)?.takeIf { it > 0L }
                val feeSats = tx.optLong("fee", 0L)
                sampledFeesSats += feeSats

                var receivedForAddr = 0L
                val vout = tx.optJSONArray("vout")
                if (vout != null) {
                    for (j in 0 until vout.length()) {
                        val out = vout.getJSONObject(j)
                        if (out.optString("scriptpubkey_address").equals(address, ignoreCase = true)) {
                            receivedForAddr += out.optLong("value", 0L)
                        }
                    }
                }
                var sentFromAddr = 0L
                val vin = tx.optJSONArray("vin")
                if (vin != null) {
                    for (j in 0 until vin.length()) {
                        val input = vin.getJSONObject(j)
                        val prevout = input.optJSONObject("prevout")
                        if (prevout?.optString("scriptpubkey_address").equals(address, ignoreCase = true)) {
                            sentFromAddr += prevout?.optLong("value", 0L) ?: 0L
                        }
                    }
                }
                val netSats = receivedForAddr - sentFromAddr
                val direction = when {
                    netSats > 0L -> "Incoming"
                    netSats < 0L -> "Outgoing"
                    else -> "Observed"
                }
                records.add(
                    TransactionRecord(
                        txHash = txid,
                        blockHeight = blockHeight,
                        timestampEpochSec = blockTime,
                        amountCoin = kotlin.math.abs(netSats) / 100_000_000.0,
                        feeCoin = feeSats / 100_000_000.0,
                        direction = direction,
                        confirmed = confirmed
                    )
                )
            }

            onProgress(0.95f, "Verifying investigation summary...")
            val balanceCoin = balanceSats / 100_000_000.0
            LiveScanResult(
                address = address,
                coin = coin,
                networkLabel = networkLabel,
                balanceCoin = balanceCoin,
                usdValue = balanceCoin * usdPrice,
                receivedTotalCoin = fundedSats / 100_000_000.0,
                spentTotalCoin = spentSats / 100_000_000.0,
                feesPaidCoin = sampledFeesSats / 100_000_000.0,
                txCount = txCount,
                transactions = records,
                status = ScanStatus.VERIFIED,
                apiSource = primaryBaseUrl.removePrefix("https://").substringBefore("/")
            )
        }
        if (primaryResult.isSuccess) return primaryResult.getOrThrow()

        // Fallback: BlockCypher public API
        currentCoroutineContext().ensureActive()
        onProgress(0.65f, "Primary node busy; switching to BlockCypher...")
        val bcBody = NetworkClient.getString("https://api.blockcypher.com/v1/$fallbackBlockcypherChain/main/addrs/$address?limit=15")
        val bcJson = JSONObject(bcBody)
        val balanceSats = bcJson.optLong("final_balance", 0L).coerceAtLeast(0L)
        val receivedSats = bcJson.optLong("total_received", 0L).coerceAtLeast(0L)
        val sentSats = bcJson.optLong("total_sent", 0L).coerceAtLeast(0L)
        val txCount = bcJson.optLong("final_n_tx", bcJson.optLong("n_tx", 0L))
        val txRefs = bcJson.optJSONArray("txrefs") ?: JSONArray()
        val seenHashes = mutableSetOf<String>()
        val records = mutableListOf<TransactionRecord>()
        for (i in 0 until txRefs.length()) {
            val ref = txRefs.getJSONObject(i)
            val hash = ref.optString("tx_hash")
            if (hash.isBlank() || !seenHashes.add(hash)) continue
            val blockHeight = ref.optLong("block_height", -1L).takeIf { it > 0L }
            val valueSats = ref.optLong("value", 0L)
            val txInputN = ref.optInt("tx_input_n", -1)
            val confirmedIso = ref.optString("confirmed")
            val epochSec = runCatching { Instant.parse(confirmedIso).epochSecond }.getOrNull()
            records.add(
                TransactionRecord(
                    txHash = hash,
                    blockHeight = blockHeight,
                    timestampEpochSec = epochSec,
                    amountCoin = valueSats / 100_000_000.0,
                    direction = if (txInputN >= 0) "Outgoing" else "Incoming",
                    confirmed = (ref.optLong("confirmations", 0L) > 0L)
                )
            )
            if (records.size >= 15) break
        }
        onProgress(0.95f, "Finalizing report...")
        val balanceCoin = balanceSats / 100_000_000.0
        return LiveScanResult(
            address = address,
            coin = coin,
            networkLabel = networkLabel,
            balanceCoin = balanceCoin,
            usdValue = balanceCoin * usdPrice,
            receivedTotalCoin = receivedSats / 100_000_000.0,
            spentTotalCoin = sentSats / 100_000_000.0,
            feesPaidCoin = 0.0,
            txCount = txCount,
            transactions = records,
            status = ScanStatus.VERIFIED,
            apiSource = "api.blockcypher.com"
        )
    }

    private suspend fun scanEthereum(
        address: String,
        usdPrice: Double,
        onProgress: suspend (Float, String) -> Unit
    ): LiveScanResult {
        onProgress(0.45f, "Querying Ethereum RPC node...")
        val rpcUrl = "https://ethereum-rpc.publicnode.com"
        val balRes = NetworkClient.postJsonRpc(rpcUrl, "eth_getBalance", JSONArray().put(address).put("latest"))
        val weiHex = balRes.optString("result").removePrefix("0x").ifBlank { "0" }
        val balanceEth = hexWeiToDecimal(weiHex, 18)

        currentCoroutineContext().ensureActive()
        val nonceRes = NetworkClient.postJsonRpc(rpcUrl, "eth_getTransactionCount", JSONArray().put(address).put("latest"))
        val nonceCount = nonceRes.optString("result").removePrefix("0x").ifBlank { "0" }.toLongOrNull(16) ?: 0L

        currentCoroutineContext().ensureActive()
        onProgress(0.72f, "Fetching verified Ethereum transaction hashes...")
        val txRecords = mutableListOf<TransactionRecord>()
        var totalFeesEth = 0.0
        var receivedEth = 0.0
        var spentEth = 0.0
        var scanStatus = ScanStatus.VERIFIED

        val blockscoutAttempt = runCatching {
            val body = NetworkClient.getString("https://eth.blockscout.com/api/v2/addresses/$address/transactions")
            val json = JSONObject(body)
            val items = json.optJSONArray("items") ?: JSONArray()
            for (i in 0 until minOf(items.length(), 15)) {
                val item = items.getJSONObject(i)
                val hash = item.optString("hash")
                val blockNum = item.optLong("block_number", -1L).takeIf { it > 0L }
                val tsStr = item.optString("timestamp")
                val epochSec = runCatching { Instant.parse(tsStr).epochSecond }.getOrNull()
                val valDecimal = item.optString("value", "0").toBigDecimalOrNull()
                    ?.divide(BigDecimal.TEN.pow(18), MathContext.DECIMAL64)?.toDouble() ?: 0.0
                val feeVal = item.optJSONObject("fee")?.optString("value", "0")?.toBigDecimalOrNull()
                    ?.divide(BigDecimal.TEN.pow(18), MathContext.DECIMAL64)?.toDouble() ?: 0.0
                val fromHash = item.optJSONObject("from")?.optString("hash").orEmpty()
                val isOutgoing = fromHash.equals(address, ignoreCase = true)
                if (isOutgoing) {
                    spentEth += valDecimal
                    totalFeesEth += feeVal
                } else {
                    receivedEth += valDecimal
                }
                val txStatus = item.optString("status")
                txRecords.add(
                    TransactionRecord(
                        txHash = hash,
                        blockHeight = blockNum,
                        timestampEpochSec = epochSec,
                        amountCoin = valDecimal,
                        feeCoin = feeVal,
                        direction = if (isOutgoing) "Outgoing" else "Incoming",
                        confirmed = !txStatus.equals("error", ignoreCase = true)
                    )
                )
            }
        }
        if (blockscoutAttempt.isFailure) {
            scanStatus = ScanStatus.PARTIAL
        }

        onProgress(0.95f, "Finalizing Ethereum audit...")
        return LiveScanResult(
            address = address,
            coin = CryptoCoin.ETH,
            networkLabel = "Ethereum Mainnet",
            balanceCoin = balanceEth,
            usdValue = balanceEth * usdPrice,
            receivedTotalCoin = receivedEth,
            spentTotalCoin = spentEth,
            feesPaidCoin = totalFeesEth,
            txCount = maxOf(nonceCount, txRecords.size.toLong()),
            transactions = txRecords,
            status = scanStatus,
            apiSource = if (blockscoutAttempt.isSuccess) "ethereum-rpc + eth.blockscout.com" else "ethereum-rpc.publicnode.com"
        )
    }

    private suspend fun scanBnbSmartChain(
        address: String,
        usdPrice: Double,
        onProgress: suspend (Float, String) -> Unit
    ): LiveScanResult {
        onProgress(0.45f, "Querying BNB Smart Chain RPC...")
        val rpcUrl = "https://bsc-rpc.publicnode.com"
        val balRes = NetworkClient.postJsonRpc(rpcUrl, "eth_getBalance", JSONArray().put(address).put("latest"))
        val weiHex = balRes.optString("result").removePrefix("0x").ifBlank { "0" }
        val balanceBnb = hexWeiToDecimal(weiHex, 18)

        currentCoroutineContext().ensureActive()
        val nonceRes = NetworkClient.postJsonRpc(rpcUrl, "eth_getTransactionCount", JSONArray().put(address).put("latest"))
        val nonceCount = nonceRes.optString("result").removePrefix("0x").ifBlank { "0" }.toLongOrNull(16) ?: 0L

        currentCoroutineContext().ensureActive()
        onProgress(0.75f, "Inspecting recent BEP-20 transfer logs...")
        val records = mutableListOf<TransactionRecord>()
        runCatching {
            val blockHex = NetworkClient.postJsonRpc(rpcUrl, "eth_blockNumber", JSONArray()).optString("result").removePrefix("0x")
            val tipBlock = blockHex.toLongOrNull(16) ?: 0L
            if (tipBlock > 5000L) {
                val fromBlockHex = "0x" + (tipBlock - 4000L).toString(16)
                val paddedAddr = "0x" + address.removePrefix("0x").lowercase().padStart(64, '0')
                val transferTopic = "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef"
                val filterObj = JSONObject().apply {
                    put("fromBlock", fromBlockHex)
                    put("toBlock", "latest")
                    put("topics", JSONArray().put(transferTopic).put(JSONObject.NULL).put(paddedAddr))
                }
                val logsRes = NetworkClient.postJsonRpc(rpcUrl, "eth_getLogs", JSONArray().put(filterObj))
                val logsArr = logsRes.optJSONArray("result") ?: JSONArray()
                val seen = mutableSetOf<String>()
                for (i in logsArr.length() - 1 downTo maxOf(0, logsArr.length() - 15)) {
                    val log = logsArr.getJSONObject(i)
                    val txHash = log.optString("transactionHash")
                    if (txHash.isNotBlank() && seen.add(txHash)) {
                        val bNum = log.optString("blockNumber").removePrefix("0x").toLongOrNull(16)
                        records.add(
                            TransactionRecord(
                                txHash = txHash,
                                blockHeight = bNum,
                                direction = "BEP-20 Incoming",
                                confirmed = true
                            )
                        )
                    }
                }
            }
        }

        onProgress(0.95f, "Finalizing BNB Smart Chain audit...")
        return LiveScanResult(
            address = address,
            coin = CryptoCoin.BNB,
            networkLabel = "BNB Smart Chain (BEP-20)",
            balanceCoin = balanceBnb,
            usdValue = balanceBnb * usdPrice,
            receivedTotalCoin = 0.0,
            spentTotalCoin = 0.0,
            feesPaidCoin = 0.0,
            txCount = maxOf(nonceCount, records.size.toLong()),
            transactions = records,
            status = ScanStatus.VERIFIED,
            apiSource = "bsc-rpc.publicnode.com"
        )
    }

    private suspend fun scanEvmUsdt(
        address: String,
        rpcUrl: String,
        contractAddress: String,
        decimals: Int,
        networkLabel: String,
        blockscoutBaseUrl: String?,
        usdPrice: Double,
        onProgress: suspend (Float, String) -> Unit
    ): LiveScanResult {
        onProgress(0.45f, "Querying $networkLabel contract balance...")
        val paddedAddress = address.removePrefix("0x").lowercase().padStart(64, '0')
        val callData = "0x70a08231$paddedAddress" // balanceOf(address)
        val callObj = JSONObject().apply {
            put("to", contractAddress)
            put("data", callData)
        }
        val res = NetworkClient.postJsonRpc(rpcUrl, "eth_call", JSONArray().put(callObj).put("latest"))
        val hexBal = res.optString("result").removePrefix("0x").ifBlank { "0" }
        val balanceUsdt = hexWeiToDecimal(hexBal, decimals)

        currentCoroutineContext().ensureActive()
        val txRecords = mutableListOf<TransactionRecord>()
        var receivedUsdt = 0.0
        var spentUsdt = 0.0
        var explorerSucceeded = false
        var apiLabel = rpcUrl.removePrefix("https://").substringBefore("/")

        if (blockscoutBaseUrl != null) {
            onProgress(0.70f, "Fetching USDT token transfer hashes...")
            explorerSucceeded = runCatching {
                val ethplorerUrl =
                    "https://api.ethplorer.io/getAddressHistory/$address?apiKey=freekey&token=$contractAddress&limit=15"
                val body = NetworkClient.getString(ethplorerUrl)
                val json = JSONObject(body)
                val ops = json.optJSONArray("operations") ?: JSONArray()
                for (i in 0 until minOf(ops.length(), 15)) {
                    val op = ops.getJSONObject(i)
                    val hash = op.optString("transactionHash")
                    if (hash.isBlank()) continue
                    val epochSec = op.optLong("timestamp", -1L).takeIf { it > 0L }
                    val fromHash = op.optString("from")
                    val rawVal = op.optString("value", "0").toBigDecimalOrNull() ?: BigDecimal.ZERO
                    val dec = op.optJSONObject("tokenInfo")?.optString("decimals")?.toIntOrNull() ?: decimals
                    val amount = rawVal.divide(BigDecimal.TEN.pow(dec), MathContext.DECIMAL64).toDouble()
                    val isOutgoing = fromHash.equals(address, ignoreCase = true)
                    if (isOutgoing) spentUsdt += amount else receivedUsdt += amount
                    txRecords.add(
                        TransactionRecord(
                            txHash = hash,
                            timestampEpochSec = epochSec,
                            amountCoin = amount,
                            direction = if (isOutgoing) "Outgoing" else "Incoming",
                            confirmed = true
                        )
                    )
                }
                apiLabel = "ethereum-rpc + api.ethplorer.io"
            }.isSuccess

            if (!explorerSucceeded) {
                onProgress(0.78f, "Querying Blockscout USDT transfers...")
                explorerSucceeded = runCatching {
                    val body = NetworkClient.getString("$blockscoutBaseUrl/addresses/$address/token-transfers?token=$contractAddress")
                    val json = JSONObject(body)
                    val items = json.optJSONArray("items") ?: JSONArray()
                    for (i in 0 until minOf(items.length(), 15)) {
                        val item = items.getJSONObject(i)
                        val hash = item.optString("transaction_hash").ifBlank { item.optString("tx_hash") }
                        if (hash.isBlank()) continue
                        val blockNum = item.optLong("block_number", -1L).takeIf { it > 0L }
                        val tsStr = item.optString("timestamp")
                        val epochSec = runCatching { Instant.parse(tsStr).epochSecond }.getOrNull()
                        val fromHash = item.optJSONObject("from")?.optString("hash").orEmpty()
                        val totalObj = item.optJSONObject("total")
                        val rawVal = totalObj?.optString("value", "0")?.toBigDecimalOrNull() ?: BigDecimal.ZERO
                        val dec = totalObj?.optString("decimals")?.toIntOrNull() ?: decimals
                        val amount = rawVal.divide(BigDecimal.TEN.pow(dec), MathContext.DECIMAL64).toDouble()
                        val isOutgoing = fromHash.equals(address, ignoreCase = true)
                        if (isOutgoing) spentUsdt += amount else receivedUsdt += amount
                        txRecords.add(
                            TransactionRecord(
                                txHash = hash,
                                blockHeight = blockNum,
                                timestampEpochSec = epochSec,
                                amountCoin = amount,
                                direction = if (isOutgoing) "Outgoing" else "Incoming",
                                confirmed = true
                            )
                        )
                    }
                    apiLabel = "ethereum-rpc + eth.blockscout.com"
                }.isSuccess
            }
        }

        if (!explorerSucceeded && txRecords.isEmpty()) {
            onProgress(0.84f, "Querying recent USDT contract transfer logs via RPC...")
            runCatching {
                val blockHex = NetworkClient.postJsonRpc(rpcUrl, "eth_blockNumber", JSONArray())
                    .optString("result").removePrefix("0x")
                val tipBlock = blockHex.toLongOrNull(16) ?: 0L
                if (tipBlock > 2000L) {
                    val fromBlockHex = "0x" + (tipBlock - 2000L).toString(16)
                    val paddedAddr = "0x" + paddedAddress
                    val transferTopic = "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef"
                    val filterObj = JSONObject().apply {
                        put("address", contractAddress)
                        put("fromBlock", fromBlockHex)
                        put("toBlock", "latest")
                        put("topics", JSONArray().put(transferTopic).put(JSONObject.NULL).put(paddedAddr))
                    }
                    val logsRes = NetworkClient.postJsonRpc(rpcUrl, "eth_getLogs", JSONArray().put(filterObj))
                    val logsArr = logsRes.optJSONArray("result") ?: JSONArray()
                    val seen = mutableSetOf<String>()
                    for (i in logsArr.length() - 1 downTo maxOf(0, logsArr.length() - 15)) {
                        val log = logsArr.getJSONObject(i)
                        val txHash = log.optString("transactionHash")
                        if (txHash.isNotBlank() && seen.add(txHash)) {
                            val bNum = log.optString("blockNumber").removePrefix("0x").toLongOrNull(16)
                            val dataHex = log.optString("data").removePrefix("0x").ifBlank { "0" }
                            val amount = hexWeiToDecimal(dataHex, decimals)
                            receivedUsdt += amount
                            txRecords.add(
                                TransactionRecord(
                                    txHash = txHash,
                                    blockHeight = bNum,
                                    amountCoin = amount,
                                    direction = "Incoming",
                                    confirmed = true
                                )
                            )
                        }
                    }
                }
            }
        }

        onProgress(0.95f, "Finalizing USDT verification...")
        return LiveScanResult(
            address = address,
            coin = CryptoCoin.USDT,
            networkLabel = networkLabel,
            balanceCoin = balanceUsdt,
            usdValue = balanceUsdt * usdPrice,
            receivedTotalCoin = receivedUsdt,
            spentTotalCoin = spentUsdt,
            feesPaidCoin = 0.0,
            txCount = txRecords.size.toLong(),
            transactions = txRecords,
            status = if (blockscoutBaseUrl == null || explorerSucceeded) ScanStatus.VERIFIED else ScanStatus.PARTIAL,
            apiSource = apiLabel
        )
    }

    private suspend fun scanSolana(
        address: String,
        usdPrice: Double,
        onProgress: suspend (Float, String) -> Unit
    ): LiveScanResult {
        val rpcUrl = "https://api.mainnet-beta.solana.com"
        onProgress(0.45f, "Querying Solana RPC balance...")
        val balJson = runCatching {
            NetworkClient.postJsonRpc(rpcUrl, "getBalance", JSONArray().put(address))
        }.getOrElse {
            NetworkClient.postJsonRpc("https://solana-rpc.publicnode.com", "getBalance", JSONArray().put(address))
        }
        val lamports = balJson.optJSONObject("result")?.optLong("value", 0L) ?: 0L
        val balanceSol = lamports / 1_000_000_000.0

        currentCoroutineContext().ensureActive()
        onProgress(0.75f, "Fetching Solana transaction signatures...")
        val sigParams = JSONArray()
            .put(address)
            .put(JSONObject().put("limit", 15))
        val sigJson = runCatching {
            NetworkClient.postJsonRpc(rpcUrl, "getSignaturesForAddress", sigParams)
        }.getOrElse {
            NetworkClient.postJsonRpc("https://solana-rpc.publicnode.com", "getSignaturesForAddress", sigParams)
        }
        val sigArr = sigJson.optJSONArray("result") ?: JSONArray()
        val records = mutableListOf<TransactionRecord>()
        for (i in 0 until sigArr.length()) {
            val item = sigArr.getJSONObject(i)
            val sig = item.optString("signature")
            val slot = item.optLong("slot", -1L).takeIf { it > 0L }
            val blockTime = if (item.isNull("blockTime")) null else item.optLong("blockTime")
            val hasError = !item.isNull("err")
            records.add(
                TransactionRecord(
                    txHash = sig,
                    blockHeight = slot,
                    timestampEpochSec = blockTime,
                    direction = "Observed",
                    confirmed = !hasError
                )
            )
        }

        onProgress(0.95f, "Finalizing Solana audit...")
        return LiveScanResult(
            address = address,
            coin = CryptoCoin.SOL,
            networkLabel = "Solana Mainnet-Beta",
            balanceCoin = balanceSol,
            usdValue = balanceSol * usdPrice,
            receivedTotalCoin = 0.0,
            spentTotalCoin = 0.0,
            feesPaidCoin = 0.0,
            txCount = records.size.toLong(),
            transactions = records,
            status = ScanStatus.VERIFIED,
            apiSource = "api.mainnet-beta.solana.com"
        )
    }

    private suspend fun scanSolanaUsdt(
        address: String,
        usdPrice: Double,
        onProgress: suspend (Float, String) -> Unit
    ): LiveScanResult {
        val rpcUrl = "https://api.mainnet-beta.solana.com"
        val usdtMint = "Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB"
        onProgress(0.45f, "Querying SPL USDT token accounts...")
        val params = JSONArray()
            .put(address)
            .put(JSONObject().put("mint", usdtMint))
            .put(JSONObject().put("encoding", "jsonParsed"))
        val tokenJson = NetworkClient.postJsonRpc(rpcUrl, "getTokenAccountsByOwner", params)
        val accounts = tokenJson.optJSONObject("result")?.optJSONArray("value") ?: JSONArray()
        var totalUsdt = 0.0
        for (i in 0 until accounts.length()) {
            val acc = accounts.getJSONObject(i)
            val uiAmount = acc.optJSONObject("account")
                ?.optJSONObject("data")
                ?.optJSONObject("parsed")
                ?.optJSONObject("info")
                ?.optJSONObject("tokenAmount")
                ?.optDouble("uiAmount", 0.0) ?: 0.0
            totalUsdt += uiAmount
        }

        currentCoroutineContext().ensureActive()
        onProgress(0.75f, "Fetching Solana address signatures...")
        val sigParams = JSONArray().put(address).put(JSONObject().put("limit", 12))
        val sigJson = NetworkClient.postJsonRpc(rpcUrl, "getSignaturesForAddress", sigParams)
        val sigArr = sigJson.optJSONArray("result") ?: JSONArray()
        val records = mutableListOf<TransactionRecord>()
        for (i in 0 until sigArr.length()) {
            val item = sigArr.getJSONObject(i)
            records.add(
                TransactionRecord(
                    txHash = item.optString("signature"),
                    blockHeight = item.optLong("slot", -1L).takeIf { it > 0L },
                    timestampEpochSec = if (item.isNull("blockTime")) null else item.optLong("blockTime"),
                    direction = "SPL Activity",
                    confirmed = item.isNull("err")
                )
            )
        }
        onProgress(0.95f, "Finalizing SPL USDT audit...")
        return LiveScanResult(
            address = address,
            coin = CryptoCoin.USDT,
            networkLabel = "USDT (SPL Solana)",
            balanceCoin = totalUsdt,
            usdValue = totalUsdt * usdPrice,
            receivedTotalCoin = 0.0,
            spentTotalCoin = 0.0,
            feesPaidCoin = 0.0,
            txCount = records.size.toLong(),
            transactions = records,
            status = ScanStatus.VERIFIED,
            apiSource = "api.mainnet-beta.solana.com"
        )
    }

    private fun hexWeiToDecimal(hexWithoutPrefix: String, decimals: Int): Double {
        if (hexWithoutPrefix.isBlank() || hexWithoutPrefix == "0") return 0.0
        val bigInt = BigInteger(hexWithoutPrefix, 16)
        val divisor = BigDecimal.TEN.pow(decimals)
        return BigDecimal(bigInt).divide(divisor, MathContext.DECIMAL64).toDouble()
    }
}

data class CoinMarketDataAccessor(val priceUsd: Double)
