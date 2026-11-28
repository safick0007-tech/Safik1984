package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.engine.AccessibilityNode
import com.example.engine.DomMatch
import com.example.engine.JsConsoleEntry
import com.example.ui.components.SectionHeader
import com.example.ui.components.TacticalBadge
import com.example.ui.components.TacticalCard
import com.example.ui.theme.*
import com.example.viewmodel.ObscuraUiState

private enum class InspectorSubTab(val label: String) {
    CSS_SELECTOR("CSS Selector"),
    A11Y_TREE("A11y Tree"),
    JS_CONSOLE("JS Console")
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InspectorScreen(
    uiState: ObscuraUiState,
    onCssInputChange: (String) -> Unit,
    onRunCssQuery: (String?) -> Unit,
    onJsInputChange: (String) -> Unit,
    onRunJsEval: (String?) -> Unit,
    onJsEvalCompleted: (String, String, Boolean) -> Unit,
    onClearJsConsole: () -> Unit,
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeSubTab by remember { mutableStateOf(InspectorSubTab.CSS_SELECTOR) }
    var evalWebView by remember { mutableStateOf<WebView?>(null) }

    // Hidden isolated JS Evaluator WebView synchronized to the active fetched page's DOM
    val activePage = uiState.activePage
    if (activePage != null) {
        Box(modifier = Modifier.size(1.dp)) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.blockNetworkLoads = true
                        evalWebView = this
                    }
                },
                update = { wv ->
                    evalWebView = wv
                    val hash = activePage.sanitizedHtml.hashCode()
                    if (wv.tag != hash) {
                        wv.tag = hash
                        wv.loadDataWithBaseURL(
                            activePage.finalUrl,
                            activePage.sanitizedHtml,
                            "text/html",
                            "UTF-8",
                            null
                        )
                    }
                }
            )
        }
    }

    // Execute queued JS expression safely inside the isolated DOM WebView
    LaunchedEffect(uiState.pendingJsEvalExpression, evalWebView) {
        val pending = uiState.pendingJsEvalExpression ?: return@LaunchedEffect
        val wv = evalWebView
        val expr = pending.second
        if (wv == null) {
            onJsEvalCompleted(expr, "DOM Sandbox initializing — tap Run again.", true)
            return@LaunchedEffect
        }
        val wrapped = """
            (function() {
              try {
                const __res = (function() { return ($expr); })();
                if (typeof __res === 'object' && __res !== null) {
                  return JSON.stringify(__res, null, 2);
                }
                return String(__res);
              } catch (e1) {
                try {
                  const __logs = [];
                  const console = { log: (...a) => __logs.push(a.map(String).join(' ')) };
                  eval(${org.json.JSONObject.quote(expr)});
                  return __logs.length ? __logs.join('\n') : 'undefined';
                } catch (e2) {
                  return '__OBSCURA_ERR__:' + e2.message;
                }
              }
            })();
        """.trimIndent()
        wv.evaluateJavascript(wrapped) { raw ->
            val unquoted = decodeJsEvalResult(raw)
            if (unquoted.startsWith("__OBSCURA_ERR__:")) {
                onJsEvalCompleted(expr, unquoted.removePrefix("__OBSCURA_ERR__:"), true)
            } else {
                onJsEvalCompleted(expr, unquoted, false)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeader(
            title = "DOM, A11y & JS Engine",
            moduleTag = "obscura-dom",
            icon = Icons.Default.Code,
            trailing = {
                activePage?.let {
                    TacticalBadge(text = it.title.take(18), accent = TacticalCyan)
                }
            }
        )

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            InspectorSubTab.entries.forEachIndexed { idx, tab ->
                SegmentedButton(
                    selected = activeSubTab == tab,
                    onClick = { activeSubTab = tab },
                    shape = SegmentedButtonDefaults.itemShape(idx, InspectorSubTab.entries.size),
                    modifier = Modifier.testTag("inspector_tab_${tab.name.lowercase()}")
                ) {
                    Text(tab.label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }

        if (activePage == null) {
            TacticalCard(modifier = Modifier.fillMaxWidth()) {
                Text("No Active Page in Memory", style = MaterialTheme.typography.titleMedium, color = TacticalAmber)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Open any URL in the Browser tab first. Obscura will automatically parse its live DOM for CSS selector testing (selector.rs), Accessibility Tree inspection (accessibility.rs), and isolated JS evaluation (obscura-js).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            when (activeSubTab) {
                InspectorSubTab.CSS_SELECTOR -> CssSelectorPane(
                    selectorInput = uiState.cssSelectorInput,
                    matches = uiState.cssMatches,
                    error = uiState.cssError,
                    onInputChange = onCssInputChange,
                    onRunQuery = onRunCssQuery,
                    onCopyHtml = { html -> onCopyText("outerHTML", html) }
                )

                InspectorSubTab.A11Y_TREE -> AccessibilityTreePane(
                    nodes = uiState.accessibilityTree
                )

                InspectorSubTab.JS_CONSOLE -> JsConsolePane(
                    jsInput = uiState.jsInput,
                    logs = uiState.jsConsoleLogs,
                    onInputChange = onJsInputChange,
                    onRunEval = onRunJsEval,
                    onClear = onClearJsConsole,
                    onCopyOutput = { out -> onCopyText("JS Output", out) }
                )
            }
        }
    }
}

@Composable
private fun CssSelectorPane(
    selectorInput: String,
    matches: List<DomMatch>,
    error: String?,
    onInputChange: (String) -> Unit,
    onRunQuery: (String?) -> Unit,
    onCopyHtml: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = selectorInput,
                onValueChange = onInputChange,
                modifier = Modifier.weight(1f).testTag("css_selector_input"),
                placeholder = { Text("e.g. a, h1, table, .price") },
                singleLine = true,
                textStyle = MaterialTheme.typography.labelMedium,
                shape = RoundedCornerShape(10.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onRunQuery(null) })
            )
            Button(
                onClick = { onRunQuery(null) },
                modifier = Modifier.height(52.dp).testTag("css_query_run_button")
            ) {
                Text("Query")
            }
        }

        val presets = listOf("a", "h1, h2", "table", "img", "p", "meta", "button, input")
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            presets.forEach { preset ->
                AssistChip(
                    onClick = { onRunQuery(preset) },
                    label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        if (error != null) {
            Text(error, style = MaterialTheme.typography.bodySmall, color = TacticalCrimson)
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("selector.rs live matches", style = MaterialTheme.typography.labelMedium, color = TextSecondaryDark)
                TacticalBadge("${matches.size} matched", TacticalEmerald)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(matches, key = { "${it.index}_${it.tagName}" }) { match ->
                var expanded by remember(match.index) { mutableStateOf(false) }
                TacticalCard(
                    modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }
                ) {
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
                            TacticalBadge("#${match.index}", TacticalCyan)
                            Text(
                                text = buildString {
                                    append("<${match.tagName}>")
                                    if (match.idAttr.isNotEmpty()) append(" #${match.idAttr}")
                                    if (match.classAttr.isNotEmpty()) append(" .${match.classAttr.split(" ").firstOrNull().orEmpty()}")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = TacticalEmerald,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onCopyHtml(match.outerHtml) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy outerHTML", modifier = Modifier.size(16.dp))
                        }
                    }
                    if (match.textPreview.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = match.textPreview,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = if (expanded) 12 else 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (expanded) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ObsidianCanvas,
                            border = BorderStroke(1.dp, ObsidianBorder)
                        ) {
                            Text(
                                text = match.outerHtml,
                                style = MaterialTheme.typography.labelSmall,
                                color = TacticalCyan,
                                modifier = Modifier.fillMaxWidth().padding(8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccessibilityTreePane(nodes: List<AccessibilityNode>) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("accessibility.rs semantic tree", style = MaterialTheme.typography.labelMedium, color = TextSecondaryDark)
            TacticalBadge("${nodes.size} nodes", TacticalCyan)
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(nodes) { node ->
                val accent = when {
                    node.role.startsWith("heading") -> TacticalCyan
                    node.role in setOf("banner", "navigation", "main", "contentinfo", "article", "form") -> TacticalEmerald
                    node.role == "button" -> TacticalAmber
                    else -> TextSecondaryDark
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ObsidianCard,
                    border = BorderStroke(1.dp, ObsidianBorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = (node.depth * 12).dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TacticalBadge(node.role, accent)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = node.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (node.detail.isNotEmpty()) {
                                Text(
                                    text = "${node.tag} · ${node.detail}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMutedDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
private fun JsConsolePane(
    jsInput: String,
    logs: List<JsConsoleEntry>,
    onInputChange: (String) -> Unit,
    onRunEval: (String?) -> Unit,
    onClear: () -> Unit,
    onCopyOutput: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("obscura-js isolated DOM evaluator", style = MaterialTheme.typography.labelMedium, color = TextSecondaryDark)
            if (logs.isNotEmpty()) {
                TextButton(onClick = onClear) {
                    Text("Clear", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        val snippets = listOf(
            "Title & Links" to "document.title + ' | Links: ' + document.querySelectorAll('a').length",
            "Headings JSON" to "Array.from(document.querySelectorAll('h1,h2')).map(h => h.textContent.trim()).slice(0, 10)",
            "Images Count" to "document.querySelectorAll('img').length",
            "Tables Count" to "document.querySelectorAll('table').length",
            "Word Count" to "document.body.innerText.trim().split(/\\s+/).length"
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            snippets.forEach { (label, code) ->
                AssistChip(
                    onClick = { onRunEval(code) },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = jsInput,
                onValueChange = onInputChange,
                modifier = Modifier.weight(1f).testTag("js_console_input"),
                placeholder = { Text("Enter JS expression against parsed DOM...") },
                textStyle = MaterialTheme.typography.labelMedium,
                maxLines = 3,
                shape = RoundedCornerShape(10.dp)
            )
            Button(
                onClick = { onRunEval(null) },
                modifier = Modifier.height(52.dp).testTag("js_eval_run_button")
            ) {
                Text("Eval")
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(logs, key = { it.id }) { entry ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ObsidianCanvas,
                    border = BorderStroke(1.dp, if (entry.isError) TacticalCrimson else ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("> ${entry.expression}", style = MaterialTheme.typography.labelSmall, color = TacticalCyan, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onCopyOutput(entry.output) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy JS Output", modifier = Modifier.size(14.dp))
                            }
                        }
                        Text(
                            text = entry.output,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (entry.isError) TacticalCrimson else TacticalEmerald
                        )
                    }
                }
            }
        }
    }
}

private fun decodeJsEvalResult(raw: String?): String {
    if (raw == null || raw == "null") return "null"
    return try {
        org.json.JSONArray("[$raw]").get(0).toString()
    } catch (_: Exception) {
        raw.trim('"')
    }
}
