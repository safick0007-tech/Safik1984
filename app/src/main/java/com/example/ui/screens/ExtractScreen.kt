package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.SectionHeader
import com.example.ui.components.TacticalBadge
import com.example.ui.components.TacticalCard
import com.example.ui.theme.*
import com.example.viewmodel.ObscuraUiState

private enum class ExtractSection(val label: String) {
    MARKDOWN("Markdown"),
    LINKS("Links"),
    EMAILS("Emails"),
    IMAGES("Images"),
    TABLES("Tables"),
    HEADINGS("Headings"),
    AI_JSON("AI JSON")
}

@Composable
fun ExtractScreen(
    uiState: ObscuraUiState,
    onAiJsonPromptChange: (String) -> Unit,
    onRunAiJson: () -> Unit,
    onCopy: (String, String) -> Unit,
    onExportMarkdown: () -> Unit,
    onExportJson: () -> Unit,
    onExportText: () -> Unit,
    onCaptureSnapshot: () -> Unit,
    onExportPdf: () -> Unit,
    onSaveToVault: (String, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSection by remember { mutableStateOf(ExtractSection.MARKDOWN) }
    val page = uiState.activePage
    val data = uiState.extractedData

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeader(
            title = "Markdown, Data & Media Export",
            moduleTag = "obscura-js/md",
            icon = Icons.Default.DataObject
        )

        if (page == null) {
            TacticalCard(modifier = Modifier.fillMaxWidth()) {
                Text("No Page Loaded to Extract", style = MaterialTheme.typography.titleMedium, color = TacticalAmber)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Fetch any website in the Browser tab to unlock 1-click Clean Markdown, Links, Emails, Images, Tables, Headings, AI Custom JSON, PNG Snapshot, and PDF exports.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Column
        }

        // One-Click Export Action Bar (MD, JSON, TXT, PNG, PDF)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilledTonalButton(
                onClick = onExportMarkdown,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("export_md_button")
            ) {
                Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(".MD")
            }
            FilledTonalButton(
                onClick = onExportJson,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("export_json_button")
            ) {
                Icon(Icons.Default.DataObject, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(".JSON")
            }
            FilledTonalButton(
                onClick = onExportText,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("export_txt_button")
            ) {
                Icon(Icons.Default.TextSnippet, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(".TXT")
            }
            FilledTonalButton(
                onClick = onCaptureSnapshot,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("extract_snapshot_button")
            ) {
                Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Snapshot PNG")
            }
            FilledTonalButton(
                onClick = onExportPdf,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("extract_pdf_button")
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save PDF")
            }
        }

        // Category Filter Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ExtractSection.entries.forEach { sec ->
                val countSuffix = when (sec) {
                    ExtractSection.LINKS -> " (${data.links.size})"
                    ExtractSection.EMAILS -> " (${data.emails.size})"
                    ExtractSection.IMAGES -> " (${data.images.size})"
                    ExtractSection.TABLES -> " (${data.tables.size})"
                    ExtractSection.HEADINGS -> " (${data.headings.size})"
                    else -> ""
                }
                FilterChip(
                    selected = selectedSection == sec,
                    onClick = { selectedSection = sec },
                    label = { Text("${sec.label}$countSuffix", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("extract_filter_${sec.name.lowercase()}")
                )
            }
        }

        // Active Extractor Content
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedSection) {
                ExtractSection.MARKDOWN -> {
                    TacticalCard(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TacticalBadge("${page.cleanMarkdown.length} chars", TacticalCyan)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = { onCopy("Markdown", page.cleanMarkdown) }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy")
                                }
                                TextButton(onClick = { onSaveToVault(page.title, "MD", page.cleanMarkdown) }) {
                                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Vault")
                                }
                            }
                        }
                        HorizontalDivider(color = ObsidianBorder)
                        Spacer(Modifier.height(8.dp))
                        SelectionContainer {
                            Text(
                                text = page.cleanMarkdown,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                            )
                        }
                    }
                }

                ExtractSection.LINKS -> {
                    if (data.links.isEmpty()) {
                        EmptyExtractNotice("No links found on this page.")
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(data.links) { link ->
                                TacticalCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(link.text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(link.href, style = MaterialTheme.typography.labelSmall, color = TacticalCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        IconButton(onClick = { onCopy("Link", link.href) }, modifier = Modifier.size(36.dp)) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy URL", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                ExtractSection.EMAILS -> {
                    if (data.emails.isEmpty()) {
                        EmptyExtractNotice("No email addresses detected in this page's HTML or text.")
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(data.emails) { email ->
                                TacticalCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(email, style = MaterialTheme.typography.labelMedium, color = TacticalEmerald)
                                        IconButton(onClick = { onCopy("Email", email) }, modifier = Modifier.size(36.dp)) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy Email", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                ExtractSection.IMAGES -> {
                    if (data.images.isEmpty()) {
                        EmptyExtractNotice("No image tags found on this page.")
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(data.images) { img ->
                                TacticalCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(img.alt, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(img.src, style = MaterialTheme.typography.labelSmall, color = TacticalCyan, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                        IconButton(onClick = { onCopy("Image URL", img.src) }, modifier = Modifier.size(36.dp)) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy Image Src", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                ExtractSection.TABLES -> {
                    if (data.tables.isEmpty()) {
                        EmptyExtractNotice("No HTML tables detected. Try AI JSON mode to synthesize tabular data from text.")
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(data.tables.withIndex().toList()) { (idx, table) ->
                                TacticalCard(modifier = Modifier.fillMaxWidth()) {
                                    TacticalBadge("Table #${idx + 1} · ${table.rows.size} rows", TacticalCyan)
                                    Spacer(Modifier.height(8.dp))
                                    if (table.headers.isNotEmpty()) {
                                        Text(
                                            text = table.headers.joinToString(" | "),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TacticalEmerald
                                        )
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = ObsidianBorder)
                                    }
                                    table.rows.take(15).forEach { row ->
                                        Text(
                                            text = row.joinToString(" | "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                ExtractSection.HEADINGS -> {
                    if (data.headings.isEmpty()) {
                        EmptyExtractNotice("No headings (h1-h6) found.")
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(data.headings) { h ->
                                TacticalCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        TacticalBadge("H${h.level}", if (h.level <= 2) TacticalCyan else TacticalEmerald)
                                        Text(h.text, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                }

                ExtractSection.AI_JSON -> {
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = uiState.aiJsonPrompt,
                            onValueChange = onAiJsonPromptChange,
                            modifier = Modifier.fillMaxWidth().testTag("ai_json_prompt_input"),
                            label = { Text("Describe JSON fields (Bangla or English)") },
                            maxLines = 3,
                            shape = RoundedCornerShape(12.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onRunAiJson,
                                enabled = !uiState.isExtractingJson,
                                modifier = Modifier.testTag("ai_json_extract_button")
                            ) {
                                if (uiState.isExtractingJson) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ObsidianCanvas)
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text("Generate AI JSON")
                            }
                            if (data.customAiJson.isNotBlank()) {
                                OutlinedButton(onClick = { onCopy("AI JSON", data.customAiJson) }) {
                                    Text("Copy JSON")
                                }
                                OutlinedButton(onClick = { onSaveToVault("${page.title} (AI JSON)", "JSON", data.customAiJson) }) {
                                    Text("Save")
                                }
                            }
                        }
                        if (uiState.aiJsonError != null) {
                            Text(uiState.aiJsonError, style = MaterialTheme.typography.bodySmall, color = TacticalCrimson)
                        }
                        TacticalCard(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            SelectionContainer {
                                Text(
                                    text = data.customAiJson.ifBlank {
                                        "// Tap 'Generate AI JSON' to extract structured JSON via Gemini 3.8 Flash."
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (data.customAiJson.isBlank()) TextMutedDark else TacticalEmerald,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyExtractNotice(msg: String) {
    TacticalCard(modifier = Modifier.fillMaxWidth()) {
        Text(msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
