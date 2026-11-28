package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.*
import com.example.ui.theme.*

@Composable
fun TacticalCard(
    modifier: Modifier = Modifier,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(14.dp), content = content)
    }
}

@Composable
fun TacticalBadge(
    text: String,
    accent: Color = TacticalCyan,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun StatusPulseDot(color: Color, active: Boolean) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val alpha by transition.animateFloat(
        initialValue = if (active) 0.35f else 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "pulse_alpha"
    )
    Box(
        modifier = Modifier
            .size(8.dp)
            .alpha(if (active) alpha else 0.9f)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
fun SectionHeader(
    title: String,
    moduleTag: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            TacticalBadge(text = moduleTag, accent = TacticalEmerald)
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun SsrfAlertDialog(
    blocked: SsrfCheckResult.Blocked,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
        iconContentColor = TacticalCrimson,
        icon = {
            Icon(
                imageVector = Icons.Default.GppBad,
                contentDescription = "SSRF Guard Alert",
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = "SSRF Guard Triggered",
                style = MaterialTheme.typography.headlineSmall,
                color = TacticalCrimson
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TacticalBadge(text = blocked.ruleId, accent = TacticalCrimson)
                Text(
                    text = blocked.reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ObsidianCanvas,
                    border = BorderStroke(1.dp, TacticalCrimson.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = blocked.inputUrl,
                        style = MaterialTheme.typography.labelMedium,
                        color = TacticalCrimson,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp)
                    )
                }
                Text(
                    text = "obscura-ssrf automatically blocks loopback, private LAN (10.x, 192.168.x, 172.16-31.x), cloud metadata, and file:// targets.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = TacticalCrimson, contentColor = Color.White),
                modifier = Modifier.testTag("ssrf_dismiss_button")
            ) {
                Text("Acknowledge")
            }
        }
    )
}

@Composable
fun LiveSessionMonitorDrawer(
    logs: List<SessionLogEvent>,
    expanded: Boolean,
    isLoading: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = ObsidianCanvas,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 12.dp, vertical = 9.dp)
                    .testTag("live_monitor_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    StatusPulseDot(
                        color = if (isLoading) TacticalAmber else TacticalEmerald,
                        active = isLoading
                    )
                    Text(
                        text = "LIVE VIEW",
                        style = MaterialTheme.typography.labelMedium,
                        color = TacticalCyan
                    )
                    val latest = logs.lastOrNull()
                    Text(
                        text = latest?.let { "[${it.stage.tag}] ${it.message}" } ?: "Engine armed · awaiting target",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TacticalBadge(text = "${logs.size}", accent = TacticalCyan)
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Toggle Live Session Monitor",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 175.dp)
                        .background(Color(0xFF05080E))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    if (logs.isEmpty()) {
                        Text(
                            text = "> Pipeline: SSRF Check -> Stealth Profile -> Network Fetch -> Ad-Block -> DOM -> Ready",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMutedDark
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(logs, key = { it.id }) { event ->
                                val stageColor = when {
                                    event.isError -> TacticalCrimson
                                    event.isWarning -> TacticalAmber
                                    event.stage == LogStage.READY -> TacticalEmerald
                                    event.stage == LogStage.AI_FALLBACK -> TacticalAmber
                                    else -> TacticalCyan
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = event.timestamp,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMutedDark
                                    )
                                    Text(
                                        text = "[${event.stage.tag}]",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = stageColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = event.message,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PersistentMcpCommandBar(
    commandInput: String,
    isStreaming: Boolean,
    messageCount: Int,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onOpenHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = ObsidianSurface,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.horizontalGradient(listOf(TacticalCyan.copy(alpha = 0.45f), TacticalEmerald.copy(alpha = 0.45f)))
        ),
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onOpenHub,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(TacticalCyanContainer)
                    .testTag("mcp_hub_open_button")
            ) {
                BadgedBox(
                    badge = {
                        if (messageCount > 0) {
                            Badge(containerColor = TacticalEmerald, contentColor = ObsidianCanvas) {
                                Text("${messageCount / 2}", fontSize = 9.sp)
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "Open Obscura MCP Agent Hub",
                        tint = TacticalCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            OutlinedTextField(
                value = commandInput,
                onValueChange = onInputChange,
                modifier = Modifier
                    .weight(1f)
                    .testTag("mcp_command_input"),
                placeholder = {
                    Text(
                        text = "MCP Agent (বাংলা / EN): Summarize or extract...",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TacticalCyan,
                    unfocusedBorderColor = ObsidianBorder,
                    focusedContainerColor = ObsidianCanvas,
                    unfocusedContainerColor = ObsidianCanvas
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() })
            )

            FilledIconButton(
                onClick = onSend,
                enabled = commandInput.isNotBlank() && !isStreaming,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = TacticalCyan,
                    contentColor = ObsidianCanvas
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("mcp_send_button")
            ) {
                if (isStreaming) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = ObsidianCanvas
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Run MCP Command"
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun McpAgentModalSheet(
    messages: List<McpMessage>,
    commandInput: String,
    activePage: FetchedPage?,
    isStreaming: Boolean,
    onInputChange: (String) -> Unit,
    onSendCommand: (String?) -> Unit,
    onClear: () -> Unit,
    onCopyMessage: (String) -> Unit,
    onSaveMessageToVault: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = TacticalCyan, modifier = Modifier.size(20.dp))
                        Text("Obscura MCP Agent", style = MaterialTheme.typography.headlineSmall)
                        TacticalBadge("obscura-mcp", TacticalEmerald)
                    }
                    Text(
                        text = activePage?.let { "Context: ${it.title.take(42)}" } ?: "No page active · General intelligence mode",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (messages.isNotEmpty()) {
                    IconButton(onClick = onClear, modifier = Modifier.testTag("mcp_clear_button")) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear MCP Chat", tint = TextSecondaryDark)
                    }
                }
            }

            // Bangla & English quick command chips
            val quickPrompts = listOf(
                "Summarize this page",
                "এই পেজ থেকে সব লিংক ও দাম বের করো",
                "Extract all tables as JSON",
                "বাংলায় সংক্ষিপ্ত সারসংক্ষেপ দাও",
                "List key takeaways & entities"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickPrompts.forEach { prompt ->
                    AssistChip(
                        onClick = { onSendCommand(prompt) },
                        label = { Text(prompt, style = MaterialTheme.typography.bodySmall) },
                        border = BorderStroke(1.dp, ObsidianBorder),
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = ObsidianCard,
                            labelColor = TacticalCyan
                        )
                    )
                }
            }

            // Messages list
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (messages.isEmpty()) {
                    TacticalCard(modifier = Modifier.align(Alignment.Center).fillMaxWidth()) {
                        Text(
                            text = "Obscura MCP Agent (বাংলা / English)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TacticalCyan
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "প্রথমে উপরের URL বারে যেকোনো ওয়েবসাইট খুলুন, তারপর এই বক্সে বাংলা বা ইংরেজিতে যেকোনো কমান্ড লিখুন (অথবা সরাসরি প্রশ্ন করুন):\n\n• \"এই পেজটি বাংলায় সংক্ষেপে বলো\"\n• \"এই পেজ থেকে সব লিংক ও দাম বের করো\"\n• \"Summarize this page\"\n• \"Extract all tables as JSON\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            val align = if (msg.isUser) Alignment.End else Alignment.Start
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = align
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = when {
                                        msg.isError -> TacticalCrimsonContainer
                                        msg.isUser -> TacticalCyanContainer
                                        else -> ObsidianCard
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        when {
                                            msg.isError -> TacticalCrimson
                                            msg.isUser -> TacticalCyan.copy(alpha = 0.5f)
                                            else -> ObsidianBorder
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth(if (msg.isUser) 0.88f else 0.96f)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (msg.isUser) "OPERATOR" else "OBSCURA MCP · GEMINI",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (msg.isUser) TacticalCyan else TacticalEmerald
                                            )
                                            Text(
                                                text = msg.timestamp,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextMutedDark
                                            )
                                        }
                                        if (msg.isStreaming && msg.text.isEmpty()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = TacticalCyan)
                                                Text("Analyzing active DOM & Markdown...", style = MaterialTheme.typography.bodySmall, color = TextSecondaryDark)
                                            }
                                        } else {
                                            Text(
                                                text = msg.text,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (msg.isError) TacticalCrimson else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        if (!msg.isUser && !msg.isStreaming && msg.text.isNotBlank() && !msg.isError) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                TextButton(
                                                    onClick = { onCopyMessage(msg.text) },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                                ) {
                                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Copy", style = MaterialTheme.typography.labelSmall)
                                                }
                                                TextButton(
                                                    onClick = { onSaveMessageToVault(msg.text) },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                                ) {
                                                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Save to Vault", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Input bar inside sheet
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = commandInput,
                    onValueChange = onInputChange,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Enter Bangla or English MCP command...") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSendCommand(null) })
                )
                FilledIconButton(
                    onClick = { onSendCommand(null) },
                    enabled = commandInput.isNotBlank() && !isStreaming,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = TacticalCyan, contentColor = ObsidianCanvas),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send MCP Command")
                }
            }
        }
    }
}
