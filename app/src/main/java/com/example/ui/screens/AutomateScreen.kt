package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import com.example.data.ObscuraSettings
import com.example.engine.*
import com.example.ui.components.SectionHeader
import com.example.ui.components.TacticalBadge
import com.example.ui.components.TacticalCard
import com.example.ui.theme.*
import com.example.viewmodel.ObscuraUiState

private enum class AutomateSubTab(val label: String) {
    BATCH_RUNNER("Batch Runner"),
    WORKFLOW_CODEGEN("Workflow & CDP")
}

@Composable
fun AutomateScreen(
    uiState: ObscuraUiState,
    settings: ObscuraSettings,
    onBatchInputChange: (String) -> Unit,
    onBatchAiToggle: (Boolean) -> Unit,
    onRunBatch: () -> Unit,
    onDownloadBatchReport: () -> Unit,
    onSaveBatchToVault: () -> Unit,
    onAddWorkflowStep: (WorkflowActionType, String) -> Unit,
    onUpdateWorkflowStep: (Long, String) -> Unit,
    onRemoveWorkflowStep: (Long) -> Unit,
    onRunWorkflow: () -> Unit,
    onSelectCodegenTarget: (CodegenTarget) -> Unit,
    onCopyCode: (String, String) -> Unit,
    onExportCode: (CodegenTarget, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeSubTab by remember { mutableStateOf(AutomateSubTab.BATCH_RUNNER) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeader(
            title = "Batch Processor & Automation",
            moduleTag = "obscura-cli",
            icon = Icons.Default.PrecisionManufacturing
        )

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            AutomateSubTab.entries.forEachIndexed { idx, tab ->
                SegmentedButton(
                    selected = activeSubTab == tab,
                    onClick = { activeSubTab = tab },
                    shape = SegmentedButtonDefaults.itemShape(idx, AutomateSubTab.entries.size),
                    modifier = Modifier.testTag("automate_tab_${tab.name.lowercase()}")
                ) {
                    Text(tab.label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }

        when (activeSubTab) {
            AutomateSubTab.BATCH_RUNNER -> BatchRunnerPane(
                uiState = uiState,
                onInputChange = onBatchInputChange,
                onAiToggle = onBatchAiToggle,
                onRunBatch = onRunBatch,
                onDownloadReport = onDownloadBatchReport,
                onSaveToVault = onSaveBatchToVault
            )

            AutomateSubTab.WORKFLOW_CODEGEN -> WorkflowAndCodegenPane(
                uiState = uiState,
                settings = settings,
                onAddStep = onAddWorkflowStep,
                onUpdateStep = onUpdateWorkflowStep,
                onRemoveStep = onRemoveWorkflowStep,
                onRunWorkflow = onRunWorkflow,
                onSelectTarget = onSelectCodegenTarget,
                onCopyCode = onCopyCode,
                onExportCode = onExportCode
            )
        }
    }
}

@Composable
private fun BatchRunnerPane(
    uiState: ObscuraUiState,
    onInputChange: (String) -> Unit,
    onAiToggle: (Boolean) -> Unit,
    onRunBatch: () -> Unit,
    onDownloadReport: () -> Unit,
    onSaveToVault: () -> Unit
) {
    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            TacticalCard(modifier = Modifier.fillMaxWidth()) {
                SectionHeader("Batch URL Queue", "batch.rs", Icons.Default.DynamicFeed)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = uiState.batchUrlsInput,
                    onValueChange = onInputChange,
                    modifier = Modifier.fillMaxWidth().height(124.dp).testTag("batch_urls_input"),
                    label = { Text("Paste URLs (one per line)") },
                    textStyle = MaterialTheme.typography.labelMedium,
                    shape = RoundedCornerShape(10.dp)
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Switch(checked = uiState.batchIncludeAiSummary, onCheckedChange = onAiToggle)
                        Text("Auto Gemini AI Summary", style = MaterialTheme.typography.bodySmall)
                    }
                    Button(
                        onClick = onRunBatch,
                        enabled = !uiState.isBatchRunning && uiState.batchUrlsInput.isNotBlank(),
                        modifier = Modifier.testTag("batch_run_button")
                    ) {
                        if (uiState.isBatchRunning) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ObsidianCanvas)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(if (uiState.isBatchRunning) "Running" else "Run Batch")
                    }
                }

                if (uiState.isBatchRunning || uiState.batchResults.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { uiState.batchProgress },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = TacticalCyan,
                        trackColor = ObsidianCanvas
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = onDownloadReport,
                            enabled = uiState.batchResults.any { it.status == BatchStatus.DONE },
                            modifier = Modifier.testTag("batch_download_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Export Report (.md)")
                        }
                        OutlinedButton(
                            onClick = onSaveToVault,
                            enabled = uiState.batchResults.any { it.status == BatchStatus.DONE }
                        ) {
                            Text("Save Vault")
                        }
                    }
                }
            }
        }

        items(uiState.batchResults, key = { it.url }) { item ->
            var expanded by remember(item.url) { mutableStateOf(false) }
            val badgeColor = when (item.status) {
                BatchStatus.DONE -> TacticalEmerald
                BatchStatus.RUNNING -> TacticalCyan
                BatchStatus.BLOCKED, BatchStatus.FAILED -> TacticalCrimson
                BatchStatus.PENDING -> TextMutedDark
            }
            TacticalCard(
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title.ifBlank { item.url }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.url, style = MaterialTheme.typography.labelSmall, color = TacticalCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TacticalBadge(item.status.name, badgeColor)
                }
                if (item.aiSummary.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = item.aiSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = if (expanded) 20 else 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (item.errorMessage.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(item.errorMessage, style = MaterialTheme.typography.labelSmall, color = TacticalCrimson)
                }
                if (expanded && item.markdown.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Surface(shape = RoundedCornerShape(8.dp), color = ObsidianCanvas) {
                        Text(
                            text = item.markdown.take(1200),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondaryDark,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkflowAndCodegenPane(
    uiState: ObscuraUiState,
    settings: ObscuraSettings,
    onAddStep: (WorkflowActionType, String) -> Unit,
    onUpdateStep: (Long, String) -> Unit,
    onRemoveStep: (Long) -> Unit,
    onRunWorkflow: () -> Unit,
    onSelectTarget: (CodegenTarget) -> Unit,
    onCopyCode: (String, String) -> Unit,
    onExportCode: (CodegenTarget, String) -> Unit
) {
    val generatedCode = remember(uiState.workflowSteps, uiState.selectedCodegenTarget, settings.profile, settings.emulation) {
        ObscuraCodegen.generate(
            target = uiState.selectedCodegenTarget,
            steps = uiState.workflowSteps,
            profile = settings.profile,
            emulation = settings.emulation
        )
    }

    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            TacticalCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader("Visual Pipeline", "pool + cdp", Icons.Default.AccountTree, modifier = Modifier.weight(1f))
                    Button(
                        onClick = onRunWorkflow,
                        enabled = !uiState.isWorkflowRunning && uiState.workflowSteps.isNotEmpty(),
                        modifier = Modifier.testTag("workflow_run_button")
                    ) {
                        if (uiState.isWorkflowRunning) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ObsidianCanvas)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text("Run Live")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WorkflowActionType.entries.forEach { action ->
                        AssistChip(
                            onClick = { onAddStep(action, action.paramHint) },
                            label = { Text("+ ${action.label}", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }

        itemsIndexed(uiState.workflowSteps, key = { _, s -> s.id }) { idx, step ->
            TacticalCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TacticalBadge("STEP ${idx + 1}", TacticalCyan)
                        Text(step.action.label, style = MaterialTheme.typography.titleSmall, color = TacticalEmerald)
                    }
                    IconButton(onClick = { onRemoveStep(step.id) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Remove Step", modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = step.parameter,
                    onValueChange = { onUpdateStep(step.id, it) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.labelMedium,
                    shape = RoundedCornerShape(8.dp)
                )
            }
        }

        if (uiState.workflowLogs.isNotEmpty()) {
            item {
                TacticalCard(modifier = Modifier.fillMaxWidth(), borderColor = TacticalEmerald.copy(alpha = 0.5f)) {
                    SectionHeader("Live Execution Output", "runtime", Icons.Default.Terminal)
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        uiState.workflowLogs.forEach { log ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = ObsidianCanvas,
                                border = BorderStroke(1.dp, if (log.success) TacticalEmerald.copy(alpha = 0.4f) else TacticalCrimson)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "Step ${log.stepIndex}: ${log.action.label} (${if (log.success) "OK" else "FAIL"})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (log.success) TacticalEmerald else TacticalCrimson
                                    )
                                    Text(log.output, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }
            }
        }

        // One-Click Playwright / Puppeteer / Raw CDP Code Export
        item {
            TacticalCard(modifier = Modifier.fillMaxWidth()) {
                SectionHeader("Export Automation Code", "obscura-cdp", Icons.Default.IntegrationInstructions)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CodegenTarget.entries.forEach { target ->
                        FilterChip(
                            selected = uiState.selectedCodegenTarget == target,
                            onClick = { onSelectTarget(target) },
                            label = { Text(target.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("codegen_${target.name.lowercase()}")
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ObsidianCanvas,
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Text(
                        text = generatedCode,
                        style = MaterialTheme.typography.labelSmall,
                        color = TacticalCyan,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onCopyCode("${uiState.selectedCodegenTarget.label} Code", generatedCode) },
                        modifier = Modifier.testTag("codegen_copy_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy")
                    }
                    Button(
                        onClick = { onExportCode(uiState.selectedCodegenTarget, generatedCode) },
                        modifier = Modifier.testTag("codegen_export_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Export .${uiState.selectedCodegenTarget.extension}")
                    }
                }
            }
        }
    }
}
