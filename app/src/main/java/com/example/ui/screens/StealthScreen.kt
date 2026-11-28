package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.engine.InterceptorRuleType
import com.example.engine.TransportMode
import com.example.ui.components.SectionHeader
import com.example.ui.components.TacticalBadge
import com.example.ui.components.TacticalCard
import com.example.ui.theme.*

private enum class StealthSubTab(val label: String) {
    SHIELD_NET("Shield & Net"),
    INTERCEPTOR("Interceptor"),
    VAULT("Vault & Cookies")
}

private enum class VaultTab(val label: String) {
    COOKIES("Cookies"),
    HISTORY("History"),
    EXTRACTED("Saved Data")
}

@Composable
fun StealthScreen(
    settings: ObscuraSettings,
    interceptorRules: List<InterceptorRuleEntity>,
    cookies: List<CookieEntity>,
    history: List<HistoryEntity>,
    extractedVault: List<ExtractedItemEntity>,
    onToggleStealth: (Boolean) -> Unit,
    onToggleAdBlock: (Boolean) -> Unit,
    onToggleRobots: (Boolean) -> Unit,
    onSelectTransport: (TransportMode) -> Unit,
    onCustomServerUrlChange: (String) -> Unit,
    onTestSsrfUrl: (String) -> Unit,
    onAddRule: (InterceptorRuleType, String, String) -> Unit,
    onToggleRule: (Long, Boolean) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onAddCookie: (String, String, String, Boolean, Boolean) -> Unit,
    onDeleteCookie: (Long) -> Unit,
    onClearCookies: () -> Unit,
    onExportCookiesJson: () -> Unit,
    onOpenHistoryUrl: (String) -> Unit,
    onClearHistory: () -> Unit,
    onCopyVaultItem: (String, String) -> Unit,
    onDeleteVaultItem: (Long) -> Unit,
    onClearVault: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeSubTab by remember { mutableStateOf(StealthSubTab.SHIELD_NET) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeader(
            title = "Stealth, Network & Storage",
            moduleTag = "obscura-net",
            icon = Icons.Default.Security
        )

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            StealthSubTab.entries.forEachIndexed { idx, tab ->
                SegmentedButton(
                    selected = activeSubTab == tab,
                    onClick = { activeSubTab = tab },
                    shape = SegmentedButtonDefaults.itemShape(idx, StealthSubTab.entries.size),
                    modifier = Modifier.testTag("stealth_tab_${tab.name.lowercase()}")
                ) {
                    Text(tab.label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }

        when (activeSubTab) {
            StealthSubTab.SHIELD_NET -> ShieldAndTransportPane(
                settings = settings,
                onToggleStealth = onToggleStealth,
                onToggleAdBlock = onToggleAdBlock,
                onToggleRobots = onToggleRobots,
                onSelectTransport = onSelectTransport,
                onCustomServerUrlChange = onCustomServerUrlChange,
                onTestSsrfUrl = onTestSsrfUrl
            )

            StealthSubTab.INTERCEPTOR -> InterceptorPane(
                rules = interceptorRules,
                onAddRule = onAddRule,
                onToggleRule = onToggleRule,
                onDeleteRule = onDeleteRule
            )

            StealthSubTab.VAULT -> VaultAndCookiesPane(
                cookies = cookies,
                history = history,
                extractedVault = extractedVault,
                onAddCookie = onAddCookie,
                onDeleteCookie = onDeleteCookie,
                onClearCookies = onClearCookies,
                onExportCookiesJson = onExportCookiesJson,
                onOpenHistoryUrl = onOpenHistoryUrl,
                onClearHistory = onClearHistory,
                onCopyVaultItem = onCopyVaultItem,
                onDeleteVaultItem = onDeleteVaultItem,
                onClearVault = onClearVault
            )
        }
    }
}

@Composable
private fun ShieldAndTransportPane(
    settings: ObscuraSettings,
    onToggleStealth: (Boolean) -> Unit,
    onToggleAdBlock: (Boolean) -> Unit,
    onToggleRobots: (Boolean) -> Unit,
    onSelectTransport: (TransportMode) -> Unit,
    onCustomServerUrlChange: (String) -> Unit,
    onTestSsrfUrl: (String) -> Unit
) {
    var serverDraft by remember(settings.customServerUrl) { mutableStateOf(settings.customServerUrl) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            TacticalCard(modifier = Modifier.fillMaxWidth()) {
                SectionHeader("Active Privacy Shields", "obscura-net", Icons.Default.Shield)
                Spacer(Modifier.height(10.dp))

                ToggleSettingRow(
                    title = "Stealth Mode",
                    subtitle = "User-Agent, Sec-CH-UA & browser fingerprint spoofing",
                    checked = settings.stealthModeEnabled,
                    onCheckedChange = onToggleStealth,
                    tag = "toggle_stealth_mode"
                )
                HorizontalDivider(color = ObsidianBorderSubtle, modifier = Modifier.padding(vertical = 8.dp))
                ToggleSettingRow(
                    title = "Ad & Tracker Blocklist",
                    subtitle = "Strips doubleclick, googlesyndication, GA, pixels & ad slots",
                    checked = settings.adBlockEnabled,
                    onCheckedChange = onToggleAdBlock,
                    tag = "toggle_adblock"
                )
                HorizontalDivider(color = ObsidianBorderSubtle, modifier = Modifier.padding(vertical = 8.dp))
                ToggleSettingRow(
                    title = "Obey robots.txt",
                    subtitle = "Checks origin /robots.txt Disallow rules before fetching",
                    checked = settings.obeyRobotsTxt,
                    onCheckedChange = onToggleRobots,
                    tag = "toggle_robots_txt"
                )
            }
        }

        item {
            TacticalCard(modifier = Modifier.fillMaxWidth()) {
                SectionHeader("Proxy & Transport Config", "transport", Icons.Default.Hub)
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TransportMode.entries.forEach { mode ->
                        val selected = settings.transportMode == mode
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) TacticalCyanContainer else ObsidianCanvas,
                            border = BorderStroke(1.dp, if (selected) TacticalCyan else ObsidianBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectTransport(mode) }
                                .testTag("transport_mode_${mode.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mode.label, style = MaterialTheme.typography.titleSmall, color = if (selected) TacticalCyan else TextPrimaryDark)
                                    Text(mode.subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondaryDark)
                                }
                                RadioButton(selected = selected, onClick = { onSelectTransport(mode) })
                            }
                        }
                    }

                    if (settings.transportMode == TransportMode.CUSTOM_SERVER) {
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = serverDraft,
                                onValueChange = { serverDraft = it },
                                modifier = Modifier.weight(1f).testTag("custom_server_url_input"),
                                label = { Text("Obscura CDP/MCP Proxy URL") },
                                placeholder = { Text("https://your-obscura-node.example/fetch") },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp)
                            )
                            Button(onClick = { onCustomServerUrlChange(serverDraft) }) {
                                Text("Save")
                            }
                        }
                    }
                }
            }
        }

        item {
            TacticalCard(modifier = Modifier.fillMaxWidth(), borderColor = TacticalCrimson.copy(alpha = 0.45f)) {
                SectionHeader("SSRF Guard Verification", "obscura-ssrf", Icons.Default.GppGood)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Tap any restricted internal target below to verify live SSRF interception:",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondaryDark
                )
                Spacer(Modifier.height(8.dp))
                val probes = listOf("http://127.0.0.1:8080", "http://192.168.1.1", "http://10.0.0.1/admin", "file:///etc/passwd")
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    probes.forEach { probe ->
                        AssistChip(
                            onClick = { onTestSsrfUrl(probe) },
                            label = { Text(probe, style = MaterialTheme.typography.labelSmall, color = TacticalCrimson) },
                            border = BorderStroke(1.dp, TacticalCrimson.copy(alpha = 0.45f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondaryDark)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun InterceptorPane(
    rules: List<InterceptorRuleEntity>,
    onAddRule: (InterceptorRuleType, String, String) -> Unit,
    onToggleRule: (Long, Boolean) -> Unit,
    onDeleteRule: (Long) -> Unit
) {
    var selectedType by remember { mutableStateOf(InterceptorRuleType.BLOCK_DOMAIN) }
    var pattern by remember { mutableStateOf("") }
    var headerValue by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TacticalCard(modifier = Modifier.fillMaxWidth()) {
            SectionHeader("Request Interceptor Builder", "interceptor.rs", Icons.Default.FilterAlt)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                InterceptorRuleType.entries.forEach { t ->
                    FilterChip(
                        selected = selectedType == t,
                        onClick = { selectedType = t },
                        label = { Text(t.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = pattern,
                onValueChange = { pattern = it },
                modifier = Modifier.fillMaxWidth().testTag("interceptor_pattern_input"),
                label = {
                    Text(
                        when (selectedType) {
                            InterceptorRuleType.BLOCK_DOMAIN -> "Domain to block (e.g. doubleclick.net)"
                            InterceptorRuleType.BLOCK_KEYWORD -> "URL / DOM keyword to block"
                            InterceptorRuleType.ADD_HEADER -> "Header Name (e.g. X-Obscura-Trace)"
                        }
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(10.dp)
            )
            if (selectedType == InterceptorRuleType.ADD_HEADER) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = headerValue,
                    onValueChange = { headerValue = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Header Value") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    if (pattern.isNotBlank()) {
                        onAddRule(selectedType, pattern, headerValue)
                        pattern = ""
                        headerValue = ""
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("interceptor_add_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Interceptor Rule")
            }
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (rules.isEmpty()) {
                item {
                    TacticalCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "No custom interceptor rules yet. Built-in tracker blocklist remains active whenever Ad-Block is enabled.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondaryDark
                        )
                    }
                }
            } else {
                items(rules, key = { it.id }) { rule ->
                    TacticalCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                TacticalBadge(
                                    rule.type,
                                    if (rule.type == InterceptorRuleType.ADD_HEADER.name) TacticalCyan else TacticalCrimson
                                )
                                Text(
                                    text = if (rule.headerValue.isNotBlank()) "${rule.pattern}: ${rule.headerValue}" else rule.pattern,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            Switch(checked = rule.isEnabled, onCheckedChange = { onToggleRule(rule.id, it) })
                            IconButton(onClick = { onDeleteRule(rule.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete Rule", tint = TextSecondaryDark)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultAndCookiesPane(
    cookies: List<CookieEntity>,
    history: List<HistoryEntity>,
    extractedVault: List<ExtractedItemEntity>,
    onAddCookie: (String, String, String, Boolean, Boolean) -> Unit,
    onDeleteCookie: (Long) -> Unit,
    onClearCookies: () -> Unit,
    onExportCookiesJson: () -> Unit,
    onOpenHistoryUrl: (String) -> Unit,
    onClearHistory: () -> Unit,
    onCopyVaultItem: (String, String) -> Unit,
    onDeleteVaultItem: (Long) -> Unit,
    onClearVault: () -> Unit
) {
    var selectedVaultTab by remember { mutableStateOf(VaultTab.COOKIES) }
    var cookieDomain by remember { mutableStateOf("") }
    var cookieName by remember { mutableStateOf("") }
    var cookieValue by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VaultTab.entries.forEach { tab ->
                val count = when (tab) {
                    VaultTab.COOKIES -> cookies.size
                    VaultTab.HISTORY -> history.size
                    VaultTab.EXTRACTED -> extractedVault.size
                }
                FilterChip(
                    selected = selectedVaultTab == tab,
                    onClick = { selectedVaultTab = tab },
                    label = { Text("${tab.label} ($count)", style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        when (selectedVaultTab) {
            VaultTab.COOKIES -> {
                TacticalCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Cookie Vault (cookies.rs)", style = MaterialTheme.typography.titleSmall, color = TacticalCyan)
                        Row {
                            TextButton(onClick = onExportCookiesJson) { Text("Export JSON") }
                            if (cookies.isNotEmpty()) {
                                TextButton(onClick = onClearCookies) { Text("Clear", color = TacticalCrimson) }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = cookieDomain,
                            onValueChange = { cookieDomain = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("Domain (*)") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall
                        )
                        OutlinedTextField(
                            value = cookieName,
                            onValueChange = { cookieName = it },
                            modifier = Modifier.weight(1f).testTag("cookie_name_input"),
                            placeholder = { Text("Name") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = cookieValue,
                            onValueChange = { cookieValue = it },
                            modifier = Modifier.weight(1f).testTag("cookie_value_input"),
                            placeholder = { Text("Cookie Value") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall
                        )
                        Button(
                            onClick = {
                                if (cookieName.isNotBlank()) {
                                    onAddCookie(cookieDomain.ifBlank { "*" }, cookieName, cookieValue, true, false)
                                    cookieName = ""
                                    cookieValue = ""
                                }
                            },
                            modifier = Modifier.testTag("add_cookie_button")
                        ) {
                            Text("Add")
                        }
                    }
                }

                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(cookies, key = { it.id }) { c ->
                        TacticalCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${c.name}=${c.value}", style = MaterialTheme.typography.labelMedium, color = TacticalEmerald, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("domain: ${c.domain} · path: ${c.path}", style = MaterialTheme.typography.labelSmall, color = TextSecondaryDark)
                                }
                                IconButton(onClick = { onDeleteCookie(c.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete Cookie", tint = TextSecondaryDark)
                                }
                            }
                        }
                    }
                }
            }

            VaultTab.HISTORY -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (history.isNotEmpty()) {
                        TextButton(onClick = onClearHistory) { Text("Clear History", color = TacticalCrimson) }
                    }
                }
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(history, key = { it.id }) { h ->
                        TacticalCard(modifier = Modifier.fillMaxWidth().clickable { onOpenHistoryUrl(h.url) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(h.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(h.url, style = MaterialTheme.typography.labelSmall, color = TacticalCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${h.fetchSource} · HTTP ${h.statusCode} · ${h.blockedTrackers} blocked", style = MaterialTheme.typography.labelSmall, color = TextMutedDark)
                                }
                                Icon(Icons.Default.NorthEast, contentDescription = "Open URL", tint = TacticalCyan, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            VaultTab.EXTRACTED -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (extractedVault.isNotEmpty()) {
                        TextButton(onClick = onClearVault) { Text("Clear Vault", color = TacticalCrimson) }
                    }
                }
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(extractedVault, key = { it.id }) { item ->
                        TacticalCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    TacticalBadge(item.format, TacticalEmerald)
                                    Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Row {
                                    IconButton(onClick = { onCopyVaultItem(item.title, item.content) }, modifier = Modifier.size(34.dp)) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy Saved Item", modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(onClick = { onDeleteVaultItem(item.id) }, modifier = Modifier.size(34.dp)) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete Saved Item", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            Text(item.content.take(240), style = MaterialTheme.typography.labelSmall, color = TextSecondaryDark, maxLines = 4, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
