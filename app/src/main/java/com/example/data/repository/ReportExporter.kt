package com.example.data.repository

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.model.LiveScanResult
import com.example.model.MiningTelemetry
import com.example.model.WalletInvestigation
import java.io.File

object ReportExporter {

    fun buildInvestigationReport(investigation: WalletInvestigation): String = buildString {
        appendLine("====================================================")
        appendLine("INFINITY CRYPTO HUNTER V1.0 — VERIFIED AUDIT REPORT")
        appendLine("====================================================")
        appendLine("Blockchain : ${investigation.blockchain} (${investigation.networkLabel})")
        appendLine("Address    : ${investigation.address}")
        appendLine("Status     : ${investigation.status}")
        appendLine("Balance    : ${FormatUtils.formatCoinAmount(investigation.balanceCoin, investigation.blockchain)}")
        appendLine("Est. Value : ${FormatUtils.formatUsd(investigation.usdValue)}")
        appendLine("Received   : ${FormatUtils.formatCoinAmount(investigation.receivedTotalCoin, investigation.blockchain)}")
        appendLine("Spent      : ${FormatUtils.formatCoinAmount(investigation.spentTotalCoin, investigation.blockchain)}")
        appendLine("Fees Paid  : ${FormatUtils.formatCoinAmount(investigation.feesPaidCoin, investigation.blockchain)}")
        appendLine("Tx Count   : ${investigation.txCount}")
        val ts = (investigation.updatedAt ?: investigation.createdAt)?.toDate()?.time
            ?: System.currentTimeMillis()
        appendLine("Timestamp  : ${FormatUtils.formatEpochMillis(ts)}")
        if (!investigation.notes.isNullOrBlank()) {
            appendLine("Notes      : ${investigation.notes}")
        }
        appendLine("----------------------------------------------------")
        appendLine("Verified Transaction Hashes (${investigation.recentTxHashes.size}):")
        if (investigation.recentTxHashes.isEmpty()) {
            appendLine("  (No recent transactions recorded)")
        } else {
            investigation.recentTxHashes.forEachIndexed { idx, hash ->
                appendLine("  ${idx + 1}. $hash")
            }
        }
        appendLine("====================================================")
        appendLine("Read-only public ledger report. No private keys accessed.")
    }

    fun buildLiveScanReport(result: LiveScanResult): String = buildString {
        appendLine("====================================================")
        appendLine("INFINITY CRYPTO HUNTER V1.0 — LIVE SCAN REPORT")
        appendLine("====================================================")
        appendLine("Blockchain : ${result.coin.symbol} (${result.networkLabel})")
        appendLine("Address    : ${result.address}")
        appendLine("API Source : ${result.apiSource}")
        appendLine("Status     : ${result.status.name}")
        appendLine("Balance    : ${FormatUtils.formatCoinAmount(result.balanceCoin, result.coin.symbol)}")
        appendLine("Est. Value : ${FormatUtils.formatUsd(result.usdValue)}")
        appendLine("Received   : ${FormatUtils.formatCoinAmount(result.receivedTotalCoin, result.coin.symbol)}")
        appendLine("Spent      : ${FormatUtils.formatCoinAmount(result.spentTotalCoin, result.coin.symbol)}")
        appendLine("Fees Paid  : ${FormatUtils.formatCoinAmount(result.feesPaidCoin, result.coin.symbol)}")
        appendLine("Tx Count   : ${result.txCount}")
        appendLine("Scanned At : ${FormatUtils.formatEpochMillis(result.scannedAtEpochMs)}")
        appendLine("----------------------------------------------------")
        appendLine("Verified Transaction Hashes (${result.transactions.size}):")
        if (result.transactions.isEmpty()) {
            appendLine("  (No transactions returned for this address)")
        } else {
            result.transactions.forEachIndexed { idx, tx ->
                appendLine("  ${idx + 1}. ${tx.txHash} [${tx.direction}]")
            }
        }
        appendLine("====================================================")
    }

    fun buildPortfolioSummaryReport(
        investigations: List<WalletInvestigation>,
        miningTelemetry: MiningTelemetry
    ): String = buildString {
        val totalWorth = investigations.sumOf { it.usdValue }
        appendLine("====================================================")
        appendLine("INFINITY CRYPTO HUNTER V1.0 — PORTFOLIO AUDIT")
        appendLine("====================================================")
        appendLine("Generated          : ${FormatUtils.formatEpochMillis(System.currentTimeMillis())}")
        appendLine("Wallets Checked    : ${investigations.size}")
        appendLine("Total Net Worth    : ${FormatUtils.formatUsd(totalWorth)}")
        appendLine("Mining Pool Status : ${miningTelemetry.connectionStatus.label} (${miningTelemetry.poolOrHardwareName})")
        appendLine("Mining Hash Rate   : ${FormatUtils.formatHashRate(miningTelemetry.hashRateHs)}")
        appendLine("----------------------------------------------------")
        if (investigations.isEmpty()) {
            appendLine("No saved wallet investigations yet.")
        } else {
            investigations.forEachIndexed { idx, item ->
                appendLine(
                    "${idx + 1}. [${item.blockchain}] ${item.address} -> " +
                        "${FormatUtils.formatCoinAmount(item.balanceCoin, item.blockchain)} " +
                        "(${FormatUtils.formatUsd(item.usdValue)}) | Txs: ${item.txCount}"
                )
            }
        }
        appendLine("====================================================")
    }

    fun exportReportToFile(
        context: Context,
        fileNamePrefix: String,
        reportBody: String
    ): File {
        val reportsDir = File(context.filesDir, "reports").apply { mkdirs() }
        val safePrefix = fileNamePrefix
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .trim('_')
            .ifBlank { "crypto_hunter_report" }
            .take(40)
        val targetFile = File(reportsDir, "${safePrefix}_${System.currentTimeMillis()}.txt")
        val canonicalBase = reportsDir.canonicalPath
        val canonicalTarget = targetFile.canonicalPath
        require(canonicalTarget.startsWith(canonicalBase + File.separator)) {
            "Invalid export file path."
        }
        targetFile.writeText(reportBody, Charsets.UTF_8)
        return targetFile
    }

    fun shareTextReport(context: Context, title: String, reportBody: String): File {
        val exportedFile = exportReportToFile(context, title, reportBody)
        val uri = runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                exportedFile
            )
        }.getOrNull()

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = if (uri != null) "text/plain" else "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, reportBody)
            if (uri != null) {
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val chooser = Intent.createChooser(intent, "Export Investigation Report")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
        return exportedFile
    }
}
