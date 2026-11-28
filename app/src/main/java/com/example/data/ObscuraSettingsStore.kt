package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.engine.BrowserProfile
import com.example.engine.ColorSchemeEmulation
import com.example.engine.EmulationConfig
import com.example.engine.EmulationViewport
import com.example.engine.TransportMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.obscuraPrefs by preferencesDataStore(name = "obscura_settings")

data class ObscuraSettings(
    val stealthModeEnabled: Boolean = true,
    val adBlockEnabled: Boolean = true,
    val obeyRobotsTxt: Boolean = false,
    val profile: BrowserProfile = BrowserProfile.ANDROID_MOBILE,
    val transportMode: TransportMode = TransportMode.AUTO_CORS_BYPASS,
    val customServerUrl: String = "",
    val emulation: EmulationConfig = EmulationConfig()
)

class ObscuraSettingsStore(private val context: Context) {

    private object Keys {
        val STEALTH_MODE = booleanPreferencesKey("stealth_mode")
        val AD_BLOCK = booleanPreferencesKey("ad_block")
        val OBEY_ROBOTS = booleanPreferencesKey("obey_robots")
        val PROFILE = stringPreferencesKey("browser_profile")
        val TRANSPORT = stringPreferencesKey("transport_mode")
        val CUSTOM_SERVER = stringPreferencesKey("custom_server_url")
        val VIEWPORT = stringPreferencesKey("emulation_viewport")
        val COLOR_SCHEME = stringPreferencesKey("emulation_color_scheme")
        val REDUCED_MOTION = booleanPreferencesKey("emulation_reduced_motion")
    }

    val settingsFlow: Flow<ObscuraSettings> = context.obscuraPrefs.data.map { prefs ->
        ObscuraSettings(
            stealthModeEnabled = prefs[Keys.STEALTH_MODE] ?: true,
            adBlockEnabled = prefs[Keys.AD_BLOCK] ?: true,
            obeyRobotsTxt = prefs[Keys.OBEY_ROBOTS] ?: false,
            profile = prefs[Keys.PROFILE]?.let { runCatching { BrowserProfile.valueOf(it) }.getOrNull() }
                ?: BrowserProfile.ANDROID_MOBILE,
            transportMode = prefs[Keys.TRANSPORT]?.let { runCatching { TransportMode.valueOf(it) }.getOrNull() }
                ?: TransportMode.AUTO_CORS_BYPASS,
            customServerUrl = prefs[Keys.CUSTOM_SERVER] ?: "",
            emulation = EmulationConfig(
                viewport = prefs[Keys.VIEWPORT]?.let { runCatching { EmulationViewport.valueOf(it) }.getOrNull() }
                    ?: EmulationViewport.MOBILE,
                colorScheme = prefs[Keys.COLOR_SCHEME]?.let { runCatching { ColorSchemeEmulation.valueOf(it) }.getOrNull() }
                    ?: ColorSchemeEmulation.DARK,
                reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false
            )
        )
    }

    suspend fun setStealthMode(enabled: Boolean) {
        context.obscuraPrefs.edit { it[Keys.STEALTH_MODE] = enabled }
    }

    suspend fun setAdBlock(enabled: Boolean) {
        context.obscuraPrefs.edit { it[Keys.AD_BLOCK] = enabled }
    }

    suspend fun setObeyRobots(enabled: Boolean) {
        context.obscuraPrefs.edit { it[Keys.OBEY_ROBOTS] = enabled }
    }

    suspend fun setProfile(profile: BrowserProfile) {
        context.obscuraPrefs.edit { it[Keys.PROFILE] = profile.name }
    }

    suspend fun setTransportMode(mode: TransportMode) {
        context.obscuraPrefs.edit { it[Keys.TRANSPORT] = mode.name }
    }

    suspend fun setCustomServerUrl(url: String) {
        context.obscuraPrefs.edit { it[Keys.CUSTOM_SERVER] = url.trim() }
    }

    suspend fun setEmulationViewport(vp: EmulationViewport) {
        context.obscuraPrefs.edit { it[Keys.VIEWPORT] = vp.name }
    }

    suspend fun setColorScheme(scheme: ColorSchemeEmulation) {
        context.obscuraPrefs.edit { it[Keys.COLOR_SCHEME] = scheme.name }
    }

    suspend fun setReducedMotion(reduced: Boolean) {
        context.obscuraPrefs.edit { it[Keys.REDUCED_MOTION] = reduced }
    }
}
