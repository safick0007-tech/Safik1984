package com.example.data

import com.example.engine.BrowserProfile
import com.example.engine.ColorSchemeEmulation
import com.example.engine.EmulationViewport
import com.example.engine.InterceptorRuleType
import com.example.engine.TransportMode
import kotlinx.coroutines.flow.Flow

class ObscuraRepository(
    private val dao: ObscuraDao,
    private val settingsStore: ObscuraSettingsStore
) {
    val settings: Flow<ObscuraSettings> = settingsStore.settingsFlow
    val cookies: Flow<List<CookieEntity>> = dao.observeCookies()
    val history: Flow<List<HistoryEntity>> = dao.observeHistory()
    val extractedItems: Flow<List<ExtractedItemEntity>> = dao.observeExtractedItems()
    val interceptorRules: Flow<List<InterceptorRuleEntity>> = dao.observeInterceptorRules()

    suspend fun setStealthMode(enabled: Boolean) = settingsStore.setStealthMode(enabled)
    suspend fun setAdBlock(enabled: Boolean) = settingsStore.setAdBlock(enabled)
    suspend fun setObeyRobots(enabled: Boolean) = settingsStore.setObeyRobots(enabled)
    suspend fun setProfile(profile: BrowserProfile) = settingsStore.setProfile(profile)
    suspend fun setTransportMode(mode: TransportMode) = settingsStore.setTransportMode(mode)
    suspend fun setCustomServerUrl(url: String) = settingsStore.setCustomServerUrl(url)
    suspend fun setEmulationViewport(vp: EmulationViewport) = settingsStore.setEmulationViewport(vp)
    suspend fun setColorScheme(scheme: ColorSchemeEmulation) = settingsStore.setColorScheme(scheme)
    suspend fun setReducedMotion(reduced: Boolean) = settingsStore.setReducedMotion(reduced)

    suspend fun addCookie(domain: String, name: String, value: String, isSecure: Boolean, isHttpOnly: Boolean) {
        dao.insertCookie(
            CookieEntity(
                domain = domain.trim().ifBlank { "*" },
                name = name.trim(),
                value = value.trim(),
                isSecure = isSecure,
                isHttpOnly = isHttpOnly
            )
        )
    }

    suspend fun deleteCookie(id: Long) = dao.deleteCookie(id)
    suspend fun clearCookies() = dao.clearCookies()

    suspend fun recordHistory(url: String, title: String, source: String, statusCode: Int, blocked: Int) {
        dao.insertHistory(
            HistoryEntity(
                url = url,
                title = title,
                fetchSource = source,
                statusCode = statusCode,
                blockedTrackers = blocked
            )
        )
    }

    suspend fun clearHistory() = dao.clearHistory()

    suspend fun saveExtractedItem(url: String, title: String, format: String, content: String) {
        dao.insertExtractedItem(
            ExtractedItemEntity(
                url = url,
                title = title,
                format = format,
                content = content
            )
        )
    }

    suspend fun deleteExtractedItem(id: Long) = dao.deleteExtractedItem(id)
    suspend fun clearExtractedItems() = dao.clearExtractedItems()

    suspend fun addInterceptorRule(type: InterceptorRuleType, pattern: String, headerValue: String = "") {
        dao.insertInterceptorRule(
            InterceptorRuleEntity(
                type = type.name,
                pattern = pattern.trim(),
                headerValue = headerValue.trim(),
                isEnabled = true
            )
        )
    }

    suspend fun toggleInterceptorRule(id: Long, enabled: Boolean) = dao.toggleInterceptorRule(id, enabled)
    suspend fun deleteInterceptorRule(id: Long) = dao.deleteInterceptorRule(id)
}
