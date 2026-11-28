package com.example.ui

import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.engine.*
import com.example.ui.components.*
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.viewmodel.ObscuraViewModel

private data class NavItemSpec(
    val tab: MainTab,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val navItems = listOf(
    NavItemSpec(MainTab.BROWSER, Icons.Filled.Public, Icons.Outlined.Public),
    NavItemSpec(MainTab.INSPECT, Icons.Filled.Code, Icons.Outlined.Code),
    NavItemSpec(MainTab.EXTRACT, Icons.Filled.DataObject, Icons.Outlined.DataObject),
    NavItemSpec(MainTab.STEALTH, Icons.Filled.Security, Icons.Outlined.Security),
    NavItemSpec(MainTab.AUTOMATE, Icons.Filled.PrecisionManufacturing, Icons.Outlined.PrecisionManufacturing)
)

@Composable
fun ObscuraApp(viewModel: ObscuraViewModel = viewModel()) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val cookies by viewModel.cookies.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val extractedVault by viewModel.extractedVault.collectAsStateWithLifecycle()
    val interceptorRules by viewModel.interceptorRules.collectAsStateWithLifecycle()

    var activeWebView by remember { mutableStateOf<WebView?>(null) }

    // BackHandler for non-home tabs or open MCP modal
    BackHandler(enabled = uiState.isMcpSheetOpen || uiState.activeTab != MainTab.BROWSER) {
        if (uiState.isMcpSheetOpen) {
            viewModel.setMcpSheetOpen(false)
        } else {
            viewModel.selectTab(MainTab.BROWSER)
        }
    }

    val handleCopy: (String, String) -> Unit = { label, text ->
        ObscuraExportManager.copyToClipboard(context, label, text)
        viewModel.showNotice("$label copied to clipboard")
    }

    val handleCaptureSnapshot: () -> Unit = {
        val page = uiState.activePage
        if (page != null) {
            ObscuraExportManager.captureSnapshotPng(context, page, activeWebView)
                .onSuccess { viewModel.showNotice("Saved PNG: ${it.savedLocation}") }
                .onFailure { viewModel.showNotice("Snapshot failed: ${it.localizedMessage}", isError = true) }
        }
    }

    val handleExportPdf: () -> Unit = {
        val page = uiState.activePage
        if (page != null) {
            ObscuraExportManager.exportPdfReport(context, page)
                .onSuccess { viewModel.showNotice("Saved PDF: ${it.savedLocation}") }
                .onFailure { viewModel.showNotice("PDF export failed: ${it.localizedMessage}", isError = true) }
        }
    }

    // SSRF Alert Modal
    uiState.ssrfAlert?.let { blocked ->
        SsrfAlertDialog(blocked = blocked, onDismiss = viewModel::dismissSsrfAlert)
    }

    // AI MCP Agent Modal Sheet
    if (uiState.isMcpSheetOpen) {
        McpAgentModalSheet(
            messages = uiState.mcpMessages,
            commandInput = uiState.mcpCommandInput,
            activePage = uiState.activePage,
            isStreaming = uiState.isMcpStreaming,
            onInputChange = viewModel::updateMcpInput,
            onSendCommand = viewModel::sendMcpCommand,
            onClear = viewModel::clearMcpHistory,
            onCopyMessage = { text -> handleCopy("MCP Response", text) },
            onSaveMessageToVault = { text ->
                viewModel.saveToVault(
                    title = "MCP Agent: ${uiState.activePage?.title ?: "Session"}",
                    format = "AI",
                    content = text
                )
            },
            onDismiss = { viewModel.setMcpSheetOpen(false) }
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useSidebarRail = maxWidth >= 720.dp

        val mainContent: @Composable (Modifier) -> Unit = { mod ->
            when (uiState.activeTab) {
                MainTab.BROWSER -> BrowserScreen(
                    uiState = uiState,
                    settings = settings,
                    onAddressChange = viewModel::updateAddressInput,
                    onNavigate = { url -> viewModel.navigateTo(url) },
                    onBack = viewModel::goBack,
                    onForward = viewModel::goForward,
                    onReload = viewModel::reload,
                    onProfileChange = viewModel::setProfile,
                    onViewportModeChange = viewModel::setViewportMode,
                    onEmulationViewportChange = viewModel::setEmulationViewport,
                    onColorSchemeChange = viewModel::setColorScheme,
                    onReducedMotionChange = viewModel::setReducedMotion,
                    onToggleLiveMonitor = viewModel::toggleLiveMonitor,
                    onCaptureSnapshot = handleCaptureSnapshot,
                    onExportPdf = handleExportPdf,
                    onWebViewCreated = { activeWebView = it },
                    onDismissBanner = viewModel::dismissBanner,
                    modifier = mod
                )

                MainTab.INSPECT -> InspectorScreen(
                    uiState = uiState,
                    onCssInputChange = viewModel::updateCssSelector,
                    onRunCssQuery = viewModel::runCssSelectorQuery,
                    onJsInputChange = viewModel::updateJsInput,
                    onRunJsEval = viewModel::requestJsEval,
                    onJsEvalCompleted = viewModel::onJsEvalCompleted,
                    onClearJsConsole = viewModel::clearJsConsole,
                    onCopyText = handleCopy,
                    modifier = mod
                )

                MainTab.EXTRACT -> ExtractScreen(
                    uiState = uiState,
                    onAiJsonPromptChange = viewModel::updateAiJsonPrompt,
                    onRunAiJson = viewModel::runAiCustomJsonExtraction,
                    onCopy = handleCopy,
                    onExportMarkdown = {
                        uiState.activePage?.let { page ->
                            ObscuraExportManager.exportTextFile(
                                context, page.title, "md", "text/markdown", page.cleanMarkdown
                            ).onSuccess { viewModel.showNotice("Saved: ${it.savedLocation}") }
                        }
                    },
                    onExportJson = {
                        val json = viewModel.exportStructuredDataAsJson()
                        ObscuraExportManager.exportTextFile(
                            context, uiState.activePage?.title ?: "data", "json", "application/json", json
                        ).onSuccess { viewModel.showNotice("Saved: ${it.savedLocation}") }
                    },
                    onExportText = {
                        val txt = viewModel.exportStructuredDataAsText()
                        ObscuraExportManager.exportTextFile(
                            context, uiState.activePage?.title ?: "data", "txt", "text/plain", txt
                        ).onSuccess { viewModel.showNotice("Saved: ${it.savedLocation}") }
                    },
                    onCaptureSnapshot = handleCaptureSnapshot,
                    onExportPdf = handleExportPdf,
                    onSaveToVault = { title, format, content -> viewModel.saveToVault(title, format, content) },
                    modifier = mod
                )

                MainTab.STEALTH -> StealthScreen(
                    settings = settings,
                    interceptorRules = interceptorRules,
                    cookies = cookies,
                    history = history,
                    extractedVault = extractedVault,
                    onToggleStealth = viewModel::setStealthMode,
                    onToggleAdBlock = viewModel::setAdBlock,
                    onToggleRobots = viewModel::setObeyRobots,
                    onSelectTransport = viewModel::setTransportMode,
                    onCustomServerUrlChange = {
                        viewModel.setCustomServerUrl(it)
                        viewModel.showNotice("Custom Obscura server endpoint saved")
                    },
                    onTestSsrfUrl = { url -> viewModel.navigateTo(url) },
                    onAddRule = viewModel::addInterceptorRule,
                    onToggleRule = viewModel::toggleInterceptorRule,
                    onDeleteRule = viewModel::deleteInterceptorRule,
                    onAddCookie = viewModel::addCookie,
                    onDeleteCookie = viewModel::deleteCookie,
                    onClearCookies = viewModel::clearCookies,
                    onExportCookiesJson = {
                        val json = viewModel.exportCookiesAsJson()
                        ObscuraExportManager.exportTextFile(
                            context, "obscura_cookies", "json", "application/json", json
                        ).onSuccess { viewModel.showNotice("Saved: ${it.savedLocation}") }
                    },
                    onOpenHistoryUrl = { url -> viewModel.navigateTo(url) },
                    onClearHistory = viewModel::clearHistory,
                    onCopyVaultItem = handleCopy,
                    onDeleteVaultItem = viewModel::deleteExtractedItem,
                    onClearVault = viewModel::clearExtractedVault,
                    modifier = mod
                )

                MainTab.AUTOMATE -> AutomateScreen(
                    uiState = uiState,
                    settings = settings,
                    onBatchInputChange = viewModel::updateBatchUrlsInput,
                    onBatchAiToggle = viewModel::setBatchIncludeAiSummary,
                    onRunBatch = viewModel::runBatchProcessor,
                    onDownloadBatchReport = {
                        val report = viewModel.buildCombinedBatchReportMarkdown()
                        ObscuraExportManager.exportTextFile(
                            context, "obscura_batch_report", "md", "text/markdown", report
                        ).onSuccess { viewModel.showNotice("Saved: ${it.savedLocation}") }
                    },
                    onSaveBatchToVault = {
                        val report = viewModel.buildCombinedBatchReportMarkdown()
                        viewModel.saveToVault("Batch Report (${uiState.batchResults.size} URLs)", "BATCH", report, "obscura://batch")
                    },
                    onAddWorkflowStep = viewModel::addWorkflowStep,
                    onUpdateWorkflowStep = viewModel::updateWorkflowStep,
                    onRemoveWorkflowStep = viewModel::removeWorkflowStep,
                    onRunWorkflow = viewModel::runWorkflowLive,
                    onSelectCodegenTarget = viewModel::selectCodegenTarget,
                    onCopyCode = handleCopy,
                    onExportCode = { target, code ->
                        ObscuraExportManager.exportTextFile(
                            context, "obscura_${target.name.lowercase()}", target.extension, "text/javascript", code
                        ).onSuccess { viewModel.showNotice("Saved: ${it.savedLocation}") }
                    },
                    modifier = mod
                )
            }
        }

        if (useSidebarRail) {
            // Tablet / Desktop Tactical Sidebar NavigationRail
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                NavigationRail(
                    containerColor = ObsidianSurface,
                    header = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = "Obscura", tint = TacticalCyan, modifier = Modifier.size(26.dp))
                            Text("OBSCURA", style = MaterialTheme.typography.labelSmall, color = TacticalCyan)
                        }
                    }
                ) {
                    navItems.forEach { item ->
                        val selected = uiState.activeTab == item.tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { viewModel.selectTab(item.tab) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.tab.title
                                )
                            },
                            label = { Text(item.tab.title, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = TacticalCyan,
                                selectedTextColor = TacticalCyan,
                                indicatorColor = TacticalCyanContainer
                            ),
                            modifier = Modifier.testTag("nav_rail_${item.tab.name.lowercase()}")
                        )
                    }
                }
                VerticalDivider(color = ObsidianBorder)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .imePadding()
                ) {
                    mainContent(Modifier.weight(1f).fillMaxWidth())
                    PersistentMcpCommandBar(
                        commandInput = uiState.mcpCommandInput,
                        isStreaming = uiState.isMcpStreaming,
                        messageCount = uiState.mcpMessages.size,
                        onInputChange = viewModel::updateMcpInput,
                        onSend = { viewModel.sendMcpCommand(null) },
                        onOpenHub = { viewModel.setMcpSheetOpen(true) }
                    )
                }
            }
        } else {
            // Mobile-First Sleek Bottom Navigation + Keyboard-Aware Persistent AI MCP Command Bar
            val density = LocalDensity.current
            val isImeVisible = WindowInsets.ime.getBottom(density) > 0

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                ),
                bottomBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianSurface)
                            .imePadding()
                    ) {
                        PersistentMcpCommandBar(
                            commandInput = uiState.mcpCommandInput,
                            isStreaming = uiState.isMcpStreaming,
                            messageCount = uiState.mcpMessages.size,
                            onInputChange = viewModel::updateMcpInput,
                            onSend = { viewModel.sendMcpCommand(null) },
                            onOpenHub = { viewModel.setMcpSheetOpen(true) }
                        )
                        if (!isImeVisible) {
                            NavigationBar(
                                containerColor = ObsidianSurface,
                                tonalElevation = 0.dp
                            ) {
                                navItems.forEach { item ->
                                    val selected = uiState.activeTab == item.tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(item.tab) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = item.tab.title
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = item.tab.title,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = TacticalCyan,
                                            selectedTextColor = TacticalCyan,
                                            indicatorColor = TacticalCyanContainer,
                                            unselectedIconColor = TextSecondaryDark,
                                            unselectedTextColor = TextSecondaryDark
                                        ),
                                        modifier = Modifier.testTag("nav_bar_${item.tab.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                mainContent(
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }
        }
    }
}
