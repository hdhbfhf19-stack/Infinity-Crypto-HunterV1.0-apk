package com.example.data.repository

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FormatUtils {
    private val usdFormat = NumberFormat.getCurrencyInstance(Locale.US).apply {
        maximumFractionDigits = 2
        minimumFractionDigits = 2
    }

    private val usdPreciseFormat = NumberFormat.getCurrencyInstance(Locale.US).apply {
        maximumFractionDigits = 4
        minimumFractionDigits = 2
    }

    fun formatUsd(amount: Double): String {
        return if (amount > 0.0 && amount < 1.0) usdPreciseFormat.format(amount)
        else usdFormat.format(amount)
    }

    fun formatCoinAmount(amount: Double, symbol: String): String {
        val formatted = when {
            amount == 0.0 -> "0.00"
            amount < 0.0001 -> String.format(Locale.US, "%.8f", amount).trimEnd('0').trimEnd('.')
            amount < 1.0 -> String.format(Locale.US, "%.6f", amount).trimEnd('0').trimEnd('.')
            else -> String.format(Locale.US, "%,.4f", amount).trimEnd('0').trimEnd('.')
        }
        return "$formatted $symbol"
    }

    fun formatHashRate(hashRateHs: Double): String {
        if (hashRateHs <= 0.0) return "0 H/s"
        return when {
            hashRateHs >= 1e18 -> String.format(Locale.US, "%.2f EH/s", hashRateHs / 1e18)
            hashRateHs >= 1e15 -> String.format(Locale.US, "%.2f PH/s", hashRateHs / 1e15)
            hashRateHs >= 1e12 -> String.format(Locale.US, "%.2f TH/s", hashRateHs / 1e12)
            hashRateHs >= 1e9 -> String.format(Locale.US, "%.2f GH/s", hashRateHs / 1e9)
            hashRateHs >= 1e6 -> String.format(Locale.US, "%.2f MH/s", hashRateHs / 1e6)
            hashRateHs >= 1e3 -> String.format(Locale.US, "%.2f KH/s", hashRateHs / 1e3)
            else -> String.format(Locale.US, "%.1f H/s", hashRateHs)
        }
    }

    fun formatCompactAddress(address: String): String {
        if (address.length <= 16) return address
        return "${address.take(8)}...${address.takeLast(6)}"
    }

    fun formatCompactHash(hash: String): String {
        if (hash.length <= 18) return hash
        return "${hash.take(10)}...${hash.takeLast(8)}"
    }

    fun formatEpochMillis(epochMs: Long): String {
        val sdf = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.US)
        return sdf.format(Date(epochMs))
    }

    fun formatEpochSeconds(epochSec: Long): String {
        val sdf = SimpleDateFormat("MMM dd, HH:mm", Locale.US)
        return sdf.format(Date(epochSec * 1000L))
    }
}
