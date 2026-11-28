package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.ObscuraSettings
import com.example.engine.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.ObscuraUiState

@Composable
fun BrowserScreen(
    uiState: ObscuraUiState,
    settings: ObscuraSettings,
    onAddressChange: (String) -> Unit,
    onNavigate: (String) -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onProfileChange: (BrowserProfile) -> Unit,
    onViewportModeChange: (ViewportMode) -> Unit,
    onEmulationViewportChange: (EmulationViewport) -> Unit,
    onColorSchemeChange: (ColorSchemeEmulation) -> Unit,
    onReducedMotionChange: (Boolean) -> Unit,
    onToggleLiveMonitor: () -> Unit,
    onCaptureSnapshot: () -> Unit,
    onExportPdf: () -> Unit,
    onWebViewCreated: (WebView?) -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    var profileMenuExpanded by remember { mutableStateOf(false) }
    var emulationBarVisible by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Tactical Address Bar + Nav Controls + Profile Switcher
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ObsidianSurface,
            border = BorderStroke(1.dp, ObsidianBorder)
        ) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        enabled = uiState.canGoBack,
                        modifier = Modifier.size(34.dp).testTag("browser_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onForward,
                        enabled = uiState.canGoForward,
                        modifier = Modifier.size(34.dp).testTag("browser_forward_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onReload,
                        enabled = uiState.activePage != null || uiState.addressInput.isNotBlank(),
                        modifier = Modifier.size(34.dp).testTag("browser_reload_button")
                    ) {
                        if (uiState.isLoadingPage) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = TacticalCyan)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Reload", modifier = Modifier.size(18.dp))
                        }
                    }

                    OutlinedTextField(
                        value = uiState.addressInput,
                        onValueChange = onAddressChange,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("address_bar_input"),
                        placeholder = {
                            Text(
                                "Enter URL (auto-HTTPS)...",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.labelMedium,
                        shape = RoundedCornerShape(10.dp),
                        leadingIcon = {
                            Icon(
                                imageVector = if (settings.stealthModeEnabled) Icons.Default.Shield else Icons.Default.Lock,
                                contentDescription = "Stealth Shield",
                                tint = if (settings.stealthModeEnabled) TacticalEmerald else TacticalCyan,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TacticalCyan,
                            unfocusedBorderColor = ObsidianBorder,
                            focusedContainerColor = ObsidianCanvas,
                            unfocusedContainerColor = ObsidianCanvas
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { onNavigate(uiState.addressInput) })
                    )

                    FilledIconButton(
                        onClick = { onNavigate(uiState.addressInput) },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = TacticalCyan,
                            contentColor = ObsidianCanvas
                        ),
                        modifier = Modifier.size(44.dp).testTag("address_go_button")
                    ) {
                        Icon(Icons.Default.TravelExplore, contentDescription = "Fetch URL", modifier = Modifier.size(20.dp))
                    }
                }

                // Controls strip: Viewport Mode, Profile Switcher, Emulation, Snapshot, PDF
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Dual Viewport Mode Pills
                    ViewportMode.entries.forEach { mode ->
                        val selected = uiState.viewportMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { onViewportModeChange(mode) },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (mode == ViewportMode.RENDERED_HTML) Icons.Default.Language else Icons.Default.Article,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TacticalCyanContainer,
                                selectedLabelColor = TacticalCyan,
                                selectedLeadingIconColor = TacticalCyan
                            ),
                            modifier = Modifier.testTag("viewport_mode_${mode.name.lowercase()}")
                        )
                    }

                    // Profile Switcher Dropdown
                    Box {
                        AssistChip(
                            onClick = { profileMenuExpanded = true },
                            label = { Text(settings.profile.shortLabel, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(Icons.Default.Devices, contentDescription = "Browser Profile", tint = TacticalEmerald, modifier = Modifier.size(14.dp))
                            },
                            trailingIcon = {
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("profile_switcher_button")
                        )
                        DropdownMenu(
                            expanded = profileMenuExpanded,
                            onDismissRequest = { profileMenuExpanded = false },
                            containerColor = ObsidianCard
                        ) {
                            BrowserProfile.entries.forEach { profile ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(profile.label, style = MaterialTheme.typography.labelLarge)
                                            Text(
                                                profile.userAgent.take(42) + "...",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondaryDark
                                            )
                                        }
                                    },
                                    trailingIcon = {
                                        if (settings.profile == profile) {
                                            Icon(Icons.Default.Check, contentDescription = null, tint = TacticalCyan)
                                        }
                                    },
                                    onClick = {
                                        onProfileChange(profile)
                                        profileMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    // Emulation Toggle
                    FilterChip(
                        selected = emulationBarVisible,
                        onClick = { emulationBarVisible = !emulationBarVisible },
                        label = { Text("Emulate", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        modifier = Modifier.testTag("emulation_toggle_button")
                    )

                    if (uiState.activePage != null) {
                        AssistChip(
                            onClick = onCaptureSnapshot,
                            label = { Text("PNG", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = { Icon(Icons.Default.PhotoCamera, contentDescription = "Snapshot PNG", modifier = Modifier.size(14.dp), tint = TacticalCyan) },
                            modifier = Modifier.testTag("browser_snapshot_button")
                        )
                        AssistChip(
                            onClick = onExportPdf,
                            label = { Text("PDF", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = "Save PDF", modifier = Modifier.size(14.dp), tint = TacticalAmber) },
                            modifier = Modifier.testTag("browser_pdf_button")
                        )
                    }
                }

                // Expandable Media & Device Emulation Bar (obscura-cdp/emulation)
                AnimatedVisibility(visible = emulationBarVisible) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ObsidianCanvas,
                        border = BorderStroke(1.dp, ObsidianBorder)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("CDP EMULATION", style = MaterialTheme.typography.labelMedium, color = TacticalCyan)
                                TacticalBadge("obscura-cdp/emulation", TacticalEmerald)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                EmulationViewport.entries.forEach { vp ->
                                    FilterChip(
                                        selected = settings.emulation.viewport == vp,
                                        onClick = { onEmulationViewportChange(vp) },
                                        label = { Text(vp.label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                                VerticalDivider(modifier = Modifier.height(20.dp))
                                ColorSchemeEmulation.entries.forEach { scheme ->
                                    FilterChip(
                                        selected = settings.emulation.colorScheme == scheme,
                                        onClick = { onColorSchemeChange(scheme) },
                                        label = { Text(scheme.label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                                VerticalDivider(modifier = Modifier.height(20.dp))
                                FilterChip(
                                    selected = settings.emulation.reducedMotion,
                                    onClick = { onReducedMotionChange(!settings.emulation.reducedMotion) },
                                    label = { Text("Reduced Motion", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Live Session Monitor Drawer (live-view.mjs)
        LiveSessionMonitorDrawer(
            logs = uiState.sessionLogs,
            expanded = uiState.isLiveMonitorExpanded,
            isLoading = uiState.isLoadingPage,
            onToggle = onToggleLiveMonitor
        )

        // Optional status/notice banner
        AnimatedVisibility(visible = uiState.bannerMessage != null) {
            uiState.bannerMessage?.let { msg ->
                val accent = if (uiState.bannerIsError) TacticalCrimson else TacticalEmerald
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = accent,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissBanner, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = accent, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // 3. Main Viewport Area (Command Deck Start Screen OR Rendered HTML / Stealth Reader)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val page = uiState.activePage
            if (page == null) {
                ObscuraCommandDeckStart(
                    settings = settings,
                    onQuickTargetClick = onNavigate
                )
            } else {
                val maxWidthMod = settings.emulation.viewport.maxWidthDp?.let {
                    Modifier.widthIn(max = it.dp).align(Alignment.TopCenter)
                } ?: Modifier.fillMaxWidth()

                if (uiState.viewportMode == ViewportMode.RENDERED_HTML) {
                    RenderedHtmlViewport(
                        page = page,
                        emulation = settings.emulation,
                        onLinkNavigate = onNavigate,
                        onWebViewCreated = onWebViewCreated,
                        modifier = maxWidthMod.fillMaxSize()
                    )
                } else {
                    StealthReaderViewport(
                        page = page,
                        emulation = settings.emulation,
                        modifier = maxWidthMod.fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
private fun ObscuraCommandDeckStart(
    settings: ObscuraSettings,
    onQuickTargetClick: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Tactical Hero Banner with generated artwork
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ObsidianCard)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_obscura_hero_1795889841605),
                contentDescription = "Obscura Tactical Command Deck",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0x55070B12), Color(0xE8070B12))
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TacticalBadge("OBSCURA ENGINE v2.4", TacticalCyan)
                    TacticalBadge(
                        if (settings.stealthModeEnabled) "STEALTH ARMED" else "STANDARD",
                        if (settings.stealthModeEnabled) TacticalEmerald else TacticalAmber
                    )
                }
                Text(
                    text = "Obscura AI Browser",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimaryDark
                )
                Text(
                    text = "Multi-Layer Smart Fetch (Jina + AllOrigins + Gemini Search Grounding), SSRF Guard & Bilingual MCP Agent.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondaryDark
                )
            }
        }

        // Quick-launch Tactical Targets
        TacticalCard(modifier = Modifier.fillMaxWidth()) {
            SectionHeader(
                title = "Quick Launch Targets",
                moduleTag = "obscura-browser",
                icon = Icons.Default.RocketLaunch
            )
            Spacer(Modifier.height(10.dp))
            val targets = listOf(
                Triple("Hacker News", "https://news.ycombinator.com", "Live tech feed · tables & links"),
                Triple("Wikipedia: AI", "https://en.wikipedia.org/wiki/Artificial_intelligence", "Rich DOM, headings & A11y tree"),
                Triple("Example Domain", "https://example.com", "Fast DOM / CSS selector sandbox"),
                Triple("BBC News", "https://www.bbc.com/news", "Ad-block & Stealth Reader test"),
                Triple("Test SSRF Guard", "http://127.0.0.1:8080/internal", "Triggers obscura-ssrf security alert")
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                targets.forEach { (label, url, desc) ->
                    val isSsrfTest = url.contains("127.0.0.1")
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ObsidianCanvas,
                        border = BorderStroke(
                            1.dp,
                            if (isSsrfTest) TacticalCrimson.copy(alpha = 0.45f) else ObsidianBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onQuickTargetClick(url) }
                            .testTag("quick_target_${label.lowercase().replace(" ", "_")}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isSsrfTest) TacticalCrimson else TextPrimaryDark
                                )
                                Text(
                                    text = "$url · $desc",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondaryDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = if (isSsrfTest) Icons.Default.GppBad else Icons.Default.NorthEast,
                                contentDescription = label,
                                tint = if (isSsrfTest) TacticalCrimson else TacticalCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun RenderedHtmlViewport(
    page: FetchedPage,
    emulation: EmulationConfig,
    onLinkNavigate: (String) -> Unit,
    onWebViewCreated: (WebView?) -> Unit,
    modifier: Modifier = Modifier
) {
    val sandboxedHtml = remember(page.finalUrl, page.sanitizedHtml, emulation) {
        ObscuraDomEngine.buildSandboxedPreviewHtml(page.sanitizedHtml, page.finalUrl, emulation)
    }

    DisposableEffect(Unit) {
        onDispose { onWebViewCreated(null) }
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (emulation.colorScheme == ColorSchemeEmulation.DARK) ObsidianCanvas else Color.White,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            PageTelemetryStrip(page = page)
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = false
                        settings.domStorageEnabled = false
                        settings.loadsImagesAutomatically = true
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val nextUrl = request?.url?.toString()
                                if (!nextUrl.isNullOrBlank()) {
                                    onLinkNavigate(nextUrl)
                                }
                                return true
                            }
                        }
                        onWebViewCreated(this)
                    }
                },
                update = { webView ->
                    onWebViewCreated(webView)
                    if (webView.tag != sandboxedHtml.hashCode()) {
                        webView.tag = sandboxedHtml.hashCode()
                        webView.loadDataWithBaseURL(
                            page.finalUrl,
                            sandboxedHtml,
                            "text/html",
                            "UTF-8",
                            null
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun StealthReaderViewport(
    page: FetchedPage,
    emulation: EmulationConfig,
    modifier: Modifier = Modifier
) {
    val isDark = emulation.colorScheme == ColorSchemeEmulation.DARK
    val containerColor = if (isDark) ObsidianSurface else TacticalLightSurface
    val textColor = if (isDark) TextPrimaryDark else TextPrimaryLight
    val subColor = if (isDark) TextSecondaryDark else TextSecondaryLight

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            PageTelemetryStrip(page = page)
            SelectionContainer {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = if (isDark) TacticalCyan else TacticalCyanLight
                    )
                    Text(
                        text = page.finalUrl,
                        style = MaterialTheme.typography.labelSmall,
                        color = subColor
                    )
                    HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.6f))
                    page.cleanMarkdown.lines().forEach { line ->
                        when {
                            line.startsWith("### ") -> Text(
                                text = line.removePrefix("### "),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isDark) TacticalEmerald else TacticalEmeraldLight,
                                fontWeight = FontWeight.Bold
                            )
                            line.startsWith("## ") -> Text(
                                text = line.removePrefix("## "),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isDark) TacticalCyan else TacticalCyanLight,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                            line.startsWith("# ") -> Text(
                                text = line.removePrefix("# "),
                                style = MaterialTheme.typography.headlineSmall,
                                color = textColor,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                            line.startsWith("> ") -> Surface(
                                color = if (isDark) ObsidianCard else TacticalLightCard,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = line.removePrefix("> "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = subColor,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                            line.isNotBlank() -> Text(
                                text = line,
                                style = MaterialTheme.typography.bodyLarge,
                                color = textColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PageTelemetryStrip(page: FetchedPage) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianCanvas)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TacticalBadge(
            text = page.fetchSource.badge,
            accent = if (page.fetchSource == FetchSource.AI_GROUNDED_FALLBACK) TacticalAmber else TacticalCyan
        )
        TacticalBadge(text = "HTTP ${page.statusCode}", accent = TacticalEmerald)
        TacticalBadge(text = "${page.blockedTrackersCount} trackers blocked", accent = TacticalEmerald)
        TacticalBadge(text = "${page.latencyMs}ms", accent = TextSecondaryDark)
    }
}
