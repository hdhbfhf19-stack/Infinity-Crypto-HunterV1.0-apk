package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppSettings
import com.example.model.AppThemeMode
import com.example.model.UsdtNetwork
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cryptoHunterDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "crypto_hunter_prefs"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_SAVE_INVESTIGATIONS = booleanPreferencesKey("auto_save_investigations")
        val DEFAULT_POLLING_SEC = intPreferencesKey("default_polling_sec")
        val DEFAULT_USDT_NETWORK = stringPreferencesKey("default_usdt_network")
        // Local-only optional pool read-only bearer token (never synced to Firestore)
        val LOCAL_MINING_TOKEN = stringPreferencesKey("local_mining_token")
    }

    val settingsFlow: Flow<AppSettings> = context.cryptoHunterDataStore.data.map { prefs ->
        AppSettings(
            themeMode = AppThemeMode.fromName(prefs[Keys.THEME_MODE] ?: AppThemeMode.DARK_NAVY.name),
            autoSaveInvestigations = prefs[Keys.AUTO_SAVE_INVESTIGATIONS] ?: true,
            defaultPollingIntervalSec = (prefs[Keys.DEFAULT_POLLING_SEC] ?: 30).coerceIn(5, 3600),
            defaultUsdtNetwork = UsdtNetwork.fromName(
                prefs[Keys.DEFAULT_USDT_NETWORK] ?: UsdtNetwork.ERC20_ETH.name
            )
        )
    }

    val localMiningTokenFlow: Flow<String> = context.cryptoHunterDataStore.data.map { prefs ->
        prefs[Keys.LOCAL_MINING_TOKEN].orEmpty()
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.cryptoHunterDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAutoSaveInvestigations(enabled: Boolean) {
        context.cryptoHunterDataStore.edit { it[Keys.AUTO_SAVE_INVESTIGATIONS] = enabled }
    }

    suspend fun setDefaultPollingIntervalSec(seconds: Int) {
        context.cryptoHunterDataStore.edit {
            it[Keys.DEFAULT_POLLING_SEC] = seconds.coerceIn(5, 3600)
        }
    }

    suspend fun setDefaultUsdtNetwork(network: UsdtNetwork) {
        context.cryptoHunterDataStore.edit { it[Keys.DEFAULT_USDT_NETWORK] = network.name }
    }

    suspend fun setLocalMiningToken(token: String) {
        context.cryptoHunterDataStore.edit {
            val cleaned = token.trim()
            if (cleaned.isEmpty()) it.remove(Keys.LOCAL_MINING_TOKEN)
            else it[Keys.LOCAL_MINING_TOKEN] = cleaned
        }
    }
}
