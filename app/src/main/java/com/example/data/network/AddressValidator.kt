package com.example.data.network

import com.example.model.CryptoCoin
import com.example.model.UsdtNetwork

sealed interface AddressValidationResult {
    data class Valid(
        val normalizedAddress: String,
        val inferredUsdtNetwork: UsdtNetwork? = null
    ) : AddressValidationResult

    data class Invalid(val reason: String) : AddressValidationResult
}

object AddressValidator {

    private val btcLegacyOrP2shRegex = Regex("^[13][a-km-zA-HJ-NP-Z1-9]{25,34}$")
    private val btcBech32Regex = Regex("^(bc1)[0-9a-z]{25,87}$", RegexOption.IGNORE_CASE)
    private val ltcLegacyRegex = Regex("^[LM3][a-km-zA-HJ-NP-Z1-9]{26,34}$")
    private val ltcBech32Regex = Regex("^(ltc1)[0-9a-z]{25,87}$", RegexOption.IGNORE_CASE)
    private val evmRegex = Regex("^0x[a-fA-F0-9]{40}$")
    private val solanaBase58Regex = Regex("^[1-9A-HJ-NP-Za-km-z]{32,44}$")

    fun validate(rawAddress: String, coin: CryptoCoin, usdtNetwork: UsdtNetwork = UsdtNetwork.ERC20_ETH): AddressValidationResult {
        val address = rawAddress.trim()
        if (address.isEmpty()) {
            return AddressValidationResult.Invalid("Please enter a public wallet address.")
        }
        // Reject obvious private key / WIF / seed phrase patterns so users never enter secrets
        val wordCount = address.split(Regex("\\s+")).size
        if (wordCount >= 12) {
            return AddressValidationResult.Invalid(
                "Security alert: Never enter recovery seed phrases. Only public wallet addresses are supported."
            )
        }
        if (address.contains(" ")) {
            return AddressValidationResult.Invalid("Wallet address must not contain spaces.")
        }

        return when (coin) {
            CryptoCoin.BTC -> {
                if (btcLegacyOrP2shRegex.matches(address) || btcBech32Regex.matches(address)) {
                    AddressValidationResult.Valid(address)
                } else {
                    AddressValidationResult.Invalid(
                        "Invalid Bitcoin address. Expected Legacy (1...), P2SH (3...), or Bech32 (bc1...)."
                    )
                }
            }
            CryptoCoin.LTC -> {
                if (ltcLegacyRegex.matches(address) || ltcBech32Regex.matches(address)) {
                    AddressValidationResult.Valid(address)
                } else {
                    AddressValidationResult.Invalid(
                        "Invalid Litecoin address. Expected L..., M..., 3..., or ltc1..."
                    )
                }
            }
            CryptoCoin.ETH, CryptoCoin.BNB -> {
                if (evmRegex.matches(address)) {
                    AddressValidationResult.Valid(address)
                } else {
                    AddressValidationResult.Invalid(
                        "Invalid ${coin.displayName} address. Expected 42-character hex starting with 0x."
                    )
                }
            }
            CryptoCoin.SOL -> {
                if (solanaBase58Regex.matches(address) && !address.startsWith("0x")) {
                    AddressValidationResult.Valid(address)
                } else {
                    AddressValidationResult.Invalid(
                        "Invalid Solana address. Expected 32-44 Base58 characters."
                    )
                }
            }
            CryptoCoin.USDT -> {
                when (usdtNetwork) {
                    UsdtNetwork.ERC20_ETH, UsdtNetwork.BEP20_BSC -> {
                        if (evmRegex.matches(address)) {
                            AddressValidationResult.Valid(address, usdtNetwork)
                        } else {
                            AddressValidationResult.Invalid(
                                "Invalid ${usdtNetwork.label} address. Expected 42-character 0x address."
                            )
                        }
                    }
                    UsdtNetwork.SPL_SOL -> {
                        if (solanaBase58Regex.matches(address) && !address.startsWith("0x")) {
                            AddressValidationResult.Valid(address, UsdtNetwork.SPL_SOL)
                        } else {
                            AddressValidationResult.Invalid(
                                "Invalid SPL USDT address. Expected Solana Base58 address."
                            )
                        }
                    }
                }
            }
        }
    }

    fun detectProbableCoin(rawAddress: String): CryptoCoin? {
        val addr = rawAddress.trim()
        return when {
            btcBech32Regex.matches(addr) || btcLegacyOrP2shRegex.matches(addr) -> CryptoCoin.BTC
            ltcBech32Regex.matches(addr) || ltcLegacyRegex.matches(addr) -> CryptoCoin.LTC
            evmRegex.matches(addr) -> CryptoCoin.ETH
            solanaBase58Regex.matches(addr) -> CryptoCoin.SOL
            else -> null
        }
    }
}
